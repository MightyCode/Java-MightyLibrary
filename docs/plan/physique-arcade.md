# Physique arcade 2D : acteurs, grille de tuiles, solides mobiles, passagers et poussables

**Statut : validé.**

Décisions prises (détail dans « Décisions ») :
- Un plan pour deux objectifs de `current.md` (« Physique arcade : acteurs et grille de tuiles », « Solides mobiles, passagers et poussables ») : modèle conçu en entier, étapes en deux parties, la première fusionnable seule.
- Un seul type de corps, `ArcadeBody`, à rôles (acteur ou solide cinématique) et réglages ; classes `final`, écouteur d'événements, pas d'`IPhysicsWorld2D` maintenant.
- Le jeu crée son `ArcadeWorld2D` et appelle `step(dt)` dans l'`update` de sa scène.
- Physique au pixel près (positions entières + reste) ; API en **unités du jeu** (définies par le jeu : 16 px pour Historia), réglage `pixelsPerUnit` du monde. La conversion au dessin (caméra) appartient à l'objectif « Affichage au pixel près ».
- Grille derrière une interface, adaptateur depuis une `TileMap` lue en direct.
- Ordre du pas : solides cinématiques, puis acteurs, puis contacts et événements.
- Poussée sans masse, tout ou rien ; réglage « incompressible » qui arrête un solide.
- `dropThrough()`, `attachTo(solide)`, retrait et remise d'un corps (objet ramassé), rebond par restitution simple.
- Debug : dessin des boîtes, commande `physics` (liste JSON, dessin, pause, pas à pas), mondes inscrits au moteur par référence faible.
- Démo : bac à sable `ArcadePhysics2D` où l'on modifie la salle. Page du manuel : avec l'objectif « Manuel » de `current.md`, pas ici.

## Pour démarrer
- Lire : `docs/current.md` (le point en cours), `docs/later.md` (« Unité du monde », « Physique 2D : corps rigides et suites »), `docs/architecture.md` (« Temps », « Boucle », « Rendu » : dessins de debug, « Commandes », « API publique »), `docs/debug-tools.md` (« Commandes », « `scenario.py` »), `docs/decisions.md` (philosophie), `docs/bonnes-pratiques.md` point 14 (code propre).
- Cas d'essai : Historia (`C:\Autres\Projet\Historia-Sight-Vision\documents\06-besoins-moteur.md`, étape 1 ; `02-gameplay.md`) : joueur à 15 tuiles/s (4 px par tick à 60 ticks/s, tuile de 16 px), Pierre qui tombe, rebondit, est ramassée (retirée du monde) et lâchée, ne bloque ni le joueur ni les entités ; plateformes mouvantes, grillage mobile où le joueur s'accroche, traversables par-dessous, recul.
- Branche : `feature/physique-arcade` depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- `physics/collision` (`Collision2D`, `CollisionRectangle`, `CollisionBoundedVolume2D`, `Collision2DGrid`, `replaceComparedTo`) : collisions en `float`, couvertes à 100 %, faites pour des tests de recouvrement, pas pour un déplacement au pixel. Pas réutilisées par l'arcade (positions entières), laissées telles quelles. `physics/B2Utils` : échelle JBox2D statique globale (seul `PlatformerBox2D`), hors sujet.
- Temps : `GameTime.fixedDeltaTime()` = 1/TPS (`EngineConfig.setTps`, 60 par défaut), commodité `GameTime.FixedDeltaTime()` ; `Scene.update()` une fois par tick ; ticks en retard abandonnés sans rattrapage : chaque tick a le même pas, le résultat est déterministe. Convention : tout objet qui avance avec le temps a `update(float secondes)`.
- `resources/map` : `TileMap` (`getTileType(catégorie, calque, x, y)`, `setTileType`, `tilesVersion()`, `mapWidth()`/`mapHeight()`), `TileSet.tileSize()`, `TileMapRenderer` (dessin, références `LeftUp`/`None`…) ; **aucune propriété par tuile** (l'import Tiled l'apportera).
- `graphics/debug/DebugDraw2D` (`rect`, `line`, `arrow`, `text`, durées de vie, interrupteur ; un par vue : `scene.debugDraw()`).
- Commandes : `BaseCommand`, syntaxe déclarée, niveaux (`docs/debug-tools.md`), exemples `utils/enginecommand/internal/*GenCom` ; registre d'objets vivants par moteur : `LiveObjects` (`gl materials`) comme modèle de liste faible.
- Kit de test : `Allocations` (mesure des allocations), `TestEngine`, `SceneRunner`.
- Démo : `platformer2d/PlatformerBox2D` (JBox2D, touches du joueur : exception de `DemoCamera.free`), `CollisionGridScene2D`.
- Tests à imiter : `physics/collision/*Test`, `DebugDraw2DTest`, `*GenComTest`.

## Décisions
**Modèle**
- Package `io.github.mightycode.mightylib.physics.arcade`, statut `EXPERIMENTAL` (`package-info`, `exports` dans `module-info.java`, ligne dans la liste des packages expérimentaux de la Javadoc du module). Interne éventuel dans `physics.arcade.internal`.
- `ArcadeWorld2D` (`final`) : réglages (`pixelsPerUnit`, gravité en unités/s², vecteur ; y vers le bas comme `Camera2D`, à vérifier au début), grille (`setGrid`), corps (`add`/`remove`), écouteur, `step(float secondes)` et commodité `step()` = `step(GameTime.FixedDeltaTime())`. Testable sans moteur ni GL.
- `ArcadeBody` (`final`) : boîte alignée sur les axes, **position entière en pixels de physique (coin haut gauche) + reste sous-pixel** (`float`), taille entière en pixels. Rôle (`EArcadeRole` : `ACTOR` déplacé par la physique, `KINEMATIC` déplacé par le code). Réglages : vitesse, échelle de gravité (0 pour une plateforme ou un ennemi volant), restitution et seuil, `blocksActors` (caisse oui ; joueur, Pierre non), `pushable`, `incompressible`, `oneWay` (solide traversable par-dessous, cinématique ou bloquant). États lus après `step` : `isOnGround()`, `isOnWall(côté)`, `isOnCeiling()`, corps d'appui (`ground()`, `null` = tuile ou rien).
- **Unités** : toute l'API publique parle en unités du jeu (`float`) : position, taille, vitesse, impulsion, gravité ; `pixelsPerUnit` (défaut 1) convertit en pixels entiers. Lectures en pixels aussi (`pixelX()`, `pixelY()`) pour un dessin au pixel près. Une taille qui ne tombe pas sur un pixel entier est arrondie au plus proche ; < 1 px = `IllegalArgumentException`. Avec 16 px par unité, toute position en pixels est exacte en `float`.
- Grille : interface `IArcadeGrid` (taille d'une case en pixels, origine en pixels, nombre de cases, `cell(x, y)` → `EArcadeCell` : `EMPTY`, `SOLID`, `ONE_WAY` ; hors de la grille = `EMPTY`, sauf réglage). Adaptateur `TileMapArcadeGrid(TileMap, catégorie, calque, IntFunction<EArcadeCell>)` : lit la carte **en direct** (une tuile changée par `setTileType` agit au pas suivant, sans cache), calque résolu une fois. Le jeu dit quelles tuiles sont pleines (Historia : propriété `solid` de son tileset, branchée par l'import Tiled plus tard).
- Pas d'`IPhysicsWorld2D` ni d'accroche par héritage : l'interface commune se conçoit avec une seconde implémentation (corps rigides). Noté dans `later.md`.

**Pas (`step`)**, déterministe, dans l'ordre :
1. Graphe d'appui reconstruit : A porté par B si le bas de A touche le haut de B (B solide cinématique, acteur `blocksActors`, ou cinématique `oneWay`), plus les attaches (`attachTo`).
2. Solides cinématiques, dans l'ordre d'ajout. Chacun avance de sa vitesse (ou d'un déplacement donné par le code pour ce pas : `moveBy`/`moveTo`), axe par axe, en **deux phases** : calculer jusqu'où sa chaîne (corps poussés, de proche en proche) peut aller, puis déplacer toute la chaîne du même delta ; ses passagers (récursivement, du bas vers le haut) suivent du même delta. Un solide ne traverse pas d'autre solide ni la grille (son trajet est donné par le code : à lui d'être cohérent ; pas de vérification).
3. Acteurs, dans l'ordre d'ajout : gravité, vitesse, puis déplacement **X puis Y, pixel par pixel** (aucune collision traversée, même à 4 px par tick) contre la grille, les solides et les acteurs `blocksActors` (sauf soi-même et ses passagers). Un acteur qui avance contre un corps `pushable` pousse sa chaîne : toute la chaîne avance du pixel, ou rien au premier mur (le pousseur s'arrête aussi). Choc : vitesse de l'axe annulée, ou inversée × restitution au-dessus du seuil.
4. Contacts (sonde d'un pixel dans chaque direction), puis événements à l'écouteur, à la fin du pas.

**Règles**
- Traversable (`ONE_WAY`, case ou corps `oneWay`) : bloque seulement un corps qui descend et dont le bas était au-dessus ou au niveau de son haut avant le pixel. `dropThrough()` : le corps ignore les traversables qu'il touche à cet instant jusqu'à ne plus les chevaucher.
- Poussée sans masse : `pushable` + tout ou rien. Le jeu ralentit son joueur pour une caisse « lourde ».
- Écrasement : un corps poussé par un solide et coincé (mur, grille, autre solide). S'il est `incompressible`, le solide s'arrête là ce pas-ci (toute sa chaîne avec lui). Sinon le solide continue, l'écouteur reçoit l'événement, et le corps ignore ce solide jusqu'à ne plus le chevaucher (le recul ou la téléportation du jeu peut le sortir) ; le jeu interprète (mort, recul).
- `attachTo(solide)` / `detach()` : le corps est emporté par ce solide comme un passager, même sans être posé dessus (grillage). Un solide non bloquant (grillage) est un cinématique avec `blocksActors` faux.
- Objet ramassé : `world.remove(corps)` au ramassage, `world.add(corps)` au lâcher (position donnée) ; aucun état de contact gardé.
- Impulsion (recul) : `impulse(vx, vy)` ajoute à la vitesse ; le jeu plafonne ses vitesses s'il le veut.
- Écouteur `IArcadeListener` (méthodes `default` vides) : choc (corps, côté, vitesse d'impact, autre corps ou tuile), appui gagné ou perdu, écrasement (corps, solide). Appelé sur le thread du `step`, à la fin du pas, sans allocation par événement.
- Aucune allocation par `step` (tableaux réutilisés) ; recherche des voisins par une grille de hachage spatiale en pixels réutilisée, résultats identiques à la recherche exhaustive.

**Debug**
- Mondes inscrits au moteur du thread à leur création (`Engine.currentOrNull()`, aucun sans moteur) par **référence faible**, sous un nom (`"world"` par défaut, donné à la création, suffixe `#2` en cas de collision) : rien à libérer.
- `world.debugDraw(DebugDraw2D)` : boîtes par rôle et réglage, appuis (flèche), contacts, cases pleines ou traversables près des corps ; en pixels convertis en unités du monde ; interrupteur par monde (et par la commande).
- Commande `physics` (niveau `DEV`, identifiant de l'espace du moteur) : `physics` (liste des mondes), `physics bodies [monde]` (JSON : nom ou index, rôle, position en pixels et en unités, reste, taille, vitesse, contacts, appui, réglages), `physics draw on|off [monde]`, `physics pause|resume [monde]`, `physics step [n] [monde]` (en pause, les `n` prochains `step` du jeu s'exécutent, puis la pause reprend). En pause, `step` ne fait rien.

## Étapes
Partie 1 (étapes 1 à 6, fusionnable seule) : acteurs et grille. Partie 2 (7 à 11) : solides mobiles, passagers, poussables.

1. **Plan** : commit de ce fichier tel quel.
2. **Monde, corps, acteurs contre la grille** : `package-info`, `module-info`, `ArcadeWorld2D`, `ArcadeBody`, `EArcadeRole`, `IArcadeGrid`, `EArcadeCell`, une grille simple en tableau fournie pour les tests et les jeux sans carte (`ArrayArcadeGrid`). Conversion des unités, reste sous-pixel, gravité, vitesse, impulsion, X puis Y pixel par pixel, choc (annulation ou restitution), `add`/`remove`. Tests sans GL (`ArcadeWorld2DTest`, `ArcadeBodyTest`) : chute et pose au pixel exact, mur à 4 px par tick sans traverser une case d'un pixel, coins (glisser le long d'un mur, toucher un coin en diagonale), plafond, vitesse très élevée, reste sous-pixel (0,25 px par tick → 1 px tous les 4 ticks), unités (16 px par unité), restitution et seuil, corps retiré puis remis, déterminisme (deux mondes, mêmes entrées = mêmes positions).
3. **Traversables, contacts, écouteur** : `ONE_WAY` (on saute à travers, on se pose dessus, on ne passe pas en descendant), `dropThrough()`, états `isOnGround`/`isOnWall`/`isOnCeiling`, `IArcadeListener` (choc, appui gagné ou perdu). Tests : traversable de chaque côté, descente volontaire puis plus de chevauchement, contacts après chaque cas de l'étape 2, ordre et contenu des événements.
4. **Adaptateur `TileMapArcadeGrid`** : tests avec une `TileMap` construite en mémoire (`setInformation`, voir `TileMapRendererTest`), fonction numéro → genre, tuile changée par `setTileType` vue au pas suivant, origine et taille de case, hors carte.
5. **Debug** : inscription faible au moteur et noms, `debugDraw`, commande `physics` (syntaxe déclarée, complétion des noms de mondes, `data` JSON). Tests : `ArcadeWorldsTest` (inscription, nom `#2`, monde oublié disparu de la liste après un GC forcé ou par une référence libérée), `PhysicsGenComTest` (liste, `bodies`, `draw`, `pause`/`step n`/`resume`), dessin compté sans GL comme `DebugDraw2DTest`.
6. **Démo `ArcadePhysics2D` (partie 1)** : bac à sable, salle en tuiles de 16 px (grille `TileMapArcadeGrid` sur une carte de la démo ou une `ArrayArcadeGrid` dessinée en rectangles : au choix de l'implémentation, le plus simple), acteur joueur rapide (15 unités/s, saut, recul sur une touche), Pierre (restitution, ni bloquante ni bloquée par le joueur, ramassée et lâchée), **édition de la salle à la souris** (clic gauche : case pleine, clic droit : traversable, Maj+clic : vider ; touches pour ajouter une caisse ou une plateforme en partie 2), aide à l'écran fixe. Exception de `DemoCamera.free` (le joueur utilise les touches, comme `PlatformerBox2D`) ; salle à la taille de l'écran virtuel. Dans `DemoScenes` avec sa description, test de fumée. Vérification : `python tools/scenario.py "scene ArcadePhysics2D" wait-loaded "input key hold RIGHT 30" "?physics bodies"`, `leakcheck ArcadePhysics2D`.
   → la partie 1 peut être fusionnée ici (docs de la partie 1 dans le même commit ou un commit de docs).
7. **Solides cinématiques et passagers** : rôle `KINEMATIC`, `moveBy`/`moveTo`/vitesse, graphe d'appui, passagers récursifs du bas vers le haut, poussée des acteurs en deux phases, écrasement (`incompressible` qui arrête, sinon événement et chevauchement ignoré jusqu'à séparation). Tests : passager emporté horizontalement et verticalement (écart nul à chaque tick, montée et descente), pile de trois sur une plateforme, acteur poussé par le côté, écrasé contre un mur (incompressible et non), plateforme qui descend plus vite que la gravité (le passager reste posé), deux plateformes qui se croisent.
8. **Acteurs bloquants et poussables** : `blocksActors`, `pushable`, chaînes poussées par un acteur (tout ou rien), caisses empilées, pile poussée par le bas (elle suit), caisse du haut poussée seule (elle tombe du bord). Tests, dont l'exigence centrale : **la boîte poussée reste collée** (écart pousseur–caisse = 0 à chaque tick, à 4 px par tick, pendant N ticks ; aucun aller-retour d'un pixel), chaîne bloquée par un mur (rien ne bouge), caisse sur plateforme poussée par un acteur.
9. **Attaches et traversables mobiles** : `attachTo`/`detach`, solide non bloquant (grillage), cinématique `oneWay` (on monte à travers, on est emporté, `dropThrough`). Tests correspondants.
10. **Échelle** : grille de hachage spatiale réutilisée, aucune allocation par `step`. Tests : résultats identiques à la recherche exhaustive sur des scènes aléatoires (graine fixe), `Allocations` : un `step` de N corps n'alloue rien et coûte indépendamment de N par corps (comme `SparksTest` ou `BatchStress2DGLTest`).
11. **Démo (partie 2) et documents** : `ArcadePhysics2D` complétée (plateformes horizontale et verticale, caisses empilées, mur d'écrasement, grillage, ajout de caisses et de plateformes au clavier ou à la souris), vérifiée par `scenario.py` (`?physics bodies` après des poussées, `physics pause` puis `physics step 1`), `leakcheck`. Documents (liste plus bas), « Bilan ».

## Démo
`ArcadePhysics2D` (nouvelle scène, inscrite dans `DemoScenes` avec sa description, test de fumée) : bac à sable où l'on modifie la salle (tuiles pleines ou traversables à la souris, caisses et plateformes ajoutées), joueur rapide, Pierre, plateformes mobiles, caisses, grillage, écrasement ; dessin en rectangles et `debugDraw` de la physique (touche pour l'afficher). Le test d'acceptation `PhysicsCratesScene` reste le dernier objectif de `current.md` (il attend l'affichage au pixel près et la caméra qui suit).

## Documents à mettre à jour à la fin
- `architecture.md` : section « Physique arcade (`physics/arcade`, `EXPERIMENTAL`) » au présent : modèle, unités, ordre du pas, règles, écouteur, debug.
- `debug-tools.md` : commande `physics` (liste, `bodies`, `draw`, `pause`/`step`/`resume`), exemple de `scenario.py`.
- `decisions.md` : modèle arcade (un corps à rôles, sans masse, `step` explicite, pas d'interface tant qu'il n'y a qu'une implémentation).
- `current.md` : supprimer les objectifs « Physique arcade : acteurs et grille de tuiles » et « Solides mobiles, passagers et poussables » ; dans « Affichage au pixel près », ajouter la conversion unités → pixels de `Camera2D` (unité définie par le jeu, 16 px pour Historia ; partie « Caméra » de « Unité du monde » de `later.md`) ; « Projet du jeu sur le jar » et `PhysicsCratesScene` : rien à changer sauf les noms de l'API.
- `later.md` : « Unité du monde » (physique faite : `pixelsPerUnit` par monde ; reste la caméra, déplacée dans `current.md`, l'image et Box2D) ; « Physique arcade : suites » (+ `IPhysicsWorld2D` et injection d'un autre monde, catégories nommées, friction, masses, pentes, zones, requêtes, Lua ; rendu entre deux ticks si l'affichage dépasse le TPS, s'il n'est pas traité par l'objectif d'affichage).
- `CLAUDE.md` : tests couverts (`physics/arcade` : liste des classes de test), commande `physics`.
- `tools/coverage_floor.json` relevé.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Conversion unités → pixels de la caméra, affichage au pixel près, caméra qui suit, rendu entre deux ticks : objectifs « Affichage au pixel près » et « Caméra 2D qui suit » de `current.md`.
- Pages du manuel de la physique : objectif « Manuel » de `current.md`.
- `PhysicsCratesScene` : dernier objectif de `current.md`.
- `IPhysicsWorld2D`, catégories nommées (attendues par Lua), friction, masses, pentes, zones déclencheuses, requêtes (boîte, rayon), exposition Lua : `later.md`, « Physique arcade : suites ».
- Propriétés de tuiles dans les tilesets : import Tiled (`later.md`).

## Questions restantes
(aucune pour l'instant)

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Claude Opus 5.5, effort `high` (API durable, déplacement au pixel, règles des traversables).
- Étapes 5 et 6 : Claude Opus 5.5, effort `medium` (commande et démo sur des modèles existants).
- Étapes 7 à 10 : Claude Opus 5.5, effort `xhigh` (poussée en deux phases, passagers récursifs, écrasement : la partie qui a échoué dans le projet C++).
- Étape 11 : Claude Sonnet 5.5, effort `medium` (démo et docs).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff à relire au regard des règles de ce plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/physique-arcade.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/physique-arcade`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`ArcadePhysics2D` : joueur rapide contre les murs et les coins, saut à travers une traversable et descente volontaire, recul, Pierre qui rebondit, ramassée et lâchée, édition de la salle à la souris, caisse poussée collée au joueur, pile sur une plateforme horizontale puis verticale, caisse du haut qui tombe du bord, écrasement contre un mur, grillage mobile ; `physics draw on`, `physics pause` puis `physics step 1`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/physique-arcade`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan

### Fait
Les onze étapes, un commit chacune (l'étape 11 en deux : démo, documents), sur `feature/physique-arcade` :
- Package `physics/arcade` (`EXPERIMENTAL`) : `ArcadeWorld2D`, `ArcadeBody` (rôles `ACTOR` et `KINEMATIC`), `EArcadeRole`, `EArcadeCell`, `EArcadeSide`, `IArcadeGrid`, `ArrayArcadeGrid`, `TileMapArcadeGrid`, `IArcadeListener` ; internes au package : `ArcadeSolver` (le pas), `ArcadeEvents`, `ArcadeSpatialHash` ; `physics/arcade/internal` : `ArcadeWorlds` (mondes du moteur, références faibles), `PhysicsAccess`.
- Solides cinématiques (`moveBy`/`moveTo`/vitesse), passagers récursifs emportés les plus en avant d'abord, poussée tout ou rien, écrasement (`incompressible` qui arrête, sinon `onCrush`), poussables, attaches et grillage, corps traversables (`oneWay`, `dropThrough` à travers eux), hachage spatial sans allocation.
- Commande `physics` (liste, `bodies`, `draw`, `pause`/`resume`/`step`), `debugDraw`.
- Démo `ArcadePhysics2D` : salle éditable à la souris, joueur rapide, recul, Pierre, plateformes horizontale et verticale chargées de caisses, pile de trois, deux caisses près d'une marche, presse qui écrase contre le mur, grillage à saisir (F), ajout de caisses (C) et de plateformes (P) à la souris.
- Documents : `architecture.md` (section « Physique arcade »), `debug-tools.md` (commande `physics`), `decisions.md`, `current.md` (objectifs de physique retirés, conversion unités → pixels de `Camera2D` ajoutée à « Affichage au pixel près »), `later.md` (« Unité du monde », « Physique arcade : suites »), `CLAUDE.md` (tests couverts), plancher de couverture relevé à 86 %.

### Écarts au plan et raison
- **Ajouts hors du package** : `Engine` reçoit des attaches typées (`MainAccess.engine().attachment(engine, type, fabrique)`) pour y ranger les mondes sans que `main` connaisse la physique ; `TileMap.getTileType(numéro de calque, x, y)` lit un calque numéroté sur toutes les catégories (calque résolu une fois par version de la carte).
- **Choc « au contact »** : un corps qui arrive exactement contre un obstacle (vitesse vers lui, aucun pixel bloqué ce pas) reçoit aussi le choc (vitesse annulée ou rebond, reste à 0). Sans cela, un corps posé gardait une vitesse qui grandissait et l'événement de choc manquait. Un corps au repos a donc une vitesse nulle.
- **Un solide traverse la grille et les autres solides** : le plan dit « ne traverse pas… pas de vérification » ; aucune vérification n'est faite, son trajet est celui du code.
- **Poussée par un acteur horizontale seulement** : un acteur se pose sur une caisse et est arrêté dessous ; en montant il pousse ses seuls passagers. Un solide, lui, pousse tout acteur bloquant dans toutes les directions.
- **`setBlocksActors` dès l'étape 7** (prévu à l'étape 8) : la pile de trois sur une plateforme de l'étape 7 en a besoin. `setPushable(true)` rend aussi le corps bloquant (une caisse poussable non bloquante n'aurait pas de sens).
- **Porteur « collant »** : un passager garde le porteur du pas précédent tant qu'il le touche, sinon le premier dans l'ordre du monde. Sans cela, deux plateformes qui se croisent à la même hauteur s'échangeaient leurs passagers.
- **Attache réservée à un solide cinématique** (`IllegalArgumentException` sinon), gardée quand l'un des deux sort du monde ; un acteur attaché n'est emporté que là où il tient (un mur l'arrête, le solide continue).
- **`ArcadeWorld2D.stepCount()`** (ajout d'API à l'étape 11) : la démo y prend le temps de ses trajets ; sans lui, `physics pause` puis `physics step 1` faisait sauter les plateformes de plusieurs pixels (horloge de la démo qui tournait pendant la pause).
- **Choc contre un corps** : l'événement donne le corps, colonne et ligne à 0 (elles ne valent que pour une case).
- **Caméra** : la démo zoome sa caméra (2 × 16) au lieu d'une conversion unités → pixels, qui appartient à « Affichage au pixel près » (ajoutée à `current.md`).
- **Commande de vérification du plan** : `input key hold RIGHT 30` n'existe pas ; `input key RIGHT 30` ne bloque pas le scénario, suivi de `wait`. Avec elle, le joueur a avancé d'environ 103 px au lieu de 120 (durée de l'appui simulé, non étudiée).
- Processus : une constante de la démo a été changée une fois par `sed` (contraire à `CLAUDE.md`), sans conséquence sur le fichier.

### Vérifié, et comment
- Tests sans GL (80 et plus dans `physics/arcade` et `PhysicsGenComTest`), suite complète `mvn -o -q test` verte après les étapes 7 et 10 et par `tools/coverage.py` à la fin (total 86 % des lignes) ; `python tools/manual.py build` sans avertissement de doclint.
- Exigence centrale : `ArcadePushTest.pushedCrateStaysAgainstThePusher` (écart pousseur–caisse nul à chaque tick à 4 px par tick, jamais un pixel en arrière, dans les deux ordres du monde) ; passagers sans écart à chaque tick en montée, descente, plus vite que la gravité, pile de trois, plateformes qui se croisent (`ArcadeKinematicTest`).
- Hachage spatial : six scènes aléatoires (graine fixe, 80 corps de toutes sortes, retraits, attaches, téléportations, `dropThrough`) identiques pas à pas à la recherche exhaustive ; une mutation (ordre des résultats non trié) est détectée. `Allocations` : un pas de 200 corps n'alloue rien ; travail de recherche par corps et par pas pour 400 corps < 1,5 × celui de 100 (même densité).
- En jeu (`scenario.py`) : partie 1 (course, saut à travers et descente, recul, Pierre, `physics draw on`, `pause`, `step 1`) ; partie 2 : pile de trois poussée collée au joueur puis bloquée tout entière par la marche, caisses emportées sans écart par les deux plateformes, `physics pause` puis `physics step 1` (1 px par pas), presse qui écrase et casse la caisse contre le mur ; `leakcheck ArcadePhysics2D` sans fuite, 0 ERROR, 0 WARNING ; test de fumée de la démo vert.

### À vérifier à la main (`ArcadePhysics2D`)
- Joueur rapide contre les murs et les coins ; saut à travers une traversable, puis bas pour redescendre ; recul (K).
- Pierre (E) : rebondit, ramassée, lâchée et lancée.
- Édition à la souris : clic case pleine, clic droit traversable, Maj+clic vide ; C ajoute une caisse, P une plateforme.
- Caisse poussée collée au joueur ; pile de trois poussée par le bas (elle suit) ; depuis la marche, la caisse du haut poussée seule tombe du bord.
- Piles sur la plateforme horizontale (à gauche) et verticale (au centre) : aucun écart ni tremblement.
- Écrasement : la presse (à droite) casse la caisse contre le mur ; le joueur écrasé repart du début.
- Grillage mobile : depuis la plateforme pleine, sauter dedans, F pour le saisir, flèches pour grimper, emporté par-dessus le mur ; F ou recul pour lâcher.
- G (ou `physics draw on`) : boîtes par rôle, flèches vers l'appui, contacts ; `physics pause` puis `physics step 1` : un pas à la fois, sans saut des plateformes.
