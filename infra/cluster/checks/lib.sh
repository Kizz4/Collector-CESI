# shellcheck shell=bash
# Connexion d'un compte de démonstration par le vrai parcours (code + PKCE), commune aux
# vérifications. À charger avec `source` après cluster-settings.sh. Ni mot de passe ni jeton
# n'est affiché.

ca="$(dirname "${BASH_SOURCE[0]}")/../.local/collector-ca.crt"
realm="$PUBLIC_URL/auth/realms/collector"

require_ca() {
  [ -s "$ca" ] || fail "$ca absent : lancer deploy.sh."
}

base64url() {
  base64 -w0 | tr '+/' '-_' | tr -d '='
}

redirect_uri="$PUBLIC_URL/connexion/retour"

# demo_password <compte> : l'admin a son propre mot de passe.
demo_password() {
  local secret=keycloak-demo-users
  [ "$1" != admin-collector ] || secret=keycloak-demo-admin
  cluster_kubectl -n "$APP_NAMESPACE" get secret "$secret" -o jsonpath='{.data.password}' |
    base64 -d
}

# authorization_code <compte> <dossier de travail> <défi PKCE> : ouvre la page de connexion et envoie
# le mot de passe lu sur l'entrée. Écrit le code, ou rien si la connexion est refusée.
authorization_code() {
  local user="$1" work="$2" challenge="$3" page action
  rm -f "$work/cookies"
  page="$(curl -sS --cacert "$ca" -c "$work/cookies" --get "$realm/protocol/openid-connect/auth" \
    --data-urlencode client_id=collector-web --data-urlencode "redirect_uri=$redirect_uri" \
    -d response_type=code -d scope=openid -d "code_challenge=$challenge" -d code_challenge_method=S256)"
  action="$(grep -o 'action="[^"]*"' <<<"$page" | head -1 | cut -d'"' -f2 | sed 's/&amp;/\&/g')"
  [ -n "$action" ] || fail "Formulaire de connexion introuvable."
  curl -sS --cacert "$ca" -b "$work/cookies" -o /dev/null -w '%{redirect_url}' \
    --data-urlencode "username=$user" --data-urlencode password@- "$action" |
    sed -n 's/.*[?&]code=\([^&]*\).*/\1/p'
}

pkce_challenge() {
  printf '%s' "$1" | openssl dgst -sha256 -binary | base64url
}

# access_token <compte> <dossier de travail> : écrit le jeton d'accès sur la sortie.
access_token() {
  local user="$1" work="$2" verifier code
  verifier="$(openssl rand -hex 32)"
  code="$(demo_password "$user" | authorization_code "$user" "$work" "$(pkce_challenge "$verifier")")"
  [ -n "$code" ] || fail "Aucun code rendu : connexion de $user refusée."
  curl -sS --cacert "$ca" "$realm/protocol/openid-connect/token" \
    -d grant_type=authorization_code -d client_id=collector-web --data-urlencode "code=$code" \
    --data-urlencode "redirect_uri=$redirect_uri" -d "code_verifier=$verifier" |
    jq -er .access_token
}
