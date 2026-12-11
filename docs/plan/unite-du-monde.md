# Plan : unité du monde (pixels par unité des images, textes et SVG)

**Statut : à valider.**

Décisions prises :
1. **PPU par image** : `"pixelsPerUnit"` par texture dans `textures.json` ; absent = PPU de la caméra du renderer (rien ne change pour les jeux actuels). Une seule source de vérité : la texture (aucune surcharge par renderer).
2. **Taille d'une image en unités = pixels / PPU de sa texture**, plus / PPU de la caméra.
3. **Tilesets** : le PPU est celui de la texture de l'atlas du tileset ; la taille d'une tuile = `tilewidth` / PPU du tileset.
4. **Cartes Tiled** : propriété personnalisée `pixelsPerUnit` sur la carte (défaut = PPU du projet) ; objets et zones de tuiles (en pixels de la grille de la carte) convertis par ce PPU (`MapObject.boxInUnits`).
5. **Texte** : `Text.setFontSize` en **pixels de police**, divisés par le PPU de la caméra du renderer (comme les images) ; GUI et console (PPU 1) inchangées. Changement cassant assumé (avant toute version publiée).
6. **SVG** : taille naturelle = taille du document (96 dpi) / PPU de la caméra ; `setSize` reste en unités.
7. **Physique** : chaque monde garde son PPU (`ArcadeWorld2D.setPixelsPerUnit`) ; les mètres des corps rigides se décident avec eux (hors périmètre).
8. **Périmètre en plus** : tilesets et cartes, objets de carte, commandes et debug.
9. **Migration** : les textes de monde existants à PPU ≠ 1 sont recalculés (démo, exemples du manuel) et les images de référence régénérées si le rendu change.

## Pour démarrer
- Lire : `docs/architecture.md` « Unités de la caméra 2D », « Cartes » et « Textes » ; `docs/decisions.md` (puce « Unités du monde 2D dans la caméra ») ; `docs/later.md` « Unité du monde » ; `docs/debug-tools.md` (commandes `resources`, `camera`).
- Branche : `feature/unite-du-monde` depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` (une fenêtre s'ouvre chez l'utilisateur : le prévenir).

## Contexte : ce qui existe
- `Renderer.cameraPixelsPerUnit()` (`graphics/renderer/Renderer.java`) : PPU de `getCamera()`, 1 pour une caméra 3D. `setModelUnit` multiplie les coordonnées locales après l'échelle.
- Taille d'image en pixels divisée par ce PPU : `Shape2DRenderer.setSizePix`/`setSizeToTexture` (à l'appel), `Animation2DRenderer` (frames et point chaud, `1f / cameraPixelsPerUnit()` à chaque calcul), `TileMapRenderer.followCameraUnit()` (relu à chaque `update`/`display`).
- `textures.json` : lu par `resources/texture/TextureDataLoader` (clés `file`, `qualityType`) ; `TextureData` porte les données, `Texture` le GL ; atlas : `TextureDataAtlas`.
- `Text` (`graphics/text/Text.java`, `MeshRenderer`) : `fontSize` multiplie les avances de `FontFile` (unités de la caméra de référence, non converties). `SVGRenderer.setSize`/`setSizeToDocument` : en unités.
- `TileSet` (`resources/map/TileSet.java`) : `tileSize` en pixels ; `MapObject.boxInUnits(ppu, out)` prend un PPU en argument ; `TileMap` a ses propriétés (`MapProperties`). Lecteurs Tiled : `resources/map/tiled`.
- Tests proches : `Camera2DTest`, `PixelsPerUnitGLTest` (kit), `TileMapBatchGLTest`, `Animation2DBatchGLTest`, `MapObjectTest`, `TiledMapReaderTest`.

## Étapes (un commit chacune)
1. **PPU par texture** : `TextureData.pixelsPerUnit()` (0 = non déclaré), lu par `TextureDataLoader` (valeur > 0 sinon WARNING et ignorée) ; `Texture.getPixelsPerUnit()` ; conservé au rechargement à chaud. Aide : méthode `Renderer.imagePixelsPerUnit(texture)` = PPU de la texture, sinon `cameraPixelsPerUnit()`. Tests : lecture du JSON (absent, valide, ≤ 0), rechargement.
2. **Images** : `Shape2DRenderer` (`setSizePix`, `setSizeToTexture`), `Animation2DRenderer` (frames, point chaud : PPU de la texture de l'animation), `TileMapRenderer`/`SlicedTileMapRenderer` (PPU de l'atlas du tileset, relu à chaque frame) passent par l'aide de l'étape 1. Test GL du kit : une image HD (PPU 32) sous PPU 16 = même image que la basse résolution (PPU 16), dans chaque mode du lot ; tuiles et animations idem. Ajouter à `PixelsPerUnitGLTest`.
3. **Texte** : `fontSize` en pixels de police ; mise en page et boîtes (`getSize`, largeur max, padding) restent en unités : seule la taille de police est divisée par `cameraPixelsPerUnit()` (relue à chaque `update`/`display` comme les tuiles, sans nouvelle mise en page si inchangée). Tests : `TextLayoutGLTest` (taille à PPU 16 = taille/16 unités), GUI à PPU 1 inchangée (références existantes).
4. **SVG** : `setSizeToDocument` = document / PPU de la caméra, suivi quand le PPU change ; `setSize` en unités. Tests : `SVGRendererGLTest` (document de 32 px à PPU 16 = 2 unités, `getWidth`).
5. **Cartes Tiled** : propriété `pixelsPerUnit` de la carte (lue de `TileMap.properties()`, défaut = PPU du projet) ; `TileMap.pixelsPerUnit()` ; `MapObject.boxInUnits` relié ; zones de tuiles (`TileShape`) converties pour la grille arcade (`TileMapArcadeGrid`). Tests : `TiledMapReaderTest`, `MapObjectTest`, `TileMapArcadeGridTest` (carte à PPU 16 et à PPU 32 = mêmes unités).
6. **Commandes et debug** : PPU d'une texture dans la sortie de `resources` (textures) ; PPU de la carte dans `map info` (pas d'avertissement sur les tailles de texte trop petites : la migration est faite à la main, étape 7). Tests : `MapGenComTest`, commande `resources`.
7. **Migration et démo** : repérer les `Text` et SVG de monde sous PPU ≠ 1 (`PhysicsCratesScene`, `PixelPerfect2D`, `CratesLevel`, `manual/examples` `Platformer`, jeu de la leçon `manual/getting-started`), réécrire leurs tailles ; régénérer les références d'images concernées (`python tools/references.py --update` puis `--from-ci`, images relues). Scène de démo **`WorldUnits2D`** : un même sprite en basse et haute résolution (PPU 16 et 32), un texte et un SVG de 16 px, une carte, côte à côte (inscrite dans `DemoScenes`, pilotée par `DemoCamera.free`).
8. **Documents** (dernière étape, sans supprimer ce plan).

## Documents à mettre à jour à la fin
- `architecture.md` : « Unités de la caméra 2D » (PPU par texture, texte en pixels de police, SVG, carte) au présent, sans « restent en unités ».
- `debug-tools.md` : sorties de `resources` et `map info`.
- `decisions.md` : puce « Unités du monde 2D dans la caméra » complétée (PPU par texture comme Unity, texte converti) ; retirer « le PPU par texture… reste à faire ».
- `later.md` : supprimer « Unité du monde » (le mètre des corps rigides passe sous « Corps rigides » ; le PPU de chaque monde reste) ; retirer la mention « à fixer avant l'API Lua ».
- `CLAUDE.md` : tests ajoutés dans la liste. `current.md` : rien (le point n'y est pas écrit).
- Manuel (`manual/`, anglais) : page sur les unités du monde (exemple dans `manual/examples` avec son test, liens `[[api:…]]`) ; `python tools/manual.py build`.
- Supprimer ce plan.

## Hors périmètre
- Unités en mètres des corps rigides (`later.md`, « Corps rigides »).
- PPU par frame d'une animation ou par tuile (la texture entière a un PPU).
- 3D (unité déjà libre).
- Sommets arrondis dans les shaders (`decisions.md`).

## Questions restantes
- Le PPU d'une texture vient-il aussi de sa feuille d'animation (`animations.json`) quand plusieurs animations partagent une texture ? Par défaut non : la texture seule (décision 1) ; à confirmer au début de l'étape 2.

## Modèles recommandés
- Discussion A : étapes 1 et 2 (modèle de données, rendu) et 3 (texte, mise en page) : le plus capable, effort `high` ; étapes 4 à 6 : `medium` ; étape 7 (migration, références d'images) et 8 (docs) : modèle plus économique, effort `medium`.
- Discussion B (`/pr-ml`) : le plus capable, effort `high` (diff transversal relu au regard de ce plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/unite-du-monde.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/unite-du-monde`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `WorldUnits2D`, `PhysicsCratesScene`, `PixelPerfect2D`, jeu de la leçon). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml <branche>`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».
