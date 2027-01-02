# Cluster et déploiement

Installe Collector.shop dans un cluster Minikube nommé `collector`. Adresse unique :
`https://collector.localhost:30443`.

## Prérequis

Minikube 1.39.0, Docker, Helm 4.3.3, `jq`, `openssl`, `curl`, et 8 Gio de mémoire libre.
`python3` pour l'essai de RabbitMQ.

## Utilisation

Depuis la racine du dépôt :

```bash
bash infra/cluster/start-cluster.sh   # crée ou redémarre le cluster
bash infra/cluster/deploy.sh          # installe ou met à jour ; se rejoue sans rien casser
```

Sur une machine plus petite : `COLLECTOR_CPUS=2 COLLECTOR_MEMORY_MIB=5120 bash infra/cluster/start-cluster.sh`.

`deploy.sh` installe dans l'ordre : Gateway API, Traefik, cert-manager et l'autorité locale, Secrets,
données (`infra/charts/data`), application (`infra/charts/collector`), puis la supervision
(`infra/charts/monitoring`).

Les applications (`catalog-service`, `moderation-service`, `web`) ne sont activées que si leurs trois
images `collector/<nom>:dev` sont dans le cluster :

```bash
bash .github/scripts/build-image.sh services/catalog-service collector/catalog-service:dev
bash .github/scripts/build-image.sh services/moderation-service collector/moderation-service:dev
bash .github/scripts/build-image.sh apps/web collector/web:dev
bash .github/scripts/load-images.sh
bash infra/cluster/deploy.sh
```

Après avoir rechargé une image, relancer `deploy.sh` suffit : ses pods sont remplacés, sans coupure.

Pour revenir à la version précédente de l'application (12 s, sans coupure) :

```bash
helm --kube-context collector -n collector history collector          # les versions installées
helm --kube-context collector -n collector rollback collector --wait  # la précédente ; ou un numéro
```

Un `deploy.sh` lancé après un retour arrière remet la dernière image chargée.

## Accès

Certificat de l'autorité locale : `infra/cluster/.local/collector-ca.crt` (écrit par `deploy.sh`), à
donner à `curl --cacert` ou à importer dans le navigateur.

Comptes de démonstration : `camille` (acheteuse et vendeuse), `lou` (vendeur), `sacha` (acheteur),
`admin-collector`. Les mots de passe sont tirés au hasard pour ce cluster : un pour `admin-collector`
(Secret `keycloak-demo-admin`), un commun aux trois autres (`keycloak-demo-users`). Ils se lisent avec :

```bash
minikube kubectl -p collector -- --context collector -n collector \
  get secret keycloak-demo-users -o jsonpath='{.data.password}' | base64 -d; echo
minikube kubectl -p collector -- --context collector -n collector \
  get secret keycloak-demo-admin -o jsonpath='{.data.password}' | base64 -d; echo
```

Toutes les commandes nomment le profil (`-p collector`) : le contexte courant de `kubectl` n'est pas
modifié.

## Vérifications

| Script | Prouve |
|---|---|
| `checks/check-https.sh` | certificat, versions TLS, émetteur, chemins non publiés, en-têtes de sécurité, connexion |
| `checks/check-application.sh` | dépôt, verdict, catalogue public, 401, 403, 413, 429 |
| `checks/check-network-policies.sh` | flux autorisés et refusés entre les pods réels |
| `checks/check-rabbitmq.sh` | messages gardés au redémarrage, `.dlq`, droits des comptes (arrête `moderation-service` le temps de l'essai) |
| `checks/check-monitoring.sh [--seed]` | alertes (`promtool`), cibles lues, requêtes du tableau de bord |

Résultats : `docs/prototype/experimentation-log.md`.

## Supervision

```bash
bash infra/cluster/open-grafana.sh    # tunnel vers Grafana, dit où lire le mot de passe
```

Prometheus n'est pas publié non plus :
`minikube kubectl -p collector -- --context collector -n collector port-forward --address 127.0.0.1 service/prometheus 9090:9090`,
puis http://127.0.0.1:9090/alerts. Son historique (24 h) vit dans le pod.

## Arrêter ou effacer

```bash
minikube stop -p collector     # garde les données
minikube delete -p collector   # efface le cluster et ses données
```
