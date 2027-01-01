#!/usr/bin/env bash
# Cherche des secrets avec Gitleaks : dans l'historique Git, puis dans les fichiers
# du dossier de travail, commités ou non.
# Avec --staged (hook pre-commit), ne lit que ce qui va être commité.
# Variable : GITLEAKS_LOG_OPTS, les commits à lire (HEAD par défaut, --all pour tout).
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
make_work_dir

image="$(tool_image gitleaks)"

if [ "${1:-}" = --staged ]; then
  # Même chemin dans le conteneur : pendant un commit partiel, git désigne un index temporaire.
  docker run --rm --network none -v "$REPO_ROOT:$REPO_ROOT:ro" -w "$REPO_ROOT" \
    ${GIT_INDEX_FILE:+-e "GIT_INDEX_FILE=$GIT_INDEX_FILE"} "$image" \
    git --pre-commit --staged --redact --verbose --no-banner --no-color "$REPO_ROOT" \
    2>&1 | tee "$WORK_DIR/staged.log"
  if grep -qE '^[^ ]+ ERR ' "$WORK_DIR/staged.log"; then
    fail "Gitleaks n'a pas pu lire les fichiers à commiter"
  fi
  exit 0
fi

if git -C "$REPO_ROOT" rev-parse --verify --quiet HEAD >/dev/null; then
  echo "== Historique Git"
  docker run --rm --network none -v "$REPO_ROOT:/repo:ro" "$image" \
    git --log-opts="${GITLEAKS_LOG_OPTS:-HEAD}" --redact --verbose --no-banner --no-color /repo \
    2>&1 | tee "$WORK_DIR/history.log"
  # Gitleaks 8.30 finit au vert quand git échoue : des commits non lus ne sont pas propres.
  if grep -qE '^[^ ]+ ERR ' "$WORK_DIR/history.log"; then
    fail "Gitleaks n'a pas pu lire tous les commits"
  fi
else
  echo "Aucun commit : pas d'historique à lire."
fi

echo "== Fichiers du dossier de travail"
export_worktree "$WORK_DIR/src"
docker run --rm --network none -v "$WORK_DIR/src:/src:ro" "$image" \
  dir --redact --verbose --no-banner --no-color /src
