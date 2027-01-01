# Pannes provoquées

Date : 2027-01-01T16:50:15.501Z. Adresse : https://collector.localhost:30443.

## moderation : RÉUSSI

- Ce qu’on casse : `moderation-service` arrêté (0 copie) pendant des dépôts.
- Ce qu’on attend : Dépôts acceptés et gardés « en contrôle », puis tous contrôlés au redémarrage (US1.4, NF2).

| Mesure | Valeur |
|---|---|
| Dépôts tentés | 8 |
| Dépôts refusés | 0 |
| Restés « en contrôle » pendant la panne | 8 |
| Dépôts perdus (sans verdict) | 0 |
| Durée de la panne (s) | 11.7 |
| Reprise : de la remise en route au dernier verdict (s) | 10.5 |

## rabbitmq : RÉUSSI

- Ce qu’on casse : RabbitMQ arrêté (0 copie) pendant des dépôts.
- Ce qu’on attend : Dépôts acceptés (outbox), puis tous contrôlés après le retour du courtier (NF2).

| Mesure | Valeur |
|---|---|
| Dépôts tentés | 8 |
| Dépôts refusés | 0 |
| Restés « en contrôle » pendant la panne | 8 |
| Dépôts perdus (sans verdict) | 0 |
| Durée de la panne (s) | 6.4 |
| Reprise : de la remise en route au dernier verdict (s) | 5.5 |

## pod : RÉUSSI

- Ce qu’on casse : Un pod du catalogue supprimé pendant des lectures.
- Ce qu’on attend : Aucune requête en échec, un nouveau pod prend sa place (NF3).

| Mesure | Valeur |
|---|---|
| Requêtes envoyées | 711 |
| Requêtes en échec | 0 |
| Fenêtre des échecs (s) | 0 |
| Reprise : de la panne aux copies de nouveau toutes prêtes (s) | 20.6 |

## rollout : RÉUSSI

- Ce qu’on casse : Redéploiement du catalogue (`rollout restart`) pendant des lectures.
- Ce qu’on attend : Aucune requête en échec pendant le remplacement des pods (NF3).

| Mesure | Valeur |
|---|---|
| Requêtes envoyées | 1119 |
| Requêtes en échec | 0 |
| Fenêtre des échecs (s) | 0 |
| Reprise : de la panne aux copies de nouveau toutes prêtes (s) | 41 |

## database : RÉUSSI

- Ce qu’on casse : Le pod de PostgreSQL (une seule copie) supprimé pendant des lectures, juste après des dépôts.
- Ce qu’on attend : Erreurs admises pendant la coupure, retour complet en moins de 60 s sans intervention, aucun dépôt perdu.

| Mesure | Valeur |
|---|---|
| Dépôts tentés | 8 |
| Dépôts refusés | 0 |
| Dépôts perdus (disparus ou sans verdict) | 0 |
| Requêtes envoyées | 524 |
| Requêtes en échec | 105 (statut 500, TimeoutError) |
| Fenêtre des échecs (s) | 5.2 |
| Reprise : de la panne aux copies de nouveau toutes prêtes (s) | 10.5 |
| De la suppression à la dernière lecture en échec (s) | 5.3 |
| Lecture du catalogue après la scène | réussie |

## database-stopped : RÉUSSI

- Ce qu’on casse : PostgreSQL arrêté une minute (0 copie), pendant que les verdicts arrivent.
- Ce qu’on attend : Tous les verdicts appliqués après son retour, aucun article bloqué « en contrôle » (NF2).

| Mesure | Valeur |
|---|---|
| Dépôts tentés | 8 |
| Dépôts refusés | 0 |
| Dépôts perdus (sans verdict) | 0 |
| Base arrêtée pendant que les verdicts arrivent (s) | 60 |
| Reprise : du retour de la base au dernier verdict (s) | 7.8 |
