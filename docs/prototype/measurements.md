# Mesures : charge, pannes, disponibilité

Lecteurs : le jury technique. Répond à la consigne 1.2.3 (montée en charge) et aux critères 5 et 6.
Mesures du 01/01/2027, sur l'application déployée dans le cluster : 4 processeurs, 7 Gio, un seul nœud.

## 1. La montée en charge

**Scénario.** 150 nouvelles visites par seconde pendant 4 minutes. Chaque visite lit la liste, six vignettes, une fiche et ses photos. Un dépôt d'article toutes les 2 secondes en parallèle. Outil : k6, dans un conteneur à part.

| Temps écoulé | Ce qui se passe | Copies du catalogue |
|---|---|---|
| 0 s | Le trafic commence | 2 |
| 43 s | Kubernetes voit le processeur au-dessus du seuil de 70 % et demande des copies | 2 |
| 58 s | La première copie ajoutée est prête | 3 |
| 74 s | Toutes les copies sont prêtes | **5** |
| 2 min | 1 670 requêtes par seconde, le processeur redescend | 5 |
| 5 min | Le trafic s'arrête | 5 |
| 10 min | Cinq minutes de calme : Kubernetes retire les copies | **2** |

![Tableau de bord pendant la charge](evidence/grafana-under-load.png)

Sur la capture, le panneau « Délai entre le dépôt et le verdict » commence à 4 minutes : c'est le reste de l'essai précédent, où la base était arrêtée exprès. Il ne concerne pas la charge.

### Résultat

| Mesure | Seuil | Mesuré |
|---|---|---|
| Réponses en erreur | moins de 1 % | **0** sur 442 112 |
| Temps de réponse, 95 % des visiteurs | moins de 500 ms | **212 ms** |
| Temps médian | — | 1 ms |
| Dépôts acceptés et contrôlés | tous | **150 sur 150** |
| Délai entre un dépôt et son verdict, au pic | moins de 5 s | **tous sous 1 s**, 98 % sous 0,5 s |

Détail : [résumé de l'essai](evidence/load-results.md), [copies toutes les 5 secondes](evidence/load-replicas.csv). Essais précédents : [1](evidence/load-results-before-fix-1.md), [2](evidence/load-results-before-fix-2.md), [3](evidence/load-results-run-3.md).

## 2. Ce que quatre essais ont appris

| | Essai 1 | Essai 2 | Essai 3, après correction | Essai 4, version finale |
|---|---|---|---|---|
| Requêtes | 427 454 | 419 479 | 433 510 | 442 112 |
| En échec | 0 | **2** | **0** | **0** |
| 95 % sous | 404 ms | 233 ms | 362 ms | **212 ms** |
| 99 % sous | 1,2 s | 1,9 s | 1,0 s | **0,4 s** |
| La plus lente | 6,2 s | 6,9 s | 3,8 s | **1,2 s** |
| Requêtes en attente d'une connexion à la base, au pire | pas relevé | 186 par copie | 44 | **2** |
| 5 copies prêtes après | 53 s | 84 s | 58 s | 74 s |

**Le problème.** L'essai 2 est réussi au sens des seuils, mais deux visiteurs ont reçu une erreur. La cause est dans l'ajout des copies lui-même : une copie neuve recevait aussitôt sa part des visites, alors que Java n'avait encore rien compilé. Elle saturait, pendant que les anciennes restaient au repos.

**La correction.** Chaque copie lit le catalogue pendant 8 secondes avant de se déclarer prête. Son prix : une copie supprimée est remplacée en 20,6 s au lieu de 10,6, et un redéploiement dure 41 s au lieu de 21. Personne ne le voit : les autres copies répondent pendant ce temps.

**Ce qui est prouvé, et ce qui ne l'est pas.** Les deux essais d'après la correction sont sans erreur, et la fin de la distribution s'améliore nettement (99 %, réponse la plus lente, file d'attente). Les essais 3 et 4 tournent avec la même correction et donnent pourtant 362 et 212 ms : d'un essai à l'autre, les 95 % varient beaucoup. On retient donc « sous 500 ms à chaque essai », pas « 212 ms ».

**Un second défaut, trouvé au passage.** Le tableau de bord mesurait le temps dans le service : il affichait 0,5 s au pire quand l'entrée en mesurait 3,4. Débit, erreurs et temps sont maintenant mesurés à l'entrée.

## 3. Les pannes

| Ce qu'on casse | Ce que voient les utilisateurs | Reprise |
|---|---|---|
| Le contrôle arrêté pendant 12 s, 8 dépôts | 8 acceptés, **0 perdu**, « en contrôle » en attendant | 10,5 s |
| RabbitMQ arrêté pendant 6 s, 8 dépôts | 8 acceptés, **0 perdu** | 5,5 s |
| Une copie du catalogue supprimée, 711 lectures | **0 erreur** | 20,6 s |
| Le catalogue redéployé (même version), 1 119 lectures | **0 erreur** | 41 s |
| Le pod de PostgreSQL supprimé, 524 lectures, 8 dépôts juste avant | **Erreurs pendant 5 s** (105 lectures), puis tout revient seul ; 0 dépôt perdu | 10,5 s |
| PostgreSQL arrêté pendant 60 s, 8 verdicts en route | Le site est coupé ; au retour, les 8 verdicts arrivent, **0 perdu** | 7,8 s |

La base n'a qu'une copie : c'est la seule panne essayée que les visiteurs voient. Détail : [résultats des pannes](evidence/resilience-results.md), et [ce que la coupure d'une minute a fait corriger](evidence/database-outage.md).

## 4. Où est la prochaine limite

1. **Les 4 processeurs du nœud.** Pendant la montée, les copies neuves et les anciennes se les partagent : 3,0 cœurs pour le seul catalogue, au plus haut relevé (2,4 en moyenne sur une minute, ce que montre la capture).
2. **PostgreSQL.** Toutes les copies la partagent, et elle sert aussi les photos. Au pic de l'essai 3, elle prenait 0,3 cœur pour une limite de 0,5.
3. **Une seule copie de Traefik**, à 0,5 cœur au plus pour une limite de 1 (essai 3).

L'ordre des travaux en découle : sortir les photos de la base soulage à la fois le catalogue et PostgreSQL ([plan](../remediation/remediation-plan.md), action 8).

## 5. Ce que ces mesures ne disent pas

- Le client de charge tourne sur la même machine que le cluster : le réseau d'un vrai visiteur n'est pas compté.
- L'outil n'a pas pu lancer 562 visites sur environ 40 000 : ses 800 visiteurs simulés attendaient déjà une réponse, sans doute pendant la montée. La charge réelle a donc été un peu plus faible que 150 visites par seconde.
- Le contrôle est resté à 1 copie dans tous les essais : elle suffit à ce rythme de dépôts. Sa propre montée n'a donc pas été vue.
- Un seul nœud : la perte d'une machine n'est pas essayée.
- La charge dure 5 minutes : une fuite de mémoire lente ne se verrait pas.
- La copie supprimée l'est proprement. Un arrêt brutal n'est pas essayé.

## 6. Refaire les mesures

```bash
PEAK_VISITS_PER_SECOND=150 bash tests/load/run.sh   # environ 11 minutes
bash tests/resilience/run.sh                        # environ 4 minutes
```
