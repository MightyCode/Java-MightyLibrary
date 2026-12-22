# Attributs des calques au dessin : opacité, teinte, décalage, parallaxe, calques d'image

**Statut : validé (2026-12-22).**

Décisions prises avec l'utilisateur :
1. Une tranche (`TileMapSlice`) = des calques de tuiles qui se suivent **avec les mêmes attributs de dessin**.
2. Les calques d'image de Tiled sont lus et dessinés, dans les dernières étapes ; un calque d'image est **une tranche de plus**.
3. Les attributs d'un calque d'objets restent au jeu (lisibles, non appliqués), avec un WARNING au chargement.
4. La lumière reçue par un calque se règle par une propriété Tiled, `LightReception`, que Java peut remplacer. Rien d'automatique pour la parallaxe.
5. En jeu, l'opacité et la teinte se règlent par tranche ; pas le décalage ni la parallaxe.
6. Une grille de collision faite sur un calque décalé ou en parallaxe garde ses cases et donne un WARNING.

## Pour démarrer
- Lire : `docs/architecture/cartes.md` (Carte, Tranches, Lecteur Tiled), `docs/architecture/camera-2d.md` (arrondi au pixel), `docs/limites.md` (section Cartes), la page du manuel `manual/en/guides/tiled-maps.md`.
- Branche : `feat/map-layer-attributes`, depuis `dev` à jour (il contient la PR #213, qui a modifié `TileMapRenderer`, `TiledMapReader` et `TiledObjects`).
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
`P` = `mightylib/src/main/java/io/github/mightycode/mightylib`.
- **Modèle** : `P/resources/map/MapLayer.java` garde déjà `opacity`, `offsetX/Y` (pixels de la carte), `tintArgb`, `parallaxX/Y`, `properties`, tous en lecture seule. `usesDrawingAttributes()` dit si l'un d'eux sert.
- **Lecteur** : `P/resources/map/tiled/TiledMapReader.java`. `inherit` compose les attributs des groupes. `warnings` signale un calque de tuiles qui en a (« kept, not drawn »). `imagelayer` est seulement compté, puis signalé par un WARNING. `parallaxoriginx/y` de la carte n'est pas lu.
- **Tranches** : `TileMap.placeLayers` ouvre une tranche au premier calque de tuiles et la ferme au premier calque d'un autre genre, sans regarder les attributs.
- **Dessin** : `P/graphics/game/SlicedTileMapRenderer.java` a un `TileMapRenderer.ofSlice` par tranche, avec position, échelle, lumière et découpe gardées par numéro de tranche. `TileMapRenderer` écrit les tuiles visibles dans le lot 2D ; `visibleTiles()` part de la matrice du modèle, donc un renderer déplacé garde un tri juste.
- **Défaut à corriger au passage** : `SlicedTileMapRenderer.update` ne refait ses renderers que si le **nombre** de tranches change. Un rechargement qui change les attributs ou le genre d'une tranche, à nombre égal, ne serait pas vu.
- **Teinte** : `Renderer.setTintColor` (`protected`, sRGB, multipliée avec la texture) passe par le lot (`batchColor`) et par l'uniform `ShaderUniforms.TINT`. Un shader sans cet uniform l'ignore.
- **Entités** : `EntityWorld.draw(SlicedTileMapRenderer)` place les entités par `firstLayerIndex`/`lastLayerIndex`, donc plusieurs tranches qui se suivent marchent sans changement.
- **Caméra** : `P/scenes/camera/Camera2D.java`. `writeView` arrondit la translation au pas 1 / (PPU × zoom). `getDrawnViewCenter` rend le centre réellement dessiné (caméra interpolée). `snapToPixel` arrondit un point au même pas.
- **Tests qui couvrent la zone** : `TileMapModelTest`, `TiledMapReaderTest` (cartes `room.tmj` et `tinted.tmj`, les seules du dépôt qui utilisent ces attributs), `TileMapRendererTest`, `TileVisibilityTest`, `TileMapSlicesGLTest` (`mightylib-test`), `EntitiesLevelTest` (démo, nombre de tranches), `TiledRoomTest` (manuel).

### Ailleurs
- Tiled : la parallaxe se mesure entre l'origine de parallaxe de la carte (coin haut gauche par défaut) et le centre de la vue ; quand toute la carte défile, le calque se décale de `(1 - facteur) × distance` ; les facteurs des groupes se multiplient ([Working with Layers](https://doc.mapeditor.org/en/latest/manual/layers/), [TMX Map Format](https://doc.mapeditor.org/reference/tmx-map-format/)).
- libGDX : son wiki dessine calque par calque en changeant la vue ([Tile maps](https://libgdx.com/wiki/graphics/2d/tile-maps)).
- Godot, `Parallax2D` : la répétition casse au zoom arrière si le nombre de copies est fixe ([2D Parallax](https://docs.godotengine.org/en/stable/tutorials/2d/2d_parallax.html)). Ici, les copies se comptent d'après la vue.

## Décisions
- **Même image que dans Tiled** : formule de Tiled, origine **relative à la position de la carte**, pour que des salles placées côte à côte gardent chacune leur fond.
- **Position calculée à chaque `display`**, depuis la caméra du renderer (`getCamera()`) : la même carte dessinée dans deux vues a deux décalages. Le calcul est une classe package-private de `graphics/game`, sans GL et sans allocation. Une caméra qui n'est pas une `Camera2D` : décalage seul, pas de parallaxe.
- **Calcul, par axe**, en unités : `M` position de la carte, `d` décalage du calque et `O` origine (pixels de la carte ÷ pixels par unité × échelle, `O` ajoutée à `M`), `f` facteur, `C` centre de vue dessiné, `T` translation de la vue avant arrondi, `Ts` après.
  - `f = 1` : `M + d`. Aucun arrondi de plus, sinon le calque tremblerait par rapport aux autres.
  - `f ≠ 1`, caméra sans arrondi : `M + d + (1 - f) × (C - O)`.
  - `f ≠ 1`, caméra arrondie : `Ts + arrondi(M + d + (1 - f) × (C - O) - T)`. On arrondit la **position à l'écran** : elle avance alors toujours dans le même sens. Arrondir le décalage seul ferait trembler le fond d'un pixel.
  - `Ts` se lit de la vue réellement écrite, il ne se recalcule pas ; ajouter un accès interne à `Camera2D` s'il en faut un.
- **Coupe d'une tranche** : quand l'opacité, le décalage, la teinte, la parallaxe ou `LightReception` diffère du calque de tuiles **visible** précédent. Un calque caché ne coupe rien (il n'est pas dessiné). Une carte sans ces attributs garde exactement ses tranches.
- **Opacité et teinte** : couleur du renderer = teinte Tiled × opacité Tiled × teinte du jeu × opacité du jeu. Appliquées par calque : deux calques à 50 % superposés se voient l'un à travers l'autre.
- **`LightReception`** : constante `MapLayer.LIGHT_RECEPTION_PROPERTY`, valeurs de `ELightReception2D` ; valeur inconnue = WARNING et `INHERIT`. Priorité : réglage Java de la tranche, puis propriété Tiled, puis réglage Java de toutes les tranches. Elle s'écrit sur le calque : les propriétés d'un groupe ne descendent pas.
- **API en jeu** : `SlicedTileMapRenderer.setOpacity(int tranche, float)` et `setTint(int tranche, Color4f)`, gardées quand les renderers sont refaits, comme `setCutout`. La `TileMap` partagée n'est jamais modifiée.
- **Renderers de catégories** (`LayersTileMapRenderer`, `TileMapRenderer` par catégorie) : ils n'appliquent pas ces attributs. Un WARNING à `setTilemap` si la carte en a, à la place de celui du lecteur.
- **Tranche d'image** : `TileMapSlice.imageLayer()` (null pour des tuiles) ; `firstTileLayer()` = 0 et `lastTileLayer()` = -1, une plage vide pour que les boucles existantes ne fassent rien. `SlicedTileMapRenderer.getTileMapRenderer` rend null pour elle.
- **Image** : une `TextureData` déclarée dans `textures.json`, trouvée par le chemin écrit (`resolveResource`), dépendance de la carte. Image non déclarée = WARNING et calque laissé de côté, comme aujourd'hui, pour qu'une carte qui se charge continue de se charger. Calque caché : gardé dans le modèle, texture non chargée.
- **Répétition** (`repeatx`, `repeaty`) : un quad par copie visible, compté d'après la boîte de la vue ; pas de `GL_REPEAT`, car les paramètres d'une texture sont partagés.

## Étapes (un commit chacune)

### 1. Modèle : tranches coupées, origine de parallaxe
- `TileMap.placeLayers` (coupe), `TileMapSlice` (accès aux attributs communs de la tranche), `TileMap.parallaxOriginX/Y`, lecture dans `TiledMapReader`, constante et lecture de `LightReception`, `MapLayer.isShifted()` (décalage ou parallaxe).
- Commande `map info` (`MapGenCom`) : attributs de chaque tranche quand ils ne sont pas ceux par défaut, dans le message et les `data`.
- Tests : `TileMapModelTest` (coupe pour chaque attribut, calque caché, carte sans attribut inchangée), `TiledMapReaderTest` (origine, groupe).

### 2. Calcul du placement
- La classe package-private décrite plus haut, et l'accès à la vue arrondie si nécessaire.
- Tests sans GL : `f` = 0, 0,5, 1 et 2 ; carte hors de l'origine ; zoom ; échelle ; caméra interpolée. Caméra arrondie qui avance par pas inférieurs au pixel : la position à l'écran est sur la grille et ne revient jamais en arrière ; un calque à `f = 1` reste collé aux autres. Aucune allocation.

### 3. Dessin des tuiles
- `SlicedTileMapRenderer` : placement à chaque `display`, teinte et opacité, `LightReception`, `setOpacity`/`setTint` ; renderers refaits ou réglés à nouveau quand la version de la carte change, pas seulement le nombre de tranches.
- WARNING : retirer celui du lecteur pour les calques de tuiles ; ajouter ceux des calques d'objets (lecteur), des renderers de catégories et de `TileMapArcadeGrid` (à sa construction, il nomme le calque).
- Tests GL (`TileMapSlicesGLTest`) : opacité et teinte au pixel, décalage, parallaxe après un déplacement de caméra, tuiles visibles justes loin de l'origine, réglages du jeu gardés après un rechargement, même image avec et sans lot. Test sans GL du WARNING de la grille.
- **Les étapes 1 à 3 peuvent être fusionnées seules.**

### 4. Modèle : calques d'image
- `ImageLayer extends MapLayer` (`final`, `EXPERIMENTAL`) : texture, `repeatX`, `repeatY`. Lecture dans `TiledMapReader`, dépendance de la carte, tranche d'image, genre `image` dans `map info`.
- `transparentcolor` : non appliqué, WARNING.
- Tests : lecture, position dans l'ordre des calques, tranche, image non déclarée, calque caché, plage de tuiles vide.

### 5. Dessin des calques d'image
- Renderer package-private de `graphics/game`, dans le lot 2D et hors du lot, créé par `SlicedTileMapRenderer` pour une tranche d'image ; mêmes placement, teinte, lumière et découpe que les tuiles. Taille = pixels de l'image dans l'unité de la carte.
- Calcul des copies visibles en fonction pure, testé sans GL : aucune copie hors de la vue, vue toujours couverte au zoom arrière, image plus petite et plus grande que la vue, un seul axe répété.
- Tests GL : image à sa place, répétition après un grand déplacement, entité d'un calque d'objets dessinée entre l'image et les tuiles (`EntityWorld.draw`), `leakcheck`.

### 6. Démo, manuel et documents
Voir les deux sections suivantes. Dernière étape : suite complète, `scenario.py`, `manual.py build`.

## Démo
- `JavaPlatformer2D` (salles Tiled `entitiesRoomA` et `entitiesRoomB`, caméra qui suit) : un ciel en calque d'image répété, un plan de collines en parallaxe, et le calque `Front` qui s'estompe quand le joueur est derrière. Adapter `EntitiesLevelTest`, qui compte les tranches.
- Pas de zone dans `Sprites2D` : un fond en parallaxe suit la caméra et déborderait sur les zones voisines.
- Ne pas toucher `LuaPlatformer2D` ni les scènes `Reference*` (références d'images).
- Exemple du manuel : `ParallaxRoom`, testé comme `TiledRoom`.
- Toute image ajoutée : licence dans `licence.md`.

## Documents à mettre à jour à la fin
- `docs/architecture/cartes.md` (carte, tranches, lecteur), `docs/architecture/camera-2d.md` si un accès est ajouté.
- `docs/debug-tools.md` : `map info`.
- `docs/decisions.md` : position à l'écran arrondie plutôt que le décalage ; tranches coupées par attributs.
- `docs/limites.md`, section Cartes : retirer « Dessin des attributs des calques » (garder les objets texte ignorés) et « Réception de la lumière d'un calque » ; ajouter ce que liste « Hors périmètre ».
- `docs/tests.md` ; Javadoc de `MapLayer`, qui dit les attributs non appliqués.
- Manuel anglais et français : `tiled-maps.md` (section « Not read yet », nouvelle partie sur les fonds), renvoi depuis `lighting-2d.md`.
- Historia, `docs/notes-moteur.md`, section du dessin des salles, marqué « (moteur, branche `feat/map-layer-attributes`) » : attributs dessinés, `LightReception`, numéros de tranches qui changent si une salle utilise ces attributs. Sa boîte `manques-moteur.md` était vide au 2026-12-22 : rien à y supprimer.
- `CLAUDE.md` et `current.md` : rien. Supprimer ce plan (`/pr-ml`).

## Hors périmètre
Noté dans `limites.md` à la fin :
- Attributs d'un calque d'objets appliqués aux entités.
- Décalage et parallaxe changés en jeu ; opacité d'une tranche depuis un script Lua.
- Propriétés d'un groupe transmises à ses calques.
- Mode de fusion d'un calque (Tiled 1.12), `transparentcolor`, défilement automatique d'un fond.
- Opacité d'un groupe appliquée à l'ensemble plutôt qu'à chaque calque.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A, étapes 1 à 5** : Opus 5.6, effort `high` (modèle public des tranches, arrondi au pixel délicat, deux voies de dessin).
- **Discussion A, étape 6** : Sonnet 5.6, effort `medium` (démo, manuel, documents).
- **Discussion B** : Opus 5.6, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/attributs-des-calques.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feat/map-layer-attributes`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`JavaPlatformer2D` : courir lentement puis vite, le ciel et les collines avancent sans trembler, en `INTEGER` et en `FIT` ; changer de salle ; passer derrière `Front`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feat/map-layer-attributes`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
Les six étapes, un commit chacune (l'étape 6 en trois : Javadoc, démo, manuel et docs). Note laissée au jeu dans `docs/notes-moteur.md` d'Historia, « Salles » (modifiée, non commitée dans son dépôt).

### Écarts au plan
- `SlicedTileMapRenderer.getSlice(int)` ajouté (public) : après un rechargement, la carte peut avoir déjà ses nouvelles tranches quand les renderers dessinent encore les anciennes ; `EntityWorld.draw` lit la tranche dessinée.
- `Texture.isUpToDate()` demande lui-même le renvoi d'une donnée rechargée : l'atlas que plus rien ne dessinait n'était jamais renvoyé, et les nouvelles tranches jamais prises.
- Les nouveaux renderers sont faits avant de libérer les anciens : libérer d'abord supprimait la texture partagée (tuiles noires).
- Aucun accès ajouté à `Camera2D` : la vue écrite et le centre dessiné se lisaient déjà.
- Tests GL dans une classe à part, `TileMapAttributesGLTest` (carte faite par un lecteur de test), plutôt que dans `TileMapSlicesGLTest`.
- Plafond de 65 536 copies d'une image par dessin, avec un WARNING (non testé) ; un calque d'image caché n'a ni tranche ni dépendance.
- WARNING des attributs non appliqués donné par le renderer de catégories (`TileMapRenderer`, `LayersTileMapRenderer`), plus par le lecteur ; `getTileMapRenderer` rend `null` pour une tranche d'image.
- Estompe de la démo : le seul calque de propriété `Fades` (salles A et B), pas l'herbe de la salle C.
- Étape 6 faite sur Opus 5.6 (Sonnet 5.6 recommandé).
- Page française « Cartes Tiled » remise à jour en entier : elle était en retard sur d'autres sujets (listes, animations, taille des cases, mondes).

### Vérifié (commit `39e152d9`)
- Suite complète `mvn -o -q test` : 4 566 tests, aucun échec, 24 ignorés.
- `scenario.py` sur `JavaPlatformer2D` : `map info entitiesRoomA` (4 tranches, attributs attendus), capture (ciel répété, collines teintées, mur estompé devant le joueur), `leakcheck` sans fuite, 0 erreur et 0 avertissement.
- `manual.py build` et `python -m unittest discover -s tools/tests` (208 tests) : passent.

### À vérifier à la main
Scène `JavaPlatformer2D` :
- courir lentement puis vite dans la salle A : le ciel et les collines avancent sans trembler, en `INTEGER` et en `FIT` ;
- changer de salle (A vers B et retour) : chaque salle a son fond, sans saut au fondu ;
- passer derrière le mur `Front` : il s'estompe, puis revient.
