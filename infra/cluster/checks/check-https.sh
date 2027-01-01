#!/usr/bin/env bash
# Vérifie l'entrée HTTPS : certificat signé par l'autorité locale, versions TLS, émetteur OIDC,
# chemins non publiés, en-têtes de sécurité, puis une vraie connexion (code + PKCE) d'un compte
# de démonstration. Aucun mot de passe ni jeton n'est affiché.
set -euo pipefail

cluster_dir="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=../cluster-settings.sh
source "$cluster_dir/cluster-settings.sh"
# shellcheck source=lib.sh
source "$cluster_dir/checks/lib.sh"
require_tools minikube curl openssl jq base64
require_ca

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
failures=0

check() {
  local label="$1" wanted="$2" found="$3" verdict=OK
  if [ "$wanted" != "$found" ]; then
    verdict=ECHEC
    failures=$((failures + 1))
  fi
  printf '%-5s %-38s attendu %s, obtenu %s\n' "$verdict" "$label" "$wanted" "$found"
}

status_of() {
  curl -s -o /dev/null -w '%{http_code}' --path-as-is --cacert "$ca" "$1"
}

# Rend la version négociée, ou « refusé ».
tls_version() {
  echo | openssl s_client -brief -connect "127.0.0.1:$HTTPS_PORT" -servername "$APP_HOST" \
    -CAfile "$ca" -verify_return_error "-$1" -cipher 'DEFAULT@SECLEVEL=0' 2>&1 |
    sed -n 's/^Protocol version: //p' | grep . || echo refusé
}

# Les en-têtes exigés (.github/tools/zap-baseline.conf) absents d'une réponse.
missing_headers() {
  local headers missing="" name
  headers="$(curl -s -D - -o /dev/null --cacert "$ca" "$1" | tr '[:upper:]' '[:lower:]')"
  for name in strict-transport-security x-content-type-options content-security-policy permissions-policy; do
    grep -q "^$name:" <<<"$headers" || missing="$missing $name"
  done
  # Anti-cadre : l'un ou l'autre.
  grep -q -e '^x-frame-options:' -e 'frame-ancestors' <<<"$headers" || missing="$missing anti-cadre"
  echo "${missing:- aucun}"
}

check "certificat vérifié par l'autorité" "Verification: OK" "$(echo |
  openssl s_client -brief -connect "127.0.0.1:$HTTPS_PORT" -servername "$APP_HOST" -CAfile "$ca" \
    -verify_hostname "$APP_HOST" -verify_return_error 2>&1 | grep '^Verification' || echo refusé)"
check "TLS 1.1" refusé "$(tls_version tls1_1)"
check "TLS 1.2" TLSv1.2 "$(tls_version tls1_2)"
check "TLS 1.3" TLSv1.3 "$(tls_version tls1_3)"

check "émetteur OIDC" "$realm" \
  "$(curl -sS --cacert "$ca" "$realm/.well-known/openid-configuration" | jq -r .issuer)"
check "HSTS" "max-age=31536000" \
  "$(curl -sSI --cacert "$ca" "$realm" | sed -n 's/^strict-transport-security: //Ip' | tr -d '\r')"
for path in /auth/admin /auth/admin/master/console/ /auth/metrics /auth/health /auth/realms/master \
  /auth/realms/collector/../../admin/; do
  check "non publié : $path" 403 "$(status_of "$PUBLIC_URL$path")"
done
for path in / /assets/absent.js /api/articles /api/me/articles /auth/realms/collector /auth/admin \
  /auth/resources/absent; do
  check "en-têtes manquants : $path" " aucun" "$(missing_headers "$PUBLIC_URL$path")"
done

# Connexion complète : page de connexion, mot de passe, code, jeton.
claims="$(access_token camille "$work" |
  jq -Rr 'split(".")[1] | gsub("-"; "+") | gsub("_"; "/")
          | . + ("=" * ((4 - length % 4) % 4)) | @base64d')"
check "jeton : émetteur" "$realm" "$(jq -r .iss <<<"$claims")"
check "jeton : audience" true "$(jq -r '[.aud] | flatten | index("catalog-service") != null' <<<"$claims")"
check "jeton : rôles de camille" "BUYER,SELLER" \
  "$(jq -r '[.realm_access.roles[] | select(. == "BUYER" or . == "SELLER" or . == "ADMIN")] | sort | join(",")' <<<"$claims")"
check "jeton : pseudonyme" camille "$(jq -r .preferred_username <<<"$claims")"
check "jeton : durée (s)" 300 "$(jq -r '.exp - .iat' <<<"$claims")"
check "mot de passe direct refusé" unauthorized_client "$(curl -sS --cacert "$ca" \
  "$realm/protocol/openid-connect/token" -d grant_type=password -d client_id=collector-web \
  -d username=camille -d password=faux | jq -r .error)"

[ "$failures" -eq 0 ] || fail "$failures contrôle(s) en échec."
echo "Entrée HTTPS conforme."
