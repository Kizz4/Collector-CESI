#!/usr/bin/env bash
# Construit et teste un module.
# Usage : build-and-test.sh <chemin> <maven|node>
# Sans javac sur le poste, un module Maven est construit dans un conteneur (lib.sh).
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

[ $# -eq 2 ] || { echo "Usage : $0 <chemin> <maven|node>" >&2; exit 2; }

# Un test désactivé laisserait la chaîne verte : il l'arrête (docs/process/test-strategy.md, §4).
# refuse_skipped_tests <rapports JUnit...>
refuse_skipped_tests() {
  local skipped
  skipped="$(grep -lE '<skipped' "$@" || true)"
  if [ -n "$skipped" ]; then
    printf 'Tests ignorés dans :\n%s\n' "$skipped" >&2
    exit 1
  fi
}

case "$2" in
  maven)
    # verify : tests, seuils de couverture JaCoCo et analyse SpotBugs, réglés dans le pom.xml.
    run_mvnw "$1" verify
    refuse_skipped_tests "$REPO_ROOT/$1"/target/surefire-reports/TEST-*.xml
    ;;
  node)
    cd "$REPO_ROOT/$1"
    # --ignore-scripts : aucun script d'installation d'une dépendance n'est lancé.
    npm ci --ignore-scripts
    npm run lint
    npm test
    refuse_skipped_tests test-results/*.xml
    npm run build
    ;;
  *)
    echo "Type de module inconnu : $2" >&2
    exit 2
    ;;
esac
