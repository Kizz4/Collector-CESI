#!/usr/bin/env bash
# Scan Trivy des dépendances, des secrets et de la configuration (Dockerfile, charts).
#
# Trivy saute sans erreur les paquets Maven qu'il ne peut pas lire. Deux protections :
#   1. Maven construit d'abord chaque module, ce qui remplit ~/.m2 que Trivy lit ;
#   2. le JAR construit est scanné aussi, et le script échoue si un module ne
#      montre aucun paquet.
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
make_work_dir
export_worktree "$WORK_DIR/src"

maven_repo="$HOME/.m2"
mkdir -p "$maven_repo" "$WORK_DIR/jars"
mapfile -t maven_modules < <(modules_of_type maven)
mapfile -t node_modules < <(modules_of_type node)

for module in "${maven_modules[@]}"; do
  echo "== Construction de $module"
  run_mvnw "$module" -q -DskipTests package
  mkdir -p "$WORK_DIR/jars/$(basename "$module")"
  cp "$REPO_ROOT/$module"/target/*.jar "$WORK_DIR/jars/$(basename "$module")/"
done

options=(--quiet --format json --list-all-pkgs "${TRIVY_BLOCKING[@]}")

echo "== Fichiers du dépôt"
# .github/tools/Dockerfile n'est jamais construit : les règles d'image ne le concernent pas.
# apps.enabled vaut false par défaut : sans --helm-set, nos trois applications ne sont pas rendues,
# donc pas contrôlées.
trivy_run -v "$WORK_DIR/src:/src:ro" -v "$maven_repo:/root/.m2:ro" -w /src -- \
  fs --scanners vuln,secret,misconfig --skip-files .github/tools/Dockerfile \
  --helm-set apps.enabled=true "${options[@]}" . >"$REPORT_DIR/trivy-fs.json"
apps_template=infra/charts/collector/templates/apps.yaml
jq -e --arg target "$apps_template" 'any(.Results[]?; .Target == $target)' \
  "$REPORT_DIR/trivy-fs.json" >/dev/null || fail "Trivy n'a pas contrôlé $apps_template"

if [ ${#maven_modules[@]} -gt 0 ]; then
  echo "== JAR construits"
  trivy_run -v "$WORK_DIR/jars:/jars:ro" -- \
    rootfs --scanners vuln "${options[@]}" /jars >"$REPORT_DIR/trivy-jars.json"
fi

echo "== Paquets lus par Trivy"
for module in "${maven_modules[@]}"; do
  from_pom="$(jq --arg target "$module/pom.xml" \
    '[.Results[]? | select(.Target == $target) | .Packages[]?] | length' \
    "$REPORT_DIR/trivy-fs.json")"
  without_version="$(jq --arg target "$module/pom.xml" \
    '[.Results[]? | select(.Target == $target) | .Packages[]? | select((.Version // "") == "")] | length' \
    "$REPORT_DIR/trivy-fs.json")"
  from_jar="$(jq --arg dir "$(basename "$module")/" \
    '[.Results[]? | .Packages[]? | select((.FilePath // "") | ltrimstr("jars/") | startswith($dir))] | length' \
    "$REPORT_DIR/trivy-jars.json")"
  echo "$module : $from_pom paquets lus dans le pom.xml, $from_jar dans le JAR"
  # Le module lui-même compte pour un paquet.
  [ "$from_pom" -gt 1 ] || fail "$module : aucune dépendance lue dans le pom.xml"
  [ "$without_version" -eq 0 ] || fail "$module : $without_version dépendances sans version dans le pom.xml"
  [ "$from_jar" -gt 1 ] || fail "$module : aucune dépendance lue dans le JAR"
done
for module in "${node_modules[@]}"; do
  count="$(jq --arg target "$module/package-lock.json" \
    '[.Results[]? | select(.Target == $target) | .Packages[]?] | length' "$REPORT_DIR/trivy-fs.json")"
  echo "$module : $count paquets lus dans package-lock.json"
  [ "$count" -gt 0 ] || fail "$module : aucun paquet lu dans package-lock.json"
done

status=0
for report in trivy-fs.json trivy-jars.json; do
  [ -f "$REPORT_DIR/$report" ] || continue
  echo "== Constats : $report"
  trivy_run -v "$REPORT_DIR:/reports:ro" -- \
    convert --quiet --format table --exit-code 1 "/reports/$report" || status=1
done
exit "$status"
