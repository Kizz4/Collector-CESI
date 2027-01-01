# shellcheck shell=bash
# Fonctions communes aux scripts de la chaîne. À charger avec « source ».
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
# Où les scripts rangent leurs rapports.
REPORT_DIR="${REPORT_DIR:-$REPO_ROOT/reports}"
mkdir -p "$REPORT_DIR"
REPORT_DIR="$(cd "$REPORT_DIR" && pwd)"

fail() {
  echo "ERREUR : $*" >&2
  exit 1
}

# tool_image <nom> : l'image écrite dans .github/tools/Dockerfile.
tool_image() {
  local image
  image="$(sed -n "s/^FROM \(.*\) AS $1\$/\1/p" "$REPO_ROOT/.github/tools/Dockerfile")"
  [ -n "$image" ] || fail "image « $1 » absente de .github/tools/Dockerfile"
  echo "$image"
}

# Dossier de travail temporaire, effacé à la sortie du script.
make_work_dir() {
  WORK_DIR="$(mktemp -d)"
  trap 'rm -rf "$WORK_DIR"' EXIT
}

# export_worktree <dossier> : copie les fichiers du dépôt, commités ou non, sans ce que
# .gitignore écarte (node_modules, target...). Les scanners ne lisent que cette copie.
export_worktree() {
  mkdir -p "$1"
  git -C "$REPO_ROOT" ls-files -z --cached --others --exclude-standard |
    (cd "$REPO_ROOT" && while IFS= read -r -d '' file; do
      # Un fichier suivi mais effacé est encore listé.
      if [ -e "$file" ]; then printf '%s\0' "$file"; fi
    done | tar --null --files-from=- -cf -) |
    tar -xf - -C "$1"
}

# modules_of_type <maven|node> : un chemin de module par ligne.
modules_of_type() {
  bash "$REPO_ROOT/.github/scripts/detect-modules.sh" |
    jq -r --arg type "$1" '.[] | select(.type == $type) | .path'
}

# run_mvnw <module> <arguments de Maven>...
# Avec un JDK, ./mvnw tourne sur le poste (en CI, celui de setup-java). Sans javac, il tourne
# dans un conteneur JDK 21 : le dépôt entier y est monté, car les tests lisent contracts/, et le
# socket Docker au même chemin, pour Testcontainers.
run_mvnw() {
  local module="$1" host socket
  shift
  if [ -x "${JAVA_HOME:-}/bin/javac" ] || command -v javac >/dev/null; then
    (cd "$REPO_ROOT/$module" && ./mvnw -B --no-transfer-progress "$@")
    return
  fi
  host="${DOCKER_HOST:-$(docker context inspect -f '{{.Endpoints.docker.Host}}')}"
  socket="${host#unix://}"
  mkdir -p "$HOME/.m2"
  echo "Pas de javac : Maven tourne dans $(tool_image maven)."
  docker run --rm -m 3g --network host \
    -v "$REPO_ROOT:$REPO_ROOT:ro" -v "$REPO_ROOT/$module:$REPO_ROOT/$module" \
    -v "$HOME/.m2:/root/.m2" -v "$socket:$socket" \
    -e "DOCKER_HOST=unix://$socket" -e "TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=$socket" \
    -e TESTCONTAINERS_HOST_OVERRIDE=localhost -e MAVEN_OPTS=-Xmx768m \
    -w "$REPO_ROOT/$module" "$(tool_image maven)" ./mvnw -B --no-transfer-progress "$@"
}

# trivy_run <arguments de docker run>... -- <arguments de trivy>...
trivy_run() {
  local docker_args=()
  while [ "$1" != "--" ]; do
    docker_args+=("$1")
    shift
  done
  shift
  local cache="${TRIVY_CACHE_DIR:-$HOME/.cache/collector-trivy}"
  mkdir -p "$cache"
  docker run --rm -v "$cache:/root/.cache/trivy" "${docker_args[@]}" "$(tool_image trivy)" "$@"
}

# Ce qui fait échouer un scan : CRITICAL et HIGH qui ont un correctif.
# shellcheck disable=SC2034 # lue par les scripts qui chargent ce fichier
TRIVY_BLOCKING=(--severity 'CRITICAL,HIGH' --ignore-unfixed)
