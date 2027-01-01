#!/usr/bin/env bash
# Joue en local les étapes de la CI, de la sécurité et de la CD, dans le même ordre.
# Une étape en échec n'arrête pas les suivantes, sauf sur le cluster.
#
# Usage : run-pipeline.sh [--reports <dossier>] [--with-cluster]
#   --reports       où écrire les rapports et le résumé summary.md (défaut : reports/)
#   --with-cluster  démarre le cluster Minikube, déploie et joue les essais
set -uo pipefail

scripts="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$scripts/../.." && pwd)"
reports="$repo/reports"
with_cluster=false
while [ $# -gt 0 ]; do
  case "$1" in
    --reports)
      reports="${2:?--reports demande un dossier}"
      shift 2
      ;;
    --with-cluster)
      with_cluster=true
      shift
      ;;
    *)
      echo "Usage : $0 [--reports <dossier>] [--with-cluster]" >&2
      exit 2
      ;;
  esac
done
mkdir -p "$reports" || exit 2
reports="$(cd "$reports" && pwd)"
export REPORT_DIR="$reports"
cd "$repo" || exit 2

rows=()
failed=0

# step <nom> <commande...> : lance, mesure et note le résultat. Rend le code de la commande.
step() {
  local name="$1" start=$SECONDS status=0 result=vert
  shift
  printf '\n######## %s\n' "$name"
  "$@" 2>&1 | tee "$reports/$(tr -c 'a-zA-Z0-9\n' '-' <<<"$name").log" || status=$?
  if [ "$status" -ne 0 ]; then
    result=rouge
    failed=1
  fi
  rows+=("| $name | $result | $((SECONDS - start)) s |")
  return "$status"
}

skip() {
  rows+=("| $1 | sauté : $2 | |")
}

modules="$(bash "$scripts/detect-modules.sh")" || exit 2
mapfile -t module_lines < <(jq -r '.[] | [.name, .path, .type, .dockerfile] | @tsv' <<<"$modules")
[ ${#module_lines[@]} -gt 0 ] || { echo "Aucun module détecté." >&2; exit 2; }

# CI
for line in "${module_lines[@]}"; do
  IFS=$'\t' read -r name path type dockerfile <<<"$line"
  step "build $name" bash "$scripts/build-and-test.sh" "$path" "$type"
done
step "contracts" bash "$scripts/check-contracts.sh"
step "charts" bash "$scripts/check-charts.sh"

# Sécurité
step "secrets" bash "$scripts/scan-secrets.sh"
step "semgrep" bash "$scripts/run-semgrep.sh"
step "dependencies" bash "$scripts/scan-dependencies.sh"

# CD
for line in "${module_lines[@]}"; do
  IFS=$'\t' read -r name path type dockerfile <<<"$line"
  [ "$dockerfile" = true ] || { skip "image $name" "pas de Dockerfile"; continue; }
  # Le nom qu'attend infra/cluster/deploy.sh.
  image="collector/$name:dev"
  if step "image $name" bash "$scripts/build-image.sh" "$path" "$image"; then
    step "scan image $name" bash "$scripts/scan-image.sh" "$image" "$name" "$type"
  else
    skip "scan image $name" "image non construite"
  fi
done

cluster_steps=(
  "cluster|infra/cluster/start-cluster.sh"
  "load images|.github/scripts/load-images.sh"
  "deploy|infra/cluster/deploy.sh"
  "acceptance|tests/acceptance/run.sh"
  "load|tests/load/run.sh --short"
  "resilience|tests/resilience/run.sh"
  "zap|.github/scripts/scan-zap.sh"
)
blocked=""
[ "$with_cluster" = true ] || blocked="sans --with-cluster"
for entry in "${cluster_steps[@]}"; do
  name="${entry%%|*}"
  read -r -a command <<<"${entry#*|}"
  if [ -n "$blocked" ]; then
    skip "$name" "$blocked"
  elif ! step "$name" bash "${command[@]}"; then
    # Sans cluster ou sans déploiement, les essais ne veulent rien dire.
    case "$name" in cluster | "load images" | deploy) blocked="$name en échec" ;; esac
  fi
done

{
  echo "# Chaîne jouée en local"
  echo
  echo "Date : $(date '+%d/%m/%Y %H:%M'). Commit : $(git rev-parse --short HEAD 2>/dev/null || echo aucun)."
  echo
  echo "| Étape | Résultat | Durée |"
  echo "|---|---|---|"
  printf '%s\n' "${rows[@]}"
} | tee "$reports/summary.md"
exit "$failed"
