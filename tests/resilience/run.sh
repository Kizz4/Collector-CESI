#!/usr/bin/env bash
# Provoque des pannes dans Collector et mesure ce qu'elles coûtent.
#
#   bash tests/resilience/run.sh [moderation] [rabbitmq] [pod] [rollout] [database] [database-stopped]
#
# Sans argument, les six scènes. Résumé dans reports/resilience/summary.md.
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck source=../acceptance/lib/cluster-env.sh
source "$REPO_ROOT/tests/acceptance/lib/cluster-env.sh"

load_cluster_env
restore_cluster
# Quoi qu'il arrive (échec, Ctrl-C), la base, le courtier et le contrôle sont remis en route.
trap restore_cluster EXIT
trap 'exit 130' INT TERM HUP

node "$REPO_ROOT/tests/resilience/failures.ts" "$@"
