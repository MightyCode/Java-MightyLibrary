# Manuel : contre la péremption

**Statut : validé.**

Décisions prises :
- Exemples du manuel dans un module Maven `manual/examples` (quatrième module du réacteur, hérite de `game-parent` comme un jeu, compilé en module Java).
- Chaque exemple compile ; chaque exemple exécutable a son test JUnit du kit.
- Régions des fichiers d'exemple marquées par la syntaxe de la JEP 413 (`// @start region=nom` … `// @end`).
- Construction en échec pour un lien vers l'API cassé, un exemple ou une région absents, une page générée en échec ; une traduction en retard ne fait jamais échouer.
- Liens `[[api:Classe#membre]]` : nom seul ou signature exacte, nom simple cherché dans la bibliothèque et le kit.
- Pages générées : commandes du moteur, scènes de la démo.
- Empreinte du contenu de la page anglaise dans l'en-tête de la page française.
- Descriptions des commandes en anglais seul.

## Pour démarrer
- Lire : `docs/manuel.md` (règles d'écriture), `docs/architecture.md`, « Manuel » et « API publique », `docs/debug-tools.md`, « Manuel » et « Commandes » (aide JSON de `help <cmd>`), `docs/decisions.md` (ligne « Manuel : MkDocs + Material figés… »), `tools/manual.py` (`TRANSFORMS`, `Page`, `NAV`, `stage_language`, `generate_api`, `stage_api`), `tools/tests/test_manual.py`.
- Branche de sujet depuis `dev` : `feature/manual-staleness`.
- Compiler et tester avec les commandes de `CLAUDE.md` (`compile`, `test`, `package` à l'étape 1 : nouveau module), `python tools/manual.py build` et `python -m unittest discover -s tools/tests` à chaque étape qui touche le manuel ; vérifier le site avec `python tools/manual.py serve` en prévenant l'utilisateur.

## Contexte : ce qui existe
- `manual/en/`, `manual/fr/` : pages des sections, encore presque vides (`index.md` de chaque section). `manual/mkdocs.yml` commun.
- `tools/manual.py` : copie par langue dans `target/manual/build/<langue>/docs/`, repli des traductions (`collect_files`), liste `TRANSFORMS` de fonctions pures `(texte, Page) → texte` (seule : `fallback_notice`), `NAV` (pages et `Section` avec liens vers la Javadoc), Javadoc générée par un appel de Maven (`API_MAVEN_GOALS`, `generate_api`) puis copiée dans `reference/api/` et `reference/test-api/` (`stage_api`), `--no-api` = page d'attente. Codes de sortie 0/1/2, `ManualError`.
- La Javadoc produit `type-search-index.js`, `member-search-index.js`, `package-search-index.js` (`[{"p": package, "c": classe, "l": "setZoomLevel(Vector2f)", "u": "setZoomLevel(org.joml.Vector2f)"}…]`, `u` absent quand il vaut `l`) : seule l'API publiée y est, donc un type interne n'a pas d'entrée.
- Commandes : toutes celles du moteur sont enregistrées globalement (`utils/enginecommand/internal/ListGeneralCommand`), aucune par une fenêtre ; le kit n'en ajoute pas. `CommandParser.helpJson(id, level, context)` / `CommandHelp.HelpJson` donnent l'arbre (`id`, `level`, `description`, `branches` : `usage`, `description`, `arguments`, `options`). Un `TestEngine` du kit sans fenêtre suffit (`HeadlessTestEngineTest`).
- Scènes de la démo : `demo/.../scenes/DemoScenes.java` (classe, fabrique, description, `IdOf`).
- Tests du prétraitement : `tools/tests/test_manual.py` (dossiers temporaires, `RealManualTest` sur les vraies sources).
- CI : job `test` (`mvn verify`, donc tout nouveau module et ses tests), job `manual` (`python tools/manual.py --no-venv build`, Java 21).

## Décisions
1. **Module `manual/examples`** (`artifactId` `mightylib-manual-examples`, non publié), `<module>manual/examples</module>` du pom racine, parent `mightylib-game-parent` (comme `demo/`), `module-info.java` qui ne `requires` que `io.github.mightycode.mightylib` (et ce que les exemples lisent de LWJGL) : un exemple qui touche un package non exporté ne compile pas. Package `io.github.mightycode.mightylibmanual` (jamais un package de la bibliothèque). Rien de la démo. `manual/` reste sinon hors de Maven.
2. **Exemples exécutés** : tout exemple exécutable (scène, service, commande, loader) a son test JUnit dans `manual/examples/src/test/java`, avec le kit (`TestEngine` sans GL quand c'est possible, sinon `@MightySceneTest`, tag `gl`) ; un fragment qui ne s'exécute pas seul (signature, configuration) est au moins compilé.
3. **Inclusion** : une ligne seule `[[example:NomDuFichier#region]]` dans une page devient un bloc ```` ```java ```` ; le fichier est cherché par son nom (`HelloScene` → `HelloScene.java`) sous `manual/examples/src/` (main et test), absent ou ambigu = échec ; sans `#region` : le fichier entier. Marqueurs JEP 413 `// @start region=nom` (ou `region="nom"`) … `// @end` (ou `// @end region=nom`), imbrication permise ; les lignes de marqueurs sont retirées (y compris celles des régions imbriquées), le bloc est désindenté. Les autres balises de la JEP (`@highlight`, `@replace`, `@link`) sont refusées (échec) plutôt que montrées telles quelles. Les liens et inclusions dans un bloc de code ne sont pas traités.
4. **Liens vers l'API** : `[[api:Camera2D]]`, `[[api:Camera2D#setZoomLevel]]`, `[[api:Camera2D#setZoomLevel(float)]]`, `[[api:io.github.….Camera2D#…]]`, texte changé par `|` (`[[api:Camera2D#setZoomLevel|zoom]]`). Résolus dans les index de la Javadoc de la bibliothèque puis du kit ; nom simple trouvé dans plusieurs packages = échec qui liste les noms qualifiés ; membre par nom seul = la première surcharge de l'index, valable s'il en existe une ; signature = exacte (types simples comme `l` de l'index). Texte par défaut `` `Camera2D` ``, `` `Camera2D.setZoomLevel()` ``. Lien relatif depuis la page vers `reference/api/<package en dossiers>/<Classe>.html#<u>`. Types imbriqués : `[[api:Outer.Inner]]`. Avec `--no-api` : texte en code sans lien, et une ligne « N API links not checked (--no-api) ».
5. **Échecs** : chaque transformation lève `ManualError` ; toutes les erreurs de toutes les pages sont rassemblées avant d'échouer (une ligne par page et lien), code de sortie 1.
6. **Pages générées**, jamais commitées, produites à chaque construction dans le `docs/` de chaque langue, en anglais dans les deux (comme la Javadoc ; la page `reference/index.md` française le dit) :
   - `reference/commands.md` : toute commande d'un `TestEngine` sans plugin de jeu, triées par identifiant, niveau affiché, description, une ligne d'usage par branche, arguments et options, depuis l'aide JSON au niveau `DEV` ;
   - `reference/demo-scenes.md` : scènes de `DemoScenes` (identifiant, description, lien vers la source sur GitHub, branche `dev`), présentées comme la démo du dépôt, pas comme le moteur.
   - Les données viennent de deux tests JUnit inactifs par défaut (comme les bancs, `-Dmightylib.manual.out=<dossier>`) : `ManualCommandsTest` (`manual/examples`) et `ManualDemoScenesTest` (`demo`), qui écrivent `commands.json` et `demo-scenes.json` ; `tools/manual.py` les lance dans son appel de Maven (un seul appel si possible, avec la Javadoc) et rend le Markdown (fonctions pures testées sur du JSON d'essai). `--no-api` : pages d'attente, sans Maven.
7. **Empreinte des traductions** : en-tête YAML de la page française `translation_of: <12 premiers caractères hexadécimaux du sha256>` du texte anglais normalisé (fins de ligne LF, espaces de fin de ligne retirés, en-tête YAML exclu). Page en retard = traduction gardée, admonition sous le titre « La version anglaise de cette page a changé depuis sa traduction. » avec lien vers la page anglaise. Page française sans empreinte = échec (`RealManualTest` et construction). `python tools/manual.py translations` : pages manquantes, en retard, à jour (code 0) ; `python tools/manual.py stamp <page>…` écrit l'empreinte actuelle après traduction (jamais de `--all`).
8. **Langue des commandes** : anglais seul ; les clés de langue viendront avec « Thème, tailles automatiques et langues » (`later.md`).

9. **Pages à relire** : `python tools/manual.py affected [--base dev] [--json]` liste, pour le diff depuis la base de fusion avec `--base` (plus les changements non commités), les pages de `manual/en/` qui ont un `[[api:…]]` vers un type public modifié ou l'un de ses membres, qui incluent un fichier modifié de `manual/examples`, ou qui citent un type modifié en `code` sans lien (mot entier, nom simple). Types modifiés : fichiers `.java` modifiés de `mightylib/src/main` et `mightylib-test/src/main`, leur type de premier niveau et leurs types imbriqués `public` (lecture simple de la source). Logique pure `(fichiers modifiés, textes des fichiers, pages) → pages` testée sans git ; seul l'appel de `git diff --name-only` touche git. Lancé par `/pr-ml`, qui relit les pages listées.
10. **Premier usage réel** : l'accueil (`manual/en/index.md`, puis sa traduction) montre une scène 2D minimale incluse depuis `manual/examples` (exécutée par son test) avec un lien `[[api:Scene]]` : la CI vérifie tout le circuit dès ce point.

## Étapes
Un commit par étape ; chacune peut être fusionnée seule après l'étape 1 (sauf 10, qui suppose les autres).

1. **Module `manual/examples`.** `manual/examples/pom.xml` (parent `mightylib-game-parent`, dépendance `mightylib`, kit en portée `test`, pas de déploiement), `module-info.java`, `<module>manual/examples</module>` du pom racine. Premier exemple `HelloScene2D` (scène 2D minimale : caméra, un texte ou un rectangle ; régions `// @start region=scene` … `// @end`), son test `HelloScene2DTest` (`@MightySceneTest` : la scène se lance, rien en ERROR ; sans fuite par `SceneRunner`). Vérifier `mvn -o -q compile`, `test`, `package` (exemples contre les jars) ; que `tools/analyse.py` couvre le module (sinon l'y ajouter). Pas de lien à la démo.
2. **Inclusion des exemples** (`tools/manual.py`). Transformation `include_examples` (décision 3), avec un collecteur d'erreurs commun aux transformations (décision 5 : toutes les erreurs listées, puis code 1) ; `EXAMPLES_DIR = manual/examples/src`. Tests (`tools/tests/test_manual.py`) : fichier entier, région, régions imbriquées et leurs marqueurs retirés, `region="nom"`, `@end region=nom`, désindentation, fichier absent, ambigu, région absente, balise JEP non prise en charge, ligne dans un bloc de code ignorée, plusieurs erreurs rassemblées.
3. **Liens vers l'API.** Lecture des index de la Javadoc copiée (`reference/api/`, `reference/test-api/` : contenu JS `xxxSearchIndex = [...];` lu comme JSON après le `=`), transformation `api_links` (décision 4), mode `--no-api`. Le paramètre de contexte passe par une fabrique (`api_links(index)` rend la fonction `(texte, page)`) : `TRANSFORMS` reste une liste de fonctions pures. Tests sur des index d'essai : type, membre par nom, signature exacte, surcharge absente, nom qualifié, ambiguïté entre bibliothèque et kit, type imbriqué, `|texte`, chemin relatif depuis une page profonde, lien dans un bloc de code ignoré, `--no-api`.
4. **Page des commandes.** `ManualCommandsTest` (`manual/examples/src/test/java`, inactif sans `-Dmightylib.manual.out`) : `TestEngine` sans plugin de jeu ni fenêtre, chaque commande enregistrée, aide JSON au niveau `DEV` (`CommandParser.helpJson` par l'API publique des commandes ; s'il manque un accès public, s'arrêter et demander) → `commands.json`. `tools/manual.py` : appel de Maven étendu (mêmes options que la Javadoc, `-pl` avec `manual/examples`, test choisi, `-Dsurefire.failIfNoSpecifiedTests=false`), rendu `reference/commands.md` (identifiant, niveau, description, usages, arguments et options en tableaux), ajouté à `NAV` (section Reference), page d'attente avec `--no-api`. Tests du rendu sur du JSON d'essai (ordre, niveaux, option répétable, valeurs, échappement du Markdown `|`).
5. **Page des scènes de la démo.** `ManualDemoScenesTest` (`demo/src/test/java`, même interrupteur) : chaque entrée de `DemoScenes` (identifiant, chemin de la source relatif au dépôt, description) → `demo-scenes.json` ; rendu `reference/demo-scenes.md` (une ligne par scène, lien `https://github.com/MightyCode/Java-MightyLibrary/blob/dev/<chemin>`, phrase d'en-tête : « These scenes belong to the demo of the repository, not to the engine. »), `NAV`, page d'attente. Tests du rendu.
6. **Empreinte des traductions.** `translation_of` (décision 7) : calcul, transformation qui ajoute l'admonition d'une page en retard (même place que `fallback_notice`), échec d'une page française sans empreinte, commandes `translations` et `stamp`. Empreinte des pages françaises existantes (après relecture : traduction à jour ou non). `RealManualTest` : toute page de `manual/fr/` a son empreinte. Tests : normalisation (CRLF, espaces de fin, en-tête exclu), à jour, en retard, absente, `stamp` qui ne touche que l'en-tête.
7. **Pages à relire.** `affected` (décision 9). Tests de la logique pure : lien vers le type, vers un membre, inclusion d'un exemple modifié, nom en `code`, mot partiel ignoré (`Camera2D` ne prend pas `Camera2DTest`), type imbriqué public, fichier hors des sources principales ignoré.
8. **Premier usage réel** (décision 10). `manual/en/index.md` : court paragraphe, `[[example:HelloScene2D#scene]]`, `[[api:Scene]]` ; `manual/fr/index.md` traduit et `stamp`. `python tools/manual.py build` puis `serve` (prévenir l'utilisateur) : bloc de code et lien justes dans les deux langues, pages générées présentes.
9. **Règles et documents** (liste plus bas). Ne pas supprimer ce plan.

## Démo
- Pas de nouvelle scène : les exemples du manuel sont dans `manual/examples`. La démo reçoit seulement `ManualDemoScenesTest`.

## Documents à mettre à jour à la fin
- `docs/manuel.md` : syntaxe `[[example:…]]` et `[[api:…]]`, règles des exemples (un fichier par sujet dans `manual/examples`, régions JEP 413, test exigé pour un exemple exécutable), pages générées (ne jamais les écrire à la main), empreinte et `stamp` après traduction, `translations`, `affected`.
- `docs/architecture.md`, « Manuel » : nouvelles transformations, index de l'API, données générées, module `manual/examples` ; section du build : quatre modules.
- `docs/debug-tools.md`, « Manuel » : `affected`, `translations`, `stamp`, appel de Maven étendu, interrupteur `-Dmightylib.manual.out`.
- `docs/decisions.md` : exemples exécutés dans un module compilé en module Java ; empreinte du contenu plutôt que commit ; pages générées jamais commitées.
- `docs/bonnes-pratiques.md` : nouveau point « Manuel à jour » (vérification : `manual.py build` sans erreur, `affected` relu par `/pr-ml`, `translations` avant une version publiée).
- `CLAUDE.md` : quatre modules (`manual/examples`, son package) ; tests couverts (`HelloScene2DTest`, tests du prétraitement : inclusion, liens, pages générées, empreintes, `affected`) ; règle de fin d'objectif : les pages du manuel du système sont écrites à la fin de son gros point (exemples dans `manual/examples` avec leurs tests).
- `.claude/skills/pr-ml/SKILL.md` : lancer `python tools/manual.py affected --base dev`, relire les pages listées, les corriger dans la branche.
- `docs/later.md` : `{@snippet}` depuis `manual/examples` ; descriptions des commandes traduisibles avec « Thème, tailles automatiques et langues » ; `translations` (aucune page en retard ni manquante) dans la liste de « distribution et versions » avant une version publiée.
- `docs/current.md` : supprimer la ligne « Contre la péremption » et ses sous-points ; la décision « emplacement du jeu d'exemple » du démarrage rapide peut citer `manual/examples`.
- Supprimer ce plan (discussion B).

## Hors périmètre
- `{@snippet}` dans la Javadoc depuis les fichiers de `manual/examples` (`--snippet-path`) : `later.md`.
- Pages des systèmes existants : après « État par moteur » (`later.md`).
- Démarrage rapide : objectif suivant de `current.md`.

## Questions restantes
- Aucune à ce jour.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.5, effort `high` (nouveau module en module Java avec le kit, règles de résolution des liens, appel de Maven qui lance des tests choisis).
- Étapes 5 à 8 : Opus 5.5, effort `medium` (logique suivant le modèle des étapes précédentes).
- Étape 9 : Sonnet 5.5, effort `medium` (documents).
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (gros diff Python et Java relu au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/manuel-contre-peremption.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/manual-staleness`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (site local par `python tools/manual.py serve` : accueil anglais et français avec l'exemple et le lien vers `Scene`, bandeau d'une page française en retard après une modification d'essai de la page anglaise, pages Commands et Demo scenes ; job `manual` de la CI vert sur la branche). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

## Bilan
### Fait
- Étapes 1 à 9, un commit chacune (`git log dev..feature/manual-staleness`) : module `manual/examples` (`HelloScene2D` et son test), inclusion `[[example:…]]` et collecteur des problèmes de toutes les pages (`BuildError`, code 1), liens `[[api:…]]` sur les index de la Javadoc, pages générées Commands (`ManualCommandsTest`) et Demo scenes (`ManualDemoScenesTest`) dans le même appel de Maven que la Javadoc, empreinte `translation_of` avec `translations` et `stamp` (les 7 pages françaises relues, à jour, tamponnées), `affected`, accueil avec la première scène dans les deux langues, documents de la liste.

### Écarts au plan, et pourquoi
- Texte par défaut d'un lien vers un constructeur : `` `Camera2D()` `` (et non `` `Camera2D.Camera2D()` ``).
- Inclusion : un fichier d'une autre extension s'inclut par son nom complet (`[[example:config.json]]`, langage du bloc par l'extension) ; un marqueur après du code est accepté (la ligne garde son code, comme dans la JEP) ; un `[[example:…]]` au milieu d'une ligne est un problème (sinon il resterait tel quel en silence).
- Liens : un `[[api:…]]` dans du code en ligne n'est pas traité non plus (pour pouvoir montrer la syntaxe).
- Empreinte : les lignes vides au début et à la fin du texte anglais sont aussi ignorées (ajouter un en-tête YAML à une page anglaise ne la rend pas « en retard »). Le lien du bandeau vers la page anglaise est un `<a>` HTML relatif : un lien Markdown vers un autre site de langue serait refusé par la validation stricte de MkDocs.
- `affected` : un type changé nommé dans un bloc de code délimité compte aussi (pas seulement le code en ligne).
- `Section.pages` ajouté à `NAV` (pages générées de la section Reference, titrées par leur page) ; `maven.javadoc.skip` dans les poms de la démo et des exemples (le `javadoc:javadoc` de l'appel unique les traverse) ; `assembly.skipAssembly` dans celui des exemples (pas de jar complet) ; `serve` ne scrute plus les `target/` de `manual/` (Maven y écrit pendant la construction).
- L'appel de Maven passe en phase `test` sur tout le réacteur (filtré par `-Dtest`) : il compile aussi les tests des modules, quelques secondes de plus que `compile`.

### Vérifié, et comment
- `mvn -o -q package` (étape 1 : exemples compilés et testés contre les jars) ; `mvn -o -q test` complet à la fin : vert ; `HelloScene2DTest` (fenêtre cachée) vert.
- `python -m unittest discover -s tools/tests` : 98 tests verts.
- `python tools/manual.py build` (Javadoc et données) : vert ; 32 commandes et 45 scènes rendues ; `|` du code gardé dans sa cellule.
- Bandeau d'une page française en retard : construction avec une ligne d'essai ajoutée à `manual/en/concepts/index.md` (annulée) : admonition et lien vers `dev/en/concepts/` corrects.
- Site servi localement (navigateur intégré) : accueil français avec l'exemple inclus, lien `Scene` (200), lien `EngineConfig.setStartScene()` dont l'ancre encodée cible bien le membre (`:target`).
- `python tools/manual.py affected` : liste l'accueil (« includes HelloScene2D.java, changed ») ; `translations` : 7 pages à jour.
- `python tools/analyse.py` : `manual/examples` couvert, 0 remarque (les 2 de `mightylib` sont antérieures à la branche).

### Remarques
- `-pl manual/examples` sans `-am` prend la bibliothèque du dépôt local Maven, périmée ici (5 commandes manquaient) : `tools/manual.py` passe `-am`, `debug-tools.md` le rappelle.
- Un `serve` lancé à côté d'un `build` reconstruit en même temps et verrouille des fichiers sous Windows (un `serve` ouvert hors de la session a été arrêté avec l'accord de l'utilisateur) : noté dans `debug-tools.md`.

### À vérifier à la main par l'utilisateur
- `python tools/manual.py serve`, puis `http://localhost:8000/dev/en/` et `dev/fr/` : section « A first scene » / « Une première scène » avec le code de `HelloScene2D`, liens vers `Scene` et `EngineConfig.setStartScene()` qui ouvrent la Javadoc au bon endroit.
- Ajouter une phrase d'essai à `manual/en/concepts/index.md` pendant le `serve` : la page française Concepts montre le bandeau avec le lien vers l'anglais ; annuler la phrase.
- Reference : pages Commands et Demo scenes (dans les deux langues, en anglais), liens des sources vers GitHub.
- Job `manual` de la CI vert sur la branche (premier passage de l'appel de Maven étendu en ligne).

### Discussion B — relecture, PR, fusion (`/pr-ml feature/manual-staleness`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».
