# Plan de remédiation

Lecteurs : la direction de Collector, qui arbitre, et l'équipe, qui exécute. Répond à la consigne 1.3 et au critère 8.
Les constats S1 à S10 et leurs preuves sont dans l'[audit](security-audit.md).

## 1. Comment l'ordre est décidé

On ne trie pas par nombre de failles. Trois questions, dans cet ordre :

1. **Qui peut l'exploiter ?** Internet ou tout vendeur passe avant « quelqu'un qui est déjà dans le cluster ».
2. **Pour quel dégât ?** La cote de l'audit, impact × probabilité.
3. **À quel effort ?** À cote égale, l'action la plus courte d'abord.

Exemple : Grafana porte 98 failles hautes, mais personne de l'extérieur ne l'atteint : lot 2. Le filtre de coordonnées n'a aucune faille répertoriée, mais chaque vendeur a une raison de le contourner : lot 1, première ligne.

## 2. Le plan

Les efforts sont des estimations en jours de travail d'une personne, à confirmer par l'équipe.

« DevOps » est le profil à recruter ([compétences](../process/team-skills.md)). S'il n'est pas arrivé, les actions 3, 4 et 6 du lot 1 reviennent au lead, seul à savoir déployer aujourd'hui : il porte alors 6 des 12 jours, et l'ouverture dépend de lui.

### Lot 1 : avant d'ouvrir au public

| Ordre | Action | Constat | Responsable | Effort | On saura que c'est fait quand |
|---|---|---|---|---|---|
| 1 | **Renforcer le filtre de coordonnées** (détail partie 3) | S1, cote 9 | Dev A | 4 j | les 19 formes de la sonde sont devenues des tests, et 2 au plus passent |
| 2 | **Exiger un second facteur pour l'admin**, et une longueur minimale pour tous les mots de passe | S2, cote 6 | Lead | 1 j | une connexion admin sans code est refusée par un test d'acceptation |
| 3 | **Limiter les lectures** par adresse, à l'entrée | S4, cote 6 | DevOps | 1 j | l'essai de charge depuis une seule adresse reçoit des refus 429, et le nombre de copies ne bouge plus |
| 4 | **Envoyer les alertes** dans le Teams de l'entreprise, avec une personne d'astreinte et une commande prête pour remettre en route la file des échecs | S5, cote 6 | DevOps | 1 j | une panne provoquée fait arriver un message en moins de 5 minutes |
| 5 | **Effacer** les événements envoyés après 30 jours et les articles refusés après 90 | S6, cote 6 | Dev A | 2 j | la requête de l'audit rend 0 ligne trop ancienne |
| 6 | **Sauvegarder** la base chaque nuit, chiffrée, hors du cluster ; donner à Keycloak une vraie base | S3, cote 6 | DevOps | 3 j | une restauration complète a été faite et chronométrée |

### Lot 2 : dans les 30 jours après l'ouverture

| Ordre | Action | Constat | Responsable | Effort | On saura que c'est fait quand |
|---|---|---|---|---|---|
| 7 | **Scanner aussi les images tierces** chaque semaine et monter leurs versions | S7, cote 4 | DevOps | 1 j | le scan hebdomadaire liste les 9 images ; toute exception porte une raison et une date de fin |
| 8 | **Sortir les photos de la base** vers un stockage objet, servi par un réseau de diffusion | S4 | Dev A | 5 j | le même essai de charge ne lit plus aucune photo dans PostgreSQL |
| 9 | **Chiffrer et faire tourner les secrets** : coffre du fournisseur, rotation tous les 90 jours | S8, cote 3 | DevOps | 3 j | un mot de passe est changé sans coupure |

### Lot 3 : avant d'ouvrir les paiements

| Ordre | Action | Constat | Responsable | Effort | On saura que c'est fait quand |
|---|---|---|---|---|---|
| 10 | **Test d'intrusion** par un prestataire | limites de l'audit | Lead | achat | aucun constat critique ou haut ouvert |
| 11 | **Chiffrer les échanges internes** (TLS mutuel), après un essai en bac à sable | S9, cote 3 | DevOps | 4 j | une écoute entre deux pods ne montre rien de lisible |
| 12 | **Finir le cloisonnement** : politiques réseau sur `traefik` et `cert-manager`, un échange de nouvel essai par service, images signées et vérifiées à l'installation | S10, cote 2 | DevOps | 3 j | une image non signée est refusée par le cluster |

### En parallèle : le système d'information

Ces risques ne sont pas mesurés : les cotes sont des estimations, et la première chose à faire est de vérifier. L'ordre suit la même règle que l'application.

| Ordre | Action | Pourquoi | Cote estimée | Quand | Responsable | Effort | On saura que c'est fait quand |
|---|---|---|---|---|---|---|---|
| A | **Second facteur** sur tous les comptes Office 365 | Un compte de messagerie volé ouvre tous les autres | 3×2 = 6 | avant l'ouverture | Responsable administratif, avec le lead | 0,5 j | un compte sans second facteur ne peut plus se connecter |
| B | **SPF, DKIM et DMARC** sur le domaine | Empêche un faux email « Collector » d'arriver aux vendeurs | 2×2 = 4 | avant l'ouverture | Lead | 0,5 j | un faux email envoyé pour l'essai est rejeté |
| C | **WordPress** : inventaire, mises à jour automatiques, comptes nommés, adresse distincte de la boutique | Une vitrine piratée enverrait les clients vers une fausse connexion | 2×2 = 4 | 30 jours | Responsable communication, avec le lead | 1 j | aucune extension en retard, aucun compte partagé |
| D | **Administration par VPN**, disques des portables chiffrés | Le wifi est partagé avec les autres entreprises de l'incubateur | 3×1 = 3 | 30 jours | DevOps | 2 j | l'administration est refusée hors du VPN, et chaque portable montre son disque chiffré |

## 3. L'action la plus importante, en détail

**Le problème.** Un vendeur écrit « 06/12/34/56/78 » dans sa description. L'article est mis en ligne, l'acheteur appelle, la vente se fait ailleurs : Collector perd sa commission et l'acheteur sa garantie.

**Ce qu'on fait**

1. **Nettoyer le texte avant de le lire** : chiffres et lettres ramenés à leur forme simple, caractères invisibles retirés, séparateurs ignorés entre deux chiffres.
2. **Élargir les règles** : « arobase », « (at) », nombres en toutes lettres, liens et noms de réseaux sociaux.
3. **Envoyer le doute à l'admin** au lieu de refuser. « 10 figurines de 12 cm, 1977 » ressemble à un numéro ; refuser à tort coûterait des vendeurs.
4. **Lire le texte des photos** dans une seconde étape : effort à chiffrer après un essai en bac à sable.

**Ce qui restera.** Un filtre ne gagne pas seul contre quelqu'un de motivé. L'admin peut déjà **retirer un article en ligne**, avec un motif (US3.4) : c'est le recours d'aujourd'hui. On y ajoute un bouton « signaler » et un contrôle au hasard d'articles en ligne, pour qu'il soit prévenu.

**Pourquoi c'est rapide.** Le filtre est une classe du service de contrôle, derrière un contrat : on la change sans toucher au catalogue, et la sonde existe déjà.

## 4. Ce que le plan change

| Constat | Cote avant | Cote visée | Ce qui reste |
|---|---|---|---|
| S1 Filtre contournable | 9 | 3×1 = 3 | formes encore inconnues |
| S2 Admin sans second facteur | 6 | 3×1 = 3 | vol de l'appareil de l'admin |
| S3 Aucune sauvegarde | 6 | 2×1 = 2 | jusqu'à 24 h de dépôts perdus |
| S4 Lectures sans limite | 6 | 2×2 = 4 | attaque depuis beaucoup d'adresses : réseau de diffusion, lot 2 |
| S5 Alertes muettes | 6 | 2×1 = 2 | panne de la supervision elle-même |
| S6 Données gardées | 6 | 2×1 = 2 | les 30 derniers jours |

À la fin du lot 1, plus aucun constat n'a une cote supérieure à 4. Le lot 1 représente 12 jours de travail.

## 5. Ce qu'on accepte, et jusqu'à quand

| Risque accepté | Raison | Y revenir |
|---|---|---|
| Un attaquant peut bloquer 15 minutes au plus le compte de quelqu'un en se trompant exprès | C'est le prix du blocage posé pendant l'audit ; le second facteur permettra de l'assouplir | à l'action 2 |
| Requêtes jusqu'à 32 Mo, au-dessus du conseil de SonarQube (8 Mo) | 6 photos de 5 Mo sont une exigence du métier ; le dépôt demande un compte et son débit est limité | si les photos sont réduites dans le navigateur |
| Un seul nœud, composants à une copie | Prototype ; une panne de machine arrête tout | à l'hébergement de la production |
| Autorité de certification locale | Le prototype n'a pas de nom de domaine public | à l'hébergement de la production |

## 6. Suivre le plan

- L'indicateur 4 ([failles ouvertes et leur âge](../process/quality-indicators.md)) est relu chaque semaine. Une ligne en retard remonte à la direction.
- Chaque correction arrive avec un test qui échoue sans elle, comme les corrections de l'audit.
- L'audit est rejoué avant chaque version majeure, avec les mêmes sondes : les chiffres se comparent.
