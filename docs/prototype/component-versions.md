# Versions des composants (lu le 01/01/2027)

Tout ce qui n'est pas marqué NON VÉRIFIÉ vient d'une source lue (URL en regard).

## 1. Ingress NGINX
- Retrait annoncé le 11/11/2025 : maintenance "best effort" jusqu'en mars 2026, puis ni version, ni correctif, ni sécurité. https://kubernetes.io/blog/2025/11/11/ingress-nginx-retirement/
- Dépôt archivé (API : archived=true, dernier push 23/03/2026) ; dernière version controller-v1.15.1 (19/03/2026). https://github.com/kubernetes/ingress-nginx
- Recommandation : Gateway API ; sinon un autre contrôleur Ingress. Le README du dépôt dit de ne pas le déployer en nouveau.
- Minikube v1.39.0 (02/09/2026) : l'addon `ingress` embarque toujours ingress-nginx controller v1.15.1. Un addon `traefik` existe et son commentaire dit remplacer l'addon ingress-nginx déprécié (chart oci://ghcr.io/traefik/helm/traefik). https://github.com/kubernetes/minikube/blob/v1.39.0/pkg/minikube/assets/addons.go

## 2. Entrée Gateway API
Gateway API : dernière v1.7.1 (18/12/2026). https://github.com/kubernetes-sigs/gateway-api/releases

| | Traefik | Envoy Gateway | NGINX Gateway Fabric |
|---|---|---|---|
| Version | v3.8.3 (17/12/2026) | v1.10.1 (10/12/2026) | v2.9.2 (09/12/2026) |
| Chart | 43.4.0 | v1.10.1 | 2.9.2 |
| Adresse | oci://ghcr.io/traefik/helm/traefik ; https://traefik.github.io/charts | oci://docker.io/envoyproxy/gateway-helm (CRD : gateway-crds-helm) | oci://ghcr.io/nginx/charts/nginx-gateway-fabric |
| Gateway API compilée | v1.7.0 (go.mod) | v1.6.1 | v1.7.0 (compatible 1.2.1 à 1.7.x selon README) |
| Kubernetes | >=1.30 | v1.34 à v1.37 | >=1.32 |
| Rate limit | oui, Middleware Traefik via filtre ExtensionRef | oui, CRD BackendTrafficPolicy (local ou global) | oui, CRD RateLimitPolicy |
| En-têtes de sécurité | Middleware headers via ExtensionRef | filtre standard ResponseHeaderModifier (NON VÉRIFIÉ dans la doc lue) | filtre ResponseHeaderModifier (NON VÉRIFIÉ dans la doc lue) |
| Requests par défaut | chart : resources {} | contrôleur 100m / 256Mi (limite 1024Mi) ; proxy Envoy 100m / 512Mi | chart : resources {} |

Empreinte mémoire réelle au repos : aucune mesure fiable trouvée (NON VÉRIFIÉ pour les trois). À mesurer avec `kubectl top pods`.
Sources :
- https://github.com/traefik/traefik/releases , https://github.com/traefik/traefik-helm-chart/blob/v43.4.0/traefik/values.yaml , https://doc.traefik.io/traefik/reference/routing-configuration/kubernetes/gateway-api/
- https://github.com/envoyproxy/gateway/releases , https://github.com/envoyproxy/gateway/blob/main/site/content/en/news/releases/matrix.md , https://github.com/envoyproxy/gateway/blob/v1.10.1/charts/gateway-helm/values.tmpl.yaml , https://github.com/envoyproxy/gateway/blob/v1.10.1/api/v1alpha1/shared_types.go , https://gateway.envoyproxy.io/docs/tasks/traffic/local-rate-limit/
- https://github.com/nginx/nginx-gateway-fabric/blob/v2.9.2/README.md , https://docs.nginx.com/nginx-gateway-fabric/traffic-management/rate-limit/
Activation Traefik : providers.kubernetesGateway.enabled=true (désactivé par défaut dans le chart).

## 3. cert-manager
- v1.22.0 (17/12/2026). Chart : oci://quay.io/jetstack/charts/cert-manager --version v1.22.0. https://cert-manager.io/docs/installation/helm/
- Gateway API à activer : --set config.gatewayAPI.enabled=true ; CRD Gateway API installées avant le démarrage ; annotation cert-manager.io/cluster-issuer (ou /issuer) sur la Gateway. ListenerSet : option à part. Installer les CRD du chart avec crds.enabled=true. https://cert-manager.io/docs/usage/gateway/

## 4. Spring Boot, Java, Testcontainers
- 4.2.1 (support OSS jusqu'au 31/12/2027), 4.1.4 (31/07/2027), 4.0.11 (fin 31/12/2026, terminée), 3.5.16 (dernière 3.x, fin OSS 30/06/2026). https://endoflife.date/api/spring-boot.json , https://github.com/spring-projects/spring-boot/releases
- Java : 17 minimum, jusqu'à 27. https://docs.spring.io/spring-boot/system-requirements.html . Java 25 (LTS) conseillé : le statut LTS de 25 est NON VÉRIFIÉ ici.
- Resource server : spring-boot-starter-security-oauth2-resource-server ; l'ancien spring-boot-starter-oauth2-resource-server est déprécié. https://repo1.maven.org/maven2/org/springframework/boot/
- RabbitMQ : à partir de 4.2, spring-boot-starter-rabbitmq. ATTENTION : spring-boot-starter-amqp désigne en 4.2 le support AMQP 1.0 générique ; en 4.0/4.1 il désigne encore Spring AMQP + RabbitMQ. Mêmes URL Maven (POM par version).
- Testcontainers 2.0.5 (géré par Boot 4.2.1). Modules préfixés : testcontainers-postgresql, testcontainers-rabbitmq, testcontainers-junit-jupiter ; paquet org.testcontainers.postgresql.PostgreSQLContainer (non générique). JUnit 4 retiré. https://github.com/testcontainers/testcontainers-java/releases/tag/2.0.0
- com.github.dasniko:testcontainers-keycloak 4.4.1 ; compatibilité avec Testcontainers 2.x NON VÉRIFIÉ.

## 5. Keycloak
- 26.8.4 (21/12/2026) ; seule la dernière mineure est maintenue. https://github.com/keycloak/keycloak/releases , https://endoflife.date/api/keycloak.json
- Image quay.io/keycloak/keycloak:26.8.4. https://quay.io/repository/keycloak/keycloak
- Chemin : --http-relative-path=/auth (KC_HTTP_RELATIVE_PATH). TLS terminé à l'entrée : --http-enabled=true, --proxy-headers=xforwarded, --hostname=https://<hote>/auth ; --proxy-trusted-addresses en plus. https://www.keycloak.org/server/reverseproxy , https://www.keycloak.org/server/hostname
- Import : fichiers .json dans /opt/keycloak/data/import + --import-realm. https://www.keycloak.org/server/importExport
- Mémoire : tas = 70 % de la limite du conteneur (50 % initial), toujours fixer une limite. https://www.keycloak.org/server/containers . Guide HA : 1250 Mo de base par pod. https://www.keycloak.org/high-availability/single-cluster/concepts-memory-and-cpu-sizing . Environ 1 Gi pour un prototype : NON VÉRIFIÉ.

## 6. RabbitMQ, PostgreSQL, Bitnami, MinIO
- RabbitMQ 4.4.2, image rabbitmq:4.4.2-management-alpine. Support communautaire : 4.4 jusqu'au 31/07/2027, 4.3 jusqu'au 31/01/2027. https://hub.docker.com/_/rabbitmq , https://endoflife.date/api/rabbitmq.json
- Quorum queues : x-queue-type=quorum ; miroir des files classiques supprimé depuis 4.0 ; limite de redélivrance 20 par défaut ; depuis 4.3 basic.nack avec requeue ne compte plus dans la limite. https://www.rabbitmq.com/docs/quorum-queues
- Prometheus : plugin rabbitmq_prometheus. https://www.rabbitmq.com/docs/prometheus . Port 15692 : NON VÉRIFIÉ ici.
- PostgreSQL : 19.0 (19/11/2026) et 18.7 ; images postgres:19.0 et postgres:18.7 présentes. Depuis 18, monter le volume sur /var/lib/postgresql (et non .../data). https://www.postgresql.org/support/versioning/ , https://github.com/docker-library/docs/blob/master/postgres/README.md . Conseil : 18.7 (prise en charge de 19 par Flyway/outils NON VÉRIFIÉ).
- Bitnami : depuis le 28/08/2025, plus de nouvelles images ni charts publics sur le catalogue gratuit comme avant ; bitnamilegacy figé (dernier tag postgresql août 2025) ; sources des charts restent Apache 2.0 sur GitHub. https://github.com/bitnami/containers/issues/83267 . Offre payante "Bitnami Secure Images" ; détails NON VÉRIFIÉ.
- MinIO : dépôt archivé, README "no longer maintained", renvoie vers AIStor (Free sous licence, ou Enterprise) ; dépôt Docker Hub minio/minio en 404. https://github.com/minio/minio

## 7. Supervision
- kube-prometheus-stack 97.3.1 (31/12/2026), operator v0.96.0, Kubernetes >=1.25 ; embarque Grafana (chart 15.9.0), kube-state-metrics, node-exporter. https://github.com/prometheus-community/helm-charts/blob/main/charts/kube-prometheus-stack/Chart.yaml . 97.x a enchaîné plusieurs versions le 31/12 : épingler.
- Simple : prom/prometheus:v3.17.0 (LTS : ligne 3.13.x, statut NON VÉRIFIÉ) + grafana/grafana:13.4.1. https://hub.docker.com/r/prom/prometheus , https://hub.docker.com/r/grafana/grafana
- Empreinte : aucune mesure par composant trouvée dans cette recherche ; une mesure globale publiée (environ 700 Mio) est citée dans [technology-choices.md](technology-choices.md). Le README kube-prometheus conseille minikube --memory=6g (rapporté par la recherche web, page non ouverte : NON VÉRIFIÉ). Sur 8 Go au total, préférer Prometheus + Grafana simples : jugement, NON VÉRIFIÉ par mesure.

## 8. Outils de CI
| Outil | Version | Image / source |
|---|---|---|
| k6 | 2.4.0 (12/11/2026) ; ligne 1.x : 1.8.3 | grafana/k6:2.4.0 https://github.com/grafana/k6/releases |
| Trivy | v0.77.0 (01/12/2026) | aquasec/trivy:0.77.0 https://github.com/aquasecurity/trivy/releases |
| Gitleaks | v8.30.1 | zricethezav/gitleaks:v8.30.1 https://github.com/gitleaks/gitleaks |
| Semgrep | 1.190.0 | semgrep/semgrep:1.190.0 https://hub.docker.com/r/semgrep/semgrep |
| ZAP | 2.17.1 | zaproxy/zap-stable:2.17.1, script zap-baseline.py https://www.zaproxy.org/docs/docker/baseline-scan/ |
| Hadolint | v2.20.0 (31/12/2026) | hadolint/hadolint:v2.20.0 https://github.com/hadolint/hadolint/releases |
| act | v0.2.99 | https://github.com/nektos/act/releases |

Gitleaks : le README dit "feature complete", correctifs de sécurité seulement, successeur Betterleaks. https://github.com/gitleaks/gitleaks
gitleaks-action v3.0.0 : licence requise pour les organisations, pas pour un compte personnel. https://github.com/gitleaks/gitleaks-action

### Compromission Trivy 2026 (GHSA-69fq-xp46-6x23, CVE-2026-33634)
https://github.com/aquasecurity/trivy/security/advisories/GHSA-69fq-xp46-6x23
- 19/03/2026 : binaire/images Trivy v0.69.4 malveillants ; 76 des 77 tags de trivy-action réécrits ; 7 tags de setup-trivy remplacés. 22/03 : images Docker Hub 0.69.5 et 0.69.6 malveillantes.
- Sûres selon l'avis : Trivy <= 0.69.3 ; trivy-action >= 0.35.0 ; setup-trivy v0.2.6.
- Aussi : trivy-action 0.31.0 à 0.34.0 injection de script (GHSA-9p44-j4g5-cfx5) ; Trivy < 0.72.0 failles de traversée de chemin / DoS (GHSA-8rc5-4fr6-64pw, GHSA-mcj4-mphf-j9ff).
- trivy-action v0.36.0 installe par défaut Trivy v0.70.0 (< 0.72.0) : fixer l'entrée `version: v0.77.0`. setup-trivy y est épinglé par SHA 3fb12ec12f41e471780db15c232d5dd185dcb514. https://github.com/aquasecurity/trivy-action/blob/v0.36.0/action.yaml
- Aucun avis plus récent sur une seconde compromission dans les dépôts consultés (recherche limitée aux avis GitHub des trois dépôts).

## 9. Actions GitHub (git ls-remote ; SHA du commit)
| Action | Version | SHA |
|---|---|---|
| actions/checkout | v7.0.1 | 3d3c42e5aac5ba805825da76410c181273ba90b1 |
| actions/setup-java | v6.3.0 | d1374f8ac74474200d16ef8ecee22c7ae7a51880 |
| actions/setup-node | v7.2.0 | 8fccf151e3ba8038c300f83b40c8fd1e94f9c5ce |
| actions/upload-artifact | v7.0.2 | cf430e030ddbb5b0abf93d22962f4752f3646cd9 |
| docker/setup-buildx-action | v4.4.1 | f87e5991a6d7451dcb8d9637bfbc97413f497069 |
| docker/build-push-action | v7.4.0 | c3c9e263c25d99ce0380d002d59b67737d91b0dc |
| docker/login-action | v4.8.0 | 8aa5831fb8d48d8f76594c7ddde61ae58019f550 |
| aquasecurity/trivy-action | v0.36.0 | ed142fd0673e97e23eac54620cfb913e5ce36c25 |
| gitleaks/gitleaks-action | v3.0.0 | e0c47f4f8be36e29cdc102c57e68cb5cbf0e8d1e |
| github/codeql-action | v4.39.7 | 536ab0cf61cdc964bbc218ac93b5274e7c297b2c |
| azure/setup-helm | v5.1.0 | 2f5e7bc67f1f9972ab16657bb795f36d8f04de0e |
| medyagh/setup-minikube | v0.0.21 | e9e035a86bbc3caea26a450bd4dbf9d0c453682e |

Minikube : v1.39.0. https://github.com/kubernetes/minikube/releases
