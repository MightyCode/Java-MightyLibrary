# Plan — Rendu SVG : dégradés

**Statut : validé** (premier objectif de « Rendu SVG : suites » de `later.md` ; à implémenter après le point en cours « Entités et scripts Lua », sauf décision contraire de l'utilisateur au début de la discussion A).

Décisions prises :
- Les dégradés lus (`SVGGradient`) sont dessinés par le lot 2D, dans la même série que les couleurs pleines : **une table des dégradés partagée par moteur** (textures sur le GPU), le sommet porte seulement un numéro de ligne.
- Le format reste valable quand la géométrie passera sur le GPU (« Géométrie GPU instanciée par fichier », objectif suivant recommandé) : le numéro de dégradé est une donnée fixe de la géométrie, pas une valeur calculée à chaque dessin.
- Interpolation des couleurs **en sRGB** quel que soit le mode de couleur du moteur (défaut SVG `color-interpolation: sRGB`, ce que montrent Inkscape, Figma et les navigateurs), **prémultipliée par l'alpha** (comme `AverageColor` aujourd'hui et CSS Images 4 : pas de gris vers un arrêt transparent).
- Dégradé radial à deux cercles de SVG 2 (`fx`, `fy`, `fr` ; foyer hors du cercle = cône, comme les navigateurs).
- Table pleine : la couleur moyenne actuelle sert de repli (un WARNING une fois par moteur), rien n'échoue.

## Pour démarrer
- Lire dans `docs/architecture.md` : « SVG » (surtout Cascade et Références : `SVGGradient`), « Rendu SVG », « Lot de dessins 2D » (états, `MaterialBatchPart`, formats), « `Material` » ; dans `docs/decisions.md` les lignes « SVG : lecteur maison… » et « Fichier SVG écrit par sommets… » ; `docs/tests.md` par extraits (Grep `SVG`) ; `utils/colorSpace.glsl`.
- Branche de sujet : `feature/svg-gradients`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` à chaque étape ; vérifier en jeu avec `tools/scenario.py` (une fenêtre s'ouvre chez l'utilisateur : le prévenir).

## Contexte : ce qui existe
- **Lecture** (`mightylib/.../resources/svg`) : `SVGGradient` (immuable : `type()` linéaire/radial `ESVGGradientType`, `units()` `ESVGUnits` `USER_SPACE_ON_USE`/`OBJECT_BOUNDING_BOX`, `transform()` = `gradientTransform`, `spread()` `ESVGSpread`, `x1..y2`, `cx`, `cy`, `r`, `fx`, `fy`, `fr`, arrêts `stopOffset`/`stopColor` (0xRRGGBBAA)/`stopOpacity`, triés et bornés, `href` résolu, `currentColor` des arrêts résolu). `SVGPaint` de type `ESVGPaintType.GRADIENT` porte `gradient()` (et `fallback()`). Tests de lecture : `SVGGradientsTest`. `color-interpolation` est ignoré sans rien dire (`SVGStyleBuilder`, liste des indices de rendu).
- **Géométrie** (`graphics/renderer/_2D/svg/internal`) : `SVGGeometryBuilder.resolvePaint` (≈ l. 292) change un dégradé en `ESVGPaintType.COLOR` de couleur `AverageColor(gradient)` (≈ l. 336, intégrale exacte, couleurs pondérées par l'alpha). `SVGGeometry` (immuable, partagée par toutes les instances d'un document à un niveau) : parties `PART_STRIDE` (élément, sorte, sommets…), `Element` (transformation de la forme vers la racine, `type(kind)`/`color(kind)` de remplissage et de contour, opacités, épaisseur). Les couleurs ne sont pas dans les sommets : lues des éléments à l'écriture. Tests : `SVGGeometryTest`, `SVGGeometryCacheTest` (`mightylib/src/test/java/.../graphics/renderer/_2D/svg/internal`).
- **Cache** `SVGGeometryCache` (un par moteur, thread principal) : construit sur les workers, publie sur le thread principal, lâche les entrées d'un document remplacé ou déchargé, budget en octets, jamais un niveau dessiné dans la frame courante.
- **Renderer** `SVGRenderer` : `writeBatchDraw` (≈ l. 400) et le remplissage de son `Mesh` seul (≈ l. 561) écrivent chaque sommet au format `BatchFormats.SVG` (84 octets : `aBase`, `aExtrusion`, `aCoverage`, `aPaint`, `aModel0`, `aModel1`, `aColor` int, `aStroke`). Shaders : `2D/svg/svg2DV.glsl` (`SHAPE_BATCH`, `strokeVertexWith` de `utils/stroke2DVertex.glsl`, qui calcule `local` = position dans l'espace de la forme) et `2D/shape/stroke2DF.glsl` (commun aux formes géométriques : couverture par sorte, `shapeFillColor()`). Test GL : `mightylib-test/src/test/java/.../SVGRendererGLTest.java`.
- **État GL partagé** : `IGLSharedState` dans `GLResources` (exemples `BatchStateTable`, `TexturePlaceholders`, `graphics/internal/SharedObjects`). Le lot compare les textures d'une part de matériau par identité et `version()` : une même texture pour tous les fichiers ne coupe pas la série.
- **Démo** : `SVGScene`, `ReferenceSVG2D` (`demo/.../scenes/`), icônes `demo/src/main/resources/assets/demo/svg/` : `coin.svg` et `heart.svg` ont des dégradés (dessinés aujourd'hui en couleur moyenne). Banc : cas `svg` de `BatchStress2D` (`tools/stress.py`).
- Autres moteurs : Unity Vector Graphics range les dégradés dans une texture d'atlas commune (réglages dans les premières colonnes, rampes ensuite) ; Godot rastérise le SVG en texture à l'import (ThorVG) ; resvg/Skia calculent le paramètre du dégradé par pixel. Notre modèle suit Unity (table partagée), avec le calcul par fragment de resvg.

## Décisions
1. **Table des dégradés** (`SVGGradientTable`, `graphics/renderer/_2D/svg/internal`, `IGLSharedState` de `GLResources`, une par moteur et contexte partagé) : deux textures de même nombre de lignes, **une ligne par dégradé peint** (couple dégradé × forme, car `objectBoundingBox` dépend de la boîte de la forme) :
   - rampes : `GL_RGBA8` (non sRGB : valeurs sRGB brutes, filtrage linéaire entre texels donc en sRGB), 256 texels par ligne, alpha droit après interpolation prémultipliée ;
   - paramètres : `GL_RGBA32F`, 3 texels par ligne : matrice 2×3 espace de la forme → espace du dégradé (unités, boîte, `gradientTransform` inversée), type, `spreadMethod`, foyer `fx`, `fy`, `fr` et rayon exprimés dans l'espace du dégradé.
2. Lignes **allouées par entrée du cache** (document × niveau) à la publication sur le thread principal, rendues quand le cache lâche l'entrée (au début de frame, jamais pendant une frame où elle est dessinée) ; liste de lignes libres ; textures agrandies en doublant (copie miroir sur le CPU renvoyée), `version()` incrémentée ; plafond = `min(GL_MAX_TEXTURE_SIZE, 16 384)` lignes. Au-delà : couleur moyenne pour cette entrée, un WARNING `resources` une fois par moteur. Octets comptés (`stats`).
3. Le **worker** calcule tout ce qui ne demande pas GL : rampe (256 × 4 octets) et paramètres (12 `float`) de chaque dégradé peint, rangés dans la géométrie (`SVGGeometry.gradientRamps()`, `gradientParams()`, `gradientCount()`) ; `Element` garde le numéro local de dégradé par sorte (`gradient(kind)`, -1 sinon). Le cache garde la table locale → ligne globale de l'entrée (`int[]`).
4. **Sommet** : nouvel attribut `aGradient` (int) au format `SVG` (88 octets) = ligne + 1, 0 = couleur pleine. Pour une partie en dégradé, `aColor` = blanc × alpha des opacités (forme, groupe, renderer) : la couleur finale = rampe × `aColor`. `setCurrentColor` n'agit pas sur un dégradé (`currentColor` des arrêts résolu à la lecture, comme en SVG).
5. **Fragment** : nouveau `2D/svg/svg2DF.glsl` ; la couverture par sorte de `stroke2DF.glsl` va dans `utils/strokeCoverage.glsl`, inclus par les deux (rendu des bords identique par construction). `svg2DV.glsl` passe `local` (varying) et la ligne (`flat`). Le fragment lit les paramètres par `texelFetch`, calcule `t` (linéaire : projection ; radial : équation des deux cercles, résultat de plus grand `t` avec rayon ≥ 0), applique `spreadMethod` (`pad` borne, `reflect` miroir, `repeat` `fract`), lit la rampe au centre des texels (`(t × 255 + 0,5) / 256`, coordonnée verticale au centre de la ligne ; `repeat` : interpolation entre dernier et premier texel faite à la main), puis convertit selon `utils/colorSpace.glsl` (valeur sRGB → espace du dessin). Programmes `svg2D` et `svg2DBatch` prennent `svg2DF.glsl` ; seul et lot restent identiques au pixel.
6. **Matériau** : les deux textures de la table aux canaux 1 et 2 du matériau de chaque `SVGRenderer` (mêmes objets pour tous : aucune série coupée) ; dessiné seul, mêmes canaux.
7. **Cas limites** (SVG 1.1 et 2) : linéaire de longueur nulle ou radial de rayon nul = dernier arrêt sur toute la forme ; `objectBoundingBox` sur une forme de largeur ou hauteur nulle = peinture ignorée (rien dessiné pour elle) ; 0 arrêt = rien, 1 arrêt = couleur (déjà à la lecture) ; matrice de dégradé non inversible = dernier arrêt ; contour en dégradé = boîte du **remplissage** (règle SVG). `color-interpolation="linearRGB"` reste ignoré (noté dans `later.md`).
8. **Référence sur le CPU** : `SVGGradientMath` (package-private du package `internal`, sans GL) fait les mêmes calculs que le shader (`t(x, y)`, spread, échantillonnage de la rampe) : il sert aux tests sans GL et de valeur attendue aux tests GL.

## Étapes
1. **Plan** : premier commit, ce fichier tel quel.
2. **Rampes et paramètres sur le CPU** (sans GL, fusionnable seul) : `SVGGradientMath` (rampe 256 texels interpolée en sRGB prémultiplié, arrêts étendus en pad ; matrice espace de la forme → dégradé pour les deux unités ; paramètres radiaux SVG 2 ; `t` et spread ; cas limites de la décision 7). Tests `SVGGradientMathTest` : rampes (arrêts confondus, arrêt transparent sans gris, opacité d'arrêt), `t` linéaire et radial sur des points connus, foyer au centre = radial simple, `fr` > 0, foyer hors du cercle, `pad`/`reflect`/`repeat`, `objectBoundingBox` + `gradientTransform` (rotation, échelle anisotrope), longueur ou rayon nul, boîte nulle, matrice non inversible ; moyenne de la rampe ≈ `AverageColor` (cohérence).
3. **Géométrie** (sans GL) : `SVGGeometryBuilder.resolvePaint` garde les dégradés (`ESVGPaintType.GRADIENT`), calcule rampe et paramètres par dégradé peint (boîte du remplissage de la forme, transformation de la forme), les range dans `SVGGeometry` ; octets estimés comptés ; `AverageColor` gardée (repli, valeur de `Element.color(kind)` pour un dégradé). Tests dans `SVGGeometryTest` : une forme à dégradé de remplissage et de contour donne deux dégradés locaux, `<use>` d'une même forme = deux lignes si les boîtes diffèrent en `objectBoundingBox`, une couleur pleine n'en donne aucun, octets.
4. **Table sur le GPU** : `SVGGradientTable` (décisions 1 et 2), allocateur de lignes sans GL séparé et testé (`SVGGradientRowsTest` : allocation, libération, réutilisation, agrandissement, plafond) ; branchement dans `SVGGeometryCache` (publication, abandon, rechargement, déchargement, `Engine.release`) ; textures par `GenDeleteResources` ; compteurs dans `stats` (`svgGradients.rows`, `.capacity`, `.bytes`) et dans la ligne `debug-tools.md` de `stats`. Tests : `SVGGeometryCacheTest` complété (lignes rendues quand l'entrée est lâchée, pas pendant la frame courante) ; `leakcheck SVGScene` sans fuite.
5. **Format, shaders, renderer** : `aGradient` dans `BatchFormats.SVG` et le `Mesh` seul ; `svg2DV.glsl`, `svg2DF.glsl`, `utils/strokeCoverage.glsl` (et `stroke2DF.glsl` qui l'inclut) ; `SVGRenderer` écrit `aGradient` et `aColor` (décision 4), canaux du matériau (décision 6). Tests GL (`SVGRendererGLTest` ou nouveau `SVGGradientsGLTest`, `captureDrawing`) : pixels à des points choisis = `SVGGradientMath` à une tolérance près, en mode linéaire et gamma ; seul = lot au pixel ; plusieurs fichiers à dégradés = une seule série (compteur de séries du lot) ; un fichier à dégradés qui bouge n'alloue rien (`Allocations`, comme `aMovingFileDrawnAloneAllocatesNothing`) ; formes géométriques inchangées (références d'images des scènes `Reference*` de formes rejouées sans écart). Vérifier en jeu : `python tools/scenario.py "scene SVGScene" wait-loaded "?gl summary" "?stats svgGradients"`.
6. **Démo et références** : fichier `demo/src/main/resources/assets/demo/svg/gradients.svg` écrit pour le projet (linéaire `pad`/`reflect`/`repeat`, radial avec foyer et `fr`, `objectBoundingBox` et `userSpaceOnUse`, `gradientTransform` tourné, arrêt transparent, contour en dégradé, groupe à opacité) ; une rangée de dégradés dans `SVGScene` (le test d'acceptation de la section, `later.md`), aide de la scène mise à jour ; `coin.svg` et `heart.svg` montrent leurs vrais dégradés ; `ReferenceSVG2D` : ajouter `gradients.svg` et **régénérer ses références** (`python tools/references.py`), vérifier l'écart à l'œil sur les images rendues avant de les accepter. Banc : `python tools/stress.py --case svg` avant (sur `dev`) et après : écart dû aux 4 octets de plus par sommet, noté dans `architecture.md`.
7. **Documents** (liste ci-dessous) ; ne pas supprimer ce plan ; section « Bilan ».

## Démo
Pas de nouvelle scène : `SVGScene` est le test d'acceptation de « Rendu SVG : suites » (`later.md`) et chaque objectif le complète ; `ReferenceSVG2D` garde la comparaison d'images. Fichier de démonstration écrit pour le projet (rien à ajouter à `licence.md`, sauf si un fichier extérieur est pris : licence notée).

## Documents à mettre à jour à la fin
- `architecture.md` : « Rendu SVG » (table des dégradés, `aGradient`, 88 octets, `svg2DF.glsl`, interpolation sRGB prémultipliée, cas limites, repli en couleur moyenne quand la table est pleine) ; « Limites » sans « dégradés en couleur moyenne » ; coût mesuré mis à jour.
- `decisions.md` : une ligne « Dégradés SVG : table partagée par moteur, numéro par sommet, calcul par fragment, interpolation en sRGB » avec le pourquoi (série non coupée, prête pour la géométrie GPU, fidèle aux outils de dessin).
- `debug-tools.md` : champs `svgGradients.*` de `stats`.
- `later.md` : retirer « Dégradés » de « Rendu SVG : suites » ; corriger le chapeau (plus de « dégradés en couleur moyenne ») ; ajouter dans la section : `color-interpolation="linearRGB"`, tramage des grands dégradés (bandes en 8 bits), dégradés pour les formes géométriques du moteur (`VectorShape2DRenderer`) par la même table ; « Géométrie GPU instanciée » : la table des dégradés existe déjà, les numéros vont dans la géométrie fixe.
- `docs/tests.md` : `SVGGradientMathTest`, `SVGGradientRowsTest`, ajouts de `SVGGeometryTest`, `SVGGeometryCacheTest`, test GL des dégradés, références de `ReferenceSVG2D` ; plancher de couverture relevé (`tools/coverage_floor.json`) dans le commit des tests.
- `current.md` : rien (point hors de `current.md`), sauf si l'utilisateur a fait du SVG le point en cours.
- Supprimer ce plan (discussion B).

## Hors périmètre
- `color-interpolation="linearRGB"`, tramage, dégradés des formes du moteur : notés dans `later.md` (ci-dessus).
- Dégradés en maille (SVG 2 `meshgradient`), `<pattern>` : déjà dans `later.md` (« Lecture du SVG : éléments… »).
- Opacité de groupe exacte : « SVG en texture » (`later.md`).
- Géométrie sur le GPU et instances : objectif suivant (`later.md`).

## Questions restantes
- Aucune. (Seule à confirmer au début : le calendrier, maintenant ou après le point Lua en cours.)

## Modèles recommandés
- Discussion A, étapes 1 à 5 (calculs des dégradés, table GPU et son cycle de vie, shaders identiques seul/lot) : **Claude Opus 5.5, effort high** — modèle de données durable, maths du radial à deux cercles, cycle de vie GL délicat.
- Discussion A, étapes 6 et 7 (démo, références, docs) : **Claude Sonnet 5.5, effort medium** — travail plus mécanique.
- Discussion B (`/pr-ml`) : **Claude Opus 5.5, effort high** — relire un diff GL et shaders au regard du plan.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/svg-degrades.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/svg-gradients`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`SVGScene` : rangée des dégradés, pièce et cœur, zoom molette et déplacement `D` sans bande ni couture nouvelle ; `ReferenceSVG2D` ; modes de couleur linéaire et gamma ; rechargement à chaud de `gradients.svg` modifié dans un éditeur). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/svg-gradients`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan ».

## Bilan
### Fait
- Étape 1 : le plan était déjà commité sur `dev` (aucun commit de plan sur la branche).
- Étape 2 : `SVGGradientMath` (rampe sRGB prémultipliée, paramètres, `t` linéaire et radial à deux cercles, spread, échantillonnage), `SVGGradientMathTest`.
- Étape 3 : la géométrie garde les dégradés (`ESVGPaintType.GRADIENT`, `Element.gradient(kind)`, `gradientRamps()`/`gradientParams()`/`gradientCount()`), tests dans `SVGGeometryTest`.
- Étape 4 : `SVGGradientRows` (sans GL, tenu par `SVGGeometryCache`, `SVGGradientRowsTest`, compléments de `SVGGeometryCacheTest`), `SVGGradientTable` (GL), `stats` `svgGradients.rows/.capacity/.bytes`.
- Étape 5 : `aGradient` (88 octets), `svg2DF.glsl`, `utils/strokeCoverage.glsl` (inclus par `stroke2DF.glsl`), renderer (lot et `Mesh` seul), `SVGGradientsGLTest`.
- Étape 6 : `gradients.svg` (démo, écrit pour le projet), rangée dans `SVGScene` et dans `ReferenceSVG2D` (références régénérées), `svg.batch` complété.
- Étape 7 : `architecture.md`, `decisions.md`, `debug-tools.md`, `later.md`, `tests.md` ; couverture 89,2 % des lignes (`tools/coverage.py`), plancher de 89 inchangé.

### Écarts au plan et raison
- **`AverageColor` changée** : elle n'interpolait pas en prémultiplié (couleur interpolée en droit pondérée par l'alpha), contrairement à ce que supposait le plan ; alignée sur la rampe (prémultipliée) pour la cohérence demandée. La moyenne d'un dégradé vers un arrêt transparent change (test mis à jour).
- **`"samplers"` dans `shaders.json`** (décision de l'utilisateur en cours d'étape 5) : des valeurs de sampler dans le matériau auraient fait de chaque `SVGRenderer` une part du lot (série coupée, contre la décision 6). Ajout générique : unité de chaque sampler fixée à l'édition des liens (`ShaderData.getSamplers()`, `ShaderLoader.entrySamplers`, `Shader`), commit à part.
- **Table liée par tous les renderers SVG**, avec ou sans dégradé : sinon les fichiers sans dégradé (matériau sans textures aux unités 1 et 2) coupaient la série des autres (`eachFileIsDrawnAsAloneInOneDrawCall`).
- **Textures de la table créées au démarrage du moteur** (`Engine`, après le lot 2D) : créées au premier dessin, le kit de test les comptait comme une fuite du test.
- **Pas de `version()` des textures** : leur identifiant GL ne change pas quand elles grandissent (`glTexImage2D` sur le même objet) ; `SVGGradientRows.version()` dit seulement quand renvoyer les textures entières.
- **Pas d'interpolation manuelle pour `repeat`** : avec `fract`, la position reste dans [0, 1[ et le filtrage ne passe jamais du dernier au premier texel ; la couture nette est celle de SVG.
- **Lignes rendues** : libres à la frame suivante (`beginFrame`), pas au début de la frame où le cache les lâche (même garantie : une ligne dessinée ne change pas avant la fin de sa frame).

### Vérifié et comment
- `mvn -o -q test` : tout passe sauf `ReferenceImagesGLTest.svgFiles` avant la régénération (attendu : pièce et cœur en vrais dégradés) ; références régénérées (`tools/references.py --update --module demo --test ReferenceImagesGLTest`), seules les 3 images de `ReferenceSVG2D` changent (formes géométriques identiques), vérifiées à l'œil.
- `SVGGradientsGLTest` : pixels = `SVGGradientMath` (±4/255) en linéaire et gamma, seul et en lot ; seul = lot ; fichiers avec et sans dégradés en un appel. `SVGRendererGLTest` : un appel pour tous les fichiers, aucune allocation par dessin en lot.
- En jeu : `scenario.py "scene SVGScene" … "?stats svgGradients"` : 17 lignes, 0 problème ; `leakcheck SVGScene` sans fuite ; capture de la rangée de dégradés vérifiée.
- Banc `python tools/stress.py --case svg` : `dev` 61,0 ms (1 000 visibles) et 9,3 ms (10 %) ; branche 66,8 puis 64,6 ms et 9,2/10,1 ms (≈ +6 à 9 % tout visible, sous le seuil de 67 ms) ; noté dans `architecture.md`.

### À vérifier à la main
- `SVGScene` : rangée des dégradés en bas à droite (pad, reflect, repeat, radial à foyer, dégradé tourné continu sur deux rectangles, halo transparent sans gris, contour en dégradé, ellipse du groupe estompé), pièce et cœurs ; zoom molette et déplacement `D` sans bande ni couture nouvelle.
- `ReferenceSVG2D` (rangée réduite en bas à droite).
- Modes de couleur linéaire et gamma : **F7** dans `SVGScene`, mêmes couleurs des dégradés opaques.
- Rechargement à chaud : modifier `demo/src/main/resources/assets/demo/svg/gradients.svg` (couleur d'un arrêt, `spreadMethod`) pendant `SVGScene`.
