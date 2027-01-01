# Site Collector.shop

React 19, TypeScript, Vite, servi par nginx. Les textes sont dans `src/messages.fr.ts`, les types de l'API sont générés depuis `contracts/openapi/`.

## Commandes

Node 22.22.2 au moins (`.nvmrc`).

| Commande | Rôle |
|---|---|
| `npm ci --ignore-scripts` | installer |
| `npm run dev` | site avec données simulées sur http://localhost:5173 ; « Se connecter » demande un compte : `camille`, `lou`, `sacha`, `admin-collector` |
| `npm test` | tests, couverture (`coverage/`), rapport JUnit (`test-results/vitest.xml`) |
| `npm run lint` | ESLint, types, et types de l'API à jour avec le contrat |
| `npm run contracts` | régénérer les types de l'API |
| `npm run build` | version de production dans `dist/`, sans les données simulées |
| `docker build -t collector-web .` | image |

## En production

Le site, l'API (`/api`) et Keycloak (`/auth`) sont à la même adresse : l'image n'a aucune variable à régler.
Keycloak doit connaître le client public `collector-web` avec :

- redirection après connexion : `<adresse>/connexion/retour`
- redirection après déconnexion : `<adresse>/`

L'image écoute sur le port 8080 (sonde `/healthz`), en utilisateur 10001, et tourne en racine en lecture seule avec un `/tmp` inscriptible.
