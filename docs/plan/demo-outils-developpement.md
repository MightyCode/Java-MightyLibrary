# Plan : démo, outils de développement (`DevTools2D`, `Tweaks2D`)

**Statut : validé** (2026-12-15). Objectif « Outils de développement » de `docs/current.md` (gros point « Démo : scènes regroupées par thème »). Pas demandé par Historia (boîte `manques-moteur.md` vide au 2026-12-15).

Décisions prises :
- Nom de la scène réunie : `DevTools2D` (le groupe `DEV_TOOLS` : elle montre aussi les dessins de debug et la capture, pas seulement la console).
- `Tweaks2D` reste à part (zones `values` et `inspector`), avec sa ligne dans `SEPARATE` de `DemoScenesTest`.
- Le flux de la console est arrêté au départ ; commande de scène `feed` et touche F ; plus de ↑/↓ (touches de la caméra libre).
- L'argument de scène `slow` de `CommandsScene2D` est supprimé (il ne servait qu'à vérifier la condition `launched`, couverte par `CommandsTest`).
- Une classe par zone, dans les sous-packages `scenes/devtools/` et `scenes/tweaks/` ; la scène les assemble.
- Le cadre de la capture de région est un objet du monde ; O capture sa place dans la fenêtre, calculée par la caméra.
- Les textes propres à chaque banc sont des textes du monde, dans leur zone ; touches et commandes dans l'aide F1.
- `spawn --at x y` en unités du monde ; sans `--at`, au hasard dans la zone `commands`.

## Pour démarrer
- Lire : `docs/architecture/demo.md` (zones, aide, caméra libre, règles de `DemoScenesTest`), `docs/architecture/entrees.md` (« Caméra 2D pilotée »), `docs/architecture/console.md` (ligne « Démo »), `docs/architecture/commandes.md` (ligne « Démo »), `docs/debug-tools.md` (lignes qui citent `TweakInspector2D` et `ConsoleFeedScene`), `docs/limites.md` section « Démo ».
- Modèle d'une scène à zones : `demo/.../scenes/SharedMaterial2D.java` (`DemoZones.of(this, DemoCamera.free(this))`, `zones.place(...)`, `zones.display()`), et ses `.zone(...)` dans `DemoScenes`.
- Branche de sujet suggérée : `feature/demo-dev-tools`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Chemins sous `demo/src/main/java/io/github/mightycode/mightylibdemo/` (abrégé `demo/…`).

- **`scenes/CommandsScene2D`** (232 lignes) : commande de scène `demo:spawn` (`CHEAT`, condition `CommandCondition.launched`) : `spawn <1..100> [--color red|green|blue] [--size 0.5..4] [--at x y] [--shape square|wide|tall]`, `spawn clear`, `spawn list` (`DEV`, `data.shapes`). Ajoutée dans `init` (répond « Scene still loading » pendant le chargement). `--at` et les positions au hasard sont en pixels de la fenêtre. Argument `slow` lu dans `createLoadingScene` (chargement de 3 s). Texte centré en haut de la fenêtre avec le nombre de formes.
- **`scenes/ConsoleFeedScene`** (110 lignes) : à chaque intervalle (100, 250, 500, 1000, 2000 ms ; ↑/↓ par `ActionId.SELECT_UP/DOWN`), une ligne d'un type tour à tour : `System.out`, `System.err`, `console.print`, ligne longue coupée à la largeur, ligne avec tabulations. Marche dès l'entrée dans la scène. Pas de `DemoHelp`, pas de caméra libre. Seule exception de la démo dans `DemoNoDirectOutputTest` (chemin du fichier, raison).
- **`scenes/SceneArguments2D`** (104 lignes) : `static final SceneArguments ARGUMENTS` (`lines` entier 1..9, `scene` parmi `DemoScenes::Names`), passés à `DemoScenes` (dernier paramètre de `scene(...)`) ; texte des arguments reçus (`args`), de la syntaxe (`ARGUMENTS.usage()`), de `lines` lignes et de la description de la scène nommée (`DemoScenes.Description`). Créée par le code (menu, fumée) : aucun argument, valeurs par défaut.
- **`scenes/DebugDrawing2D`** (136 lignes) : `debugDraw()` de la vue, chaque durée de vie : croix et flèche à chaque image (point qui tourne autour de (640, 360) du monde), traînée de 3 s, ligne tant qu'Espace est tenu (`whileTrue`), cercle 120 images (C), rectangle jusqu'au retrait (R, `DebugDrawHandle`), textes sur l'écran (`EDebugSpace.SCREEN`). Touches lues au clavier brut (`GLFW_KEY_*`).
- **`scenes/ScreenshotScene2D`** (201 lignes) : `Screenshot.request(file, window)` (P) et `Screenshot.request(file, region, 0.5f, window)` (O, région = quart central de la fenêtre, cadre jaune sur `screenCamera2D()`) ; fichiers dans `screenshots/` du dossier du joueur ; états des 6 dernières demandes (attente, écrite + taille, échec) en texte sur l'écran.
- **`scenes/TweakInspector2D`** (204 lignes) : tweaks globaux `demo:inspector.physics.gravity`, `.bounce`, `demo:inspector.look.color`, `.frozen_color`, `demo:inspector.level.movers` ; carrés qui rebondissent dans une boîte de 1000 × 500 au centre, chacun avec son groupe `entities.mover` (valeurs, moniteurs, boutons `respawn`/`freeze`) ; groupe `level` (moniteur `movers`, bouton `reload`). Se montre par `tweak window`.
- **`scenes/Tweaks2D`** (120 lignes) : carré dont vitesse, taille, couleur et mouvement sont des tweaks globaux, étiquette tweak de son groupe ; changements écrits dans `data/tweaks.txt`. A déjà `DemoHelp` et `DemoCamera.free`.
- **`scenes/DemoScenes`** : entrées de ces six scènes (groupe `DEV_TOOLS`, sorte `TESTBED`).
- **Tests** : `demo/src/test/.../scenes/DemoScenesTest` (`PENDING` : les six scènes sous `DEV_TOOLS = "Outils de développement"` ; `SEPARATE`), `DemoNoDirectOutputTest` (exception `ConsoleFeedScene.java`), `DemoHelpTest` (cite `Tweaks2D` dans un titre, ne change pas). Déjà couverts dans la bibliothèque : condition `launched` (`CommandsTest`, `CommandParserTest`), `SceneArguments` (`SceneArgumentsTest`, `SceneArgumentsTypeTest`), capture (`ScreenshotGLTest`), modèle de l'inspecteur (`TweakInspectorModelTest`…). Le test de fumée lance toute scène enregistrée (aucun cas dans `SmokeCases`).
- **API utiles** : `Camera2D.worldToScreen(x, y, out)` / `screenToWorld` ; `DemoZones.place(nom, x, y, l, h)` (unités du monde) ; `DemoHelp.of(this).keys(…).commands(…)` ; `addCommand` d'une scène (retirée avec elle).
- **Touches** : la caméra libre prend `MOVE_*_2D` (Z Q S D, flèches), Maj, clic droit, molette ; Page Up/Down les zones, F1 l'aide. Restent libres pour `DevTools2D` : Espace, C, R (dessins), P, O (capture), F (flux) — F est `STRIKE_LEFT` dans les jeux, sans effet ici.
- **Docs qui citent ces scènes** : `docs/architecture/commandes.md` (`CommandsScene2D`), `console.md` (`ConsoleFeedScene`), `journal.md` (exception `ConsoleFeedScene`), `plugins-registre.md` (arguments, `SceneArguments2D`), `rendu-debug.md` (`DebugDrawing2D`), `valeurs-reglables.md`, `docs/debug-tools.md` (l. 28, 114, 132 au 2026-12-15 : `TweakInspector2D`, `ConsoleFeedScene`). Scripts locaux non versionnés `tools/scripts/*.py` : sans importance.

## Décisions
- **`DevTools2D`**, groupe `DEV_TOOLS`, `TESTBED` ; zones, dans cet ordre de gauche à droite : `commands`, `console`, `arguments`, `debugdraw`, `screenshot`.
- **`Tweaks2D`** garde son nom ; zones `values` (le carré actuel) et `inspector` (la boîte de `TweakInspector2D`). Ligne `SEPARATE` : « The tweaks: values saved in data/tweaks.txt and an inspector window of their own; with the five zones of DevTools2D the world would hold seven benches » (anglais, comme les autres raisons).
- **Une classe par zone**, package-private, dans `scenes/devtools/` (`CommandsZone`, `ConsoleFeedZone`, `ArgumentsZone`, `DebugDrawZone`, `ScreenshotZone`) et `scenes/tweaks/` (`ValuesZone`, `InspectorZone`) : chacune reçoit la scène et son rectangle du monde, et a `update`, `display`, `unload` (ce qu'elle a créé dans `launch`). Pas d'interface commune imposée si deux méthodes suffisent ; la scène appelle chaque zone. `DevTools2D` et `Tweaks2D` restent dans `scenes/` (identifiants `demo:devtools2d`, `demo:tweaks2d`). Un type commun aux deux sous-packages, s'il en faut un, va dans `scenes/` (package-private impossible entre packages : le garder `public` seulement s'il le faut, sinon dupliquer quelques lignes).
- **Flux de la console** : arrêté au départ. Commande de scène `demo:feed` (`DEV`, condition `launched`) : `feed` (état : marche, intervalle, lignes écrites ; `data` : `running`, `interval`, `lines`), `feed on`, `feed off`, `feed <100..2000>` (intervalle en ms, met en marche). Touche F : marche/arrêt. Texte de la zone : état et intervalle. L'exception de `DemoNoDirectOutputTest` pointe vers `scenes/devtools/ConsoleFeedZone.java`, même raison.
- **Arguments** : `DevTools2D` déclare les `ARGUMENTS` de `SceneArguments2D` (`lines`, `scene`), lus par la zone `arguments` (texte du monde : arguments reçus, syntaxe `scene DevTools2D …`, lignes, description). La description de la scène ne nomme pas de commande (règle de `DemoScenesTest`) : les exemples vont dans l'aide.
- **Commandes** : `spawn` garde sa syntaxe ; `--at x y` en unités du monde ; sans `--at`, au hasard dans le rectangle de la zone `commands`. Commande ajoutée dans `init` comme aujourd'hui. Argument `slow` supprimé avec `createLoadingScene`.
- **Dessins de debug** : le point tourne autour du centre de la zone `debugdraw` (plus (640, 360)) ; touches Espace, C, R inchangées (clavier brut) ; textes `EDebugSpace.SCREEN` gardés, petits, en bas à gauche de l'écran : c'est ce qu'ils montrent (seule chose de la scène fixée à l'écran avec l'aide).
- **Capture** : P = la fenêtre entière ; O = la région du cadre jaune, objet de la zone `screenshot`, convertie en pixels de la fenêtre par `worldToScreen` de la caméra de la scène (coins haut gauche et bas droite, ordre des y à vérifier selon le repère de `Screenshot.request`), coupée aux bords ; cadre entièrement hors de la fenêtre → pas de demande, message `Logger.Warn` et ligne « refused: frame off screen » dans les états. États des 6 dernières demandes en texte du monde dans la zone.
- **Textes** : un texte du monde par zone (au-dessous du titre posé par `DemoZones`), taille en unités du monde ; plus de texte d'aide fixe à l'écran (les touches et commandes sont dans `DemoHelp`). Échap : retour au menu (`ActionId.ESCAPE`), dans les deux scènes.
- **Aide F1 de `DevTools2D`** : touches « Space held draws a line », « C draws a circle for 120 frames », « R adds a rectangle, kept until removed », « P saves the whole window », « O saves the region of the yellow frame at half its size », « F starts or stops the console feed », « Tab completes the words in the console » ; commandes « spawn 3 --color red », « feed 250 », « debugdraw », « scene DevTools2D 3 menu2d », « scene DevTools2D 12 (refused before the scene changes) ».
- **Aide F1 de `Tweaks2D`** : celle d'aujourd'hui plus celle de l'inspecteur (« tweak window », « tweak list demo:tweaks »…).

## Étapes
Une étape = un commit. Chacune compile et laisse `DemoScenesTest` vert.

1. **`DevTools2D`** (ne peut pas être fusionnée seule sans l'étape 3 pour les docs, mais le code est complet) :
   - Créer `scenes/devtools/` avec les cinq zones, en reprenant le code des cinq scènes (adapté : monde, textes, F/`feed`, `--at`, cadre du monde) ; créer `scenes/DevTools2D` (`init` : `addCommand` de `spawn` et `feed` ; `launch` : `DemoHelp`, `DemoZones.of(this, DemoCamera.free(this))`, `place` des cinq zones, lancement de chaque zone ; `update`, `display` : monde, `zones.display()`, `demoHelp.display()` en dernier ; `unload`).
   - `DemoScenes` : une entrée `DevTools2D` avec `ARGUMENTS`, description (deux phrases, ≤ 250 caractères, sans touche ni commande) et cinq `.zone(nom, ligne)` (≤ 100 caractères, titre avant « : ») ; retirer les cinq anciennes entrées.
   - Supprimer `CommandsScene2D`, `ConsoleFeedScene`, `SceneArguments2D`, `DebugDrawing2D`, `ScreenshotScene2D`.
   - Tests : `DemoScenesTest` (lignes `PENDING` des cinq retirées) ; `DemoNoDirectOutputTest` (nouveau chemin). Si la logique sans GL de la région de capture (coins du monde → rectangle de la fenêtre coupé aux bords, ou refus) tient dans une méthode statique de `ScreenshotZone`, un test JUnit `ScreenshotZoneTest` (cadre dedans, à cheval sur un bord, dehors, caméra zoomée). De même la syntaxe de `feed` si elle a une logique propre (intervalle borné) : test par le moteur sans tête seulement si un modèle existe déjà dans la démo, sinon vérification en jeu.
   - Tests à lancer : `-pl demo -Dtest=DemoScenesTest,DemoNoDirectOutputTest,DemoHelpTest` (+ le nouveau).
   - Vérification en jeu (prévenir l'utilisateur) : `python tools/scenario.py "scene DevTools2D 3 menu2d" wait-loaded "?scene" "?zone" "cheats on" "spawn 3 --color red --at 0 0" "?spawn list" "feed 250" "sleep:2" "?feed" "feed off" "zone screenshot" "input key P" "input key O" "wait 30" "?debugdraw" "leakcheck DevTools2D"` (adapter les noms exacts des étapes de `scenario.py`, `--help`).
2. **`Tweaks2D` ← `TweakInspector2D`** (peut être fusionnée seule) :
   - Créer `scenes/tweaks/` (`ValuesZone` : le contenu actuel de `Tweaks2D` ; `InspectorZone` : celui de `TweakInspector2D`, boîte posée dans la zone au lieu du centre de la fenêtre, texte d'aide fixe supprimé) ; `Tweaks2D` assemble les deux zones (identifiants des tweaks inchangés : `demo:tweaks…`, `demo:inspector…`, groupes `entities.mover`, `level`).
   - `DemoScenes` : description de `Tweaks2D` élargie (valeurs et inspecteur), `.zone("values", …)`, `.zone("inspector", …)` ; entrée `TweakInspector2D` retirée ; supprimer `TweakInspector2D`.
   - `DemoScenesTest` : dernière ligne `PENDING` de l'objectif retirée (la constante `DEV_TOOLS` et son appel `pending(...)` disparaissent) ; ligne `SEPARATE` de `Tweaks2D` (décisions).
   - Tests : `-pl demo -Dtest=DemoScenesTest,DemoHelpTest`.
   - Vérification en jeu : `python tools/scenario.py "scene Tweaks2D" wait-loaded "?tweak tree entities" "tweak press entities.mover#2.freeze" "?tweak get entities.mover#2.frozen" "zone inspector" "tweak window" "leakcheck Tweaks2D"`.
3. **Docs et vérification finale** :
   - Documents listés plus bas ; suite complète `mvn -o -q test`, `python tools/manual.py build` (la page `reference/demo-scenes.md` est régénérée par `ManualDemoScenesTest` : la relire), test de fumée (dans la suite), `scenario.py` des étapes 1 et 2.
   - Bilan dans ce plan.

## Démo
- Les deux scènes sont la démo de ce point (groupe `DEV_TOOLS`) : aucune nouvelle scène hors d'elles.
- Manuel : aucune page ne cite ces scènes (au 2026-12-15) ; seule la page générée `reference/demo-scenes.md` change. Pas d'exemple du manuel à ajouter.

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : la liste des scènes à zones (`SharedMaterial2D`, `DevTools2D`, `Tweaks2D`) ; la règle des sous-packages d'une scène à zones (une classe par zone) si elle devient la façon de faire.
- `docs/architecture/commandes.md` (ligne « Démo » : `DevTools2D`, `demo:spawn` en unités du monde, nouvelle `demo:feed`), `console.md` (ligne « Démo » : zone `console` de `DevTools2D`, commande `feed`, touche F), `journal.md` (exception : `ConsoleFeedZone`), `plugins-registre.md` (exemple d'arguments : `DevTools2D`), `rendu-debug.md` (`DebugDrawing2D` → zone `debugdraw` de `DevTools2D`), `valeurs-reglables.md` (si une scène y est nommée).
- `docs/debug-tools.md` : vérification de la page des tweaks (`scene Tweaks2D`, `zone inspector`), scène de démonstration de l'inspecteur, vérification de la console (`scene DevTools2D`, `feed on`), nouvelle commande `feed` dans la liste des commandes de la démo s'il y en a une.
- `docs/tests.md` : nouveau test éventuel (`ScreenshotZoneTest`) ; noms de scènes cités.
- `docs/limites.md` (« Démo ») : ce que le point laisse (ex. la zone courante de `DemoZones` n'est pas exposée aux scènes) ; aucune ligne prise.
- `docs/current.md` : supprimer la puce « Outils de développement ».
- `docs/decisions.md` : rien, sauf si la classe par zone devient une règle (alors une ligne dans « Kit de test et tests », démo).
- `CLAUDE.md` : rien (aucune de ces scènes n'y est nommée).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Exposer la zone courante de `DemoZones` (pour qu'une zone ne travaille que quand on la regarde) : non demandé ; à noter dans `limites.md`, « Démo », si une zone en a besoin plus tard.
- Les autres objectifs du gros point (`current.md`).

## Questions restantes
- Aucune.

## Modèles recommandés
- Discussion A, étapes 1 et 2 : Claude Opus 5.5, effort `high` (découpage en zones, conversion monde → fenêtre de la capture, nouvelle commande avec syntaxe).
- Discussion A, étape 3 : Claude Sonnet 5.5, effort `medium` (docs, lancement des suites).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (relire un diff de sept scènes au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-outils-developpement.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-dev-tools`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`DevTools2D` : parcourir les cinq zones à la caméra et par Page Up/Down, F et `feed 250` puis console ouverte (²) pendant que le journal défile, Espace/C/R dans la zone `debugdraw`, P puis O avec le cadre à cheval sur un bord et hors de l'écran, `spawn 5 --color red` après `cheats on`, `scene DevTools2D 3 menu2d` et Tab ; `Tweaks2D` : zones `values` et `inspector`, `tweak window`, boutons `freeze`/`respawn`/`reload`, valeur changée puis relance pour retrouver `data/tweaks.txt`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-dev-tools`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étape 1 : `DevTools2D` (groupe `DEV_TOOLS`, `TESTBED`, arguments `lines` et `scene`), zones `commands`, `console`, `arguments`, `debugdraw`, `screenshot` de gauche à droite, une classe par zone dans `scenes/devtools/` (`CommandsZone`, `ConsoleFeedZone`, `ArgumentsZone`, `DebugDrawZone`, `ScreenshotZone`, plus `ZoneArea` package-private : rectangle, fond sombre et textes d'une zone). Les cinq anciennes scènes et l'argument `slow` supprimés. Nouvelle commande `demo:feed` ; flux arrêté au départ, touche F. `spawn --at` en unités du monde, au hasard dans la zone sans lui. Cadre jaune = objet du monde, sa région calculée par `worldToScreen` (quatre coins) puis mise en pixels de la fenêtre par l'image de la scène virtuelle (`WindowInfo.getImageRect`) et coupée à ses bords (`ScreenshotZone.WindowRegion`, testée par `ScreenshotZoneTest`) ; hors de l'image : `Logger.Warn` et « refused: frame off screen ».
- Étape 2 : `Tweaks2D` à deux zones (`values`, `inspector`), classes `ValuesZone` et `InspectorZone` dans `scenes/tweaks/` ; identifiants des tweaks et groupes inchangés ; `TweakInspector2D` supprimée ; `PENDING` sans ligne de l'objectif (constante `DEV_TOOLS` retirée), ligne `SEPARATE` de `Tweaks2D` remplacée.
- Étape 3 : docs (`demo.md`, `commandes.md`, `console.md`, `journal.md`, `plugins-registre.md`, `rendu-debug.md`, `valeurs-reglables.md`, `debug-tools.md` dont la commande `feed`, `tests.md`, `limites.md`, `current.md`).

### Écarts au plan
- Classes de zones `public final` au lieu de package-private : `DevTools2D` et `Tweaks2D` restent dans `scenes/` (identifiants inchangés), et un type package-private d'un sous-package ne s'y voit pas. Seul `ZoneArea`, partagé dans `devtools/`, reste package-private.
- `ArgumentsZone` reçoit `DemoScenes::Description` en paramètre (méthode package-private de `scenes/`) plutôt que de l'appeler.
- Les zones de commandes sont construites dans `init` (pour `addCommand`), toutes les zones de `DevTools2D` avec elles ; chacune a un `launch` appelé par celui de la scène.
- Fond clair du monde (celui de `SharedMaterial2D`, où se lisent les titres bleus de `DemoZones`) et fond sombre propre à chaque zone ; textes blancs dans les zones.
- Le texte de debug fixé à l'écran de la zone `debugdraw` garde le nombre de dessins vivants ; le cadre bleu fixé à l'écran est retiré (seuls les textes restent à l'écran, comme décidé).
- Hors plan : `leakcheck Tweaks2D` lancé après `tweak window` signale une « fuite » (compteurs en baisse) ; seul, il ne trouve rien. Noté dans `limites.md` (*bug relevé*, section des valeurs réglables).

### Vérifié
- `DemoScenesTest`, `DemoNoDirectOutputTest`, `DemoHelpTest`, `ScreenshotZoneTest`, `ManualDemoScenesTest` à chaque étape.
- Suite complète `mvn -o -q test` verte (test de fumée compris) ; `python tools/manual.py build` sans erreur, page `reference/demo-scenes.md` relue (entrées `demo:devtools2d` et `demo:tweaks2d` avec leurs zones, plus aucune ancienne scène).
- En jeu (`scenario.py`) : `scene DevTools2D 3 menu2d`, `zone` (cinq zones), `spawn 3 --color red --at 100 300` puis `spawn list` (positions du monde), `feed 250` puis `feed` (7 lignes en 2 s), `feed off`, P et O dans la zone `screenshot` (région de 284 × 114 pixels = moitié du cadre vu au zoom de la zone), R posé puis retiré (`debugdraw` : `untilRemoved x1` puis rien), `leakcheck DevTools2D` sans fuite ; `scene Tweaks2D`, `tweak tree entities`, `tweak press entities.mover#2.freeze` → `frozen = true`, `tweak press level.reload` → `movers = 3`, `zone inspector`, `tweak window`, `leakcheck Tweaks2D` sans fuite.

### À vérifier à la main
- `DevTools2D` : parcourir les cinq zones à la caméra et par Page Up/Down ; F et `feed 250`, puis console ouverte (²) pendant que le journal défile ; Espace/C/R dans la zone `debugdraw` (le texte en bas à gauche de l'écran reste fixe) ; P, puis O avec le cadre jaune à cheval sur un bord (région coupée) et hors de l'écran (ligne « refused ») ; `spawn 5 --color red` (en mode release, après `cheats on`) ; `scene DevTools2D 3 menu2d` et Tab.
- `Tweaks2D` : zones `values` et `inspector` (lisibilité des textes, carrés dans la boîte), `tweak window`, boutons `freeze`/`respawn`/`reload`, valeur changée puis relance pour la retrouver dans `data/tweaks.txt`.
