# Architecture du prototype

Lecteurs : le jury technique et l'équipe de développement. Répond à la consigne 1.2.1 et au critère 2.
Le pourquoi de chaque technologie est dans [technology-choices.md](technology-choices.md).

## 1. Vue d'ensemble

```mermaid
flowchart LR
    U(["Navigateur<br/>visiteur, vendeur, admin"])

    subgraph k8s["Cluster Kubernetes (Minikube, profil collector)"]
        T["Traefik<br/>TLS 1.2 ou plus, HSTS,<br/>débit et taille limités"]
        CM["cert-manager<br/>certificats"]

        subgraph ns["Espace de noms collector : refus réseau par défaut, pods « restricted »"]
            W["web<br/>React servi par nginx<br/>2 copies"]
            K["Keycloak<br/>OpenID Connect, rôles"]
            C["catalog-service<br/>Spring Boot<br/>2 à 5 copies"]
            M["moderation-service<br/>Spring Boot, sans base<br/>1 à 3 copies"]
            Q[["RabbitMQ<br/>files quorum"]]
            P[("PostgreSQL<br/>articles, photos, outbox")]
        end

        subgraph mon["Supervision"]
            PR["Prometheus"] --> G["Grafana"]
        end
    end

    U -- "HTTPS 30443" --> T
    CM -. "certificat" .-> T
    T -- "/ (HTTP)" --> W
    T -- "/auth (HTTP)" --> K
    T -- "/api (HTTP, jeton JWT)" --> C
    C -- "clés de signature (HTTP)" --> K
    C -- "JDBC" --> P
    C -- "ArticleSubmitted (AMQP)" --> Q
    Q -- "ArticleSubmitted" --> M
    M -- "ArticleScreened (AMQP)" --> Q
    Q -- "ArticleScreened" --> C
    PR -. "métriques, port 8081" .-> C
    PR -. "métriques" .-> M
```

Une seule adresse publique, `https://collector.localhost:30443`, et un seul port ouvert sur la machine.

## 2. Qui fait quoi

| Composant | Responsabilité | Ce qu'il ne fait pas |
|---|---|---|
| `web` | Les écrans. Obtient le jeton et l'envoie à l'API | Aucune protection : cacher un menu n'est pas un contrôle d'accès |
| `catalog-service` | Possède les articles, leurs états, leurs photos. Seul à lire la base | Ne connaît aucune règle de contrôle |
| `moderation-service` | Applique les règles et rend un verdict | Ne garde rien et ne connaît ni vendeur ni base |
| Keycloak | Comptes, mots de passe, rôles, jetons | |
| RabbitMQ | Garde les événements jusqu'à leur traitement | |

**Pourquoi couper à cet endroit.** La direction n'a pas décidé si l'outil de détection sera développé ou acheté. Le contrôle est donc derrière deux événements : le remplacer ne touche pas le catalogue, à condition de respecter [`contracts/events`](../../contracts/README.md).

## 3. Le parcours d'un dépôt

```mermaid
sequenceDiagram
    actor V as Vendeur
    participant T as Traefik
    participant C as catalog-service
    participant B as PostgreSQL
    participant Q as RabbitMQ
    participant M as moderation-service
    V->>T: POST /api/articles (jeton, photos)
    T->>C: si le débit et la taille le permettent
    C->>C: jeton, rôle SELLER, champs, photos réencodées
    C->>B: article + photos + événement, une seule transaction
    C-->>V: 201 « en contrôle »
    loop toutes les 500 ms
        C->>B: événements pas encore envoyés
        C->>Q: ArticleSubmitted, attend la confirmation
    end
    Q->>M: ArticleSubmitted
    M->>M: coordonnées, longueur, plafond de prix
    M->>Q: ArticleScreened (verdict et raisons)
    Q->>C: ArticleScreened
    C->>B: en ligne, refusé ou à vérifier
```

Le vendeur n'attend pas le contrôle. Si le contrôle ou RabbitMQ est arrêté, l'événement reste dans la table `outbox_event` ou dans la file, et part à la reprise.

## 4. La sécurité, couche par couche

| Couche | Mesure | Où la lire |
|---|---|---|
| Transport | HTTPS partout à l'entrée, TLS 1.2 au moins, HSTS, certificat renouvelé par cert-manager | `infra/charts/collector/templates/gateway.yaml` |
| Entrée | Débit limité par adresse sur les écritures et la connexion ; requête de 32 Mo au plus ; console de Keycloak non publiée | même fichier |
| Identité | OpenID Connect avec PKCE ; jeton de 5 minutes ; signature, émetteur, expiration et audience vérifiés ; compte bloqué un temps après 10 échecs | `SecurityConfiguration.java`, `collector-realm.json` |
| Droits | Tout ce qui n'est pas listé est refusé ; rôles `SELLER` et `ADMIN` ; propriétaire vérifié sur chaque article | `SecurityConfiguration.java`, `Article.java` |
| Entrées | Champs vérifiés ; type d'image reconnu par son contenu ; image réencodée, donc sans position GPS | `ArticleForm.java`, `PhotoEncoder.java` |
| Navigateur | `Content-Security-Policy` sans `unsafe-inline`, `nosniff`, `frame-ancestors 'none'` | configuration nginx du site |
| Réseau interne | Refus par défaut, puis chaque flux nommé | `templates/network-policies.yaml` |
| Conteneurs | Compte non root, racine en lecture seule, aucune capacité Linux | charts et `Dockerfile` |
| Messages | Un compte RabbitMQ par service, limité à ses files | `infra/charts/data` |
| Livraison | Secrets, code, dépendances et images scannés ; actions figées par empreinte | [ci-cd.md](../process/ci-cd.md) |

## 5. Disponibilité et montée en charge

| Situation | Réponse de l'architecture |
|---|---|
| Plus de visiteurs | Kubernetes ajoute des copies de `catalog-service` (2 à 5) au-delà de 70 % de CPU |
| Plus de dépôts | La file absorbe ; `moderation-service` peut passer de 1 à 3 copies (pas vu : une seule a suffi pendant les essais) |
| Un pod du catalogue tombe | L'autre copie répond ; les sondes retirent le pod malade |
| Déploiement | La nouvelle copie doit être prête avant l'arrêt de l'ancienne. Les copies du site partagent un volume avec les fichiers des deux versions, sinon une page sur quatre restait blanche ([mesure](experimentation-log.md#application-complète)) |
| Contrôle ou RabbitMQ arrêté | Les dépôts sont acceptés, les verdicts arrivent plus tard |
| PostgreSQL redémarre | Le site répond en erreur quelques secondes, puis revient seul ; les verdicts arrivés entre-temps sont réessayés pendant 5 minutes |

Les mesures sont dans [measurements.md](measurements.md).

## 6. Observabilité

Les deux services écrivent des journaux JSON et portent le même `X-Correlation-Id` du dépôt jusqu'au verdict : une recherche sur cet identifiant donne toute l'histoire d'un article, sans son titre ni sa description. Prometheus lit les métriques, techniques et métier (dépôts, verdicts, délai de contrôle, événements en attente) ; Grafana les affiche.

Le débit, les erreurs et le temps de réponse sont mesurés **à l'entrée**, par Traefik. Mesurés dans le service, ils cachaient les requêtes en attente devant une copie neuve : le service annonçait 0,5 s au pire quand l'entrée en voyait 3,4 ([mesures](measurements.md)).

Chaque copie lit le catalogue pendant 8 secondes avant de se déclarer prête : elle n'accueille pas de visiteurs à froid.

## 7. Limites connues du prototype

| Limite | Conséquence | En production |
|---|---|---|
| Un seul nœud | Une panne de la machine arrête tout | Cluster managé sur plusieurs zones |
| PostgreSQL, RabbitMQ et Keycloak à une copie, sans sauvegarde | Chacun est un point de panne unique | Base managée répliquée et sauvegardée ; trois nœuds RabbitMQ ; deux Keycloak |
| Comptes et clés de Keycloak dans son pod | Un redémarrage déconnecte tout le monde et perdrait les nouveaux comptes | Keycloak sur PostgreSQL |
| Aucune commande prête pour reprendre un message de la file des échecs | L'article reste « en contrôle » ; une alerte s'affiche | Une commande de reprise, avec les alertes envoyées |
| Une photo déjà vue reste 24 h dans le cache d'un navigateur | Après un retrait, le serveur ne la donne plus, mais ceux qui l'ont vue peuvent encore l'avoir | Durée plus courte, et purge du réseau de diffusion au retrait |
| Photos dans PostgreSQL | La base grossit vite et sert des fichiers | Stockage objet et réseau de diffusion |
| HTTP et AMQP en clair dans le cluster | Un pod compromis sur le même nœud pourrait écouter | TLS mutuel (service mesh) |
| Autorité de certification locale | Le navigateur ne la connaît pas | Let's Encrypt |

Elles sont reprises, classées, dans le [plan de remédiation](../remediation/remediation-plan.md).

## 8. Comment la suite se branche

Les notifications, la détection de variation de prix ou l'analyse des ventes sont de nouveaux consommateurs des mêmes événements : on ajoute une file, sans modifier `catalog-service`, tant que l'événement existe déjà. Un changement de prix demandera un nouvel événement, `ArticlePriceChanged`.
