# Plan : découpe `clipPath` des SVG et contours semi-transparents sans double couleur

**Statut : validé** (2026-12-15). Point de `later.md`, « Rendu SVG : suites » : « Contour semi-transparent sans double couleur » et « Découpe (`clipPath`) », traités ensemble parce qu'ils reposent sur le même mécanisme. Ce point n'est pas demandé par Historia : il se fait à son tour, après les points du jeu.

Décisions prises :
- **Découpe = intersection booléenne sur le CPU**, dans le graphe planaire du `PathTessellator`, calculée sur les workers avec la géométrie SVG. La frange est recalculée après l'intersection. Ni stencil, ni profondeur, ni masque en texture.
- **Contour sans double couleur = contour converti en remplissage** : les morceaux du contour sont unis en nonzero par le tessellateur, puis remplis avec leur frange de remplissage.
- **Contours des renderers du moteur** (`PolylineRenderer`, `ArrowRenderer`, `PathRenderer`, `PolygonRenderer`, contours par `Stroker` de `GeometricShape2DRenderer`) : convertis **seulement quand leur alpha (couleur × opacité) est < 1**. Ils reviennent à l'extrusion du shader à alpha 1.
- **Contours des SVG : toujours convertis** dans la géométrie partagée (justes à toute opacité du renderer, découpables), **sauf un `non-scaling-stroke` non découpé**, qui garde l'extrusion du shader (épaisseur exacte à tout zoom, double couleur acceptée).
- **Contour en pixels converti** : une polyligne est reconstruite quand la taille d'un pixel change (comme les tirets en pixels) ; un `non-scaling-stroke` découpé prend l'épaisseur du niveau de détail (approchée entre deux niveaux, jusqu'à 2×).
- **Intersection de chemins = API publique** de `graphics/path` (`EXPERIMENTAL`).
- **Pas de `setClip` pour les renderers du moteur** dans ce point (`limites.md`, « Chemins vectoriels »).
- **Démo** : `SVGScene`/`ReferenceSVG2D` (scène d'acceptation du point d'après `later.md`) et `ReferencePaths2D` complétées, avec les références régénérées ; pas de nouvelle scène.

## Pour démarrer
- Lire : dans `docs/architecture/`, `chemins-vectoriels.md`, `svg.md`, `rendu-svg.md` et `rendu-formes-2d.md` (`Stroker`, `GeometricShape2DRenderer`) ; `docs/limites.md`, « Rendu SVG » et « Chemins vectoriels » ; `docs/decisions.md`, sections « Chemins vectoriels et SVG » et « Rendu 2D » (« Remplissage des chemins sur le CPU, en trois étapes », « Formes 2D : modèle hybride », « Fichier SVG écrit par sommets dans le lot », « Dégradés SVG ») ; `docs/tests.md` par Grep sur `PathTessellator`, `Stroker`, `SVG`, `Reference`.
- Branche de sujet depuis `dev` : `feature/svg-clip-strokes`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Tessellateur** : `mightylib/.../graphics/path/PathTessellator.java` (1 100 lignes, `final`, réutilisable par worker). `fill(Polylines, EFillRule, tolerance, name, FillGeometry out)` arrondit à une grille entière, coupe les croisements, construit un graphe planaire (arêtes non orientées avec leur enroulement de lo à hi, `gWinding`, sens codé dans `keys[i] & 1`), calcule l'enroulement des faces (`cycleWinding`, `windingAt` par la ligne de cellules), trace le bord (`traceBoundary`, `inside(winding, rule)`), puis découpe par oreilles (earcut). **Une seule source par graphe** aujourd'hui. Tests : `PathTessellatorTest` (cas écrits et propriétés sur des chemins aléatoires contre l'enroulement échantillonné, `FillChecks`) ; banc `PathGeometryBenchTest`.
- **Contours** : `graphics/renderer/_2D/shape/Stroker.java` (un quad par segment, jointures côté extérieur, côté intérieur fermé au point de rencontre). `StrokeGeometry` place `base + extrusion*min(hw+fringe, limit) + fringeExt*fringe` dans le **vertex shader** : l'épaisseur est un paramètre du shader, et la changer ne reconstruit rien. `shape/internal/PathStrokes.java` (`FillOutline`, `KeepOuterSide` : frange de remplissage = côté extérieur du bord). Couverture : `shaders/utils/strokeCoverage.glsl`, puis `2D/shape/stroke2DF.glsl` et `2D/svg/svg2DF.glsl` (`alpha = color.a * coverage`, blend `ALPHA` non prémultiplié). **Défaut** : chaque triangle est mélangé à part ; aux croisements, aux recouvrements des jointures et aux franges qui se chevauchent, un pixel reçoit deux fragments, ≈ α + α(1 − α). Appels : `GeometricShape2DRenderer.java` (`mesh.addStroke`, l. ~124 et ~152), `ArrowRenderer.java` (corps, tête remplie avec frange, ailes en trait séparé, l. ~99-131), `PolygonRenderer.java`, `PathRenderer.java`. Tirets en pixels reconstruits quand la taille d'un pixel change (`GeometricShape2DRenderer`, `EStrokeUnit.SCREEN_PIXELS`).
- **Clips lus, pas dessinés** : `resources/svg/SVGClipPath.java` (id, `clipPathUnits`, transformation, `List<SVGShape>` ; `clip-rule` dans le `SVGStyle` de chaque forme) ; `SVGStyle.clipPath()`, `SVGDocument.clipPath(id)`/`clipPaths()`. `SVGTreeBuilder` (l. ~327-372 `clipPath`/`buildClipPath`) : formes et `<use>` de formes, autre contenu signalé ; un clip qui ne coupe rien (cadre de Figma) est retiré (`cutsNothing`) ; sinon `report("clip-path (not drawn yet)")` (l. ~616) et ajout à `usedClipPaths`. Le style des formes d'un clip est construit avec `NO_REFERENCES` : un `clip-path` sur un `<clipPath>` ou sur ses enfants n'est pas lu. `SVGRenderer` (javadoc l. ~54 : « Clip paths ... are not drawn »). `SVGGeometry.Element` (`_2D/svg/internal/SVGGeometry.java`, l. ~212-304) n'a pas de clip : forme, transformation, peintures, épaisseur, `nonScalingStroke`. Une part = `PART_STRIDE` (7) entiers : élément, sorte (remplissage / frange / contour), sommets, extrusions, indices.
- **Lot 2D** (`_2D/batch/DrawBatch2D.java`) : aucun état stencil ni scissor dans la clé (`MaterialBatchPart`) ; un scissor = barrière (`Scene.setScissor`). Le FBO de scène a un `GL_DEPTH24_STENCIL8` jamais utilisé et n'est pas en MSAA (`FrameBuffer.java:71-73`) : un stencil y donnerait des bords crénelés. Rien de tout cela ne sert ici, puisque tout se passe dans la géométrie.
- **Niveaux de détail** : `graphics/path/PathDetail` (puissances de 2, `PIXEL_TOLERANCE` = un quart de pixel). Cache `SVGGeometryCache`, constructeur `SVGGeometryBuilder` (un par worker).
- **Tests existants** : `PathTessellatorTest`, `StrokerTest`, `ShapeStrokeTest`, `Shape2DBatchGeometryTest`, `SVGGeometryTest`, `SVGPathGeometryTest`, `SVGGeometryCacheTest`, `SVGClipPathTest` (vérifie seulement « gardé et signalé »), `SVGUnsupportedTest`, `SVGExportsTest` ; GL : `VectorShapeBatchGLTest`, `SVGRendererGLTest`, `SVGGradientsGLTest` ; références : `ReferenceImagesGLTest` (`ReferencePaths2D`, `ReferenceShapesText2D`, `ReferenceSVG2D`). Aucun test ni aucune scène ne montre une polyligne semi-transparente qui se recoupe ou un clip dessiné.
- **Ailleurs** (recherche du 2026-12-15) :
  - **Contour converti en remplissage** : Cairo, Blend2D, Skia CPU, tiny-skia/resvg, et Vello par expansion du contour (Levien et Uguray, HPG 2024, https://arxiv.org/abs/2405.00127).
  - **Stencil** : NanoVG `NVG_STENCIL_STROKES` en trois passes (https://github.com/memononen/nanovg/blob/master/src/nanovg_gl.h ; les franges qui se croisent doublent encore) ; Skia Ganesh `StrokeTessellateOp`, qui coupe le lot et anticrénèle par MSAA.
  - **Aucune protection** : Godot Line2D (https://github.com/godotengine/godot/issues/35878), three.js, libGDX, raylib.
  - **Clips** : le modèle commun est une pile de clips, avec un moyen par sorte. Rectangle : scissor. Forme simple : test analytique dans le shader (Skia, NanoVG). Forme quelconque : stencil, ou profondeur comme Impeller (https://github.com/flutter/flutter/issues/123671), binaire sans MSAA ; ou masque de couverture comme tiny-skia/resvg et PixiJS, anticrénelé mais avec une passe hors écran ; ou intersection CPU, anticrénelage parfait mais à refaire quand le clip bouge.

## Décisions
1. **Intersection dans le graphe existant, une source par chemin** : chaque arête garde un enroulement par source (le contenu, puis chaque région de découpe) ; une face est remplie si elle est dedans pour **chaque** source selon sa règle. Pourquoi : la grille entière et le graphe planaire rendent déjà les croisements exacts. Clipper2 serait une dépendance de plus, sans courbes, et contraire à la décision du remplissage sur le CPU.
2. **API publique** dans `PathTessellator` (`EXPERIMENTAL`, nom exact à l'implémentation, par ex. `fillClipped(Polylines content, EFillRule rule, List<…> clips, tolerance, name, FillGeometry out)`, une région = des `Polylines` et leur règle). Sans allocation par appel au-delà de ce que `fill` alloue déjà (tableaux du tessellateur réutilisés). Javadoc publique : unités = celles des chemins ; une liste de clips vide donne le même résultat que `fill`.
3. **Région d'un `clipPath`** : l'union de ses formes, chacune dedans selon **sa** `clip-rule`, passée dans l'espace de la forme découpée (transformation du clip, `clipPathUnits="objectBoundingBox"` sur la boîte de l'élément qui le référence, groupe compris : union des boîtes de ses descendants), puis l'inverse de la transformation de la forme. Transformation non inversible = rien dessiné. Un `clipPath` sans forme découpe tout (règle SVG). Clips imbriqués (sur la forme et sur chaque groupe ancêtre, `<use>` compris) = intersections successives : une source par niveau.
4. **Contour en remplissage** : `StrokeOutline` (`_2D/shape/internal`, entrée `PathStrokes.fillStroke` avec les tirets). Il construit le **bord du contour** de chaque sous-chemin à l'épaisseur connue, comme Skia, Cairo et tiny-skia : sous-chemin ouvert = un polygone fermé (côté gauche à l'aller, extrémité de fin, côté gauche au retour, extrémité de départ) ; fermé = deux (le côté gauche de chaque sens). Les deux côtés tournent dans le même sens quel que soit le sens de la ligne, et le tessellateur les remplit en `NON_ZERO` ; la frange vient de `PathStrokes.FillOutline`. Jointures et extrémités comme le `Stroker` (onglet jusqu'à la limite puis biseau, éventails par pas de π/16, point lisse, demi-tour) ; côté intérieur d'un virage : le point de rencontre des bords tant qu'il reste dans la moitié du segment le plus court, sinon un pivot par le point lui-même. *Écart du 2026-12-16, décidé avec l'utilisateur* : l'union des triangles du `Stroker` (première version de cette décision) coûtait 6 ms pour une polyligne de 100 points et 63 ms pour 1 000, et laissait des croisements non résolus sur une longue courbe ; le bord coûte 0,22 ms et 4,5 ms (banc `PathGeometryBenchTest`). Les jointures et extrémités rondes du `Stroker` sont déjà des polygones (rien n'est seulement une couverture du shader).
5. **Peintures inchangées** : un contour converti garde sa couleur, son dégradé (boîte du **remplissage**, comme aujourd'hui) et `paint-order`. Dans la géométrie, c'est une part de sorte remplissage + frange qui porte la peinture du contour.
6. **Bascule des renderers du moteur** : sur l'alpha effectif (couleur × opacité), < 1 → géométrie convertie, reconstruite quand le chemin, l'épaisseur, les jointures, les tirets ou (en pixels) la taille d'un pixel changent ; = 1 → chemin actuel. Une bascule coûte une reconstruction. L'épaisseur n'est plus « gratuite » en mode converti (javadoc de `GeometricShape2DRenderer` à corriger). `ArrowRenderer` unit corps, tête et ailes en un seul contour.
7. **SVG** : contours convertis par `SVGGeometryBuilder` sur les workers, sauf `non-scaling-stroke` non découpé (part de contour actuelle). Un `non-scaling-stroke` découpé est converti à l'épaisseur du niveau (pixels / 2^niveau / échelle de la forme, approchée entre deux niveaux), et l'expansion est faite dans l'espace de la racine si la transformation de la forme est anisotrope.
8. **Signalement** : le rapport « clip-path (not drawn yet) » disparaît ; un `clip-path` posé sur un `<clipPath>` ou sur ses enfants (clip d'un clip) est signalé et ignoré (`limites.md`, « Rendu SVG »).
9. **Cas rectangulaire** : même chemin général (le cadre de Figma sans transformation est déjà retiré). Un chemin rapide (découpe des triangles par un rectangle) seulement si le banc le demande.

## Étapes (un commit chacune, dans l'ordre)
1. **Intersection de chemins** (`PathTessellator`). Enroulement par source dans le graphe (bit de source avec le sens dans les clés, `gWinding` et enroulement des faces par source, `inside` sur toutes les sources), API publique, javadoc. Tests sans GL (`PathTessellatorClipTest` ou cas ajoutés à `PathTessellatorTest`) :
   - cas écrits : disjoints, contenu dans le clip, clip dans le contenu, arêtes communes colinéaires, sommets qui se touchent, `EVEN_ODD` du clip, contenu à trous, clip vide, plusieurs clips ;
   - propriétés sur des chemins aléatoires : enroulement échantillonné, dedans ⇔ dedans pour chaque source (`FillChecks` étendu) ;
   - aire du résultat ≤ aire de chaque source.

   Cas ajoutés au banc `PathGeometryBenchTest`. Fusionnable seule.
2. **Contour converti en remplissage** (`StrokeOutline`). Tests sans GL :
   - un segment droit d'aire longueur × épaisseur ;
   - une polyligne qui se coupe : aire < somme des morceaux, enroulement ≤ 1 partout ;
   - jointures miter/bevel/round, extrémités, tirets ;
   - morceaux d'orientation mêlée.

   Cas de banc. Fusionnable seule.
3. **Renderers du moteur** : bascule sur l'alpha (`GeometricShape2DRenderer` et ses contours, `PolylineRenderer`, `ArrowRenderer`, `PathRenderer`, `PolygonRenderer`), reconstruction aux changements listés (décision 6). Tests sans GL de l'état (bascule, reconstruction ou non selon le changement). Test GL dans `VectorShapeBatchGLTest` : couleur au croisement d'une polyligne à α 0,5 = un seul mélange. Mesurer `RopeSimulation2D` à alpha < 1 (reconstruction à chaque frame).
4. **Contours SVG convertis** (`SVGGeometryBuilder`, `SVGGeometry`) : parts de contour en remplissage + frange, `non-scaling-stroke` gardé ; octets estimés à jour. Tests `SVGGeometryTest`/`SVGPathGeometryTest` mis à jour (sommets, parts, peintures du contour). Mesurer le cas `svg` de `tools/stress.py` avant et après (sommets par icône, ms) et le noter dans le « Bilan ».
4 bis. **Frange légère et largeur juste** (*ajoutée le 2026-12-16 avec l'utilisateur*). Mesure de l'étape 4 : le cas `svg` de `Stress2D` passait de 58 à 158 ms de CPU de rendu (1 000 icônes), 75 % des sommets venant de la frange de remplissage faite par le `Stroker` (≈ 6 sommets par point du bord). `Stroker.fringe` : 2 sommets par point (onglet, biseau au-delà de la limite, côté concave par la limite négative du `Stroker`), pour tous les remplissages (SVG, chemins, polygones) et les contours convertis. Et un contour converti paraissait 1 px plus large qu'extrudé (frange de remplissage centrée une demi-frange dehors) : son bord est rentré d'un demi-pixel à la construction (`StrokeOutline.DrawnHalfWidth` ; pixel du niveau pour les SVG, `LevelPixel` ; pixel du moment pour les formes, arrondi au niveau en unités du monde, donc une reconstruction quand le zoom franchit une puissance de 2), au plus la moitié de la demi-épaisseur pour un trait plus fin qu'un pixel.
5. **Clips SVG dessinés** :
   - Chaîne des clips par élément (élément et groupes ancêtres, `<use>`), régions construites et passées dans l'espace de la forme (décision 3), remplissages et contours convertis intersectés, `non-scaling-stroke` découpé converti (décision 7).
   - Fin du rapport « not drawn yet », clip d'un clip signalé.
   - `SVGRenderer` (javadoc), commandes `svg` et `resources` (clips dessinés).
   - Tests : `SVGClipPathTest` (dessiné, plus signalé ; clip d'un clip signalé), `SVGGeometryTest` (forme coupée par un cercle, `objectBoundingBox` sur un groupe, clips imbriqués, `clip-rule`, clip vide = rien, transformation non inversible), `SVGExportsTest` (exports réels avec clips).
6. **Démo et références** :
   - `SVGScene` et `ReferenceSVG2D` : une rangée de clips et de contours (rectangle transformé, cercle sur une icône, groupes imbriqués, `clip-rule="evenodd"`, `objectBoundingBox`, contour à dégradé découpé, contour semi-transparent qui se croise, icône à contour avec l'opacité du renderer à 0,5).
   - `ReferencePaths2D` : polyligne qui se recoupe et flèche, semi-transparentes.
   - Fichiers SVG écrits pour le projet (`assets/demo/svg/`, `licence.md` si besoin) ; références régénérées (`python tools/references.py`, toutes les séries).
   - Puis suite complète, `scenario.py`, `manual.py build`.
7. **Documents** (liste ci-dessous).

## Démo
Pas de nouvelle scène : `SVGScene`/`ReferenceSVG2D` sont la scène d'acceptation des suites du rendu SVG (`later.md`), et `ReferencePaths2D` celle des chemins. Vérification en jeu : `python tools/scenario.py "scene SVGScene" wait-loaded "?gl summary" "svg <fichier des clips>" "leakcheck SVGScene"`, puis `input scroll 3` pour voir les clips et les contours à plusieurs zooms.

## Documents à mettre à jour à la fin
- `architecture/` : `chemins-vectoriels.md` (intersection), `rendu-formes-2d.md` (contour converti sous alpha 1), `svg.md` (clips lus et dessinés, clip d'un clip signalé), `rendu-svg.md` (contours en remplissage, `non-scaling-stroke`, clips), au présent.
- `decisions.md` : une décision « Contours sans double couleur et découpe par la géométrie sur le CPU, plutôt que stencil, profondeur ou masque », avec ses raisons : anticrénelage exact sans MSAA, aucune barrière, même modèle que le remplissage. Prix : reconstruction quand le clip ou un contour converti change.
- `later.md`, « Rendu SVG : suites » : retirer les deux puces traitées ; ajouter à « Éléments modifiables » le clip animé par le jeu → voie GPU (profondeur à la Impeller ou test analytique dans le shader).
- `limites.md`, « Rendu SVG » : clip d'un clip ; double couleur d'un `non-scaling-stroke` non découpé ; chemin rapide du clip rectangulaire si mesuré. « Chemins vectoriels » : `setClip(chemin)` des renderers du moteur, et clip rectangulaire dynamique de la GUI par le shader.
- `debug-tools.md` : sortie des commandes `svg`/`resources` pour les clips, nouveaux cas de banc.
- `tests.md` : nouvelles lignes (intersection, contour converti, bascule, clips SVG), plancher de couverture relevé.
- `futur-discussion.md` : rien de prévu.
- `current.md` : rien (point de `later.md`).
- Supprimer ce plan (discussion B).

## Hors périmètre
- `setClip(chemin)` des renderers du moteur et clip rectangulaire de la GUI (`limites.md`, « Chemins vectoriels »).
- Clip animé par le jeu (avec « Éléments modifiables », `later.md`).
- `<mask>`, filtres, clip d'un clip (signalés, `limites.md`, « Rendu SVG »).
- Opacité exacte d'un groupe (« SVG en texture », `later.md`).
- Coutures entre formes voisines (`limites.md`, « Rendu SVG »).
- Page du manuel SVG (puce « Manuel » de `later.md`).

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A :
  - étapes 1-2 : **Opus 5.5, effort xhigh** (enroulement par source dans un graphe planaire de 1 100 lignes, orientation des morceaux : logique délicate et API durable) ;
  - étapes 3-5 : **Opus 5.5, effort high** (bascule des renderers, géométrie SVG, espaces des clips) ;
  - étapes 6-7 : **Sonnet 5.5, effort medium** (démo, références, docs).
- Discussion B : **Opus 5.5, effort high** (relire un gros diff de géométrie au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/svg-decoupe-contours.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/svg-clip-strokes`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`SVGScene` : rangée des clips et contours à plusieurs zooms, `input scroll` ; `VectorPaths2D`/`ReferencePaths2D` : polyligne et flèche semi-transparentes ; `RopeSimulation2D` avec une corde semi-transparente : fluidité). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/svg-clip-strokes`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2026-12-16)

### Fait (un commit par étape, branche `feature/svg-clip-strokes`)
1. `71bd9854` intersection dans le tessellateur : `PathTessellator.fillClipped(…, List<PathRegion> clips, …)`, `PathRegion` (`graphics/path`, `EXPERIMENTAL`), une source par chemin dans le graphe.
2. `38d86dd3` contour converti en remplissage : `shape/internal/StrokeOutline` (bord du contour), `PathStrokes.fillStroke`.
3. `b52899ad` formes géométriques : bascule sous alpha 1 (`StrokeBuild`), tous les contours de la forme et la tête pleine d'une flèche réunis en une zone.
4. `9d768d31` contours SVG convertis (`KIND_STROKE_FILL`, `KIND_STROKE_FRINGE`), `non-scaling-stroke` non découpé gardé extrudé.
4 bis. `8e468cf3` frange légère (`Stroker.fringe`) et largeur juste (bord rentré d'un demi-pixel).
5. `02561b57` clips SVG dessinés (régions par nœud découpé, `objectBoundingBox`, imbrication, `clip-rule`, `non-scaling-stroke` découpé converti), fin du rapport « not drawn yet », clip d'un clip signalé.
6. `16c6f704` démo et références : `clips.svg` (lot `svg`), `SVGScene`, `ReferenceSVG2D`, `ReferencePaths2D`.
7. Documents (commit suivant).

### Écarts au plan et raisons
- **Décision 4 réécrite** (avec l'utilisateur) : le bord du contour en un polygone par sous-chemin au lieu de l'union des triangles du `Stroker`, 6 à 14 fois plus lente (6 ms pour 100 points, 63 ms pour 1 000) et avec des croisements non résolus sur une longue courbe.
- **Étape 4 bis ajoutée** (avec l'utilisateur, deux questions) : (a) l'étape 4 faisait passer le cas `svg` de `Stress2D` de 58 à 158 ms, 75 % des sommets venant de la frange faite par le `Stroker` → frange à 2 sommets par point pour tous les remplissages ; (b) un contour converti paraissait 1 px plus large qu'extrudé (frange de remplissage centrée un demi-pixel dehors) → bord rentré d'un demi-pixel à la construction.
- **Bug corrigé dans le sujet** : le rayon de `windingAt` écartait une seule des deux arêtes d'une pointe qui revient sur elle-même (`fill` d'une pointe à côté d'un autre sous-chemin : aire perdue, ou trou orphelin sous `EVEN_ODD`) ; l'intersection ajoute une composante par clip et le déclenchait souvent. Test `aSpikeBackOnItselfBesideAnotherSubpath`.
- **Bug relevé, non corrigé** : coupes en cascade d'un polygone exact (tolérance 0) à nombreux points colinéaires (`limites.md`, test `@Disabled`) ; le test aléatoire de la découpe prend ses cas grossiers à la tolérance 0,25 (raison écrite dans le test).
- **`RopeSimulation2D`** dessine ses bâtons avec des `RectangleRenderer` : rien à mesurer ; le banc mesure une corde à la place (0,22 ms pour 100 points, 4,5 ms pour 1 000, reconstruite à chaque frame).
- **Commandes `svg` et `resources`** : elles ne disaient nulle part que les clips n'étaient pas dessinés ; rien changé.
- **`SVGExportsTest`** : aucun export réel des fichiers de test n'a un clip qui coupe (Figma : le cadre retiré ; Inkscape : un clip dans un script) ; les clips sont couverts par `SVGGeometryTest` et `clips.svg` de la démo.
- **Références** : série `windows-nvidia` régénérée (chemins et SVG) ; la série `linux-mesa-llvmpipe` ne se fait que par la CI (`python tools/references.py --from-ci` après un échec de la CI sur la branche).

### Vérifié et comment
- Suite complète `mvn -o -q test` : 3 599 tests, 0 échec (mightylib 3 014, kit 306, démo 244, manuel 35).
- `VectorShapeBatchGLTest.semiTransparentStrokesBlendOnce` : intérieur d'une seule couleur (153), le test échoue sans la conversion (204 aux croisements).
- `SVGRendererGLTest` : un contour SVG de 4 px mesure 4 px (5,07 avant le retrait d'un demi-pixel).
- En jeu : `python tools/scenario.py "scene SVGScene" wait-loaded "?gl summary" "?svg clips --depth 0" "input scroll 3" "sleep:1" "?svg cache" "leakcheck SVGScene"` : 0 erreur, 0 avertissement, pas de fuite ; `clips.svg` lu sans problème signalé. Capture de la rangée des clips et références `ReferenceSVG2D`/`ReferencePaths2D` regardées : clips justes, aucun croisement plus clair.
- `python tools/manual.py build`, `python -m unittest discover -s tools/tests` : verts.
- Bancs (`PathGeometryBenchTest`) : `fill` seul inchangé (icônes, grand chemin) et 4 000 disques 80 → 70 ms ; découpe : cœur 0,047 ms, grand chemin 6,9 ms ; contours convertis : cœur 0,10 ms, corde 0,22 / 4,5 ms.
- Sommets par icône (niveau 0, avant → après) : pièce 794 → 961, cœur 455 → 535, bouton 403 → 395, engrenage 1 132 → 464, contour à tirets 1 393 → 2 800.
- `tools/stress.py --case svg` : 58 à 67 ms avant (bruit de ±15 % entre deux lancements), 87,5 ms après (12,4 ms à 10 % visibles, 9 avant) : **les deux seuils de la machine (67 et 11 ms) sont dépassés** ; noté dans `later.md` (géométrie GPU instanciée) et `architecture/rendu-svg.md`. À décider en discussion B : relever les seuils ou réduire encore les sommets (tirets, franges).

### À vérifier à la main
- `SVGScene` : la rangée des clips à droite des pièces (bandes dans un rectangle tourné, cœur dans un disque, groupes imbriqués, cadre `evenodd`, ovale `objectBoundingBox`, contour en dégradé coupé, étoile et onde semi-transparentes sans croisement plus clair, ligne `non-scaling-stroke` coupée à la bande), sa copie et une pièce à l'opacité 0,5 du renderer ; zoomer (molette, `input scroll`) : bords lisses à chaque niveau, largeurs des traits stables entre deux niveaux.
- `VectorShapes2D` : l'étoile au contour à α 0,6 (une polyligne fermée) mélangée une fois ; `VectorPaths2D`/`ReferencePaths2D` : polyligne et flèche semi-transparentes d'une seule couleur, au zoom aussi.
- Fluidité d'une corde semi-transparente animée : aucune scène ne l'a (voir plus haut).
