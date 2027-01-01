# Essai de charge (full)

Date : 2027-01-01T16:57:37Z. Machine : Linux 7.2.15-200.fc44.x86_64, 20 CPU, 31 Gio.
Cluster : 4 CPU, 7168 Mio. Pic : 150 visites/s, 0.5 dépôt/s. grafana/k6:2.4.0.
HPA du catalogue : 2 à 5 copies, CPU 70 %.

| Mesure | Visiteurs | Dépôts |
|---|---|---|
| Temps médian | 1 ms | 23 ms |
| Temps p95 | 212 ms | 288 ms |
| Temps p99 | 409 ms | 1025 ms |
| Requêtes en échec | 0 sur 442112 | 0 sur 150 |

Requêtes au total : 442272, soit 1455 par seconde. Visites non parties, aucun utilisateur libre : 562.
Copies du catalogue : 2 au départ, 5 au plus, 2 à la fin (courbe : replicas.csv).
Dépôts : 150 acceptés, 150 en base, 0 sans verdict.

| Critère | Résultat |
|---|---|
| Seuils k6 (NF1 en essai complet) | réussi |
| Aucun dépôt perdu | réussi |
| Montée puis descente des copies | réussi |
