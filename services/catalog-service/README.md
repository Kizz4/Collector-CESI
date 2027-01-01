# catalog-service

API du catalogue de Collector.shop (`contracts/openapi/catalog-service.v1.yaml`) : dépôt et correction d'un article avec
ses photos, suivi du vendeur, décision et retrait par l'admin, catalogue public. Il écrit dans PostgreSQL, envoie `ArticleSubmitted`
par une table `outbox_event` et applique les `ArticleScreened` de `moderation-service`.

| Dossier (`shop.collector.catalog`) | Contenu |
|---|---|
| `article` | l'article, ses états et ses règles |
| `submission`, `seller`, `review`, `catalogue`, `photo` | une partie de l'API chacun |
| `outbox`, `screening` | envoi et réception des événements |
| `security`, `errors`, `observability` | jetons et rôles, erreurs RFC 9457, corrélation |

## Construire et tester

Il faut un JDK 21 ou plus (avec `javac`) et Docker : les tests démarrent PostgreSQL et RabbitMQ par Testcontainers.

```sh
./mvnw -B verify          # tests, couverture (80 % lignes, 70 % branches) et SpotBugs, bloquants
docker build -t catalog-service .
```

Docker sans root : `export DOCKER_HOST=unix:///run/user/$(id -u)/docker.sock`.
Rapport de couverture : `target/site/jacoco/index.html`.

## Variables

| Variable | Exemple |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://postgres:5432/catalog` |
| `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | |
| `SPRING_RABBITMQ_HOST`, `SPRING_RABBITMQ_PORT` | `rabbitmq`, `5672` |
| `SPRING_RABBITMQ_USERNAME`, `SPRING_RABBITMQ_PASSWORD` | |
| `KEYCLOAK_ISSUER` | `https://collector.localhost:30443/auth/realms/collector` |
| `KEYCLOAK_JWKS_URI` | `http://keycloak:8080/auth/realms/collector/protocol/openid-connect/certs` |

## En exécution

- Port 8080 : l'API sous `/api`. Port 8081 : `/actuator/health/liveness`, `/actuator/health/readiness`,
  `/actuator/prometheus`.
- « Prêt » ne dépend pas de RabbitMQ : les dépôts restent acceptés quand il est arrêté, et partent à son retour.
- Conteneur : utilisateur 10001 ; avec une racine en lecture seule, monter un volume vide sur `/tmp`.
- Droits RabbitMQ nécessaires : déclarer `collector.events`, `collector.dlx` et les files `catalog-service.events*` ;
  publier dans ces deux échanges et dans l'échange par défaut ; lire ses files.
- Limites connues : les photos sont dans PostgreSQL ; l'orientation EXIF n'est pas appliquée avant le retrait des
  métadonnées (une photo de téléphone tenue à la verticale peut apparaître couchée).
