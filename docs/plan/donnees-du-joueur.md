# Données du joueur : dossier exposé et écriture atomique partagée

**Statut : validé.**

Décisions prises :
- Un objet du moteur, `Engine.playerData()` (classe `final` `PlayerData`) : dossier, chemins, écriture atomique ; `ConfigData` l'utilise.
- Bac à sable : un chemin absolu ou qui sort du dossier du joueur est refusé.
- Opérations : `write` (texte ou octets) et `delete` sur un worker, dernière version seulement par fichier ; `read` et `exists` synchrones, qui voient une écriture en attente.
- À l'arrêt, le moteur attend les écritures en attente avant `Workers.stop`.
- La commande `screenshot` écrit par défaut dans `<dossier du joueur>/screenshots/`.
- Emplacement par défaut inchangé : `data/` dans le dossier de travail.
- Commande DEV `playerdata`.
- Scène de démo `SaveSlotsScene2D`.

## Pour démarrer
- Lire : `docs/architecture.md`, « Configurations en couches » et le paragraphe `TestEngine` (dossier du joueur) ; `docs/debug-tools.md`, « Commandes » (`screenshot`) ; `docs/later.md`, « Kit de test : suites » (ligne « Données du joueur hors `configs/` ») ; `docs/futur-discussion.md`, « Sauvegardes et réglages ».
- Branche de sujet depuis `dev` : `feature/donnees-du-joueur`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py`, en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- `mightylib/.../main/EngineConfig.java` : `DEFAULT_PLAYER_DATA_FOLDER = "data/"`, `setPlayerDataFolder(String)`, `getPlayerDataFolder()` (relatif au dossier de travail). Rien d'autre n'expose ce dossier.
- `mightylib/.../main/Engine.java:371` : la couche du joueur est une `FilteredSource(new FolderSource(config.getPlayerDataFolder()), ConfigDataLoader.FOLDER)` au sommet de la pile (propriétaire `ResourceSources.PLAYER_OWNER`).
- `mightylib/.../resources/config/ConfigData.java` : `set`/`remove` (thread principal) → `changed()` → `PendingWrite` (version, fichier, contenu) dans un `AtomicReference`, `Workers.run(this::writeLatest)` ; `writeLatest` sous `writeLock` n'écrit que la dernière version ; `WriteAtomically(Path, String)` (package-private) : fichier temporaire à côté, `ATOMIC_MOVE` puis repli `REPLACE_EXISTING`, temporaire supprimé dans `finally`. Une couche du joueur illisible n'est jamais réécrite (`invalidPlayerLayer`). `playerFile` est donné au constructeur par le loader.
- `mightylib/.../main/Workers.java` : `stop()` attend `SHUTDOWN_WAIT_MILLISECONDS = 1000`, puis `shutdownNow` : une écriture longue est coupée. `Engine` appelle `Workers.stop()` vers la ligne 742, après `contexts.unload()`.
- `mightylib/.../utils/enginecommand/internal/ScreenshotGenCom.java` : `DEFAULT_FOLDER = "screenshots"` (dossier de travail) ; un chemin donné est réservé à `DEV`. `graphics/utils/Screenshot.java` écrit le PNG par `ImageIO.write` sur un worker.
- `mightylib-test/.../test/TestEngine.java` : dossier temporaire `mightylib-player-…` si la configuration garde le défaut (`setPlayerDataFolder` sur la configuration), supprimé à `close` après l'arrêt des workers ; `playerDataFolder()` le rend. Test : `PlayerDataFolderKitTest`.
- Catégories de `Logger` : `engine`, `gl`, `sound`, `resources`, `shaders`, `input`, `config`.
- `.gitignore` ignore `/data/` et `screenshots/`.
- Tests de la zone : `ConfigDataLayersTest`, `ConfigMergeTest`, `FilteredSourceTest`, `PlayerDataFolderKitTest`, `ScreenshotGLTest`, `HeadlessEngineTest`.
- Ailleurs : Godot (`user://`, `OS.get_user_data_dir()`, enregistrement sûr par renommage en option), Unity (`Application.persistentDataPath`), LÖVE (`love.filesystem.getSaveDirectory()`, écriture limitée à ce dossier). Le modèle commun est un chemin unique donné par le moteur ; la limite d'écriture vient de LÖVE.

## Décisions
1. **`PlayerData`** (package `main`, `final`, à côté d'`EngineConfig`), créé par `Engine` au démarrage (avec ou sans fenêtre, `setupHeadless` compris), rendu par `Engine.playerData()`.
2. **Chemins logiques** : `String` relative avec `/` (comme les chemins des ressources), `resolve(chemin)` → `Path` absolu normalisé. Refusés (`IllegalArgumentException`, message qui cite le chemin) : vide, absolu, lettre de lecteur (`C:`), ou qui sort du dossier après normalisation (`../x`, `a/../../x`). `folder()` → `Path` absolu normalisé.
3. **`write(chemin, String)`** (UTF-8) et **`write(chemin, byte[])`** (copie prise à l'appel) → `CompletableFuture<Void>` ; **`delete(chemin)`** → `CompletableFuture<Void>` (rien à supprimer : complète normalement). Appelables depuis tout thread. Par fichier, la dernière opération demandée gagne et les opérations sont ordonnées (jamais une ancienne version après une nouvelle, jamais un `delete` doublé par un `write` plus ancien) ; deux fichiers différents sont indépendants. Écriture : la méthode atomique d'aujourd'hui (temporaire, renommage), dossiers parents créés.
4. **`read(chemin)`** → `Optional<byte[]>`, **`readString(chemin)`** → `Optional<String>`, **`exists(chemin)`** : synchrones. Une opération en attente sur ce fichier est vue (contenu en attente, ou absent si `delete` en attente).
5. **Échec** d'une écriture ou d'une suppression : la future échoue avec l'`IOException`, et un WARNING `Logger.Warn(CATEGORY_PLAYER_DATA, …)` (nouvelle catégorie `playerData`) nomme le fichier ; une donnée invalide ou un disque plein sont attendus, ce n'est pas un bug.
6. **`ConfigData`** écrit sa couche par `PlayerData.write("configs/<nom>.json", …)` ; sa file `PendingWrite`/`writeLatest`/`writeLock` disparaît (la dernière version par fichier est garantie par `PlayerData`). La règle « couche illisible jamais réécrite » reste dans `ConfigData`.
7. **Arrêt** : avant `Workers.stop`, `Engine` attend les opérations en attente de `PlayerData` (au plus 30 s) ; chaque fichier non écrit à la fin donne un ERROR (`CATEGORY_PLAYER_DATA`). Une opération demandée après le début de l'arrêt est refusée (future en échec, ERROR : mauvais usage).
8. **Kit** : `TestEngine.playerDataFolder()` = `engine().playerData().folder()` ; `close` attend les écritures (par l'arrêt du moteur) avant de supprimer le dossier temporaire.
9. **`screenshot`** : défaut `<dossier du joueur>/screenshots/screenshot_<date>.png` ; un chemin donné à la commande reste tel quel (relatif au dossier de travail, `DEV`). Le PNG reste écrit par `ImageIO` (pas d'écriture atomique pour les captures).
10. **Commande `playerdata`** (`mightylib:playerdata`, `DEV`) : message lisible (dossier, nombre d'opérations en attente, derniers échecs) ; `data` : `folder`, `pending` (chemins et opérations), `failures` (les 20 derniers : chemin, message, date).
11. **Emplacement** : rien ne change (`data/` par défaut) ; l'emplacement par système reste dans « Sauvegardes et réglages » (`futur-discussion.md`). L'API ne suppose rien de l'emplacement.

## Étapes (un commit chacune)
1. **`PlayerData`** : classe, `Engine.playerData()`, `Logger.CATEGORY_PLAYER_DATA`, `WriteAtomically` déplacé de `ConfigData` (son appel dans `ConfigData` passe par la nouvelle méthode, sans changer encore sa file). Accès interne pour l'arrêt et la commande : `awaitPending(délai)` → chemins non terminés, `pending()`, `failures()` (`@API(status = INTERNAL)`). Tests sans GL `PlayerDataTest` : refus des chemins (vide, absolu, `C:`, `..` en tête et au milieu, chemin normalisé accepté `a/./b`), `write` puis `read`/`readString`/`exists`, `delete`, dernière version seulement (worker bloqué par un verrou du test, trois `write` → un seul fichier écrit, contenu du dernier, trois futures complétées), `write` puis `delete` puis `write` dans l'ordre, lecture d'une opération en attente, échec (dossier en lecture seule ou fichier à la place d'un dossier parent) → future en échec et WARNING, appels depuis plusieurs threads, `awaitPending`. Peut être fusionnée seule.
2. **`ConfigData` par `PlayerData`** : le loader reçoit le `PlayerData` du moteur (ou `ConfigData` le trouve par le moteur courant : à choisir, voir Questions) ; suppression de `PendingWrite`/`writeLatest`/`writeLock`. Tests : `ConfigDataLayersTest`, `ConfigMergeTest` inchangés et verts ; un test que `set` deux fois de suite n'écrit que la dernière version par `PlayerData`.
3. **Arrêt** : attente dans `Engine` avant `Workers.stop`, refus après le début de l'arrêt. Tests : `HeadlessEngineTest` (écriture lente terminée avant la fin de l'arrêt ; écriture bloquée au-delà du délai → ERROR qui nomme le fichier, avec un délai réduit par un accès de test ; `write` pendant l'arrêt refusé).
4. **Kit** : `TestEngine.playerDataFolder()` par `PlayerData` ; `PlayerDataFolderKitTest` complété (un `write` arrive dans le dossier temporaire ; `close` attend l'écriture puis supprime le dossier ; dossier donné gardé avec son fichier).
5. **`screenshot`** dans le dossier du joueur : `ScreenshotGenCom`, `docs/debug-tools.md` ; vérifier que `tools/scenario.py` et `tools/references.py` ne supposent pas `screenshots/` (aucun aujourd'hui) ; `ScreenshotGLTest` : capture sans chemin dans le dossier du joueur du kit. Vérification en jeu : `python tools/scenario.py "scene Scene2D" wait-loaded "screenshot"` → fichier dans `data/screenshots/`.
6. **Commande `playerdata`** : syntaxe déclarée, niveau `DEV`, description ; test `PlayerDataGenComTest` (message, `data` avec une opération en attente et un échec). Vérification en jeu : `python tools/scenario.py "?playerdata"`.
7. **Démo `SaveSlotsScene2D`** (voir Démo), inscrite dans `DemoScenes` ; test de fumée vert ; un test sans GL de sa logique si elle en a (format de l'emplacement). Vérification en jeu : `scene SaveSlotsScene2D`, touches de la scène, `?playerdata`, `input key hold D`, `input scroll 3`, `?camera`.
8. **Docs** (liste plus bas).

## Démo
`SaveSlotsScene2D` : trois emplacements (`saves/slot1.json` à `slot3.json`), chacun une petite donnée (compteur et position d'un carré déplacé à la souris ou par touches hors Z Q S D et flèches). Touches (à confirmer contre celles de `DemoCamera.free`) : 1 à 3 = choisir l'emplacement, `+`/`-` = compteur, F5 = enregistrer, F9 = relire, Suppr = supprimer. Texte fixe à l'écran (`setReferenceCamera` avec une copie de `camera2D()` prise au `launch`) : aide, emplacement choisi, contenu du fichier lu ou « vide », état de la dernière future (en attente, écrit, échec). `DemoCamera.free(this)` au début du `launch`. Le test de fumée tourne dans le dossier temporaire du kit.

## Documents à mettre à jour à la fin
- `architecture.md` : nouvelle section « Données du joueur » (au présent : `PlayerData`, chemins, bac à sable, écriture, lectures, arrêt) ; « Configurations en couches » (écriture par `PlayerData`) ; paragraphe `TestEngine` (dossier par `PlayerData`) ; catégorie `playerData` du canal des problèmes.
- `debug-tools.md` : `screenshot` (défaut), commande `playerdata`.
- `later.md` : supprimer la ligne « Données du joueur hors `configs/` » de « Kit de test : suites » ; « Journal et problèmes : suites » : la sortie dans un fichier passera par `PlayerData`.
- `futur-discussion.md`, « Sauvegardes et réglages » : `PlayerData` ajouté à ce qui existe ; reste l'emplacement par système, les versions et la migration, le menu d'options.
- `CLAUDE.md` : tests couverts (`PlayerDataTest`, `PlayerDataGenComTest`, compléments de `HeadlessEngineTest`, `PlayerDataFolderKitTest`, `ScreenshotGLTest`).
- `current.md` : rien (le point vient de `later.md` et n'y a pas été inscrit).
- Supprimer ce plan (par `/pr-ml`).

## Hors périmètre
- Emplacement par système et identifiant du jeu (`futur-discussion.md`, « Sauvegardes et réglages »).
- Versions et migration des sauvegardes, instance d'une `TileMap` liée aux sauvegardes (`later.md`, « Bugs relevés en passant »).
- Journal de la partie dans un fichier (`later.md`, « Journal et problèmes : suites »).
- `list(dossier)`, lectures asynchrones, interface injectable (cloud Steam : `later.md`, « Intégrations plateformes ») : `PlayerData` reste `final` tant qu'aucun besoin n'apparaît.
- `ProblemFile` (outil, garde sa propriété).

## Questions restantes
- Étape 2 : comment `ConfigData` reçoit le `PlayerData` (par son loader construit par `Engine`, recommandé, ou par le moteur courant) ; trancher après lecture de `ConfigDataLoader` et des tests qui construisent `ConfigData` sans moteur.

## Modèles recommandés
- Discussion A, étapes 1 à 3 : Claude Opus 5.5, effort `high` (API durable, ordre des opérations entre threads, arrêt du moteur).
- Discussion A, étapes 4 à 8 : Claude Sonnet 5.5, effort `medium` (kit, commande, scène et docs sur des modèles existants).
- Discussion B : Claude Opus 5.5, effort `high` (relecture d'un diff concurrent au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/donnees-du-joueur.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/donnees-du-joueur`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`SaveSlotsScene2D` : enregistrer, quitter le jeu, relancer, relire ; supprimer ; `data/saves/` et `data/screenshots/` sur le disque). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/donnees-du-joueur`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan » : `SaveSlotsScene2D` (enregistrer, relancer, relire, supprimer), fichiers dans `data/saves/` et `data/screenshots/`.

## Bilan
**Fait** (un commit par étape, branche `feature/donnees-du-joueur`) : `PlayerData` (`Engine.playerData()`, catégorie `playerData`, `WriteAtomically` déplacé) ; `ConfigData` écrit par `PlayerData`, reçue par son loader (question tranchée : `new ConfigDataLoader(PlayerData)`, par `LibraryLoaders.mandatory(shaders, playerData)` depuis `EnginePlugin`) ; attente à l'arrêt et refus ensuite ; kit (`TestEngine.playerDataFolder()` par `PlayerData`) ; `screenshot` dans `<dossier du joueur>/screenshots/` ; commande `playerdata` ; scène `SaveSlotsScene2D` ; docs.

**Écarts au plan et précisions** :
- Chemins : un `\` est aussi refusé (un chemin écrit sous Windows avec `\` serait un nom de fichier sous Linux) ; le dossier lui-même (`.`, `a/..`) aussi.
- `read`/`readString` déclarent `IOException` : un fichier présent mais illisible lève l'exception au lieu de rendre vide (une sauvegarde illisible ne doit pas passer pour absente, comme la règle « couche illisible jamais réécrite » de `ConfigData`).
- Futures des opérations remplacées : complètent avec l'opération qui les remplace (succès ou échec de celle-ci).
- « Début de l'arrêt » = le début de l'attente, après les scènes, les services, les crochets des plugins et `contexts.unload` : une scène ou un crochet qui sauvegarde à la fermeture est accepté (test `aHookOfTheShutdownStillWrites`) ; tout ce qui vient après est refusé.
- Accès internes : `shutdown(délai)` (fermeture puis attente) en plus de `awaitPending` ; `pending()` rend `Map<chemin, "write"|"delete">` et `failures()` des `JSONObject` (`path`, `operation`, `message`, `date`) plutôt que des types imbriqués (un type `INTERNAL` est interdit dans un package exporté, `ApiStatusTest`).
- `PlayerData` a un constructeur public (`new PlayerData(Path)`) : les tests de `ConfigData` sans moteur et `LibraryLoaders.loaderName` en construisent une ; deux `PlayerData` sur le même dossier ne partagent pas l'ordre (documenté).
- `ConfigDataLoader` vérifie que la couche du joueur est dans le dossier de sa `PlayerData` : sinon ERROR `config`, jamais écrite (`aPlayerDataOnAnotherFolderNeverWrites`). Une écriture de configuration qui échoue fait maintenant échouer la future (WARNING `playerData`) au lieu d'un ERROR avec une future complétée.
- Démo : `+`/`-` = `KP_ADD`/`KP_SUBTRACT` ou les touches `=`/`-` (positions US de GLFW) ; le carré se déplace au clic gauche seulement.
- Plancher de couverture non relevé : 83,02 % pour un plancher de 82 %, marge trop faible pour 83 sur la CI.

**Vérifié** : `mvn -o -q test` complet (GL compris) vert ; `python tools/coverage.py --check` ; en jeu : `screenshot` → `data/screenshots/screenshot_<date>.png` ; `?playerdata` ; `SaveSlotsScene2D` : emplacement 2, `+` deux fois, F5 → `data/saves/slot2.json` écrit, relancé : l'emplacement relu (compteur 1 puis 3 après deux `+`), Suppr → fichier supprimé ; `input key hold D`, `input scroll 3`, `?camera` (caméra déplacée et zoomée) ; 0 ERROR, 0 WARNING dans les scénarios.

**À vérifier à la main** : `SaveSlotsScene2D` : enregistrer (F5) un emplacement, quitter le jeu, relancer, relire (F9 ou touche de l'emplacement), supprimer (Suppr) ; le texte d'état (« waiting », « written », « deleted ») ; `data/saves/` et `data/screenshots/` sur le disque.
