# Analyse SonarQube de la version finale

Lecteurs : le jury technique. Preuve de l'indicateur 2 des [indicateurs de qualité](../quality-indicators.md).
Analyse du 01/01/2027, SonarQube 26.12 community, dans un conteneur supprimé après usage.

```bash
bash .github/scripts/measure-debt.sh
```

```text
bugs 0
code_smells 2
cognitive_complexity 364
coverage 95.0
duplicated_lines_density 0.0
ncloc 4840
security_hotspots 0
sqale_debt_ratio 0.0
sqale_index 40
sqale_rating 1.0
vulnerabilities 4
Fichiers les plus complexes (complexité cognitive, lignes, couverture) :
92 231 - apps/web/src/mock/mockApi.ts
30 129 90.0 services/catalog-service/src/main/java/shop/collector/catalog/submission/ArticleForm.java
23 246 97.8 apps/web/src/components/ArticleForm.tsx
17 113 88.1 services/catalog-service/src/main/java/shop/collector/catalog/outbox/OutboxPublisher.java
13 41 - apps/web/src/mock/devServer.ts
```

`sqale_index` est la dette en minutes. Les fichiers de `mock/` sont la fausse API du site, utile au développement seulement : elle n'est pas livrée, et sa couverture n'est pas comptée.

## Les six remarques restantes, et ce qu'on en fait

| Fichier | Remarque | Décision |
|---|---|---|
| `mock/devServer.ts:19`, `mock/mockApi.ts:160` | adresse en `http://` | Laissé : ces fichiers ne partent pas en production |
| `application.yaml:23` et `:24` | taille d'envoi au-dessus de 8 Mo | Accepté : 6 photos de 5 Mo au plus par article, avec un débit limité par adresse ; au-delà de 32 Mo, la requête est coupée |
| `mock/mockApi.ts:48` | expression régulière lente sur un long texte | Laissé : même raison que les deux premiers |
| `ContactDetailsRule.java:16` | expression régulière lente sur un long texte | **Vérifié** : voir ci-dessous |

## Un vendeur peut-il ralentir le contrôle avec un long texte ?

La question compte : une remarque du même genre, sur la même règle, a révélé le défaut le plus grave de l'audit ([essai](../../remediation/evidence/hostile-description.md)).

**Essai.** Les deux expressions du filtre (email et téléphone), sur dix textes répétitifs choisis pour les gêner (`x@x@x@…`, `+1+1+1…`, `a-a-a-…`), de 5 000 à 40 000 caractères. Java 21, moyenne de 50 recherches après mise en route.

| Longueur du texte | Cas le plus lent |
|---|---|
| 5 000 caractères, la limite du catalogue | 0,15 ms |
| 10 000 | 0,31 ms |
| 20 000 | 0,62 ms |
| 40 000 | 1,24 ms |

**Résultat.** Le temps double quand le texte double : pas d'explosion. Les répétitions sont écrites pour ne pas revenir en arrière (`++`) et sont bornées, ce que SonarQube ne reconnaît pas. La remarque reste ouverte, sans danger **pour les textes essayés**.
