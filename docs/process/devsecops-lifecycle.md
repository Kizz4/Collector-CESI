# Cycle de vie du développement et sécurité (DevSecOps)

Lecteurs : le jury technique et l'équipe de développement. Répond à la consigne 1.1.2.

**Principe** : chaque étape a son contrôle de sécurité, placé au plus tôt là où le défaut coûte le moins cher à corriger. Un contrôle qui peut bloquer bloque ; un contrôle qui informe a un responsable et un délai.

```mermaid
flowchart LR
    P[1 Planifier] --> C[2 Coder] --> B[3 Construire] --> T[4 Tester] --> L[5 Livrer] --> D[6 Déployer] --> O[7 Exploiter] --> S[8 Surveiller]
    S -- incident, mesure, faille --> P
```

## Les huit étapes

| Étape | Ce qu'on fait | Mesure de sécurité | Outil | Bloque | Dans le prototype |
|---|---|---|---|---|---|
| 1. Planifier | User stories avec critères d'acceptation | Analyse de menaces STRIDE de chaque nouvelle fonctionnalité ; un critère de refus par droit d'accès (US1.3, US3.3, US4.3) | `docs/remediation/security-audit.md` | la story n'est pas prête sans | oui |
| 2. Coder | Branche courte, revue par un pair | Contrat d'API écrit avant le code ; secrets cherchés avant le commit ; revue obligatoire | Gitleaks en hook, modèle de PR, protection de `main` | oui | modèle de PR : oui ; hook écrit, à activer une fois par poste (`git config core.hooksPath .githooks`) ; revue par un pair : non (travail individuel) ; protection de `main` : possible sur ce dépôt public, pas encore activée |
| 3. Construire | Compilation, image | Dépendances à version figée ; analyse statique ; image non root, sans outil inutile | SpotBugs, ESLint, Semgrep, Dockerfile multi-étapes | oui | oui |
| 4. Tester | Tests unitaires, d'intégration, de contrat | Tests de refus d'accès avec de vrais jetons signés ; failles des dépendances et de la configuration | JUnit, Testcontainers, Trivy | oui, sur CRITICAL et HIGH corrigeables | oui |
| 5. Livrer | Image étiquetée par commit, versionnée par tag | Scan de l'image finale ; inventaire des composants (SBOM) ; étiquette jamais réécrite | Trivy, CycloneDX, GHCR | oui | scan, inventaire et publication dans GHCR : oui, sur GitHub ; étiquette de version : écrite, pas encore posée ; signature d'image : plan de remédiation |
| 6. Déployer | Helm, mise à jour sans coupure | Pod Security « restricted », politiques réseau en refus par défaut, TLS, secrets hors du dépôt ; test dynamique | Kubernetes, cert-manager, OWASP ZAP | oui | oui, sur un cluster jetable |
| 7. Exploiter | Montée en charge, sauvegarde, astreinte | Moindre privilège par composant ; rotation des secrets ; restauration essayée | RBAC, comptes PostgreSQL et RabbitMQ séparés | non | en partie : sauvegarde et rotation dans le plan de remédiation |
| 8. Surveiller | Métriques, journaux, alertes | Alertes sur les erreurs 5xx, les files d'échec et les délais ; scan hebdomadaire des images du dernier commit de `main` | Prometheus, Grafana, scan planifié | alerte | métriques, tableau de bord et alertes : oui ; scan des images publiées : lancé à la main sur GitHub, sans faille bloquante ; prévu chaque lundi ; envoi des alertes à une personne : plan de remédiation |

## Délais de correction d'une faille

| Gravité | Délai en production | Qui décide d'un report |
|---|---|---|
| Critique, exploitable | 24 h | Le lead developer et la direction |
| Haute | 7 jours | Le lead developer |
| Moyenne | 30 jours | L'équipe, à la planification |
| Basse | à la prochaine montée de version | L'équipe |

Une exception est écrite, avec sa raison et sa date de fin. Sans date de fin, elle n'est pas acceptée.

## Définition de « prêt » et de « fini »

- **Prêt** : user story, critères d'acceptation dont les refus d'accès, données personnelles touchées nommées, contrat d'API ou d'événement écrit.
- **Fini** : critères automatisés et verts, seuils de couverture tenus, aucun contrôle bloquant en rouge, métrique ou journal prévu, documentation à jour.

## Données personnelles

Le contexte interdit l'échange d'emails et de téléphones (p. 2). Trois choix appliquent le principe de minimisation du RGPD :
- le service de contrôle ne reçoit pas l'identité du vendeur ;
- les photos sont réencodées, ce qui retire la position GPS écrite par un téléphone ;
- les journaux ne contiennent ni jeton, ni description d'article.
