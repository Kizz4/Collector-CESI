# Contrats entre les composants

Ce dossier fait foi : les services et le site s'y conforment, et leurs tests le vérifient.

| Dossier | Contenu |
|---|---|
| `openapi/catalog-service.v1.yaml` | L'API REST du catalogue, appelée par le site |
| `events/*.schema.json` | Les deux événements échangés par RabbitMQ (JSON Schema 2020-12) |
| `events/examples/` | Un exemple valide par cas, lu par les tests des deux services |

## Échanges par RabbitMQ

```mermaid
sequenceDiagram
    participant C as catalog-service
    participant X as exchange collector.events
    participant M as moderation-service
    C->>X: ArticleSubmitted (article.submitted)
    X->>M: file moderation-service.events
    M->>M: applique les règles
    M->>X: ArticleScreened (article.screened)
    X->>C: file catalog-service.events
    C->>C: met l'article en ligne, refusé ou à vérifier
```

| Élément | Nom | Rôle |
|---|---|---|
| Exchange `topic` | `collector.events` | Les événements : un fait qui s'est produit |
| Exchange `direct` | `collector.dlx` | Les messages qu'un service n'a pas pu traiter |
| File | `moderation-service.events` | Liée à `article.submitted` |
| File | `catalog-service.events` | Liée à `article.screened` |
| Files | `<file>.retry`, `<file>.dlq` | Nouvel essai après 5 s ; messages mis de côté |

Les files principales et les `.dlq` sont des *quorum queues*. Chaque service déclare ses propres files et ne lit jamais celles d'un autre.

## Règles communes

- **Enveloppe** : `eventId`, `eventType`, `eventVersion`, `correlationId`, `occurredAt`, `payload`. Les propriétés AMQP la reprennent : `message_id`, `type`, `correlation_id`, `content_type` = `application/json`, message persistant.
- **Livraison au moins une fois** : un message peut arriver deux fois. Le contrôle est sans état, donc rejouable. Le catalogue n'applique un verdict que si l'article est « en contrôle » et que `revision` est celle du dépôt en cours.
- **Erreur passagère** : nouveaux essais par la file `.retry`, toutes les 5 s, puis la file `.dlq`. Trois essais pour le contrôle, qui ne dépend que de RabbitMQ ; 60 pour le catalogue, le temps que sa base revienne.
- **Message illisible, type ou version inconnus** : tout de suite dans la file `.dlq`.
- **Évolution** : un changement cassant crée un fichier `…v2.schema.json` et une nouvelle `eventVersion`.

Ces conventions viennent de Good Food (projet de groupe du même bloc), réduites aux deux messages de Collector.
