# Indicateurs de qualité logicielle

Lecteurs : le jury technique, la direction et l'équipe. Répond à la consigne 1.1.1 et au critère 6.
Les caractéristiques citées viennent de la norme ISO 25010. Mesures du 01/01/2027 sur la version 1.

## 1. Les cinq indicateurs

| # | Indicateur | Question à laquelle il répond | Qualité ISO 25010 | Seuil | Mesuré | État |
|---|---|---|---|---|---|---|
| 1 | **Besoin couvert par les tests** | Ce que la direction a demandé marche-t-il, et le restera-t-il ? | Capacité fonctionnelle, maintenabilité | 18 critères sur 18 ; 80 % des lignes et 70 % des branches par module | **18 sur 18** ; au moins 95,6 % et 83,3 % | tenu |
| 2 | **Dette technique** | Le code restera-t-il facile à modifier ? | Maintenabilité | ratio sous 5 %, 0 bug, duplication sous 3 % | ratio 0,0 % (40 min), **0 bug**, duplication 0 % | tenu |
| 3 | **Temps de réponse en charge** | Le catalogue reste-t-il rapide quand il y a du monde ? | Performance | 95 % des réponses sous 500 ms, moins de 1 % d'erreurs | **212 ms**, 0 erreur sur 442 112 requêtes | tenu |
| 4 | **Failles ouvertes et leur âge** | Corrige-t-on assez vite ? | Sécurité | 0 critique ou haute corrigeable ; 7 jours au plus | nos images : **0** ; images tierces : **39**, la plus ancienne a 394 jours | **dépassé** |
| 5 | **Fiabilité du contrôle** | Un vendeur obtient-il toujours une réponse ? | Fiabilité | 0 dépôt perdu ; verdict en moins de 5 s ; reprise en moins de 60 s | **0 perdu** sur 634 ; tous les verdicts sous 1 s au pic de charge ; reprise en 10,5 s au plus | tenu |

Les consignes demandent quatre indicateurs. Le cinquième suit la fonctionnalité elle-même : un contrôle qui perd un article ne se voit ni dans le code, ni dans le temps de réponse.

## 2. Comment ils évitent l'accumulation de dette

Chaque indicateur a un seuil **qui agit** : il bloque une fusion, bloque une version ou crée une action datée. Un seuil qui s'affiche sans rien déclencher laisse la dette s'installer.

| # | Mesuré par | Quand | Si le seuil est dépassé |
|---|---|---|---|
| 1 | JUnit, Vitest, JaCoCo ; Playwright pour les critères | à chaque PR ; à chaque fusion | la fusion est bloquée ; la version ne part pas |
| 2 | SpotBugs, ESLint et Semgrep dans la chaîne ; SonarQube pour le total, lancé à la main | à chaque PR ; avant chaque version | SpotBugs, ESLint et Semgrep bloquent la fusion ; SonarQube ne bloque rien : au-delà de 5 %, un cinquième de l'itération va à la dette |
| 3 | k6, Prometheus | court à chaque fusion, complet avant une version | la version ne part pas |
| 4 | Trivy, Gitleaks | à chaque PR, puis chaque semaine | fusion bloquée ; faille déjà livrée : délai selon la gravité ([cycle de vie](devsecops-lifecycle.md)) |
| 5 | Pannes provoquées ; Prometheus | à chaque fusion ; en continu | la version ne part pas ; en production, une alerte s'affiche (son envoi à une personne est l'action 4 du [plan](../remediation/remediation-plan.md)) |

**Le lien avec la dette**, sur un cas réel. SonarQube signalait une expression fragile dans le contrôle des articles : 20 minutes de correction. Nous l'avons essayée : une seule description piégée arrêtait le contrôle de tous les articles ([essai](../remediation/evidence/hostile-description.md)). Vingt minutes de dette valaient une panne complète. C'est pourquoi le seuil est « 0 bug », et non « une bonne note ».

## 3. Ce que les mesures nous disent d'améliorer

Une note A et un ratio de 0 % ne veulent pas dire « rien à faire ». Le détail par fichier et les essais montrent cinq axes.

| # | Constat mesuré | Axe d'amélioration | Gain attendu |
|---|---|---|---|
| A | La fausse API du site, utile au développement seulement, porte **29 %** de la complexité du code (105 sur 364) et **3 des 6** remarques de SonarQube | La générer depuis le contrat OpenAPI au lieu de l'écrire à la main | Plus d'un quart de la complexité en moins, et un faux qui ne peut plus s'écarter du vrai |
| B | `ArticleForm.java` est la classe la plus complexe des services (30), avec 90 % de couverture pour 96 % dans le module | Séparer la vérification des champs de celle des photos | Deux classes simples, des tests plus courts |
| C | 39 failles connues dans les images tierces, 33 ont plus de 30 jours ; la chaîne ne les regarde pas | Les scanner chaque semaine, monter les versions chaque mois | Retour sous le délai de 7 jours |
| D | En charge, la réponse la plus lente atteint 1,2 à 3,8 s selon l'essai, le temps que les copies arrivent ; les photos sortent de PostgreSQL | Sortir les photos vers un stockage objet | Moins de copies, une base qui ne sert que des données |
| E | Le filtre de coordonnées laisse passer 16 formes sur 19, alors que sa couverture dépasse 95 % | Transformer la sonde en tests, puis renforcer le filtre | Priorité 1 du [plan de remédiation](../remediation/remediation-plan.md) |

**L'axe E montre la limite de l'indicateur 1.** La couverture dit ce qui n'est pas testé, jamais ce qui est juste. On la complète donc par les 18 critères et par des sondes.

## 4. Détail des mesures

### Indicateur 1

| Module | Tests | Lignes | Branches |
|---|---|---|---|
| `catalog-service` | 109 | 96,4 % | 86,5 % |
| `moderation-service` | 92 | 95,6 % | 83,3 % |
| `web` | 37 | 97,1 % | 87,1 % |

Critères d'acceptation : 18 réussis sur 18, sur l'application déployée ([résultats](../prototype/evidence/acceptance-results.md)).

### Indicateur 2

| Mesure SonarQube | Première analyse | Version finale |
|---|---|---|
| Bugs | 4 | **0** |
| Vulnérabilités signalées | 4 | 4, examinées : 2 concernent la fausse API, 2 la taille des photos, acceptée |
| Code à simplifier | 2 | 2 |
| Dette | 40 min | 40 min |
| Duplication | 0 % | 0 % |
| Lignes de code | 4 640 | 4 840 |

Sorties : [analyse finale](evidence/sonarqube.md). Les 200 lignes en plus sont surtout le retrait d'un article par l'admin.

La dette ne bouge pas : SonarQube n'y compte que le « code à simplifier », pas les bugs. Un total seul aurait donc caché la correction la plus importante.

### Indicateur 4

| | Failles critiques ou hautes | Âge médian | La plus ancienne |
|---|---|---|---|
| Nos trois images | 0 corrigeable | — | — |
| 9 images tierces | 39 différentes, présentes 150 fois | 140 jours | 394 jours |

L'âge est compté depuis la publication de la faille. Leur exposition réelle est étudiée dans l'[audit](../remediation/security-audit.md), partie 5.

### Indicateurs 3 et 5

Voir les [mesures de charge et de panne](../prototype/measurements.md). Les 634 dépôts sont les 602 des quatre essais de charge et les 32 faits pendant les quatre pannes qui touchent le contrôle ou la base. Avant correction, une coupure de la base d'une minute laissait 2 articles sur 8 « en contrôle » ([essai](../prototype/evidence/database-outage.md)) : ils n'étaient pas perdus, mais bloqués.

## 5. Refaire les mesures

```bash
bash .github/scripts/run-pipeline.sh       # tests, couverture, scans
bash .github/scripts/measure-debt.sh       # SonarQube jetable
bash tests/acceptance/run.sh               # les 18 critères, sur le cluster
bash tests/load/run.sh                     # charge complète
bash tests/resilience/run.sh               # pannes provoquées
```
