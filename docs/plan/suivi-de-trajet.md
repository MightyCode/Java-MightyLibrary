# Suivi de trajet d'une entité, géométrie des objets Tiled en Lua

**Statut : validé** (2026-12-21).

Décisions prises :
- Un seul point pour les deux petites demandes d'Historia (`later.md`, « Petites demandes d'Historia ») : suivi de chemin d'une entité, et forme, boîte et points d'un objet Tiled lisibles en Lua.
- Nom : **route** (`Route`, `RouteComponent`, déclarable Lua `route`, propriété Tiled `Route`) : « path » désigne déjà les chemins vectoriels (`graphics/path`).
- **Trois couches**, chacune utilisable sans la suivante : (1) le trajet et son suiveur, logique pure, sans carte, sans entité, sans physique ; (2) ce qui déplace : un corps arcade seul (sans entité), puis le composant d'entité ; (3) la lecture de Tiled et le déclarable Lua.
- Le trajet se donne dans Tiled de deux façons, lues par la même source : une **liste d'objets** (propriété `LIST` d'objets, des objets point en pratique : l'ordre de la liste fait le tracé) ou un **objet polyligne ou polygone** désigné par une propriété objet. Un objet visé n'a pas besoin d'être une entité.
- Le composant déplace un corps arcade `KINEMATIC` (par `moveTo` avant chaque pas du monde : les passagers suivent), sinon l'entité elle-même (scie, décor). Un ennemi `ACTOR` qui patrouille au sol avec la gravité n'est pas un suivi de trajet (c'est une IA) : hors périmètre.
- Deux tracés, montrés côte à côte dans la démo et validés par l'utilisateur : `LINEAR` (segments droits entre les points) et `SMOOTH` (courbe qui passe par les points et arrondit les coins). La courbe est découpée en une polyligne fine à la construction, suivie par la même logique (vitesse constante sans calcul de plus).
- Trois modes au bout : `PING_PONG` (défaut : repart en sens inverse), `LOOP` (revient au premier point par un dernier segment ; un polygone Tiled est une boucle d'office), `ONCE` (s'arrête au bout ; un nouveau `start` repart dans l'autre sens). Pas de retour par téléportation.
- Vitesse (unités/s) **ou** durée d'un aller complet (secondes, pauses non comprises : le composant en tire la vitesse), pause par point : réglées sur le composant (cas courant). Un objet point de la liste **peut** porter `Wait` (pause, secondes) et `Speed` (vitesse jusqu'au point suivant), qui remplacent alors la valeur du composant pour ce point. Une polyligne n'a que les valeurs du composant.
- Arrivée à un point signalée : rappel Lua `onRoutePoint(i)`, écouteur en Java.
- Accélération et freinage aux **arrêts seulement** (pause, bout du trajet, arrêt demandé), jamais à un point traversé sans pause. Profil en trapèze (accélération en unités/s², 0 = immédiat) : un arrêt demandé en route freine puis s'arrête.
- **Ancre** : le point de l'entité posé sur le trajet, choisi par l'entité, en fraction de sa boîte ; centre par défaut (milieu du haut pour une plateforme : `0.5, 0`).
- **Départ** : l'entité est posée (téléportée) sur le point de départ à son arrivée dans le monde, où qu'elle soit dans Tiled (elle peut être rangée hors de la carte).
- **Réglage par objet depuis Tiled** : des propriétés convenues de l'objet (`Route`, `RouteSpeed`, `RouteDuration`, `RouteWait`, `RouteMode`, `RouteShape`, `RouteAcceleration`, `RouteStart`, `RouteAutoStart`) remplacent les valeurs du script ou du code ; le préfixe se change dans la déclaration. Le cas courant ne demande aucune ligne de script ; le script peut toujours régler son composant lui-même.
- **Sauvegarde au choix du jeu**, rien d'automatique : l'état se lit en trois morceaux (`running`, `direction`, `progress` = distance le long du trajet) et se reprend en tout ou partie ; le jeu décide ce qu'il écrit (`self.saved` en Lua, `EntityState` en Java). Une pause en cours à un point n'est pas gardée.
- En Lua : la géométrie de l'objet de l'entité (`self.object`) et celle d'un objet désigné par une propriété (`self:objectOf`, `self:objectsOf` : entité ou simple donnée de la carte), points en coordonnées du monde **et** relatives au coin de l'objet ; un déclarable `route` dans `components` et son sous-objet `self.route`.
- Démo : une partie `routes` du niveau de `PhysicsCrates2D` (couches 1 et 2 sans entité) ; les suivis écrits à la main de la démo passent par le composant ; la couche Tiled et Lua par une plateforme de la salle de `LuaPlatformer2D`.

## Pour démarrer
- Lire : `docs/architecture/physique-arcade.md` (corps `KINEMATIC`, ordre du pas, porteurs, `stepsDue`, dessin entre deux pas), `docs/architecture/entites.md` (composants, passe, fabriques et cartes, liens, signaux, états), `docs/architecture/scripts-entites.md` (`self.props`, déclarables, sous-objets, clés gardées, rechargement), `docs/architecture/cartes.md` (objets, propriétés `OBJECT` et `LIST`), `docs/architecture/api-publique.md` (nouveau package), les sections « Physique arcade », « Entités », « Scripts » de `docs/limites.md`, `docs/manuel.md` avant l'étape du manuel.
- Branche de sujet suggérée : `feature/route-follow`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).

## Contexte : ce qui existe
- **Corps cinématique** : `ArcadeBody` rôle `KINEMATIC` (`ArcadeWorld2D.createKinematic`), `moveBy`/`moveTo` pour **le pas suivant**, sans vérification de collision ; le solveur (`ArcadeSolver`) déplace d'abord les solides cinématiques puis les acteurs, et emporte les acteurs portés. `ArcadeBodyComponent` relie un corps à une entité. Tests : `ArcadeKinematicTest`, `ArcadeAttachAndOneWayTest`, `EntityBodyComponentTest`.
- **Défaut précis : aucune accroche par pas.** `ArcadeWorld2D.update()` fait d'un appel tous les pas accordés au tick (`stepsDue()` : 0, 1 ou plusieurs) ; le jeu fait le pas de la physique avant `EntityWorld.update`, qui n'appelle les composants qu'une fois par tick. Un composant qui appelle `moveTo` dans son `update` ne bouge qu'au premier pas d'un tick qui en fait deux, et pas du tout au rythme de l'horloge de la physique (à-coups, passagers décalés). `IArcadeListener` ne porte que des événements (`onHit`, `onLand`…). La démo contourne en appelant ses trajets à la main avant chaque pas (`CratesLevel.tick`, « The time of the paths is the one of the physics »).
- **Objets de carte** : `resources/map/MapObject` : `shape()` (`EMapObjectShape`), `x`/`y`/`width`/`height` (pixels de la carte), `rotation()`, `pointCount()`, `pointX(i)`/`pointY(i)` **relatifs au coin de la boîte** ; `MapObject.builder(id)` pour les tests ; `TileMap.object(id)`. Propriétés `MapProperties` : type `OBJECT` (`getObject(nom, défaut)`), `LIST` (`MapPropertyList.getObject(i, défaut)`).
- **Entités venues d'une carte** : `EntityWorld.spawnMap` ; `EntitySpawnContext` donne la boîte en unités (pixels / PPU de la carte + décalage du groupe) ; `Entity.mapObject()`, `Entity.group()` (`EntityGroup` garde la carte et le décalage). Les liens (`EntityWorld.spawnMap`, « Links among the entities of the group ») : une propriété `OBJECT` ou une liste d'objets seulement (`IsListOfObjects`) devient un lien vers l'**entité** de l'objet ; un objet sans entité (sans fabrique, autre carte, 0) est **laissé de côté**.
- **Lua** : `self.props` (`ScriptComponent.Fill` : `OBJECT` de premier niveau = `LINK`, liste d'objets = `LINKS`, relus par `Entity.link`) ne donne que des entités : un script ne peut atteindre ni sa forme ni un objet point ou polyligne sans entité. Déclarables : `IDeclarationReader.read(entity, DeclaredFields)`, `ScriptDeclarable`, modèles `entities/internal/LightDeclaration`, `CutoutDeclaration`, `OccluderDeclaration` (valeur refusée à la ligne de `components`) ; sous-objets par `ScriptHandles` ; état restauré posé dans `init` (`self.saved`).
- **Suivis écrits à la main dans la démo** : `demo/…/scenes/lighting/MovingPlatform.java` (aller-retour par `moveBy`), `demo/…/scenes/physicscrates/CratesLevel.java` (classe `Mover` : `moveTo` par une phase en cosinus, appelée avant chaque pas). `PhysicsCrates2D` n'a ni carte Tiled, ni `EntityWorld`, ni zones (`DemoZones`) : des corps arcade nus, une caméra qui suit le joueur, un scénario de test d'acceptation rejoué au lancement (`CratesLevel.script()`).
- **À réutiliser** : signaux `EntitySignals` (`onSignal`) pour départ et arrêt ; `EntityStates`/`self.saved` pour la sauvegarde ; `DebugDraw2D` et le dessin de debug des entités (`EntityDebugDrawTest`) ; avertissements de carte par `Logger.Warn` avec l'id de l'objet et la carte, comme `MapLightFactory`.

## Décisions
- **Package `physics/route`** (`EXPERIMENTAL`, `package-info.java`, exporté dans `module-info.java`) : la logique pure, sans dépendance vers `physics/arcade`, `entities`, `resources/map` ni `graphics` (la courbe `SMOOTH` a sa propre découpe : Catmull-Rom centripète, pas réglé par une tolérance en unités ; pas de dépendance vers `graphics/path`). Elle resservira aux corps rigides (`later.md`, « Physique 2D : corps rigides »).
- **Avance par pas** : le suiveur avance d'une distance par appel et reporte le reste sur le segment suivant (aucune dérive aux coins, un `dt` plus long que le trajet entier reste juste) ; son état (segment, sens, distance, pause restante, en marche) est une fonction de `progress`, `direction`, `running`.
- **Accroche par pas du monde arcade** : écouteurs appelés avant chaque pas avec ses secondes, dans l'ordre d'ajout, sans allocation ; le trajet d'un corps vit au temps de la physique (pause de son horloge = arrêt). Modèle durable pour tout mouvement cinématique scripté, pas seulement les routes.
- Une entité sans corps cinématique avance dans son `update(secondes)` (temps du monde d'entités).
- Événements d'arrivée à un point : notés pendant le pas, **livrés dans la passe des entités** (`update` du composant), jamais pendant le pas de la physique (un script peut créer ou retirer des entités dans son rappel).
- Coordonnées en unités du monde. Points du monde d'un objet tourné dans Tiled : rotation appliquée (autour du coin de l'objet, comme Tiled) ; points relatifs en Lua : ceux du fichier, en unités.
- Dans une liste d'objets, un objet point vaut sa position, un objet d'une autre forme le centre de sa boîte.
- Indices des points : à partir de 0 en Java, de 1 en Lua (comme les listes de `self.props`).
- Le composant ne tourne pas l'entité : il donne son sens (`direction`), le script retourne son image.
- `Tweening` non réutilisé : une courbe par durée ne se combine pas avec un arrêt demandé à tout moment ; le trapèze suffit.
- `self.props` ne change pas (liens = entités) ; les objets de la carte passent par `self.object`, `self:objectOf(nom)`, `self:objectsOf(nom)`. `object`, `objectOf`, `objectsOf`, `route` et `onRoutePoint` deviennent des clés gardées (changement cassant accepté : vérifier les scripts de la démo, note pour Historia).
- Trajet lu une fois à l'arrivée de l'entité : une carte rechargée à chaud ne le relit pas (limite notée).

## Étapes
Un commit par étape. Les étapes 1 et 2 peuvent être fusionnées seules ; les suivantes s'appuient sur elles.

1. **`physics/route` : `Route` et `RouteFollower`** (logique pure).
   - `Route` (immuable, `final`) : constructeur par builder (`point(x, y)`, `point(x, y, wait, speed)` avec `NaN` = valeur du suiveur, `closed(boolean)`, `shape(ERouteShape.LINEAR | SMOOTH)`, `tolerance(unités)`), `Route.of(float... xy)` ; lectures : `pointCount()`, `pointX/Y(i)`, `length()`, `isClosed()`. `SMOOTH` : polyligne fine construite une fois, chaque point d'origine gardant son indice (pauses et événements inchangés).
   - `RouteFollower` (`final`) : `setSpeed`/`setDuration` (le dernier appelé gagne), `setWait`, `setAcceleration`, `setMode(ERouteMode)`, `setStartPoint(i)`, `start()`, `stop()`, `isRunning()`, `advance(secondes)`, `x()`/`y()`, `directionX()`/`directionY()` (vecteur unitaire du déplacement, dernier connu à l'arrêt), `direction()` (+1/−1 le long du trajet), `progress()`/`setProgress`, `restore(running, direction, progress)`, `lastPoint()`, points atteints pendant l'avance lus par une petite file sans allocation (`reachedCount()`, `reached(i)`, vidée à chaque `advance`).
   - Tests `RouteTest`, `RouteFollowerTest` : report du reste aux coins, les trois modes, `ONCE` repart en sens inverse, pauses et valeurs par point, trapèze (départ, arrêt au bout, arrêt demandé en route, segment plus court que la distance de freinage), durée → vitesse, `SMOOTH` passe par chaque point et garde une vitesse constante, trajet d'un seul point ou de longueur nulle, `dt` plus long que le trajet, `restore` partiel, événements dans l'ordre, aucune allocation une fois lancé. `ApiStatusTest`/`PublicJavadocTest` verts. Ligne dans `docs/tests.md`, plancher de couverture relevé.
2. **Accroche par pas et corps sur un trajet** (`physics/arcade`).
   - `IArcadeStepListener.beforeStep(ArcadeWorld2D world, float secondes)` ; `ArcadeWorld2D.addStepListener`/`removeStepListener` (appel avant chaque pas dans `step`, ajout ou retrait pendant l'appel pris au pas suivant).
   - `ArcadeRouteMover` (`final`) : un corps `KINEMATIC`, un `RouteFollower`, une ancre (fraction de la boîte du corps) ; `attach(world)` pose le corps sur le point de départ (`setPosition`) et s'inscrit ; `detach()` ; à chaque pas : `advance` puis `moveTo`. Corps d'un autre rôle refusé (`Logger.Error`).
   - Tests `ArcadeRouteMoverTest` : deux pas dans un tick = deux déplacements, passager emporté sur tout le trajet et dans un coin, horloge du monde en pause = arrêt, corps retiré du monde, pose sur le point de départ, ancre.
3. **Démo `PhysicsCrates2D`** : `CratesLevel.Mover` remplacé par `ArcadeRouteMover` (aller-retour, `setDuration(période / 2)`, accélération choisie pour rester proche du cosinus) ; le scénario d'acceptation doit rester vert : le recaler si les temps changent (ses tests : `grep -n -i crates docs/tests.md`). Partie `routes` du niveau, hors du parcours du scénario : `LINEAR` et `SMOOTH` côte à côte sur les mêmes points, une boucle, un trajet avec une pause à un point, un `ONCE` relancé par une touche ; tracés dessinés (`DebugDraw2D` ou formes de la scène). Aide de la scène (`DemoHelp`) et description de `DemoScenes` (250 caractères au plus) mises à jour. Vérifier : `python tools/scenario.py "scene PhysicsCrates2D" wait-loaded …` avec une commande qui rend la position des plateformes en texte.
4. **`entities/RouteComponent`** (`final`) : prend une `Route` ; à l'éveil, s'il y a un `ArcadeBodyComponent` dont le corps est `KINEMATIC`, passe par un `ArcadeRouteMover` sur le monde de physique de l'`EntityWorld` ; sinon avance dans `update(secondes)` et place l'entité. Ancre (`setAnchor(fx, fy)`, défaut `0.5, 0.5`), pose sur le point de départ à l'entrée dans le monde, `start`/`stop`, réglages du suiveur, `running()`/`direction()`/`progress()`/`restore(…)`, `setListener(IRouteListener)` (`onRoutePoint(Entity, int)`), livré dans la passe. Retrait de l'entité ou du composant : écouteur du pas retiré. État de la route dans la commande d'inspection des entités s'il en existe une (`docs/debug-tools.md`), tracé dans le dessin de debug des entités.
   - Tests `RouteComponentTest` : avec et sans corps, événements livrés dans la passe, retrait, `restore` partiel, entité portée (`attachTo`) non déplacée deux fois.
   - Démo : `scenes/lighting/MovingPlatform` passe par le composant (même trajet).
5. **Lecture de Tiled : `entities/MapRoutes`** (`final`, statique).
   - `MapRoutes.read(Entity, propriété)` et `read(EntitySpawnContext, propriété)` → `Route` ou `null` : propriété `LIST` d'objets (dans l'ordre ; `Wait`/`Speed` de chaque objet) ou `OBJECT` vers une polyligne (ouverte) ou un polygone (fermée), points en unités du monde (PPU de la carte, décalage du groupe, rotation). `MapRoutes.configure(RouteComponent, MapProperties, préfixe)` applique `<préfixe>Speed`, `Duration`, `Wait`, `Mode`, `Shape`, `Acceleration`, `Start`, `AutoStart`.
   - Objet absent, d'une autre carte, liste de moins de deux points, valeur invalide : `Logger.Warn` (id de l'objet, carte), route `null` ou valeur gardée.
   - Tests `MapRoutesTest` (cartes faites par les builders, sans fichier).
6. **Géométrie des objets en Lua** (`EntityScripts`, `ScriptComponent`, colle `entity.lua`) : `self.object` (table en lecture seule faite au premier accès : `id`, `name`, `class`, `shape` (`"rectangle"`, `"ellipse"`, `"point"`, `"polygon"`, `"polyline"`, `"tile"`), `x`, `y`, `width`, `height` en unités du monde, `rotation`, `points` (monde) et `localPoints` (relatifs au coin), listes de `{x, y}` depuis 1 ; `nil` pour une entité sans objet de carte) ; `self:objectOf(propriété)` et `self:objectsOf(propriété)` : la même table, avec `props` en lecture seule, pour un objet désigné, entité ou non (`nil` ou liste vide si absent).
   - Tests : `EntityScriptsTest` ou `ScriptObjectTest` (chaque forme, rotation, objet sans entité, entité créée par script, clés gardées, rechargement à chaud).
7. **Déclarable Lua `route`** (`entities/internal/RouteDeclaration`, inscrit comme `light`/`cutout`) : `components = { route = { from = "Route", speed, duration, wait, mode = "pingpong"|"loop"|"once", shape = "linear"|"smooth", acceleration, anchor = {fx, fy}, start, autoStart = true, points = {{x, y}, …}, prefix = "Route" } }` (`points` = trajet donné par le script, relatif à la position de création ; `from` et `points` ensemble refusés ; champ inconnu ou valeur invalide refusés à la ligne de `components`) ; propriétés Tiled de l'objet par-dessus. Sous-objet `self.route` : `start()`, `stop()`, `isRunning()`, `setSpeed`/`speed`, `setDuration`, `setWait`, `setMode`, `direction()`, `progress()`, `point()`, `state()` → `{ running, direction, progress }`, `restore(table)` (champs présents seulement). Rappel `onRoutePoint(i)`.
   - Tests `RouteDeclarationTest` : déclaration, propriétés par-dessus, refus à la ligne, `state`/`restore` par `self.saved`, rappel, rechargement du script.
8. **Démo Tiled et Lua** : une plateforme de la salle `luaPlatformerRoom` (script `scripts/demo/platformer/`, classe `Lua*` du projet Tiled de la démo) posée par une liste d'objets point dont un avec `Wait`, arrêtée et relancée par le levier de la salle, état gardé par `self.saved` ; aide et description de la scène ; `SmokeCases` si besoin ; `leakcheck LuaPlatformer2D`.
9. **Manuel et documents** : pages anglaises puis françaises (`docs/manuel.md`) : `guides/arcade-physics.md` (plateformes sur un trajet), `guides/entities.md` (`RouteComponent`, Tiled), `guides/entity-scripts.md` (`self.object`, `route`) ; un exemple testé dans `manual/examples`. Documents de la liste ci-dessous. Suite complète, `scenario.py`, `manual.py build`, `python tools/install.py`.

## Démo
- `PhysicsCrates2D` (groupe jeux, banc de la physique arcade) : partie `routes` du niveau et ses plateformes existantes par `ArcadeRouteMover` (étape 3).
- Scène d'éclairage : `MovingPlatform` par `RouteComponent` (étape 4).
- `LuaPlatformer2D` : plateforme Lua posée dans Tiled (étape 8).
- Aucune nouvelle scène. Exemple du manuel : étape 9.

## Documents à mettre à jour à la fin
- `docs/architecture/trajets.md` (nouveau : `physics/route`, `ArcadeRouteMover`, `RouteComponent`, `MapRoutes`, Lua) et sa ligne dans `architecture/index.md` ; `physique-arcade.md` (écouteurs du pas), `entites.md` (composant fourni), `scripts-entites.md` (`self.object`, `objectOf`, déclarable `route`), `cartes.md` (objets désignés sans entité), `demo.md`, `api-publique.md` si la liste des packages y figure.
- `docs/decisions.md` : nom « route », trois couches, accroche par pas, sauvegarde au choix du jeu.
- `docs/limites.md` : lignes de « Hors périmètre ».
- `docs/later.md` : retirer les deux puces de « Petites demandes d'Historia ».
- `docs/tests.md` (nouveaux tests), `tools/coverage_floor.json`, `docs/debug-tools.md` (état des routes dans l'inspection, si ajouté).
- Dépôt d'Historia, `docs/notes-moteur.md`, section du sujet, « (moteur, branche `feature/route-follow`) » : remplacer le suivi local par `route`, propriétés Tiled `Route*`, `Wait`/`Speed` des points, `self.object`, clés gardées nouvelles, `python tools/install.py` après la fusion. `docs/manques-moteur.md` du jeu : vide au 2026-12-21, rien à retirer.
- Supprimer ce plan (discussion B).

## Hors périmètre
Noté dans `docs/limites.md` (sections « Physique arcade », « Entités », « Scripts ») :
- patrouille d'un `ACTOR` au sol (IA : aller vers un point, demi-tour au mur) ;
- retour au départ par téléportation ; courbes autres que `SMOOTH` (Bézier d'un éditeur) ; rampes autres que le trapèze ;
- pause en cours non sauvegardée ; trajet relu au rechargement à chaud d'une carte ;
- trajet relatif à un porteur qui bouge (route attachée à une autre entité) ;
- `Wait`/`Speed` par point d'une polyligne ;
- suiveur pour les corps rigides : avec « Physique 2D : corps rigides » (`later.md`) ;
- événements de route sur le bus de signaux (`publish`) si un jeu le demande.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 7 : Opus 5.5 (`claude-opus-5-5`), effort `high` (API publique nouvelle, logique délicate du suiveur, accroche dans le solveur, colle Lua).
- Discussion A, étapes 8 et 9 : Sonnet 5.5 (`claude-sonnet-5-5`), effort `medium` (démo, manuel, documents).
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/suivi-de-trajet.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/route-follow`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`PhysicsCrates2D` : partie `routes`, `LINEAR` contre `SMOOTH` à valider, passager emporté dans les coins, pause, boucle, relance du `ONCE` ; scène d'éclairage : plateforme inchangée ; `LuaPlatformer2D` : plateforme arrêtée par le levier, état gardé en revenant dans la salle). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/route-follow`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan

### Fait
Un commit par étape, dans l'ordre : `physics/route` (`Route`, `RouteFollower`, `ERouteShape`, `ERouteMode`) ; écouteurs de pas (`IArcadeStepListener`, `ArcadeWorld2D.addStepListener`) et `ArcadeRouteMover` ; démo `PhysicsCrates2D` (plateformes, presse et grillage par `ArcadeRouteMover`, salle des routes) ; `RouteComponent` (et `IRouteListener`, tracé dans le dessin de debug, état dans `entities info`), `MovingPlatform` de `Lighting2D` par le composant ; `MapRoutes` ; `self.object`, `self:objectOf`, `self:objectsOf` ; déclarable `route`, `self.route`, `onRoutePoint` ; plateforme de `LuaPlatformer2D` ; manuel anglais (trois guides, exemples `Platformer`, `LeverRoom`, `saw.lua` testés) et documents (`architecture/trajets.md` et les fichiers listés, `decisions.md`, `limites.md`, `later.md`, `tests.md`, `debug-tools.md`, note d'Historia).

### Écarts au plan et raison
- `ArcadeRouteMover.attach()` sans argument : le corps connaît déjà son monde (`attach(world)` aurait été redondant).
- La forme (`RouteShape`) est lue par `MapRoutes.read`, pas par `configure` : une `Route` est immuable, sa forme se donne à sa construction.
- `RouteStart` (Tiled) et `start` (Lua) comptent depuis 1, comme les points en Lua ; Java depuis 0.
- Déclarable : `points = {x0, y0, x1, y1, …}` en liste plate (les champs déclarés n'acceptent pas de liste de tables), relatifs à l'ancre de l'entité à sa création ; champs en plus `shape` et `closed` pour ces points. `prefix` vaut par défaut la valeur de `from`.
- `self.route:state()` rend trois valeurs et `restore(running?, direction?, progress?)` les reprend (`nil` = gardé), au lieu d'une table : `self.saved` ne garde que des valeurs simples, et un résultat de fonction de Java ne peut pas être une table.
- `self.object` et les tables de `objectOf` : les points d'une boîte (rectangle, ellipse, tuile) sont ses quatre coins tournés, celui d'un point sa position ; `props` (objet = son id) seulement pour un objet désigné. Une table nue d'entité sans script n'a pas `object`.
- Ancre du composant : relative au corps quand l'entité est déplacée par un corps décalé (`ArcadeBodyComponent.setOffset`), noté dans `limites.md`.
- Un point traversé change la vitesse d'un coup (vitesse par point), sauf pendant une rampe ou un freinage.
- Plateforme de `LuaPlatformer2D` : un levier de plus (`routeLever`) plutôt que le levier de la porte, pour ne pas lier la plateforme à une porte ; elle est dessinée par la tuile `Platform` (objet tuile 16 × 16, corps de 1 × 0,25 unité). Son état est gardé à chaque point et à chaque signal (pas à chaque tick).
- Manuel : la page française `guides/entity-scripts.md` était déjà en retard sur l'anglais ; elle suit la traduction en lot avant une version (`docs/manuel.md`). Les guides de la physique et des entités n'ont pas de page française.
- Les exemples du manuel modifiés (`Platformer`, `LeverRoom`, `saw.lua`) sont dans le commit des documents de l'étape 9.

### Vérifié et comment
- Suite complète `mvn -o -q test` verte ; nouveaux tests `RouteTest`, `RouteFollowerTest`, `ArcadeRouteMoverTest`, `RouteComponentTest`, `MapRoutesTest`, `ScriptObjectTest`, `RouteDeclarationTest`, cas ajoutés à `EntityDebugDrawTest`, `CratesLevelTest`, `LuaPlatformerTest`, `LeverRoomTest`, `LuaLeversTest` ; attentes mises à jour pour le nouveau rappel et le nouveau déclarable (`EntityMethodsTest`, `ScriptComponentTest`, `ScriptDeclarationsTest`) et le troisième levier de la salle Lua.
- `python tools/analyse.py` : plus rien sur les fichiers de la branche (restent des relevés antérieurs). `python tools/coverage.py` : 90,9 % des lignes (plancher 90 gardé), `physics/route` 96 %.
- `python tools/manual.py build` et `python -m unittest discover -s tools/tests` verts.
- En jeu (`scenario.py`) : `PhysicsCrates2D` (`physics bodies` à deux instants : toutes les plateformes bougent, `LINEAR` et `SMOOTH` diffèrent), `Lighting2D` chargée, `LuaPlatformer2D` (`entities info platform` : route en marche « by its body », progression qui avance), `leakcheck LuaPlatformer2D` sans fuite, 0 erreur, 0 avertissement. `python tools/install.py` fait.

### À vérifier à la main
- `PhysicsCrates2D` : Tab jusqu'à « room of routes » ; comparer `LINEAR` (gauche) et `SMOOTH` (droite) sur les mêmes points (tracés en pointillés) : à valider ; les caisses restent sur leur plateforme, sans écart, dans les coins (haut et bas du zigzag, coins de la boucle) ; la plateforme du milieu s'arrête 1,5 s au point du milieu ; la boucle tourne sans freiner ; l'aller simple s'arrête au bout, L le relance en sens inverse. Plateformes du scénario : le rejeu reste juste (aller-retour en trapèze au lieu du cosinus).
- `Lighting2D` : les plateformes des zones `maplights`, `shadows` et `scale` vont et viennent comme avant.
- `LuaPlatformer2D` : la plateforme à droite (après le volet) emporte le joueur, marque une pause au point du milieu ; le levier à côté (`routeLever`) l'arrête (après un court freinage) et la relance ; sortir par la porte de sortie et revenir : arrêtée, elle est retrouvée arrêtée près de là où elle était ; en marche, elle repart du dernier point atteint.
