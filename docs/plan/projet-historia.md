# Plan — Projet d'Historia sur le jar du moteur

**Statut : validé.**

Objectif de `docs/current.md` : « Projet du jeu sur le jar du moteur ». Le travail touche **deux dépôts** : le moteur (`C:\Autres\Projet\Moteur de jeu\Java-MightyLibrary`) et le jeu (`C:\Autres\Projet\historia-vision-stone`).

Décisions prises :
- Identité : groupId `io.github.mightycode`, artifactId `historia-vision-stone`, package et module Java `io.github.mightycode.historia`.
- Le jeu est un **module Java** (`module-info.java`), comme la leçon `manual/getting-started`.
- Ressources lues par le moteur : dossier `resources/` à la racine du jeu ; la source classpath du jeu (jar complet autonome) va dans `later.md`, avant la distribution.
- Installation du moteur : script générique du moteur `tools/install.py`, aussi utilisé par `tools/manual.py getting-started`.
- Scène minimale sur une carte au format du moteur (`.tileset`/`.tilemap`) sur le tileset du jeu, lue par `TileMapArcadeGrid`.
- Vérification en jeu par une option générique `scenario.py --project <dossier>`.
- Git du jeu comme le moteur : `dev` de travail créée depuis `main`, branches de sujet, PR ; `main` pour les versions jouables.
- IntelliJ : le jeu ouvert seul, moteur pris dans le dépôt Maven local ; `.idea/` commité avec la règle du moteur.
- Le jeu reçoit son `CLAUDE.md` (copie courte des règles communes + renvois au moteur par chemin absolu), un dossier technique `docs/` à côté du GDD `documents/`, et trois skills adaptés au développement d'un jeu : `/planification-jeu`, `/pr-jeu`, `/revue-pratiques`.
- Manques du moteur trouvés par le jeu : `documents/manques-moteur.md` du jeu (boîte d'arrivée, symétrique de `todo-jeu.md`), lu et vidé par le moteur.
- Tests de la scène minimale : lancement sans ERROR ni fuite, joueur à 4 px par tick, caisse collée et plateforme qui emporte, caméra au pixel.

## Pour démarrer
- Lire : `docs/current.md` (premier objectif), `docs/later.md` (« Historia sur un jar temporaire », « Physique arcade : suites »), `docs/architecture.md` (« Ressources CPU », Sources ; « Physique arcade » ; « Kit de test »), `docs/debug-tools.md` (`scenario.py`, « Manuel »), `docs/bonnes-pratiques.md` (pour en tirer celles du jeu), les skills `.claude/skills/planification-ml`, `pr-ml`, `revue-pratiques` (à adapter), la leçon `manual/getting-started/` (pom, `Main`, `module-info.java`, `CoinSceneTest`) et `manual/en/getting-started/create-a-game.md`, la scène `ArcadePhysics2D` de la démo (modèle de la scène minimale).
- Côté jeu : `documents/README.md`, `documents/05-outils-et-pipeline.md` (« Organisation du projet du jeu »), `documents/06-besoins-moteur.md` (étape 1, partie 2), `documents/todo-jeu.md`.
- La discussion doit avoir accès au dossier du jeu (l'ajouter à la session s'il ne l'est pas).
- Branche de sujet du moteur depuis `dev` : `feature/projet-historia`. Dans le jeu : créer `dev` depuis `main`, puis `feature/projet-maven` depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` (et `--project` pour le jeu) en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Projet du jeu** : dépôt git **privé** sur `main`, remote `git@github.com:MightyCode/historia-vision-stone.git`, 3 commits ; `README.md`, `documents/` (GDD), `assets/` (`Dungeon Tile Set.png` 240 × 288, 15 × 18 tuiles de 16 px ; `Effect and Bullet 16x16/`), `tiled/` (`sanctuary.tmj`, `tileset.tsj` qui pointe vers `../assets/Dungeon Tile Set.png`, propriété entière `solid` sur des tuiles), fichiers du projet Tiled. **Aucun pom, aucun code.** `.gitignore` = gabarit Java générique : n'ignore ni `target/`, ni `.idea/workspace.xml`, ni `data/`, ni `.lwjgl/`, ni `screenshots/`, ni `*.jfr`.
- **Licences des images** (pages itch.io lues le 2026-12-09) :
  - tileset, David G, https://incolgames.itch.io/dungeon-platformer-tile-set-pixel-art : usage (commercial compris, confirmé par l'auteur dans les commentaires) et modification permis, crédit apprécié, **revente et redistribution des fichiers interdites** ;
  - effets, BDragon1727, https://bdragon1727.itch.io/free-effect-and-bullet-16x16 : gratuit pour un jeu non commercial, **don (montant libre) demandé pour un jeu commercial**, modification permise, **revente et redistribution interdites**.
  Conséquence : les images restent dans git tant que le dépôt est privé ; un passage en public les sort de git (paquet hors git, sur le modèle de `tools/demo_assets.py`).
- **Modèle** : `manual/getting-started/` (`com.example:coin-collector`) : parent `io.github.mightycode:mightylib-game-parent:1.1-SNAPSHOT` (`relativePath` vide : dépôt Maven local), propriété `mightylib.mainClass`, dépendance `mightylib` (version du bom), JUnit en `test` (kit de test apporté par le parent), `module-info.java` (`requires io.github.mightycode.mightylib`), `Main.createConfig()` réutilisée par les tests. La leçon n'utilise **aucune ressource** : la lecture des ressources d'un projet externe n'a jamais été éprouvée.
- **`game-parent/pom.xml`** : natives LWJGL de la machine (profil `all-natives`), `mvn exec:java`, jar complet (`jar-with-dependencies`) au `package`, kit `mightylib-test` en portée `test`.
- **Ressources** : pile des sources (`resources/source`) = classpath du moteur (`assets/mightylib/`) < dossier du jeu (`EngineConfig.setResourcesFolder`, `"resources/"` par défaut, relatif au dossier de lancement) < sources des plugins (`ResourcesSection`, `ClasspathSource` `assets/<plugin>/`). Le jeu n'a pas de source classpath : son jar complet lancé hors du dossier du projet ne trouve pas `resources/`.
- **Installation du moteur** : `tools/manual.py` (`lesson_maven_commands`) lance `mvn -B -q [-o] install -DskipTests` puis `mvn -f manual/getting-started/pom.xml verify` ; chemins de Maven et du JDK dans `tools/scenario.py` (`MVN`, `MAVEN_JDK`, surchargeables par `MIGHTY_MVN`, `MIGHTY_MAVEN_JDK`). Tests Python : `tools/tests/` (`python -m unittest discover -s tools/tests`).
- **`tools/scenario.py`** : ne lance que la démo (`MAIN_CLASS`, `MAIN_MODULE` en dur ; `prepare` : `mvn -o test-compile dependency:build-classpath -pl demo -am` dans `target/classpath.txt` ; `launch` : `cwd=ROOT`, classpath ou `--modulepath`) ; `--attach` utilise un jeu déjà lancé ; `tools/mighty.py` parle à tout programme dont le serveur de debug tourne.
- **Physique, affichage, caméra** : `physics/arcade` (`ArcadeWorld2D`, `ArcadeBody`, `TileMapArcadeGrid`), `EngineConfig.setVirtualSize`/`setScaleMode(EScaleMode.INTEGER)`/`setPixelsPerUnit`, `FollowCamera2DComponent`, réglables `tweaks` ; scène de référence `ArcadePhysics2D` ; mode d'emploi côté jeu : `historia-vision-stone/documents/todo-jeu.md`.
- **Skills du moteur** (`.claude/skills/`) : `planification-ml`, `pr-ml`, `revue-pratiques` (avec `collect.py`), écrits pour le moteur (`dev`/`master`, `current.md`, `later.md`, `bonnes-pratiques.md`, Maven multi-module, manuel).

## Décisions
- Identité Maven et Java : `io.github.mightycode:historia-vision-stone`, module et package `io.github.mightycode.historia` (même propriétaire que le moteur ; espace de noms des réglables `historia:`).
- Module Java : le cas le plus strict d'un projet tiers ; un type non exporté par le moteur se voit tout de suite.
- `resources/` à la racine du jeu, lu comme dossier. `Dungeon Tile Set.png` est **déplacée** (pas copiée) dans `resources/textures/` (sous-dossier au choix de l'implémentation) et le chemin `image` de `tiled/tileset.tsj` mis à jour (Tiled l'ouvre toujours) ; les effets restent dans `assets/` tant qu'aucun code ne les lit ; `tiled/` inchangé.
- `tools/install.py` (moteur) : installe le moteur dans le dépôt Maven local (`install -DskipTests`, `-o` sauf `--online` ou CI), chemins de `scenario.py` ; `manual.py getting-started` l'appelle ; cité par le README et le `CLAUDE.md` du jeu.
- `scenario.py --project <dossier>` : construit le projet Maven donné (`compile` + `dependency:build-classpath` dans ce dossier), classe de lancement lue dans la propriété `mightylib.mainClass` de son pom, module lu dans son `module-info.java` (pour `--modulepath`), dossier de travail = celui du projet ; tout le reste (étapes, résumé, problèmes, `leakcheck`) inchangé. Générique : sert à tout jeu tiers.
- Fenêtre du jeu : 480 × 270 virtuels, `INTEGER`, PPU 16, fenêtre × 3 (1440 × 810), mode `DEBUG`, nom de projet « Historia ».
- Scène minimale = prototype jetable (remplacée par les salles Tiled) : monde arcade nommé (`new ArcadeWorld2D("level")`, `unregister()` dans l'`unload`), grille `TileMapArcadeGrid` d'une petite carte au format du moteur, joueur acteur à 15 tuiles/s (flèches, saut), plateforme cinématique qui va et vient, caisse `pushable`, `FollowCamera2DComponent` sur le joueur (bornes de la carte, `snapToTarget`), vitesse et saut du joueur en réglables `historia:` (`todo-jeu.md`). Elle n'utilise que l'API publique exportée.
- Git du jeu : `dev` créée depuis `main` et poussée ; travail sur `feature/projet-maven` ; PR vers `dev` fusionnée par la discussion B (avec celle du moteur).
- IntelliJ : projet du jeu ouvert seul (pom du jeu), moteur depuis `~/.m2` ; `.idea/` commité sauf `workspace.xml`, `tasks.xml`, `usage.statistics.xml`, dictionnaires personnels (règle du `.gitignore` du moteur). Un changement du moteur demande `python tools/install.py` puis un rechargement Maven dans IntelliJ.
- Documents du jeu : `docs/` technique (`current.md`, `later.md`, `plan/`, `architecture.md`, `decisions.md`, `bonnes-pratiques.md`) ; `documents/` = GDD (le jeu voulu) ; `documents/todo-jeu.md` = boîte d'arrivée moteur → jeu (vidée vers `docs/` ou faite) ; `documents/manques-moteur.md` = boîte d'arrivée jeu → moteur (une discussion du jeu n'écrit jamais dans le dépôt du moteur).
- `CLAUDE.md` du jeu : copie **courte** des règles qu'un jeu applique (français ; git `dev`/sujets/PR, `main` aux versions jouables sur demande explicite ; conventions Java 11 ; `Logger`, jamais `System.out`/`err` ; code GL sur le thread principal, workers pour l'I/O ; ressources GL libérées dans `unload`/`release` ; tests avec le kit ; code propre pour IntelliJ ; `.idea/` ; économie de tokens ; docs nettoyées en fin d'objectif ; générique → moteur, propre au jeu → jeu) et **renvois par chemin absolu** vers le moteur (`CLAUDE.md`, `docs/debug-tools.md`, `docs/architecture.md`, manuel `manual/en/`) pour le reste ; commandes de build, test, installation du moteur et `scenario.py --project`.
- Skills du jeu, adaptés de ceux du moteur : `/planification-jeu` (part de `docs/current.md` du jeu et du GDD ; renvoie vers `manques-moteur.md` ce qui relève du moteur), `/pr-jeu` (relecture du diff par rapport à `dev` du jeu, docs, PR, fusion), `/revue-pratiques` (bonnes pratiques du jeu, dont : règles communes de son `CLAUDE.md` toujours alignées sur celles du moteur). Le `/revue-pratiques` du moteur vérifie aussi cet alignement.

## Étapes
Ordre : moteur (outils) → jeu → corrections du moteur au fil de l'eau → docs. Chaque étape = un commit dans le dépôt indiqué.

1. **Moteur — plan** : ce fichier tel quel, premier commit de `feature/projet-historia`.
2. **Moteur — `tools/install.py`** : installe le moteur (`mvn -B -q [-o] install -DskipTests` depuis la racine, chemins et JDK de `scenario.py`) ; `manual.py getting-started` l'appelle au lieu de sa commande. Tests dans `tools/tests/` (commande construite, `-o` hors CI, JDK passé) ; `python tools/manual.py getting-started` toujours vert.
3. **Moteur — `scenario.py --project <dossier>`** : voir Décisions. Fonctions pures testées dans `tools/tests/` (lecture de `mightylib.mainClass` d'un pom, du nom de module d'un `module-info.java` avec commentaires, commande de lancement classpath et module, dossier de travail) ; vérifié sur la leçon : `python tools/scenario.py --project manual/getting-started wait-loaded "?gl summary"` (prévenir l'utilisateur), puis `--modulepath`.
4. **Jeu — `dev` et licences** : créer `dev` depuis `main`, la pousser ; branche `feature/projet-maven`. `.gitignore` (gabarit Java gardé + `target/`, `.idea` comme le moteur, `data/`, `.lwjgl/`, `screenshots/`, `*.jfr`) ; `licence.md` du jeu (deux packs : auteur, page, termes, crédit prévu, don à faire avant une sortie commerciale, règle du dépôt privé et de la sortie de git avant un passage en public).
5. **Jeu — projet Maven et IntelliJ** : `python tools/install.py` dans le moteur ; `pom.xml` (sur le modèle de la leçon), `module-info.java`, `Main` (`createConfig()` réutilisée par les tests, réglages des Décisions) et une scène vide ; `mvn verify` dans le jeu ; `.idea/` partagé commité ; README (construire, lancer, tester, installer le moteur). Vérifier : `mvn exec:java` dans le jeu, et `scenario.py --project` depuis le moteur (`wait-loaded`, `?gl summary`, aucune ERROR).
6. **Jeu — scène minimale** : `resources/` (tileset déplacé, `.tileset`, `.tilemap`, batch, textures), scène des Décisions. Vérifier par `scenario.py --project` : `input key hold RIGHT`, `?physics`, `?camera`, `leakcheck <Scène>`, une capture de zone seulement si le rendu au pixel ne se vérifie pas autrement. Chaque manque du moteur (type non exporté, ressource introuvable, pom, outil) → étape 8.
7. **Jeu — tests** (kit, `SceneRunner`, modèle `CoinSceneTest`) : (a) la scène se lance, ses ressources trouvées dans `resources/` du jeu, aucune ERROR, aucune fuite ; (b) flèche droite maintenue : le joueur avance de 4 px par tick, s'arrête contre le mur sans le dépasser ; (c) caisse poussée collée au joueur à chaque tick (aucun écart) ; joueur posé sur la plateforme emporté sans écart ; (d) vue de la caméra sur un pixel entier, cible immobile à l'arrêt (aucun tremblement). `mvn verify` du jeu vert.
8. **Moteur — corrections révélées par le jeu** (zéro ou plusieurs commits, au fil des étapes 5 à 7) : chacune avec son test, compilée et testée dans le moteur, puis `tools/install.py` et le jeu reconstruit. Un manque qui n'est pas petit (nouvelle API, conception) : s'arrêter et demander ; s'il est remis à plus tard, le noter dans `documents/manques-moteur.md` du jeu et dans `later.md`.
9. **Jeu — documents, `CLAUDE.md` et skills** : `docs/` (`current.md` : le prochain point du jeu, ou vide avec la règle ; `later.md` : la suite tirée de `06-besoins-moteur.md` partie 2 et de `todo-jeu.md` ; `architecture.md` : structure du projet, scène minimale, au présent ; `decisions.md` : décisions de ce plan qui concernent le jeu ; `bonnes-pratiques.md` : points du moteur qui s'appliquent au jeu, chacun avec sa vérification ; `plan/` vide), `documents/manques-moteur.md` (en-tête : rôle, format, qui le vide), `todo-jeu.md` (lignes faites par la scène minimale retirées, les autres gardées), `CLAUDE.md`, `.claude/skills/planification-jeu/`, `pr-jeu/`, `revue-pratiques/` (adaptés, avec leurs scripts s'il en faut). Relire chaque skill : aucune mention propre au moteur (modules Maven, manuel, `master`, `current.md` du moteur) sauf les renvois voulus.
10. **Moteur — documents** (voir plus bas). Pousser les deux branches.

L'étape 2 ou 3 pourrait être fusionnée seule ; le reste se fusionne ensemble.

## Démo
Aucune nouvelle scène dans la démo : la scène minimale vit dans le jeu (c'est l'objet de l'objectif). La leçon `manual/getting-started` sert à vérifier `install.py` et `scenario.py --project`.

## Documents à mettre à jour à la fin
- Moteur :
  - `docs/current.md` : supprimer la puce « Projet du jeu sur le jar du moteur » (ou la réduire à son reste) ; la phrase du critère de fin (jeu lancé sur le jar seul) reste tant que `PhysicsCratesScene` n'est pas faite.
  - `docs/later.md` : « Historia sur un jar temporaire » : retirer la création du projet et la préparation des licences (faites), ajouter la **source classpath du jeu** (jar complet autonome lancé de n'importe où ; rechargement à chaud depuis le dossier en développement) et la sortie des images de git avant un passage en public ; renvoi vers `documents/manques-moteur.md` du jeu.
  - `docs/debug-tools.md` : `tools/install.py`, `scenario.py --project`.
  - `docs/architecture.md` : section « Manuel » ou « Structure » si les outils y sont décrits (au présent).
  - `CLAUDE.md` : `tools/install.py` et `--project` (Build et vérification) ; le jeu a ses propres règles, skills et `documents/manques-moteur.md` (lu à chaque planification du moteur) ; tests Python ajoutés.
  - `.claude/skills/planification-ml/SKILL.md` : étape 1, lire `documents/manques-moteur.md` du jeu ; `.claude/skills/revue-pratiques/SKILL.md` et `docs/bonnes-pratiques.md` : point « règles communes du `CLAUDE.md` du jeu alignées sur celles du moteur ».
  - Mémoire de Claude (`todo-jeu-historia`) : ajouter le sens inverse (`manques-moteur.md`).
- Jeu : ceux de l'étape 9.
- **Supprimer ce plan** (discussion B).

## Hors périmètre
- Source classpath du jeu, jar complet autonome, paquet d'images hors git : `later.md`, « Historia sur un jar temporaire ».
- Import Tiled (`later.md`, « Import Tiled ») : la carte de la scène minimale est au format du moteur.
- CI du jeu (GitHub Actions) : impossible tant que le moteur n'est publié dans aucun dépôt Maven (`later.md`, « Distribution et versions »).
- Mode release, options, menus du jeu.
- Porter la Pierre, *coyote time*, *jump buffer* : règles du jeu, plus tard dans le jeu.

## Questions restantes
- Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 3 (outils Python) : Claude Opus 5.5, effort `medium` (petits scripts testés, modèle existant).
- Étapes 4 à 8 (projet, scène, tests, corrections du moteur) : Claude Opus 5.5, effort `high` (premier vrai projet tiers : manques d'API à juger, physique au pixel près).
- Étapes 9 et 10 (CLAUDE.md, skills et docs des deux dépôts) : Claude Opus 5.5, effort `high` (adapter des skills et des règles demande du jugement, sinon ils dérivent).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (deux dépôts, diff large au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/projet-historia.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet du moteur depuis `dev` : `feature/projet-historia`. Premier commit : ce plan tel quel. Dans le jeu : `dev` depuis `main` (poussée), puis `feature/projet-maven`.
- Un commit par étape, dans l'ordre, dans le dépôt indiqué. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (ouvrir le jeu dans IntelliJ et le lancer ; `mvn exec:java` dans le jeu : course, saut, caisse poussée, plateforme, caméra au pixel sans tremblement ; `tweak window`). La commiter.
- Pousser les deux branches. **Pas de PR** : c'est la discussion B. Donner le nom des deux branches.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/projet-historia`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour.
- Ici en plus : la même relecture et la même PR pour la branche `feature/projet-maven` du jeu vers son `dev` (dépôt `MightyCode/historia-vision-stone`), fusionnée **avant** celle du moteur ; le jeu revient sur `dev` à jour.
- Vérifications manuelles : celles du « Bilan ».

## Bilan
### Fait
- Moteur, `feature/projet-historia` : plan ; `tools/install.py` (utilisé par `manual.py getting-started`, `test_install`) ; `scenario.py --project` (`test_scenario`) ; trois corrections révélées par le jeu (ci-dessous) ; documents (`CLAUDE.md`, `debug-tools.md`, `architecture.md`, `current.md`, `later.md`, `bonnes-pratiques.md` point 18, skills `planification-ml` et `revue-pratiques`, mémoire `todo-jeu-historia`).
- Jeu, `feature/projet-maven` (depuis `dev`, créée depuis `main` et poussée) : `.gitignore` et `licence.md` ; projet Maven en module, `Main.createConfig()`, `HistoriaPlugin`, `.idea/` partagé, README ; `PrototypeScene` et ses ressources (`resources/textures`, `tileset`, `tilemap`, `batchs`) ; `PrototypeSceneTest` (5 tests) ; `CLAUDE.md`, `docs/` (`current.md`, `later.md`, `architecture.md`, `decisions.md`, `bonnes-pratiques.md`), `documents/manques-moteur.md`, `todo-jeu.md` réduit, skills `planification-jeu`, `pr-jeu`, `revue-pratiques` (avec `collect.py`).

### Corrections du moteur (étape 8, décidées avec l'utilisateur)
1. Les batchs d'une scène (`getInvolvedBatch`) sont sans effet avec `AllResourcesMethod` (message DEBUG) au lieu d'une ERROR ; test dans `ResourcesEngineBatchTest`. Le jeu utilise de toute façon `BatchResourcesMethod("historia")`.
2. Entrées simulées relâchées entre deux tests : `IInputManager.simulateReleaseAll` (clavier, souris, manettes, actions, axes), `SceneRunner.releaseInputs()`, appelé par l'extension avant chaque test ; tests `EngineExtensionTest` (bouton tenu par un test en échec, vérifié rouge sans la correction), `SceneRunnerTest`, `GamepadManagerTest`.
3. Plus de tick de retard des entrées : `ContextManager.updateInputs` au début de `Engine.update` (avant les services et les scènes) au lieu de la fin du tick précédent ; test `SceneRunnerTest.aSimulatedInputActsInTheFirstTick`. Le jeu a perdu ses contournements (`@AfterEach`, attente du premier mouvement).

### Écarts au plan
- `docs/current.md` du jeu laissé vide (en-tête et format) : le prochain point du jeu est à discuter avec l'utilisateur ; `docs/later.md` du jeu propose en tête « Joueur et Pierre sur la physique arcade (salles bac à sable) ».
- `docs/plan/` du jeu non créé (git ne garde pas un dossier vide) : `/planification-jeu` le crée.
- La scène est aussi inscrite dans le plugin (`historia:prototype`) pour `scene prototype` et `leakcheck prototype 3 prototype` (le jeu n'a pas de `MenuScene`).
- `todo-jeu.md` : les lignes faites sont retirées, les modes d'emploi (`tweak list`, `tweak window`, réglage de la caméra) passés dans `docs/architecture.md` du jeu, la convention des réglables dans son `CLAUDE.md`.
- `collect.py` du moteur n'est pas étendu pour le point 18 (lecture de deux `CLAUDE.md`, point de jugement) ; celui du jeu vérifie les chemins du moteur cités et liste les commits du `CLAUDE.md` du moteur.

### Constats pour la suite (notés dans `docs/later.md` du jeu)
- La propriété `solid` de `tiled/tileset.tsj` vaut 0 sur les 18 tuiles qui la portent : la scène traite toute tuile du calque `Solid` comme pleine.
- Les dossiers de ressources du moteur (`tileset/`, `tilemap/`, `batchs/`, `textures/`) diffèrent de ceux proposés par le GDD (`rooms/`, `tilesets/`) : à aligner avec l'import Tiled.
- Le moteur est sous GPL v3 : noté dans `licence.md` du jeu (conséquence pour une sortie).

### Vérifié
- `python -m unittest discover -s tools/tests` : 146 tests OK ; `python tools/manual.py getting-started` vert.
- Moteur : `mvn -o test` complet vert (bibliothèque, kit, démo, exemples du manuel) après les corrections des entrées.
- Jeu : `mvn -o verify` vert (5 tests, jar complet construit) sur le moteur installé par `install.py`.
- En jeu : `scenario.py --project C:/Autres/Projet/historia-vision-stone` : fenêtre 1440 × 810, image 480 × 270 en `INTEGER`, 0 problème ; flèche droite = 4 px par tick dès la première tick, arrêt au pixel 180 contre le mur ; vue de la caméra sur des pixels entiers ; réglables `historia:` listés ; `leakcheck prototype 2 prototype` sans fuite ; une capture de zone : tuiles nettes au plus proche voisin.

### À vérifier à la main (utilisateur)
- Ouvrir le jeu seul dans IntelliJ par son `pom.xml` : import Maven sans erreur, inspections sans alerte, `Main` se lance.
- `mvn exec:java` dans le jeu : flèches = course, flèche du haut ou Espace = saut ; pousser la caisse (collée, sans écart) ; monter sur la plateforme (emporté sans glisser) ; la caméra suit sans tremblement et s'arrête aux bords de la carte.
- `tweak window` : changer `historia:player.run_speed` et `historia:player.jump_speed` au curseur, effet immédiat ; valeur gardée dans `data/tweaks.txt`.
- Dans le moteur, une scène qui lit les touches (`Scene2D`, `ArcadePhysics2D`) : réponse aux touches inchangée (une tick plus tôt qu'avant).
