# Manuel : règles d'écriture

Le manuel (`manual/`) est le site de l'utilisateur du jar : comment se servir du moteur, et pourquoi il est construit ainsi. `docs/` reste les notes internes. Fonctionnement de la construction : `architecture.md`, « Manuel » ; commandes : `debug-tools.md`, « Manuel ».

## Langues
- **Anglais d'abord** : `manual/en/` est la référence, écrite au fil de l'eau (une page par système à la fin de son gros point).
- **Français ensuite, en lot** : `manual/fr/` traduit `manual/en/`, avant chaque version publiée. Même arborescence, mêmes noms de fichiers. Une page peut manquer : le site français montre alors la page anglaise, avec un bandeau.
- Une page n'existe jamais en français seulement (test `RealManualTest`).

## Ton
- Deuxième personne (« you » / « vous »), phrases courtes, présent.
- Le pourquoi avec le comment : une règle ou un choix du moteur vient avec sa raison, en une phrase.
- Rien de propre à la démo présenté comme du moteur ; aucun type `INTERNAL` cité.
- Pas d'historique (« désormais », « depuis la version… ») : le manuel décrit le moteur tel qu'il est.

## Gabarit d'une page
1. **Titre** (`# …`) : le premier titre nomme la page dans la navigation (ou `title:` dans l'en-tête YAML, si la page doit s'appeler autrement dans la navigation, comme l'accueil).
2. **À quoi sert** : un paragraphe.
3. **Exemple minimal** : le plus petit code qui marche.
4. **Détails** : sections `##`, options, cas limites.
5. **Voir aussi** : liens vers les pages voisines.

## Sections (Diátaxis)
- **Getting started** (`getting-started/`) : leçon guidée du début à la fin, qui aboutit à un petit jeu qui tourne.
- **Concepts** (`concepts/`) : explication d'une partie du moteur (rôle, choix, points d'accroche), sans tâche à suivre.
- **Guides** (`guides/`) : une tâche précise avec ce que le moteur fournit déjà.
- **Extending** (`extending/`) : remplacer ou étendre une partie (héritage d'une classe de base, injection), ce qu'on peut changer, ce qu'on doit appeler.
- **Recipes** (`recipes/`) : solution courte à copier, sans l'explication complète.
- **Reference** (`reference/`) : API (Javadoc de la bibliothèque `reference/api/` et du kit `reference/test-api/`, générée par `tools/manual.py`, en anglais seulement, aussi sur le site français : la page de la section le dit) et pages générées, à consulter. Le texte de l'API s'écrit dans les sources (`CLAUDE.md`, conventions), jamais dans `manual/`.

## Fichiers
- Noms en kebab-case anglais, identiques en français (`concepts/scene-life-cycle.md`) ; une section = un dossier avec son `index.md`.
- Toute page est dans la navigation (`nav` de `manual/mkdocs.yml`, chemins relatifs à `manual/<langue>/`), sinon la construction échoue.
- Liens entre pages par chemin relatif du fichier Markdown (`../guides/index.md#section`) : vérifiés par la construction stricte.

## Commandes
- `python tools/manual.py build` : construction stricte des deux langues (lien, ancre ou page hors navigation = échec).
- `python tools/manual.py serve` : relecture dans le navigateur, reconstruit à chaque changement de `manual/` (recharger la page).
- `python -m unittest discover -s tools/tests` : tests du prétraitement.
