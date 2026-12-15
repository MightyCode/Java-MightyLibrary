# Manuel : règles d'écriture

Le manuel (`manual/`) est le site de l'utilisateur du jar : comment se servir du moteur, et pourquoi il est construit ainsi. `docs/` reste les notes internes. Fonctionnement de la construction : `architecture.md`, « Manuel » ; commandes : `debug-tools.md`, « Manuel ».

## Langues
- **Anglais d'abord** : `manual/en/` est la référence, écrite au fil de l'eau (une page par système à la fin de son gros point).
- **Français ensuite, en lot** : `manual/fr/` traduit `manual/en/`, avant chaque version publiée (`python tools/manual.py translations` : aucune page en retard ni manquante). Même arborescence, mêmes noms de fichiers. Une page peut manquer : le site français montre alors la page anglaise, avec un bandeau. Ses liens à ancre vers une page traduite prennent l'ancre du titre à la même place dans la traduction (mêmes titres, mêmes niveaux), sinon aucune ancre (`fallback_anchors` de `tools/manual.py`).
- Une page n'existe jamais en français seulement (test `RealManualTest`).
- **Empreinte** : toute page traduite porte dans son en-tête YAML `translation_of:`, l'empreinte de la page anglaise qu'elle traduit, écrite par `python tools/manual.py stamp manual/fr/<page>` une fois la traduction faite ou relue (jamais à la main, jamais sans relecture). Sans empreinte, la construction échoue ; quand la page anglaise change, la traduction reste affichée avec un bandeau qui renvoie vers l'anglais, jusqu'à sa mise à jour et un nouveau `stamp`.

## Ton
- Deuxième personne (« you » / « vous »), phrases courtes, présent.
- Le pourquoi avec le comment : une règle ou un choix du moteur vient avec sa raison, en une phrase.
- Rien de propre à la démo présenté comme du moteur ; aucun type `INTERNAL` cité.
- Pas d'historique (« désormais », « depuis la version… ») : le manuel décrit le moteur tel qu'il est.

## Gabarit d'une page
1. **Titre** (`# …`) : le premier titre nomme la page dans la navigation (ou `title:` dans l'en-tête YAML, si la page doit s'appeler autrement dans la navigation, comme l'accueil).
2. **À quoi sert** : un paragraphe.
3. **Exemple minimal** : le plus petit code qui marche, inclus depuis `manual/examples` (« Exemples et liens »).
4. **Détails** : sections `##`, options, cas limites.
5. **Voir aussi** : liens vers les pages voisines.

## Sections (Diátaxis)
- **Getting started** (`getting-started/`) : leçon guidée du début à la fin, qui aboutit à un petit jeu qui tourne.
- **Concepts** (`concepts/`) : explication d'une partie du moteur (rôle, choix, points d'accroche), sans tâche à suivre.
- **Guides** (`guides/`) : une tâche précise avec ce que le moteur fournit déjà.
- **Extending** (`extending/`) : remplacer ou étendre une partie (héritage d'une classe de base, injection), ce qu'on peut changer, ce qu'on doit appeler.
- **Recipes** (`recipes/`) : solution courte à copier, sans l'explication complète.
- **Reference** (`reference/`) : API (Javadoc de la bibliothèque `reference/api/` et du kit `reference/test-api/`, générée par `tools/manual.py`, en anglais seulement, aussi sur le site français : la page de la section le dit) et pages générées (`reference/commands.md` depuis l'aide de chaque commande, `reference/lua-api.md` depuis les déclarations du registre (`lua api --json`, `ManualLuaApiTest`), `reference/demo-scenes.md` depuis `DemoScenes`, en anglais dans les deux langues), à consulter. Le texte de l'API s'écrit dans les sources (`CLAUDE.md`, conventions), celui des commandes dans leur description et leur syntaxe (en anglais), celui de l'API des scripts dans les descriptions des `ScriptSignature`, celui des scènes dans `DemoScenes` : jamais dans `manual/`. Une page générée ne s'écrit jamais à la main (aucune source à son chemin : `RealManualTest`).

## Exemples et liens
- **Code inclus, jamais recopié** : un exemple est un fichier de `manual/examples/src/main/java/io/github/mightycode/mightylibmanual/` (un fichier par sujet, nommé comme lui : `HelloScene2D`), compilé contre la seule API publique (module Java qui ne lit que la bibliothèque) ; une ligne seule `[[example:HelloScene2D#scene]]` l'inclut (sans `#région` : le fichier entier ; nom avec extension pour un autre fichier : `[[example:config.json]]`). Régions marquées comme dans la JEP 413 : `// @start region=nom` … `// @end` (ou `// @end region=nom`), imbrication permise ; les marqueurs disparaissent du bloc, désindenté. Les autres balises de la JEP (`@highlight`, `@replace`, `@link`) sont refusées. Le commentaire de l'exemple est en anglais, comme le reste du code.
- **Jeu de la leçon** (`manual/getting-started/`) : la leçon Getting started montre le code final d'un vrai projet, compilé et testé par la CI comme son lecteur le construit ; chaque page en inclut les régions (nommées par étape : `scene-…`, `keyboard-…`, `score-…`, `console`) et dit où les placer, puis le fichier entier. Une étape intermédiaire n'est jamais écrite à part. Un nom présent dans les deux racines (`module-info.java`) s'inclut par la fin de son chemin relatif à `manual/` : `[[example:getting-started/src/main/java/module-info.java]]`. Un changement de ce jeu se vérifie par `python tools/manual.py getting-started`.
- **Exemple exécutable = test** : un exemple qui s'exécute (scène, service, commande, loader) a son test JUnit dans `manual/examples/src/test/java` avec le kit (`TestEngine` sans GL si possible, sinon `@MightySceneTest`, tag `gl` : la scène se lance, ni ERROR ni fuite) ; un fragment qui ne s'exécute pas seul est au moins compilé.
- **Liens vers l'API** : `[[api:Scene]]`, `[[api:Camera2D#setZoomLevel]]` (première surcharge), `[[api:Camera2D#setZoomLevel(float)]]` (signature exacte, types simples, `[[api:Scene#launch(String[])]]` pour un tableau), nom qualifié si le nom simple est ambigu, `[[api:Resources.AllResourcesMethod]]` (type imbriqué), `[[api:Camera2D#setZoomLevel|le zoom]]` (texte du lien). Vérifiés contre la Javadoc publiée : un type ou un membre disparu, ou interne, fait échouer la construction. Un nom de type sans lien s'écrit en code (`` `Camera2D` ``) : `affected` le trouve aussi.
- Ni lien ni inclusion n'est traité dans un bloc de code ; un lien dans du code en ligne non plus (pour montrer la syntaxe).
- **Relecture** : `python tools/manual.py affected --base dev` liste les pages à relire pour les changements d'une branche (lancé par `/pr-ml`).

## Fichiers
- Noms en kebab-case anglais, identiques en français (`concepts/scene-life-cycle.md`) ; une section = un dossier avec son `index.md`.
- Toute page est dans la navigation (`nav` de `manual/mkdocs.yml`, chemins relatifs à `manual/<langue>/`), sinon la construction échoue.
- Liens entre pages par chemin relatif du fichier Markdown (`../guides/index.md#section`) : vérifiés par la construction stricte.

## Commandes
- `python tools/manual.py build` : construction stricte des deux langues (lien, ancre, page hors navigation, exemple ou région absents, lien vers l'API cassé, page traduite sans empreinte = échec ; une traduction en retard jamais).
- `python tools/manual.py translations` : état des traductions ; `stamp <page>…` : empreinte après traduction ; `affected [--base dev]` : pages à relire.
- `python tools/manual.py serve` : relecture dans le navigateur, reconstruit à chaque changement de `manual/` (recharger la page).
- `python -m unittest discover -s tools/tests` : tests du prétraitement.
