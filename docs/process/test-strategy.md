# Stratégie de test

Lecteurs : le jury technique et l'équipe. Répond aux consignes 1.1.2 et 1.2.3 et au critère 7.

**Principe** : on teste d'abord ce qui coûte cher quand ça casse. Pour Collector, c'est publier un article qui n'a pas été contrôlé, perdre un dépôt, ou laisser quelqu'un agir à la place d'un autre.

## 1. Les risques, et le test qui les couvre

Cote = probabilité × impact, chacun de 1 à 3 (estimation, pas une mesure).

| # | Risque | Cote | Test | Où |
|---|---|---|---|---|
| R1 | Un article non contrôlé apparaît dans le catalogue | 2×3 | Intégration sur chaque état ; acceptation US5.1 et US5.3 | catalog |
| R2 | Un dépôt est perdu quand le contrôle ou RabbitMQ est arrêté | 3×3 | Intégration de l'outbox ; pannes provoquées (US1.4) | catalog, cluster |
| R3 | Un vendeur lit ou modifie l'article d'un autre | 2×3 | API avec de vrais jetons signés (US4.3) | catalog |
| R4 | Un acheteur ou un vendeur tranche à la place de l'admin | 2×3 | API par rôle (US3.3) | catalog |
| R5 | Un téléphone ou un email passe le contrôle | 3×2 | Tests paramétrés, vrais et faux positifs | moderation |
| R6 | Un message reçu deux fois ou en retard change un article déjà corrigé | 2×2 | Domaine : révision différente, verdict ignoré | catalog |
| R7 | Un fichier piégé est accepté comme photo | 2×3 | Contenu qui ne correspond pas à l'extension, image géante, fichier tronqué | catalog |
| R8 | Les deux services ne se comprennent plus | 2×3 | Contrats : mêmes schémas et mêmes exemples des deux côtés | les deux |
| R9 | Le catalogue ralentit ou tombe en charge | 2×2 | Charge avec seuils ; montée et descente des copies | cluster |
| R10 | Une mise à jour coupe le service | 2×2 | Déploiement sous charge | cluster |

## 2. Types de tests, outils et responsables

| Type | Ce qu'il prouve | Outil | Quand | Qui l'écrit | Qui lit le résultat | Dans le prototype |
|---|---|---|---|---|---|---|
| Unitaire | Une règle métier, seule | JUnit, Vitest | à chaque PR, moins de 2 min | développeur | développeur | oui |
| Intégration | Un service avec sa vraie base et son vrai RabbitMQ | Testcontainers | à chaque PR, moins de 5 min | développeur | développeur | oui |
| Contrat | Les messages respectent `contracts/` des deux côtés ; le site est compilé avec les types du contrat de l'API | schémas JSON, OpenAPI | à chaque PR | développeur | les deux équipes de service | oui ; les réponses de l'API ne sont pas comparées au contrat par un test |
| Analyse statique | Fautes probables, failles de code | SpotBugs, ESLint, Semgrep | à chaque PR | — | développeur, lead | oui |
| Sécurité des composants | Failles connues, secrets, configuration | Trivy, Gitleaks | à chaque PR, chaque semaine | — | lead | oui |
| Acceptation | Les 18 critères du backlog, sur l'application déployée | Playwright | à chaque fusion | développeur, avec la direction | direction | oui |
| Charge | Seuils de temps et d'erreurs, montée des copies | k6 | court à chaque fusion, complet avant une version | DevOps | lead, direction | oui |
| Résilience | Reprise après panne, sans perte | scripts sur le cluster | à chaque fusion | DevOps | lead | oui |
| Sécurité dynamique | Défauts visibles de l'extérieur | OWASP ZAP | à chaque fusion | — | lead | oui, analyse de base |
| Non-régression | Un défaut corrigé ne revient pas | un test ajouté avec la correction | à chaque PR | développeur | développeur | oui, c'est une règle |
| Accessibilité | Contrastes, clavier, lecteur d'écran | axe, essai manuel | avant une version | front | responsable de communication | en partie, règles ESLint |
| Conformité (RGPD, paiement) | Obligations légales | audit | avant le lot paiement | prestataire | direction | non |

## 3. Forme de l'effort

Beaucoup de tests d'intégration par service, des tests unitaires là où il y a des règles, peu de tests de bout en bout.

La raison : les défauts coûteux de Collector sont aux frontières (base, messages, jetons). Un faux RabbitMQ ou une fausse base ne fait que répéter ce que le développeur a supposé.

## 4. Critères d'arrêt

| Sortie attendue | Seuil | Sinon |
|---|---|---|
| Tests | 100 % verts, aucun test ignoré | la fusion est bloquée |
| Couverture par service | 80 % des lignes, 70 % des branches | la fusion est bloquée |
| Critères d'acceptation automatisés | 18 sur 18 | la version ne part pas |
| Failles critiques ou hautes corrigeables | 0 | la fusion est bloquée |
| Charge | p95 sous 500 ms, moins de 1 % d'erreurs | la version ne part pas |

## 5. Ce qu'on accepte de ne pas tester, et ce qui ferait y revenir

| Renoncement | Raison | Y revenir quand |
|---|---|---|
| Plusieurs navigateurs et téléphones réels | Prototype, un navigateur suffit à prouver le parcours | ouverture au public |
| Charge de longue durée (plusieurs heures) | Un poste de travail n'est pas représentatif | un hébergement cible existe |
| Perte d'un nœud entier | Minikube n'en a qu'un | cluster à plusieurs nœuds |
| Test d'intrusion par une personne | Demande un prestataire | avant d'ouvrir les paiements |
