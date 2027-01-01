#!/usr/bin/env bash
# Prouve les politiques réseau sur les pods réels : les flux nommés passent, les autres sont
# refusés (une connexion TCP tentée depuis le pod avec nc). Un pod inconnu, dans l'espace de
# noms et hors de lui, sert de témoin ; il est supprimé à la fin.
set -euo pipefail

# shellcheck source=../cluster-settings.sh
source "$(dirname "$0")/../cluster-settings.sh"
require_tools minikube

image=busybox:1.37.0
failures=0

k() {
  cluster_kubectl -n "$APP_NAMESPACE" "$@"
}

cleanup() {
  k delete pod probe-unnamed --ignore-not-found --wait=false >/dev/null 2>&1 || true
  cluster_kubectl -n default delete pod probe-outside --ignore-not-found --wait=false >/dev/null 2>&1 || true
}
trap cleanup EXIT

# start_probe <espace de noms> <pod>
start_probe() {
  cluster_kubectl -n "$1" apply -f - >/dev/null <<EOF
apiVersion: v1
kind: Pod
metadata:
  name: $2
spec:
  terminationGracePeriodSeconds: 0
  automountServiceAccountToken: false
  securityContext:
    runAsNonRoot: true
    runAsUser: 10001
    seccompProfile: {type: RuntimeDefault}
  containers:
    - name: sh
      image: $image
      command: ["sleep", "600"]
      resources:
        limits: {cpu: 100m, memory: 32Mi}
      securityContext:
        allowPrivilegeEscalation: false
        readOnlyRootFilesystem: true
        capabilities: {drop: ["ALL"]}
EOF
  cluster_kubectl -n "$1" wait --for=condition=Ready "pod/$2" --timeout=120s >/dev/null
}

# expect <passe|refuse> <espace de noms> <pod ou deploy/nom> <hôte> <port>
expect() {
  local wanted="$1" namespace="$2" source="$3" host="$4" port="$5" found=refuse
  if cluster_kubectl -n "$namespace" exec "$source" -- nc -z -w 4 "$host" "$port" >/dev/null 2>&1; then
    found=passe
  fi
  local verdict=OK
  if [ "$found" != "$wanted" ]; then
    verdict=ECHEC
    failures=$((failures + 1))
  fi
  printf '%-5s %-26s -> %-44s attendu %-6s obtenu %s\n' "$verdict" "$source" "$host:$port" "$wanted" "$found"
}

# Sans nc dans le pod, tout essai se lirait « refusé » : le vérifier d'abord.
for source in catalog-service moderation-service web prometheus grafana; do
  k exec "deploy/$source" -- sh -c 'command -v nc' >/dev/null || fail "nc absent de $source."
done
start_probe "$APP_NAMESPACE" probe-unnamed
start_probe default probe-outside

expect passe  "$APP_NAMESPACE" deploy/moderation-service rabbitmq 5672
expect refuse "$APP_NAMESPACE" deploy/moderation-service postgresql 5432
expect refuse "$APP_NAMESPACE" deploy/moderation-service keycloak 8080
expect passe  "$APP_NAMESPACE" deploy/catalog-service postgresql 5432
expect passe  "$APP_NAMESPACE" deploy/catalog-service rabbitmq 5672
expect passe  "$APP_NAMESPACE" deploy/catalog-service keycloak 8080
expect refuse "$APP_NAMESPACE" deploy/web postgresql 5432
expect refuse "$APP_NAMESPACE" deploy/web rabbitmq 5672
# Supervision : ses cibles, et rien d'autre.
expect passe  "$APP_NAMESPACE" deploy/grafana prometheus 9090
expect refuse "$APP_NAMESPACE" deploy/grafana postgresql 5432
# Le port des mesures n'est pas dans le Service : Prometheus vise le pod.
expect passe  "$APP_NAMESPACE" deploy/prometheus "$(k get pod rabbitmq-0 -o jsonpath='{.status.podIP}')" 15692
expect refuse "$APP_NAMESPACE" deploy/prometheus rabbitmq 5672
expect refuse "$APP_NAMESPACE" deploy/prometheus postgresql 5432
expect refuse "$APP_NAMESPACE" probe-unnamed rabbitmq 5672
expect refuse "$APP_NAMESPACE" probe-unnamed postgresql 5432
# Sortie vers l'extérieur du cluster.
expect refuse "$APP_NAMESPACE" deploy/catalog-service 1.1.1.1 443
# Témoin : le même essai depuis un pod sans politique passe, le réseau sort donc bien.
expect passe  default probe-outside 1.1.1.1 443
# Depuis un autre espace de noms.
expect refuse default probe-outside "rabbitmq.$APP_NAMESPACE.svc.cluster.local" 5672
expect refuse default probe-outside "postgresql.$APP_NAMESPACE.svc.cluster.local" 5432
expect refuse default probe-outside "catalog-service.$APP_NAMESPACE.svc.cluster.local" 8080
expect refuse default probe-outside "grafana.$APP_NAMESPACE.svc.cluster.local" 3000

[ "$failures" -eq 0 ] || fail "$failures essai(s) en échec."
echo "Politiques réseau conformes."
