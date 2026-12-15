# Plan — Démo : suppressions et renommages

**Statut : validé.** Premier objectif de `docs/current.md` (« Démo : scènes regroupées par thème »).

Décisions prises :
- Les quatre scènes `WorldUnits2D`, `TileMapReferences2D`, `ColorSpaceSplit2D` et `DocumentationScene` sont supprimées ; les trois premières sans rien ajouter (couverture vérifiée, voir « Contexte »).
- `DocumentationScene` devient une page Concepts du manuel anglais (`concepts/scene-life-cycle.md`), un exemple `SceneLifeCycle` de `manual/examples` et son test.
- Le retour au menu s'écrit à un seul endroit (`DemoScenes.OpenMenu`) avant le renommage de `MenuScene`.
- Cinq renommages, chacun un `git mv` dans son commit, qui ne change que le nom : `MenuScene` → `Menu2D`, `SaveSlotsScene2D` → `SaveSlots2D`, `NetworkScene2D` → `Network2D`, `CollisionGridScene2D` → `CollisionGrid2D`, `AnimationEvents2D` → `Animations2D`.
- Aucun alias : les anciens noms et identifiants (`demo:menuscene`…) cessent d'exister.

## Pour démarrer
- Lire : `docs/current.md` (l'objectif « Suppressions et renommages »), `docs/architecture/demo.md`, `docs/manuel.md` (gabarit d'une page, exemples, sections), `docs/architecture/scenes.md` (vie d'une scène), `docs/tests.md` (lignes de la démo et du manuel, par Grep).
- Branche de sujet depuis `dev` : `feature/demo-removals-renames`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Scènes de la démo : `demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/` (67 scènes au 2026-12-15), liste dans `DemoScenes`, règles dans `demo/src/test/java/…/scenes/DemoScenesTest` (tables `SEPARATE` et `PENDING` ; une table qui nomme une scène disparue fait échouer le test).

**Scènes à supprimer et ce qui les couvre**
- `WorldUnits2D` (137 lignes ; lot `worldunits`, textures `worldUnitsLow`, `worldUnitsHigh`) : couverte par l'exemple `manual/examples/…/WorldUnits.java`, `WorldUnitsTest` et la page `manual/en/guides/world-units.md` (images, texte, SVG, tuiles), par `SVGRendererGLTest.theSizeOfTheDocumentIsDividedByThePixelsPerUnitOfTheCamera` et par `TileMapBatchGLTest.aMapUnderACameraOf16PixelsPerUnitIsTheSamePicture`.
- `TileMapReferences2D` (136 lignes ; lot `map-assets`, partagé) : couverte par `TileMapRendererTest.theReferenceIsAtItsCornerOrCenterOfTheMap` (les neuf références, sans GL) et `TileMapBatchGLTest.aMapOfReferenceNoneIsTheMapMovedByHalfItsSize` (image).
- `ColorSpaceSplit2D` (143 lignes ; lot `litcrates3d`, partagé) : même image que `ReferenceColorSpace2D` (rampe, mélanges, texture filtrée, texte), au libellé près. `ColorSpaceSplit3D` reste (objectif « 3D »).
- `DocumentationScene` (254 lignes ; lot `resources/batchs/documentation.batch`, fichier `resources/data/documentationScene.json`, texture `painting` du lot `init`, texture créée dans `init` et supprimée dans `release`) : ses commentaires expliquent constructeur → `getInvolvedBatch` → `init` → scène de chargement → `launch` → `update` / `postUpdate` / `display` → `unload` → `release`. L'ordre des appels est testé par `mightylib-test/…/SceneLifecycleGLTest` (dont `aSceneLeftWhileItLoadsIsOnlyReleased`). Rien dans le manuel : `manual/en/concepts/index.md` annonce « scenes and their life cycle » sans page.

**Retour au menu** : 66 fichiers écrivent `sceneManager().setNewScene(new MenuScene(), new String[]{})`, un `new String[0]` ; la commande `menu` de `main/DemoPlugin` écrit `Views.engine().sceneManager().requestSceneChange(new MenuScene(), new String[]{})` ; `main/Main` écrit `setStartScene(MenuScene::new)`. `Scene.sceneManager()` est `protected final` et rend un `SceneManagerInterface`.

**Renommages**
- Identifiant d'une scène : `demo:<nom relatif de la classe en minuscules>` (`DemoScenes.IdOf`) ; la commande `scene` prend le nom de la classe. Aucun identifiant n'est écrit en dur dans les sources, les outils ni les docs.
- `SceneHistory` (dates du menu) lit `git log --reverse -M --name-status` sur le dossier des scènes et suit les renommages (`SceneHistoryTest.aRenameKeepsTheDateOfAddition`) : un renommage reconnu par git (50 % de ressemblance) garde la date d'ajout. Rien à changer dans `SceneHistory`.
- Autres références, hors du dossier des scènes :
  - `MenuScene` : `main/DemoPlugin`, `main/Main`, `Scene2DTest` (l. 35), `SceneChoicesTest` (chaînes, l. 50-51), `tools/scenario.py` (aide l. 17, `via` par défaut de `leakcheck` l. 362), `docs/architecture/demo.md`, `docs/architecture/gui.md`, `docs/debug-tools.md` (trois lignes), `docs/later.md` (« Options et menus du jeu ») ; scripts locaux non suivis `tools/scripts/menu-hover-drag.txt` et `menu-mouse.txt` (`scene MenuScene`).
  - `SaveSlotsScene2D` : `SaveSlotsScene2DTest`, `SEPARATE`, `docs/architecture/donnees-joueur.md`, `docs/debug-tools.md` (`playerdata`), `docs/tests.md`.
  - `NetworkScene2D` : `SEPARATE`, sa propre Javadoc (ligne « Check »).
  - `CollisionGridScene2D` : `SEPARATE`.
  - `AnimationEvents2D` : `AnimationEvents2DTest` (`runner.start("AnimationEvents2D")`), `docs/architecture/animations.md`, `docs/tests.md`, `licence.md`, `tools/generate_knight.py` (commentaire), et `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md` (note « Animations »).

**Manuel** : exemples dans `manual/examples/src/main/java/io/github/mightycode/mightylibmanual/` (API publique seulement), ressources dans `manual/examples/src/main/resources/assets/<espace de noms>/` lues par `registry.resources().classpath()` d'un plugin (modèle : `WorldUnits.java` ; lot déclaré : `assets/garden/batchs/garden.batch`), test avec le kit (modèle : `WorldUnitsTest`). Navigation : `NAV` de `tools/manual.py`. Page générée `reference/demo-scenes.md` : suit `DemoScenes` seule.

Boîte d'arrivée d'Historia (`docs/manques-moteur.md`) : vide au 2026-12-15, rien à ranger.

## Décisions
- **Suppression sans ajout pour trois scènes** : tout ce qu'elles montraient est dans un exemple du manuel, un test ou une scène de référence.
- **Page Concepts plutôt que guide** : la vie d'une scène est une explication (rôle, ordre, raisons), pas une tâche. Nom du fichier : `scene-life-cycle.md` (celui que cite `docs/manuel.md`). Page française : en lot, avant la version publiée (règle de `docs/manuel.md`).
- **L'exemple garde les deux sortes de ressources de `DocumentationScene`** qui portent la leçon : un fichier JSON déclaré dans un lot (libéré par le moteur) et une texture créée dans `init` (libérée dans `release`). Rien de la démo : ni `DemoCamera`, ni menu, ni `tools/scenario.py`, ni chiffres de la démo (70 TPS, 1280 × 720).
- **`DemoScenes.OpenMenu(SceneManagerInterface)`** : `DemoScenes` ne change pas de nom, donc le renommage de `MenuScene` ne touche plus les 66 scènes. La méthode ne teste pas la touche : les scènes lisent Échap de façons différentes (clavier, action, menu de pause).
- **Un commit par renommage, `git mv` et nom seulement** : git déduit un renommage du contenu ; un fichier renommé et réécrit dans le même commit peut passer pour une suppression et un ajout, et perdre sa date dans le menu.
- **Les tests suivent leur scène** (`Animations2DTest`, `SaveSlots2DTest`) ; les ressources gardent leur nom (`animevents.batch`, `knight.aseprite.json`) : un lot n'est pas nommé d'après une classe.

## Étapes
Un commit par étape. Après chaque étape : compiler, `DemoScenesTest`, et Grep de l'ancien nom (zéro résultat hors `docs/plan/` et `docs/current.md`). Aucune étape ne se fusionne seule : `current.md` ne se met à jour qu'à la dernière.

1. **Supprimer `WorldUnits2D`.** Fichier, entrée de `DemoScenes`, nom dans `PENDING` ; `resources/batchs/worldunits.batch`, les fichiers `worldUnitsLow.png` et `worldUnitsHigh.png` et leurs entrées de `resources/textures/textures.json` (vérifier par Grep qu'ils n'ont aucun autre usage) ; ligne de `licence.md` s'il y en a une pour ces images. `docs/architecture/camera-2d.md` : « Scène de démo : `WorldUnits2D` » → exemple `WorldUnits` du manuel.
2. **Supprimer `TileMapReferences2D`.** Fichier, `DemoScenes`, `PENDING`. `docs/architecture/rendu-formes-2d.md` : retirer « scène `TileMapReferences2D` (les neuf références) », les tests cités suffisent.
3. **Supprimer `ColorSpaceSplit2D`.** Fichier, `DemoScenes`, `PENDING`. `docs/debug-tools.md` (ligne des espaces de couleur) : scènes `ReferenceColorSpace2D` et `ColorSpaceSplit3D`.
4. **Retour au menu unique.** `DemoScenes.OpenMenu(SceneManagerInterface sceneManager)` (statique, commentaire `//` : demande le menu, comme `setNewScene`) ; les 67 appels deviennent `DemoScenes.OpenMenu(sceneManager())` ; imports de `MenuScene` devenus inutiles retirés (`loadingScenes/LoadingSceneImplementation` importe `DemoScenes` : vérifier sa visibilité). `DemoPlugin` (commande `menu`, `requestSceneChange`) et `Main` gardent leur `MenuScene`. Aucun changement de comportement. Tests : `Scene2DTest` (Échap ramène au menu), test de fumée de la démo.
5. **Renommer `MenuScene` → `Menu2D`.** `git mv`, classe et constructeur ; `DemoScenes` (entrée et `OpenMenu`), `DemoPlugin`, `Main`, `Scene2DTest`, `SceneChoicesTest`, `DemoScenesTest` (`PENDING`), `tools/scenario.py` (aide et `via` par défaut), `docs/architecture/demo.md`, `gui.md`, `docs/debug-tools.md`, `docs/later.md`. Scripts locaux `tools/scripts/menu-*.txt` : corrigés sur place, jamais commités.
6. **Renommer `SaveSlotsScene2D` → `SaveSlots2D`** et `SaveSlotsScene2DTest` → `SaveSlots2DTest`. `DemoScenes`, `SEPARATE` (clé), `PENDING`, `docs/architecture/donnees-joueur.md`, `docs/debug-tools.md`, `docs/tests.md`. Vérifier qu'aucun chemin de sauvegarde ne vient du nom de la classe.
7. **Renommer `NetworkScene2D` → `Network2D`.** `DemoScenes`, `SEPARATE`, `PENDING`, sa Javadoc.
8. **Renommer `CollisionGridScene2D` → `CollisionGrid2D`.** `DemoScenes`, `SEPARATE`, `PENDING`.
9. **Renommer `AnimationEvents2D` → `Animations2D`** et `AnimationEvents2DTest` → `Animations2DTest` (`runner.start("Animations2D")`). `DemoScenes`, `PENDING`, `docs/architecture/animations.md`, `docs/tests.md`, `licence.md`, `tools/generate_knight.py`. Dans le dépôt d'Historia, `docs/notes-moteur.md`, note « Animations » : nom de la scène remplacé (seule écriture dans ce dépôt, non commitée par le moteur : le signaler à l'utilisateur).
   - Après les étapes 5 à 9 : `git log -M --name-status --format=@%ct -5 -- demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/` montre une ligne `R` par scène renommée.
10. **Exemple `SceneLifeCycle`, son test et la page Concepts.**
    - `manual/examples/…/SceneLifeCycle.java` : `config()` (plugin d'espace de noms `lifecycle`, `registry.resources().classpath()`), `getInvolvedBatch` (lot `assets/lifecycle/batchs/lifecycle.batch` qui déclare un fichier JSON : couleurs, textes, carrés), `init` (texture calculée, `addPreLoadedResource`), `launch` (textes et carrés d'après le JSON, un tweening), `update`, `postUpdate` (présent, avec `super`), `display`, `unload`, `release` (`deleteResource`). Régions `// @start region=…` : `batches`, `init`, `launch`, `update`, `display`, `unload`, `release`. Commentaires repris de `DocumentationScene`, récrits pour un lecteur du jar. Accesseurs pour le test, comme `WorldUnits`.
    - `manual/examples/…/SceneLifeCycleTest.java` (`@MightySceneTest`) : la scène se lance et tourne quelques frames, ses carrés existent, la texture créée est dans les ressources (ni ERROR ni fuite : le kit) ; quittée pour une autre scène, la texture créée n'y est plus ; quittée pendant son chargement (à la manière de `SceneLifecycleGLTest.aSceneLeftWhileItLoadsIsOnlyReleased`), la texture n'y est plus non plus. Pas de compteur ajouté à l'exemple pour le test.
    - `manual/en/concepts/scene-life-cycle.md`, gabarit de `docs/manuel.md` : à quoi sert ; le schéma de l'ordre des appels ; une section par étape avec sa région (`[[example:SceneLifeCycle#init]]`…) et sa raison ; ticks et frames ; un tableau « créé où, libéré où » (`launch` ↔ `unload`, `init` ↔ `release`, lot ↔ moteur) ; le cas de la scène quittée pendant son chargement ; voir aussi (leçon Getting started, `test-your-game.md`). Liens `[[api:Scene#launch(String[])]]`. Ajouter la page à `NAV` de `tools/manual.py` et à `concepts/index.md`.
    - Vérifier : `-pl manual/examples -am -Dtest=SceneLifeCycleTest -Dsurefire.failIfNoSpecifiedTests=false`, `python tools/manual.py build`.
11. **Supprimer `DocumentationScene`.** Fichier, `DemoScenes`, `PENDING`, `resources/batchs/documentation.batch`, `resources/data/documentationScene.json`. `docs/architecture/scenes.md` : « Exemple commenté » → exemple `SceneLifeCycle` et page du manuel.
12. **Documents, suite complète, bilan** (liste ci-dessous). `mvn -o -q test`, `python tools/coverage.py` si le plancher bouge, vérification en jeu :
    - `python tools/scenario.py "scene Menu2D" wait-loaded "?gl summary"` ;
    - `python tools/scenario.py "scene Animations2D" wait-loaded "input ESCAPE" "?scene"` (retour au menu ; syntaxe exacte : `--help`) ;
    - `python tools/scenario.py "leakcheck Animations2D"` (`via` par défaut `Menu2D`) ;
    - `python tools/manual.py build`, `python -m unittest discover -s tools/tests`, `python tools/manual.py affected --base dev`.

## Démo
Aucune scène nouvelle : quatre de moins (63), cinq renommées. `PENDING` ne garde aucun nom de l'objectif (la constante `REMOVALS_AND_RENAMES` et son appel disparaissent). Exemple du manuel ajouté : `SceneLifeCycle`.

## Documents à mettre à jour à la fin
- `docs/current.md` : puce « Suppressions et renommages » supprimée ; « 67 scènes (au 2026-12-15) » → le compte et la date du jour.
- `docs/architecture/demo.md` : `Menu2D`, et le retour au menu par `DemoScenes.OpenMenu`.
- `docs/architecture/scenes.md`, `camera-2d.md`, `rendu-formes-2d.md`, `gui.md`, `animations.md`, `donnees-joueur.md` : noms et renvois (étapes ci-dessus).
- `docs/architecture/manuel.md` : seulement si la liste des pages y figure.
- `docs/debug-tools.md` : `Menu2D`, `SaveSlots2D`, scènes des espaces de couleur.
- `docs/tests.md` : `SceneLifeCycleTest` (exemples du manuel), `SaveSlots2DTest`, `Animations2DTest`.
- `docs/later.md` : « Manuel : pages des systèmes existants » : la vie d'une scène est écrite, restent pour les scènes les arguments déclarés et la commande `scene` ; `concepts/scene-life-cycle.md` rejoint les pages sans traduction ; « Options et menus du jeu » : `Menu2D`.
- `docs/limites.md` : section « Tests », *(bug relevé)* : `TileMapBatchGLTest` écrit par `System.out.println` (l. 210) au lieu du `Logger`.
- `licence.md` : `Animations2D` ; images `worldUnits*` retirées si elles y sont.
- `docs/decisions.md`, `docs/futur-discussion.md`, `CLAUDE.md` : rien (aucun des noms n'y est).
- Supprimer ce plan (à la discussion B).

## Hors périmètre
- `ColorSpaceSplit3D` : objectif « 3D » de `current.md`.
- Test de la touche Échap mis en commun, navigation au clavier du menu : `later.md`, « Options et menus du jeu ».
- Page française de `scene-life-cycle.md`, pages du manuel sur les arguments de scène : `later.md`, « Manuel : pages des systèmes existants ».
- Tout autre regroupement de scènes : objectifs suivants de `current.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 9 et 11 (suppressions, remplacement et renommages mécaniques) : Sonnet 5.5, effort `medium`.
- Discussion A, étape 10 (exemple contre la seule API publique, test, page Concepts durable) et étape 12 (docs, bilan) : Opus 5.5, effort `high`.
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (diff large mais mécanique, page du manuel à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-suppressions-renommages.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change (avant l'étape 10).
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-removals-renames`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (menu trié par date : `Menu2D`, `SaveSlots2D`, `Network2D`, `CollisionGrid2D` et `Animations2D` gardent leur date d'ajout ; Échap ramène au menu depuis quelques scènes ; page « Scene life cycle » relue avec `python tools/manual.py serve` ; scripts locaux `tools/scripts/menu-*.txt`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-removals-renames`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** (branche `feature/demo-removals-renames`, un commit par étape) :
- Étapes 1 à 3 : `WorldUnits2D` (avec `worldunits.batch`, `worldUnitsLow.png`, `worldUnitsHigh.png`, leurs entrées de `textures.json` et de `licence.md`), `TileMapReferences2D` et `ColorSpaceSplit2D` supprimées ; renvois de `camera-2d.md`, `rendu-formes-2d.md` et `debug-tools.md` mis à jour (l'exemple `?resources TextureData worldUnitsHigh` devient `entitiesTiles`, qui déclare aussi `pixelsPerUnit`).
- Étape 4 : `DemoScenes.OpenMenu(SceneManagerInterface)` ; 64 appels remplacés (63 scènes et `LoadingSceneImplementation`, qui importe `DemoScenes`). `DemoPlugin` et `Main` gardent leur `Menu2D`.
- Étapes 5 à 9 : cinq renommages par `git mv`, un commit chacun ; `git log -M --name-status` montre une ligne `R` (97 à 99 %) par scène. Tests suivis : `SaveSlots2DTest`, `Animations2DTest`.
- Étape 10 : exemple `SceneLifeCycle` (lot `assets/lifecycle/batchs/lifecycle.batch`, `assets/lifecycle/data/sceneLifeCycle.json`, texture calculée dans `init`, textes par `addDisplayable` et carrés gardés à la main pour montrer les deux façons de libérer), `SceneLifeCycleTest` (trois cas : lancée, quittée après lancement, quittée pendant le chargement), page `concepts/scene-life-cycle.md`, ajoutée à `NAV` et à `concepts/index.md`.
- Étape 11 : `DocumentationScene`, `documentation.batch` et `documentationScene.json` supprimés ; `PENDING` ne garde plus rien de l'objectif (constante `REMOVALS_AND_RENAMES` retirée).
- Étape 12 : documents de la liste ; démo à 63 scènes.

**Écarts au plan**
- Commit en plus : `SceneArguments2D` (aide, Javadoc, `debug-tools.md`) donnait en exemple le mot `menuscene`, chemin de scène en minuscules que la commande `scene` refuse depuis le renommage ; remplacé par `menu2d`. Le Grep de l'étape 5 cherchait la casse exacte.
- Bug relevé de `TileMapBatchGLTest` (`System.out.println`) noté dans la section « Démo » de `limites.md` : il n'y a pas de section « Tests ».
- La page de l'exemple montre `postUpdate` qui n'appelle que `super` (voulu par le plan) : IntelliJ peut le signaler ; pas de `//noinspection`, qui apparaîtrait dans le code inclus dans la page.
- `concepts/index.md` en français est maintenant en retard sur l'anglais (bandeau), comme prévu pour les traductions en lot ; noté dans `later.md`.
- Couverture (`tools/coverage.py`) non relancée : les tests ajoutés sont ceux des exemples du manuel.

**Vérifié**
- Après chaque étape : compilation, Grep de l'ancien nom (aucun résultat hors du plan et de `current.md`, aussi sans casse), `DemoScenesTest` et les tests du système touché (`Scene2DTest`, `SceneChoicesTest`, `SaveSlots2DTest`, `Animations2DTest`, `SceneHistoryTest`, tests de fumée de la démo).
- `SceneLifeCycleTest` vert ; il échoue (deux cas sur trois) quand `release` ne supprime pas la texture.
- `mvn -o -q test` complet : vert. `python tools/manual.py build` : vert ; `python -m unittest discover -s tools/tests` : 160 tests verts ; `manual.py affected --base dev` : seule `concepts/scene-life-cycle.md`.
- En jeu (`scenario.py`) : `scene Menu2D` sans ERROR ; `Animations2D` puis Échap → `demo:menu2d` ; `leakcheck Animations2D` : aucune fuite (via `Menu2D`) ; `scene SceneArguments2D 3 menu2d` accepté.

**À vérifier à la main**
- Menu trié par date : `Menu2D`, `SaveSlots2D`, `Network2D`, `CollisionGrid2D` et `Animations2D` gardent leur date d'ajout.
- Échap ramène au menu depuis quelques scènes (dont un écran de chargement, `GLLoading`).
- Page « Scene life cycle » relue avec `python tools/manual.py serve`.
- Scripts locaux `tools/scripts/menu-hover-drag.txt` et `menu-mouse.txt` : corrigés sur place (`scene Menu2D`), non commités.
- Dépôt d'Historia : `docs/notes-moteur.md`, note « Animations », nomme maintenant `Animations2D` ; modifié mais **non commité** (à commiter dans ce dépôt).
