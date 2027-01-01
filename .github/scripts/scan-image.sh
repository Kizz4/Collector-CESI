#!/usr/bin/env bash
# Scan Trivy d'une image présente dans Docker, et sa liste de composants (SBOM CycloneDX).
# Usage : scan-image.sh <image> <nom> [maven|node]
# Avec « maven », le script échoue si Trivy ne voit aucun JAR dans l'image.
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

[ $# -ge 2 ] || fail "usage : $0 <image> <nom> [maven|node]"
image="$1"
name="$2"
type="${3:-}"
make_work_dir

# L'image passe par une archive : le scanner n'a pas accès au démon Docker.
docker save -o "$WORK_DIR/image.tar" "$image"

trivy_image() {
  trivy_run -v "$WORK_DIR/image.tar:/image.tar:ro" -- image --quiet --input /image.tar "$@"
}

echo "== Failles de $image"
trivy_image --format json --list-all-pkgs "${TRIVY_BLOCKING[@]}" >"$REPORT_DIR/trivy-image-$name.json"
packages="$(jq '[.Results[]? | .Packages[]?] | length' "$REPORT_DIR/trivy-image-$name.json")"
jars="$(jq '[.Results[]? | select(.Type == "jar") | .Packages[]?] | length' "$REPORT_DIR/trivy-image-$name.json")"
echo "Paquets lus : $packages, dont JAR : $jars"
[ "$packages" -gt 0 ] || fail "Trivy n'a lu aucun paquet dans $image"
[ "$type" != maven ] || [ "$jars" -gt 1 ] || fail "Trivy n'a lu aucune dépendance Java dans $image"

echo "== SBOM"
trivy_image --format cyclonedx >"$REPORT_DIR/sbom-$name.cdx.json"

trivy_run -v "$REPORT_DIR:/reports:ro" -- \
  convert --quiet --format table --exit-code 1 "/reports/trivy-image-$name.json"
