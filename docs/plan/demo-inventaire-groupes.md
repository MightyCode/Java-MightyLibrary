# Plan : démo, inventaire des scènes par groupe et ordre de fusion

**Statut : validé** (2026-12-15). Objectif « Inventaire par groupe et ordre de fusion » de `docs/current.md` (gros point « Démo : scènes regroupées par thème »). Ce plan range les 67 scènes de `DemoScenes` dans des groupes, dit lesquelles fusionner, la scène qui reste par groupe et l'ordre des fusions, et fixe le critère de fin du gros point. Son implémentation fait le **socle** commun (groupes dans `DemoScenes`, menu, descriptions courtes, aide et zones) et réécrit `current.md` ; les fusions elles-mêmes sont les objectifs suivants de `current.md` (un `/planification-ml` ou un `/implement-next-objective` chacune).

Décisions prises :
- **Forme d'une scène fusionnée : des zones dans un seul monde**, parcouru à la caméra libre, chaque zone avec son titre ; pas de pages. Chaque touche n'a qu'un sens par scène.
- **Groupe et sorte déclarés dans `DemoScenes`** (banc visuel, jeu échantillon, mesure, référence) : le menu trie et filtre par groupe, la page du manuel est rangée par groupe, un test refuse une scène sans groupe. Première étape de code, avant toute fusion.
- **Scènes `Reference*` : dans la démo, hors du menu** sauf si on les cherche ; la commande `scene` les ouvre toujours.
- **Doublons supprimés** : une scène que couvrent déjà un exemple testé du manuel ou une autre scène est supprimée, pas fusionnée ; ce qu'elle seule montrait passe d'abord dans un test ou dans l'exemple du manuel.
- **Scènes qui restent renommées, `<Groupe>2D` partout** : le nom dit tout ce que la scène montre (nom du groupe), puis la dimension, sans suffixe `Scene` (`PhysicsCrates2D`, `GUIWidgets2D`, `SVG2D`, `Menu2D`…). `Scene2D` et `MenuScene` sont renommées aussi (`CLAUDE.md`, `scenario.py`, scénarios `menu-*.txt`, tests de la bibliothèque à suivre).
- **Descriptions courtes, aide dans la scène** : deux phrases au plus, plafond vérifié par un test (vers 250 caractères ; médiane 187, 20 descriptions au-dessus de 300, 7 au-dessus de 600, `LuaPlatformer2D` 1 628, au 2026-12-15). Les touches et les commandes passent dans l'aide affichée par la scène (panneau commun de la démo, F1). Une scène fusionnée montre plus de choses : son résumé dans le menu est la description suivie d'**une ligne par zone**, déclarée avec la scène ; le panneau du menu défile quand le tout dépasse.
- **Deux jeux échantillons et un banc de physique** : `LuaPlatformer2D` absorbe `Combat2D` et `GameTime2D` ; le jeu Java (`EntitiesScene2D`) absorbe `TiledMapScene2D` ; `PhysicsCratesScene` reste à part (scénario d'acceptation rejoué, tuiles éditables) et absorbe `PixelPerfect2D`.
- **Scènes supprimées** : `WorldUnits2D`, `TileMapReferences2D`, `ColorSpaceSplit2D`, `GamepadScene`, `DocumentationScene` (ses commentaires passent dans un exemple testé du manuel). `DiscordPresence2D` reste, comme zone de la scène des services (seul moyen d'essayer un vrai Discord).
- **Périmètre de ce plan : le socle et `current.md`**, sans fusion, suppression ni renommage.
- **Ordre des fusions : du moins risqué au plus risqué** (suppressions et renommages, outils de développement, entrées et interface, ressources et fenêtres, rendu 2D, vecteurs après le plan SVG, physique et jeu Java, jeu Lua, 3D).
- **D'une zone à l'autre : commande `zone <nom>` et deux touches** (suivante, précédente), par une aide commune de la démo.
- **3D : fusion légère, en dernier** : `Scene3DBis` rejoint `Scene3D`, `ColorSpaceSplit3D` devient une zone ou une touche de `Scene3D` (5 scènes → 3) ; `CLAUDE.md` (« Priorités ») à suivre.

## Pour démarrer
- Lire : `docs/current.md` ; `docs/decisions.md`, « Kit de test et tests » (ligne « Démo : une scène par groupe de fonctionnalités, un jeu échantillon par grand système ») ; `docs/bonnes-pratiques.md`, point 5 ; `CLAUDE.md`, « Conventions de code » (deux dernières puces : scène par groupe, caméra pilotée) ; `docs/architecture/kit-de-test.md` (test de fumée, `SmokeCases`) ; `docs/architecture/manuel.md` (page générée `reference/demo-scenes.md`).
- Branche de sujet depuis `dev` : `feature/demo-groups`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Liste des scènes** : `demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/DemoScenes.java` (`ALL` : classe, fabrique, description, arguments éventuels ; identifiant `demo:<nom relatif en minuscules>`). Aucune notion de groupe : le menu (`MenuScene`, `SceneChoices`) filtre par texte et trie par nom, dernier ajout ou dernière modification (`SceneHistory`, dates lues de git par nom de classe).
- **Ce qui dépend du nom d'une scène** :
  - tests de la démo (`demo/src/test/java/.../scenes`) : `DemoScenesTest` (toute scène enregistrée), `DemoScenesSmokeGLTest`/`DemoScenesLenientSmokeGLTest` (chaque scène chargée deux fois sans fuite ni ERROR) et leur table `SmokeCases` (cas particuliers : `FallbackScene`, `LayeredTexture2D`, `MultiWindowScene`, `PreloadScene`, `Scene2D`, `Scene3D`), `ReferenceImagesGLTest` (les six `Reference*`), tests d'une scène (`Scene2DTest`, `VectorShapes2DTest`, `BatchStress2DGLTest`, `AnimationEvents2DTest`, `GamepadFeatures2DTest`, `SaveSlotsScene2DTest`, `LuaScripts2DTest`, `CombatLevelTest`, `EntitiesLevelTest`, `CratesLevelTest`/`CratesInputTest`/`CratesLevelPauseTest`, `LuaPlatformerTest`, `TileMapBatchGLTest`), `SceneChoicesTest`/`SceneHistoryTest` (noms pris en exemple) ;
  - tests de la bibliothèque qui nomment une scène en texte (`CommandsTest`, `CommandLineEditorTest` : `Scene2D`, `Scene3D` ; `Batch2DCostBenchTest` : `BatchStress2D`) ;
  - outils (`tools/scenario.py` et ses scénarios `menu-*.txt`, `stress.py`, `profile_batch.py`, `measure_culling.py`, `mighty.py`, `tools/tests/test_manual.py`, générateurs `generate_knight.py`, `generate_layers.py`, `generate_stress_atlas.py`) ;
  - docs (`docs/architecture/*.md` et `docs/debug-tools.md` nomment la scène de chaque système ; `CLAUDE.md` nomme `Scene2D`, `Scene3D`, `Scene3DBis`, `Game3D2D`, `TerrainGeneration3D`, `RopeSimulation2D`) ;
  - manuel : page générée `reference/demo-scenes.md` (`ManualDemoScenesTest` → `demo-scenes.json` → `tools/manual.py`, `render_demo_scenes`), pages `entity-scripts` (`LuaPlatformer2D`) et `gamepads` (`GamepadFeatures2D`) ;
  - le plan non implémenté `docs/plan/svg-decoupe-contours.md` complète `SVGScene`, `ReferenceSVG2D` et `ReferencePaths2D` : ces scènes ne sont ni renommées ni fusionnées avant lui, ou ce plan-là est mis à jour dans la même branche.
- **Exemples du manuel** (`manual/examples`, testés) qui doublent déjà une scène de la démo dans son rôle pédagogique : `WorldUnits` (`WorldUnits2D`), `KnightAnimations` (`AnimationEvents2D`), `DiscordPresence` (`DiscordPresence2D`), `GamepadFeedback` (`GamepadFeatures2D`), `GameClock` (`GameTime2D`), `SwordFight` (`Combat2D`), `TiledRoom` (`TiledMapScene2D`), `Platformer`/`MovingPlatform` (`PhysicsCratesScene`), `LeverRoom`/`LuaLevers` (`EntitiesScene2D`, `LuaPlatformer2D`), `HelloScene2D` (`DocumentationScene`).
- **Boîte d'Historia** (`docs/manques-moteur.md` du jeu, lue le 2026-12-15) : une ligne, le classpath périmé de `scenario.py --project`, corrigée à part sur la branche `fix/scenario-classpath` ; rien pour ce plan.
- **Limites liées** : `docs/limites.md`, « Combat », « Second levier Lua de la démo » (`Combat2D` et `LuaPlatformer2D`), à retirer quand les deux scènes sont réunies.
- **Règles en place** : scène 2D pilotée à la caméra (`DemoCamera.free`), sauf saisie de texte, interface fixe, jeu ou caméra qui suit, menus, chargement, test d'entrées ; nom sans préfixe `Test`, dimension en fin ; 3D secondaire (ne pas refactorer sans demande, ne pas casser).

### Ailleurs (recherche du 2026-12-15)
- **Modèle dominant** : petits exemples à un seul but classés par module, quelques jeux échantillons à part, tests de charge et bancs visuels à part. Bevy sépare cinq sortes par dossier : « API examples », « usage examples », « games », « stress tests », « testbeds » (https://bevy.org/learn/contribute/helping-out/creating-examples/) ; raylib : 7 catégories calquées sur ses modules, jeux dans un dépôt séparé (https://github.com/raysan5/raylib/blob/master/examples/README.md, https://github.com/raysan5/raylib-games) ; Godot : un projet par démo sous `2d`, `3d`, `audio`, `gui` (https://github.com/godotengine/godot-demo-projects).
- **Variantes** : une seule démo qui montre tout, par sections (Dear ImGui, https://github.com/ocornut/imgui/blob/master/docs/FAQ.md) ; les tests sont les exemples, un par fonctionnalité dans un lanceur à liste (libGDX gdx-tests) ; démo dans un module séparé pour n'utiliser que l'API publique (egui, https://github.com/emilk/egui/blob/master/crates/egui_demo_lib/README.md) ; étiquettes par exemple et lanceur à recherche (three.js, https://github.com/mrdoob/three.js/blob/dev/examples/tags.json).
- **Écueils documentés** : démos qui pourrissent (portage des 89 démos de Godot vers la 4.0 ouvert depuis 2022, https://github.com/godotengine/godot-demo-projects/issues/697) ; qualité et portée inégales (https://github.com/godotengine/godot-demo-projects/issues/390) ; exemples pédagogiques inadaptés à la comparaison d'images, d'où les testbeds déterministes de Bevy (https://github.com/bevyengine/bevy/pull/15954) ; exemples supprimés parce qu'ils n'ajoutent rien à la CI (https://github.com/bevyengine/bevy/pull/15993) ; « Game examples are much more expensive to maintain, and should be used sparingly » (Bevy).
- **Critères** : un exemple a un seul but d'apprentissage, il est minimal (Bevy ; raylib conseille moins de 250 lignes) ; le fourre-tout est réservé aux testbeds. Synthèse (aucun projet ne l'écrit ainsi) : séparé si le but est distinct, fusionné si la scène sert à vérifier un système à l'œil, supprimé si elle n'ajoute ni apprentissage ni couverture.
- **Notre écart** : la démo mêle les cinq sortes dans une liste plate. Le rôle pédagogique est dans `manual/examples` : ce qui reste dans la démo est, dans les mots de Bevy, des testbeds par système, des jeux échantillons, des tests de charge et des références d'images.

### Inventaire (67 scènes, au 2026-12-15)
Colonnes : scène (lignes de sa classe) ; ce qu'elle seule montre ; ce qui la nomme hors docs.

**Jeux et salles (8)**
| Scène | Seule à montrer | Tests et outils |
|---|---|---|
| `LuaPlatformer2D` (214, + `platformer/`) | jeu échantillon des entités en Lua : levier, porte, ennemi, tourelle, caisse, zone, état gardé, rechargement à chaud | `LuaPlatformerTest`, manuel `entity-scripts` |
| `EntitiesScene2D` (222, + `entities/`) | entités en Java dans des salles Tiled : levier, plaque, caisse portée, gemme, sortie, état des salles dans les données du joueur | `EntitiesLevelTest` |
| `Combat2D` (178, + `combat/`) | combat : coups dans quatre directions, recul, invincibilité qui clignote, boîtes des frames (`demoDummy.anim`), boîtes dessinées ; joueur Java, ennemi, levier et mannequin Lua | `CombatLevelTest` |
| `GameTime2D` (266) | temps du jeu : menu de pause, gel (hit stop), échelle, horloge enfant, son et vibration qui suivent le temps | aucun |
| `PhysicsCratesScene` (389, + `physicscrates/`) | physique arcade, affichage au pixel et caméra qui suit : scénario d'acceptation rejoué puis bac à sable (tuiles éditées, plateformes, presse) | `CratesLevelTest`, `CratesInputTest`, `CratesLevelPauseTest` |
| `TiledMapScene2D` (196) | lecteur Tiled : tranches, caisses entre les tranches, demi-tuiles, quarts, planches à sens unique | aucun |
| `PixelPerfect2D` (210) | fenêtre 480 × 270 à facteur entier, bordures, arrondi de la caméra, curseur en unités | aucun |
| `AnimationEvents2D` (190) | export d'Aseprite : clips, origine, points, boîtes, événements, machine à états | `AnimationEvents2DTest`, `generate_knight.py` |

**Rendu 2D (11)**
| Scène | Seule à montrer | Tests et outils |
|---|---|---|
| `Scene2D` (306) | « scène 2D principale » : carte de tuiles, animations, textes | cible par défaut de `scenario.py`, `Scene2DTest`, `SmokeCases`, `CommandsTest`, `test_manual.py` |
| `BatchRenderers2D` (232) | les mêmes renderers par le lot 2D, mode du lot (M), grande carte sous une caméra qui suit un chemin, renderers de debug (nœuds, graphe, matrice) | aucun |
| `TextPaddingScene` (100) | marge d'un `Text`, texte coupé aux espaces | aucun |
| `TileMapReferences2D` (136) | les neuf références d'une carte de tuiles | aucun |
| `WorldUnits2D` (137) | unités du monde sous une caméra à 16 pixels par unité | aucun (exemple du manuel testé) |
| `SharedMaterial2D` (221) | matériau partagé, modes de mélange, deux renderers sur un mesh, compteurs | aucun |
| `CustomRenderer2D` (153) | géométrie et shader propres (`MeshRenderer` dérivé) | aucun |
| `ShaderDefines2D` (121) | `defines` des shaders (entrée, global) | aucun |
| `ColorSpaceSplit2D` (136) | même image en linéaire et en gamma (même contenu que `ReferenceColorSpace2D`) | aucun |
| `LayeredTexture2D` (113) | donnée lue de plusieurs fichiers avec son propre repli | `SmokeCases`, `LayeredTextureLoaderTest`, `generate_layers.py` |
| `DebugDrawing2D` (126) | dessins de debug d'une vue et leurs durées de vie | aucun |

**Vecteurs (4)**
| Scène | Seule à montrer | Tests et outils |
|---|---|---|
| `VectorShapes2D` (606) | les sept formes : bords lisses, contours dedans/centrés/dehors, unités, texture, survol | `VectorShapes2DTest` |
| `VectorPaths2D` (259) | chemins : trous, règles de remplissage, courbes par niveau de détail, jointures, tirets | aucun |
| `SVGScene` (138) | fichiers SVG en vecteurs : tailles, `currentColor`, dégradés, niveau de détail | plan SVG en attente |
| `RopeSimulation2D` (540) | corde simulée à la souris | aucun |

**Mesures (2)**
| Scène | Seule à montrer | Tests et outils |
|---|---|---|
| `BatchStress2D` (432) | mesure du dessin 2D : N rectangles, formes, mélange de jeu ; mode du lot, tri | `BatchStress2DGLTest`, `Batch2DCostBenchTest`, `stress.py`, `profile_batch.py`, `scenario.py` |
| `ViewCulling2D` (317) | culling par vue : monde de vingt écrans, compteurs, boîtes dessinées | `measure_culling.py` |

**Outils de développement (7)**
| Scène | Seule à montrer | Tests et outils |
|---|---|---|
| `Tweaks2D` (156) | valeurs réglables globales et de groupe, fichier `tweaks.txt` | aucun |
| `TweakInspector2D` (196) | fenêtre des réglages : hiérarchie, moniteurs, boutons | aucun |
| `CommandsScene2D` (225) | commande propre à une scène (`spawn`) | aucun |
| `ConsoleFeedScene` (110) | une ligne de chaque type au journal, pour essayer la console | `DemoNoDirectOutputTest` |
| `SceneArguments2D` (95) | arguments déclarés d'une scène (`SceneArguments`) | aucun |
| `ScreenshotScene2D` (193) | `Screenshot.request` : fenêtre, région, état | aucun |
| `EngineServices2D` (109) | services du moteur et leurs plugins, service `tick_counter` de la démo | aucun |

**Entrées (5)**
| Scène | Seule à montrer | Tests et outils |
|---|---|---|
| `InputSimulationScene` (158) | état de chaque action et axe tick par tick, entrées simulées | aucun |
| `KeyboardLayoutScene` (116) | touches par position et par étiquette de la disposition, texte tapé | aucun |
| `TextFieldScene2D` (109) | `TextField` et focus de la fenêtre | aucun |
| `GamepadScene` (155) | un carré par joueur, jusqu'à quatre manettes, boutons et axes | aucun |
| `GamepadFeatures2D` (291) | modèle, capacités, vibrations combinées, capteurs, lumière, pavé tactile | `GamepadFeatures2DTest`, manuel `gamepads` |

**Interface et son (3)**
| Scène | Seule à montrer | Tests et outils |
|---|---|---|
| `MenuScene` (486) | le menu de la démo | `SceneChoicesTest`, scénarios `menu-*.txt` |
| `GUIWidgetsScene` (267) | curseurs, sélecteur, effet de secousse, son positionnel | aucun |
| `SoundFormatsScene` (139) | le même son en ogg, wav, mp3, flac | aucun |

**Ressources, chargement, données (7)**
| Scène | Seule à montrer | Tests et outils |
|---|---|---|
| `FallbackScene` (154) | replis des ressources inutilisables | `SmokeCases` (moteur tolérant) |
| `ResourceSourcesScene2D` (120) | sources des ressources (dossier du jeu, jar, `textures.json` de la démo) | aucun |
| `GLLoading` (94) | grosses textures envoyées au GPU par bandes | `ResourcesManualTest` (nom) |
| `PreloadScene` (84) | scène suivante chargée à l'avance | `SmokeCases` |
| `SaveSlotsScene2D` (248) | données du joueur : trois emplacements, écriture atomique | `SaveSlotsScene2DTest` |
| `DocumentationScene` (254) | scène à lire : chaque étape de la vie d'une scène commentée | aucun |
| `LuaScripts2D` (160, + `luascripts/`) | service de scripts : `require`, fonction de Java, erreur, budget, mémoire | `LuaScripts2DTest` |

**Fenêtres, moteur, réseau (5)**
| Scène | Seule à montrer | Tests et outils |
|---|---|---|
| `DisplayModesScene` (161) | fenêtré, plein écran, sans bordure, seconde fenêtre | aucun |
| `MultiWindowScene` (222) | dialogue bloquant, fenêtre d'outil, second contexte avec sa scène | `SmokeCases`, `ProblemsKitTest` (nom) |
| `TwoEnginesScene` (128) | deux moteurs sur un thread | aucun |
| `DiscordPresence2D` (177) | présence Discord (service d'un plugin) | aucun (exemple du manuel testé) |
| `NetworkScene2D` (159) | serveur TCP et client dans le même jeu | aucun |

**Algorithmes (4)**
| Scène | Seule à montrer | Tests et outils |
|---|---|---|
| `PathfindingScene2D` (248) | graphe, Dijkstra, A* sur une grille peinte | `SceneChoicesTest` (nom) |
| `ReducedGraphScene2D` (234) | graphe réduit à ses intersections sur une grille peinte | aucun |
| `CollisionGridScene2D` (149) | `Collision2DGrid` : obstacles testés près de la souris | aucun |
| `WaveFunctionCollapse2D` (138) | carte générée par Wave Function Collapse | aucun |

**Références d'images (6)** : `Reference3D`, `ReferenceColorSpace2D`, `ReferencePaths2D`, `ReferenceSVG2D`, `ReferenceShapesText2D`, `ReferenceSprites2D` (`ReferenceImagesGLTest`, `tools/references.py`) ; ne servent qu'à vérifier.

**3D (5)** : `Scene3D` (566), `Scene3DBis` (289), `Game3D2D` (210), `TerrainGeneration3D` (251), `ColorSpaceSplit3D` (144).

## Décisions
- **Quatre sortes de scènes** (`EDemoKind`) : banc visuel d'un système (`TESTBED`), jeu échantillon (`SAMPLE_GAME`), mesure (`STRESS`), référence d'images (`REFERENCE`). Le rôle pédagogique est dans `manual/examples`, pas dans la démo. Pourquoi : les mêmes sortes que Bevy, sans ses exemples d'API ; une liste plate mêlait tout.
- **Groupe et sorte dans la démo, pas dans le registre du moteur** : `DemoScenes.Entry` les porte, `registry.scenes().register` ne change pas. Pourquoi : aucun jeu ne demande de catégorie de scène ; noté dans `limites.md` comme suite conditionnelle.
- **Un banc par groupe, sauf raison écrite** : `DemoScenesTest` refuse deux scènes du même groupe et de la même sorte, sauf celles d'une table `SEPARATE` (nom → raison : trop grosse, trop différente) et celles d'une table `PENDING` (nom → objectif de `current.md` qui la fusionne, la supprime ou la renomme). `PENDING` se vide au fil des objectifs : vide = gros point fini.
- **Fusionner, supprimer ou garder seule** : fusionnée si elle vérifie à l'œil le même système qu'une autre ; supprimée si un exemple testé du manuel, un test ou une autre scène la couvre ; seule si elle est trop grosse ou trop différente (fenêtre 480 × 270, caméra qui suit, interface fixe).
- **Zones** : une scène fusionnée est un seul monde, une zone par fonctionnalité, chacune avec son titre ; une touche n'a qu'un sens par scène. Pas de pages : elles cacheraient 67 scènes derrière 25 sans retirer les doublons.
- **Noms** : `<Groupe>2D` ou `<Groupe>3D`, sans suffixe `Scene` ni préfixe `Test` ; le renommage se fait dans l'objectif qui fusionne la scène, ou dans l'objectif « Suppressions et renommages » pour une scène qui reste seule.
- **Description** : ce que la scène montre, en deux phrases et 250 caractères au plus (`DemoScenes.MAX_DESCRIPTION`, vérifié par un test) ; ni touche ni commande.
- **Résumé d'une scène à zones** : chaque zone se déclare dans l'entrée de `DemoScenes`, par son nom et une ligne de 100 caractères au plus (`.zone("blend", "Blend modes: the five modes side by side")`). C'est la seule source : le menu et la page du manuel listent ces lignes sous la description, `DemoZones` y prend le titre de la zone et la scène ne donne que ses bornes. Pourquoi : une scène fusionnée a un résumé plus long qu'aujourd'hui, mais il grandit par lignes courtes et lisibles, pas par un paragraphe ; le plafond porte sur chaque élément, pas sur le total.
- **Aide** : les touches et les commandes d'une scène sont dans son panneau d'aide (`DemoHelp`, F1), pas dans sa description.
- **Aides de la démo, pas de la bibliothèque** : `DemoHelp` et `DemoZones` vivent dans `demo/…/main`, à côté de `DemoCamera`.

## Étapes (un commit chacune, dans l'ordre)
Aucune étape ne fusionne, ne supprime ni ne renomme une scène. Chaque étape compile et laisse les tests de la démo verts ; les étapes 2 à 6 peuvent être fusionnées ensemble seulement (une PR), l'étape 1 seule.

1. **`docs/current.md` réécrit** avec les objectifs du gros point (texte dans « Objectifs de `current.md` » plus bas), dont le socle marqué (U), et son critère de fin. Docs seulement.
2. **Groupe et sorte dans `DemoScenes`**.
   - Fichiers : `demo/…/scenes/DemoScenes.java`, nouveaux `EDemoGroup.java` et `EDemoKind.java` (même package), `DemoScenesTest`, `ManualDemoScenesTest`, `tools/manual.py` (`render_demo_scenes`), `tools/tests/test_manual.py`.
   - `EDemoGroup` (ordre du menu, étiquette anglaise) : `GAMES`, `RENDERING_2D`, `VECTOR`, `DEV_TOOLS`, `INPUT`, `GUI_SOUND`, `RESOURCES`, `ENGINE` (fenêtres, services, réseau, scripts), `ALGORITHMS`, `STRESS`, `RENDERING_3D`, `REFERENCES`, `MENU`. Répartition : celle des tableaux de l'inventaire (« Jeux et salles » → `GAMES` ; « Rendu 2D » → `RENDERING_2D`, sauf `DebugDrawing2D` → `DEV_TOOLS` et `LayeredTexture2D` → `RESOURCES` ; « Interface et son » sauf `MenuScene` → `GUI_SOUND` ; `LuaScripts2D`, « Fenêtres, moteur, réseau » → `ENGINE`).
   - `EDemoKind` : `TESTBED`, `SAMPLE_GAME` (`LuaPlatformer2D`, `EntitiesScene2D`), `STRESS` (`BatchStress2D`, `ViewCulling2D`), `REFERENCE` (les six `Reference*`).
   - `scene(type, factory, group, kind, description[, arguments])` ; `Entry.group()`, `Entry.kind()` ; `Entry.zone(name, line)` et `Entry.zones()` (liste vide pour une scène sans zone).
   - Tests (sans GL) : toute entrée a un groupe et une sorte ; noms de zone uniques dans une scène, ligne de 100 caractères au plus ; tables `SEPARATE` et `PENDING` de la décision « Un banc par groupe » (`PENDING` rempli d'après « Objectifs de `current.md` » : chaque scène à fusionner, supprimer ou renommer, avec le nom de son objectif) ; une scène de `PENDING` qui n'existe plus fait échouer le test (la table suit les objectifs).
   - Manuel : `demo-scenes.json` gagne `group`, `kind` et `zones` ; la page `reference/demo-scenes.md` a une section par groupe, dans l'ordre de `EDemoGroup`, et liste les zones d'une scène sous sa description.
3. **Menu par groupe, références hors du menu**.
   - Fichiers : `SceneChoices.java`, `MenuScene.java`, `SceneChoicesTest`, scénarios `tools/…/menu-*.txt` s'ils comptent des lignes.
   - `SceneChoices.ESort.GROUP`, tri par défaut : ordre de `EDemoGroup`, puis nom ; les autres tris restent. La ligne de la liste garde le nom ; le panneau affiche le groupe et la sorte sous le titre. Le filtre cherche aussi dans l'étiquette du groupe.
   - Une scène `REFERENCE` n'est listée que si le filtre n'est pas vide et la désigne (nom ou groupe) ; `scene ReferenceSVG2D` marche toujours.
   - Tests (sans GL) : ordre par groupe, filtre par groupe, références absentes sans filtre et présentes avec `reference`.
4. **Panneau d'aide commun `DemoHelp`** (`demo/…/main/DemoHelp.java`).
   - `DemoHelp.of(scene).keys("E pulls a lever", …).commands("entities list", …)` : panneau sur `screenCamera2D()`, fermé au départ avec le rappel « F1: help » dans un coin, ouvert et fermé par F1 (`ActionId.HELP`, à ajouter) ; titre = nom de la scène et son groupe ; la ligne des touches de la caméra libre est ajoutée seule quand la scène a appelé `DemoCamera.free`. Libéré dans `unload()`.
   - Contenu assemblé par une classe sans GL (`DemoHelpText` ou méthode statique) : test `DemoHelpTest` (ordre des lignes, ligne de caméra, texte vide = pas de section).
   - Aucune scène convertie dans cette étape, sauf `Tweaks2D` comme premier usage.
5. **Descriptions courtes, panneau du menu qui défile**.
   - `DemoScenes.MAX_DESCRIPTION = 250` ; les 67 descriptions réécrites : ce que la scène montre, deux phrases au plus. Les touches et les commandes retirées passent telles quelles dans un appel `DemoHelp` de la scène (déplacement de texte ; l'aide déjà affichée par une scène n'est pas refaite ici : elle l'est à sa fusion).
   - Test : longueur, pas de nom de touche ni de mot `Commands:` dans une description.
   - `MenuScene` : le panneau affiche la description puis une ligne par zone ; la molette sur le panneau fait défiler le tout quand il dépasse sa hauteur (scène à nombreuses zones, scène d'un plugin à longue description). Voir « Questions restantes » pour la découpe.
   - Manuel : la page générée suit seule.
6. **Zones `DemoZones`** (`demo/…/main/DemoZones.java`).
   - `DemoZones zones = DemoZones.of(scene, freeCamera)` ; `zones.place("blend", x, y, width, height)` pose dans le monde le titre de la zone déclarée dans `DemoScenes` (un nom non déclaré est refusé, une zone déclarée jamais posée est une erreur au premier `update`) ; commande de la scène `zone [nom]` (identifiant `demo:zone`, niveau `USER`, syntaxe déclarée avec les noms complétés, sans argument = liste ; `message` lisible, bornes dans les `data`) qui cadre la caméra sur la zone ; deux touches, zone suivante et précédente (`ActionId.ZONE_NEXT`, `ZONE_PREVIOUS` : Page Down et Page Up ; `BatchStress2D`, qui les utilise pour N, recule les siennes et met son aide à jour). Les deux touches entrent dans la ligne commune de `DemoHelp`.
   - Logique sans GL dans une classe à part : ordre, suivante et précédente en boucle, nom inconnu refusé, cadrage (position et zoom pour que la zone tienne dans la vue) ; test `DemoZonesTest` avec `TestCameras`.
   - Premier usage : `SharedMaterial2D` (grille de sprites, rectangles, deux renderers sur un mesh, modes de mélange), qui deviendra `Materials2D` : ses quatre zones déclarées dans son entrée, listées par le menu.
   - En jeu : `python tools/scenario.py "scene SharedMaterial2D" wait-loaded "zone" "zone blend" "?camera"`.
7. **Docs** (liste plus bas), suite complète, vérification en jeu, `manual.py build`.

### Objectifs de `current.md` (texte de l'étape 1)
En-tête, paragraphe de règles et paragraphe de philosophie de `current.md` : inchangés. Paragraphe de cadrage : la démo mêle bancs visuels, jeux échantillons, mesures et références dans une liste plate de 67 scènes (au 2026-12-15) ; cible : environ 36 scènes (27 de 2D, 6 références, 3 de 3D). **Critère de fin** : `DemoScenesTest` passe avec une table `PENDING` vide (chaque scène a un groupe et une sorte, un seul banc par groupe sauf raison écrite, toute description sous le plafond, tout nom en `<Groupe>2D`/`<Groupe>3D`), aucune scène ne double un exemple du manuel, et le test de fumée, les références d'images et `manual.py build` passent.

Objectifs, dans l'ordre. Chacun retire ses scènes de `PENDING`, renomme la scène qui reste, suit les noms dans les tests, `SmokeCases`, les outils, les docs et le manuel, et déplace vers un test ce qui ne servait qu'à vérifier.
- **Socle (U)** : ce plan (supprimé de `current.md` à sa dernière étape).
- **Suppressions et renommages** : supprimer `WorldUnits2D`, `TileMapReferences2D`, `ColorSpaceSplit2D` (vérifier d'abord que l'exemple `WorldUnits`, `TileMapBatchGLTest` et `ReferenceColorSpace2D` couvrent tout ce qu'elles montraient) et `DocumentationScene` (ses commentaires sur la vie d'une scène et de ses ressources deviennent un exemple testé de `manual/examples` et sa page). Renommer les scènes qui restent seules : `MenuScene` → `Menu2D` (scénarios `menu-*.txt`, `leakcheck` de `scenario.py`), `SaveSlotsScene2D` → `SaveSlots2D`, `NetworkScene2D` → `Network2D`, `CollisionGridScene2D` → `CollisionGrid2D`, `AnimationEvents2D` → `Animations2D`. À décider : `SceneHistory` lit les dates de git par nom de classe (suivre les renommages par `git log --follow` ou accepter la date du renommage).
- **Outils de développement** : `DevTools2D` ← `CommandsScene2D`, `ConsoleFeedScene`, `SceneArguments2D` (ses `SceneArguments` passent à la scène qui reste), `DebugDrawing2D`, `ScreenshotScene2D` ; `Tweaks2D` ← `TweakInspector2D`. `DemoNoDirectOutputTest` nomme `ConsoleFeedScene`. À décider : le nom (`DevTools2D` ou `Console2D`).
- **Entrées et interface** : `Inputs2D` ← `InputSimulationScene`, `KeyboardLayoutScene` ; `Gamepads2D` ← `GamepadFeatures2D`, avec une zone « quatre joueurs » reprise de `GamepadScene`, supprimée (`GamepadFeatures2DTest`, page `gamepads` du manuel, note « Manettes » du `docs/notes-moteur.md` d'Historia) ; `GUIWidgets2D` ← `GUIWidgetsScene`, `TextFieldScene2D` ; `Sound2D` ← `SoundFormatsScene` et le son positionnel de `GUIWidgetsScene`. À décider : ces scènes à interface fixe ou à saisie ne se pilotent pas à la caméra ; leurs zones sont des régions de l'écran, et `zone` y met en avant une région au lieu de cadrer la caméra.
- **Ressources et chargement** : `Resources2D` ← `FallbackScene`, `LayeredTexture2D`, `ResourceSourcesScene2D` ; `Loading2D` ← `GLLoading`, `PreloadScene` (et `loadingScenes/`). À décider : `FallbackScene` tourne sous un moteur tolérant dans le test de fumée (`SmokeCases`) ; la scène réunie ne doit pas rendre tolérant le contrôle des deux autres (zone des replis créée à la demande, ou cas de fumée à part).
- **Fenêtres, services, graphes** : `Windows2D` ← `DisplayModesScene`, `MultiWindowScene`, `TwoEnginesScene` (`SmokeCases`, `ProblemsKitTest`) ; `Services2D` ← `EngineServices2D`, `DiscordPresence2D` ; `Pathfinding2D` ← `PathfindingScene2D`, `ReducedGraphScene2D`.
- **Rendu 2D** : `Sprites2D` ← `Scene2D`, `BatchRenderers2D`, `TextPaddingScene` (`Scene2D` est la scène d'exemple de `CLAUDE.md`, `docs/tests.md`, `scenario.py`, `mighty.py`, `test_manual.py`, `Scene2DTest`, `SmokeCases`, `CommandsTest`, `CommandLineEditorTest`) ; `Materials2D` ← `SharedMaterial2D`, `CustomRenderer2D`, `ShaderDefines2D` ; `Stress2D` ← `BatchStress2D`, `ViewCulling2D` (`BatchStress2DGLTest`, `Batch2DCostBenchTest`, `stress.py`, `profile_batch.py`, `measure_culling.py`, `generate_stress_atlas.py`).
- **Vecteurs** (après la fusion du plan `svg-decoupe-contours`) : `VectorShapes2D` ← `VectorPaths2D` (`VectorShapes2DTest`) ; `SVGScene` → `SVG2D`. À décider : `VectorShapes2D` fait 606 lignes ; une seule scène `Vector2D` avec `SVG2D`, ou deux.
- **Physique et jeu Java** : `PhysicsCrates2D` ← `PhysicsCratesScene`, `PixelPerfect2D` (`CratesLevelTest`, `CratesInputTest`, `CratesLevelPauseTest`) ; le jeu Java ← `EntitiesScene2D`, `TiledMapScene2D` (`EntitiesLevelTest`). À décider : son nom (`JavaPlatformer2D`, pendant de `LuaPlatformer2D`).
- **Jeu Lua** : `LuaPlatformer2D` ← `Combat2D` (coups dans quatre directions, recul, invincibilité, mannequin aux boîtes de frames, un seul levier), `GameTime2D` (menu de pause, gel au coup, échelle du temps, horloge enfant). `CombatLevelTest`, `LuaPlatformerTest`, scripts `combat*.lua`, `timejumper.lua`, `timeswing.lua`, page `entity-scripts`, ligne « Second levier Lua de la démo » de `limites.md`, note « Temps du jeu » du `docs/notes-moteur.md` d'Historia. À décider : ce qui reste du joueur Java de `Combat2D`.
- **3D** : `Scene3D` ← `Scene3DBis`, `ColorSpaceSplit3D` ; `CLAUDE.md` (« Priorités ») ne nomme plus `Scene3DBis`.
- **Acceptation** : `PENDING` vide ; relire `SEPARATE` (chaque raison tient encore) ; `docs/architecture/demo.md`, `decisions.md`, `tests.md` et la page du manuel décrivent la démo telle qu'elle est.

## Démo
Aucune nouvelle scène. `Tweaks2D` reçoit le premier panneau `DemoHelp`, `SharedMaterial2D` les premières zones. Pas d'exemple du manuel : `DemoHelp` et `DemoZones` sont propres à la démo.

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` (nouveau, et sa ligne dans `architecture/index.md`) : `DemoScenes` (groupe, sorte, description), menu, `DemoCamera`, `DemoHelp`, `DemoZones`, tables `SEPARATE` et `PENDING` du test.
- `docs/architecture/gui.md` (menu : tri par groupe, références, défilement du panneau) ; `docs/architecture/manuel.md` (page des scènes par groupe).
- `docs/decisions.md`, « Kit de test et tests » : les quatre sortes, zones plutôt que pages, fusionner / supprimer / garder seule, noms, description courte et aide dans la scène, groupe hors du registre du moteur.
- `docs/debug-tools.md` : commande `zone`.
- `docs/limites.md` : nouvelle section « Démo » (catégorie de scène dans le registre du moteur si un jeu le demande ; `DemoHelp`/`DemoZones` dans la bibliothèque si un jeu le demande).
- `docs/tests.md` : `DemoScenesTest` (groupe, sorte, un banc par groupe, plafond des descriptions), `SceneChoicesTest`, `DemoHelpTest`, `DemoZonesTest`.
- `docs/bonnes-pratiques.md`, point 5 : la règle se vérifie par `DemoScenesTest`.
- `CLAUDE.md`, « Conventions de code », puces de la démo : groupe et sorte déclarés, nom `<Groupe>2D`, description de 250 caractères au plus, une ligne par zone déclarée dans `DemoScenes`, touches et commandes dans `DemoHelp`, zones posées par `DemoZones` ; touches de zone dans la puce de la caméra pilotée.
- `docs/current.md` : puce « Socle » supprimée.
- `docs/later.md`, `docs/futur-discussion.md` : rien. Dépôt d'Historia : rien (aucun ajout que le jeu doive prendre).
- Supprimer ce plan (dans la discussion B).

## Hors périmètre
- Toute fusion, suppression ou renommage de scène : objectifs de `current.md`.
- Groupe ou catégorie de scène dans le registre du moteur, aide et zones dans la bibliothèque : `limites.md`, « Démo ».
- Refonte de l'aide que chaque scène affiche déjà : à sa fusion.

## Questions restantes
- **Défilement du panneau du menu** (étape 5) : découper le `Text` par le scissor de la vue (`Scene.setScissor` est une barrière du lot) ou ne donner au `Text` que les lignes visibles, comme `ScrollList` ne crée que ses rangées visibles. À choisir après lecture de `Text` (lignes coupées accessibles ou non) ; le dire à l'utilisateur avant de coder.

## Modèles recommandés
- Discussion A, étapes 1 et 2 : `claude-opus-5-5`, effort `high` (tables `SEPARATE`/`PENDING` et répartition des 67 scènes : une erreur se paie dans chaque objectif suivant).
- Étapes 3, 4 et 6 : `claude-opus-5-5`, effort `high` (petites API durables de la démo, logique du menu, cadrage de la caméra).
- Étapes 5 et 7 : `claude-sonnet-5-5`, effort `medium` (67 descriptions à raccourcir, déplacement de texte, docs).
- Discussion B (`/pr-ml`) : `claude-opus-5-5`, effort `high` (diff large sur la démo, à relire au regard des décisions).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-inventaire-groupes.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-groups`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl demo -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=DemoScenesTest,SceneChoicesTest,…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (menu : tri par groupe, filtre `reference`, zones de `SharedMaterial2D` listées sous sa description, molette sur un résumé qui dépasse ; `Tweaks2D` : F1 ; `SharedMaterial2D` : Page Down, Page Up, commande `zone blend` ; `BatchStress2D` : ses nouvelles touches pour N). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-groups`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (2026-12-15, branche `feature/demo-groups`)
Implémenté sur `claude-fable-5-2`, effort `high` (confirmé par l'utilisateur au lieu de `claude-opus-5-5`), toutes les étapes. Question restante tranchée : **lignes visibles** (le menu coupe le résumé avec `TextWrap.Wrap` et ne donne au `Text` que les lignes qui tiennent).

### Fait
- Étape 1 : `current.md` réécrit (cadrage, critère de fin, objectifs).
- Étape 2 : `EDemoGroup`, `EDemoKind`, `DemoScenes.Entry` (groupe, sorte, `zone(nom, ligne)`), `DemoScenesTest` (tables `SEPARATE` : 14 raisons, `PENDING` : 52 scènes par objectif), `demo-scenes.json` et page du manuel par groupe.
- Étape 3 : `SceneChoices.ESort.GROUP` par défaut, filtre sur l'étiquette du groupe, références hors de la liste sans filtre, ligne « groupe - sorte » dans le panneau.
- Étape 4 : `DemoHelp` / `DemoHelpText` (F1, `ActionId.HELP`), `Tweaks2D` converti.
- Étape 5 : 67 descriptions (249 caractères au plus), test du plafond, des deux phrases et des noms de touche ; touches et commandes déplacées dans un `DemoHelp` de 33 scènes ; `SummaryScroll` et molette sur le panneau du menu.
- Étape 6 : `DemoZones` / `DemoZoneList`, commande `zone`, Page Down et Page Up (`ZONE_NEXT`, `ZONE_PREVIOUS`), quatre zones dans `SharedMaterial2D`, `BatchStress2D` sur K et J.
- Étape 7 : docs (`architecture/demo.md` nouveau, `gui.md`, `manuel.md`, `index.md`, `decisions.md`, `debug-tools.md`, `limites.md` « Démo », `tests.md`, `bonnes-pratiques.md`, `CLAUDE.md`, `current.md` sans « Socle »).

### Écarts au plan et raison
- **`EngineServices2D` dans `ENGINE`**, pas `DEV_TOOLS` comme le tableau de l'inventaire : l'étiquette du groupe dit « services » et l'objectif « Fenêtres, services, graphes » la réunit à `DiscordPresence2D` dans `Services2D`. `DEV_TOOLS` et `ENGINE` ont 7 scènes chacun.
- **Une scène peut être dans `SEPARATE` et dans `PENDING`** : la raison des 14 scènes que le plan garde seules est écrite dès maintenant quand la scène existe déjà sous une forme (`PhysicsCratesScene`, `SaveSlotsScene2D`…) ; son objectif renomme la clé. Les scènes qui naîtront de plusieurs (`DevTools2D`, `Inputs2D`, `Resources2D`, `Loading2D`, `Windows2D`, `Services2D`, `Pathfinding2D`, `Sprites2D`, `Stress2D`) reçoivent leur raison à leur objectif : le test l'exige dès que deux scènes du même groupe sortent de `PENDING`. **Raisons à relire** (elles sont de moi).
- **Scènes `REFERENCE` hors de la règle « une par groupe et par sorte »** (écrit dans le test) plutôt que six lignes identiques dans `SEPARATE`.
- **Test du nom `<Groupe>2D`/`<Groupe>3D` ajouté** (hors `PENDING`) : il fait partie du critère de fin de `current.md`.
- **`Reference3D` sans `DemoHelp`** : le rappel « F1: help » entrerait dans les images de référence ; ses touches restent dans sa Javadoc. Aucune autre scène `Reference*` ne citait de touche.
- **`demoHelp.display()` appelé par la scène**, en dernier dessin : toutes les scènes n'appellent pas `super.display()` au même endroit. La caméra libre d'une scène est connue par un registre faible de `DemoCamera` (`DragOf`).
- **Commande `zone` enregistrée par `DemoZones.of`** (`Commands.register` avec `CommandOwner.Of(scene, "scene")`) : `Scene.addCommand` est protégé.
- **Titre d'une zone = début de sa ligne, avant « : »** (`DemoZoneList.TitleOf`) : une ligne entière de 100 caractères chevauchait le titre de la zone voisine (vu en jeu).
- **Panneau du menu : police 28 → 22** (12 lignes visibles au lieu de 9 : le résumé de `SharedMaterial2D` en fait 15).
- **`BatchStress2D` : K double N, J le divise** ; `BatchStress2DGLTest`, `tools/stress.py`, l'exemple de `tools/scenario.py` et `debug-tools.md` suivent.
- **Scénarios `menu-*.txt`** : fichiers locaux non versionnés de `tools/scripts/`, écrits pour l'ancien menu à boutons ; non touchés.
- **Aide de `InputSimulationScene`** : la description disait « the commands input » sans exemple ; l'aide donne `input key hold D`, `input scroll 3`, `input ENTER`.
- **Scènes à seconde fenêtre** (`EntitiesScene2D`, `PhysicsCratesScene`, `PixelPerfect2D`) : le panneau est dans la fenêtre principale (noté dans `limites.md`, « Démo »).
- **`SVGScene`** reçoit trois lignes (`DemoHelp` sans touche propre : la ligne de la caméra) ; ni renommée ni fusionnée, le plan `svg-decoupe-contours` reste applicable.

### Vérifié et comment
- Tests du système touché à chaque étape (`DemoScenesTest`, `SceneChoicesTest`, `SummaryScrollTest`, `DemoHelpTest`, `DemoZonesTest`), test de fumée GL (65 scènes + 2 tolérantes), `ReferenceImagesGLTest` (7), `BatchStress2DGLTest` (5) : verts après les étapes 4, 5 et 6.
- Suite complète `mvn -o -q test` : 3 616 tests, **un échec hors sujet** : `LuaPlatformerTest.aLeverChangedDuringTheVisitKeepsItsState` cherche des lignes en `\n` dans `lever.lua`, extrait en CRLF sur cette machine (fichier et test non touchés par la branche ; noté *(bug relevé)* dans `limites.md`, « Kit de test »).
- `python -m unittest discover -s tools/tests` : 160 tests verts.
- En jeu (`scenario.py`) : `scene SharedMaterial2D`, `zone` (4 zones), `zone blend` (zoom 1,854, zone centrée), Page Down (retour à `grid`), Page Up, F1 (panneau), menu trié par groupe avec le résumé et « Lines 1-12 of 15 (wheel) », `scene ReferenceSVG2D`, `leakcheck` de `SharedMaterial2D`, `Tweaks2D` et `BatchStress2D` : aucune fuite, 0 erreur.
- `python tools/manual.py build` : construit (anglais et français) ; la page `reference/demo-scenes.md` a ses 13 sections de groupe et les zones de `SharedMaterial2D` sous sa description.
- Après le dernier commit de code : tests de la démo relancés (fumée, références, menu, aide, zones), verts.
- Non fait : `python tools/coverage.py` (plancher non relevé).

### À vérifier à la main
- Menu : tri par groupe (bouton « Sort » ou Tab pour les autres), filtre `reference` (les six références apparaissent), filtre `input` (groupe), zones de `SharedMaterial2D` listées sous sa description, molette sur le panneau quand « Lines … (wheel) » s'affiche.
- `Tweaks2D` : F1 ouvre et ferme le panneau ; `tweak set demo:tweaks.show_help false` le cache.
- `SharedMaterial2D` : Page Down, Page Up, commande `zone blend`, titres des quatre zones.
- `BatchStress2D` : K double N, J le divise.
- Une scène 480 × 270 (`PhysicsCratesScene`) et une scène 3D (`ColorSpaceSplit3D`) : le panneau F1 se lit dans la fenêtre principale.
