# Image du site. Contexte de build : ce dossier (docker build apps/web).

# À garder égale à la version de .nvmrc.
FROM node:22-alpine AS build
WORKDIR /src

# Dépendances seules d'abord : la couche reste en cache tant qu'elles ne changent pas.
COPY package.json package-lock.json ./
# --ignore-scripts : aucun script d'installation d'une dépendance n'est exécuté.
RUN npm ci --ignore-scripts --no-audit --no-fund

COPY index.html vite.config.ts tsconfig*.json ./
COPY public/ public/
COPY src/ src/
RUN npm run build

FROM nginx:1.30-alpine-slim AS runtime
# Correctifs d'Alpine sortis depuis l'image de base, sans quoi le scan d'images peut la refuser.
RUN apk upgrade --no-cache
COPY nginx.conf /etc/nginx/nginx.conf
COPY --from=build /src/dist/ /srv/site/

EXPOSE 8080

# En nombre : Kubernetes doit pouvoir vérifier que ce n'est pas root.
USER 10001:10001

# Sans les scripts de démarrage de l'image de base, qui écrivent dans /etc/nginx.
ENTRYPOINT ["nginx"]
