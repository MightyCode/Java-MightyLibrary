# Rendu entre deux ticks (interpolation) et animation lue à l'envers

**Statut : validé.** Deux manques relevés par Historia (`historia-vision-stone/docs/manques-moteur.md`, 2026-12-16 et 2026-12-17), sur une seule branche.

Décisions prises :
- un seul plan, une seule branche pour les deux manques (l'animation à l'envers est une étape à part, fusionnable seule) ; hors de `current.md` (qui reste vide : le point en tête de `later.md`, l'import Tiled, est à discuter à part) ;
- interpolation entre les deux derniers états, fraction tirée de **l'horloge du monde** (modèle de Bevy, `overstep_fraction`) : fluide aussi au ralenti, figée en pause et en gel ;
- **active par défaut** (modèle de Godot) : un réglage par moteur (`EngineConfig`) et un tweak de debug ; coupable par entité ; un renderer posé à la main n'interpole pas ;
- **dessin seulement** : la logique (collisions, scripts, tests, requêtes) garde les positions exactes du tick ; rien de nouveau pour Lua ;
- **arrondi au pixel par le moteur**, règle de la caméra : `SpriteComponent` et `AnimationComponent` arrondissent la position interpolée au pixel de leur caméra quand elle arrondit déjà (`EPixelSnap`) ; un jeu qui dessine lui-même lit la position dessinée et arrondit comme il veut ;
- **caméra qui suit interpolée par l'écart à sa cible** : centre dessiné = position dessinée de la cible + écart (centre − cible) interpolé, puis bornes ;
- **FPS = fréquence de l'écran** : une valeur spéciale de `setFps` (cadence = fréquence de l'écran de la fenêtre principale, relue quand elle change d'écran, avec ou sans vsync) ;
- **vitesse négative d'une animation comme Godot** : recule depuis la frame et le temps courants, bouclage vers la dernière frame, fin sur la première frame avec `onAnimationEnd`, événements des frames entrées dans l'ordre du recul ;
- démo : `JavaPlatformer2D`.

## Pour démarrer
- Lire : `docs/architecture/temps.md`, `boucle.md`, `physique-arcade.md`, `entites.md`, `camera-2d.md` (« Arrondi au pixel », « Caméra 2D qui suit »), `animations.md` ; `docs/limites.md`, sections « Temps », « Physique arcade », « Caméra 2D », « Animations » ; `docs/decisions.md`, « Horloges : réelle, du jeu, filles » ; `docs/debug-tools.md`, `tweak`.
- Branche de sujet depuis `dev` : `feature/render-interpolation`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Boucle** (`mightylib/.../main/EngineLoop.java`, ≈ l. 251-282) : à chaque tour, le tick dû (`now - lastTick >= tickTime`), sinon la frame due ; ticks en retard abandonnés, sans rattrapage. `MainLoop.frame(engine, deadline)` (l. 109) ; cadence des frames `NANO_IN_SECOND / config.getFps()` (`MainLoop` l. 118 et 180). `EngineConfig.setFps(int)`/`setTps(int)` (l. 192-200) sans contrôle de valeur. `DisplaySettings` a déjà un `refreshRate` (plein écran) et la vsync (`GLContext.setVsync` → `glfwSwapInterval`).
- **Temps** (`main/utils/GameTime`, `Clock`, `IClock`) : horloges réelle et du jeu avancées au début de chaque tick ; `sinceLastTick()` lu à la source **maintenant** (varie pendant une frame) ; horloges filles (`Clock.child()`) ; `IClock` peut être fournie par un jeu (replay, réseau).
- **Physique arcade** (`physics/arcade/ArcadeWorld2D`) : `stepsDue()` (≈ l. 480-505) ajoute `clock.delta()` à `accumulated` et coupe en pas fixes `fixedDeltaTime()`, **un quart de pas en avance** (`STEP_TOLERANCE`) : `accumulated` peut être négatif après la coupe ; `step(seconds)` (l. 514) fait un pas, appelable par le jeu. `ArcadeBody` : position au pixel entier + reste ; `setPosition` est documenté comme une téléportation (l. 184-188), `moveTo` déplace un cinématique au pas suivant.
- **Entités** (`entities/`) : `ArcadeBodyComponent.copyBox()` (l. 133-137) recopie la boîte du corps dans l'entité par `Entity.setPosition` **à chaque tick** (donc `Entity.setPosition` n'est pas une téléportation) ; porté (`attachTo`) placé à la fin de l'`update` du porteur ; `SpriteComponent` (l. 131) et `AnimationComponent` (l. 188, 209, 263-268) placent leur renderer à `entity.x() + offset`.
- **Caméra** (`scenes/camera/`) : `FollowCamera2DComponent` travaille dans `postUpdate` par `GameTime.FixedDeltaTime()` (pipeline décalage → zone morte → bornes → lissage → arrondi de l'écart → tremblement → `setViewCenter`) ; `ICameraTarget2D.position(out)` seule méthode ; `Camera2D.writeView` arrondit la translation au pas 1 / (PPU × zoom) ; chaque vue appelle `getView()` sur ses caméras avant son `display`. `Scene` : `update`, `postUpdate`, `display` ; `IUpdatable` (`update`, `postUpdate`, `unload`), `IUpdatableDisplayable`.
- **Animation** (`resources/animation/Animation.java`) : `setAnimationSpeed` (l. 323) refuse une vitesse < 0 ; `advance(clip, secondes, events)` (l. 227) n'avance que vers l'avant (`elapsedTime` dans la frame, `step`, `turn`, `turnFrame(step)` qui applique le sens du clip) ; `setProgress(p, events)` n'envoie jamais d'événement en reculant ; vitesse aussi dans `Animator` (l. 118, 278-298) et `AnimationStateMachine` (l. 180, champ `speed` d'un état, l. 258).
- **Historia** : `Main.RATE = 165` (TPS et FPS) ; `RoomPlay` (`ArcadeWorld2D`, `EntityWorld`, `FollowCamera2DComponent` sur une cible à lui : `CameraLeash`, centre de la Pierre au pixel tiré vers le joueur) ; `PlayerSprite` dessine le joueur lui-même (`Animation2DRenderer`, `drawPosition` arrondie par le jeu) ; contournement de l'animation : `PlayerAnimation.backwardsProgress` (vitesse 0, `setProgress` reculé à chaque tick).
- Autres moteurs : Godot (réglage du projet, tout le dessin interpolé, `reset_physics_interpolation()` après une téléportation, avertit qu'un transform modifié hors du tick fait trembler, conseille 10 ticks/s pour voir les défauts) ; Bevy (`Time<Fixed>::overstep_fraction`, `bevy_transform_interpolation` : début et fin de chaque pas) ; Unity (interpolation par `Rigidbody`, coupée par défaut ; vitesse d'animation négative = à l'envers, transitions à « exit time » cassées en négatif).
- Tests existants : `GameTimeTest`, `ClockTest`, `EngineLoopTest`, `ArcadeWorld2DTest`, `ArcadeWorldClockTest`, `ArcadeKinematicTest`, `ArcadeAttachAndOneWayTest`, `EntityWorldTest`, `EntityWorldClockTest`, `EntityAttachTest`, `EntityBodyComponentTest`, `FollowCamera2DComponentTest`, `AnimationTest`, `AnimationPlaybackTest`, `AnimatorTest`, `AnimationStateMachineTest` ; kit : `Animation2DBatchGLTest`, `EntityDrawGLTest`.

## Décisions
- **Deux états, dessin d'un tick en retard** : on dessine entre l'état précédent et l'état courant (pas d'extrapolation : elle fait dépasser dans les murs). Prix : un tick de retard à l'affichage (≈ 16 ms à 60 ticks/s).
- **Une fraction figée par frame** : au début de chaque frame, `GameTime` retient le temps réel écoulé depuis le dernier tick ; toutes les lectures de la frame utilisent cette valeur (cohérence entre objets). Hors d'une frame (pendant un tick, sans fenêtre, kit sans frame) : 0 de temps écoulé (état courant).
- **Temps écoulé par horloge** : `IClock` reçoit une méthode par défaut (nom à trancher, voir « Questions restantes » ; ici `sinceAdvance()`) = secondes du jeu de cette horloge écoulées entre sa dernière avance et la frame dessinée : temps réel retenu × échelle effective (échelles des mères comprises), 0 en pause, en gel ou hors frame ; défaut de l'interface = 0 (une horloge de jeu sans support dessine l'état courant).
- **Fraction d'un monde de physique** = `(accumulated + clock.sinceAdvance()) / pas`, bornée à [0, 1] ; à vérifier par un test l'effet de l'avance d'un quart de pas (`STEP_TOLERANCE`) : si la fraction tombe sous 0 juste après un pas pris en avance, corriger le calcul (ajouter la tolérance) plutôt que de la borner en silence.
- **Fraction d'un monde d'entités** (entités sans corps) = `sinceAdvance() / delta()` de son horloge, 1 si `delta() == 0`, bornée à [0, 1].
- **Ce qui interpole** : les corps arcade (acteurs et cinématiques : passager et plateforme avec la même fraction), les entités (par leur corps s'il y en a un, par leur porteur si elles sont portées, sinon par leur propre état précédent), la caméra qui suit. **Ce qui n'interpole pas** : renderers posés à la main, `Tweening`, rotation et échelle, images des animations (voulu en pixel art), 3D.
- **Téléportation = remise à zéro** (état précédent = courant) : `ArcadeBody.setPosition`, corps ajouté à un monde, entité ajoutée à un monde (`spawnMap`, `spawn`), `FollowCamera2DComponent.snapToTarget`, changement de cible de la caméra ; `Entity.resetInterpolation()` public pour le reste (salle refaite, réapparition) ; `Entity.setPosition` interpole (il est appelé à chaque tick par `ArcadeBodyComponent`).
- **Réglage** : `EngineConfig.setInterpolation(boolean)`, vrai par défaut ; tweak `mightylib:render.interpolation` (DEV) qui le coupe en jeu pour comparer ; `Entity.setInterpolated(false)` coupe une entité. Coupée : la position dessinée est la position du tick.
- **Lecture de la position dessinée** (pour un jeu qui dessine lui-même) : `ArcadeBody.drawPosition(Vector2f out)` (unités), `Entity.drawPosition(Vector2f out)` ; sans allocation ; appelées sur le thread du moteur, valables pendant la frame.
- **Arrondi** : `SpriteComponent`/`AnimationComponent` arrondissent la position dessinée au pas 1 / (PPU × zoom) de leur caméra quand `isPixelSnapped()` ; arrondi **après** l'interpolation, jamais avant.
- **Debug** : `debugDraw` des corps et des entités à la position dessinée (comme Godot en 2D : les boîtes restent sur les sprites).
- **Caméra** : `ICameraTarget2D` reçoit `drawPosition(out)` (par défaut = `position(out)`) ; le Follow garde, par tick, son centre montré C et la position de la cible P (tick) ; à chaque frame, centre dessiné = `cible.drawPosition + lerp(Cprec − Pprec, C − P, fraction du tick)`, gardé dans les bornes, puis le tremblement. Collée, la caméra suit exactement la cible dessinée (aucun tremblement relatif d'un pixel). La fraction du tick (temps réel retenu / durée d'un tick, bornée) parce que le Follow avance en `FixedDeltaTime` à chaque tick (`limites.md`, « Temps »).
- **Ce que la caméra dessinée change** : la matrice de vue, le culling, `worldToScreen`/`screenToWorld` (le joueur clique sur ce qu'il voit) suivent le centre dessiné ; la position logique (`getCamPosRef`, zone active des entités `followCamera`) reste celle du tick.
- **FPS = écran** : constante `EngineConfig.SCREEN_RATE` (valeur 0) pour `setFps` ; cadence = fréquence de l'écran de la fenêtre principale (`glfwGetVideoMode` de l'écran qui contient la fenêtre), relue quand la fenêtre change d'écran ou que l'écran change de mode ; sans fenêtre : les TPS. Une valeur < 0 de `setFps`/`setTps` refusée (`IllegalArgumentException`), `setTps(0)` aussi.
- **Animation à l'envers** : `setAnimationSpeed` accepte une vitesse négative (refuse NaN et l'infini) ; recul depuis la frame et le temps courants ; clip qui boucle : de la première frame à la dernière ; clip qui finit : arrêt au début de la première frame (`isAnimationFinished`, `onAnimationEnd`) ; événements de chaque frame **entrée** en reculant, dans l'ordre du recul ; aller-retour : le recul parcourt la séquence (`turnFrame`) en sens inverse ; repasser en positif reprend depuis le point courant ; un clip fini relancé dans l'autre sens repart (plus « fini »). Même règle pour `Animator.setSpeed` et la vitesse d'un état de `AnimationStateMachine`. `setProgress(p, events)` inchangé.

## Étapes (un commit chacune)
1. **Ce plan**, tel quel.
2. **Animation à l'envers** (`resources/animation/Animation.java`, `Animator`, `AnimationStateMachine`, Javadoc) : `advance` dans les deux sens (ou un `retreat` à part), compteurs `step`/`turn` qui reculent, fin au début, événements en reculant. Tests (`AnimationPlaybackTest` ou `AnimationTest`) : recul depuis le milieu d'une frame, bouclage arrière, fin et `onAnimationEnd` au début d'un clip qui finit, événements dans l'ordre du recul, aller-retour à l'envers, retour au positif, NaN et infini refusés, aucune allocation par `update` (`Allocations`). Étape fusionnable seule.
3. **Temps de la frame** (`GameTime`, `Clock`, `IClock`, `MainLoop.frame`, `EngineConfig`) : temps réel retenu au début de la frame, `IClock.sinceAdvance()` (défaut 0, filles, pause, gel, échelle), fraction du tick (`GameTime.tickFraction()` ou nom voisin), `EngineConfig.setInterpolation`, tweak `mightylib:render.interpolation`. Tests (`GameTimeTest`, `ClockTest`, source manuelle du kit) : 0 hors frame, échelle 0,5, pause, gel, fille, bornes.
4. **FPS = fréquence de l'écran** (`EngineConfig`, `MainLoop`, `EngineLoop`, `Context`/fenêtre principale) : `SCREEN_RATE`, lecture de la fréquence, relecture au changement d'écran ; valeurs invalides refusées. Tests (`EngineLoopTest` avec une fréquence injectée, `EngineConfig`) ; vérifier en jeu (`?gl summary` ou la commande qui donne les FPS : la cadence suit l'écran). Étape fusionnable seule.
5. **Corps arcade** (`ArcadeBody`, `ArcadeWorld2D`, debug) : état précédent (pixels) pris au début de chaque pas, fraction du monde, `drawPosition(out)`, remise à zéro (`setPosition`, ajout au monde), `debugDraw` à la position dessinée. Tests (`ArcadeInterpolationTest`, nouveau) : à mi-chemin d'un pas, au ralenti 0,5 (un pas tous les deux ticks, fraction continue), pause figée, téléportation sans traînée, plateforme et passager à la même fraction, réglage coupé = position du tick, fraction jamais < 0 après un pas pris en avance, sans allocation.
6. **Entités** (`Entity`, `EntityWorld`, `ArcadeBodyComponent`, `SpriteComponent`, `AnimationComponent`, debug des entités) : état précédent pris au début de chaque passe, `drawPosition(out)` (corps, porteur, sinon propre état), `resetInterpolation()`, `setInterpolated`, remise à zéro à l'ajout, arrondi au pixel de la caméra. Tests (`EntityInterpolationTest`, nouveau, sans GL) : entité sans corps, avec corps, portée (suit le porteur dessiné), ajoutée = sans traînée, coupée ; kit (`EntityDrawGLTest`) : position du renderer arrondie sous une caméra qui arrondit.
7. **Caméra qui suit** (`FollowCamera2DComponent`, `ICameraTarget2D`, `Camera2D`, accroche par frame : voir « Questions restantes ») : écart interpolé, bornes, tremblement, centre dessiné séparé de la position logique, `snapToTarget` et nouvelle cible = remise à zéro. Tests (`FollowCamera2DComponentTest`) : collée = exactement la cible dessinée, lissée = écart interpolé, bornes respectées entre deux ticks, `snapToTarget` sans traînée, position logique inchangée.
8. **Démo** (`JavaPlatformer2D`, son aide `DemoHelp`) : la touche ou la commande qui coupe l'interpolation (le tweak), un ralenti (0,25) si la scène n'en a pas ; aide F1 à jour. Vérification en jeu (`scenario.py "scene JavaPlatformer2D" wait-loaded "tweak mightylib:render.interpolation false" …` puis `true`, au ralenti) ; `leakcheck JavaPlatformer2D`.
9. **Documents et Historia** (liste ci-dessous) ; suite complète (`mvn -o -q test`), `scenario.py`, `manual.py build`, `python tools/install.py` (le jeu doit voir l'ajout).

## Démo
- `JavaPlatformer2D` (groupe des entités, jeu échantillon le plus proche d'Historia : corps, entités, caméra qui suit, caisses portées, plateformes) : comparaison avec et sans interpolation au ralenti ; pas de nouvelle scène, pas de nouvelle zone (la scène est un jeu échantillon, sans zones : vérifier dans `DemoScenes`).
- Manuel : si une page anglaise décrit la boucle, le temps ou la physique arcade, y ajouter un paragraphe (interpolation active par défaut, téléportation, `drawPosition`) et sa traduction ; pas de nouvel exemple.

## Documents à mettre à jour à la fin
- `architecture/temps.md` (temps de la frame, `sinceAdvance`, fraction du tick), `boucle.md` (FPS = écran, temps retenu au début de la frame), `demarrage.md` (`EngineConfig.setInterpolation`, `SCREEN_RATE`), `physique-arcade.md` (état précédent, fraction, `drawPosition`, téléportation), `entites.md` (dessin interpolé, porté, `resetInterpolation`), `camera-2d.md` (écart interpolé, centre dessiné et position logique), `animations.md` (vitesse négative).
- `debug-tools.md` : tweak `mightylib:render.interpolation`, conseil de vérification (ralenti, ou peu de ticks par seconde dans un jeu).
- `decisions.md` : section du temps ou de la physique, « Rendu interpolé entre deux états, fraction de l'horloge du monde, actif par défaut » (pourquoi : Godot/Bevy, ralenti fluide, extrapolation écartée, caméra par l'écart à sa cible).
- `limites.md` : retirer la puce « rendu entre deux ticks (interpolation) » de « Physique arcade » ; ajouter ce que le point laisse (rotation et échelle non interpolées, renderers posés à la main et `Tweening` non interpolés, caméra en fraction du tick tant qu'elle n'a pas d'horloge, entités dessinées par un script Lua dans `draw` sans position dessinée, une `IClock` de jeu sans `sinceAdvance` dessine l'état courant).
- `docs/tests.md` : lignes des nouveaux tests (`ArcadeInterpolationTest`, `EntityInterpolationTest`, ajouts de `FollowCamera2DComponentTest`, `GameTimeTest`, `ClockTest`, `EngineLoopTest`, tests de l'animation à l'envers).
- `current.md`, `later.md` : rien (hors du point en cours).
- Historia (seules écritures du moteur dans le dépôt du jeu) : supprimer les deux puces de `docs/manques-moteur.md` ; dans `docs/notes-moteur.md`, section du sujet, marqué « (moteur, branche `feature/render-interpolation`) » : passer à `setTps(60)` et `setFps(EngineConfig.SCREEN_RATE)` (`Main.RATE`, tests en ticks : `RoomPlayTest`), `PlayerSprite` dessine à `body.drawPosition` (ou celle de l'entité), `CameraLeash` donne une `drawPosition` faite des positions dessinées, appeler la remise à zéro au changement de salle s'il ne passe pas par `setPosition`/`snapToTarget`, remplacer `PlayerAnimation.backwardsProgress` par une vitesse négative.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Extrapolation, interpolation de la rotation et de l'échelle, des renderers posés à la main et de `Tweening` : `limites.md` (section de leur système).
- Position dessinée lisible par Lua : `limites.md`, « Scripts ».
- Caméras branchées sur une horloge (`limites.md`, « Temps ») : inchangé.
- Changement des TPS en cours de jeu (le pas fixe est fixé au setup) : non demandé.
- 3D : rien.

## Questions tranchées
- Accroche par frame de la caméra : une interface d'accroche sur `Camera2D` (le Follow s'y enregistre, la vue l'appelle avant `getView()` : toute vue qui dessine la caméra la met à jour, scène ou `WindowView`).
- Nom : `IClock.sinceAdvance()`.

## Modèles recommandés
- Discussion A : étapes 3, 5, 6 et 7 → Opus 5.5, effort high (modèle durable du temps et cohérence corps, entités, caméra) ; étapes 2 et 4 → Opus 5.5, effort medium (logique délimitée) ; étapes 8 et 9 → Sonnet 5.5, effort medium (démo, docs).
- Discussion B (`/pr-ml`) : Opus 5.5, effort high (gros diff transversal à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/interpolation-et-animation-inverse.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/render-interpolation`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`JavaPlatformer2D` sur un écran > 60 Hz et au ralenti 0,25, interpolation coupée puis active par le tweak : joueur, caisses portées, plateformes et caméra fluides, aucun tremblement relatif d'un pixel entre joueur et caméra collée ; FPS qui suivent l'écran en déplaçant la fenêtre d'un écran à l'autre ; Historia à 60 ticks avec les FPS de l'écran). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/render-interpolation`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étapes 1 à 9, un commit chacune (branche `feature/render-interpolation`) : animation à l'envers ; temps de la frame (`GameTime.isInterpolating`, `tickFraction`, `IClock.sinceAdvance`, `EngineConfig.setInterpolation`, tweak `mightylib:render.interpolation`) ; FPS = écran (`EngineConfig.SCREEN_RATE`, `Monitors.RefreshRateOfWindow`) ; corps arcade (`drawFraction`, `drawPosition`, `resetInterpolation`) ; entités (`drawPosition`, `resetInterpolation`, `setInterpolated`, arrondi par `Camera2D.snapToPixel`) ; caméra qui suit (`ICamera2DFrameHook`, `Camera2D.prepareFrame`, `setDrawnViewCenter`, `ICameraTarget2D.drawPosition`) ; démo `JavaPlatformer2D` (touches L et I) ; documents, manuel, notes d'Historia.

### Écarts au plan et raisons
- **Fraction d'un monde de physique** : bornée à [0, 1] sans ajouter la tolérance d'un quart de pas. L'ajouter décalerait toute la courbe d'un quart : à vitesse normale le dessin calerait un quart de tick à chaque tick. Juste après un pas pris en avance, la fraction attend donc à 0 la part prise en avance (au plus un quart de pas), jamais dessinée avant l'état d'avant le pas ; testé (`afterAStepTakenEarlyTheFractionIsNeverNegative`) et écrit dans la Javadoc, `physique-arcade.md` et `decisions.md`.
- **État de vitesse négative** : entre par la fin de son clip (dernière frame entrée), sinon un clip qui finit serait fini dès l'entrée (le « point courant » d'un état neuf est son début).
- **Lua** : `animation:setSpeed` et le champ `speed` d'une déclaration acceptent aussi une vitesse négative (même règle que Java).
- **Relecture de la fréquence de l'écran** : chaque seconde (et à la fin du setup), plutôt qu'au déplacement de la fenêtre ; elle couvre aussi le changement de mode de l'écran, sans rappel GLFW pour ce cas.
- **`IClock.sinceAdvance` par défaut 0** : une horloge du jeu qui ne le mesure pas est dessinée à l'état d'avant sa dernière avance (un tick de retard, sans fluidité), pas à l'état courant comme le disait le plan (le défaut 0 ne peut pas donner l'état courant) ; écrit dans `limites.md`.
- **`GameTime.tickFraction()` vaut 1 hors interpolation** (état du tick), `sinceAdvance` 0 hors frame comme prévu.
- **Dessins de debug** : à la position dessinée quand ils sont demandés pendant la frame ; la démo les demande maintenant dans `display` (dans `postUpdate`, ils montrent l'état du tick).
- **Démo** : le niveau avance par `physics.stepsDue()` (un appui de saut attend le pas suivant), pour que le ralenti 0,25 passe par l'horloge.
- **Test de la caméra** : classe à part `FollowCamera2DInterpolationTest` (il faut un moteur nu et une source de temps manuelle, `FollowCamera2DComponentTest` tourne sans moteur).
- Bugs relevés hors sujet, notés dans `limites.md` : le lieu de déclaration du tweak global du moteur (celui du `Main` du jeu) ; la Javadoc pas régénérée par un premier `manual.py build`.

### Vérifié
- Tests du système à chaque étape, puis suite complète `mvn -o -q test` (verte), `python -m unittest discover -s tools/tests` (171 tests), `manual.py build` (après un `javadoc:javadoc` à part, voir le bug relevé), `tools/install.py`.
- En jeu : `scenario.py "scene JavaPlatformer2D" wait-loaded … "tweak set mightylib:render.interpolation false" … "time scale 0.25" … "leakcheck JavaPlatformer2D"` : tweak lu et changé, aucune erreur ni avertissement, aucune fuite.
- Non fait : couverture (`tools/coverage.py`, plancher non relevé).

### À vérifier à la main
- `JavaPlatformer2D` sur un écran > 60 Hz : joueur, caisses portées, plateformes et caméra fluides ; touche I (interpolation coupée puis remise) et L (ralenti 0,25) ; aucun tremblement relatif d'un pixel entre le joueur et la caméra collée ; boîtes de debug (G) sur les sprites.
- FPS qui suivent l'écran (`setFps(EngineConfig.SCREEN_RATE)` dans un jeu) en déplaçant la fenêtre d'un écran à l'autre (titre de la fenêtre en debug : FPS).
- Historia à 60 ticks avec les FPS de l'écran (notes dans `docs/notes-moteur.md` du jeu).
