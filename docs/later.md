# Plus tard

Réserve des gros points à venir, **dans l'ordre**, guidée par le jeu Historia (voir « Feuille de route : Historia d'abord »). Gros point en cours : `current.md`. Quand il est fini, **discuter** du premier point (la première section `## ` qui suit la feuille de route) avec l'utilisateur, puis le déplacer dans `current.md` (format et cycle de vie : skill `/planification-ml`, « Écrire `docs/current.md` »).

- **Ce qui entre ici** : un point assez gros pour remplir `current.md` (plusieurs objectifs), demandé par quelqu'un (Historia, un autre jeu prévu, la première version publiée), sans condition.
- **Ce qui n'y entre pas** : une limite connue, une suite « si un jeu le demande », une optimisation « si les mesures l'exigent », un bug relevé → `limites.md` (section de son système) ; un sujet pas encore décidé → `futur-discussion.md`.
- **Lire** : la liste des points (`grep -n '^## ' docs/later.md`), puis la seule section du point traité et les sections de `limites.md` qu'elle nomme (« Limites liées »).

## Feuille de route : Historia d'abord
Le but à court terme est le jeu **Historia — La Pierre de Vision** (`C:\Autres\Projet\historia-vision-stone`, plateformer 2D / puzzle en pixel art) ; ce qu'il demande au moteur est dans son `documents/06-besoins-moteur.md`, à relire à chaque changement de son GDD. D'où l'ordre des sections qui suivent : les points du moteur que le jeu demande, dans l'ordre décidé par son GDD (entités et Lua : `current.md` ; suites de l'import Tiled (monde, salles voisines), éclairage 2D et ombres, son, post-traitement, options, succès), puis le jeu lui-même, projet séparé qui dépend du moteur par un jar temporaire. Les sections après « Historia sur un jar temporaire » ne sont pas demandées par le jeu : on les reprend après, ou plus tôt quand le jeu les montre (bug, coût mesuré). Cette section n'est pas un point : le « point en tête de `later.md` » (cycle de vie du skill `/planification-ml`, `CLAUDE.md`, `/implement-next-objective`) est la première section `## ` qui la suit.
- Chaque point reste générique : rien de propre à Historia dans la bibliothèque (règles du jeu, noms de ses entités), seulement les points d'accroche dont il a besoin.
- Les scènes de démo de ces points peuvent reprendre un morceau du jeu (objet lourd porté, caméra fixée sur lui, plateforme mouvante qui l'emporte) pour éprouver tôt le cœur du concept.
- Un point qui ne sert qu'un autre jeu (le clicker en SVG : « Rendu SVG : suites ») attend son tour plus bas.

### Petites demandes d'Historia (hors des points)
Briques et outils que le jeu a demandés, trop petits pour un point : à prendre avec le point le plus proche ou entre deux points, chacune seule (une demande simple va directement à `/implement-next-objective`).

## Import Tiled : monde et salles voisines
La lecture des cartes de Tiled est faite (`resources/map/tiled`, `architecture/cartes.md`). Historia a un monde de salles voisines (`tiled/map.world`) :
- **Fichier de monde** (`.world` : cartes et leur position, motifs `multiMaps` à décider) : salles voisines (chargement des voisines, carte du jeu, transitions) ; lu par un lecteur du même package. Historia : `tiled/map.world`.
- **Salles voisines et zones de caméra** : le cœur des entités fait les entités d'une carte (`EntityWorld.spawnMap`, plusieurs cartes à des décalages différents) et les retire par groupe, mais ne charge pas la salle voisine à l'avance et ne lit pas de limites de caméra par salle (le jeu les donne : `FollowCamera2DComponent.setBounds`) ; à faire avec le fichier de monde.
- Limites liées (`limites.md`) : « Cartes » (rechargement vu par le jeu, état d'une carte partagé entre scènes), « Caméra 2D » (zones de caméra par salle, transitions entre salles).

## Éclairage 2D et ombres
Absent : `graphics/lighting` est le Phong de la 3D. Historia : lumière ambiante faible, spots texturés sans ombre posés dans Tiled, lumières ponctuelles dynamiques (objet porté, torches, joueur) arrêtées par les tuiles opaques, lumières attachées aux entités et aux plateformes mouvantes, interface jamais assombrie.
- Image de lumière hors écran (framebuffer) multipliée sur la scène, avant le post-traitement.
- Ombres portées par une **grille d'occultants modifiable à chaque frame** (des tuiles cessent d'arrêter la lumière sans reconstruire la carte), coût mesuré pour des dizaines de lumières sur une carte de plusieurs écrans.
- Dessin masqué d'un calque (cercle à bord tramé autour d'un point, pour les murs creux d'Historia ; la règle elle-même reste dans le jeu).
- Lumières déclarées par les scripts Lua : module `light` (ajout, position relative à l'entité, couleur, taille, allumée ou éteinte, intensité, lumière en image animée) et rappel `drawLight` ; en attendant, un jeu enregistre son propre module `light` par le point d'injection des scripts : la forme du module du moteur part de celui d'Historia ; lumière d'une entité à l'état restauré (levier déjà abaissé : déjà allumée).
- À concevoir avant d'écrire le rendu : technique d'ombres (polygones de visibilité sur le CPU, champ de distance, rayons dans le shader), résolution de l'image de lumière (pixels du jeu ou de l'écran), lumière en linéaire ou en gamma (`graphics/color`), place dans le lot 2D.
- Scène de démo (lumières, occultants qui changent), page du manuel.

## Son : positionnel 2D, musique et streaming
Le service OpenAL a des sources possédées et ponctuelles, un écouteur, un arbre de gains et un son muet ; tout est décodé en mémoire.
- Sources placées dans l'espace 2D du monde (attachées aux entités), écouteur attaché à une entité, atténuation réglable ; sources fixes posées dans Tiled.
- **Streaming** des musiques longues.
- **Sons des scripts** : `sound.play` lance un son non positionnel dans le pool des sons oubliés ; restent les variantes d'un son (tirage parmi plusieurs, hauteur variée) et le son positionnel (`sound.playAt(nom, x, y)` ou attaché à l'entité qui appelle), avec les sources placées ci-dessus.
- Musique en couches synchronisées, fondus entre couches et entre morceaux ; groupes de volume (musique, effets, voix), variation de hauteur des effets répétés.

## Effets 2D : particules et post-traitement
D'après LearnOpenGL « 2D Game » (Breakout).
- **Particules** (absentes) : émetteurs (position, forme, débit, rafales) ; durée de vie, vitesse, forces, couleur/taille/rotation/opacité dans le temps, texture ou région d'atlas ; mélange additif ou alpha ; pool sans allocation par frame ; émetteurs en JSON (`DataType`), injectables ; espace monde ou local.
- **Rendu** : le lot 2D existe (`architecture/rendu-lot-2d.md`). Mesures de `Stress2D` au 2026-11-26 (`tools/stress.py`, `renderCpuMs`, mode `orphan`, seuils dans le script) : rectangles 16 000 tout visibles 2,2 ms (8 002 appels, triés 1,8 ms en 4), 128 000 34 ms ; formes mêlées 16 000 4,3 à 5,2 ms en 3 appels (voir `limites.md`, « Rendu 2D : lot et culling », formes vectorielles plus lentes) ; mélange de jeu 16 000 (8 000 slimes animés, 4 000 tuiles du même atlas, 3 000 formes, 1 000 textes) 2,9 à 3,6 ms tout visible, 1,7 à 1,9 ms à ~10 % visible. Mesuré sur `Stress2D` (RTX 4080 SUPER) : le mode `instanced` envoie deux fois moins de données par quad mais ne gagne pas de CPU quand les instances sont reconstruites à partir des sommets (41 ms contre 33 ms à 128 000 rectangles). Les particules doivent donc écrire **directement des instances** (position, taille, rotation, couleur, région d'atlas par instance, sans renderer ni sommets par particule) : un `BatchFormat` à instances propre aux particules (comme `BatchFormats.SHAPE`, écrit par `put`/`putColor` entre `beginDraw` et `endDraw`), pool de particules sans allocation. Tri par tuile (y-sort des tuiles avec les sprites, `TileMapRenderer` écrit une couche en un dessin) : à ajouter si un jeu le demande.
- **Post-traitement** sur framebuffer (base `VirtualSceneRenderer`) : tremblement, flou, inversion, fondus, vignette ; enchaînables, par scène. La passe finale réglable existe (`IColorService`, `VirtualSceneRenderer`) : la chaîne s'y branche. Pistes liées au gamma : HDR et tone mapping (framebuffer `RGBA16F`), `EXT_texture_sRGB_decode` (lire une texture sRGB sans décodage pour un dessin gamma, au lieu de la réencoder dans le shader).
- **Ce qu'Historia demande** : étalonnage par table de couleurs (LUT), vignette, fondu entre deux réglages (deux ambiances, ~0,5 s), flash, fondu au noir ; particules (poussière, braises, impacts).
- `ParticlesScene` : plusieurs émetteurs, compteur et temps dans `stats`.
- Limites liées (`limites.md`) : « Rendu 2D : lot et culling » (temps GPU par passe, atlas de sprites automatique, programme commun des formes).

## Options et menus du jeu
Historia : menu Options (affichage, son, touches, accessibilité), menu pause par-dessus le jeu. Existent : `ConfigData` et `PlayerData`, actions et axes, manettes, étiquettes des touches, GUI (boutons, listes, sliders, sélecteurs, champs), modes d'affichage.
- Écran d'options générique, extensible par le jeu ; réglages d'affichage et de son persistants :
  - **Réglages d'affichage du joueur** : `DisplaySettings` ↔ une `ConfigData` (couche du joueur), menu d'options (modes, résolutions de `MonitorInfo.getVideoModes`, écran), position fenêtrée réglable ; écrans branchés/débranchés en cours de jeu (`glfwSetMonitorCallback` : une fenêtre dont l'écran disparaît revient sur le principal, aujourd'hui son `MonitorInfo` garde un handle invalide).
- Réassignation des touches et sauvegarde des liaisons (« Entrées : remappage et manettes », juste après).
- Navigation au clavier et à la manette dans les menus :
  - **Focus de la bibliothèque GUI** : `InputFocus` (pile de détenteurs par fenêtre) est la base ; reste la navigation Tab, le focus par composant (un seul `TextField` est prévu : avec plusieurs, un clic sur un champ pendant que l'autre a le focus doit passer de l'un à l'autre sans perdre le clic, aujourd'hui l'ordre de mise à jour décide), le focus au clavier et à la manette (aujourd'hui `Menu2D` code sa navigation champ → liste → Quit, parce que `GUIList` ne sait pas déléguer les flèches à un composant qui en a l'usage, comme `ScrollList` ou un curseur de texte), `ScrollList` qui devienne un `GUI`.
- Thème visuel des composants, dont un thème pixel art (« Thème, tailles automatiques et langues »).
- **Transitions et pile de scènes** : fondus, volets ; pause par-dessus le jeu sans le décharger.
- Limites liées (`limites.md`) : « Entrées et manettes » (ensembles d'actions « jeu » et « menu », facteur des vibrations par joueur), « Console, commandes et journal » (état de la console gardé avec les réglages du joueur).

## Entrées : remappage et manettes
- Touches modifiables à l'exécution, sauvegardées/chargées depuis un fichier, sur les clés du registre (identifiants stables, `InputRegistry` ; liaisons par défaut déclarées par les plugins) ; scène prefab de changement des touches.
- **Liaisons des actions du jeu par lettre de la disposition** : la console reconnaît ses raccourcis par `KeyEvent.letter()` ; les liaisons du jeu (`ActionInput`, `ActionId`) restent par position physique : à faire évoluer avec le remappage (lettre de la disposition ou position, au choix de l'action), l'étiquette montrée au joueur venant de `KeyboardManager.keyLabel`.
- Remappage manette sauvegardé avec le clavier (`Gamepad.parseButton`/`buttonName`).
- Limites liées (`limites.md`) : « Entrées et manettes » (actions par joueur, images des boutons, le reste des manettes).

## Thème, tailles automatiques et langues
Dépend du point d'injection (thèmes et langues fournis par le projet et les mods). Dès maintenant, ne pas figer d'API `Text`/GUI qui empêcherait clés de langue et thème.
- **Langues** (à la Flutter) : `resources/lang/<langue>.json` chargé comme `DataType` ; paramètres `{nom}`, pluriels simples ; langue de repli, log des clés manquantes ; script `tools/` générant des constantes typées ; `Text` liable à une clé, mis à jour au changement de langue ; clés à espace de noms.
- **Descriptions de l'API des scripts traduisibles** : les descriptions des signatures (`ScriptSignature`, page `reference/lua-api.md`, `lua api`, LuaLS) sont en anglais dans le code ; une clé de langue par description, avec les langues.
- **Thème** : `Theme` en JSON (couleurs, polices, tailles, espacements, styles par composant) géré par `ThemeManager`, lu par les composants GUI au lieu de valeurs en dur (`setFontSize(20)`, `new Color4f(0.5f)`, police d'interface choisie par `EngineConfig.setDefaultFont`).
- **Tailles automatiques** : unité relative à la résolution virtuelle, ancres et pourcentages, recalcul au redimensionnement.
- **Padding du texte** : utiliser `Text.setPadding` dans les composants GUI et l'exposer au thème.
- **Fenêtre des valeurs réglables** (`tweak window`, `TweakPanel`) : couleurs, police et tailles en dur, contrôles dessinés par elle (une fenêtre du moteur n'a pas les actions du projet que lisent `Slider` et `ValueSelector`) ; la passer au thème, et aux composants GUI une fois qu'ils liront la souris sans action du projet (la page web `web/tweaks/` suivra le même thème).
- **Polices** : gestion des styles (une famille liée logiquement à ses variantes Regular, Bold, Italic, BoldItalic, `setFont(famille, style)` ; le moteur livre déjà les 4 atlas de chaque famille), polices sur plusieurs fichiers (pages, plusieurs tailles), texte net à toutes les tailles (atlas SDF/MSDF, ou atlas généré au lancement depuis le `.ttf`) ; à décider avec l'utilisateur.
- Limites liées (`limites.md`) : « Valeurs réglables et serveur HTTP de debug », « Console, commandes et journal » (thème de la console, traduction des commandes), « Manuel » (descriptions des commandes traduisibles).

## Succès
Absent. Historia en a (dont une partie à défi). Service générique : déclaration, progression, déblocage, enregistrement local (`PlayerData`), notification à l'écran ; point d'accroche pour une plateforme (Steam, « Intégrations plateformes ») plus tard.

## Historia sur un jar temporaire
Le jeu, projet Maven séparé (`C:\Autres\Projet\historia-vision-stone`, module `io.github.mightycode.historia`), moteur installé dans le dépôt Maven local par `python tools/install.py` (temporaire, jusqu'à « Distribution et versions »), tests avec le kit, lancé par `scenario.py --project`. Ses manques du moteur arrivent dans son `docs/manques-moteur.md` (lu à chaque `/planification-ml`, chaque ligne rangée dans le point concerné puis supprimée là-bas).
- Tranche verticale puis production (`06-besoins-moteur.md`, partie 2) ; chaque manque du moteur qu'il montre va dans le point concerné.
- **Source classpath du jeu** : aujourd'hui le jeu lit `resources/` comme dossier relatif au dossier de lancement ; son jar complet lancé ailleurs ne trouve rien. Cible : les ressources du jeu dans son jar (source classpath du jeu dans la pile, comme `assets/<plugin>/` des plugins), le dossier du projet au-dessus en développement (rechargement à chaud). À décider : nom du dossier dans le jar, choix de la source selon le mode ou la présence du dossier.
- Avant un passage du dépôt du jeu en public : sortir ses images de git (paquet hors git, sur le modèle de `tools/demo_assets.py` ; licences des packs dans son `licence.md`).

## Physique 2D : corps rigides (bibliothèque derrière `IPhysicsWorld2D`)
- Constat : aucune physique de corps rigides dans le moteur. Collisions maison (`physics/collision`, ~500 lignes : `CollisionRectangle`, `CollisionBoundedVolume2D`, `Collision2DGrid`, `replaceComparedTo`), en `float`, pour des tests de recouvrement ; la physique arcade ne s'en sert pas (positions entières).
- Pour rotation, empilement libre, articulations (ponts, cordes, ragdolls).
- Candidats : **box2d-jni** (fabmax, Box2D v3 natif, Maven Central, Windows/Linux/macOS ; Java 11 et activité à vérifier), **gdx-box2d** (libGDX, Box2D v3.1), **dyn4j** (pur Java, BSD-3, 5.0.2 de mars 2024, Java 1.6+). Trancher par une scène de démo de corps rigides refaite avec chacun.
- Coexistence avec l'arcade (joueur arcade poussant des caisses simulées) : à prototyper.
- Au début du point : prototype de `PhysicsCrates2D` avec Box2D v3 pour comparer.
- **Unités** : mètres des corps rigides (Box2D : objets mobiles de 0,1 à 10 m), propres à chaque monde comme le PPU de l'arcade (`ArcadeWorld2D.setPixelsPerUnit`) ; viser une même unité du monde pour 2D et 3D (≈ 1 m, au choix du projet).
- Interface `IPhysicsWorld2D` et injection d'un autre monde : à concevoir avec cette seconde implémentation (l'arcade est la première : `physics/arcade`).
- **Compatibilité 3D** : interfaces (monde, corps, requêtes, événements) prêtes pour un monde 3D (ex. Jolt) sans changer l'API des entités et scripts ; rien en 3D maintenant.
- Limites liées (`limites.md`) : « Physique arcade » (friction, masses, pentes, zones de déclenchement, interpolation du rendu).

## Manuel : pages des systèmes existants et générateur
- Rendu 2D, ressources, scènes (les arguments déclarés `SceneArguments` et la commande `scene` ; la vie d'une scène est dans `concepts/scene-life-cycle.md`), entrées, commandes… : en anglais, la traduction française en lot avant la version publiée (dont les pages `getting-started/test-your-game.md` et `concepts/index.md`, en retard sur l'anglaise, et les guides `pixel-perfect-display.md`, `arcade-physics.md` et `follow-camera.md` et la page `concepts/scene-life-cycle.md`, sans traduction).
- **Passage à Zensical** (successeur de Material for MkDocs, même équipe) quand il a l'i18n (ou en gardant une construction par langue), avant la fin des correctifs de Material (5 mai 2027) : changer la commande de construction de `tools/manual.py`, vérifier `INHERIT`, la surcharge `partials/alternate.html` et la recherche par langue (`decisions.md`).
- Limites liées (`limites.md`) : « Manuel » (`{@snippet}`, descriptions des commandes traduisibles, balises `hreflang`, Javadoc périmée).

## Rendu SVG : suites
Le moteur lit les SVG et les dessine en vectoriel dans le lot 2D (`architecture/svg.md` et `architecture/rendu-svg.md` : géométrie partagée par niveau de détail, construite sur les workers, envoyée une fois au GPU dans un tampon commun et dessinée par instance avec une table des éléments par dessin ; dégradés linéaires et radiaux calculés par fragment depuis une table partagée, opacité de groupe multipliée dans chaque forme, contours convertis en remplissage, clips intersectés dans la géométrie). Pas demandé par Historia : à reprendre pour un jeu dessiné en SVG (le clicker prévu), à l'échelle d'un vrai jeu (des centaines à des milliers d'icônes, plusieurs instances d'un même fichier dans des états différents, des mods qui en fournissent). Critère de fin du point : les zones SVG de `Vector2D` dessinent par le lot 2D des fichiers réels (icônes exportées d'Inkscape ou de Figma) en vectoriel et en texture, animés par le jeu et par leur fichier, sans ERROR ni fuite, comparées à leurs images de référence.
- **Géométrie par instance** (les poignées d'éléments, `SVGElementState` de `architecture/rendu-svg.md`, ne changent jamais la géométrie partagée) : tracé progressif (part du tracé dessinée), décalage des tirets animé, élément découpé qui bouge ou clip animé (aujourd'hui le clip d'un ancêtre ne suit pas l'élément : `limites.md`) : petite géométrie propre au renderer pour ces seuls éléments, construite sur les workers ou sur le thread principal, en cache jusqu'au changement (comme Rive pour le trim path), les autres éléments lus dans la géométrie partagée ; pour un clip animé, voie GPU possible (profondeur comme Impeller, https://github.com/flutter/flutter/issues/123671, ou test analytique dans le shader pour un rectangle ou un cercle). Tests sans GL de la géométrie par instance, test GL du dessin.
- **Animations écrites dans le fichier** (SMIL) : `<animate>`, `<animateTransform>`, `<set>` (et `<animateMotion>` à décider), `begin`, `dur`, `repeatCount`, `fill`, `keyTimes`, `values`, `calcMode` ; jouées sur le temps du moteur (`GameTime`), pause, reprise, vitesse et saut par le jeu ; reposent sur les poignées d'éléments (`SVGElementState`) et la géométrie par instance.
  - À décider : sous-ensemble exact (débuts liés à un événement `begin="x.click"` ? `keySplines` ?), animation lue par instance ou partagée par fichier.
- **SVG dans la GUI** : fond et icône des composants (boutons, lignes de `ScrollList`…), états du composant (survol, appui, désactivé) rendus par les poignées d'éléments d'un même fichier ; sans figer d'API qui empêcherait le thème (« Thème, tailles automatiques et langues »).
- **Manuel** : page du SVG en anglais (`docs/manuel.md`), exemples dans `manual/examples` avec leurs tests.
- **Test d'acceptation : zones `svg`, `gradients`, `clips`, `elements` de `Vector2D`** (existent : icônes à plusieurs échelles, teintes, opacités, tirets, `non-scaling-stroke`, rangée de dégradés, clips et contours semi-transparents, robot dans trois états animé par le jeu ; `ReferenceSVG2D`) : à compléter par chaque objectif (tracé progressif, animation du fichier, versions vectorielle et texture côte à côte, bouton GUI en SVG) ; fichiers de démonstration écrits pour le projet ou sous licence notée dans `licence.md`.
- Limites liées (`limites.md`) : « Rendu SVG » (dégradés, niveau de détail par élément, coutures, éléments ignorés), « Chemins vectoriels ».

## Modding (secondaire, ne rien décider qui l'empêche ; pas à implémenter maintenant)
- Le point d'injection accepte **plusieurs modules** (`EngineConfig.addPlugin`, ordre d'ajout) : reste la découverte des plugins des mods (jars de `mods/` via `ServiceLoader`, sur le classpath ou dans une couche de modules (`ModuleLayer`) quand le jeu est un module, descripteur id/version/dépendances fixant l'ordre d'`addPlugin`), et une phase `finish` après tous les `register` si des mods dépendent du contenu d'autres mods.
- **Ordre des services des mods** : la découverte des plugins fixe l'ordre d'`addPlugin` ; les services se trient déjà par leurs dépendances (`requires`/`after`), mais un mod qui remplace un service (`replace`) dépend de l'ordre des plugins (le dernier gagne) : le descripteur des mods devra le rendre explicite.
- **Services par contexte ou par fenêtre ajoutés par les plugins** : les services sont uniques pour l'`Engine` ; un plugin ne peut ajouter qu'une fabrique de gestionnaire de scènes ou d'entrées (remplaçant celle du moteur), pas un système par contexte ou par fenêtre à côté (ex. une mini-carte par fenêtre).
- **Remplacement de la scène de chargement ou de départ par un mod** : `EngineConfig.setStartScene`/`setLoadingScene` n'ont qu'un propriétaire, le jeu.
- **Identifiants à espace de noms** (`jeu:slime`, classe `registry/Identifier`, déjà utilisée par les actions, les axes, les commandes et les scènes) pour les ressources : aujourd'hui noms globaux → collisions ; les noms du moteur (`EngineResources` : `colorShape2D`, `engineSans`…) deviendront `mightylib:nom`, remplaçables par un jeu comme aujourd'hui.
- **Commandes d'un mod** : le mod (son plugin) est leur propriétaire, niveau `DEV` ; insérer `MODDER` entre `CHEAT` et `DEV` si les outils de mod doivent être séparés de ceux du moteur.
- **Scènes enregistrées** : clé de langue de la description (aujourd'hui texte anglais, `SceneRegistry`).
- **Actions à nom court dans les scripts** : `input.held` prend l'identifiant complet (`"game:jump"`) ; un nom court pris dans l'espace de noms du script (celui de son mod ou du jeu) attend les espaces de noms des scripts.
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
- **Modules automatiques** : le moteur requiert quatre modules sans descripteur. Deux sont nommés d'après leur jar (`jlayer`, `opensimplex`), ce que Maven déconseille de publier (le nom changerait avec le jar) : les remplacer, les embarquer ou fixer leur nom avant la première publication. Les deux de LuaJava (`party.iroiro.luajava`, `party.iroiro.luajava.lua54`) fixent leur nom par `Automatic-Module-Name` : stable, rien à changer ; leur jar de natifs `lua54-platform` n'a aucune classe et reste sur le classpath.
- **Natifs de Lua** : le jar `lua54-platform` doit rester sur le classpath d'un jeu lancé en module (LuaJava y lit sa bibliothèque comme une ressource de son chargeur) : à écrire dans le lanceur et l'image du jeu ; sous Linux, glibc 2.11 au moins en x64 et 2.17 en ARM 64 bits, musl (Alpine) avec `gcompat` et `libstdc++` (`licence.md`) : à vérifier sur les distributions visées, avec les natifs de LWJGL.
- **Image `jlink`** du jeu : doit contenir `jdk.zipfs` (requis par le module du moteur, résolu par `jlink` à partir du module du jeu).
- **Jar multi-release** : garder `Multi-Release: true` et `META-INF/versions/16` dans le jar publié, et dans tout jar fusionné ou image `jlink` d'un jeu (un outil qui réécrit le manifeste perd la présence Discord sous Linux et macOS) ; un jeu livré sous Linux ou macOS doit tourner sur un JDK ≥ 16 pour l'avoir.
- **Jar `-javadoc`** publié avec le jar (exigé par Maven Central) : `javadoc:jar` sur les deux modules, mêmes options que le site (`tools/manual.py`) ; et, si voulu, liens vers la Javadoc de JOML et org.json (aujourd'hui nommés sans lien : seule Java SE est liée, sans rien télécharger).
- **Premier jeu hors du dépôt** : il vérifie ce que la démo ne couvre pas (ressources lues depuis le jar du jeu, aucun chemin relatif au dépôt).
- **Écritures du joueur entre moteurs** : deux moteurs du processus qui ont le même dossier du joueur ont chacun leur file d'écritures (`PlayerData`) : leurs écritures d'un même fichier ne sont pas ordonnées entre elles (WARNING au démarrage du second). Cible si un vrai cas l'exige (éditeur et jeu lancé par lui) : une file par dossier du processus, partagée par ses moteurs.
- **Casse des chemins de `PlayerData` sous macOS** : une file par `Path`, sensible à la casse sous macOS alors que son disque ne l'est pas par défaut ; `saves/Slot1.json` et `saves/slot1.json` y font deux files pour un même fichier, sans ordre entre elles (Windows : `Path` insensible, pas de problème). Cible : refuser ou ramener à une seule casse les chemins d'un même fichier (clé par `toRealPath` du dossier parent, ou chemins logiques en minuscules imposés), à trancher avec le support macOS.
- **Installation du moteur dans la leçon** : `manual/*/getting-started/index.md` fait cloner le dépôt et lancer `mvn install -DskipTests` (encadré « Until the engine is published ») ; à la publication, le remplacer par le dépôt Maven du moteur (et retirer l'`install` de `tools/manual.py getting-started`, ou le garder pour la version en cours), `relativePath` vide du pom de la leçon inchangé.
- **Manuel** : outil des versions du site (`mike`, ou celui de Zensical), une version par tag `vX.Y.Z` (toutes ou la dernière) à côté de `dev` (constante `VERSION` de `tools/manual.py`) ; déploiement depuis `master` à la première version publiée (règles de l'environnement `github-pages`) ; licence du texte du manuel et de ses exemples (`licence.md`) ; avant chaque version, traductions à jour (`python tools/manual.py translations` : aucune page en retard ni manquante).
- **Rapport de plantage** : le jeu joint le fichier du journal de la session (`logs/latest.log` du dossier du joueur, à jour au plantage : vidé à chaque `ERROR`) et la session précédente ; écouteur du canal `Logger` pour le résumé (dernières `ERROR`), envoi ou fichier à joindre par le joueur.
- **Statut `STABLE` du kit de test** (package `io.github.mightycode.mightylib.test`) avant la première version publiée, une fois éprouvé par un vrai jeu.
- Limites liées (`limites.md`) : « Poms et build » (macOS, plateforme non reconnue, `exec-maven-plugin`, générateur de projet), « Kit de test » (macOS, chemin de modules).

## Intégrations plateformes
- **Discord** (présence enrichie : `integrations/discord`) : rejoindre une partie, la regarder et les invitations (secrets `join`/`spectate`, événements `ACTIVITY_JOIN` à écouter par `SUBSCRIBE`), avec le réseau ; Social SDK seulement si un jeu veut comptes liés, salons ou voix (natif, derrière `IDiscordService`) ; consoles et mobile hors de l'IPC local. Interface commune « présence » avec Steam quand il existera.
- **Steam** : Steamworks (succès, branchés sur le service de succès (« Succès »), overlay, statistiques), bindings Java à évaluer.

## Techniques de rendu (LearnOpenGL)
LearnOpenGL (Advanced OpenGL, Advanced Lighting, PBR, articles invités), **après tous les points qui précèdent**. 2D et 3D ; aucune n'existe encore. Ordre par groupe seulement ; une technique faite est retirée, une technique devenue actuelle passe dans `current.md` après discussion. Chacune a sa scène de démo.
### 1. Simples et utiles
- **Blinn-Phong** : corrige le Phong actuel (reflets aux angles rasants).
- **Reflets et réfraction** par cubemap (`CubeMapData`/`CubeMapTexture` existent, la skybox s'en sert).
- **Frustum culling** (boîtes englobantes) ; en 2D, ne pas dessiner hors de la `Camera2D`.
### 2. Rendu plus réaliste
- **Shadow mapping** : directionnelles, puis ponctuelles (cubemap de profondeur), puis cascades (CSM).
- **Normal mapping** (espace tangent : `aiProcess_CalcTangentSpace`) ; le sac à dos de démo a sa carte.
### 3. Animation
- **Squelettique** : os et poids via Assimp, matrices des os au vertex shader, interpolation des clés.
### 4. À la demande
- **HDR + bloom** (tone mapping) ; le bloom sert aussi en 2D (néons, sorts), intégré au post-traitement (« Effets 2D : particules et post-traitement ») et à la passe finale du gamma.
- **Deferred shading** (G-buffer) : des centaines de lumières.
- **SSAO**, **parallax mapping**.
- **PBR** (métal, rugosité, IBL) : gros chantier.
