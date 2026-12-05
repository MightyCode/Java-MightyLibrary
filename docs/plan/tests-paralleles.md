# Plan — Tests en parallèle : acceptation de l'état par moteur

**Statut** : validé (2026-12-05).

Dernier morceau du gros point « État par moteur » de `current.md` : lever les refus du kit de test, exécuter ses tests en parallèle dans une JVM, tester un serveur et un client dans un même processus. Le rendu de chaque moteur sur son propre thread (ligne « Tests GL en parallèle » de `current.md`) n'est **pas** fait ici : il rejoint `later.md`.

Décisions prises :
- Rendu par thread de moteur → `later.md` (« Fenêtres »), pas dans ce plan.
- Plusieurs moteurs de test par thread : activation par appel, moteur « au repos » = dernier démarré encore ouvert, `run`/`supply` pour du code du test sous un moteur précis.
- Moteurs à fenêtres sous JUnit parallèle : `@MightySceneTest` garde `@Execution(SAME_THREAD)` sur la classe → en série sur le thread racine de JUnit (le thread GLFW) ; `@MightyEngineTest` n'impose plus rien.
- Exécution parallèle laissée au jeu (rien dans `mightylib-game-parent`), expliquée dans le manuel.
- Le moteur à fenêtres gardé entre les tests reste ouvert quand un autre moteur démarre.
- Parallèle activé dans le kit, la démo et les exemples du manuel ; les tests de `mightylib` restent en série.
- Test d'acceptation serveur + client : test du kit, deux moteurs sans fenêtre sur le thread du test.

## Pour démarrer
- Lire : `docs/current.md` (gros point « État par moteur », critère de fin) ; `docs/architecture.md` : « Kit de test (`mightylib-test`) », « Threads », « Moteur et vue courante », « Contextes et fenêtres » (GLFW du processus), « Contextes GL » (contexte courant par thread) ; `docs/decisions.md` : « Un moteur de test par JVM, parallélisme par forks » ; `docs/later.md` : « Fenêtres » (ligne « Fenêtre redimensionnée », boucle sur un thread à elle), « Kit de test : suites » (macOS) ; `docs/manuel.md` (règles du manuel) ; `manual/en/getting-started/test-your-game.md`.
- Branche de sujet depuis `dev` : `feature/tests-paralleles`.
- Compiler et tester avec les commandes de `CLAUDE.md` (Windows : Maven d'IntelliJ), `package` quand les poms changent (étape 5) ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (fenêtre ouverte) ; manuel : `python tools/manual.py build` et `python -m unittest discover -s tools/tests`.

## Contexte : ce qui existe
- **Kit** (`mightylib-test/src/main/java/io/github/mightycode/mightylib/test/`) :
  - `TestEngine` : statiques `RUNNING` (un moteur de test à la fois dans la JVM : « Another test engine runs »), `SHARED` (moteur à fenêtres gardé par `@MightySceneTest`, fermé au `start` de **tout** autre moteur, après `requireThread`), `STARTED_CONFIGS` (une configuration par moteur, à garder) ; `PARALLEL_HINT` (message qui conseille `SAME_THREAD` ou les forks) ; `thread` + `requireThread()` (moteur piloté et fermé par le thread qui l'a démarré : à garder) ; `activation = KitEngineAccess.activate(engine)` ouverte au `start`, fermée au `close` (moteur du thread, vue, contexte OpenAL, en portée `ThreadValue.swap` : LIFO).
  - `MightyEngineExtension.RequireSequential` (refus du mode effectif `CONCURRENT` avec `junit.jupiter.execution.parallel.enabled=true`), appelé par `MightyEngineExtension` et `MightySceneExtension` (`beforeAll`, `beforeEach`).
  - `MightyEngineTest` : un moteur sans fenêtre **par méthode** (créé avant, fermé après), `@Execution(SAME_THREAD)`. `MightySceneTest` : moteur à fenêtres gardé (`MightySceneExtension.Kept`, ressource fermable du store racine, fermée à la fin de l'exécution), `@Execution(SAME_THREAD)`.
  - Tous les tests à fenêtre du dépôt utilisent `@MightySceneTest` (kit, démo, exemples) ; `TwoEnginesWindowedGLTest` lance en plus `MainLoop.run` sur le thread du test et vérifie que GLFW est terminé avec le dernier moteur.
- **Moteur** : tout l'état propre à un moteur est déjà par moteur (`architecture.md`, « Gardés statiques, par nature de processus » : `EngineProcess`, `GlfwProcess`, canal `Logger`, `Shader.NextProgramStamp`). Deux moteurs sans fenêtre tournent en parallèle (`TwoEnginesHeadlessTest`), deux moteurs à fenêtres sur un thread (`TwoEnginesWindowedGLTest`). Thread GLFW = celui du premier `glfwInit` (un moteur à fenêtres démarré ailleurs : ERROR, `ListError.LIBRARIES_LOAD_FAIL`). Contexte GL courant par thread (`GLContext.current()`), rendu courant par `makeCurrent` à chaque affichage de fenêtre.
- **Processus** : une entrée du journal sans moteur va à **chaque** moteur en cours (un ERROR sans moteur fait donc échouer tous les tests en cours) ; ligne préfixée `--[nom] ` dès deux moteurs (lue par `tools/references.py`, avec ou sans nom) ; nom `#2` d'un moteur dont le nom est pris ; flux standard, fichier des problèmes, port de debug, entrée standard réservés par un moteur à la fois (le kit coupe le port et l'entrée).
- **Réseau** : `network/CommunicationThread` lit `Views.engine().resources()` (ligne 26) → exige une vue, donc impossible dans un moteur sans fenêtre (serveur dédié). `TcpExchangeTest` couvre l'échange sans moteur.
- **Surefire** : aucun `forkCount` ni paramètre JUnit de parallélisme ; tests ≈ 77 s (mightylib 29 s, kit 27 s dont GL 19 s, démo 19 s dont GL 16 s, exemples 1 s).
- **Autres moteurs** : GLFW et winit gardent fenêtres et événements sur un thread (macOS : le premier) ; `winit-test` exécute les tests dans la boucle d'événements ; JUnit `SAME_THREAD` = « sur le thread du parent » (une classe de haut niveau : le thread racine, toujours le même), `@Isolated` = verrou global.

## Décisions
1. **Plusieurs moteurs de test par thread.** `RUNNING` disparaît. Le kit tient, par thread, la pile des moteurs ouverts (ordre de démarrage). Chaque appel d'un moteur (`step`, `advance`, `close`, `SceneRunner`, etc.) s'exécute sous son activation, ouverte puis refermée autour de l'appel (portée LIFO). Entre deux appels, le thread reste activé sur le **dernier moteur démarré encore ouvert** (le « moteur au repos ») ; fermer un moteur qui n'est pas au sommet le retire de la pile sans toucher au repos ; fermer le sommet rend le repos au suivant. `TestEngine.run(Runnable)` et `supply(Supplier<T>)` exécutent du code du test sous un moteur précis. Le thread de démarrage reste le seul à piloter un moteur (`requireThread`).
2. **Contexte GL d'un moteur à fenêtres** : son activation par le kit rend courant le contexte de sa fenêtre principale, et la sortie rend celui du moteur au repos (le code GL d'un test entre deux appels parle au contexte du moteur au repos, comme aujourd'hui).
3. **Moteur gardé** (`SHARED`/`Kept`) : il ne se ferme plus au démarrage d'un autre moteur. Il ne se ferme que si les réglages d'une classe diffèrent (comme aujourd'hui) ou à la fin de l'exécution.
4. **Moteurs à fenêtres = thread GLFW** : `@MightySceneTest` garde `@Execution(SAME_THREAD)` (classe en série sur le thread racine de JUnit) et le refus du mode effectif `CONCURRENT` pour elle seule ; un moteur de test à fenêtres démarré sur un autre thread que le thread GLFW échoue avec un message du kit qui nomme les deux threads et la règle (« scene tests run in series on one thread: keep @MightySceneTest classes top-level, in SAME_THREAD »), au lieu de l'ERROR brute du moteur.
5. **`@MightyEngineTest`** : plus d'`@Execution`, plus de refus : ses classes et méthodes peuvent tourner en parallèle (un moteur par méthode, sur le thread de la méthode).
6. **Réseau** : `CommunicationThread` prend les ressources du moteur du thread (`Engine.current()`), pas de la vue : un serveur dédié sans fenêtre fonctionne.
7. **Parallèle dans le dépôt** : `mightylib-test`, `demo`, `manual/examples` activent l'exécution parallèle de JUnit (`junit.jupiter.execution.parallel.enabled=true`, `mode.default=same_thread`, `mode.classes.default=concurrent`) par la configuration de Surefire de leur pom ; `mightylib` reste en série (écouteurs du processus comme `TcpExchangeTest`, `BareEngineExtension`, statiques du processus testés directement) ; rien dans `game-parent`.
8. **Classes qui vérifient un état du processus** (entrée sans moteur émise exprès, nombre ou noms des moteurs en cours, flux standard réservés, fichier des problèmes, fin de GLFW ou du pool avec le dernier moteur) : `@Isolated` avec un commentaire qui dit pourquoi, plutôt que d'affaiblir leurs vérifications.
9. **macOS** : sous JUnit parallèle, le thread racine n'est pas le premier thread du processus : les tests à fenêtre y restent en série (sans parallèle) ; écrit dans le manuel et `later.md` (non vérifié, aucun Mac).

## Étapes (un commit chacune, dans l'ordre)

### 1. Réseau : ressources du moteur du thread
- `mightylib/.../network/CommunicationThread.java` : `Views.engine().resources()` → `Engine.current().resources()` ; commentaire mis à jour (« taken from the engine of the thread that creates it »). Vérifier que rien d'autre du package ne lit la vue.
- Tests : `TcpExchangeTest` inchangé et vert ; le test sans vue arrive à l'étape 4 (il a besoin du kit).
- Vérification en jeu : `python tools/scenario.py "scene NetworkScene2D" wait-loaded "?gl summary"` (pas d'ERROR).
- Fusionnable seule.

### 2. Kit : plusieurs moteurs de test, sur un ou plusieurs threads
- `TestEngine` : suppression de `RUNNING` ; pile par thread des moteurs ouverts (`ThreadLocal<Deque<TestEngine>>` ou équivalent du kit) ; activation par appel (décision 1) sur toutes les méthodes publiques qui pilotent le moteur, `SceneRunner` compris ; repos sur le sommet ; `run`/`supply` (Javadoc : thread exigé, activation, exceptions rendues telles quelles) ; contexte GL (décision 2, par l'accès du kit au moteur : `KitEngineAccess`) ; `SHARED` n'est plus fermé par le `start` d'un autre moteur (décision 3) ; `PARALLEL_HINT` réécrit (ce qui reste refusé : piloter un moteur depuis un autre thread, une classe de scène en `CONCURRENT`) ; erreur claire d'un moteur à fenêtres hors du thread GLFW (décision 4 ; lire le thread GLFW par un accès du kit à `GlfwProcess`).
- Javadoc de `TestEngine` (« One engine per JVM… » → nouvelle règle).
- Tests (kit, `mightylib-test/src/test`) :
  - `TestEngineThreadTest` : deux moteurs sans fenêtre sur un thread : repos = dernier démarré ; appel de A pendant que B est au repos (A lié pendant l'appel, B après) ; `run`/`supply` ; fermeture dans le désordre (A puis B, B puis A) ; moteur toujours refusé depuis un autre thread ; moteur gardé jamais repris par un autre thread.
  - `HeadlessTestEngineTest` : deux moteurs sur deux threads en même temps (latch), chacun ses problèmes, ses temps, son dossier du joueur.
  - Nouveau test GL `TwoTestEnginesWindowedGLTest` : deux moteurs de test à fenêtres sur le thread du test (avec le moteur gardé ouvert) ; chaque `step` dessine dans son contexte ; après un appel de A, le contexte courant est celui du moteur au repos ; capture de chacun correcte.
  - `SharedShutdownTest`, `ProblemsKitTest`, `TwoEnginesWindowedGLTest` : adapter à la décision 3 (voir « Questions restantes »).
- Vérification : `mvn -o -q test -pl mightylib-test -am`.

### 3. Extensions JUnit : headless en parallèle, scènes en série
- `MightyEngineTest` : retirer `@Execution(SAME_THREAD)` et le commentaire « One engine per JVM » ; `MightyEngineExtension` : plus de `RequireSequential` ; `RequireSequential` déplacé dans `MightySceneExtension` (scènes seulement), message mis à jour.
- `MightySceneTest` : commentaire et Javadoc (« scene tests run in series on the root thread of JUnit, the GLFW thread »).
- Tests : `EngineExtensionTest` (par l'`EngineTestKit`, parallèle activé, classes `CONCURRENT`) : deux classes `@MightyEngineTest` s'exécutent **en même temps** (latch entre elles, délai borné) ; méthodes d'une classe `@MightyEngineTest` en `CONCURRENT` acceptées ; toutes les classes `@MightySceneTest` sur un seul et même thread ; une classe de scène forcée en `CONCURRENT` refusée avec le message ; l'ancien test du refus des headless devient l'acceptation.
- Fusionnable avec l'étape 2 seulement.

### 4. Test d'acceptation : serveur et client dans une JVM
- Nouveau test du kit `ServerClientKitTest` (`mightylib-test/src/test/java/.../network/` ou `.../test/`) : deux `TestEngine` sans fenêtre sur le thread du test (configurations distinctes), `ServerTcp` créé sous le serveur (`server.run(...)`), `ClientTcp` sous le client, port libre (0) ; messages dans les deux sens, lus entre des `step` des deux moteurs (attente bornée, comme `TcpExchangeTest`) ; aucune ERROR ; les problèmes de chaque moteur ne voient pas ceux de l'autre ; fermeture propre (connexions, puis moteurs).
- Ce test vérifie la décision 6 (aucune vue dans un moteur sans fenêtre).

### 5. Parallèle activé dans le kit, la démo et les exemples
- Poms `mightylib-test/pom.xml`, `demo/pom.xml`, `manual/examples/pom.xml` : `configurationParameters` de Surefire (décision 7), avec un commentaire (pourquoi ici, pas dans `game-parent` ; `mightylib` en série et pourquoi). Garder le lanceur JUnit des tests des extensions (`mightylib-test/pom.xml`, ligne « Tests of the JUnit extensions ») cohérent.
- Audit des classes de test de ces modules (décision 8) : `@Isolated` + commentaire pour chaque classe qui vérifie un état du processus (à chercher : entrées sans moteur émises exprès — `ProblemsKitTest` —, noms ou nombre des moteurs, `EngineProcess`, flux standard, fichier des problèmes, fin de GLFW) ; aucune vérification affaiblie.
- Lancer `package` (poms changés) plusieurs fois (au moins 3) pour débusquer l'instabilité ; mesurer le temps avant/après (noté dans le Bilan) ; vérifier `python tools/coverage.py --quick` puis complet (JaCoCo sous parallèle), `python tools/references.py --module all` (lignes `--[nom] Reference …`), `python tools/manual.py getting-started` (la leçon ne change pas de mode).
- Fusionnable seule après 2–4.

### 6. Manuel
- `manual/en/getting-started/test-your-game.md` (puis `fr`, empreinte de traduction selon `docs/manuel.md`) : section « Run the tests in parallel » : configuration Surefire (bloc de pom), ce qui tourne en parallèle (`@MightyEngineTest`, ses méthodes) et ce qui reste en série (`@MightySceneTest`, sur un thread), une entrée du journal sans moteur vue par tous les tests en cours, `@Isolated` pour un test qui vérifie un état du processus, forks de Surefire en complément, macOS ; plusieurs moteurs dans un test (`run`/`supply`, moteur au repos) avec un extrait tiré d'un exemple testé de `manual/examples` si la page en montre le code (exemple + test à ajouter alors).
- `python tools/manual.py build`, `python -m unittest discover -s tools/tests`.

### 7. Documents
Voir la section suivante (dernière étape, ne supprime pas ce plan).

## Démo
Aucune nouvelle scène : le sujet est le kit. `NetworkScene2D` sert de vérification en jeu de l'étape 1. Le test serveur + client est un test du kit (décision prise).

## Documents à mettre à jour à la fin
- `architecture.md` : « Kit de test » (plusieurs moteurs par thread, repos, `run`/`supply`, contexte GL, moteur gardé, parallèle des headless, scènes en série sur le thread GLFW) ; « Moteur et vue courante » (activation du kit par appel) ; réseau sur le moteur du thread.
- `decisions.md` : réécrire « Un moteur de test par JVM, parallélisme par forks » → nouvel état (tests sans fenêtre en parallèle, tests à fenêtre en série sur le thread GLFW et pourquoi, `@Isolated` pour l'état du processus, forks en complément) : c'est le critère de fin du gros point.
- `later.md` : « Fenêtres », ligne « Fenêtre redimensionnée » : y fondre le rendu par thread de moteur (fenêtres et événements sur le thread GLFW, contexte rendu courant sur le thread du moteur, ~60 fonctions GLFW à renvoyer au thread GLFW, entrées en file ; gain faible pour les tests face aux forks ; à faire si un éditeur rend plusieurs vues en parallèle ou pour le gel de la boucle sous Windows) ; « Kit de test : suites » : tests de `mightylib` en parallèle (audit des écouteurs et statiques du processus), macOS sous JUnit parallèle.
- `debug-tools.md` : si une commande ou un outil change (temps des tests, `coverage.py` sous parallèle).
- `CLAUDE.md` : liste des tests couverts (`TestEngineThreadTest`, `HeadlessTestEngineTest`, `EngineExtensionTest`, `TwoTestEnginesWindowedGLTest`, `ServerClientKitTest`), phrase « Build et vérification » si le temps ou le parallèle des modules change.
- `current.md` : le gros point « État par moteur » est fini : vider le fichier selon `later.md`, « Écrire `current.md` » (le prochain point se discute avec l'utilisateur).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Rendu de chaque moteur sur son thread (tests GL réellement parallèles dans une JVM) → `later.md`, « Fenêtres ».
- Tests de `mightylib` en parallèle → `later.md`, « Kit de test : suites ».
- Parallèle par défaut dans `mightylib-game-parent` → laissé au jeu (manuel).
- `forkCount` du dépôt : non changé ici.

## Questions restantes
- `TwoEnginesWindowedGLTest` vérifie que GLFW est terminé avec le dernier moteur ; avec le moteur gardé désormais ouvert (décision 3), soit le test ferme d'abord le moteur gardé (accès de test du kit), soit il vérifie « GLFW gardé tant qu'un moteur à fenêtres, gardé compris, tourne ». À trancher au début de l'étape 2.

## Modèles recommandés
- Discussion A, étapes 1–4 : **Claude Opus 5.5, effort `high`** (modèle d'activation par thread du kit, portées LIFO, contexte GL, tests de concurrence avec l'`EngineTestKit`).
- Discussion A, étapes 5–7 : **Claude Sonnet 5.5, effort `medium`** (poms, audit `@Isolated`, manuel, docs) ; repasser à Opus si l'audit révèle une instabilité à diagnostiquer.
- Discussion B (`/pr-ml`) : **Claude Opus 5.5, effort `high`** (relire un diff de concurrence au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/tests-paralleles.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/tests-paralleles`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`NetworkScene2D` : serveur et client échangent sans ERROR ; `mvn test` lancé plusieurs fois sans échec instable ; temps des tests avant/après). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/tests-paralleles`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles du « Bilan » : `NetworkScene2D`, stabilité de `mvn test` sur plusieurs passages, temps des tests.

## Bilan
### Fait
- Étape 1 : `CommunicationThread` prend les ressources du moteur du thread (`Engine.current()`).
- Étape 2 : le kit accepte plusieurs moteurs de test, sur un thread ou plusieurs : pile des moteurs ouverts par thread, moteur au repos = dernier démarré encore ouvert, activation par appel (`step`, `frames`, `execute`, `loadUntilDone`, `run`/`supply`, appels du `SceneRunner`) avec le contexte GL de la fenêtre principale, rendu à la sortie ; le moteur gardé par `@MightySceneTest` n'est plus fermé par un autre moteur ; un moteur à fenêtres démarré hors du thread de GLFW est refusé avec la règle des tests de scène.
- Étape 3 : `@MightyEngineTest` sans `@Execution` ni refus ; `@MightySceneTest` en `SAME_THREAD`, refus du `CONCURRENT` pour elle seule.
- Étape 4 : `ServerClientKitTest` (serveur et client sur deux moteurs sans fenêtre du thread du test).
- Étape 5 : parallèle activé dans `mightylib-test`, `demo`, `manual/examples` (propriété `mightylib.test.parallel` de `mightylib-base-parent`, `false` dans le profil `macos-first-thread`) ; `@Isolated` sur `ProblemsKitTest`, `SharedShutdownTest`, `ReferenceImagesTest`, `EngineExtensionTest`, `TwoEnginesWindowedGLTest`.
- Étape 6 : page anglaise `test-your-game.md` (« Run the tests in parallel », « Several engines in one test ») et l'exemple `TwoEnginesTest`.
- Étape 7 : `architecture.md`, `decisions.md`, `later.md`, `debug-tools.md`, `CLAUDE.md`, `current.md` vidé jusqu'à son en-tête.

### Écarts au plan et raisons
- **Correction hors étape : `ClasspathSource`** (commit à part, avant l'étape 5) : une source classpath dans un jar réutilisait le système de fichiers zip enregistré pour le processus, et la source qui l'avait ouvert le fermait ; avec le moteur en jar (`package`), l'arrêt d'un moteur cassait les ressources des autres (`ClosedFileSystemException`, 2 à 6 échecs par passage de `package`, en parallèle comme en série). Chaque source ouvre maintenant son propre système de fichiers du jar (choix de l'utilisateur) ; test `ClasspathSourceTest.twoSourcesOfOneJarAreIndependent`, qui reproduisait l'erreur.
- **Prémisse du plan fausse sur la vue** : « un moteur sans fenêtre n'a pas de vue » ; `Engine` est lui-même une vue, liée par son activation, donc `Views.engine()` marche sous tout moteur activé. Pour que `ServerClientKitTest` vérifie la décision 6, le `ClientThread` est créé dans une tâche d'un worker du client (moteur lié, aucune vue) : contrôle négatif fait (avec `Views.engine()`, le test échoue sur « No current view »).
- **`@Isolated` ne suffit pas** sous JUnit 5.10 : une classe `@Isolated` reste `CONCURRENT` (tâche du pool, sur n'importe quel thread) ; celles qui ont besoin du thread de GLFW ou du moteur gardé (`EngineExtensionTest`, `TwoEnginesWindowedGLTest`) ont aussi `@Execution(SAME_THREAD)`.
- **`TwoEnginesWindowedGLTest`** ferme d'abord le moteur gardé (`KeptEngineClosed`, extension de test du kit : réponse à la question restante) puis vérifie la fin de GLFW avec le dernier moteur.
- **`HeadlessTestEngineTest`** : la vérification de `MainThread.IsMainThread()` sans moteur est retirée (elle dépend de tout le processus : vraie seulement si aucun moteur ne tourne, faux sous l'exécution parallèle).
- **`LayeredTextureLoaderTest` (démo)** lit les problèmes de son moteur au lieu de capturer `System.err` : le moteur gardé d'une console garde le flux d'origine (`LogCapture`), la capture ne voyait rien quand il tournait.
- **`RealDevicesKitTest`** vérifie l'état sans moteur sur un thread neuf (le thread du test porte le moteur au repos).
- **Page française** de `test-your-game.md` non traduite : elle était déjà en retard sur l'anglaise avant cette branche ; laissée à la traduction en lot (`later.md`, « Pages du manuel »).
- **`NetworkScene2D`** n'utilise pas `CommunicationThread` (elle crée `ServerTcp`/`ClientTcp` directement) : la vérification en jeu de l'étape 1 n'exerce pas le changement ; c'est `ServerClientKitTest` qui le couvre.

### Vérifié
- `mvn -o -q test` vert à chaque étape ; `package` : trois passages en parallèle (108 s, 99 s, 100 s) et un en série (`-Dmightylib.test.parallel=false`, 107 s), tous verts, après la correction de `ClasspathSource`.
- Temps de `mvn test` (compilation comprise) : 1 min 50 en série avant la branche ; 1 min 25 à 1 min 45 en parallèle. Gain faible : `mightylib` (en série) et les tests de scène (en série sur le thread de GLFW) dominent.
- `python tools/coverage.py --quick` (34 s) et complet (83 s, tests GL compris sous l'exécution parallèle) : 85 % des lignes, au-dessus du plancher de 84 %.
- `python tools/references.py --update --module all` : toutes les références de la machine (`windows-nvidia`, démo et kit) inchangées, lignes `--Reference …` lues.
- `python tools/manual.py getting-started` : le jeu de la leçon se construit et passe ses tests.
- `TwoEnginesTest` vert ; `python tools/manual.py build` (construction stricte, Javadoc comprise) et `python -m unittest discover -s tools/tests` (124 tests) verts.
- `scenario.py "scene NetworkScene2D" wait-loaded "?gl summary"` à l'étape 1 : aucune ERROR.

### À vérifier à la main
- `NetworkScene2D` : serveur et client échangent sans ERROR (`python tools/scenario.py "scene NetworkScene2D" wait-loaded "?gl summary"`).
- Stabilité : `mvn test` (ou `package`) lancé plusieurs fois sans échec instable, en particulier sur une autre machine et sur la CI (Mesa llvmpipe, moins de cœurs).
- Temps des tests avant/après sur la CI (job `test`, environ 2 min 10 au 2026-11-27).
