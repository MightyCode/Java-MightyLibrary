# Plan — Démarrage rapide du manuel (« Getting started »)

**Statut** : validé.

Décisions prises :
- Le jeu de la leçon est un **projet Maven autonome**, `manual/getting-started/`, hors du réacteur : son `pom.xml` est celui que la page montre (parent `mightylib-game-parent` pris dans le dépôt local), la CI le construit comme le lecteur (`mvn install` du moteur, puis le jeu).
- Le jeu : **ramasser des pièces avec des formes seules** (carré déplacé aux flèches, cercles à ramasser, score avec la police du moteur), aucun fichier de ressource.
- La leçon couvre : projet, scène, **clavier et score**, **test avec le kit**, **console de debug**, **jar complet**.
- Le lecteur obtient le moteur en **clonant le dépôt et `mvn install -DskipTests`**, avec un encadré qui annonce le remplacement à la publication.
- `mightylib` passe à **`requires transitive org.lwjgl.glfw`** : les codes `GLFW_KEY_*` sont le vocabulaire des touches de son API.
- **Plusieurs pages** : `getting-started/index.md` puis une page par étape, chacune liée à la suivante.
- Chaque étape montre **les régions du code final** (seul code compilé et testé), et dit où les placer.

## Pour démarrer
- Lire : `docs/current.md` ; `docs/manuel.md` (tout) ; `docs/architecture.md`, « Structure » (poms, `manual/examples/`) et « Manuel » ; `docs/debug-tools.md`, « Manuel (`tools/manual.py`) » ; `docs/decisions.md`, lignes « Chaîne de poms parents » et « Modules Java (JPMS) » ; `docs/later.md`, « Distribution et versions » et « Poms des jeux : suites ».
- Branche de sujet depuis `dev` : `feature/getting-started`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; pages : `python tools/manual.py build` et `python -m unittest discover -s tools/tests`. Le jeu de la leçon se lance par Maven (fenêtre chez l'utilisateur : le prévenir) ; `tools/scenario.py` ne pilote que la démo.

## Contexte : ce qui existe
- **Manuel** : `manual/en/getting-started/index.md` et `manual/fr/getting-started/index.md` ne contiennent qu'un encadré « Coming soon ». L'accueil (`manual/en/index.md`) montre `HelloScene2D` (`manual/examples`) et renvoie vers Getting started.
- **Exemples** : `manual/examples/` (module du réacteur, parent `mightylib-game-parent` par `relativePath`, `module-info` qui ne lit que la bibliothèque, tests avec le kit : `HelloScene2DTest`, `ManualTestConfig`). Aucun ne vérifie un pom tel qu'un jeu l'écrit.
- **`tools/manual.py`** : `EXAMPLES_DIR = manual/examples/src` ; `example_files(examples_dir)` indexe les fichiers par nom (nom ambigu = problème) ; `include_examples(EXAMPLES_DIR)` dans `page_transforms` ; `NAV` contient `"getting-started/index.md"` en page simple ; `Section(page, links, pages)` regroupe des pages ; `affected` regarde `manual/examples/src/`. Tests : `tools/tests/`.
- **Poms** : `game-parent/pom.xml` (`mightylib-game-parent`, version `1.1-SNAPSHOT`) donne les natives de la machine, `exec:java` et le jar complet (profil `game-jar`, `jar-with-dependencies`) à partir de `mightylib.mainClass`, le profil `all-natives`, et le kit `mightylib-test` en portée `test`. Le jeu déclare `mightylib` (version du BOM).
- **API utile au jeu** : `MainLoop.run(EngineConfig)` (rend le code de sortie), `EngineConfig` (`setStartScene`, `setProjectName`, `setDisplay(DisplaySettings)`, `setMode(EEngineMode)` : `RELEASE` par défaut, donc sans console), `Scene` (`launch`/`update`/`display`, `addDisplayable`, `setVirtualScene`/`clear`/`setAndDisplayRealScene`), `RectangleRenderer` et les formes de `graphics/renderer/_2D/shape` avec `EngineResources.COLOR_SHAPE_2D`, `Text` avec `EngineResources.DEFAULT_FONT`, `context().getKeyboardManager().getKeyState(GLFW_KEY_…)`, `GameTime.DeltaTime()`. Un dossier de ressources absent (`resources/` par défaut) est une source vide : aucun message.
- **Console** : action `EngineActions.TOGGLE_CONSOLE`, liée à `GLFW_KEY_GRAVE_ACCENT` (touche sous Échap : `` ` `` en QWERTY, `²` en AZERTY), en mode `DEBUG` seulement.
- **Kit** : `@MightySceneTest(config = <Supplier<EngineConfig>>)`, `SceneRunner` (`start`, `untilLoaded`, `frames`, `key(key, ticks)`, `keyHold`, `keyRelease`, `scene()`) ; l'extension échoue sur une ERROR ou une fuite.
- **Module** : `mightylib/src/main/java/module-info.java` fait `requires org.lwjgl.glfw` (non transitif) ; `ModuleDescriptorTest.exposedModulesAreTransitive` fixe la liste des modules transitifs (`java.desktop`, `jbox2d.library`, `org.apiguardian.api`, `org.joml`, `org.json`).
- **CI** (`.github/workflows/ci.yml`) : job principal `xvfb-run -a mvn -B -P coverage verify …` ; job `manual` (`python tools/manual.py --no-venv build`).
- **Ailleurs** : libGDX (générateur gdx-liftoff, puis « A Simple Game », un jeu complet), jMonkeyEngine (Initializer, puis « Hello SimpleApplication »), Bevy (Quick Start à part du Book, code du Book compilé et testé). Notre écart : ni générateur ni dépôt public, donc le pom fait partie de la leçon et doit être vérifié.

## Décisions
1. **Projet** `manual/getting-started/` : `pom.xml` (groupId `com.example`, artifactId `coin-collector`, parent `mightylib-game-parent` à la version du moteur avec `<relativePath/>` vide : pris dans le dépôt local, comme chez le lecteur), dépendance `mightylib`, `mightylib.mainClass`. Hors des `<modules>` du pom racine : `mvn` à la racine ne le construit pas. Jamais publié.
2. **Code** : package et module `com.example.coins` ; `module-info.java` qui ne fait que `requires io.github.mightycode.mightylib;` ; `Main` (configuration dans une méthode `createConfig()` réutilisée par le test, `setMode(EEngineMode.DEBUG)` pour la console, commentaire « RELEASE before you ship ») ; `CoinScene` (régions par étape de la leçon) ; test `CoinSceneTest` avec le kit.
3. **Le jeu** : carré du joueur déplacé aux flèches (vitesse en pixels par seconde, `GameTime.DeltaTime()`, gardé dans la fenêtre), une pièce (cercle) à la fois à une position au hasard, touchée = un point et une nouvelle position, score en haut à gauche avec `EngineResources.DEFAULT_FONT`. Collision : un outil public du moteur s'il convient (`physics/collision`), sinon un test de distance en une ligne. Pas de fin de partie. Flèches plutôt que ZQSD/WASD : mêmes touches quelle que soit la disposition.
4. **Test de la leçon** : la scène se lance sans ERROR ni fuite ; maintenir la flèche droite déplace le joueur vers la droite (accesseur package-private de la position, ou ce que le kit permet de lire sans en ajouter).
5. **Inclusion** : `tools/manual.py` indexe deux racines, `manual/examples/src/` et `manual/getting-started/` (sans `target/`), chemins relatifs à `manual/`. Un nom peut être suivi d'une fin de chemin pour lever une ambiguïté : `[[example:getting-started/src/main/java/module-info.java]]` (correspondance par fin de chemin, au `/` près) ; nom ambigu sans chemin = problème qui liste les chemins possibles, comme aujourd'hui.
6. **Version** : la construction du manuel signale un problème si la version du parent du pom de la leçon diffère de celle du pom racine (fonction pure, testée) : une montée de version ne laisse pas une leçon périmée.
7. **Vérification du jeu** : nouvelle commande `python tools/manual.py getting-started` : `mvn install -DskipTests` du moteur (`-o` sauf si `CI`), puis `mvn -f manual/getting-started/pom.xml verify` (sans venv Python). La CI la lance dans le job principal (xvfb, test GL du jeu exigé : `-Dmightylib.test.requireGL=true`).
8. **Pages** (anglais, puis français) : `getting-started/index.md` (ce qu'on construit, prérequis : JDK et Maven, cloner et `mvn install -DskipTests`, encadré « until the engine is published »), `create-a-game.md` (pom, `module-info`, `Main`, scène, lancement par `mvn exec:java`, clavier, score), `test-your-game.md` (test avec le kit, `mvn test`), `debug-console.md` (ouvrir la console, `help`, deux ou trois commandes du moteur), `share-your-game.md` (`mvn package`, `java -jar`, profil `all-natives`, passage en `RELEASE`, `-XstartOnFirstThread` sur macOS). `NAV` : `Section("getting-started/index.md", pages=(…))`. Chaque page suit le gabarit de `manuel.md` adapté à une leçon et finit par un lien vers la suivante.
9. **`requires transitive org.lwjgl.glfw`** dans `mightylib` (sa ligne dans `decisions.md`) : un jeu lit `GLFW_KEY_*` sans requérir GLFW lui-même. `-Xlint:exports` reste sans avertissement.

## Étapes
1. **Plan** : commit de ce fichier tel quel.
2. **GLFW transitif** : `mightylib/src/main/java/module-info.java` (`requires transitive org.lwjgl.glfw`, commentaire), `ModuleDescriptorTest` (liste), commentaire du `module-info` de `manual/examples` (modules qui viennent avec le moteur), ligne de `decisions.md` (« Modules Java » : les codes de touches GLFW font partie du vocabulaire de l'API). `mvn -o -q test -pl mightylib -am`, puis `package` (frontière de la bibliothèque). Fusionnable seule.
3. **Projet du jeu** `manual/getting-started/` : pom, `module-info`, `Main`, `CoinScene`, `CoinSceneTest` (décisions 1 à 4), régions nommées par étape (`project`, `scene`, `keyboard`, `score`, `console`…). Vérifier : `mvn -o -q install -DskipTests` à la racine, `mvn -o -f manual/getting-started/pom.xml verify`, `mvn -o -f manual/getting-started/pom.xml exec:java` (fenêtre : prévenir l'utilisateur ; flèches, pièce ramassée, score, console avec `²`), `java -jar manual/getting-started/target/coin-collector-…-jar-with-dependencies.jar` lancé depuis un autre dossier.
4. **Outil** : `tools/manual.py` (deux racines d'exemples, fin de chemin, `affected` qui couvre `manual/getting-started/` sauf `target/`, contrôle de version, commande `getting-started`), tests dans `tools/tests/` (inclusion depuis la seconde racine, ambiguïté levée par le chemin et signalée sans lui, `target/` ignoré, `affected`, versions égales et différentes). `python -m unittest discover -s tools/tests`, `python tools/manual.py getting-started`.
5. **CI** : étape du job principal après `verify` : `python3 tools/manual.py getting-started` sous `xvfb-run -a`, test GL exigé. Vérifier sur la branche poussée.
6. **Pages anglaises** (décision 8) et `NAV` ; l'encadré « Coming soon » disparaît. `python tools/manual.py build`, relecture avec `serve` (prévenir l'utilisateur).
7. **Traduction française** des cinq pages, `python tools/manual.py stamp manual/fr/getting-started/*.md` après relecture ; `python tools/manual.py translations` : aucune page de la leçon en retard.
8. **Docs** (liste ci-dessous) et section « Bilan » de ce plan.

## Démo
Aucune scène de démo : le jeu de la leçon est son propre exemple, testé par la CI. Rien ne change dans `DemoScenes`.

## Documents à mettre à jour à la fin
- `architecture.md` : « Structure » (`manual/getting-started/`, hors réacteur, construit par `tools/manual.py getting-started`), « Manuel » (deux racines d'exemples, fin de chemin, contrôle de version, navigation de la leçon, étape de la CI).
- `debug-tools.md`, « Manuel » : commande `getting-started`.
- `manuel.md` : inclusion depuis le jeu de la leçon (`[[example:…/chemin]]`), règle « le jeu de la leçon est le code final, chaque page en montre les régions ».
- `decisions.md` : GLFW transitif (étape 2).
- `later.md` : « Distribution et versions » (remplacer l'installation par clonage de `getting-started/index.md` à la publication) ; « Poms des jeux : suites » (le générateur de projet part de `manual/getting-started/`).
- `CLAUDE.md` : description des modules (projet de la leçon hors du réacteur), tests couverts (`CoinSceneTest`, contrôle de version et inclusion de `tools/tests`), commande de vérification du manuel.
- `current.md` : ce point atteint, vider le fichier selon sa règle (« Fichier vide → discuter du point en tête de `later.md` »).
- Supprimer ce plan (par `/pr-ml`).

## Hors périmètre
- Publication du moteur (JitPack, GitHub Packages, Maven Central) : `later.md`, « Distribution et versions ».
- Générateur de projet (archetype) : `later.md`, « Poms des jeux : suites ».
- Ressources du jeu dans son jar (plugin, `resources().classpath()`) : page du système de ressources, après « État par moteur » (`later.md`).
- Actions et liaisons des entrées dans la leçon : page du système d'entrées (`later.md`, Entrées).
- Pages des autres systèmes : après « État par moteur » (`later.md`).

## Questions restantes
- JDK minimal pour `mvn install` du moteur (la CI utilise le 21) : l'essayer avec un JDK 11 ou 17 s'il est installé, sinon la page demande le JDK 21 pour construire, et le jeu reste en Java 11.

## Modèles recommandés
- Discussion A, étapes 1 à 5 (module, projet du jeu, outil Python, CI) : **Claude Opus 5.5, effort `high`** — logique de l'outil et de ses tests, pom tel qu'un tiers l'écrit, CI.
- Discussion A, étapes 6 et 7 (pages de la leçon, traduction) : **Claude Opus 5.5, effort `medium`** — écriture pédagogique soignée, sans conception.
- Discussion A, étape 8 (docs) : **Claude Sonnet 5.5, effort `medium`**.
- Discussion B (`/pr-ml`) : **Claude Opus 5.5, effort `high`** — diff varié (Java, Python, CI, Markdown en deux langues) à relire au regard du plan.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demarrage-rapide.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/getting-started`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (le jeu de la leçon par Maven, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (jeu de la leçon : `mvn -f manual/getting-started/pom.xml exec:java`, flèches, pièce ramassée, score, console avec `²` puis `help` ; jar complet lancé depuis un autre dossier ; pages de la leçon dans `python tools/manual.py serve`, anglais et français). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/getting-started`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan » (jeu de la leçon, jar complet, pages dans les deux langues).

## Bilan
### Fait
- Étapes 1 à 8, un commit chacune : plan ; GLFW `requires transitive` (`module-info`, `ModuleDescriptorTest`, `decisions.md`) ; jeu de la leçon `manual/getting-started/` (pom, `module-info`, `Main`, `CoinScene`, `CoinSceneTest`) ; `tools/manual.py` (deux racines, fin de chemin, `affected`, contrôle de version, commande `getting-started [--require-gl]`) et ses tests ; étape de la CI ; cinq pages anglaises et `NAV` ; leur traduction française, `stamp` après relecture ; docs.
- Question restante (JDK minimal) : seuls des JDK 21 et 23 sont installés ici, la page demande donc le JDK 21 pour construire le moteur (le jeu reste en Java 11).

### Écarts au plan
- Régions : nommées par étape avec un suffixe (`scene-fields`, `scene-launch`, `scene-display`, `keyboard-fields`, `keyboard`, `keyboard-size`, `score-fields`, `score-launch`, `score-update`, `score-coin`, `console`), une région ne pouvant pas apparaître deux fois dans un fichier ; `Main` et `CoinSceneTest` sont inclus entiers (imports compris, plutôt que recopiés dans la page), et `CoinScene` entier en fin de page.
- Collision : aucun outil public de `physics/collision` pour un cercle, donc le test de distance en une ligne.
- `.gitignore` : `/manual/getting-started/data/` (dossier du joueur écrit par `exec:java` lancé depuis le projet).
- `getting-started` : option `--require-gl` plutôt que des arguments Maven libres ; le contrôle de version arrête aussi la commande avant Maven.
- `NAV` : le test des pages générées cherche la section Reference par sa page (elle n'est plus la seule `Section`) ; le test des pages de la navigation vérifie aussi les pages des sections.
- `mvn install` sans `-o` une fois sur cette machine : le plugin d'installation n'était pas encore dans le dépôt local.

### Vérifié
- `mvn -o -q test -pl mightylib -am`, `mvn -o -q package` (après GLFW transitif).
- `python tools/manual.py getting-started` : moteur installé, `CoinSceneTest` passe (1 test, 0 ignoré).
- Jar complet lancé 8 s depuis un dossier du scratchpad, puis `mvn exec:java` 25 s : démarrage sans WARNING ni ERROR jusqu'à `Init scene com.example.coins.CoinScene` (fenêtre ouverte, rendu non regardé).
- `python -m unittest discover -s tools/tests` (120 tests), `python tools/manual.py build` (Javadoc comprise, strict, deux langues), `python tools/manual.py translations` (fr : 11 à jour).
- CI de la branche verte, étape « Game of the getting started lesson » comprise (test GL exécuté sous xvfb).

### À vérifier à la main
- Jeu : `mvn -o -f manual/getting-started/pom.xml exec:java` (après `mvn -o -q install -DskipTests` à la racine) : carré orange déplacé aux flèches, arrêté aux bords ; pièce jaune ramassée, nouvelle position, score en haut à gauche ; `²` ouvre la console, `help`, `stats`, `problems`, flèches sans effet console ouverte.
- Jar complet : `java -jar manual/getting-started/target/coin-collector-1.0-SNAPSHOT-jar-with-dependencies.jar` lancé depuis un autre dossier (y écrit `data/`).
- Pages : `python tools/manual.py serve`, section Getting started en anglais et en français (ordre des pages, liens « Next », blocs de code, ancre `#lactiver` de la page française « Partager votre jeu »).
