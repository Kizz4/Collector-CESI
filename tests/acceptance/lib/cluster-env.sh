# shellcheck shell=bash
# Préparation commune aux essais sur le cluster (acceptation, jeu d'articles, charge, pannes).
# Chargé avec `source`, jamais lancé. L'appelant a déjà défini REPO_ROOT.

# shellcheck source=../../../infra/cluster/cluster-settings.sh
source "$REPO_ROOT/infra/cluster/cluster-settings.sh"

ACCEPTANCE_DIR="$REPO_ROOT/tests/acceptance"
CA_FILE="$REPO_ROOT/infra/cluster/.local/collector-ca.crt"

# secret_password <Secret> : le mot de passe qu'il garde.
secret_password() {
  cluster_kubectl -n "$APP_NAMESPACE" get secret "$1" -o 'jsonpath={.data.password}' | base64 -d
}

# Vérifie que le cluster répond, lit les mots de passe des comptes et exporte ce que lisent les essais.
load_cluster_env() {
  require_tools minikube node jq base64
  cluster_kubectl -n "$APP_NAMESPACE" get deployment catalog-service >/dev/null 2>&1 ||
    fail "Collector n'est pas déployé dans le cluster $CLUSTER_PROFILE : bash infra/cluster/deploy.sh"
  [ -s "$CA_FILE" ] || fail "Certificat de l'autorité absent ($CA_FILE) : bash infra/cluster/deploy.sh"
  # Jamais affiché : il passe par une variable d'environnement.
  DEMO_PASSWORD="$(secret_password keycloak-demo-users)"
  DEMO_ADMIN_PASSWORD="$(secret_password keycloak-demo-admin)"
  [ -n "$DEMO_PASSWORD" ] && [ -n "$DEMO_ADMIN_PASSWORD" ] || fail "Mot de passe des comptes illisible."
  export DEMO_PASSWORD DEMO_ADMIN_PASSWORD PUBLIC_URL CLUSTER_PROFILE APP_NAMESPACE
  # Node vérifie le certificat de l'entrée avec l'autorité du cluster.
  export NODE_EXTRA_CA_CERTS="$CA_FILE"
}

# Répare ce qu'un essai coupé a pu laisser arrêté : la base, le courtier, puis le contrôle.
restore_cluster() {
  local replicas minimum store
  for store in postgresql rabbitmq; do
    replicas="$(cluster_kubectl -n "$APP_NAMESPACE" get statefulset "$store" -o 'jsonpath={.spec.replicas}')"
    if [ "$replicas" = 0 ]; then
      echo "Remise en route de $store."
      cluster_kubectl -n "$APP_NAMESPACE" scale "statefulset/$store" --replicas=1 >/dev/null
      cluster_kubectl -n "$APP_NAMESPACE" rollout status "statefulset/$store" --timeout=300s >/dev/null
    fi
  done
  replicas="$(cluster_kubectl -n "$APP_NAMESPACE" get deployment moderation-service -o 'jsonpath={.spec.replicas}')"
  if [ "$replicas" = 0 ]; then
    echo "Remise en route du contrôle."
    minimum="$(cluster_kubectl -n "$APP_NAMESPACE" get hpa moderation-service -o 'jsonpath={.spec.minReplicas}')"
    cluster_kubectl -n "$APP_NAMESPACE" scale deployment/moderation-service --replicas="${minimum:-1}" >/dev/null
    cluster_kubectl -n "$APP_NAMESPACE" rollout status deployment/moderation-service --timeout=300s >/dev/null
  fi
}

# db_value <requête SQL> : la valeur rendue par PostgreSQL.
db_value() {
  # shellcheck disable=SC2016 # les variables sont celles du pod
  cluster_kubectl -n "$APP_NAMESPACE" exec -i postgresql-0 -- \
    sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tA -v ON_ERROR_STOP=1' <<<"$1"
}

# Installe les dépendances figées du projet d'acceptation (et le navigateur avec « browser »).
install_acceptance() {
  require_tools npm npx
  (cd "$ACCEPTANCE_DIR" && npm ci --ignore-scripts --no-audit --no-fund >/dev/null)
  if [ "${1:-}" = browser ]; then
    # En CI, Playwright installe aussi les bibliothèques du système (droits sans mot de passe).
    (cd "$ACCEPTANCE_DIR" && npx playwright install ${CI:+--with-deps} chromium >/dev/null)
  fi
}
