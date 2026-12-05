# Plan — Journal par moteur

**Statut : validé.**

Objectif « Journal » du gros point « État par moteur » (`docs/current.md`) : `Logger` reste le canal du processus, mais seuils, écouteurs, catégories vues et `glErrorCheck` deviennent l'état de chaque moteur ; chaque entrée porte son moteur.

Décisions prises :
1. Une entrée écrite sans moteur (thread du jeu, gestionnaire d'exceptions de la JVM, entre deux pas de la boucle) est donnée à **chaque moteur en cours**, marquée « sans moteur », et aux écouteurs du processus.
2. Seuils par moteur, par `engine.log()` (`setLevel`, `isEnabled`…) ; **aucun seuil statique** : `Logger.SetLevel`, `GetLevel`, `CategoryLevels`, `KnownCategories`, `ResetLevels`, `setGLErrorCheck` sont supprimés (changement cassant permis).
3. Nom du moteur : `EngineConfig.setName` (défaut : nom du projet ; suffixe `#2`, `#3`… si un moteur en cours a déjà ce nom) ; `LogEntry.engine()` rend ce nom (pas l'`Engine` : un moteur arrêté n'est pas retenu, lisible dans un fichier), `null` sans moteur ; la ligne `--` est préfixée par `[nom] ` seulement quand au moins deux moteurs tournent.
4. `glErrorCheck` par moteur ; `Logger.isGLErrorCheck()` lit celui du moteur du thread, vrai sans moteur.
5. La capture des flux standard (`LogCapture`) et le fichier des problèmes (`-Dmightylib.problems.file`) sont réservés par un moteur à la fois (modèle `EngineProcess.claim…`) ; les autres moteurs le disent par un `INFO`, leur console ne montre que leurs entrées du canal, ils n'ont pas de fichier des problèmes.
6. Écouteurs du processus gardés : `Logger.AddListener`/`RemoveListener` (statiques) reçoivent toutes les entrées de tous les moteurs et celles sans moteur ; les écouteurs d'un moteur s'inscrivent par `engine.log().addListener`.
7. Entrée sans moteur : chaque moteur en cours la filtre par ses seuils pour ses écouteurs ; la ligne `--` est imprimée une fois si au moins un moteur la laisse passer ; sans moteur en cours, seuil `Logger.DEFAULT_LEVEL` (`INFO`). `Logger.isEnabled` sans moteur suit la même règle.
8. Marque « sans moteur » : à partir de deux moteurs en cours, `--[no engine] ` ; dans `latest.log`, `(thread, no engine)` ; dans le JSON des problèmes, `"engine": null`.
9. Pas de nouvelle scène : vérification par `TwoEnginesScene` (second moteur de la démo) et un test à deux moteurs sans fenêtre.
10. Lier un thread du jeu à son moteur (`engine.bind(Runnable)` ou équivalent) : hors périmètre, noté dans `later.md`.

## Pour démarrer
- Lire : `docs/architecture.md`, sections « Moteur et vue courante » et « Journal et problèmes (`Logger`) » ; `docs/decisions.md`, lignes « Plusieurs `Engine` par processus », « Un moteur de test par JVM », « `Logger` statique », « Un seul canal à niveaux », « Fichier du journal texte par session » ; `docs/debug-tools.md`, commandes `log`, `problems`, `engines` ; `docs/current.md` (objectif « Journal »).
- Branche de sujet depuis `dev` : `feature/journal-par-moteur`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- `mightylib/src/main/java/io/github/mightycode/mightylib/utils/Logger.java` : tout est statique : `globalLevel`, `CATEGORY_LEVELS`, `SEEN_CATEGORIES`, `LISTENERS` (`CopyOnWriteArrayList`), `DISPATCHING` (garde contre la boucle d'un écouteur qui écrit), `glErrorCheck`. `Log` décide `shown = isEnabled(level, category)`, imprime par `LoggerStreams` (`Print`, ligne et pile ensemble), puis crée une `LogEntry` donnée aux écouteurs (`ILogListener.onLog` ; `receivesAllProblems` : un `WARNING` sous son seuil leur est quand même donné). Un écouteur qui lève est retiré.
- `utils/LogEntry` (public, `final`) : niveau, catégorie, message, exception, nom du thread, instant.
- `main/Engine.java`, `setupCore` (≈ l. 580-615) : `problems.install()`, `problemFile.install()` hors kit, puis `Logger.ResetLevels()` + seuils de `EngineConfig` (`getLogLevel`, `getCategoryLogLevels`, option `-Dmightylib.logs.level` par `utils/internal/LogLevels`, élément invalide = WARNING), `LogFile.install`, `Logger.setGLErrorCheck(config.isOpenGLErrorCheck())`, `LogCapture.install(consoleLog)` + `Logger.AddListener(consoleLogListener)`. `shutdown` (≈ l. 1100) retire tout et appelle `Logger.ResetLevels()`.
- Écouteurs du moteur, tous inscrits sur le canal statique : `utils/internal/LogFile`, `utils/internal/ProblemLog` (commande `problems`), `utils/internal/ProblemFile` (JSON : `level`, `category`, `message`, `thread`, `error`), écouteur de la console (`consoleLogListener` vers `ConsoleLog`). Du kit : `mightylib-test/.../test/ProblemRecorder` ; `TestEngine` (≈ l. 201) pose la catégorie `test` à `INFO` ; `mightylib-test/.../main/KitEngineAccess` (l. 74) remet `setGLErrorCheck(true)`.
- `utils/enginecommand/internal/LogGenCom` (commande `log`) lit et écrit les statiques (`GetLevel`, `CategoryLevels`, `KnownCategories`, `SetLevel`, `ResetLevels`).
- `console/internal/LogCapture` (statique) : `System.setOut/Err` vers la `ConsoleLog` d'un moteur ; un second moteur avec console désinstalle celle du premier. `utils/internal/LoggerStreams` : flux réels pendant la capture (reste du processus). `Commands` (l. 441) écrit le résultat d'une commande par `LogCapture.rawOut/rawErr`.
- Moteur du thread : `Engine.currentOrNull()` (`utils/internal/ThreadValue`, sans allocation), posé pendant chaque pas d'un moteur (setup, tick, frame, arrêt, rappels de ses fenêtres), ses tâches des workers, ses threads dédiés (`EngineThreads`, réseau, debug), le rappel des messages du pilote GL, le thread d'un test du kit. Vide : threads du jeu, entre deux pas de `EngineLoop`, gestionnaire par défaut `TO_LOGGER` sur un thread du jeu. Le rappel d'erreur GLFW (`main/GLFWErrors`) est du processus : une erreur pendant la lecture des événements est attribuée au moteur qui lit.
- `main/EngineProcess` : moteurs en cours (`ENGINES`, `engines()` rend une copie, `runningEngines()`), réservations `claimPlayerDataFolder`, `claimDebugPort`, `claimStandardInput`, `releaseResources`. `EnginesGenCom` (commande `engines`) liste les moteurs.
- `Logger.isGLErrorCheck()` est lu dans 10 fichiers (chemins chauds de dessin) ; `Logger.isEnabled` dans `GLElement`, `SceneManager` : ces appels ne changent pas, seule leur résolution change.
- Outils : `tools/references.py` lit `^--Reference key: …` et `^--Reference (updated|unchanged)` (un préfixe `[nom] ` casserait ces regex dès que deux moteurs tournent dans une JVM de test, cas de l'objectif « Acceptation ») ; `tools/scenario.py` lit le fichier des problèmes (un seul moteur).
- Tests qui touchent l'état statique : `LoggerTest`, `LogLevelOptionTest`, `LogGenComTest`, `LogFileTest`, `ProblemFileTest`, `ConsoleLogTest`, `HeadlessEngineTest` (seuils du moteur jusqu'à son arrêt), `ProblemsKitTest`, `HeadlessTestEngineTest`, `TwoEnginesWindowedGLTest`, `EngineProcessResourcesTest`, et une douzaine qui s'inscrivent par `Logger.AddListener` pour lire les problèmes (inchangés : écouteurs du processus).
- Manuel : aucune page sur le journal (elle viendra avec « pages du manuel des systèmes existants », `later.md`) ; la Javadoc de `Logger`, `LogEntry`, `ILogListener` est publiée.
- Modèles extérieurs : MDC de logback/log4j2 (contexte par thread, destinations triées par `SiftingAppender` ; écueil : contexte à nettoyer à la main) ; `LoggerContext` par application de log4j2 (lié au classloader, lourd) ; Bevy (un abonné `tracing` global par processus, un second `LogPlugin` panique). Notre modèle : MDC sans nettoyage, le moteur du thread étant posé par l'activation.

## Décisions
- `Logger` garde l'envoi statique (`Debug`, `Info`, `Warn`, `Error`, `Log`, `LogException`, `CheckOpenGLError`), `isEnabled`, `isGLErrorCheck`, `AddListener`/`RemoveListener` (processus), les catégories `CATEGORY_*` et `DEFAULT_LEVEL` ; tout le reste de son état statique disparaît. Résolution par `Engine.currentOrNull()` : une lecture de `ThreadValue` par message.
- État par moteur : classe publique `final` `utils/EngineLog` (nom à confirmer à l'implémentation s'il entre en conflit), créée avec le moteur, atteinte par `Engine.log()` ; elle porte le seuil global et les seuils par catégorie (`getLevel`, `setLevel`, `categoryLevels`, `knownCategories`, `resetLevels`, `isEnabled`), les catégories vues, `isGLErrorCheck`/`setGLErrorCheck`, les écouteurs du moteur (`addListener`/`removeListener`, `CopyOnWriteArrayList`). Thread : lu de partout, écrit de partout (volatile / `ConcurrentHashMap`, comme aujourd'hui). Plus de remise à zéro au `shutdown` : l'état meurt avec le moteur.
- Les réglages de `EngineConfig` (`setLogLevel`, `setLogLevel(catégorie, …)`, `setOpenGLErrorCheck`) et l'option `-Dmightylib.logs.level` (lue par chaque moteur pour lui-même) sont appliqués à `engine.log()` au début de `setupCore`, comme aujourd'hui.
- Envoi d'une entrée avec moteur : seuils de son moteur ; ligne `--` ; écouteurs de son moteur puis du processus. Sans moteur : décision 7, données à chaque moteur en cours (chacun avec ses seuils, `receivesAllProblems` compris) puis au processus. La liste des moteurs en cours est lue sans copie ni allocation : `EngineProcess` publie un tableau `volatile` remplacé au démarrage et à l'arrêt d'un moteur.
- `DISPATCHING` (garde contre la boucle) reste par thread, commun à tous les écouteurs.
- `LogEntry` gagne `engine()` (nom, `null` sans moteur) ; son constructeur public prend ce nom.
- Nom du moteur : `EngineConfig.setName(String)` (défaut `getProjectName()`), `Engine.name()` attribué au démarrage par `EngineProcess` (unique parmi les moteurs en cours, suffixe `#N`), stable jusqu'à l'arrêt ; affiché par `engines`.
- Préfixe : `--[nom] message` quand `runningEngines() >= 2` au moment de l'envoi ; sinon `--message` inchangé. `tools/references.py` accepte un préfixe facultatif.
- `LogCapture` réservée par le premier moteur qui l'installe (`EngineProcess.claimStandardStreams`), rendue à son arrêt ; `ProblemFile` réservé de même (`claimProblemFile`) ; les autres moteurs : `INFO` `engine` qui nomme le moteur qui la tient.
- Kit : `ProblemRecorder` devient un écouteur de son moteur (il voit ses entrées et celles sans moteur) ; seuil de `test` et `glErrorCheck` posés sur `engine.log()`. Les refus du kit (second moteur, exécution parallèle) restent : objectif « Acceptation ».

## Étapes
Un commit par étape. Les étapes 2 et 3 forment le cœur ; chacune compile et passe les tests seule.

1. **Nom du moteur** — `EngineConfig.setName`, `Engine.name()`, attribution unique dans `EngineProcess` (`engineStarted`), tableau `volatile` des moteurs en cours (lecture sans allocation, utilisé à l'étape 3), commande `engines` (nom dans le message et les `data`). Tests : deux moteurs sans fenêtre de même projet = `x` et `x#2` ; nom libéré à l'arrêt (un troisième reprend `x#2`… ou `x` si le premier s'est arrêté) ; nom donné par la configuration ; `EnginesGenComTest` complété. Fusionnable seule.
2. **Seuils et `glErrorCheck` par moteur** — `utils/EngineLog`, `Engine.log()` ; `Logger.isEnabled`/`isGLErrorCheck`/`Log` résolus sur le moteur du thread (sans moteur : décision 7, la partie « écouteurs » vient à l'étape 3) ; statiques supprimés ; `Engine.setupCore` et `shutdown` (plus de `ResetLevels`), `LogLevels`, `LogGenCom` (son moteur : `engine.log()`), `TestEngine`, `KitEngineAccess` ; tests migrés (`LoggerTest`, `LogLevelOptionTest`, `LogGenComTest`, `HeadlessEngineTest`, `HeadlessTestEngineTest`…). Nouveaux tests (sans GL) : deux moteurs sans fenêtre sur deux threads, seuils différents, chacun ne voit que les siens ; `glErrorCheck` différent par moteur ; sans moteur : `isEnabled` vrai si un moteur en cours laisse passer, `DEFAULT_LEVEL` sans moteur ; `isEnabled` n'alloue rien (`Allocations` si accessible à la bibliothèque, sinon mesure du test existant).
3. **Écouteurs par moteur** — écouteurs de `EngineLog` ; `LogEntry.engine()` ; envoi : moteur puis processus, ou chaque moteur en cours puis processus pour une entrée sans moteur ; `LogFile`, `ProblemLog`, `ProblemFile`, écouteur de la console, `ProblemRecorder` inscrits sur leur moteur. Tests : deux moteurs, chacun ses entrées dans ses écouteurs ; entrée sans moteur vue par les deux (chacun selon son seuil, `WARNING` sous seuil pour `receivesAllProblems`) ; écouteur du processus voit tout ; écouteur qui lève retiré de sa liste seulement ; écouteur qui écrit pendant la réception : pas de boucle ; `ProblemsKitTest` : problème d'un autre moteur non vu par le test ; aucune allocation quand ni le moteur ni le processus n'ont d'écouteur.
4. **Lignes** — préfixe `[nom] ` / `[no engine] ` à partir de deux moteurs ; `LogFile` : `(thread, no engine)` pour une entrée sans moteur ; `ProblemFile` : champ `engine` ; `tools/references.py` : préfixe facultatif dans ses deux regex (et test Python s'il en existe un pour ces regex). Tests : ligne inchangée avec un moteur, préfixée avec deux (sortie capturée comme dans `LoggerTest`), `LogFileTest`, `ProblemFileTest`.
5. **Réservations** — `LogCapture` et `ProblemFile` réservés par un moteur (`EngineProcess.claimStandardStreams`, `claimProblemFile`, rendus par `releaseResources`) ; `INFO` pour les autres. Tests dans `EngineProcessResourcesTest` : second moteur avec console = pas de capture, `INFO` ; capture du premier intacte ; reprise après l'arrêt du premier.
6. **Docs et vérification en jeu** — documents ci-dessous ; vérification : `python tools/scenario.py "scene TwoEnginesScene" wait-loaded "input key L" "wait 2" "?engines" "?log level"` (noms des deux moteurs) ; dans la console du second moteur, `log level debug` ne change que lui (`?log level` dans chacun) ; lignes du second préfixées par `[<nom>#2]` dans le terminal ; `problems` de chaque moteur ne compte que les siens.

## Démo
Pas de nouvelle scène : `TwoEnginesScene` lance déjà un second moteur de la démo. Mettre à jour sa Javadoc (« Check: ») avec la vérification du journal par moteur si elle s'y prête.

## Documents à mettre à jour à la fin
- `architecture.md` : « Journal et problèmes (`Logger`) » (canal du processus, `EngineLog`, entrée sans moteur, préfixe et marque, écouteurs du processus et du moteur, réservations de la capture et du fichier des problèmes), « Moteur et vue courante » (`engine.log()`, `Engine.name()`).
- `decisions.md` : « `Logger` statique » réécrit (canal du processus, état par moteur, entrée sans moteur donnée à chaque moteur, pourquoi pas un `LoggerContext` par moteur) ; « Plusieurs `Engine` par processus » et « Un moteur de test par JVM » : `Logger` retiré de ce qui reste du processus (le kit garde ses refus jusqu'à l'objectif « Acceptation »).
- `debug-tools.md` : commandes `log` et `problems` (leur moteur), `engines` (nom), préfixe des lignes, fichier des problèmes réservé, `references.py`.
- `later.md` : API publique pour lier un thread du jeu à un moteur (activation : moteur, vue, contexte OpenAL ; ses entrées du journal attribuées).
- `current.md` : supprimer l'objectif « Journal » ; ajuster l'introduction du gros point (« le journal reste du processus » n'est plus vrai).
- `CLAUDE.md` : liste des tests couverts (`LoggerTest` et la description du canal, nouveaux tests du journal par moteur, nom du moteur, réservations).
- Javadoc publiée de `Logger`, `LogEntry`, `ILogListener`, `EngineLog`, `Engine.log()`/`name()`, `EngineConfig.setName`.
- Supprimer ce plan.

## Hors périmètre
- Lever les refus du kit, tests en parallèle, exécution parallèle par défaut : objectif « Acceptation » de `current.md`.
- Lier un thread du jeu à un moteur : `later.md` (étape 6).
- Console qui relit le fichier du journal, filtres par source : « Journal à grande échelle » de `later.md`.
- Page du manuel sur le journal : « pages du manuel des systèmes existants » de `later.md`.
- Attribution d'une erreur GLFW au moteur qui lit les événements, même si elle concerne la fenêtre d'un autre : gardée (GLFW ne dit pas la fenêtre).

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étape 1 : Claude Opus 5.5, effort `medium` (petite API, attribution unique).
- Étapes 2 et 3 : Claude Opus 5.5, effort `high` (modèle durable du canal, chemin chaud sans allocation, concurrence, migration de nombreux tests).
- Étapes 4 et 5 : Claude Opus 5.5, effort `medium` (formats de lignes, réservations sur le modèle existant).
- Étape 6 (docs) : Claude Sonnet 5.5, effort `medium` (rédaction guidée par la liste).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff transverse, concurrence et API publique à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/journal-par-moteur.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/journal-par-moteur`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`TwoEnginesScene` : touche L, console du second moteur, `log level debug` dans un seul moteur, préfixe des lignes dans le terminal, `problems` de chaque moteur). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/journal-par-moteur`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan » : `TwoEnginesScene` (L, console du second moteur, `log level debug` dans un seul moteur, préfixe des lignes, `problems` de chaque moteur).

## Bilan
### Fait (un commit par étape)
1. Nom du moteur : `EngineConfig.setName`/`getName`, `Engine.name()` (suffixe `#2`, `#3`… donné par `EngineProcess.engineStarted`, gardé après l'arrêt), tableau `volatile` des moteurs en cours (`EngineProcess.runningEnginesArray`, `MainAccess.engine().runningEngines()`), nom dans `engines` (message et `data.name`, projet entre parenthèses s'il diffère).
2. `utils/EngineLog` (`engine.log()`, créé par `utils/internal/LogAccess`) : seuils, catégories vues, `glErrorCheck` ; `Logger` résolu par le moteur du thread ; statiques supprimés ; `LogGenCom` sur `Engine.current().log()` ; `TestEngine` pose `test` sur son moteur ; `KitEngineAccess.resetProcessState` supprimé.
3. Écouteurs de `EngineLog` ; `LogEntry.engine()` (constructeur à 7 arguments) ; envoi moteur puis processus, ou chaque moteur en cours puis processus ; `LogFile.install(log, dossier)`, `ProblemLog.install(log)`, `ProblemFile.install(log)`, console, `ProblemRecorder.install(log)` (installé juste après la création du moteur du kit).
4. Préfixe `--[nom] ` / `--[no engine] ` à partir de deux moteurs en cours ; `LogFile` : `(thread, no engine)` ; `ProblemFile` : champ `engine` ; `tools/references.py` : préfixe facultatif, nouveau `tools/tests/test_references.py`.
5. `EngineProcess.claimStandardStreams`/`claimProblemFile` (rendent le moteur qui tient la ressource), rendus par `releaseResources` ; INFO `engine` qui nomme le moteur qui la tient ; `ProblemFile.isAsked()`.
6. Docs (`architecture.md`, `decisions.md`, `debug-tools.md`, `later.md`, `current.md`, `CLAUDE.md`), Javadoc de `TwoEnginesScene`.

### Écarts au plan et raisons
- Étape 3 : le test a trouvé qu'une entrée sans moteur de niveau `INFO`, sous le seuil d'un moteur, atteignait ses écouteurs de problèmes ; `Dispatch` ne donne plus à un écouteur de problèmes qu'un problème sous le seuil (corrigé dans le commit de l'étape).
- Étape 5 : un défaut existant corrigé au passage, faute de quoi la réservation n'avait pas de sens : l'arrêt d'un second moteur avec console retirait la capture du premier (`LogCapture.uninstall` inconditionnel) ; seul le moteur qui la tient la retire.
- Étape 5 : le fichier des problèmes n'est réservé que si la propriété est donnée (`ProblemFile.isAsked`), sinon chaque second moteur dirait un INFO inutile.
- `LogGenCom` lit `Engine.current()` et non `Views.engine()` (une commande s'exécute sous l'activation de son moteur ; `Views.engine()` exigeait une vue).
- Démo : `TwoEnginesScene` garde un second moteur d'un autre nom de projet (`Java-MightyLibrary (second engine)`) : ses lignes sont préfixées de ce nom, pas de `#2` (le suffixe est vérifié par `EngineNameTest` et `EngineLogTest`).
- Relevé en passant, noté dans `later.md` (« Bugs relevés en passant ») : avec le second moteur de `TwoEnginesScene`, `scenario.py` ne fait pas quitter le jeu (tué après 15 s), déjà le cas sur `dev`.
- Plancher de couverture (`tools/coverage_floor.json`) non relevé : `tools/coverage.py` complet non lancé.

### Vérifié et comment
- `mvn -o -q test` complet (bibliothèque, kit, démo, exemples du manuel) vert après chaque étape ; `python -m unittest discover -s tools/tests` vert ; `python tools/manual.py build` sans avertissement (Javadoc publiée de `Logger`, `LogEntry`, `ILogListener`, `EngineLog`, `Engine.log()`/`name()`, `EngineConfig.setName`).
- En jeu, `scenario.py` sur `TwoEnginesScene` + `input key L` : `?engines` (noms), `log level debug --category gl` puis `?log level` (seuil du premier moteur), `?problems` et `?log file`, `log \[ 8` (lignes du second préfixées `--[Java-MightyLibrary (second engine)]`), `log (captured|problem.file)` (INFO des deux réservations dans le second moteur).

### À vérifier à la main (`TwoEnginesScene`)
- L lance le second moteur ; dans le terminal, les lignes des deux moteurs sont préfixées de leur nom.
- Console du second moteur (`²` dans sa fenêtre) : elle ne montre que les messages de son journal (pas la sortie brute du processus) ; `log level debug` n'y change que lui (`log level` dans chaque console).
- `problems` dans chaque console : chacun ne compte que les siens.
- Fermer la fenêtre du second moteur : la console du premier copie toujours la sortie standard.
