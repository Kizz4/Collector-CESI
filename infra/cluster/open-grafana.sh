#!/usr/bin/env bash
# Ouvre un tunnel vers Grafana, qui n'est pas publié par l'entrée, et dit où lire le mot de
# passe sans l'afficher. Ctrl-C ferme le tunnel.
# Usage : open-grafana.sh [port local]   (3300 par défaut : 3000 est souvent déjà pris)
set -euo pipefail

# shellcheck source=cluster-settings.sh
source "$(dirname "$0")/cluster-settings.sh"
require_tools minikube

port="${1:-3300}"
cat <<EOF
Grafana : http://127.0.0.1:$port/d/collector
Utilisateur : admin
Mot de passe : Secret « grafana-admin » ; pour le lire, dans un autre terminal :
  minikube kubectl -p $CLUSTER_PROFILE -- --context $CLUSTER_PROFILE -n $APP_NAMESPACE \\
    get secret grafana-admin -o jsonpath='{.data.password}' | base64 -d; echo
EOF
# Sans --address, kubectl se contente de ::1 quand 127.0.0.1:$port est pris : l'adresse
# affichée mènerait à un autre programme.
cluster_kubectl -n "$APP_NAMESPACE" port-forward --address 127.0.0.1 service/grafana "$port:3000"
