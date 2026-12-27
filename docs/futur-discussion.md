# Futures discussions

Sujets absents du code et de la feuille de route, **sans ordre** : l'utilisateur décide quand. Après discussion, rattacher le sujet à un point de `later.md` (ou en créer un) et le retirer d'ici.

Déjà dans le moteur (ne pas reproposer) : A*, Dijkstra, tweens, son placé en 2D (`SoundSettings.position`/`follow`, `ISoundListener`), dossier de données du joueur (couche du joueur de `ConfigData`, `EngineConfig.setPlayerDataFolder`), modes d'affichage fenêtré / plein écran / sans bordure par fenêtre (`DisplaySettings`), rechargement à chaud des ressources et observateur de fichiers, préchargement de la scène suivante.

## Jeu 2D
- **Sauvegardes et réglages** : `ConfigData` (configs en couches, couche du joueur `data/configs/`, écriture sûre) et `PlayerData` (`Engine.playerData()` : dossier du joueur, chemins limités à ce dossier, écriture atomique sur un worker, dernière version par fichier, attendue à l'arrêt) existent ; reste l'emplacement par système (dossier de données de l'utilisateur), les versions et la migration, et les sauvegardes de partie (ce que le joueur règle est dans les options, `architecture/options.md`). Requis par `save.get/set` en Lua. Ce qu'attend Historia (échéance J1) : plusieurs emplacements (nouvelle partie, effacer) ; dans un emplacement, les `EntityStates` de toutes les salles et du jeu (`global()`) avec les données propres au jeu (salles complétées, secrets, chronomètre, PV) ; écriture à chaque changement de salle et à la sortie, sans fichier à moitié écrit en cas d'arrêt ; un dossier par système. Le jeu garde aujourd'hui les états en mémoire, pour la session.
- **Jeu échantillon d'un autre genre** : les jeux échantillons de la démo qui se servent de la physique arcade et des entités (`JavaPlatformer2D`, `LuaPlatformer2D`) et leurs tests d'acceptation sont des plateformers en vue de côté : aucune acceptation ne détecte une hypothèse de genre dans la physique arcade, le combat ou les entités (`limites.md`, « Physique arcade » : règles de vue de côté, « Combat » : recul, « Entités »). Piste : un petit échantillon vu de dessus (caisses poussées sur les deux axes, coups dans quatre directions, sans gravité), ou une zone de ce genre dans une scène existante ; à placer avant ou après la première version publiée.

## Réseau
- **Permissions par joueur** : opérateur, administrateur, triche autorisée par le serveur ; le niveau des commandes (`ECommandLevel`) ne vaut qu'en local, en réseau, c'est le serveur qui décide.

## Production et distribution
- **Livrer** : installeur `jpackage` (Java intégré) ; prérequis Steam (l'image `jlink`, macOS et la publication du jar : `later.md`, « Distribution et versions »).

## Rendu
- **Version d'OpenGL/GLSL au-delà de 3.3 core** : 4.3+ apporte compute shaders, SSBO, rendu indirect (particules, culling, batching sur GPU) mais exclut macOS (4.1 maximum, OpenGL déprécié) ; 4.1 n'apporte presque rien. Choix de plateformes : garder 3.3 partout, chemin optionnel 4.3 détecté au démarrage avec repli 3.3 (par remplacement du service des shaders : son prélude écrit le `#version`, `IShaderService.prelude` ; un define global peut signaler le chemin 4.3 aux fichiers), ou abandon de macOS en OpenGL (Vulkan/MoltenVK plus tard).

## Qualité
- **Aucune allocation par frame** (pools, réutilisation) comme règle générale, pas seulement pour les particules.
- **Texte avancé** : polices de secours (accents, CJK), texte enrichi (couleurs, icônes de touches), dialogues lettre par lettre.
- **Accessibilité** : sous-titres, taille du texte, modes daltoniens (remappage déjà prévu).
- **Futures qu'on peut ignorer** : `PlayerData.write`/`delete` et `EntityStates.save` rendent un `CompletableFuture` dont l'échec est déjà signalé (WARNING) ; Error Prone (`FutureReturnValueIgnored`, actif dans `game-parent`) oblige chaque appel à `CompletableFuture<Void> ignored = …`, dans le moteur comme dans un jeu. Piste : `@CanIgnoreReturnValue` (`error_prone_annotations`, Apache 2.0, en `requires static` comme `apiguardian`), une dépendance de plus à décider.
- **Partage du pool des workers entre moteurs** : le pool du processus a la taille du plus grand quota (`EngineConfig.maxThreads`), pas leur somme ; un moteur qui occupe tous les threads par des tâches longues fait attendre les autres (serveur et client dans un processus, éditeur à plusieurs moteurs). Pistes : pool à la somme des quotas plafonnée, part garantie par moteur, priorités ou groupes de tâches (comme les groupes de `WorkerThreadPool` de Godot).
- **Connexions GLFW en commun** : `MonitorConnections` reprend presque ligne pour ligne `GamepadConnections` (accroche remplaçable, un écouteur par moteur, prévenu sous sa propre activation) ; une classe paramétrée par l'accroche les réunirait.
- **Boîtes des tuiles en commun** : `TileMapArcadeGrid` et `TileMapOccluderGrid` construisent chacune le cache des zones d'une tuile par type (boîte englobante mise à l'échelle de la case, WARNING une fois par tuile non rectangulaire), code copié. Piste : un cache commun des zones par type de tuile (`resources/map`), relu par version de la carte, que les deux grilles (et la zone de découpe à venir) lisent.
- **PNG des outils Python en commun** : `tools/cut_sheet.py` (lecture de tous les types et écriture), `generate_stress_atlas.py` (lecture), `generate_gui_frame.py`, `generate_layers.py` et `generate_skybox.py` (écriture) ont chacun leur code PNG, copié. Piste : un module `tools/png.py` sans dépendance, celui de `cut_sheet.py` (le seul testé, `test_cut_sheet`).
