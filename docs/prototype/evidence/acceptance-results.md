# Tests d’acceptation

Date : 2027-01-01T16:54:59.299Z. Adresse : https://collector.localhost:30443. Résultat de la série : passed.

**18 critères réussis sur 18.**

| Critère | Test | Résultat | Durée |
|---|---|---|---|
| US1.1 | un vendeur connecté dépose un article complet, enregistré « en contrôle » | réussi | 0.7 s |
| US1.2 | un champ manquant ou un fichier refusé est rejeté, avec chaque erreur indiquée | réussi | 1.0 s |
| US1.3 | sans connexion ou sans le rôle vendeur, le dépôt est refusé et rien n’est enregistré | réussi | 0.5 s |
| US1.4 | contrôle arrêté : le dépôt est accepté, puis contrôlé au redémarrage | réussi | 22.5 s |
| US2.1 | un email ou un téléphone dans le titre ou la description fait refuser l’article | réussi | 1.1 s |
| US2.2 | une description de moins de 50 caractères fait refuser l’article | réussi | 0.5 s |
| US2.3 | un prix au-dessus du plafond, seul défaut, met l’article « à vérifier » | réussi | 0.5 s |
| US2.4 | un article conforme passe « en ligne » sans action humaine | réussi | 0.5 s |
| US3.1 | l’admin voit uniquement les articles « à vérifier », avec la raison | réussi | 1.4 s |
| US3.2 | l’admin accepte, ou refuse avec un motif obligatoire | réussi | 1.6 s |
| US3.3 | un vendeur ou un acheteur ne peut ni voir la liste ni trancher | réussi | 1.2 s |
| US3.4 | l’admin retire un article en ligne, avec un motif obligatoire | réussi | 1.0 s |
| US4.1 | le vendeur voit ses articles, leur état et le motif d’un refus | réussi | 1.5 s |
| US4.2 | un article refusé et corrigé repasse « en contrôle » | réussi | 1.6 s |
| US4.3 | un vendeur ne peut ni suivre ni modifier l’article d’un autre | réussi | 1.0 s |
| US5.1 | un visiteur voit seulement les articles « en ligne » | réussi | 1.8 s |
| US5.2 | un visiteur ouvre un article : photos, description, prix et frais de port | réussi | 0.7 s |
| US5.3 | l’adresse d’un article qui n’est pas en ligne répond « introuvable » | réussi | 1.2 s |
