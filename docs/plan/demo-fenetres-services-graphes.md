# Plan : démo, fenêtres, services et graphes (`Windows2D`, `Services2D`, `Pathfinding2D`)

**Statut : validé** (2026-12-15). Premier objectif du gros point « Démo : scènes regroupées par thème » (`docs/current.md`, « Fenêtres, services, graphes ») : sept scènes deviennent trois scènes à zones. La boîte d'arrivée d'Historia (`docs/manques-moteur.md` du jeu) était vide : rien à y supprimer.

Décisions prises :
- **Nouveau groupe `WINDOWS`** (étiquette « Windows ») dans `EDemoGroup`, entre `RESOURCES` et `ENGINE`, pour `Windows2D`. `ENGINE` garde `Services2D` comme banc principal, avec `Network2D` et `LuaScripts2D` dans `SEPARATE`.
- **Trois mondes de zones à caméra libre** (`DemoZones.of(this, DemoCamera.free(this…))`), une classe par zone dans le sous-package de la scène, pas de zones d'écran.
- **Touches de `Windows2D` hors de celles de la caméra** : W (seconde fenêtre) devient N, et L du second moteur devient E. L reste la résolution 1280 × 720.
- **La scène rend ce qu'elle a changé hors d'elle.** À son `unload`, `Windows2D` remet les `DisplaySettings` de la fenêtre principale (mode compris) lus au `launch`. `Services2D` efface l'activité Discord et remet l'état activé lu au `launch`. Le second moteur lancé par E continue de tourner après la scène : c'est ce que la zone montre, et fermer sa fenêtre l'arrête seul.
- **Touches nommées par leur étiquette dans la disposition du clavier** (`keyboardManager().keyLabel(GLFW_KEY_…)`), ce qui tranche la convention ouverte dans `limites.md`, « Libellés des touches dans l'aide ». Elle s'applique aux trois scènes et à la ligne de la caméra libre de `DemoHelp`. Les autres scènes y passent à leur fusion.
- **`Pathfinding2D` : deux zones, une grille chacune** (`paths` : Dijkstra/A* ; `reduced` : graphe réduit). Elles partagent une classe sans GL, `WallGrid`, testée en JUnit. La souris agit sur la grille qu'elle survole.
- **Zone `reduced` : des comptes seulement** (cases libres, intersections, liens). Les résultats de `getSubNodeGraph`, `createCorresponding` et `createCorrespondingSubGraph` ne sont plus affichés : `ReducedGraphTest` les vérifie déjà.
- **Noms des zones** : `Windows2D` `modes`, `windows`, `engines` ; `Services2D` `services`, `discord` ; `Pathfinding2D` `paths`, `reduced`.

## Pour démarrer
- Lire :
  - `docs/architecture/demo.md` (zones, aide, règles de `DemoScenesTest`) ;
  - `docs/decisions.md` (« Kit de test et tests », lignes « Démo ») ;
  - `docs/limites.md` (« Démo ») ;
  - `docs/architecture/contextes-fenetres.md` (modes, fenêtres, contextes), `discord.md`, `services.md`, `boucle.md` (plusieurs moteurs) ;
  - `docs/debug-tools.md` (commandes `windows`, `window`, `engines`, `services`, `discord`, `zone`).
- Modèle d'une scène à zones : `scenes/Resources2D.java` et `scenes/resources/*`.
- Branche de sujet depuis `dev` : `feature/demo-windows-services-graphs`.
- Compiler et tester avec les commandes de `CLAUDE.md`. Vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Racine : `demo/src/main/java/io/github/mightycode/mightylibdemo/`. Les sept scènes héritent de `Scene` et n'ont pas d'argument. Aucune n'a de `.zone(...)` dans `DemoScenes`, et toutes figurent dans `PENDING` de `DemoScenesTest` sous `WINDOWS_SERVICES_GRAPHS`.

- **`scenes/DisplayModesScene`** (161 lignes, `ENGINE`)
  - Touches GLFW brutes : 1 fenêtré, 2 plein écran exclusif, 3 sans bordure, B bordure, Z redimensionnable, L 1280 × 720 ou résolution de l'écran, W seconde fenêtre ; Échap ramène au menu.
  - `static ChangeDisplay(WindowContext)` est partagée avec la classe interne `SecondView`, qui lit les mêmes touches dans la seconde fenêtre ; Échap la ferme.
  - Ni caméra libre, ni aide, ni zones ; textes dans le monde ; virtuel 1280 × 720 en dur.
  - Le mode et les `DisplaySettings` **ne sont pas rendus** à l'`unload`.
  - API : `WindowContext.setWindowMode(EWindowMode)`, `setDisplay(DisplaySettings…)`, `Window.getDisplay()` (copie), `getInfo().getWindowMode()`, `Scene.openWindow(WindowConfig, WindowView)`.
- **`scenes/MultiWindowScene`** (222 lignes, `ENGINE`)
  - M : dialogue modal (sa javadoc dit à tort « D »).
  - T : fenêtre d'outils qui affiche le même `RectangleRenderer` (carré 360 × 360 à (460, 240)).
  - C : second contexte (`engine().openContext`, avec `Scene2D::new`, nom `second-N`). Les contextes sont fermés par `requestClose()` à l'`unload`.
  - `DemoCamera.free(this)`, textes dans le monde, pas d'aide.
  - Elle a un cas de fumée (`SmokeCases` : T, C, M, puis deux contextes et trois fenêtres vérifiés). `ProblemsKitTest` cite son nom comme simple étiquette (`MightySceneExtension.Named`).
- **`scenes/TwoEnginesScene`** (135 lignes, `ENGINE`)
  - L lance un second moteur (`MainLoop.launch(Main.createConfig()…)`, `static CompletableFuture second`, un seul à la fois). Ce moteur survit à la scène et s'arrête à la fermeture de sa fenêtre.
  - Caméra libre, textes sur `screenCamera2D()`, aide.
- **`scenes/EngineServices2D`** (116 lignes, `ENGINE`)
  - Liste `engine().services()` (clé, classe, plugin, repli), le son et la console. L'overlay de `TickCounterService` est montré au `launch` et caché à l'`unload`.
  - Caméra libre, textes dans le monde, aide (`services`).
  - `main/DemoPlugin` et `main/TickCounterService` la citent en commentaire.
- **`scenes/DiscordPresence2D`** (189 lignes, `ENGINE`)
  - `DiscordPlugin.service(engine())`. Touches : 1, 2, 3 choisissent l'activité (menu, niveau avec temps et groupe, boss avec petite image) ; + et − la taille du groupe (1 à 4, pavé numérique compris) ; C efface ; E active ou coupe. Aide (`discord`).
  - L'activité et l'état activé **ne sont pas rendus** à l'`unload`.
  - Dépend de `Main.DISCORD_APPLICATION_ID`, `DISCORD_LARGE_IMAGE` et `DISCORD_SMALL_IMAGE` ; `main/Main` la cite en commentaire (l. 69). Coupée sous le kit de test.
- **`scenes/PathfindingScene2D`** (248 lignes, `ALGORITHMS`) et **`scenes/ReducedGraphScene2D`** (234 lignes, `ALGORITHMS`)
  - **Copie mot pour mot** de la grille : `COLUMNS` 32, `ROWS` 15, `CELL` 40, `TOP` 100, `walls[][]`, construction du `Graph` et des `Node[][]` à 4 voisins, souris → case par `camera2D().transformPosition`, glisser pour peindre, dessin des cases et des barres de 8 px.
  - Pathfinding : clic gauche pour les murs, Maj + clic gauche pour le départ, clic droit pour l'arrivée, `StrSelector` Dijkstra/A* dans le monde, `DemoCamera.free(this, ActionId.MIDDLE_CLICK)`. Il manque un `return` après l'appel d'Échap.
  - ReducedGraph : clic gauche pour les murs, `ReducedGraph.constructFrom`, intersections en blanc, liens colorés, textes de trois méthodes ; caméra libre au clic droit.
  - `SceneChoicesTest` utilise aussi « PathfindingScene2D » comme étiquette d'exemple du filtre.
- **Algorithmes déjà testés** dans la bibliothèque (`mightylib/src/test/java/…/algorithms/`) : `AStarTest`, `DijkstraTest`, `ReducedGraphTest`, `GraphUtilTest`, `NodeTest`.
- **Aide**
  - `main/DemoHelpText.CameraLine(dragButton)` écrit « Z Q S D or the arrows move the camera… » en dur ; `DemoHelpTest` la couvre.
  - Les touches de la caméra sont `GLFW_KEY_W/A/S/D` et les flèches (`main/DemoPlugin`, `ActionId.MOVE_*_2D`).
  - `KeyboardManager.keyLabel(int)` (public) rend l'étiquette d'une position dans la disposition du système (« Z » pour `GLFW_KEY_W` en AZERTY).
- **Zones**
  - Un `DemoZones` n'a qu'un mode, et aucune touche n'est aiguillée vers la zone courante (`limites.md`, « Zone courante non exposée ») : chaque touche doit être unique dans toute la scène. La souris, elle, désigne la grille sous elle.
  - Une zone reçoit son rectangle `{gauche, haut, largeur, hauteur}` et le donne à `DemoZoneArea` (fond, textes coupés, `MARGIN`). La scène appelle `update`, `display` et `unload` de chaque zone.
- **Manuel**
  - Les zones ne doublent ni l'exemple `manual/examples/…/DiscordPresence.java` (plugin ajouté, activité d'un niveau), ni `TwoEnginesTest` (serveur et client).
  - La page `reference/demo-scenes.md` est générée (`ManualDemoScenesTest`, `tools/manual.py`) : rien à écrire à la main.
- Les scripts locaux non versionnés (`tools/scripts/check_cameras.py`, `descriptions.py`…) sont ignorés.

## Décisions
- **Groupe `WINDOWS`** : comme la catégorie `window` de Bevy et `core` de raylib. Les fenêtres, les contextes et les moteurs d'un même processus forment un sujet distinct des services.
- **Scènes** : `Windows2D` (`WINDOWS`), `Services2D` (`ENGINE`), `Pathfinding2D` (`ALGORITHMS`), toutes `TESTBED` et à zones du monde.
- **`Windows2D`** :
  - zone `modes` : touches 1, 2, 3, B, Z, L, N ; la seconde fenêtre ouverte par N lit les mêmes touches et agit sur elle-même ;
  - zone `windows` : M, T, C ;
  - zone `engines` : E.
  - Les fenêtres ouvertes gardent leur virtuel de 1280 × 720.
- **`Services2D`** :
  - zone `services` : liste, son, console ; l'overlay du compteur de ticks est montré pendant toute la scène ;
  - zone `discord` : touches 1, 2, 3, +, −, C, E.
- **`Pathfinding2D`** :
  - caméra libre au clic du milieu (le clic droit pose l'arrivée) ;
  - zone `paths` : murs, départ, arrivée, sélecteur Dijkstra/A* ;
  - zone `reduced` : murs, graphe réduit, comptes.
  - Les grilles (32 × 15 cases de 40) sont placées par rapport au rectangle de leur zone, sans `TOP` en dur.
- **État rendu à l'`unload`** : voir plus haut ; le second moteur reste en marche.
- **Aides** : les lignes de touches sont construites avec `keyLabel`. Plus aucun texte du monde ne liste de touches (ce qui clôt la ligne « Aide en double » de `limites.md` pour ces scènes) : chaque zone dit ce qu'elle montre.

## Étapes
Une étape = un commit. Les étapes 1 et 2 peuvent être fusionnées seules.

1. **Aide : touches nommées par leur étiquette**
   - `main/DemoHelpText.CameraLine` reçoit les étiquettes des quatre touches de déplacement et le bouton de glisser.
   - `main/DemoHelp` les lit par `scene.mainContext()…keyboardManager().keyLabel(GLFW_KEY_W/A/S/D)`, sur le chemin réel du clavier de la scène.
   - Mettre à jour `DemoHelpTest` (une ligne avec « Z Q S D » donné, une autre avec « W A S D »).
   - Tests : `-pl demo -Dtest=DemoHelpTest`.
2. **`Pathfinding2D`**
   - `scenes/pathfinding/WallGrid` (sans GL, `public final`) : colonnes, lignes, taille d'une case, origine ; murs (`isWall`, `setWall`), `Graph` et `Node[][]` à 4 voisins reconstruits à la demande, case sous un point du monde (ou aucune), cases libres.
   - `scenes/pathfinding/PathsZone` : grille, départ, arrivée, `StrSelector`, chemin.
   - `scenes/pathfinding/ReducedZone` : grille, `ReducedGraph`, comptes.
   - Le dessin des cases et des barres est commun aux deux zones (méthode de `WallGrid` qui rend des rectangles, ou petite classe de dessin du package).
   - Scène `scenes/Pathfinding2D` : `DemoCamera.free(this, ActionId.MIDDLE_CLICK)`, `DemoZones.of`, `DemoHelp` (clic gauche, Maj + clic gauche, clic droit, avec le nom de la zone de chaque geste).
   - Entrée de `DemoScenes` avec `.zone("paths", …)` et `.zone("reduced", …)`. Supprimer `PathfindingScene2D` et `ReducedGraphScene2D` et leurs lignes de `PENDING`.
   - `SceneChoicesTest` : remplacer l'étiquette d'exemple par « Pathfinding2D » et ajuster les attentes du filtre.
   - Nouveau `WallGridTest` : liens à 4 voisins, mur retiré du graphe, point hors de la grille → aucune case, origine décalée. Ajouter sa ligne à `docs/tests.md`.
   - Tests : `-pl demo -Dtest=DemoScenesTest,SceneChoicesTest,WallGridTest`.
3. **`Services2D`**
   - `scenes/services/ServicesZone` et `scenes/services/DiscordZone`.
   - Scène `scenes/Services2D` : `DemoCamera.free(this)`, zones, aide (touches de `discord`, commandes `services` et `discord`). Au `launch` : overlay du compteur montré, état activé de Discord lu. À l'`unload` : overlay caché, activité effacée (`clearActivity`), état activé remis.
   - Supprimer `EngineServices2D` et `DiscordPresence2D` et leurs lignes de `PENDING`. Mettre à jour les commentaires de `main/Main`, `main/DemoPlugin` et `main/TickCounterService`.
   - Tests : `-pl demo -Dtest=DemoScenesTest`.
4. **`Windows2D`**
   - `EDemoGroup.WINDOWS` (« Windows »).
   - `scenes/windows/ModesZone` (avec la seconde fenêtre, l'ancienne `SecondView`, et `ChangeDisplay`), `scenes/windows/WindowsZone` (dialogue, fenêtre d'outils, contextes) et `scenes/windows/EnginesZone` (second moteur, `static CompletableFuture` gardé).
   - Scène `scenes/Windows2D` : `DemoCamera.free(this)`, zones, aide. Elle lit `getDisplay()` de la fenêtre principale au `launch` et le remet par `setDisplay` à l'`unload`, puis ferme ses fenêtres et ses contextes.
   - Supprimer `DisplayModesScene`, `MultiWindowScene` et `TwoEnginesScene` et leurs lignes de `PENDING` (la constante `WINDOWS_SERVICES_GRAPHS` disparaît).
   - `SmokeCases` : le cas devient `Windows2D` (T, C, M ; deux contextes, trois fenêtres ; ni 2 ni E, qui changent l'écran ou lancent un moteur). `ProblemsKitTest` : l'étiquette devient « Windows2D ».
   - Relire la raison de `Network2D` dans `SEPARATE` (« the scene of the windows and the one of the services ») : elle tient, mais il faut la dire avec les nouveaux noms.
   - Tests : `-pl demo -Dtest=DemoScenesTest` et `-pl mightylib-test -Dtest=ProblemsKitTest`.
5. **Docs et vérification finale** : documents listés plus bas, suite complète (`mvn -o -q test`), `scenario.py` (vérifications ci-dessous), `python tools/manual.py build`, section « Bilan ».

Vérifications en jeu (dernière étape, prévenir l'utilisateur) :
- `python tools/scenario.py "scene Windows2D" wait-loaded "?zone" "input key 3" sleep:1 "?window" "menu" sleep:1 "?window"` : la fenêtre redevient fenêtrée après le retour au menu.
- `python tools/scenario.py "scene Windows2D" wait-loaded "input key T" "input key C" "input key M" sleep:1 "?windows" leakcheck:Windows2D` (syntaxe exacte de l'étape `leakcheck` : `docs/debug-tools.md`).
- `python tools/scenario.py "scene Services2D" wait-loaded "?services" "?discord" "zone discord" "?camera"`.
- `python tools/scenario.py "scene Pathfinding2D" wait-loaded "?zone" "zone reduced" "?camera"`, et `leakcheck` des trois scènes.
- Une capture cadrée (`screenshot --rect`) de `Pathfinding2D` seulement si le dessin des deux grilles ne se vérifie pas autrement.

## Démo
- Pas de nouvelle scène hors de l'objectif. Trois scènes remplacent sept ; descriptions (deux phrases, 250 caractères au plus, ni touche ni commande) et lignes de zone (100 caractères au plus) dans `DemoScenes`.
- Pas d'exemple du manuel à ajouter : Discord a déjà le sien, et les fenêtres ou les graphes ne sont pas l'objet de ce point.

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : le groupe `WINDOWS` dans la liste des groupes ; les trois scènes dans « Scènes à zones » ; une classe par zone (`scenes/windows/`, `scenes/services/`, `scenes/pathfinding/`) ; le nom des touches par `keyLabel` dans « Aide d'une scène ».
- `docs/architecture/contextes-fenetres.md` (lignes « Démo » de `DisplayModesScene` et `MultiWindowScene` → `Windows2D` et ses touches), `discord.md` (l. 12), `services.md`, `boucle.md` (`TwoEnginesScene` → `Windows2D`, zone `engines`, touche E).
- `docs/debug-tools.md` : exemples de `scenario.py` qui nomment `DisplayModesScene` (W → N), `MultiWindowScene` et `TwoEnginesScene` (L → E).
- `docs/decisions.md`, lignes « Démo » : les touches des aides sont nommées par leur étiquette dans la disposition du clavier (`keyLabel`), pas par la position QWERTY.
- `docs/limites.md`, « Démo » :
  - « Libellés des touches dans l'aide » réduite au reste : la convention est choisie, et les scènes qui ne sont pas encore fusionnées y passent à leur fusion ;
  - « Aide en double » sans ces scènes.
- `docs/tests.md` : `WallGridTest`, `DemoHelpTest` (étiquettes), cas de fumée `Windows2D`.
- `docs/current.md` : supprimer la puce « Fenêtres, services, graphes » et mettre à jour le nombre de scènes du cadrage (« au » date du jour).
- `CLAUDE.md` : rien (aucune de ces scènes n'y est nommée).
- Supprimer ce plan (discussion B).

## Hors périmètre
- **Aiguiller les touches vers la zone courante** : `limites.md`, « Zone courante non exposée ». Les touches restent uniques dans chaque scène.
- **Passer les autres scènes à la convention `keyLabel`** : chaque scène y passe à sa fusion (objectifs suivants de `current.md`).
- **Renommer `Scene2D`**, ouverte dans le second contexte de la zone `windows` : objectif « Rendu 2D » de `current.md`. Le renommage suivra par la référence `Sprites2D::new`.
- **Arrêter le second moteur en quittant `Windows2D`** : écarté.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A, étapes 1 à 4** : Opus 5.5, effort `medium`. Le travail consiste à déplacer du code de la démo vers des zones ; `WallGrid` et la remise de l'affichage demandent un peu de soin, sans conception d'API durable.
- **Discussion A, étape 5** (docs, suite complète, `scenario.py`) : Sonnet 5.5, effort `medium`.
- **Discussion B** (`/pr-ml`) : Opus 5.5, effort `high`. Il faut relire au regard du plan un diff qui supprime sept scènes et en crée dix classes.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-fenetres-services-graphes.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre modèle, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-windows-services-graphs`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : ce qui est fait, les écarts au plan et leur raison, ce qui est vérifié et comment, et ce que l'utilisateur doit vérifier à la main :
  - `Windows2D` : 1, 2, 3 (modes), B, Z, L, N (seconde fenêtre, mêmes touches), M, T, C, E ; retour au menu en fenêtré après 2 ou 3 ;
  - `Services2D` : Discord lancé, touches 1, 2, 3, +, −, C, E, puis activité effacée en quittant ;
  - `Pathfinding2D` : murs dans les deux grilles, Maj + clic et clic droit dans `paths`, glisser au clic du milieu ;
  - aide (F1) en AZERTY : « Z Q S D ».
  La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-windows-services-graphs`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Fait, un commit par étape sur `feature/demo-windows-services-graphs` :
1. **Aide** : `DemoHelpText.CameraLine(up, left, down, right, bouton)` reçoit les étiquettes des touches ; `DemoHelp` les lit par `keyLabel` sur le clavier de la scène, et `DemoHelp.key(GLFW_KEY_…)` nomme toute autre touche d'une aide. `DemoHelpTest` couvre « Z Q S D » et « W A S D ».
2. **`Pathfinding2D`** (zones `paths`, `reduced`) : `WallGrid` (sans GL, `WallGridTest`), `WallBrush` (pinceau des murs commun), `GridPainter` (cases, barres, carrés), `PathsZone`, `ReducedZone`. `SceneChoicesTest` filtre « Pathfinding2D ».
3. **`Services2D`** (zones `services`, `discord`) : `ServicesZone` montre l'overlay de `tick_counter` à son `launch` et le cache à son `unload` ; `DiscordZone` lit l'état activé au `launch`, efface l'activité et remet cet état à l'`unload`.
4. **`Windows2D`** (groupe `WINDOWS`, zones `modes`, `windows`, `engines`) : `ModesZone` (N, seconde fenêtre et ses touches), `WindowsZone` (M, T, C), `EnginesZone` (E, `static CompletableFuture` gardé). Cas de fumée `Windows2D`, étiquette « Windows2D » de `ProblemsKitTest`, raison de `Network2D` dans `SEPARATE` avec les nouveaux noms.
5. **Docs** : `demo.md`, `contextes-fenetres.md`, `discord.md`, `services.md`, `boucle.md`, `debug-tools.md`, `decisions.md`, `limites.md`, `tests.md`, `current.md` (51 scènes).

Écarts au plan, et pourquoi :
- **Affichage de la fenêtre principale remis seulement si les touches de `modes` l'ont changé** (`ModesZone.mainChanged()`), et non à chaque `unload` : `DisplaySettings` n'a pas d'égalité, et réappliquer le même affichage replace la fenêtre (position retenue, vsync) à chaque sortie de la scène, y compris à l'arrêt du moteur. Un mode changé par la commande `window mode …` n'est donc pas rendu : c'est le scénario qui le pose qui le reprend.
- **Les zones reçoivent `this::openWindow`** de la scène : `Scene.openWindow` est protégée, l'API n'est pas élargie pour la démo.
- **La fenêtre d'outils dessine le carré avec sa propre caméra**, centrée sur lui (`setReferenceCamera` le temps du dessin, puis la caméra de la scène rendue) : le carré est maintenant dans le monde de la zone `windows`, hors de la vue par défaut de la fenêtre d'outils.
- **Les gestes de souris de `Pathfinding2D`** ne sont pas des touches : l'aide les écrit en toutes lettres (« Left click », « Shift + left click », « Right click »).
- **Sélecteur Dijkstra/A* fixé en haut à droite de la fenêtre**, pas dans la zone `paths` : `ValueSelector` dessine toujours sur `screenCamera2D()` (choix de la GUI, `architecture/gui.md`), il ne peut pas suivre la caméra du monde. Un clic sur ses flèches au-dessus d'une grille peint aussi la case dessous.
- **Pinceau des murs (`WallBrush`) et dessin (`GridPainter`)** en deux petites classes du package au lieu d'une méthode de `WallGrid`, qui reste sans GL et sans entrées.

Vérifié :
- tests des systèmes touchés à chaque étape (`DemoHelpTest`, `WallGridTest`, `SceneChoicesTest`, `DemoScenesTest`, `DemoScenesSmokeGLTest` (les trois scènes chargées deux fois sans fuite, cas `Windows2D` avec T, C, M), `SmokeCasesTest`, `ManualDemoScenesTest`, `ProblemsKitTest`) ;
- suite complète `mvn -o -q test` : passe ; `python tools/manual.py build` : passe ;
- `scenario.py` : `Windows2D` (3 zones ; touche 3 → sans bordure 1920 × 1080, retour au menu → 1280 × 720 fenêtré ; T, C, M → 2 contextes, 4 fenêtres), `Services2D` (`?services`, `?discord` : connecté au tube de Discord, `zone discord`), `Pathfinding2D` (2 zones, `zone reduced`), `leakcheck` des trois scènes sans fuite, 0 erreur et 0 avertissement ;
- une capture cadrée de la zone `paths` : grille, murs, chemin, départ, arrivée et sélecteur à leur place.

À vérifier à la main :
- `Windows2D` : 1, 2, 3 (modes), B, Z, L dans la fenêtre principale, N (seconde fenêtre, mêmes touches, Échap la ferme), M, T (le carré dans la fenêtre d'outils), C, E (second moteur, qui continue après la scène) ; retour au menu en fenêtré après 2 ou 3 ;
- `Services2D` : Discord lancé, touches 1, 2, 3, +, −, C, E sur le profil, puis activité effacée en quittant la scène ;
- `Pathfinding2D` : murs dans les deux grilles, Maj + clic et clic droit dans `paths`, sélecteur Dijkstra/A*, glisser au clic du milieu ;
- aide (F1) en AZERTY : « Z Q S D » sur la ligne de la caméra, et les étiquettes des touches des trois scènes (1, 2, 3 s'affichent « & É " » en AZERTY : ce sont les étiquettes de ces positions sans Maj).
