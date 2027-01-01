#!/usr/bin/env bash
# Démarre (ou redémarre) le cluster Minikube « collector » avec les réglages figés de
# cluster-settings.sh, puis attend que metrics-server mesure. N'efface jamais rien.
set -euo pipefail

source "$(dirname "$0")/cluster-settings.sh"

require_tools minikube docker jq

[ "$(minikube version --short)" = "v$MINIKUBE_VERSION" ] ||
  fail "Minikube v$MINIKUBE_VERSION attendu, $(minikube version --short) trouvé."
docker info >/dev/null 2>&1 || fail "Docker ne répond pas pour cet utilisateur."

profiles="$(minikube profile list -o json)"
profile="$(jq -c --arg name "$CLUSTER_PROFILE" '.valid[]? | select(.Name == $name)' <<<"$profiles")"

if [ -n "$profile" ]; then
  # Minikube garde les réglages d'un profil existant : un écart est refusé, pas ignoré.
  mismatch="$(jq -r --arg cpus "$CLUSTER_CPUS" --arg memory "$CLUSTER_MEMORY_MIB" --arg cni "$CLUSTER_CNI" '
    .Config
    | [ (if (.CPUs | tostring) != $cpus then "CPU : \(.CPUs)" else empty end),
        (if (.Memory | tostring) != $memory then "mémoire : \(.Memory) Mio" else empty end),
        (if .KubernetesConfig.CNI != $cni then "CNI : \(.KubernetesConfig.CNI)" else empty end) ]
    | join(", ")' <<<"$profile")"
  [ -z "$mismatch" ] ||
    fail "Le profil $CLUSTER_PROFILE existe avec d'autres réglages ($mismatch).
Pour le recréer, en perdant ses données : minikube delete -p $CLUSTER_PROFILE"
fi

if [ "$(jq -r '.Status // empty' <<<"${profile:-null}")" != OK ]; then
  available_mib=$(($(awk '/^MemAvailable:/ { print $2 }' /proc/meminfo) / 1024))
  required_mib=$((CLUSTER_MEMORY_MIB + MEMORY_MARGIN_MIB))
  [ "$available_mib" -ge "$required_mib" ] ||
    fail "Mémoire libre : $available_mib Mio, il en faut $required_mib ($CLUSTER_MEMORY_MIB + $MEMORY_MARGIN_MIB de marge)."
fi

# --keep-context : le contexte courant de kubectl reste celui d'avant.
# --ports n'agit qu'à la création du profil.
minikube start -p "$CLUSTER_PROFILE" \
  --driver=docker \
  --container-runtime="$CONTAINER_RUNTIME" \
  --kubernetes-version="$KUBERNETES_VERSION" \
  --cni="$CLUSTER_CNI" \
  --cpus="$CLUSTER_CPUS" \
  --memory="$CLUSTER_MEMORY_MIB" \
  --addons="$CLUSTER_ADDONS" \
  --ports="127.0.0.1:$HTTPS_PORT:$HTTPS_PORT" \
  --keep-context \
  --wait=all \
  --interactive=false \
  --delete-on-failure=false

# Avec cgroup v2, Minikube ne transmet pas --cpus à Docker : la limite est posée ici.
docker update --cpus="$CLUSTER_CPUS" "$CLUSTER_PROFILE" >/dev/null

# `minikube start` remet les 60 s de l'addon à chaque fois : le réglage repasse donc toujours.
position="$(cluster_kubectl -n kube-system get deployment metrics-server -o json |
  jq '.spec.template.spec.containers[0].args | map(startswith("--metric-resolution=")) | index(true)')"
[ "$position" != null ] || fail "Argument --metric-resolution absent de metrics-server."
cluster_kubectl -n kube-system patch deployment metrics-server --type=json \
  --patch="[{\"op\":\"replace\",\"path\":\"/spec/template/spec/containers/0/args/$position\",\"value\":\"--metric-resolution=$METRICS_RESOLUTION\"}]"
cluster_kubectl -n kube-system rollout status deployment/metrics-server --timeout=360s

echo "Attente des mesures de metrics-server..."
deadline=$((SECONDS + 360))
until cluster_kubectl top nodes 2>/dev/null; do
  [ "$SECONDS" -lt "$deadline" ] || fail "metrics-server ne répond pas après 360 s."
  sleep 10
done
echo "Cluster $CLUSTER_PROFILE prêt."
