# Manettes par SDL3 : vibrations, modèle, capteurs, LED, pavé tactile

**Statut : validé.**

Décisions prises :
- Manettes réelles lues par SDL3 (`lwjgl-sdl`, LWJGL 3.4.x) derrière `IGamepadSource` ; GLFW garde fenêtres, GL, clavier, souris.
- GLFW gardé en repli (WARNING si SDL échoue, sans vibrations ni capteurs) ; option `-Dmightylib.gamepads=sdl|glfw|none`.
- Constantes de boutons et d'axes propres au moteur (`Gamepad`), boutons en plus de SDL compris (palettes, pavé tactile, `MISC`) ; plus de constante GLFW dans l'API des manettes (changement cassant assumé).
- Boutons de façade nommés par position (`BUTTON_SOUTH`, `EAST`, `WEST`, `NORTH`) ; `Gamepad.buttonLabel(bouton)` donne l'étiquette vraie du modèle.
- Vibrations = effets combinés gérés par le moteur : plusieurs à la fois, maximum par moteur de vibration, poignée par effet, `stopRumble()` ; intensité constante + fondu de fin facultatif ; durées en temps du moteur.
- Coupure automatique au focus perdu, à la déconnexion, à l'arrêt ; `pauseRumble()`/`resumeRumble()` pour la pause du jeu.
- Facteur global `GamepadManager.setRumbleScale(0..1)`, non sauvegardé par le moteur, aussi valeur réglable `tweak` (debug).
- Vibrations des gâchettes, modèle de la manette, LED de joueur suivant le joueur du moteur, gyroscope, accéléromètre, LED de couleur, pavé tactile : dans ce point.
- Gyroscope : vitesse la plus récente (rad/s) et angle du tick (somme de tous les échantillons) ; accéléromètre : dernier échantillon (m/s²) ; liaison simple `AxisGamepadGyro`.
- Capteurs éteints par défaut, allumés à la demande (manager pour toutes les manettes, ou une manette).
- Deux moteurs d'un processus sur une même manette : le dernier qui écrit gagne (vibrations, LED), comme les mappings.
- Une seule branche, une PR.

## Pour démarrer
- Lire : `docs/architecture.md`, « Entrées » (Manettes), « Plateforme GLFW », « Moteur et vue courante » (`GlfwProcess`, ressources du processus, activation) ; `docs/debug-tools.md`, commande `gamepad` et valeurs réglables ; `docs/manuel.md` ; `licence.md`.
- Branche de sujet : `feature/gamepads-sdl3`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur. Les vibrations, le gyroscope et les étiquettes demandent une vraie manette : demander à l'utilisateur de brancher la bonne et de dire ce qu'il ressent ou voit. Manettes de l'utilisateur : Xbox One/Series (vibrations, gâchettes), Switch Pro et Joy-Con (gyroscope, LED de joueur, étiquettes inversées), 8BitDo (gyroscope, selon son mode), PS3 (LED de joueur ; sous Windows, SDL ne la lit par HIDAPI qu'avec un pilote compatible). Ni LED de couleur ni pavé tactile chez l'utilisateur (PS4/PS5) : vérifiés par les tests seulement.

## Contexte : ce qui existe
- `mightylib/src/main/java/io/github/mightycode/mightylib/inputs/IGamepadSource.java` (package-private) : présence, nom, GUID, `read(id, boutons, axes)`, `addMappings`, rappel des connexions, `free`. Seule version : `GlfwGamepadSource` (`glfwGetGamepadState`). Fausse source des tests : `mightylib/src/test/.../inputs/FakeGamepadSource.java` (`GamepadManagerTest`, `AxisTest`, `ActionValueTest`, `InputFocusTest`).
- `GamepadManager` (créé par `main/ContextManager`, `new GamepadManager()`) : emplacements 0–15 = numéros de joystick GLFW (`REAL_SLOTS = GLFW_JOYSTICK_LAST + 1`), 16+ = 8 virtuelles ; connexions mises en file par le rappel, appliquées au début du tick (`updateInputs`) ; joueurs (plus petit libre, repris à la reconnexion : aujourd'hui porté par l'objet `Gamepad` de l'emplacement) ; `addMappings`.
- `Gamepad` : `BUTTONS = GLFW_GAMEPAD_BUTTON_LAST + 1`, `AXES = GLFW_GAMEPAD_AXIS_LAST + 1`, noms (`buttonName`, `parseButton`, `axisName`, `parseAxis`), zones mortes, gâchettes reçues de -1 à 1 (convention GLFW, convertie dans `update`), simulation (`InputSimulation`).
- `main/GamepadConnections` : rappel GLFW unique du processus, un abonné par moteur, appelé sous l'activation de chaque moteur (`Engine.RunActivated`) ; possédé par `main/GlfwProcess`. Modèle à reprendre pour les événements de SDL.
- `inputs/RealDevices` : périphériques réels ignorés (kit de test) ; `GlfwGamepadSource` le lit.
- Constantes GLFW des manettes utilisées par : `Gamepad`, `GamepadManager`, `inputs/inputType/AxisBinding`, `AxisGamepad`, `InputGamepadAxis`, `InputGamepadButton` ; tests ci-dessus ; démo `main/DemoPlugin`, `scenes/GamepadScene` ; commande `utils/enginecommand/internal/GamepadGenCom` (niveau `DEV`). Hors dépôt : Historia `src/main/java/io/github/mightycode/historia/HistoriaPlugin.java`, `src/test/.../RoomSceneTest.java`.
- Mappings : `gamecontrollerdb.txt` de la source du moteur (SDL_GameControllerDB, commit noté dans `licence.md`), remplaçable par une source plus haute (`ContextManager.ReadMappings`). Même format pour SDL (`SDL_AddGamepadMapping`).
- Option sur le modèle de `-Dmightylib.sound` : `EngineConfig.SOUND_PROPERTY`, `SoundOptionTest`.
- Valeurs réglables : `tweaks/` (`Tweaks.floatValue("espace:nom", défaut)`, bornes par `range`).
- LWJGL 3.3.6 (`bom/pom.xml`, `lwjgl.version`) ; natives par profil dans `base-parent/pom.xml` (`lwjgl.natives`), dépendances natives dans `mightylib/pom.xml` ; modules requis dans `mightylib/src/main/java/module-info.java` (`requires transitive org.lwjgl.glfw`).
- SDL3 : `SDL_Init(SDL_INIT_GAMEPAD)` (événements compris) ; `SDL_RumbleGamepad(g, faible, fort, ms)` et `SDL_RumbleGamepadTriggers` (Uint16, chaque appel remplace le précédent, la durée coupe d'elle-même) ; propriétés `SDL_PROP_GAMEPAD_CAP_RUMBLE_BOOLEAN`, `..._TRIGGER_RUMBLE_BOOLEAN`, `..._RGB_LED_BOOLEAN`, `..._PLAYER_LED_BOOLEAN` ; `SDL_GetGamepadType`, `SDL_GetGamepadButtonLabel` ; `SDL_SetGamepadPlayerIndex` ; `SDL_SetGamepadSensorEnabled`, `SDL_GetGamepadSensorData`, événements `SDL_EVENT_GAMEPAD_SENSOR_UPDATE` (horodatés) ; `SDL_SetGamepadLED` ; `SDL_GetNumGamepadTouchpads`, `SDL_GetGamepadTouchpadFinger` ; hints `SDL_HINT_JOYSTICK_ALLOW_BACKGROUND_EVENTS`, `SDL_HINT_NO_SIGNAL_HANDLERS`. Références : https://wiki.libsdl.org/SDL3/CategoryGamepad. Godot 4.5 lit ses manettes par SDL3 sur ordinateur.

## Décisions
- **Partage du travail** : SDL ne sert qu'aux manettes, initialisé sans vidéo, sur le thread de la boucle (celui de GLFW). Un `SdlProcess` (package `main`, à côté de `GlfwProcess`) : acquis par le premier moteur à fenêtres dont les manettes sont en SDL, rendu par le dernier (`SDL_Quit`) ; autre thread refusé comme GLFW. Avant `SDL_Init` : `SDL_HINT_NO_SIGNAL_HANDLERS=1` (sinon SDL prend SIGINT/SIGTERM et les crochets d'arrêt de la JVM ne tournent plus), `SDL_HINT_JOYSTICK_ALLOW_BACKGROUND_EVENTS=1` (la fenêtre au focus est celle de GLFW, pas de SDL). Journal de SDL renvoyé vers `Logger` (`SDL_SetLogOutputFunction`, catégorie `input`).
- **Événements** : le processus vide la file de SDL (`SDL_PumpEvents` + `SDL_PeepEvents` sur les plages manettes/joysticks) quand un moteur met ses manettes à jour, et donne chaque événement (connexion, déconnexion, échantillon de capteur) à la source de chaque moteur abonné, sous son activation (modèle de `GamepadConnections`). Les autres événements sont jetés.
- **Emplacements** : identifiants d'instance de SDL → emplacements 0–15 du moteur (`GamepadManager.REAL_SLOTS = 16`, constante du moteur). Une manette qui revient reprend l'emplacement de sa dernière connexion (même GUID, et même numéro de série si SDL en donne un) s'il est libre, sinon le premier libre : le joueur est gardé comme aujourd'hui. Logique dans une classe sans SDL, testée seule.
- **Contrat de `IGamepadSource`** : valeurs déjà au format du moteur (boutons dans l'ordre des constantes du moteur, sticks -1..1 y vers le bas, gâchettes 0..1) ; chaque source traduit. Capacités par emplacement (vibrations, gâchettes, LED de couleur, LED de joueur, capteurs, nombre de pavés) ; GLFW répond « non » à tout.
- **Constantes** : `Gamepad.BUTTON_SOUTH, EAST, WEST, NORTH, BACK, GUIDE, START, LEFT_STICK, RIGHT_STICK, LEFT_SHOULDER, RIGHT_SHOULDER, DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT, MISC_1, RIGHT_PADDLE_1, LEFT_PADDLE_1, RIGHT_PADDLE_2, LEFT_PADDLE_2, TOUCHPAD, MISC_2…MISC_6` (`int`, ordre de SDL3 pour une traduction directe, ce que dit un commentaire `//` et non la Javadoc), `BUTTONS` ; `AXIS_LEFT_X, LEFT_Y, RIGHT_X, RIGHT_Y, LEFT_TRIGGER, RIGHT_TRIGGER`, `AXES`. Noms des commandes et de `parseButton` : `SOUTH`, `DPAD_UP`, `LEFT_PADDLE_1`, `TOUCHPAD`, `MISC_1`… (plus de `A`/`B`).
- **Modèle** : `EGamepadType` (`UNKNOWN`, `STANDARD`, `XBOX_360`, `XBOX_ONE`, `PS3`, `PS4`, `PS5`, `SWITCH_PRO`, `JOYCON_LEFT`, `JOYCON_RIGHT`, `JOYCON_PAIR`, `VIRTUAL`) ; `EGamepadButtonLabel` (`UNKNOWN`, `A`, `B`, `X`, `Y`, `CROSS`, `CIRCLE`, `SQUARE`, `TRIANGLE`) par `buttonLabel(bouton)` (repli GLFW et virtuelles : disposition Xbox, sauf type virtuel donné). Le type d'une virtuelle se choisit (`connectVirtual(EGamepadType)`, `gamepad connect --type`).
- **LED de joueur** : `SDL_SetGamepadPlayerIndex` suit le joueur du moteur à chaque `assignPlayer`/`unassignPlayer` et à la connexion (`-1` sans joueur).
- **Vibrations** :
  - `Gamepad.rumble(faible, fort, secondes)` et `rumble(faible, fort, secondes, fondu)` (0..1, fondu linéaire sur les `fondu` dernières secondes) rendent une poignée `int` (0 = refusé) ; `rumbleTriggers(gauche, droite, secondes[, fondu])` ; `stopRumble(poignée)`, `stopRumble()` ; `canRumble()`, `canRumbleTriggers()`. Commodités par joueur dans `GamepadManager` (`rumble(joueur, …)`, `ANY_PLAYER` = toutes les manettes des joueurs).
  - Effets dans un tableau fixe par manette (16) : aucune allocation par effet ni par tick ; tableau plein = l'effet qui finit le plus tôt est remplacé (une ligne `Debug`).
  - À chaque tick (`GamepadManager.updateInputs`) : effets avancés de la durée du tick du moteur, maximum par moteur de vibration (faible, fort, gâchette gauche, gâchette droite), × facteur global, borné à 1 ; envoyé à la source seulement s'il change, ou toutes les 0,5 s. Envoi avec une durée SDL courte (≈ 0,5 s + un tick) : si la boucle se fige, la vibration s'arrête d'elle-même.
  - Sortie forcée à 0 (effets gardés, temps qui continue) quand aucune fenêtre du moteur n'a le focus ; `pauseRumble()` : sortie à 0 et temps des effets arrêté, `resumeRumble()` reprend ; déconnexion : effets vidés ; arrêt du moteur et `unload` : 0 envoyé.
  - `setRumbleScale(0..1)` (hors bornes refusé) ; valeur réglable `mightylib:gamepads.rumble_scale` (debug), qui la règle.
  - Sortie calculée lisible (`getRumbleOutput()` : quatre valeurs dans un objet réutilisé ou quatre getters) pour les tests, la commande et les virtuelles.
- **Capteurs** : `EGamepadSensor` (`GYRO`, `ACCEL`) ; `hasSensor`, `setSensorsEnabled(bool)` par manette, `GamepadManager.setSensorsEnabled(bool)` pour les présentes et les futures. `getGyro(Vector3f)` rad/s (dernier échantillon), `getGyroDelta(Vector3f)` radians tournés pendant le tick (somme vitesse × intervalle sur tous les échantillons horodatés reçus depuis le tick précédent), `getAccel(Vector3f)` m/s² ; repère de SDL (x tangage, y lacet, z roulis), écrit dans la Javadoc. Simulation : `simulateGyro(x, y, z, ticks)`, `simulateAccel(...)`.
- **`AxisGamepadGyro(EGyroAxis.YAW|PITCH|ROLL, échelle[, joueur])`** : valeur = angle du tick × échelle, sans dérive compensée ni lissage ; utilisable dans les axes du registre comme `AxisMouse`.
- **LED de couleur** : `hasLight()`, `setLightColor(r, g, b)` (0..1), gardée et renvoyée à la reconnexion ; virtuelles : couleur lisible.
- **Pavé tactile** : `touchpads()`, `touchpadFingers(pavé)`, `getTouchpadFinger(pavé, doigt, Vector3f)` → posé ou non, x, y 0..1 depuis le haut à gauche, pression en z ; clic du pavé = `BUTTON_TOUCHPAD`. Simulation : `simulateTouch(pavé, doigt, x, y, ticks)`.
- **Option** `EngineConfig.GAMEPADS_PROPERTY = "mightylib.gamepads"` (`sdl` par défaut, `glfw`, `none` = aucune manette réelle, virtuelles gardées) et réglage par la configuration, sur le modèle du son. SDL qui ne démarre pas (natives absentes, `SDL_Init` en échec) : WARNING et GLFW.
- **Kit de test et moteur sans fenêtre** : périphériques réels ignorés = SDL jamais initialisé (aucune bibliothèque native de SDL chargée dans les tests).
- **Commande `gamepad`** : `list` donne la source (`sdl`/`glfw`/`none`), le type, les capacités, la sortie des vibrations, l'état des capteurs ; `gamepad <id> rumble <faible> <fort> <secondes> [--fade <s>]`, `rumble stop`, `gamepad <id> triggers <g> <d> <secondes> [--fade <s>]`, `gamepad rumble scale <v>`, `gamepad rumble pause|resume`, `gamepad <id> sensors on|off`, `gamepad <id> gyro <x> <y> <z> [ticks]`, `accel …`, `gamepad <id> led <r> <g> <b>`, `gamepad <id> touch <pavé> <doigt> <x> <y> [ticks]`, `gamepad connect [--type <type>]`. Niveau `DEV` comme aujourd'hui, `data` JSON.

## Étapes
Une branche, un commit par étape ; les étapes 1 à 3 laissent le comportement visible identique.

1. **Montée de LWJGL et essai décisif de SDL.** `bom/pom.xml` : dernière 3.4.x ; `mightylib/pom.xml` : `lwjgl-sdl` et ses natives ; `module-info.java` : `requires org.lwjgl.sdl` ; `licence.md` (SDL3 zlib, version de LWJGL, taille des natives). Relire les changements de GLFW 3.4 → 3.5.1 qui nous touchent (`WindowPlatform.LibdecorHint`, `KeyNames`, nombre de boutons de souris) ; tous les tests (`ReferenceImagesGLTest` compris), `package`, `python tools/manual.py getting-started`. **Essai** (script non versionné dans `tools/scripts/`, ou code jeté avant le commit) : démo lancée, `SDL_Init(SDL_INIT_GAMEPAD)` sans vidéo à côté de GLFW sous Windows ; critères : connexion vue, état lu pendant que la fenêtre GLFW a le focus, vibration ressentie sur la Xbox, clavier et souris de GLFW intacts, `SDL_Quit` puis `glfwTerminate` propres, Ctrl+C dans le terminal qui laisse tourner les crochets d'arrêt. **Un critère qui échoue : s'arrêter et discuter avec l'utilisateur.** Commit : la montée seule.
2. **Constantes du moteur.** `Gamepad` (constantes, noms, `BUTTONS`/`AXES`, gâchettes reçues 0..1), `GamepadManager.REAL_SLOTS = 16`, `GlfwGamepadSource` qui traduit l'ordre de GLFW (table testée sans GLFW : chaque bouton GLFW donne le bouton du moteur de même position), `inputType/*`, `GamepadGenCom`, tests, `DemoPlugin`, `GamepadScene`, exemples du manuel s'ils en ont. Aucune constante `GLFW_GAMEPAD_*` hors de `GlfwGamepadSource` (grep). Tests existants verts ; `scenario.py "scene GamepadScene" "gamepad connect" "gamepad 16 button SOUTH" "?gamepad list"`.
3. **Source SDL et repli.** `main/SdlProcess` (acquisition, hints, journal, file d'événements distribuée), `inputs/SdlGamepadSource` (emplacements, lecture d'état traduite, mappings, nom et GUID, non-manettes connectées sans mapping), classe sans SDL des emplacements, option `mightylib.gamepads` et repli GLFW (WARNING), source `none`. Tests : emplacements (`GamepadSlotsTest` : premier libre, retour à son emplacement, emplacement pris, seize pleins), option (`GamepadsOptionTest`, sur le modèle de `SoundOptionTest`), distribution des événements à deux moteurs avec un faux crochet (sur le modèle des tests de `GamepadConnections`), kit sans SDL (`RealDevicesKitTest` : `SdlProcess` jamais acquis). Vérif à la main avec l'utilisateur : `GamepadScene` avec la Xbox, la Switch Pro, la 8BitDo et la PS3 (boutons et axes comme avant, branchement/débranchement, joueur gardé), puis `-Dmightylib.gamepads=glfw`.
4. **Modèle, étiquettes, LED de joueur.** `EGamepadType`, `EGamepadButtonLabel`, `Gamepad.getType()`, `buttonLabel`, virtuelles typées, `SDL_SetGamepadPlayerIndex` suivant les joueurs, `gamepad list` et `connect --type`. Tests sans SDL : étiquettes des virtuelles par type (Switch : `EAST` = `A`), indice de joueur envoyé à la source à chaque changement (fausse source). Vérif à la main : type et étiquettes de chaque manette, LED de joueur sur Switch Pro et PS3 (deux manettes : joueurs 1 et 2).
5. **Vibrations.** Effets, combinaison, fondu, facteur, pause, focus, déconnexion, arrêt, envoi à la source (`IGamepadSource.rumble`, `rumbleTriggers`), commodités par joueur, valeur réglable, commandes. Tests (`GamepadRumbleTest`, fausse source et virtuelles, temps manuel du kit ou ticks du manager) : maximum de deux effets, fin à sa durée au tick près, fondu linéaire, poignée arrêtée seule, `stopRumble()`, tableau plein, facteur 0 et 0,5, hors bornes refusé, pause qui gèle le temps, focus perdu = 0 puis reprise, déconnexion qui vide, envoi seulement au changement et renvoi périodique, 0 envoyé à `unload`, aucune allocation par tick ni par `rumble` ; `TweaksTest`/`TweakGenComTest` si besoin pour la valeur réglable ; commande (`GamepadGenComTest` s'il existe, sinon le créer). Vérif à la main : `gamepad 0 rumble 0.3 1 1 --fade 0.5`, `gamepad 0 triggers 1 0 0.5` (Xbox), Switch Pro, focus perdu (Alt+Tab pendant une longue vibration), `tweak` du facteur.
6. **Capteurs et `AxisGamepadGyro`.** Activation (manette et manager, manettes futures), échantillons horodatés sommés, accéléromètre, simulation, liaison d'axe, commandes. Tests : angle du tick = somme de trois échantillons d'intervalles différents, aucun échantillon = 0, capteur éteint = 0 et rien demandé à la source, activation globale appliquée à une manette branchée après, `AxisGamepadGyro` (échelle, signe, joueur), simulation par la commande, aucune allocation par échantillon. Vérif à la main : Switch Pro et 8BitDo, viseur de la scène de démo.
7. **LED de couleur et pavé tactile.** API, simulation, commandes, couleur renvoyée à la reconnexion. Tests : couleur gardée et renvoyée (fausse source), doigts simulés, bornes. Pas de vérif à la main possible (pas de PS4/PS5) : le dire dans le Bilan.
8. **Démo et manuel.** Scène `GamepadFeatures2D` (voir Démo) dans `DemoScenes` avec sa description ; test de la scène sans GL avec une virtuelle (`GamepadFeatures2DTest` : appui = vibration demandée, gyroscope simulé = viseur déplacé). Page du manuel anglaise « Gamepads » (lecture, joueurs, étiquettes, vibrations, capteurs, réglage du joueur), exemples dans `manual/examples` avec leurs tests, liens `[[api:…]]` (`docs/manuel.md`) ; `python tools/manual.py build`, `python -m unittest discover -s tools/tests`.
9. **Documents** (liste ci-dessous) et notes pour Historia.

## Démo
- Nouvelle scène `GamepadFeatures2D` (interface fixe : exception à la caméra pilotée, comme `GUIWidgetsScene`, à dire dans sa description et son aide) : par manette connectée, type, source, capacités, boutons tenus affichés par leur étiquette ; touches de la manette qui lancent des préréglages de vibration (coup bref, explosion avec fondu, ronronnement continu + impact pour montrer la combinaison, gâchettes) ; facteur affiché ; capteurs allumés par un bouton, viseur déplacé par `AxisGamepadGyro`, vecteur de l'accéléromètre ; cycle de couleurs de la LED ; doigts du pavé dessinés. `GamepadScene` reste inchangée (hors migration des constantes).

## Documents à mettre à jour à la fin
- `architecture.md` : Manettes (SDL3 et repli, `SdlProcess`, emplacements, constantes, étiquettes, vibrations, capteurs, LED, pavé, option) ; ressources du processus (`SdlProcess` à côté de `GlfwProcess`) ; version de LWJGL si citée.
- `debug-tools.md` : commande `gamepad` (nouvelles branches), option `-Dmightylib.gamepads`, valeur réglable du facteur.
- `decisions.md` : SDL pour les manettes, GLFW pour les fenêtres (et pourquoi pas XInput direct) ; boutons nommés par position.
- `later.md` (Entrées → Manettes) : retirer « Vibrations, gyroscope » ; « Icônes de boutons » réduite aux images (le type et l'étiquette existent) ; « Mappings par moteur » : SDL aussi du processus ; ajouter : courbes de vibration en ressource, gâchettes adaptatives de la DualSense (`SDL_SendGamepadEffect`), gyroscope avancé (espace du joueur, lissage, calibrage, dérive), facteur par joueur, sauvegarde du facteur (avec « Options et menus »), combinaison des vibrations de plusieurs moteurs, retour de force des volants (`SDL_Haptic`), exposition au Lua (avec le point Lua).
- `licence.md` (étape 1), `CLAUDE.md` (version de LWJGL en tête, tests couverts : emplacements, option, vibrations, capteurs, LED, pavé, étiquettes, scène et page du manuel).
- `current.md` : y ranger la ligne « Levier et porte écrits en Lua » de la boîte d'Historia (point Lua en cours), puis la supprimer de `C:\Autres\Projet\historia-vision-stone\docs\manques-moteur.md`.
- Historia : dans son `docs/later.md` (section des entrées) ou `docs/current.md`, marqué « (moteur, branche `feature/gamepads-sdl3`) » : migrer `GLFW_GAMEPAD_*` de `HistoriaPlugin.java` et `RoomSceneTest.java` vers les constantes de `Gamepad` après `python tools/install.py` (le jeu ne compile plus sans), et ce qu'il peut utiliser (vibrations, étiquettes pour ses icônes, facteur dans ses options).
- Supprimer ce plan (à la fusion, par `/pr-ml`).

## Hors périmètre
- Courbes de vibration décrites en ressource (à la Unreal), gâchettes adaptatives DualSense, retour de force `SDL_Haptic`, gyroscope avancé, facteur par joueur et sa sauvegarde, combinaison entre moteurs, mappings par moteur, exposition au Lua, images des boutons, mobiles et web : `later.md` (Entrées → Manettes), notés à l'étape 9.

## Questions restantes
- Aucune. Si l'essai de l'étape 1 échoue, s'arrêter et rediscuter (repli possible : XInput direct par libffi sous Windows, moins complet).

## Modèles recommandés
- Discussion A, étapes 1 à 3 (plateforme, process SDL, emplacements, constantes) : Claude Opus 5.5, effort `high` (intégration native délicate, modèle durable).
- Étapes 4 à 7 (API des vibrations, capteurs, LED, pavé) : Claude Opus 5.5, effort `high` (API publique et logique de temps).
- Étapes 8 et 9 (démo, manuel, docs) : Claude Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/manettes-sdl3.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/gamepads-sdl3`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`GamepadScene` et `GamepadFeatures2D` avec la Xbox, la Switch Pro, la 8BitDo et la PS3 : boutons, étiquettes, LED de joueur, vibrations et gâchettes, focus perdu, facteur par `tweak`, gyroscope ; `-Dmightylib.gamepads=glfw` et `none` ; LED de couleur et pavé non vérifiables sans PS4/PS5). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/gamepads-sdl3`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan

### Fait
- Étapes 1 à 9 dans l'ordre, un commit chacune (plus un commit pour le pilote RawInput) : LWJGL 3.4.3 (GLFW 3.5.1, SDL 3.4) et `lwjgl-sdl` ; constantes du moteur ; `SdlProcess` et `SdlGamepadSource` avec repli GLFW et option `mightylib.gamepads` ; modèle, étiquettes, LED de joueur ; vibrations ; capteurs et `AxisGamepadGyro` ; LED de couleur et pavés ; scène `GamepadFeatures2D` et guide « Gamepads » ; documents.

### Écarts au plan, et pourquoi
- **Pilote RawInput de SDL activé** (`SDL_HINT_JOYSTICK_RAWINPUT=1`, commit à part) : par défaut SDL lit les manettes Xbox par XInput, qui n'a pas les moteurs des gâchettes (`triggerRumble` faux, commandes refusées) ; avec RawInput la Xbox One les annonce et l'utilisateur les a senties. La variable d'environnement `SDL_JOYSTICK_RAWINPUT=0` passe avant. Décision ajoutée à `decisions.md`.
- **Essai de l'étape 1 par un programme jetable** (`tools/scripts/SdlTrial.java`, non versionné) plutôt que dans la démo : même critères, fenêtre GLFW + SDL sans vidéo sur un thread.
- **Test d'allocation des vibrations limité à leur partie du tick** (`updateRumble`) : le reste du tick alloue déjà (≈ 128 o par manette, `InputSimulation`), défaut antérieur noté dans `later.md` (bugs relevés), non corrigé.
- **Échantillons des capteurs donnés sans activation du moteur** : `Engine.activate()` alloue ; la source ne fait que les ranger. Les événements de SDL sont lus par adresse (aucune vue de structure allouée).
- **Sortie des vibrations à 0 sans fenêtre au focus** : une fenêtre de `scenario.py` ouverte derrière une autre lit 0 (attendu, écrit dans `debug-tools.md`).
- `parseButton` refuse aussi les noms PlayStation (`CROSS`…) : une étiquette n'est pas un nom de position.
- Test instable relevé en passant : `ArcadeWorldsTest.unregisteredWorldLeavesTheListAndItsName` (une fois dans la suite complète), noté dans `later.md`.

### Vérifié, et comment
- Tous les tests (GL compris), `package`, `python tools/manual.py getting-started` et `build`, `python -m unittest discover -s tools/tests`.
- Essai SDL à côté de GLFW (Windows) : connexions (8BitDo en XInput, Xbox One, PS3 vue « PS3 Controller »), lecture avec et sans focus, vibrations, clavier et souris GLFW intacts, `SDL_Quit` puis `glfwTerminate`, Ctrl+C qui laisse tourner le crochet d'arrêt.
- `scenario.py` : sources `sdl`, `glfw`, `none` ; virtuelles typées (PS5 : étiquettes PlayStation, LED, doigt, gyroscope) ; toutes les commandes ; `leakcheck GamepadFeatures2D` sans fuite.
- À la main par l'utilisateur : `GamepadScene` avec la Xbox et la 8BitDo (boutons, axes, rebranchement : emplacement et joueur gardés) ; séquence chronométrée sur la Xbox One (fondu, ronronnement + chocs, gâchettes gauche puis droite, coupure à l'Alt+Tab et reprise, facteur 0,3, pause) : tout ressenti.

### À vérifier à la main par l'utilisateur
- `GamepadFeatures2D` avec la Xbox, la Switch Pro, la 8BitDo (en mode Switch, appairage Bluetooth raté pendant l'essai) et la PS3 : étiquettes affichées (Switch : `EAST` = A), LED de joueur sur Switch Pro et PS3 (deux manettes : joueurs 1 et 2), préréglages de vibration, START puis gyroscope qui déplace le viseur (sens : tourner à gauche = viseur à gauche), `tweak` du facteur.
- Lecture **sans focus** avec RawInput : tenir A pendant un Alt+Tab, `gamepad list` doit le montrer.
- PS3 sous Windows : sans DsHidMini (pilote HID de Windows chez l'utilisateur), SDL la voit mais ne lit rien, même avec `SDL_JOYSTICK_HIDAPI_PS3=1` ; avec DsHidMini, boutons et LED de joueur.
- `-Dmightylib.gamepads=glfw` (boutons et axes, `gamepad list` : `glfw`, aucune vibration) et `none`.
- LED de couleur et pavé tactile : non vérifiables sans PS4/PS5 (vérifiés par les tests et une virtuelle).
