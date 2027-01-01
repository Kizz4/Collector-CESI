#!/usr/bin/env bash
# Valide les contrats : fichiers OpenAPI, schémas d'événements et leurs exemples.
# Un exemple « <événement>.<cas>.v1.json » suit le schéma « <événement>.v1.schema.json ».
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

shopt -s nullglob
openapi=("$REPO_ROOT"/contracts/openapi/*.yaml)
[ ${#openapi[@]} -gt 0 ] || fail "aucun fichier OpenAPI dans contracts/openapi"

echo "== OpenAPI"
docker run --rm -v "$REPO_ROOT/contracts:/spec:ro" -w /spec \
  -e REDOCLY_TELEMETRY=off -e REDOCLY_SUPPRESS_UPDATE_NOTICE=true \
  "$(tool_image redocly)" lint "${openapi[@]#"$REPO_ROOT/contracts/"}"

echo "== Schémas et exemples d'événements"
docker run --rm -i -v "$REPO_ROOT/contracts/events:/events:ro" \
  -v "$REPO_ROOT/.github/tools/requirements.txt:/requirements.txt:ro" \
  "$(tool_image python)" bash -s <<'EOF'
set -euo pipefail
pip install --quiet --root-user-action=ignore --disable-pip-version-check -r /requirements.txt
shopt -s nullglob
cd /events
schemas=(*.schema.json)
[ ${#schemas[@]} -gt 0 ] || { echo "ERREUR : aucun schéma d'événement" >&2; exit 1; }
check-jsonschema --check-metaschema "${schemas[@]}"
checked=0
for schema in "${schemas[@]}"; do
  base="${schema%.schema.json}"
  name="${base%.*}"
  version="${base##*.}"
  examples=(examples/"$name".*"$version".json)
  [ ${#examples[@]} -gt 0 ] || { echo "ERREUR : aucun exemple pour $schema" >&2; exit 1; }
  echo "$schema : ${examples[*]}"
  check-jsonschema --schemafile "$schema" "${examples[@]}"
  checked=$((checked + ${#examples[@]}))
done
all=(examples/*.json)
[ "$checked" -eq ${#all[@]} ] || { echo "ERREUR : des exemples ne correspondent à aucun schéma" >&2; exit 1; }
EOF
