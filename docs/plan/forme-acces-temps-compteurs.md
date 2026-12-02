# Plan — Forme de l'accès, temps et compteurs (état par moteur)

**Statut** : validé (2026-12-03). Premier objectif du gros point « État par moteur » de `docs/current.md`.

Décisions prises :
1. État par moteur = **accesseurs typés sur `Engine`** : `engine.time()`, `engine.stats()`, `engine.drawnTexts()`. L'état extensible d'un jeu ou d'un mod passe par les services (`ServiceKey`), pas par un registre générique.
2. **Moteur du thread** : `Engine.current()` (échoue hors moteur) et `Engine.currentOrNull()`, liaison interne posée par le moteur sur son thread pour toute sa vie, en portée.
3. **Commodités statiques gardées** (`GameTime.DeltaTime()`…), qui lisent `Engine.current()` ; accès d'instance pour le code qui a son moteur.
4. **Delta explicite** : chaque objet qui avance avec le temps a `update(float seconds)` ; `update()` est la commodité `update(GameTime.DeltaTime())`. Les tests sans moteur passent le delta ; `GameTimeControl` disparaît.
5. **Compteurs** atteints par `Engine.current().stats()` sur le chemin chaud, coût mesuré avant/après par `tools/bench.py`.
6. `count*` **publiques sur l'instance** (un renderer réécrit en GL direct peut compter ses appels) ; plus aucune méthode statique dans `EngineStats`.
7. `ClientThread` mesure son délai réseau en **temps réel** (`System.nanoTime`).
8. Horloge manuelle du kit **par moteur** par le pont `KitTimeAccess.setClock(engine, clock)` (package-private, aucune API publique nouvelle).
9. **Noms du temps harmonisés** : instance `deltaTime()`, `fixedDeltaTime()`, `currentTime()`, `sinceLastTick()` ; commodités statiques aux mêmes noms en PascalCase (`DeltaTime()`, `FixedDeltaTime()`, `CurrentTime()`, `SinceLastTick()`).
10. Lecture des stats depuis une scène **par l'instance seulement** (`engine().stats().toJson()`), sans commodité statique.

## Pour démarrer
- Lire : `docs/current.md` (gros point « État par moteur »), `docs/architecture.md` sections « Temps », « Kit de test », « Moteur et vue courante », « Rendu » (ligne `DrawnTexts`), « API publique » ; `docs/decisions.md` entrées « `Engine` unique par processus » et « Un moteur de test par JVM » ; `docs/debug-tools.md` (commande `stats`, `gl text`, bancs `tools/bench.py`).
- Branche de sujet depuis `dev` : `feature/etat-moteur-temps-compteurs`.
- Compiler et tester avec les commandes de `CLAUDE.md` (Windows : Maven d'IntelliJ) ; vérifier en jeu avec `python tools/scenario.py …` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- `main/Views.java` : `ThreadLocal` de la vue courante, posé par `Views.enter(vue)` (portée `Views.Scope`) autour du code d'une vue ; entrée en cache `Last` (thread + vue, statique, immuable) lue sans `ThreadLocal` quand le thread est le dernier qui l'a posée ; `Views.engine()` = moteur de la vue. La boucle (`MainLoop.tick`) et les phases des services ne tournent pas forcément sous une vue : `Views.engine()` ne suffit pas comme « moteur du thread ».
- `main/Engine.java` : constructeur package-private `Engine(EngineConfig)` (appelé par `MainLoop.run`, le kit, les tests du package `main`) ; aucun membre statique public. Dans le setup (vers la ligne 386) : `MainThread.setCurrentAsMain()`, `Workers.start`, puis plus loin `GameTime.setFixedDeltaTime(1f / config.getTps())` (vers la ligne 438) ; `shutdown(int)` (vers la ligne 764). Bloc statique : `MainAccess.setEngine(new Access())` (classe d'accès `main/internal/MainAccess`, modèle à suivre).
- `main/utils/GameTime.java` : instance statique paresseuse ; `clock` statique (`System::nanoTime`, remplacée par les tests) ; `fixedDeltaTime` statique ; statiques publics `DeltaTime()`, `FixedDeltaTime()`, `setFixedDeltaTime`, `getDeltaTSinceLastUpdate()`, `update()`, `currentTime()` ; instance `getCurrentTime()` ; package-private `setClock`, `setDeltaTime`, `reset`. La Javadoc dit « durée de la dernière frame » alors que `update()` est appelé par tick (`MainLoop.tick`).
- Lecteurs de `GameTime` : bibliothèque `utils/Timer.update()`, `physics/tweenings/Tweening.update()` (abstraite ; `FloatTweening`, `Vector2fTweening`), `resources/animation/Animation.update()` et `Animator.update()` (ont déjà `update(float)`), `scenes/camera/cameraComponents/MovingCameraComponent`, `FreeCamera3DComponent` (et `FreeCamera2DComponent` par eux, à vérifier), `graphics/gui/ScrollList.update()`, `graphics/game/TileMapRenderer` (classe interne, ligne 74), `inputs/inputType/AxisBinding.getAxis` (`perSecond`), `network/ClientThread` (son propre thread, délai réseau), `main/MainLoop.tick` (`update`), `main/Engine` (`setFixedDeltaTime`) ; démo : 15 scènes (`DeltaTime`, `FixedDeltaTime` pour Box2D) ; manuel : `manual/examples/.../HelloScene2D.java`, `manual/getting-started/.../CoinScene.java`, pages `manual/{en,fr}/getting-started/create-a-game.md` ; kit : `mightylib-test/.../main/utils/KitTimeAccess.java` (`setClock`, `reset`), `TestEngine` (ligne 176 `setClock(clock::get)`, ligne 465 `reset`, `advance`).
- `main/utils/EngineStats.java` : ~45 champs statiques ; `count*` publics statiques appelés à chaque dessin (`renderer/Mesh`, `shader/Shader`, `graphics/internal/GLStateCache`, `_2D/batch/DrawBatch2D`, `batch/internal/OrphanUploader`, `RingUploader`, `game/TileMapRenderer`) ; méthodes de la boucle publiques statiques `endFrame`, `endSwap`, `endTick`, `endSecond`, `countRenderNanos` (`MainLoop`) ; lecture `getFps`, `getTps`, `getFrameMs`, `getTickMs`, `toJson`, `resetMax` (commande `stats` : `utils/enginecommand/internal/StatsGenCom` ; démo : `BatchRenderers2D`, `BatchStress2D`, `SharedMaterial2D`, `ViewCulling2D`).
- `graphics/text/DrawnTexts.java` : listes et compteurs statiques ; `beginFrame()` public (`MainLoop.frame`), `record` package-private (`Text.display`), `last()` public (`GLGenCom`, `gl text`), `clear()` package-private.
- Tests existants : `GameTimeTest` (statiques, horloge), `GameTimeControl` (aide des tests : `TimerTest`, `FloatTweeningTest`, `Vector2fTweeningTest`, `AnimationTest`, `MovingCameraComponentTest`, `FreeCamera2DComponentTest`), `HeadlessEngineTest`, `HeadlessTestEngineTest`, `EngineExtensionTest`, tests de `DrawnTexts`/`TextWrap`, `BatchGenComTest`, `BatchStress2DGLTest`, `TcpExchangeTest`, `PublicFieldsTest`, `ApiStatusTest`, `PublicJavadocTest`.

## Décisions (détail)
- `Engine.current()` lève `IllegalStateException` avec un message qui dit quoi faire (comme `Views.current()`) ; `currentOrNull()` pour le code qui ne fait que transmettre. Liaison en **portée** (`enter` qui rend une portée restaurant le précédent), interne : package-private dans `main` (rien de public pour lier un thread), atteinte par `MainAccess` si un autre package en a besoin (les workers au point suivant). Une portée plutôt qu'un simple réglage : la boucle commune de plusieurs moteurs sur un thread (objectif « GLFW partagé ») n'aura qu'à reposer le moteur à chaque tick.
- Le moteur lie **le thread qui fait son setup** (thread principal du jeu, thread du test pour le kit) jusqu'à la fin de son `shutdown`. Entrée en cache sur le modèle de `Views.Last` (thread + moteur) pour un accès sans `ThreadLocal` dans le cas courant.
- `Views.engine()` reste (moteur de la vue). Le code du moteur sur le chemin chaud utilise `Engine.current()`, qui existe aussi hors des vues.
- Le temps démarre à la création de l'état du moteur ; `fixedDeltaTime()` = 1 / `tps` de sa configuration ; l'horloge est donnée à la construction (`System::nanoTime` par défaut, l'horloge manuelle du kit sinon).
- Méthodes réservées au moteur (avancer le temps, `fixedDeltaTime`, fin de tick, de frame, de swap, de seconde, temps de rendu, début de frame des textes) : non publiques, atteintes par une classe d'accès (`main/utils/internal/…Access` et `graphics/text/internal/…Access` ou existante, renseignée par le bloc statique du propriétaire, comme `MainAccess`), ou package-private quand l'appelant est dans le même package.
- `resetMax()` et `toJson()` publics sur l'instance (la commande `stats` et un jeu s'en servent).
- `AxisBinding.getAxis` (`perSecond`) garde la commodité `GameTime.DeltaTime()` : une lecture d'entrée a lieu dans le tick du moteur.

## Étapes (un commit par étape)

### 1. Moteur du thread : `Engine.current()`
- `main/Engine.java` : `public static Engine current()`, `public static Engine currentOrNull()` (Javadoc : thread lié, quand, échec explicite) ; liaison en portée package-private (`ThreadLocal` + entrée en cache thread/moteur) ; liée au début du setup (avant tout code qui lit le temps), déliée à la fin de `shutdown`, y compris en cas d'échec du démarrage. Couvrir `setupHeadless` et le moteur piloté par le kit (`TestEngine`, setup sur le thread du test).
- Tests (`mightylib/src/test/.../main/EngineCurrentTest`) : thread neuf → `currentOrNull()` nul, `current()` lève avec son message ; portée posée puis restaurée, imbriquée ; deux threads gardent chacun leur moteur (chemin du cache et du `ThreadLocal`). Moteurs construits par `new Engine(config)` sans setup si c'est léger (sinon le dire et tester par `HeadlessEngineTest`). `HeadlessEngineTest` : `Engine.current()` = le moteur pendant une commande, une scène et entre deux ticks ; nul après l'arrêt. Kit : `HeadlessTestEngineTest`, `Engine.current()` = moteur du `TestEngine` sur le thread du test.
- Peut être fusionnée seule.

### 2. Temps par moteur : `engine.time()`
- `main/utils/GameTime.java` devient une instance par moteur : champs non statiques (horloge, temps courant, delta, fixed delta) ; constructeur non public (horloge, fixed delta) ; instance `deltaTime()`, `fixedDeltaTime()`, `currentTime()`, `sinceLastTick()` ; commodités statiques `DeltaTime()`, `FixedDeltaTime()`, `CurrentTime()`, `SinceLastTick()` = `Engine.current().time().…` ; avance du tick et réglage réservés au moteur (classe d'accès). Javadoc : durée du **dernier tick**, thread du moteur, échec hors moteur.
- `main/Engine.java` : `public GameTime time()`, créé au setup avec `1f / config.getTps()` et l'horloge (par défaut `System::nanoTime`) ; `main/MainLoop.tick` avance `engine.time()`.
- Kit : `KitTimeAccess.setClock(Engine, LongSupplier)` (avant le démarrage, ou remplace l'horloge et fait repartir le temps) et `setDeltaTime(Engine, float)` si `TestEngine` en a besoin ; `reset` supprimé (le temps meurt avec son moteur) ; `TestEngine` lignes 176 et 465 adaptées ; `advance` inchangé dans son comportement.
- `network/ClientThread` : `System.nanoTime()` pour `timeOutCounter` et le délai (secondes converties comme avant).
- Renommages dans la démo, les exemples (`HelloScene2D`, `CoinScene` : `DeltaTime()` garde son nom), les pages du manuel si elles citent un nom changé (`currentTime`, `getDeltaTSinceLastUpdate`).
- Tests : `GameTimeTest` réécrit sur une instance (horloge manuelle : `update`, `deltaTime`, `sinceLastTick`, `currentTime`, `fixedDeltaTime`) ; `HeadlessEngineTest` : `GameTime.DeltaTime()` = `engine.time().deltaTime()`, `FixedDeltaTime()` = 1 / tps de la configuration, commodité hors moteur = `IllegalStateException` ; `HeadlessTestEngineTest` (horloge manuelle, `advance`) inchangé et vert ; `TcpExchangeTest` vert. `GameTimeControl` reste jusqu'à l'étape 3 (adapté pour compiler, ou étapes 2 et 3 fusionnées en un commit si c'est plus simple : le dire au bilan).

### 3. Delta explicite des objets qui avancent avec le temps
- `utils/Timer` : `update(float seconds)` + `update()` commodité. `physics/tweenings/Tweening` : `abstract void update(float seconds)` + `public final void update()` commodité ; `FloatTweening`, `Vector2fTweening` adaptés. Composants de caméra qui lisent le delta (`MovingCameraComponent`, `FreeCamera3DComponent`, et `FreeCamera2DComponent` s'il le lit) : `update(float seconds)` + `update()`. `ScrollList` : `update(float seconds)` + `update()`. `TileMapRenderer` (classe interne et `update()` public) : idem. `Animation`/`Animator` : déjà faits, vérifier que `update()` passe par la commodité.
- Supprimer `mightylib/src/test/.../main/utils/GameTimeControl.java` ; `TimerTest`, `FloatTweeningTest`, `Vector2fTweeningTest`, `AnimationTest`, `MovingCameraComponentTest`, `FreeCamera2DComponentTest` passent le delta.
- Javadoc courte de chaque nouvelle surcharge (unité : secondes ; `update()` lit le moteur du thread).

### 4. Compteurs par moteur : `engine.stats()`
- **Avant tout changement** : `python tools/bench.py --isolated --repeat 3` sur `dev`, noter les chiffres.
- `main/utils/EngineStats.java` : champs d'instance ; constructeur non public ; `count*` publics d'instance ; `endFrame`, `endSwap`, `endTick`, `endSecond`, `countRenderNanos` réservés au moteur (classe d'accès ou package) ; `getFps`, `getTps`, `getFrameMs`, `getTickMs`, `toJson`, `resetMax` publics d'instance. Javadoc : un par moteur, thread principal.
- `main/Engine.java` : `public EngineStats stats()`. `MainLoop` : `engine.stats()`. Sites de comptage de la bibliothèque : `Engine.current().stats().count…()` (une seule lecture par méthode quand elle compte plusieurs fois). `StatsGenCom` : `Views.engine().stats()`. Démo : `engine().stats().toJson()`.
- Après : `tools/bench.py` dans les mêmes conditions ; écart dans le bruit des répétitions, sinon s'arrêter et en discuter (repli : lots et meshes qui lisent les stats une fois par flush) ; `python tools/stress.py` pour `BatchStress2D`.
- Tests : `EngineStatsTest` (sans GL, une instance : moyennes de `endSecond`, `resetMax`, maxima, clés de `toJson`) ; `BatchGenComTest`, `BatchStress2DGLTest`, `DrawBatch2DGLTest` verts ; `PublicFieldsTest`, `ApiStatusTest` verts.

### 5. Textes dessinés par moteur : `engine.drawnTexts()`
- `graphics/text/DrawnTexts.java` : instance (listes, compteurs) ; `beginFrame` réservé au moteur ; `record` package-private appelé par `Text.display` sur `Engine.current().drawnTexts()` ; `last()` public d'instance ; `clear` selon ses usages.
- `main/Engine.java` : `public DrawnTexts drawnTexts()`. `MainLoop.frame` : `engine.drawnTexts()`. `GLGenCom` (`gl text`) : `Views.engine().drawnTexts()`.
- Tests : tests existants de `DrawnTexts` sur une instance ; `TextLayoutGLTest`/`ScrollListGLTest` verts.
- Vérification en jeu (étapes 2 à 5, prévenir l'utilisateur) : `python tools/scenario.py "scene BatchStress2D" wait-loaded "?stats" "scene Scene2D" wait-loaded "?gl text" "input key hold D" "?camera"` : stats non nulles, textes listés, caméra déplacée (temps du moteur).

### 6. Documents
Voir la section suivante ; ne pas supprimer ce plan.

## Démo
Aucune scène nouvelle : rien de visible ne change. La scène ou l'exemple de deux moteurs à fenêtres sur un même thread est dans l'objectif « Acceptation » de `current.md`.

## Documents à mettre à jour à la fin
- `architecture.md` : « Temps » (`engine.time()`, commodités, dernier tick, horloge par moteur, delta explicite, plus de `GameTimeControl`) ; « Moteur et vue courante » (`Engine.current()`, liaison du thread, `time()`, `stats()`, `drawnTexts()` dans la liste de l'`Engine` ; retirer `GameTime` et `EngineStats` des « Gardés statiques ») ; « Kit de test » (ligne « Un moteur par JVM » : `GameTime` n'est plus statique) ; « Rendu » (ligne `DrawnTexts`).
- `debug-tools.md` : commande `stats` et `gl text` (par moteur) si le texte en dépend.
- `decisions.md` : entrées « `Engine` unique par processus » et « Un moteur de test par JVM » (listes des statiques restants) ; nouvelle entrée « État par moteur : accesseurs sur `Engine`, moteur du thread, commodités statiques, delta explicite » avec le pourquoi (services pour l'extensible, Processing pour la commodité, tests sans moteur).
- `later.md` : rien de nouveau sauf le reste éventuel (cache `Views.Last` et celui d'`Engine.current()` uniques par processus : correct mais repasse par le `ThreadLocal` quand deux moteurs alternent, à revoir au point « Thread principal et workers » ; la ligne « `EngineStats` par fenêtre » reste).
- `current.md` : supprimer la ligne « Forme de l'accès, temps et compteurs » ; ne rien changer au reste du gros point.
- `CLAUDE.md` : tests couverts (`EngineCurrentTest`, `EngineStatsTest`, `GameTimeTest` sur une instance, `GameTimeControl` retiré de la mention de `utils/Timer`).
- Manuel : pages qui citent un nom renommé (`manual/{en,fr}/getting-started/create-a-game.md` à relire), `python tools/manual.py build` et `python tools/manual.py getting-started`.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Thread principal, `MainThread`, `Workers` (tâches qui portent leur moteur), gestionnaire d'exceptions : objectif « Thread principal et workers » (`current.md`).
- `GLContext.current`, `GenDeleteResources`, `TextureUploader`, `Texture.bytesPerMillisecond` : objectif « État GL ». Compteurs par contexte GL (modèle three.js) : à reconsidérer là si le coût de l'étape 4 l'exige.
- `MainLoop.mode`, `Logger` (seuils, `glErrorCheck`) : objectifs « GLFW partagé, son et réglages » et « Journal ».
- Refus du kit (second moteur, exécution parallèle) : objectif « Acceptation ».
- Temps virtuel en pause, ou ralenti (`Time<Virtual>` de Bevy) : pas demandé ; à noter dans `futur-discussion.md` si l'utilisateur le souhaite.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 et 2 : Opus 5.5, effort `high` (API durable du moteur du thread, classes d'accès, horloge du kit).
- Discussion A, étapes 3 à 6 : Sonnet 5.5, effort `medium` (migrations mécaniques, mesure par les bancs, docs) ; repasser sur Opus 5.5 `high` si le banc de l'étape 4 montre une régression.
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (gros diff transversal à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/forme-acces-temps-compteurs.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/etat-moteur-temps-compteurs`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scènes `BatchStress2D` (compteurs de l'écran), `Scene2D` (caméra Z Q S D à vitesse constante), `MenuScene` (défilement de la liste), `Box2D` et `PlatformerBox2D` (physique au pas fixe), commande `stats` et `gl text` dans la console). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/etat-moteur-temps-compteurs`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan » : `BatchStress2D`, `Scene2D`, `MenuScene`, `Box2D`, `PlatformerBox2D`, commandes `stats` et `gl text`.

## Bilan
### Fait (un commit par étape, étapes 2 et 3 fusionnées)
1. `Engine.current()` / `currentOrNull()` : liaison en portée (`Engine.bind`, package-private, `ThreadBinding`), entrée en cache (thread, moteur) ; posée au début de `setupCore`, retirée à la fin de `shutdown` (aussi quand le démarrage échoue, ou qu'un `shutdown` arrive sans setup : il lie alors le thread lui-même, et `release` est dans un `try/finally`).
2. + 3. `GameTime` par moteur (`engine.time()`), réservé au moteur par `main/utils/internal/MainUtilsAccess` (nouveau package `INTERNAL`) ; commodités `DeltaTime()`, `FixedDeltaTime()`, `CurrentTime()`, `SinceLastTick()` ; kit : `KitTimeAccess.setClock(engine, clock)` appelé juste après la création du moteur, `reset` supprimé ; `ClientThread` en `System.nanoTime`. Delta explicite : `Timer`, `Tweening` (`update()` final, accroche `update(float)`), `FloatTweening`, `Vector2fTweening`, `ScrollList`, `TileMapRenderer`, `MovingCameraComponent`, `FreeCamera2DComponent`, `FreeCamera3DComponent`, `Animator.update()` par la commodité ; `GameTimeControl` supprimé.
4. `EngineStats` par moteur (`engine.stats()`), fins réservées par `MainUtilsAccess` ; sites de comptage sur `Engine.current().stats()` (une lecture dans `DrawBatch2D.flush` et `Mesh.uploadDirtyVbos`) ; `StatsGenCom` par `Views.engine()` ; démo par `engine().stats()`.
5. `DrawnTexts` par moteur (`engine.drawnTexts()`), `beginFrame` réservé par `graphics/text/internal/TextAccess` (nouveau package `INTERNAL`), `clear` supprimé (les tests créent une instance).
6. Documents : `architecture.md` (Démarrage, Temps, Kit de test, Moteur et vue courante, Rendu, Structure), `decisions.md` (deux entrées mises à jour, nouvelle entrée « État par moteur »), `debug-tools.md` (`stats`, `gl text`), `later.md` (caches du thread courant uniques par processus ; `toJson` des allocations de `BatchStress2D`), `current.md` (ligne supprimée), `CLAUDE.md` (tests).

### Écarts au plan et raison
- Étapes 2 et 3 en un commit : sans cela, `GameTimeControl` aurait demandé un échafaudage jetable (lier un moteur depuis un autre package de test).
- Lecteurs du temps absents du contexte du plan : `Shaking2D` (`update(float)`) et le délai des sources de son (`SoundSourceCreationInfo`, par `lateUpdate()` des services de son) : `OpenALSoundService`/`SilentSoundService.lateUpdate(float seconds)` publics, `lateUpdate()` = commodité ; leurs tests passent un tick.
- `AnimationTest.updateWithoutTimeReadsTheTimeOfTheTick` devient `updateWithoutTimeNeedsAnEngine` (sans moteur, `update()` lève).
- Cinq tests GL (`Animation2DBatchGLTest`, `MeshUploadGLTest`, `TileMapLayersGLTest` du kit, `TileMapBatchGLTest` de la démo) appelaient `EngineStats.endSecond` : décision de l'utilisateur, une API du kit `SceneRunner.countersOf(Runnable)` (compteurs d'une action seule, par le pont `KitStatsAccess`) ; `endSecond` reste réservé au moteur.
- Tests sans moteur qui comptent (`DrawBatch2DTest`, `ViewCulling2DTest`, `GLStateCacheTest`, banc `DrawBatch2DBenchTest`) : extension `BareEngineExtension` (sources de test de la bibliothèque, package `main`) qui lie un moteur non démarré au thread de chaque test, plutôt qu'un comptage silencieux hors moteur.
- `GameTime` est créé à la construction de l'`Engine` (horloge `System::nanoTime`, tick 1/60) et son tick est fixé au setup (1/TPS, après la validation de la configuration).

### Vérifié et comment
- `mvn -o -q test` vert après chaque étape (GL compris) ; `python tools/manual.py build` (Javadoc avec doclint), `python tools/manual.py getting-started`, `python -m unittest discover -s tools/tests` verts.
- Bancs `python tools/bench.py --isolated --repeat 3` avant / après l'étape 4 (ns par dessin, médiane de 3) : écarts dans le bruit des passages (ex. rectangle texturé visible 78,7 → 80,5 ; texte visible 429,5 → 385,0 ; le plus grand, rectangle coloré caché 41,1 → 47,0, passages 42 à 47). `python tools/stress.py` : tous les cas passent sauf un `mix-16k` à 7,2 ms isolé, repassé à 2,93 ms (seuil 3,6) par `--case mix`.
- En jeu (`scenario.py`) : `Scene2D` D maintenu = caméra déplacée (x −640 → −91) ; `BatchStress2D` `stats` non nulles (fps 54, 419 appels, 836 dessins regroupés par frame) ; `gl text` listé ; `MenuScene`, `Box2D`, `platformer2d.PlatformerBox2D` chargées ; 0 erreur, 0 avertissement.

### À vérifier à la main
- `BatchStress2D` : compteurs affichés à l'écran qui bougent.
- `Scene2D` : caméra Z Q S D à vitesse constante, Maj double.
- `MenuScene` : défilement de la liste au clavier maintenu (répétition par le temps du tick).
- `Box2D` et `platformer2d.PlatformerBox2D` : physique au pas fixe, mouvements normaux.
- Console : `stats` et `gl text`.
