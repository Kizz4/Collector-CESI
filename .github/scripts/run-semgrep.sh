#!/usr/bin/env bash
# Analyse statique Semgrep. Le rapport garde tous les constats ; seuls ceux de
# sévérité ERROR font échouer. Les règles sont lues en ligne sur le registre Semgrep.
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
make_work_dir
export_worktree "$WORK_DIR/src"

rules=()
for pack in p/default p/java p/typescript p/react p/dockerfile p/kubernetes p/github-actions; do
  rules+=(--config "$pack")
done

semgrep() {
  docker run --rm -v "$WORK_DIR/src:/src:ro" -v "$REPORT_DIR:/reports" -w /src \
    "$(tool_image semgrep)" semgrep scan --metrics=off --disable-version-check "${rules[@]}" "$@" .
}

echo "== Rapport complet"
semgrep --json-output=/reports/semgrep.json
scanned="$(jq '.paths.scanned | length' "$REPORT_DIR/semgrep.json")"
[ "$scanned" -gt 0 ] || fail "Semgrep n'a lu aucun fichier"
echo "Fichiers lus : $scanned"

echo "== Constats bloquants (ERROR)"
semgrep --severity ERROR --error
