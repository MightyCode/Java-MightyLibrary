# Aplatissement rogné à la vue (fort zoom des chemins et des SVG)

**Statut : validé.**

Décisions prises :
- Géométrie dépendante de la vue tenue **par renderer** (une région rognée, pas de tuiles partagées).
- Rognage dans `PathFlattener` (générique), utilisé par le SVG, puis par `PathRenderer` dans une dernière étape.
- **Plafond de niveau à la précision des `float`** ; au-delà, la géométrie du niveau plafond est agrandie (*overzoom*). Recentrer l'origine sur la région : hors périmètre.
- Géométrie d'instance rognée sur la même région ; son dépassement de la borne du découpage retenu (le renderer ne demande plus ce niveau), un seul WARNING. Construction sur les workers : hors périmètre.
- Seuil : le rognage commence quand la boîte du document au niveau dépasse deux fois la région sur un axe.
- Région : 3 × 3 cellules calées sur une grille, refaite quand le centre de la vue change de cellule.
- Longueur d'une courbe remplacée par sa corde : sa longueur vraie, calculée en `double`, indépendante de la région.
- Mode texture inchangé (image agrandie au-delà de la taille de texture maximale), noté dans `limites.md`.

## Pour démarrer
- Lire : `docs/architecture/chemins-vectoriels.md` (« Aplatissement », « Niveaux de détail »), `docs/architecture/rendu-svg.md` (puces « Géométrie », « Cache », « Renderer », et ce qui touche la géométrie d'instance : Grep `instance`), `docs/architecture/rendu-formes-2d.md` (`PathRenderer`), `docs/limites.md` sections « Chemins vectoriels » et « Rendu SVG », `docs/tests.md` (Grep `graphics/path`, `svg`).
- Branche de sujet depuis `dev` : `feature/crop-to-view`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Niveaux** (`mightylib/.../graphics/path/PathDetail.java`) : niveau = ⌈log2(pixels par unité)⌉ dans [-60, 60], tolérance = 0,25 px / 2^niveau. Aucun plafond lié au document.
- **Aplatissement** (`graphics/path/PathFlattener.java`) : segments d'une courbe par la formule de Wang, plafonnés à `MAX_CURVE_SEGMENTS` (4 096) ; sortie `Polylines` avec la distance le long du sous-chemin (tirets, trims, `PathMeasure`). Il aplatit toujours tout le chemin.
- **Tessellateur** (`graphics/path/PathTessellator.java`) : borne `MAX_CUT_EDGES` (1 000 000) ; au-delà, un WARNING « would have more than 1000000 edges once cut at its crossings: not filled » et rien n'est rempli. L'appelant ne sait pas que le remplissage a échoué.
- **SVG** :
  - `SVGGeometryBuilder.build(document, level, name)` (`graphics/renderer/_2D/svg/internal`) construit tout le document au niveau ; la tolérance de chaque élément est divisée par l'échelle de sa transformation ; clips (`tessellator.fill(clipShapeLines…)`), contours convertis (`StrokeOutline.LevelPixel(level)`), frange extrudée par le shader en vrais pixels (`svg2DV.glsl`, `strokeVertexWith`) : un plafond de niveau ne rend pas les bords flous.
  - `SVGGeometryCache` : clé = `SVGData` + niveau, construit sur les workers, le niveau construit le plus proche dessiné en attendant, un échec retenu (niveau plus demandé), budget en octets (`EngineConfig.setSVGGeometryBudget`).
  - `SVGRenderer.level()` (vers la ligne 913) : niveau de l'échelle la plus forte de `model × inner` (× l'échelle des poignées) ; `aim(...)` pour le mode texture (images plafonnées à la taille de texture maximale par `SVGTextureSteps`).
  - Géométrie d'instance (`SVGRenderer.prepareInstance`, `SVGGeometryCache.buildInstance`, `SVGInstanceGeometry`) : construite **sur le thread principal**, reconstruite quand les poignées changent (à chaque image pour un bras animé), au niveau de la géométrie dessinée ; ses séries remplacent des indices de la plage du niveau.
- **Chemins du moteur** : `PathRenderer` / `PathShape` (`graphics/renderer/_2D/shape`) : géométrie propre au renderer, refaite quand le niveau, la taille, le point de référence, la règle ou le chemin changent (`PathShape.outdated`).
- **Défaut mesuré** (2026-12-19, `demo/.../svg/porthole.svg`, zone `instances` de `Vector2D`, géométrie statique entière) : niveau 0 : 1 588 sommets ; 10 : 44 000 (65 ms) ; 16 : 355 000 (430 ms) ; 20 et plus : ≈ 700 000 (≈ 2 s, plafond de 4 096 segments par courbe). Le bras animé sous le clip rond refait sa géométrie d'instance sur le thread principal à chaque image au niveau du zoom ; au-delà d'un zoom, il dépasse `MAX_CUT_EDGES` : WARNING à chaque image, bras non dessiné. La tolérance passe sous l'ULP des coordonnées (≈ 70 unités) vers le niveau 16.
- **Ailleurs** :
  - Skia (`PreChopPathCurves`, `CullTest`, `skgpu::tess`) : une courbe dont les points de contrôle sont hors de la vue élargie est remplacée par sa corde ; une courbe visible trop fine est coupée en deux (pile explicite, budget de coupes) ; la vue est élargie du rayon du contour ; refait à chaque dessin. [Tessellation.cpp](https://skia.googlesource.com/skia/+/main/src/gpu/tessellate/Tessellation.cpp), [TessellationPathRenderer.cpp](https://skia.googlesource.com/skia/+/main/src/gpu/ganesh/ops/TessellationPathRenderer.cpp).
  - cairo : une spline hors des limites devient une droite, les arêtes hors limites à gauche ou à droite deviennent des verticales sur le bord de la boîte (l'enroulement est gardé). [cairo-polygon.c](https://github.com/mozilla/gecko-dev/blob/master/gfx/cairo/cairo/src/cairo-polygon.c).
  - Vello : *cull bbox* : les lignes hors vue qui ne changent pas la couverture sont jetées, celles à gauche de la vue sont gardées pour l'enroulement ([vello#303](https://github.com/linebender/vello/issues/303)).
  - Inkscape : rognage à la zone visible élargie par le contour, origine recentrée dessus.
  - Cartes vectorielles (Mapbox, MapLibre) : géométrie par niveau et par tuile, tuiles agrandies au-delà du dernier niveau (*overzoom*).
  - Écueils documentés : un remplissage garde son enroulement (une corde, jamais un saut) ; la vue est élargie par le contour ; plafonner quand la vue seule reste trop fine.
- **Tests existants** : `PathDetailTest`, `PathFlattenerTest`, `PathMeasureTest`, `PathDasherTest`, `PathTessellatorTest`, `PathTessellatorClipTest`, `PathGeometryBenchTest` (`graphics/path`) ; `SVGGeometryTest`, `SVGGeometryCacheTest` (`svg/internal`) ; `SVGInstanceGeometryTest`, `SVGElementStatesTest` (`svg`) ; `EngineStatsTest` (compteurs `svgInstances`).

## Décisions
- **Nom** : « rognage à la vue » / *crop to view* (comme Skia), « région rognée » / *crop region*. Pas « LOD » ni « tuile », qui désignent déjà autre chose.
- **Rectangle** : `org.joml.Rectanglef` (JOML est déjà une dépendance), dans les unités du chemin.
- **Courbe hors du rectangle** (boîte de ses points de contrôle disjointe du rectangle) : remplacée par sa corde. Remplissage exact dans le rectangle, puisque la corde reste dans l'enveloppe convexe hors du rectangle. Distance le long du sous-chemin augmentée de la **longueur vraie** de la courbe : quadrature de Gauss-Legendre adaptative en `double`, indépendante du rectangle, pour que les tirets et les trims visibles ne sautent pas quand la région change.
- **Courbe visible plus fine que le plafond** : coupée en deux (t = 0,5) tant que la formule de Wang dépasse `MAX_CURVE_SEGMENTS`, les moitiés hors du rectangle remplacées par leur corde (pile explicite, budget de coupes comme Skia). Une courbe qui traverse la vue reste fine dans la vue.
- **Plafond de précision** : `PathDetail.maxLevel(extent)` = le plus grand niveau dont la tolérance reste au moins égale à 2 ULP de `extent` (la plus grande coordonnée en valeur absolue de la boîte, dans les unités où le chemin est aplati). Le facteur 2 est à confirmer par le test du hublot : plus de croisements en masse, vertex à moins d'un pixel près. Appliqué par `SVGRenderer` (boîte du document en unités de la racine) et `PathShape`.
- **Seuil du rognage** : un renderer passe à sa région quand la boîte du document au niveau (en pixels du niveau) dépasse deux fois la région sur un axe ; sinon, le niveau partagé d'aujourd'hui, inchangé (icônes, GUI).
- **Région** : cellule = taille de la vue (rectangle de clip [-1, 1]² ramené dans les unités de la racine par l'inverse de `worldToClip × model × inner`, puis sa boîte : rotations comprises) arrondie à une puissance de 2 en pixels du niveau ; région = 3 × 3 cellules autour de celle du centre de la vue ; refaite quand le centre change de cellule. Clé de cache = (`SVGData`, niveau, exposant de la cellule, cellule x, y).
- **Élargissement** : pour un contour, le rectangle est élargi de sa demi-largeur × max(1, `stroke-miterlimit`) pour une jointure en onglet, plus un pixel du niveau ; un `non-scaling-stroke`, de sa largeur en pixels. Par élément, le rectangle de la région est ramené dans ses unités locales (boîte du rectangle transformé par l'inverse de sa transformation) ; un clip est rogné de la même façon.
- **Boîtes** : la boîte d'une géométrie rognée reste celle du document (les cordes la gardent), pour le culling du lot ; la boîte `objectBoundingBox` vient du chemin, pas des polylignes : inchangée.
- **Géométrie d'instance** : construite sur la géométrie dessinée (niveau partagé ou région), donc rognée avec elle. Un dépassement de `MAX_CUT_EDGES` est signalé à l'appelant (`PathTessellator` rend un état au lieu du seul WARNING) ; le renderer retient alors le niveau en échec comme son plafond (il dessine le niveau plus grossier construit le plus proche, ne redemande plus ce niveau ni les plus fins), un seul WARNING par renderer qui nomme le fichier et le niveau.
- **Cache** : les régions sont des entrées du cache comme les niveaux (workers, dessinées dès qu'elles sont construites, la région précédente ou le niveau partagé le plus proche dessiné en attendant, lâchées par le budget, le rechargement, le déchargement) ; elles ne sont pas partagées entre renderers sauf même clé.
- **`PathRenderer`** : même rognage, géométrie refaite quand la cellule change (en plus des causes d'aujourd'hui), sur le thread principal comme aujourd'hui (coût borné par la partie visible).
- **Mode texture** : inchangé.
- **Compteurs** : `stats` gagne les régions SVG (tenues, constructions par seconde), comme `svgInstances`.

## Étapes (un commit chacune)
1. **Bornes** (fusionnable seule : règle déjà le blocage du hublot).
   - `PathDetail.maxLevel(float extent)` ; `SVGRenderer.level()` et `aim(...)`, `PathShape.level(...)` plafonnés par lui.
   - `PathTessellator` : état de dépassement lisible par l'appelant (`fill` rend un booléen ou un compteur, le WARNING reste pour la géométrie statique) ; `SVGGeometryBuilder.buildInstance` le remonte dans `SVGInstanceGeometry` ; `SVGRenderer.prepareInstance` retient le niveau comme plafond du renderer et prévient une seule fois.
   - Tests : `PathDetailTest` (`maxLevel` : valeurs aux bornes, extent 0, infini) ; `SVGGeometryTest` (le hublot n'a plus de croisement en masse au niveau plafond) ; `SVGInstanceGeometryTest` (dépassement signalé, pas de reconstruction au même niveau, un WARNING par `ILogListener`).
   - Vérification : `python tools/scenario.py "scene Vector2D" wait-loaded "zone instances" "camera main2D zoom 100000" "sleep:2" "?stats"` : plus de WARNING répété, temps de frame normal.
2. **Aplatisseur rogné** (`PathFlattener`) : `flatten(..., tolerance, Rectanglef crop, out)` (les surcharges actuelles inchangées), longueur vraie des courbes remplacées (nouvelle classe interne de `graphics/path`, ou `PathMeasure` si elle s'y range), coupe des courbes visibles trop fines. Tests `PathFlattenerTest` : dans le rectangle, mêmes points qu'aplati sans rognage à la tolérance près ; hors du rectangle, des cordes ; distances = longueurs vraies (à 1e-6 relatif) ; enroulement gardé (`FillChecks` : couverture identique dans le rectangle) ; budget de coupes ; une courbe qui traverse la vue reste à la tolérance dans la vue. Banc `PathGeometryBenchTest` : cas « cropped » (cercle de rayon 50 au niveau 16, vue de 2 000 px).
3. **Construction SVG rognée** : `SVGGeometryBuilder.build(document, level, crop, name)` et `buildInstance` avec la région (rectangle par élément, élargi par son contour, clips). Tests `SVGGeometryTest` : géométrie rognée de même boîte que l'entière, bien moins de sommets ; le hublot au niveau plafond rogné sur une vue de 2 000 px reste sous un nombre de sommets fixé par le test ; tirets visibles aux mêmes distances avec ou sans rognage.
4. **Régions dans le cache et le renderer** : clé de région dans `SVGGeometryCache` (demande, publication, voisin dessiné en attendant, budget, rechargement), choix du seuil et de la région dans `SVGRenderer`, instance construite sur la géométrie dessinée ; compteurs dans `EngineStats` et `stats`. Tests `SVGGeometryCacheTest` (région demandée une fois, région voisine ou niveau dessiné en attendant, lâchée par le budget, deux cellules = deux entrées) ; `EngineStatsTest` (clés nouvelles).
5. **`PathRenderer` rogné** : `PathShape` avec la cellule dans `outdated`, même seuil. Test sans GL sur `PathShape` (refaite au changement de cellule seulement, moins de sommets au fort zoom).
6. **Docs, démo, vérification finale** : documents ci-dessous, suite complète, `scenario.py` (zoom profond sur la zone `instances` et sur `paths` de `Vector2D`, déplacement de la caméra : `input key hold D`), `leakcheck Vector2D`, `manual.py build`, références d'images inchangées (`python tools/references.py`).

## Démo
- Aucune nouvelle scène ni zone : `Vector2D` (zones `instances`, `svg`, `paths`) montre déjà les cas ; le fort zoom se fait avec la caméra pilotée (`input scroll`, `camera main2D zoom …`). Si la zone `instances` a une aide (F1), y ajouter une ligne « zoom profond » seulement si une touche nouvelle est utile (a priori non).
- Manuel : une phrase dans la page anglaise des chemins et du SVG (zoom profond, plafond de précision), pas d'exemple nouveau.

## Documents à mettre à jour à la fin
- `architecture/chemins-vectoriels.md` : aplatissement rogné, longueurs vraies, plafond de précision (`PathDetail.maxLevel`), état de dépassement du tessellateur.
- `architecture/rendu-svg.md` : région rognée (seuil, cellules, clé, attente), plafond de niveau, instance rognée et plafond par renderer, compteurs.
- `architecture/rendu-formes-2d.md` : `PathRenderer` rogné.
- `debug-tools.md` : compteurs de régions dans `stats` ; vérification d'un zoom profond.
- `limites.md` : retirer de « Géométrie d'instance : coût » ce qui est fait (rien n'est fait sur les workers : garder la ligne) ; ajouter : recentrage de l'origine sur la région (zoom au-delà du plafond de précision) ; mode texture agrandi au-delà de la taille de texture maximale (bascule en vectoriel rogné si un jeu le demande) ; régions non partagées entre renderers du même fichier à des endroits différents ; arêtes hors région à gauche ou à droite non ramenées sur le bord (cairo) si un banc le demande. Relire les deux bugs relevés des contours aux niveaux fins (« Tirets fins d'une courbe fermée », « Contour bien plus large que le rayon ») : les garder s'ils restent.
- `docs/tests.md` : lignes des tests ajoutés ; plancher de couverture relevé (`tools/coverage_floor.json`).
- `decisions.md` : section du rendu vectoriel : « fort zoom = rognage à la vue par renderer, plafond à la précision des `float` », avec la raison (Skia, cairo, Inkscape).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Construction de la géométrie d'instance sur les workers : `limites.md`, « Géométrie d'instance : coût ».
- Courbes dans le fragment shader (Loop-Blinn, SDF) : `limites.md`, « Courbes dans le fragment shader ».
- Tuiles partagées entre renderers, recentrage de l'origine, mode texture rogné : `limites.md` (ajoutés à l'étape 6).
- Niveau de détail par élément : `limites.md`, « Niveau de détail par élément ».

## Questions restantes
- Aucune.

## Décisions prises en cours d'implémentation (2026-12-19)
- **Rectangle** : JOML 1.10.3 n'a pas `Rectanglef` (artefact `joml-primitives`) : type du moteur `graphics/path/PathCrop` (mutable, réutilisé).
- **Boîtes** : la boîte du document, celles des nœuds (pivots) et la boîte `objectBoundingBox` des dégradés viennent des sommets et des polylignes, pas du chemin. Une région est construite avec un **niveau partagé déjà construit du document comme référence** : elle reprend sa boîte et sa table des nœuds ; le cache construit d'abord le niveau partagé sous le seuil s'il n'y en a aucun. Boîte des dégradés en rogné : bornes exactes des courbes du chemin.
- **Éléments déplacés** (poignée ou animation, composition `C` ≠ identité) sur une géométrie rognée : éléments d'instance (`SVGInstanceOverrides`), reconstruits rognés par l'inverse de leur transformation composée.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Claude Opus 5.5, effort `high` (logique géométrique délicate, gros fichiers `SVGRenderer`, `SVGGeometryBuilder`, `SVGGeometryCache`).
- Discussion A, étapes 5 et 6 : Claude Sonnet 5.5, effort `medium` (reprise du modèle des étapes précédentes, docs).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (relire un gros diff géométrique au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/aplatissement-rogne-a-la-vue.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/crop-to-view`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Vector2D`, zones `instances`, `svg` et `paths` : zoom à la molette jusqu'au plus profond, déplacement de la caméra pendant le zoom ; observer : pas de saccade ni de WARNING répété, courbes lisses jusqu'au plafond puis agrandies, tirets qui ne sautent pas quand la caméra bouge, bras du hublot toujours dessiné). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/crop-to-view`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2026-12-19)
### Fait (un commit par étape)
1. **Bornes** : `PathDetail.maxLevel` ; `SVGRenderer.level()` (étendue du document : `Entry.extent()`), `aim(...)` et `PathShape.level(...)` plafonnés ; `PathTessellator` rend `false` à un refus, `refusalCount()`, `lastRefusal()`, `setWarnRefusals` ; `SVGInstanceGeometry.fillFailure()` ; plafond par renderer `SVGLevelCeiling` (un WARNING, `Entry.draw(niveau, plafond)`).
2. **Aplatisseur rogné** : `PathFlattener.flatten(…, PathCrop, out)`, `CurveLength` (Gauss-Legendre adaptative), `Polylines.addPoint(x, y, lisse, longueur)`, `PathDasher` qui marche une corde à sa longueur vraie ; banc `croppedToTheView`.
3. **Construction SVG rognée** : `SVGGeometryBuilder.build(document, niveau, PathCrop, référence, nom)`, instance rognée par la transformation composée de chaque élément, `PathBounds`.
4. **Régions** : clé de région dans `SVGGeometryCache` (`drawRegion`, `drawBuilt`, `box`), choix (`CropRegion`, déplacé en `shape/internal` à l'étape 5), éléments déplacés en instance sur une région, compteurs `svgRegions`.
5. **`PathRenderer` rogné** : `PathShape.choose`/`build` avec portée du contour, repère de la forme (projection × vue × `model` / taille), texture sur la boîte exacte du chemin.
6. **Docs** : `chemins-vectoriels.md`, `rendu-svg.md` (« Régions rognées »), `rendu-formes-2d.md`, `debug-tools.md`, `limites.md`, `tests.md`, `decisions.md`, manuel anglais (`svg-drawings.md`, « Cost »).

### Écarts au plan et raisons
- `PathCrop` (type du moteur) au lieu de `org.joml.Rectanglef` : JOML 1.10.3 ne l'a pas (décision de l'utilisateur).
- Boîte, table des nœuds (pivots) d'une région reprises d'un **niveau entier de référence**, boîte des dégradés exacte (`PathBounds`) : elles venaient des sommets et auraient bougé avec la région (décision de l'utilisateur).
- **Éléments déplacés** (poignée ou animation) sur une région : éléments d'instance rognés par leur composition, sinon leur partie visible pouvait être une corde (décision de l'utilisateur).
- **Coupe des courbes vues aussi pour leur taille** (`CROP_SPAN` = 4, `MIN_SPLIT_SEGMENTS` = 8), pas seulement au-delà de 4 096 segments : sans elle, une courbe qui touche la vue restait entière (gain ×2 seulement) (décision de l'utilisateur).
- **Vue hors du document** (`OUTSIDE`) : le niveau déjà construit le plus proche du repli, sans rien demander : des dizaines de renderers hors vue construisaient sinon des niveaux fins.
- Les clips d'une géométrie d'instance ne sont pas rognés (inscrit dans `limites.md`).

### Vérifié
- Tests ajoutés (liste dans `docs/tests.md`) ; suite complète `mvn -o -q test` verte (références d'images comprises : `ReferenceImagesGLTest`, inchangées) ; `python -m unittest discover -s tools/tests` (184) ; `manual.py build` ; `leakcheck Vector2D` : no leak ; couverture 90,53 % (plancher 90 gardé).
- En jeu (`scenario.py`) : zoom 1 000 sur le bord du hublot (`instances`) : `svgRegions.held` 1 à 2, ≈ 10 ms de rendu dont ≈ 8 ms de géométries d'instance animées (hors vue comprises), plus de WARNING répété ; zone `paths` au bord de l'anneau : 70 fps, 5,6 ms, bord juste (capture vérifiée après correction du repère `/ taille`).
- Hublot au niveau plafond 13 : 124 355 sommets entier, 28 178 rogné sur 2 000 px de son bord ; banc : disque au niveau 16, 4,3 ms entier, 0,035 ms rogné.

### Relevé hors sujet
- *(bug relevé, `limites.md`)* mode texture au fort zoom : les renderers de `svg-texture` hors vue font des images de 32 768² à chaque frame (1,5 à 2 s par frame, « GL out of memory »).

### À vérifier à la main (utilisateur)
- Scène `Vector2D`, zones `instances`, `svg` et `paths` : zoom à la molette jusqu'au plus profond, déplacement de la caméra pendant le zoom (`D`, glisser) ; observer : pas de saccade ni de WARNING répété (hors les premières secondes dues au mode texture ci-dessus), courbes lisses jusqu'au plafond puis agrandies, tirets qui ne sautent pas quand la caméra bouge (zone `dashes` et anneau à tirets de la pièce), bras du hublot toujours dessiné, pivots des poignées immobiles (zone `elements`).
