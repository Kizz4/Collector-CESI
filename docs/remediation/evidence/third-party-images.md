# Failles des images tierces

Trivy 0.77.0, lancé à la main le 01/01/2027 sur les 9 images que nous n'écrivons pas. Sévérités critique et haute. Âge : jours depuis la publication de la faille.

```bash
docker run --rm aquasec/trivy:0.77.0 image --severity CRITICAL,HIGH --format json <image>
```

## Par image

| Image | Critiques | Hautes |
|---|---|---|
| docker.io/traefik:v3.8.3 | 0 | 3 |
| grafana/grafana:13.4.1 | 0 | 98 |
| postgres:17.12-alpine | 1 | 32 |
| prom/prometheus:v3.17.0 | 0 | 12 |
| quay.io/jetstack/cert-manager-cainjector:v1.22.0 | 0 | 0 |
| quay.io/jetstack/cert-manager-controller:v1.22.0 | 0 | 0 |
| quay.io/jetstack/cert-manager-webhook:v1.22.0 | 0 | 0 |
| quay.io/keycloak/keycloak:26.8.4 | 0 | 1 |
| rabbitmq:4.4.2-management-alpine | 0 | 3 |
| **Total** | **1** | **149** |

## Les 39 failles différentes

33 ont plus de 30 jours ; âge médian 140 jours ; la plus ancienne 394 jours.

| Faille | Sévérité | Composant | Images | Lignes | Correctif | Âge (jours) |
|---|---|---|---|---|---|---|
| CVE-2025-61729 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 394 |
| CVE-2025-61726 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 337 |
| CVE-2025-68121 | critique | stdlib | postgres:17.12-alpine | 1 | oui | 329 |
| CVE-2026-25679 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 300 |
| CVE-2026-28377 | haute | github.com/grafana/tempo | grafana:13.4.1 | 1 | oui | 280 |
| CVE-2026-32280 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 267 |
| CVE-2026-32281 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 267 |
| CVE-2026-32283 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 267 |
| CVE-2026-21728 | haute | github.com/grafana/tempo | grafana:13.4.1 | 1 | oui | 251 |
| CVE-2026-33811 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 238 |
| CVE-2026-33814 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 238 |
| CVE-2026-39820 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 238 |
| CVE-2026-39836 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 238 |
| CVE-2026-42499 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 238 |
| CVE-2026-39821 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 223 |
| CVE-2026-27145 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 212 |
| CVE-2026-42504 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 212 |
| CVE-2026-39822 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 176 |
| CVE-2026-38754 | haute | busybox, busybox-binsh, ssl_client | grafana:13.4.1 | 3 | oui | 169 |
| CVE-2026-33818 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 140 |
| CVE-2026-56853 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 140 |
| CVE-2026-56858 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 140 |
| CVE-2026-56859 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 140 |
| CVE-2026-56860 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 140 |
| CVE-2026-56862 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 140 |
| CVE-2026-78667 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 84 |
| CVE-2026-78669 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 84 |
| CVE-2026-97031 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 84 |
| CVE-2026-111943 | haute | stdlib | postgres:17.12-alpine | 1 | oui | 71 |
| CVE-2026-91403 | haute | java-21-openjdk-headless | keycloak:26.8.4 | 1 | non | 71 |
| CVE-2026-124747 | haute | busybox, busybox-binsh, ssl_client | grafana:13.4.1, postgres:17.12-alpine, rabbitmq:4.4.2-management-alpine, traefik:v3.8.3 | 12 | oui | 51 |
| CVE-2026-124709 | haute | libcrypto3, libssl3 | grafana:13.4.1 | 2 | oui | 44 |
| CVE-2026-107494 | haute | libcrypto3, libssl3 | grafana:13.4.1 | 2 | oui | 43 |
| CVE-2026-140044 | haute | busybox, busybox-binsh, ssl_client | grafana:13.4.1 | 3 | oui | 30 |
| CVE-2026-97044 | haute | golang.org/x/net, stdlib | grafana:13.4.1, postgres:17.12-alpine, prometheus:v3.17.0 | 32 | oui | 21 |
| CVE-2026-97048 | haute | stdlib | grafana:13.4.1, postgres:17.12-alpine, prometheus:v3.17.0 | 17 | oui | 21 |
| CVE-2026-97049 | haute | stdlib | grafana:13.4.1, postgres:17.12-alpine, prometheus:v3.17.0 | 17 | oui | 21 |
| CVE-2026-97050 | haute | stdlib | grafana:13.4.1, prometheus:v3.17.0 | 16 | oui | 21 |
| CVE-2026-97053 | haute | stdlib | grafana:13.4.1, postgres:17.12-alpine, prometheus:v3.17.0 | 17 | oui | 21 |
