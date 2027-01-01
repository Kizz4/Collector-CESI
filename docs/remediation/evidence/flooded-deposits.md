# Un inconnu empêche les vendeurs de déposer

Essai du 01/01/2027 sur la version déployée : un inconnu sans compte envoie 50 dépôts par seconde, depuis une autre adresse que celle du vendeur. Pendant ce temps, le vendeur tente 10 dépôts.

```bash
bash tests/security-probes/flood-deposits.sh
```

`429` : refusé par l'entrée, trop de demandes. `400` : le dépôt, vide exprès, a atteint l'API.

| | Réponses au vendeur | Bloqués |
|---|---|---|
| Avant | 429 429 429 429 429 429 429 429 429 400 | **9 sur 10** |
| Après | 400 400 400 400 400 400 400 400 400 400 | **0 sur 10** |

**Cause.** L'entrée limite à 10 écritures par seconde et par adresse. Mais Kubernetes remplaçait l'adresse de chaque client par la sienne avant de transmettre la demande : tous les visiteurs partageaient une seule limite. La protection contre l'abus devenait le moyen d'abuser.

**Correction.** `externalTrafficPolicy: Local` dans `infra/cluster/traefik-values.yaml` : l'adresse du client est gardée. La connexion à Keycloak, limitée à 5 par seconde, profite du même réglage.

**Ce qui reste.** Une attaque depuis beaucoup d'adresses. Et les lectures, qui n'ont toujours aucune limite (constat S4).
