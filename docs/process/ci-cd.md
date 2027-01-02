# Livraison et déploiement continus

Lecteurs : le jury technique et l'équipe. Répond à la consigne 1.1.2 et au critère 4.
Le détail de chaque workflow et les réglages GitHub sont dans [`.github/README.md`](../../.github/README.md).

## 1. Le processus complet, du poste à la production

```mermaid
flowchart TB
    subgraph poste["Poste du développeur"]
        A1[Branche courte] --> A2[Tests du module] --> A3["Recherche de secrets (hook)"]
    end
    subgraph pr["Pull request : ci.yml et security.yml"]
        B1[Détecter les modules] --> B2["Construire et tester chaque module<br/>unitaires, intégration, couverture, analyse statique"]
        B1 --> B3["Vérifier les contrats<br/>et les charts Helm"]
        B4["Secrets, Semgrep,<br/>dépendances, configuration"]
        B2 --> B5{{ci-gate}}
        B3 --> B5
        B4 --> B5
    end
    subgraph main["Fusion dans main : cd.yml"]
        C0["Rejouer toute la CI"] --> C1["Construire une image par module<br/>étiquette = commit"] --> C2["Scanner l'image, produire le SBOM"] --> C3[Publier dans le registre]
        C3 --> C4["Cluster jetable :<br/>déployer avec Helm"] --> C5["Acceptation, courte charge,<br/>pannes, test dynamique ZAP"]
    end
    subgraph prod["Cible : préproduction puis production"]
        D1["Préproduction<br/>mêmes images, données anonymisées"] --> D2{{"Accord du lead<br/>tag vX.Y.Z"}} --> D3["Production : 10 % du trafic"] --> D4{"Erreurs et p95<br/>dans les seuils ?"}
        D4 -- oui --> D5[100 % du trafic]
        D4 -- non --> D6["Retour arrière automatique<br/>helm rollback"]
    end
    poste --> pr
    B5 --> R["Revue par un pair"]
    R --> main
    C5 --> D1
    D5 --> E["Surveiller : métriques, alertes,<br/>scan hebdomadaire"]
    E -- nouveau besoin ou faille --> poste
```

## 2. Ce que le prototype exécute

| Partie du schéma | Prototype | Remarque |
|---|---|---|
| Poste et pull request | oui, sur le poste et sur GitHub | [14 étapes vertes sur 14](../prototype/evidence/pipeline-results.md) sur le poste ; les pull requests ouvertes par Dependabot passent par la même chaîne |
| Images, scan, SBOM | oui, sur GitHub | Une image par module |
| Publication dans le registre | oui, sur GitHub | GHCR, étiquette du commit. Refusée au tout premier passage, acceptée au second sans changement |
| Cluster jetable et essais | oui, sur GitHub | Minikube dans l'agent d'intégration continue : 12 minutes, avec les 18 critères, une charge courte, les 6 pannes et ZAP |
| Étiquette de version `vX.Y.Z` | écrit, jamais exécuté | Aucune version n'a encore été posée |
| Retour arrière (`helm rollback`) | oui, à la main, sur le cluster du poste | [12 secondes, aucune page perdue](../prototype/experimentation-log.md#application-complète). Le déclenchement automatique sur erreurs reste la cible |
| Préproduction et production | non | La consigne 1.2.3 ne pénalise pas son absence ; elle demande un hébergement |

**GitHub a exécuté la chaîne complète le 01/01/2027** : [l'exécution](https://github.com/Kizz4/Collector-CESI/actions/runs/53195931413) et [ses résultats](../prototype/evidence/pipeline-results.md#sur-github). Chaque étape est un script du dépôt : ce sont les mêmes scripts sur le poste et sur GitHub.

`main` n'est pas protégée : le contrôle `ci-gate` est visible sur chaque pull request, mais rien n'empêche encore de fusionner sans lui.

## 3. Les règles

| Règle | Pourquoi |
|---|---|
| La livraison rejoue la CI et attend son résultat | Un push direct sur `main` ne publie rien si un test est rouge |
| Une seule branche longue, `main`, toujours livrable ; branches de moins de 2 jours | Moins de fusions difficiles, retour rapide |
| L'image testée est celle qui part en production, désignée par son commit | On ne livre jamais autre chose que ce qui a été vérifié |
| Un contrôle bloquant ne se contourne pas ; une exception est écrite et datée | La dette reste visible |
| Chaque étape appelle un script du dépôt | La même commande marche sur un poste et dans la chaîne : on peut changer d'outil de CI sans réécrire les étapes |
| Les actions externes sont figées par empreinte de commit | En mars 2026, les étiquettes de `trivy-action` ont été réécrites par un attaquant (GHSA-69fq-xp46-6x23) |
| Une migration de base est compatible avec la version précédente | Le retour arrière ne casse pas les données |

## 4. Quel outil nourrit quel indicateur

| Étape | Outil | Indicateur ([quality-indicators.md](quality-indicators.md)) |
|---|---|---|
| Construire et tester | JUnit, JaCoCo, Vitest | 1. Couverture du besoin par les tests |
| Analyse statique | SpotBugs, ESLint, Semgrep dans la chaîne ; SonarQube lancé à part sur un poste | 2. Dette technique |
| Courte charge, puis charge complète | k6, Prometheus | 3. Performance en charge |
| Scans | Trivy, Gitleaks, ZAP | 4. Failles ouvertes et leur âge |
| Pannes provoquées, production | scripts de résilience, Prometheus | 5. Fiabilité du contrôle |

## 5. En cas d'échec

Une étape rouge arrête la suite. Ce n'est pas supposé, c'est essayé : `tests/pipeline-failures/run.sh` introduit un vrai défaut à la fois (test rouge, couverture insuffisante, secret, dépendance vulnérable, chart invalide, réglage Kubernetes dangereux) dans une copie jetable, et vérifie que la bonne étape s'arrête.

Le sixième défaut a montré pourquoi il faut essayer : le scan de la configuration restait vert, car il ne lisait pas nos trois applications, désactivées par défaut dans le chart. Corrigé le 02/01/2027, avec un garde-fou : le scan échoue si elles manquent à son rapport.

Un cas réel sur GitHub : Dependabot a proposé ESLint 10, qu'un module du site ne sait pas encore utiliser. L'installation échoue, `ci-gate` passe au rouge ([pull request 6](https://github.com/Kizz4/Collector-CESI/pull/6)).
