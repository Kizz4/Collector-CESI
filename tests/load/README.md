# Essai de charge

Des visiteurs lisent la liste, une fiche et ses photos pendant que des vendeurs, connectés par la page
de Keycloak, déposent en continu. k6 tourne en conteneur, sur le réseau du nœud Minikube.

```bash
bash tests/load/run.sh            # complet : environ 5 min de charge, puis le retour au calme
bash tests/load/run.sh --short    # une minute, pour la CD
PEAK_VISITS_PER_SECOND=120 bash tests/load/run.sh
```

| Vérifié | Complet | Court |
|---|---|---|
| Moins de 1 % d'erreurs (NF1) | bloque | bloque |
| 95 % des réponses sous 500 ms (NF1) | bloque | mesuré |
| Le HPA du catalogue monte puis redescend | bloque | non jugé |
| Chaque dépôt accepté reçoit un verdict | bloque | bloque |

Résultats dans `tests/load/results/` : `summary.md`, `summary.json`, `replicas.csv` (copies et
processeur toutes les 5 s). Le catalogue doit contenir au moins un article en ligne
(`tests/acceptance/seed-catalog.sh`).

Le débit du pic par défaut (80 visites/s) vient d'une mesure hors cluster : à ajuster jusqu'à ce que
`replicas.csv` montre la montée. L'essai efface ses dépôts (« Charge … ») une fois leurs verdicts comptés.
