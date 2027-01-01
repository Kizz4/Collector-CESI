#!/usr/bin/env bash
# Parcours de bout en bout par l'adresse publique : dépôt d'un article avec 2 photos, verdict du
# contrôle, catalogue sans compte, puis les refus (401, 403, 413, 429). Les critères du backlog
# sont joués par tests/acceptance ; ce script prouve que la plateforme les porte.
set -euo pipefail

cluster_dir="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=../cluster-settings.sh
source "$cluster_dir/cluster-settings.sh"
# shellcheck source=lib.sh
source "$cluster_dir/checks/lib.sh"
require_tools minikube curl openssl jq base64 python3
require_ca

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
failures=0
api="$PUBLIC_URL/api"

check() {
  local label="$1" wanted="$2" found="$3" verdict=OK
  if [ "$wanted" != "$found" ]; then
    verdict=ECHEC
    failures=$((failures + 1))
  fi
  printf '%-5s %-48s attendu %s, obtenu %s\n' "$verdict" "$label" "$wanted" "$found"
}

# api_status <jeton ou vide> <options de curl>... : code HTTP ; le corps va dans $work/body.
api_status() {
  local token="$1"
  shift
  local authorization=()
  # Par un fichier : le jeton ne paraît pas dans la liste des processus.
  if [ -n "$token" ]; then
    printf 'Authorization: Bearer %s\n' "$token" >"$work/authorization"
    authorization=(-H "@$work/authorization")
  fi
  curl -s --cacert "$ca" -o "$work/body" -w '%{http_code}' "${authorization[@]}" "$@"
}

python3 -I "$cluster_dir/checks/draw_photo.py" "$work/front.png" 40
python3 -I "$cluster_dir/checks/draw_photo.py" "$work/back.png" 200
cat >"$work/article.json" <<'EOF'
{"title": "Figurine de vérification",
 "description": "Figurine de collection en très bon état, dans sa boîte d'origine, jamais exposée.",
 "categoryCode": "FIGURINE", "price": 45.00, "shippingCost": 6.50}
EOF
form=(-F "article=<$work/article.json;type=application/json"
  -F "photos=@$work/front.png;type=image/png" -F "photos=@$work/back.png;type=image/png")

camille="$(access_token camille "$work")"
sacha="$(access_token sacha "$work")"

check "dépôt par camille" 201 "$(api_status "$camille" "${form[@]}" "$api/articles")"
article_id="$(jq -r .id "$work/body")"
check "état au dépôt" PENDING_SCREENING "$(jq -r .status "$work/body")"

start=$SECONDS
status=PENDING_SCREENING
while [ "$status" = PENDING_SCREENING ] && [ $((SECONDS - start)) -lt 30 ]; do
  sleep 1
  api_status "$camille" "$api/me/articles/$article_id" >/dev/null
  status="$(jq -r .status "$work/body")"
done
check "verdict du contrôle (en $((SECONDS - start)) s)" ONLINE "$status"

check "fiche sans compte" 200 "$(api_status "" "$api/articles/$article_id")"
photo_url="$(jq -r '.photoUrls[0] // .photos[0].url // empty' "$work/body")"
check "présent au catalogue sans compte" true \
  "$(api_status "" "$api/articles?size=50" >/dev/null &&
    jq --arg id "$article_id" 'any(.items[]; .id == $id)' "$work/body")"
[ -n "$photo_url" ] || photo_url="$(jq -r --arg id "$article_id" '.items[] | select(.id == $id) | .coverPhotoUrl' "$work/body")"
check "photo sans compte, réencodée" "200 image/jpeg" \
  "$(curl -s --cacert "$ca" -o /dev/null -w '%{http_code} %{content_type}' "$PUBLIC_URL$photo_url")"

check "dépôt sans jeton" 401 "$(api_status "" "${form[@]}" "$api/articles")"
check "dépôt par sacha (acheteur seul)" 403 "$(api_status "$sacha" "${form[@]}" "$api/articles")"

# 33 Mio, au-dessus des 32 Mio admis à l'entrée.
head -c $((33 * 1024 * 1024)) /dev/zero >"$work/too-big"
check "corps de 33 Mio" 413 \
  "$(api_status "$camille" -F "photos=@$work/too-big;type=image/png" "$api/articles")"

# Rafale d'écritures sans jeton : les premières passent la limite (401), les suivantes non (429).
burst="$(seq 60 | xargs -P 30 -I{} curl -s --cacert "$ca" -o /dev/null -w '%{http_code}\n' \
  -X POST "$api/articles" | sort | uniq -c | awk '{ printf "%s x %s ; ", $1, $2 }')"
check "rafale de 60 écritures : des 429" oui "$(grep -q ' x 429' <<<"$burst" && echo oui || echo non)"
echo "      répartition : $burst"
check "lecture juste après, non limitée" 200 "$(api_status "" "$api/articles")"

[ "$failures" -eq 0 ] || fail "$failures contrôle(s) en échec."
echo "Application conforme."
