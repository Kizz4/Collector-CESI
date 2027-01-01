#!/usr/bin/env bash
# Un inconnu sans compte envoie 50 dépôts par seconde depuis une autre adresse : un vendeur
# peut-il encore déposer ? Rien n'est enregistré : l'inconnu reçoit 401 ou 429, et le vendeur
# envoie un dépôt vide, que l'API refuse par 400 quand l'entrée le laisse passer.
# Codes de sortie : 0 si aucun dépôt du vendeur n'est bloqué (429), 1 sinon.
set -euo pipefail

repo="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck source=../../infra/cluster/cluster-settings.sh
source "$repo/infra/cluster/cluster-settings.sh"
# shellcheck source=../../infra/cluster/checks/lib.sh
source "$repo/infra/cluster/checks/lib.sh"
require_tools curl docker jq openssl base64 minikube
require_ca

attempts=10
k6_image=grafana/k6:2.4.0
work="$(mktemp -d)"
flood="flood-deposits-$$"
trap 'docker rm -f "$flood" >/dev/null 2>&1 || true; rm -rf "$work"' EXIT
token="$(access_token camille "$work")"

# Sur le réseau Docker du cluster, l'inconnu a sa propre adresse, différente de celle du poste.
docker run -d --name "$flood" --network "$CLUSTER_PROFILE" --memory 512m \
  -e PUBLIC_URL="$PUBLIC_URL" -e NODE_IP="$(minikube -p "$CLUSTER_PROFILE" ip)" \
  --entrypoint sh "$k6_image" -c 'cat >/tmp/flood.js <<EOF
import http from "k6/http"
const port = __ENV.PUBLIC_URL.split(":").pop()
const host = __ENV.PUBLIC_URL.split("/")[2]
export const options = {
  hosts: { [host]: __ENV.NODE_IP + ":" + port },
  insecureSkipTLSVerify: true,
  scenarios: { flood: { executor: "constant-arrival-rate", rate: 50, timeUnit: "1s", duration: "20s", preAllocatedVUs: 50 } },
}
export default () => http.post(__ENV.PUBLIC_URL + "/api/articles", {})
EOF
k6 run --quiet /tmp/flood.js' >/dev/null
sleep 5

answers=""
for ((attempt = 1; attempt <= attempts; attempt++)); do
  answers+="$(curl -sS --cacert "$ca" -o /dev/null -w '%{http_code}' -X POST \
    -H @- -F title= "$PUBLIC_URL/api/articles" <<<"Authorization: Bearer $token") "
  sleep 1
done
echo "Réponses au vendeur pendant l'envoi massif : $answers"

blocked="$(tr " " "\n" <<<"$answers" | grep -c 429 || true)"
[ "$blocked" -eq 0 ] || fail "$blocked dépôts du vendeur sur $attempts sont bloqués par l'envoi d'un autre."
echo "L'envoi massif d'une adresse ne gêne pas un vendeur venu d'une autre."
