#!/usr/bin/env bash
# Essaie 30 mauvais mots de passe sur le compte de démonstration « sacha », puis le bon.
# Un compte protégé refuse alors aussi le bon, et se débloque seul (collector-realm.json).
# Les essais restent sous la limite de débit de l'entrée : c'est Keycloak qui est éprouvé.
# Codes de sortie : 0 si le compte est protégé, 1 sinon.
set -euo pipefail

cluster_dir="$(cd "$(dirname "$0")/../../infra/cluster" && pwd)"
# shellcheck source=../../infra/cluster/cluster-settings.sh
source "$cluster_dir/cluster-settings.sh"
# shellcheck source=../../infra/cluster/checks/lib.sh
source "$cluster_dir/checks/lib.sh"
require_tools curl openssl base64
require_ca

account=sacha
attempts=30
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
challenge="$(pkce_challenge "$(openssl rand -hex 32)")"

started=$SECONDS
for ((attempt = 1; attempt <= attempts; attempt++)); do
  code="$(printf 'faux-%s' "$attempt" | authorization_code "$account" "$work" "$challenge")"
  [ -z "$code" ] || fail "Un mauvais mot de passe a été accepté."
  sleep 0.3
done
echo "$attempts mauvais mots de passe refusés en $((SECONDS - started)) s."

code="$(demo_password "$account" | authorization_code "$account" "$work" "$challenge")"
if [ -n "$code" ]; then
  fail "Le bon mot de passe est accepté juste après : rien n'arrête un essai en série."
fi
echo "Le bon mot de passe est refusé juste après : le compte est bloqué pour un temps."
