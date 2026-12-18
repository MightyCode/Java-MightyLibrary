# Monde de cartes, préchargement des voisines et fondu d'écran

Statut : **validé**. Couvre les quatre objectifs de `current.md` en une branche.

Point de `later.md` : « Import Tiled : monde et salles voisines ». Le moteur fournit un système de monde **généraliste** ; Historia ne s'en sert que pour **précharger** ses salles voisines (ses sorties `ChangeLevel` restent explicites, chaque salle reste en (0, 0)) et pour un **fondu** à chaque changement de salle.

Décisions prises :
- Modèle générique `MapWorld` (cartes et leur rectangle dans le monde, voisinage par contact) rempli par un lecteur par logiciel ; Tiled `.world` = `TiledWorldReader`.
- Le monde **ne dépend pas de ses cartes** (il ne les nomme que par chemin) : le lire ne charge pas le jeu.
- Coordonnées : le modèle donne la position de chaque carte dans le monde ; le jeu choisit de s'en servir (`spawnMap(…, dx, dy)`, `TileMapArcadeGrid.setOrigin` existent) ou de garder ses salles en (0, 0). Rien dans le moteur n'impose l'un ou l'autre.
- Références par ressource **par propriétaire** dans `Resources` (même modèle que les lots et les ressources possédées), maintenant ou en préchargement.
- Voisines = cartes dont le rectangle touche celui de la salle courante ou en est à moins d'une **marge** (pixels, 0 par défaut), sur une **profondeur** réglable (1 par défaut).
- Préchargement = **chargement complet en basse priorité** (carte, dépendances, envoi au GPU), comme les références `preload:` des lots.
- Salle courante **donnée par le jeu** (`setCurrent`) ; `MapWorld.mapAt(x, y)` pour un jeu qui la déduit d'une position.
- Libération **avec une marge d'un cran** : une salle n'est libérée qu'au-delà de la profondeur + 1.
- **Fondu** : composant `ScreenFade2D` dessiné par le jeu (où il veut, avant ou après son interface), horloge réelle par défaut, le jeu décide de la pause.
- **Hors du point** (`limites.md`, « Caméra 2D ») : glissement entre salles et vue des cartes voisines, zones de caméra par salle.

## Pour démarrer
- Lire : `CLAUDE.md` ; `docs/architecture/cartes.md`, `docs/architecture/ressources-cpu.md` (états, priorités, lots, propriétaires), `docs/architecture/camera-2d.md` (caméra d'écran), `docs/architecture/temps.md` (horloges) ; `docs/limites.md` sections « Cartes », « Ressources et chargement », « Caméra 2D » ; `docs/debug-tools.md` section des commandes `map` et `resources` ; `docs/decisions.md` lignes « Un modèle de carte, un lecteur par logiciel » et « Références entre fichiers par chemin logique ».
- Branche de sujet depuis `dev` : `tiled-world-preload`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Cartes** (`mightylib/.../resources/map`) : `TileMap` (ressource, nommée par son fichier sans extension), `TileMapLoader` qui choisit un `IResourceReader<TileMap>` par extension (`resources().readers().find(TileMap.class, path)`). Tiled : `resources/map/tiled`, `Tiled.register(registry, projets…)` enregistre loaders et lecteurs ; `TiledProjectLoader` = modèle d'un loader d'un fichier JSON simple (`exploreResourcesFile`, `filterFile`, `initWithFile` avec `FileMethods.readJSONObject`). Références entre fichiers : `Resources.resolveResource`/`getResourceByPath` (chemin relatif au fichier ; coût d'un échec noté dans `limites.md`, « Cartes »).
- **Aucun lecteur `.world`.** Format Tiled (JSON) : `type: "world"`, `maps[]` (`fileName` relatif au fichier du monde, `x`, `y`, `width`, `height` en pixels), `patterns[]` (`regexp` appliquée aux fichiers du dossier du monde, deux groupes = x et y, `multiplierX/Y`, `offsetX/Y`, `mapWidth/mapHeight` = multiplicateurs par défaut), `onlyShowAdjacentMaps` (affichage de l'éditeur, sans effet en jeu). Source : https://doc.mapeditor.org/en/latest/manual/worlds/.
- **Références de `Resources`** (`resources/Resources.java`, `BatchManager.java`) : une référence est une chaîne ; `addReferenceAndUpdate(data, référence)`/`removeReferenceAndUpdate` (thread principal) ; préfixe `PRELOAD_REFERENCE_PREFIX = "preload:"` = basse priorité (`ResourceScheduler`, files à deux niveaux) ; un lot acquiert aussi les éléments GL de ses données envoyées au GPU (`BatchManager.acquireGLElements`, `sink.acquire(data, urgent)`, `releaseGLElements`). API publique : seulement `loadBatch`/`preloadBatch`/`cancelPreloadBatch`/`unloadBatch` et `addOwnedResource`/`releaseOwnedResource` (ressource créée par un loader) : **aucune référence par ressource nommée**.
- **Entités et physique** : `EntityWorld.spawnMap(nom, carte, dx, dy)`, `removeGroup` ; `TileMapArcadeGrid.setOrigin(x, y)` ; une seule grille par `ArcadeWorld2D` (`setGrid`).
- **Caméra** : `FollowCamera2DComponent.setBounds(…)`, `snapToTarget()` ; caméra d'écran `screenCamera2D()` des vues (PPU 1, taille virtuelle).
- **Courbes** : `physics/tweenings` (`Tweening`, `ETweeningType`, `ETweeningBehaviour`).
- **Temps** : `GameTime` (horloge réelle, horloge du jeu, `pause`, `freeze`) ; `IClock`.
- **Commande `map`** : `utils/enginecommand/internal/MapGenCom.java` (`info`, `objects`, `tile`) ; test `MapGenComTest`.
- **Démo** : `JavaPlatformer2D` (logique `demo/.../scenes/entities/EntitiesLevel`), trois salles `resources/tiled/entitiesRoomA/B/C.tmj` reliées par des sorties `Exit` (point `Spawn` d'arrivée), saut de salle sans transition.
- **Historia** (`C:\Autres\Projet\historia-vision-stone`) : `resources/tiled/map.world` (deux salles contiguës : `map/sanctuary.tmj` en x −320..800, `map/smash-the-stone.tmj` en 800..1600) ; `RoomPlay.enter` (salle en (0, 0), `follow.setBounds(0, 0, largeur, hauteur).snapToTarget()`), `RoomScene.getInvolvedBatch` (toutes les cartes dans un lot au lancement).
- Ailleurs : libGDX `AssetManager.load/unload` (compteur de références), Unity Addressables (poignées `LoadAssetAsync`/`Release`), Godot `ResourceLoader.load_threaded_request` : tous demandent une ressource à la pièce et la libèrent ; LDtk et bevy_ecs_ldtk : niveaux placés dans un monde, voisins créables à leur position.

## Décisions
- **Nom `MapWorld`** (Tiled et LDtk disent « world ») ; pas `WorldMap` (la mini-carte dans les jeux). Package `resources/map` (`EXPERIMENTAL`), classe `final`.
- **Modèle** : liste ordonnée de placements (`MapWorld.Placement` : nom de la ressource `TileMap`, chemin, x, y, largeur, hauteur en pixels du monde), `placement(nom)`, `mapAt(x, y)` (premier dans l'ordre du fichier qui contient le point ; `null` hors de toute carte), `neighbours(nom, marge, profondeur, out)` (parcours en largeur, sans la carte elle-même, ordre stable : par profondeur puis ordre du fichier), `contains(nom)`. Sans allocation pour `mapAt` ; `neighbours` remplit une liste donnée.
- **Cartes du monde résolues par chemin** (`getResourceByPath(TileMap.class, chemin résolu)`) ; carte absente = WARNING (`resources`) qui nomme le monde et le chemin, placement sauté. Pas de dépendance déclarée vers les cartes.
- **Motifs `patterns`** lus : la regexp est appliquée aux chemins des `TileMap` inscrites dont le dossier est celui du monde ; regexp invalide ou moins de deux groupes = WARNING, motif sauté. `onlyShowAdjacentMaps` ignoré sans WARNING.
- **Loader `MapWorldLoader`** sur le modèle de `TileMapLoader` (lecteur choisi par extension, `IResourceReader<MapWorld>`) ; `TiledWorldReader` enregistré par `Tiled.register`. Rechargement à chaud : le monde est relu (version de donnée).
- **API de références** (`Resources`, thread principal, comme `loadBatch`) : `reference(Class<T>, nom, propriétaire)` (urgent), `preload(Class<T>, nom, propriétaire)` (basse priorité), `release(Class<T>, nom, propriétaire)`, `releaseAll(propriétaire)`. Chaîne de référence interne préfixée (ex. `owner:<propriétaire>`, `preload:owner:<propriétaire>`) pour ne jamais rencontrer un nom de lot. Éléments GL de la donnée et de ses dépendances acquis et libérés comme pour un lot (urgent ou non). Nom inconnu = `Logger.Error` (mauvais usage), rien fait. Deux appels identiques = une seule référence (idempotent) ; `reference` puis `preload` du même propriétaire = les deux tenues.
- **`MapWorldPreloader`** (`resources/map`, `final`) : construit avec `Resources`, le nom du monde et un nom de propriétaire ; `setMargin(pixels)`, `setDepth(n ≥ 0)`, `setCurrent(nomDeCarte)` : la carte courante en `reference`, ses voisines (marge, profondeur) en `preload`, les cartes tenues au-delà de la profondeur + 1 libérées ; recalcul quand le monde est relu ; `isReady(nom)` (carte chargée) ; `close()` libère tout (à appeler dans l'`unload` de la scène). Le monde lui-même est tenu en `reference` par le préchargeur. Carte courante absente du monde = WARNING, seule la carte référencée.
- **`ScreenFade2D`** (nouveau package `scenes/transition`, `EXPERIMENTAL`, `package-info.java` et `exports`) : machine à états sans GL (`IDLE` → `OUT` → `COVERED` → `IN` → `IDLE`), `play(secondesAller, secondesRetour, auCouvert)` ; `auCouvert` appelé une fois, au tick où l'opacité atteint 1 ; le retour attend tant que `holdWhile(BooleanSupplier)` est vrai (ex. salle pas encore prête) ; couleur (`setColor`, noir par défaut), courbe (`ETweeningType`/`ETweeningBehaviour`), horloge (`setClock`, horloge réelle du moteur par défaut) ; `alpha()` lisible ; `update()` par tick ; `draw()` dessine un rectangle plein de la taille virtuelle sur la caméra d'écran (rien à opacité 0) ; `play` pendant un fondu = repris depuis l'opacité courante ; `cancel()`. Ressources GL créées au premier `draw`, libérées par `release()`. Aucune allocation par tick.

## Étapes (un commit chacune)
1. **Plan** : ce fichier tel quel.
2. **Modèle `MapWorld`** : `MapWorld` (données, requêtes), `MapWorldLoader`, inscription du loader dans les loaders obligatoires de la bibliothèque (`LibraryLoaders`) ; aucun lecteur encore. Tests `MapWorldTest` (sans GL) : `mapAt` (bords inclus à gauche/haut, exclus à droite/bas ; chevauchement = premier), `neighbours` (contact par un bord, coin seul = voisin ou non : **à trancher en tête de l'étape, recommandation : un coin seul ne compte pas**, marge, profondeur 0/1/2, ordre stable), carte inconnue. Peut être fusionnée seule.
3. **Lecteur Tiled `.world`** : `TiledWorldReader` (cartes, motifs, WARNINGs), `Tiled.register`. Fichiers de test dans `mightylib/src/test/resources/tiled/world/` (monde de trois cartes contiguës, un motif, une carte absente). Tests `TiledWorldReaderTest`.
4. **Références par propriétaire** : `Resources.reference/preload/release/releaseAll`, éléments GL acquis comme un lot (factoriser avec `BatchManager.acquireGLElements` plutôt que copier) ; `resources` montre les références d'une donnée (vérifier que le détail existant les affiche, sinon l'ajouter). Tests `ResourcesOwnerReferencesTest` (sans GL : états, priorité, idempotence, libération qui décharge quand plus rien ne référence, nom inconnu, cohabitation avec un lot qui tient la même donnée). Étape la plus délicate : relire `DependencyGraph` et `ResourceScheduler` d'abord.
5. **`MapWorldPreloader`** : tests `MapWorldPreloaderTest` (ensembles tenus après `setCurrent` en chaîne A→B→C→B : marge d'un cran, `close`, monde relu, carte hors du monde).
6. **Commande `map world`** (`MapGenCom`) : `map world <monde> [carte] [marge] [profondeur]` : placements, et pour une carte ses voisines et leur état de chargement ; syntaxe déclarée, niveau `DEV`, `message` lisible, détail dans `data`. Test dans `MapGenComTest`.
7. **`ScreenFade2D`** : package, classe, `ScreenFade2DTest` (opacité aux instants clés pour chaque courbe, rappel une seule fois, attente de `holdWhile`, reprise en cours, `cancel`, horloge en pause qui n'arrête pas l'horloge réelle). Peut être fusionnée seule.
8. **Démo** : `JavaPlatformer2D` : `resources/tiled/entitiesWorld.world` qui place les salles A, B, C ; les salles sortent du lot de la scène, tenues par un `MapWorldPreloader` (`setCurrent` à chaque entrée) ; changement de salle par `ScreenFade2D` (salle changée au couvert, retour après `isReady`) ; aide F1 complétée (`map world entitiesWorld`). Vérifier dans `DemoScenesTest` si la fonctionnalité doit être déclarée comme zone. Test `EntitiesLevelTest` complété si la logique de sortie change. Vérification en jeu : `python tools/scenario.py "scene JavaPlatformer2D" wait-loaded "map world entitiesWorld entitiesRoomA" "resources TileMap entitiesRoomB"` puis `leakcheck JavaPlatformer2D`.
9. **Manuel** : exemple `manual/examples` (monde de deux salles, préchargeur, fondu) avec son test, page anglaise `guides/map-world.md` (`docs/manuel.md`).
10. **Docs et fin** : documents ci-dessous, suite complète `mvn -o -q test`, `scenario.py`, `manual.py build`, `python tools/install.py` (Historia doit voir l'API).

## Démo
- Scène du groupe : `JavaPlatformer2D` (jeu échantillon en Java aux trois salles), pas de nouvelle scène.
- Exemple du manuel : étape 9.

## Documents à mettre à jour à la fin
- `architecture/cartes.md` : monde de cartes, lecteur `.world`, préchargeur, commande `map world`.
- `architecture/ressources-cpu.md` : références par propriétaire.
- Nouveau `architecture/transitions.md` (`scenes/transition` : `ScreenFade2D`) et sa ligne dans `architecture/index.md`.
- `debug-tools.md` : `map world`, références dans `resources`.
- `decisions.md` : « le monde ne dépend pas de ses cartes » ; références par propriétaire à côté des lots.
- `limites.md` : « Caméra 2D » : la ligne des transitions réduite au glissement et à la vue des voisines (le fondu existe), zones de caméra gardées ; « Cartes » : autres formats de monde (LDtk) si un jeu le demande, plusieurs grilles arcade à la fois (pour voir deux salles) ; « Ressources et chargement » : le budget mémoire reste.
- `later.md` : rien (section déjà retirée au passage du point dans `current.md`) ; la feuille de route cite le point comme en cours : retirer cette mention.
- `limites.md`, « Cartes » : la regexp d'un motif de monde vient d'un fichier (un mod) et n'a pas de garde contre un retour arrière catastrophique.
- `docs/tests.md` : `MapWorldTest`, `TiledWorldReaderTest`, `ResourcesOwnerReferencesTest`, `MapWorldPreloaderTest`, `ScreenFade2DTest`, `MapGenComTest`, test du manuel ; plancher de couverture relevé.
- `current.md` : objectifs du point retirés.
- Historia : `docs/notes-moteur.md` (section « Cartes » ou « Salles », « (moteur, branche `tiled-world-preload`) ») : sortir les salles du lot de `RoomScene`, un `MapWorldPreloader` sur `map` (`setCurrent` dans `RoomPlay.enter`, `close` dans l'`unload`), `ScreenFade2D` aux sorties (`RoomPlay.takeExit` → `enter` au couvert) ; `licence.md` du moteur inchangé (aucune dépendance).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Glissement de caméra entre salles et dessin des cartes voisines (`limites.md`, « Caméra 2D »).
- Zones de caméra par salle lues dans Tiled (`limites.md`, « Caméra 2D »).
- Budget mémoire, manifeste, déchargement selon la mémoire (`limites.md`, « Budget mémoire et chargement en continu »).
- Lecteur de monde LDtk, plusieurs grilles arcade simultanées (`limites.md`, « Cartes »).
- Fondu par post-traitement (point « Effets 2D : particules et post-traitement » de `later.md`).

## Questions restantes
- Tranchée (étape 2) : un coin seul en commun ne fait pas deux cartes voisines, même avec une marge.

## Modèles recommandés
- Discussion A, étapes 1 à 6 (modèle, lecteur, références de `Resources`, préchargeur) : **Opus 5.5, effort high** (API durable, logique de références et de priorités délicate).
- Étapes 7 à 10 (fondu, démo, manuel, docs) : **Sonnet 5.5, effort medium** (composant simple, intégration et docs).
- Discussion B (`/pr-ml`) : **Opus 5.5, effort high** (relire un diff qui touche `Resources` au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/monde-de-cartes.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `tiled-world-preload`. Premier commit : ce plan tel quel, avec le passage du point dans `docs/current.md` et ses retouches de `docs/later.md` et `docs/limites.md` (non commitées dans le dossier du dépôt principal ; dans un worktree, les copier aussi).
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`JavaPlatformer2D` : passer A → B → C → B, fondu sans à-coup, salle suivante déjà chargée (`resources TileMap entitiesRoomC` avant d'y entrer), salle lointaine libérée ; fondu en pause du jeu). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml tiled-world-preload`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étapes 1 à 10, un commit chacune (docs au dernier) sur `tiled-world-preload`.
- `MapWorld` (+ `Placement`), `MapWorldLoader` obligatoire, `TiledWorldReader` (cartes et motifs), `Resources.reference/preload/release/releaseAll` (`OwnerReferences`, `GLElementHolds` partagé avec `BatchManager`), `MapWorldPreloader`, `map world`, `ScreenFade2D` (package `scenes/transition` exporté et listé dans le Javadoc du module), démo `JavaPlatformer2D` (monde `tiled/entitiesWorld.world`, salles sorties du lot `entities`, `EntitiesLevel.setTransition`), exemple `MapWorldRooms` et page `guides/map-world.md`, notes d'Historia (`docs/notes-moteur.md`, section « Salles », non commitées dans son dépôt).

### Écarts au plan
- **Carte courante tenue sous `<propriétaire>/current`** (`MapWorldPreloader.CURRENT_SUFFIX`) : `release` lâche la référence et le préchargement d'une donnée à la fois ; pour qu'une salle quittée reste tenue (marge d'un cran) sans être déchargée, le préchargeur la précharge sous le propriétaire et la référence sous un second nom. API de `Resources` inchangée par rapport au plan.
- **`update()` du préchargeur** (pas dans le plan) : appelé à chaque tick, il recalcule quand le monde est chargé ou relu (« recalcul quand le monde est relu »).
- **Éléments GL des dépendances non acquis** par une référence de propriétaire, seulement celui de la donnée, comme un lot : les dépendances ne sont connues qu'après la lecture (créées à l'usage).
- **Démo** : la salle n'est entrée qu'une fois l'écran couvert **et** sa carte prête (le niveau fait la salle depuis sa carte) ; le niveau ne tique pas pendant le changement ; préchargeur créé dans `init` (l'écran de chargement attend la première salle) et fermé dans `release` (plutôt que l'`unload` du plan : ce qu'`init` crée se libère dans `release`).
- **Trois salles en ligne, profondeur 1** : aucune salle n'est jamais libérée dans la démo (la plus lointaine est à deux pas) ; la libération est couverte par `MapWorldPreloaderTest`. Au départ, C n'est pas chargée.
- Description de `JavaPlatformer2D` réécrite (monde, préchargement, fondu), sans la mention des caisses sur demi-tuiles (250 caractères).

### Vérifié
- Tests du système à chaque étape ; `MapWorldTest`, `TiledWorldReaderTest`, `ResourcesOwnerReferencesTest`, `MapWorldPreloaderTest`, `MapGenComTest`, `ScreenFade2DTest`, `EntitiesLevelTest`, `EntitiesReloadTest`, `DemoScenesTest`, `MapWorldRoomsTest` ; `ApiStatusTest`, `PublicJavadocTest`.
- En jeu (`scenario.py`) : `map world entitiesWorld entitiesRoomA` (B voisine, chargée) ; `?resources TileMap --regex entitiesRoom.*` : A `owner:JavaPlatformer2D/current` + `preload:owner:JavaPlatformer2D`, B `preload:owner:JavaPlatformer2D`, C déchargée sans référence ; `leakcheck JavaPlatformer2D` : aucune fuite ; 0 erreur, 0 avertissement.
- `python tools/manual.py build` : construit.

### À vérifier à la main
- `JavaPlatformer2D` : passer A → B → C → B par les sorties : fondu au noir sans à-coup (le joueur et la caméra arrêtés sous le fondu, caméra déjà sur le joueur au retour) ; dans B, `?resources TileMap entitiesRoomC` montre C chargée **avant** d'y entrer ; dans C, A reste tenue (deux pas).
- Fondu pendant le ralenti (touche L) ou la pause du jeu (`time pause`) : il suit l'horloge réelle, il va au bout.
