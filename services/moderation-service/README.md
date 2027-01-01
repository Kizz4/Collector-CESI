# moderation-service

Contrôle automatique des articles (US2). Lit `ArticleSubmitted`, applique les règles, publie `ArticleScreened`, puis accuse réception. Sans base de données. Contrats : `contracts/` à la racine du dépôt.

## Règles

| Règle | Raisons | Effet |
|---|---|---|
| `ContactDetailsRule` (titre et description) | `EMAIL_FOUND`, `PHONE_FOUND` | refus |
| `DescriptionLengthRule` (moins de 50 caractères) | `DESCRIPTION_TOO_SHORT` | refus |
| `PriceCeilingRule` (strictement au-dessus du plafond) | `PRICE_ABOVE_CEILING`, `CATEGORY_WITHOUT_CEILING` | à vérifier |

Une nouvelle règle : une classe `@Component` qui implémente `ScreeningRule` (et un code dans `ReasonCode` et dans le contrat si la raison est nouvelle).

## Lancer et tester

```sh
./mvnw -B verify          # tests, couverture (80 % lignes, 70 % branches), SpotBugs ; Docker requis
./mvnw spring-boot:run    # RabbitMQ du poste, ou SPRING_RABBITMQ_HOST, _PORT, _USERNAME, _PASSWORD
docker build -t moderation-service .
```

Il faut un JDK 21 ou plus. Sans JDK sur le poste, lancer `./mvnw` dans l'image `maven:3.9-eclipse-temurin-21`.

## Exploitation

- Port 8081 : `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/prometheus`.
- Métriques : `collector_screenings_total{verdict}`, `collector_screening_reasons_total{reason}`.
- Journaux JSON (ECS) avec `correlationId`, `eventId`, `articleId` ; jamais le texte de l'article.
- Plafonds : monter un `/app/config/application.yaml` avec `moderation.price-ceilings`.
- Échecs : 3 nouveaux essais par `moderation-service.events.retry` (5 s), puis `moderation-service.events.dlq`. Un message illisible y va directement. Un verdict qu'aucune file ne reçoit compte comme un échec.
- Droits RabbitMQ nécessaires : déclarer les échanges `collector.events` et `collector.dlx` et les files `moderation-service.*`, publier dans ces deux échanges et dans l'échange par défaut, lire ses files.

## Limites connues de la détection de coordonnées

La règle reconnaît des formes écrites, elle ne comprend pas le texte. Elle ne voit pas :

- les chiffres en lettres : « zéro six douze trente-quatre… » ;
- l'arobase ou le point écrits : « camille arobase mail point fr », « camille(at)mail.fr » ;
- les espaces dans un email : « camille @ mail.fr » ;
- un numéro groupé autrement que par paires : « 0612 345 678 » ;
- d'autres séparateurs : « 06/12/34/56/78 », « 06_12_34_56_78 » ;
- un numéro collé à des lettres : « tel0612345678 », « 0612345678svp » ;
- une forme internationale sans « + » (sauf « 0033 ») : « 00 32 470 12 34 56 » ;
- des chiffres d'un autre alphabet ou des lettres à la place de chiffres : « O6 12… » ;
- un numéro coupé entre le titre et la description, ou écrit dans une photo ;
- un pseudonyme de réseau social ou une adresse de site.

Faux positif possible : une suite de nombres qui a exactement la forme d'un numéro (« 01 02 03 04 05 »).
