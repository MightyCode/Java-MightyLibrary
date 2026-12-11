# Cœur des entités

**Statut : validé.**

Décisions prises :
- Périmètre : le cœur des entités seulement (modèle, objets Tiled → entités, signaux, état persistant, zone active, debug, démo, manuel). Lua, animations, combat et temps sont d'autres objectifs de `current.md`, chacun avec son plan.
- Pas d'ECS (décidé par Historia) : **liste plate d'entités + attache** (une entité en porte une autre), comme Monocle (TowerFall, Celeste).
- `Entity` extensible + **composants légers** ; un script Lua sera plus tard un composant.
- Objets Tiled → entités par **fabriques enregistrées par nom de classe** (section `entities()` du registre) ; un objet sans fabrique reste une donnée de carte.
- **Signaux** : liens Tiled (propriétés de type objet) + bus par nom de sujet.
- **État persistant** : magasin clé → valeur par identifiant stable (carte + id Tiled), drapeau « retirée pour de bon », JSON dans `PlayerData` à la demande du jeu, remise à zéro par carte ; tout le reste de l'entité est passager.
- **Ordre** : mise à jour dans l'ordre d'ajout ; dessin trié par (couche, profondeur), la couche étant le calque d'objets Tiled.
- **Index spatial + zone active** (vue de la caméra + marge ; `alwaysActive` pour les exceptions).
- **Groupe par carte** : faire naître les entités d'une carte à un décalage, retirer le groupe (état persistant gardé).
- Démo : **salle Tiled complète** `EntitiesScene2D` + test d'acceptation sans GL + page du manuel.
- Debug : **commande `entities` + dessins de debug**.

## Pour démarrer
- Lire : `CLAUDE.md` ; `docs/architecture.md`, sections « Cycle de vie d'une scène », « Plugins et registre », « Données du joueur », « Cartes », « Physique arcade » (modèle à suivre : Java pur, sans GL, déterministe, aucune allocation par pas, mondes inscrits par moteur pour la commande), « Valeurs réglables », « API publique » ; `docs/debug-tools.md`, « Commandes » ; `docs/manuel.md`.
- Branche de sujet depuis `dev` : `feature/coeur-des-entites`.
- Compiler et tester avec les commandes de `CLAUDE.md` à chaque étape ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).
- Historia : `C:\Autres\Projet\historia-vision-stone` (`documents/06-besoins-moteur.md`, « 2. Entités » et « Points d'attention » ; `Room.java` lit aujourd'hui `PlayerSpawner`, `ChangeLevel`, `Light` à la main).

## Contexte : ce qui existe
- **Scène** (`scenes/Scene`) : deux listes `addUpdatable`/`addDisplayable` (`IUpdatable` : `update()`, `postUpdate()`, `unload()`), parcourues dans l'ordre d'ajout. Aucun modèle d'entité.
- **Cartes** (`resources/map`) : `TileMap.layers()` dans l'ordre du dessin, `ObjectLayer` → `MapObject` (id, nom, `className()`, forme, position en pixels coin haut gauche, propriétés `MapProperties`, `boxInUnits`), `EPropertyType.OBJECT` (référence à un autre objet par id), classes du projet Tiled appliquées (défauts < template < objet). `TileMap.slices()` + `SlicedTileMapRenderer` : le jeu dessine ses objets entre les tranches.
- **Lot 2D** (`graphics/renderer/_2D/batch/DrawBatch2D`) : dessins avec couche et profondeur, tri par clé (`IDrawSortKey`).
- **Physique** (`physics/arcade`) : `ArcadeWorld2D`, `ArcadeBody` (`userData`, `attachTo`), `ArcadeSpatialHash` (interne au package, cases de 64 px, aucune allocation) : modèle pour l'index des entités ; `ArcadeWorlds` (mondes inscrits par moteur, références faibles, noms `world#2`) : modèle pour les mondes d'entités vus par la commande.
- **Registre** (`registry/`) : sections `resources()`, `commands()`, `inputs()`, `scenes()`, `services()`, `shaders()`, `lifecycle()` ; collisions = erreur, `replace` explicite, gel après le setup.
- **Données du joueur** (`main/PlayerData`) : écritures atomiques asynchrones, lectures synchrones, bac à sable.
- **Debug** : `graphics/debug/DebugDraw2D`, commandes déclarées par syntaxe (`utils/enginecommand`).
- **Historia** : `Room.java` (objets lus par classe, « Temporary until the engine entities »), `RoomScene.java` (un joueur Java, dessiné entre les tranches au calque d'objets).
- Tests à imiter : `ArcadeWorld2DTest`, `ArcadeScaleTest` (allocations, recherche contre exhaustive), `ArcadeWorldsTest`, `TileMapModelTest` (cartes construites en Java), `PhysicsGenComTest`, `CratesLevelTest` (acceptation sans GL de la démo).

## Décisions
- Package `io.github.mightycode.mightylib.entities`, `EXPERIMENTAL` (Javadoc, `exports`, ligne de la liste des packages expérimentaux de `module-info.java`) ; interne : `entities.internal` (`INTERNAL`).
- **`Entity`** (extensible, dans `ExtensibleClasses`, aucun champ `protected`) : identifiant `EntityId` (`null` pour une entité créée par le code), nom (peut être vide), position et boîte en unités du monde (coin haut gauche, comme `MapObject.boxInUnits` et la physique), couche, profondeur, `alwaysActive`, composants, attache. Accroches documentées : `onAdded(EntityWorld)`, `onAwake()` (toutes les entités du même ajout créées, liens résolus), `update(float secondes)`, `draw(…)`, `onSignal(String nom, Object valeur, Entity émetteur)`, `onRemoved()`.
- **`EntityComponent`** (extensible) : `onAdded(Entity)`, `update(float)`, `draw(…)`, `onRemoved()` ; ordre = ordre d'ajout dans l'entité. Composants fournis : corps arcade (crée et retire son `ArcadeBody`, recopie la position du corps dans l'entité après le pas), sprite et animation (renderers 2D existants, `Animator`). Rien de plus : le reste (combat, Lua) a ses objectifs.
- **`EntityWorld`** (`final`, Java pur, sans GL ni moteur pour la logique, un thread) : `add`/`remove` **différés** à la fin de la mise à jour (jamais de modification pendant un parcours ; un ajout pendant `update` est mis à jour au tick suivant) ; `update(float)` dans l'ordre d'ajout, entités actives seulement ; `draw` trié par (couche, profondeur, ordre d'ajout) ; recherches : par nom, par `EntityId`, par type (`Class`, sous-classes comprises, index tenu à jour à l'ajout et au retrait, à la Monocle *Tracker*), par zone (index spatial, résultats dans l'ordre d'ajout, dans une liste donnée par l'appelant : aucune allocation).
- **Attache** : `attachTo(porteur, décalage)`/`detach()` ; la position de l'entité portée suit celle du porteur à la fin de la mise à jour du porteur ; retirer le porteur détache ses entités portées (pas de retrait en cascade implicite) ; pas d'arbre, pas de transformation composée (rotation, échelle).
- **Index spatial** : `entities.internal`, sur le modèle d'`ArcadeSpatialHash` (pas d'extraction commune : celui de la physique reste réglé pour elle) ; une entité est réindexée quand sa plage de cases change.
- **Zone active** : `setActiveArea(x, y, largeur, hauteur)` ou suivi d'une `Camera2D` avec une marge en unités ; une entité hors de la zone n'est pas mise à jour (`alwaysActive` l'y oblige) ; sans zone, tout est actif. Le dessin reste borné par le culling 2D existant.
- **Fabriques** : section `entities()` du registre, `register(nomDeClasse, IEntityFactory)` ; clé = nom de classe Tiled tel quel (chaîne, comme dans le projet Tiled) ; deux fabriques pour un nom = erreur, `replace` pour un mod ; `IEntityFactory.create(MapObject, EntitySpawnContext)` → `Entity` ou `null` (l'objet reste une donnée).
- **Groupe par carte** : `EntityWorld.spawnMap(nomDeCarte, TileMap, décalageX, décalageY)` → `EntityGroup` (entités créées pour chaque objet dont la classe a une fabrique, couche = index du calque d'objets, `onAwake` après la création de tout le groupe) ; `removeGroup(groupe)` retire ses entités, l'état persistant reste. Les entités « retirées pour de bon » ne sont pas créées.
- **`EntityId`** : nom de carte + id de l'objet Tiled ; égalité par valeur, texte `carte#id` (commande, JSON).
- **Signaux** : liens = propriétés de type objet de l'objet Tiled, résolus avant `onAwake` (`entity.link("target")` → `Entity` ou `null` : la cible peut être absente, retirée pour de bon ou dans une carte non chargée). `emit(nom, valeur)` envoie à toutes les cibles liées, `send(propriété, nom, valeur)` à une seule ; bus : `world.signals().publish(sujet, valeur)`, abonnement d'une entité ou d'un écouteur, retiré avec l'entité. **Livraison en file**, après la mise à jour des entités du tick, dans l'ordre d'émission ; un signal émis pendant la livraison part dans le même tick, borné à un nombre de tours (au-delà : WARNING qui nomme la boucle, reste au tick suivant). Pas de réentrance, ordre déterministe.
- **État persistant** : `EntityStates` (`final`) : `EntityId` → valeurs typées (booléen, entier, flottant, chaîne ; pas d'objet : ce qui se sauve se décrit simplement, et Lua s'y accordera), drapeau `removedForGood` ; valeurs par carte (`states.map(nom)` : salle complétée) et globales. `entity.state()` pour une entité de carte, `IllegalStateException` pour une entité sans `EntityId`. `toJson`/`fromJson` ; `save(PlayerData, chemin)` et `load` (le jeu choisit le chemin et le moment, ex. son emplacement de sauvegarde) ; `resetMap(nom)`. Le magasin est donné au monde (`EntityWorld.setStates`), un magasin par partie.
- **Debug** : un monde créé sur le thread principal d'un moteur s'inscrit dans les mondes d'entités du moteur (références faibles, `entities`, `entities#2`, `unregister()` dans l'`unload` de la scène), comme `ArcadeWorlds`. Commande `entities` (`DEV`) : `list [--type] [--name] [--map] [--area x y l h]`, `info <id|nom>` (composants, couche, profondeur, porteur, liens, état persistant), `signal <id|nom> <signal> [valeur]`, `state [carte]`, `state reset <carte>`, `draw on|off` ; `EntityWorld.debugDraw(DebugDraw2D)` : boîtes (actives / inactives), liens, attaches, zone active. Refusée en release comme les autres commandes `DEV`.
- Aucune allocation par tick une fois les tableaux grandis (mise à jour, recherche, livraison des signaux sans création de signal), mesurée par `Allocations`.

## Étapes
Une étape = un commit, dans l'ordre. Chaque étape compile, passe `mvn -o -q test` et peut être relue seule ; les étapes 2 à 8 sont utilisables sans la démo, mais seule la branche entière est fusionnée.

1. **Plan et docs de départ** : ce plan tel quel ; `docs/current.md` écrit au format de `later.md` (« Écrire `current.md` ») pour le point « Entités et scripts Lua » : objectifs dans l'ordre (arguments de la commande `scene`, ligne de `manques-moteur.md` d'Historia, s'il n'est pas déjà fait ; cœur des entités ; Lua (bibliothèque, API explicite, entité = objet Lua, mémoire en table, `save`, rechargement à chaud, commandes `lua`, commandes écrites en Lua, erreurs, doc générée, valeurs réglables des scripts) ; suites des animations (retournement, événements de frame, points d'attache, boîtes par frame, machine à états) ; combat générique ; temps (pause du jeu sans les menus, échelle du temps) ; test d'acceptation `LuaPlatformer2D`) avec les constats et « à décider » repris de `later.md` ; section « Entités et scripts Lua » retirée de `later.md` et renvois mis à jour (`CLAUDE.md` « Documentation », « Feuille de route »).
2. **Monde et entités** : package `entities` (+ `internal`, `package-info`, `module-info`, `ExtensibleClasses`) ; `Entity`, `EntityComponent`, `EntityWorld` (ajouts et retraits différés, accroches dans l'ordre, mise à jour dans l'ordre d'ajout, recherches par nom et par type). Tests `EntityWorldTest` (ordre des accroches, ajout et retrait pendant `update`, retrait d'une entité deux fois, composants dans l'ordre, exception d'une accroche = ERROR qui nomme l'entité et la retire (le jeu continue), aucune allocation par tick avec N entités), `EntityQueriesTest` (nom, type et sous-types, index après retrait).
3. **Attache, index spatial, zone active** : `attachTo`/`detach`, index par cases, recherche par zone, zone active fixe ou suivant une `Camera2D` (marge), `alwaysActive`. Tests `EntityAttachTest` (suit le porteur dans le même tick, porteur retiré), `EntityAreaTest` (recherche = recherche exhaustive sur des scènes aléatoires, réindexation au déplacement, aucune allocation), `EntityActiveAreaTest` (hors zone non mise à jour, `alwaysActive`, caméra de `TestCameras`).
4. **Dessin et composants fournis** : tri (couche, profondeur, ordre d'ajout) dans le lot 2D ; aide de dessin entre les tranches d'une carte (`SlicedTileMapRenderer` : couche d'une entité = index de son calque d'objets) ; composants corps arcade, sprite et animation. Tests `EntityBodyComponentTest` (sans GL : position recopiée après le pas, corps retiré avec l'entité) ; test GL du kit `EntityDrawGLTest` (ordre par couche et profondeur, entité dessinée entre deux tranches = même image qu'un dessin à la main, dans chaque mode du lot).
5. **Fabriques et cartes** : section `entities()` du registre (`register`, `replace`, collisions, gel) ; `EntityId`, `EntitySpawnContext`, `spawnMap`/`EntityGroup`/`removeGroup` (décalage, couche, `onAwake` après le groupe, objets sans fabrique laissés). Tests `EntitiesSectionTest` (collisions, `replace`, ordre des plugins), `MapEntitiesTest` (carte construite en Java : création, décalage, couches, liens résolus avant `onAwake`, groupe retiré, deux groupes de la même carte à deux décalages).
6. **Signaux** : liens (`link`, `emit`, `send`), bus (`publish`, abonnements), file livrée après la mise à jour, tours bornés. Tests `EntitySignalsTest` (levier → porte, cible absente, ordre d'émission, signal émis pendant la livraison livré dans le tick, boucle bornée = WARNING, abonnement retiré avec l'entité, aucune allocation par signal livré).
7. **État persistant** : `EntityStates`, `entity.state()`, valeurs par carte et globales, `removedForGood` (entité non recréée par `spawnMap`), JSON, `save`/`load` par `PlayerData`, `resetMap`. Tests `EntityStatesTest` (types, aller-retour JSON, valeur absente = défaut, JSON invalide = WARNING et magasin vide, reset d'une carte seule, entité sans id refusée, carte quittée puis revisitée : levier gardé, ennemi recréé) ; `PlayerData` du kit (dossier temporaire).
8. **Debug** : mondes d'entités par moteur (`entities.internal`), commande `entities`, `debugDraw`. Tests `EntityWorldsTest` (noms, oubli, `unregister`), `EntitiesGenComTest` (chaque sous-commande, complétion, refus en release), `EntityDebugDrawTest`.
9. **Démo** : `EntitiesScene2D` (480 × 270, `INTEGER`, PPU 16, caméra qui suit : exception de `DemoCamera.free`, comme `PhysicsCratesScene`) dans `DemoScenes` ; deux salles Tiled dans `resources/tiled` (classes ajoutées à `demo.tiled-project`) reliées par une sortie ; joueur Java (entité + corps), levier → porte, plaque de pression (bus), caisse ramassée et portée au-dessus de la tête (attache), ennemi simple recréé à chaque entrée, état sauvé dans le dossier du joueur, touche de remise à zéro de la salle ; logique sans GL dans `mightylibdemo/scenes/entities` (comme `physicscrates`). Test d'acceptation `EntitiesLevelTest` (script de commandes rejoué : levier ouvre la porte, sortie, retour : porte ouverte, ennemi revenu, reset : porte fermée ; état relu après un nouveau monde ; aucune allocation par tick) ; test de fumée de la démo (automatique). Vérification en jeu : `python tools/scenario.py "scene EntitiesScene2D" wait-loaded "?entities list" "?entities info <levier>" "entities signal <levier> toggle" "?entities state"`.
10. **Manuel** : guide anglais `manual/en/guides/entities.md` (et sa version française selon `docs/manuel.md`) : entité et composants, monde, fabriques depuis Tiled, signaux, état persistant, zone active, commande ; exemples dans `manual/examples` avec leurs tests (un levier et une porte d'une carte construite en Java, sans fenêtre) ; liens `[[api:…]]`. `python tools/manual.py build` et `python -m unittest discover -s tools/tests`.
11. **Documents de fin** (voir plus bas) + `todo-jeu.md` d'Historia + suppression de la ligne de `manques-moteur.md` si l'objectif « arguments de `scene` » est fait sur cette branche (sinon elle part avec lui). Ne pas supprimer ce plan.

## Démo
`EntitiesScene2D` (étape 9), nouvelle scène inscrite dans `DemoScenes` avec sa description ; aucune scène existante modifiée.

## Documents à mettre à jour à la fin
- `architecture.md` : nouvelle section « Entités (`entities`, `EXPERIMENTAL`) » au présent (monde, ordre, attache, index et zone active, fabriques et groupes, signaux, état persistant, debug, tests) ; renvoi depuis « Cycle de vie d'une scène » et « Cartes ».
- `debug-tools.md` : commande `entities`, dessins de debug.
- `decisions.md` : pas d'ECS, liste plate + attache + composants, signaux en file, état persistant typé par identifiant (et pourquoi).
- `later.md` / `current.md` : ligne « Cœur des entités » supprimée de `current.md` ; ce qui reste (chargement des cartes voisines à l'avance, zones de caméra et `.world` → « Import Tiled : suites » ; valeurs réglables par entité → objectif Lua).
- `futur-discussion.md` : rien de prévu, sauf question ouverte en cours de route.
- `CLAUDE.md` : tests couverts (liste de la section « Tests automatisés ») ; documentation si besoin.
- `licence.md` : rien (aucune dépendance).
- Historia : `documents/todo-jeu.md` (remplacer la lecture de `Room.java` par des fabriques `PlayerSpawner`/`ChangeLevel`/`Light` ou garder des données ; leviers, portes et Pierre en entités ; sauvegarde de `EntityStates` dans son emplacement ; commande `entities`).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Lua et tout ce qui le touche (scripts comme composants, `save.get/set`, valeurs réglables des scripts) : objectif Lua de `current.md`.
- Animations (retournement, événements, points d'attache, boîtes par frame, machine à états), combat, pause et échelle du temps : objectifs de `current.md`.
- Chargement des cartes voisines à l'avance, fichier `.world`, transitions et zones de caméra : `later.md`, « Import Tiled : suites ».
- Arbre de transformations (rotation, échelle composées), entités 3D : non prévu (`later.md` si un jeu le demande).
- Valeurs réglables par entité (groupe `Tweaks` par entité) : objectif Lua (même modèle pour Java et Lua).

## Questions restantes
- Aucune à ce jour.

## Modèles recommandés
- Discussion A, étapes 1 à 8 (API et modèle durables, signaux, persistance, index sans allocation) : **Opus 5.5, effort `high`** (`xhigh` pour les étapes 2, 5 et 6 si la conception hésite).
- Étapes 9 et 10 (démo, cartes Tiled, manuel) : **Sonnet 5.5, effort `medium`**.
- Étape 11 (docs) : **Sonnet 5.5, effort `medium`**.
- Discussion B (`/pr-ml`) : **Opus 5.5, effort `high`** (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/coeur-des-entites.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/coeur-des-entites`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `EntitiesScene2D` : levier → porte, plaque, caisse portée au-dessus de la tête, sortie et retour (porte gardée, ennemi recréé), touche de remise à zéro, `entities draw on`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/coeur-des-entites`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan » (scène `EntitiesScene2D`).

## Bilan
Fait : les onze étapes du plan, un commit chacune sur `feature/coeur-des-entites` (monde et index, attache, zone active, dessin par couche et entre les tranches, fabriques et `spawnMap`, signaux, état persistant, mondes listés, commande `entities` et dessins de debug, scène `EntitiesScene2D` et ses deux salles Tiled, guide du manuel, documents de fin).

Écarts et précisions (aucun ne change le périmètre) :
- La fabrique place elle-même l'entité (`EntitySpawnContext.place`) ; le monde fixe l'identifiant, la couche et le groupe.
- Dans une passe, les composants sont mis à jour et dessinés avant les hooks de l'entité ; `onAdded` des composants avant celui de l'entité, `onRemoved` de l'entité avant ceux des composants. `EntityComponent` est une classe abstraite.
- La zone active est testée en O(N) à chaque passe, hors de l'index spatial (l'index sert les requêtes).
- Les signaux sont livrés aussi aux entités inactives ; `Entity.link` rend `null` quand la cible n'est plus dans le monde.
- L'option `--world` de la commande `entities` est déclarée une fois par branche de syntaxe (la syntaxe refuse un nom d'option répété dans une branche).
- Démo : le niveau construit ses fabriques lui-même (`setFactories`, elles ont besoin du niveau) ; le plugin et `registry.entities()` sont montrés par l'exemple du manuel (`LeverRoom`). La démo a son tileset `entitiesTiles` (copie de `tiledDemo` à 16 pixels par unité) : `tiledDemo` reste à 1 pixel par unité pour `TiledMapScene2D`. Les entités n'ont pas d'image : des boîtes de couleur (`EntityKind`).
- Un ennemi qui touche le joueur le renvoie au départ de la salle (le combat est un autre objectif de `current.md`).
- Manuel : la page est en anglais seulement (le français se traduit en lot avant une version). Un `{@link #load}` cassé de la Javadoc d'`EntityStates` (trouvé par la construction du manuel) est corrigé.
- `tools/coverage_floor.json` n'est pas relevé (la couverture n'a pas été relancée).

Vérifié : `mvn -o -q test` complet vert à chaque étape (dont `EntityDrawGLTest`, le test de fumée des scènes de la démo avec `EntitiesScene2D`, `EntitiesLevelTest`, `LeverRoomTest`) ; `python tools/manual.py build` (Javadoc et deux langues) et `python -m unittest discover -s tools/tests` ; en jeu, `python tools/scenario.py "scene EntitiesScene2D" wait-loaded "window Entities" …` : `entities list` (9 entités de la salle A, identifiants, couche 1), le joueur qui marche jusqu'au levier, `input key E` : `entities state` montre le levier (`on`) et la porte (`open`) retenus, aucune ERROR ni WARNING ; une capture : tuiles et entités alignées (boîtes de couleur sur les tuiles de 16 pixels).

Non vu à l'écran (couvert seulement par `EntitiesLevelTest`) : la plaque et la passerelle, la caisse portée, la sortie et le retour, la touche de remise à zéro, `entities draw on`.

À vérifier à la main (`scene EntitiesScene2D`, fenêtre « Entities », flèches / ZQSD, Espace, E, R, G) :
1. Aller au levier (carré gris, à 10 tuiles du départ), E : il devient jaune, la porte rouge sombre devient transparente et laisse passer.
2. Prendre la caisse marron près du départ (E à côté d'elle) : elle se porte au-dessus de la tête ; la poser sur la plaque grise (E) : elle devient verte et la passerelle (la deuxième porte) s'ouvre ; reprendre la caisse : elle se referme.
3. Éviter le marcheur rouge (un contact renvoie au départ) ; prendre la gemme cyan sur la plateforme.
4. Sortie violette à droite : salle B, ennemi et gemmes ; la gemme prise ne revient plus ; revenir par la sortie de gauche : la porte de la salle A est restée ouverte, le marcheur de B revient à chaque entrée.
5. R : la salle redevient neuve (porte fermée, gemmes revenues) ; quitter et relancer la scène : `entities.json` du dossier du joueur redonne l'état.
6. G (ou `entities draw on`) : boîtes des entités, liens, zone de la caméra ; commandes `entities list`, `entities info lever`, `entities signal lever toggle`, `entities state`.
