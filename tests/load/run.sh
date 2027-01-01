#!/usr/bin/env bash
# Joue le pic sur le catalogue déployé dans le cluster « collector », avec k6 en conteneur.
#
#   bash tests/load/run.sh [--short]
#
# Essai complet : seuils NF1 bloquants, le HPA du catalogue doit monter puis redescendre.
# --short : une minute à faible débit, pour la CD ; ni le temps de réponse ni les copies ne bloquent.
# Dans les deux cas, chaque dépôt accepté doit recevoir un verdict.
#
# Réglages : PEAK_VISITS_PER_SECOND (débit du pic), DEPOSITS_PER_SECOND.
# Résultats dans tests/load/results/ : summary.json, summary.md, replicas.csv.
# Codes de sortie : 0, ou 1 quand un seuil, la montée en charge ou un verdict manque.
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck source=../acceptance/lib/cluster-env.sh
source "$REPO_ROOT/tests/acceptance/lib/cluster-env.sh"

K6_IMAGE=grafana/k6:2.4.0
K6_CONTAINER="collector-load-$$"
# Assez pour que k6 ne fausse pas les temps ; le cluster a ses propres CPU.
K6_CPUS="${K6_CPUS:-2}"
K6_MEMORY="${K6_MEMORY:-1g}"
PEAK_VISITS_PER_SECOND="${PEAK_VISITS_PER_SECOND:-80}"
DEPOSITS_PER_SECOND="${DEPOSITS_PER_SECOND:-0.5}"
SAMPLE_SECONDS=5
# Le HPA attend 5 minutes de calme avant de retirer des copies (réglage par défaut).
SCALE_DOWN_TIMEOUT_SECONDS=600
VERDICT_TIMEOUT_SECONDS=180

results_dir="$REPO_ROOT/tests/load/results"
replicas_file="$results_dir/replicas.csv"
sampler_pid=""

kube() {
  cluster_kubectl -n "$APP_NAMESPACE" "$@"
}

cleanup() {
  [ -z "$sampler_pid" ] || kill "$sampler_pid" 2>/dev/null || true
  docker rm --force "$K6_CONTAINER" >/dev/null 2>&1 || true
}

# Une ligne : heure, secondes, copies prêtes et voulues, processeur du catalogue, copies du contrôle.
sample() {
  local hpa copies cpu
  hpa="$(kube get hpa -o json)" || return 0
  # Lues sur le déploiement : le HPA ne met son propre compte à jour qu'au relevé suivant.
  copies="$(ready_copies)" || return 0
  cpu="$(kube top pods -l app.kubernetes.io/name=catalog-service --no-headers 2>/dev/null |
    awk '{ sub(/m$/, "", $2); total += $2 } END { print total + 0 }')" || cpu=0
  jq -r --arg time "$(date -u +%Y-%m-%dT%H:%M:%SZ)" --arg elapsed "$SECONDS" --arg copies "$copies" --arg cpu "$cpu" '
    (.items | map({key: .metadata.name, value: .status}) | from_entries) as $hpa
    | $hpa["catalog-service"] as $catalog
    | [$time, $elapsed, $copies, $catalog.desiredReplicas,
       ($catalog.currentMetrics[0].resource.current.averageUtilization // ""), $cpu,
       $hpa["moderation-service"].currentReplicas] | join(",")' <<<"$hpa" >>"$replicas_file"
}

keep_sampling() {
  while true; do
    sample || true
    sleep "$SAMPLE_SECONDS"
  done
}

ready_copies() {
  kube get deployment catalog-service -o 'jsonpath={.status.readyReplicas}'
}

mode=full
case "$*" in
  "") ;;
  --short) mode=short ;;
  *) fail "Usage : bash tests/load/run.sh [--short]" ;;
esac

load_cluster_env
require_tools docker awk
min_replicas="$(kube get hpa catalog-service -o 'jsonpath={.spec.minReplicas}')"
if [ "$mode" = full ] && [ "$(ready_copies)" -gt "$min_replicas" ]; then
  fail "catalog-service a déjà plus de $min_replicas copies : attendre le calme avant un essai complet."
fi
docker image inspect "$K6_IMAGE" >/dev/null 2>&1 || docker pull --quiet "$K6_IMAGE"
node_ip="$(minikube ip -p "$CLUSTER_PROFILE")"
[ -n "$node_ip" ] || fail "Adresse du nœud introuvable."

# Des lettres seulement : un titre à chiffres pourrait passer pour un téléphone.
run_id="$(LC_ALL=C tr -dc '[:lower:]' </dev/urandom | head -c 8 || true)"
mkdir -p "$results_dir"
rm -f "$results_dir/summary.json" "$results_dir/summary.md" "$results_dir/k6-summary.json" "$replicas_file"
echo "time,elapsed_s,catalog_replicas,catalog_desired,catalog_cpu_percent,catalog_cpu_millicores,moderation_replicas" >"$replicas_file"
trap cleanup EXIT
trap 'exit 130' INT TERM HUP
started_at="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
sample
keep_sampling &
sampler_pid=$!

echo "== Charge ($mode, pic de $PEAK_VISITS_PER_SECOND visites/s, $DEPOSITS_PER_SECOND dépôt/s)"
# Le conteneur rejoint le réseau du nœud : la même adresse que partout, sans tunnel. Le certificat
# de l'autorité du cluster est vérifié.
k6_status=0
DEMO_PASSWORD="$DEMO_PASSWORD" docker run --rm --interactive --name "$K6_CONTAINER" \
  --network "$CLUSTER_PROFILE" --add-host "$APP_HOST:$node_ip" \
  --cpus "$K6_CPUS" --memory "$K6_MEMORY" \
  --volume "$CA_FILE:/etc/collector-ca.crt:ro" --env SSL_CERT_FILE=/etc/collector-ca.crt \
  --env PUBLIC_URL --env DEMO_PASSWORD --env MODE="$mode" --env RUN_ID="$run_id" \
  --env PEAK_VISITS_PER_SECOND="$PEAK_VISITS_PER_SECOND" --env DEPOSITS_PER_SECOND="$DEPOSITS_PER_SECOND" \
  "$K6_IMAGE" run --quiet --no-usage-report - <"$REPO_ROOT/tests/load/catalog-peak.js" \
  >"$results_dir/k6-summary.json" || k6_status=$?
jq -e .metrics "$results_dir/k6-summary.json" >/dev/null 2>&1 ||
  fail "k6 n'a pas écrit son résumé (code $k6_status)."

echo "== Verdicts des dépôts"
like="title like 'Charge $run_id %'"
deadline=$((SECONDS + VERDICT_TIMEOUT_SECONDS))
until pending="$(db_value "select count(*) from article where $like and status = 'PENDING_SCREENING'")" &&
  [ "$pending" = 0 ] || [ "$SECONDS" -ge "$deadline" ]; do
  sleep 3
done
stored="$(db_value "select count(*) from article where $like")"
accepted="$(jq -r '.metrics.accepted_deposits.count // 0' "$results_dir/k6-summary.json")"
# Comptés, puis effacés : la vitrine reste montrable. Un dépôt sans verdict reste, pour l'enquête.
db_value "delete from article where $like and status <> 'PENDING_SCREENING'" >/dev/null

if [ "$mode" = full ]; then
  echo "== Attente du retour à $min_replicas copies ($SCALE_DOWN_TIMEOUT_SECONDS s au plus)"
  deadline=$((SECONDS + SCALE_DOWN_TIMEOUT_SECONDS))
  until [ "$(ready_copies)" -le "$min_replicas" ] || [ "$SECONDS" -ge "$deadline" ]; do
    sleep "$SAMPLE_SECONDS"
  done
fi
sample
kill "$sampler_pid" 2>/dev/null || true
sampler_pid=""

read -r first_copies peak_copies last_copies <<<"$(awk -F, '
  NR == 2 { first = $3 }
  NR > 1 { if ($3 + 0 > peak) peak = $3 + 0; last = $3 }
  END { print first, peak, last }' "$replicas_file")"

thresholds_ok=false
[ "$k6_status" -eq 0 ] && thresholds_ok=true
verdicts_ok=false
# Aucun perdu : tout dépôt accepté est en base (une réponse perdue peut en ajouter) et a son verdict.
[ "$accepted" -gt 0 ] && [ "$stored" -ge "$accepted" ] && [ "$pending" = 0 ] && verdicts_ok=true
scaling_ok=null
if [ "$mode" = full ]; then
  scaling_ok=false
  [ "$peak_copies" -gt "$min_replicas" ] && [ "$last_copies" -le "$min_replicas" ] && scaling_ok=true
fi

jq -n --slurpfile k6 "$results_dir/k6-summary.json" \
  --arg date "$started_at" --arg mode "$mode" \
  --arg machine "$(uname -sr), $(nproc) CPU, $(awk '/MemTotal/ { printf "%d Gio", $2 / 1048576 }' /proc/meminfo)" \
  --arg cluster "$CLUSTER_CPUS CPU, $CLUSTER_MEMORY_MIB Mio" --arg image "$K6_IMAGE" \
  --argjson peak "$PEAK_VISITS_PER_SECOND" --argjson deposits "$DEPOSITS_PER_SECOND" \
  --argjson hpa "$(kube get hpa catalog-service -o json | jq '.spec')" \
  --argjson accepted "$accepted" --argjson stored "$stored" --argjson pending "$pending" \
  --argjson first "$first_copies" --argjson max "$peak_copies" --argjson last "$last_copies" \
  --argjson thresholds_ok "$thresholds_ok" --argjson verdicts_ok "$verdicts_ok" --argjson scaling_ok "$scaling_ok" '
  {date: $date, mode: $mode, machine: $machine,
   configuration: {cluster: $cluster, k6Image: $image, peakVisitsPerSecond: $peak,
                   depositsPerSecond: $deposits, catalogHpa: $hpa},
   replicas: {start: $first, peak: $max, end: $last},
   deposits: {accepted: $accepted, stored: $stored, withoutVerdict: $pending},
   passed: {thresholds: $thresholds_ok, verdicts: $verdicts_ok, scaling: $scaling_ok},
   k6: $k6[0]}' >"$results_dir/summary.json"
rm -f "$results_dir/k6-summary.json"

jq -r '
  def ms: . | round | tostring + " ms";
  def failures: "\(.passes) sur \(.passes + .fails)";
  def word: if . == null then "non jugé" elif . then "réussi" else "ÉCHOUÉ" end;
  .k6.metrics as $m
  | $m["http_req_duration{kind:visitor}"] as $visit
  | $m["http_req_duration{kind:seller}"] as $sell
  | "# Essai de charge (\(.mode))", "",
    "Date : \(.date). Machine : \(.machine).",
    "Cluster : \(.configuration.cluster). Pic : \(.configuration.peakVisitsPerSecond) visites/s, \(.configuration.depositsPerSecond) dépôt/s. \(.configuration.k6Image).",
    "HPA du catalogue : \(.configuration.catalogHpa.minReplicas) à \(.configuration.catalogHpa.maxReplicas) copies, CPU \(.configuration.catalogHpa.metrics[0].resource.target.averageUtilization) %.", "",
    "| Mesure | Visiteurs | Dépôts |", "|---|---|---|",
    "| Temps médian | \($visit.med | ms) | \($sell.med | ms) |",
    "| Temps p95 | \($visit["p(95)"] | ms) | \($sell["p(95)"] | ms) |",
    "| Temps p99 | \($visit["p(99)"] | ms) | \($sell["p(99)"] | ms) |",
    "| Requêtes en échec | \($m["http_req_failed{kind:visitor}"] | failures) | \($m["http_req_failed{kind:seller}"] | failures) |", "",
    "Requêtes au total : \($m.http_reqs.count), soit \($m.http_reqs.rate | round) par seconde. Visites non parties, aucun utilisateur libre : \($m.dropped_iterations.count // 0).",
    "Copies du catalogue : \(.replicas.start) au départ, \(.replicas.peak) au plus, \(.replicas.end) à la fin (courbe : replicas.csv).",
    "Dépôts : \(.deposits.accepted) acceptés, \(.deposits.stored) en base, \(.deposits.withoutVerdict) sans verdict.", "",
    "| Critère | Résultat |", "|---|---|",
    "| Seuils k6 (NF1 en essai complet) | \(.passed.thresholds | word) |",
    "| Aucun dépôt perdu | \(.passed.verdicts | word) |",
    "| Montée puis descente des copies | \(.passed.scaling | word) |"
' "$results_dir/summary.json" >"$results_dir/summary.md"
cat "$results_dir/summary.md"

[ "$thresholds_ok" = true ] && [ "$verdicts_ok" = true ] && [ "$scaling_ok" != false ] || {
  echo "Essai de charge au rouge (code de k6 : $k6_status)." >&2
  exit 1
}
echo "Essai de charge au vert."
