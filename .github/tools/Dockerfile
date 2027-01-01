# Les images des outils de la chaîne, écrites à un seul endroit. Ce fichier n'est jamais
# construit : les scripts y lisent l'image par le nom d'étape, et Dependabot le tient à jour.
# Trivy : jamais 0.69.4, 0.69.5 ni 0.69.6 (GHSA-69fq-xp46-6x23).
FROM aquasec/trivy:0.77.0 AS trivy
FROM zricethezav/gitleaks:v8.30.1 AS gitleaks
FROM semgrep/semgrep:1.190.0 AS semgrep
FROM zaproxy/zap-stable:2.17.1 AS zap
FROM redocly/cli:2.99.0 AS redocly
FROM python:3.13-slim AS python
# Mesure de la dette, hors de la chaîne (scripts/measure-debt.sh).
FROM sonarqube:26.12.0.136340-community AS sonarqube
FROM sonarsource/sonar-scanner-cli:12.5.0.4351_8.5.0 AS sonar-scanner
# Pour construire en local un module Java sur un poste sans javac.
FROM maven:3.9-eclipse-temurin-21 AS maven
