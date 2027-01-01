#!/usr/bin/env bash
# Construit l'image d'un module avec son Dockerfile.
# Usage : build-image.sh <chemin du module> <image:étiquette>
set -euo pipefail

[ $# -eq 2 ] || { echo "Usage : $0 <chemin> <image:étiquette>" >&2; exit 2; }
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
# L'étape « runtime » des Dockerfile applique les correctifs d'Alpine : reprise du cache, elle
# garderait ceux d'une construction précédente.
docker build --pull --no-cache-filter runtime -t "$2" "$1"
