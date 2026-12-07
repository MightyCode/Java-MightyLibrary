# Plan — `SVGRenderer` dans le lot 2D

**Statut : validé.** Premier objectif (U) du point « Rendu SVG » de `docs/current.md`.

Décisions prises :
- Écriture : les **sommets** d'un SVG sont recopiés dans le lot à chaque dessin (comme les autres renderers), depuis une géométrie partagée sur le CPU ; pas de géométrie statique GPU par fichier.
- Format de lot **`SVG` dédié** (couleur, épaisseur et modèle par sommet : un SVG entier, toutes couleurs et épaisseurs confondues, dans une série).
- Géométrie construite **sur les workers** ; en attendant, le niveau de détail déjà construit le plus proche est dessiné.
- Avant le premier niveau construit : **rien n'est dessiné** ; `isReady()` et une attente (préparation de la scène, tests, images de référence).
- Cache des géométries **par moteur**, clé = document lu (`SVGDocument`, par identité) + niveau ; borné par un **budget en octets** (LRU, jamais un niveau dessiné dans la frame courante) ; un document remplacé par un rechargement est lâché tout de suite.
- Opacité d'un groupe (et `opacity` d'une forme à remplissage et contour) **multipliée dans chaque enfant** : exacte sans recouvrement, double mélange aux recouvrements (documenté) ; le rendu exact viendra avec « SVG en texture ».
- Peinture en dégradé, jusqu'à l'objectif « Dégradés » : **couleur moyenne** des arrêts (pondérée par leurs intervalles, opacités comprises).
- Taille par défaut d'un `SVGRenderer` = **taille du document** (pixels à 96 dpi, en unités du monde) ; `setSize` étire le `viewBox` selon son `preserveAspectRatio`.
- Échelle mesurée par un **cas `svg` de `BatchStress2D`** (seuils dans `tools/stress.py`, allocations indépendantes de N dans `BatchStress2DGLTest`).

## Pour démarrer
- Lire : `docs/current.md` (point SVG), `docs/architecture.md` sections « Chemins vectoriels », « SVG », et dans « Rendu » les paragraphes « Formes 2D » et « Lot de dessins 2D » ; `docs/decisions.md` (formes 2D hybrides, SVG lu par StAX, tirets sur le CPU) ; `docs/debug-tools.md` (Commandes, Références d'images, Profilage, `tools/stress.py`).
- Branche de sujet depuis `dev` : `feature/rendu-svg-lot`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` (une fenêtre s'ouvre : prévenir l'utilisateur).

## Contexte : ce qui existe
- **Lecture** (`resources/svg`, `EXPERIMENTAL`) : `SVGData` (`document()` jamais `null` une fois chargée ; un rechargement échange le `SVGDocument` : l'identité du document change), arbre immuable lisible par tout thread : `SVGDocument` (taille, `viewBox`, `align`/`slice`, `viewportTransform(l, h, dest)`, `root()`, `find(id)`, `problems()`), `SVGGroup`, `SVGShape` (`VectorPath` + `SVGStyle`), `SVGNode` (transformation locale `Matrix3x2fc`, `displayed()`). `SVGStyle` : `fill()`/`stroke()` (`SVGPaint` : `type()` dont `ESVGPaintType.CURRENT_COLOR`, `rgba()`, `gradient()`), `fillOpacity`, `strokeOpacity`, `opacity`, `fillRule()`, `strokeWidth()`, `strokeLineJoin()`/`strokeLineCap()`/`strokeMiterLimit()`, tirets (`dashArray()`, `strokeDashOffset()`), `nonScalingStroke`, `color`, `strokeBeforeFill()` (`paint-order`), `displayed()`/`visible()`, `clipPath`. Clips et dégradés lus mais pas dessinés (signalés par le WARNING du fichier).
- **Géométrie** (`graphics/path`, Java pur, utilisable sur les workers, un objet par thread) : `PathFlattener` + `PathDetail` (niveau = ⌈log2(pixels par unité)⌉, tolérance = 0,25 px / 2^niveau), `PathTessellator` → `FillGeometry` (triangles, `outline()`), `PathDasher`, `Polylines`. Contours : `Stroker` (`graphics/renderer/_2D/shape`, `StrokeGeometry` : bases, extrusions, couvertures). Assemblage d'un chemin : `PathShape` (package-private) et `PathRenderer` (remplissage + frange par `Stroker` sur `fill.outline()` + contour).
- **Lot 2D** (`graphics/renderer/_2D/batch`) : `BatchFormat` (builder, attributs par sommet ou par instance), `BatchFormats.engineFormats()` (formats du moteur liés aux programmes de lot, ex. `EngineResources.STROKE_2D_BATCH` → `BatchFormats.STROKE`), écriture `beginDraw`/`put`/`putInt`/`index`/`endDraw`, `Renderer.submitToBatch`, `batchPlace`, `viewCulled`/`viewCullBounds(ViewCullBounds)`, `batchWrittenValues`, `BatchGeometry2D.WriteModelRows`. Le format `STROKE` (136 octets par sommet, une couleur de remplissage par dessin) ne convient pas à un SVG (plusieurs couleurs et épaisseurs par dessin).
- **Shaders** : `shaders/2D/shape/stroke2DV.glsl`, `stroke2DBatchV.glsl`, `stroke2DF.glsl`, `utils/stroke2DVertex.glsl` (extrusion par la demi-épaisseur + frange d'un pixel, couverture par type : remplissage, frange, contour), `utils/shape2DVertex.glsl`, `shaders.json` du moteur (`mightylib/src/main/resources/assets/mightylib/shaders/shaders.json`).
- **Démo** : icônes `demo/src/main/resources/assets/demo/svg/` (`coin`, `heart`, `button`, `gear`) et batch `svg` ; `BatchStress2D` (cas `rectangles`, `shapes`, `mix`) et `BatchStress2DGLTest` ; scènes `Reference*` (`ReferencePaths2D`…) et `ReferenceImagesGLTest`.
- **Tests existants à réutiliser** : `SVGExportsTest` (exports réels de Figma, Illustrator, Inkscape), `SVGPathGeometryTest`, `ViewCullingGLTest`, `VectorShapeBatchGLTest` (off = regroupé au pixel près), `EngineShadersGLTest`, `DrawBatch2DGLTest`, `Allocations` du kit.

## Décisions
1. **Package** `graphics/renderer/_2D/svg` (`EXPERIMENTAL`, `package-info`, `exports`, ligne dans la liste des packages expérimentaux de `module-info.java`) ; détails dans `graphics/renderer/_2D/svg/internal`. `SVGRenderer` est `final` (pas extensible dans cet objectif).
2. **Géométrie d'un document à un niveau** (`SVGGeometry`, immuable une fois construite, sans GL) : pour chaque forme affichée (`displayed()` et `visible()`), dans l'ordre de l'arbre et selon `paint-order`, ses sommets dans le repère local de la forme (remplissage, frange du remplissage, contour avec tirets découpés en unités du document) et une **table des éléments** (transformation cumulée depuis la racine, peintures de remplissage et de contour, opacités cumulées, épaisseur et unité, plage de sommets et d'indices). Les couleurs ne sont pas dans les sommets : elles sont lues à l'écriture depuis la table, donc la teinte et l'opacité d'un renderer ne coûtent aucune reconstruction.
3. **Niveau de détail** par renderer, pour le document entier : `PathDetail.level` des pixels par unité du document (caméra, viewport, modèle, `viewportTransform`). À la construction, la tolérance de chaque élément est celle du niveau divisée par le plus grand facteur d'échelle de sa transformation cumulée : l'écart à la courbe reste ≤ 0,25 px à l'écran, même pour un élément agrandi dans le fichier. Les instances au même niveau partagent la géométrie.
4. **Cache par moteur** (`SVGGeometryCache`, interne, thread principal ; une instance par moteur atteinte par la classe d'accès de son package, libérée à l'arrêt du moteur) : entrée (document, niveau) ; demande dédupliquée (une construction en cours par clé) ; construction sur `engine.workers()`, résultat publié sur le thread principal ; lecture « niveau demandé, sinon le plus proche construit » ; budget en octets (`EngineConfig.setSVGGeometryBudget`, défaut 64 Mio, à chaud par la commande), LRU par dernière frame dessinée, jamais une entrée dessinée dans la frame courante ; entrée d'un document qui n'est plus le `document()` courant de son `SVGData` lâchée à la première lecture qui le voit ; échec de construction = WARNING `resources` qui nomme le fichier et le niveau, entrée vide gardée (pas de reconstruction en boucle).
5. **Format `BatchFormats.SVG`** (par sommet, ≈ 80 octets) : `aBase` (2, repère local de la forme), `aExtrusion` (4), `aCoverage` (4), `aModel0`/`aModel1` (3 + 3 : modèle du renderer × `viewportTransform` × transformation de l'élément, écrit par élément), `aColor` (INT, peinture choisie : remplissage ou contour, alpha × opacités), `aPaint` (2 : type remplissage / frange / contour, unité de l'épaisseur monde ou pixels pour `vector-effect: non-scaling-stroke`), `aStroke` (2 : demi-épaisseur, anticrénelage). Pas d'indice d'élément : les transformations par élément (objectif « Éléments modifiables ») s'écrivent dans `aModel*` sur le CPU.
6. **Shaders** `shaders/2D/svg/svg2DV.glsl` et `svg2DF.glsl` (réutilisant `utils/stroke2DVertex.glsl` ou sa partie commune, sans le dupliquer) ; programme de lot `svg2DBatch` lié au format `SVG`. **Dessin seul** (mode `OFF`, ou renderer non regroupable) : les mêmes sommets dans un `Mesh` propre au renderer (copie CPU, envoyée au changement) avec le même code de sommet : rendu identique au pixel par construction.
7. **Couleurs** : `currentColor` = couleur donnée par `SVGRenderer.setCurrentColor(Color4f)` (`null` = `SVGStyle.color()` du document) ; dégradé = couleur moyenne (décision) ; opacité du renderer `setOpacity(float)` multipliée à toutes ; mode de couleur du moteur comme les autres formes.
8. **Culling** : boîte des sommets de la géométrie (repère du document) + plus grande demi-épaisseur en unités du monde, transformée par le modèle ; contours en pixels (`non-scaling-stroke`) et frange en marge en pixels (`ViewCullBounds`).
9. **API** : `new SVGRenderer(nom)` (ressource `SVGData` de la vue courante) et `new SVGRenderer(SVGData)` ; `setSVG`, `setSize(l, h)` (défaut : taille du document), `setReferenceDirection(EDirection)`/`setReferencePoint` comme `Shape2DRenderer`, position, rotation, échelle de `Renderer`, `setCurrentColor`, `setOpacity`, `setAntialiasing`, `isReady()` (une géométrie au moins est construite pour le document courant), `prepare()` (demande la construction sans dessiner) et une attente pour les tests (`awaitReady(délai)` ou par le kit : à trancher à l'étape 3, sans attente active sur le thread principal hors tests).
10. **Hors des formes** : clips non appliqués (déjà signalés), dégradés en couleur moyenne, marqueurs, texte, images : comme la lecture (ignorés et signalés). Coutures d'anticrénelage entre deux formes voisines qui partagent une arête (« conflation ») : acceptées et documentées, comme tout rendu par franges.

## Étapes (un commit chacune)
1. **Plan** : ce fichier tel quel.
2. **Géométrie sans GL** : `SVGGeometry` + son constructeur (`SVGGeometryBuilder`, réutilisable sans allocation une fois grandi, un par worker) dans `_2D/svg/internal` ; factoriser avec `PathShape`/`PathRenderer` ce qui est commun (remplissage + frange + contour + tirets d'un `VectorPath` en `StrokeGeometry`), sans changer leur rendu. Couleur moyenne d'un `SVGGradient`. Tests sans GL (`SVGGeometryTest`) : ordre des éléments et `paint-order`, formes masquées (`display`, `visibility`) absentes, opacités cumulées, transformation cumulée (`<use>`, groupes), tirets en unités du document, contour `non-scaling-stroke` marqué, `currentColor` laissé dynamique, couleur moyenne d'un dégradé (arrêts, opacités, un arrêt), boîte et octets, résultat identique à chaque construction ; chaque fichier de `SVGExportsTest` et chaque icône de la démo se construit sans exception à plusieurs niveaux. Peut être fusionnée seule.
3. **Cache et construction sur les workers** : `SVGGeometryCache`, budget dans `EngineConfig`. Tests sans GL avec un exécuteur manuel (`SVGGeometryCacheTest`) : niveau le plus proche en attendant, une seule construction par clé, LRU au-delà du budget, entrée dessinée dans la frame jamais lâchée, document remplacé lâché, échec = un WARNING et pas de reconstruction, arrêt du moteur pendant une construction (résultat ignoré, aucune ERROR).
4. **Format, shaders et `SVGRenderer`** : package `_2D/svg` (`package-info`, `module-info`, `PublicJavadocTest`, `ApiStatusTest`, `ModuleDescriptorTest`, `KitApiTest` si besoin), `BatchFormats.SVG` dans `engineFormats()`, entrées de `shaders.json`, `EngineResources` (noms des shaders), `SVGRenderer` (écriture dans le lot, dessin seul, culling, couleurs, API de la décision 9). Tests : `BatchFormatTest`/`EngineShadersGLTest` (programme conforme), `ShapeCullBoundsTest` ou équivalent pour la boîte ; test GL du kit `SVGRendererGLTest` : `off` = regroupé au pixel près dans chaque mode, plusieurs fichiers de même état en un appel, rien avant la première géométrie puis dessin, niveau voisin dessiné pendant une construction, `currentColor` et opacité, `non-scaling-stroke` à deux zooms, culling = sans culling au pixel près ; ajout du renderer à `ViewCullingGLTest` ; aucune allocation par dessin (`Allocations`).
5. **Outils** : commande `svg cache` (entrées, octets, budget, constructions en cours ; `svg cache budget <Mio>`, niveau `DEV`, syntaxe déclarée) et compteurs dans `stats` (octets du cache, constructions par frame, niveaux voisins dessinés) ; `SVGGenComTest` complété.
6. **Démo et échelle** : scène `SVGScene` (icônes de la démo à plusieurs échelles, caméra zoomée, teinte par `currentColor`, opacité, contour en tirets, contour `non-scaling-stroke` ; `DemoCamera.free(this)`), inscrite dans `DemoScenes` ; scène `ReferenceSVG2D` et ses images dans les deux séries (machine de l'utilisateur, `linux-mesa-llvmpipe` par `python tools/references.py --from-ci`), relues avant le commit ; cas `svg` de `BatchStress2D` (N icônes mêlées de la démo, même image par mode), seuils dans `tools/stress.py` après mesure, `BatchStress2DGLTest` (mêmes octets alloués par frame à 8 000 qu'à 2 000, mode `off` = regroupé). Fichiers de démonstration : ceux de la démo (déjà écrits pour le projet) ; tout nouveau fichier écrit pour le projet ou noté dans `licence.md`. Vérification en jeu : `python tools/scenario.py "scene SVGScene" wait-loaded "?gl summary" "input key hold D" "input scroll 3" "?camera" "svg cache"` et `leakcheck SVGScene`.
7. **Docs** (liste ci-dessous) et section « Bilan ».

## Démo
- `SVGScene` (nouvelle, dans `DemoScenes` avec sa description, test de fumée) : elle deviendra la scène d'acceptation du point SVG, complétée par les objectifs suivants (dégradés, clips, animation, texture, GUI).
- `ReferenceSVG2D` (nouvelle, images de référence) ; cas `svg` de `BatchStress2D`.

## Documents à mettre à jour à la fin
- `architecture.md` : nouvelle partie « Rendu SVG » (géométrie, cache, format `SVG`, renderer, limites : opacité de groupe multipliée, dégradés en couleur moyenne, clips ignorés, coutures) ; formats du lot ; coût CPU mesuré.
- `debug-tools.md` : commande `svg cache`, compteurs de `stats`, cas `svg` de `stress.py`.
- `decisions.md` : SVG écrit par sommets dans le lot depuis une géométrie partagée construite sur les workers (pourquoi pas une géométrie GPU instanciée), couleurs lues à l'écriture.
- `current.md` : retirer l'objectif `SVGRenderer` (ou le réduire à son reste) ; reporter dans « Éléments modifiables » que les transformations s'écrivent dans `aModel*` sur le CPU, dans « SVG en texture » le rendu exact de l'opacité de groupe.
- `later.md` : géométrie GPU instanciée par fichier si les mesures du cas `svg` le demandent ; niveau de détail par élément ; coutures entre formes voisines.
- `CLAUDE.md` : tests couverts (`SVGGeometryTest`, `SVGGeometryCacheTest`, `SVGRendererGLTest`, cas `svg`, `ReferenceSVG2D`).
- `licence.md` si un fichier de démonstration est ajouté.
- **Supprimer ce plan** (fait par `/pr-ml`).

## Hors périmètre
- Dégradés, contour semi-transparent sans double couleur, clips, éléments modifiables, SMIL, SVG en texture, SVG dans la GUI, page du manuel : objectifs suivants de `current.md`.
- Opacité de groupe exacte : avec « SVG en texture » (`current.md`).
- Géométrie GPU instanciée par fichier : `later.md`, seulement si le cas `svg` de `BatchStress2D` le justifie.
- Texte, filtres, masques, marqueurs, images : `later.md`, « Rendu SVG : suites ».

## Questions restantes
- Forme exacte de l'attente pour les tests (`awaitReady(délai)` sur `SVGRenderer`, ou attente du kit sur le cache) : à trancher au début de l'étape 4.

## Modèles recommandés
- Étapes 2 à 4 (géométrie, cache concurrent, format et shaders, rendu au pixel près) : **Claude Opus 5.5, effort `high`** (modèle durable, concurrence workers/thread principal, GLSL partagé avec les formes).
- Étapes 5 et 6 (commande, démo, références, stress) : **Claude Sonnet 5.5, effort `medium`**.
- Étape 7 (docs) : **Claude Sonnet 5.5, effort `medium`**.
- Discussion B (`/pr-ml`) : **Claude Opus 5.5, effort `high`** (gros diff GL et concurrent à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/svg-renderer-lot-2d.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/rendu-svg-lot`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`SVGScene` : netteté des icônes en zoomant et dézoomant, changement de niveau sans saut visible, teinte et opacité, contour en tirets, contour `non-scaling-stroke` constant à l'écran ; `BatchStress2D` cas `svg`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/rendu-svg-lot`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan » (`SVGScene`, cas `svg` de `BatchStress2D`).

## Bilan
**Fait** (branche `feature/rendu-svg-lot`, un commit par étape) : plan ; géométrie sans GL (`SVGGeometry`, `SVGGeometryBuilder`, `PathStrokes` commun avec `PathRenderer`/`GeometricShape2DRenderer`, `StrokeGeometry.Builder.write*`) ; cache par moteur sur les workers (`SVGGeometryCache`, `EngineConfig.setSVGGeometryBudget`, attente du kit dans `TestEngine.loadUntilDone`) ; format `BatchFormats.SVG`, programmes `svg2D`/`svg2DBatch`, `SVGRenderer` (lot, dessin seul, culling, couleurs, `prepare`/`isReady`) ; commande `svg cache [budget <Mio>]` et compteurs `svgBuildsPerFrame`, `svgNearestDrawsPerFrame`, `svgCacheBytes` de `stats` ; `SVGScene`, `ReferenceSVG2D` et ses références, cas `svg` de `BatchStress2D` (`tools/stress.py`, `BatchStress2DGLTest`), fichier de démonstration `outline.svg` ; docs.

**Écarts au plan et raison**
- Question restante tranchée par l'utilisateur : attente du kit (`loadUntilDone`/`untilLoaded` attendent les constructions en cours) ; côté jeu `prepare()` + `isReady()`, sans attente bloquante dans la bibliothèque.
- Pas de `svg2DF.glsl` : le fragment shader des formes géométriques (`2D/shape/stroke2DF.glsl`) sert tel quel (mêmes sorties du sommet) ; `stroke2DVertex.glsl` a gagné `strokeVertexWith(…, worldPerPixel)`, `strokeVertex` l'appelle avec le pixel de la caméra : rendu des formes inchangé (références et tests au pixel).
- `aStroke.x` = épaisseur entière, pas la demi-épaisseur (le code commun des contours prend l'épaisseur) ; format de 84 octets par sommet (≈ 80 prévus).
- Culling testé dans `SVGRendererGLTest` (qui a la source de fichiers et le loader SVG) en réutilisant `ViewCullingGLTest.assertCullingChangesNoPixel` (rendue package-private) plutôt que dans `ViewCullingGLTest` ; pas d'équivalent de `ShapeCullBoundsTest` : la boîte est testée sans GL par `SVGGeometryTest` (onglets compris) et au pixel par ce test GL sous les sept vues.
- Cas `svg` de `BatchStress2D` à N = 1 000 (pas 16 000) et allocations comparées à 250 et 1 000 fichiers (pas 2 000 et 8 000) : chaque sommet est écrit à chaque dessin, ≈ 72 Ko par petite icône, 72 Mo par frame à 1 000 icônes. La mesure (1 000 icônes ≈ 58 ms de `renderCpuMs`) justifie la géométrie GPU instanciée par fichier : inscrite dans `later.md` avec les chiffres, signalée à l'utilisateur.
- `ReferenceImagesGLTest` : après les commandes d'une vue, une frame puis `loadUntilDone` avant la capture (les niveaux demandés par le zoom construits), pour toutes les scènes de référence (sans effet sur les autres).
- Bug trouvé et corrigé dans le code de la branche (commit à part, test qui le reproduit) : `prepare()` avant le premier dessin demandait le niveau d'une taille de 1 (la taille ne suivait le document qu'au dessin).
- Approximations documentées (`architecture.md`, Rendu SVG, Limites) : contour `non-scaling-stroke` et frange sous une transformation anisotrope mesurés au plus grand pixel, tirets d'un contour `non-scaling-stroke` en unités de la forme, modèle non affine dessiné par sa partie affine.
- Bug existant relevé hors du sujet, corrigé à la demande de l'utilisateur (commit à part) : `tools/stress.py` envoyait `window vsync off` (refusé : `true`/`false` attendu), les mesures tournaient donc avec la vsync de la configuration.

**Vérifié et comment**
- `mvn -o -q test` (tous les modules) vert après chaque étape ; `python -m unittest discover -s tools/tests` ; `python tools/manual.py build` (Javadoc avec doclint, manuel) sans avertissement.
- `SVGRendererGLTest` : seul = `orphan` = `ring` = `instanced` à 0 pixel près (10 fichiers tournés, étirés, en miroir, teintés, estompés, sans anticrénelage ; et sous les sept vues du culling) ; fichiers en un appel ; `non-scaling-stroke` ≈ 4 pixels à zoom 1 et 2, contour en unités 4 puis 8 ; aucune allocation par dessin (`Allocations`).
- En jeu (`scenario.py`) : `SVGScene` chargée sans problème, `svg cache` (5 fichiers, niveaux par taille, constructions finies), `stats` (9 dessins en 2 appels après déplacement), caméra par `input key hold D` et `input scroll 3` (niveaux suivants construits) ; `leakcheck SVGScene` : aucune fuite.
- Références de `ReferenceSVG2D` (vues `default`, `zoom`, `rotation`) de la machine de l'utilisateur générées et relues ; série `linux-mesa-llvmpipe` récupérée de la CI (`python tools/references.py --from-ci`, exécution où seule leur absence échouait) et relue : même image à l'œil.
- `tools/stress.py --case svg` trois fois : `svg-1k` 58,4 ms, `svg-1k-10%` 9,6 ms (médianes) ; seuils = + 15 %.

**À vérifier à la main** (`python tools/scenario.py "scene SVGScene"` ou le menu de la démo)
- `SVGScene` : netteté des icônes en zoomant et dézoomant (molette), changement de niveau sans saut visible (texte en haut à gauche : niveau de la plus grande pièce, « drawn while it builds » un instant) ; teintes des cœurs, boutons estompés ; tirets du contour ; croix et anneau de `outline` (contour `non-scaling-stroke`) de même épaisseur à l'écran à tout zoom, alors que le cadre en tirets grossit ; engrenage qui tourne sans scintiller.
- `BatchStress2D` : F trois fois (mode `svg`), M pour changer le mode du lot (même image), Page Up / Page Down (le coût par icône se voit dans le texte des compteurs).
