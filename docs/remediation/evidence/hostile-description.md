# Essai du 01/01/2027 : une description piégée arrête le contrôle

**Question.** SonarQube (règle `java:S5998`) signale que l'expression qui cherche les emails peut faire déborder la pile. Est-ce exploitable par un vendeur ?

**Montage.** L'image de `moderation-service` et un RabbitMQ 4.4.2 jetables, sur un réseau Docker à part. Deux messages `ArticleSubmitted` conformes au contrat : le premier a pour description `x@` suivi de 2499 fois `a.` (5000 caractères, la limite du catalogue), le second est un dépôt normal.

**Résultat après 25 secondes**

| | Avant correction | Après correction |
|---|---|---|
| Messages encore bloqués dans la file | 2 | 0 |
| Verdicts rendus | 0 | 2 |
| Sonde de vie | 503 | 200 |
| Journal | `StackOverflowError`, puis `Consumer thread error, thread abort` | `Article contrôlé` deux fois |

**Pourquoi c'est grave.** Le dépôt normal est bloqué lui aussi. Kubernetes redémarre le pod, RabbitMQ lui redonne le même message, et le service retombe. Il suffit d'un compte vendeur et d'une seule requête.

**Correction**

1. `ContactDetailsRule` : dix niveaux de domaine au plus, donc plus de débordement possible.
2. `ArticleSubmittedListener` : un `StackOverflowError` est traité comme un échec ordinaire (trois essais, puis DLQ). Une future règle fautive ne pourra pas arrêter le service.

**Tests de non-régression**, rouges avant la correction et verts après : `ContactDetailsRuleTest.should_survive_a_domain_made_of_thousands_of_dots` et `ArticleSubmittedListenerTest.should_set_aside_after_three_retries`.
