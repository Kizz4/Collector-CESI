#!/usr/bin/env bash
# Attaque le filtre de coordonnées et le réencodeur de photos, sans cluster, dans un conteneur
# sans réseau. Les résultats servent à docs/remediation/security-audit.md.
# Les deux services doivent être construits avant : .github/scripts/build-and-test.sh <module> maven
# shellcheck source=../../.github/scripts/lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/../../.github/scripts/lib.sh"

catalog="$REPO_ROOT/services/catalog-service/target/classes"
moderation="$REPO_ROOT/services/moderation-service/target/classes"
for classes in "$catalog" "$moderation"; do
  [ -d "$classes" ] || fail "$classes absent : construire le service d'abord"
done

# probe <classe> <dossier de classes> : --network none et lecture seule, la sonde ne touche à rien.
probe() {
  echo "== $1"
  docker run --rm --network none --memory 1g --cpus 2 \
    -v "$REPO_ROOT/tests/security-probes:/probes:ro" -v "$2:/classes:ro" \
    "$(tool_image maven)" java -Xmx384m -Djava.awt.headless=true -cp /classes "/probes/$1.java"
}

probe ScreeningProbe "$moderation"
probe PhotoProbe "$catalog"
