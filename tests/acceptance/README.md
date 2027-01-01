# Tests d'acceptation

Un test Playwright par critère de `docs/prototype/backlog.md`, joué sur l'application déployée dans le
cluster `collector`. Le titre de chaque test commence par le numéro du critère.

```bash
bash tests/acceptance/run.sh                  # les 18 critères
bash tests/acceptance/run.sh --grep 'US1\.'   # une user story
bash tests/acceptance/seed-catalog.sh         # 44 articles de démonstration (rejouable)
```

- Rapports : `reports/acceptance/results.md` (critère, résultat, durée) et `reports/acceptance/html`.
- Les écrans passent par le navigateur et la page de connexion de Keycloak ; les refus d'accès sont
  aussi essayés sur l'API avec le jeton du compte.
- US1.4 met `moderation-service` à 0 puis le remet au minimum de son HPA, même si l'essai est coupé.
- Les mots de passe des comptes sont lus dans les Secrets du cluster et n'apparaissent dans aucun rapport.
- Chaque test crée ses propres articles (« Essai … »), qui restent dans le catalogue. Pour une
  démonstration, lancer `seed-catalog.sh --reset` après les tests : il efface **tous** les articles du
  cluster, puis dépose les 44.
- `npm run types` (après `npm ci`) vérifie les types, scripts de pannes compris.
