# Plan — Démo : scène `Vector2D` (objectif « Vecteurs » de `current.md`)

**Statut** : à valider.

Décisions prises :
- Une seule scène `Vector2D` (groupe `VECTOR`, sorte `TESTBED`) à zones, fusion de `VectorShapes2D`, `VectorPaths2D` et `SVGScene` ; une classe par zone dans `scenes/vector/`.
- Caméra : `DemoCamera.free(this)` ; la caméra maison de `VectorShapes2D` (Alt + molette, Ctrl/Maj, R) disparaît, la rotation passe par la commande `camera main2D rotation <degrés>`.
- Touches X (unité des contours) et W (anticrénelage) sur toute la scène, SVG compris pour W.
- Info-bulle du renderer sous la souris dans toutes les zones.
- Dix zones : `shapes`, `strokes`, `points`, `lines`, `paths`, `curves`, `dashes`, `svg`, `gradients`, `clips` ; les jointures épaisses de `VectorPaths2D` (doublon de `lines`) sont retirées.
- État de X et W sur une ligne fixe à l'écran ; états des zones (niveau de détail de la spirale, de la plus grande pièce SVG) dans leur texte du monde.

## Pour démarrer
- Lire : `docs/architecture/demo.md` (zones `DemoZones`, `DemoZoneArea`, aide `DemoHelp`, règles de `DemoScenesTest`), `docs/architecture/entrees.md` (« Caméra 2D pilotée »), l'objectif « Vecteurs » de `docs/current.md`, la règle « Démo » et la règle de caméra de `CLAUDE.md`.
- Modèle à suivre : `Materials2D` et `scenes/materials/*Zone.java` (une classe `public final` par zone, rectangle de la zone reçu, `launch`/`display`/`update`/`unload`).
- Branche de sujet : `feature/demo-vector`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- `demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/VectorShapes2D.java` (616 lignes) : grille des formes à distance signée (une colonne par forme : pleine avec contour, contour seul, texturée), contours (`INNER`/`CENTERED`/`OUTER`, `WORLD`/`SCREEN_PIXELS`), points ronds et carrés (vague animée), zigzags par jointure × extrémité, lignes fermées et fines, flèches, polygones ; fond `GridRenderer` ; X = unité des contours (`stroke`/`applyStroke` : largeur monde et largeur pixels par forme), W = anticrénelage (touches physiques `GLFW_KEY_X`, `GLFW_KEY_Z`) ; info-bulle (`Hoverable` : boîte englobante `bounds(VectorShape2DRenderer)` dans le monde, `label(...)` = nom du renderer ; `updateTooltip` : `camera2D().transformPosition(mouse.pos())`, texte et `RoundedRectangleRenderer` sur `screenCamera2D()`) ; texte d'aide fixe `help` (touches + état X/W) ; **caméra maison** (`moveCamera`, `dragCamera`, `zoomAndTurnCamera`, `resetCamera`), contraire à la règle de `CLAUDE.md`.
- `scenes/VectorPaths2D.java` (265 lignes, `DemoCamera.free`) : lettres à trous, anneau (deux arcs), étoile sous les deux règles, cercles qui se recouvrent, spirale de cubiques (texte du niveau de détail et des triangles, mis à jour quand ils changent), jointures épaisses (doublon), tirets animés (cercle, polyligne, flèche, polygone, `dashOffset` modulo 2380), polygone aux arêtes croisées (`NON_ZERO`).
- `scenes/SVGScene.java` (152 lignes, `DemoCamera.free`) : pièce à quatre tailles (un niveau chacune, texte du niveau de la plus grande), cœurs teintés par `currentColor`, boutons estompés par l'opacité, engrenage qui tourne, fichiers en miroir et étirés, contour à tirets avec croix et anneau `non-scaling-stroke`, rangée de dégradés (pad, reflect, repeat, foyer, tourné, transparent, sur un contour, dans un groupe estompé), clips (tourné, sur un cœur, imbriqués, `evenodd`, `objectBoundingBox`, sur un contour à dégradé et un contour `non-scaling`) et contours semi-transparents qui se croisent ; géométries demandées d'un coup (`prepare`).
- Entrées dans `scenes/DemoScenes.java` (≈ l. 267, 288, 292) ; tables de `demo/src/test/java/.../scenes/DemoScenesTest.java` : `PENDING` (`VectorPaths2D`, `SVGScene` sous l'objectif `VECTOR` = « Vecteurs »).
- Tests : `demo/src/test/java/.../scenes/VectorShapes2DTest.java` (`theTooltipNamesTheRendererAtTheMouse`, `theRightButtonDragsTheCamera`, `theWheelZooms`, `theBoxOfATextFollowsItsPosition` avec sa scène `MovedTextScene`) ; caméra libre couverte par `mightylib/.../cameraComponents/FreeCamera2DComponentTest` ; test de fumée automatique sur toute entrée de `DemoScenes`.
- Restent à part, inchangées : `ReferenceSVG2D`, `ReferencePaths2D` (références d'images), `Stress2D`. Aucun exemple du manuel ne double ces scènes ; aucun nom dans `SmokeCases` ni dans les outils versionnés (`tools/scripts/` n'est pas suivi).
- Boîte d'Historia (`historia-vision-stone/docs/manques-moteur.md`) : vide au 2026-12-16, rien à ranger.

## Décisions
- Nom `Vector2D` (règle `<Groupe>2D`, groupe `VECTOR` « Vector drawing »), identifiant `demo:vector2d`.
- Package `scenes/vector/` : `ShapesZone`, `StrokesZone`, `PointsZone`, `LinesZone`, `PathsZone`, `CurvesZone`, `DashesZone`, `SVGZone`, `GradientsZone`, `ClipsZone`, et deux aides de la scène :
  - `VectorHover` (info-bulle) : liste de survolables (boîte dans le monde + libellé) que chaque zone remplit à son `launch` (`hover.add(renderer)` pour une forme : boîte calculée comme `bounds` aujourd'hui ; `hover.add(svgRenderer, nom du fichier)` pour un SVG : position et taille ; un élément qui tourne prend la boîte de son tour) ; le dernier ajouté est trouvé d'abord ; texte et fond sur `screenCamera2D()` ; méthodes de test `hoveredLabel()`, positions du texte et du fond.
  - `VectorStyle` (X et W) : les zones y inscrivent leurs formes avec leurs deux largeurs (`style.stroke(forme, largeurMonde, largeurPixels, couleur)`) et leurs renderers anticrénelés (formes et `SVGRenderer`) ; X bascule l'unité de toutes les formes inscrites (pas les SVG : leur `non-scaling-stroke` vient du fichier), W l'anticrénelage de tout ; ligne d'état fixe en haut à gauche (`screenCamera2D()`), « Strokes: world units · anti-aliasing: on ».
- Touches de la scène : X, W (physiques `GLFW_KEY_X`, `GLFW_KEY_Z`, nommées par `demoHelp.key(...)`) ; caméra et zones par `DemoCamera`/`DemoZones` ; Échap = menu. Aide : touches X et W, ligne « camera main2D rotation 25 turns the camera » en commandes.
- Textes d'état des zones dans leur texte du monde (`DemoZoneArea.text`), réécrits seulement quand la valeur change : `curves` (niveau de détail, triangles de la spirale), `svg` (niveau demandé et dessiné de la plus grande pièce).
- Fond : fond clair du monde de `DemoZones`, fond sombre de chaque zone par `DemoZoneArea` ; la `GridRenderer` de fond de `VectorShapes2D` (2400 × 1600, sous tout le monde) devient le fond de la zone `shapes` seule, à la taille de la zone (seule forme du moteur absente de la grille des formes : elle reste montrée et survolable).
- Description (≤ 250 caractères, deux phrases, sans touche), à ajuster au plafond : « The vector drawing of the engine in one world: shapes with smooth edges, strokes, points, lines, filled paths, curves and dashes, then SVG files with their gradients and clips. The mouse over a drawing names its renderer. » Lignes de zone ≤ 100 caractères, début avant « : » = titre.

## Étapes
1. **Plan** : ce fichier tel quel.
2. **`Vector2D` depuis `VectorShapes2D`** : `scenes/Vector2D.java` (scène : `DemoCamera.free`, `DemoZones.of`, `DemoHelp`, `VectorHover`, `VectorStyle`, appels des zones) ; `scenes/vector/VectorHover`, `VectorStyle`, `ShapesZone`, `StrokesZone`, `PointsZone`, `LinesZone` (contenu de `VectorShapes2D`, découpé, caméra maison supprimée) ; `VectorShapes2D.java` supprimé ; entrée de `DemoScenes` remplacée (description, quatre `.zone`). Test : `VectorShapes2DTest` → `Vector2DTest` (info-bulle : souris sur une forme de `shapes` après `zone shapes` ; boîte d'un `Text` déplacé gardée ; deux tests de caméra supprimés, couverts par `FreeCamera2DComponentTest`). Lancer `-pl demo -Dtest=Vector2DTest,DemoScenesTest,DemoHelpTest,DemoZonesTest`. Fusionnable seule.
3. **Zones `paths`, `curves`, `dashes`** depuis `VectorPaths2D` (jointures épaisses retirées) ; formes inscrites dans `VectorHover` et `VectorStyle` ; `VectorPaths2D.java` supprimé, son entrée de `DemoScenes` et sa ligne de `PENDING` retirées. Test : un cas de `Vector2DTest` (info-bulle sur un chemin de `paths`). Fusionnable seule.
4. **Zones `svg`, `gradients`, `clips`** depuis `SVGScene` (géométries demandées d'un coup gardées : `prepare` de chaque renderer au `launch`) ; `SVGRenderer` inscrits dans `VectorHover` (nom du fichier) et `VectorStyle` (anticrénelage) ; `SVGScene.java` supprimé, son entrée et sa ligne de `PENDING` retirées (constante `VECTOR` retirée si plus utilisée). Test : info-bulle sur un fichier de `svg` ; W coupe l'anticrénelage d'un `SVGRenderer` (lu par un accesseur de test). Fusionnable seule.
5. **Docs et vérification finale** : documents ci-dessous ; suite complète `mvn -o -q test` ; `python tools/scenario.py "scene Vector2D" wait-loaded "zone" "zone svg" "input key X" "input key Z" "?stats" "leakcheck Vector2D"` (adapter à `--help`) ; `python tools/manual.py build` (page `reference/demo-scenes.md` écrite par `ManualDemoScenesTest`).

## Démo
- Scène du groupe `VECTOR` : `Vector2D` seule (avec ses références `ReferenceSVG2D`, `ReferencePaths2D`, hors règle). Aucune nouvelle scène, aucun exemple du manuel.

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : `Vector2D` et ses dix zones dans « Scènes à zones », `scenes/vector/` dans la liste des sous-packages, `VectorHover`/`VectorStyle` en une ligne.
- `docs/architecture/rendu-formes-2d.md` : « Scènes `VectorShapes2D`, `VectorPaths2D` » → zones de `Vector2D`.
- `docs/architecture/rendu-svg.md` : « Scènes : `SVGScene` » → zones `svg`, `gradients`, `clips` de `Vector2D`.
- `docs/debug-tools.md`, « Vérifier une forme 2D » : scène `Vector2D`, `zone shapes`, caméra de la démo (plus d'Alt + molette), `camera main2D rotation 25`, X, `leakcheck Vector2D`.
- `docs/tests.md` : `VectorShapes2DTest` → `Vector2DTest` (info-bulle dans les zones des formes, chemins et SVG ; W sur un SVG ; boîte d'un `Text` déplacé).
- `docs/later.md`, « Rendu SVG : suites » : `SVGScene` → zones SVG de `Vector2D` (critère de fin, « Test d'acceptation »).
- `docs/current.md` : puce « Vecteurs » supprimée.
- `docs/limites.md`, `decisions.md`, `futur-discussion.md`, `CLAUDE.md` : rien de prévu (relire « Démo » de `limites.md`).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Rotation de la caméra libre au clavier ou à la souris (`FreeCamera2DComponent`) : non demandée ; la commande suffit.
- Contenu SVG nouveau (éléments animés, texture, GUI) : point « Rendu SVG : suites » de `later.md`, qui ajoutera ses zones à `Vector2D`.
- Bugs relevés des vecteurs (`limites.md`, « Chemins vectoriels », « Rendu SVG ») : inchangés.

## Questions restantes
- Aucune.

## Modèles recommandés
- Discussion A, étape 2 : Claude Opus 5.5, effort `high` (découpage en zones, deux aides communes à concevoir, caméra remplacée, test adapté).
- Discussion A, étapes 3 et 4 : Claude Sonnet 5.5, effort `medium` (déplacement de code dans le modèle posé à l'étape 2).
- Discussion A, étape 5 : Claude Sonnet 5.5, effort `medium` (docs, vérifications).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (relecture d'un diff de déplacement : rien de perdu entre les trois scènes et les zones).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-vecteurs.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-vector`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Vector2D` : Page Down sur les dix zones, X et W, info-bulle sur une forme, un chemin, un SVG, bords lisses au zoom et après `camera main2D rotation 25`, tirets et engrenage qui bougent). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-vector`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».
- **Avertissement : CI rouge avant cette branche** (relevé le 2026-12-16, à la fusion de `feature/svg-clip-strokes`, PR #161) :
  - `Stress2DGLTest` échoue sur la CI depuis la PR #160 : 7 tests sur 8, « Scene Stress2D/EmptyTestScene not loaded after 30000 ms » (`limites.md`, « Démo »). Il est vert en local.
  - Le dernier run de `feature/svg-clip-strokes` (49768422352, 68 min) est allé plus loin. Après `Stress2DGLTest`, toutes les classes de la démo ont échoué sur la même attente : 62 échecs (`DemoScenesSmokeGLTest`, `Sprites2DTest`, `Materials2DTest`, `VectorShapes2DTest`…). Le run précédent de la même branche, avant les corrections de la relecture, ne ratait que `Stress2DGLTest` et les références. Cause inconnue : blocage du moteur partagé des tests après `Stress2D` sous llvmpipe, peut-être une régression des corrections de #161 (pool de `SVGGeometryBuilder`, frange de la tête de flèche, sorte 3 du shader des contours).
  - Avant la PR : lire le run de `dev` 49773161261 (code de #161). Une cascade d'attentes de 30 s après `Stress2DGLTest` vient de là, pas de `Vector2D` : la signaler, et ne pas fusionner sans l'accord de l'utilisateur.
  - Le workflow n'a aucune limite de temps (un run bloqué dure jusqu'à 6 h), et le jeton de `gh` ne peut pas annuler un run (HTTP 403) : l'annulation se fait à la main sur GitHub.
  - Les références `linux-mesa-llvmpipe` de `ReferencePaths2D` et `ReferenceSVG2D` sont à jour sur cette branche (commit `e1843310`, pris de ce run). Si cette branche change une scène `Reference*`, les reprendre par `python tools/references.py --from-ci` après un échec de la CI.

## Bilan
- **Fait** : étapes 2 à 5, un commit chacune. `Vector2D` (groupe `VECTOR`, sorte `TESTBED`) remplace `VectorShapes2D`, `VectorPaths2D` et `SVGScene` ; dix zones dans `scenes/vector/` (`shapes`, `strokes`, `points`, `lines` à gauche, `paths`, `curves`, `dashes` au milieu, `svg`, `gradients`, `clips` à droite) ; `VectorHover` (info-bulle) et `VectorStyle` (X, W, ligne d'état) communs ; caméra libre de la démo, caméra maison supprimée ; objectif « Vecteurs » retiré de `PENDING` et de `current.md` ; docs prévues mises à jour.
- **Écarts au plan, et raison** :
  - Une aide de plus, `VectorCells` (package-private) : les cases de 150 × 110 et la taille par sorte de forme de l'ancienne `add(forme, colonne, rangée)`, partagées par `shapes`, `strokes` et `lines`.
  - W rend à une forme son propre anticrénelage au lieu de l'imposer : l'hexagone « sharp edges » le perdait après deux appuis dans `VectorShapes2D`.
  - Ligne d'état « Strokes: world units, anti-aliasing: on » (virgule au lieu de « · », absent des textes de la démo) sur un fond sombre : lisible sur le monde clair comme sur les zones sombres.
  - Le polygone aux arêtes croisées va dans `paths` (règle de remplissage) et non dans `dashes`.
  - Chemins et polygones de `paths`, `curves`, `dashes` placés par leur coin haut gauche (`EDirection.LeftUp`) : `PathRenderer` et `PolygonRenderer` sont centrés par défaut.
  - L'info-bulle d'un chemin donne sa règle de remplissage (« PathRenderer (EVEN_ODD) »).
- **Vérifié** : `Vector2DTest` (info-bulle sur un cercle et sur la grille de `shapes`, sur la lettre O de `paths` et à côté, sur un bouton de `svg` ; W sur un `SVGRenderer` ; boîte d'un `Text` déplacé), `DemoScenesTest`, `DemoHelpTest`, `DemoZonesTest`, fumée ; suite complète `mvn -o -q test` verte ; `python tools/manual.py build` (la page des scènes nomme `Vector2D`, plus aucune ancienne scène) ; `scenario.py "scene Vector2D" wait-loaded "?zone" "zone svg" "input key X" "input key Z" "?stats" "screenshot --scale 0.5" "leakcheck Vector2D"` : dix zones, pas de fuite, aucune ERROR ni WARNING, capture de la zone `svg` conforme (ligne d'état, info-bulle).
- **À vérifier à la main** (scène `Vector2D`) : Page Down sur les dix zones (rien ne déborde de sa zone, titres lisibles) ; X (épaisseur fixe à l'écran en zoomant) et W (bords crénelés, l'hexagone « sharp edges » reste crénelé quand W revient) ; info-bulle sur une forme, un chemin, un SVG, l'engrenage qui tourne ; bords lisses au zoom et après `camera main2D rotation 25` ; tirets et engrenage qui bougent, vague de points ; niveau de détail de la spirale et de la plus grande pièce qui change en zoomant.
