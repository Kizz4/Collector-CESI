# Audit de sécurité de la version 1

Lecteurs : le jury technique et la direction de Collector. Répond à la consigne 1.3 et au critère 8.
Audit mené le 01/01/2027 sur la version déployée dans le cluster. Les actions qui en découlent sont dans le [plan de remédiation](remediation-plan.md).

## 1. Ce qu'on protège

| Bien | Ce que sa perte coûte à Collector |
|---|---|
| La règle « pas de contact direct » | La commission de 5 %, et la garantie promise aux acheteurs (contexte p. 2) |
| Le droit de publier | Un article non contrôlé en vitrine engage la réputation de la marque |
| Les comptes, surtout celui de l'admin | Publier ou refuser à la place de Collector |
| Les articles et les photos | Le catalogue est le produit ; sans copie de secours, sa perte est définitive |

## 2. Comment on a cherché

| Moyen | Ce qu'il a examiné | Résultat |
|---|---|---|
| SonarQube, Semgrep, SpotBugs | 4 840 lignes de code | 1 défaut exploitable (F1), corrigé |
| Trivy | Nos images et dépendances | 0 faille critique ou haute corrigeable |
| Trivy, à la main | 9 images tierces | 1 critique, 149 hautes (partie 5) |
| Gitleaks | Tous les fichiers du dépôt | 0 secret |
| OWASP ZAP, analyse passive | 6 adresses du site | 0 échec, 4 avertissements sans danger |
| Sondes écrites pour l'audit (`tests/security-probes`) | Filtre de coordonnées, photos, mots de passe, envoi massif | 3 constats (S1, F2, F3) |
| Essai de charge et pannes | Comportement sous pression | 2 constats (S3, S4) |
| Lecture des menaces (STRIDE), puis relecture du projet entier | La fonctionnalité, étape par étape ; les réglages | partie 3 ; 2 constats (F4, F5) |

## 3. Menaces sur « mettre en ligne un article »

| Menace | Scénario pour Collector | Ce qui protège déjà | Ce qui reste |
|---|---|---|---|
| **Usurpation** | Deviner le mot de passe de l'admin | PKCE, jeton de 5 minutes, blocage après 10 échecs | Pas de double authentification (S2) |
| **Falsification** | Modifier l'article d'un autre | Propriétaire vérifié sur chaque article (US4.3) | — |
| **Répudiation** | « Ce n'est pas moi qui ai accepté cet article » | L'admin et l'heure sont gardés sur l'article | Seule la dernière décision est gardée |
| **Divulgation** | Récupérer un téléphone ou une position GPS | Filtre de coordonnées, photos réencodées, journaux sans description | Filtre contournable (S1) ; données refusées gardées (S6) |
| **Déni de service** | Saturer le dépôt ou le catalogue | Débit limité par adresse sur les écritures et la connexion (F3), taille limitée, montée en charge | Lectures sans limite (S4) |
| **Élévation de droits** | Un vendeur tranche à la place de l'admin | Tout ce qui n'est pas listé est refusé ; rôles vérifiés par l'API (US3.3) | — |

## 4. Les constats

Cote = impact × probabilité, de 1 à 3 chacun. « Exposé à » dit qui peut exploiter le défaut : c'est ce qui départage deux cotes égales.

### Corrigés pendant l'audit

| # | Constat | Preuve avant | Preuve après |
|---|---|---|---|
| F1 | Une description de 5 000 caractères bien choisie arrête le contrôle de **tous** les articles, et il retombe à chaque redémarrage | 2 messages bloqués, 0 verdict, sonde de vie à 503 ([essai](evidence/hostile-description.md)) | 2 verdicts, sonde à 200, deux tests de non-régression |
| F2 | Rien n'arrête un essai de mots de passe en série | 30 mauvais mots de passe en 10 s, puis le bon accepté | Le bon est refusé aussi : compte bloqué pour un temps ([essai](evidence/password-guessing.md)) |
| F3 | Un inconnu sans compte peut empêcher tous les vendeurs de déposer : la limite de débit valait pour tout le monde ensemble | 9 dépôts d'un vendeur sur 10 refusés pendant l'envoi massif d'un autre | 0 sur 10 ([essai](evidence/flooded-deposits.md)) |
| F4 | L'admin avait le même mot de passe que les comptes de démonstration : connaître l'un donnait l'autre | un seul Secret pour les quatre comptes | un Secret à part ; le mot de passe commun est refusé pour l'admin |
| F5 | Rien ne permettait de retirer un article en ligne, alors que le filtre se contourne (S1) | aucune route, aucun bouton | l'admin le retire avec un motif (US3.4) |

### Ouverts

| # | Constat | Preuve | Exposé à | Cote |
|---|---|---|---|---|
| S1 | **Le filtre de coordonnées se contourne.** « 06/12/34/56/78 », « camille @ mail.fr », « zéro six » passent. Les photos ne sont pas lues : un numéro écrit sur l'image passe aussi | 16 formes sur 19 passent ([sortie de la sonde](evidence/filter-probes.md)) | tout vendeur | 3×3 = **9** |
| S2 | **Un mot de passe suffit pour être admin.** Ni second facteur, ni règle sur la qualité du mot de passe | `collector-realm.json` | Internet | 3×2 = **6** |
| S3 | **Aucune sauvegarde.** PostgreSQL a une seule copie et un seul volume ; les comptes Keycloak vivent dans le pod | charts `data` et `collector` | panne, erreur humaine | 3×2 = **6** |
| S4 | **Les lectures n'ont pas de limite de débit.** Une seule adresse a tenu 1 455 requêtes par seconde en moyenne et porté le catalogue à son maximum de 5 copies | [essai de charge](../prototype/measurements.md) | Internet | 2×3 = **6** |
| S5 | **Les alertes ne préviennent personne.** Cinq alertes existent, aucune n'est envoyée | chart `monitoring`, sans Alertmanager | toute attaque | 2×3 = **6** |
| S6 | **Les données refusées sont gardées sans limite.** Les 259 événements envoyés étaient toujours en base, dont 10 dépôts refusés pour un email ou un téléphone | requêtes ci-dessous | fuite de la base, RGPD | 2×3 = **6** |
| S7 | **Les images tierces ne sont pas surveillées.** La chaîne ne scanne que les nôtres | partie 5 | selon l'image | 2×2 = **4** |
| S8 | **Les secrets ne changent jamais** et sont lisibles dans la base du cluster, qui n'est pas chiffrée | `kube-apiserver` sans `encryption-provider-config` | accès au cluster | 3×1 = **3** |
| S9 | **HTTP et AMQP en clair** entre les pods | schéma d'architecture | pod compromis | 3×1 = **3** |
| S10 | **Cloisonnement interne incomplet** : `traefik` et `cert-manager` sans politique réseau ; un service peut écrire dans la file d'un autre ; images non signées | essais 1 et 3 du [journal](../prototype/experimentation-log.md) | pod compromis | 2×1 = **2** |

Les requêtes de S6, à rejouer après l'action 5 du plan. La première doit alors rendre 0, la seconde aussi :

```sql
SELECT count(*) FROM outbox_event WHERE sent_at < now() - interval '30 days';

SELECT count(DISTINCT a.id) FROM article a JOIN article_reason r ON r.article_id = a.id
WHERE a.status = 'REJECTED' AND a.submitted_at < now() - interval '90 days'
  AND r.code IN ('EMAIL_FOUND', 'PHONE_FOUND');
```

Sans la condition de date, elles donnent le total gardé.

## 5. 150 failles dans les images tierces, et pourquoi elles ne passent pas devant

| Image | Critiques | Hautes | Un visiteur peut-il les atteindre ? |
|---|---|---|---|
| Grafana 13.4.1 | 0 | 98 | Non : pas publiée, accès par l'équipe seulement |
| PostgreSQL 17.12 | 1 | 32 | Non : 30, dont la critique, sont dans `gosu`, qui ne sert qu'à un démarrage en root ; le pod ne l'est pas |
| Prometheus 3.17.0 | 0 | 12 | Non : pas publiée |
| RabbitMQ, Traefik | 0 | 3 + 3 | Non : `wget` de BusyBox, que ces programmes n'appellent pas |
| Keycloak 26.8.4 | 0 | 1 | Non : autorité de certification à retirer, or Keycloak n'ouvre aucune connexion TLS sortante |
| cert-manager (3 images) | 0 | 0 | — |

Ces 150 lignes sont en fait 39 failles différentes ([liste](evidence/third-party-images.md)), souvent répétées d'un programme à l'autre. Une seule n'a pas de correctif (Keycloak). Les 39 dépassent notre propre délai de 7 jours, la plus ancienne a 394 jours : c'est le signe que personne ne les regardait (S7). La colonne de droite est **déduite** de l'architecture et de l'usage de chaque programme, pas d'un essai d'exploitation.

**Ce qu'il faut en retenir.** Trier par nombre de failles mettrait Grafana en premier et oublierait S1, que Trivy ne peut pas voir. On trie donc par exposition : qui peut l'exploiter, avec quel accès, pour quel dégât.

## 6. Ce que l'essai de charge apprend sur la sécurité

1. **Le catalogue tient, mais n'importe qui peut le faire grossir.** Aucune erreur sur 442 112 requêtes, mais une seule machine a suffi pour occuper les 5 copies. Avec dix machines, il n'y a plus de réserve (S4).
2. **La faiblesse est dans la première minute.** Le temps qu'arrivent les nouvelles copies, la réponse la plus lente atteint 1,2 à 3,8 s selon l'essai (6,9 s avant correction). Une attaque par à-coups viserait ce moment.
3. **La base est partagée par toutes les copies** et sert aussi les photos : ajouter des copies ne la soulage pas.

## 7. Le reste du système d'information

Ces éléments viennent du contexte (p. 1). Ils n'ont **pas été audités** : ce sont des risques à vérifier, pas des constats.

| Élément | Risque à vérifier | Pourquoi il touche l'application |
|---|---|---|
| Site vitrine WordPress | Extensions et thème en retard de correctifs, comptes partagés | Même marque : une page piégée enverrait les clients vers une fausse connexion |
| Office 365 et Exchange | Comptes sans second facteur, SPF/DKIM/DMARC absents | Un email « Collector » falsifié vise les vendeurs ; la messagerie réinitialise les autres accès |
| Wifi de l'incubateur | Réseau partagé avec d'autres entreprises | L'équipe administre la production depuis ce réseau |
| Portables Windows 11 | Disque non chiffré, droits d'administrateur | Un portable perdu contient des accès et du code |

## 8. Ce que cet audit ne dit pas

- Personne n'a mené de test d'intrusion. À faire avant d'ouvrir les paiements.
- ZAP n'a vu que le site : ni `/api`, ni `/auth`, ni une page après connexion.
- Les sondes cherchent ce que nous avons imaginé. Les 19 formes de contournement ne sont pas une liste complète.
