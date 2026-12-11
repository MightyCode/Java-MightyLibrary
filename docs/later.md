# Plus tard

Feuille de route, dans l'ordre (suite : `techniquegraphique.md`), guidée par le jeu Historia (voir « Feuille de route : Historia d'abord »). Gros point en cours : `current.md`. Quand il est fini, **discuter** du premier point de la feuille de route (la section qui suit « Écrire `current.md` ») avec l'utilisateur, puis le déplacer dans `current.md` (format ci-dessous).

## Écrire `current.md`

### But
`current.md` est le **seul gros point en cours**, découpé en objectifs qu'on peut terminer. Il dit ce qui reste à faire, rien d'autre : l'état présent est dans `architecture.md`, les raisons durables dans `decisions.md`, l'historique dans git, le détail d'un objectif en cours d'implémentation dans `docs/plan/`. Il sert de point d'entrée aux skills : `/planification-ml` part d'un de ses objectifs, `/implement-next-objective` prend sa première puce (ou celle marquée (U)), `/pr-ml` et `/revue-pratiques` vérifient qu'il ne garde aucune trace de ce qui est fini.

### Cycle de vie
1. `current.md` vide → discuter avec l'utilisateur du point en tête de `later.md` (et des autres documents : un point plus urgent peut exister ailleurs, un prérequis peut manquer).
2. Écrire le point dans `current.md` (format ci-dessous) et retirer sa section de `later.md` ; ce qui n'entre pas dans le point reste dans `later.md`, rattaché à la section qui le traitera. Mettre à jour les renvois (`CLAUDE.md`, `bonnes-pratiques.md`, autres sections de `later.md`).
3. Chaque objectif passe par `/planification-ml <objectif>` → `docs/plan/<sujet>.md`, puis implémentation et `/pr-ml`. Un objectif simple (peu de fichiers, aucun choix de conception ni d'API ouvert) peut aller directement à `/implement-next-objective`.
4. Objectif atteint → supprimer sa puce dans la même branche (ou la réduire à son reste), décrire le nouvel état dans `architecture.md`, supprimer le plan.
5. Dernière puce supprimée → le fichier ne garde que son en-tête : retour en 1.

### Format
- **Titre** : `# Gros point actuel — <nom du point>` (le nom de la section de `later.md`).
- **Paragraphe de règles** (fixe, recopié d'un point à l'autre) : ce qui reste seulement, pas d'historique, propositions à valider avant d'appliquer, changements cassants maintenant, un `/planification-ml` par objectif, signification de (U).
- **Paragraphe de philosophie** (fixe, recopié d'un point à l'autre) : la philosophie de `decisions.md`, qui s'applique à tout point ; elle n'a pas de fin.
- **Paragraphe de cadrage** (trois ou quatre phrases) : pourquoi ce point passe avant les autres (ce qui en dépend), et le **critère de fin** du point entier, vérifiable (ex. « la démo compile contre la seule API publique »).
- **Objectifs** : une puce de premier niveau par objectif, `- **Nom court** : …`, dans l'ordre d'exécution (du moins risqué au plus cassant, prérequis d'abord). Une puce = un objectif planifiable et fusionnable seul (une branche, une PR), ni une tâche de dix minutes ni un point entier. `(U)` sur le plus urgent seulement.
- **Sous-puces** d'un objectif : les constats précis (classe, méthode, champ, chiffre daté « au AAAA-MM-JJ »), la cible, et ce qui reste **à décider** (marqué « à décider » ou « à discuter avant toute décision ») : la planification part de là. Assez de détail pour que `/planification-ml` n'ait pas à relire `later.md`, pas de solution détaillée (elle va dans le plan).
- **Dernier objectif = test d'acceptation** du point quand c'est possible (une démo, un module, une scène qui doit fonctionner).

### Ce qui n'y va pas
- Rien de conditionnel (« si les mesures l'exigent », « si un vrai jeu le demande ») : ces lignes restent dans `later.md` (`bonnes-pratiques.md`, point 6).
- Aucun « fait », « déjà », « aujourd'hui fait X », aucune date de fin.
- Pas de bug découvert hors du point : il va dans « Bugs relevés en passant » ou dans `futur-discussion.md`.
- Pas de second gros point : un objectif qui grossit au point d'en devenir un retourne dans `later.md`.

## Feuille de route : Historia d'abord
Le but à court terme est le jeu **Historia — La Pierre de Vision** (`C:\Autres\Projet\historia-vision-stone`, plateformer 2D / puzzle en pixel art) ; ce qu'il demande au moteur est dans son `documents/06-besoins-moteur.md`, à relire à chaque changement de son GDD. D'où l'ordre des sections qui suivent : les points du moteur que le jeu demande, dans l'ordre décidé par son GDD (entités et Lua, suites de l'import Tiled (monde, salles voisines), éclairage 2D et ombres, son, post-traitement, options, succès), puis le jeu lui-même, projet séparé qui dépend du moteur par un jar temporaire. Les sections après « Historia sur un jar temporaire » ne sont pas demandées par le jeu : on les reprend après, ou plus tôt quand le jeu les montre (bug, coût mesuré). Cette section n'est pas un point : le « point en tête de `later.md` » (cycle de vie ci-dessus, `CLAUDE.md`, `/implement-next-objective`) est la première section qui la suit.
- Chaque point reste générique : rien de propre à Historia dans la bibliothèque (règles du jeu, noms de ses entités), seulement les points d'accroche dont il a besoin.
- Les scènes de démo de ces points peuvent reprendre un morceau du jeu (objet lourd porté, caméra fixée sur lui, plateforme mouvante qui l'emporte) pour éprouver tôt le cœur du concept.
- Un point qui ne sert qu'un autre jeu (le clicker en SVG : « Rendu SVG : suites ») attend son tour plus bas.

## Entités et scripts Lua
Le moteur et le jeu exposent des fonctions que des scripts Lua utilisent pour faire agir les entités, modifiables sans relancer. L'utilisateur en est très satisfait dans un projet C++ (avec un ami) : s'en inspirer en corrigeant ses défauts.
- **Prérequis** : modèle d'entités (ECS et/ou graphe de scène ; aujourd'hui de simples listes par scène), à décider au début du point.

### Entités : ce qu'Historia demande
- Création depuis des données (objets Tiled), mise à jour, ordre de dessin, recherche par type, zone ou nom, destruction ; une entité en porte une autre (point d'attache : objet tenu au-dessus de la tête), bus d'événements (levier → porte).
- **État persistant et état passager** : la logique d'une carte (levier, porte, plaque) survit à son déchargement et à la fermeture du jeu (`PlayerData`), remise à zéro sur demande ; les ennemis sont recréés à chaque entrée. API `save.get/set` en Lua.
- **Scène de jeu qui charge des cartes** : changer de scène à chaque salle afficherait l'écran de chargement ; une scène charge les cartes (et leurs voisines en avance), avec retour en arrière et téléportation ; seules les entités utiles (près de la caméra) se mettent à jour.
- Animations : retournement horizontal, événements sur une frame, points d'attache, boîtes par frame (`Animation`/`Animator`) ; machine à états.
- Combat générique : boîtes d'attaque et de dégâts, recul, invincibilité.
- Temps : pause du jeu sans pause des menus, échelle du temps (arrêt sur image) ; `GameTime` par moteur et tick fixe existent.
- **Valeurs réglables exposées aux scripts** : un script déclare et lit ses valeurs (`tweaks.float("speed", 15)`, dans le groupe de son entité) avec le même modèle (défaut dans le script, valeur par moteur, `tweaks.txt`, commande, fenêtre et page web `tweak`) ; ses moniteurs et boutons aussi, dans le groupe de son entité ; lieu de la déclaration = ligne du script.

### Unité du monde (à trancher au début du point, avec `/planification-ml`)
La caméra 2D convertit déjà les unités (`Camera2D.setPixelsPerUnit`, défaut du projet `EngineConfig.setPixelsPerUnit`), et les tailles en pixels d'image sont divisées par le PPU de la caméra du renderer (`architecture.md`, « Unités de la caméra 2D »). Reste : des images de résolutions différentes (images HD d'un mod) et les mètres d'une physique de corps rigides (Box2D : objets mobiles de 0,1 à 10 m).
- Cible : **Image** : taille d'un sprite en unités = pixels / PPU de l'image, `"pixelsPerUnit"` par texture dans `textures.json` et les tilesets (défaut : celui de la caméra, comme aujourd'hui), comme Unity. **Textes et SVG** : tailles aujourd'hui en unités de leur caméra, non converties (une police de 0,5 dans un monde à 16 PPU = 8 px) ; décider d'une taille en pixels convertie comme les images. **Physique** : la physique arcade a la sienne par monde (`ArcadeWorld2D.setPixelsPerUnit`) ; les corps rigides auront aussi des unités par mètre propres à chaque monde.
- GUI et console restent en pixels virtuels (espace écran).
- 3D : unité déjà libre (perspective, modèles dans leurs unités) ; viser une même unité du monde pour 2D et 3D (≈ 1 m, au choix du projet), le PPU donnant la taille d'un sprite ou d'un texte posé dans un monde 3D (`Game3D2D`). Rien à changer en 3D.
- À fixer au plus tard avant l'API Lua des entités (les distances du gameplay s'y figent) ; lien avec « Tailles automatiques ».

### Bibliothèque
- **LuaJava de gudzpoz** (`party.iroiro.luajava`, MIT, Maven Central, ≥ 4.0.2) : Lua 5.1–5.4 ou LuaJIT natif par plateforme (Windows/Linux/macOS/Android), secours LuaJ. LuaJ seul n'est plus maintenu (~2015). Vérifier l'activité à l'adoption.
- Interface de script indépendante du langage ; LuaJava = première implémentation.
- API **explicite** (fonctions enregistrées une à une, pas de réflexion), bibliothèques Lua limitées (pas de `io`/`os` libres).

### Référence : le projet C++
- Un script par type d'entité, choisi depuis Tiled (propriété `LuaScript`) ; propriétés Tiled copiées dans la mémoire de l'entité (`tiled_tileId`, `tiled_positionX/Y`, `tiled_sizeX/Y`, image…).
- Rappels : `Init`, `Update(dt)`, `Draw`, `DrawLight`, `TakeDamage(damage, direction)`, `SetState(state)`.
- Drapeaux lus par le moteur : `__canTakeDamage`, `__needBeDestroy`, `__needDrawSprite`, `__haveFinishChangeState`…
- Fonctions `_Xxx(entityPtr, …)` : mémoire, sauvegarde permanente, sprite et animations (ajout, lecture, retournement, position, échelle, couleur, fin), sprite de lumière, collisions (catégories/masques, hitbox, déplacement corrigé, traversables, poussables, contact joueur), attaque et dégâts, signaux de logique (levier → porte), création d'entités, UI (vie du boss, textes de dégâts), formes de debug, tremblement, vibration, log, temps.

### Améliorations prévues
- **Entité = objet Lua** (`self:playAnimation("run", true)`), fonctions par module (`sprite`, `physics`, `save`, `ui`, `log`…).
- **Mémoire = table** (`self.memory.hp = 3`) au lieu de `_AddField`/`_SetFloatValue` typés (fini les erreurs int/float) ; propriétés Tiled dans `self.props`.
- `save.get(clé)` → `nil` si absente ; clés à espace de noms par carte/entité.
- Collisions par nom (`"player"`, `"enemy"`, `"environment"`) déclarées par le projet.
- Signaux de logique via le bus d'événements (Modding), pas d'IDs en dur.
- Moteur = générique (sprites, animations, physique, sons, particules, caméra et tremblement, manettes, debug, log, temps, sauvegarde) ; le jeu enregistre ses fonctions par le point d'injection.
- **Rechargement à chaud** des `.lua` en gardant la mémoire des entités ; commandes `lua reload`, `lua eval <code>` (niveau `DEV`).
- **Commandes écrites en Lua** : enregistrées par un script (propriétaire = le script, retirées à son rechargement).
- Erreur de script → log fichier:ligne, entité désactivée, le jeu continue.
- Documentation de l'API générée depuis les fonctions enregistrées.
- À décider : état Lua par scène (environnement isolé par script) ou par entité ; coût Java ↔ Lua mesuré dans `stats`.
- `LuaPlatformer2D` : joueur, ennemi scripté, levier et porte, rechargement à chaud.

## Import Tiled : suites
La lecture des cartes de Tiled est faite (`resources/map/tiled`, `architecture.md`, « Cartes »). Restent, quand Historia ou un autre jeu les demande :
- **Fichier de monde** (`.world` : cartes et leur position, motifs `multiMaps` à décider) : salles voisines (chargement des voisines, carte du jeu, transitions) ; lu par un lecteur du même package. Historia : `tiled/map.world`.
- **Rechargement vu par le jeu** : une carte réenregistrée dans Tiled est relue (dépendances en chaîne, `SlicedTileMapRenderer` reconstruit) ; mais les objets lus par le jeu (corps, entités) ne sont pas recréés : un signal de version (ou un écouteur) à prévoir avec les entités.
- **État d'une carte partagé entre scènes** (avec les sauvegardes) : une `TileMap` est une ressource partagée et modifiable (`setTileType`) ; les changements d'une scène survivent ou non selon que la ressource reste chargée (autre référence, lot), et un rechargement à chaud les perd (WARNING). Cible durable : la ressource est le modèle, le jeu travaille sur une instance (copie des calques) liée aux sauvegardes.
- **Objets → entités** (attend « Entités et scripts Lua ») : aujourd'hui le jeu lit la liste des objets (`ObjectLayer`, `MapObject`) et crée les siens ; propriété de type objet = id d'un autre objet, résolue par `TileMap.object(id)`.
- **Dessin des attributs des calques** : opacité, décalage, teinte et parallaxe gardés dans le modèle, non dessinés par `TileMapRenderer` (WARNING au chargement d'un calque de tuiles qui en a) ; calques d'image et objets texte ignorés (WARNING).
- **Tuiles animées orientées** : une tuile animée retournée ou tournée montre sa première image (l'animation porte l'identifiant de la tuile non orientée).
- **Zones de tuiles** : zone tournée ignorée, ellipse et polygone = boîte englobante dans la grille arcade.
- **Formats refusés** : cartes infinies (morceaux), compression zstd, orientations isométrique et hexagonale, tilesets « collection d'images ».
- **Coût à l'échelle d'un vrai jeu** (suffit à Historia aujourd'hui) : chaque lecture d'une carte ou d'un tileset relit et analyse le JSON de chaque projet `.tiled-project` déclaré (`TiledProjects.classes`), sans se servir des classes déjà lues par la ressource `TiledProject` ; coût en nombre de fichiers × taille du projet. Cible : classes partagées par chemin et version du projet. De même, `Resources.getResourceByPath` reconstruit tout l'index du type à chaque recherche qui échoue (chemin absent) : coût en nombre de ressources par échec ; cible : index tenu à jour par le registre, ou échecs mémorisés jusqu'au prochain changement du registre.

## Éclairage 2D et ombres
Absent : `graphics/lighting` est le Phong de la 3D. Historia : lumière ambiante faible, spots texturés sans ombre posés dans Tiled, lumières ponctuelles dynamiques (objet porté, torches, joueur) arrêtées par les tuiles opaques, lumières attachées aux entités et aux plateformes mouvantes, interface jamais assombrie.
- Image de lumière hors écran (framebuffer) multipliée sur la scène, avant le post-traitement.
- Ombres portées par une **grille d'occultants modifiable à chaque frame** (des tuiles cessent d'arrêter la lumière sans reconstruire la carte), coût mesuré pour des dizaines de lumières sur une carte de plusieurs écrans.
- Dessin masqué d'un calque (cercle à bord tramé autour d'un point, pour les murs creux d'Historia ; la règle elle-même reste dans le jeu).
- À concevoir avant d'écrire le rendu : technique d'ombres (polygones de visibilité sur le CPU, champ de distance, rayons dans le shader), résolution de l'image de lumière (pixels du jeu ou de l'écran), lumière en linéaire ou en gamma (`graphics/color`), place dans le lot 2D.
- Scène de démo (lumières, occultants qui changent), page du manuel.

## Son : positionnel 2D, musique et streaming
Le service OpenAL a des sources possédées et ponctuelles, un écouteur, un arbre de gains et un son muet ; tout est décodé en mémoire.
- Sources placées dans l'espace 2D du monde (attachées aux entités), écouteur attaché à une entité, atténuation réglable ; sources fixes posées dans Tiled.
- **Streaming** des musiques longues.
- Musique en couches synchronisées, fondus entre couches et entre morceaux ; groupes de volume (musique, effets, voix), variation de hauteur des effets répétés.

## Effets 2D : particules et post-traitement
D'après LearnOpenGL « 2D Game » (Breakout).
- **Particules** (absentes) : émetteurs (position, forme, débit, rafales) ; durée de vie, vitesse, forces, couleur/taille/rotation/opacité dans le temps, texture ou région d'atlas ; mélange additif ou alpha ; pool sans allocation par frame ; émetteurs en JSON (`DataType`), injectables ; espace monde ou local.
- **Rendu** : le lot 2D existe (`architecture.md`, Lot de dessins 2D). Mesures de `BatchStress2D` au 2026-11-26 (`tools/stress.py`, `renderCpuMs`, mode `orphan`, seuils dans le script) : rectangles 16 000 tout visibles 2,2 ms (8 002 appels, triés 1,8 ms en 4), 128 000 34 ms ; formes mêlées 16 000 4,3 à 5,2 ms en 3 appels (voir « Formes vectorielles plus lentes », « Culling 2D : suites ») ; mélange de jeu 16 000 (8 000 slimes animés, 4 000 tuiles du même atlas, 3 000 formes, 1 000 textes) 2,9 à 3,6 ms tout visible, 1,7 à 1,9 ms à ~10 % visible. Mesuré sur `BatchStress2D` (RTX 4080 SUPER) : le mode `instanced` envoie deux fois moins de données par quad mais ne gagne pas de CPU quand les instances sont reconstruites à partir des sommets (41 ms contre 33 ms à 128 000 rectangles). Les particules doivent donc écrire **directement des instances** (position, taille, rotation, couleur, région d'atlas par instance, sans renderer ni sommets par particule) : un `BatchFormat` à instances propre aux particules (comme `BatchFormats.SHAPE`, écrit par `put`/`putColor` entre `beginDraw` et `endDraw`), pool de particules sans allocation. Tri par tuile (y-sort des tuiles avec les sprites, `TileMapRenderer` écrit une couche en un dessin) : à ajouter si un jeu le demande.
- **Temps GPU** par frame et par passe (requêtes de timer GL `GL_TIME_ELAPSED`, lues avec un retard de quelques frames pour ne pas bloquer) dans `stats`, pour distinguer un goulot CPU d'un goulot GPU (il mesurerait aussi le coût du `switch` de `shape2DBatch`, programme de lot commun des formes, aujourd'hui estimé seulement par le temps de frame) ; atlas de sprites assemblé automatiquement (des textures différentes coupent le lot aujourd'hui) : à discuter avec l'utilisateur.
- **Programme commun des formes généré** depuis des types de formes enregistrés (identifiant → numéro, fonction GLSL de distance), pour que les formes des projets et des mods rejoignent la série de `shape2DBatch` au lieu d'avoir chacune leur programme de lot (aujourd'hui une forme de projet entre deux formes du moteur coûte deux appels de plus).
- **Post-traitement** sur framebuffer (base `VirtualSceneRenderer`) : tremblement, flou, inversion, fondus, vignette ; enchaînables, par scène. La passe finale réglable existe (`IColorService`, `VirtualSceneRenderer`) : la chaîne s'y branche. Pistes liées au gamma : HDR et tone mapping (framebuffer `RGBA16F`), `EXT_texture_sRGB_decode` (lire une texture sRGB sans décodage pour un dessin gamma, au lieu de la réencoder dans le shader).
- **Ce qu'Historia demande** : étalonnage par table de couleurs (LUT), vignette, fondu entre deux réglages (deux ambiances, ~0,5 s), flash, fondu au noir ; particules (poussière, braises, impacts).
- `ParticlesScene` : plusieurs émetteurs, compteur et temps dans `stats`.

## Options et menus du jeu
Historia : menu Options (affichage, son, touches, accessibilité), menu pause par-dessus le jeu. Existent : `ConfigData` et `PlayerData`, actions et axes, manettes, étiquettes des touches, GUI (boutons, listes, sliders, sélecteurs, champs), modes d'affichage.
- Écran d'options générique, extensible par le jeu ; réglages d'affichage et de son persistants (« Fenêtres », réglages d'affichage du joueur).
- Réassignation des touches et sauvegarde des liaisons (« Entrées : remappage et manettes », juste après).
- Navigation au clavier et à la manette dans les menus (« Console et GUI en jeu », focus de la bibliothèque GUI).
- Thème visuel des composants, dont un thème pixel art (« Thème, tailles automatiques et langues »).
- **Transitions et pile de scènes** : fondus, volets ; pause par-dessus le jeu sans le décharger.

## Entrées : remappage et manettes
- Touches modifiables à l'exécution, sauvegardées/chargées depuis un fichier, sur les clés du registre (identifiants stables, `InputRegistry` ; liaisons par défaut déclarées par les plugins) ; scène prefab de changement des touches.
- **Liaisons des actions du jeu par lettre de la disposition** : la console reconnaît ses raccourcis par `KeyEvent.letter()` ; les liaisons du jeu (`ActionInput`, `ActionId`) restent par position physique : à faire évoluer avec le remappage (lettre de la disposition ou position, au choix de l'action), l'étiquette montrée au joueur venant de `KeyboardManager.keyLabel`.
- **Manettes** (base faite : `GamepadManager`, joueurs, `InputGamepadButton`/`InputGamepadAxis`, virtuelles, commande `gamepad`). Reste :
  - mettre à jour `gamecontrollerdb.txt` du moteur de temps en temps (SDL_GameControllerDB ; le commit est noté dans `licence.md`), à la main ou par un script de `tools/`.
  - **Actions par joueur** (multijoueur local) : aujourd'hui joueur fixe ou `ANY_PLAYER` ; cible `inputManager.getState(action, joueur)`, clavier/souris attribués à un joueur comme une manette.
  - **Ensembles d'actions activables** (« jeu », « menu » : un même stick déplace et navigue, `MOVE_*_2D` et `SELECT_UP/DOWN`) au lieu de verrous par composant (`FreeCamera3DComponent.setLookLocked`).
  - Sensibilité du regard réglable (aujourd'hui `LOOK_SENSITIVITY` de `DemoPlugin`), séparable souris/manette, avec inversion verticale (`scale` négatif).
  - Remappage manette sauvegardé avec le clavier (`Gamepad.parseButton`/`buttonName`).
  - Vibrations, gyroscope : absents de GLFW (SDL ou XInput si besoin).
  - Icônes de boutons selon le modèle (Xbox, PlayStation, Switch) d'après nom/GUID.
  - **Mappings par moteur** : les mappings (`addMappings`, `gamecontrollerdb.txt`) sont ceux de GLFW, donc du processus ; deux moteurs qui écrivent une même GUID, le dernier gagne. Par moteur, il faudrait appliquer nous-mêmes les mappings aux états bruts (`glfwGetJoystickAxes`/`Buttons`) au lieu de `glfwGetGamepadState`.

## Thème, tailles automatiques et langues
Dépend du point d'injection (thèmes et langues fournis par le projet et les mods). Dès maintenant, ne pas figer d'API `Text`/GUI qui empêcherait clés de langue et thème.
- **Langues** (à la Flutter) : `resources/lang/<langue>.json` chargé comme `DataType` ; paramètres `{nom}`, pluriels simples ; langue de repli, log des clés manquantes ; script `tools/` générant des constantes typées ; `Text` liable à une clé, mis à jour au changement de langue ; clés à espace de noms.
- **Thème** : `Theme` en JSON (couleurs, polices, tailles, espacements, styles par composant) géré par `ThemeManager`, lu par les composants GUI au lieu de valeurs en dur (`setFontSize(20)`, `new Color4f(0.5f)`, police d'interface choisie par `EngineConfig.setDefaultFont`).
- **Tailles automatiques** : unité relative à la résolution virtuelle, ancres et pourcentages, recalcul au redimensionnement.
- **Padding du texte** : utiliser `Text.setPadding` dans les composants GUI et l'exposer au thème.
- **Fenêtre des valeurs réglables** (`tweak window`, `TweakPanel`) : couleurs, police et tailles en dur, contrôles dessinés par elle (une fenêtre du moteur n'a pas les actions du projet que lisent `Slider` et `ValueSelector`) ; la passer au thème, et aux composants GUI une fois qu'ils liront la souris sans action du projet (la page web `web/tweaks/` suivra le même thème).
- **Suites de l'inspecteur des valeurs réglables** : graphes des moniteurs (un nombre dans le temps) ; édition de plusieurs instances à la fois (toutes les `entities.enemy#n`) ; annuler/refaire des changements ; choisir un objet dans la scène pour choisir son nœud (avec les entités).
- **Autres pages du serveur HTTP de debug** : console (journal suivi, commandes, complétion), profilage (compteurs de `stats`), scènes (liste, changement, ressources) ; chacune un dossier `web/<nom>/` de la source du moteur.
- **Polices** : gestion des styles (une famille liée logiquement à ses variantes Regular, Bold, Italic, BoldItalic, `setFont(famille, style)` ; le moteur livre déjà les 4 atlas de chaque famille), polices sur plusieurs fichiers (pages, plusieurs tailles), texte net à toutes les tailles (atlas SDF/MSDF, ou atlas généré au lancement depuis le `.ttf`) ; à décider avec l'utilisateur.

## Succès
Absent. Historia en a (dont une partie à défi). Service générique : déclaration, progression, déblocage, enregistrement local (`PlayerData`), notification à l'écran ; point d'accroche pour une plateforme (Steam, « Intégrations plateformes ») plus tard.

## Historia sur un jar temporaire
Le jeu, projet Maven séparé (`C:\Autres\Projet\historia-vision-stone`, module `io.github.mightycode.historia`), moteur installé dans le dépôt Maven local par `python tools/install.py` (temporaire, jusqu'à « Distribution et versions »), tests avec le kit, lancé par `scenario.py --project`. Ses manques du moteur arrivent dans son `documents/manques-moteur.md` (lu à chaque `/planification-ml`, chaque ligne rangée dans le point concerné puis supprimée là-bas).
- Tranche verticale puis production (`06-besoins-moteur.md`, partie 2) ; chaque manque du moteur qu'il montre va dans le point concerné.
- **Source classpath du jeu** : aujourd'hui le jeu lit `resources/` comme dossier relatif au dossier de lancement ; son jar complet lancé ailleurs ne trouve rien. Cible : les ressources du jeu dans son jar (source classpath du jeu dans la pile, comme `assets/<plugin>/` des plugins), le dossier du projet au-dessus en développement (rechargement à chaud). À décider : nom du dossier dans le jar, choix de la source selon le mode ou la présence du dossier.
- Avant un passage du dépôt du jeu en public : sortir ses images de git (paquet hors git, sur le modèle de `tools/demo_assets.py` ; licences des packs dans son `licence.md`).

## Physique 2D : corps rigides et suites (arcade de base : `physics/arcade`)
- Constat : aucune physique de corps rigides dans le moteur. Collisions maison (`physics/collision`, ~500 lignes : `CollisionRectangle`, `CollisionBoundedVolume2D`, `Collision2DGrid`, `replaceComparedTo`), en `float`, pour des tests de recouvrement ; la physique arcade ne s'en sert pas (positions entières).

### Physique arcade : suites, selon les besoins
La base est faite (`physics/arcade`, `EXPERIMENTAL` : acteurs, grille de tuiles et boîtes des tuiles partielles, traversables, solides cinématiques, passagers, poussables, attaches, écrasement, écouteur, commande `physics`). Restent, quand un jeu les demande :
- interface `IPhysicsWorld2D` et injection d'un autre monde (à concevoir avec une seconde implémentation : corps rigides) ;
- catégories de collision par nom déclarées par le projet (attendues par l'API Lua ; aujourd'hui `blocksActors` seul filtre les acteurs entre eux) ;
- vitesse du porteur donnée à l'acteur qui le quitte (*lift speed* : un saut depuis une plateforme mobile garde son élan ; aujourd'hui l'acteur ne garde que sa propre vitesse) ;
- friction (la démo l'écrit elle-même), masses (poussée sans masse aujourd'hui : le jeu ralentit son joueur), pentes (option) ;
- zones de déclenchement, requêtes (boîte, rayon), événements de chevauchement ;
- exposition en Lua (`physics.move` renvoie la position corrigée, comme `_PhysicsReplace` du projet C++) ;
- rendu entre deux ticks (interpolation) : pas maintenant, caméra et objets sont affichés à l'état du dernier tick (aucun renderer n'interpole) ; à reprendre si un jeu vise un affichage fluide au-delà de 60 Hz (touche tous les renderers et la caméra qui suit).

### Caméra 2D : suites
`FollowCamera2DComponent` suit une cible (décalage, zone morte, lissage exponentiel, bornes, arrondi de l'écart, tremblement). Restent, quand un jeu les demande :
- anticipation (*lookahead*) : la caméra regarde devant la cible, selon sa vitesse ou sa direction ;
- verrou vertical jusqu'à l'atterrissage (la caméra ne suit pas un saut tant que la cible n'a pas touché un sol) ;
- zones de caméra par salle venues de Tiled (bornes, réglages), avec l'import Tiled ;
- transitions entre salles (glissement, fondu) au lieu du saut de `snapToTarget`.

### Corps rigides (bibliothèque derrière `IPhysicsWorld2D`)
Pour rotation, empilement libre, articulations (ponts, cordes, ragdolls).
- Candidats : **box2d-jni** (fabmax, Box2D v3 natif, Maven Central, Windows/Linux/macOS ; Java 11 et activité à vérifier), **gdx-box2d** (libGDX, Box2D v3.1), **dyn4j** (pur Java, BSD-3, 5.0.2 de mars 2024, Java 1.6+). Trancher par une scène de démo de corps rigides refaite avec chacun.
- Coexistence avec l'arcade (joueur arcade poussant des caisses simulées) : à prototyper.
- Au début du point : prototype de `PhysicsCratesScene` avec Box2D v3 pour comparer.

### Compatibilité 3D
Interfaces (monde, corps, requêtes, événements) prêtes pour un monde 3D (ex. Jolt) sans changer l'API des entités et scripts ; rien en 3D maintenant.

## Pages du manuel des systèmes existants
- Rendu 2D, ressources, scènes, entrées, commandes… : en anglais, la traduction française en lot avant la version publiée (dont la page `getting-started/test-your-game.md`, en retard sur l'anglaise, et les guides `pixel-perfect-display.md`, `arcade-physics.md` et `follow-camera.md`, sans traduction).

## Kit de test : suites
- **Statut `STABLE`** du package `io.github.mightycode.mightylib.test` avant la première version publiée (« Distribution et versions »), une fois éprouvé par un vrai jeu.
- **Tests sur le chemin de modules** : le kit est classpath seulement (ses ponts partagent des packages du moteur) ; un jeu en module teste sur le classpath (`useModulePath=false`, déjà dans `mightylib-base-parent`). Le passage au chemin de modules demanderait des ponts publics `INTERNAL` dans la bibliothèque, ou `--patch-module`.
- **macOS** : profil `macos-first-thread` (`-XstartOnFirstThread` dans l'`argLine` de Surefire, exécution parallèle de JUnit coupée par `mightylib.test.parallel=false` : les fenêtres y sont créées sur le premier thread, qui ne lance les tests qu'en série) non vérifié sur un Mac, comme les autres natives macOS ; tests sans fenêtre en parallèle sur macOS si les tests à fenêtre peuvent rester sur le premier thread pendant que JUnit en utilise d'autres.
- **Tests de `mightylib` en parallèle** : le module de la bibliothèque lance ses tests en série (les modules du kit, de la démo et des exemples du manuel sont en parallèle). Avant de l'activer : audit des écouteurs et des statiques du processus touchés par ses tests (`Logger` sans moteur, `System.setOut`/`setErr`, propriétés système, pool des workers sans moteur, GLFW), `@Isolated` sur ceux qui les changent ; c'est le module le plus long de `mvn test`.
- **Images de référence : suites**
  - Séries macOS et d'autres pilotes (une par machine qui lance les tests : `python tools/references.py --update` sur elle).
  - Comparaison perceptuelle (FLIP) si le bruit des pilotes l'exige (aujourd'hui : écart par canal et nombre de pixels, `decisions.md`).
  - **Vue `picture` de `ReferenceColorSpace2D` sous llvmpipe** : llvmpipe arrondit gamma, luminosité et contraste autrement selon le processeur du runner (Intel ou AMD), et la tolérance de la vue a déjà dû monter deux fois (15, 40, puis 48 pixels jusqu'à 5 niveaux), chaque fois après une CI rouge sur `dev`. Pansement : la prochaine famille de processeurs peut la dépasser encore. Cible : comprendre l'écart (calcul en `float` du réglage dans le shader, chemin SIMD de llvmpipe selon AVX2/AVX-512) et le supprimer (valeurs choisies loin des arrondis, ou calcul plus stable), sinon une série par famille de processeurs dans `RendererKey`.
  - Repli par le framebuffer de la scène si un pilote ne relit pas une fenêtre cachée (`SceneRunner.capture` échoue alors avec ce message ; aucun cas connu).

## Couverture : ce qui reste
Chiffres des lignes au 2026-11-29 (`sounds` au 2026-12-02), rapport agrégé de tous les tests (`python tools/coverage.py`, plancher 84 % dans `tools/coverage_floor.json`). Une ligne exécutée par le test de fumée n'est pas vérifiée : ces zones ont des chemins exécutés sans assertion.
- **Hors des zones 2D** (sans test ajouté, la 3D est secondaire) : `network` 16 %, `resources/models` 82 % (chargement exécuté par `Scene3D`, peu vérifié), `graphics/renderer/_3D` 79 %, `graphics/lighting/materials` 53 %, `FreeCamera3DComponent` 78 %, `DebugInfoCamera3D` 87 %.
- **Autres zones basses** : `console` 9 % (la console en jeu ; sa logique `console/internal` est à 93 %), `sounds` 74 % (OpenAL testé sur la sortie `null` d'OpenAL Soft ; restent la reprise d'une source possédée après rechargement de son son, la fin d'une source non possédée), `physics` 14 % (hors `collision` et `tweenings`, à 100 % et 99 %).

## Bugs relevés en passant (non corrigés)
- **`tools/manual.py build` a lu une Javadoc périmée** (le 2026-12-10 : celle du 8 décembre, sans `FollowCamera2DComponent`, d'où des liens `[[api:…]]` refusés) alors que son appel de Maven (`test javadoc:javadoc` sur quatre modules) n'a rien signalé ; un `javadoc:javadoc` seul de `mightylib` l'a régénérée, et les constructions suivantes aussi. Reproduit le même jour : un membre public ajouté (`ArcadeWorld2D.willStep`) après une construction réussie, `build` suivant = lien refusé, réparé par le même `javadoc:javadoc` seul. Chercher si le plugin Javadoc saute la génération (données périmées, `-o`) et faire échouer la construction quand `apidocs` est plus ancien que les sources.
- **La commande `camera` ne voit que les caméras de la scène** de la fenêtre ciblée (`CameraGenCom` lit `targetScenes().getCurrentScene()`) : celles d'une `WindowView` (sous-fenêtre, `PixelPerfect2D`) n'y sont pas, même avec `window <réf>` ; lister les caméras de la vue de la fenêtre ciblée.
- **Carte Tiled à tileset écrit dans la carte : échec dans le chargement complet** (`mightylib/src/test/resources/tiled/maps/embedded.tmj`, relevé le 2026-12-11) : lue seule par `TiledMapReaderTest` (`initWithFile`), elle échoue dans un `Resources` qui charge tout (`MapGenComTest`) : « TileSet embedded#inline failed: maps/embedded.tmj: no reader of tile sets for this extension (read: .tsj) », puis la carte par sa dépendance. Le tileset interne semble relu par son chemin (celui de la carte) au lieu d'être pris de la carte ; ajouter `map info embedded` au test une fois corrigé.
- **Dessin seul : ≈ 64 octets alloués par dessin** de tout renderer (`RectangleRenderer` compris) quand toute la suite du kit tourne (pas seul : selon ce que le JIT élimine), dans le chemin commun de `Renderer.display` hors du lot ; à trouver (JFR ne l'échantillonne pas, mesurer par morceaux), puis réactiver `SVGRendererGLTest.aMovingFileDrawnAloneAllocatesNothing`.
- **`Material` : ce qui reste** : attributs nommés du `Mesh` (en plus des canaux) si un besoin apparaît ; matériau complet par sous-mesh de `ModelRenderer` (aujourd'hui un matériau de base et des textures par sous-mesh, part de clé par sous-mesh) ; lumières en uniform block partagé (UBO) ; `SkyboxRenderer` lie encore son cubemap lui-même (hors du `Material` et de sa part de clé).
- **Régions de texture : ce qui reste** (les régions sont limitées dans le shader, `architecture.md`, « Lot de dessins 2D ») : extrusion des régions (pixels du bord dupliqués, au chargement ou par un futur empaqueteur d'atlas, comme TexturePacker ou libGDX `duplicatePadding`) pour les textures à mipmaps (`realistic`), dont les niveaux bas mélangent les régions voisines ; régions pour le texte (`Text` et `FontFile.textureBounds` gardent leur retrait d'un demi-texel, atlas `linear` avec marge entre les glyphes) si un atlas de police sans marge apparaît.

## Rendu SVG : suites
Le moteur lit les SVG et les dessine en vectoriel dans le lot 2D (`architecture.md`, SVG et Rendu SVG : géométrie partagée par niveau de détail, construite sur les workers ; dégradés en couleur moyenne, opacité de groupe multipliée dans chaque forme, clips ignorés). Pas demandé par Historia : à reprendre pour un jeu dessiné en SVG (le clicker prévu), à l'échelle d'un vrai jeu (des centaines à des milliers d'icônes, plusieurs instances d'un même fichier dans des états différents, des mods qui en fournissent). Critère de fin du point : `SVGScene` dessine par le lot 2D des fichiers réels (icônes exportées d'Inkscape ou de Figma) en vectoriel et en texture, animés par le jeu et par leur fichier, sans ERROR ni fuite, comparée à ses images de référence.
- **Dégradés** : rendu des dégradés lus (`SVGGradient` : linéaires et radiaux, unités, transformation, `spreadMethod`, arrêts avec opacité, `href` déjà résolu), dans le lot sans couper la série à chaque dégradé.
  - À décider : où vivent les dégradés (texture de rampes partagée, valeurs par sommet ou par instance), interpolation en gamma ou en linéaire selon le mode de couleur du moteur.
- **Contour semi-transparent sans double couleur** : une polyligne qui se coupe (ou la pointe ouverte d'une flèche sur sa ligne) mélange deux fois la couleur aux croisements ; le corriger pour les contours SVG et pour `PolylineRenderer`/`ArrowRenderer`.
  - À décider : stencil (forme dans le stencil, puis une passe de couleur ; barrière du lot ?) ou couverture maximale (mélange `MAX` dans une cible à part) ; coût sur le lot.
- **Découpe (`clipPath`)** : dessin des chemins de découpe lus (`SVGClipPath` : union de ses formes, sa règle `clip-rule`, ses unités et sa transformation, découpe imbriquée), dans le lot ; un clip rectangulaire aligné sur les axes est le cas courant des exports.
  - À décider : stencil (barrière du lot, profondeur d'imbrication) ou intersection géométrique sur le CPU ; cas rectangulaire par scissor ou par les coordonnées ; clip animé par le jeu.
- **Éléments modifiables et animés par le jeu** : accès à un élément ou un groupe par son `id`, puis position, rotation et échelle autour d'un pivot, opacité, couleurs de remplissage et de contour, visibilité, tracé progressif (part du tracé dessinée, décalage des tirets), sans retrianguler ni réécrire la géométrie des autres éléments ; chaque renderer garde son propre état ; propriétés pilotables par les tweenings du moteur (`physics/tweenings`). Tests sans GL de l'état, test GL du dessin.
  - Les transformations par élément s'écrivent sur le CPU à l'écriture, dans `aModel0`/`aModel1` du format `SVG` (déjà calculés par élément : `SVGRenderer`, `SVGGeometry.Element.transform()`) ; les couleurs et opacités par élément de même.
  - À décider : API d'accès (`svg.element("bras")`, poignée sans allocation par frame).
- **Animations écrites dans le fichier** (SMIL) : `<animate>`, `<animateTransform>`, `<set>` (et `<animateMotion>` à décider), `begin`, `dur`, `repeatCount`, `fill`, `keyTimes`, `values`, `calcMode` ; jouées sur le temps du moteur (`GameTime`), pause, reprise, vitesse et saut par le jeu ; reposent sur les éléments modifiables.
  - À décider : sous-ensemble exact (débuts liés à un événement `begin="x.click"` ? `keySplines` ?), animation lue par instance ou partagée par fichier.
- **SVG en texture** : le rendu vectoriel du moteur dessiné dans une texture (FBO) à une taille donnée, ensuite dessiné comme un sprite (regroupé avec les sprites de la même texture) : même image que le vectoriel, éléments modifiés compris ; rendu exact de l'opacité d'un groupe (le vectoriel la multiplie dans chaque forme : faux où ses formes se recouvrent). C'est aussi la réponse au coût de centaines d'icônes fixes (voir la géométrie GPU instanciée ci-dessous).
  - À décider : atlas commun à plusieurs SVG, taille choisie (pixels de l'écran, HiDPI, zoom), cache par taille et invalidation quand un élément ou une animation change, mipmaps, libération.
- **SVG dans la GUI** : fond et icône des composants (boutons, lignes de `ScrollList`…), états du composant (survol, appui, désactivé) rendus par les éléments modifiables d'un même fichier ; sans figer d'API qui empêcherait le thème (« Thème, tailles automatiques et langues »).
- **Manuel** : page du SVG en anglais (`docs/manuel.md`), exemples dans `manual/examples` avec leurs tests.
- **Test d'acceptation : `SVGScene`** (existe : icônes à plusieurs échelles, teintes, opacités, tirets, `non-scaling-stroke` ; `ReferenceSVG2D`) : à compléter par chaque objectif (dégradés, contour semi-transparent, élément animé par le jeu, animation du fichier, versions vectorielle et texture côte à côte, bouton GUI en SVG) ; fichiers de démonstration écrits pour le projet ou sous licence notée dans `licence.md`.
- **Géométrie GPU instanciée par fichier** (les mesures le demandent) : `SVGRenderer` recopie chaque sommet de sa géométrie dans le lot à chaque dessin (format `SVG`, 84 octets par sommet) ; une petite icône fait ≈ 850 sommets, soit ≈ 72 Ko par dessin : 1 000 icônes = ≈ 58 ms de CPU de rendu par frame (≈ 10 ms à 10 % visibles), 4 000 ≈ 250 ms (`tools/stress.py`, cas `svg`, 2026-12-07). Ne tient pas des centaines d'icônes visibles d'un vrai jeu. Cible : la géométrie de chaque niveau envoyée une fois au GPU (tampon partagé par fichier et niveau, ou un grand tampon commun avec des plages), chaque dessin d'un `SVGRenderer` = une instance (modèle, teinte, opacité) ; table des éléments sur le GPU (transformations, couleurs par élément, pour « Éléments modifiables ») ; regrouper les fichiers d'un même tampon sans couper la série (draw indirect, ou base de sommet par instance). Alternative partielle : « SVG en texture » (ci-dessus) pour les icônes fixes. À mesurer avec le cas `svg` de `BatchStress2D` avant et après.
- **Moins de sommets par petite icône** : la frange d'anticrénelage et les tirets multiplient les sommets (une pièce de 32 pixels ≈ 670 sommets au niveau -1) ; à petite taille, tirets fusionnés ou contour plein sous un pixel, frange partagée entre formes voisines. À voir avec la géométrie instanciée.
- **Niveau de détail par élément** : un niveau pour le document entier, la tolérance de chaque élément divisée par l'échelle de sa transformation ; un élément très agrandi dans le fichier est donc aplati plus fin que nécessaire ailleurs. Un niveau par élément si un fichier réel le montre.
- **Coutures entre formes voisines d'un fichier** : chaque forme a sa frange, mélangée à part : deux formes qui partagent un bord laissent un fin liseré du fond (comme « Jointures visibles entre formes adjacentes » des chemins) ; plus visible dans les exports découpés en nombreuses formes.
- **Courbes dans le fragment shader** (Loop-Blinn, SDF) au lieu des courbes aplaties, si un jeu montre des courbes facettées à fort zoom ou un coût de triangulation trop élevé.
- **Texte SVG** (`<text>`), filtres, masques, CSS externe : hors du point (texte converti en chemins à l'export) ; à rouvrir si des fichiers réels en ont besoin.
- **Lecture du SVG : éléments et CSS signalés et ignorés** (un WARNING par fichier qui les liste) : `<marker>` (flèches des tracés), `<image>` (image matricielle incluse ou liée), `<pattern>` (peinture en motif ; la peinture de repli est prise), `<svg>` imbriqué (nouveau viewport), `<switch>` (ignoré avec son contenu), CSS complexe (combinateurs, pseudo-classes, sélecteurs d'attribut, `@media`) ; à ajouter si des fichiers réels en ont besoin. Les ajouter à `SVGReader`/`SVGTreeBuilder` avec un test sur un fichier écrit pour eux.

## Chemins vectoriels : suites
- **Tirets des formes par distance signée** (cercle, rectangle arrondi, arc…) : seules les formes géométriques ont des tirets (découpés sur le CPU). Cible : un chemin équivalent (`PathRenderer`) quand la forme a des tirets, ou une distance le long du contour dans le shader.
- **Tirets de longueur 0** : non dessinés ; en SVG, avec une extrémité ronde ou carrée, ils font des points. À ajouter au besoin (un point = un cap seul, sans segment).
- **Balayage ou quadratiques de Levien** si le banc (`PathGeometryBenchTest`) ou un vrai jeu le demande : au 2026-12-06, 10 000 segments qui se croisent = 8,3 ms et ~255 Ko alloués par remplissage ; une icône 0,01 à 0,04 ms.
- **Tolérance d'aplatissement élargie par l'épaisseur du contour** : un contour épais sur une courbe aplatie à un quart de pixel peut montrer ses facettes sur son bord extérieur ; la tolérance devrait tenir compte de la demi-épaisseur (comme Skia).
- **Jointures visibles entre formes adjacentes** : deux chemins qui partagent une arête ont chacun leur frange d'un pixel, ce qui laisse un fin liseré du fond entre eux (comme tout rendu anticrénelé par forme) ; à traiter si un jeu dessine des cartes ou des puzzles faits de formes jointives.
- **API des formes géométriques** : `setDashes`/`setDashOffset` sont sur la base package-private `GeometricShape2DRenderer` et rendent `VectorShape2DRenderer` : ils ne s'enchaînent pas avec les setters de la classe, et une liste de formes n'a pas de type public commun pour les appeler. Cible : une base publique (ou une interface) des formes géométriques, à décider avec le modèle d'extension.
- **Rattachement des trous** (`PathTessellator.assignHoles`) : chaque trou teste les anneaux extérieurs dont la boîte le contient, quadratique au pire (des milliers de trous dans des milliers d'anneaux, comme un long texte de glyphes à trous). Cible : la même ligne de cellules que l'enroulement des composantes, si un banc le montre.
- **Allocation de `Stroker`** : 48 octets par sous-chemin (cent tirets = 4,8 Ko par reconstruction) ; à retirer si un profil le montre.

## Culling 2D : suites

- **Structure spatiale et cache statique** (grille, arbre) : le culling de vue teste chaque renderer à son affichage ; un dessin éliminé coûte encore ~40 à 50 ns à 16 000 objets, mais ~150 à 200 ns à 128 000 (chemin borné par la mémoire : chaque `display()` lit l'état froid de son renderer). C'est la cible durable des scènes de dizaines de milliers d'objets : ne parcourir que les cellules de la vue (les tuiles ont déjà leur plage visible), et ne pas réécrire les objets statiques ; à relier à « Entités et scripts Lua » (qui possède la liste des objets).
- **Réordonnancement automatique avec test de chevauchement** (comme Godot) : suite possible de la clé de tri, quand un jeu montre des séries coupées par des états alternés (`BatchStress2D` non trié : 8 000 appels pour 16 000 rectangles, l'envoi vaut alors ~45 ns par dessin ; 3 002 pour 16 000 objets du mélange). Au 2026-11-26, sur le mélange, le tri par état fait passer de 3 002 appels à 5 sans gain de CPU (2,8 à 3,0 ms contre 2,9 à 3,6), et rend les formes seules un peu plus lentes (4,8 ms contre 4,3) : à 16 000 objets l'envoi n'est pas le goulot.
- **Renderers qui envoient encore leurs VBO à chaque mise à jour, même dessinés par le lot** : `Shape2DRenderer` (taille, référence), `PointsRenderer`, `StrokeMesh` (formes géométriques), `TileMapRenderer` n'ont pas de copie CPU (`Mesh.keepCpuData`), donc pas d'envoi différé : leurs mises à jour partent au GPU même quand seul le lot les lit. Cible : `keepCpuData` chez ceux que le lot dessine, comme `Animation2DRenderer` et `Text`, quand un jeu les met à jour souvent.
- **Allocations fixes d'une frame de `BatchStress2D`** : ~6,6 Ko par frame quel que soit N (`BatchStress2DGLTest` : 396 Ko pour 60 frames à 2 000 et à 8 000 objets) ; source à identifier (textes des compteurs, `engine().stats().toJson()`…), à regarder si un jeu demande zéro allocation par frame.
- **Formes vectorielles plus lentes, cause non cherchée** : `shapes-16k` de `tools/stress.py` (16 000 formes mêlées, tout visible) mesure 4,3 à 5,2 ms de `renderCpuMs`, contre 3,9 ms quand ses premiers seuils ont été fixés, sans changement du code des formes entre les deux. Comparer par un profil JFR (`scenario.py --jfr`) avec un commit de l'époque des premiers seuils, pour savoir si un changement du lot ou des renderers l'a causé ou si c'est la machine.
- **Variance des mesures à 128 000 objets** : `rect-128k-10%` de `tools/stress.py` va de 21,6 à 28,0 ms d'une passe à l'autre sans changement de code (JIT, mémoire) ; son seuil est donc large (32 ms). La structure spatiale ci-dessus réduirait aussi cette variance.
- **Formes vectorielles écrites valeur par valeur** : leurs instances passent par `put` (vérifié valeur par valeur : `slotAt`/`slotDone` ~38 % du chemin d'une forme, ~155 ns par forme visible). Une écriture d'instance d'un coup, vérifiée une fois (comme `DrawBatch2D.triangles`), sans retirer l'accroche `writeInstanceValues` des formes d'un projet.
- **Renderers du moteur liés à un programme de lot d'un autre format** : `Shape2DRenderer`, `MeshRenderer` (dont `Text`) et `Animation2DRenderer` écrivent par `DrawBatch2D.triangles` sans regarder le format de leur état ; si un projet lie leur shader (`shaders.json`, `batch`) à un programme dont le format n'a pas les valeurs de `SPRITE` (ou a des instances), `triangles` lève `IllegalArgumentException` à chaque dessin. Cible : tester `batch.formatOf(place)` dans leur `submitToBatch` et se dessiner seuls (retourner `false`), comme `VectorShape2DRenderer`.
- **Transformations recalculées entièrement** : `Renderer.setRotationZ` (et les autres setters du modèle) refait `identity().translate().rotate()…` à chaque appel ; `BatchStress2D.update` y passe 10 à 36 % des échantillons à 16 000 à 128 000 objets tournants. Une matrice 2D affine tenue à jour par composantes, si un jeu anime beaucoup d'objets.
- **Culling des dessins seuls 2D** (renderer sans lien de lot, test de profondeur) et de `DebugDraw2D` : non testés aujourd'hui.
- **Événements de visibilité pour le jeu** (entrée et sortie de l'écran, comme `VisibleOnScreenNotifier2D` de Godot) : logique de jeu plutôt que rendu, à noter si un jeu le demande.

## Console et GUI en jeu
- **Focus de la bibliothèque GUI** : `InputFocus` (pile de détenteurs par fenêtre) est la base ; reste la navigation Tab, le focus par composant (un seul `TextField` est prévu : avec plusieurs, un clic sur un champ pendant que l'autre a le focus doit passer de l'un à l'autre sans perdre le clic, aujourd'hui l'ordre de mise à jour décide), le focus au clavier et à la manette (aujourd'hui `MenuScene` code sa navigation champ → liste → Quit, parce que `GUIList` ne sait pas déléguer les flèches à un composant qui en a l'usage, comme `ScrollList` ou un curseur de texte), `ScrollList` qui devienne un `GUI`.
- **Overlay de debug** (stats, scène, entrées) à côté de la console. S'appuie sur thème, tailles et langues.
- **Compteurs `stats` injectables** par les plugins (nom, unité, remise à zéro), aujourd'hui fixés par le moteur.
- **Console** : thème (couleurs, hauteur de l'overlay, taille du texte ; la palette de `ConsoleColors` y passera) ; suggestions affichées sous la saisie en plus du Tab bash ; glyphe flèche dans l'indicateur des lignes sous la vue (les polices du moteur ont les flèches U+2190–2195 : il écrit encore « v N lines » au lieu de `↓`) ; annuler/refaire (Ctrl+Z/Y) dans la saisie, recherche dans le journal (Ctrl+F), menu clic droit, sélection rectangulaire ; mémoriser l'état de `console logs` et `console data` avec les réglages du joueur (Fenêtres / réglages) ; filtres par source et autres types exposés par commande (le modèle d'ensemble de types cachés existe, cf. Journal à grande échelle).
- **Commandes, suite** :
  - complétion dans `mighty.py` à partir du JSON de `help <cmd>`, et documentation des commandes générée depuis les schémas ;
  - conditions de multijoueur (commande réservée à l'hôte) : le mécanisme `requires(CommandCondition.hidden|check)` existe, les conditions viendront avec le réseau (permissions par joueur, `futur-discussion.md`) ;
  - commandes Lua : elles déclareront leur syntaxe par la même API (voir Entités et scripts Lua) ;
  - traduction des messages et aides des commandes du joueur (système de langues) : les descriptions de la syntaxe deviendront des clés de langue.
- **Journal à grande échelle** : l'anneau de `ConsoleLog` oublie au-delà de sa capacité ; cible durable : la console relit le fichier du journal (`logs/latest.log`, `LogFile`) au-delà de son anneau ; filtres par type, source et catégorie.
- **Lier un thread du jeu à un moteur** : un thread créé par le jeu n'a pas de moteur ; ses entrées du journal sont données à chaque moteur en cours, marquées « sans moteur », et il n'a ni vue ni contexte OpenAL. Cible : une API publique (`engine.bind(Runnable)` ou équivalent) qui pose l'activation du moteur (moteur du thread, vue, contexte OpenAL) pendant le code donné, pour que ses messages soient attribués à ce moteur ; à trancher avec `/planification-ml` (portée, imbrication, threads longs).

## Fenêtres
- **Sous-fenêtres natives hors Windows** : propriétaire de fenêtre sous Linux (X11 `XSetTransientForHint`, Wayland `xdg_toplevel.set_parent`) et macOS (`addChildWindow`) à la place du simple `GLFW_FLOATING` de `NativeWindowOwner`.
- **Réglages d'affichage du joueur** : `DisplaySettings` ↔ une `ConfigData` (couche du joueur), menu d'options (modes, résolutions de `MonitorInfo.getVideoModes`, écran), position fenêtrée réglable ; écrans branchés/débranchés en cours de jeu (`glfwSetMonitorCallback` : une fenêtre dont l'écran disparaît revient sur le principal, aujourd'hui son `MonitorInfo` garde un handle invalide).
- **Fenêtre redimensionnée** : recalcul optionnel de la surface virtuelle (elle reste fixe, avec bandes noires) ; le jeu se fige pendant qu'on tire un bord ou déplace la fenêtre sous Windows (boucle modale dans `glfwPollEvents`, seule l'image est redessinée) : la cible durable est une boucle de jeu et de rendu sur un thread à elle, le thread principal ne lisant que les événements (change la règle « tout le GL sur le thread principal », à discuter). La même cible permet le rendu de chaque moteur sur son thread : fenêtres et événements sur le thread de GLFW, contexte rendu courant sur le thread du moteur (`glfwMakeContextCurrent`), ~60 fonctions GLFW à renvoyer au thread de GLFW, entrées passées en file ; gain faible pour les tests face aux forks de Surefire (les tests à fenêtre restent en série sur le thread de GLFW) ; à faire si un éditeur rend plusieurs vues en parallèle, ou pour le gel de la boucle sous Windows. Icône par fenêtre, renvoi du focus au dialogue modal quand on clique sur la fenêtre parente, manettes bloquées par un dialogue modal.
- **`EngineStats` par fenêtre** (compteurs de frames et de swaps).
- **Setup bloquant d'un moteur ajouté** : `MainLoop.launch` fait le setup du moteur (dont `resources.load()`, bloquant) au tour suivant de la boucle du thread : les autres moteurs de ce thread sont figés pendant ce chargement initial. Cible : un setup en étapes réparties sur les tours (chargement sur les workers, écran de chargement du nouveau moteur), comme le chargement d'une scène.
- **Vsync de plusieurs fenêtres sur un thread** : chaque `swapBuffers` d'une fenêtre en vsync attend l'écran, donc deux fenêtres en vsync divisent les FPS (vrai entre les fenêtres d'un moteur, et maintenant entre les moteurs d'un thread). Cible : un seul échange synchronisé par tour de la boucle, les autres fenêtres à intervalle 0.
- **Arrêt par signal** : Ctrl+C ou SIGTERM lancent les crochets d'arrêt de la JVM sans interrompre la boucle, et la JVM s'arrête à leur fin : les moteurs ne s'arrêtent pas proprement (écritures du joueur, journal, ressources). Cible : un crochet d'arrêt du moteur qui interrompt le thread de chaque boucle (arrêt de toute la boucle, `ListError.INTERRUPTED`) et attend sa fin, borné ; à décider : crochet installé par le moteur ou par l'application, délai, Windows (fermeture de la console, `CTRL_CLOSE_EVENT` limité à ~5 s), comportement du kit.
- **Caches du thread courant uniques par processus** : l'entrée en cache (thread, valeur) de `ThreadValue` (vue courante, moteur du thread, contexte GL courant) est unique par valeur et par processus : correct, mais deux moteurs qui alternent sur leurs threads repassent par le `ThreadLocal` à chaque lecture (comptage des compteurs, contexte courant à chaque dessin) ; les appels du kit de test, qui activent leur moteur à chaque appel, alternent aussi ; à revoir avec le rendu de chaque moteur sur son thread (« Fenêtre redimensionnée ») : cache par thread, ou moteur et contexte portés par les objets du chemin chaud, mesuré sur deux moteurs qui rendent en même temps.

## Chargement : optimisations seulement si les mesures ou un vrai jeu l'exigent

- **Shaders** : `GL_KHR_parallel_shader_compile` (lancer toutes les compilations, puis interroger `GL_COMPLETION_STATUS_KHR` aux frames suivantes ; une étape = un `glCompileShader` bloquant) ; pic de frame de ~58 ms au chargement, jugé acceptable.
- **Priorité plus fine** que courant/préchargement (rechargement à chaud, ressources du premier affichage) ; une donnée garde sa priorité urgente si la référence urgente est retirée avant la préchargée.
- **Chargement GL** : PBO ou contexte partagé (fenêtre cachée + `glFenceSync`). `HeightMapRenderer` et `TerrainRenderer` envoient encore leur géométrie d'un bloc.
- **Rechargement partiel d'une donnée multi-fichiers** (`MultiSourceDataType`) : aujourd'hui un fichier modifié relit toute la donnée (six faces d'une cubemap, tous les calques) ; ne relire que le fichier changé, avec l'état par fichier déjà tenu.
- **Données composées de dépendances** à côté de `MultiSourceDataType` (fichiers fixes) : planche de sprites (image + JSON Aseprite/TexturePacker) et matériau (albedo + normal + rugosité ; avec lui, les **variantes de shaders par renderer** : un renderer ou un matériau demande une clé shader + defines, normalisée (defines triés), un cache de programmes par clé évite de compiler deux fois la même variante, une garde limite l'explosion des variantes ; aujourd'hui seules les entrées de `shaders.json` et les defines globaux en créent), chaque partie une donnée à part entière (partageable, avec son repli), l'ensemble une donnée qui en dépend.
- **Modèles 3D depuis un jar** : Assimp lit un fichier du disque (`aiImportFile`), donc un modèle doit être dans une source sur le disque (sinon `ResourceException`), et son `.mtl` à côté de lui dans la même source ; lire par les sources avec `AIFileIO` (fonctions d'ouverture et de lecture données à Assimp), le `.mtl` compris.
- **Préchargement GL des modèles 3D** : `MeshUpload` est propre à chaque `ModelRenderer` (créé dans `launch`, exige le modèle chargé) ; le rendre partageable par modèle pour qu'un batch l'envoie pendant le chargement comme les textures (`DataType.createGLElement`).

## Budget mémoire et chargement en continu (quand un vrai jeu l'exige)

Les estimations de `DataType.estimatedCpuBytes`/`estimatedGpuBytes` ne servent aujourd'hui qu'au debug (`resources`, `resources batch`) ; aucune décision du moteur ne s'en sert.
- **Budget** : vérifier qu'un lot tient en mémoire (carte comprise), choisir quoi décharger pendant un chargement en continu, prévenir quand un mod est trop gros.
- **Manifeste généré à la compilation** (prérequis) : pour chaque ressource, ses dépendances et sa taille décodée, sans lire le fichier. Aujourd'hui les dépendances d'une donnée non lue ne sont connues qu'après sa lecture (`dependenciesKnown` dans `describeBatch`) et les estimations avant lecture sont des ratios par format (pansements). Il servirait aussi d'index des sources classpath : aujourd'hui une source dans un jar est listée en ouvrant le jar comme système de fichiers zip (`ClasspathSource`), ce qui exige un préfixe tenu par un seul jar.

## Modding (secondaire, ne rien décider qui l'empêche ; pas à implémenter maintenant)
- Le point d'injection accepte **plusieurs modules** (`EngineConfig.addPlugin`, ordre d'ajout) : reste la découverte des plugins des mods (jars de `mods/` via `ServiceLoader`, sur le classpath ou dans une couche de modules (`ModuleLayer`) quand le jeu est un module, descripteur id/version/dépendances fixant l'ordre d'`addPlugin`), et une phase `finish` après tous les `register` si des mods dépendent du contenu d'autres mods.
- **Ordre des services des mods** : la découverte des plugins fixe l'ordre d'`addPlugin` ; les services se trient déjà par leurs dépendances (`requires`/`after`), mais un mod qui remplace un service (`replace`) dépend de l'ordre des plugins (le dernier gagne) : le descripteur des mods devra le rendre explicite.
- **Services par contexte ou par fenêtre ajoutés par les plugins** : les services sont uniques pour l'`Engine` ; un plugin ne peut ajouter qu'une fabrique de gestionnaire de scènes ou d'entrées (remplaçant celle du moteur), pas un système par contexte ou par fenêtre à côté (ex. une mini-carte par fenêtre).
- **Remplacement de la scène de chargement ou de départ par un mod** : `EngineConfig.setStartScene`/`setLoadingScene` n'ont qu'un propriétaire, le jeu.
- **Identifiants à espace de noms** (`jeu:slime`, classe `registry/Identifier`, déjà utilisée par les actions, les axes, les commandes et les scènes) pour les ressources : aujourd'hui noms globaux → collisions ; les noms du moteur (`EngineResources` : `colorShape2D`, `engineSans`…) deviendront `mightylib:nom`, remplaçables par un jeu comme aujourd'hui.
- **Commandes d'un mod** : le mod (son plugin) est leur propriétaire, niveau `DEV` ; insérer `MODDER` entre `CHEAT` et `DEV` si les outils de mod doivent être séparés de ceux du moteur.
- **Scènes enregistrées** : clé de langue de la description (aujourd'hui texte anglais, `SceneRegistry`).
- Remplacement de ressources par id ; à terme **bus d'événements** (plusieurs modules réagissent, ex. ajouter un bouton au menu).
- **Rechargement à chaud des ressources des mods** : l'observateur de fichiers (`ResourceWatcher`) suit chaque source sur le disque (dossiers du jeu et des plugins, classpath en dossier), jamais un jar ; reste un mod livré en jar (le recharger entier, ou le remplacer par son dossier comme `-Dmightylib.resources.engine` pour le moteur) et les remplacements de ressources par id.
- **Observateur à l'échelle de nombreuses sources** : chaque fichier suivi l'est dans *chaque* source disque (`ResourceSources.localCandidates`), existant ou non ; quand son dossier manque dans une source, `FileChangeDetector` le sonde. Suffit pour la démo (3 sources) ; avec des milliers de ressources et plusieurs mods, le sondage grossit en ressources × sources. Cible : observer la création des dossiers (premier dossier existant de chaque candidat) et ne sonder que ce qui ne peut pas être observé.
- **Retrait d'une entrée d'une liste fusionnée** : une source plus haute ajoute ou remplace une entrée de `textures.json`, `fonts.json`, `shaders.json`, ou ajoute à un batch (`ResourceSources.layers`, `FileMethods.mergeEntries`, `BatchLoader.Merge`), mais ne peut pas en retirer (syntaxe à choisir : entrée `null`, liste `remove`).
- **Rechargement à chaud de `shaders.json`** : la liste des shaders est lue une fois, à la création du service `mightylib:shaders` ; une entrée ajoutée, retirée, ou des `defines` d'entrée changés demandent de relancer le jeu (les fichiers GLSL, eux, se rechargent à chaud). Cible : observer les couches de `shaders.json`, créer ou retirer les `ShaderData` et relire ceux dont l'entrée a changé.
- Mods de données (JSON/ressources) et mods de code (jars, sans sandbox : de confiance seulement).

## Réseau et serveur dédié
- **Serveur dédié** sur le cœur sans GL (`Engine.setupHeadless`) : boucle sans fenêtre (`MainLoop.tick` à cadence fixe, ou `frame` sans affichage), arrêt propre, lancement sans fenêtre comme le `--headless` de Godot ; préparé, pas fait. La boucle commune d'un thread (`EngineLoop`, `MainLoop.launch`) ne fait tourner que des moteurs à fenêtres : un serveur sans fenêtre dans le même processus qu'un client y entrera comme une entrée sans fenêtre (setup `setupHeadless`, ticks seuls), ou par sa propre boucle sur un autre thread. Un moteur sans fenêtre n'a pas de demande d'arrêt commune (il n'a pas de gestionnaire de scènes : `exit --all` le laisse à son propriétaire) : à lui donner avec le serveur, sinon un serveur lancé dans le processus du jeu garderait la boucle en vie et `scenario.py` le tuerait au bout de 15 s.
- **Protocole** : `ServerTcp` et `ClientTcp` échangent des messages entiers (longueur puis UTF-8, `MessageFrames`) lus sans blocage ; `ClientThread` ajoute son en-tête `numéro|texte` et attend une réponse à chaque message, `ServerThread.run` est vide : la couche des fils et des accusés est à reprendre avec le réseau. Lectures par `available()` : un pair qui ferme normalement n'est jamais vu (rien n'arrive plus), seule une connexion coupée lève une exception (côté client, le battement de `connect` ferme après son délai) ; le fil de `ClientTcp.startReading` tourne sans pause et jette les messages qu'il lit.
- **`network` n'est pas sûr entre threads** : les drapeaux sont `volatile` et le compteur de messages atomique, mais `receivedMessages` et `messageToSend` (listes et table ordinaires) sont lus et écrits par le thread réseau et par le moteur sans verrou. À reprendre avec le réseau (file concurrente entre les deux), pas avant.

## Distribution et versions (avant le premier jeu publié)
Pas avant : publier fige le dépôt, les versions et les statuts `@API` d'un moteur encore changé librement. D'ici là, un jeu sur la même machine dépend du moteur par `mvn install`.
- **Publication** : JitPack ou GitHub Packages ; versions sémantiques par release ; à partir de la première version publiée, japicmp compare l'API de chaque version à la précédente (les statuts `@API` disent ce qui peut changer). À décider : dépôt de publication, numéro de la première version, contrôle japicmp dans la CI ou en local.
- **Modules automatiques** : le moteur requiert deux modules nommés d'après leur jar (`jlayer`, `opensimplex`), que Maven déconseille de publier (le nom changerait avec le jar) : les remplacer, les embarquer ou fixer leur nom avant la première publication.
- **Image `jlink`** du jeu : doit contenir `jdk.zipfs` (requis par le module du moteur, résolu par `jlink` à partir du module du jeu).
- **Jar `-javadoc`** publié avec le jar (exigé par Maven Central) : `javadoc:jar` sur les deux modules, mêmes options que le site (`tools/manual.py`) ; et, si voulu, liens vers la Javadoc de JOML et org.json (aujourd'hui nommés sans lien : seule Java SE est liée, sans rien télécharger).
- **Premier jeu hors du dépôt** : il vérifie ce que la démo ne couvre pas (ressources lues depuis le jar du jeu, aucun chemin relatif au dépôt).
- **Écritures du joueur entre moteurs** : deux moteurs du processus qui ont le même dossier du joueur ont chacun leur file d'écritures (`PlayerData`) : leurs écritures d'un même fichier ne sont pas ordonnées entre elles (WARNING au démarrage du second). Cible si un vrai cas l'exige (éditeur et jeu lancé par lui) : une file par dossier du processus, partagée par ses moteurs.
- **Casse des chemins de `PlayerData` sous macOS** : une file par `Path`, sensible à la casse sous macOS alors que son disque ne l'est pas par défaut ; `saves/Slot1.json` et `saves/slot1.json` y font deux files pour un même fichier, sans ordre entre elles (Windows : `Path` insensible, pas de problème). Cible : refuser ou ramener à une seule casse les chemins d'un même fichier (clé par `toRealPath` du dossier parent, ou chemins logiques en minuscules imposés), à trancher avec le support macOS.
- **Installation du moteur dans la leçon** : `manual/*/getting-started/index.md` fait cloner le dépôt et lancer `mvn install -DskipTests` (encadré « Until the engine is published ») ; à la publication, le remplacer par le dépôt Maven du moteur (et retirer l'`install` de `tools/manual.py getting-started`, ou le garder pour la version en cours), `relativePath` vide du pom de la leçon inchangé.
- **Manuel** : outil des versions du site (`mike`, ou celui de Zensical), une version par tag `vX.Y.Z` (toutes ou la dernière) à côté de `dev` (constante `VERSION` de `tools/manual.py`) ; déploiement depuis `master` à la première version publiée (règles de l'environnement `github-pages`) ; licence du texte du manuel et de ses exemples (`licence.md`) ; avant chaque version, traductions à jour (`python tools/manual.py translations` : aucune page en retard ni manquante).
- **Rapport de plantage** : le jeu joint le fichier du journal de la session (`logs/latest.log` du dossier du joueur, à jour au plantage : vidé à chaque `ERROR`) et la session précédente ; écouteur du canal `Logger` pour le résumé (dernières `ERROR`), envoi ou fichier à joindre par le joueur.

## Manuel : suites
- **`{@snippet}` dans la Javadoc** depuis les fichiers de `manual/examples` (`--snippet-path` du plugin Javadoc, mêmes régions JEP 413 que le manuel) : un exemple de la Javadoc compilé et testé comme ceux du manuel.
- **Descriptions des commandes traduisibles** (aujourd'hui en anglais seul, page Commands générée en anglais dans les deux langues) : clés de langue des descriptions et des syntaxes avec « Thème, tailles automatiques et langues », puis page Commands rendue dans chaque langue.

## Manuel : générateur
- **Passage à Zensical** (successeur de Material for MkDocs, même équipe) quand il a l'i18n (ou en gardant une construction par langue), avant la fin des correctifs de Material (5 mai 2027) : changer la commande de construction de `tools/manual.py`, vérifier `INHERIT`, la surcharge `partials/alternate.html` et la recherche par langue (`decisions.md`).
- **Balises `hreflang` de l'en-tête vers la même page** : Material les écrit depuis `extra.alternate` (un lien fixe par langue, l'accueil), donc chaque page annonce aux moteurs de recherche l'accueil de l'autre langue comme sa traduction. Les corriger demande de surcharger tout le bloc `site_meta` de `base.html` (contraire à « une surcharge de gabarit seulement ») : à revoir avec le passage à Zensical, ou quand le référencement du manuel comptera.

## Poms des jeux : suites
- **Générateur de projet** (archetype Maven) : à partir du jeu de la leçon (`manual/getting-started/` : pom avec `mightylib-game-parent`, `mightylib` et `mightylib.mainClass`, `module-info`, `Main`, une scène 2D, un test avec le kit), et la page Getting started qui l'utilise.
- **macOS** : le lancement exige `-XstartOnFirstThread`, que `exec:java` (même JVM) ne permet pas : prévoir `exec:exec` ou un lanceur (« Distribution et versions ») ; les natives macOS ne sont pas testées.
- **Plateforme non reconnue** : si aucun profil d'OS de `mightylib-base-parent` ne s'active (Linux x86 32 bits, FreeBSD…), `${lwjgl.natives}` reste tel quel et la résolution des natives de `mightylib-game-parent` échoue avec un message obscur. Prévoir un profil de repli (`activeByDefault` ou `!lwjgl.natives`) qui arrête le build avec un message clair (« Distribution et versions »).
- **`exec-maven-plugin` 1.2.1** (2011), transmis à tout jeu par `mightylib-base-parent` : passer à une version 3.x (vérifier `exec:java` et les arguments de la démo), en même temps que la question macOS ci-dessus.
- **Maven 4** : ses mixins pourraient simplifier la chaîne de parents.

## Intégrations plateformes
- **Discord** : présence enrichie (SDK Discord, bindings Java à évaluer).
- **Steam** : Steamworks (succès, branchés sur le service de succès (« Succès »), overlay, statistiques), bindings Java à évaluer.
