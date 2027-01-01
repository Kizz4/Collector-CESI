# Choix des technologies

Lecteurs : le jury technique et l'équipe. Répond à la consigne 1.2.1.
Versions et sources : [component-versions.md](component-versions.md) (relevé du 01/01/2027). Ce qui a été essayé avant adoption : [experimentation-log.md](experimentation-log.md).

## 1. Ce qui a guidé les choix

| Contrainte | Source | Effet |
|---|---|---|
| Trois développeurs, dont un lead | contexte p. 1 | Peu de technologies, et connues |
| L'outil de détection sera peut-être acheté | contexte p. 2 | Le contrôle est remplaçable, derrière un contrat |
| Ajouter vite de nouvelles fonctionnalités | contexte p. 2 et 3 | Des événements plutôt que des appels en chaîne |
| La sécurité est de premier plan | contexte p. 3 | Aucun composant sans correctifs de sécurité |
| Montée en charge et disponibilité démontrées | consigne 1.2.3, critère 5 | Un orchestrateur, pas un simple `docker compose` |

## 2. Les choix

### Architecture et code

| Sujet | Retenu | Pourquoi | Écarté, et pourquoi |
|---|---|---|---|
| Découpage | 2 services et un site | Les deux parties n'ont ni la même charge ni le même avenir | **Un seul service** : plus simple, mais contrôle non remplaçable. **Cinq ou six services** : rien ne le demande pour trois personnes |
| Communication | Événements RabbitMQ 4.4.2 | Un contrôle arrêté ne bloque pas les vendeurs ; accusés de réception et file des échecs intégrés | **REST synchrone** : la panne du contrôle deviendrait celle du dépôt. **Kafka** : fait pour de gros débits et la relecture de l'historique, pas demandés ici |
| Envoi fiable | Table `outbox_event` | L'article et l'événement sont écrits ensemble : aucun dépôt perdu | **Envoi direct** : une coupure entre la base et la file perd l'événement |
| Langage | Java 21, Spring Boot 4.2.1 | Sécurité, messagerie et métriques fournies ; correctifs gratuits jusqu'au 31/12/2027 | **Spring Boot 3.5 et 4.0** : fin des correctifs gratuits en 2026 |
| Base | PostgreSQL 17.12 | Données liées, contraintes vérifiées par la base, transactions. La 17 et non la 18, pourtant conseillée : c'est la version déjà éprouvée dans Good Food, encore maintenue | **MongoDB** : rien ici n'a besoin d'un schéma libre |
| Site | React 19, TypeScript, Vite | Types générés depuis le contrat de l'API : un écart se voit à la compilation | **Rendu côté serveur** : utile au référencement du catalogue, à revoir en V2 |

### Plateforme

| Sujet | Retenu | Pourquoi | Écarté, et pourquoi |
|---|---|---|---|
| Orchestrateur | Kubernetes 1.37 sur Minikube | Cité par les consignes ; les mêmes charts serviront sur un cluster managé | **Docker Compose** : pas de montée en charge automatique. **Cloud managé** : compte et facturation, à décider avant la production |
| Entrée | Traefik 3.8.3, Gateway API | TLS, débit et en-têtes à un seul endroit ; norme suivie par plusieurs produits | **ingress-nginx** : archivé en mars 2026, plus de correctifs de sécurité |
| Certificats | cert-manager 1.22.0 | Création et renouvellement automatiques ; passage à Let's Encrypt en changeant l'émetteur | **Certificat fait à la main** : expire sans prévenir |
| Identité | Keycloak 26.8.4 | OpenID Connect, rôles, double authentification disponible ; aucun mot de passe dans notre code | **Authentification maison** : le risque le plus coûteux à porter soi-même. **Auth0, Cognito** : données des comptes hors de chez nous, coût par utilisateur |
| Observabilité | Prometheus 3.17.0, Grafana 13.4.1 | Deux pods, tableau de bord et alertes dans Git | **kube-prometheus-stack** : plus complet, mais un opérateur avec des droits sur tout le cluster et environ 700 Mio au repos ([mesure publiée](https://turingpi.com/monitor-turing-pi-cluster-prometheus-grafana-arm64/)) |
| Photos | PostgreSQL | Un composant de moins à exploiter pour un prototype | **MinIO** : dépôt archivé. **Stockage objet managé** : la cible en production |

### Chaîne de livraison et essais

| Sujet | Retenu | Pourquoi | Écarté, et pourquoi |
|---|---|---|---|
| CI/CD | GitHub Actions | Rien à héberger ; chaque étape appelle un script du dépôt, donc on peut en changer | **Jenkins** : un serveur de plus à maintenir et à sécuriser |
| Charge | k6 2.4.0 | Scénario en code, relu comme le reste ; seuils qui font échouer l'essai | **JMeter** : scénario en XML, difficile à relire. **Siege** : pas de connexion ni de dépôt de photos |
| Acceptation | Playwright | Vrai navigateur, un test par critère du backlog, trace rejouable quand un test échoue | **Essais à la main** : non rejouables dans la chaîne. Cypress conviendrait aussi ; il n'a pas été essayé |
| Scans | Trivy 0.77.0, Gitleaks, Semgrep, ZAP | Dépendances, images, secrets, code, application en marche | **Trivy 0.69.4 à 0.69.6** : versions piégées en mars 2026 (GHSA-69fq-xp46-6x23) |

## 3. Deux choix à défendre

**« Pourquoi des microservices pour trois développeurs ? »**
Il n'y en a que deux, et la coupure suit une décision ouverte de la direction : acheter ou développer la détection. Le reste (catalogue, photos, espace vendeur, décision de l'admin) reste ensemble. Un nouveau service demandera la même preuve : une charge, un rythme ou un propriétaire différent.

**« Pourquoi pas le contrôle dans la même requête ? »**
Le vendeur attendrait, et un outil acheté peut mettre plusieurs secondes ou tomber. Le prix à payer : l'article n'est pas en ligne tout de suite, et il faut gérer les messages en double. Le numéro de révision de l'article règle ce second point.

## 4. Ce qui vient de Good Food

Good Food est le projet de groupe du même bloc. Collector en reprend des façons de faire, adaptées et réduites : réglages du cluster, conventions de messagerie, forme des workflows, outils d'essai. Le code métier, les contrats, le site, les règles de contrôle et les essais sont propres à Collector.

Ce qui change par rapport à Good Food : Traefik remplace une passerelle maison, HTTPS est présent, l'exploration des photos hostiles est traitée, et les scénarios d'échec de la chaîne introduisent un vrai défaut.
