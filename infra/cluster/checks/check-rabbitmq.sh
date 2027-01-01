#!/usr/bin/env bash
# Essai 3 : 20 messages publiés sans consommateur survivent au redémarrage du pod RabbitMQ, un
# message refusé arrive dans la file .dlq, un message en attente revient, et un compte ne lit pas
# la file d'un autre. Si moderation-service est installé, il est arrêté le temps de l'essai (il
# consommerait les messages), puis remis ; ses files sont alors gardées.
set -euo pipefail

checks_dir="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=../cluster-settings.sh
source "$checks_dir/../cluster-settings.sh"
require_tools minikube python3 base64

venv="$checks_dir/../.local/venv"
if [ ! -x "$venv/bin/python" ]; then
  python3 -m venv "$venv"
  "$venv/bin/pip" install --quiet pika==1.3.2
fi

k() {
  cluster_kubectl -n "$APP_NAMESPACE" "$@"
}

secret_password() {
  k get secret "$1" -o jsonpath='{.data.password}' | base64 -d
}
CATALOG_PASSWORD="$(secret_password catalog-rabbitmq)"
MODERATION_PASSWORD="$(secret_password moderation-rabbitmq)"
export CATALOG_PASSWORD MODERATION_PASSWORD
export RABBITMQ_PORT=35672

# Tunnel vers le broker, par l'API du cluster. Il meurt avec le pod : à rouvrir après chaque
# redémarrage. kubectl est lancé directement pour que $! soit bien son processus, et non celui
# de `minikube kubectl`.
forward_pid=""
close_tunnel() {
  if [ -n "$forward_pid" ]; then
    kill "$forward_pid" 2>/dev/null || true
    wait "$forward_pid" 2>/dev/null || true
    forward_pid=""
  fi
}

# Nombre de copies de moderation-service avant l'essai ; vide s'il n'est pas installé.
replicas="$(k get deployment moderation-service --ignore-not-found -o jsonpath='{.spec.replicas}')"

restore() {
  close_tunnel
  if [ -n "$replicas" ]; then
    # Le HPA, suspendu à zéro copie, reprend dès qu'il en reste une.
    k scale deployment moderation-service --replicas="$replicas" >/dev/null
    k rollout status deployment/moderation-service --timeout=300s >/dev/null
    echo "moderation-service remis à $replicas copie(s)."
  fi
}
trap restore EXIT

kubectl_binary="$HOME/.minikube/cache/linux/amd64/$KUBERNETES_VERSION/kubectl"
[ -x "$kubectl_binary" ] || kubectl_binary=kubectl

open_tunnel() {
  close_tunnel
  "$kubectl_binary" --context "$CLUSTER_PROFILE" -n "$APP_NAMESPACE" \
    port-forward pod/rabbitmq-0 "$RABBITMQ_PORT:5672" >/dev/null &
  forward_pid=$!
  for _ in $(seq 1 30); do
    if (exec 3<>"/dev/tcp/127.0.0.1/$RABBITMQ_PORT") 2>/dev/null; then
      return
    fi
    sleep 1
  done
  fail "Tunnel vers RabbitMQ non ouvert."
}

probe() {
  "$venv/bin/python" "$checks_dir/rabbitmq_probe.py" "$1"
}

if [ -n "$replicas" ]; then
  echo "Arrêt de moderation-service le temps de l'essai."
  k scale deployment moderation-service --replicas=0 >/dev/null
  k wait --for=delete pod -l app.kubernetes.io/name=moderation-service --timeout=120s >/dev/null
fi

open_tunnel
probe publish
close_tunnel

echo "Suppression du pod rabbitmq-0..."
k delete pod rabbitmq-0
k rollout status statefulset/rabbitmq --timeout=300s

open_tunnel
probe consume
probe dead-letter
probe retry
probe permissions
if [ -z "$replicas" ]; then
  probe cleanup
fi
