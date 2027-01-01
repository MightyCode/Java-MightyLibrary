# Licences de la bibliothèque

État au 2026-12-13. Vérifié dans les `pom.xml` des dépendances (dépôt Maven local), les dépôts officiels et les fichiers du projet. **Ce document n'est pas un avis juridique** : les points marqués « à vérifier » le sont réellement.

## Contexte : projet gratuit, usage payant éventuel plus tard

Le moteur et ses démos sont **gratuits** : tant que c'est le cas, rien de ce qui suit n'est bloquant (garder les avis de copyright des bibliothèques, déjà dans leurs jars, suffit en pratique). Ce document sert **si un jeu ou logiciel payant est un jour fait à partir du moteur** : il dit alors ce qu'il faut régler avant la vente. Les listes « À faire » valent pour ce moment-là, pas pour aujourd'hui.

## En bref

- **Licence du code du projet : GPL v3** (fichier `LICENSE`). C'est le choix qui a le plus de conséquences, voir « Licence du projet ».
- **Deux composantes LGPL** : JLayer (bibliothèque Java, décodage mp3) et OpenAL Soft (bibliothèque native livrée par LWJGL, `OpenAL.dll`). Les autres bibliothèques Java et le code porté (earcut) sont permissifs (BSD, MIT, ISC, Apache 2.0, domaine public) et imposent seulement de garder leur avis de copyright.
- **La LGPL de JLayer** ne gêne pas un projet gratuit. Pour un projet payant, elle demande que l'utilisateur puisse remplacer le jar de JLayer par une version modifiée : voir « JLayer (LGPL) » plus bas.
- **Pour un projet payant, le point le plus risqué n'est pas le code mais les ressources** : modèles, textures et sons dont l'origine n'est pas écrite dans le dépôt.

## Dépendances Java (livrées dans le jar `jar-with-dependencies`)

| Composant | Version | Licence | Rôle | Obligation |
|---|---|---|---|---|
| LWJGL (core, glfw, opengl, openal, stb, assimp, sdl) | 3.4.3 | BSD-3-Clause | fenêtre, GL, son, décodage ogg, modèles, manettes | garder l'avis de copyright et la licence |
| JOML | 1.10.3 | MIT | mathématiques 3D | garder l'avis |
| org.json | 20260719 | Domaine public (selon le `pom.xml`) | JSON | aucune ; pas la vieille licence « Good, not Evil » de json.org |
| opensimplex (`com.raylabz`) | 1.0.3 | Apache 2.0 | bruit | garder l'avis, le texte de la licence et un éventuel fichier `NOTICE` |
| apiguardian (`org.apiguardian:apiguardian-api`) | 1.1.2 | Apache 2.0 | annotation `@API` (statut de stabilité de l'API) | garder l'avis, le texte de la licence et un éventuel fichier `NOTICE` |
| LuaJava (`party.iroiro.luajava:luajava`, `:lua54`) | 4.2.0 | MIT | scripts : liaison Java de Lua 5.4 | garder l'avis |
| jnigen-loader, jnigen-commons (`com.badlogicgames.jnigen`, apportés par LuaJava) | 3.1.1 | Apache 2.0 | extraction et chargement des natifs de Lua | garder l'avis, le texte de la licence et un éventuel fichier `NOTICE` |
| JSpecify (`org.jspecify:jspecify`, apporté par LuaJava) | 1.0.0 | Apache 2.0 | annotations de nullité de LuaJava | garder l'avis, le texte de la licence et un éventuel fichier `NOTICE` |
| JLayer (`javazoom:jlayer`) | 1.0.1 | **LGPL** | décodage mp3 | avis et texte de la LGPL ; l'utilisateur doit pouvoir remplacer le jar, voir ci-dessous |

Code porté d'un autre projet : le découpage en triangles du remplissage des chemins (`graphics/path/Earcut`, package-private) est un port Java d'earcut 3 (Mapbox, licence **ISC**, permissive). Obligation : garder l'avis de copyright et le texte de la licence. Ils sont recopiés en tête du fichier source et seront à reprendre dans `THIRD-PARTY-LICENSES` ; l'année du copyright est à revérifier dans le `LICENSE` d'earcut avant une distribution.

Code écrit pour le moteur, sans dépendance : décodeur FLAC (`FlacStream`, contrôlé par le MD5 du fichier), `SoundDecoder` et les autres décodeurs. Le wav utilise `javax.sound.sampled` (JDK). `OggStreamSource` n'appelle STB Vorbis que par les liaisons de LWJGL (BSD-3, tableau ci-dessus).

### JLayer (LGPL)
JavaMP3 (MIT) avait été essayé à sa place : il plante sur un mp3 dont la dernière trame est coupée (le fichier de démo `selectmp3.mp3`), JLayer non. JLayer est donc gardé. Pour un projet payant, deux façons de respecter la LGPL :
- livrer le jeu avec le jar de JLayer à côté (dossier `lib/`, classpath), pas fusionné dans un jar unique : l'utilisateur le remplace par son propre jar ;
- ou, si le jeu est livré en un seul jar, fournir de quoi le refaire (jar du jeu non fusionné ou fichiers objets) avec une version modifiée de JLayer.
La première est celle du dossier de jeu (`mvn package -P game-folder`, `docs/architecture/dossier-de-jeu.md`) : jars séparés dans `app/` (`lib/app/` sous Linux), que le joueur peut remplacer. Ce dossier contient aussi un Java réduit : ses licences sont dans `runtime/legal`, livré avec lui.
Le plus simple : livrer ce dossier et non `jar-with-dependencies` pour un jeu payant, ou remplacer le décodeur mp3 (il suffit d'écrire un autre `SoundDecoder`).

### Remarque sur les versions
La licence de LWJGL (BSD-3-Clause) est la même d'une version à l'autre (le dépôt Maven local garde aussi des `pom.xml` de la 3.3.2 et de la 3.3.6).

## Bibliothèques natives livrées par LWJGL

Les jars `natives-windows` / `natives-linux` embarquent des bibliothèques C :

| Composant | Licence | Remarque |
|---|---|---|
| OpenAL Soft (`OpenAL.dll`) | **LGPL 2** | Seule composante copyleft. Chargée dynamiquement (DLL séparée dans le jar, extraite à l'exécution) : l'utilisateur peut la remplacer, ce que la LGPL demande. Il faut mentionner OpenAL Soft et sa licence et ne pas empêcher le remplacement de la DLL (ne pas la fusionner dans l'exécutable). |
| GLFW (3.5) | zlib | avis non obligatoire dans un binaire, souhaitable |
| SDL3 (`SDL3.dll`, jar `lwjgl-sdl` `natives-windows` : 1,2 Mo, DLL extraite 3 Mo) | zlib | manettes seulement ; avis non obligatoire dans un binaire, souhaitable |
| Assimp | BSD-3-Clause | garder l'avis |
| stb (stb_image, stb_vorbis…) | domaine public ou MIT | aucune obligation |
| LWJGL (jemalloc, libffi…) | BSD-2 / MIT | à confirmer sur https://www.lwjgl.org/license |

## Bibliothèque native de Lua

Le jar `lua54-platform` (classifier `natives-desktop`, 1,5 Mo, un seul jar pour Windows, Linux et macOS, x86, x64 et ARM) embarque Lua 5.4.9 compilé avec la liaison de LuaJava :

| Composant | Licence | Remarque |
|---|---|---|
| Lua 5.4 (PUC-Rio, Lua.org) | MIT | garder l'avis de copyright (« Copyright © 1994–2026 Lua.org, PUC-Rio ») |
| Liaison native de LuaJava | MIT | garder l'avis |

- La bibliothèque est extraite à l'exécution dans le dossier temporaire du système (`<java.io.tmpdir>/libgdx<utilisateur>/<crc>/`, par jnigen-loader) puis chargée.
- Linux : glibc 2.11 au moins en x64, 2.17 en ARM 64 bits (page « glibc » de la documentation de LuaJava) ; musl (Alpine) demande `gcompat` et `libstdc++`.
- Le répertoire `example/` du dépôt de LuaJava est sous GPL 3 : rien n'en est repris.

## Outils de test et de build (non distribués)

JUnit 5 (EPL 2.0, tests seulement ; `junit-platform-testkit` aussi, pour les tests des extensions du kit, avec sa dépendance AssertJ, Apache 2.0), Maven et ses plugins (Apache 2.0), Error Prone (Apache 2.0) et SpotBugs (LGPL 2.1), seulement dans le profil `analyse` (analyse statique), et JaCoCo (EPL 2.0), seulement dans le profil `coverage` : jamais dans le jar. Rien à joindre à un jeu.

Manuel (`manual/`, outils de build du site, jamais dans le jar ; versions dans `tools/manual-requirements.txt`, licences relevées des métadonnées des paquets au 2026-12-01) : MkDocs (BSD 2-Clause), Material for MkDocs (MIT), uv (MIT ou Apache 2.0, seulement pour `lock`) et leurs dépendances : Babel, Click, idna, Markdown, MarkupSafe, python-dateutil (BSD 3-Clause), Pygments (BSD 2-Clause), colorama, Jinja2 (BSD), backrefs, charset-normalizer, mergedeep, mkdocs-get-deps, mkdocs-material-extensions, paginate, platformdirs, pymdown-extensions, PyYAML, pyyaml_env_tag, urllib3 (MIT), ghp-import, requests, tzdata, watchdog (Apache 2.0), packaging (Apache 2.0 ou BSD 2-Clause), certifi, pathspec (MPL 2.0, non modifiés). Le site publié contient les fichiers du thème Material (CSS, JavaScript, avis MIT gardé dans ses fichiers) et les icônes qu'il affiche (Material Design Icons, Apache 2.0). Il contient aussi la Javadoc de la bibliothèque et du kit (`reference/api/`, `reference/test-api/`), générée par l'outil javadoc du JDK et `maven-javadoc-plugin` (Apache 2.0, outil de build) : ses feuilles de style et scripts viennent du JDK (GPL v2 avec Classpath Exception, avis dans `legal/LICENSE` et `legal/ASSEMBLY_EXCEPTION`), avec jQuery 3.7.1 et jQuery UI (MIT, avis gardés dans `legal/jquery.md.txt` et `legal/jqueryUI.md.txt`, renommés par `tools/manual.py`). **Licence du texte du manuel et de ses exemples** : à décider avec « Distribution et versions » (`docs/later.md`).

## Licence du projet : GPL v3

Les auteurs de commits du dépôt sont tous la même personne (plusieurs noms), ce qui permet de **changer de licence sans accord de tiers**, tant qu'il n'y a pas de contribution externe : la GPL v3 actuelle ne gêne donc pas, il suffira de relicencier le moteur (ou de le dupliquer sous une autre licence) au moment de démarrer le jeu payant. Ce qui compte alors :

- **GPL v3 telle quelle** : tout jeu ou logiciel qui utilise la bibliothèque (liaison avec le jar) doit lui-même être publié sous GPL v3 avec ses sources. C'est incompatible avec un jeu fermé ou vendu sans sources, et avec les mods sous licence propriétaire.
- **LGPL v3** : un jeu fermé peut utiliser la bibliothèque, à condition de laisser l'utilisateur la remplacer (bibliothèque en jar séparé, pas fusionnée dans un seul jar) et de publier les modifications de la bibliothèque elle-même.
- **MIT ou Apache 2.0** : aucune contrainte pour les jeux, un avis de copyright à garder. Apache 2.0 ajoute une clause de brevet. C'est le plus simple pour « bibliothèque réutilisable, modding ».
- Toutes les dépendances Java ci-dessus acceptent n'importe lequel de ces choix ; JLayer et OpenAL Soft (LGPL) seulement à condition que l'utilisateur puisse les remplacer.
- **La démo** (`mightylibdemo`) peut avoir une autre licence que la bibliothèque (`mightylib`) si on veut.

Choix à faire par l'auteur au moment du projet payant, pas avant. Si le modèle de modding de `docs/later.md` doit accepter des mods propriétaires, MIT ou Apache 2.0 évitent de se limiter.

## Ressources (images, modèles, sons, polices)

| Ressource | Origine connue | Statut |
|---|---|---|
| `models/backpack/*` (paquet de démonstration) | « Survival guitar backpack » de Berk Gedik (Sketchfab, https://sketchfab.com/3d-models/survival-guitar-backpack-799f8c4511f84fab8c3f12887f7e6b36), adapté par Joey de Vries (LearnOpenGL), voir `source_attribution.txt` | **CC BY 4.0** : attribution obligatoire (auteur, source, licence), indiquer les modifications ; distribué à part (release GitHub `demo-assets-N`, `tools/demo_assets.py`), avec `source_attribution.txt` dans l'archive ; le CI le télécharge depuis cette release et le garde dans le cache d'Actions du dépôt, ni publié ni joint à un artefact : pas de redistribution |
| `assets/mightylib/textures/fonts/engineSans*`, `engineMono*` (jar de la bibliothèque) | atlas bitmap (AngelCode BMFont) de Liberation Sans et Liberation Mono 2.1.4 (Red Hat, Google ; SIL OFL 1.1), Regular, Bold, Italic, BoldItalic ; les `.ttf`, `LICENSE`, `AUTHORS`, `README.md`, les `.bmfc` et `generate.py` sont dans `mightylib/fonts/`, hors du jar ; `OFL.txt` est joint aux atlas | libre : voir « Polices du moteur (SIL OFL) » plus bas |
| `assets/mightylib/textures/fonts/enginePixel*` (jar de la bibliothèque) | atlas bitmap dérivé de Comic Relief 1.200 (The Comic Relief Project Authors, https://github.com/loudifier/Comic-Relief ; SIL OFL 1.1), redessiné à 16 pixels ; la feuille de glyphes, `LICENSE` et `generate_pixel.py` sont dans `mightylib/fonts/`, hors du jar ; `OFL-ComicRelief.txt` est joint aux atlas | libre, usage commercial compris : voir « Polices du moteur (SIL OFL) » plus bas |
| `assets/mightylib/gamecontrollerdb.txt` (+ `gamecontrollerdb.LICENSE.txt`) | SDL_GameControllerDB (mdqinc), commit `22de0d7ef9fe1e6f852a50a9403a7a48f9be30ad` (2026-11-16), licence zlib | libre : garder la licence à côté du fichier |
| `models/stand/stall.obj`, `textures/world/stallTexture.png` | probablement un tutoriel OpenGL | **inconnu** |
| `textures/world/container*.png/jpg` | probablement LearnOpenGL | **inconnu**, à vérifier |
| `textures/world/*.png`, `gui/*`, `shaderEffects/*` | inconnu (peut-être créés par l'auteur) | **à confirmer** |
| Logo du moteur : `logo/*`, `icon/icon*.png`, `demo/src/main/package/icon.*`, `manual/overrides/assets/images/*` | dessiné par programme pour le projet (`tools/make_logo.py`, lettres comprises : aucune police) | aucune |
| `sounds/select*` (ogg, wav, mp3, flac) | inconnu (probablement créés par l'auteur) | **à confirmer** |
| `sounds/chime.wav` | généré par programme pour le projet (arpège de cloches, mono) | aucune |
| `sounds/throwwind.wav`, `sounds/throwimpact*.wav` (vent et impacts de `Throw2D`) | généré par programme pour le projet (`tools/make_throw_sounds.py`) | aucune |
| `sounds/greenhouse*.wav` (gestes et commandes de `Greenhouse2D`) | généré par programme pour le projet (`tools/make_greenhouse_sounds.py`) | aucune |
| `sounds/footstep*.wav`, `sounds/hit*.wav`, `sounds/stream.wav`, `sounds/fire.wav` et `sounds/wind.wav` (boucles de `SoundMap2D`), `sounds/loopmusic.ogg` (musique de la zone `stream` de `Sound2D`), `sounds/cavepad.ogg`, `sounds/cavebass.ogg` et `sounds/cavearpeggio.ogg` (couches de `sounds/cave.music`, zone `music`) | généré par programme pour le projet (`tools/generate_sounds.py`) | aucune |
| `cubemaps/sky/*` | généré par programme pour le projet (`tools/generate_skybox.py`) | aucune |
| `layered/hero/*` | généré par programme pour le projet (`tools/generate_layers.py`) | aucune |
| `textures/world/throwClouds.png` et `throwEarth.png` (nuages et terre de `Throw2D`) | généré par programme pour le projet (`tools/generate_throw_images.py`) | aucune |
| `textures/world/submarine*.png` (sous-marin, ennemis, roche et fonds de `Submarine2D`) | généré par programme pour le projet (`tools/generate_submarine_images.py`) | aucune |
| `textures/world/greenhouseBeds.png` (cases de `Greenhouse2D`) | généré par programme pour le projet (`tools/generate_greenhouse_images.py`) | aucune |
| `textures/world/factoryTiles.png` (atelier de `LuaScripts2D`) | généré par programme pour le projet (`tools/generate_factory_tiles.py`) | aucune |
| `textures/world/entitiesSky.png` (ciel des salles de `JavaPlatformer2D`) | généré par programme pour le projet (`tools/generate_sky.py`) | aucune |
| `manual/examples/src/main/resources/assets/parallax/*` (exemple des fonds en parallaxe) | images générées par programme et carte écrite pour le projet | aucune |
| `manual/examples/src/main/resources/assets/ground/*` (exemple du fond défilant) | images générées par programme pour le projet | aucune |
| `manual/examples/src/main/resources/assets/buttons/*` (boutons SVG de l'exemple `SVGButtons`) | écrits à la main pour le projet | aucune |
| `manual/examples/src/main/resources/assets/icons/*` (icône SVG animée de l'exemple `SVGIcons`) | écrits à la main pour le projet | aucune |
| `manual/examples/src/main/resources/assets/ambiance/*` (exemple des effets plein écran), `textures/lut/demo*.png` (tables de couleurs de `ScreenEffects2D`), `screeneffects/demo*.screeneffects` (ses réglages) | tables générées par programme (script local), fichiers écrits pour le projet | aucune |
| `manual/examples/src/main/resources/assets/units/*` (exemple des unités du monde) ; `mightylib-test/src/test/resources/world-units/*` | images générées par programme pour le projet (un même emblème dessiné à deux résolutions) | aucune |
| `assets/demo/svg/*` (source de la démo : pièce, cœur, bouton, engrenage, contour, dégradés, clips, robot, logo, fourmis, barre de progression, hublot ; animés : `smil-spinner`, `smil-pulse`, `smil-dots`, `smil-orbit`, `smil-alarm`, `smil-bounce`, `smil-rings`, `smil-dashes`, `smil-morph`, `smil-gradient` ; GUI : `gui/gui-button`, `gui/gui-row`, `gui/gui-play`) (sauf `spinners-*`) | écrits à la main pour le projet | aucune |
| `assets/demo/textures/gui/pixelFrame.png` (cadre pixel art de la zone `svg-gui` de `GUIWidgets2D`) | dessiné par `tools/generate_gui_frame.py`, écrit pour le projet | aucune |
| `assets/demo/svg/spinners-90-ring-with-bg.svg`, `spinners-3-dots-fade.svg`, `spinners-bars-rotate-fade.svg`, `spinners-pulse.svg`, `spinners-3-dots-bounce.svg`, `spinners-3-dots-scale.svg`, `spinners-ring-resize.svg` (zone `smil` de `Vector2D`) | svg-spinners d'Utkarsh Verma (https://github.com/n3r4zzurr0/svg-spinners, dossier `svg-smil`), copiés le 2026-12-18 ; modifiés : remplissage (ou contour pour `ring-resize`) clair sur la racine et commentaire d'origine | **MIT** : garder la mention de copyright et le texte de la licence avec les copies (commentaire dans chaque fichier, `assets/demo/svg/svg-spinners-LICENSE.txt`) |
| `assets/demo/svg/exports/tango-document-new.svg`, `tango-dialog-error.svg`, `tango-face-smile.svg` (zone `exports` de `Vector2D`) ; copies `mightylib/src/test/resources/svg/exports/tango-*.svg` | Tango Desktop Project, `tango-icon-theme-0.8.90` (https://tango.freedesktop.org/releases/, dossier `scalable`, fichiers d'Inkscape de Jakub Steiner, Rodney Dawes, Garrett LeSage), copiés tels quels le 2026-12-19 | aucune : **domaine public** depuis la 0.8.90 (fichier `COPYING` de l'archive et licence déclarée dans chaque fichier ; les versions plus anciennes sont en CC BY-SA 2.5) |
| `assets/demo/svg/exports/fluent-gem-stone.svg`, `fluent-red-apple.svg` (zone `exports` de `Vector2D`) ; copies `mightylib/src/test/resources/svg/exports/fluent-*.svg` | Fluent Emoji de Microsoft (https://github.com/microsoft/fluentui-emoji, `assets/<nom>/Color/<nom>_color.svg`, exports de Figma), copiés tels quels le 2026-12-19 | **MIT** : garder la mention de copyright et le texte de la licence avec les copies (`assets/demo/svg/exports/fluent-emoji-LICENSE.txt`, et `fluent-emoji-LICENSE.txt` à côté des copies de test) |
| `textures/world/knight.png`, `animations/knight.aseprite.json` (chevalier de `Sprites2D` (zone `aseprite`) et de `LuaPlatformer2D`) ; `manual/examples/src/main/resources/assets/knight/*` (exemple du guide des animations) ; fichiers Aseprite des tests (`mightylib/src/test/resources/aseprite/*`) | images générées par programme pour le projet (`tools/generate_knight.py`), fichiers JSON écrits pour le projet au format de l'export d'Aseprite (aucun fichier d'Aseprite inclus) | aucune |
| `manual/examples/src/main/resources/assets/torch/*` (torche du guide des scripts d'entité) | image dessinée par programme pour le projet (script local), fichiers écrits pour le projet | aucune |
| `manual/examples/src/main/resources/assets/harbor/*`, `assets/bells/*` (exemples des guides des sons et de la musique) | sons générés par programme (script local) et fichiers écrits pour le projet | aucune |
| `manual/examples/src/main/resources/assets/title/*`, `assets/cards/*` (exemples des guides des menus de textes et des options du joueur) | sons générés par programme (script local) et fichiers écrits pour le projet | aucune |
| `manual/examples/src/main/resources/assets/marsh/*` (ponts, herse et brume du guide des scripts d'entité) | image dessinée par programme pour le projet (script local), fichiers écrits pour le projet | aucune |
| `manual/examples/src/main/resources/assets/mill/*` (moulin et cascade du guide des scripts d'entité) | sons générés par programme (script local) et fichiers écrits pour le projet | aucune |
| `textures/world/luaanim.png`, `animations/demo*.anim` (levier, porte, étincelle, fumée, tourelle et mannequin de `LuaPlatformer2D`), `particles/demo*.particles` (effets de `Particles2D`, qui en lisent des régions), `textures/world/lightFlame.png` et `animations/demoFlame.anim` (motif de flamme d'une lumière, zone `scripts` de `Lighting2D`) ; sa copie `manual/examples/src/main/resources/assets/scripted/textures/levers.png` et `animations/lever.anim`, `door.anim` (exemple du guide des scripts d'entité) | image dessinée par programme pour le projet (script local), fichiers `.anim` écrits pour le projet | aucune |
| `textures/world/stressAtlas.png`, `animations/stressSlime.anim` | assemblés par `tools/generate_stress_atlas.py` depuis `textures/world/tileset.png` et `slime.png` (et `slime.anim`), sans autre contenu | ceux de `tileset.png` et `slime.png` (**à confirmer**, ligne `textures/world/*.png`) |
| `textures/world/entitiesTiles.png` et sa copie `textures/world/shadowTiles.png`, `tiled/*` (salles, tileset, template et projet Tiled de la démo) ; `manual/examples/src/main/resources/assets/room/*` (salle de l'exemple du manuel), `manual/examples/src/main/resources/assets/rooms/*` (sa copie en monde de deux salles) ; images et fichiers Tiled des tests (`mightylib/src/test/resources/tiled/*`, `mightylib-test/src/test/resources/tile-maps/*`) | images générées par programme pour le projet (tuiles pleines, demi, quarts, planches, décor), fichiers Tiled écrits pour le projet | aucune |
| shaders GLSL (`mightylib/src/main/resources/assets/mightylib/shaders` et `resources/shaders`) | écrits pour le projet, techniques de LearnOpenGL (`docs/later.md`, « Techniques de rendu ») | les idées ne sont pas protégées ; vérifier tout code copié |
| page des valeurs réglables (`mightylib/src/main/resources/assets/mightylib/web/tweaks` : HTML, JavaScript, CSS) | écrite à la main pour le projet, sans bibliothèque ni CDN ; servie par `jdk.httpserver` (module du JDK) | aucune |

`mightylib/src/test/resources/sounds/looped.ogg` : généré par `tools/generate_sounds.py`, aucune licence. Les autres fichiers de test de la bibliothèque (`mightylib/src/test/resources/` : `sounds/select*`, `sounds/sounds.gaintree`, `textures/world/container2.png`) sont des copies des fichiers de `resources/` du même nom : même origine, même statut. Ceux du kit de test (`mightylib-test/src/test/resources/texture-regions/` : feuille `regions.png` de 9 × 15 texels, textures, tilesets et cartes de `TextureRegionsGLTest` ; `tile-maps/` : tuiles, tilesets et cartes de `TileMapLayersGLTest` ; `texture-unload/` : copie de `layerTiles.png` et lots de `TextureUnloadGLTest` ; `scene-sounds/` : une demi-seconde de silence de `SceneSoundsGLTest`) sont écrits pour le projet : aucune contrainte. Les fichiers SVG des tests de la bibliothèque (`mightylib/src/test/resources/svg/` : `icon.svg`, `unsupported.svg`, `broken.svg`, `animated.svg`) et ceux du kit de test (`mightylib-test/src/test/sources/svg/svg/` : `kitBadge`, `kitFirst`, `kitTint`, `kitPrepared`, `kitLine`, `kitFixedLine`, `kitRobot`, `kitRobotWritten`, `kitTrim`, `kitTrimWritten`, `kitClip`, `kitClipWritten`, `kitSmil`, `kitSmilWritten` de `SVGRendererGLTest`, `kitFixedClipped` et `kitFixedFrame` de `FineSurfaceStrokeGLTest`, `kitSmilFade`, `kitLayers`, `kitSlice` et `kitButton` de `SVGTextureGLTest`) sont écrits pour le projet ; les trois exports `svg/exports/example-{figma,illustrator,inkscape}.svg` sont des dessins de l'auteur du projet exportés par ces éditeurs (avec leurs métadonnées C2PA) : aucune contrainte.

Tant que le projet reste gratuit et non commercial, ce tableau est informatif. Pour un projet payant : tant que la provenance d'une ressource n'est pas écrite, on ne peut pas dire si elle est redistribuable. Pour une version publique (jar sur JitPack ou Maven Central), les ressources de la démo sont séparées de la bibliothèque : **la bibliothèque seule n'a besoin que des polices et textures dont elle a vraiment besoin au démarrage** (la police de l'écran de chargement, `error`).

### Polices du moteur (SIL OFL)

Liberation 2.1.4 est sous **SIL Open Font License 1.1** (pas la 1.x, sous GPL v2 avec exception) : usage, intégration à un logiciel ou à un jeu (même payant), modification et redistribution sont libres, aux conditions suivantes. La licence et la mention de copyright (en-tête de `OFL.txt`) accompagnent les polices distribuées, même converties (`OFL.txt` est dans le jar, à côté des atlas). La police ne se vend pas seule. Le nom réservé « Liberation » ne peut pas servir de nom à une **version modifiée** ; la licence compte un changement de format comme une modification (« by changing formats », et la FAQ de l'OFL, question 2.2) : les atlas BMFont (`.ttf` → bitmap) s'appellent donc `engineSans` et `engineMono` (nom des ressources, des fichiers et champ `face` des `.fnt`), pas « Liberation ». Les `.ttf` du dépôt sont les originaux, inchangés. Les atlas gardent la même licence (OFL) : un jeu qui les redistribue joint `OFL.txt`.

Comic Relief est sous la même licence, sans nom réservé : mêmes conditions, usage commercial compris. `enginePixel` en est une version modifiée et reste sous l'OFL ; un jeu qui la redistribue joint `OFL-ComicRelief.txt` (dans le jar, à côté des atlas).

## Services externes (sans dépendance)

- **Discord** (`integrations/discord`) : aucune bibliothèque, le moteur parle au client Discord de la machine par son IPC local. Chaque jeu crée sa propre application sur le portail des développeurs de Discord et accepte ses conditions (Discord Developer Terms of Service et Developer Policy) ; les images de la présence sont téléversées par le jeu sur son application. Le nom et le logo de Discord ne s'utilisent que selon les règles de marque de Discord (pas de logo dans le jeu sans les respecter). L'application de la démo appartient à l'auteur du moteur.

## À faire avant un projet payant (pas avant)

1. **Choisir la licence de la bibliothèque** (GPL v3, LGPL v3, MIT, Apache 2.0) et remplacer `LICENSE` en conséquence.
2. **Créer `THIRD-PARTY-LICENSES`** (ou une page « À propos » dans les jeux) : une entrée par composant des tableaux ci-dessus, avec le texte de la licence.
3. **OpenAL Soft** : le mentionner, ne pas fusionner sa DLL.
4. **Ressources** : écrire l'origine et la licence de chaque fichier de `resources/` (un fichier `resources/CREDITS.md`), supprimer ce qu'on ne peut pas redistribuer. Garder l'attribution du sac à dos.
5. **Build** : si une licence impose que l'utilisateur puisse remplacer une bibliothèque, ne plus distribuer qu'un jar de bibliothèque sans `jar-with-dependencies` (le jar fusionné reste possible pour la démo).
6. **Discord** : relire les conditions du portail des développeurs et les règles de marque pour l'application du jeu.
7. **Mods** : quand le modèle de modding existera, dire qui possède la licence des mods et des ressources qu'ils apportent.
