# Son placé en 2D

**Statut : décisions validées, plan à relire par l'utilisateur.** Premier objectif de `docs/current.md` (« Son placé en 2D »).

Un son reçoit une position en unités du monde ou suit une cible ; le moteur calcule son volume selon la distance et son panoramique depuis l'écouteur de sa scène (le centre de la caméra par défaut), et le tait exactement à sa portée.

## Pour démarrer
- Lire : `docs/architecture/son.md`, « Son » de `docs/decisions.md` et de `docs/limites.md`, « Caméra 2D qui suit » de `docs/architecture/camera-2d.md`, points 7, 14 et 16 de `docs/bonnes-pratiques.md`, `demo/CLAUDE.md` avant l'étape 7.
- Branche de sujet : `feature/sound-placement-2d`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- `sounds/SoundService` porte toute la logique (budget de voix, sons virtuels, fin avec la scène) sur un `ISoundDevice`. `volumeOf` est le seul endroit où le volume entendu se calcule (volume × gain du nœud), **sans la distance** : un son lointain et inaudible peut prendre la voix d'un son proche. Un volume entendu nul rend déjà un son virtuel (`hear`) : la portée se branche là.
- `ISoundDevice.setSpace` envoie position, vitesse et distance de référence ; OpenAL calcule l'atténuation avec son modèle par défaut (jamais tout à fait nulle) et un panoramique presque tout d'un côté dès un léger écart.
- Un son sans position est à l'origine du monde : il faut `.relative()` pour l'entendre partout (démo : `LuaPlatformer2D`, `Sound2D`, `VoicesZone`).
- `ISoundListener` (`OpenALSoundListener`, `SilentSoundListener`) est unique par moteur et appartient au périphérique. Utilisé hors de `sounds/` par `Sound2D` et la commande `sounds` (`utils/enginecommand/internal/SoundsGenCom`) seulement.
- Un moteur peut faire tourner plusieurs scènes à la fois (une par `Context`). `SoundService.CurrentOwner` donne la scène courante du contexte de la vue qui lance, sinon le moteur ; `SceneManager` appelle `stopSoundsOf(scène)` après l'`unload` de la scène.
- `Scene.camera2D()` lève une exception avant `launch` (`isLaunched()` le dit) ; `Engine.camera2D()` toujours.
- `lateUpdate` des services passe après l'`update` des scènes et avant leur `postUpdate`, où `FollowCamera2DComponent` déplace la caméra : un écouteur au centre de la caméra a un tick de retard (inaudible, accepté).
- `scenes/camera/cameraComponents/ICameraTarget2D` : point du monde lu à chaque tick sans allocation (`position(out)`), et `drawPosition(out)` pour la frame dessinée.
- Dessins de debug, modèle à suivre : `FollowCamera2DComponent.setDebugDrawEnabled` + `debugDraw(DebugDraw2D)` appelé par la scène, commande `entities draw on|off`.
- Un buffer stéréo n'est ni placé ni atténué par OpenAL Soft (`AL_SOURCE_SPATIALIZE_SOFT` en `AUTO`), sans rien signaler. LWJGL 3.3.2 a `SOFTSourceSpatialize` et `SOFTLoopback`.
- Tests (`mightylib/src/test/java/.../sounds/`) : `SoundVoicesTest`, `SoundLifeTest`, `SoundSettingsTest`, `ScriptSoundModuleTest`, `OpenALSoundDeviceTest`, `OpenALSoundServiceTest`, avec `SoundBench` (service sur un faux périphérique, propriétaire et pause donnés par le test) et `RecordingSoundDevice` ; `utils/enginecommand/internal/SoundsGenComTest` ; kit : `SceneSoundsGLTest`.

Modèles comparés : [Godot](https://raw.githubusercontent.com/godotengine/godot/master/scene/2d/audio_stream_player_2d.cpp) (tout calculé par le moteur, silence à la distance maximale, panoramique rapporté à la largeur de l'écran, centre de l'écran par défaut), [Unreal](https://dev.epicgames.com/documentation/en-us/unreal-engine/spatialization-overview-in-unreal-engine) (distance depuis le personnage et panoramique depuis la caméra, recentrage près de l'écouteur), [`AL_SOFT_source_spatialize`](https://openal-soft.org/openal-extensions/SOFT_source_spatialize.txt), [`ALC_SOFT_loopback`](https://openal-soft.org/openal-extensions/SOFT_loopback.txt). Ne pas recopier de code.

## Décisions
1. **Le moteur calcule le volume et le panoramique**, OpenAL les reçoit déjà faits (aucun modèle de distance) : partage des voix juste, son hors de portée virtuel, tests sans carte son, atténuation du stéréo aussi.
2. **Un son n'est placé que si on lui donne une position ou une cible** ; sinon il s'entend à l'écouteur. `relative` disparaît de `SoundSettings` et de `ISound`.
3. **Positions en 2D seulement** (`x`, `y` en unités du monde, y vers le bas) : plus de `z` ni de `Vector3f`.
4. **Valeurs par défaut tirées de la largeur de la vue**, sans le zoom du joueur (taille virtuelle / PPU), car une unité vaut un pixel ou une tuile selon le jeu : portée = une largeur de vue, panoramique au plus fort à une demi-largeur d'écart horizontal. Chacune réglable par son.
5. **Pas d'effet Doppler** : `speed` et `setSpeed` retirés. S'il revient, le moteur le calcule dans la hauteur, ce qui garde juste la détection d'une voix coupée (`CUT_MARGIN`).
6. **Un écouteur par scène**, au centre de sa caméra 2D par défaut, oublié avec elle : aucune cible d'une scène finie n'est gardée. `engine().sound().getListener()` rend celui de la scène courante, selon la règle du propriétaire d'un son ; un son placé s'entend depuis l'écouteur de sa scène.
7. **`ICameraTarget2D` devient `ITarget2D`**, dans `utils/math/geometry` : le même objet sert à la caméra, à l'écouteur et aux sons.
8. **Un son peut suivre une cible**, lue à chaque tick ; `setPosition` arrête le suivi, `follow` remplace la position.
9. **Un saut de l'écouteur s'entend au tick suivant**, sans glissement : un jeu qui en veut un donne une cible qui glisse.
10. **Son placé avec `acrossScenes()`** : à la fin de sa scène, il garde son dernier volume de distance et son dernier panoramique, et lâche sa cible. Une boucle reste à arrêter par le jeu (compteur de fuites `sound.acrossScenes`).
11. **Courbe** : un rayon de plein volume (0 par défaut, remplace `referenceDistance`) et une interface `ISoundFalloff`, du bord du rayon (0) à la portée (1). Le moteur donne une courbe linéaire (défaut) et une quadratique. Le silence à la portée est imposé par le moteur, quelle que soit la courbe.
12. **Force globale du panoramique** dans le service, de 0 (tout au centre, accessibilité) à 1, **0,8 par défaut** : un son dans une seule oreille fatigue au casque. Le panoramique grandit avec l'écart horizontal, donc rien ne saute quand un son passe devant l'écouteur.
13. **Un seul point d'écoute** pour la distance et le panoramique.
14. **`playOnce` placé**, sans allocation ; hors de portée au lancement, ignoré.
15. **Fichier stéréo placé** : mixé en mono et placé par OpenAL Soft (`AL_SOURCE_SPATIALIZE_SOFT` à vrai pour un son placé, `AUTO` sinon). Sans l'extension : WARNING une fois par son, atténué mais pas placé.
16. **Démo** : zone `positional` de `Sound2D` refaite, et un dessin de debug de l'écouteur et des sons.

Les décisions 2, 3, 5, 7 et 11 cassent l'API, sans alias ni avertissement.

## Étapes
Un commit chacune. L'étape 1 peut être fusionnée seule ; les étapes 2 à 6 forment un tout.

### 1. `ITarget2D`
- Renommer `ICameraTarget2D` en `ITarget2D` et le déplacer dans `utils/math/geometry` ; Javadoc sans parler de la seule caméra (`drawPosition` = le point tel que la frame le montre, pour ce qui se dessine ; un son ne lit que `position`).
- Fichiers : `FollowCamera2DComponent` et ses deux tests, `EntitiesCamera`, `CratesCamera` (démo), `manual/en/guides/follow-camera.md` (liens `api:`), `camera-2d.md`, `limites.md`.
- Tests : `FollowCamera2DComponentTest`, `FollowCamera2DInterpolationTest`, `ApiStatusTest`, `PublicJavadocTest`.

### 2. Calcul de la place d'un son
- `ISoundFalloff` (publique, `@FunctionalInterface`) : `float volume(float distance)`, distance ramenée de 0 à 1 ; constantes `LINEAR` (`1 − d`) et `QUADRATIC` (`(1 − d)²`).
- Classe interne au package, sans état ni allocation, qui calcule :
  - volume de distance : 1 jusqu'au rayon de plein volume, courbe entre lui et la portée, 0 exact à la portée et au-delà ; un rayon supérieur ou égal à la portée = plein volume jusqu'à elle. Résultat de la courbe borné de 0 à 1, `NaN` = 0 ;
  - panoramique : écart horizontal / largeur, borné de −1 à 1, × force globale. La distance verticale ne joue que sur le volume.
- Tests (nouveau `SoundPlacementTest`) : bornes, continuité au rayon et à la portée, courbe du jeu qui rend `NaN` ou plus de 1, signe et symétrie du panoramique, force 0.

### 3. Son placé, écouteur par scène, nouveau contrat du périphérique
- `SoundSettings` : `position(x, y)`, `range(unités)`, `fullVolumeRadius(unités)`, `panWidth(unités)`, `falloff(ISoundFalloff)`, `isPlaced()`. Portée et largeur non données = tirées de la vue. Valeurs non finies, portée ou largeur ≤ 0, rayon < 0 : `IllegalArgumentException`, comme les réglages actuels. Retirés : `relative`, `speed`, `referenceDistance`, les `Vector3f`.
- `ISound` : `setPosition(x, y)` (place un son qui ne l'était pas), `isPlaced()`, `position(Vector2f out)`, les réglages ci-dessus, et pour l'inspection le volume de distance et le panoramique du dernier tick. `finalVolume()` comprend la distance (Javadoc à changer).
- `ISoundListener` : une classe du service, plus une interface du périphérique. `setPosition(x, y)`, `followCamera()` (retour au défaut), `position(Vector2f out)`. `OpenALSoundListener` et `SilentSoundListener` supprimés. Garder une interface publique, implémentation interne au package.
- `ISoundService` : `setPanStrength(float)` / `getPanStrength()` (0 à 1, `NaN` refusé). Il vaut pour tout le moteur (réglage du joueur).
- `ISoundDevice` : `setSpace` et `getListener` remplacés par `setPan(voix, placé, panoramique)`.
- `SoundService` :
  - un écouteur par propriétaire, créé à la première demande ou au premier son placé, retiré par `stopSoundsOf(propriétaire)` ;
  - à chaque tick, avant le partage des voix : écouteurs mis à jour (centre de `camera2D()` si la scène est lancée, sinon dernier point connu, l'origine au départ), puis place de chaque son ; `volumeOf` multiplie par le volume de distance ; `sendChanges` n'envoie le panoramique que s'il a changé ;
  - largeur de vue = `getViewWidth() × getZoomLevelX()` de la caméra de la scène ; sans caméra, taille virtuelle du projet / PPU (`EngineConfig`, vérifier ce que vaut une taille virtuelle non donnée) ;
  - la caméra d'un propriétaire est donnée par une fonction injectée dans le constructeur des tests, comme `currentOwner`. Pas d'exception attrapée à chaque tick : tester `Scene.isLaunched()`.
- `OpenALSoundDevice` : modèle de distance `AL_NONE` à l'ouverture ; source toujours relative, à `(p, 0, −√(1 − p²))` quand le son est placé, à l'origine sinon.
- Démo : retirer les `.relative()`, `toSoundSpace` et `SOUND_DEPTH` (le strict nécessaire pour compiler, la zone est refaite à l'étape 7).
- Tests : `SoundPlacementTest` complété ou nouveau `SoundListenerTest` sur `SoundBench` : son proche qui garde sa voix devant un lointain ; hors de portée = virtuel, revient à sa position en rentrant ; son non placé entendu partout ; deux propriétaires, deux écouteurs ; écouteur d'une scène finie oublié ; défaut tiré de la vue, zoom sans effet ; **aucune allocation par tick**. Mettre à jour `SoundSettingsTest`, `SoundVoicesTest`, `OpenALSound*Test`, `RecordingSoundDevice`.

### 4. Cibles suivies, `playOnce` placé, fin de scène
- `SoundSettings.follow(ITarget2D)`, `ISound.follow(ITarget2D)`, `ISoundListener.follow(ITarget2D)`. La cible est lue dès le lancement (pas un tick à l'origine), puis à chaque tick, pause du jeu comprise. Une position non finie rendue par une cible : dernière position gardée, WARNING une fois.
- `ISoundService.playOnce(SoundData, String, float, float x, float y)` : réglages par défaut, ignoré si le volume est nul au lancement ; la place est recalculée à chaque tick (l'écouteur bouge).
- `stopSoundsOf` : un son `acrossScenes` placé fige volume de distance et panoramique, lâche cible et écouteur. `setPosition`, `follow` ou `restart` ensuite le replacent dans la scène courante.
- Un enregistrement recyclé (`spares`) ne garde ni cible, ni courbe, ni écouteur.
- Tests (`SoundLifeTest`, `SoundListenerTest`) : cible suivie, `setPosition` qui l'arrête, saut d'écouteur au tick suivant, son figé, aucune référence gardée, `playOnce` placé sans allocation. Kit : `SceneSoundsGLTest`, écouteur au centre de la caméra d'une vraie scène et changement de scène.

### 5. Panoramique réel et fichiers stéréo dans OpenAL
- `setPan` règle `AL_SOURCE_SPATIALIZE_SOFT` : vrai pour un son placé, `AUTO` sinon. Sans l'extension : WARNING une fois par son stéréo placé (le nombre de canaux vient d'`AL_CHANNELS` du buffer).
- Mesure des niveaux gauche et droite par un périphérique `ALC_SOFT_loopback` (fabrique visible des tests seulement ; `alcRenderSamplesSOFT`), dans `OpenALSoundDeviceTest` ou un nouveau test :
  - centre = deux côtés égaux ; signe juste (un son à droite de l'écouteur s'entend à droite) ; croissance régulière ; à 0,8 l'autre oreille entend encore ; si ce n'est pas le cas, corriger la conversion du panoramique en position dans `OpenALSoundDevice` seulement ;
  - stéréo placé : bien mixé, et son niveau comparé au même son en mono. La spécification dit que le mixage n'est pas corrigé en volume : compenser dans le périphérique si l'écart se mesure.
- Extension absente sur la machine ou le CI : test ignoré avec sa raison (`Assumptions`), et vérification à l'oreille notée au bilan.

### 6. Commande `sounds` et dessin de debug
- `sounds` : par son, `placed`, position en 2D, distance, volume de distance, panoramique, portée ; l'écouteur de la scène (position, caméra ou cible ou point) et la force du panoramique. `relative` retiré.
- Dessin : `ISoundService.debugDraw(DebugDraw2D)`, éteint par défaut, allumé par `setDebugDrawEnabled` et `sounds draw on|off`, appelé par la scène comme `EntityWorld.debugDraw`. Il montre les sons de la scène courante : écouteur (croix), son (point, couleur différente s'il est virtuel), rayon de plein volume et portée (cercles), nom. Aucun coût éteint.
- Tests : `SoundsGenComTest`.
- Vérification : `python tools/scenario.py "scene Sound2D" wait-loaded "?sounds"`.

### 7. Démo
Voir « Démo ». Vérification en jeu avec `scenario.py` (prévenir l'utilisateur), puis `leakcheck Sound2D`.

### 8. Documents et vérifications finales
Documents ci-dessous, suite complète, `scenario.py`, `manual.py build` (guide de la caméra modifié), couverture (plancher relevé si des tests l'augmentent), section « Bilan ».

## Démo
Scène `Sound2D`, groupe existant : refaire la zone `positional`, sans nouvelle scène.
- Une petite carte vue de dessus dans le rectangle de la zone : quatre ou cinq émetteurs fixes en boucle (`chime` à des hauteurs différentes), un émetteur mobile qui suit une cible (`follow`), un écouteur que le joueur déplace.
- Une touche fait passer l'écouteur d'une cible à l'autre (personnage, émetteur mobile, centre de la caméra) ; une touche joue un `playOnce` placé sous la souris ; un curseur règle la force du panoramique ; le curseur de volume reste.
- Portées données en pixels de la zone, pour que des émetteurs sortent de portée ; dessin de debug allumé dans la zone (l'interface est fixe : vérifier que la caméra du monde et celle de l'écran coïncident, sinon placer les sons par la caméra du monde).
- Mettre à jour l'aide de la scène, son commentaire d'en-tête et la ligne de la zone dans `DemoScenes` (100 caractères au plus).
- Pas d'exemple du manuel ici : la page du son est écrite à l'objectif « Démo et manuel ».

## Documents à mettre à jour à la fin
- `docs/architecture/son.md` : place d'un son, écouteur par scène, nouveau contrat du périphérique, stéréo, dessin de debug (au présent) ; ligne de `index.md`.
- `docs/architecture/camera-2d.md`, `docs/limites.md` (« Cible écrite en lambda »), guide `follow-camera.md` : `ITarget2D`.
- `docs/architecture/demo.md` si la description des zones de `Sound2D` y figure.
- `docs/debug-tools.md` : `sounds` et `sounds draw`.
- `docs/decisions.md`, « Son » : volume et panoramique calculés par le moteur, son placé sur demande, écouteur par scène, valeurs tirées de la vue, force du panoramique.
- `docs/limites.md`, « Son » : les lignes de « Hors périmètre ».
- `docs/futur-discussion.md` ligne 5 : « son positionné » cite `ISoundListener`/`ISound`, à relire.
- `docs/tests.md` : `SoundPlacementTest`, `SoundListenerTest`, niveaux mesurés, tests complétés.
- `docs/current.md` : supprimer l'objectif « Son placé en 2D » ; dans « Sons des entités », le suivi d'une cible (`follow`) et le `playOnce` placé servent de base.
- Historia, `docs/notes-moteur.md`, « Son », marqué « (moteur, branche `feature/sound-placement-2d`) » : `ICameraTarget2D` renommé en `ITarget2D` (`RoomPlay`) ; écouteur sur le joueur par `getListener().follow(cible)` ; signature de la Pierre par `new SoundSettings(…).loop().follow(cible)` avec sa portée ; force du panoramique dans le menu Options ; `sounds draw on` pour régler les salles. `docs/manques-moteur.md` du jeu est vide : rien à y supprimer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Sons des entités, de Tiled et de Lua (`sound.playAt`) : objectif suivant de `current.md`.
- Grande carte à centaines d'émetteurs, coût mesuré, page du manuel : objectif « Démo et manuel » de `current.md`.
- À noter dans `limites.md` : son placé en 3D ; écran partagé (plusieurs écouteurs dans une scène) ; distance depuis le joueur et panoramique depuis la caméra ; effet Doppler ; rotation de la caméra ignorée par le panoramique.
- Déjà dans `limites.md` : son étouffé par les murs, réverbération.

## Questions restantes
Aucune. Si la mesure de l'étape 5 montre que 0,8 est mal choisi, le dire à l'utilisateur avant de changer la valeur.

## Modèles recommandés
- **Étapes 1 à 5** : Opus 5.6, effort `high` (contrat public durable, durée de vie des écouteurs, aucune allocation, OpenAL).
- **Étapes 6 à 8** : Sonnet 5.6, effort `medium` (commande, démo et documents sur des modèles existants).
- **Discussion B** : Opus 5.6, effort `high` (relire une API cassante et des durées de vie au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/son-place-2d.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/sound-placement-2d`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. Vérifications manuelles attendues, au casque, zone `positional` de `Sound2D` :
  - un émetteur à droite de l'écouteur s'entend à droite, sans vider l'autre oreille ;
  - aucun clic quand l'écouteur change de cible ou qu'un son entre dans sa portée et en sort ;
  - la force du panoramique à 0 met tout au centre.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/sound-placement-2d`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (2026-12-22)
**Fait** : les huit étapes, un commit chacune (plus un commit de réglage de la démo). Note pour Historia ajoutée dans son `docs/notes-moteur.md`, section « Son », non commitée (ce fichier avait déjà des changements en cours).

**Écarts au plan et raison**
- **Conversion du panoramique en position** (étape 5, prévue « si la mesure l'exige ») : en stéréo, OpenAL Soft étire l'angle des sources (× 1,5 en mono, × 3 pour un fichier stéréo mixé). Avec la position prévue, l'autre oreille était presque vide dès 0,8 et muette à 0,9. `OpenALSoundDevice.sendPlace` divise l'angle d'autant : l'écart entre les deux côtés est proportionnel au panoramique. **0,8 est gardé** : l'autre oreille est 16 dB plus bas (0,039 contre 0,239).
- **HRTF** (casque annoncé par le système) : pas d'étirement ; le périphérique le lit et place un fichier stéréo comme un mono.
- **Fichier stéréo placé** : deux fois plus fort que le même son en mono sans correction ; chaque côté compte pour moitié.
- **WARNING du fichier stéréo sans l'extension** : une fois par buffer, avec son numéro : le périphérique ne connaît pas le nom du son. OpenAL Soft livré avec LWJGL a l'extension.
- **Force du panoramique sur un son figé** (`acrossScenes` après sa scène) : elle compte encore, car c'est un réglage du joueur ; seuls son volume de distance et son écart sont figés.
- **Son `acrossScenes` non placé** : il lâche aussi sa scène à la fin de celle-ci (elle restait retenue jusqu'à la fin du son).
- **Ajouts à l'API** pour la commande et le dessin : `ISound.distance()`, `range()`, `fullVolumeRadius()` ; `ISoundListener.isOnCamera()`, `target()` ; `SoundSettings.x()`, `y()`, `target()`.
- **Taille virtuelle non donnée** (`EngineConfig.getVirtualSize()` = `null`) : largeur virtuelle de la fenêtre principale, ou 1280 sans fenêtre.
- **Zone de la démo** : le personnage se déplace aux touches de déplacement ; L change l'écouteur, N joue le son sous la souris. Les cercles de portée débordent sur la zone `voices`.

**Vérifié** (code du commit `a0dfc123`, les suivants ne touchent que les documents)
- Suite complète avec couverture (`coverage.py --check`) : 4 685 tests dont 24 ignorés (bancs, générateurs du manuel…), aucun échec ; couverture 91,27 % (plancher 90 %).
- En jeu (`scenario.py`) : `Sound2D` (`sounds`, les trois écouteurs, son sous la souris, dessin), `LuaPlatformer2D` (musique non placée entendue), `leakcheck Sound2D` sans fuite, aucun ERROR ni WARNING ; une capture de la zone regardée (avant de rapprocher deux carillons du personnage).
- Niveaux gauche et droite mesurés sur les échantillons d'OpenAL Soft (`OpenALSoundPanTest`), avec et sans HRTF.
- Analyse statique (`analyse.py`, avant ce même réglage) : rien de nouveau dans les fichiers du son ni dans la zone.
- `manual.py build` : construit sans erreur (guide de la caméra, liens `api:` vers `ITarget2D`).

**À vérifier à la main**, au casque, zone `positional` de `Sound2D` (rien n'a été écouté) :
- un émetteur à droite de l'écouteur s'entend à droite, sans vider l'autre oreille (déplacer le personnage autour d'un carré bleu) ;
- aucun clic quand l'écouteur change de cible (L) ou qu'un son entre dans sa portée et en sort (cercle vert ou gris) ;
- la force du panoramique à 0 (curseur de droite) met tout au centre.
