# Journal d'expérimentation

Essais joués le 01/01/2027 sur le poste de développement. Les sorties sont abrégées. Tout ce qui
n'a pas été observé est écrit « pas vu ».

## Environnement commun

| Élément | Valeur |
|---|---|
| Machine | Intel i5-13600KF (20 fils), 31 Gio de RAM, Fedora 44, noyau 7.2.15 |
| Docker | 29.9.3, mode rootless |
| Minikube / Kubernetes | 1.39.0 / v1.37.0, containerd 2.3.4, pilote docker, profil `collector` |
| Limites du nœud | 4 CPU et 7168 Mio (vérifiées par `docker inspect collector` : `NanoCpus` 4e9, `Memory` 7516192768) |
| Helm | 4.3.3 |
| Addons | metrics-server 0.9.0 (mesure toutes les 15 s au lieu de 60) |
| Plateforme | Gateway API 1.7.1, Traefik 3.8.3 (chart 43.4.0), cert-manager 1.22.0 |
| Applications installées | PostgreSQL 17.12-alpine, RabbitMQ 4.4.2-management-alpine, Keycloak 26.8.4 |
| Supervision | Prometheus 3.17.0, Grafana 13.4.1 |

Reproduire depuis la racine du dépôt :

```bash
bash infra/cluster/start-cluster.sh
bash infra/cluster/deploy.sh
```

## Essai 1 : cluster, politiques réseau et HPA

### 1a. Le CNI par défaut applique-t-il les NetworkPolicy ?

**Hypothèse.** `kindnet`, le CNI par défaut de Minikube avec containerd, pourrait ignorer les
NetworkPolicy. Il faudrait alors Calico.

**Étapes.** Espace de noms d'essai, un pod `server` (httpd de `busybox:1.37.0`, port 8080) et un pod
`client`. Même requête (`wget -T 5 http://server:8080/` depuis `client`) avant et après chaque
politique : refus de toute entrée (`podSelector: {}`, `policyTypes: [Ingress]`), puis autorisation
de `client` vers `server:8080` ; refus de toute sortie de `client`, puis autorisation du DNS et de
`server:8080`.

**Observé** (`kindnetd:v20260820-69b56db7`) :

| Situation | Résultat |
|---|---|
| sans politique | `ok` |
| refus de l'entrée | `wget: download timed out` |
| entrée autorisée depuis `client` | `ok` |
| refus de la sortie | `wget: bad address 'server:8080'` (le DNS aussi est coupé) |
| sortie autorisée vers DNS et `server` | `ok` |

**Décision.** Garder `kindnet` : il applique l'entrée et la sortie. Calico n'est pas ajouté.

### 1b. Les politiques de l'application

**Hypothèse.** « Refus par défaut puis flux nommés » dans l'espace de noms `collector` laisse passer
les seuls flux du plan.

**Commande.** `bash infra/cluster/checks/check-network-policies.sh`. Le script crée des pods d'essai
portant l'étiquette d'un service (jamais « prêts », donc sans trafic) et essaie une connexion TCP.

**Observé** (12 essais sur 12 conformes) :

| Depuis | Vers | Résultat |
|---|---|---|
| étiquette `moderation-service` | `rabbitmq:5672` | passe |
| étiquette `moderation-service` | `postgresql:5432`, `keycloak:8080` | refusé |
| étiquette `catalog-service` | `postgresql:5432`, `rabbitmq:5672`, `keycloak:8080` | passe |
| étiquette inconnue | `rabbitmq:5672`, `postgresql:5432` | refusé |
| étiquette `catalog-service` | `1.1.1.1:443` (Internet) | refusé |
| témoin : pod de l'espace `default` | `1.1.1.1:443` | passe |
| pod de l'espace `default` | `rabbitmq` et `postgresql` de `collector` | refusé |

**Limite.** Ces pods d'essai prouvent les politiques par étiquette, pas les vrais services, pas
encore installés. Les flux de Traefik vers `catalog-service` et `web` ne sont pas vus. Les espaces
`traefik` et `cert-manager` n'ont pas de politique. Ces limites sont levées plus bas
(« Application complète ») : le script essaie maintenant depuis les vrais pods.

### 1c. Le HPA monte et redescend-il ?

**Hypothèse.** Avec `metrics-server` à 15 s, le HPA ajoute des copies en moins d'une minute.

**Étapes.** Déploiement jetable `busybox` (demande 50m de CPU, limite 200m), HPA 1 à 4 à 70 %.
Charge : `timeout 150 sh -c 'while :; do :; done'` dans le premier pod. Relevé `kubectl get hpa`
toutes les 15 s.

**Observé.**

| Heure (UTC) | CPU mesuré / cible | Copies |
|---|---|---|
| 14:42:38 | 2 % / 70 % (début de la charge) | 1 |
| 14:43:22 | 400 % / 70 % (événement `New size: 4`) | 4, soit 44 s après |
| 14:44:09 à 14:45:24 | 101 % / 70 % | 4 (maximum) |
| 14:45:54 | 2 % / 70 % | 4 |
| 14:50:37 | événement `New size: 1; reason: All metrics below target` | 1 |

**Difficulté.** Juste après la création, le HPA émet `failed to get cpu utilization: no metrics
returned` pendant une quinzaine de secondes : sans conséquence, les premières mesures arrivent
ensuite.

**Décision.** Garder les réglages par défaut du HPA. La descente attend environ 5 minutes (fenêtre de
stabilisation) : le test de charge devra en tenir compte.

### 1d. Mémoire du cluster

| Moment | `docker stats collector` | `kubectl top nodes` |
|---|---|---|
| Cluster vide, environ 2 min après le démarrage | 591 Mio | 580 Mi |
| Avec plateforme, PostgreSQL, RabbitMQ et Keycloak, au repos | 2,2 Gio | 2251 Mi |

Plus gros pods au repos : `kube-apiserver` 707 Mi, Keycloak 547 Mi, controller-manager 105 Mi,
RabbitMQ 101 Mi. Traefik 37 Mi, les trois pods cert-manager 97 Mi en tout. La mesure « vide » est
prise tôt : l'API server n'avait pas encore atteint son régime. Les services applicatifs ne sont pas
comptés.

## Essai 2 : entrée HTTPS, cert-manager et Keycloak derrière `/auth`

**Hypothèse.** Traefik (API Gateway) avec un certificat d'une autorité locale donne une seule adresse
HTTPS, `https://collector.localhost:30443`, avec Keycloak sous `/auth` en mode production (`start`).

**Étapes.** Installées par `deploy.sh` : définitions Gateway API (téléchargement contrôlé par
empreinte SHA-256), Traefik en NodePort 30443 publié par Minikube sur `127.0.0.1`, cert-manager,
autorité locale (`certificate-authority.yaml`), puis `charts/collector` : certificat, Gateway, routes,
Keycloak avec import du realm. Vérification : `bash infra/cluster/checks/check-https.sh`.

**Observé** (18 contrôles sur 18) :

| Contrôle | Résultat |
|---|---|
| chaîne et nom du certificat, vérifiés par `openssl` avec l'autorité locale | `Verification: OK` |
| sans l'autorité : `curl` | erreur 60, `unable to get local issuer certificate` |
| TLS 1.1 / 1.2 / 1.3 | refusé / accepté / accepté |
| émetteur de `/.well-known/openid-configuration` | `https://collector.localhost:30443/auth/realms/collector` |
| `/auth/admin`, `/auth/metrics`, `/auth/health`, `/auth/realms/master`, chemin avec `../` | 404 |
| en-tête HSTS | `max-age=31536000` |
| connexion de `camille` (code + PKCE) | audience `catalog-service`, rôles `BUYER,SELLER`, jeton de 300 s |
| connexion directe par mot de passe | `unauthorized_client` |

Limite de débit sur les pages de connexion : 60 requêtes d'un coup sur `login-actions` donnent
20 réponses de Keycloak (400, requête sans session) et **40 refus 429**. 60 requêtes d'un coup sur
`/auth/realms/collector`, non limité : 60 réponses 200.

### Difficulté 1 : la version TLS minimale n'agissait pas (échec)

**Premier essai.** `tlsOptions.default.minVersion: VersionTLS12` dans les valeurs du chart Traefik.
TLS 1.1 était bien refusé, ce qui laissait croire que le réglage marchait.

**Contre-épreuve.** Réglage passé à `VersionTLS13` : TLS 1.2 **toujours accepté** (quatre essais sur
40 s). Le refus de TLS 1.1 venait donc du défaut de Traefik, pas de notre réglage.

**Cause.** Avec l'API Gateway, Traefik crée des réglages TLS propres à chaque écoute
(journal : `TLS options "listener-websecure-https-…@kubernetesgateway"`) ; la `TLSOption` nommée
`default` ne s'y applique pas.

**Correction.** Réglage sur l'écoute de la Gateway (clé lue dans le code de Traefik 3.8.3) :

```yaml
tls:
  options:
    traefik.io/tls-min-version: VersionTLS12
```

**Contre-épreuve après correction.** `tlsMinVersion=VersionTLS13` : TLS 1.2 refusé
(`alert protocol version`) ; retour à `VersionTLS12` : accepté. La `TLSOption` inutile a été retirée.

### Autres observations

- Au démarrage de la Gateway, Traefik a écrit quelques erreurs `middleware "collector-hsts@kubernetescrd"
  does not exist` : la route est lue avant le Middleware. Elles cessent d'elles-mêmes (HSTS présent
  ensuite).
- Keycloak démarre en mode `start` avec sa base locale (`KC_DB=dev-file`) et sa racine en lecture
  seule, à condition de copier `lib/quarkus` dans un volume (repris de GoodFood). Base recréée à
  chaque pod : les comptes viennent du realm, les clés de signature changent.

**Décision.** Garder Traefik par Gateway API. Publier seulement `/auth/realms/collector` et
`/auth/resources`, plus strict que « tout `/auth` sauf l'administration » : le realm `master` n'est pas
exposé.

**Pas vu à ce moment.** Le rendu de la page de connexion dans un navigateur ; la limite de débit et
la taille maximale sur `/api` (pas encore d'API). Vus depuis : voir « Application complète », où les
chemins non publiés répondent aussi 403 et non plus 404.

## Essai 3 : RabbitMQ dans Kubernetes

**Hypothèse.** Sur un StatefulSet à un seul pod avec volume, les messages persistants d'une file
*quorum* survivent au redémarrage du broker ; un message refusé va dans `.dlq` ; un compte n'atteint
pas la file d'un autre service.

**Commande.** `bash infra/cluster/checks/check-rabbitmq.sh` : client AMQP (`pika` 1.3.2) à travers un
`kubectl port-forward`, avec les vrais comptes des services. Les files sont déclarées comme le fait
`moderation-service` (principale et `.dlq` en quorum, `.retry` classique avec TTL de 5 s), puis
supprimées à la fin. Depuis que `moderation-service` est installé, le script l'arrête le temps de
l'essai, le remet ensuite, et laisse ses files en place.

Étapes : publier 20 messages persistants (avec confirmation) sans consommateur ;
`kubectl delete pod rabbitmq-0` ; attendre le nouveau pod ; compter et lire ; refuser un message ;
en déposer un dans `.retry` ; tenter les accès interdits.

**Observé.**

```
20 messages publiés par catalog-service, confirmés par le broker, sans consommateur.
pod "rabbitmq-0" deleted from collector namespace
Après redémarrage : 20 messages dans moderation-service.events.
Lus : 20, de « message 00 » à « message 19 », tous présents et dans l'ordre.
Message refusé retrouvé dans moderation-service.events.dlq : … raison rejected.
Message déposé dans moderation-service.events.retry : 0 message dans moderation-service.events
aussitôt après, « message à réessayer » revenu 6 s plus tard.
Refusé (403) : catalog-service lit la file de moderation-service
    ACCESS_REFUSED - read access to queue 'moderation-service.events' … user 'catalog-service'
Refusé (403) : catalog-service vide la file de moderation-service
Refusé (403) : moderation-service lit la file de catalog-service
Refusé (403) : moderation-service crée une file hors de ses noms
```

`rabbitmqctl list_users` : `catalog-service` et `moderation-service` seulement, sans rôle ; aucun
compte `guest`.

**Limites.**

- Un seul nœud : une file quorum à une copie survit au redémarrage du pod, pas à la perte du volume.
- Tout compte doit pouvoir écrire dans l'échange par défaut (`amq.default`, pour sa file `.retry`) :
  RabbitMQ ne sait pas le limiter par file. Un service pourrait donc **écrire** (pas lire) dans la
  file d'un autre. Risque accepté pour le prototype ; un échange de nouvel essai propre à chaque
  service le fermerait.

**Décision.** Garder RabbitMQ en StatefulSet et les droits par expression régulière du chart `data`.

## Essai 4 : Prometheus et Grafana

**Hypothèse.** Un pod Prometheus 3.17.0 et un pod Grafana 13.4.1, sans opérateur, suffisent à voir
les deux services, RabbitMQ, Keycloak et Traefik, et à montrer l'état du métier sur un seul écran
projetable.

**Étapes.**

1. Chart `infra/charts/monitoring`, repris de GoodFood et réduit, installé par `deploy.sh`.
2. Droits de Prometheus sur l'API Kubernetes : `get`, `list`, `watch` des pods de `collector` et
   `traefik`, rien d'autre. Politiques réseau ajoutées flux par flux.
3. `bash infra/cluster/checks/check-monitoring.sh --seed` : rejoue les alertes avec `promtool`, dépose
   trois annonces (une mise en ligne, une refusée, une à vérifier), puis demande à Prometheus ses
   cibles et le résultat de chaque requête du tableau de bord.
4. Capture du tableau de bord par un navigateur en conteneur, relue et corrigée :
   `docs/prototype/evidence/grafana-dashboard.png`.

**Observé.**

- 6 cibles sur 6 lues (2 copies de `catalog-service`, `moderation-service`, RabbitMQ, Keycloak,
  Traefik).
- Les 13 panneaux renvoient des données ; aucune alerte en cours.
- 5 alertes (service absent, erreurs 5xx, p95 au-dessus de 500 ms, message en `.dlq`, boîte d'envoi en
  retard), chacune avec ce qu'il faut faire ; `promtool test rules` : `SUCCESS`.
- Grafana n'est pas publié par Traefik : `bash infra/cluster/open-grafana.sh`, mot de passe tiré au
  sort dans le Secret `grafana-admin`.

**Difficultés.**

1. L'alerte « service absent » échouait à son essai : `absent(...)` sur une expression perd les
   étiquettes, donc l'alerte ne disait pas quel service manquait. Corrigé avec `label_replace`, un cas
   par service. Le test l'a montré avant toute panne.
2. Prometheus ne joignait pas les mesures de RabbitMQ par le Service, qui n'expose que 5672. Il vise
   le pod (port 15692), et la politique réseau n'ouvre que ce port.
3. La première capture se lisait mal de loin : axe des erreurs de 0 à 100 %, trous quand il n'y avait
   pas de trafic, seuil du p95 hors de l'écran, interface en anglais, dernier panneau coupé. Cinq
   corrections plus tard, les 13 panneaux tiennent sur un écran de 1920 × 1080.
4. Le port 3000 du poste était déjà pris par un autre programme : `kubectl port-forward` ouvrait
   seulement `::1` sans échouer, et l'adresse affichée `127.0.0.1:3000` menait à l'autre programme.
   Corrigé : `--address 127.0.0.1` (échec net si le port est pris) et port 3300 par défaut.

**Décision.** Garder ce montage pour le prototype, sans opérateur ni Alertmanager.

**Limites.**

- Les alertes sont prouvées par `promtool` ; aucune n'a été vue se déclencher sur le cluster. Elles ne
  sont envoyées nulle part (pas d'Alertmanager).
- L'historique (24 h) disparaît avec le pod Prometheus.
- Les compteurs d'état sont les décisions prises sur la période affichée, pas le stock d'articles : ils
  repartent de zéro quand les pods redémarrent.
- Processeur et copies ne couvrent que les deux services lus ; `web` ne publie pas de mesures.
- Le délai de contrôle est compté par tranches (250 ms, 500 ms, 1 s…) : p50 et p95 sont des
  estimations à l'intérieur d'une tranche. Le compte par tranche, lui, est exact.

## Application complète

Les trois applications et la supervision tournent dans le cluster, à
`https://collector.localhost:30443`.

**Étapes.**

```bash
bash .github/scripts/build-image.sh services/catalog-service collector/catalog-service:dev
bash .github/scripts/build-image.sh services/moderation-service collector/moderation-service:dev
bash .github/scripts/build-image.sh apps/web collector/web:dev
bash .github/scripts/load-images.sh
bash infra/cluster/deploy.sh
```

**Observé.**

| Essai | Résultat |
|---|---|
| `check-https.sh` | 25 contrôles sur 25 ; aucun en-tête de sécurité manquant sur le site, `/api` et `/auth` |
| `check-application.sh` | dépôt 201, verdict `ONLINE` en 1 s, visible sans compte ; 401, 403, 413 ; rafale de 60 écritures : 42 réponses 429 |
| `check-network-policies.sh`, depuis les vrais pods | 21 essais sur 21 |
| `check-rabbitmq.sh`, services en marche | 20 messages gardés au redémarrage, `.dlq`, nouvel essai, 4 refus 403 |
| HPA | mesure réelle : `catalog-service` 0 à 1 % pour 70 % visés (2 copies), `moderation-service` 2 à 4 % (1 copie) |
| Connexion dans un navigateur | page Keycloak mise en forme, retour sur le site, aucune erreur de console (la CSP ne bloque rien) |
| `scan-zap.sh` | 0 échec, 4 avertissements, 64 règles passées |

Les 4 avertissements ZAP portent sur le cache (10015, 10049), la détection d'une application à page
unique (10109) et l'en-tête COEP absent (90004). **Limite :** ZAP n'a atteint que 6 adresses du site,
ni `/api` ni `/auth` ; leurs en-têtes sont prouvés par `check-https.sh`, pas par ZAP.

**Image rechargée sous la même étiquette.** Les pods ne redémarraient pas d'eux-mêmes. `deploy.sh`
posait d'abord l'empreinte de l'image en annotation des pods : nouvelle empreinte, nouveaux pods.

**Retour arrière (02/01/2027).** Cette première solution cachait un défaut : `helm rollback` annonçait
un succès, mais le site gardait la nouvelle version. Helm revenait à l'ancienne annotation, et les
pods relançaient la même étiquette `dev`, donc la dernière image. Chaque image reçoit maintenant une
étiquette tirée de son empreinte, et les anciennes restent sur le nœud.

**Des pages blanches pendant la bascule (02/01/2027).** Une première sonde, sur la page et l'API, ne
voyait aucune erreur : 1 082 réponses correctes. Une deuxième, qui demande aussi le fichier JavaScript
cité par la page, a montré le défaut : la page venait d'une copie, son fichier était demandé à une
copie de l'autre version, qui répondait 404. Corrigé par un volume commun (`sharedAssets` dans le
chart) : avant d'être prête, chaque copie y dépose ses fichiers, et ceux d'avant restent.

| Une mise en ligne puis un `helm rollback`, 10 pages par seconde | Pages ouvertes | Pages blanches |
|---|---|---|
| Avant le volume commun, deux essais | 555 et 548 | 131 et 130 |
| Après, deux essais | 541 et 551 | 0 et 0 |

Durées : 19 à 20 s pour `deploy.sh`, 12 s pour `helm rollback`. Aucune erreur sur la page ni sur l'API,
avant comme après. Leçon : une page qui répond 200 n'est pas une page qui s'affiche.

Difficulté : `minikube image tag` demande le nom complet (`docker.io/collector/web`). Avec le nom court,
il ne fait rien et rend quand même 0 ; `deploy.sh` relit donc la liste des images. Pendant cet échec,
les nouveaux pods n'ont jamais démarré et le site a continué à répondre avec les anciens.

**Une version qui ne démarre pas (02/01/2027).** Un point-virgule manque dans `nginx.conf` : les tests du
site, la construction et le scan de l'image sont verts, mais nginx s'arrête au démarrage. Installée exprès
avec `helm upgrade --rollback-on-failure --timeout 40s`, pendant des visites :

| Mesure | Valeur |
|---|---|
| Nouvelle copie | en erreur dès le départ, jamais prête, aucun visiteur envoyé |
| Anciennes copies | 2 sur 2 en service du début à la fin |
| Retour à la version d'avant, sans intervention | 41 s |
| Visites pendant l'essai, joué deux fois | 220, puis 540 pages et 540 appels d'API : 0 erreur |

`deploy.sh` n'a pas encore cette option : il attend 8 minutes, puis échoue sans revenir en arrière. Les
visiteurs ne voient rien non plus dans ce cas, mais il faut lancer `helm rollback` à la main.

**Limite :** on revient seulement aux versions installées depuis cette correction, et seul le programme
revient. Une migration de base, elle, ne se défait pas. Le volume commun n'est pas vidé (0,4 Mo par
version) et suppose un seul nœud ; sur plusieurs, il faut un volume partagé ou un stockage d'objets.

**Difficultés.**

- `/auth/admin` répondait 200 dès que le site a été installé : le chemin non publié retombait sur la
  page du site. Une route sans destination répondait 500 ; un filtre d'adresses qui refuse tout donne
  403.
- `/auth` et `/api` n'avaient pas tous les en-têtes demandés par ZAP, et les refus 429 et 413 n'en
  avaient aucun : le filtre d'en-têtes doit être placé avant la limite de débit.

**Mémoire et processeur au repos**, quelques minutes après les essais.

| Mesure | Valeur |
|---|---|
| `docker stats collector` | 3,69 Gio sur 7 Gio ; processeur 6 % d'un cœur |
| `kubectl top nodes` | 3935 Mi ; 82 millicœurs |
| Réservations des pods (`kubectl describe node`) | 2450 millicœurs, 3204 Mio |

Plus gros pods : `kube-apiserver` 774 Mi, Keycloak 574 Mi, `catalog-service` 2 × 325 Mi, Grafana
218 Mi, etcd 157 Mi, `moderation-service` 154 Mi, RabbitMQ 105 Mi ; Prometheus 39 Mi, Traefik 36 Mi,
`web` 2 × 2 Mi.

**Attention pour le test de charge.** Le nœud annonce à Kubernetes 20 processeurs et 31 Gio (ceux du
poste), alors que le conteneur est limité à 4 et 7 Gio : c'est le cas avec Docker rootless ici. Le
planificateur peut donc accepter plus de pods que la machine ne peut en tenir, et les pourcentages de
`kubectl top nodes` sont faux. Le HPA n'est pas touché : il compare la mesure de chaque pod à sa
propre réservation.

**Pas vu.** Le comportement quand la mémoire du
nœud est pleine.

## Essai 5 : montée en charge de l'application

**Hypothèse.** À 150 visites par seconde, le HPA porte le catalogue de 2 à 5 copies, sans erreur et
avec 95 % des réponses sous 500 ms, puis revient à 2.

**Commande.** `PEAK_VISITS_PER_SECOND=150 bash tests/load/run.sh` : 30 s de montée, 4 min de pic,
30 s de descente, puis l'attente du retour à 2 copies. Chaque visite lit la liste, six vignettes, une
fiche et ses photos.

### Premier passage (15:37 UTC)

427 454 requêtes, 0 échec, p95 404 ms, p99 1,2 s. Copies : 2, puis 5 au bout de 53 s, puis 2.

**Difficulté 1.** Le script a pourtant conclu « montée puis descente : ÉCHOUÉ ». Les événements de
Kubernetes montrent le retour à 2 copies à 15:47:11. Cause : le dernier relevé lisait le compte du HPA,
en retard de quelques secondes sur le déploiement. Corrigé : les deux lectures viennent du déploiement.

### Deuxième passage (15:49 UTC), même application

419 479 requêtes, **2 échecs**, p95 233 ms, p99 1,9 s. Verdict du script : réussi.

**Difficulté 2.** Deux réponses 500. Dans les journaux archivés du nœud :
`HikariPool-1 - Connection is not available, request timed out after 5084ms (total=10, active=10, waiting=188)`.

Les mesures de Prometheus, par copie, au moment du pic :

| Copie | Connexions demandées en attente |
|---|---|
| les deux de départ | 0 et 0 |
| les deux arrivées 20 s plus tôt | 184 et 186 |

**Cause.** Une copie neuve se dit prête, reçoit aussitôt sa part des visites, mais Java n'a encore rien
compilé : elle sature. L'ajout de copies créait lui-même la minute lente.

**Correction.** `CatalogueWarmUp` : chaque copie lit le catalogue pendant 8 s avant de se dire prête.

**Difficulté 3.** Le tableau de bord ne montrait pas le problème : p95 à 0,48 s au plus, quand l'entrée
en mesurait 3,4. Il mesurait dans le service, qui ne voit pas les requêtes en attente d'un fil ; et
Prometheus perd les premiers relevés d'une copie neuve. **Correction** : débit, erreurs et temps de
réponse, panneaux et alertes, sont maintenant mesurés à l'entrée, par Traefik.

**Difficulté 4.** `kubectl logs` ne remontait qu'à quelques secondes : avec une ligne par lecture, les
journaux tournaient en une minute et l'erreur n'y était plus. **Correction** : les lectures réussies ne
sont plus journalisées. **Limite qui reste** : pas de journaux centralisés, un pod supprimé emporte les
siens.

### Troisième passage (16:01 UTC), après les corrections

433 510 requêtes, 0 échec, p95 362 ms, p99 1,0 s, maximum 3,8 s. Copies : 2, puis 5 au bout de 58 s,
puis 2. Les 151 articles déposés pendant la charge ont tous reçu leur verdict.

| Mesure au pic | Avant la correction | Après |
|---|---|---|
| Pire p95 vu à l'entrée, sur une minute | 3,4 s | 0,84 s |
| Requêtes en attente d'une connexion à la base, pire copie | 186 | 44 |
| Requêtes en échec | 2 | 0 |

**Ce que ça ne prouve pas.** Un seul passage après correction : l'absence d'erreur peut tenir en partie
au hasard. La file d'attente et le temps à l'entrée, divisés par quatre, sont le signe le plus solide.
k6 n'a pas pu lancer 1 479 visites sur environ 40 000 : ses 800 visiteurs simulés attendaient déjà une
réponse, sans doute pendant la montée.

### Quatrième passage (16:57 UTC), version finale

Rejoué parce que l'application a changé depuis (retrait d'un article, adresse du client gardée à
l'entrée), et pour ne pas s'appuyer sur un seul passage après correction.

442 112 requêtes, 0 échec, p95 212 ms, p99 0,4 s, maximum 1,2 s. Copies : 2, puis 3 (58 s), 4 (64 s),
5 (74 s), puis 3 et 2 à 10 minutes. Les 150 articles déposés ont tous reçu leur verdict ; au pic, 137
sur 140 en moins de 0,5 s, tous en moins de 1 s.

| Mesure au pic | Passage 2 | Passage 3 | Passage 4 |
|---|---|---|---|
| Pire p95 vu à l'entrée, sur une minute | 3,4 s | 0,84 s | 0,30 s |
| Requêtes en attente d'une connexion à la base, pire copie | 186 | 44 | 2 |
| Visites que k6 n'a pas pu lancer | pas relevé ici | 1 479 | 562 |

**Ce que ça apprend.** La correction tient sur deux passages. Mais le même scénario donne 362 puis
212 ms : un seul essai ne suffit pas pour annoncer un temps de réponse à 100 ms près.

**Conclusion.** Hypothèse vérifiée : 2 à 5 copies, sous 1 % d'erreurs et sous 500 ms au p95, puis retour
à 2. Le prochain goulot est la base, partagée par toutes les copies.

## Essai 7 : la base s'arrête

**Hypothèse.** PostgreSQL n'a qu'une copie : sa perte coupe le site, mais l'application revient seule en
moins d'une minute, sans dépôt perdu.

**Commande.** `bash tests/resilience/run.sh database database-stopped`.

**Coupure courte** (pod supprimé pendant des lectures). Erreurs pendant 5,2 à 5,4 s, tout revient seul en
11 s, 8 dépôts sur 8 contrôlés. Joué quatre fois.

**Coupure d'une minute**, avec 8 verdicts qui arrivent pendant ce temps.

**Difficulté 1.** 2 articles sur 8 sont restés « en contrôle », leurs verdicts dans la file des échecs.
Cause : trois nouveaux essais en 15 s, c'est plus court que la coupure. **Correction** : 60 nouveaux
essais, soit 5 minutes au moins. Même essai ensuite : 8 sur 8, file des échecs vide
([détail](evidence/database-outage.md)).

**Difficulté 2.** Remettre en route les deux messages bloqués : le module `shovel` de RabbitMQ ne s'active
pas, le conteneur est en lecture seule. Abandonné. **Limite qui reste** : aucune commande prête pour
reprendre un message de la file des échecs.

**Décision.** Une copie de PostgreSQL convient au prototype. En production, une base répliquée.
