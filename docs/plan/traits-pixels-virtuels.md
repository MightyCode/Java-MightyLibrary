# Plan — Traits en pixels virtuels sous une surface fine

**Statut : à valider** (décisions D1 à D4 acceptées par l'utilisateur ; D5 à D8 en découlent, à relire).

Objectif (U) de `docs/current.md`, « Traits en pixels virtuels ». `k` = pixels de la surface par pixel virtuel (`WindowInfo.getSurfaceScale()`).

## Pour démarrer
- Lire : `docs/current.md` ; `docs/architecture/contextes-fenetres.md` (« Finesse de la surface ») ; `docs/architecture/rendu-formes-2d.md` ; `docs/architecture/rendu-svg-geometrie.md` ; `docs/architecture/rendu-svg-texture.md` (« Mode texture ») ; `docs/decisions.md` (« Défilement au pixel de la fenêtre ») ; points 7, 14 et 16 de `docs/bonnes-pratiques.md`.
- Branche de sujet, depuis `dev` : `feature/strokes-virtual-pixels`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.
- Recherches avec `git grep` : un `grep -r` à la racine parcourt aussi `.claude/worktrees/`.

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/` (Java) et `mightylib/src/main/resources/assets/mightylib/shaders/` (GLSL).

**Défaut** : un trait en `EStrokeUnit.SCREEN_PIXELS` vaut largeur × taille d'un pixel du viewport. Avec `ESurfaceResolution.WINDOW`, le viewport est `k` fois plus grand : le trait, ses tirets et un trait SVG `non-scaling-stroke` sont `k` fois plus petits.

- **Shaders** : `utils/shape2DVertex.glsl` : `shapeWorldPerPixel` (d'après `mlViewportSize`), `shapeStrokeWidth`, `shapeQuadMargin` ; `utils/stroke2DVertex.glsl` : `strokeVertexWith` ; `2D/svg/` : passe par les mêmes fonctions (`strokeUnit` = 1 pour un trait fixe).
- **Envoi de `mlViewportSize`** : `graphics/renderer/Renderer.applyRenderState`, `graphics/renderer/MaterialBatchPart`, `graphics/renderer/_2D/svg/internal/SVGRasterizer` (lui-même, sans `Renderer`).
- **Viewport** : `graphics/internal/GLContext.setViewport` le retient. Posé pour la scène par `VirtualSceneRenderer` (qui connaît `surfaceScale`), pour la fenêtre par `Window.setViewPort`. Sauvé puis remis, entier par entier, par `Cutout2D.render`, `light/ViewTarget`, `ScreenEffects2D`, `SVGRasterizer` et, dans le kit, `KitGraphicsAccess`.
- **CPU, formes** (`graphics/renderer/_2D/shape`) : `ShapeStroke.worldWidth`/`outerOffset`/`quadMargin`, `StrokeBuild.update` (tirets, contour converti en remplissage), `GeometricShape2DRenderer.strokeReach`, `ShapeCullBounds`, `internal/ScreenPixels.WorldPerPixel`.
- **Culling** (`graphics/renderer/_2D/batch`) : `ViewCullBounds` (`worldPerPixel`, `localPerPixel`, `margin`), rempli par `DrawBatch2D.cullBounds` ; le lot retient la taille du viewport quand il commence (`viewportWidth`, `viewportHeight`).
- **SVG** (`graphics/renderer/_2D/svg/internal`) :
  - `SVGGeometryBuilder` fait dépendre de la largeur en pixels d'un trait fixe : `pixelMargin` (`longestReach`), le rognage (`cropOf`) et, pour un trait fixe **découpé**, la géométrie elle-même (converti en remplissage à sa largeur en pixels du niveau).
  - `SVGGeometryCache` garde les géométries par niveau et par région ; `SVGTextureImage.Key` est la clé des images partagées.
- **Sans rapport avec `k`** : `DebugDraw2D` et la console dessinent dans la fenêtre, après la passe finale ; `mlSurfaceScale` (entier, `utils/lightPixel.glsl`) est la finesse de l'image de lumière **lue**, pas celle de la cible du dessin.
- **Tests existants** : `ShapeStrokeTest`, `StrokeBuildTest`, `ShapeCullBoundsTest`, `SVGGeometryTest`, `SVGGeometryCacheTest`, `SVGInstanceGeometryTest`, `SVGTextureCacheTest`, `SVGImageAimTest` ; à fenêtre : `FineSurfaceGLTest` (aucun trait), `VectorShapeBatchGLTest`, `ViewCullingGLTest`, `SVGRendererGLTest`, `SVGTextureGLTest`, `GLContextTest`.
- **Ailleurs** : la largeur d'un `non-scaling-stroke` ne dépend ni du zoom ni des transformations (https://www.w3.org/TR/SVG2/painting.html). Godot compte sa frange de lissage en unités du jeu, et un rapport ouvert signale des bords flous quand la fenêtre grandit (https://github.com/godotengine/godot/issues/99440) : d'où D2.

## Décisions
- **D1. `k` passe par `GLContext`, avec le viewport** : 1 par défaut, `k` quand la cible est une surface fine, sauvé et remis avec lui. Lu dans la fenêtre, il donnerait des traits `k` fois trop épais dans une image de taille virtuelle (occultation, lumière).
- **D2. Largeur et tirets en pixels virtuels (× `k`), lissage toujours d'un pixel de la surface** ; le retrait d'un demi-pixel d'un contour converti suit le lissage.
- **D3. `EStrokeUnit.SCREEN_PIXELS` devient `VIRTUAL_PIXELS`**, sans alias. Pas d'unité « pixel réel » tant qu'aucun jeu ne la demande.
- **D4. Principe pour les effets plein écran (plan suivant, rien à coder ici)** : `mlTexelSize` vaudra un pixel **virtuel**, pour que les shaders des jeux gardent leur aspect ; une seconde valeur donnera le pixel réel de l'image lue (bornes de `screenIn`, réductions du bloom).
- **D5. Uniform à part, `mlPixelScale` (float)**, et non `mlSurfaceScale` : un même programme lit les deux, et ils diffèrent quand un dessin va dans une image de taille virtuelle. Absent ou 0 dans le shader : 1.
- **D6. Un seul objet sauve et remet le viewport avec son `k`**, utilisé aux cinq endroits listés : une remise entier par entier oublierait `k` en silence.
- **D7. La géométrie SVG reçoit `k` à sa construction** : marge, rognage et trait découpé deviennent justes ensemble, sans séparer la marge du lissage de celle du trait. `k` n'entre dans les clés que pour un fichier qui a un trait fixe ; les autres gardent 1 et restent partagés.
- **D8. Image SVG de taille fixe (`SVGRenderer.setTextureSize`) : `k` = 1.** Elle est étirée avec le dessin : son trait grossit déjà de `k` sur la surface fine.

## Étapes (un commit chacune)
Les étapes 1 et 2 peuvent être fusionnées seules ; 3, 4 et 5 vont ensemble.

1. **Renommage** `SCREEN_PIXELS` → `VIRTUAL_PIXELS` (`EStrokeUnit`, ses usages dans la bibliothèque, le kit, la démo et les tests). Javadoc : pixels virtuels, même largeur à tout zoom. Aucun changement d'image.
2. **`k` avec le viewport**
   - `GLContext.setViewport(x, y, largeur, hauteur)` remet `k` à 1 ; une variante prend `k` ; `viewportScale()` le lit.
   - Objet interne de sauvegarde et de remise (D6), sans allocation par image, à la place des copies de `Cutout2D`, `ViewTarget`, `ScreenEffects2D`, `SVGRasterizer` et `KitGraphicsAccess`.
   - `VirtualSceneRenderer` donne `surfaceScale` ; `Cutout2D` donne celui de la surface (son image en a la taille) ; occultation, lumière et passes d'effets restent à 1.
   - `ShaderUniforms.PIXEL_SCALE` (`mlPixelScale`) envoyé par `Renderer` et `MaterialBatchPart` à côté de `mlViewportSize`, si le shader l'a.
   - Tests (`GLContextTest`, `FineSurfaceGLTest`) : `k` sur la surface, 1 dans la fenêtre, rendu après la lumière, la découpe, un effet et la fabrication d'une image SVG.
3. **Formes et culling**
   - `shape2DVertex.glsl` : `shapeStrokeWidth` × `max(mlPixelScale, 1.0)` en pixels ; `shapeQuadMargin` et la frange ne changent pas.
   - Mêmes règles côté CPU : `ShapeStroke`, `StrokeBuild` (largeur et `dashScale` × `k`, `pixel` de la conversion inchangé), `strokeReach`, `ShapeCullBounds`.
   - `DrawBatch2D` retient `k` au même endroit que la taille du viewport, lu par `IBatchTarget` et `BatchContext` ; `ViewCullBounds` le donne à ce qui calcule sa boîte (méthode publique, Javadoc ; `margin(monde, pixels)` reste en pixels du viewport, à dire dans sa Javadoc).
   - Tests sans GL à `k` = 1 et 3 : largeur, tirets, contour converti, boîtes. Test GL (nouvelle classe `FineSurfaceStrokeGLTest`, petite vue) : grille, contour de cercle et de rectangle, points, ligne à tirets, contour semi-transparent, en lot et hors lot : même largeur qu'en `VIRTUAL` ; sans lissage, un trait droit posé sur des pixels entiers donne la même image à l'arrêt ; un trait au bord de la vue n'est pas supprimé par le culling.
4. **SVG en vectoriel**
   - `SVGGeometryBuilder` reçoit `k` : `longestReach`, `cropOf`/`cropIn`, conversion du trait découpé.
   - `SVGGeometryCache` : `k` parmi les coordonnées d'une géométrie (à côté du niveau et de la région), ramené à 1 pour un fichier sans trait fixe. `SVGInstanceGeometry` suit la géométrie dont elle part. Un changement de `k` montre l'ancienne géométrie le temps de la construction, comme un changement de niveau.
   - Tests sans GL : marge et rognage × `k`, trait découpé `k` fois plus large en pixels du niveau, une seule géométrie pour deux `k` sans trait fixe. Test GL avec `kitFixedLine.svg` et un trait fixe découpé.
5. **SVG en mode texture**
   - `SVGTextureImage.Key` prend `k` (même règle que l'étape 4 ; 1 pour une taille fixe, D8) ; `SVGTextureCache` et `SVGImageAim` demandent la géométrie de ce `k` ; `SVGRasterizer` envoie `mlPixelScale`.
   - Tests : clés égales sans trait fixe, différentes avec ; `SVGTextureGLTest` à `k` = 2 : même trait en vectoriel et en texture, taille fixe inchangée.
6. **Docs, manuel, vérification finale** : documents ci-dessous ; suite complète, `scenario.py`, `manual.py build`, une fois chacun sur ce dernier commit.

**Vérification en jeu** : `Vector2D` (zones des contours, tirets, SVG, découpes et mode texture), fenêtre en `INTEGER` (`window scale integer`), `window surface virtual` puis `window surface window` : mêmes largeurs, bords plus fins ; `?gl summary` sans erreur ; `leakcheck Vector2D`. Les références d'images (`python tools/references.py`) ne doivent pas changer : elles sont à `k` = 1.

## Démo
Pas de nouvelle scène ni de nouvelle touche : `Vector2D` montre déjà chaque sorte de trait et bascule l'unité, la commande `window surface` change `k`. Manuel : pas de nouvel exemple.

## Documents à mettre à jour à la fin
- `docs/architecture/contextes-fenetres.md` (« Finesse de la surface » : les traits ne sont plus une exception ; `k` avec le viewport), `rendu-formes-2d.md`, `rendu-svg-geometrie.md`, `rendu-svg-texture.md`.
- Javadoc d'`ESurfaceResolution` (les traits comptent en pixels virtuels ; restent les effets plein écran).
- `docs/decisions.md` : D1, D2 et D5 en une ligne. `docs/limites.md` : relire les lignes « `non-scaling-stroke` non découpé » et « Contours plus fins qu'un pixel ».
- `docs/tests.md` : nouveaux tests.
- `docs/current.md` : ligne des traits supprimée ; dans celle des effets, remplacer les questions tranchées par D1 et D4.
- `manual/en/guides/pixel-perfect-display.md` : un trait en `VIRTUAL_PIXELS` garde sa largeur, ses bords deviennent plus fins.
- `docs/notes-moteur.md` d'Historia, à côté de la note sur la lumière : traits en pixels virtuels (moteur, branche `feature/strokes-virtual-pixels` ; demande de réinstaller le moteur). Dualz : rien, il n'en utilise pas.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Effets plein écran (`docs/current.md`, objectif suivant ; principe : D4).
- Test d'acceptation et coût GPU à `k` = 2, 4 et 5 (`docs/current.md`).
- Trait d'un pixel réel ; `ESurfaceResolution.WINDOW` en `FIT` (`docs/limites.md`).

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 5 : Opus 5.6, effort high (même règle à tenir dans les shaders, le CPU et deux caches). Étape 6 : Sonnet 5.6, effort medium (docs).
- Discussion B : Opus 5.6, effort high (diff réparti sur le rendu, le lot et le SVG).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/traits-pixels-virtuels.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/strokes-virtual-pixels`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Vector2D` en `INTEGER`, `window surface virtual` puis `window` : largeurs égales, bords plus fins). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/strokes-virtual-pixels`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** (branche `feature/strokes-virtual-pixels`, un commit par étape) :
1. `EStrokeUnit.SCREEN_PIXELS` renommé `VIRTUAL_PIXELS`.
2. `k` donné avec le viewport (`GLContext.setViewport(…, k)`, `viewportScale()`, `SavedViewport`), envoyé dans `mlPixelScale`.
3. Formes et culling : largeur et tirets × `k` dans les shaders, `ShapeStroke`, `StrokeBuild` et `ShapeCullBounds` ; `ViewCullBounds.pixelsPerVirtualPixel()` public.
4. SVG en vectoriel : géométrie construite pour `k` (marge, rognage, trait découpé), dans la clé du cache seulement pour un fichier qui a un `non-scaling-stroke`.
5. SVG en texture : `k` dans la clé de l'image, 1 pour une taille fixe.
6. Docs, Javadoc, manuel, note pour Historia (non commitée, comme les précédentes du même fichier).

**Écarts au plan** :
- Tests GL des images SVG dans `FineSurfaceStrokeGLTest` (`k` = 3) plutôt que dans `SVGTextureGLTest` à `k` = 2 : la surface fine y est déjà réglée.
- Une région rognée attend une référence du même `k` (sa boîte contient le trait découpé), et un SVG hors de la vue demande la géométrie de son `k` : sans cela, il resterait éliminé avec la portée de l'ancien. Non prévu par le plan, même règle que D7.
- `svg cache` montre les pixels par pixel virtuel d'un niveau quand ils ne valent pas 1.

**Bugs relevés, antérieurs et non corrigés** (`docs/limites.md`, « Chemins vectoriels », tests `@Disabled` de `FineSurfaceStrokeGLTest`) :
- `RoundedRectangleRenderer` : coin bas gauche arrondi d'une unité par défaut (`new Vector4f()` a `w` = 1).
- Bouts plats d'une ligne semi-transparente sans lissage : un demi-pixel trop longs.
- Limite existante précisée : un `non-scaling-stroke` découpé a la largeur de son niveau de détail, jusqu'à deux fois plus fin ou plus épais en image qu'en vectoriel (déjà à `k` = 1).

**Vérifié, sur `a840e42e2`** (le commit qui suit ne change que ce bilan) :
- Suite complète `mvn -o test` (`-T 1C`) : 7 795 tests, 0 échec, 38 ignorés, dont les 2 des bugs relevés.
- `manual.py build` : réussi, anglais et français.
- `scenario.py` sur `Vector2D`, à `k` = 1 (écran secondaire) puis à `k` = 2 (écran principal, 2560 × 1440, `--monitor primary`, `window mode borderless`) : 0 erreur, aucune fuite (`leakcheck`) ; `svg cache` montre une géométrie à 2 pixels par pixel virtuel pour `clips.svg` et `outline.svg`. Captures `VIRTUAL` et `WINDOW` comparées : 2 % des pixels (zone `strokes`) et 0,6 % (zone `svg`) changent nettement, luminosité moyenne égale à 0,3 niveau sur 255 près. L'égalité des largeurs est prouvée par `FineSurfaceStrokeGLTest`, pas par ces captures.
- Références d'images : inchangées.

**À vérifier à la main** : `Vector2D` sur un écran d'au moins 2560 × 1440, `window scale integer`, zones `strokes`, `svg` et `svg-texture`, `window surface virtual` puis `window surface window` : mêmes largeurs, bords plus fins.

**Reste** : relecture et PR (discussion B, `/pr-ml`).
