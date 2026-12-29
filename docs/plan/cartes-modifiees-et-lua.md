# Plan — Cartes modifiées et accès des scripts à la partie

**Statut : validé** (objectif « Cartes modifiées et Lua » de `docs/current.md`).

But : les tuiles qu'un jeu change (mur cassé, terrain creusé ou cultivé) appartiennent à la partie et non à la ressource ; un script Lua lit et change les tuiles et les valeurs de la partie.

## Pour démarrer
- Lire : ce plan, `docs/architecture/cartes.md`, `docs/architecture/sauvegardes.md`, `docs/architecture/scripts.md` (points d'injection, modules du moteur, colles), `docs/architecture/rejeux.md` (empreintes), sections « Cartes », « Scripts » et « Sauvegardes de partie » de `docs/limites.md`, points 7, 14 et 16 de `docs/bonnes-pratiques.md` (API publique, code propre), `demo/CLAUDE.md` avant l'étape de la démo.
- Branche de sujet depuis `dev` : `feature/map-instances`.
- Compiler et tester avec les commandes de `CLAUDE.md`, vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.

- **`resources/map/TileMap`** : ressource partagée. `setTileType(calque, x, y, type)` écrit dans ses `TileLayer` (`int[y][x]`), augmente `tilesVersion()` et le compteur privé `tileChanges`. Défauts :
  - le changement dure tant que la ressource reste chargée (autre lot, préchargement d'une voisine), donc passe d'une partie à l'autre, ou se perd à un déchargement ;
  - un rechargement à chaud le perd (`swapContent`, WARNING avec leur nombre) ;
  - rien n'entre dans la partie.
- **Type d'une tuile** : entier propre à la carte. Tiled : `(gid - 1) × 16 + orientation` (`tiled/TiledMapReader.tileLayer`) ; il dépend du `firstgid`, donc des tilesets de la carte et de leur ordre. L'écrire tel quel dans une partie la casserait dès qu'un tileset s'ajoute. `TileSetAtlas` (`getTileSetIndexRelatedTo`, `getStartId`) et `TileSet` (`getConvertedId`, `getTileOrientation`, `getOrientedId`) font la conversion vers (tileset, tuile, orientation).
- **`MapLayer.id()`** : id de Tiled, unique dans la carte, 0 sans id (format texte du moteur, calque fait par le code).
- **Lecteurs de tuiles** : `graphics/game/TileMapRenderer` (compare `getVersion()` et `tilesVersion()`, toute tuile changée reconstruit toute la géométrie), `SlicedTileMapRenderer`, `LayersTileMapRenderer`, `physics/arcade/TileMapArcadeGrid`, `graphics/renderer/_2D/light/TileMapOccluderGrid` (les deux grilles lisent les tuiles à chaque usage, leurs types par version de la carte), `utils/enginecommand/internal/MapGenCom` (`map tile`).
- **Qui change des tuiles** : `algorithms/wavefunctioncollapse/WaveFunctionCollapseGrid` (remplit une carte faite par le code, pas à pas), démo `scenes/sprites/TilesZone`, `scenes/lighting/ShadowsZone`, `scenes/WaveFunctionCollapse2D`.
- **`entities/EntityStates`** : `maps`, `entities`, retirés pour de bon ; `renameMap`, `resetMap`, `clear`, `toJson`, `FromJson` (chaque partie exigée). Donné au monde par `EntityWorld.setStates` ; un monde sans partie a le sien. `EntityWorld.spawnMap(nom, TileMap, x, y)` → `EntityGroup` (`map()`).
- **Scripts** : modules par `registry.scripting().module(...)` (`main/internal/EngineScriptModules`) ; module dont la valeur a un type variable = colle Lua (`options/internal/ScriptOptions` et `assets/mightylib/scripting/options.lua`, modèle à suivre) ; `ScriptComponent.callingEntity(call)`. `self.saved` (`entity.lua`) : nil, booléen, nombre ou texte. Aucun accès aux tuiles ni aux valeurs de la partie.
- **Rejeux** : la partie en cours est dans l'en-tête (JSON) ; l'empreinte `entities` (`replay/StateProbe`) ne voit pas les tuiles.
- **Tests** : `TileMapTest`, `TileMapModelTest`, `TileLayerTest`, `TileMapArcadeGridTest`, `ArcadeBoxesTest`, `TileMapOccluderGridTest`, `WaveFunctionCollapseGridTest`, `EntityStatesTest`, `GameSaveTest`, `MapGenComTest` ; kit : `TileMapLayersGLTest`, `TileMapSlicesGLTest`, `TileMapAttributesGLTest`, `TileMapBatchGLTest`.
- **Hors du moteur** : Godot range les cases dans le calque de la scène, à part du tileset, et désigne une tuile par source, place et variante ; libGDX partage l'instance d'une ressource ; Tiled dit qu'un numéro global ne vaut que dans sa carte ; Factorio donne une table gardée par mod, sans fonctions.

## Décisions
Validées :
1. **`TileMap` en lecture seule une fois chargée** : `TileMap.setTileType` et `tilesVersion` disparaissent, sans alias. Deux façons de changer une tuile laisseraient le défaut ouvert.
2. **La partie garde les seuls changements** : calque, case, nom du tileset, tuile, orientation (ou vide). Le changement du joueur gagne toujours, même si la carte a changé dessous : une retouche de décor ne referme pas un mur cassé. Une étape de conversion (`ISaveUpgrade`) peut remettre une carte à neuf.
3. **Identifiant complet dans les scripts** : `save.get("historia:gems")`, comme `options.get`. Pas l'espace du script : un mod qui remplace un script du jeu lirait une autre section. Espace qui n'est celui d'aucun plugin : erreur à la ligne. Sans partie en cours : `get` et `set` sont des erreurs, `save.exists()` le dit.
4. **Module `tiles` en Lua** sur la carte de l'entité qui appelle.
5. **Les lecteurs de tuiles ne prennent que l'instance**, plus la carte : donner la carte nue à l'un d'eux serait un mur invisible, le compilateur le refuse. Prix : une ligne de plus pour une carte qui ne change jamais.
6. **Coût d'une tuile changée corrigé dans ce plan au-delà de 2 ms** (étape 7).
7. **Démo** : une zone de `SaveSlots2D` et un mur cassé par un script dans `LuaPlatformer2D`.

Conséquences :
8. **`TileMapInstance`** (`resources/map`, `final`) : une carte et ses changements. `new TileMapInstance(map)` : changements oubliés avec elle. `new TileMapInstance(map, changements)` : ceux de la partie. `EntityWorld.instance(nom, map)` = la seconde avec `states().tiles(nom)`, le chemin courant d'une salle.
9. **`TileChanges`** (`resources/map`, `final`) : les changements d'une carte, tenus par `EntityStates.tiles(nom)`, vivants comme `self.saved` : rien à recopier à l'écriture. Deux instances sur les mêmes changements (carte posée deux fois) se voient l'une l'autre.
10. **Copie d'un calque à sa première tuile changée** : lire une case coûte autant qu'avant, une carte intacte ne copie rien.
11. **Remettre la tuile de la carte oublie le changement** : la case suit de nouveau la carte.
12. **Rechargement à chaud** : les changements sont réappliqués, plus de WARNING de perte.
13. **Changement qui ne s'applique pas** (calque, tileset ou tuile disparus, case hors de la carte) : ignoré, gardé dans la partie, un WARNING par instance et par version de la carte, avec leur nombre.
14. **Calque nommé par son id de Tiled dans la partie**, comme les objets ; sans id (0), par son numéro parmi les calques de tuiles. Les deux écrits par des clés différentes.
15. **En Lua, calque par son nom, cases comptées depuis 0** comme dans Tiled ; nom porté par plusieurs calques de tuiles, ou par aucun : erreur à la ligne.
16. **Aucun numéro de format changé** : aucune version publiée, une partie de développement déjà écrite devient `DAMAGED`.

## Étapes
Une étape = un commit. Les étapes 1 à 4 forment un tout ; 5, 6 et 7 peuvent chacune être fusionnées seules après elles.

### 1. `TileChanges` et sa place dans les états
- `resources/map/TileChanges` : `isEmpty()`, `count()`, `clear()`, `renameTileset(de, vers)`, `moveLayer(de, vers)` (pour une étape de conversion), version interne augmentée à chaque changement, `toJson()`, `FromJson` (contenu invalide : `IllegalArgumentException`).
- JSON, une entrée par calque et par tileset, cases en liste plate : `[{"layer": 3, "tileset": "walls", "cells": [x, y, tuile, orientation, …]}, {"layer": 3, "cells": [x, y, …]}]` ; sans `tileset` : cases vidées ; `"tileLayer": n` à la place de `layer` pour un calque sans id. Ordre stable (calque, tileset, ligne, colonne).
- `EntityStates` : `tiles(nom)` (fait au premier appel), partie `"tiles": {"room": […]}` exigée à la lecture, cartes sans changement non écrites ; `renameMap`, `resetMap`, `clear`, `isWritten` et `toString` les comptent.
- Tests : `TileChangesTest` (écriture, relecture, ordre, refus de chaque champ invalide, renommages), `EntityStatesTest` et `GameSaveTest` complétés (carte renommée, remise à neuf, conversion).

### 2. `TileMapInstance`
- `resources/map/TileMapInstance` : `map()`, `changes()`, `getTileType(calque, x, y)`, `setTileType(calque, x, y, type)`, `tilesVersion()`, `tileProperties`, `tileShapes` à une case ; mêmes exceptions hors de la carte que `TileMap`. Type qui n'est celui d'aucune tuile de l'atlas (autre que -1) : `IllegalArgumentException`.
- `TileMap.tileType(tileset, tuile, orientation)` : le type d'une tuile nommée, -1 si la carte ne l'a pas.
- Resynchronisation quand la version de la carte ou celle des changements diffère de la dernière vue (rechargement, `resetMap`, autre instance) : calques touchés recopiés, changements réappliqués, `tilesVersion` augmentée. La comparaison est un test d'entiers dans `getTileType`, sans allocation.
- Tests (`TileMapInstanceTest`) : la ressource ne change jamais ; copie du seul calque touché ; tuile remise = changement oublié ; rechargement d'une carte dont l'ordre des tilesets a changé ; calque, tileset ou case disparus (gardés, WARNING unique) ; deux instances sur les mêmes changements ; `resetMap` vu par l'instance vivante.

### 3. Les lecteurs prennent l'instance, `TileMap` se ferme
- `TileMapRenderer`, `SlicedTileMapRenderer`, `LayersTileMapRenderer`, `TileMapArcadeGrid`, `TileMapOccluderGrid` et `EntityWorld.spawnMap` prennent une `TileMapInstance` à la place de la `TileMap` (constructeurs, fabriques, `setTileMap`/`setTilemap`, accesseurs). `spawnMap(instance, x, y)` prend le nom de la ressource, `spawnMap(nom, instance, x, y)` un autre. `SlicePlacement`, `ImageLayerRenderer`, `MapObject.boxInUnits` et `MapRoutes` ne lisent aucune tuile et gardent la `TileMap`.
- `EntityWorld.instance(nom, map)` ; `EntityGroup.tiles()` rend l'instance, `EntityGroup.map()` reste la carte (objets, propriétés).
- `TileMap.setTileType`, `tilesVersion`, `tileChanges` et le WARNING de perte supprimés ; `TileLayer.setTileType` refusé (`IllegalStateException`) une fois sa carte chargée.
- `WaveFunctionCollapseGrid` : écrit dans une `TileMapInstance` donnée (calque 0) au lieu de refaire les calques de la carte ; la scène construit la carte vide, puis l'instance.
- Adapter démo, exemples du manuel et tests. Images de référence inchangées (`ReferenceSprites2D` dessine la même chose).
- Tests : ceux des lecteurs passés sur l'instance ; un test qui change une tuile et la voit dans les collisions, les ombres et le dessin (kit).

### 4. Rejeux et commandes
- `StateProbe` : empreinte `tiles` d'un monde (changements des instances de ses groupes), pour qu'un rejeu nomme la bonne cause. Partie d'avant la scène relue avec ses tuiles.
- `map tile` : une carte qu'un groupe vivant utilise montre la tuile de la carte et celle de l'instance ; `map changes <carte> [--reset]` (`DEV`) : changements par calque, remise à neuf.
- Tests : `MapGenComTest`, test de rejeu qui diffère par une tuile.

### 5. Module `save` des scripts
- `saves/internal/ScriptSaves` et colle `assets/mightylib/scripting/save.lua`, sur le modèle de `ScriptOptions` : `save.get(identifiant)` (nil si absent), `save.set(identifiant, valeur)` (nil retire), `save.exists()`. Espace avant le premier `:`, clé libre après ; mêmes types et mêmes bornes que `self.saved`.
- L'espace est vérifié contre les plugins du registre avant `section(espace)` : une faute de frappe ne crée pas de section.
- Lua API générée (`lua api`, LuaLS) : signatures déclarées comme `options.get`.
- Tests : types, bornes, suppression, espace inconnu, sans partie, partie changée entre deux appels, aucune allocation par lecture (modèle `ScriptAllocationsTest`).

### 6. Module `tiles` des scripts
- `tiles.get(calque, colonne, ligne)` → `tileset, tuile, orientation`, nil pour une case vide ; `tiles.set(calque, colonne, ligne, tileset, tuile[, orientation])` ; `tiles.clear(calque, colonne, ligne)` ; `tiles.cell(x, y)` → colonne, ligne d'un point du monde (décalage du groupe, `pixelsPerUnit`, taille de tuile).
- Sur `EntityGroup.tiles()` de l'entité qui appelle ; entité sans groupe : erreur à la ligne. Hors de la carte, tileset ou tuile inconnus : erreur à la ligne.
- Tests : chaque fonction et chaque erreur ; un script qui casse un mur, la salle quittée puis reprise.

### 7. Coût d'une tuile changée
- Banc (`-Dmightylib.bench=true`) : une tuile changée par image sur une carte de 256 × 256 à trois calques, sur le CPU et à l'envoi ; écriture et lecture d'une partie de 100 000 cases changées.
- Au-delà de 2 ms par changement sur cette carte : `TileMapRenderer` ne réécrit que les tuiles changées depuis sa dernière version (place de chaque case dans ses tampons, reconstruction entière quand une case vide se remplit sans place libre, qu'une tuile animée entre ou sort, ou que la carte est relue) ; tests `TileMapLayersGLTest` et `TileMapRendererTest` complétés : même image qu'une reconstruction entière. En dessous : noter la mesure dans `limites.md`, rien de plus.
- Le seuil porte sur le CPU et l'envoi ensemble ; donner les deux chiffres, avant et après, dans le « Bilan ».

### 8. Démo, exemple, documents
Voir les deux sections suivantes. Suite complète, `scenario.py`, `manual.py build`.

## Démo
- `SaveSlots2D`, nouvelle zone `ground` (inscrite dans `DemoScenes`) : un petit terrain de tuiles à creuser et à reboucher, gardé par emplacement ; changer d'emplacement montre l'autre terrain. En Java, par `TileMapInstance`.
- `LuaPlatformer2D` : un mur cassé par un script (`tiles.clear`), avec un compte dans la partie (`save.get`/`save.set`), collisions comprises ; salle quittée puis reprise : le mur reste cassé.
- Manuel : exemple `DugGround` (`manual/examples`) : une carte, un mur cassé en Java, écrit puis relu dans une autre partie ; ses pages : « Changing tiles » dans `guides/tiled-maps.md`, « Tiles kept in the save » dans `guides/entities.md`, modules `save` et `tiles` dans `guides/entity-scripts.md` (anglais).

## Documents à mettre à jour à la fin
- `docs/architecture/cartes.md` (carte en lecture seule, instance, changements), `sauvegardes.md` (contenu, fichier), `scripts.md` (modules `save` et `tiles`), `rejeux.md` (empreinte `tiles`), `physique-arcade.md`, `eclairage-2d.md`, `entites.md` (`instance`, `EntityGroup.tiles`), `demo.md`.
- `docs/debug-tools.md` : `map tile`, `map changes`.
- `docs/decisions.md` : instance et changements, le joueur gagne, tuile nommée par son tileset, identifiant complet dans `save`.
- `docs/limites.md` : retirer la ligne des changements perdus au rechargement ; réécrire celle de `TileMapRenderer` d'après l'étape 7 ; ligne « Objets d'une partie en Lua » sans son renvoi à `current.md` ; ajouter les limites de « Hors périmètre ».
- `docs/tests.md`, `licence.md` si une image s'ajoute.
- `docs/current.md` : supprimer la puce « Cartes modifiées et Lua » ; le cadrage ne dit plus qu'il manque les cartes et les scripts.
- `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md`, section « Données du joueur » : ce que le jeu doit changer (`Room`, `RoomPlay`, `RoomScene` : une instance par salle, faite par `world.instance`, donnée au dessin, aux deux grilles et à `spawnMap` ; `climbable` et `damages` de `Room` sont calculés une fois et ne suivraient pas une tuile changée), `save.*` et `tiles.*`, parties de développement à effacer, moteur à réinstaller, « (moteur, branche `feature/map-instances`) » ; retirer sa ligne « Pas encore dans le moteur ». Même note, courte, dans Dualz (rien à faire : aucune carte).
- Supprimer ce plan : discussion B.

## Hors périmètre
- Taille d'une carte, calques, objets et propriétés modifiables en jeu : `limites.md`, « Cartes ».
- Listes et tables dans `save.set` : un `SavedObject` reste à Java (`limites.md`, « Scripts »).
- États d'un mod retiré, tuiles comprises : ligne existante de `limites.md`, « Entités », à compléter.
- Test d'acceptation des sauvegardes (la serre) : objectif suivant de `current.md`.
- Présence Discord avant l'option du joueur (boîte de Dualz) : discussion à part.

## Questions restantes
Aucune.

## Modèles recommandés
- **Étapes 1 à 4** : Opus 5.6, effort `high` (modèle durable, API publique, resynchronisation délicate).
- **Étapes 5 à 7** : Opus 5.6, effort `medium` (modules sur un modèle existant, mesure).
- **Étape 8** : Sonnet 5.6, effort `medium` (démo, documents).
- **Discussion B** : Opus 5.6, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/cartes-modifiees-et-lua.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/map-instances`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (zone de `SaveSlots2D` : creuser, écrire, changer d'emplacement, relire ; `LuaPlatformer2D` : mur cassé, salle quittée puis reprise, carte réenregistrée dans Tiled). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/map-instances`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
Les huit étapes, un commit chacune (l'étape 8 en trois : démo, manuel et documents, correction de la démo). Coût d'une tuile changée sur 256 × 256 × 3 calques (`TileMapChangeBenchTest`, calcul et envoi) :

| Cas | Avant | Après |
|---|---|---|
| Tuile remplacée | 20,3 ms | 0,033 ms |
| Case vidée | ≈ 20 ms | 0,005 ms |
| Case vide remplie | ≈ 20 ms | 0,005 ms (59 ms la première fois dans un calque : reconstruction) |
| 100 tuiles remplacées | ≈ 20 ms | 0,18 ms |

Partie de 100 000 cases changées (`TileChangesBenchTest`) : JSON formé en 17 ms sur le thread principal, texte 40 ms, relecture 86 ms, application 3,3 ms, 3,9 Mio.

### Écarts au plan, et pourquoi
- **Étape 7, case vide remplie** : pas de « place libre » réservée, mais une place pour chaque case du calque dès la première case vide remplie. Un sol creusé puis rebouché, ou un jeu qui construit, ne reconstruit donc qu'une fois ; prix : la mémoire d'un calque plein, pour ces seuls calques.
- **API publique ajoutée en plus** : `EntityWorld.instance(TileMap)` (nom de la ressource), `EntityWorld.groups()` (pour `map tile` et `map changes`), `EntityStates.tiles()` (lecture de toutes les cartes), `TileMapInstance.changedSince` et `IChangedTile` (le renderer, et un lecteur de tuiles d'un jeu), `Mesh.updateVboPart`, `TileMap.tilesetName(int)`, `TileChanges.equals`/`hashCode` (empreinte des rejeux tenue à jour à chaque changement).
- **Tileset écrit dans la carte** : nommé `#nom` dans la partie, sans le nom de la carte, pour survivre à une carte renommée.
- **Grilles** : l'accesseur de la carte devient `tiles()` et rend l'instance.
- `entities state` montre aussi les tuiles changées.
- `ScriptValues` : passage des valeurs simples entre Lua et Java, partagé par `self.saved` et `save`, au lieu d'une copie.
- **Démo** : la tuile 6 d'`entitiesTiles.tsj` (planche pleine, jusque-là sans classe) devient un `Block`, pour servir de mur ; aucune image ajoutée.

### Vérifié
- Suite complète (`mvn -o -q test`, tests GL compris) : passée sur `858353755`. Le commit suivant, `c087e5ecb`, ne touche que la démo : `DemoScenesSmokeGLTest`, `DemoScenesLenientSmokeGLTest`, `SmokeCasesTest`, `SaveSlots2DTest` et `DemoScenesTest` repassés dessus.
- `python tools/manual.py build` (anglais et français) et `tools/tests/test_manual.py` : passés.
- En jeu (`scenario.py`) : sol creusé puis écrit dans l'emplacement 3, vide dans le 2, retrouvé dans le 3 (image regardée) ; mur de `LuaPlatformer2D` cassé par deux coups simulés (`combat hit wall`), 3 tuiles vidées et `walls_broken` à 1 dans la partie, encore cassé après un passage par le menu ; `leakcheck SaveSlots2D` sans fuite ; aucune erreur.
- Défaut trouvé en jeu et corrigé (`c087e5ecb`) : le sol de `SaveSlots2D` était dessiné 16 fois trop petit (pixels par unité de la carte et des tuiles différents) ; la variante `slots` de `SmokeCases` regarde maintenant une tuile creusée à l'image.
- Non lancé : `tools/coverage.py` (plancher non relevé), `leakcheck LuaPlatformer2D` à la main (le test de fumée charge la scène deux fois sans fuite), rechargement d'une carte depuis Tiled dans une fenêtre (couvert sans fenêtre par `TileMapInstanceTest`).

### À relire en discussion B
- Le manuel français : `guides/entities.md`, `entity-scripts.md` et `tiled-maps.md` ont changé en anglais, leur traduction est en retard (bandeau, traduction en lot avant une version).
- Notes écrites dans `docs/notes-moteur.md` d'Historia et de Dualz, **non commitées** (celle d'Historia avait déjà des lignes en attente de commit).

### À vérifier à la main par l'utilisateur
- `SaveSlots2D`, zone `ground` (`3` pour un emplacement vide) : cliquer des tuiles (elles se vident, un second clic les remet), F5, `1` ou `2` (un autre sol), `3` puis F9 : les trous sont là.
- `LuaPlatformer2D` : casser le mur devant la sortie (deux coups, X), passer, revenir par la sortie : il reste cassé, le compte à l'écran vaut 1 ; quitter la scène et la relancer : toujours cassé ; R : il est refait, le compte reste.
- La même scène, mur cassé, `luaPlatformerRoom.tmj` réenregistré dans Tiled avec une autre tuile changée : la retouche apparaît, le mur reste cassé.
- Les parties de démo déjà dans `data/saves/` sont de l'ancien format, donc `DAMAGED` (décision 16) : Suppr dans `SaveSlots2D`, `saves delete java-platformer` pour `JavaPlatformer2D`.
