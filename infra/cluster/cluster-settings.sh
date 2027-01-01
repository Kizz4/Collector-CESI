# shellcheck shell=bash disable=SC2034 # les variables sont lues par les fichiers qui chargent celui-ci
#
# Réglages figés du cluster de Collector.shop et fonctions communes aux scripts de ce dossier.
# Fichier chargé avec `source`, jamais lancé. Ne recopier aucune de ces valeurs ailleurs.
# Repris et réduit de infra/minikube/cluster-settings.sh de GoodFood.
#
# Seuls les CPU et la mémoire dépendent de la machine :
#   COLLECTOR_CPUS=2 COLLECTOR_MEMORY_MIB=5120 bash infra/cluster/start-cluster.sh

# Nom du profil Minikube et du contexte kubectl. Chaque commande le nomme : le contexte
# courant de kubectl et les autres profils ne sont jamais touchés.
CLUSTER_PROFILE=collector
APP_NAMESPACE=collector

MINIKUBE_VERSION=1.39.0
KUBERNETES_VERSION=v1.37.0
CONTAINER_RUNTIME=containerd
# kindnet ou calico : choix fait par l'essai 1 de docs/prototype/experimentation-log.md.
CLUSTER_CNI=kindnet
CLUSTER_ADDONS=metrics-server
# Rythme de mesure lu par le HPA (60 s dans l'addon de Minikube).
METRICS_RESOLUTION=15s
CLUSTER_CPUS="${COLLECTOR_CPUS:-4}"
CLUSTER_MEMORY_MIB="${COLLECTOR_MEMORY_MIB:-7168}"
# Mémoire à laisser libre au système en plus de celle du cluster.
MEMORY_MARGIN_MIB=1024

# Seul port publié sur la machine : l'entrée HTTPS. La même valeur sert à l'intérieur (NodePort)
# et à l'extérieur, pour que l'adresse soit la même partout.
HTTPS_PORT=30443
APP_HOST=collector.localhost
PUBLIC_URL="https://$APP_HOST:$HTTPS_PORT"

HELM_VERSION=v4.3.3
GATEWAY_API_VERSION=v1.7.1
GATEWAY_API_SHA256=cf9ea2a1d53aec68bacc6cc47985cdd8143b6fb217ef6e6944693555acb67f54
TRAEFIK_CHART=oci://ghcr.io/traefik/helm/traefik
TRAEFIK_CHART_VERSION=43.4.0
CERT_MANAGER_CHART=oci://quay.io/jetstack/charts/cert-manager
CERT_MANAGER_CHART_VERSION=v1.22.0

# `minikube kubectl` prend un kubectl de la version du cluster.
cluster_kubectl() {
  minikube kubectl -p "$CLUSTER_PROFILE" -- --context "$CLUSTER_PROFILE" "$@"
}

cluster_helm() {
  helm --kube-context "$CLUSTER_PROFILE" "$@"
}

fail() {
  printf '%s\n' "$1" >&2
  exit 1
}

require_tools() {
  local tool
  for tool in "$@"; do
    command -v "$tool" >/dev/null || fail "Outil introuvable dans le PATH : $tool"
  done
}
