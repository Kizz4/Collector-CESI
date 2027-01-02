#!/usr/bin/env bash
# Installe Collector.shop dans le cluster « collector », dans l'ordre : Gateway API, Traefik,
# cert-manager, données, application, supervision (si son chart existe). Rejouable : les Secrets
# existants sont gardés, chaque release Helm est mise à jour sur place.
set -euo pipefail

cluster_dir="$(cd "$(dirname "$0")" && pwd)"
charts_dir="$cluster_dir/../charts"
# Fichiers locaux (définitions téléchargées, certificat de l'autorité) : hors de Git.
local_dir="$cluster_dir/.local"
source "$cluster_dir/cluster-settings.sh"

require_tools minikube helm openssl jq curl sha256sum base64
[ "$(helm version --template '{{.Version}}' | cut -d+ -f1)" = "$HELM_VERSION" ] ||
  fail "Helm $HELM_VERSION attendu."
cluster_kubectl get nodes >/dev/null 2>&1 ||
  fail "Le cluster $CLUSTER_PROFILE ne répond pas : bash $cluster_dir/start-cluster.sh"
mkdir -p "$local_dir"

# Applique un manifeste reçu sur l'entrée standard : créé ou mis à jour.
apply() {
  cluster_kubectl apply -f - >/dev/null
}

install_release() {
  local release="$1" namespace="$2" chart="$3"
  shift 3
  cluster_helm upgrade --install "$release" "$chart" --namespace "$namespace" --create-namespace \
    --reset-values --wait --timeout 8m "$@" >/dev/null || {
    cluster_kubectl -n "$namespace" get pods >&2
    cluster_kubectl -n "$namespace" get events --field-selector=type=Warning \
      --sort-by=.metadata.creationTimestamp >&2 | tail -n 20
    fail "Installation de $release échouée."
  }
}

# secret_if_absent <nom> <clé=valeur en clair>... puis une clé « password » tirée au hasard.
# Le mot de passe passe par un tube : il n'apparaît ni à l'écran ni dans la liste des processus.
secret_if_absent() {
  local name="$1" username="${2:-}"
  if cluster_kubectl -n "$APP_NAMESPACE" get secret "$name" >/dev/null 2>&1; then
    return
  fi
  openssl rand -hex 16 |
    jq -R --arg name "$name" --arg username "$username" '{
      apiVersion: "v1", kind: "Secret", metadata: {name: $name},
      stringData: ({password: .} + (if $username == "" then {} else {username: $username} end))
    }' | cluster_kubectl -n "$APP_NAMESPACE" create -f - >/dev/null
  echo "Secret $name créé."
}

echo "== Gateway API $GATEWAY_API_VERSION"
gateway_api="$local_dir/gateway-api-$GATEWAY_API_VERSION.yaml"
[ -s "$gateway_api" ] || curl -fsSL -o "$gateway_api" \
  "https://github.com/kubernetes-sigs/gateway-api/releases/download/$GATEWAY_API_VERSION/standard-install.yaml"
echo "$GATEWAY_API_SHA256  $gateway_api" | sha256sum --check --quiet ||
  fail "Empreinte inattendue pour $gateway_api : le supprimer puis relancer."
cluster_kubectl apply --server-side -f "$gateway_api" >/dev/null

echo "== Traefik (chart $TRAEFIK_CHART_VERSION)"
install_release traefik traefik "$TRAEFIK_CHART" --version "$TRAEFIK_CHART_VERSION" \
  -f "$cluster_dir/traefik-values.yaml"

echo "== cert-manager $CERT_MANAGER_CHART_VERSION"
install_release cert-manager cert-manager "$CERT_MANAGER_CHART" --version "$CERT_MANAGER_CHART_VERSION" \
  --set crds.enabled=true
cluster_kubectl apply -f "$cluster_dir/certificate-authority.yaml" >/dev/null
cluster_kubectl -n cert-manager wait --for=condition=Ready certificate/collector-ca --timeout=120s >/dev/null

echo "== Espace de noms et Secrets"
# Pod Security « restricted » : un pod qui ne le respecte pas est refusé.
apply <<EOF
apiVersion: v1
kind: Namespace
metadata:
  name: $APP_NAMESPACE
  labels:
    pod-security.kubernetes.io/enforce: restricted
    pod-security.kubernetes.io/warn: restricted
EOF
secret_if_absent catalog-db catalog
secret_if_absent catalog-rabbitmq catalog-service
secret_if_absent moderation-rabbitmq moderation-service
secret_if_absent keycloak-admin admin
secret_if_absent keycloak-demo-users
secret_if_absent keycloak-demo-admin
secret_if_absent grafana-admin admin

echo "== Données"
install_release collector-data "$APP_NAMESPACE" "$charts_dir/data"

# Les applications ne sont activées que si leurs trois images sont dans le cluster. Chaque image
# reçoit une étiquette tirée de son identifiant : une image rechargée en « dev » en change, donc
# remplace les pods, et l'ancienne garde la sienne. Sans cela, « helm rollback » annonce un succès
# mais relance la dernière image « dev ».
images="$(minikube -p "$CLUSTER_PROFILE" image ls --format=json)"
apps_enabled=true
image_options=()
for app in catalog-service moderation-service web; do
  image_id="$(jq -r --arg name "collector/$app:dev" \
    'first(.[] | select(any(.repoTags[]?; endswith($name))) | .id) // empty' <<<"$images")"
  if [ -n "$image_id" ]; then
    image_tag="$(cut -c1-12 <<<"${image_id#sha256:}")"
    # Nom complet obligatoire ; en cas d'échec, la commande rend quand même 0 : on relit la liste.
    image="docker.io/collector/$app"
    minikube -p "$CLUSTER_PROFILE" image tag "$image:dev" "$image:$image_tag"
    minikube -p "$CLUSTER_PROFILE" image ls | grep -xF "$image:$image_tag" >/dev/null ||
      fail "Étiquette $image:$image_tag non posée dans le cluster."
    image_options+=(--set-string "apps.imageTags.$app=$image_tag")
  else
    apps_enabled=false
  fi
done
echo "== Application (apps.enabled=$apps_enabled)"
install_release collector "$APP_NAMESPACE" "$charts_dir/collector" \
  --set "apps.enabled=$apps_enabled" --set "host=$APP_HOST" --set "publicUrl=$PUBLIC_URL" \
  "${image_options[@]}"
cluster_kubectl -n "$APP_NAMESPACE" wait --for=condition=Ready certificate/collector-tls --timeout=120s >/dev/null

if [ -f "$charts_dir/monitoring/Chart.yaml" ]; then
  echo "== Supervision"
  install_release collector-monitoring "$APP_NAMESPACE" "$charts_dir/monitoring"
fi

# Certificat public de l'autorité : à donner à curl, au navigateur ou aux tests.
cluster_kubectl -n cert-manager get secret collector-ca -o jsonpath='{.data.ca\.crt}' |
  base64 -d >"$local_dir/collector-ca.crt"

echo
echo "Déployé. Adresse : $PUBLIC_URL"
echo "Autorité de certification : $local_dir/collector-ca.crt"
