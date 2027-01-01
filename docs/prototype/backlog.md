# Exigences et backlog du prototype

Lecteurs : le jury technique et l'équipe de développement.
Sources : `Individuel/contexte_Collector.pdf` (« contexte ») et `Individuel/Consignes eval bloc Superviser et Assurer Développment.pdf` (« consignes »).

## 1. Exigences fonctionnelles reformulées

| # | Exigence | Source | Dans le prototype |
|---|---|---|---|
| E1 | Un visiteur parcourt le catalogue sans compte | contexte p. 2 | **oui** |
| E2 | Vendre ou acheter demande une inscription ; un acheteur peut aussi être vendeur | contexte p. 2 | comptes préchargés, rôles appliqués |
| E3 | Un article publié a des photos, une description précise, un prix et d'éventuels frais de port | contexte p. 2 | **oui** |
| E4 | Un article n'est proposé à la vente qu'après contrôle, automatisé le plus possible | contexte p. 2 | **oui, c'est la fonctionnalité choisie** |
| E5 | Le système empêche l'échange d'informations personnelles (email, téléphone) | contexte p. 2 | **oui**, dans le titre et la description |
| E6 | L'application s'intègre à un outil de détection de fraude ou d'anomalie, interne ou acheté | contexte p. 2 | **oui**, pour le prix trop élevé ; « vendeur suspect » non |
| E7 | L'admin gère le back-office : catégories, suppression d'articles ou de vendeurs | contexte p. 2 | **en partie** : il tranche les cas douteux et retire un article en ligne ; ni catégories, ni vendeurs |
| E8 | Paiement par carte sur le site, commission de 5 % | contexte p. 1 et 2 | non |
| E9 | Chat entre acheteur et vendeur, modéré par l'admin | contexte p. 2 | non |
| E10 | Notifications et recommandations selon les centres d'intérêt | contexte p. 2 | non |
| E11 | Une variation de prix est signalée aux acheteurs intéressés et à la détection de fraude | contexte p. 2 | non ; l'architecture la prépare |
| E12 | Plusieurs boutiques par vendeur, identifié comme particulier | contexte p. 2 | mention « vendeur particulier » seulement |
| E13 | Internationalisation et accessibilité | contexte p. 2 | accessibilité **en partie** (règles vérifiées à chaque construction, pas d'essai avec un lecteur d'écran) ; traduction non, mais l'API rend des codes, pas des phrases, pour la permettre |
| E14 | Ajouter vite de nouvelles fonctionnalités (enchères, événements en direct) | contexte p. 2 et 3 | **oui**, par le découpage en services et les événements |
| E15 | La sécurité est de premier plan | contexte p. 3 | **oui** |
| E16 | Acheteurs et vendeurs se notent et retrouvent l'historique de leurs achats et ventes | contexte p. 2 | non ; il faut d'abord la vente (E8) |
| E17 | Des publicités ciblées sont intégrées automatiquement sur des sites partenaires | contexte p. 2 | non |

### Exigences non fonctionnelles retenues

| # | Exigence | Mesure visée |
|---|---|---|
| NF1 | Le catalogue reste rapide en charge | 95 % des réponses sous 500 ms, moins de 1 % d'erreurs |
| NF2 | Une panne du contrôle ne bloque pas les vendeurs | aucun dépôt perdu, reprise automatique |
| NF3 | Un déploiement ou la perte d'un pod ne coupe pas le catalogue | aucune requête en échec |
| NF4 | Aucune faille critique ou haute corrigeable n'est livrée | 0 dans les images et les dépendances |
| NF5 | Le site est disponible 99,5 % du temps, soit 3 h 39 d'arrêt par mois au plus (valeur proposée, à confirmer par la direction) | pas encore mesurable : le prototype n'est pas ouvert au public |

## 2. La fonctionnalité : mettre en ligne un article après contrôle automatique

Camille dépose une figurine Star Wars à 80 €. Un service séparé la contrôle. Si tout est bon, Sacha la voit dans le catalogue, sans compte.

### Les quatre états d'un article

```mermaid
stateDiagram-v2
    [*] --> EnControle : dépôt (US1)
    EnControle --> EnLigne : toutes les règles passent (US2)
    EnControle --> Refuse : coordonnées ou description trop courte (US2)
    EnControle --> AVerifier : seul le prix est anormal (US2)
    AVerifier --> EnLigne : l'admin accepte (US3)
    AVerifier --> Refuse : l'admin refuse avec un motif (US3)
    Refuse --> EnControle : le vendeur corrige (US4)
    EnLigne --> Refuse : l'admin retire l'article avec un motif (US3)
    EnLigne --> [*]
```

## 3. User stories

### US1. Déposer un article
*En tant que vendeur, je veux déposer un article afin de le proposer à la vente.*

| Critère | Étant donné | Quand | Alors |
|---|---|---|---|
| US1.1 | un vendeur connecté | il envoie titre, catégorie, 2 à 6 photos, description, prix et frais de port (0 € accepté) | l'article est enregistré « en contrôle » |
| US1.2 | un vendeur connecté | un champ manque, ou un fichier n'est pas une image JPEG ou PNG de 5 Mo maximum | le dépôt est rejeté et chaque erreur est indiquée |
| US1.3 | une personne non connectée, ou sans le rôle vendeur | elle tente un dépôt | il est refusé et rien n'est enregistré |
| US1.4 | le service de contrôle est arrêté | un vendeur dépose un article | le dépôt est accepté, puis contrôlé au redémarrage |

### US2. Contrôler automatiquement un article
*En tant que Collector, je veux contrôler chaque article sans intervention humaine afin de garantir la qualité du catalogue.*

| Critère | Étant donné | Quand | Alors |
|---|---|---|---|
| US2.1 | un article « en contrôle » | le titre ou la description contient un email ou un téléphone | il passe « refusé » avec ce motif |
| US2.2 | un article « en contrôle » | sa description fait moins de 50 caractères | il passe « refusé » avec ce motif |
| US2.3 | un article « en contrôle » | seul le prix dépasse le plafond de sa catégorie | il passe « à vérifier » |
| US2.4 | un article « en contrôle » | toutes les règles sont respectées | il passe « en ligne » sans action humaine |

### US3. Trancher un cas douteux
*En tant qu'admin, je veux accepter ou refuser un article « à vérifier », et retirer un article qui n'aurait pas dû passer, afin de ne traiter que les cas douteux.*

| Critère | Étant donné | Quand | Alors |
|---|---|---|---|
| US3.1 | un admin connecté | il ouvre sa liste | il voit uniquement les articles « à vérifier », avec la raison |
| US3.2 | un article « à vérifier » | l'admin accepte, ou refuse avec un motif obligatoire | l'article passe « en ligne » ou « refusé » |
| US3.3 | un vendeur ou un acheteur connecté | il tente cette action | elle est refusée |
| US3.4 | un article « en ligne » | l'admin le retire, avec un motif obligatoire | il passe « refusé », quitte le catalogue, et son vendeur voit le motif |

### US4. Suivre et corriger ses articles
*En tant que vendeur, je veux voir l'état de mes articles afin de corriger ceux qui sont refusés.*

| Critère | Étant donné | Quand | Alors |
|---|---|---|---|
| US4.1 | un vendeur connecté | il ouvre son espace | il voit ses articles, leur état et le motif d'un refus |
| US4.2 | un article refusé | son vendeur le corrige | il repasse « en contrôle » |
| US4.3 | un article d'un autre vendeur | il tente d'en voir le suivi ou de le modifier | l'accès est refusé |

### US5. Consulter le catalogue
*En tant que visiteur, je veux parcourir les articles sans compte afin de trouver un objet.*

| Critère | Étant donné | Quand | Alors |
|---|---|---|---|
| US5.1 | un visiteur sans compte | il ouvre le catalogue | il voit seulement les articles « en ligne » |
| US5.2 | un article « en ligne » | il l'ouvre | il voit photos, description, prix et frais de port |
| US5.3 | un article qui n'est pas en ligne | il demande son adresse | il obtient « introuvable » |

## 4. Règles de contrôle

| Règle | Valeur | Origine |
|---|---|---|
| Coordonnées interdites | email, téléphone français ou international | contexte p. 2 |
| Description minimale | 50 caractères | valeur proposée, « description précise » n'est pas chiffrée |
| Photos | 2 à 6, JPEG ou PNG, 5 Mo chacune | « des photos » au pluriel ; les limites protègent le service |
| Prix anormal | plafond par catégorie | contexte p. 2, « prix trop élevée » |

**Pourquoi un plafond par catégorie** et non un écart avec le prix moyen : la règle est prévisible, se teste seule et marche dès le premier article d'une catégorie. Sa limite : un prix gonflé qui reste sous le plafond passe.

Plafonds de départ, réglés dans la configuration du service de contrôle : figurines 500 €, baskets 800 €, posters 300 €, cassettes vidéo 150 €.

## 5. Laissé de côté

- L'inscription et la gestion des catégories : comptes et catégories sont préchargés.
- La modification d'un article en ligne : elle contournerait le contrôle.
- La détection d'un « vendeur suspect » : elle demande un historique des ventes.
- Le paiement, le chat, les notifications et les boutiques (E8 à E12).
