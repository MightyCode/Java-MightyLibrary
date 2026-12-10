# Import Tiled

**Statut : validé.**

## Décisions prises
1. Modèle de carte maison **complété et générique** (calques ordonnés de tuiles et d'objets, propriétés typées, propriétés et zones des tuiles) ; un lecteur par logiciel : lecteur maison `.tilemap`/`.tileset` gardé basique (son format de fichier ne change pas), lecteur Tiled ajouté au moteur. Ce qui serait propre à Tiled sans être générique irait dans une extension du modèle côté Historia (a priori rien : le lecteur résout templates et classes à la lecture).
2. Lecteurs choisis par l'**extension**, derrière les chargeurs existants (`TileMapLoader`, `TileSetLoader` : `Resources` n'accepte qu'un chargeur par type), enregistrés par les plugins (`EngineRegistry`) : un jeu ou un mod ajoute le sien (LDtk…).
3. Templates `.tj` et projet `.tiled-project` = ressources à part, dépendances des cartes (rechargement à chaud en chaîne).
4. Références entre fichiers (tilesets, templates, images, projet) résolues par **chemin logique** des sources (recherche par chemin ajoutée à `Resources`), jamais par nom court ; chemin absent ou hors des sources = `ResourceException` qui le nomme.
5. Objets en **pixels de la carte, Y vers le bas** ; chaque objet rend sa boîte haut-gauche + taille quelle que soit sa forme (objet tuile ramené de son coin bas gauche au haut gauche), points et sommets relatifs à elle ; conversion en unités du monde (PPU) à la demande.
6. Objets et propriétés en **lecture seule** ; les tuiles restent modifiables (`setTileType`).
7. Ordre de dessin : le modèle garde la liste ordonnée de tous les calques ; le renderer regroupe les calques de tuiles consécutifs en **tranches** coupées par chaque calque d'objets ; le jeu dessine ses entités entre deux tranches. Les catégories du format maison restent une plage de calques nommée.
8. Retournements de Tiled (bits H, V, diagonale du gid) traduits dans l'encodage rotation/retournement du moteur (8 orientations parmi ses 16) ; les zones de la tuile suivent son orientation.
9. Grille arcade : construite depuis **des calques et une règle tuile → genre** donnés par le jeu ; **plusieurs boîtes par case** (pixels entiers, sans allocation par pas) tirées des zones des tuiles ; zone non rectangulaire = sa boîte englobante + WARNING une fois par tuile.
10. Projet Tiled **déclaré par le jeu** (chemin logique, en enregistrant le lecteur Tiled) ; plusieurs projets (mods) fusionnés dans l'ordre des plugins ; sans projet, les valeurs du fichier seules ; une classe inconnue n'est pas une erreur.
11. Tout tileset référencé est chargé (un objet tuile rend son tileset et sa tuile, le jeu peut le dessiner) ; l'atlas de la carte ne contient que les tilesets de ses calques de tuiles.
12. Fichiers de test et de démo **écrits pour le projet** (aucune image d'Historia dans le moteur) ; image du tileset de démo générée pour le projet (la licence de `textures/world/*.png` est à confirmer).
13. Périmètre : la lecture et ce qu'il faut pour jouer une salle ; `.world` plus tard.
14. Historia déplace `tiled/`, `.tiled-project` et `assets/icons.png` dans `resources/` (tâche du jeu, `todo-jeu.md`).

## Pour démarrer
- Lire : `docs/later.md` « Import Tiled » et « Physique arcade : suites » ; `docs/architecture.md` (ressources, sources et chemins logiques, `TileMap`, `TileMapRenderer`, catégories de calques, physique arcade) ; `docs/manuel.md` pour la page du manuel.
- Côté jeu (lecture seule) : `C:\Autres\Projet\historia-vision-stone\documents\05-outils-et-pipeline.md` (Tiled), `06-besoins-moteur.md` §3 ; cartes réelles dans `tiled/` (ou `resources/` une fois déplacées) : `map/sanctuary.tmj`, `tileset.tsj`, `icons.tsj`, `template/*.tj`, `historia-vision-stone.tiled-project`. Elles servent à vérifier le lecteur à la main (`scenario.py --project`), jamais copiées dans le moteur.
- Branche de sujet : `feature/import-tiled`.
- Compiler et tester avec les commandes de `CLAUDE.md`, vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
- `resources/map` (`STABLE`) : `TileMap` (calques `TileLayer[]`, catégories nom → plage de calques, `TileSetAtlas`, version des tuiles, rechargement par `swapContent` qui signale les changements perdus), `TileSet` (texture par **nom**, taille des tuiles, `TileAnimation` (durées), rotation/retournement encodés dans l'id : `id * 16 + flip * 4 + rotation` selon `useRotation`/`useFlip` du tileset), `TileMapLoader`/`TileSetLoader` (format texte, ressource nommée par le nom court du fichier, `getFileName`).
- `Resources` : un chargeur par type (`checkedLoaders`), ressources rangées par type puis nom court ; pile de sources et chemins logiques (`resources/source`) ; dépendances (`DataType.addDependency`, `dependents`).
- `graphics/game/LayersTileMapRenderer` : un `TileMapRenderer` par catégorie, `display(catégorie)`, `display()`.
- `physics/arcade` (`EXPERIMENTAL`) : `IArcadeGrid` (cases `EMPTY`/`SOLID`/`ONE_WAY`, toujours pleines), `ArrayArcadeGrid`, `TileMapArcadeGrid` (un calque d'une catégorie, numéro de tuile → `EArcadeCell`, lu en direct, résolu une fois par version), `ArcadeDebugDraw`.
- `org.json` déjà en dépendance ; `java.util.zip` pour zlib/gzip.
- Tests de la zone : `resources/map` (cartes, tilesets, positions, version, rechargement), `TileMapRendererTest`, `TileMapLayersGLTest`, `TileMapBatchGLTest`, `TextureRegionsGLTest`, `TileMapArcadeGridTest` et tous les tests `physics/arcade`, `CratesLevelTest`.
- Boîte d'arrivée du jeu (`documents/manques-moteur.md`) : vide au moment du plan ; la relire au début et à la fin.

## Décisions
- Noms (proposés, inspirés de libGDX) : `MapProperties` (valeurs typées en lecture seule), `MapLayer` (base : `id`, nom, classe, visible, opacité, décalage, teinte, parallaxe, propriétés, indice dans la carte), `TileLayer` (existant), `ObjectLayer`, `MapObject` (id, nom, classe, forme `EMapObjectShape` : rectangle, point, ellipse, polygone, polyligne, tuile ; boîte, rotation en degrés, sommets, tuile (tileset, id, orientation), propriétés), `TileShape` (zone d'une tuile en pixels de la tuile). Un nom qui heurte un nom existant de la bibliothèque est changé à l'implémentation et noté dans le « Bilan ».
- Statut `@API` : ajouts dans `resources/map` en `EXPERIMENTAL` par annotation de type (le package reste `STABLE`) ; lecteur Tiled dans un nouveau package `resources/map/tiled` `EXPERIMENTAL` (`package-info`, `exports`, liste de la Javadoc du module).
- Propriétés : types `bool`, `int`, `float`, `string`, `color` (`#AARRGGBB` → couleur du moteur), `file` (chemin logique résolu), `object` (id d'objet de la carte, `TileMap.object(id)`), `class` (`MapProperties` imbriquées), énumération (valeur du fichier : texte ou entier). Getters avec défaut (`getFloat(nom, défaut)`), lecture sans allocation pour les types primitifs. Ordre de résolution : défauts de la classe (projet) < template < objet.
- Propriétés d'une tuile à une position : `TileMap.tileProperties(calque, x, y)` et `tileShapes(calque, x, y)` (zones orientées comme la tuile posée) ; le sens des propriétés reste au jeu.
- Tiled : CSV et base64 (sans compression, zlib, gzip ; taille décompressée bornée à celle du calque) ; tilesets externes et intégrés ; groupes de calques aplatis (décalages additionnés, visibilité et opacité combinées) ; calques d'images et objets texte ignorés avec un WARNING ; refusés par `ResourceException` : carte infinie, non orthogonale, zstd, tileset collection d'images, marge ou espacement non nuls (si le tileset maison ne les gère pas : à vérifier, sinon les gérer).
- Animations de tuiles Tiled → `TileAnimation` (millisecondes → unité du moteur).
- Renderer : calques invisibles non dessinés ; opacité, décalage, teinte et parallaxe gardés par le modèle, non appliqués au dessin (WARNING une fois par carte si un calque dessiné s'en sert ; noté dans `later.md`).
- Rechargement : une carte relue garde ses objets lus par version (`DataType.getVersion()`) ; c'est au jeu de refaire ses entités.
- Commande `map` (niveau `DEV`) : `map info <carte>` (calques dans l'ordre et leur genre, tranches, tilesets, nombre d'objets), `map objects <carte> [--layer <id>]`, `map tile <carte> <x> <y>` (tuile de chaque calque, propriétés, zones) ; message court, détail dans les `data`.
- Thread : lecteurs sur les workers (I/O et CPU), atlas et renderers sur le thread principal comme aujourd'hui.

## Étapes (un commit par étape)
1. **Plan** : ce fichier tel quel.
2. **Recherche par chemin** : `Resources` trouve la ressource d'un type par chemin logique ; résolution d'un chemin relatif à un fichier (`..`, `/`, `\`), refus d'un chemin hors des sources. Tests sans GL (trouvé, absent, deux fichiers de même nom dans deux dossiers, source plus haute qui remplace). Fusionnable seule.
3. **Lecteurs par extension** : interfaces des lecteurs de cartes et de tilesets, section d'`EngineRegistry` qui les enregistre (ordre des plugins, collision d'extension = erreur), `TileMapLoader`/`TileSetLoader` qui choisissent par extension ; lecture texte actuelle déplacée telle quelle dans les lecteurs maison. Tests : lecteur d'un plugin choisi, extension inconnue ignorée, tous les tests de cartes inchangés. Fusionnable seule.
4. **Modèle générique** : `MapProperties`, `MapLayer`/`TileLayer`/`ObjectLayer`/`MapObject`, propriétés et classe de la carte, liste ordonnée des calques (catégories maison = plages de calques de tuiles), propriétés et zones des tuiles dans `TileSet`, `tileProperties`/`tileShapes`/`object(id)`, échange au rechargement. Tests sans GL (modèle rempli à la main, requêtes, orientation des zones pour les 8 orientations, rechargement).
5. **Tileset Tiled** (`.tsj`, package `tiled`) : image par chemin → texture, taille, propriétés et classe des tuiles, zones (`objectgroup`), animations. Fichiers de test écrits dans `mightylib/src/test/resources/tiled/`. Tests sans GL.
6. **Projet Tiled** (`.tiled-project`) : classes (membres typés, défauts, classes imbriquées, `useAs`), énumérations ; déclaration par le jeu ; fusion de plusieurs projets. Tests.
7. **Templates** (`.tj`) : objet + tileset propre du template, surcharges d'objet. Tests.
8. **Carte Tiled** (`.tmj`) : tilesets (externes par chemin, intégrés), plages de `firstgid`, calques CSV/base64/zlib/gzip, retournements → encodage maison, groupes, calques d'objets (formes, objets tuiles normalisés, templates, classes du projet, propriétés `object`), refus listés ci-dessus, dépendances (tilesets, templates, projet) pour le rechargement en chaîne. Tests : un fichier par cas (dont des copies réduites, écrites à la main, des situations d'Historia : calques de même nom, objet hors des bornes, largeur réelle, tileset d'objets seulement) ; erreurs = `ResourceException` lisible.
9. **Tranches au dessin** : renderer par tranches (calques de tuiles consécutifs visibles, coupés par les calques d'objets), dessin d'une tranche avant ou après un calque d'objets, atlas limité aux tilesets des calques. Test GL du kit (`TileMapLayersGLTest` complété : entité dessinée entre deux tranches, calque invisible, même image que les catégories pour une carte maison).
10. **Grille arcade à boîtes** : `IArcadeGrid` rend les boîtes d'une case (sans allocation), `ArrayArcadeGrid` qui les règle, `TileMapArcadeGrid` sur plusieurs calques avec une règle tuile (propriétés) → genre et boîtes des zones, traversable = haut de chaque boîte, `ArcadeDebugDraw` qui les montre. Tests : acteur posé sur une demi-tuile au pixel, quart, traversable de 5 px, caisse poussée sur une boîte, tuile retournée, déterminisme, aucune allocation par pas (`Allocations`), tests arcade existants et `CratesLevelTest` inchangés.
11. **Commande `map`** : syntaxe déclarée, tests `MapGenComTest`.
12. **Démo** : image de tileset générée pour le projet (tuiles pleines, demi, quarts, traversables fines), fichiers Tiled dans `resources/` (carte, tileset, template, projet de démo), scène `TiledMapScene2D` (dans `DemoScenes`) : caméra libre (`DemoCamera.free`), objets dessinés entre les tranches (boîtes et classe), caisses qui tombent sur les tuiles partielles, `ArcadeDebugDraw`. Test de fumée. L'utilisateur rouvre la carte dans Tiled et la réenregistre : elle doit rester lue.
13. **Manuel** : page anglaise et française « Tiled maps » (charger, calques et tranches, objets et propriétés, projet, grille arcade), exemple dans `manual/examples` avec son test.
14. **Docs** (liste ci-dessous) et `todo-jeu.md` d'Historia : déplacer les fichiers Tiled et `icons.png` dans `resources/`, déclarer le projet, charger les salles par le lecteur, collision par la règle tuile → genre, dessiner le joueur entre les tranches, vérifier les salles par `map info`.

## Démo
`TiledMapScene2D` (étape 12), inscrite dans `DemoScenes` avec sa description ; aucune scène existante modifiée.

## Documents à mettre à jour à la fin
- `architecture.md` : modèle de carte générique, lecteurs par extension, recherche par chemin, lecteur Tiled, tranches, boîtes de la grille arcade.
- `debug-tools.md` : commande `map`.
- `decisions.md` : un modèle de carte, un lecteur par logiciel ; références par chemin logique.
- `later.md` : section « Import Tiled » réduite à son reste (`.world` et salles voisines, rechargement vu par le jeu, état partagé entre scènes, objets → entités, opacité/décalage/teinte/parallaxe au dessin, cartes infinies, zstd) ; la ligne « À décider : Tiled format principal… » supprimée (décidé) ; ligne « tuiles partielles » de « Physique arcade : suites » supprimée.
- `licence.md` : image du tileset de démo (écrite pour le projet).
- `CLAUDE.md` : tests couverts.
- `current.md` : rien à laisser.
- Historia : `documents/todo-jeu.md` ; lignes de `manques-moteur.md` prises supprimées.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Fichier de monde `.world`, chargement des salles voisines, transitions : `later.md`.
- État d'une carte partagé entre scènes (instance liée aux sauvegardes), objets → entités (« Entités et scripts Lua ») : `later.md`.
- Opacité, décalage, teinte et parallaxe des calques au dessin ; cartes infinies, zstd, tilesets collections d'images : `later.md`.
- Format maison enrichi (objets ou propriétés dans `.tilemap`) : non prévu.

## Questions restantes
- Le rechargement d'une dépendance (tileset, template, projet) relit-il ses dépendants aujourd'hui ? À vérifier au début de l'étape 3 ; sinon, le modèle à corriger est discuté avant l'étape 8.

## Modèles recommandés
- Discussion A, étapes 2 à 10 : Opus 5.5, effort `high` (modèle durable, lecteur, physique sans allocation).
- Étapes 11 à 14 : Sonnet 5.5, effort `medium` (commande, démo, manuel, docs).
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/import-tiled.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/import-tiled`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`TiledMapScene2D` : objets entre les tranches, caisses sur les tuiles partielles, `?map info`, carte de démo réenregistrée dans Tiled ; salles d'Historia lues par `scenario.py --project`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/import-tiled`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan ».

## Bilan
### Fait
Les 14 étapes, dans l'ordre, sur `feature/import-tiled` : recherche par chemin (`getResourceByPath`, `resolveResource`), lecteurs par extension (`IResourceReader`, `registry.resources().reader`, formats texte du moteur dans `TextTileMapReader`/`TextTileSetReader`), modèle générique (`MapLayer`, `TileLayer`, `ObjectLayer`, `MapObject`, `MapProperties`, `TileShape`, propriétés et zones des tuiles), lecteur Tiled (`.tsj`, `.tiled-project`, `.tj`, `.tmj` ; `Tiled.register`), tranches (`TileMapSlice`, `SlicedTileMapRenderer`, `TileMapRenderer.ofSlice`), grille arcade à boîtes (`IArcadeGrid.box`, `ArrayArcadeGrid.setBoxes`, `TileMapArcadeGrid.ofTileRule`), commande `map`, scène `TiledMapScene2D`, guide « Tiled maps » (anglais et français, exemple `TiledRoom`), docs, `todo-jeu.md` d'Historia (non commité dans le dépôt du jeu : il a des changements en cours de l'utilisateur). `manques-moteur.md` d'Historia : vide, rien à prendre.

### Écarts au plan et raison
- Étapes 7 et 8 en un seul commit : templates et cartes partagent la lecture des objets (`TiledObjects`), un template seul n'avait rien à lire sans la carte.
- Un commit de plus entre 10 et 11 : une carte dont les calques de tuiles ne dessinent aucun tileset (objets seuls, calques vides) plantait à la construction de l'atlas (`IndexOutOfBoundsException`), trouvé par `MapGenComTest` ; atlas d'un pixel transparent, taille de tuile prise de la carte.
- Décision 10 : les projets sont fusionnés dans l'ordre où le jeu les donne à `Tiled.register` (pas dans l'ordre des plugins) ; un mod remplace le lecteur (`replaceReader`) pour ajouter les siens. Un projet par plugin demandera un point d'enregistrement dans `EngineRegistry` (à discuter avec le modding).
- Noms courts gardés (question posée à l'utilisateur, « Garder les noms courts ») : deux fichiers de même nom dans deux dossiers entrent en collision ; noté dans `decisions.md` et le guide.
- Limites connues, notées dans `later.md` (« Import Tiled : suites ») : tuile animée retournée ou tournée figée sur sa première image ; zone de tuile tournée ignorée (WARNING) ; ellipse et polygone = boîte englobante dans la grille (WARNING une fois par tuile) ; l'image d'un tileset doit être une texture déclarée dans `textures.json`.
- L'exemple du manuel garde ses fichiers dans son jar (`manual/examples/src/main/resources/assets/room/`, source `classpath()`) : les inclusions du manuel ne lisent que `manual/examples/src`.
- La section « Import Tiled : suites » de `later.md` est placée après « Entités et scripts Lua » (le point en tête devient les entités) : ses restes attendent les entités (objets → entités, rechargement vu par le jeu) ou une demande d'Historia (`.world`). À confirmer par l'utilisateur.

### Vérifié et comment
- Suite complète (`mvn -o -q test`, GL compris) verte après chaque étape ; tests ajoutés : `ResourcesByPathTest`, `MapReadersTest`, `TileMapModelTest`, `MapObjectTest`, `MapPropertiesTest`, `TileShapeOrientationTest`, `TiledTileSetReaderTest`, `TiledProjectTest`, `TiledTemplatesTest`, `TiledMapReaderTest`, `ArcadeBoxesTest`, `MapGenComTest`, kit `TileMapSlicesGLTest`, manuel `TiledRoomTest` ; compléments de `EngineRegistryTest`, `ResourceSourcesTest`, `ArcadeDebugDrawTest`.
- Test de fumée de la démo (`DemoScenesSmokeGLTest`, 55 cas) avec `TiledMapScene2D` ; `scenario.py` : `map info tiledRoom` (4 calques, 2 tranches, 1 tileset, 11 objets, classe `Room`), caisses posées après 180 ticks sur les demi-tuiles (tuile 1, dessus à +8 px) et sur les planches traversables (tuile 3) vérifiées par `physics bodies` et `map tile`, `leakcheck TiledMapScene2D` sans fuite, aucun ERROR ni WARNING.
- Manuel : `python tools/manual.py build` strict (Javadoc, liens d'API, inclusions) et `python -m unittest discover -s tools/tests` (150 tests) verts.

### À vérifier à la main
- `TiledMapScene2D` : les caisses passent sous l'herbe du calque `Front` (dessinées entre les tranches) ; elles tombent et reposent sur les demi-tuiles, les quarts et les planches fines ; `G` montre les boîtes de la grille et les objets points ; `R` les relâche ; `?map info tiledRoom` dans la console.
- Rouvrir `resources/tiled/tiledRoom.tmj` (et `tiledDemo.tsj`, `demo.tiled-project`) dans Tiled, réenregistrer : la carte doit rester lue (`?map info tiledRoom` identique).
- Salles d'Historia, une fois `todo-jeu.md` fait : `python tools/scenario.py --project <historia> "scene …" wait-loaded "?map info sanctuary"` (calques, tranches, tilesets, objets) et `?map tile` sur une demi-tuile.
