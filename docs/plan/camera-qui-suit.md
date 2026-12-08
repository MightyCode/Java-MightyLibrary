# Caméra 2D qui suit une cible

**Statut : validé.** Dépend du plan `docs/plan/valeurs-reglables.md` (réalisé et fusionné avant celui-ci).

Décisions prises :
- Composant `FollowCamera2DComponent` (`final`, package `scenes/camera/cameraComponents`, `STABLE`), ajouté par `addUpdatable`, travail fait dans son `postUpdate` (après la physique de l'`update` de la scène : aucun tick de retard).
- Lissage **exponentiel**, réglé par un temps en secondes par axe (0 = collé), indépendant du pas.
- **Zone morte** (rectangle en part de la vue, 0 par défaut) ; **anticipation** (lookahead) laissée à `later.md`.
- **Arrondi de l'écart caméra–cible** au pixel du jeu par le composant : l'objet suivi ne recule jamais d'un pixel à l'écran, à toute vitesse ; à l'arrêt la caméra tombe exactement sur son but.
- **Pas d'interpolation du rendu entre deux ticks** : caméra et objets affichés à l'état du dernier tick ; l'interpolation reste dans `later.md` (elle touche tous les renderers).
- **Bornes** (la salle) : salle plus petite que la vue sur un axe → la caméra se fige au centre de la salle sur cet axe.
- **Tremblement** ajouté après les bornes (peut montrer un peu hors de la salle), sans lissage ni arrondi d'écart ; `Shaking2D` reçoit un `Random` (rejouable) et se lit sans allocation.
- **Centre de la vue dans `Camera2D`** : `getViewCenter(out)`, `setViewCenter(x, y)`, taille visible en unités, `setPos(float, float)` sans allocation.
- **Debug** : la commande `camera` et `DebugInfoCamera2D` montrent le suivi ; `debugDraw(DebugDraw2D)` dessine zone morte, bornes, but et cible ; les réglages (lissage, zone morte, décalage, bornes actives) sont des **valeurs réglables** du système générique (plan `valeurs-reglables.md`), pas des options propres à la commande `camera`.

## Pour démarrer
- Lire : `docs/current.md` (objectif « Caméra 2D qui suit une cible »), `docs/architecture.md` (« Unités de la caméra 2D », « Caméra 2D pilotée », « Boucle », « Cycle de vie d'une scène », « Physique arcade », et la section des valeurs réglables écrite par le plan précédent), `docs/debug-tools.md` (commande `camera`, valeurs réglables), `docs/decisions.md` (philosophie).
- Vérifier que le plan `valeurs-reglables.md` est fusionné dans `dev` (sinon s'arrêter et le dire).
- Branche de sujet depuis `dev` : `feature/camera-qui-suit`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
- `mightylib/.../scenes/camera/Camera2D.java` : `camPos` = coin haut gauche de la vue, en unités ; vue = `scale(zoom) · translate(-camPos) · rotate` (écran = (monde − camPos) × zoom ; la rotation tourne autour de l'origine du monde), taille visible en unités = taille virtuelle / PPU / zoom. Arrondi de la vue dans `writeView` au pas 1 / (PPU × zoom) si `isPixelSnapped()` (`EPixelSnap` : `AUTO` = fenêtre en `INTEGER`) ; la position gardée reste sous-pixel. `setPos(Vector2f)`, `setX`, `setY` (chacun appelle `updateView`), `setZoomLevel` (autour de `zoomReference`, alloue), `setRotation`.
- `scenes/camera/cameraComponents/` : `FreeCamera2DComponent` (modèle à suivre : `IUpdatable`, `update(float secondes)`, setters chaînés, Javadoc d'usage), `MovingCameraComponent`, `DraggingCameraComponent`, `ZoomingCameraComponent`, `DebugInfoCamera2D`.
- `graphics/utils/Shaking2D.java` : décalage tiré de `Math.random()` (non rejouable), `value()` alloue ; seul usage : `demo/.../scenes/GUIWidgetsScene.java`.
- `scenes/Scene.java` : `update()` met à jour les updatables à son `super.update()`, `postUpdate()` après ; une scène qui avance son monde après `super.update()` donnerait un tick de retard à une caméra mise à jour dans `update`.
- `physics/arcade/ArcadeBody` : `x()`, `y()`, `width()`, `height()` en unités, `pixelX()`… ; démo `ArcadePhysics2D` (caméra fixe sur la salle). Dessins de debug : `ArcadeWorld2D.debugDraw(DebugDraw2D)` (modèle).
- Commande `camera` (`CameraGenCom`, `docs/debug-tools.md`) ; tests d'allocation : `Allocations.assertNoAllocationPerOperation` (voir `ArcadeScaleTest`).
- Historia (`C:\Autres\Projet\Historia-Sight-Vision\documents\02-gameplay.md`, « La caméra ») : caméra sur la Pierre où qu'elle soit, lissage ~0,15 s, bornée à la salle, Pierre perdue = caméra qui reste sur place ; écran 480 × 270, PPU 16, agrandissement entier. Cas d'essai seulement, jamais en dur.
- Tests existants de la zone : `Camera2DTest`, `Camera2DPixelSnapTest`, `CameraVersionTest`, `FreeCamera2DComponentTest`, `MovingCameraComponentTest`.

## Décisions
- Cible : interface fonctionnelle publique du package (`ICameraTarget2D`, `void position(Vector2f out)` en unités du monde), sans allocation (`out -> out.set(body.x() + body.width() / 2, body.y() + body.height() / 2)`), plus le raccourci `setTarget(Vector2fc)` ; `null` = la caméra reste sur place. Aucune dépendance de `cameraComponents` vers `physics/arcade`.
- Changement de cible : lissé comme tout mouvement ; `snapToTarget()` saute sans lissage (changement de salle, réapparition, premier tick).
- Pipeline par tick : point de la cible + décalage → zone morte → lissage exponentiel (`écart × exp(-dt / τ)`, τ = temps réglé / ln 10 : le temps réglé comble 90 % de l'écart) → bornes (centre de la salle si plus petite que la vue) → arrondi de l'écart au pas 1 / (PPU × zoom) quand `isPixelSnapped()` (écart < ½ pixel = 0 : la caméra est exactement sur son but) → tremblement → `setViewCenter`.
- Temps : `GameTime.FixedDeltaTime()` par défaut (la caméra avance au rythme du monde qu'elle suit, rejouable) ; `follow(float secondes)` public pour un appel explicite ; `update()` ne fait rien.
- Rotation de la caméra : ignorée par le suivi et les bornes (documenté).
- Aucune allocation par tick.

## Étapes
1. **Centre de la vue dans `Camera2D`** : `getViewCenter(Vector2f out)`, `setViewCenter(float, float)`, `getViewWidth()`/`getViewHeight()` (unités, selon PPU et zoom), `setPos(float, float)` (un seul `updateView`). Tests dans `Camera2DTest` (zoom, PPU 16, références de zoom). Fusionnable seule.
2. **`Shaking2D` rejouable** : constructeur avec `Random` (l'ancien garde un `new Random()`), `value(Vector2f out)` sans allocation à la place de `value()`, `GUIWidgetsScene` adaptée. Test `Shaking2DTest` (même graine = mêmes décalages, amplitude bornée par le tweening, fin). Fusionnable seule.
3. **`FollowCamera2DComponent` : cible, décalage, zone morte, lissage** : `ICameraTarget2D`, `setTarget`, `setOffset`, `setDeadZone(largeur, hauteur)` (parts de la vue), `setSmoothing(secondes)`/`setSmoothing(x, y)`, `snapToTarget()`, `follow(secondes)` dans `postUpdate`. Tests `FollowCamera2DComponentTest` (sans GL) : un pas de 2 dt = deux pas de dt, 90 % de l'écart au temps réglé, 0 = collé, zone morte (aucun mouvement dedans, bord suivi dehors), cible `null` = immobile, changement de cible lissé, `snapToTarget`, aucune allocation par tick.
4. **Bornes, arrondi de l'écart, tremblement** : `setBounds(minX, minY, maxX, maxY)`/`clearBounds()`, `setShake(Shaking2D)` ou décalage ajouté. Tests : bornes aux quatre bords, salle plus petite = centre, zoom et PPU 16 ; arrondi : cible aux positions entières à 2,5 px par tick (2, 3, 2, 3…) → position à l'écran de la cible jamais en recul, vue toujours au pas du pixel, à l'arrêt exactement sur le but ; `OFF` = aucun arrondi ; tremblement après les bornes, rejoué à l'identique avec une graine.
5. **Valeurs réglables du composant** : lissage, zone morte, décalage, bornes actives déclarés par le système de `valeurs-reglables.md` (identifiant du propriétaire, niveau `DEV`) ; test qu'un changement par la commande des réglables est pris au tick suivant.
6. **Debug** : `DebugInfoCamera2D` et la commande `camera` montrent le suivi (cible, but, écart, zone morte, bornes, lissage) ; `debugDraw(DebugDraw2D)` (zone morte, bornes, but, cible). Tests : texte de `DebugInfoCamera2DTest`, données de la commande (`CameraGenCom`), dessins comptés comme `ArcadeDebugDrawTest`.
7. **Démo** (voir ci-dessous), test de fumée.
8. **Docs** (voir ci-dessous).

## Démo
Nouvelle scène `FollowCamera2D` dans `DemoScenes` (avec sa description) : une salle plus grande que l'écran (monde arcade, PPU 16, 480 × 270 en `INTEGER`), plusieurs cibles : une caisse sur une plateforme mouvante horizontale et verticale, une caisse qui tombe et rebondit, un acteur rapide (15 tuiles/s) piloté au clavier ; une touche change de cible, une touche lance un tremblement, une touche affiche le dessin de debug ; une petite salle voisine montre le centrage. Exception de `DemoCamera.free` (la caméra suit la cible, comme `ArcadePhysics2D`) : ajouter la scène à la liste des exceptions de `CLAUDE.md` et d'`architecture.md`. Vérifications en jeu : `?camera`, `input key hold …`, réglages changés par la commande des réglables.

## Documents à mettre à jour à la fin
- `architecture.md` : « Caméra 2D qui suit » (au présent : pipeline, phase `postUpdate`, arrondi de l'écart, bornes, tremblement, centre de la vue de `Camera2D`) ; exceptions de « Caméra 2D pilotée ».
- `debug-tools.md` : commande `camera` (suivi), dessin de debug, réglables de la caméra.
- `later.md` : section « Caméra 2D : suites » (anticipation, verrou vertical jusqu'à l'atterrissage, zones de caméra par salle venues de Tiled, transitions entre salles) ; ligne de l'interpolation entre deux ticks (« Physique arcade : suites ») réécrite avec la décision : pas maintenant, état du dernier tick, à reprendre si un jeu vise plus de 60 Hz fluides.
- `current.md` : supprimer l'objectif « Caméra 2D qui suit une cible ».
- `CLAUDE.md` : tests couverts (`FollowCamera2DComponentTest`, `Shaking2DTest`, compléments de `Camera2DTest`), exception de la règle de la caméra pilotée.
- Manuel : la page de la caméra qui suit fait partie de l'objectif « Manuel » de `current.md` (pas ici).
- Supprimer ce plan.

## Hors périmètre
- Anticipation (lookahead), verrou vertical, zones de caméra Tiled, transitions : `later.md`, « Caméra 2D : suites » (créée à la fin).
- Interpolation du rendu entre deux ticks : `later.md`, « Physique arcade : suites ».
- Fenêtre de GUI des réglables : plan `valeurs-reglables.md` et `later.md`.
- Page du manuel : objectif « Manuel » de `current.md`.

## Questions restantes
- Aucune (le nom `ICameraTarget2D` peut être revu au début si le plan des réglables a fixé une convention de nommage proche).

## Modèles recommandés
- Discussion A, étapes 1–2 : Claude Sonnet 5.5, effort `medium` (ajouts simples et testés).
- Discussion A, étapes 3–6 : Claude Opus 5.5, effort `high` (lissage, arrondi de l'écart et bornes : logique délicate, API durable).
- Discussion A, étapes 7–8 : Claude Sonnet 5.5, effort `medium` (scène de démo, docs).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (relire la logique de suivi et d'arrondi au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/camera-qui-suit.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/camera-qui-suit`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `FollowCamera2D` : la cible suivie ne tremble pas d'un pixel en `INTEGER`, changement de cible, salle plus petite centrée, tremblement, réglages changés en jeu). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/camera-qui-suit`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan » : scène `FollowCamera2D` (cible sans tremblement en `INTEGER`, changement de cible, petite salle centrée, tremblement, réglages en jeu).

## Bilan
### Fait
Étapes 1 à 8, un commit chacune : centre de la vue de `Camera2D`, `Shaking2D` rejouable, `FollowCamera2DComponent` (cible, décalage, zone morte, lissage ; bornes, arrondi de l'écart, tremblement ; réglables ; debug), scène `FollowCamera2D`, docs (`architecture.md`, `debug-tools.md`, `later.md` « Caméra 2D : suites » et ligne de l'interpolation, `current.md`, `CLAUDE.md`). Todo du jeu : `Historia-Sight-Vision/documents/todo-jeu.md`, « Caméra qui suit ».

### Écarts au plan et raisons
- **Arrondi de l'écart avec hystérésis** : l'écart arrondi seul fait encore trembler une cible aux pixels entiers qui avance de 2 puis 3 pixels (l'écart exact oscille d'environ 0,4 pixel du monde autour d'un demi-pixel). L'écart montré ne revient donc pas contre le mouvement du but tant que l'écart exact reste à moins d'un pixel du monde (au moins un pixel d'écran) de lui. Le test `theRoundedGapNeverMovesTheTargetBack` échoue sans cette règle (vérifié en la coupant), aux zooms 1 et 3.
- **Bornes** appliquées au but, au centre lissé et au centre montré : la salle n'est jamais dépassée hors tremblement ; des bornes changées alors que la caméra est dehors la font sauter (d'où `snapToTarget` au changement de salle, documenté).
- **Cible `null`** : la caméra reste où elle est montrée, et la cible suivante part de là.
- **Réglables** : groupe `follow_camera` de valeurs `Vector2Tweak` (sans bornes) ; les valeurs lues sont ramenées dans leurs plages (lissage ≥ 0, zone morte de 0 à 1). `isBounded()` = bornes données et réglable `bounds` vrai.
- **Commande `camera`** : le composant d'une caméra est trouvé par un registre interne faible (`scenes/camera/cameraComponents/internal/CameraFollowers`, nouveau package `INTERNAL`), retiré à l'`unload`. Premier test de la commande : `CameraGenComTest` (objet `follow`).
- **Dessin de debug** : `setDebugDrawEnabled` + `debugDraw(DebugDraw2D)` appelé par la scène après le suivi (comme `ArcadeWorld2D`) ; pas d'interrupteur par commande.
- **Ajouts non prévus, pour « aucune allocation »** : `Camera2D.writeView` tourne par `rotateZ` (il allouait un `Vector3f` à chaque `updateView`), `Camera2D.getZoomLevelX/Y()`, `Vector2fTweening.value(out)`.
- **Démo** : la vue 480 × 270 en `INTEGER` est une seconde fenêtre « Follow camera » (comme `PixelPerfect2D` : la fenêtre principale ne change pas de taille virtuelle), sa caméra inscrite dans la scène sous le nom `follow` pour la commande `camera`. Deux plateformes (horizontale, verticale) portent chacune une caisse ; la caisse qui tombe repart du plafond toutes les 4 s.

### Vérifié
- `mvn -o -q test` complet vert ; `python tools/manual.py build` sans avertissement.
- En jeu (`scenario.py`) : `?camera follow` en suivant le joueur (écart arrondi de 14 px pendant la course, bornes de la grande salle), Tab vers une caisse, `tweak set follow_camera.smoothing 0 0` pris au tick suivant, X = `shaking` vrai, joueur passé dans la petite salle = caméra au centre (89, 28) ; `leakcheck FollowCamera2D` sans fuite ; 0 ERROR, 0 WARNING. `GUIWidgetsScene` : Entrée (tremblement) sans problème.
- Plancher de couverture non relevé (86 %, arrondi à l'unité : non mesuré par `coverage.py`).

### À vérifier à la main (scène `FollowCamera2D`, fenêtre « Follow camera »)
- Flèches / WASD tenues : le joueur ne tremble pas d'un pixel à l'écran pendant la course (`INTEGER`, aussi en agrandissant la fenêtre) ; la caméra finit exactement sur lui à l'arrêt.
- Tab : passage lissé vers chaque caisse ; celle de la plateforme verticale sans tremblement vertical ; la caisse qui tombe et rebondit.
- Petite salle à droite (au bout de la grande) : caméra figée au centre, sans montrer hors de la salle.
- X : tremblement qui retombe ; G : zone morte, bornes, but, point visé et physique, texte du suivi en haut à gauche.
- Réglages en jeu : `tweak set follow_camera.dead_zone 0.4 0.4`, `smoothing 0.5 0.5`, `offset 0 -3`, `bounds false`.
