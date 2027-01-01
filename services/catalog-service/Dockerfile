# Image de catalog-service. Contexte de build : ce dossier (services/catalog-service).
# En exécution : utilisateur 10001, racine en lecture seule possible, avec /tmp inscriptible (photos reçues, Tomcat).

# --- Build : Maven et JDK 21 -------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src

# Dépendances seules d'abord : cette couche reste en cache tant que pom.xml ne change pas.
COPY pom.xml ./
RUN mvn -B -q --no-transfer-progress dependency:go-offline

COPY src/main/ src/main/
# Sans les tests : ils lisent contracts/, hors de ce dossier, et demandent Docker. La CI les lance.
# Le .jar est ensuite rangé en dossiers, du moins changeant au plus changeant : un dossier par couche de l'image.
RUN mvn -B -q --no-transfer-progress -Dmaven.test.skip=true package \
 && cp target/*.jar application.jar \
 && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# --- Exécution : Java 21 sur Alpine ------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine AS runtime
# Prend les correctifs d'Alpine sortis depuis cette image de base.
RUN apk upgrade --no-cache
WORKDIR /app
COPY --from=build /src/extracted/dependencies/ ./
COPY --from=build /src/extracted/spring-boot-loader/ ./
COPY --from=build /src/extracted/snapshot-dependencies/ ./
COPY --from=build /src/extracted/application/ ./

# 8080 : l'API. 8081 : sondes et métriques, jamais publié par l'entrée.
EXPOSE 8080 8081

# En nombre : Kubernetes doit pouvoir vérifier que ce n'est pas root (runAsNonRoot).
USER 10001:10001

# Le décodage des photos demande de la mémoire : 60 % de la limite du conteneur au tas, au lieu de 25 % par défaut.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-XX:+ExitOnOutOfMemoryError", "-Djava.awt.headless=true", "-jar", "application.jar"]
