# Pannes provoquées

```bash
bash tests/resilience/run.sh               # les six scènes
bash tests/resilience/run.sh pod rollout   # celles qu'on nomme
```

| Scène | Ce qu'on casse | Réussie si |
|---|---|---|
| `moderation` | le contrôle arrêté pendant des dépôts | tous acceptés, gardés « en contrôle », tous contrôlés ensuite |
| `rabbitmq` | le courtier arrêté pendant des dépôts | idem |
| `pod` | un pod du catalogue supprimé pendant des lectures | aucune requête en échec |
| `rollout` | redéploiement du catalogue pendant des lectures | aucune requête en échec |
| `database` | le pod de PostgreSQL supprimé pendant des lectures, après des dépôts | erreurs admises (une seule copie), retour sans intervention en moins de 60 s, aucun dépôt perdu |
| `database-stopped` | PostgreSQL arrêté une minute, pendant que les verdicts arrivent | tous appliqués à son retour, aucun article bloqué « en contrôle » |

Résumé dans `reports/resilience/summary.md` : ce qu'on casse, ce qu'on attend, les mesures, le verdict.
La base, le courtier et le contrôle sont remis en route à la sortie du script, y compris après un échec ou
`Ctrl-C` ; un essai tué net est réparé au lancement suivant. `READS_PER_SECOND` règle le débit des
lectures.
