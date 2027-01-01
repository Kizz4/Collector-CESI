# Image de moderation-service. Contexte de build : ce dossier.

# --- Build : Maven et JDK 21 -------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src

# Dépendances seules d'abord : cette couche reste en cache tant que pom.xml ne change pas.
COPY pom.xml ./
RUN mvn -B -q --no-transfer-progress dependency:go-offline

COPY src/main/ src/main/
# Sans les tests : ils lisent contracts/, hors de ce dossier. Ils tournent avec « ./mvnw verify ».
# Le .jar est rangé en couches, de la moins changeante à la plus changeante.
RUN mvn -B -q --no-transfer-progress -Dmaven.test.skip=true package \
 && cp target/*.jar application.jar \
 && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# --- Exécution ----------------------------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine AS runtime
# Prend les correctifs d'Alpine sortis depuis l'image de base, sinon le scan d'image peut la refuser.
RUN apk upgrade --no-cache
WORKDIR /app
COPY --from=build /src/extracted/dependencies/ ./
COPY --from=build /src/extracted/spring-boot-loader/ ./
COPY --from=build /src/extracted/snapshot-dependencies/ ./
COPY --from=build /src/extracted/application/ ./

# Port de gestion : sondes et métriques. Jamais publié par l'entrée.
EXPOSE 8081

# En nombre : Kubernetes doit pouvoir vérifier que ce n'est pas root (runAsNonRoot).
USER 10001:10001

# Lancé depuis /app : /app/config/application.yaml, s'il est monté, remplace les plafonds.
ENTRYPOINT ["java", "-jar", "application.jar"]
