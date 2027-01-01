# Compétences de l'équipe et formation

Lecteurs : la direction de Collector et le jury. Répond à la consigne 1.1.3 et au critère 9.

**Hypothèse à garder en tête :** le contexte (p. 1) donne un lead developer et deux développeurs confirmés avec 5 ans d'expérience, sans détailler leurs compétences. Les niveaux ci-dessous sont des hypothèses de travail, à remplacer par un entretien individuel.

## 1. Compétences nécessaires et niveau actuel

Niveaux : 0 aucun · 1 notions · 2 autonome · 3 référent.

| Domaine | Ce que le projet demande | Requis | Lead | Dev A (back) | Dev B (front) | Écart |
|---|---|---|---|---|---|---|
| Java, Spring Boot, API REST | Services, sécurité des API | 3 | 3 | 2 | 1 | non |
| React, TypeScript, accessibilité | Site, parcours vendeur et admin | 3 | 1 | 1 | 2 | **oui** : aucun référent |
| Données PostgreSQL | Modèle, migrations, requêtes | 2 | 2 | 2 | 1 | non |
| Messagerie, systèmes distribués | RabbitMQ, outbox, idempotence | 2 | 2 | 1 | 0 | **fragile** : une seule personne |
| Tests automatisés | Intégration, contrats, bout en bout | 2 | 2 | 2 | 2 | non |
| CI/CD, conteneurs | Pipelines, images | 2 | 2 | 1 | 1 | **fragile** : une seule personne |
| **Kubernetes, Helm, observabilité** | Déployer, dimensionner, diagnostiquer | 3 | 2 | 0 | 0 | **oui, le plus risqué** |
| **Sécurité applicative** | Menaces, OWASP, OpenID Connect | 3 | 2 | 1 | 1 | **oui** : la sécurité est « de premier plan » |
| Paiement en ligne | Prestataire, PCI DSS | 2 | 1 | 0 | 0 | oui, avant le lot paiement |
| Produit et UX | Besoins, parcours | 2 | 1 | 0 | 1 | couvert par les dirigeants, anciens chefs de projet IT |

**Ce que montre le tableau :** le lead est la seule personne capable de déployer et de dépanner. Son absence bloque la production.

## 2. Combler les écarts

| Écart | Réponse | Quand |
|---|---|---|
| Kubernetes et exploitation | **Recruter** un profil DevOps/SRE confirmé, et **former** les deux développeurs (ci-dessous) | recrutement lancé avant la V1 ; formation dès maintenant |
| Sécurité applicative | **Former** l'équipe ; **audit externe** avant d'ouvrir les paiements | formation au trimestre 1, audit avant le lot paiement |
| Front-end et accessibilité | **Recruter** un développeur front confirmé quand le chat et les notifications démarrent | V2 |
| Paiement | **Acheter** : passer par un prestataire certifié, ne jamais toucher un numéro de carte | lot paiement |

Chaque recrutement reste un profil réaliste : un métier principal et une compétence voisine.

## 3. Action de formation proposée

### « Livrer et dépanner un service sur Kubernetes, en sécurité »

| | |
|---|---|
| **Public** | Les deux développeurs, avec le lead comme tuteur |
| **Pourquoi celle-ci** | C'est l'écart le plus grand (niveau 0 pour 3 requis) et le seul qui peut arrêter la production |
| **Objectif mesurable** | Chacun déploie seul une version, lit le tableau de bord et rétablit le service après une panne provoquée, en moins de 20 minutes |
| **Prérequis** | Docker et la ligne de commande |
| **Format** | 3 jours en présentiel, puis 4 semaines d'accompagnement (une demi-journée par semaine) |
| **Support** | Le prototype Collector lui-même : ses scripts, ses charts, ses pannes provoquées |

| Jour | Contenu | Exercice sur Collector |
|---|---|---|
| 1 | Pods, services, déploiements, sondes, Helm | Installer le prototype sur un Minikube vierge |
| 2 | Montée en charge, mise à jour sans coupure, métriques, journaux | Lancer le test de charge et expliquer chaque courbe du tableau de bord |
| 3 | Sécurité : secrets, politiques réseau, Pod Security, scan d'image | Trouver et corriger trois défauts volontairement introduits |
| Semaines 1 à 4 | En binôme avec le lead | Faire une vraie livraison, puis tenir une semaine d'astreinte simulée |

**Évaluation**
1. Avant et après : le même exercice de dépannage, chronométré.
2. À 1 mois : chacun a livré au moins une version sans aide.
3. À 3 mois : au moins deux personnes au niveau 2 en Kubernetes ; le lead n'est plus un point de blocage.

**Suites** : préparer la certification CKAD pour la personne volontaire ; atelier OWASP Top 10 d'une journée pour toute l'équipe au trimestre suivant.

## 4. Entretenir les compétences

- Revue de code croisée : aucune PR fusionnée par son auteur seul.
- Chaque nouvelle technologie passe par une expérimentation écrite, comme celles de `docs/prototype/experimentation-log.md`.
- Une rotation : chaque mois, une personne différente conduit la livraison.
