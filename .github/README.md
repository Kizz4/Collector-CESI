# Chaîne d'intégration et de livraison

## Ce que fait chaque workflow

| Workflow | Quand | Jobs |
|---|---|---|
| `ci.yml` | PR, appelé par `cd.yml`, à la main | `detect` ; `build` par module (tests, couverture, SpotBugs ou ESLint) ; `contracts` ; `charts` ; `security` ; **`ci-gate`**, vert seulement si tous les autres le sont |
| `security.yml` | appelé par `ci.yml`, chaque lundi, à la main | `secrets` (Gitleaks, historique et fichiers) ; `semgrep` ; `dependencies` (Trivy : dépendances, JAR construits, secrets, Dockerfile et charts) |
| `rescan.yml` | chaque lundi, à la main | scan Trivy des images déjà publiées du dernier commit de `main` |
| `cd.yml` | push `main`, étiquettes `v*`, à la main | `ci` : toute la CI d'abord ; `images` : construction, scan Trivy, SBOM CycloneDX, puis publication sur GHCR ; `cluster` : Minikube jetable, déploiement, acceptation, charge (courte, complète pour une version), pannes, ZAP ; `release` : étiquette de version, après les essais |

Ce qui fait échouer un scan Trivy : une faille `CRITICAL` ou `HIGH` qui a un correctif (`scripts/lib.sh`). Semgrep échoue sur la sévérité `ERROR`, ZAP sur une règle `FAIL` (`tools/zap-baseline.conf` : les en-têtes de sécurité exigés) ; leurs autres constats sont dans les rapports.

Les versions des outils sont dans `tools/Dockerfile`. Les actions sont figées par leur SHA, avec la version en commentaire. Dependabot propose les montées 14 jours après leur sortie.

Trivy saute sans erreur les paquets Maven qu'il ne peut pas lire. Le job `dependencies` construit donc les modules, scanne aussi le JAR, et échoue si un module ne montre aucun paquet.

Même piège pour les charts : `apps.enabled` vaut `false` par défaut, donc nos trois applications n'étaient ni vérifiées ni scannées. Les jobs `charts` et `dependencies` les activent, et le scan échoue si leur gabarit manque au rapport.

## Recherche de secrets avant chaque commit

Le hook `.githooks/pre-commit` refuse un commit qui contient un secret. Il n'est pas actif tant que vous ne l'avez pas demandé, une fois par clone :

```bash
git config core.hooksPath .githooks
```

Il lance Gitleaks dans Docker : Docker doit tourner. `git commit --no-verify` le contourne ; la CI relit alors l'historique.

## Réglages GitHub

- Aucun secret à créer : `GITHUB_TOKEN` suffit, y compris pour publier sur GHCR.
- Au tout premier push, GHCR peut refuser l'étiquette d'un paquet qu'il vient de créer (`denied`). Relancer les jobs en échec : `gh run rerun <id> --failed`. Vu le 01/01/2027, sur les trois images.
- Les images publiées depuis ce dépôt public se lisent sans compte.
- *Settings > Actions > General* : jeton des workflows en lecture seule par défaut.
- Protection de `main` : exiger une PR et le seul contrôle `ci-gate`.
- *Settings > Advanced Security* : alertes et mises à jour de sécurité de Dependabot.
- Variables du dépôt, facultatives : `COLLECTOR_CPUS` et `COLLECTOR_MEMORY_MIB`, pour la taille du cluster de la CD.

## Dépôt public ou privé gratuit

Chiffres de la documentation GitHub, non revérifiés ici : à contrôler avant de choisir.

| | Public | Privé, offre gratuite |
|---|---|---|
| Protection de branche et contrôle exigé | disponibles | non appliqués : `ci-gate` est visible mais n'empêche pas la fusion |
| Minutes Actions | illimitées sur les runners standard | 2000 par mois |
| Runner Linux standard | 4 CPU, 16 Go | 2 CPU, 8 Go : mettre `COLLECTOR_CPUS=2` et `COLLECTOR_MEMORY_MIB=5120` |

Avec 2 CPU et 5 Gio, le cluster complet n'a pas été essayé.

## Tout lancer en local

Il faut : Docker, Git, `jq`, Node (version de `apps/web/.nvmrc`), Helm ; pour le cluster, Minikube.

Java : avec un JDK 21 ou plus (`javac` sur le `PATH` ou `JAVA_HOME`), Maven tourne sur le poste ; avec un JRE seul, les scripts le lancent dans `maven:3.9-eclipse-temurin-21`.

```bash
bash .github/scripts/run-pipeline.sh --reports reports/local            # sans cluster
bash .github/scripts/run-pipeline.sh --reports reports/local --with-cluster
bash tests/pipeline-failures/run.sh                                     # les défauts sont-ils arrêtés ?
```

Une seule étape : `bash .github/scripts/<script>.sh` (l'usage est en tête de chaque script).

Vérifier les workflows et les scripts eux-mêmes :

```bash
docker run --rm -v "$PWD:/repo:ro" -w /repo rhysd/actionlint:1.7.12
docker run --rm -v "$PWD:/repo:ro" -w /repo koalaman/shellcheck:v0.11.0 -x -P SCRIPTDIR \
  .github/scripts/*.sh .githooks/pre-commit tests/pipeline-failures/run.sh
```

Les images déployées dans le cluster s'appellent `collector/<module>:dev`, le nom qu'attend `infra/cluster/deploy.sh` : `scripts/load-images.sh` les y charge, depuis Docker ou depuis GHCR. `deploy.sh` leur donne ensuite une étiquette propre à chaque version, pour pouvoir revenir en arrière.

## Limites

- Les images écrites dans les `values.yaml` du chart `collector` (Keycloak) ne sont pas suivies par Dependabot.
- `rescan.yml` ne relit que les images du dernier commit de `main`, pas les versions plus anciennes.
- Les règles Semgrep sont lues en ligne au lancement : elles ne sont pas figées par une version.
- Gitleaks ne relit pas ce qu'une personne a tapé dans un commit de fusion.
