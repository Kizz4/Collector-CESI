# Protocole d'expérimentation : synthèse

Lecteurs : le jury technique. Répond à la consigne 1.2.2 et au critère 1.
Sorties de commandes, essais ratés et contre-épreuves : [journal des essais](experimentation-log.md).

## 1. La méthode

On a essayé les technologies qui pouvaient **remettre en cause l'architecture**, avant d'y installer l'application. Les essais 1 à 4 ont été joués sur la plateforme nue, pendant que les services s'écrivaient ; les essais 5 et 6, avec l'application. Chaque essai suit les mêmes cinq temps :

> une question → une hypothèse → un essai rejouable → ce qu'on a vu → garder ou rejeter

Un essai doit pouvoir échouer. Quand un résultat paraît bon, on fait la **contre-épreuve** : on change le réglage et on vérifie que le résultat change aussi. C'est ainsi qu'un réglage TLS sans effet a été découvert (partie 5).

## 2. L'environnement de test

| Élément | Valeur |
|---|---|
| Machine | Intel i5-13600KF, 20 fils, 31 Gio, Fedora 44 |
| Bac à sable | Minikube 1.39.0 avec Kubernetes 1.37.0 et containerd, dans un conteneur Docker limité à **4 processeurs et 7 Gio** |
| Isolement | Un profil à part (`collector`), un seul port ouvert sur la machine (30443) |
| Plateforme | Traefik 3.8.3 par Gateway API 1.7.1, cert-manager 1.22.0, Helm 4.3.3 |
| Composants | RabbitMQ 4.4.2, PostgreSQL 17.12, Keycloak 26.8.4, Prometheus 3.17.0, Grafana 13.4.1 |

Toutes les versions sont figées ([liste et sources](component-versions.md)).

## 3. Ce qui a été relié à quoi

Les numéros renvoient aux essais du tableau suivant.

```mermaid
flowchart LR
    N(["Client HTTPS"]) -- "2" --> T["Traefik"]
    CM["cert-manager"] -- "2 : certificat" --> T
    T -- "2 : /auth" --> K["Keycloak"]
    P["Publieur"] -- "3" --> Q[["RabbitMQ"]]
    Q -- "3" --> L["Lecteur"]
    Q -. "3 : échecs" .-> D[["Files retry et DLQ"]]
    H["HPA et metrics-server"] -- "1 et 5 : copies" --> X["Pods"]
    R["Politiques réseau (kindnet)"] -- "1 : filtre chaque flux" --> X
    PR["Prometheus"] -- "4 : mesures" --> T
    PR -- "4" --> Q
    PR -- "4" --> K
    G["Grafana"] -- "4" --> PR
```

## 4. Les essais et les décisions

| # | Technologie | Question | Essai | Résultat | Décision |
|---|---|---|---|---|---|
| 1a | Réseau de Kubernetes (kindnet) | Les politiques réseau sont-elles vraiment appliquées ? | Même requête avant et après chaque politique, en entrée et en sortie | Bloque et laisse passer comme demandé ; puis 21 flux vérifiés sur 21 | **Gardé** ; Calico **écarté sans l'installer** : le réseau fourni suffit |
| 1b | Montée en charge automatique (HPA) | Des copies arrivent-elles en moins d'une minute ? | Processeur saturé volontairement | De 1 à 4 copies en 44 s ; retour à 1 après 5 min | **Gardé** |
| 2 | Traefik, cert-manager, Keycloak | Peut-on tout servir en HTTPS à une seule adresse, sans publier la console d'administration ? | 25 contrôles : certificat, versions TLS, chemins interdits, connexion complète | 25 sur 25 ; TLS 1.1 refusé ; console inaccessible | **Gardés** |
| 3 | RabbitMQ dans Kubernetes | Un message survit-il à l'arrêt du serveur ? | 20 messages publiés, pod supprimé, relecture | 20 relus sur 20, dans l'ordre ; nouvel essai et file d'échec conformes ; 4 accès interdits refusés | **Gardé** |
| 4 | Prometheus et Grafana | Deux pods suffisent-ils pour tout voir sur un écran ? | 6 cibles, 13 panneaux, 5 alertes rejouées | Tout répond ; 39 Mio et 218 Mio de mémoire au repos | **Gardés** ; l'opérateur kube-prometheus-stack **écarté sans l'installer** : deux pods suffisent |
| 5 | Kubernetes, avec l'application | Les copies arrivent-elles sans gêner les visiteurs ? | 150 visites par seconde, quatre passages | Au dernier : de 2 à 5 copies en 74 s, puis retour à 2 ; 442 112 requêtes, 0 erreur, p95 212 ms | **Gardé**, après correction (partie 5) |
| 6 | Chaîne CI/CD | Chaque étape s'arrête-t-elle sur un vrai défaut ? | 6 défauts introduits un par un dans une copie | 6 arrêts sur 6, pour la bonne raison ; le sixième après correction du scan de la configuration | **Gardée** |

L'application complète a ensuite passé ses 18 critères d'acceptation et six pannes provoquées ([mesures](measurements.md)).

## 5. Les difficultés qui ont appris quelque chose

| Difficulté | Cause | Correction | Leçon |
|---|---|---|---|
| Le réglage « TLS 1.2 minimum » semblait marcher, mais **n'avait aucun effet** | Avec Gateway API, Traefik crée ses réglages TLS par écoute ; le nôtre visait le mauvais endroit | Réglage posé sur l'écoute ; contre-épreuve : TLS 1.3 exigé, TLS 1.2 refusé | Un bon résultat ne prouve pas que notre réglage en est la cause |
| L'alerte « service absent » ne disait pas **quel** service | La fonction `absent()` perd les étiquettes | Étiquette remise, un cas d'essai par service | Une alerte se teste comme du code |
| `/auth/admin` répondait 200 après l'installation du site | Un chemin non publié retombait sur la page du site | Route qui refuse tout : 403 | Rejouer les contrôles de sécurité après chaque ajout |
| **Ajouter des copies ralentissait le site** : deux erreurs, et des réponses à 7 s | Une copie neuve recevait des visites alors que Java n'avait encore rien compilé ; 186 requêtes attendaient une connexion à la base | Chaque copie lit le catalogue 8 s avant de se dire prête | « Prêt » doit vouloir dire « prêt à tenir la charge » |
| Une minute sans base **bloquait des articles** « en contrôle » | Trois nouveaux essais en 15 s, puis le verdict était mis de côté | Essais pendant 5 minutes ([essai](evidence/database-outage.md)) | Une panne courte et une panne longue ne se ressemblent pas : essayer les deux |
| La limite de débit **valait pour tous les visiteurs ensemble** | Kubernetes remplaçait l'adresse du client par la sienne | Adresse gardée ([essai](../remediation/evidence/flooded-deposits.md)) | Une protection se vérifie avec deux clients, pas un |
| Le tableau de bord ne montrait pas ce ralentissement | Il mesurait dans le service, pas à l'entrée | Débit, erreurs et temps mesurés par Traefik | Mesurer là où est l'utilisateur |

## 6. Refaire l'expérience

Il faut Docker, Minikube 1.39.0 et Helm 4.3.3, avec 8 Gio de mémoire libre.

| Étape | Commande | Ce qu'on doit voir |
|---|---|---|
| 1. Créer le bac à sable | `bash infra/cluster/start-cluster.sh` | un nœud prêt, limité à 4 processeurs et 7 Gio |
| 2. Construire les images | `build-image.sh` pour chaque module, puis `load-images.sh` ([détail](../../infra/cluster/README.md)) | trois images dans le cluster |
| 3. Installer | `bash infra/cluster/deploy.sh` | tous les pods prêts |
| 4. Essai 1 | `bash infra/cluster/checks/check-network-policies.sh` | 21 sur 21 |
| 5. Essai 2 | `bash infra/cluster/checks/check-https.sh` | 25 sur 25 |
| 6. Essai 3 | `bash infra/cluster/checks/check-rabbitmq.sh` | 20 messages relus, 4 accès refusés |
| 7. Essai 4 | `bash infra/cluster/checks/check-monitoring.sh --seed` | 6 cibles, 13 panneaux, alertes `SUCCESS` |
| 8. Essai 5 | `bash tests/acceptance/seed-catalog.sh`, puis `PEAK_VISITS_PER_SECOND=150 bash tests/load/run.sh` | 2, 5, puis 2 copies |
| 9. Essai 6 | `bash tests/pipeline-failures/run.sh` | 6 arrêts sur 6 |

## 7. Les limites

- **Un seul nœud.** On a prouvé la reprise d'un pod, pas la perte d'une machine.
- **Une seule machine pour tout.** Le client de charge tourne à côté du cluster : les temps mesurés n'incluent pas le réseau d'un vrai visiteur.
- **Les alertes** ont été rejouées par un outil d'essai, pas vues se déclencher sur le cluster.
- **Le nœud se croit plus gros qu'il n'est.** Avec Docker sans droits root, il annonce les 20 processeurs de la machine alors qu'il en a 4 : Kubernetes pourrait accepter trop de pods. La montée en charge n'est pas touchée, elle compare chaque pod à sa propre réservation.
- **GitHub Actions** a exécuté la chaîne complète, cluster compris ([résultats](evidence/pipeline-results.md#sur-github)), mais avec une charge courte (23 requêtes par seconde) : la montée des copies n'est prouvée que sur le poste.
- **Écartés sur documentation, sans essai** : ingress-nginx et MinIO (dépôts archivés, plus de correctifs), Kafka (besoin absent), Calico et kube-prometheus-stack (la solution plus simple a suffi).
- **PostgreSQL** n'a pas eu d'essai à part : il était déjà éprouvé dans Good Food. Ses pannes ont été essayées avec l'application ([mesures](measurements.md)).

## 8. Conclusion

Les technologies essayées sont adoptées : chacune a répondu à sa question, avec une preuve rejouable. Deux solutions plus lourdes n'ont pas été installées, parce que l'essai de la plus simple a suffi.
