# Plan — Thread principal et workers par moteur

**Statut : validé.** Objectif « Thread principal et workers » du gros point « État par moteur » de `docs/current.md`.

Décisions prises :
1. API sur le modèle de `GameTime` : instance par moteur (`engine.mainThread()`, `engine.workers()`, méthodes en camelCase) et commodités statiques en PascalCase (`MainThread.Execute`, `Workers.Run`…) qui visent le moteur de l'appelant.
2. Pool de workers du processus : il grandit jusqu'au plus grand `maxThreads` demandé ; chaque moteur n'exécute au plus que ses `maxThreads` tâches à la fois (sa file).
3. Arrêt d'un moteur : ses nouvelles tâches refusées, ses tâches en file et en cours attendues jusqu'au délai (1 s), puis celles en cours interrompues et celles en file abandonnées (une ERROR qui les compte) ; le pool s'arrête avec le dernier moteur.
4. Thread sans moteur : `Workers` exécute la tâche dans le pool sans moteur lié ; `MainThread.Execute` lève une `IllegalStateException` (passer l'instance : `engine.mainThread()`).
5. Threads dédiés (`EngineThreads.daemon`) : liés au moteur de leur créateur pendant toute leur tâche.
6. `MainThread.IsMainThread()` : thread avec moteur → est-ce le thread principal de ce moteur ; thread sans moteur → vrai seulement si aucun moteur ne tourne dans le processus.
7. Gestionnaire par défaut des exceptions : posé par le premier moteur (sauf gestionnaire du jeu), retiré par le dernier s'il est toujours le nôtre.
8. Acceptation : un test de la bibliothèque fait tourner deux moteurs sans fenêtre sur deux threads en parallèle.
9. Tâche postée au thread principal après le dernier passage de son moteur : abandonnée et comptée, une ligne DEBUG à la fin de l'arrêt.

## Pour démarrer
- Lire : `docs/current.md` (gros point « État par moteur », objectif « Thread principal et workers »), `docs/architecture.md` sections « Threads » et « Moteur et vue courante », `docs/decisions.md` (« `Engine` unique par processus… », « État par moteur : accesseurs sur `Engine`… », « Un moteur de test par JVM… »).
- Branche de sujet depuis `dev` : `feature/etat-moteur-threads`.
- Compiler et tester avec les commandes de `CLAUDE.md` (`-DexcludedGroups=gl` pour les étapes sans GL, puis toute la suite) ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
- `mightylib/.../main/MainThread.java` : classe statique. `mainThread` (`volatile Thread`) et `TASKS` (`ConcurrentLinkedQueue`) statiques ; `setCurrentAsMain()` (appelé par `Engine.setupCore`), `reset()` (kit), `isMainThread()` (vrai quand aucun thread principal n'est posé), `execute` (capture la vue courante et la rétablit à l'exécution), `run`/`supply` (`CompletableFuture`), `EXECUTOR`, `pendingTasks()`, `process(deadline)` (au moins une tâche, celles ajoutées pendant le passage attendent le suivant), `processAll()`.
- `mightylib/.../main/Workers.java` : pool statique `executor` de `threadCount` threads (`MightyLibrary-Worker-N`, daemon, `EngineThreads.daemon`). `start(count)` (appelé par `Engine.setupCore` avec `config.getMaxThreads()` ; un pool d'une autre taille déjà là = ERROR, gardé), créé à la taille par défaut au premier usage sans moteur, `stop()` (`shutdown`, attente 1 s, puis `shutdownNow` + ERROR), `getThreadCount()`, `executor()`, `execute`/`run`/`supply`.
- `mightylib/.../utils/internal/EngineThreads.java` : `TO_LOGGER` (ERROR du canal), `daemon(task, nom)`, `installDefaultHandler()`/`uninstallDefaultHandler()` (booléen statique `defaultInstalled`).
- `Engine.setupCore` (vers la ligne 500) : `EngineThreads.installDefaultHandler()`, `MainThread.setCurrentAsMain()`, `Workers.start(config.getMaxThreads())`, puis `new PlayerData(...)` (qui prend `Workers.executor()`). `Engine.shutdown` (vers 905-965) : `MainThread.processAll()` après le déchargement des ressources, arrêt de `PlayerData`, `Workers.stop()`, puis plus loin `EngineThreads.uninstallDefaultHandler()`.
- Moteur du thread : `Engine.current()`/`currentOrNull()` (`ThreadLocal` + entrée en cache), `Engine.bind(engine)` package-private (`ThreadBinding`, restaure le précédent). Classe d'accès du package `main` : `main/internal/MainAccess` (pour `EngineThreads`, hors du package `main`).
- Appelants : `MainLoop.frame` (`MainThread.process(frameDeadline)`), `Window.onIconified` (`execute`), `ResourceScheduler.runOnMainThread` (`isMainThread`) et ses étapes (`Workers.execute`), `Screenshot` (`Workers.execute`), `PlayerData` (`Workers.executor()`), vérifications GL de `GenDeleteResources.CheckMainThread` et `GLContext` (vers 420), `ShaderService` (208), `ColorService` (163), `ConfigData` (235) ; démo : `MenuScene` (146, `Workers.supply(...).thenAccept(... MainThread.execute ...)`) ; kit : `KitEngineAccess.resetProcessState` (`MainThread.reset()`), `TestEngine` (286, `MainThread.pendingTasks()`). Le manuel ne les cite pas.
- Threads dédiés : `Commands.startConsole`, `DebugServer` (acceptation, clients, suivi), `FileChangeDetector`, `ClientTcp`, tous par `EngineThreads.daemon`.
- Tests : `WorkersStartTest` (ERROR d'une autre taille), `WorkersPoolExtension` (arrête le pool après chaque classe), `WorkersTestAccess`, `MainThreadTestAccess` (`setCurrentAsMain`, `processAll` ; 17 classes de test), `BareEngineExtension` (moteur non démarré lié au thread du test), `ViewsTest` (vue capturée par `execute`), `HeadlessEngineTest` (pool arrêté, thread délié, écritures du joueur attendues ; `blockTheWorker` suppose un seul worker), `EngineThreadsTest`, `HeadlessTestEngineTest` (143 : après la fermeture, tout thread est principal), `ProblemsKitTest` (ERROR d'un worker).
- Ailleurs : jMonkeyEngine a une file par application (`Application.enqueue`), Bevy et Godot un pool unique du processus (`ComputeTaskPool` en `OnceLock`, `WorkerThreadPool`). Écueil connu : attendre (`get`) depuis le thread principal une tâche qu'il doit lui-même exécuter bloque tout.

## Décisions (détail)
- **`MainThread` devient une instance par moteur** (`final`, package `main`) : `execute(Runnable)`, `run`, `supply`, `executor()`, `isCurrent()`, `pendingTasks()` ; package-private : thread posé par `setupCore`, `process(deadline)`, `processAll()`, fin de service. Créée avec le moteur ; sans thread posé (moteur non démarré, `BareEngineExtension`), `isCurrent()` est vrai (rien à protéger encore, comme aujourd'hui).
- **Commodités statiques** : `MainThread.Execute`, `Run`, `Supply`, `IsMainThread()`, constante `EXECUTOR` (route à chaque appel). Moteur visé : celui de la vue courante, sinon `Engine.currentOrNull()`, sinon `IllegalStateException` explicite (« no engine on this thread: use engine.mainThread() »). `EXECUTOR` s'exécute sur le thread qui termine le future : Javadoc qui conseille `engine.mainThread().executor()` quand ce thread peut être sans moteur.
- **`IsMainThread()`** : moteur du thread → `engine.mainThread().isCurrent()` ; sans moteur → vrai seulement si aucun moteur ne tourne (compteur du processus). `ResourceScheduler` lit l'instance de son moteur.
- **Tâche postée au thread principal après le dernier passage de son moteur** (après le `processAll` de l'arrêt, par exemple le résultat d'un worker arrivé tard) : jamais exécutée, comptée ; à la fin de l'arrêt, une ligne `Logger.Debug` « N task(s) posted after the last pass, dropped » si N > 0 (pas de WARNING : un chargement qui finit tard est attendu).
- **Un thread peut être le thread principal de plusieurs moteurs** : rien ne l'interdit au niveau des files ; faire tourner deux moteurs sur un même thread (liaison `Engine.current()`, boucle) relève de l'objectif « GLFW partagé ».
- **État du processus** : une classe package-private du package `main` (ex. `EngineProcess`) porte le nombre de moteurs démarrés, le pool partagé et le gestionnaire par défaut ; le premier moteur qui démarre pose le gestionnaire, le dernier qui s'arrête arrête le pool et retire le gestionnaire. Seul état statique restant de cet objectif.
- **`Workers` devient une instance par moteur** (`final`, package `main`) : `execute`, `run`, `supply`, `executor()`, `quota()` (son `maxThreads`) ; sa file et son nombre de tâches en cours. Une tâche capture le moteur, s'exécute sur le pool avec ce moteur lié (`Engine.bind`, sans vue : un worker n'a jamais de vue), libère sa place dans un `finally` et lance la suivante de la file. Exception d'une tâche donnée à `execute` : ERROR du canal (comme aujourd'hui), la place est rendue.
- **Commodités statiques de `Workers`** : `Execute`, `Run`, `Supply`, `Executor()`, `ThreadCount()` (taille du pool du processus, 0 sans pool). Moteur de l'appelant (vue, puis `Engine.currentOrNull()`) ; sans moteur : directement dans le pool, sans quota ni moteur lié, pool créé à la taille par défaut au premier usage.
- **Pool partagé** : `ThreadPoolExecutor` daemon (`MightyLibrary-Worker-N`) ; un moteur qui demande plus grandit le pool (taille maximale puis taille de base, dans cet ordre) ; jamais réduit avant l'arrêt du dernier moteur. Plus d'ERROR de taille (`WorkersStartTest` réécrit).
- **Arrêt des workers d'un moteur** (à la place de `Workers.stop()` dans `Engine.shutdown`) : refus des nouvelles tâches (`RejectedExecutionException`, comme après l'arrêt aujourd'hui : `PlayerData` le gère déjà), attente de sa file et de ses tâches en cours jusqu'à 1 s, puis interruption de ses tâches encore en cours et abandon de sa file, une ERROR qui compte les deux. **Point délicat** : l'interruption vise une tâche, pas un thread du pool ; chaque tâche en cours a un enregistrement (thread + état) protégé par un verrou, l'interruption n'a lieu que si la tâche tourne encore, et la tâche efface le drapeau d'interruption de son thread (`Thread.interrupted()`) sous le même verrou en finissant, pour que la tâche suivante (peut-être d'un autre moteur) ne soit pas interrompue.
- **Threads dédiés** : `EngineThreads.daemon` capture `Engine.currentOrNull()` du créateur et lie ce moteur au thread pendant toute sa tâche (par `MainAccess`, `Engine.bind` étant package-private).
- **Gestionnaire par défaut** : `EngineThreads.installDefaultHandler`/`uninstallDefaultHandler` appelés par l'état du processus au premier et au dernier moteur (plus par chaque moteur). Le moteur d'une ERROR attrapée par lui attend l'objectif « Journal ».

## Étapes (un commit chacune)
1. **Thread principal par moteur.** `MainThread` instance + commodités statiques, état du processus (compteur des moteurs démarrés), `engine.mainThread()`, `IsMainThread()` selon la décision 6. Appelants migrés (`MainLoop`, `Engine`, `Window`, `ResourceScheduler`, `GenDeleteResources`, `GLContext`, `ShaderService`, `ColorService`, `ConfigData`, `MenuScene`, kit : `TestEngine`, `KitEngineAccess.resetProcessState` sans `MainThread.reset`). `MainThreadTestAccess` : prend un moteur (ou s'appuie sur `BareEngineExtension`) ; les 17 classes de test adaptées. Tests sans GL (`MainThreadTest`, nouveau) : file par moteur, deux moteurs non démarrés liés tour à tour reçoivent chacun leurs tâches, vue capturée gardée (`ViewsTest`), `Execute` sans moteur = `IllegalStateException`, tâche postée après le dernier passage jamais exécutée et comptée, `IsMainThread` : thread principal, autre thread lié au moteur, thread sans moteur avec et sans moteur démarré, `process` limité par la date, tâche ajoutée pendant le passage reportée. `HeadlessTestEngineTest` (143) reste vrai (aucun moteur ne tourne). Vérification en jeu : `python tools/scenario.py "scene Scene2D" wait-loaded "?gl summary"` et une scène qui charge en continu. Peut être fusionnée seule.
2. **Workers par moteur sur un pool du processus.** `Workers` instance + commodités, pool partagé dans l'état du processus, quota, moteur lié dans la tâche, arrêt par moteur (décision 3), `PlayerData` sur `engine.workers().executor()`, `ResourceScheduler` et `Screenshot` sur l'instance de leur moteur, `MenuScene`. Tests sans GL : `WorkersStartTest` réécrit en `WorkersTest` (pool grandi au plus grand quota, quota respecté par moteur avec un moteur de quota 1 bloqué et un autre qui avance, tâche liée à son moteur (`Engine.current()` dans la tâche), tâche sans moteur sans moteur lié, exception d'une tâche = ERROR et place rendue, arrêt d'un moteur : attente, puis ERROR qui compte, tâche en cours interrompue, file abandonnée, l'autre moteur continue, drapeau d'interruption jamais vu par la tâche suivante, pool arrêté avec le dernier) ; `WorkersPoolExtension`, `WorkersTestAccess`, `HeadlessEngineTest` (`blockTheWorker` avec `maxThreads` 1 = quota 1), `EngineThreadsTest`, `ProblemsKitTest` adaptés. Vérification en jeu : chargement d'une scène lourde (`scene Scene3D` si le paquet de démonstration est là, sinon `TileMap2D`), `screenshot`. Peut être fusionnée seule après 1.
3. **Threads dédiés et gestionnaire par défaut.** `EngineThreads.daemon` lie le moteur du créateur ; gestionnaire posé par le premier moteur et retiré par le dernier. Tests : `EngineThreadsTest` (thread dédié lié au moteur de son créateur, sans moteur s'il n'y en a pas ; gestionnaire gardé tant qu'un moteur tourne, retiré au dernier, celui du jeu jamais touché). Vérification : `python tools/scenario.py "scene Scene2D" wait-loaded "?problems"` et commande depuis le serveur de debug.
4. **Acceptation : deux moteurs sans fenêtre en parallèle.** Test de la bibliothèque (`TwoEnginesHeadlessTest`, sans GL) : deux moteurs `setupHeadless` sur deux threads, chacun fait des ticks, poste à son thread principal (tâche exécutée sur son thread seulement) et à ses workers (tâche liée à son moteur), `IsMainThread` faux sur le thread de l'autre ; le premier s'arrête pendant qu'une tâche lente du second tourne : l'arrêt n'attend pas celle-ci, le second continue, puis s'arrête et le pool s'arrête. Ne vérifier ni les seuils du journal ni les problèmes (objectif « Journal »). Si un autre état statique empêche le test, s'arrêter et le signaler (il appartient à un autre objectif du gros point).
5. **Docs.** Voir ci-dessous.

## Démo
Aucune scène : rien de visible. `MenuScene` migre vers les nouvelles commodités. La scène de deux moteurs à fenêtres sur un même thread appartient à l'objectif « Acceptation ».

## Documents à mettre à jour à la fin
- `architecture.md` : « Threads » (file par moteur, commodités, pool du processus et quotas, arrêt par moteur, threads dédiés liés), « Moteur et vue courante » (`mainThread()`, `workers()` ; retirer `MainThread` et `Workers` de « Gardés statiques »), liste du package `main`.
- `decisions.md` : « `Engine` unique par processus… » (retirer `MainThread` et `Workers` des statiques restants), « État par moteur… » (thread principal et workers), « Un moteur de test par JVM… » (`MainThread` et `Workers` ne sont plus statiques).
- `current.md` : supprimer l'objectif « Thread principal et workers » ; dans « GLFW partagé », noter que les files permettent déjà plusieurs moteurs sur un thread.
- `CLAUDE.md` : règles « Tout code GL… `MainThread.execute` » et « Pas de `new Thread`… `Workers` » avec les nouveaux noms ; liste des tests couverts (`MainThreadTest`, `WorkersTest`, `TwoEnginesHeadlessTest`, `WorkersStartTest` retiré).
- `debug-tools.md` : si des commandes ou sorties citent le pool (`stats`, `gl`), les vérifier.
- Javadoc des nouveaux types publics (`PublicJavadocTest`) ; `python tools/manual.py build` (doclint).
- Supprimer ce plan (fait par `/pr-ml`).

## Hors périmètre
- Boucle de plusieurs moteurs sur un même thread, GLFW, son : objectif « GLFW partagé » (`current.md`).
- Moteur d'une entrée du journal, seuils et problèmes par moteur, moteur de l'ERROR du gestionnaire par défaut : objectif « Journal » (`current.md`).
- Levée des refus du kit (second moteur, exécution parallèle de JUnit) : objectif « Acceptation » (`current.md`).
- Priorités de tâches, tâches annulables, groupes de tâches attendus ensemble (comme les groupes de Godot) : à noter dans `later.md` si un besoin apparaît.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 3 : Claude Opus 5.5, effort `high` (concurrence délicate : quotas, interruption par tâche, liaison du moteur, migration des tests).
- Étape 4 : Claude Opus 5.5, effort `medium` (test d'intégration, peut révéler un état statique oublié).
- Étape 5 (docs) : Claude Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (relire la concurrence au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/etat-moteur-threads.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/etat-moteur-threads`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (chargement de `Scene2D`, `TileMap2D` et `Scene3D` sans régression, capture d'écran, console et serveur de debug, sortie du jeu sans ERROR ni attente).
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/etat-moteur-threads`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait (un commit par étape)
1. **Thread principal par moteur** : `MainThread` instance (`engine.mainThread()` : `execute`, `run`, `supply`, `executor()`, `isCurrent()`, `pendingTasks()` ; package-private `setCurrent`, `process`, `processAll`, `close`, `droppedTasks`), commodités `Execute`/`Run`/`Supply`/`IsMainThread`/`EXECUTOR` (moteur de la vue, puis du thread ; sans moteur `IllegalStateException`), `EngineProcess` (nombre de moteurs qui tournent), tâche postée après le dernier passage abandonnée et comptée (ligne DEBUG `engine` à la fin de l'arrêt). Appelants migrés ; `ResourceScheduler` lit le thread principal (puis les workers) du moteur qui l'a créé. Tests : `MainThreadTest` ; les 17 classes de `MainThreadTestAccess.setCurrentAsMain` étendues par `BareEngineExtension`.
2. **Workers par moteur** : `Workers` instance (`engine.workers()` : `execute`, `run`, `supply`, `executor()`, `quota()`), file et quota, moteur lié dans la tâche, arrêt par moteur (attente 1 s, interruption par tâche, file abandonnée, tâche donnée au pool mais pas commencée annulée, ERROR qui compte) ; pool `ThreadPoolExecutor` dans `EngineProcess`, grandi au plus grand quota, arrêté par le dernier moteur ; commodités `Execute`/`Run`/`Supply`/`Executor()`/`ThreadCount()`. `PlayerData` du moteur sur ses workers, constructeur public sur `Workers.Executor()`. `WorkersStartTest` → `WorkersTest`.
3. **Threads dédiés et gestionnaire** : `EngineThreads.daemon` lie le moteur du créateur (par `MainAccess.engine().runBound`) ; gestionnaire par défaut posé par le premier moteur et retiré par le dernier (`EngineProcess`). Tests dans `EngineThreadsTest` (`EngineProcessTestAccess` pour simuler les moteurs qui tournent).
4. **Acceptation** : `TwoEnginesHeadlessTest` (deux moteurs `setupHeadless` sur deux threads en parallèle).
5. **Docs** : `architecture.md` (Threads, Moteur et vue courante, liste du package `main`, `PlayerData`), `decisions.md`, `current.md`, `CLAUDE.md`, `debug-tools.md`, `futur-discussion.md`.

### Écarts au plan et raisons
- `MainThreadTestAccess.setCurrentAsMain()` pose le thread principal du moteur lié au thread du test (exige `BareEngineExtension`, message explicite sinon) ; ajout de `onOtherThreadOfTheEngine` : sans moteur lié, un autre thread est « principal » quand aucun moteur ne tourne (décision 6), donc `ColorSpaceTest` et `ShaderServiceTest` vérifient le refus depuis un autre thread **du moteur** (comme un worker) ; `AnimationTest.updateWithoutTimeNeedsAnEngine` lance la mise à jour sur un thread sans moteur (la classe a maintenant un moteur lié).
- Les threads du pool ne passent plus par `EngineThreads.daemon` (qui lie le moteur du créateur depuis l'étape 3) : fabrique propre à `EngineProcess`, même nom et même gestionnaire `TO_LOGGER`.
- L'exception d'une tâche est attrapée par la tâche elle-même (ERROR « Uncaught exception in the thread … », même message qu'avant), le thread du pool n'en meurt plus.
- `WorkersTestAccess.ensureThreads(n)` relève le quota du moteur lié au thread du test (le pool suit) ; `WorkersTestAccess.stop()` et `WorkersPoolExtension` arrêtent le pool fait sans moteur qui tourne.
- `MenuScene` : `engine().workers().supply(...).thenAcceptAsync(..., engine().mainThread().executor())`.
- Limite assumée de la décision 2, notée dans `futur-discussion.md` (« Partage du pool des workers entre moteurs ») : le pool a la taille du plus grand quota, un moteur qui occupe tous les threads fait attendre les autres (rencontrée en écrivant `WorkersTest`).
- État statique rencontré mais qui n'empêche pas le test d'acceptation (moteurs en `RELEASE` sans accès aux commandes) : `LogCapture` (flux standard capturés pour la console d'un seul moteur), objectif « Journal » de `current.md` (déjà listé).
- Plancher de couverture (`tools/coverage_floor.json`) non relevé : valeur du CI inconnue ici, à voir à la PR.

### Vérifié
- `mvn -o -q test` (tous les modules, GL compris) vert à chaque étape ; `TwoEnginesHeadlessTest`, `WorkersTest`, `MainThreadTest` répétés trois fois sans échec.
- En jeu (`scenario.py`) : `Scene2D` (`gl summary`, `stats` après deux secondes), `GLLoading`, `Scene3D`, `TileMapReferences2D`, `MenuScene` (dates des scènes lues par un worker), `screenshot --rect`, commandes par le serveur de debug ; 0 ERROR, 0 WARNING, arrêt sans erreur.
- `python tools/manual.py build` (Javadoc avec doclint, construction stricte) sans avertissement.

### À vérifier à la main par l'utilisateur
- Charger `Scene2D`, `TileMapReferences2D` et `Scene3D` depuis le menu : aucune régression visible, chargement fluide.
- Le menu affiche et trie les scènes par date (lecture par un worker, retour au thread principal).
- F12 (ou `screenshot`) : le PNG est écrit dans `data/screenshots/`.
- Console du jeu et client du serveur de debug : commandes exécutées, journal suivi.
- Fermer le jeu : sortie immédiate, sans ERROR ni attente d'une seconde.
