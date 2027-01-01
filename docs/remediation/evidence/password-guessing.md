# Essai du 01/01/2027 : deviner un mot de passe en série

**Question.** L'entrée limite la connexion à 5 requêtes par seconde et par adresse. Cela suffit-il à protéger un compte ?

**Montage.** `bash tests/security-probes/guess-password.sh`, sur l'application déployée. Le script passe par la vraie page de connexion : 30 mauvais mots de passe sur le compte `sacha`, puis le bon. Il reste sous la limite de débit, comme le ferait un attaquant patient.

| | Avant correction | Après correction |
|---|---|---|
| 30 mauvais mots de passe | refusés, en 10 s | refusés, en 11 s |
| Le bon mot de passe, juste après | **accepté** | **refusé** : compte bloqué pour un temps |

**Pourquoi c'est grave.** À 3 essais par seconde, une seule adresse essaie environ 260 000 mots de passe par jour sans que rien ne réagisse. Le compte de l'admin décide de ce qui est publié.

**Correction**, dans `infra/charts/collector/files/collector-realm.json` : blocage après 10 échecs, une minute puis de plus en plus longtemps, 15 minutes au plus. Le compte se débloque seul.

**Ce qui reste**

- Quelqu'un peut bloquer le compte d'un autre en se trompant exprès. Risque accepté : 15 minutes au plus.
- Un mot de passe volé ailleurs marche du premier coup. Seul un second facteur l'arrête : action 2 du [plan](../remediation-plan.md).
