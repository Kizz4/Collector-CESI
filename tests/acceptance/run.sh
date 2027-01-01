#!/usr/bin/env bash
# Joue les 18 critères du backlog sur l'application déployée dans le cluster « collector ».
#
#   bash tests/acceptance/run.sh [options de Playwright, par exemple --grep US1]
#
# Rapports : reports/acceptance/results.md (critère, résultat, durée) et reports/acceptance/html.
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck source=lib/cluster-env.sh
source "$REPO_ROOT/tests/acceptance/lib/cluster-env.sh"

load_cluster_env
install_acceptance browser
restore_cluster
# US1.4 arrête le contrôle : le remettre, même si l'essai est coupé.
trap restore_cluster EXIT
trap 'exit 130' INT TERM HUP

cd "$ACCEPTANCE_DIR"
npx playwright test "$@"
