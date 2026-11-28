# Journal à niveaux, fichier du journal, console par niveau ; bugs relevés (`ScrollList`, pool `Workers`)

**Statut : validé.**

Décisions prises :
- `ELogLevel` = `DEBUG` < `INFO` < `WARNING` < `ERROR` ; `DEBUG` coupé par défaut.
- Un seul canal, `Logger`, pour tous les niveaux ; seuil global + seuil par catégorie, appliqués dans `Logger.Log` avant l'impression et les écouteurs.
- Les écouteurs de problèmes (`problems`, `ProblemFile`, kit de test) ne gardent que `WARNING` et plus.
- Tous les `System.out` directs de la bibliothèque et de la démo passent par `Logger` ; `NoDirectStdoutTest` et la garde de la démo l'imposent.
- Fichier du journal actif par défaut : `logs/latest.log` du dossier du joueur + 4 sessions précédentes ; texte lisible, canal `Logger` à partir du seuil ; 10 Mo au plus, puis arrêt ; coupé par le kit de test.
- La console écoute `Logger` et range ses lignes par niveau (couleur, seuil affiché `console level`) ; `Logger` écrit alors sur le flux réel (pas de doublon par `LogCapture`).
- `ScrollList` : la molette sélectionne la ligne venue sous la souris.
- Pool `Workers` : les tests qui le créent l'arrêtent ; `Workers.start` envoie une `ERROR` si un pool d'une autre taille existe.
- Pas d'étape `current.md` (le point tient dans une branche) ; pas de scène de démo.

## Pour démarrer
- Lire : `CLAUDE.md` (conventions de logs, tests), `docs/architecture.md` (sections du canal des problèmes `Logger`, console, `PlayerData`, `Workers`), `docs/debug-tools.md` (commandes `problems`, `console`, fichier des problèmes), `docs/decisions.md` (canal des problèmes), `docs/later.md` (« Journal et problèmes : suites », « Bugs relevés en passant » : `ScrollList`, pool des workers).
- Branche de sujet depuis `dev` : `feature/journal-niveaux`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- `mightylib/.../utils/ELogLevel.java` : `WARNING`, `ERROR` seulement.
- `mightylib/.../utils/Logger.java` : `Error`/`Warn`/`LogException` → `Log(level, category, message, error)` : imprime `"--" + message` sur `System.err` (pile d'appels comprise, sous verrou du flux), puis `LogEntry` aux écouteurs (`CopyOnWriteArrayList`, garde de réentrance par thread, écouteur qui lève retiré). Catégories `CATEGORY_*` (engine, gl, sound, resources, shaders, input, config, playerData).
- Écouteurs : `utils/internal/ProblemFile` (JSON par ligne, propriété `mightylib.problems.file`, lu par `tools/scenario.py`), `utils/internal/ProblemLog` (commande `problems`), `mightylib-test/.../ProblemRecorder` (kit : ERROR non annoncé = échec, WARNING gardés).
- Informations : 115 `System.out.print*` dans 35 fichiers de la bibliothèque (23 dans `main/Engine.java` ; `TableDebug` 11, `network/ClientTcp` 10, `GenDeleteResources` 9…). Certains sont des dumps (`TableDebug`, `KeyTree`/`KeyTreeNode`, `WaveCollapseRules`, `GenDeleteResources`, `NodesRenderer`, `Mesh` ligne ~514), d'autres des messages verbeux (`GLElement` « Loading gl », « Gl Elements Unloading »), plusieurs sont en commentaire. 17 dans `demo/src/main/java`.
- Console : `console/internal/LogCapture` copie `System.out`/`System.err` dans `ConsoleLog` (types `OUT`/`ERR`, vus par `DEV`) ; `ConsoleLog.EType` = `OUT, ERR, COMMAND, RESULT, ERROR, DATA, MESSAGE` ; `Console.setLogsShown` cache ou montre `OUT` et `ERR` ensemble ; `ConsoleLayout` filtre par `hiddenTypes` et version par type et niveau de lecteur.
- `main/Engine.java` : `PlayerData` créé ~l. 350, `LogCapture.install` ~l. 363, `ProblemFile` champ ~l. 211, `playerData.shutdown` ~l. 757, `LogCapture.uninstall` ~l. 787.
- `main/PlayerData.java` : écritures de fichiers entiers (dernière version seulement), `resolve(path)` donne le chemin d'un fichier du dossier ; pas d'ajout en fin de fichier.
- `main/EngineConfig.java` : `setPlayerDataFolder`… (réglages du moteur).
- `graphics/gui/ScrollList.java` ~l. 220-270 : la molette appelle `scrollTo`, le survol est recalculé mais seule la condition `(mouseMoved || clicked)` sélectionne.
- `main/Workers.java` : `start(count)` ne fait rien si le pool existe ; sans `MainLoop`, le pool est créé à la taille par défaut au premier usage (`ResourcesManualTest` et d'autres tests sans moteur ne l'arrêtent pas).
- Tests existants : `LoggerTest`, `LoggerPrefixTest`, `NoDirectStderrTest`, `DemoNoDirectStderrTest`, `ProblemsGenComTest`, `ProblemFileTest`, `ProblemsKitTest`, `ConsoleLogsOptionTest`, tests de `console/internal` (`ConsoleLog`, `LogCapture`, `ConsoleLayout`), `ScrollListGLTest`, `WorkersTestAccess`, `HeadlessEngineTest`.
- Ailleurs : Godot (`user://logs/godot.log`, un fichier par session, 5 gardés, plantage dans le même fichier, coupable) ; Unity (`Player.log` + `Player-prev.log`) ; libGDX et Bevy : `DEBUG` sous `INFO`, coupé par défaut ; Bevy : filtre par module (`RUST_LOG`).

## Décisions
- Ordre des niveaux : `DEBUG`, `INFO`, `WARNING`, `ERROR` (l'ordinal sert à comparer) ; Javadoc de chaque valeur.
- `Logger.Info(category, message)`, `Logger.Debug(category, message)` ; `Logger.isEnabled(level, category)` pour ne pas construire le texte d'un message coupé (coût d'un `DEBUG` coupé : une recherche dans une table, aucune allocation).
- Seuil par défaut `INFO`. Seuils par catégorie dans une table concurrente ; la catégorie sans seuil prend le seuil global. Propriété `-Dmightylib.logs.level=<niveau>[,<catégorie>=<niveau>…]` (ex. `info,resources=debug`) ; `EngineConfig.setLogLevel(ELogLevel)` et `setLogLevel(String category, ELogLevel)` ; valeur invalide = WARNING et seuil par défaut.
- Impression : `INFO` et `DEBUG` sur la sortie standard, `WARNING` et `ERROR` sur l'erreur standard, même ligne qu'aujourd'hui (`--` + message). Sous `LogCapture`, `Logger` imprime sur les flux réels (passerelle interne, pas de méthode publique nouvelle sur `Logger`) : la console reçoit l'entrée par son écouteur, une seule fois.
- `ProblemLog`, `ProblemFile`, `ProblemRecorder` ignorent ce qui est sous `WARNING`.
- Migration : chaque message prend sa catégorie (`CATEGORY_*` existantes ; ajouter `CATEGORY_SCENES`, `CATEGORY_NETWORK` si besoin) et son niveau (`INFO` pour l'état utile : démarrage, fenêtres, services, lots ; `DEBUG` pour le verbeux : chargement/déchargement de chaque élément GL). Les dumps prennent un `PrintStream` ou rendent une `String` ; les `System.out` en commentaire sont supprimés. Plus de préfixe `--` dans le message (`LoggerPrefixTest`).
- Garde : `NoDirectStdoutTest` (même principe que `NoDirectStderrTest`) ; démo : `DemoNoDirectStderrTest` étendu à `System.out` (renommé `DemoNoDirectOutputTest`), catégorie `demo` (constante de la démo).
- Fichier du journal (`utils/internal/LogFile`, écouteur comme `ProblemFile`) : `<dossier du joueur>/logs/latest.log`. À l'ouverture, l'ancien `latest.log` est renommé `yyyy-MM-dd_HH-mm-ss.log` (date de sa dernière modification) et seuls les 4 plus récents sont gardés. Installé juste après la création de `PlayerData`, fermé à la toute fin de l'arrêt (après `playerData.shutdown`). Écriture sur le thread appelant dans un `BufferedWriter` sous verrou ; vidage à chaque `WARNING`/`ERROR`, à un `INFO`/`DEBUG` si le dernier vidage date de plus d'une seconde, et à la fermeture (un plantage passe par une `ERROR` : le fichier est à jour). Ligne : `2026-11-28 14:03:12.345 INFO  [resources] (main) message`, puis la pile d'appels. À 10 Mo, une dernière ligne dit que le fichier est plein, plus rien n'y est écrit. Échec d'ouverture ou d'écriture = WARNING imprimé (pas de boucle : garde de réentrance existante).
- Réglages : `EngineConfig.setLogFile(boolean)`, `setLogFileCount(int)` (défaut 5), `setLogFileMaxBytes(long)` (défaut 10 Mo) ; `-Dmightylib.logs.file=false` ; le kit de test le coupe par défaut (réactivable par sa configuration).
- Console : `ConsoleLog.Line` porte son `ELogLevel` (nouveau type `LOG`, vu par `DEV` comme `OUT`/`ERR`) ; couleur par niveau dans `ConsoleLayout` ; `console level <niveau>` = seuil affiché (défaut `INFO`) ; `console logs` montre ou cache la sortie du programme (`OUT`, `ERR` et `LOG`).
- Commande `log` (DEV, espace du moteur) : `log level` (seuils : global et par catégorie, `data` JSON), `log level <niveau> [--category <c>]`, `log level reset [--category <c>]`, `log file` (chemin du fichier courant, taille, plein ou non) ; syntaxe déclarée, complétion des niveaux et des catégories connues.
- `ScrollList` : une molette qui fait défiler la liste sous la souris sélectionne la ligne survolée (comme un mouvement de la souris) ; Haut/Bas repartent de cette ligne.
- `Workers.start(count)` : pool existant d'une autre taille = `ERROR` (catégorie engine) qui dit la taille gardée ; les tests sans moteur qui créent le pool l'arrêtent (`WorkersTestAccess.stop`, `@AfterAll` ou extension commune).

## Étapes (un commit chacune)
0. **Le plan** tel quel.
1. **Niveaux et seuils** : `ELogLevel`, `Logger.Info/Debug/isEnabled`, seuils global et par catégorie, propriété, `EngineConfig`, impression par niveau, filtre `≥ WARNING` de `ProblemLog`/`ProblemFile`/`ProblemRecorder`. Tests : `LoggerTest` (ordre, seuil global, par catégorie, retour au global, sous le seuil rien n'est imprimé ni envoyé, `isEnabled`, propriété valide et invalide), `ProblemsGenComTest`, `ProblemFileTest`, `ProblemsKitTest` (un `INFO` n'est pas un problème).
2. **Commande `log`** : `utils/enginecommand/internal/LogGenCom` (ou à côté de `problems`) ; test `LogGenComTest` (liste, changement, `reset`, catégorie inconnue acceptée, niveau invalide refusé, complétion). `log file` arrive à l'étape 4.
3. **Migration de la bibliothèque** : tous les `System.out` → `Logger.Info/Debug` ou dumps sur `PrintStream`/`String` ; `NoDirectStdoutTest`. Vérifier en jeu : `python tools/scenario.py "scene Scene2D" wait-loaded "log level debug --category gl"` (lignes `DEBUG` de chargement visibles), puis sans : seules les `INFO`.
4. **Migration de la démo** : ses 17 `System.out`, catégorie `demo`, `DemoNoDirectOutputTest`. Peut être fusionnée avec l'étape 3 si petite.
5. **Fichier du journal** : `LogFile`, réglages, installation et fermeture dans `Engine`, coupure par le kit, `log file`. Tests sans GL `LogFileTest` (rotation : 5 gardés, le plus ancien supprimé, noms par date ; format d'une ligne et de sa pile ; seuil ; vidage sur `ERROR` ; plafond et dernière ligne ; fermeture ; échec d'ouverture = WARNING) ; `HeadlessEngineTest` (fichier créé dans le dossier du joueur, fermé après les écritures du joueur ; propriété `false`). Vérifier : deux lancements de `scenario.py`, puis le dossier `logs/` du dossier du joueur.
6. **Console par niveau** : passerelle `LogCapture` ↔ `Logger` (flux réels), écouteur de la console, type `LOG` et niveau des lignes, couleurs, `console level`, `console logs` étendu. Tests : `ConsoleLog` (niveau des lignes, versions), `ConsoleLayout` (seuil affiché), `LogCapture` (une entrée `Logger` n'apparaît qu'une fois), commande `console level`, `ConsoleLogsOptionTest`. Vérifier en jeu : console ouverte, `console level warning`, couleurs (une capture de la zone de la console seulement).
7. **`ScrollList` : la molette sélectionne** : `ScrollList` (condition de sélection), `ScrollListGLTest` mis à jour (molette = sélection, Haut/Bas depuis la ligne survolée). Vérifier : `MenuScene`, souris sur la liste, `input scroll -3`, ligne sélectionnée. Fusionnable seule.
8. **Pool `Workers`** : `Workers.start` (ERROR de taille), tests sans moteur qui arrêtent le pool ; vérifier que le moteur ne crée jamais le pool avant `start` (sinon l'ERROR apparaîtrait dans un vrai jeu) ; test : pool paresseux puis `start` d'une autre taille = ERROR, même taille = rien. Fusionnable seule.
9. **Docs** (liste ci-dessous), puis la section « Bilan ».

## Démo
Pas de nouvelle scène : le journal se vérifie par la console de n'importe quelle scène, la commande `log` et le fichier ; `ScrollList` par `MenuScene`.

## Documents à mettre à jour à la fin
- `architecture.md` : canal `Logger` à niveaux (seuils, écouteurs, impression), fichier du journal (dossier `logs/`, rotation, plafond, ordre d'arrêt), console par niveau, `ScrollList` (molette), `Workers.start`.
- `debug-tools.md` : commande `log`, `console level`, propriétés `mightylib.logs.level` et `mightylib.logs.file`, emplacement du fichier du journal.
- `decisions.md` : un seul canal à niveaux, les écouteurs filtrent ; fichier texte par session, 5 gardés, 10 Mo.
- `later.md` : retirer « Journal et problèmes : suites » et les deux bugs (`ScrollList`, pool des workers) ; garder ailleurs ce qui reste (journal joint à un rapport de plantage → « Distribution et versions »).
- `bonnes-pratiques.md` : le point sur `System.err` étendu à `System.out`.
- `CLAUDE.md` : tests couverts (`LoggerTest` seuils, `LogGenComTest`, `LogFileTest`, `NoDirectStdoutTest`, `DemoNoDirectOutputTest`, console par niveau, `ScrollListGLTest` molette, `Workers.start`) ; convention des logs (information par `Logger.Info`/`Debug`, jamais `System.out` direct).
- `current.md` : rien (reste vide).
- Supprimer ce plan (fait par `/pr-ml`).

## Hors périmètre
- Rapport de plantage qui joint le journal : `later.md`, « Distribution et versions ».
- Copie de la sortie standard brute (bibliothèques tierces) dans le fichier : décidé non.
- Journal structuré pour les outils : `ProblemFile` (JSON) reste pour `scenario.py`.
- Seuils par mod (catégorie = espace de noms d'un mod) : avec « Modding ».

## Questions restantes
- `PlayerData` doit-il refuser l'écriture sous `logs/` (dossier réservé au moteur) ? Recommandation : oui, refus = ERROR (mauvais usage de l'API), test dans `PlayerDataTest`.

## Modèles recommandés
- Discussion A, étapes 0-2 et 5-6 (API du canal, fichier, console) : Claude Opus 5.5, effort `high` (modèle durable, ordre d'arrêt, threads).
- Étapes 3-4 (migration mécanique) et 7-9 (bugs simples, docs) : Claude Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/journal-et-bugs.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/journal-niveaux`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (console ouverte dans `Scene2D` : couleurs par niveau, `console level warning` ; `log level debug --category gl` puis changement de scène : lignes de chargement ; dossier du joueur `logs/` après deux lancements : `latest.log` + un fichier daté ; `MenuScene` : molette sur la liste = ligne sélectionnée). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/journal-niveaux`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** (branche `feature/journal-niveaux`, un commit par étape) : niveaux `DEBUG` < `INFO` < `WARNING` < `ERROR`, seuils global et par catégorie (propriété, `EngineConfig`, appliqués au démarrage du moteur, remis par défaut à son arrêt), écouteurs de problèmes limités à `WARNING`/`ERROR` ; commande `log level` / `log file` ; migration de tous les `System.out` de la bibliothèque, du kit et de la démo (dumps qui rendent leur texte, catégories `scenes`, `network`, `demo`) avec `NoDirectStdoutTest` et `DemoNoDirectOutputTest` ; fichier du journal `logs/latest.log` (rotation, plafond, vidage, ordre d'arrêt) ; console par niveau (type `LOG`, couleurs, `console level`, `console logs` étendu) ; `ScrollList` (molette = sélection) ; `Workers.start` (ERROR de taille).

**Écarts au plan et raisons**
- Question restante tranchée par l'utilisateur : `PlayerData` refuse d'écrire ou de supprimer sous `logs/` (ERROR, future en échec), fait à l'étape 5 avec son test.
- `scenario.py` : son étape locale `log PATTERN` interceptait la commande `log` ; `log level …` et `log file` vont désormais au jeu (commit à part).
- `Logger.KnownCategories()` ajouté pour la complétion des catégories de `log level` (catégories du moteur, avec seuil, et celles des messages passés).
- `log level reset` revient aux seuils par défaut (`info`, aucune catégorie), pas à ceux de la configuration du moteur.
- `ProblemsGenCom --level` n'accepte plus que `error|warning` ; `TestEngine.expectProblem` refuse un niveau qui n'est pas un problème.
- Le kit écrit aussi ses lignes `--Reference …` par `Logger` (catégorie `test`, même ligne pour `tools/references.py`), et `NoDirectStdoutTest` couvre ses sources.
- `CSVFile.columnsName()` imprimait chaque nom de colonne à chaque appel : impression supprimée (reste de débogage).
- Réseau : messages de connexion en `INFO` et messages échangés en `DEBUG`, sans passage en `WARNING` des échecs (le réseau est à reprendre, `later.md`).
- Pool des workers : une extension JUnit auto-détectée de la bibliothèque (`WorkersPoolExtension`) arrête le pool après chaque classe, plutôt qu'un `@AfterAll` par test ; aucun test du kit ni de la démo n'a déclenché l'ERROR.

**Vérifié et comment** : `mvn -o -q test` complet (bibliothèque, kit, démo, tests GL compris) vert à chaque étape ; en jeu par `scenario.py` : `log level debug --category gl` puis changement de scène = lignes `DEBUG` (`Unloading gl …`, objets GL) et toujours les `INFO` ; deux lancements = `data/logs/latest.log` + `2026-11-28_22-13-05.log`, lignes au format prévu, `Exit without error` en dernière ligne, `log file` répond ; console ouverte avec `console level debug` : lignes `DEBUG` en gris foncé (capture de la zone de la console), `console level warning` répond.

**À vérifier à la main**
- Console ouverte dans `Scene2D` : couleurs par niveau (une `WARNING` orange : lancer avec `-Dmightylib.colorSpace=srgb`), `console level warning` ne garde que les `WARNING`/`ERROR` du journal, `console logs off` cache aussi les lignes `LOG`.
- `log level debug --category gl` puis changement de scène : lignes `Loading gl` / `Unloading gl`.
- Dossier du joueur `data/logs/` après deux lancements : `latest.log` + un fichier daté.
- `MenuScene` : souris sur la liste, molette = la ligne venue sous la souris est sélectionnée, puis Bas part de cette ligne (la capture ne distingue pas survol et sélection, et le `Bas` simulé n'a pas déplacé la sélection dans le menu, à cause de son focus : à voir à la main ; `ScrollListGLTest` le vérifie sur une liste seule).
