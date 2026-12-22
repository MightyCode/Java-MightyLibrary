---
name: revue-pratiques
description: "Revue hebdomadaire des bonnes pratiques du projet (docs/bonnes-pratiques.md), point par point avec preuves. À utiliser quand l'utilisateur demande si le projet respecte toujours ses bonnes pratiques, ou lance /revue-pratiques (argument optionnel : période, ex. « depuis le 2026-11-01 »)."
---

# Revue des bonnes pratiques

`docs/bonnes-pratiques.md` fait foi (points et vérifications) : ce skill ne donne que la procédure. Rien n'est corrigé pendant la revue (sauf la date de la dernière revue dans `CLAUDE.md`).

## 1. Collecter
- Lire `docs/bonnes-pratiques.md` en entier.
- Période : celle donnée par l'utilisateur, sinon la dernière semaine.
- `python .claude/skills/revue-pratiques/collect.py --since "<période>"` : branches et fusions, commits (correctifs sans test, code ancien sans test, commits sans doc), tests, lignes conditionnelles de `current.md`, taille et forme des documents (fichiers lus en entier, `architecture/` sous 30 Ko, titres de `later.md`, sections de `decisions.md`, lignes de `debug-tools.md`), `printStackTrace`, `catch` vides, fichiers ouverts hors try-with-resources, âge de l'export IntelliJ.
- `mvn -o -q test` (commande Windows/Linux de `CLAUDE.md`) : résultat réel des tests.
- `python tools/analyse.py` (Error Prone + SpotBugs) et `python tools/coverage.py` (JaCoCo, rapport agrégé de tous les tests, GL compris ; ou `--from-ci` pour celui du dernier CI ; plancher `tools/coverage_floor.json` à relever si le total du CI l'a dépassé d'un point) : résumés à lire avec `--details`, `--classes` ou `--lines` seulement pour ce qui change ou ce qui est à risque (comparer à la revue précédente si elle est connue). Leurs constats entrent dans le tableau (point 11) et dans les actions proposées.
- Point 18 : relire côte à côte les règles communes du `CLAUDE.md` du moteur (« Règles pour Claude », « Conventions de code ») et celles de `C:\Autres\Projet\historia-vision-stone\CLAUDE.md` ; relever chaque règle du moteur ajoutée ou changée dans la période (`git log --since … -p -- CLAUDE.md`, par extraits) qui concerne un jeu et que le jeu ne dit pas, et les renvois du jeu vers des chemins du moteur qui n'existent plus. Ne rien écrire dans le dépôt du jeu : l'action proposée est faite par une discussion du jeu.
- Lire seulement ce que le rapport signale (extraits de code, commits avec `git show --stat`), jamais tout l'historique.
- Ne pas lancer le jeu : la revue juge si les vérifications en jeu ont été faites, elle ne les refait pas.

## 2. Juger
- Un drapeau du script n'est pas une faute : un correctif impossible à tester sans GL, un commit sans effet sur l'architecture sans doc, un fichier rendu ouvert à l'appelant sont acceptables. Le dire.
- Points de jugement (besoin réel, surface de l'API, vérifications en jeu, recul) : répondre d'après l'historique et ce que l'utilisateur a dit ; à défaut, « à confirmer » avec la question précise, jamais une supposition.
- Comparer avec la revue précédente si elle est dans la conversation ou si l'utilisateur la rappelle ; l'état n'est jamais écrit dans `bonnes-pratiques.md`.

## 3. Répondre
- Tableau, un point par ligne : numéro, point (quelques mots), verdict (**respecté** / **dérive** / **à confirmer**), preuve (une ligne : chiffre, fichier, commit), action proposée.
- Puis les 2 ou 3 actions prioritaires, et une seule question : laquelle faire (les corrections suivent les règles de `CLAUDE.md` : branche, commits, tests, docs).
- Mettre à jour la date « Dernière revue » de `CLAUDE.md` (Point hebdomadaire) à la date du jour : seule modification faite par la revue. Elle est commitée avec la première correction choisie après la revue, sur sa branche ; sans correction, seule (commit de docs admis sur `dev`, `bonnes-pratiques.md`, point 1).
- Si un point est devenu obsolète ou si l'utilisateur en ajoute un : proposer la modification de `docs/bonnes-pratiques.md` (règle et vérification, jamais l'état), et mettre `collect.py` à jour si le point est mesurable.
