#!/usr/bin/env bash
# Liste les modules du dépôt, en JSON : [{name, path, type, dockerfile}].
# Le type vient du fichier de construction présent, pas du nom du dossier.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/../.."

modules="[]"
for dir in services/*/ apps/*/; do
  path="${dir%/}"
  if [ -f "$path/pom.xml" ]; then
    type=maven
  elif [ -f "$path/package.json" ]; then
    type=node
  else
    [ -d "$path" ] && echo "Ignoré, sans fichier de construction : $path" >&2
    continue
  fi
  dockerfile=false
  [ -f "$path/Dockerfile" ] && dockerfile=true
  modules="$(jq -c --arg name "$(basename "$path")" --arg path "$path" --arg type "$type" \
    --argjson dockerfile "$dockerfile" \
    '. + [{name: $name, path: $path, type: $type, dockerfile: $dockerfile}]' <<<"$modules")"
done
echo "$modules"
