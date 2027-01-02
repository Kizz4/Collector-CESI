#!/usr/bin/env bash
# Contrôle et rend chaque chart de infra/charts. « helm lint » seul ne suffit pas :
# une valeur obligatoire manquante ne fait échouer que « helm template ».
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

rendered="$REPORT_DIR/rendered-charts"
mkdir -p "$rendered"

shopt -s nullglob
charts=("$REPO_ROOT"/infra/charts/*/)
[ ${#charts[@]} -gt 0 ] || fail "aucun chart dans infra/charts"

for chart in "${charts[@]}"; do
  chart="${chart%/}"
  name="$(basename "$chart")"
  echo "== $name"
  if grep -q '^dependencies:' "$chart/Chart.yaml"; then
    helm dependency build "$chart"
  fi
  # apps.enabled vaut false par défaut : sans lui, nos applications ne seraient pas rendues.
  helm lint --strict --set apps.enabled=true "$chart"
  helm template "$name" "$chart" --set apps.enabled=true >"$rendered/$name.yaml"
done
