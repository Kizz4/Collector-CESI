#!/usr/bin/env bash
# Remplit la vitrine de démonstration.
#
#   bash tests/acceptance/seed-catalog.sh [--reset]
#
# --reset : efface d'abord TOUS les articles du cluster (essais de charge, d'acceptation, de panne).
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck source=lib/cluster-env.sh
source "$REPO_ROOT/tests/acceptance/lib/cluster-env.sh"

case "$*" in
  "" | --reset) ;;
  *) fail "Usage : bash tests/acceptance/seed-catalog.sh [--reset]" ;;
esac

load_cluster_env
if [ "${1:-}" = --reset ]; then
  # Raisons et photos suivent l'article. Un événement pas encore envoyé reste : il partira.
  db_value "begin; delete from article; delete from outbox_event where sent_at is not null; commit" >/dev/null
  echo "Catalogue vidé."
fi
install_acceptance browser
cd "$ACCEPTANCE_DIR"
node seed-catalog.ts
