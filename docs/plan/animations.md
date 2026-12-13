# Animations : jeux d'animations, données par frame, machine à états

**Statut : validé.**

Décisions prises :
- Un fichier = un **jeu d'animations** (`AnimationSetData`) : une texture, plusieurs animations nommées (`AnimationClip`).
- Format **JSON maison** (extension `.anim` gardée, contenu JSON, le format texte disparaît) et **lecteur de l'export JSON d'Aseprite** (`*.aseprite.json`).
- Par frame : origine (l'ancien point chaud), **points et boîtes nommés** en pixels de l'image depuis l'origine, **événements**.
- Événements : **écouteur** appelé pendant `update` pour **chaque frame franchie**, dans l'ordre, sans allocation ; relayés par `AnimationComponent` à l'entité.
- Lecture : sens avant, arrière, ping-pong, ping-pong inversé, nombre de répétitions (0 = boucle) ; **`playFor(secondes)`** et **`setProgress(0..1)`** par les poids des frames.
- **Machine à états à part** (`AnimationStateMachine`), transitions par **prédicats en code** (et « à la fin de l'animation »), transitions depuis tout état avec priorité ; portée par un composant d'entité.
- Debug : commande **`anim`** (DEV) + points et boîtes par **`DebugDraw2D`** + événements journalisés en DEBUG.
- **Teinte** d'un `Animation2DRenderer` (seul et par le lot) : dernière étape, fusionnable seule.
- **Page du manuel** des animations écrite dans ce point (anglais, puis français), exemple testé.

## Pour démarrer
- Lire : `docs/architecture.md` (section « Animations », « Lot de dessins 2D », « Ressources », lecteurs par extension `IResourceReader`, dessins de debug), `docs/debug-tools.md` (Commandes, dessins de debug), `docs/manuel.md`, `docs/decisions.md` (placeholders, PPU).
- Branche : `feature/animations`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `python tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- `mightylib/.../resources/animation/` :
  - `AnimationData` (ressource `SingleSourceDataType`, une animation : nom de texture + `FrameData[]`, rechargement par `createReloadCopy`/`swapContent`) ;
  - `AnimationDataLoader` (fichiers `.anim` texte : ligne 1 texture, ligne 2 nombre de frames, puis `x,y,l,h,pointChaudX,pointChaudY,durée` en secondes ; erreurs par `TextFormat.error` avec ligne) ;
  - `FrameData` (rectangle, point chaud, durée > 0) ;
  - `FallbackAnimationData` (une frame = toute la texture de repli) ;
  - `Animation` (lecteur : temps, vitesse, boucle, `setFrame`, `isCurrentFrameChanged` jusqu'au `lateUpdate`, données utilisables ou repli par `resources.usable`, redémarrage quand les données changent ; `FrameTexturePosition`, `currentHotPoint(flipH, flipV, out)`) ;
  - `Animator` (animations nommées `addAndInitAnimation(nom, data, boucle)`, `setCurrentAnimation(nom, reset)`, `animationChanged`, vitesses).
- `graphics/renderer/_2D/Animation2DRenderer` : `init(Animator)`, `update()` (avance l'animateur, met à jour UV, position par le point chaud et le PPU de la texture, `lateUpdate`), **retournements `setHorizontalFlip`/`setVerticalFlip` déjà présents** (UV et point chaud en miroir), `setShiftRotation`, lot `sprite2D` par `keepCpuData`.
- `entities/AnimationComponent` : avance et dessine l'animation à l'entité (coin haut gauche + décalage), possède le renderer.
- Lecteurs par extension : `resources/IResourceReader`, enregistrés par `registry.resources().reader(...)` (`LibraryLoaders.readers()`, `Tiled.register`) ; références relatives à un fichier (`ResourceSourcesTest`) ; recherche par chemin (`ResourcesByPathTest`).
- Shader `texture2D` : ne lit pas la couleur du renderer ; le lot `sprite2D` multiplie par la couleur du sommet (`later.md`, « Teinte d'un `Animation2DRenderer` »).
- Fichiers `.anim` : démo `resources/animations/slime.anim`, `stressSlime.anim` ; Historia : `resources/animations/player-*.anim`, écrits par son `tools/aseprite_to_anim.py` depuis le pack « Eris Esra's Character Template 4.2 » (cases 48 × 48, point d'attache fixe = pieds).
- Historia (`docs/architecture.md` du jeu) : `PlayerAnimation` (sans GL) choisit l'animation à chaque tick, force la frame de l'attaque par l'avancement (`setFrame`, poids des images), retournement par le renderer, teinte par son shader `textureTint2D` hors lot ; son `later.md` attend la machine à états du moteur.
- Tests : `AnimationDataTest`, `AnimationTest`, `AnimatorTest`, `FrameTexturePositionTest` (bibliothèque) ; kit : `Animation2DBatchGLTest`, `PixelsPerUnitGLTest`, `TextureRegionsGLTest`, `EntityDrawGLTest` ; démo : `ReferenceSprites2D` (références d'images), `BatchStress2DGLTest` (slimes animés), test de fumée.
- Ailleurs : Aseprite (tags = animations et sens, slices à clés par frame avec bornes et pivot, user data des cels exportées avec `--list-layers`), Godot (`SpriteFrames`, `AnimationTree` séparé), Unity (événements par frame franchie), Paper2D (sockets par frame).

## Décisions
- **Ressource `AnimationSetData`** (`resources/animation`, `*Data` comme les autres) : texture (nom ou chemin relatif au fichier), origine par défaut, `AnimationClip`s nommés. `AnimationData` disparaît. Rechargement à chaud : `swapContent` de tout le jeu ; un `Animation` en cours garde son clip par nom et sa frame bornée.
- **`AnimationClip`** : nom, `FrameData[]`, sens (`EAnimationDirection` : `FORWARD`, `REVERSE`, `PING_PONG`, `PING_PONG_REVERSE`), répétitions (0 = boucle), durée totale précalculée.
- **`FrameData`** gagne : origine (pixels depuis le coin de la frame, défaut du jeu), points nommés (`x, y` depuis l'origine), boîtes nommées (`x, y, l, h` depuis l'origine), événements (noms). Les noms sont internés à la lecture : la recherche par nom est un indice précalculé (`clip.pointIndex("hand")`), lu sans allocation.
- **Format `.anim` (JSON)** :
  ```json
  { "texture": "player", "origin": [24, 48],
    "clips": { "run-side": { "direction": "forward", "repeat": 0,
        "frames": [ { "rect": [0, 864, 48, 48], "duration": 0.1,
                      "points": { "hand": [6, -10] }, "boxes": { "hurt": [-5, -16, 10, 16] },
                      "events": ["step"] } ] } } }
  ```
  `origin` facultatif par frame ; durées en secondes > 0 ; erreurs en `ResourceException` avec le chemin et l'endroit (`clips.run-side.frames[3].duration`). Sans `repeat` ni `direction` : boucle avant.
- **Lecteur Aseprite** (`resources/animation/aseprite`, `Aseprite.register(registry)` comme `Tiled`, ou dans `LibraryLoaders` : décidé à l'étape 3, défaut dans `LibraryLoaders`) : export `--format json-array --list-tags --list-slices --list-layers` ; frames → rectangles et durées (ms → s) ; tags → clips (`direction`, `repeat`) ; image de `meta.image` relative au fichier ; slice nommée `origin` → origine (pivot ou centre bas de sa boîte) ; autre slice : pivot présent ou taille nulle → point, sinon boîte, clé valable de sa frame jusqu'à la clé suivante (règle d'Aseprite) ; user data des cels du calque `events` → événements de la frame (noms séparés par des virgules) ; user data d'un tag `loop=false`/`repeat=n` non lue (les champs du tag suffisent). Champs inconnus ignorés, variantes de version (`w`/`h` ou `width`/`height`) acceptées, une frame sans tag : WARNING. Fichiers de test : un export réel d'Aseprite (écrit pour le projet).
- **Repère des points et boîtes** : pixels de l'image depuis l'origine, y vers le bas comme la feuille. Lus en unités du monde par `Animation2DRenderer.point(index, out)` / `box(index, out)` (et par nom, commodité) : PPU de la texture, échelle, retournements appliqués (boîte retournée = rectangle en miroir autour de l'origine). Les boîtes ne sont que des données : le combat décidera de leur usage.
- **Événements** : interface `IAnimationListener.onAnimationEvent(Animation animation, String event, int frame)` et `onAnimationEnd(Animation)` (fin d'un clip qui ne boucle pas) ; appelés pendant `update`, pour chaque frame entrée (frames franchies comprises, dans l'ordre), y compris la frame 0 au démarrage et à chaque tour ; `setFrame`/`setProgress` vers une frame n'en tirent que si l'option le demande (`setProgress(t, true)` tire les frames franchies depuis l'avancement précédent, sans revenir en arrière). Écouteur qui lève : ERROR, la lecture continue. `AnimationComponent` relaie à son entité (accroche `onAnimationEvent` de l'entité ou d'un composant, et le bus de signaux si l'entité le demande : à aligner sur `EntitySignals` à l'étape 4).
- **Avancement** : `playFor(secondes)` met l'échelle de temps du clip pour qu'il dure ce temps (vitesse gardée à part) ; `setProgress(t)` choisit la frame par les durées cumulées ; `progress()` lu.
- **Modes** : `REVERSE` commence par la dernière frame ; ping-pong ne rejoue pas la frame du bout ; un tour de ping-pong = aller + retour ; `repeat` compte les tours.
- **`Animator`** : construit depuis un jeu (`new Animator(set)` : tous ses clips) ou par ajouts (`add(nom, clip)`, plusieurs jeux possibles) ; `play(nom)` (ne redémarre pas si déjà courant), `play(nom, true)` (redémarre) ; `animationChanged`, `isFrameChanged` inchangés ; écouteur posé sur l'animateur (vaut pour tous ses clips).
- **`AnimationStateMachine`** (`resources/animation`, sans GL, sans entité) : états nommés (un clip chacun, vitesse ou `playFor` facultatifs, accroches `onEnter`/`onExit`), transitions `from → to` avec `BooleanSupplier` ou `whenFinished()`, transitions depuis tout état (`any`) avec priorité (évaluées avant celles de l'état), évaluées dans l'ordre d'ajout à chaque `update`, une seule transition par tick, aucune allocation. `force(état)` pour le jeu. Joue sur un `Animator`. Composant `AnimationStateComponent` (ou option d'`AnimationComponent`, à décider à l'étape 5 : défaut option) qui l'avance avant l'animateur.
- **Debug** : commande `anim` (DEV, `mightylib:anim`) : `anim sets` (jeux chargés, clips, frames), `anim entity <nom>` (clip, frame, avancement, état de la machine, en `data` JSON), `anim draw on|off` (points en croix et boîtes en rectangles par `DebugDraw2D`, couleurs par nom stables). Événements journalisés en `DEBUG` (catégorie du moteur, `Logger.isEnabled` avant le message).
- **Teinte** : couleur de teinte par renderer, multipliée par la texture dans `texture2D` (seul) et écrite dans la couleur des sommets du lot `sprite2D` (groupée sans barrière) ; défaut blanc = image inchangée au pixel près.

## Étapes (un commit chacune)
1. **Modèle et format JSON** : `AnimationSetData`, `AnimationClip`, `FrameData` (origine, points, boîtes, événements), `EAnimationDirection`, lecteur `.anim` JSON (`AnimationSetLoader` remplace `AnimationDataLoader`), repli `FallbackAnimationSetData` (un clip `fallback` d'une frame), rechargement. Migration de `Animation`/`Animator`/`Animation2DRenderer`/`AnimationComponent` au jeu d'animations (API changée sans alias), des deux `.anim` de la démo et de leurs scènes (`Scene2D`, `BatchStress2D`, `PixelPerfect2D`, `ReferenceSprites2D`, `ViewCulling2D`, `BatchRenderers2D`, `FallbackScene`, `Game3D2D`), des tests. Tests : `AnimationSetDataTest` (lecture, défauts, erreurs avec leur endroit, rechargement qui échange tout, origine par défaut et par frame, noms internés), `AnimationTest`/`AnimatorTest` adaptés. Références d'images inchangées (vérifier `ReferenceImagesGLTest`). Non fusionnable seule (tout le reste en dépend, mais elle compile et passe seule).
2. **Lecture** : sens et répétitions, `playFor`, `setProgress`/`progress`, événements et `IAnimationListener` (frames franchies, frame 0, fin, écouteur qui lève), `Animator.play`. Tests sans GL : chaque sens sur 3 et 1 frames, ping-pong sans doublon du bout, `repeat` 1 et 3, grand pas qui franchit plusieurs tours (tous les événements, dans l'ordre), vitesse négative refusée ou documentée, `playFor` = durée exacte, `setProgress` par les poids, aucune allocation (`Allocations` du kit si le test tourne dans un moteur, sinon mesure de la bibliothèque).
3. **Lecteur Aseprite** : `AsepriteAnimationReader` (`*.aseprite.json`), enregistré dans `LibraryLoaders.readers()`. Tests : export réel écrit pour le projet dans `mightylib/src/test/resources` (feuille, tags dans chaque sens, slice `origin`, point, boîte à clés changeantes, calque `events`), variantes de champs, frame hors tag (WARNING), image absente (échec de la ressource).
4. **Points, boîtes et entités** : `Animation2DRenderer.point/box` (unités, PPU, échelle, retournements), commodités par nom, `AnimationComponent` : relai des événements à l'entité, points et boîtes en coordonnées du monde. Tests sans GL des calculs (retournement H et V, échelle, PPU 16 et 32) ; `EntitiesLevelTest`-like si besoin ; test GL du kit (`Animation2DBatchGLTest` complété : point lu = pixel dessiné attendu).
5. **Machine à états** : `AnimationStateMachine` (états, transitions, `any` et priorité, `whenFinished`, `force`, accroches), intégration à `AnimationComponent`. Tests sans GL : transitions dans l'ordre, une par tick, priorité de `any`, fin d'animation, `force`, aucune allocation par tick.
6. **Debug** : commande `anim` (syntaxe déclarée, niveaux, `data` JSON), dessins de debug, journal DEBUG. Tests : `AnimGenComTest` (sets, entity, draw, erreurs), `DebugDraw2DTest`-like pour les dessins comptés.
7. **Démo et manuel** : scène `AnimationEvents2D` (personnage d'un export Aseprite écrit pour le projet : événements affichés, points et boîtes dessinés, machine à états pilotée par les flèches, retournement ; `DemoCamera.free(this)` sauf si les flèches servent au personnage : alors exception à noter avec sa raison, comme `PhysicsCratesScene`), inscrite dans `DemoScenes` ; page du manuel anglaise puis française (`docs/manuel.md`) : format `.anim`, export Aseprite (commande d'export exacte), `Animator`, événements, points et boîtes, machine à états, avec exemple dans `manual/examples` et son test.
8. **Teinte** : couleur de teinte d'`Animation2DRenderer` dans `texture2D` et dans le lot `sprite2D`. Tests : kit `Animation2DBatchGLTest` (teinte seule = par le lot au pixel près, blanc = image inchangée). Fusionnable seule.
9. **Docs** : documents ci-dessous ; `todo-jeu.md` d'Historia (ce que le jeu doit faire) ; ligne `leakcheck` de `manques-moteur.md` rangée dans `later.md` puis supprimée du fichier du jeu.

## Démo
- Nouvelle scène `AnimationEvents2D` (étape 7) dans `DemoScenes`, passe le test de fumée ; les scènes existantes ne sont que migrées.

## Documents à mettre à jour à la fin
- `architecture.md` : section « Animations » réécrite (jeu d'animations, format, lecteur Aseprite, lecture, événements, points et boîtes, machine à états, teinte).
- `debug-tools.md` : commande `anim`, dessins des points et boîtes.
- `decisions.md` : jeu d'animations JSON + lecteur Aseprite ; machine à états à part par prédicats.
- `later.md` : supprimer « Teinte d'un `Animation2DRenderer` » ; ajouter ce qui reste (graphe d'états décrit en fichier si un jeu le demande, lecture du `.aseprite` binaire si l'export gêne) ; ligne `leakcheck` venue d'Historia.
- `futur-discussion.md` : retirer « Animations : machine à états ; import Aseprite ».
- `current.md` : supprimer la ligne « Animations : suites » ; dans « Combat générique », la question « boîtes portées par les frames ou par les composants » trouve son entrée (les frames portent des boîtes de données).
- `CLAUDE.md` : tests couverts (nouveaux tests des animations, commande `anim`, Aseprite, teinte).
- `licence.md` si un fichier Aseprite de démonstration vient d'ailleurs (préférer un fichier écrit pour le projet).
- Historia `documents/todo-jeu.md` : convertir les animations par l'export Aseprite (supprimer `aseprite_to_anim.py`), `PlayerAnimation` sur `AnimationStateMachine` et `setProgress`, teinte du moteur à la place de `textureTint2D`, boîtes d'attaque lues des frames quand le combat existera.
- **Supprimer ce plan.**

## Hors périmètre
- Animation squelettique, tweens de propriétés par piste (type `AnimationPlayer`) : `techniquegraphique.md` / `later.md`.
- Tuiles animées de Tiled (modèle à part, `TileSet.TileAnimation`) et leur bug d'orientation : `later.md`.
- Usage des boîtes pour les dégâts : objectif « Combat générique » de `current.md`.
- Fonctions Lua des animations : objectif « Lua » de `current.md`.
- Lecture du `.aseprite` binaire : `later.md`.

## Questions restantes
- Aucune ; à l'étape 4, choisir comment les événements atteignent le bus de signaux des entités (accroche seule ou option de relai au bus).

## Modèles recommandés
- Discussion A, étapes 1 à 5 : Claude Opus 5.5, effort `high` (modèle de données durable, API de lecture et machine à états, migration large).
- Étapes 6 à 9 : Claude Sonnet 5.5, effort `medium` (commande, démo, manuel, teinte localisée, docs) ; repasser à Opus 5.5 `high` pour l'étape 8 si le lot pose problème.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff à relire contre le plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/animations.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/animations`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `AnimationEvents2D` : événements, points et boîtes avec `anim draw on`, retournement, transitions ; `Scene2D` et `BatchStress2D` : slimes inchangés ; teinte). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/animations`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles du « Bilan » : scène `AnimationEvents2D`, slimes de `Scene2D` et `BatchStress2D`, teinte.

## Bilan
### Fait (un commit par étape)
1. Modèle et format JSON : `AnimationSetData` (texture + clips nommés `AnimationClip`, frames `FrameData` avec origine, points, boîtes, événements), `EAnimationDirection`, lecteur `.anim` JSON (`AnimationSetReader`, erreurs qui nomment l'endroit), `FallbackAnimationSetData`, rechargement (clip retrouvé par son nom, frame gardée), démo et tests migrés.
2. Lecture : sens, tours, `playFor`, `setProgress`/`progress`, `setFrame`, événements par `IAnimationListener` (chaque frame franchie, puis la fin), `Animator.play`.
3. Lecteur Aseprite `*.aseprite.json` (`resources/animation/aseprite`, `EXPERIMENTAL`) ; `ResourceReaders` choisit l'extension la plus longue.
4. Points et boîtes en unités du monde (`Animation2DRenderer.point`/`box`), accroches `Entity.onAnimationEvent`/`onAnimationEnd` et option `AnimationComponent.setSignalEvents` (choix de l'utilisateur : accroche + option signal).
5. `AnimationStateMachine`, branchée dans `AnimationComponent.setStateMachine`.
6. Commande `anim` (`sets`, `entity`, `draw on|off [monde]`), `Animation2DRenderer.debugDraw` (croix et rectangles, couleur stable par nom), `EntityWorld.setAnimationDebugDrawEnabled`, événements au journal en `DEBUG`.
7. Scène `AnimationEvents2D` (chevalier au format de l'export d'Aseprite, `tools/generate_knight.py`), guide du manuel « Animations » en anglais et en français (exemple `KnightAnimations` et son test).
8. Teinte `Animation2DRenderer.setTint` : uniforme `mlTint` (couleur empaquetée, comme `color`) de `texture2D`, couleur des sommets dans le lot `sprite2D`.
9. Documents : `architecture.md`, `decisions.md`, `debug-tools.md`, `later.md`, `current.md`, `futur-discussion.md`, `CLAUDE.md`, `licence.md` ; `todo-jeu.md` et `manques-moteur.md` d'Historia.

### Écarts au plan et raisons
- `Animator.add(nom, jeu, clip)` au lieu d'un objet clip : le rechargement à chaud retrouve le clip par son nom dans le jeu rechargé.
- Export Aseprite sans tag : un seul clip nommé comme le jeu (le plan ne disait rien de ce cas).
- Les fichiers Aseprite des tests et le chevalier de la démo sont écrits au format de l'export d'Aseprite 1.3, pas produits par Aseprite (absent de la machine) : à remplacer par un vrai export (`later.md`, « Animations : suites »).
- Deux défauts existants corrigés dans le périmètre (ils faussaient les points et les événements) : un retournement ne replaçait l'origine qu'au changement de frame suivant ; `AnimationComponent` avançait au temps du moteur au lieu du temps passé à l'update du monde (`Animation2DRenderer.update(secondes)` ajouté).
- Teinte : tout `Renderer` envoie `mlTint` (blanc par défaut, accroches protégées `setTintColor`/`tintColor`) pour qu'un dessin seul ne garde jamais la teinte d'un autre renderer du même programme ; seule `Animation2DRenderer` l'expose publiquement (`setTint`). La touche T de `AnimationEvents2D` la montre.
- `AnimationEvents2D` sans caméra libre (les flèches déplacent le chevalier), ajoutée aux exceptions de `CLAUDE.md`.
- La ligne `leakcheck` d'Historia est rangée dans `later.md`, « Kit de test : suites ».
- Le jeu Historia ne compile plus contre ce moteur (API changée sans alias, mémoire « pas de changement cassant ») : migration notée dans son `todo-jeu.md`. Ses fichiers `todo-jeu.md` et `manques-moteur.md` sont modifiés mais pas commités (son dépôt a d'autres changements en cours de l'utilisateur).

### Vérifié et comment
- `mvn -o test` complet après chaque étape : bibliothèque 2380, kit 267, démo 143, manuel 15, aucun échec (dont `ReferenceImagesGLTest`, `DemoScenesSmokeGLTest`, `BatchStress2DGLTest`, `Animation2DBatchGLTest` : teinte seule = en lot au pixel près, un appel).
- `python tools/manual.py build` (Javadoc avec doclint, deux langues, stricte) et `python -m unittest discover -s tools/tests` : sans erreur.
- En jeu (`scenario.py`) : `Scene2D` et `BatchStress2D` sans ERROR ni WARNING ; `anim sets` (3 jeux) ; `AnimationEvents2D` : marche à gauche retournée, attaque (boîte `hit` puis `hurt` dessinées, événements `step`, `swing`, `hit` listés), retour au repos, teinte T visible ; 0 erreur, 0 avertissement.

### À vérifier à la main
- `AnimationEvents2D` : flèches (marche, retournement, origine aux pieds), Espace (attaque sans déplacement, retour au repos à la fin), liste des événements et de la fin du clip, G (points et boîtes ; aussi `anim draw on|off`, `anim entity knight`), T (teinte).
- `Scene2D` et `BatchStress2D` : slimes inchangés (frames, position, vitesse).
- Teinte : aucun autre sprite de la démo teinté par erreur (scènes à sprites `texture2D` après `AnimationEvents2D`).
