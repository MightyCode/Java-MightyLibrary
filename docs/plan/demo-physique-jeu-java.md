# Plan — Démo : physique et jeu Java (objectif « Physique et jeu Java » de `current.md`)

**Statut** : à valider.

Décisions prises :
- `PixelPerfect2D` est fondue dans `PhysicsCratesScene`, renommée `PhysicsCrates2D` : elle garde les trois réglages d'affichage (M, N, B) et le curseur en unités ; le slime et la carte texturée sont abandonnés.
- `TiledMapScene2D` devient la salle C du jeu Java ; `EntitiesScene2D` est renommée `JavaPlatformer2D`.
- La salle C utilise le jeu de tuiles `entitiesTiles` ; `tiledDemo.tsj`, sa texture et le batch `tiled` sont supprimés.
- Une carte relue (touche T ou commande `reload`) fait rentrer de nouveau dans la salle, états des entités gardés, joueur à sa place.
- Le bug relevé de la commande `camera` (caméras d'une seconde fenêtre invisibles) est corrigé dans une étape à part.
- `EPixelSnap` entre dans le guide `pixel-perfect-display` du manuel.

## Pour démarrer
- Lire : `docs/current.md` (objectif « Physique et jeu Java »), `docs/architecture/demo.md`, `docs/decisions.md` (section démo, lignes « Démo : … »), `docs/architecture/cartes.md` (tranches), `docs/architecture/entites.md`, `docs/architecture/ressources-cpu.md` (« Rechargement à chaud », `getVersion()`), `docs/architecture/contextes-fenetres.md` (`WindowView`), `docs/limites.md` lignes qui nomment les quatre scènes (`grep -n "PhysicsCrates\|PixelPerfect\|EntitiesScene2D\|TiledMapScene" docs/limites.md`).
- Branche de sujet depuis `dev` : `feature/demo-physics-java-game`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Chemins relatifs à `demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/` sauf indication.

- **`PhysicsCratesScene`** (+ `physicscrates/` : `CratesLevel`, `CratesCamera`, `CratesInput`, `CratesScript`) : physique arcade (`ArcadeWorld2D`, grille faite en code, SOLID et ONE_WAY), affichage au pixel (`body.pixelX()`), caméra qui suit (enregistrée `follow`, cible changée par Tab), secousse, scénario du test d'acceptation rejoué puis bac à sable édité à la souris, valeurs `demo:crates.*`. Fenêtre `WindowConfig("Physics crates")` 1440 × 810, virtuelle 480 × 270, `EScaleMode.INTEGER` (`CratesView extends WindowView`, caméra enregistrée dans la scène par `scene.registerCamera(camera, "follow")`). Touches : R, flèches/WASD, Bas, E, K, F, clics, Maj, C, **P** (plateforme), Tab, X, G. Tests : `CratesLevelTest`, `CratesInputTest`, `CratesLevelPauseTest`.
- **`PixelPerfect2D`** : même fenêtre (1280 × 720, 480 × 270, INTEGER), `DemoCamera.free`. Seule à montrer : M bascule `EScaleMode` INTEGER/FIT, P bascule `EPixelSnap` AUTO/OFF, B change `setBorderColor`, slime animé et caméra sous le pixel, curseur en unités et `isInView` (bandes). Ressources : batchs `anim`, `map-assets`, tileset `waveCollapseTest`, `animations/slime.anim`, texture `slime`, carte faite en code. Ce qu'elle vérifie est déjà testé par `ScaleModeGLTest` (bandes, `FIT`, mode changé en jeu, arrondi `AUTO`, `window border`, souris en pixels virtuels, debug à la résolution de la fenêtre) et `TestCamerasTest`.
- **`EntitiesScene2D`** (+ `entities/` : `EntitiesLevel`, `DemoEntities`, `EntitiesCamera`, `EntitiesInput`, `EntityKind`) : jeu échantillon Java, salles Tiled `resources/tiled/entitiesRoomA.tmj` (40 × 17) et `entitiesRoomB.tmj` (24 × 17), tileset `entitiesTiles.tsj` (partagé avec `luaplatformer.batch`), batch `entities`. Fabriques par classe Tiled (`EntitiesLevel` : `Box`, `Lever`, `Door`, `Plate`, `Enemy`, `Gem`, `Exit` avec propriétés `room`/`spawn`), états `EntityStates` écrits dans `entities.json` du `PlayerData`, `resetRoom()` (touche R : salle comme neuve), `enter(room, spawn)` privé. Dessin par `SlicedTileMapRenderer` (une seule couche de tuiles aujourd'hui). Fenêtre 1440 × 810, 480 × 270, INTEGER, caméra `follow`. Les salles n'emploient que les gid 1 (bloc) et 4 (planche). Aide en « WASD » (convention QWERTY, à corriger : `limites.md`, « Libellés des touches dans l'aide »). Test : `EntitiesLevelTest` (salles A et B, sortie et retour, levier, plaque, marcheur, états, allocation, poussée).
- **`TiledMapScene2D`** : fenêtre principale, `DemoCamera.free`, batch `tiled` (`tiledDemo.tsj` + `textures/world/tiledDemo.png`, `tiledRoom.tmj` 30 × 17 : couches Background, Ground, objets Crates, Front ; modèle `templates/crate.tj` de type `Crate`, gid 7 de `tiledDemo`). Seule à montrer : plusieurs tranches avec les objets dessinés entre deux (boucle sur `map.slices()`, objets après la tranche qui précède leur calque), demi-tuiles et quarts dont certains retournés, modèle Tiled, carte relue dessinée de nouveau (`slices.update()`). Règle Solid/OneWay doublée de `EntitiesLevel.kind`. `tiledDemo.tsj` et `entitiesTiles.tsj` ont les mêmes zones (demi id 1, quart id 2, planche id 3, rebord id 8). ESC lu par `GLFW_KEY_ESCAPE`. L'exemple du manuel `TiledRoom` couvre déjà tranches, règle et point `Spawn`.
- **Rechargement** : `Resources.reload(donnée)`, commande `reload` ; pas d'écouteur, `DataType.getVersion()` augmente et l'utilisateur compare (`TileMapRenderer`, `TileMapArcadeGrid` suivent déjà une carte relue). F5 est pris par le moteur (`EngineActions.RELOAD_TEXTURE`).
- **Bug relevé** (`limites.md`, contextes) : `CameraGenCom` (`mightylib/.../utils/enginecommand/internal/CameraGenCom.java`) lit `ListGeneralCommand.targetScenes().getCurrentScene()` ; les caméras d'une `WindowView` n'y sont pas, même avec `window <réf>`.
- **Démo** : `DemoScenes` (inscriptions, groupe `GAMES`), `DemoScenesTest` (`PENDING` : constante `PHYSICS_AND_JAVA_GAME` et ses quatre scènes ; `SEPARATE` : raisons de `PhysicsCratesScene` et `EntitiesScene2D`). Les tests de fumée parcourent `DemoScenes` sans nommer de scène.
- **Boîte d'arrivée d'Historia** (`manques-moteur.md`) : vide au 2026-12-16, rien à ranger.

## Décisions
- `PhysicsCrates2D` = `PhysicsCratesScene` renommée ; le package `physicscrates` et ses classes gardent leur nom.
- Réglages pris de `PixelPerfect2D` : M = `EScaleMode` INTEGER/FIT, **N** = `EPixelSnap` AUTO/OFF (P reste la plateforme), B = couleur des bandes ; le curseur en unités et « dans la vue » dans les infos de debug existantes. Slime, animation et carte texturée abandonnés (le jeu Java montre des tuiles texturées sous le pixel). Ressources de `PixelPerfect2D` supprimées seulement si aucune autre scène ne les charge (`waveCollapseTest` sert à `WaveFunctionCollapse2D`).
- `JavaPlatformer2D` = `EntitiesScene2D` renommée, pendant de `LuaPlatformer2D` ; le package `entities` et ses classes (`EntitiesLevel`…) gardent leur nom (ils décrivent le niveau des entités, pas la scène). `SAVE_PATH` inchangé.
- Touches des deux scènes nommées par leur étiquette (`DemoHelp.key`, `KeyboardManager.keyLabel`) : plus de « WASD » ni de « Z Q S D » en dur.
- Salle C : `tiledRoom.tmj` devient `entitiesRoomC.tmj` avec le tileset `entitiesTiles` (gid repris : même disposition de zones ; vérifier chaque gid employé, retournements compris) ; couches Background, Ground, objets, Front (le premier plan passe devant le joueur et les caisses) ; caisses du modèle `crate.tj`, son type passé à `Box` (caisses portables du jeu) et son gid à celui de la caisse d'`entitiesTiles`. Reliée à la salle B par une sortie (`Exit` + point d'entrée dans B et dans C). Salles A et B inchangées hors de la sortie ajoutée à B.
- Dessin du jeu Java par tranches : chaque tranche, puis les entités après la tranche qui précède le calque d'objets (même règle que `TiledMapScene2D`) ; une salle à une tranche (A, B) se dessine comme aujourd'hui.
- Suppressions : `TiledMapScene2D`, `PixelPerfect2D`, batch `tiled`, `tiledDemo.tsj`, `textures/world/tiledDemo.png` et son entrée de `textures.json`, `tiledRoom.tmj`.
- Rechargement : `EntitiesLevel` garde la version de la carte de la salle courante et la compare à chaque tick ; si elle a changé, il retire le groupe de la salle et le refait depuis la nouvelle carte (`EntityStates` gardés), le joueur à sa place, vitesse nulle ; revenu au dernier point d'entrée seulement si sa boîte touche une cellule SOLID de la nouvelle grille. La touche **T** appelle `Resources.reload` sur la carte de la salle courante ; la commande `reload` a le même effet. R (salle comme neuve) inchangée.
- Bug `camera` : la commande voit les caméras de la fenêtre ciblée, `WindowView` comprise (voir « Questions restantes »).
- Manuel : guide `pixel-perfect-display` (en et fr) explique `EPixelSnap` (AUTO/OFF, quand couper l'arrondi), avec un extrait d'exemple testé.

## Étapes (un commit chacune)
1. **Commande `camera` et seconde fenêtre** (moteur, fusionnable seule). Reproduire d'abord : `python tools/scenario.py "scene PhysicsCratesScene" wait-loaded "?camera" "window <réf de la fenêtre 480 × 270>" "?camera"` (`--help` pour la syntaxe de `window`). Corriger `CameraGenCom` pour lister et piloter les caméras de la vue de la fenêtre ciblée. Test : celui de la commande `camera` (le trouver par Grep dans `docs/tests.md`), cas d'une caméra de `WindowView`. Retirer la ligne *(bug relevé)* de `limites.md` et décrire l'état dans `contextes-fenetres.md` ou `debug-tools.md` (commande `camera`).
2. **`PhysicsCrates2D`** : renommer la classe (et son `WindowConfig`), ajouter M, N, B et le curseur en unités, aide avec `DemoHelp.key`, description ≤ 250 caractères (physique arcade, affichage au pixel réglable, caméra qui suit). Supprimer `PixelPerfect2D` et ses ressources propres. `DemoScenesTest` : `SEPARATE` renommé (raison : fenêtre 480 × 270 sous caméra qui suit, réglages d'affichage), `PixelPerfect2D` et `PhysicsCratesScene` retirées de `PENDING`. Suivre les noms : `docs/architecture/` (`camera-2d.md`, `entrees.md`, `physique-arcade.md`, `valeurs-reglables.md`, `contextes-fenetres.md`, `kit-de-test.md`), `debug-tools.md`, `limites.md`, `later.md` (prototype Box2D), `tests.md`. Vérifier : `python tools/scenario.py "scene PhysicsCrates2D" wait-loaded "input key M" "input key N" "input key B" "?camera"`.
3. **Manuel : `EPixelSnap`** : extrait dans l'exemple `Platformer` (`manual/examples/.../mightylibmanual/Platformer.java`, section `display`) ou nouvel extrait voisin, paragraphe du guide `manual/en/guides/pixel-perfect-display.md` puis `fr/` (empreinte de traduction, `docs/manuel.md`). `python tools/manual.py build`, test de l'exemple.
4. **`JavaPlatformer2D`** : renommer la classe et son `WindowConfig`, aide avec `DemoHelp.key`, description (≤ 250). `DemoScenesTest` : `SEPARATE` renommé (« le jeu échantillon en Java, à côté de `LuaPlatformer2D` »), `EntitiesScene2D` retirée de `PENDING`. Suivre les noms (`entites.md`, `cartes.md`, `debug-tools.md`, `limites.md` dont la ligne « Libellés des touches », `kit-de-test.md`). Peut être fusionnée avec l'étape 5 si elle reste petite.
5. **Salle C** : `entitiesRoomC.tmj` (depuis `tiledRoom.tmj`, tileset `entitiesTiles`), modèle `crate.tj` en `Box`, sortie B ↔ C, batch `entities` complété ; dessin par tranches dans `JavaPlatformer2D` ; suppression de `TiledMapScene2D` et des fichiers `tiled`/`tiledDemo` ; `TiledMapScene2D` retirée de `PENDING` (la constante `PHYSICS_AND_JAVA_GAME` disparaît avec sa dernière ligne). Tests (`EntitiesLevelTest`) : sortie de B vers C et retour ; une caisse du modèle est une `Box` portable ; une caisse posée sur une demi-tuile et sur un quart retourné repose à la bonne hauteur ; la salle C a plusieurs tranches et le calque d'objets entre elles. Vérifier : `scenario.py "scene JavaPlatformer2D" wait-loaded` puis aller en C (commande `entities` ou intention), `?gl summary`, une capture cadrée seulement si le premier plan ne se vérifie pas autrement.
6. **Carte relue** : version de la carte suivie par `EntitiesLevel`, groupe refait, joueur gardé ou ramené ; touche T. Tests (`EntitiesLevelTest`, `TestEngine` sans GL) : carte relue (fichier de test modifié ou `Resources.reload` sur une copie dans les sources du test) → porte ouverte restée ouverte, gemme prise non refaite, joueur à sa place ; nouvelle carte qui met un bloc sur le joueur → joueur au point d'entrée ; objet retiré de la carte → entité absente ; aucune allocation par tick sans rechargement (`aTickAllocatesNothing` inchangé). Vérifier : `scenario.py "scene JavaPlatformer2D" wait-loaded "input key T" "?entities list"`.
7. **Docs et acceptation** : documents ci-dessous ; suite complète `mvn -o -q test`, `scenario.py` (`leakcheck PhysicsCrates2D`, `leakcheck JavaPlatformer2D`), `python tools/manual.py build` (la page des scènes est générée depuis `DemoScenes`). Aucune scène `Reference*` touchée : pas de références d'images à refaire.

## Démo
- Aucune scène nouvelle : deux scènes restent dans le groupe `GAMES` (`PhysicsCrates2D` banc, `JavaPlatformer2D` jeu échantillon), toutes deux dans `SEPARATE` (fenêtre 480 × 270 sous caméra qui suit : exception de `DemoCamera.free` et de `DemoZones`). Rien ne double un exemple du manuel : `TiledRoom` reste l'exemple pédagogique des cartes, la salle C le cas réel.

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` (scènes du groupe jeux), `entites.md` (salle C, carte relue, dessin par tranches), `cartes.md` (scène qui montre les tranches), `physique-arcade.md`, `camera-2d.md`, `entrees.md`, `valeurs-reglables.md`, `contextes-fenetres.md`, `kit-de-test.md` : noms et état au présent.
- `docs/debug-tools.md` : commande `camera` et seconde fenêtre, noms des scènes, `map info entitiesRoomC`.
- `docs/limites.md` : ligne du bug `camera` retirée ; « Aide d'une scène à seconde fenêtre » avec les deux noms ; « Libellés des touches » sans `EntitiesScene2D` ; ligne de la touche perdue au ralenti renommée.
- `docs/later.md` : prototype Box2D de `PhysicsCrates2D`.
- `docs/tests.md` : nouveaux tests d'`EntitiesLevelTest`, test de la commande `camera`, noms.
- `docs/current.md` : puce « Physique et jeu Java » supprimée.
- `licence.md` : seulement si une ressource change de source (aucune prévue).
- Supprimer ce plan (à la fusion, `/pr-ml`).

## Hors périmètre
- Fusions « Jeu Lua » et « 3D », acceptation du gros point : objectifs suivants de `current.md`.
- Prototype Box2D de la scène des caisses : `later.md`.
- Touche perdue pendant un tick sans pas de physique : `limites.md`.

## Questions restantes
- Étape 1 : selon la reproduction, la correction est soit dans `CameraGenCom` (lire la scène propriétaire de la vue de la fenêtre ciblée), soit une règle « une `WindowView` enregistre ses caméras dans sa scène » (cas de `PixelPerfect2D`, qui ne le faisait peut-être pas). Trancher avec l'utilisateur après la reproduction.

## Modèles recommandés
- Discussion A : étape 1, 5 et 6 → Opus 5.5, effort high (correction du moteur, dessin par tranches et conversion de carte, logique de rechargement délicate) ; étapes 2, 3, 4 et 7 → Sonnet 5.5, effort medium (renommages, manuel, docs).
- Discussion B : Opus 5.5, effort high (gros diff à relire au regard du plan, moteur et démo).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-physique-jeu-java.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-physics-java-game`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`PhysicsCrates2D` : M, N, B sur la caméra qui suit, bandes et arrondi ; `JavaPlatformer2D` : salle C, premier plan devant le joueur, caisses sur demi-tuiles et quarts, T après une retouche de `entitiesRoomC.tmj` dans Tiled ; aide F1 avec les étiquettes AZERTY). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-physics-java-game`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait (un commit par étape)
1. **Commande `camera` et seconde fenêtre** : registre de caméras propre à la `WindowView` (`registerCamera`, `getCameras`, `findCamera`, `main2D`/`main3D` d'office), partagé avec `Scene` par `scenes/camera/internal/CameraRegistry` ; `CameraGenCom` lit la vue de la fenêtre ciblée, sinon la scène (`data.view`). Choix de l'utilisateur après reproduction : registre dans la vue (pas de règle « vue → scène »). Les vues des caisses et du jeu Java enregistrent `follow` sur elles-mêmes. Test GL du kit `CameraCommandGLTest`.
2. **`PhysicsCrates2D`** : renommée, M (`INTEGER`/`FIT`), N (`EPixelSnap` `AUTO`/`OFF`), B (bandes), curseur en unités et « borders » dans la ligne d'état, `pixelsnap` dans les infos de debug (G), aide par `DemoHelp.key`. `PixelPerfect2D` supprimée ; ses ressources servent à d'autres scènes, rien d'autre de supprimé.
3. **Manuel** : guide `pixel-perfect-display`, quand couper l'arrondi, extrait testé `PlatformerCameraTest#snap`.
4. **`JavaPlatformer2D`** : renommée, fenêtre « Java platformer », aide par `DemoHelp.key`.
5. **Salle C** : `entitiesRoomC.tmj` (depuis `tiledRoom.tmj`, tileset `entitiesTiles`), modèle `crate.tj` en `Box`, sorties B ↔ C, batch `entities` complété ; `TiledMapScene2D`, batch `tiled`, `tiledDemo.tsj`, `tiledDemo.png` (et son entrée de `textures.json`), classe Tiled `Crate` du projet supprimés.
6. **Carte relue** : `EntitiesLevel` compare la version de la carte à chaque tick et refait la salle ; touche T (`Resources.reload`), commande `reload TileMap <salle>` ; `EntitiesReloadTest`.
7. **Docs** : architecture, `debug-tools.md`, `limites.md`, `later.md`, `tests.md`, `current.md` (objectif retiré), `licence.md`.

### Écarts au plan et raisons
- Étape 3 : pas de page française du guide `pixel-perfect-display` (le site montre l'anglais avec un bandeau) : rien à traduire. L'extrait est un test (`PlatformerCameraTest`) plutôt qu'une région de `Platformer.java`, pour montrer l'effet mesuré de `OFF`.
- Étape 5 : le dessin par tranches existait déjà (`EntityWorld.draw(SlicedTileMapRenderer)`) ; ce qui manquait était la couche du joueur (`setLayer(1)` en dur = calque d'objets de A et B, aucune tranche en C) : il prend à chaque entrée l'indice du calque d'objets de la salle.
- Étape 5 : **bug corrigé** dans `EntitiesLevel.enter` : les entités de la nouvelle salle se mettaient à jour avant que le joueur soit à son point d'entrée ; la sortie de C (à gauche) recouvrait la position du départ de A et renvoyait aussitôt en B. Le joueur est placé avant la mise à jour (et encore après, vitesse nulle). Reproduit par `theRoomBLeadsToTheRoomCAndBack`.
- Étape 5 : salle C retouchée : objet point `lamp` retiré (sans classe, dessiné seulement par l'ancienne scène), caisse 10 descendue sous la planche pour reposer sur le quart retourné (elle tombait sur la planche), point d'entrée en x = 120 (en x = 64 la caisse 1 tombait sur la tête du joueur). Pas de plafond ajouté : hors de la carte la grille est solide.
- Étape 5 : aucune commande ne change de salle ; la salle C n'a pas été parcourue en jeu par `scenario.py` (il faut résoudre A puis traverser B) : vérifiée par `map info`/`map tile` en jeu et par les tests sans GL.
- Relevé en passant (non corrigé) : avec l'exécution parallèle, les rapports Surefire attribuent parfois des cas à la mauvaise classe (`EntitiesLevelTest` 8 et `EntitiesReloadTest` 5 au lieu de 10 et 3, total juste).

### Vérifié
- Étape 1 : bug reproduit (`?camera` sur « Pixel perfect » listait la scène), `CameraCommandGLTest`, `CameraGenComTest`, `ApiStatusTest`, `PublicJavadocTest`.
- Étape 2 : `scenario.py "scene PhysicsCrates2D"` : `camera` voit `follow` (ppu 16) dans la fenêtre « Physics crates » ; après M, N, B : `fit`, bandes changées, arrondi coupé ; `DemoScenesTest`, `Crates*Test`.
- Étape 3 : `PlatformerCameraTest`, `manual.py build`.
- Étapes 4 à 6 : `EntitiesLevelTest` (10), `EntitiesReloadTest` (3), `DemoScenesTest`, `DemoHeadlessTest` ; en jeu : `map info entitiesRoomC` (4 calques, 2 tranches), T relit la carte (version 2) sans erreur.
- Étape 7 : suite complète, `leakcheck PhysicsCrates2D` et `leakcheck JavaPlatformer2D`, `manual.py build`, `python -m unittest discover -s tools/tests`.

### À vérifier à la main
- `PhysicsCrates2D` (fenêtre « Physics crates ») : M, N, B sur la caméra qui suit ; bandes en `INTEGER`, image filtrée en `FIT` ; avec N sur `off`, une caisse portée tremble sous le pixel, sur `auto` elle est nette.
- `JavaPlatformer2D` : aller en C (A : levier, caisse sur la plaque, sortie à droite ; B : sortie à droite) ; l'herbe de Front passe devant le joueur et les caisses ; caisses sur demi-tuiles, quarts (dont retournés) et planches ; retour en B par la gauche.
- T après une retouche de `entitiesRoomC.tmj` dans Tiled (en mode DEBUG l'observateur de fichiers relit aussi à l'enregistrement) : salle refaite, joueur à sa place ; un bloc posé sur lui le ramène au point d'entrée.
- Aide F1 des deux scènes : étiquettes AZERTY (Z Q S D au lieu de W A S D).
