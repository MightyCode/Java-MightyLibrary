# Plan — Affichage au pixel près et unités du jeu dans la caméra 2D

**Statut : validé** (2026-12-08). Objectif « Affichage au pixel près » de `docs/current.md` ; la caméra qui suit aura son propre plan.

Décisions prises :
- Périmètre : agrandissement entier, bandes, souris, unités du jeu dans `Camera2D` et taille des images ; pas la caméra qui suit.
- Réglage d'agrandissement **par fenêtre** (`WindowConfig`, défaut du projet dans `EngineConfig`, changeable en jeu par `WindowContext`).
- Modes `EScaleMode { FIT, INTEGER }` ; `FIT` (l'actuel) par défaut ; `INTEGER` dans une fenêtre plus petite que la taille virtuelle → repli sur `FIT`.
- Filtrage de la surface virtuelle qui suit le mode (`INTEGER` → plus proche voisin, `FIT` → linéaire), sauf surface fournie par la scène.
- Bandes effacées à chaque frame, noires par défaut, couleur réglable.
- PPU (pixels virtuels par unité) du projet dans `EngineConfig` (défaut 1) : caméra du monde de chaque vue, taille des images (divisée par le PPU de la caméra du renderer), défaut des `ArcadeWorld2D`.
- Caméra d'écran `screenCamera2D()` par vue (PPU 1, jamais déplacée ni zoomée) : GUI, textes fixes, debug en espace écran.
- Textes et SVG : tailles en unités de leur caméra, non converties.
- Arrondi de la caméra au pixel virtuel : `AUTO` par défaut = actif quand sa fenêtre est en `INTEGER`.
- Souris : coordonnées non bornées dans les bandes + `MouseManager.isInView()`.
- Dessins de debug dessinés à la résolution de la fenêtre, après la passe finale.
- Démo : scène `PixelPerfect2D` qui ouvre une sous-fenêtre 480 × 270 ; `ArcadePhysics2D` passe au PPU 16.

## Pour démarrer
- Lire : `docs/current.md` (objectif « Affichage au pixel près »), `docs/later.md` (« Unité du monde », « Tailles automatiques », « Physique arcade : suites »), `docs/architecture.md` (Affichage, Sous-fenêtres, Couleurs et gamma / passe finale, Lot de dessins 2D, Dessins de debug, Focus, Caméra 2D pilotée, physique arcade « Unités »), `docs/debug-tools.md` (commande `window`, `camera`, `input`, références d'images).
- Branche de sujet depuis `dev` : `feature/affichage-pixel-pres`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Taille virtuelle par fenêtre** : `WindowConfig.setVirtualSize`, `EngineConfig.setVirtualSize` (fenêtre principale), `WindowInfo.getVirtualSizeRef()`/`getRatio()`/`getVirtualRatio()` ; `Window.setVirtualSize` existe mais le framebuffer de chaque vue est créé à son `launch` avec la taille de ce moment.
- **Surface virtuelle** : `Scene.createVirtualSceneBindable()` (`scenes/Scene.java` ~295) et `WindowView.createVirtualSceneBindable()` (`main/WindowView.java` ~181) rendent `new BasicBindableObject().setQualityTexture(REALISTIC_PARAMETERS)` (linéaire) ; `Game3D2D` (démo) redéfinit en `PIXEL_ART_PARAMETERS`. `FrameBuffer` (`graphics/renderer/_2D/FrameBuffer.java` l. 54) force `GL_TEXTURE_MIN_FILTER` linéaire.
- **Passe finale** : `setAndDisplayRealScene()` (Scene ~505, WindowView ~285) : `drawDebug()` (dans la surface virtuelle), `unbindFrameBuff`, `Window.setRealViewport()`, `clearScissor`, `VirtualSceneRenderer.display()` (quad plein écran en NDC, shader `postProcessing`, gamma).
- **Viewport réel** : `Window.setRealViewport()` (`main/Window.java` ~439) garde le rapport avec un facteur libre et centre ; **les bandes ne sont jamais effacées** (rien n'efface le framebuffer par défaut : à confirmer en jeu, contenu indéfini).
- **Souris** : `MouseManager.toVirtual` (`inputs/MouseManager.java` ~230) refait le même calcul à part, avec une comparaison inversée (`<=` contre `>`) : deux sources de vérité.
- **Caméra 2D** : `Camera2D.writeProjection` = `ortho` sur la taille virtuelle (1 unité = 1 pixel virtuel, en dur), `writeView` = translation, zoom, rotation ; `transformPosition(écran → monde)` n'inverse que la vue ; `copy()`. Créées par `Scene` (~235), `WindowView` (~335) et `DebugDraw2D.screenCamera()` (~297, sa propre caméra d'écran). **19 fichiers** (démo, exemples du manuel, bibliothèque) copient `camera2D()` au `launch` pour leur interface fixe (`setReferenceCamera`).
- **Tailles en pixels** : `Shape2DRenderer.setSizePix` (accroche, 82 appels) et `setSizeToTexture` (`graphics/renderer/_2D/shape/Shape2DRenderer.java` ~308) ; `Animation2DRenderer` (taille de frame × `animationScale`) ; `TileMapRenderer`/`LayersTileMapRenderer` (`tileSize` en pixels, `TileEdges`, `TileVisibility.Range`). `SVGRenderer.setSize` et `Text` : non concernés (décision).
- **Physique arcade** : `ArcadeWorld2D.setPixelsPerUnit` (défaut 1, `physics/arcade/ArcadeWorld2D.java` ~86). `ArcadePhysics2D` (démo) zoome sa caméra de 2 × 16 faute de PPU de caméra.
- **Console superposée** : dessinée à la taille réelle de la fenêtre (`Console.displayOverlay`), non concernée.
- **Commande `window`** : `utils/enginecommand/internal/WindowGenCom.java` (`main`, `close`, `mode`, `vsync`).
- **Boucle** : TPS et FPS séparés (`EngineConfig.setFps`/`setTps`, 60/60) ; aucune interpolation entre ticks.
- Tests existants de la zone : `Camera2DTest`, `Camera2DZoomTest`, `CameraVersionTest`, `CameraProjectionTest`, `DebugInfoCamera2DTest`, `MouseRawTest`, `DebugDraw2DTest`/`DebugDraw2DGLTest`, `TileMapRendererTest`, `TileVisibilityTest`, `TileMapBatchGLTest`, `Animation2DBatchGLTest`, `ArcadeWorld2DTest`, `ReferenceImagesGLTest`, `ScreenshotGLTest`, `SceneCaptureGLTest`, `DrawingCaptureGLTest`.

**Ailleurs** : Godot (`stretch mode = viewport`, `scale_mode = integer`, filtre *Nearest* ; bandes noires ; fenêtre plus petite que la base = image coupée), Unity *Pixel Perfect Camera* (*Assets PPU*, résolution de référence, *Upscale Render Texture*, *Crop Frame* = bandes, *Pixel Snapping* qui aligne le dessin sans toucher aux positions). Notre modèle ≈ Godot `viewport + integer` + le PPU de caméra d'Unity ; différence voulue : repli sur `FIT` au lieu de couper l'image.

## Décisions
1. `EScaleMode { FIT, INTEGER }` (package `main`, public) : `WindowConfig.setScaleMode`, `EngineConfig.setScaleMode` (défaut du projet, `FIT`), `WindowContext.setScaleMode` en jeu (appliqué à la frame suivante), lu par `WindowInfo.getScaleMode()`. Par fenêtre, comme la taille virtuelle.
2. **Une seule fonction de placement** (`ViewportFit`, pure, sans GL, package `main/internal`) : (taille de fenêtre, taille virtuelle, mode) → facteur (`float`, entier en `INTEGER`), rectangle de l'image (x, y, largeur, hauteur, en pixels de framebuffer, origine en bas à gauche pour GL, et en haut à gauche pour la souris). `INTEGER` : plus grand entier k ≥ 1 avec k × virtuel ≤ fenêtre sur les deux axes ; k = 0 → calcul `FIT`. Centrage arrondi vers le bas, identique pour le dessin et la souris. Utilisée par `Window.setRealViewport`, `MouseManager.toVirtual`, la passe finale et les dessins de debug ; `WindowInfo` garde le dernier résultat (`getImageRect()`, `getScaleFactor()`) recalculé quand la taille de la fenêtre, la taille virtuelle ou le mode change (taille de framebuffer : HiDPI déjà pris en compte).
3. **Bandes** : le framebuffer par défaut est effacé (couleur de bordure, `GLContext.ClearColorAndDepth` avec scissor désactivé) avant la passe finale, dans les deux modes. `WindowConfig.setBorderColor(Color4f)`, `WindowContext.setBorderColor`, noir par défaut.
4. **Filtrage de la surface** : la base de `createVirtualSceneBindable()` rend `null` → le moteur crée la surface lui-même et règle son filtre selon le mode de la fenêtre (`INTEGER` → `GL_NEAREST`, `FIT` → `GL_LINEAR`, min et mag), réappliqué quand le mode change. Une scène qui redéfinit l'accroche et rend sa surface garde son filtre (`Game3D2D`). `FrameBuffer` ne force plus `MIN_FILTER`.
5. **Souris** : `pos()` reste en coordonnées virtuelles non bornées (négatives ou au-delà de la taille dans les bandes), par `ViewportFit` ; `MouseManager.isInView()` (et sa version brute pour le détenteur du focus) dit si le curseur est sur l'image. Un clic dans les bandes reste un clic.
6. **PPU de caméra** : `Camera2D.setPixelsPerUnit(float > 0)` / `getPixelsPerUnit()` (pixels virtuels par unité, à zoom 1) ; `writeProjection` = `ortho(0, w / ppu, …, h / ppu)` ; le zoom du joueur reste dans la vue, indépendant. `transformPosition` convertit pixels virtuels → unités (projection comprise). `EngineConfig.setPixelsPerUnit` (défaut 1 : rien ne change) donne le PPU de `camera2D()` de chaque `Scene` et `WindowView` à sa création ; `copy()` le copie.
7. **Caméra d'écran** : `screenCamera2D()` sur `Scene` et `WindowView` (et `IView` si utile) : créée par le moteur avec la vue, PPU 1, origine en haut à gauche comme `camera2D()` au départ, jamais déplacée ni zoomée par le moteur, taille virtuelle de la fenêtre. Référence de `EDebugSpace.SCREEN` (remplace la caméra privée de `DebugDraw2D`) et caméra à donner à la GUI et aux textes fixes. Les 19 copies de `camera2D()` prises pour l'interface passent à `screenCamera2D()` ; la règle de `CLAUDE.md` (« copie de `camera2D()` prise au `launch` ») change.
8. **Arrondi au pixel** : `EPixelSnap { AUTO, ON, OFF }`, `Camera2D.setPixelSnap`, défaut `AUTO` = actif quand la fenêtre de la caméra est en `INTEGER`. Actif : `writeView` arrondit la translation au pixel virtuel, pas = 1 / (ppu × zoom) unité par axe ; la position gardée (`getCamPosRef`) reste sous-pixel ; la rotation n'est pas arrondie. Le mode `AUTO` lit `WindowInfo.getScaleMode()` à chaque `updateView` ; un changement de mode de la fenêtre doit marquer la vue des caméras (version) : à faire par le chemin le plus simple (la caméra compare le mode lu au dernier écrit).
9. **Images** : les tailles données en pixels d'image sont divisées par le PPU de la **caméra du renderer** (sa caméra de référence, sinon `camera2D()` de sa vue) au moment du calcul : `setSizePix`, `setSizeToTexture`, frames de `Animation2DRenderer`, tuiles de `TileMapRenderer`/`LayersTileMapRenderer` (bords, visibilité, culling). Ainsi, à zoom 1, un pixel d'image = un pixel virtuel sous toute caméra, GUI comprise (caméra d'écran à PPU 1). `setSizePix`/`setSizeToTexture` convertissent à l'appel (changer ensuite le PPU de la caméra ne redimensionne pas : Javadoc) ; tuiles et animations relisent le PPU à chaque calcul. Le PPU par texture (`textures.json`, tilesets) reste dans `later.md`.
10. **Textes et SVG** : tailles en unités de leur caméra, non converties (police 0,5 dans un monde à 16 PPU = 8 px). Noté dans `later.md` avec le PPU par texture.
11. **Physique** : un nouveau `ArcadeWorld2D` prend `EngineConfig.getPixelsPerUnit()` du moteur courant (1 sans moteur) ; `setPixelsPerUnit` reste par monde.
12. **Dessins de debug à la résolution de la fenêtre** : dessinés après la passe finale, dans le framebuffer par défaut, viewport = rectangle de l'image (`ViewportFit`), mêmes matrices de caméra (monde : caméra donnée ; écran : `screenCamera2D()`), en gamma (la fenêtre n'est pas sRGB), scissor désactivé. Épaisseurs et tailles de texte en **pixels de fenêtre** (lisibles quel que soit l'agrandissement) ; le calcul « unités par pixel » utilise la taille du rectangle de l'image, pas la taille virtuelle. Captures de la fenêtre (`SceneRunner.capture`, `screenshot`) : debug compris ; `captureDrawing` : sans debug (inchangé).
13. Commande `window` : `window scale <fit|integer> [fenêtre]`, `window border <couleur> [fenêtre]` ; `?window` (ou l'info existante de la fenêtre) donne `scaleMode`, `scaleFactor`, `imageRect`, `borderColor`. Commande `camera` / `DebugInfoCamera2D` : `ppu`, `pixelSnap` (résolu).

## Étapes
Chaque étape compile, passe `mvn -o -q test` et se vérifie en jeu ; 2 et 3 peuvent être fusionnées seules.

1. **Plan** : commit de ce fichier tel quel.
2. **Placement de l'image, bandes, filtrage, souris** (décisions 1–5, 13 partie `window`) : `main/EScaleMode`, `main/internal/ViewportFit`, `WindowConfig`/`EngineConfig`/`WindowContext`/`WindowInfo`, `Window.setRealViewport`, `MouseManager.toVirtual` + `isInView`, effacement des bandes dans `setAndDisplayRealScene` (Scene et WindowView), surface créée par le moteur et filtre par mode (`VirtualSceneRenderer`/`FrameBuffer`, accroche `createVirtualSceneBindable` qui rend `null` par défaut), `WindowGenCom`. `PublicFieldsTest`/`ApiStatusTest`/`KitApiTest` à jour si besoin.
   - Tests sans GL : `ViewportFitTest` (FIT plus large et plus haute, INTEGER exact, reste impair centré, fenêtre plus petite → FIT, fenêtre = virtuelle → facteur 1 sans bande, HiDPI = taille de framebuffer), conversion de la souris (`MouseRawTest` ou nouveau `MouseViewportTest` : coin de l'image = 0, bandes = hors bornes, `isInView`, aller-retour avec le rectangle de dessin), `WindowGenCom` (syntaxe, mode appliqué).
   - Test GL du kit (`ScaleModeGLTest`) : fenêtre cachée 1000 × 600, virtuelle 480 × 270, `INTEGER` → capture : bandes de la couleur de bordure, image 960 × 540 centrée, un motif d'un pixel virtuel = bloc 2 × 2 exact ; `FIT` → image 1000 × 562 centrée (bandes en haut et en bas), pas de bloc exact attendu ; changement de mode en jeu pris à la frame suivante.
   - Vérification : `python tools/scenario.py "window scale integer" "?window" …` sur une scène de la démo, fenêtre redimensionnée ; références d'images inchangées (fenêtres de test = taille virtuelle).
3. **PPU de caméra, caméra d'écran, arrondi** (décisions 6–8, 11, 13 partie `camera`) : `Camera2D` (PPU, `EPixelSnap`, projection, `transformPosition`, `copy`), `EngineConfig.setPixelsPerUnit`, `camera2D()`/`screenCamera2D()` de `Scene`/`WindowView`, `DebugDraw2D` sur `screenCamera2D()`, défaut de `ArcadeWorld2D`, `DebugInfoCamera2D`.
   - Tests sans GL : `Camera2DTest` (écran → monde avec PPU, zoom et rotation ; PPU indépendant du zoom ; copie), `Camera2DPixelSnapTest` (arrondi au pas 1/(ppu × zoom), position gardée sous-pixel, `AUTO` suit le mode de la fenêtre, `OFF`, rotation non arrondie), `CameraVersionTest` (nouveaux setters marquent leur matrice, changement de mode vu par `AUTO`), `CameraProjectionTest`, `DebugInfoCamera2DTest`, `ArcadeWorldsTest` (défaut du projet, 1 sans moteur), `HeadlessEngineTest` (PPU de la configuration donné aux caméras).
4. **Images en pixels divisées par le PPU de la caméra** (décision 9) : `Shape2DRenderer.setSizePix`/`setSizeToTexture`, `Animation2DRenderer`, `TileMapRenderer`, `LayersTileMapRenderer`, `TileVisibility`/culling de vue si concerné.
   - Tests sans GL : `TileMapRendererTest` (bords des tuiles à PPU 16 pour chaque référence), `TileVisibilityTest` (plage à PPU 16), taille d'un `Shape2DRenderer` sous une caméra à PPU 16.
   - Tests GL du kit : `TileMapBatchGLTest` (carte sous caméra à PPU 16 et zoom 1/16… ou plus simple : carte à PPU 16 sous caméra PPU 16 = carte à PPU 1 sous caméra PPU 1, au pixel près), `Animation2DBatchGLTest` (frame à PPU 16 = à PPU 1).
5. **Migration vers `screenCamera2D()`** (décision 7) : les 19 copies de `camera2D()` pour l'interface (démo, `manual/examples`, bibliothèque : `graphics/gui`, `graphics/debug`), `DemoCamera` si concerné. Mécanique ; aucun changement visible (références d'images identiques).
6. **Dessins de debug à la résolution de la fenêtre** (décision 12) : `Scene`/`WindowView.drawDebug` après `VirtualSceneRenderer.display()`, `DebugDraw2D` (viewport de l'image, gamma, épaisseurs et textes en pixels de fenêtre).
   - Tests : `DebugDraw2DTest` (unités par pixel tirées du rectangle de l'image), `DebugDraw2DGLTest` (capture de la fenêtre agrandie ×2 en `INTEGER` : trait d'un pixel de fenêtre, texte à sa taille en pixels de fenêtre ; chaque mode du lot). Références de `DebugDrawing2D` si elle est une scène `Reference*` : régénérer les deux séries (`tools/references.py`).
7. **Démo** : voir « Démo » ; `DemoScenes` + description, test de fumée, vérifications en jeu.
8. **Docs** (liste plus bas). Ne pas supprimer ce plan.

## Démo
- **`PixelPerfect2D`** (nouvelle scène, `DemoScenes`) : la fenêtre principale montre l'aide (texte sur `screenCamera2D()`) ; la scène ouvre une sous-fenêtre redimensionnable 1280 × 720, virtuelle 480 × 270, `INTEGER`, PPU 16, `WindowView` : carte de tuiles 16 × 16, sprite qui avance lentement au sous-pixel (arrondi au dessin), caméra qui avance lentement (arrondi `AUTO` visible), curseur en unités affiché, rectangle de debug autour du sprite (trait fin à la résolution de la fenêtre). Touches dans la sous-fenêtre : `M` bascule `FIT`/`INTEGER`, `P` bascule l'arrondi `AUTO`/`OFF`, `B` couleur des bandes. Caméra de la sous-fenêtre pilotée par `DemoCamera.free` (règle de la démo). Ressources : tuiles et sprite existants de la démo (`pixelart`), rien de nouveau si possible (sinon `licence.md`).
- **`ArcadePhysics2D`** : caméra au PPU 16 (`setPixelsPerUnit(16)`, zoom 2), sans le contournement du zoom 2 × 16 ; ses dessins de corps en unités (`pixelX() / 16f` inchangé) ; son HUD sur `screenCamera2D()`. Mettre à jour son commentaire de classe.
- Vérifications : `python tools/scenario.py "scene PixelPerfect2D" wait-loaded "?window" "?camera" "input key hold D" "input scroll 3"` ; `leakcheck PixelPerfect2D` ; `scene ArcadePhysics2D` sans ERROR.

## Documents à mettre à jour à la fin
- `architecture.md` : Affichage (mode d'agrandissement, `ViewportFit`, bandes, filtrage), Sous-fenêtres (`WindowConfig.setScaleMode`/`setBorderColor`), passe finale (effacement des bandes, debug après), Dessins de debug (résolution de la fenêtre, pixels de fenêtre), Focus/souris (`isInView`), Caméra 2D (PPU, `EPixelSnap`, `screenCamera2D()`), physique arcade « Unités » (la caméra convertit désormais ; défaut du projet), règle « Caméra 2D pilotée » (HUD sur `screenCamera2D()`), API publique si une liste l'exige.
- `debug-tools.md` : `window scale`, `window border`, champs de `?window` et de `?camera`.
- `decisions.md` : agrandissement par fenêtre avec repli `FIT` (pas d'image coupée) ; tailles d'images divisées par le PPU de la caméra du renderer (et pourquoi : GUI à PPU 1) ; textes et SVG non convertis ; debug à la résolution de la fenêtre.
- `later.md` : « Unité du monde » réduite à son reste (PPU par texture et tileset, conversion des textes et SVG, mètres des corps rigides) ; « Tailles automatiques » inchangé ; physique arcade « rendu entre deux ticks » : renvoyé au plan de la caméra qui suit.
- `current.md` : supprimer l'objectif « Affichage au pixel près » (ses sous-points compris) ; garder la caméra qui suit, le projet du jeu, le manuel (ajouter « affichage au pixel près » s'il n'y est plus) et `PhysicsCratesScene`.
- `CLAUDE.md` : tests couverts (`ViewportFitTest`, souris, `Camera2DPixelSnapTest`, `ScaleModeGLTest`, compléments de `Camera2DTest`, `TileMapRendererTest`, `DebugDraw2DGLTest`…) ; règle de la démo : interface fixe sur `screenCamera2D()` au lieu d'une copie de `camera2D()`.
- Supprimer ce plan (discussion B, `/pr-ml`).

## Hors périmètre
- Caméra qui suit une cible (plan suivant, `current.md`) ; interpolation entre deux ticks (`later.md`, physique arcade : à décider dans ce plan-là).
- PPU par texture et par tileset, conversion des textes et des SVG (`later.md`, « Unité du monde »).
- Taille virtuelle par scène (la taille reste une propriété de la fenêtre).
- Arrondi des sommets dans les shaders (à la Godot *snap vertices*) : seulement si l'arrondi de la caméra ne suffit pas (à noter dans `later.md` si constaté).
- Pages du manuel : objectif « Manuel » de `current.md`.

## Questions restantes
- Aucune. (Si l'arrondi `AUTO` demande que la caméra connaisse sa fenêtre autrement que par `WindowInfo`, choisir le chemin le plus simple et le noter dans le Bilan.)

## Modèles recommandés
- Discussion A, étapes 1–4 et 6 : **Claude Opus 5.5, effort `high`** (modèle durable de placement, caméra et PPU, ordre de dessin du debug, beaucoup de code partagé).
- Discussion A, étapes 5, 7 et 8 : **Claude Sonnet 5.5, effort `medium`** (migration mécanique, scène de démo, docs).
- Discussion B (`/pr-ml`) : **Claude Opus 5.5, effort `high`** (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/affichage-pixel-pres.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/affichage-pixel-pres`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`PixelPerfect2D` : redimensionner la sous-fenêtre, `M`, `P`, `B`, plein écran ; `ArcadePhysics2D` au PPU 16 ; `DebugDrawing2D` lisible ; une scène GUI (`GUIWidgetsScene`) inchangée). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/affichage-pixel-pres`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait (un commit par étape)
1. Plan commité tel quel.
2. `EScaleMode`, `ViewportFit` (`main/internal`), rectangle de l'image gardé par `WindowInfo` (`getScaleFactor`, `isIntegerScaled`, `getImageRect`, `windowToVirtual`, `isOnImage`), `WindowConfig`/`EngineConfig`/`WindowContext.setScaleMode`, `setBorderColor`, bandes effacées par `Window.beginFinalPass()`, surface créée par le moteur (`createVirtualSceneBindable` rend `null`) filtrée selon le mode, `FrameBuffer.setFilter`, souris par `WindowInfo` + `isInView`/`isRawInView`, `window scale`, `window border`, champs de `?window`.
3. `Camera2D.setPixelsPerUnit`, `EPixelSnap`, `EngineConfig.setPixelsPerUnit`, `screenCamera2D()` (`IView`, `Scene`, `WindowView`), `DebugDraw2D` sur la caméra d'écran, PPU par défaut d'`ArcadeWorld2D`, `ppu`/`pixelSnap`/`pixelSnapped` dans `camera` et `DebugInfoCamera2D`.
4. Tailles en pixels d'image divisées par le PPU de la caméra du renderer (`Renderer.getCamera`, `cameraPixelsPerUnit`, `setModelUnit`) : `setSizePix`, `setSizeToTexture`, `Animation2DRenderer`, `TileMapRenderer`.
5. Les 19 copies de `camera2D()` pour l'interface de la démo passent à `screenCamera2D()`.
6. Dessins de debug après la passe finale, à la résolution de la fenêtre (viewport de l'image, `GAMMA`, traits et textes en pixels de fenêtre).
7. `PixelPerfect2D` (dans `DemoScenes`), `ArcadePhysics2D` au PPU 16 (zoom 2), `DemoCamera.free(WindowView)`.
8. Docs : `architecture.md`, `debug-tools.md`, `decisions.md`, `later.md`, `current.md`, `CLAUDE.md`.

### Écarts au plan, et pourquoi
- Tuiles : le maillage de `TileMapRenderer` reste en pixels, mis à l'échelle par le modèle (`setModelUnit`) relu à chaque `update`/`display` ; bords, visibilité et culling ne changent donc pas : pas de complément à `TileMapRendererTest`/`TileVisibilityTest`, couvert par `TileMapBatchGLTest` (carte sous une caméra à PPU 16 = même image).
- `Shape2DRenderer` sous PPU 16 : couvert par le test GL du kit `PixelsPerUnitGLTest` plutôt qu'un test sans GL (la taille passe par le renderer et sa vue).
- `DebugDraw2DTest` n'a pas de test « unités par pixel » : la taille d'un pixel est tirée du viewport GL au dessin ; couvert par `ScaleModeGLTest.theDebugDrawingsAreDrawnAtTheResolutionOfTheWindow`.
- Les textes de debug en espace `WORLD` sont aussi en pixels de fenêtre (comme les épaisseurs), pour rester lisibles à tout agrandissement.
- `HeadlessEngineTest` non complété : le PPU du projet est vérifié par `ArcadeWorldsTest` et `Camera2DTest`.
- Corrections trouvées en route : `Camera2D.moveXinZoom`/`moveYinZoom` divisent aussi par le PPU (le glisser suivait la souris de travers à PPU 16) ; `DemoCamera` passe la taille virtuelle (et non la taille de la fenêtre) au zoom à la molette, faux dès que les deux diffèrent ; Javadoc de `FreeCamera2DComponent` corrigée en conséquence.
- Arrondi `AUTO` : la caméra relit le mode sur son `WindowInfo` et `getView()` réécrit la vue si l'arrondi a changé (pas de version sur la fenêtre).
- Relevé, non corrigé (`later.md`, bugs) : la commande `camera` ne voit pas les caméras d'une `WindowView`.

### Vérifié
- `mvn -o -q test` vert à chaque étape (suite complète, GL compris).
- En jeu (`scenario.py`) : `?window` et `window scale`/`window border` (PixelPerfect2D : ×2 entier, image 960 × 540 en (160, 90) dans 1280 × 720 ; `fit` : ×2,667 plein cadre) ; `?camera` (`ppu`, `pixelSnapped`) ; `DebugDrawing2D` lisible ; `ArcadePhysics2D` au PPU 16 : corps, caisses et dessins physiques à leur place, aucune ERROR ; `leakcheck PixelPerfect2D` : aucune fuite, 0 ERROR, 0 WARNING.

### À vérifier à la main
- `PixelPerfect2D` : redimensionner la sous-fenêtre « Pixel perfect » (facteur entier qui change par paliers, bandes) ; `M` (fit / integer : image floue puis nette), `P` (arrondi auto / off : la carte glisse au sous-pixel puis par pixels entiers), `B` (couleur des bandes) ; plein écran (`window "Pixel perfect"` puis `window mode borderless`) ; Z Q S D, clic droit glissé, molette (zoom autour de la souris) ; curseur en unités et « (borders) » dans les bandes.
- `ArcadePhysics2D` : jouer quelques secondes, mouvements et dessins de la physique cohérents au PPU 16.
- `DebugDrawing2D` : traits fins et textes lisibles en agrandissant la fenêtre.
- `GUIWidgetsScene` : inchangée (tailles, clics des widgets).
