# Zone de découpe partagée (murs creux)

**Statut : validé.**

Objectif de `docs/current.md` : « Zone de découpe partagée ». Une zone (cercle ou rectangle, en pixels entiers) retire les mêmes pixels d'un calque dans les collisions de la grille arcade, dans les ombres 2D et au dessin ; en mode inverse, le calque n'existe que dans la zone.

## Décisions prises
- Une seule règle de pixel, écrite en Java ; les trois systèmes lisent des **suites de pixels par rangée** qui en sortent. Rien n'est réécrit en GLSL.
- Collisions : **décorateur de grille** qui rend le reste d'une case en boîtes ; le solveur n'est pas modifié pour la découpe.
- Calques limités par **grille empilée** (murs pleins + murs creux découpés).
- Ombres : le même décorateur côté `IOccluderGrid2D`.
- Dessin : **image de découpe** de la vue, lue par les shaders 2D ; trame du bord calculée sur le CPU.
- Bande tramée **vers l'intérieur** de la zone, largeur réglable, 0 par défaut.
- Escalier de pixels : **hauteur de marche par corps** (0 par défaut), contre la grille et les corps solides, montée et descente.
- **Mode inverse** dans ce plan.
- Formes : **cercle et rectangle** ; interface de forme ouverte.
- Cases `ONE_WAY` d'un calque découpable : **seule la ligne du haut** est rognée.
- Zone portée par un **composant d'entité** et un **déclarable Lua**.
- Package de la zone : **`physics/cutout`**.
- **Une seule branche**. Démo : zone `cutout` de la scène `Lighting2D`.
- Nom : « cutout ».

## Pour démarrer
- Lire : `docs/current.md`, `docs/architecture/physique-arcade.md`, `docs/architecture/eclairage-2d.md`, `docs/architecture/rendu-lot-2d.md`, `docs/architecture/api-publique.md` ; dans `docs/limites.md` les sections « Physique arcade » et « Éclairage 2D » ; dans `docs/decisions.md` les sections « Éclairage 2D » et « Physique arcade » ; `docs/architecture/scripts-entites.md` (déclarable `occluder`) et `docs/architecture/demo.md` avant les étapes 7 et 9 ; `docs/debug-tools.md` (Commandes) avant l'étape 8.
- Branche de sujet depuis `dev` : `feature/cutout-zone`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- **Grille arcade** (`physics/arcade`) : `IArcadeGrid` (`cellSize`, `originX/Y`, `columns`, `rows`, `cell`, `hasBoxes`, `boxCount`, `box(column, row, index, int[] out)` : gauche, haut, largeur, hauteur locaux à la case). `ArrayArcadeGrid`, `TileMapArcadeGrid` (genres et boîtes en cache par type de tuile, refaits par `map.getVersion()`). Une grille n'a pas de numéro de version.
- **Lecteurs de la grille** : `ArcadeSolver.gridBlocks` (:721 ; sortie rapide hors bord de case seulement si `!hasBoxes()`), `entersCell` (:769, règle du bord d'entrée : une boîte ne bloque que par son bord, là où elle croise le corps), `oneWayCellUnder` (:693), `touches` (:635) ; `ArcadeWorld2D.fitsPixels` (:375) et `boxOverlaps` (:420, recouvrement) ; `debugDrawCells` (:759) ; description de la grille pour la commande `physics` (`ArcadeWorld2D` :817). Avec `OccluderGrids` et `OcclusionRuns`, cinq endroits parcourent `boxCount`/`box`.
- **Déplacement d'un acteur** : `ArcadeSolver.stepActor` (:220 : gravité, X pixel par pixel par `moveActor`, puis Y), `move` (:249, déplacement donné par le jeu), `movePixel` (:294), `isBlocked` (:308), `block` (:318, événement de choc et vitesse), `blockingBody` (corps qui a bloqué, `null` = case).
- **Ombres** (`graphics/renderer/_2D/light`) : `OcclusionImage.draw` (:86) efface à 0, dessine les grilles (`OcclusionRuns.emit`), les `Occluder2D`, puis les accroches `IOcclusionDrawer`. `IOccluderGrid2D`, `TileMapOccluderGrid`, `OccluderGrids.of(monde)` (grille arcade → occultants, boîtes comprises).
- **Dessin** : `graphics/game/TileMapRenderer` (un mesh par groupe de calques ou par tranche, `submitToBatch`), `SlicedTileMapRenderer`, `LayersTileMapRenderer`. Aucun masque, stencil ni `discard` dans le lot 2D. `batch/internal/BatchStateTable` : 31 bits pris (lumière 2, caméra 8, matériau 16, génération 4), pas de place pour un mode de découpe ; une valeur de shader d'un matériau entre dans l'égalité de ses parts (`MaterialBatchPart`). Unités de texture réservées : `DrawBatch2D.TABLE_UNIT` 15, `Lighting2D.IMAGE_UNIT` 14.
- **Modèle à suivre pour l'image** : `Lighting2D` (créé par `Scene.enableLighting2D()`, libéré dans `Scene.unload()`, dessiné une fois par frame dans `setVirtualScene()`, lu par `utils/light2D.glsl` avec `texelFetch` à `gl_FragCoord`, lié par le lot de la vue : `IViewLight`, `BatchAccess.setLight`) ; pour le dessin de rectangles par le lot : `OcclusionImage` (forme blanche `colorShape2D` en `EBlendMode.NONE`).
- **Entités** : `Occluder2DComponent`, `Light2DComponent` (ajoutés à l'éclairage du monde par `EntityWorld.setLighting2D`), déclarable Lua `occluder` (`entities/internal/EngineEntityScripting.java` :354, `OccluderDeclaration`). Le pas de la physique est appelé par le jeu, pas par `EntityWorld.update`.
- **Lua** : module `physics` (`fits`, `bodiesIn`, `main/internal/EngineScriptModules.java` :204) ; aucun module ne lit les tuiles. `fits` lit la grille, donc la découpe.
- **Absent** : requêtes par rayon dans la physique arcade ; types `Rect`/`Circle` de valeur communs.
- **Tests de la zone** : `ArcadeBoxesTest`, `ArcadeFitsTest`, `TileMapArcadeGridTest`, `ArcadeScaleTest`, `OcclusionRunsTest`, `OccluderGridsTest`, `TileMapOccluderGridTest`, kit `Lighting2DOcclusionGLTest`.
- **Ailleurs** : Worms, Noita : une seule description de la matière, lue par la physique et appliquée au rendu (deux copies qui divergent : l'écueil classique) ; Unity : `SpriteMask` + `TilemapRenderer.maskInteraction` (visible dans ou hors du masque), `Collider2D.CompositeOperation.Difference` ; Worms (marche montée et descendue seule), Celeste (correction de coin de 4 px) ; Closure : matière qui revient sur le joueur (objectif suivant de `current.md`).

## Décisions
- **Règle de pixel** : une zone a une position `(x, y)` en pixels entiers de physique et une forme. Cercle de rayon entier `r`, centré sur le coin de pixels `(x, y)` (diamètre `2r`, symétrique) : le pixel `(px, py)` est dans la zone si `(2(px − x) + 1)² + (2(py − y) + 1)² ≤ (2r)²`. Rectangle de `l × h` pixels centré sur `(x, y)` (moitiés arrondies vers le bas). Une forme rend, pour une rangée et un rétrécissement donnés, **une seule suite** de pixels (forme convexe par rangée) : c'est tout ce que lisent les trois systèmes.
- **Pourquoi des suites par rangée** : des suites horizontales maximales, fusionnées verticalement seulement quand elles sont identiques, donnent avec la règle du bord d'entrée exactement « un pixel solide bloque le pixel qui y entre » pour un corps qui n'est pas déjà dans un mur.
- **Aucun cache de case** : la grille découpée recalcule la case lue à chaque lecture (mémo de la dernière case seulement, refait à chaque `cell`) ; une tuile changée sous la zone est vue tout de suite, sans numéro de version sur `IArcadeGrid`. Hors de la boîte des zones, la lecture passe telle quelle à la grille de base.
- **Côté gardé** (`ECutoutSide`) : `OUTSIDE` (la matière reste hors des zones : mur creux), `INSIDE` (elle n'existe que dans les zones : pont). Le même type sert aux grilles et à la lecture de l'image.
- **`ONE_WAY`** : une case ou une boîte traversable ne bloque que par son bord haut ; la zone rogne ce bord là où elle couvre ses pixels (la boîte garde sa hauteur, sa largeur est celle du bord restant, en une ou deux boîtes).
- **Boîtes partielles** d'une case découpable : rognées pixel par pixel comme une case pleine.
- **Corps solides** (porte, plateforme) : jamais découpés, c'est voulu (dit dans la doc et le manuel).
- **Image de découpe** : alignée sur la surface de la vue, dessinée par la caméra de la vue comme les tuiles (mêmes bords à tout zoom), valeur 1 = dans une zone. La trame (matrice de Bayer 4 × 4 ancrée aux pixels du monde, densité croissante vers le bord) est décidée sur le CPU, pixel par pixel dans la bande : l'ensemble exact des pixels percés se teste sans GL.
- **Lecture par un dessin** : portée par le matériau (valeur de shader `mlCutoutMode` : 0 ignore, 1 visible hors des zones, 2 visible dans les zones), pas par l'état du lot (plus de bit libre). Seulement sur la surface de la vue, comme la lumière.
- **Zone suivie au pas** : le composant place la zone aux pixels du corps (`pixelX()`/`pixelY()`), jamais à `drawPosition` : le trou peut précéder d'une fraction de pas le sprite lissé de la Pierre, accepté.
- **Hauteur de marche** : test préalable par recouvrement (grille et corps bloquants selon le masque), puis déplacement par les règles normales du solveur (passagers, poussées) ; une caisse poussée ne bloque pas, donc on ne monte pas dessus.

## Étapes
Une par commit, dans l'ordre. Les étapes 1 à 4 (sans GL) peuvent être fusionnées seules ; les étapes 5 à 9 dépendent d'elles.

### 1. `physics/cutout` : zone, formes, ensemble
- Nouveau package `physics/cutout` (`package-info.java`, `@API EXPERIMENTAL`, `exports` dans `module-info.java`), sans GL ni moteur :
  - `ICutoutShape2D` : `bounds(int[] out)` (gauche, haut, largeur, hauteur relatifs à la position) et `rowSpan(int row, int inset, int[] out)` (rangée relative, rétrécissement en pixels ≥ 0 ; rend faux si vide ; `out` : premier et dernier pixel relatifs). Javadoc : une suite par rangée, sans allocation.
  - `CutoutShapes` : `circle(int radius)`, `rectangle(int width, int height)` (tailles ≥ 1, sinon `IllegalArgumentException`).
  - `CutoutZone2D` (`final`) : position en pixels (`setPosition(int, int)`), forme (`setShape`), `setEnabled`, `contains(int px, int py)`, `overlaps(int left, int top, int width, int height)` (au moins un pixel de la boîte dans la zone), `covers(...)` (tous).
  - `CutoutSet2D` (`final`) : `pixelsPerUnit` donné à la création (`of(ArcadeWorld2D)` prend celui du monde), `add`/`remove`/`zones()` (une zone dans un seul ensemble), `contains`/`overlaps`/`covers` en pixels et en unités (arrondies comme `ArcadeWorld2D.fits`), boîte englobante des zones allumées. Pas thread-safe : thread de la scène.
  - `ECutoutSide` : `OUTSIDE`, `INSIDE`.
- Tests : `CutoutShapesTest` (cercle : symétrie, compte de pixels de petits rayons, suite de chaque rangée égale à la règle écrite pixel par pixel, rétrécissement = cercle de rayon moindre ; rectangle), `CutoutZone2DTest`, `CutoutSet2DTest` (plusieurs zones, zone éteinte, unités).

### 2. Grille arcade découpée et grille empilée
- `physics/cutout/internal/CutoutCarver` : pour une case (rectangle en pixels), sa matière de base (pleine ou boîtes), un ensemble et un côté gardé, remplit un tableau réutilisé de boîtes : suites par rangée de la matière moins (ou inter) l'union des zones, fusionnées verticalement quand identiques ; variante « bord haut » pour `ONE_WAY`. Rend aussi « intacte » (aucune zone ne touche la case) et « vide ». Sans allocation une fois ses tableaux grandis.
- `physics/arcade/CutoutArcadeGrid` (`final`, implémente `IArcadeGrid`) : `new CutoutArcadeGrid(IArcadeGrid base, CutoutSet2D set, ECutoutSide kept)`. `cell` : case intacte = celle de la base ; entièrement rognée = `EMPTY` ; sinon le genre de la base avec boîtes. `hasBoxes()` : celui de la base, ou vrai tant qu'une zone allumée existe. `INSIDE` sans zone : tout `EMPTY`.
- `physics/arcade/StackedArcadeGrid` (`final`) : plusieurs grilles de même taille de case et même origine (sinon `IllegalArgumentException`), colonnes et rangées = les plus grandes ; case `SOLID` pleine si une couche l'est, sinon `SOLID` avec les boîtes de toutes les couches `SOLID` mises bout à bout, sinon `ONE_WAY` (boîtes de la première couche `ONE_WAY`), sinon `EMPTY`. Une case `SOLID` à boîtes d'une couche cache le `ONE_WAY` d'une autre (à noter dans `limites.md`).
- Description de la grille pour la commande `physics` : type, grille de base, côté gardé, nombre de zones (couches pour la grille empilée).
- Tests :
  - `CutoutCarverTest` : pour des positions et rayons tirés d'une graine fixe, les boîtes rendues couvrent exactement les pixels « solide de base et hors zone » calculés un par un ; mêmes vérifications pour `INSIDE`, pour une case à boîtes partielles, pour deux zones qui se chevauchent.
  - `CutoutArcadeGridTest` : acteur qui traverse le trou et bute sur le reste ; `fits` d'une boîte dans le trou ; sol d'une autre couche entier sous la zone (`StackedArcadeGrid`) ; `ONE_WAY` rogné par son bord haut ; zone éteinte = grille de base ; tuile changée sous la zone vue au pas suivant ; mode `INSIDE` (pont) ; zone déplacée entre deux pas ; déterminisme ; aucune allocation par pas.
  - `StackedArcadeGridTest`.
  - `ArcadeScaleTest` : un cas avec une zone, temps comparé au cas sans zone (chiffre noté dans `physique-arcade.md`).

### 3. Hauteur de marche d'un corps
- `ArcadeBody.setStepHeight(float unités)` / `stepHeight()` (arrondie en pixels, ≥ 0, 0 par défaut ; acteurs seulement). Champ `stepHeight` du déclarable Lua `body` et ligne de `physics bodies`.
- `ArcadeSolver` (dans `stepActor` et `move`, axe X seulement) :
  - **Montée** : un pixel de X est bloqué, l'acteur avait un appui au début du pas : chercher le plus petit `k` de 1 à n tel que la boîte décalée de `(signe, −k)` et les boîtes au-dessus `(0, −1…−k)` soient libres (recouvrement : routine de `fitsPixels` et corps qui le bloquent selon son masque, traversables ignorés) ; si trouvé, monter de `k` pixels puis avancer d'un pixel par `movePixel` (si l'un échoue malgré le test, s'arrêter là). Pas de `onHit`, vitesse X gardée. Sinon : blocage comme aujourd'hui.
  - **Descente** : après le déplacement X d'un pas, l'acteur avait un appui au début du pas, ne montait pas (`startVelocityY ≥ 0`), s'est déplacé en X, n'est pas en `dropThrough` et n'a plus d'appui : chercher le plus petit `k` de 1 à n où il en retrouve un (boîtes `(0, 1…k)` libres, bloqué en dessous) ; le descendre de `k` pixels par le solveur. Ni `onLeaveGround` ni `onLand`. Sinon : chute normale.
  - Un acteur déplacé par un solide cinématique ne monte ni ne descend de marche.
- Tests : `ArcadeStepHeightTest` (escalier de boîtes d'`ArrayArcadeGrid.setBoxes` monté et descendu sans quitter le sol ni événement ; marche de n + 1 bloquée ; plafond au-dessus de la marche : bloqué ; corps solide bas monté, caisse poussable poussée et non montée ; saut non recollé au sol ; passager emporté ; 0 = comportement d'avant, `CratesLevelTest` inchangé ; déterminisme, aucune allocation).

### 4. Ombres : grille d'occultants découpée
- `graphics/renderer/_2D/light/CutoutOccluderGrid` (`final`, implémente `IOccluderGrid2D`) : enveloppe une grille d'occultants, un ensemble et un côté gardé, par `CutoutCarver` (`OPAQUE` → `BOXES` ou `CLEAR` dans la zone). PPU de la grille différent de celui de l'ensemble : `IllegalArgumentException` à la création, WARNING `gl` une fois et grille de base rendue telle quelle s'il change ensuite.
- `OccluderGrids.of(monde)` sur un monde dont la grille est découpée : rien à faire, vérifié par un test.
- Tests : `CutoutOccluderGridTest` (mêmes boîtes que `CutoutArcadeGrid` pour la même base et la même zone ; `INSIDE` ; PPU refusé), kit `Lighting2DCutoutGLTest` (image d'occultation lue : pixels de la zone à 0 pour la couche découpée, sol d'une autre grille intact).

### 5. Image de découpe d'une vue
- Nouveau package `graphics/renderer/_2D/cutout` (`EXPERIMENTAL`, exporté) :
  - `Cutout2D` (`final`) : créé par `Scene.enableCutout2D()` (le même s'il est rappelé ; `Scene.cutout2D()`/`IView.cutout2D()` rendent `null` avant), libéré dans `Scene.unload()` (ensuite `IllegalStateException`). Tient l'ensemble (`setSet`), la caméra (`camera2D()` de la scène, `setCamera`), `setEdge(int pixels)` (bande tramée, 0 par défaut), l'image (`FrameBuffer` `R8` à la taille de la surface, `getImage()`), `setEnabled`, `render()`, compteurs `lastZones()`, `lastRects()`.
  - Dessin dans `Scene.setVirtualScene()`, une fois par frame (comme l'éclairage, avant lui) : image effacée à 0 ; zones allumées dont la boîte touche la vue, dessinées par le lot (forme blanche `colorShape2D` en `EBlendMode.NONE`, positions = pixels / PPU de l'ensemble). Sans zone ou éteinte : image effacée (un dessin `INSIDE` ne montre rien, un dessin `OUTSIDE` tout).
  - `internal/CutoutRuns` (sans GL) : pour une zone, un rectangle de pixels et une largeur de bande, émet vers un puits `rect(x, y, l, h)` le cœur (forme rétrécie de la bande, une suite par rangée) puis les pixels de la bande retenus par la matrice de Bayer 4 × 4 au pixel du monde (anneau `i` sur `w` : seuil `(i + 1) / (w + 1)`, anneau du bord le plus plein de mur).
- Tests : `CutoutRunsTest` (sans bande : pixels émis = pixels de la règle ; avec bande : cœur entier, aucun pixel hors de la zone, trame identique quand la zone se déplace de 4 pixels, densité décroissante vers le centre ; rectangle de vue qui coupe la zone), kit `Cutout2DGLTest` (image lue pixel par pixel = `CutoutSet2D.contains` ; libération ; caméra zoomée 2).

### 6. Lecture de l'image par les dessins
- GLSL : `utils/cutout2D.glsl` (remplaçable par une source plus haute) : `void cutout2D()` jette le fragment selon `mlCutoutMode` et `texelFetch(mlCutoutImage, ivec2(gl_FragCoord.xy), 0)` ; inclus par les shaders de fragment 2D du moteur à côté de `utils/light2D.glsl`. Sans `mlCutoutMode`, un shader n'est jamais découpé.
- Unité réservée `Cutout2D.IMAGE_UNIT` (13 ; vérifier qu'elle est libre, la refuser aux matériaux comme `TABLE_UNIT` et `Lighting2D.IMAGE_UNIT`). Le lot de la vue lie l'image pour une série dont le matériau a un mode ≠ 0 (même chemin que `IViewLight`) ; un renderer dessiné seul la lie lui-même. Sans image de découpe sur la vue, ou cible liée autre que la surface de la vue : mode 0.
- API : `Material.setCutout(ECutoutSide)` (`null` = ignore, défaut), relais `Renderer.setCutout`, `SlicedTileMapRenderer.setCutout` (toutes les tranches ou une par son indice, gardée quand les tranches sont refaites) et `LayersTileMapRenderer.setCutout` (une catégorie).
- Tests : `CutoutModesTest` (résolution du mode sans GL : pas d'image, autre cible, côté), kit `CutoutReadGLTest` : un calque de tuiles dessiné en `OUTSIDE` et lu pixel par pixel : un pixel est dessiné si et seulement si `fits` d'une boîte d'un pixel y est faux sur la grille découpée du même calque (les mêmes pixels au dessin et dans les collisions) ; `INSIDE` : l'inverse ; un sprite découpé ; HUD (caméra d'écran) non découpé sans mode.

### 7. Entités et Lua
- `entities/Cutout2DComponent` (`final`) : porte une `CutoutZone2D` ; `EntityWorld.setCutouts(CutoutSet2D)` (la zone y entre à l'attache, en sort au détachement ; sans ensemble elle attend ; changement d'ensemble : les zones déjà là y passent). Dans son `update` et par `place()` (public) : position = coin en pixels du corps de l'entité (`ArcadeBodyComponent`) + décalage (`setOffset`, défaut : milieu de l'entité), sinon position de l'entité arrondie au pixel ; `setEnabled`, `setRadius`/`setSize` en unités. Javadoc : appeler le pas de la physique avant `EntityWorld.update` pour que la zone soit celle du pas.
- Lua (`EngineEntityScripting`) : composant `cutout` (`setEnabled`, `isEnabled`, `setRadius`, `radius`, `contains(x, y)`, `overlaps(x, y, l, h)`), déclarable `cutout = { radius = …, width = …, height = …, offset = {…}, enabled = … }` (`CutoutDeclaration`, sur le modèle d'`OccluderDeclaration` ; `radius` et `width`/`height` ensemble : erreur à la ligne). Définitions LuaLS et documentation des champs par le même chemin que `occluder`.
- Tests : `Cutout2DComponentTest` (suit le corps au pixel, pas `drawPosition` ; attache, détachement, changement d'ensemble ; sans corps), `CutoutDeclarationTest`.

### 8. Commande et vue de debug
- Commande `cutout` (`DEV`, `CutoutGenCom`, sur la scène courante de la fenêtre visée, syntaxe déclarée) : état de l'image et zones (`data` : `enabled`, `image` (`width`, `height`), `edge`, `zones` (position, forme, taille, allumée), `drawnZones`, `rects`, `show`) ; `cutout show [on|off]` (image en couleur translucide par-dessus la surface, non sauvé, comme `light show occlusion`) ; `cutout edge <pixels>` ; `cutout off|on`.
- `ArcadeWorld2D.debugDraw` : contour de la boîte de chaque zone d'une grille découpée du monde (les boîtes des cases rognées sont déjà dessinées).
- Tests : `CutoutCommandsTest`.

### 9. Démo et exemple du manuel
- Voir « Démo ». Vérification en jeu (prévenir l'utilisateur) : `python tools/scenario.py "scene Lighting2D" wait-loaded "?cutout" "?physics" "?light" "leakcheck Lighting2D"`, puis déplacer la zone et relire `?cutout` ; une capture cadrée sur le mur creux (`screenshot --rect`) si le rendu ne peut pas être vérifié autrement.

### 10. Documents
- Voir « Documents à mettre à jour à la fin ». Suite complète (`mvn -o -q test`), `python tools/coverage.py` (plancher relevé), `python tools/manual.py build`, `python tools/install.py` (Historia doit voir le moteur).

## Démo
- Scène `Lighting2D` (groupe « 2D lighting »), nouvelle zone `cutout` (`DemoZones.place`, déclarée dans `DemoScenes` par `.zone("cutout", …)`, 100 caractères au plus) : carte Tiled avec un calque de sol et de vrais murs, un calque `HollowWalls` (solide, opaque, dessiné hors de la zone), un calque `Bridge` (solide et dessiné dans la zone seulement), une torche à ombres derrière un mur creux ; un petit monde arcade (grille empilée) avec un acteur déplacé au clavier (hauteur de marche = réglable `demo:cutout.stepHeight`) ; un cercle porté par une entité (`Cutout2DComponent`) déplacée à la souris ou au clavier ; touches pour changer le rayon, la bande tramée, passer en rectangle. Aide `DemoHelp` (touches, commandes `cutout`, `physics`, `light show occlusion`). Les touches de la caméra libre (`DemoCamera.free`) et Page Down/Up/F1 restent libres.
- Logique sans GL de la zone dans une classe de `mightylibdemo/scenes` testée (`CutoutRoomTest` : l'acteur traverse le mur creux quand le cercle le couvre, est arrêté sinon, marche sur le pont dans le cercle, monte l'escalier du bord).
- Exemple testé du manuel : `HollowWall` dans `manual/examples` (ensemble, grille empilée, grille d'occultants découpée, calque dessiné en `OUTSIDE`), avec son test. La page du manuel reste à l'objectif « Démo et manuel ».

## Documents à mettre à jour à la fin
- `docs/architecture/physique-arcade.md` : zones de découpe (`physics/cutout`), `CutoutArcadeGrid`, `StackedArcadeGrid`, hauteur de marche, coût mesuré, tests.
- `docs/architecture/eclairage-2d.md` : `CutoutOccluderGrid`. Nouveau fichier `docs/architecture/decoupe-2d.md` (image de découpe, lecture par les dessins, GLSL, commande, démo) et sa ligne dans `docs/architecture/index.md` ; `docs/architecture/rendu-lot-2d.md` (unité réservée, liaison de l'image) ; `docs/architecture/entites.md` et `scripts-entites.md` (`Cutout2DComponent`, déclarable `cutout`) ; `docs/architecture/demo.md` (zone `cutout`) ; `docs/architecture/api-publique.md` si la liste des packages y figure.
- `docs/debug-tools.md` : commande `cutout`, description de la grille dans `physics`.
- `docs/decisions.md` : sections « Physique arcade » et « Éclairage 2D » (une règle de pixel et des suites par rangée ; décorateurs de grille plutôt que requête par pixel ; image de découpe plutôt qu'uniforms ; bande vers l'intérieur ; hauteur de marche par corps ; corps solides non découpés).
- `docs/limites.md` : ce que le point laisse (liste de « Hors périmètre ») ; dans « Physique arcade », retirer « pentes (option) » si la hauteur de marche le couvre, sinon le préciser.
- `docs/tests.md` : les nouveaux tests, par système. `tools/coverage_floor.json` relevé.
- `docs/current.md` : puce « Zone de découpe partagée » supprimée ; « Grille qui change sous un corps » précisée (un corps pris dans une case rognée qui revient sort librement des boîtes qu'il chevauche, mais bute sur celles où il entre) ; « Démo et manuel » réduite à ce qui reste (carte de plusieurs écrans et coût mesuré, page du manuel, Historia branchée).
- `licence.md` : rien (aucune dépendance ni ressource tierce ; carte et tuiles de la démo faites pour elle).
- Historia, `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md`, section du sujet, marqué « (moteur, branche `feature/cutout-zone`) » : calque `HollowWalls` = grille empilée + `CutoutArcadeGrid`, `CutoutOccluderGrid`, calque dessiné en `OUTSIDE` ; déclarable `cutout` sur la Pierre ; l'escalade et les scripts lisent la solidité par `fits`, pas par tuile ; hauteur de marche du joueur ; appeler le pas de la physique avant la mise à jour des entités. `docs/manques-moteur.md` du jeu : vide, rien à retirer.
- Supprimer ce plan (à la discussion B).

## Hors périmètre
Noté dans `docs/limites.md` sauf mention.
- Zone polygonale ou tournée (plusieurs suites par rangée, rétrécissement) : forme d'un jeu par `ICutoutShape2D` si elle reste convexe par rangée.
- Corps pris dans un mur qui revient (événement, place libre la plus proche) : objectif « Grille qui change sous un corps » de `docs/current.md`.
- Requêtes par rayon : absentes ; quand elles arrivent, elles lisent les boîtes de la grille, donc la découpe.
- Un seul ensemble de zones dessiné par vue ; `WindowView` sans image de découpe (comme l'éclairage).
- `ONE_WAY` d'une couche caché par une case `SOLID` à boîtes d'une autre dans une grille empilée.
- Trame ancrée aux pixels du monde de l'ensemble : PPU de l'ensemble différent de celui de la caméra non garanti au pixel.
- Hauteur de marche sur l'axe X seulement (gravité vers le bas) ; pas de correction de coin au plafond.
- Shader 2D d'un jeu : découpé seulement s'il inclut `utils/cutout2D.glsl`.
- Page du manuel, carte de plusieurs écrans et coût mesuré : objectif « Démo et manuel » de `docs/current.md`.

## Questions restantes
Aucune. Si la valeur de shader du matériau ne suffit pas à porter le mode de lecture (étape 6), s'arrêter et demander avant de toucher aux bits de `BatchStateTable`.

## Modèles recommandés
- Discussion A, étapes 1 à 6 : **Fable 5.2, effort `high`** (règle de pixel durable, logique délicate du solveur, shaders et lot).
- Discussion A, étapes 7 à 10 : **Opus 5.5, effort `medium`** (composant et déclarable sur un modèle existant, commande, démo, docs).
- Discussion B (`/pr-ml`) : **Fable 5.2, effort `high`** (gros diff sur trois systèmes, à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/zone-de-decoupe.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change (avant l'étape 7).
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/cutout-zone`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Lighting2D`, zone `cutout` : le mur creux disparaît aux mêmes pixels au dessin, dans les ombres (`light show occlusion`) et pour l'acteur ; la torche derrière le mur éclaire quand le cercle l'ouvre ; le pont n'existe que dans le cercle ; l'acteur monte et descend le bord en escalier sans sautiller ; bande tramée sans glissement quand la caméra bouge ; rectangle ; `cutout show`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/cutout-zone`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
Étapes 1 à 10, un commit par étape (plus le plan et les docs) : `physics/cutout` (formes, zone, ensemble, `ECutoutSide`, `internal/CutoutCarver`), `CutoutArcadeGrid` et `StackedArcadeGrid` décrites par `physics`, hauteur de marche (`ArcadeBody.setStepHeight`, champ `stepHeight` du déclarable `body`), `CutoutOccluderGrid`, image de découpe (`Cutout2D`, `Scene.enableCutout2D`, `CutoutRuns`), lecture par les shaders 2D (`utils/cutout2D.glsl` dans les 16 shaders de fragment 2D, `Material.setCutout`, `Renderer.setCutout`, renderers de tuiles), `Cutout2DComponent`, `EntityWorld.setCutouts`, composant et déclarable Lua `cutout`, commande `cutout` et boîtes des zones dans `debugDraw`, zone `cutout` de `Lighting2D` (carte `cutoutRoom.tmj`, `scenes/lighting/CutoutRoom`), exemple `HollowWall`, documents.

### Écarts au plan et raisons
- `CutoutSet2D.version()` en plus : le mémo de case des grilles découpées est refait quand une zone change entre `cell` et `boxCount`/`box` (lecteur qui n'appelle pas `cell` d'abord).
- `IBatchMaterial.apply` prend l'image de découpe de la vue (`IViewCutout`) à côté de l'éclairage ; `CUTOUT_MODE` ajouté aux valeurs gérées par le lot (`Renderer.BATCH_HANDLED_VALUES`) : sans lui, tout renderer 2D était dessiné seul. Aucun bit de `BatchStateTable` (la question restante ne s'est pas posée).
- `SlicedTileMapRenderer` : `setCutout(côté)`, `setCutout(tranche, côté)` (`null` = jamais coupée) et `resetCutout(tranche)`, au lieu d'un `null` qui voudrait dire « comme les autres » (`null` est un côté valable).
- `CutoutReadGLTest` dessine les cases et boîtes d'une grille par des rectangles (`colorShape2D`, en lot et seuls) au lieu d'un calque de tuiles : les mêmes shaders et le même chemin du lot, sans carte ni jeu de tuiles dans le kit. La zone de la démo, elle, dessine les calques d'une carte Tiled (vérifié en jeu).
- Réglable nommé `demo:cutout.step_height` (convention des autres noms) au lieu de `demo:cutout.stepHeight` ; `CutoutRoom.input` prend la hauteur de marche en argument (un réglable ne se change pas sans moteur dans les tests).
- `Cutout2DComponent(rayon)` : le constructeur prend le rayon (cercle de 1 unité par le déclarable sans champ) ; décalage par défaut : milieu du corps (de l'entité sans corps).
- Démo : la zone est portée par l'acteur (pierre portée) ou posée comme pierre (P, clic gauche) ; touches H, J (marche), U (saut), P, R (rayon), C (forme), Y (bande).

### Vérifié et comment
- Suite complète `mvn -o -q test` : verte (code de l'étape 9). Tests ajoutés : voir `docs/tests.md` (zones de découpe, découpe 2D).
- Mêmes pixels : `CutoutArcadeGridTest` (fits et déplacements contre la règle pixel par pixel), `CutoutOccluderGridTest`, `Lighting2DCutoutGLTest` (image d'occultation), `Cutout2DGLTest` (image de découpe, zoom 2), `CutoutReadGLTest` (dessin relu = collisions, `OUTSIDE` et `INSIDE`, en lot et seul).
- En jeu (`tools/scenario.py`, zone `cutout`) : la zone suit le pixel du corps de l'acteur (`?cutout`, `?physics bodies`), l'acteur traverse le mur creux en portant le cercle, tombe dans le trou du pont quand la pierre est posée, forme et rayon changés, bande de 2 pixels ; `leakcheck Lighting2D` sans fuite, aucune ERROR ni WARNING.
- Coût : grille à murs creux environ 1,1 fois le pas sans zone (`ArcadeScaleTest`).

### À vérifier à la main (scène `Lighting2D`, zone `cutout` : `zone cutout`)
- Le mur creux disparaît aux mêmes pixels au dessin, dans les ombres (`light show occlusion`) et pour l'acteur (H, J) ; la torche derrière le mur éclaire de l'autre côté quand le cercle l'ouvre.
- Le pont n'existe que dans le cercle (P pose la pierre : l'acteur tombe dans le trou ; clic gauche pour déplacer la pierre sur le pont).
- L'acteur monte et descend le bord en escalier sans sautiller (pierre posée au pied du mur, réglable `demo:cutout.step_height`).
- Bande tramée (Y) sans glissement quand la caméra bouge ou zoome ; rectangle (C), rayon (R) ; `cutout show` (cyan translucide sur les zones).

