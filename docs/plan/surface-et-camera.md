# Surface et caméra (défilement au pixel d'écran, objectif 1)

**Statut : validé.** Premier objectif de `docs/current.md` (« Défilement au pixel d'écran sous `INTEGER` »).

Décisions prises : réglage par fenêtre `ESurfaceResolution` (`VIRTUAL` par défaut, `WINDOW`), agissant en `INTEGER` seulement ; le pixel virtuel reste l'unité de toute l'API ; dessins tournés, lissés et vectoriels plus fins acceptés ; textures au filtre linéaire : documenté, sans avertissement ; image de lumière en pixels virtuels (calage fin à l'objectif 2).

## Pour démarrer
- Lire : `docs/current.md` ; `docs/architecture/camera-2d.md` (« Unités de la caméra 2D », « Caméra 2D qui suit ») ; `docs/architecture/contextes-fenetres.md` (« Agrandissement de l'image ») ; `docs/decisions.md` (« Agrandissement par fenêtre », « Arrondi au pixel dans la vue ») ; points 7, 14 et 16 de `docs/bonnes-pratiques.md`.
- Branche : `feature/surface-resolution`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py`, en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`. `k` = facteur entier de `INTEGER`.

- **Surface** : `VirtualSceneRenderer` (créé par `Scene.launchByManager` et `WindowView`) fait un `FrameBuffer` à la taille virtuelle, jamais refait (`width` et `height` sont `final`). `setVirtualScene()` le lie et appelle `Window.setVirtualViewport()` ; `Scene.drawScreens` le relie sans l'effacer. Filtre `GL_NEAREST` en `INTEGER`.
- **Ceux qui gardent ce `FrameBuffer`** : `Lighting2D`, `Cutout2D` (chacun fait son image à la taille de la surface, une fois, au constructeur), `ScreenEffects2D` (refait déjà ses surfaces si la taille change), `GlowImage` (texture à la taille de la surface).
- **Rectangle de l'image** : `ViewportFit`, gardé par `WindowInfo` (`getScaleFactor`, `isIntegerScaled`). `scaleMode` va de `EngineConfig` à `WindowConfig` (`null` = projet), `WindowCreationInfo` (par `ContextManager`), `Window`, `WindowInfo` ; en jeu par `WindowContext.setScaleMode` ; commande `window scale` et `?window` (`WindowGenCom`).
- **Pas d'arrondi** 1 / (PPU × zoom), écrit à quatre endroits :
  - `Camera2D.writeView` et `snapToPixel` (lu par `SpriteComponent`, `TilesComponent`, `Light2DComponent`, `Occluder2DComponent`, `AmbientLightZone2DComponent`) ;
  - `graphics/game/SlicePlacement.place` (calques en parallaxe) ;
  - `FollowCamera2DComponent.follow` (`pixelsX`, `pixelsY`, tolérance de `roundedGap`), `isSameGap` ;
  - `RepeatedImageRenderer.DrawnOffset` (décalage arrondi au pixel de l'**image**).
- `Camera2D.getView` ne réécrit la vue que si l'arrondi `AUTO` a changé (`snapWritten`), pas si son pas change.
- **Lectures au pixel de la surface** (`gl_FragCoord`) : `utils/light2D.glsl` (image de lumière, tramage), `utils/cutout2D.glsl`.
- **`setScissor`** de `Scene` et `WindowView` : documenté en pixels virtuels, passé tel quel à GL.
- **Dessins à la taille de la surface par la caméra d'écran** : `Lighting2D.cleared` (`clearRectangle`), `Cutout2D` (vue de debug, `image.getWidth() / PPU`).
- **S'adaptent seuls** (lisent le viewport courant) : `ScreenPixels`, `mlViewportSize` (lissage des formes, SVG), culling (en unités). La souris et `worldToScreen` restent en pixels virtuels.
- **Tests** : `Camera2DPixelSnapTest`, `CameraVersionTest`, `SlicePlacementTest`, `FollowCamera2DComponentTest`, `FollowCamera2DInterpolationTest`, `RepeatedImageRendererTest`, `Scroll2DTest`, `ViewportFitTest`, `WindowImageTest`, `CameraGenComTest` ; kit : `TestCamerasTest`, `ScaleModeGLTest`, `RepeatedImageGLTest`, `TileMapAttributesGLTest`, `Lighting2D*GLTest`, `Cutout2DGLTest`, `CutoutReadGLTest`, `ScreenEffects2DGLTest`.

**Ailleurs** : même modèle que `canvas_items` de Godot et que le mode « Fancy » du mod Motion Smoothing de Celeste, dont les défauts viennent du code qui suppose encore la petite taille ou arrondit lui-même la caméra. D'où deux règles : une seule source pour le pas, une seule pour `k`.

## Décisions
1. **`ESurfaceResolution`** (package `main`) : `VIRTUAL` (défaut, rien ne change), `WINDOW` (la surface a la taille de l'image dans la fenêtre). Même chemin et mêmes règles que `EScaleMode`, effet à la frame suivante.
2. **`WindowInfo.getSurfaceScale()`** (entier) : seule source de `k` ; 1 en `VIRTUAL`, en `FIT` et dans le repli d'une petite fenêtre.
3. **`Camera2D.getSurfacePixelsPerUnitX()` / `Y()`** : PPU × zoom × `k`, publiques, sans allocation ; seule source du pas. `snapToPixel` et `isPixelSnapped` gardent leur sens : le pas suit la surface.
4. **`FrameBuffer` refait en place** (méthode package-private `resize`, mêmes objets GL) : ceux qui en gardent la référence restent valides. Décidé dans `setVirtualScene()` seulement, jamais quand la surface est reliée (son contenu serait perdu). Il suit aussi la taille virtuelle, ce que la surface ne fait pas quand `Window.setVirtualSize` est appelé en jeu.
5. **Viewport = taille du `FrameBuffer`**, pas un second calcul depuis la fenêtre.
6. **Images répétées** : le décalage s'arrondit à 1/`k` de pixel d'image. Les jauges restent au pixel de l'image (aspect).
7. **Découpe** : son image suit la taille de la surface (dessinée en unités du monde : mêmes blocs, bord collé au monde ; un octet par pixel). Définitif.
8. **Lumière** : son image reste à la taille virtuelle, lue à `gl_FragCoord / k`. Juste à un pixel virtuel près pendant un défilement ; le calage est l'objectif 2. Le tramage reste lu au pixel virtuel.
9. **Effets plein écran** : ils marchent, mais leurs tailles comptent en pixels de la surface (flou `k` fois plus court) jusqu'à l'objectif 3. À écrire dans `current.md`, pas dans le manuel.

## Étapes (une par commit)
Chaque étape laisse `VIRTUAL` identique au pixel près.

1. **Le réglage et `k`.** `ESurfaceResolution` (avec `FromText`, comme `EScaleMode`), `EngineConfig`, `WindowConfig`, `WindowCreationInfo`, `ContextManager`, `Window`, `WindowContext`, `WindowInfo` (`getSurfaceResolution`, `getSurfaceScale`). `KitWindowAccess.detached` et une surcharge de `TestCameras.camera2D` avec le facteur et la résolution (fenêtre = taille virtuelle × facteur).
   - Tests : `WindowImageTest` (`k` pour `VIRTUAL`, `WINDOW`, `FIT`, petite fenêtre, taille qui change), défauts d'`EngineConfig` et de `WindowConfig`, `TestCamerasTest`.
2. **Un seul pas, donné par la caméra.** `getSurfacePixelsPerUnitX/Y` ; `writeView`, `snapToPixel`, `SlicePlacement`, `FollowCamera2DComponent`, `RepeatedImageRenderer` le lisent. `getView` réécrit la vue quand le pas écrit diffère du pas actuel (`ON` compris).
   - Suivi : tolérance de `roundedGap` = un pixel du monde, soit `max(1, zoom × k)` pas ; écarts gardés (en pas) remis à zéro quand le pas change. `getPixelGap` et `gapPixels` : dire l'unité dans la Javadoc et dans `debug-tools.md`.
   - Tests, avec `TestCameras`, 480 × 270, PPU 16, `k` = 5 : vue sur des multiples de 1/80 d'unité ; à 9,5 tuiles/s et 60 ticks, la vue avance de 12 ou 13 pixels d'écran par tick (10 ou 15 en `VIRTUAL`) ; à 165 images/s, de 4 ou 5 par image, jamais 0 ; un calque en parallaxe ne recule jamais ; cible collée sans tremblement ; `k` qui change ; zoom 2 et zoom 1,5.
   - Sans surface plus fine, `WINDOW` n'est pas encore juste : étapes 2 et 3 dans la même PR.
3. **La surface.** `FrameBuffer.resize`, `VirtualSceneRenderer` (taille voulue = taille virtuelle × `k`, refaite dans `setVirtualScene()` si elle diffère), viewport depuis la surface (`setVirtualScene`, `drawScreens`), `setScissor` × `k` dans `Scene` et `WindowView`, `GlowImage` refaite si la taille change (elle est attachée au framebuffer de la surface : la détacher avant `resize`, deux tailles attachées ensemble dessineraient dans la plus petite).
   - Tests GL (fenêtre 1000 × 600, `k` = 2, sur le modèle de `ScaleModeGLTest`) : sprite `pixelart` = blocs exacts de 2 × 2 ; caméra avancée d'un demi-pixel virtuel = image décalée d'un pixel de fenêtre ; scissor en pixels virtuels ; fenêtre redimensionnée et mode changé en jeu (`k` 2 → 1 → 2) sans fuite ni erreur GL ; écran empilé (`screens`) sur la scène ; même image qu'en `VIRTUAL` pour une scène à l'arrêt sur la grille.
4. **Point d'arrêt : l'essai.** Pas de commit. En jeu, avec l'utilisateur : `JavaPlatformer2D`, réglage allumé par du code temporaire, plein écran. Si le défilement ou les fonds ne sont pas nettement plus fluides : s'arrêter et discuter avant d'aller plus loin.
5. **Découpe et lumière.** `Cutout2D` : image refaite dans `render()` si la surface a changé de taille (échange de canaux de la texture remis), vue de debug en pixels virtuels. `Lighting2D` : image à la taille virtuelle, suivie si elle change ; nouvel uniform `mlSurfaceScale` envoyé par `ViewLight.send`, lu par `light2D.glsl` (image et tramage) ; `clearRectangle` en pixels virtuels.
   - Tests GL : `Cutout2DGLTest` et `Lighting2DGLTest` complétés en `k` = 2 (zone et lumière au même endroit qu'en `VIRTUAL` à l'arrêt), ombre comprise.
6. **Commandes et démo.** `window surface <virtual|window> [réf]` (même niveau que `window scale`), `?window` : `surfaceResolution`, `surfaceScale`, `surfaceSize` ; `camera` et `DebugInfoCamera2D` : pas de l'arrondi. Démo : voir plus bas.
   - Tests : `CameraGenComTest`, `DemoHeadlessTest` ; la commande `window` n'a pas de test : la vérifier par `scenario.py` (`window surface window`, `?window`).
7. **Documents** (liste plus bas), suite complète, `scenario.py`, `manual.py build`, « Bilan ».

Aucune étape ne se fusionne seule ; la branche entière, oui (réglage éteint par défaut).

## Démo
- `PhysicsCrates2D` (groupe « affichage au pixel », déjà M, N et B) : H (libre dans les deux scènes) bascule `VIRTUAL`/`WINDOW` ; la ligne d'affichage montre `k` et le pas.
- `JavaPlatformer2D` (fonds en parallaxe) : même bascule (H).
- Aucune scène nouvelle : le test d'acceptation est le dernier objectif du point.
- Manuel : `guides/pixel-perfect-display.md`, section « Scrolling by screen pixels » (une ligne de configuration, ce qui devient plus fin, déclarer le pixel art en `"pixelart"`, le jeu qui arrondit lui-même passe par `snapToPixel`), et la commande dans son tableau. Exemple : réglage dans un exemple testé, sans changer `Platformer`. Page française : suivre `docs/manuel.md`.

## Documents à mettre à jour à la fin
- `docs/architecture/camera-2d.md` (pas de l'arrondi, sa source), `contextes-fenetres.md` (réglage, surface refaite, scissor), `decoupe-2d.md`, `eclairage-2d.md`, `kit-de-test.md` (`TestCameras`).
- `docs/debug-tools.md` (`window surface`, `?window`, `camera`).
- `docs/decisions.md` : surface à la taille de l'image plutôt qu'image finale décalée, pixel virtuel = unité, une seule source pour `k` et pour le pas ; compléter « Arrondi au pixel dans la vue ».
- `docs/limites.md`, « Caméra 2D » : « Un pixel de va-et-vient… » réécrite (un pixel d'écran avec `WINDOW`, renvoi à `current.md` retiré) ; ajouter `[3]` rotation en gros pixels (petite surface pour ces dessins) et `[3]` `WINDOW` en `FIT` (textes nets).
- `docs/tests.md` ; plancher de couverture si des tests le relèvent.
- `docs/current.md` : retirer « Surface et caméra », passer (U) à « Lumière en pixels virtuels » ; y écrire ce que laissent les décisions 8 et 9.
- `CLAUDE.md` : rien. Supprimer ce plan (discussion B).

## Hors périmètre
- Calage de la lumière, effets plein écran, test d'acceptation, mesure du coût GPU, note pour Historia et Dualz : objectifs suivants, `docs/current.md`.
- `WINDOW` en `FIT` et rotation en gros pixels : `docs/limites.md`.

## Questions restantes
Aucune. L'étape 4 est une vérification avec l'utilisateur, pas un choix ouvert.

## Modèles recommandés
- Étapes 1 à 5 : **Opus 5.6, effort high** (API publique durable, arrondis délicats, cycle de vie GL).
- Étapes 6 et 7 : **Sonnet 5.6, effort medium** (commandes, démo, docs sur un modèle existant).
- Discussion B : **Opus 5.6, effort high** (gros diff à relire au regard des décisions).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/surface-et-camera.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal, avec les changements non commités de `docs/current.md`, `docs/later.md` et `docs/limites.md` (passage du point dans `current.md`). Dans un worktree, copier les quatre fichiers depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/surface-resolution` (vérifier la branche courante avant chaque commit). Premier commit : ces trois documents ; deuxième : ce plan tel quel.
- Un commit par étape, dans l'ordre (l'étape 4 n'en a pas). À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`JavaPlatformer2D` et `PhysicsCrates2D` : H en courant, en sautant, fenêtre redimensionnée, plein écran, écran à 60 et à 165 Hz ; `Lighting2D` et la découpe avec `window surface window`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/surface-resolution`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Fait par la discussion A, étapes 1 à 7, sur `feature/surface-resolution`.

### Écarts au plan
- **Suivi de caméra** : l'écart gardé est remis à zéro quand `k` change, pas quand le zoom change : un zoom animé aurait changé l'image en `VIRTUAL`.
- **`isSameGap`** : sa tolérance reste en pixels virtuels (imprécision des `float`, qui ne dépend pas de `k`).
- **`VirtualSceneRenderer`** : deux méthodes publiques de plus, `followWindow()` et `boundSurfaceScale()` (appelées depuis d'autres packages). `setScissor` ne multiplie par `k` que lorsque la surface est liée.
- **Images de la lumière et de la découpe** : refaites dans un nouvel objet quand leur taille change ; `getImage()` se rappelle à chaque usage (Javadoc).
- **Tests de l'étape 5** : dans une classe à part, `FineSurfaceLightGLTest`, au lieu de compléter `Cutout2DGLTest` et `Lighting2DGLTest` (il faut une fenêtre plus grande que la taille virtuelle).
- **Commande `window surface`** : couverte aussi par un test GL (`FineSurfaceGLTest`), en plus de `scenario.py`.
- **`?camera`** donne `surfacePixelsPerUnit`, l'inverse du pas (l'arrondi à trois décimales du JSON perdrait 1/80).
- **Page française** : aucune, la page n'est pas traduite (`docs/manuel.md` : français en lot avant une version).
- **Modèle** : étapes 6 et 7 faites sur Opus 5.6, au choix de l'utilisateur.

### Vérifié
- Étape 4 : défilement jugé nettement plus fluide par l'utilisateur dans `JavaPlatformer2D`.
- Sur `cbd42004f` (dernier commit de code) : suite complète avec couverture (`python tools/coverage.py --check`) : 7 699 tests, aucun échec, 34 ignorés, 93,29 % des lignes (plancher 92 %, laissé) ; `python -m unittest discover -s tools/tests` ; `python tools/manual.py build`.
- `scenario.py` sur le même commit : H dans `JavaPlatformer2D` (`k` = 3), course à droite, `Lighting2D` avec ombres et découpe (`k` = 1), `leakcheck` de `PhysicsCrates2D` et de `Lighting2D` sans fuite, aucune erreur ; sur `1da997e7f`, H dans `PhysicsCrates2D` : `k` = 3 en fenêtre, 4 en plein écran, 1 en `FIT`. Deux avertissements sans lien : la sauvegarde locale `java-platformer` est abîmée.
- Lumière et découpe à `k` > 1 : par les tests GL seulement (`FineSurfaceLightGLTest`, `k` = 2).

### À vérifier à la main
- `JavaPlatformer2D` et `PhysicsCrates2D` : H en courant, en sautant, en redimensionnant la fenêtre, en plein écran, sur un écran à 60 et à 165 Hz. Attendu : décor, fonds et personnage glissent ensemble, sans tremblement ; H éteint, l'image d'avant.
- `Lighting2D` (lumière et découpe) : `window scale integer`, `window surface window`, puis `window mode borderless` sur un écran d'au moins 2560 × 1440 (la vue fait 1280 × 720 : `k` reste 1 sur un écran plus petit, `?window` le dit), caméra déplacée : bord coupé collé au décor ; lumière décalée d'un pixel virtuel au plus (objectif suivant).
- Effets plein écran avec `window surface window` : flou et halo `k` fois plus courts, attendu jusqu'à l'objectif « Effets plein écran en pixels virtuels ».
