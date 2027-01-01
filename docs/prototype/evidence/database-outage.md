# Une minute sans base : des verdicts mis de côté

Essai du 01/01/2027. Le contrôle est arrêté, 8 articles sont déposés, puis PostgreSQL est arrêté et le contrôle remis en route : les 8 verdicts arrivent quand le catalogue ne peut pas les écrire. La base revient après une minute.

| 90 s après le retour de la base | En ligne | Bloqués « en contrôle » | Messages dans la file des échecs |
|---|---|---|---|
| Avant | 6 | **2** | 2 |
| Après | **8** | 0 | 0 |

**Cause.** Le catalogue réessayait 3 fois, toutes les 5 secondes, puis mettait le verdict de côté. C'est trop court pour une base qui redémarre, et personne n'aurait remis ces verdicts en route.

**Correction.** 60 nouveaux essais, soit 5 minutes au moins (`collector.screening.max-retries`). Un message illisible n'est toujours pas réessayé.

**Pour que ça ne revienne pas.** La scène `database-stopped` de `tests/resilience/run.sh` rejoue cet essai à chaque livraison.

**Ce qui reste.** Au-delà de 5 minutes, les verdicts vont dans la file des échecs. Une alerte le signale, mais aucune commande n'est prête pour les remettre en route.
