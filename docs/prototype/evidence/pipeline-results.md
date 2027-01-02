# Chaîne CI/CD : essais sur GitHub et sur le poste

Les deux passent par les mêmes scripts, le 01/01/2027.

## Sur GitHub

Commit `2096161`, poussé sur `main` : [exécution 53195931413](https://github.com/Kizz4/Collector-CESI/actions/runs/53195931413). Runner standard : 4 processeurs, 15 Gio.

| Étape | Résultat | Durée |
|---|---|---|
| build catalog-service | vert | 84 s |
| build moderation-service | vert | 65 s |
| build web | vert | 29 s |
| contracts | vert | 17 s |
| charts | vert | 7 s |
| secrets | vert | 13 s |
| semgrep | vert | 30 s |
| dependencies | vert | 74 s |
| ci-gate | vert | 2 s |
| image catalog-service : construction, scan, SBOM, publication | vert au 2ᵉ passage | 117 s |
| image moderation-service : idem | vert au 2ᵉ passage | 109 s |
| image web : idem | vert au 2ᵉ passage | 48 s |
| cluster jetable et essais | vert | 737 s |
| release | sauté : aucune étiquette de version | |

Dans le cluster jetable :

| Essai | Résultat |
|---|---|
| Acceptation | 18 critères sur 18 |
| Charge courte | 1 474 requêtes, 23 par seconde, 0 erreur, 95 % sous 9 ms ; 31 dépôts sur 31 ; 2 copies du début à la fin, la montée n'est pas jugée ici |
| Pannes provoquées | 6 réussies sur 6 |
| ZAP | 0 échec, 4 avertissements |

**Le premier passage a échoué.** GHCR a reçu les couches des trois images, puis refusé l'étiquette (`error from registry: denied`), alors que le jeton avait le droit d'écrire. Les trois paquets venaient d'être créés et restaient vides. Les mêmes jobs, relancés sans rien changer, ont réussi. Cause exacte inconnue ; le défaut ne s'est produit qu'à la création des paquets.

**Un arrêt réel.** Dependabot a proposé ESLint 10 : `npm` refuse de l'installer, car `eslint-plugin-jsx-a11y` ne l'accepte pas encore. `ci-gate` est rouge ([pull request 6](https://github.com/Kizz4/Collector-CESI/pull/6)).

**Le scan des images publiées** (`rescan.yml`), lancé à la main : vert ([exécution 53198374773](https://github.com/Kizz4/Collector-CESI/actions/runs/53198374773)).

## Sur le poste, sans défaut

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

## Sur le poste, avec un défaut à la fois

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

Ajouté et rejoué avec les cinq autres le 02/01/2027, six arrêts sur six :

```text
configuration : OK : échec sur « KSV-0014 »
```

Avant correction, ce sixième défaut passait : le scan ne lisait pas nos applications ([ci-cd.md](../../process/ci-cd.md#5-en-cas-déchec)).
