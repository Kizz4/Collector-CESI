#!/usr/bin/env bash
# Prouve la supervision : les alertes passent leurs cas d'essai (promtool), toutes les cibles sont
# lues, et chaque requête du tableau de bord rend des données. Les données viennent de quelques
# dépôts : lancer check-application.sh avant (--seed le fait).
# Usage : check-monitoring.sh [--seed]
set -euo pipefail

cluster_dir="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=../cluster-settings.sh
source "$cluster_dir/cluster-settings.sh"
# shellcheck source=lib.sh
source "$cluster_dir/checks/lib.sh"
require_tools minikube docker jq curl openssl base64 python3

chart="$cluster_dir/../charts/monitoring"
failures=0

echo "== Cas d'essai des alertes"
docker run --rm -v "$chart/files:/rules:ro" -w /rules --entrypoint promtool \
  "$(awk '/^prometheus:/ { found = 1 } found && $1 == "image:" { print $2; exit }' "$chart/values.yaml")" \
  test rules alerts-test.yml

# Trois dépôts de camille, un par issue du contrôle : en ligne, refusé, à vérifier.
seed() {
  local work token description price
  work="$(mktemp -d)"
  trap 'rm -rf "$work"' RETURN
  require_ca
  python3 -I "$cluster_dir/checks/draw_photo.py" "$work/front.png" 60
  python3 -I "$cluster_dir/checks/draw_photo.py" "$work/back.png" 180
  token="$(access_token camille "$work")"
  printf 'Authorization: Bearer %s\n' "$token" >"$work/authorization"
  local good="Figurine de collection en très bon état, dans sa boîte d'origine, jamais exposée."
  for article in "45|$good" "45|Écrivez-moi à vendeur@example.com pour un meilleur prix sur cette figurine." "900|$good"; do
    price="${article%%|*}"
    description="${article#*|}"
    jq -n --arg description "$description" --argjson price "$price" \
      '{title: "Figurine de supervision", description: $description,
        categoryCode: "FIGURINE", price: $price, shippingCost: 5}' >"$work/article.json"
    curl -sSf --cacert "$ca" -H "@$work/authorization" -o /dev/null \
      -F "article=<$work/article.json;type=application/json" \
      -F "photos=@$work/front.png;type=image/png" -F "photos=@$work/back.png;type=image/png" \
      "$PUBLIC_URL/api/articles"
    curl -sSf --cacert "$ca" -o /dev/null "$PUBLIC_URL/api/articles"
  done
}

if [ "${1:-}" = --seed ]; then
  echo "== Quelques dépôts"
  seed
  # Deux lectures de Prometheus, pour que les taux aient au moins deux points.
  sleep 35
fi

# api <chemin et paramètres> : interroge Prometheus depuis son propre pod.
api() {
  cluster_kubectl -n "$APP_NAMESPACE" exec deploy/prometheus -- wget -qO- "http://127.0.0.1:9090$1"
}

echo "== Cibles"
targets="$(api /api/v1/targets)"
jq -r '.data.activeTargets[] | "\(.health)  \(.labels.job)  \(.labels.pod)  \(.scrapeUrl)  \(.lastError)"' <<<"$targets" | sort -k2
for component in catalog-service moderation-service rabbitmq keycloak traefik; do
  up="$(jq --arg app "$component" '[.data.activeTargets[] | select(.labels.app == $app and .health == "up")] | length' <<<"$targets")"
  if [ "$up" -eq 0 ]; then
    echo "ECHEC aucune cible lue pour $component"
    failures=$((failures + 1))
  fi
done
down="$(jq '[.data.activeTargets[] | select(.health != "up")] | length' <<<"$targets")"
[ "$down" -eq 0 ] || failures=$((failures + down))

echo "== Requêtes du tableau de bord"
# $__range est la variable de Grafana : la durée affichée, 30 minutes par défaut.
while IFS=$'\t' read -r title expression; do
  expression="${expression//\$__range/30m}"
  result="$(api "/api/v1/query?query=$(jq -rn --arg q "$expression" '$q | @uri')")"
  series="$(jq '[.data.result[] | select(.value[1] != "NaN")] | length' <<<"$result")"
  verdict=OK
  if [ "$series" -eq 0 ]; then
    verdict=ECHEC
    failures=$((failures + 1))
  fi
  printf '%-5s %-55s %s série(s) : %s\n' "$verdict" "$title" "$series" \
    "$(jq -r '[.data.result[].value[1] | tonumber? | . * 1000 | round / 1000] | .[0:6] | join(" ")' <<<"$result")"
done < <(jq -r '.panels[] | .title as $title | .targets[] | [$title, .expr] | @tsv' "$chart/files/dashboard-collector.json" |
  sed 's/\\\\/\\/g')

echo "== Alertes en cours"
api /api/v1/alerts | jq -r '.data.alerts[] | "\(.state) \(.labels.alertname) \(.labels.app // .labels.queue // "")"'

[ "$failures" -eq 0 ] || fail "$failures contrôle(s) en échec."
echo "Supervision conforme."
