#!/usr/bin/env bash
# Mesure la dette technique avec un serveur SonarQube jetable (indicateur 2 de
# docs/process/quality-indicators.md). Écrit reports/sonar-{measures,issues,hotspots,files}.json.
# Les modules doivent être construits avant : build-and-test.sh <chemin> <maven|node>.
# Hors de la chaîne : le serveur prend 2 Gio de mémoire et environ 2 minutes à démarrer.
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

server=collector-sonarqube
project=collector
# Publié sur la machine seulement : le serveur garde son mot de passe par défaut et vit quelques minutes.
url=http://127.0.0.1:19000

mapfile -t java < <(modules_of_type maven)
mapfile -t node < <(modules_of_type node)
for module in "${java[@]}"; do
  [ -f "$REPO_ROOT/$module/target/site/jacoco/jacoco.xml" ] || fail "$module n'est pas construit"
done

make_work_dir
# mktemp réserve le dossier à son propriétaire ; le scanner tourne sous un autre compte.
chmod 755 "$WORK_DIR"
for module in "${node[@]}"; do
  [ -f "$REPO_ROOT/$module/coverage/lcov.info" ] || fail "$module n'est pas construit"
  # Les chemins du rapport partent du module, ceux de SonarQube de la racine du dépôt.
  sed "s#^SF:#SF:$module/#" "$REPO_ROOT/$module/coverage/lcov.info" >>"$WORK_DIR/lcov.info"
done

# Données en mémoire : sur un disque presque plein (moins de 10 % libres), Elasticsearch refuse de démarrer.
docker run -d --name "$server" --memory 4g -p 127.0.0.1:19000:9000 \
  --tmpfs /opt/sonarqube/data:size=1g,mode=1777 "$(tool_image sonarqube)" >/dev/null
# Remplace le trap de make_work_dir : les deux ménages se font ensemble.
trap 'docker rm -f "$server" >/dev/null; rm -rf "$WORK_DIR"' EXIT

# Compte d'usine, public : le serveur n'écoute que sur 127.0.0.1 et disparaît à la fin du script.
sonar() {
  curl -fsS -u admin:admin "$url/api/$1" "${@:2}" # gitleaks:allow
}

# wait_for <secondes> <commande...> : jusqu'à ce que la commande réussisse.
wait_for() {
  local deadline=$((SECONDS + $1))
  shift
  until "$@"; do
    [ "$SECONDS" -lt "$deadline" ] || fail "délai dépassé : $*"
    sleep 3
  done
}

server_is_up() {
  # Un serveur arrêté ne répondra jamais : ses journaux disent pourquoi.
  [ "$(docker inspect -f '{{.State.Running}}' "$server")" = true ] ||
    fail "SonarQube s'est arrêté : $(docker logs --tail 20 "$server" 2>&1)"
  sonar system/status 2>/dev/null | jq -e '.status == "UP"' >/dev/null
}

analysis_is_done() {
  local status
  status="$(sonar "ce/component?component=$project" | jq -r 'if (.queue | length) > 0 then "PENDING" else .current.status end')"
  [ "$status" != FAILED ] || fail "SonarQube a refusé l'analyse"
  [ "$status" = SUCCESS ]
}

join() {
  local IFS=,
  echo "$*"
}

wait_for 300 server_is_up
token="$(sonar user_tokens/generate -d name=measure-debt | jq -r .token)"

SONAR_TOKEN="$token" docker run --rm --network host --memory 2g -e SONAR_TOKEN -e "SONAR_HOST_URL=$url" \
  -v "$REPO_ROOT:/usr/src:ro" -v "$WORK_DIR:/lcov:ro" "$(tool_image sonar-scanner)" \
  -Dsonar.projectKey="$project" \
  -Dsonar.sources="$(join "${java[@]/%//src/main}" "${node[@]/%//src}")" \
  -Dsonar.tests="$(join "${java[@]/%//src/test}" "${node[@]/%//src}")" \
  -Dsonar.test.inclusions='**/src/test/**,**/*.test.ts,**/*.test.tsx' \
  -Dsonar.exclusions='**/src/api/generated/**,**/*.test.ts,**/*.test.tsx,**/src/test/**' \
  -Dsonar.coverage.exclusions='**/src/mock/**,**/src/main.tsx' \
  -Dsonar.java.binaries="$(join "${java[@]/%//target/classes}")" \
  -Dsonar.java.test.binaries="$(join "${java[@]/%//target/test-classes}")" \
  -Dsonar.coverage.jacoco.xmlReportPaths="$(join "${java[@]/%//target/site/jacoco/jacoco.xml}")" \
  -Dsonar.javascript.lcov.reportPaths=/lcov/lcov.info \
  -Dsonar.scm.disabled=true \
  -Dsonar.working.directory=/tmp/scannerwork >"$REPORT_DIR/sonar-scanner.log" ||
  fail "analyse échouée : $REPORT_DIR/sonar-scanner.log"
wait_for 180 analysis_is_done

metrics=ncloc,sqale_index,sqale_debt_ratio,sqale_rating,code_smells,bugs,vulnerabilities,security_hotspots
metrics+=,coverage,duplicated_lines_density,cognitive_complexity
sonar "measures/component?component=$project&metricKeys=$metrics" >"$REPORT_DIR/sonar-measures.json"
sonar "issues/search?components=$project&resolved=false&ps=500" >"$REPORT_DIR/sonar-issues.json"
sonar "hotspots/search?project=$project&ps=500" >"$REPORT_DIR/sonar-hotspots.json"
sonar "measures/component_tree?component=$project&qualifiers=FIL&metricKeys=cognitive_complexity,ncloc,coverage&metricSort=cognitive_complexity&s=metric&asc=false&ps=100" \
  >"$REPORT_DIR/sonar-files.json"
jq -r '.component.measures | sort_by(.metric)[] | "\(.metric) \(.value)"' "$REPORT_DIR/sonar-measures.json"
echo "Fichiers les plus complexes (complexité cognitive, lignes, couverture) :"
jq -r '.components[:5][] | (.measures | map({(.metric): .value}) | add) as $m
  | "\($m.cognitive_complexity) \($m.ncloc) \($m.coverage // "-") \(.path)"' "$REPORT_DIR/sonar-files.json"
