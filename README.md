# Collector.shop, version 1

Prototype d'une plateforme de vente d'objets de collection entre particuliers. Une fonctionnalité est développée de bout en bout : **mettre en ligne un article après un contrôle automatique**.

Un vendeur dépose un article avec ses photos. Un service séparé cherche des coordonnées personnelles, une description trop courte ou un prix anormal. L'article est mis en ligne, refusé, ou envoyé à un admin.

## Lancer le prototype

Il faut Docker, Minikube 1.39.0, Helm 4.3.3, `jq`, `openssl`, `curl` et 8 Gio de mémoire libre. Rien ne tourne directement sur la machine : tout est dans un cluster Kubernetes.

```bash
bash infra/cluster/start-cluster.sh                       # le cluster

bash .github/scripts/build-image.sh services/catalog-service    collector/catalog-service:dev
bash .github/scripts/build-image.sh services/moderation-service collector/moderation-service:dev
bash .github/scripts/build-image.sh apps/web                    collector/web:dev
bash .github/scripts/load-images.sh                       # les images dans le cluster

bash infra/cluster/deploy.sh                              # l'installation, rejouable
bash tests/acceptance/seed-catalog.sh                     # des articles pour la démonstration
```

Ouvrir `https://collector.localhost:30443`. Comptes, certificat et tableau de bord : [infra/cluster/README.md](infra/cluster/README.md).

## Vérifier

| Commande | Ce qu'elle prouve |
|---|---|
| `bash tests/acceptance/run.sh` | Les 18 critères du backlog, dans un vrai navigateur |
| `bash tests/load/run.sh` | Les temps de réponse en charge, la montée puis la descente des copies |
| `bash tests/resilience/run.sh` | La reprise après une panne, sans dépôt perdu |
| `bash tests/security-probes/run.sh` | La tenue du contrôle et des photos face à des entrées piégées |
| `bash tests/security-probes/guess-password.sh` | Le blocage d'un compte après 10 mauvais mots de passe |
| `bash tests/security-probes/flood-deposits.sh` | Un envoi massif d'une adresse ne gêne pas un vendeur venu d'une autre |
| `bash .github/scripts/run-pipeline.sh` | Toute la chaîne d'intégration, sur le poste |
| `bash tests/pipeline-failures/run.sh` | La chaîne s'arrête quand on y introduit un vrai défaut |

## Où trouver quoi

| Dossier | Contenu |
|---|---|
| `apps/web` | Le site (React, TypeScript) |
| `services/catalog-service` | Les articles, leurs photos et leur état (Java, PostgreSQL) |
| `services/moderation-service` | Les règles de contrôle (Java, sans base) |
| `contracts` | L'API et les événements : ce que chaque partie doit respecter |
| `infra` | Le cluster, les charts Helm, la supervision |
| `tests` | Acceptation, charge, pannes, sécurité |
| `.github` | La chaîne de livraison |
| `docs` | Le processus, les choix, les mesures et le plan de remédiation : [sommaire](docs/README.md) |
