#!/usr/bin/env bash
# Charge les images des modules dans le cluster, sous le nom qu'attend
# infra/cluster/deploy.sh : collector/<module>:dev.
# Usage : load-images.sh [<registre/chemin> <étiquette>]
# Avec arguments, les images publiées sont d'abord téléchargées, puis renommées.
# Sans argument, elles doivent déjà être dans Docker (build-image.sh).
set -euo pipefail

[ $# -eq 0 ] || [ $# -eq 2 ] || { echo "Usage : $0 [<registre/chemin> <étiquette>]" >&2; exit 2; }
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
# Pour CLUSTER_PROFILE.
# shellcheck source=../../infra/cluster/cluster-settings.sh
source infra/cluster/cluster-settings.sh

modules="$(bash .github/scripts/detect-modules.sh)"
mapfile -t names < <(jq -r '.[] | select(.dockerfile) | .name' <<<"$modules")
for name in "${names[@]}"; do
  if [ $# -eq 2 ]; then
    docker pull --quiet "$1/$name:$2"
    docker tag "$1/$name:$2" "collector/$name:dev"
  fi
  echo "== collector/$name:dev vers $CLUSTER_PROFILE"
  minikube -p "$CLUSTER_PROFILE" image load "collector/$name:dev"
done
