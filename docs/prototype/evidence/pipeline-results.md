# Chaîne CI/CD : essais sur le poste

GitHub n'a pas encore exécuté les workflows. Voici les mêmes scripts, lancés sur le poste le 01/01/2027, sur la version finale.

## La chaîne sans défaut

```bash
bash .github/scripts/run-pipeline.sh
```

Date : 01/01/2027 17:56. Commit : aucun.

| Étape | Résultat | Durée |
|---|---|---|
| build catalog-service | vert | 29 s |
| build moderation-service | vert | 15 s |
| build web | vert | 12 s |
| contracts | vert | 4 s |
| charts | vert | 0 s |
| secrets | vert | 0 s |
| semgrep | vert | 7 s |
| dependencies | vert | 11 s |
| image catalog-service | vert | 4 s |
| scan image catalog-service | vert | 5 s |
| image moderation-service | vert | 2 s |
| scan image moderation-service | vert | 3 s |
| image web | vert | 2 s |
| scan image web | vert | 1 s |
| cluster | sauté : sans --with-cluster | |
| load images | sauté : sans --with-cluster | |
| deploy | sauté : sans --with-cluster | |
| acceptance | sauté : sans --with-cluster | |
| load | sauté : sans --with-cluster | |
| resilience | sauté : sans --with-cluster | |
| zap | sauté : sans --with-cluster | |

Les étapes « sauté » demandent le cluster. Elles ont été jouées à part : [acceptation](acceptance-results.md), [charge](load-results.md), [pannes](resilience-results.md), ZAP (0 échec, 4 avertissements).

## La chaîne avec un défaut à la fois

```bash
bash tests/pipeline-failures/run.sh
```

```text
test : OK : échec sur « InjectedFailureTest »
coverage : OK : échec sur « Coverage checks have not been met »
secret : OK : échec sur « leaks found »
dependency : OK : échec sur « CVE-2021-44228 »
chart : OK : échec sur « nil pointer evaluating »
code 0
```
