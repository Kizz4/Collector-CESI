#!/usr/bin/env bash
# Scan ZAP de base (passif) de l'application déployée.
# Variables : ZAP_TARGET (adresse), ZAP_NETWORK (réseau Docker du nœud Minikube).
# Échoue sur une règle en FAIL (tools/zap-baseline.conf) ou une erreur du scan ; les
# autres avertissements sont rapportés.
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

target="${ZAP_TARGET:-https://collector.localhost:30443}"
# Le conteneur rejoint le réseau du nœud Minikube, du même nom que le profil :
# 127.0.0.1 ne mène pas à l'hôte depuis un conteneur, en Docker rootless non plus.
network="${ZAP_NETWORK:-collector}"
host="${target#*://}"
host="${host%%[:/]*}"

node_ip="$(docker inspect -f "{{with index .NetworkSettings.Networks \"$network\"}}{{.IPAddress}}{{end}}" "$network")"
[ -n "$node_ip" ] || fail "adresse du nœud introuvable sur le réseau Docker « $network »"

make_work_dir
# ZAP tourne sous un autre utilisateur : il doit pouvoir écrire son rapport.
mkdir "$WORK_DIR/wrk"
chmod 755 "$WORK_DIR"
chmod 777 "$WORK_DIR/wrk"
cp "$REPO_ROOT/.github/tools/zap-baseline.conf" "$WORK_DIR/wrk/"
chmod 644 "$WORK_DIR/wrk/zap-baseline.conf"

status=0
docker run --rm --network "$network" --add-host "$host:$node_ip" -v "$WORK_DIR/wrk:/zap/wrk" \
  "$(tool_image zap)" zap-baseline.py -t "$target" -c zap-baseline.conf -I -r zap.html -J zap.json || status=$?
cp "$WORK_DIR"/wrk/zap.{html,json} "$REPORT_DIR/" || fail "ZAP n'a pas écrit son rapport"
exit "$status"
