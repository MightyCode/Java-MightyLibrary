# Plan — `PhysicsCratesScene` (test d'acceptation de la physique 2D de base) et pages du manuel

**Statut : validé.**

Les deux derniers objectifs de `docs/current.md` (« Physique 2D de base, affichage au pixel près et caméra qui suit »), réunis dans une branche : d'abord le test d'acceptation, qui peut révéler un défaut à corriger avant d'écrire le manuel, puis les trois pages du manuel. Ce plan clôt le gros point.

Décisions prises :
1. Un seul plan, une branche : la scène d'acceptation, puis le manuel.
2. `PhysicsCratesScene` ouvre **sa propre fenêtre** 480 × 270 en `INTEGER` (comme les scènes qu'elle remplace) ; la fenêtre principale garde la taille virtuelle du menu.
3. Le scénario d'acceptation est une **suite d'entrées scriptée**, rejouée au lancement de la scène ; R la relance ; une touche de déplacement rend la main au joueur. La même suite est jouée par le test sans GL.
4. La logique de la scène (monde, corps, plateformes, port, script, cibles de la caméra) est **séparée de son dessin**, sans GL, testable seule.
5. Le **kit de test** fournit une `Camera2D` sans fenêtre (taille virtuelle et mode d'agrandissement donnés) : un jeu vérifie sa caméra sans GL. La bibliothèque n'ouvre rien de plus.
6. **Porter** une caisse reste du code de la scène (la caisse sort du monde, la scène la place sur le porteur après chaque pas, avant le suivi de la caméra) ; le moteur ne change que si la scène y révèle un retard.
7. `ArcadePhysics2D` et `FollowCamera2D` sont **supprimées** : `PhysicsCratesScene` rejoue le scénario, puis devient le bac à sable qui garde tous leurs extras (salle éditée à la souris, caisses et plateformes ajoutées, grillage, pierre qui rebondit, Tab entre les cibles, tremblement, petite salle centrée, dessins de debug).
8. Manuel : **trois guides** en anglais (`guides/pixel-perfect-display.md`, `guides/arcade-physics.md`, `guides/follow-camera.md`), un **petit jeu d'exemple partagé** (`Platformer`) dont chaque page inclut ses régions.

## Pour démarrer
- Lire : `docs/current.md` ; `docs/architecture.md`, sections « Physique arcade », « Agrandissement de l'image » (ligne ~118), « Unités de la caméra 2D », « Caméra 2D qui suit », « Caméra 2D pilotée », « Manuel » ; `docs/manuel.md` en entier ; `docs/debug-tools.md`, commandes `camera` et `physics`, section « Manuel » ; `manual/en/guides/tweak-values.md` (modèle de page) et ses exemples `Runner`/`RunnerTest`.
- Lire le code des scènes remplacées avant de les supprimer : `demo/.../scenes/ArcadePhysics2D.java` (395 lignes), `demo/.../scenes/FollowCamera2D.java` (364 lignes, vue `FollowView` dans sa fenêtre).
- Branche de sujet depuis `dev` : `feature/caisses-et-manuel-physique`.
- Compiler et tester avec les commandes de `CLAUDE.md` (Windows : Maven d'IntelliJ) ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre) ; manuel : `python tools/manual.py build` et `python -m unittest discover -s tools/tests`.

## Contexte : ce qui existe
- **Physique arcade** (`mightylib/.../physics/arcade`, `EXPERIMENTAL`) : `ArcadeWorld2D` (`step()`, `stepCount()`, gravité, grille, écouteur, `remove`/`add`), `ArcadeBody` (acteurs, solides cinématiques, `pushable`, `oneWay`, `incompressible`, `attachTo`, `dropThrough`, restitution), `ArrayArcadeGrid`, `TileMapArcadeGrid`, `IArcadeListener` (`onHit`, `onLand`, `onLeaveGround`, `onCrush`). Règles déjà testées une à une : `ArcadePushTest` (caisse collée au pousseur à 4 px par tick, chaîne tout ou rien, pile qui suit, caisse du haut qui tombe du bord), `ArcadeKinematicTest` (passagers sans écart, écrasement), `ArcadeOneWayAndEventsTest`, `ArcadeAttachAndOneWayTest`. Il manque l'épreuve **de tout à la fois**, avec la caméra.
- **Affichage au pixel près** : `EScaleMode.INTEGER` (`WindowConfig.setScaleMode`), PPU (`EngineConfig`/`Camera2D.setPixelsPerUnit`), `EPixelSnap.AUTO` (actif quand la fenêtre de la caméra est en `INTEGER`, lu sur son `WindowInfo`). Démo : `PixelPerfect2D` (gardée).
- **Caméra qui suit** : `FollowCamera2DComponent(Camera2D)` (ne demande qu'une caméra : utilisable hors scène), cible `ICameraTarget2D`, travail dans `postUpdate` après l'`update` de la scène (aucun tick de retard), arrondi de l'écart, bornes, `snapToTarget`, `setShake(Shaking2D)`. Tests : `FollowCamera2DComponentTest` (caméra faite par `TestCameraInputs.windowInfo(480, 270)`, **réflexion** sur le constructeur privé de `WindowInfo`).
- **Manque** : un jeu (démo, exemples du manuel, Historia) ne peut pas créer de `Camera2D` sans fenêtre (`WindowInfo` n'a pas de constructeur public, son `scaleMode` est package-private). Historia vérifie sa caméra par un test GL (`PrototypeSceneTest`, `SceneRunner`).
- **Kit de test** (`mightylib-test`, package `io.github.mightycode.mightylib.test`, classpath seulement) : ses ponts sont dans des packages du moteur (`mightylib-test/src/main/java/io/github/mightycode/mightylib/main/…`), ce qui lui donne le package-private ; `KitApiTest` liste ses types publics.
- **Manuel** : `manual/en/guides/` n'a que `tweak-values.md` ; navigation dans `NAV` de `tools/manual.py` (`Section("guides/index.md", pages=(…))`) ; `manual/en/guides/index.md` liste les guides ; exemples dans `manual/examples/src/main/java/io/github/mightycode/mightylibmanual/` (`HelloScene2D`, `Runner`, `Sparks`), tests dans `manual/examples/src/test/java/…` (`ManualTestConfig`).
- **Historia** (`C:\Autres\Projet\historia-vision-stone`) se construit déjà sur le jar et utilise `ArcadeWorld2D`, `TileMapArcadeGrid` et `FollowCamera2DComponent` (`PrototypeScene`) : cette partie du critère de fin est atteinte. Sa boîte `documents/manques-moteur.md` est vide à la planification.
- Comparaison : modèle *solids / actors* de Celeste et TowerFall (Maddy Thorson, « Celeste & TowerFall Physics » : pousser passe avant porter) ; la plainte récurrente sur Godot (caméra lissée arrondie au pixel après interpolation, reste perdu → tremblement) est ce que la page de la caméra explique : on arrondit l'**écart**, pas la position.

## Décisions (détail)
- **Logique sans GL** dans `demo/.../scenes/physicscrates/` (package de la démo) : `CratesLevel` (salle, grille `ArrayArcadeGrid`, corps, plateformes en aller-retour, pierre, presse, grillage, port d'une caisse, recul, contrôles du joueur lus dans une entrée par tick, cibles de la caméra), `CratesInput` (état des commandes d'un tick : gauche, droite, saut, bas, porter/lâcher, recul, attraper ; aucune touche GLFW), `CratesScript` (entrées par numéro de pas du monde). La scène traduit le clavier en `CratesInput` ; le script en produit un par pas. Noms indicatifs, à garder courts.
- **Le script suit `world.stepCount()`**, pas les frames : `physics pause`/`physics step` gardent le scénario en phase.
- **Ordre d'un tick** dans `CratesLevel.tick(input)` : commandes du joueur → `world.step()` → caisse portée replacée sur son porteur → (la scène) `FollowCamera2DComponent` dans `postUpdate`. Le test reproduit cet ordre en appelant `follow(dt)` après `tick`.
- **Aide du kit** : `TestCameras.camera2D(int virtualWidth, int virtualHeight, EScaleMode mode)` (nom indicatif) dans `io.github.mightycode.mightylib.test`, qui rend une `Camera2D` liée à un `WindowInfo` détaché (taille virtuelle et mode posés par un pont du kit dans `main`, sans réflexion) ; PPU 1 (le test le règle). En `INTEGER`, l'arrondi `AUTO` est actif comme dans une fenêtre réelle.
- **Réglables** de la scène sous `demo:crates.*` (reprennent `demo:arcade.*` : vitesses de course, de saut, d'escalade, durée du recul, amortissement de la pierre).
- **Exceptions de `DemoCamera.free`** : `PhysicsCratesScene` remplace `ArcadePhysics2D` et `FollowCamera2D` dans la liste (le joueur utilise les touches, la caméra suit une cible).

## Étapes

### 1. Kit : une `Camera2D` sans fenêtre
- `mightylib-test` : `TestCameras` (classe `final`, Javadoc) + pont dans `mightylib-test/src/main/java/io/github/mightycode/mightylib/main/` qui crée un `WindowInfo` et pose sa taille virtuelle et son mode (le calcul de `ViewportFit` reste cohérent : rectangle de l'image = taille virtuelle × 1).
- Tests (`mightylib-test/src/test/java`, sans GL) : `TestCamerasTest` : taille vue en unités (480 × 270 à PPU 16 → 30 × 16,875), `isPixelSnapped()` vrai en `INTEGER`, faux en `FIT` (arrondi `AUTO`), `FollowCamera2DComponent` sur cette caméra : centre collé à la cible avec un lissage de 0. `KitApiTest` : nouveau type public.
- Peut être fusionnée seule.

### 2. Logique du niveau, sans GL, et son test d'acceptation
- `demo/.../scenes/physicscrates/` : `CratesLevel`, `CratesInput`, `CratesScript` (Décisions). Disposition reprise d'`ArcadePhysics2D` et de `FollowCamera2D` : une salle plus grande que l'écran (480 × 270 = 30 × 16,875 tuiles à PPU 16), une petite salle plus petite que la vue ; trois caisses empilées sur une plateforme horizontale, une pile sur une plateforme verticale ; une caisse au bord d'une marche (celle du haut poussée seule depuis la marche) ; une presse contre un mur et une caisse à écraser ; une plateforme traversable ; la pierre qui rebondit ; le grillage. Un écouteur : caisse écrasée retirée, joueur écrasé replacé.
- Script d'acceptation (quelques secondes) : la plateforme emporte la pile ; le joueur rapide (15 tuiles/s, 4 px par tick) pousse la caisse du bas (la pile suit), monte, pousse la caisse du haut (elle seule bouge et tombe du bord), saute à travers la plateforme traversable, reçoit un recul, ramasse une caisse, court avec, la lâche ; la presse écrase sa caisse ; la caméra suit la caisse portée.
- Test `CratesLevelTest` (`demo/src/test/java`, sans GL, caméra du kit 480 × 270 `INTEGER`, PPU 16, `FollowCamera2DComponent` avec les réglages de la scène, `follow(dt)` après chaque `tick`), invariants vérifiés **à chaque tick** de la phase qui les concerne :
  - pile sur plateforme mobile (horizontale et verticale) : écarts en pixels entre la plateforme et chaque caisse constants ;
  - poussée : bord du pousseur = bord de la caisse poussée à chaque tick, les caisses au-dessus décalées des mêmes pixels ; caisse du haut seule : les autres immobiles, elle tombe du bord ;
  - écrasement : un `onCrush` pour la caisse, retirée ;
  - joueur : 4 px par tick en course, traverse la plateforme traversable en montant, s'y pose, recul appliqué ;
  - port : position en pixels de la caisse portée = celle du porteur + décalage fixe, à chaque tick ;
  - caméra : la caisse portée, projetée par la matrice de vue de la caméra du tick, tombe sur des pixels entiers de l'écran ; tant qu'elle avance, elle ne recule jamais d'un pixel à l'écran ; à l'arrêt, elle ne bouge plus (aucun tremblement) ; la position projetée au tick t est calculée avec la position de la caisse au tick t (aucun retard) ;
  - déterminisme : deux parties du script = mêmes positions à chaque tick ;
  - aucune allocation par tick du niveau hors démarrage (`Allocations` du kit), si le niveau le permet sans contorsion (sinon le noter au Bilan).
- Ces scènes ne sont pas encore supprimées : l'étape peut être fusionnée seule.

### 3. Scène `PhysicsCratesScene`, suppression d'`ArcadePhysics2D` et `FollowCamera2D`
- `PhysicsCratesScene` (scène principale : texte d'aide sur `screenCamera2D()`, Échap = menu) ouvre la fenêtre « Physics crates » 480 × 270, `INTEGER`, redimensionnable, et sa vue (reprise de `FollowView`) : PPU 16, `FollowCamera2DComponent` inscrite sous le nom `follow` (`registerCamera`), dessin des corps au pixel (`pixelX()`), dessins de debug.
- Au lancement, `CratesScript` se rejoue (indication à l'écran : « replay », numéro de phase) ; R le relance (niveau reconstruit) ; une flèche, ZQSD/WASD, Espace rend la main. Ensuite, bac à sable : extras des deux scènes supprimées (clic : case pleine, clic droit : traversable, Maj : vider, C/P : caisse/plateforme, E : ramasser/lâcher, K : recul, F : grillage, Bas : traverser, Tab : cible suivante (joueur, caisse portée ou posée, caisses des plateformes, pierre), X : tremblement, G : dessins du suivi et de la physique).
- `DemoScenes` : retrait des deux scènes, ajout de `PhysicsCratesScene` avec sa description (touches, commandes `physics`, `camera follow`, `tweak list demo:crates`) ; test de fumée vérifié (la scène ouvre une fenêtre, comme `FollowCamera2D` : `SmokeCases` seulement si nécessaire, avec sa raison). Le monde est `unregister()` et la vue fermée dans `unload`/`release`.
- Vérification en jeu : `python tools/scenario.py "scene PhysicsCratesScene" wait-loaded "window \"Physics crates\"" "wait 240" "?physics bodies" "?camera follow" "problems"` puis `leakcheck PhysicsCratesScene` ; une capture de la zone utile seulement si un rendu reste à voir.

### 4. Défauts révélés (si besoin)
- Si les étapes 2 ou 3 révèlent un écart, un retard ou un tremblement dû au moteur : **s'arrêter et en discuter** avant de corriger (correction dans le moteur avec son test qui la reproduit, un commit chacune). Rien de prévu si rien n'apparaît.

### 5. Exemple du manuel `Platformer` et ses tests
- `manual/examples/src/main/java/io/github/mightycode/mightylibmanual/Platformer.java` (scène, et la configuration en méthode statique) avec régions : `display` (taille virtuelle 480 × 270, `INTEGER`, PPU 16), `world` (monde, grille, gravité), `player` (acteur, course et saut lus dans les actions), `crate` (caisse `pushable`), `platform` (solide cinématique en aller-retour, passagers emportés), `camera` (`FollowCamera2DComponent` : cible, lissage, zone morte, bornes, `snapToTarget`), `unload`.
- Tests (`manual/examples/src/test/java`) : `PlatformerTest` (`@MightySceneTest`, tag `gl` : la scène se lance sans ERROR ni fuite, la flèche droite déplace le joueur) ; `PlatformerCameraTest` (sans GL, caméra du kit : la caméra suit le joueur sans tremblement) avec une région `test` incluse dans la page de la caméra.
- Une région de configuration incluse comme `HelloScene2D` le fait (lire comment sa configuration est montrée avant d'écrire).

### 6. Pages du manuel (anglais)
- `manual/en/guides/pixel-perfect-display.md` : taille virtuelle, `INTEGER` et `FIT` (bandes, repli), PPU (unités, tailles d'image en pixels), arrondi au pixel (`EPixelSnap`, `AUTO`), souris en unités, commandes `window scale`, `?window`, `?camera`.
- `manual/en/guides/arcade-physics.md` : note `EXPERIMENTAL` ; monde (`step` dans `update`, unités et pixels), acteurs et solides, grille (tableau, `TileMap`), traversables et `dropThrough`, poussables, passagers, attaches, écrasement, écouteur ; section « How a step works » (ordre du pas, pixel par pixel tout ou rien, pousser avant porter, règle du bord d'entrée : un corps dans un mur en sort) ; debug (`physics`, `debugDraw`) ; ce qui manque encore (pentes, masses, *lift speed* : sans promesse de date).
- `manual/en/guides/follow-camera.md` : cible, décalage, zone morte, lissage (temps à 90 %), bornes, petite salle, `snapToTarget`, tremblement, pourquoi l'écart est arrondi (pas de tremblement d'une cible aux pixels entiers), réglables `follow_camera`, `camera follow`, tester sa caméra sans fenêtre (`TestCameras`).
- `manual/en/getting-started/test-your-game.md` : une phrase et un lien vers la caméra sans fenêtre du kit, si la page a une liste des outils du kit (sinon rien).
- `NAV` de `tools/manual.py` et `manual/en/guides/index.md` : les trois guides. Liens `[[api:…]]` vérifiés par la construction. Français : non (traduction en lot avant la version, `docs/manuel.md`).
- `python tools/manual.py build`, `python -m unittest discover -s tools/tests`, `python tools/manual.py serve` pour la relecture (prévenir l'utilisateur).

### 7. Documents
Voir la section suivante ; un commit de docs.

## Démo
- `PhysicsCratesScene` (étape 3) remplace `ArcadePhysics2D` et `FollowCamera2D`, inscrite dans `DemoScenes`. `PixelPerfect2D` est gardée.

## Documents à mettre à jour à la fin
- `architecture.md` : « Physique arcade » (démo `PhysicsCratesScene`, tests `CratesLevelTest`), « Caméra 2D qui suit » (démo, test sans GL d'un jeu par le kit), « Caméra 2D pilotée » (liste des exceptions), « Agrandissement » si la démo y est citée, section du kit (`TestCameras`), « Manuel » (guides).
- `debug-tools.md` : exemples `scenario.py` des commandes `camera` et `physics` avec `PhysicsCratesScene`.
- `CLAUDE.md` : liste des tests (kit `TestCamerasTest`, `CratesLevelTest`, exemples `PlatformerTest`/`PlatformerCameraTest`, plus aucune mention des scènes supprimées), exceptions de « Toute scène 2D de la démo se pilote à la caméra », ligne de `docs/current.md` dans « Documentation » (point vide : discuter du point en tête de `later.md`).
- `current.md` : supprimer les deux objectifs et tout le point (titre, cadrage) ; le fichier ne garde que son en-tête (`later.md`, « Écrire `current.md` », cycle de vie 5).
- `later.md` : « Feuille de route » (la physique 2D de base n'est plus « en cours ») ; « Physique arcade : suites » et « Caméra 2D : suites » gardées ; ce que la scène a montré et qui reste (s'il y en a).
- `decisions.md` : rien de prévu (sauf décision révélée à l'étape 4).
- Historia : `documents/todo-jeu.md` : la caméra se vérifie sans GL avec `TestCameras` du kit (`PrototypeSceneTest` peut passer en test sans GL) ; `documents/manques-moteur.md` : supprimer les lignes ajoutées entre-temps que ce plan traite (aucune à la planification).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Corps rigides, *lift speed*, masses, pentes, catégories de collision, interpolation du rendu : `later.md`, « Physique 2D : corps rigides et suites ».
- Anticipation, verrou vertical, zones et transitions de caméra : `later.md`, « Caméra 2D : suites ».
- Traduction française des trois pages : en lot avant la version (`docs/manuel.md`, `later.md` « Pages du manuel des systèmes existants »).
- Constructeur public d'une `Camera2D` sans fenêtre (rendu hors écran) : non ; le kit suffit aux tests.

## Questions restantes
- Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 4 (aide du kit, logique du niveau, invariants par tick, scène fusionnée) : **Claude Opus 5.5, effort high** — conception d'un niveau testable et d'invariants exacts au pixel, gros fichiers à fusionner.
- Discussion A, étapes 5 à 7 (exemple, pages, docs) : **Claude Opus 5.5, effort medium** — rédaction exacte du manuel contre l'API, sans conception nouvelle.
- Discussion B (`/pr-ml`) : **Claude Opus 5.5, effort high** — gros diff (scène, kit, manuel) à relire au regard du plan.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/caisses-et-manuel-physique.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/caisses-et-manuel-physique`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`PhysicsCratesScene` : regarder le scénario rejoué dans la fenêtre « Physics crates » agrandie, aucun écart ni tremblement de la pile, de la caisse poussée et de la caisse portée ; R relance ; reprendre la main aux flèches ; éditer la salle à la souris ; Tab entre les cibles, X, G ; fenêtre redimensionnée (bandes, facteur entier) ; relecture des trois pages par `python tools/manual.py serve`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/caisses-et-manuel-physique`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan

### Fait
1. **Kit** : `TestCameras.camera2D(largeur, hauteur, mode)` (pont `KitWindowAccess.detached` dans `main`, sans réflexion) ; `TestCamerasTest` (taille vue 30 × 16,875 à PPU 16, arrondi `AUTO` en `INTEGER` seulement, vue arrondie au pixel le plus proche, caméra qui suit collée à sa cible, taille vide refusée) ; `KitApiTest` à jour.
2. **Niveau sans GL** (`demo/.../scenes/physicscrates/`) : `CratesLevel`, `CratesInput`, `CratesScript` (commandes par pas du monde, phases nommées), `CratesCamera` (caméra qui suit bornée à la salle de sa cible, cinq cibles). `CratesLevelTest` : dix tests, chaque règle à chaque tick de sa phase (piles des deux plateformes, pile poussée au pixel et joueur à 4 px par tick, caisse du haut seule qui tombe du bord, traversable, recul, caisse portée au pixel, caméra, presse, déterminisme, aucune allocation par tick).
3. **`PhysicsCratesScene`** : fenêtre « Physics crates » 480 × 270 `INTEGER`, script rejoué au lancement (phase affichée), R relance, une commande du joueur ou une édition rend la main, bac à sable avec tous les extras des deux scènes supprimées. `ArcadePhysics2D` et `FollowCamera2D` supprimées, `DemoScenes` à jour.
4. **Défauts révélés** : aucun. Tous les invariants ont tenu dès le premier passage du script ; le moteur n'a pas changé.
5. **Exemple `Platformer`** (régions `display`, `controls`, `world`, `player`, `camera`, `crate`, `platform`, `follow`, `update`, `unload`), `PlatformerTest` (GL) et `PlatformerCameraTest` (sans GL, région `test`).
6. **Pages** : `guides/pixel-perfect-display.md`, `guides/arcade-physics.md`, `guides/follow-camera.md`, dans `NAV` et l'index des guides.
7. **Documents** : `current.md` vidé (en-tête seul), `later.md` (feuille de route, traduction des trois guides, bug de la Javadoc périmée), `architecture.md`, `debug-tools.md`, `CLAUDE.md` ; note dans `todo-jeu.md` d'Historia (non commitée dans son dépôt) ; `manques-moteur.md` d'Historia vide, rien à retirer.

### Écarts au plan
- **Caméra de la scène** : la logique des cibles et des salles est dans `CratesCamera` (sans GL) plutôt que dans la scène, pour que le test suive exactement comme la scène ; R reconstruit le niveau et garde la caméra (`setLevel`).
- **Port** : un corps porté (caisse ou pierre) sort du monde et est replacé au pixel sur le porteur après chaque pas (`placeCarried`), centré au-dessus de la tête.
- **Règle « jamais en recul » de la caméra** vérifiée pendant la course portée seulement (phase `carry`) ; à la phase `pick up` le joueur est immobile et la caméra finit de rattraper la marche (recul normal), à la phase `stop` le recul est monotone puis la caisse est immobile pendant plus d'une demi-seconde.
- **Exemple** : actions du joueur déclarées par un petit plugin (`Controls`, région `controls`) ; la configuration ne donne pas `setStartScene` (le test lance la scène lui-même, la page le dit).
- **`test-your-game.md`** : inchangée, la page n'a pas de liste des outils du kit (règle du plan).
- **Javadoc périmée** : la première `python tools/manual.py build` a lu la Javadoc du 8 décembre (liens vers `FollowCamera2DComponent` refusés) sans erreur de Maven ; un `javadoc:javadoc` seul l'a régénérée, non reproduit ensuite. Noté dans `later.md`, « Bugs relevés en passant ».

### Vérifié
- `mvn -o -q test` (tous les modules, GL compris) ; `CratesLevelTest` détecte un retard (mutation : caisse placée avant le pas → échecs du port et de la caméra), puis code rendu.
- Test de fumée `DemoScenesSmokeGLTest` avec la nouvelle scène (aucun cas particulier dans `SmokeCases`).
- En jeu : `scenario.py "scene PhysicsCratesScene" … "?physics bodies" "?camera follow" "problems"` (0 erreur, 0 avertissement, caméra `follow` arrondie) ; `leakcheck PhysicsCratesScene` (aucune fuite) ; R (17 corps, nom du monde sans `#2`, `stepCount` 6) ; gauche tenue après R : le joueur reste contre le mur alors que le script courait à droite (main rendue).
- `python tools/manual.py build` (deux langues, liens `[[api:…]]` vérifiés), `python -m unittest discover -s tools/tests` (146 tests).

### À vérifier à la main
- `PhysicsCratesScene` : regarder le scénario rejoué dans la fenêtre « Physics crates » agrandie (aucun écart ni tremblement de la pile, de la caisse poussée et de la caisse portée) ; R relance ; reprendre la main aux flèches ; éditer la salle à la souris (clic, clic droit, Maj, C, P) ; Tab entre les cibles, X, G ; fenêtre redimensionnée (bandes, facteur entier).
- Relecture des trois pages : `python tools/manual.py serve`.
