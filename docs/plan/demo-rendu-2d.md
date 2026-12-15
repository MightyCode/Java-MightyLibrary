# Plan : démo, rendu 2D (`Sprites2D`, `Materials2D`, `Stress2D`)

**Statut : validé** (2026-12-15). Objectif « Rendu 2D » du gros point « Démo : scènes regroupées par thème » (`docs/current.md`) : huit scènes deviennent trois. La boîte d'arrivée d'Historia (`docs/manques-moteur.md` du jeu) était vide : rien à y supprimer.

Décisions prises :
- **`Sprites2D`** ← `Scene2D`, `BatchRenderers2D`, `TextPaddingScene` : monde de zones à caméra libre, zones `tiles`, `animations`, `texts`, `debug`, une classe par zone dans `scenes/sprites/`.
- **`Materials2D`** ← `SharedMaterial2D` (renommée), `CustomRenderer2D`, `ShaderDefines2D` : zones `grid`, `colors`, `mesh`, `blend`, `custom`, `defines`, une classe par zone dans `scenes/materials/` ; reste dans `SEPARATE` sous son nouveau nom.
- **`Stress2D`** ← `BatchStress2D` (renommée), `ViewCulling2D` : une charge mesurée à la fois (comme bevymark), F fait défiler rectangles, shapes, mix, svg et le monde du culling ; pas de zones.
- **Mode du lot (M)** seulement dans `Stress2D`, là où il se mesure ; retiré de `BatchRenderers2D` et de `SharedMaterial2D` (comparer les images d'un mode à l'autre est le rôle de `TileMapBatchGLTest` et `BatchStress2DGLTest`).
- **Formes de `Scene2D` retirées** (hexagones, ellipse, polygones concaves) : `VectorShapes2D` les montre déjà, polygone de `Scene2D` compris.
- **Touches du culling dans tous les modes de `Stress2D`** (réglage du moteur) : C culling du moteur, I retrait, B boîtes, G gel (F reste aux modes), Q et E rotation de la caméra ; les +/− du zoom sont retirés (molette de la caméra libre).
- **Monde du culling à population fixe** : K et J n'y agissent pas, le compteur donne le nombre de dessins du monde.
- **Second contexte de `Windows2D` (touche C) : `Stress2D`**, pas `Sprites2D` : deux scènes à zones dans un même moteur enregistreraient deux fois `demo:zone` (`Commands.register` : « already exists »). Limite du moteur notée dans `limites.md`.
- **Renommage `Scene2D` → `Sprites2D` partout**, chaînes des tests comprises : un grep ne trouve plus `Scene2D` hors de `HelloScene2D` et des anciens noms voulus de `SceneHistoryTest`.

## Pour démarrer
- Lire :
  - `docs/architecture/demo.md` (zones, aide, règles de `DemoScenesTest`) ;
  - `docs/decisions.md` (« Kit de test et tests », lignes « Démo ») ;
  - `docs/limites.md` (« Démo », « Rendu 2D : lot et culling ») ;
  - `docs/architecture/rendu-lot-2d.md` (modes du lot, clé de tri, culling, commande `batch cull`), `rendu-texte.md` (padding, retour à la ligne), `rendu-materiaux.md` ;
  - `docs/debug-tools.md` (commandes `batch`, `shaders`, `zone`, exemples de `scenario.py`).
- Modèle d'une scène à zones avec une classe par zone : `scenes/Windows2D.java` et `scenes/windows/*`, `scenes/Resources2D.java` et `scenes/resources/*` ; fond d'une zone : `main/DemoZoneArea`.
- Branche de sujet depuis `dev` : `feature/demo-rendering-2d`.
- Compiler et tester avec les commandes de `CLAUDE.md`. Vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Scènes dans `demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/`, entrées dans `DemoScenes` (aucune ne déclare d'arguments), toutes dans la table `PENDING` de `DemoScenesTest` (objectif `RENDERING_2D`) ; `SharedMaterial2D` est aussi dans `SEPARATE`.

- **`Scene2D`** (306 lignes, `RENDERING_2D`) :
  - `init` précharge l'atlas `atlas1` (tileset + tableau), montré par un `RectangleRenderer` ; `release` le supprime ;
  - un slime (`Animation2DRenderer` + `Animator("slime")`) tourné par un `FloatTweening` ; un `Vector2fTweening` mis à jour mais jamais appliqué ;
  - la carte `map` (`LayersTileMapRenderer`) dessinée deux fois (décalages 0 et 200, 200) ; `MOVE_LEFT_2D` change une tuile (`setTileType(0, 0, 0, 78)`), action que la caméra libre lit aussi ;
  - formes : `HexagonRenderer` doré, grille 4 × 4 d'hexagones texturés, `EllipseRenderer`, deux `PolygonRenderer` concaves (texture `error`) ; Entrée (lue dans `display`) change la référence de l'ellipse et du polygone ;
  - un `Text` de 60 px placé d'après la taille de la fenêtre, dans le monde ; `DebugInfoCamera2D` sur `screenCamera2D()` ;
  - `DemoCamera.free`, zoom 0,5, pas de `DemoHelp`, positions tirées de la taille de la fenêtre (`getSizeRef`) ;
  - utilisée par `Scene2DTest` (exemple de test GL : caméra qui bouge, Échap vers le menu), `TileMapBatchGLTest` (trois tests, ressource `map` et caméra de la scène), `SmokeCases`/`SmokeCasesTest`, `windows/WindowsZone.java:101` (second contexte 640 × 360, `Scene2D::new`), `Resources2D.java:28` (`NEXT` : la scène préchargée par P, vérifiée par son cas de fumée).
- **`BatchRenderers2D`** (240 lignes) : carte `map`, six slimes (échelle 4 à 9, un sur deux retourné), quatre `Text` et un paragraphe centré `setMaxWidth(420)`, `NodesRenderer`, `GraphRenderer`, `MatrixRenderer` ; caméra sur un chemin sinusoïdal (Espace l'arrête) ; M fait tourner le mode du lot (rendu à l'`unload`) ; compteurs de `engine().stats()` et texte d'aide sur `screenCamera2D()` ; positions en dur pour 1280 × 720.
- **`TextPaddingScene`** (100 lignes) : cinq `Text` avec `setPadding` (références LeftUp, None, RightDown), un texte long `setMaxWidth(400)`, une boîte `RectangleRenderer` par texte recalée à chaque image ; pas de `DemoHelp` ; `display` n'appelle pas `super.display()`.
- **`SharedMaterial2D`** (238 lignes) : zones posées en ligne dans le `launch` (`DemoZones.of(this, DemoCamera.free(this))`) : `grid` (40, 90, 555 × 270 : grille 6 × 3 sur un `Material("texture2D")`, T texture, B blend), `colors` (40, 420, 365 × 30 : quatre rectangles d'une couleur propre sur un `Material("colorShape2D")`), `mesh` (40, 510, 135 × 80 : un `Mesh` pour deux `MeshRenderer`), `blend` (660, 90, 580 × 190 : les cinq `EBlendMode` sur fond orange) ; M (mode du lot) ; aide et compteurs sur `screenCamera2D()` ; nommée par `DemoZonesTest`, `SummaryScrollTest`.
- **`CustomRenderer2D`** (160 lignes) : `StarRenderer extends MeshRenderer` (shader `customStar2D`, `TriangleFan`, VBO de couleurs canal 3, uniforme `time`) et un `MeshRenderer` sur un `Mesh` de la scène, profondeurs 1 et −1 ; P bascule test et écriture de profondeur de chaque renderer ; centre d'après la taille de la fenêtre.
- **`ShaderDefines2D`** (128 lignes) : deux carrés sur `definesDemo2D` et `definesDemoTinted2D` (même GLSL, define `TINT` de l'entrée de `shaders.json`) ; I pose ou retire le define global `DEMO_INVERT` (tous les shaders relus), retiré à l'`unload` seulement si la scène l'a posé ; commentaire de `resources/shaders/2D/defines/definesDemo2DF.glsl` qui la nomme.
- **`BatchStress2D`** (443 lignes, `STRESS`) : F modes `rectangles`, `shapes`, `mix`, `svg` ; N de 1 000 à 131 072, K double, J divise ; M mode du lot (**pas rendu** à l'`unload`) ; O clé de tri `DrawSortKeys.layerThenState()` ; graine 42, placement dans la taille virtuelle ; trois matériaux `retain()` puis `release()` ; fond `RoundedRectangleRenderer`, texte d'aide et compteurs (l'aide ne cite pas le mode svg).
  - `tools/stress.py:68-83` : `scene BatchStress2D`, `wait-loaded`, `window vsync false`, `batch mode orphan`, F par mode, K par doublement, `camera main2D zoom 3.2` pour les cas « 10 % », `input key O` pour le tri, `?stats …` ; `tools/scenario.py` (docstring `--jfr`), `tools/generate_stress_atlas.py` (docstring).
  - `BatchStress2DGLTest` (`start(runner, modes, doublings)` par F, K, J ; `displayObjects()`, `objectCount()`, `batch2D()` package-private) ; `mightylib-test/.../Batch2DCostBenchTest` la nomme en commentaire.
  - Scripts locaux non versionnés `tools/scripts/measure_culling.py` et `profile_batch.py` : pilotent `BatchStress2D` et doublent N par `input key PAGE_UP`, touche des zones depuis : déjà cassés.
- **`ViewCulling2D`** (328 lignes, `STRESS`) : monde de 5 × 4 écrans virtuels, graine 7 : 500 rectangles, 60 animations, 120 formes (contours `WORLD` ou `SCREEN_PIXELS`), 30 `PolylineRenderer`, 10 `PointsRenderer`, 60 `Text`, 20 `MeshRenderer` (`keepCpuData`), la carte `map` ; éléments 0 à 4 sans culling, 5 à 9 avec une marge de 300 ; +/− zoom, Q/E rotation, C `engine().setViewCulling2D`, I `batch cull inset 200|0`, B `batch cull show`, F `batch cull freeze` ; `unload` remet inset, show, freeze et force le culling à `true` (au lieu de l'état lu au lancement) ; aide QWERTY « Q and E turn » (`limites.md`) ; aucun test ni outil ne la pilote.
- **Conflits de touches à la fusion** : B (blend / boîtes), I (define / retrait), F (mode / gel), M (deux sens identiques), `MOVE_LEFT_2D` (tuile / caméra).
- **Commande de zone** : `DemoZones` enregistre `demo:zone` dans `engine().commands()` (propriétaire : la scène) ; un second contexte (`engine().openContext`) partage le registre du moteur, et `Commands.register` lève `IllegalArgumentException` pour un identifiant déjà pris.
- **Exemples du manuel** : `HelloScene2D` (un rectangle qui tourne) ; aucune des trois scènes ne le double.

## Décisions
- **Scènes** : `Sprites2D` (`RENDERING_2D`, `TESTBED`, zones du monde), `Materials2D` (`RENDERING_2D`, `TESTBED`, zones du monde, dans `SEPARATE`), `Stress2D` (`STRESS`, `STRESS`, sans zones). Huit scènes deviennent trois (51 → 46).
- **`Sprites2D`** (classes `public final` dans `scenes/sprites/`, comme `scenes/windows/` ; positions en unités du monde, jamais d'après la taille de la fenêtre) :
  - zone `tiles` : la carte `map` une fois, l'atlas `atlas1` (préchargé dans `init`, ce que P de `Resources2D` précharge), T change une tuile (au lieu de `MOVE_LEFT_2D`) ;
  - zone `animations` : les slimes de `BatchRenderers2D` (échelles, retournés) et le slime qui tourne par interpolation ; le `Vector2fTweening` inutilisé disparaît ;
  - zone `texts` : les cinq textes à padding avec leur boîte, un paragraphe coupé par `setMaxWidth` (un seul : celui de `TextPaddingScene` et celui de `BatchRenderers2D` montrent la même chose), des tailles de texte ;
  - zone `debug` : `NodesRenderer`, `GraphRenderer`, `MatrixRenderer` ;
  - retirés : formes, Entrée, caméra sur un chemin, M, compteurs, `DebugInfoCamera2D` (montré par d'autres scènes), texte placé d'après la fenêtre ;
  - `DemoHelp` (T) et `DemoCamera.free`.
- **`Materials2D`** (classes dans `scenes/materials/`, les quatre zones en ligne de `SharedMaterial2D` y passent aussi) :
  - zones `grid` (T, B), `colors`, `mesh`, `blend` comme aujourd'hui ;
  - zone `custom` : `StarRenderer` (classe de la zone) et le `Mesh` de la scène, P la profondeur, positions en unités du monde ;
  - zone `defines` : les deux carrés, I le define global `DEMO_INVERT`, retiré à l'`unload` seulement si la scène l'a posé ;
  - M retiré ; les compteurs restent (ce que le matériau partagé économise) ;
  - ligne de `SEPARATE` sous la clé `Materials2D`, raison relue.
- **`Stress2D`** :
  - F : `rectangles`, `shapes`, `mix`, `svg`, puis `culling` (ajouté à la fin : les indices de `stress.py` et de `BatchStress2DGLTest` ne bougent pas) ;
  - N, K, J, M, O comme aujourd'hui ; dans le mode `culling`, K et J n'agissent pas, le compteur donne le nombre de dessins du monde (5 × 4 écrans, population et témoins de `ViewCulling2D`) ;
  - dans tous les modes : C culling du moteur, I retrait, B boîtes, G gel, Q et E rotation de la caméra (nommées par `keyLabel`) ;
  - l'`unload` rend tout ce qu'il a changé, à la valeur lue au `launch` : mode du lot, culling du moteur, clé de tri ; `batch cull inset 0`, `show` et `freeze` retirés ;
  - le texte d'aide affiché à côté du panneau disparaît (« Aide en double ») ; les compteurs restent sur `screenCamera2D()` (c'est la mesure) ; l'aide cite le mode svg et le mode culling.
- **Second contexte de `Windows2D`** : `Stress2D::new` (aucune zone, donc aucune commande en double).
- **Renommages** : tests (`Scene2DTest` → `Sprites2DTest`, `BatchStress2DGLTest` → `Stress2DGLTest`), chaînes des tests (`SceneChoicesTest`, `CommandsTest`, `CommandLineEditorTest`, `SmokeCasesTest`, `test_manual.py`, `test_references.py`), outils, `CLAUDE.md`, docs. `SceneHistoryTest` garde ses chemins d'exemple s'ils décrivent un renommage voulu, sinon `Sprites2D`.

## Étapes
Une étape = un commit, dans l'ordre (`Windows2D` ouvre `Stress2D` à l'étape 3 : l'étape 2 la crée). Les étapes 1 et 2 peuvent être fusionnées seules.

1. **`Materials2D`** :
   - renommer `SharedMaterial2D` en `Materials2D` ; ses quatre zones en classes de `scenes/materials/` (`DemoZoneArea` pour le fond et les textes) ; zones `custom` (code de `CustomRenderer2D`, `StarRenderer` déplacé) et `defines` (code de `ShaderDefines2D`) ; M retiré ;
   - supprimer `CustomRenderer2D`, `ShaderDefines2D` ; `DemoScenes` (description, six lignes de zone) ; `DemoScenesTest` (lignes de `PENDING`, clé de `SEPARATE`) ; `DemoZonesTest`, `SummaryScrollTest` ; commentaire de `definesDemo2DF.glsl` ;
   - tests : compiler, `-pl demo -Dtest=DemoScenesTest,DemoZonesTest,SummaryScrollTest,DemoScenesSmokeGLTest` ;
   - en jeu : `python tools/scenario.py "scene Materials2D" wait-loaded "zone custom" "input key P" "zone defines" "input key I" "?shaders" "input key I" "?gl summary" "leakcheck Materials2D"`.
2. **`Stress2D`** :
   - renommer `BatchStress2D` en `Stress2D` ; mode `culling` (code de `ViewCulling2D`) ; touches du culling dans tous les modes (G pour le gel), +/− retirés ; `unload` qui rend mode du lot, culling du moteur et clé de tri lus au `launch` ; texte d'aide retiré ;
   - supprimer `ViewCulling2D` ; `DemoScenes`, `DemoScenesTest` (`PENDING`) ;
   - `BatchStress2DGLTest` → `Stress2DGLTest` ; nouveaux cas (GL) : le mode `culling` se lance et dessine moins que son nombre d'objets à zoom 1 (culling actif) ; quitter la scène après M et C rend le mode du lot et le culling d'avant ;
   - `tools/stress.py`, docstrings de `scenario.py` et `generate_stress_atlas.py`, commentaire de `Batch2DCostBenchTest` ;
   - scripts locaux `tools/scripts/measure_culling.py` et `profile_batch.py` (non versionnés, ne pas commiter) : `Stress2D`, K au lieu de Page Up ;
   - tests : `-pl demo -Dtest=Stress2DGLTest,DemoScenesTest` ; `python tools/stress.py` (un cas court) ;
   - en jeu : `python tools/scenario.py "scene Stress2D" wait-loaded "input key F" "input key F" "input key F" "input key F" "input key B" "?stats drawCallsPerFrame" "leakcheck Stress2D"`.
3. **`Sprites2D`** :
   - nouvelle scène (à partir de `Scene2D`, dont elle garde l'historique git : `git mv`) et zones de `scenes/sprites/` ; supprimer `BatchRenderers2D`, `TextPaddingScene` ;
   - `DemoScenes`, `DemoScenesTest` (`PENDING` vide de l'objectif, constante `RENDERING_2D` retirée si plus utilisée) ; `Resources2D.NEXT` ; `WindowsZone` : `Stress2D::new` ;
   - `Scene2DTest` → `Sprites2DTest` (garde son rôle d'exemple de test GL ; ajouter : T change la tuile) ; `TileMapBatchGLTest` (vérifier que les autres zones n'entrent pas dans ses vues : slimes animés entre deux images ; sinon cadrer sur la zone `tiles`) ; `SmokeCases`, `SmokeCasesTest`, `SceneChoicesTest`, `SceneHistoryTest`, `CommandsTest`, `CommandLineEditorTest`, `test_manual.py`, `test_references.py` ;
   - `CLAUDE.md` (exemple de `scenario.py`), `tools/scenario.py`, `tools/mighty.py` ;
   - tests : `-pl demo -Dtest=Sprites2DTest,TileMapBatchGLTest,DemoScenesTest,SmokeCasesTest,SceneChoicesTest,SceneHistoryTest`, `-pl mightylib -Dtest=CommandsTest,CommandLineEditorTest`, `python -m unittest discover -s tools/tests` ;
   - en jeu : `python tools/scenario.py "scene Sprites2D" wait-loaded "zone tiles" "input key T" "zone texts" "?gl summary" "leakcheck Sprites2D"`, puis `"scene Windows2D" wait-loaded "input key C"` (second contexte avec `Stress2D`, aucune erreur dans le journal).
4. **Docs et vérification finale** : documents ci-dessous ; suite complète (`mvn -o -q test`), `python tools/coverage.py` (plancher), `python tools/manual.py build`, test de fumée ; Bilan.

## Démo
- Trois scènes remplacent huit ; descriptions (deux phrases, 250 caractères au plus, ni touche ni commande) et lignes de zone (100 caractères au plus) dans `DemoScenes`.
- Pas d'exemple du manuel à ajouter (`HelloScene2D` couvre le premier dessin ; les matériaux et les mesures ne sont pas l'objet de ce point).

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : « Scènes à zones » (`Materials2D` au lieu de `SharedMaterial2D`, avec ses six zones ; `Sprites2D` et ses quatre zones) ; « Une classe par zone » (`scenes/sprites/`, `scenes/materials/`).
- `docs/architecture/rendu-lot-2d.md` (`BatchRenderers2D`, `BatchStress2D`, `ViewCulling2D` → `Stress2D`, mode `culling`, touches C, I, B, G), `rendu-texte.md` (`TextPaddingScene` → `Sprites2D`, zone `texts`), `rendu-formes-2d.md` et `rendu-svg.md` (`BatchStress2D` → `Stress2D`), `rendu-materiaux.md` s'il nomme une scène, `contextes-fenetres.md` (C : second contexte avec `Stress2D`).
- `docs/debug-tools.md` : exemples de `scenario.py` (`Scene2D` → `Sprites2D`), lignes `shaders` et `batch cull`.
- `docs/later.md` (l. 48, « Mesures de `BatchStress2D` ») et `docs/decisions.md` : nom `Stress2D` là où la scène est nommée.
- `docs/limites.md` :
  - « Démo » : `ViewCulling2D` retirée de « Libellés des touches », les scènes fusionnées retirées de « Aide en double » ;
  - « Rendu 2D : lot et culling » : `BatchStress2D` → `Stress2D` (mesures, allocations, transformations) ;
  - « Console, commandes et journal » : nouvelle limite, une commande de scène de même identifiant dans deux contextes d'un moteur (`demo:zone` de deux scènes à zones) lève « already exists » ; commandes de scène par contexte si un jeu ouvre deux contextes à zones.
- `docs/tests.md` : `Sprites2DTest`, `Stress2DGLTest` (nouveaux cas), `TileMapBatchGLTest`, cas de fumée renommés.
- `docs/current.md` : supprimer la puce « Rendu 2D » ; nombre de scènes du cadrage (46, « au » date du jour).
- `CLAUDE.md` : exemple de `scenario.py` (`scene Sprites2D`).
- Supprimer ce plan (discussion B).

## Hors périmètre
- **Commandes de scène par contexte** (deux scènes à zones dans deux contextes d'un moteur) : `limites.md`, « Console, commandes et journal ».
- **Aiguiller les touches vers la zone courante** : `limites.md`, « Zone courante non exposée ».
- **Intertitres de groupe dans le menu** : `limites.md`, « Liste du menu sans intertitre de groupe ».
- **Formes vectorielles** : objectif « Vecteurs » de `current.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A, étapes 1 à 3** : Opus 5.5, effort `medium`. Déplacer du code de démo vers des zones et des modes ; les touches du culling dans tous les modes et l'état rendu à l'`unload` demandent du soin, sans API durable à concevoir.
- **Discussion A, étape 4** (docs, suite complète, `scenario.py`, manuel) : Sonnet 5.5, effort `medium`.
- **Discussion B** (`/pr-ml`) : Opus 5.5, effort `high`. Relire au regard du plan un diff qui supprime huit scènes et crée une douzaine de classes.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-rendu-2d.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-rendering-2d`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Sprites2D` : les quatre zones par Page Down, T ; `Materials2D` : P dans `custom`, I dans `defines` puis retour au menu sans couleurs inversées ; `Stress2D` : F jusqu'au mode `culling`, B, G, Q et E, puis retour au menu et une autre scène dessinée normalement ; `Windows2D` : C ouvre `Stress2D` dans le second contexte). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-rendering-2d`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Fait (étapes 1 à 4, toutes dans cette discussion, Opus 5.5) : `Materials2D` (six zones dans `scenes/materials/`), `Stress2D` (mode `culling`, touches du culling dans tous les modes, monde dans `scenes/stress/CullingWorld`), `Sprites2D` (quatre zones dans `scenes/sprites/`) ; huit scènes deviennent trois ; `Windows2D` ouvre `Stress2D` dans son second contexte.

Écarts au plan et raison :
- `SharedMaterial2D` n'avait pas de touche M : rien à retirer. Son texte d'aide en double est retiré ; les compteurs de l'écran ne gardent que les stats du moteur, l'état du matériau et du mesh passe dans les textes des zones `grid` et `mesh`. Un panneau gris sous la grille : sur le fond sombre des zones, les modes additif et multiplication ne se voyaient pas.
- `Stress2D` ne rend pas la clé de tri à l'`unload` : elle appartient au lot de la scène (`Scene.batch2D()`, un par scène), qui part avec elle ; l'appeler à l'`unload` pourrait recréer un lot. Mode du lot, culling du moteur et outils `batch cull` (retrait, boîtes, gel) sont rendus.
- `Sprites2D` : T alterne la première tuile entre 78 et son type d'origine, rendu à l'`unload` (la carte `map` est une ressource partagée, aussi lue par le mode `culling`). Carte à l'échelle 1. Les tailles de texte de `BatchRenderers2D` passent en couleurs claires (fond sombre des zones).
- `CommandsTest` : nom fictif `Scene1D` au lieu de `Sprites2D` (le test complète trois noms qui commencent par « Sce ») ; `SceneChoicesTest` : le filtre « scene » ne trouve plus `Sprites2D`. `VectorShapes2D` ne nomme plus `Scene2D` (« polygone concave texturé »). Exemples de `CLAUDE.md` et `scenario.py` : `"input key T"` au lieu de `"input ENTER"`.

Vérifié :
- tests ciblés de chaque étape (`DemoScenesTest`, `DemoZonesTest`, `SummaryScrollTest`, `DemoScenesSmokeGLTest`, `Stress2DGLTest` avec ses deux nouveaux cas, `Sprites2DTest` avec T, `TileMapBatchGLTest`, `SmokeCasesTest`, `SceneChoicesTest`, `SceneHistoryTest`, `CommandsTest`, `CommandLineEditorTest`, `python -m unittest discover -s tools/tests`) ;
- en jeu : scénarios du plan pour les trois scènes, `leakcheck` sans fuite, 0 erreur ; retour au menu après M et C : mode `orphan` et culling rendus ; `Windows2D` C ouvre `Stress2D` sans erreur ; captures de la mise en page de `Materials2D` et `Sprites2D` ;
- `tools/stress.py` : `rect-16k-sorted` et `shapes-16k-sorted` dépassent leur seuil de temps CPU (3,7 et 8,0 ms pour 2,2 et 6,2), à l'identique sur `dev` mesuré juste après (3,69 et 8,81) : machine plus lente ce jour, pas le changement ; nombres de draw calls dans les seuils.
- étape 4 : suite complète `mvn -o -q test` verte ; `python tools/coverage.py` 89 % des lignes (plancher 89) ; `python tools/manual.py build` sans avertissement, la page des scènes de la démo liste `Sprites2D`, `Materials2D`, `Stress2D` ; test de fumée (`DemoScenesSmokeGLTest`, dans la suite) vert. Docs mises à jour : `demo.md`, `rendu-lot-2d.md`, `rendu-texte.md`, `rendu-formes-2d.md`, `rendu-svg.md`, `contextes-fenetres.md`, `kit-de-test.md`, `debug-tools.md`, `later.md`, `decisions.md`, `limites.md` (nouvelle limite « Commandes de scène dans deux contextes d'un moteur »), `tests.md`, `current.md` (puce « Rendu 2D » retirée, 46 scènes), `CLAUDE.md`.

À vérifier à la main :
- `Sprites2D` : les quatre zones par Page Down ; T dans `tiles` change la première tuile, T la rend ; les slimes animés, le slime qui tourne ; les boîtes bleues suivent les textes à padding.
- `Materials2D` : P dans `custom` (l'étoile lointaine cachée avec la profondeur) ; I dans `defines` inverse les couleurs, puis Échap : le menu n'a pas les couleurs inversées ; T et B dans `grid`.
- `Stress2D` : F jusqu'au mode `culling` (compteur 801), B (boîtes), G (gel, puis bouger la caméra), Q et E (rotation), C (culling coupé : plus rien d'éliminé) ; puis Échap et une autre scène dessinée normalement (sans boîtes, culling actif).
- `Windows2D` : C ouvre `Stress2D` dans le second contexte, sans erreur dans le journal.
