# Plan — GLFW partagé, son et réglages (plusieurs moteurs à fenêtres sur un thread)

**Statut : validé.** Objectif de `docs/current.md`, « État par moteur », première ligne (« GLFW partagé, son et réglages »).

Décisions prises :
1. **Boucle commune** du processus sur le thread GLFW : elle fait avancer chaque moteur à son propre TPS/FPS. `MainLoop.run(config)` reste ; `MainLoop.launch(config)`, appelé sur le thread de la boucle, ajoute un moteur au tour suivant et rend un `CompletableFuture<Integer>` de son code de sortie.
2. **Fin de la boucle avec le dernier moteur** ; `run` rend le code de sortie de son propre moteur. Un moteur qui veut arrêter les autres (éditeur) le fait lui-même (`onShutdown`).
3. **Une exception non attrapée dans un moteur n'arrête que lui** : ERROR du canal, `ListError.UNCAUGHT_EXCEPTION` dans son futur, les autres continuent.
4. **GLFW du processus** : initialisé par le premier moteur à fenêtres, terminé par le dernier ; le thread du premier `glfwInit` est le thread GLFW. Un moteur à fenêtres démarré sur un autre thread est refusé avec un message clair (règle de GLFW).
5. **Un seul rappel d'erreur GLFW pour le processus**, posé au premier `glfwInit` et libéré après le dernier `glfwTerminate`. Une erreur va au moteur lié au thread (`Engine.currentOrNull()`), sinon c'est une entrée sans moteur. L'objectif « Journal » fera porter ce moteur à l'entrée.
6. **La plateforme GLFW reste un réglage du processus** (`-Dmightylib.glfw.platform`, lu au premier `glfwInit`, `WindowPlatform`) : rien à refuser.
7. **Chaque rappel de fenêtre lie le moteur de sa fenêtre** (clavier, souris, molette, texte, taille, rafraîchissement/`redrawWindow`, fermeture), au lieu du moteur qui a appelé `glfwPollEvents`.
8. **Manettes** : un seul rappel de connexion du processus, qui appelle le rappel de chaque moteur sous la liaison de ce moteur. Les mappings (`glfwUpdateGamepadMappings`) restent du processus : GLFW les ajoute, et le dernier qui écrit une même GUID gagne (documenté).
9. **Réglages par moteur** : le mode (`MainLoop.getMode()`/`isDebug()` supprimés : `engine.config().getMode()`, ou le moteur lié, `RELEASE` sans moteur), les fenêtres cachées (`Window.hiddenWindows`) et les périphériques réels ignorés (`RealDevices.ignored`) deviennent des réglages du moteur, posés par le kit. Changement cassant, sans alias.
10. **Son : un périphérique et un contexte OpenAL par moteur**, rendus courants pour le thread (`ALC_EXT_thread_local_context`, `alcSetThreadContext`) quand le moteur est activé. Jamais `alcMakeContextCurrent` quand l'extension existe. Sans elle : le premier moteur garde le contexte global, et les suivants prennent le repli muet avec un WARNING.
11. **Le port de debug** d'un moteur déjà pris : WARNING, ce moteur démarre sans serveur. **L'entrée standard** est lue par le premier moteur qui la demande ; les autres s'en passent, avec une ligne INFO.
12. **Un dossier du joueur déjà utilisé** par un moteur en cours : WARNING (écritures non ordonnées entre moteurs), le moteur démarre quand même.
13. **Pas de moteur sans fenêtre dans la boucle commune** pour l'instant : renvoyé au point « réseau et serveur dédié » de `later.md`. L'acceptation serveur + client passe par le kit.
14. **La scène de démo `TwoEnginesScene`** (deux moteurs à fenêtres sur un thread) fait partie de cet objectif. Elle sort de la ligne « Acceptation » de `current.md`.

## Pour démarrer
- Lire `docs/architecture.md` : « Démarrage », « Boucle (`MainLoop.run`) », « Kit de test » (puce « Un moteur par JVM »), « Threads », « Moteur et vue courante », « Contextes et fenêtres » (« Plateforme GLFW »), « Entrées », « Services » (son).
- Lire `docs/decisions.md` : « `Engine` unique par processus… », « Un moteur de test par JVM… ».
- Lire `docs/debug-tools.md` : Commandes, serveur de debug.
- Branche de sujet depuis `dev` : `feature/glfw-partage`.
- Compiler et tester avec les commandes de `CLAUDE.md` (Windows : Maven d'IntelliJ) ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Déjà par moteur** : file du thread principal (`engine.mainThread()`), workers (`engine.workers()`), état GL (groupe de partage, contexte courant par thread), temps, compteurs, textes dessinés. `EngineProcess` (package-private, `main/`) compte les moteurs, porte le pool des workers et le gestionnaire d'exceptions par défaut. `TwoEnginesHeadlessTest` : deux moteurs sans fenêtre en parallèle sur deux threads.
- **GLFW** : `Engine.loadLibraries` (≈ l. 387) pose `glfwSetErrorCallback(GLFWErrors.callback())`, `WindowPlatform.applyInitHint()`, `glfwInit`, `WindowPlatform.readPlatform()`. `Engine.release` (≈ l. 939) appelle `glfwTerminate` puis libère le rappel. **Défaut** : le premier moteur qui s'arrête termine GLFW pour tous, et chaque moteur remplace le rappel d'erreur des autres. `GLFWErrors` (package-private) donne le niveau de chaque code (tests : `GLFWErrorsTest`, `GLFWErrorsGLTest` du kit). `WindowPlatform` (`main/internal`) : `platform` statique, `INITS` (libdecor au seul premier `glfwInit`, `LibdecorHint`).
- **Événements** : `Engine.swapWindows` (≈ l. 862) échange les tampons des fenêtres du moteur, puis fait un `glfwPollEvents` (`pollingEvents`) et `contexts.processClosures()`. `Window.swapBuffersAndPollEvents` en fait aussi un. **Défaut** : `glfwPollEvents` traite les fenêtres de tout le processus sous le moteur lié de celui qui l'appelle. `Context.redrawWindow` (rappel de rafraîchissement) dessinerait donc la fenêtre de B sous A. Les rappels posés par `glfwSet*Callback` se trouvent dans `KeyboardManager`, `MouseManager`, `Window`, `Engine` et `GlfwGamepadSource`.
- **Manettes** : `GlfwGamepadSource.setConnectionCallback` appelle `glfwSetJoystickCallback` (un seul rappel dans le processus : le dernier moteur remplace les autres), et `glfwUpdateGamepadMappings` (l. 76). Le `GamepadManager` est créé par `ContextManager` (l. 195), mappings lus par `ContextManager.ReadMappings`.
- **Réglages statiques** :
  - `MainLoop.mode` (`getMode`, `isDebug`, `setMode`), lu par `Engine`, `MainLoop` et `SceneManager`. `EngineConfig.getMode()` existe déjà.
  - `Window.hiddenWindows`, posé par `KitEngineAccess.setHiddenWindows`.
  - `RealDevices.ignored` (`inputs/`), posé par `KitInputAccess.setRealDevicesIgnored`, lu par `GlfwGamepadSource`, `KeyboardManager` et `MouseManager`.
  - Remise à zéro par le kit : `KitEngineAccess` (l. 55-62), `TestEngine` (l. 167-176, 465).
- **Boucle** : `MainLoop.run(config)` crée un `Engine`, entre dans sa vue (`Views.enter`), puis appelle `guarded(engine, setup + loop)`. `loop` est privée : pas fixe découplé (un tick **ou** une frame par itération), `Thread.sleep` sur le temps restant, titre de debug une fois par seconde. `tick(engine)` et `frame(engine, échéance)` sont partagés avec le kit.
- **Liaison du moteur** : `Engine.bindThread()` (≈ l. 218) lie le thread du setup jusqu'à la fin du `shutdown` (`threadBinding`). Avec plusieurs moteurs sur un thread, cette liaison doit devenir une liaison par pas.
- **Son** : `OpenALSoundService.Open` fait `alcOpenDevice(null)`, `alcCreateContext`, puis `alcMakeContextCurrent(context)` (global au processus). `terminate` remet `alcMakeContextCurrent(NULL)` pour tout le processus. Le repli muet est `SilentSoundService`. Tests : `OpenALSoundServiceTest` (sortie `null` d'OpenAL Soft, `ALSOFT_DRIVERS=null` réglé par Surefire de `mightylib`), `SoundOptionTest`.
- **Ressources uniques du processus** : serveur de debug (`Engine` ≈ l. 661, `config.getDebugServerPort()`), lecteur de l'entrée standard, dossier du joueur (`PlayerData`).
- **Kit** : `TestEngine` refuse un second moteur, l'exécution parallèle et un autre thread. Ces refus ne changent pas ici (objectif « Acceptation »).

## Décisions (détail technique)
- **`GlfwProcess`** (package-private, `main/`, à côté d'`EngineProcess`) : il compte les moteurs à fenêtres (`acquire(engine)` / `release(engine)`), garde le thread GLFW, fait `applyInitHint` + `glfwInit` + `readPlatform` au premier `acquire`, et `glfwTerminate` + libération du rappel au dernier `release`.
  - Il passe par une petite interface interne (init, terminate, pose du rappel) pour être testable sans GLFW.
  - `acquire` sur un autre thread que le thread GLFW, tant que GLFW est initialisé : `IllegalStateException` qui nomme les deux threads. Le setup en fait l'échec du démarrage, avec un code `ListError` existant ou nouveau.
  - Un `glfwInit` en échec laisse le compte à zéro.
  - Le dispatcher des manettes y vit aussi (un rappel GLFW, une liste de moteurs abonnés).
- **Activation d'un moteur** (`Engine.activate()`, portée package-private) = liaison du moteur au thread + vue courante (`Views.enter(engine)`) + contexte OpenAL du thread (par le service de son, accroche interne). Elle est faite par la boucle autour de chaque tick, frame, setup et shutdown, et par chaque rappel GLFW autour du code du moteur de sa fenêtre. Le kit garde une liaison de `start` à `close` (un moteur par thread chez lui).
  - `Engine.current()` change de sens : « pendant chacun de ses pas » au lieu de « du setup à l'arrêt ».
  - Le contexte GL n'en fait pas partie : il reste lié par fenêtre (`bindWindow`).
- **`EngineLoop`** (package-private, `main/`) : la boucle d'un thread. Elle tient une entrée par moteur (horloges `lastTick`/`lastFrame`/`lastSecond`, compteurs de la seconde, futur du code de sortie) et peut tourner sur des entrées factices (interface interne `ILoopEntry`) pour les tests sans GLFW.
  - **Un tour** : setup des moteurs ajoutés depuis le tour précédent (`launch`), puis, pour chaque entrée, son tick ou sa frame si l'un est dû (même règle qu'aujourd'hui), sous son activation et dans `guarded`.
  - Une entrée arrêtée (fenêtre fermée, `exit`, exception) est retirée : `shutdown` sous son activation, puis futur complété.
  - Le sommeil est le minimum des temps restants. La boucle se termine quand plus aucune entrée ne reste.
  - `glfwPollEvents` reste dans le `swapWindows` de chaque moteur. Les rappels lient leur propre moteur, et chaque moteur traite ses fermetures dans son `swapWindows`.
- **API** :
  - `MainLoop.run(config)` est bloquant : c'est `launch` + la boucle, et il rend le code de son moteur une fois la boucle finie.
  - `MainLoop.launch(config)` n'est permis que sur le thread d'une boucle en cours. Ailleurs : `IllegalStateException` (« use MainLoop.run »).
  - `run` sur un thread où une boucle tourne déjà : `IllegalStateException`.
  - Javadoc : thread exigé, moment du setup (tour suivant), le setup bloquant fige les autres moteurs pendant le chargement initial.
- **Mode** : `MainLoop.getMode`/`isDebug`/`setMode` supprimés. Lecteurs : `engine.config().getMode()`, ou le moteur lié. Le titre de debug est mis à jour par moteur.
- **Fenêtres cachées et périphériques ignorés** : un drapeau de l'`Engine`, posé par le kit avant `start` (`KitEngineAccess`, `KitInputAccess`). Il est lu par `Window` à la création (moteur de son contexte) et par les gestionnaires d'entrées (moteur lié, toujours celui de la fenêtre grâce à l'activation des rappels). Le kit n'a plus rien à remettre à zéro pour eux.
- **Son** :
  - `OpenALSoundService` ouvre son périphérique et son contexte, et teste `ALC_EXT_thread_local_context` sur le périphérique.
  - Avec l'extension : `alcSetThreadContext(contexte)` à l'activation, et `alcSetThreadContext(NULL)` en sortie, ou retour au précédent (portée).
  - Sans l'extension : un seul moteur OpenAL par processus (compté), qui garde l'ancien chemin global ; le suivant échoue à l'ouverture et son repli muet prend la place, avec un WARNING qui le dit.
  - `terminate` ne touche plus au contexte global quand l'extension sert.
  - Vérifier qu'aucun appel AL ne se fait hors du thread principal (workers : décodage seulement).
- **Ressources uniques** dans `EngineProcess`, chacune libérée à l'arrêt de son moteur :
  - le lecteur de l'entrée standard (premier demandeur) ;
  - l'ensemble des dossiers du joueur en usage (chemin absolu normalisé) ;
  - le port de debug pris : échec du `bind` → WARNING (« port N already used, no debug server for <projet> »).
- **Commande `engines`** (`mightylib:engines`, `DEV`, sans condition de fenêtre) : les moteurs du processus, chacun avec son projet, son thread, son état (setup, en cours, arrêt), ses fenêtres, son son (OpenAL ou muet), son port de debug et son dossier du joueur. Données en JSON, message lisible. Elle sert la vérification par `scenario.py`.

## Étapes (un commit chacune)
0. **Plan** : ce fichier tel quel.
1. **Réglages par moteur** (mode, fenêtres cachées, périphériques ignorés). Fichiers : `MainLoop`, `Engine`, `SceneManager`, `Window`, `inputs/RealDevices` (supprimé ou réduit à une lecture du moteur), `GlfwGamepadSource`, `KeyboardManager`, `MouseManager`, kit (`KitEngineAccess`, `KitInputAccess`, `TestEngine`).
   - Tests : `HeadlessEngineTest` (le mode d'un moteur ne touche pas l'autre ; sans moteur, `RELEASE`), `RealDevicesKitTest` adapté, `ApiStatusTest`/`KitApiTest` verts.
   - Peut être fusionnée seule.
2. **`GlfwProcess`** : compte des moteurs à fenêtres, thread GLFW, un seul rappel d'erreur (moteur du thread). `Engine.loadLibraries`/`release` passent par lui.
   - Tests sans GLFW (`GlfwProcessTest`, interface factice) : init au premier seulement, terminate au dernier, autre thread refusé, init en échec (compte à zéro, rappel libéré), rappel posé une fois, `LibdecorHint` toujours appliqué au premier init du processus.
   - `GLFWErrorsGLTest` vert.
3. **Rappels liés au moteur de leur fenêtre** et **manettes du processus**. Chaque rappel GLFW de `Window`, `KeyboardManager`, `MouseManager` et `Context` (rafraîchissement) entre dans l'activation du moteur de sa fenêtre. Placement selon les règles de l'API publique : rien d'`INTERNAL` dans un type exporté ; une classe d'accès `MainAccess` si `inputs` doit atteindre `main`. Le dispatcher des manettes remplace `glfwSetJoystickCallback` dans `GlfwGamepadSource`.
   - Tests sans GLFW : dispatcher (deux abonnés, chacun appelé avec son moteur lié, désabonnement à l'arrêt, abonné qui lève isolé).
4. **Activation par pas** : `Engine.activate()`. La liaison permanente du setup est retirée. `MainLoop.run`, `guarded`, `tick` et `frame` l'utilisent ; le kit garde sa liaison de `start` à `close`.
   - Tests : `EngineCurrentTest`, `HeadlessEngineTest` (moteur lié pendant ses pas, plus entre eux hors kit), `TwoEnginesHeadlessTest` verts.
5. **Boucle commune** `EngineLoop`, `MainLoop.launch`, exception isolée, fin avec le dernier.
   - Tests sans GLFW (`EngineLoopTest`, entrées factices, horloge manuelle) :
     - deux entrées à des TPS différents, chacune à son rythme ;
     - `launch` pendant un pas : setup au tour suivant, jamais pendant le pas d'un autre ;
     - exception dans une entrée : elle seule retirée, `UNCAUGHT_EXCEPTION` dans son futur ;
     - boucle finie au dernier ; `run` rend le code de son moteur ;
     - `launch` hors boucle et `run` imbriqué refusés ;
     - sommeil = minimum des restes.
6. **Son par moteur** : contexte OpenAL par thread, activation, repli muet sans l'extension.
   - Tests (`OpenALSoundServiceTest`, sortie `null`) : deux services ouverts sur un thread, chacun ses sources et ses buffers sous son activation ; `terminate` de l'un laisse l'autre jouer ; aucun WARNING. Repli sans l'extension simulé par une accroche de test, si possible sans OpenAL.
7. **Ressources uniques du processus** (port de debug, entrée standard, dossier du joueur), dans `EngineProcess`.
   - Tests sans GL : second moteur sur le même dossier du joueur = WARNING, puis libéré à l'arrêt (plus de WARNING ensuite) ; port déjà pris (`ServerSocket` du test) = WARNING et pas de serveur ; entrée standard au premier, ligne INFO pour le second.
8. **Commande `engines`** (identifiant, niveau `DEV`, description, syntaxe déclarée, `message` + `data`).
   - Test sans GL (`EnginesGenComTest`) : deux moteurs sans fenêtre listés, état, son muet.
9. **Test GL du kit `TwoEnginesWindowedGLTest`** (`mightylib-test/src/test`, tag `gl`, hors `TestEngine` : `MainLoop.run` direct, fenêtres cachées par le réglage du moteur, son muet, écouteur des problèmes sur `Logger`). La scène de A lance B par `launch`.
   - Vérifier : les deux font N frames ; un appui simulé dans la fenêtre de B n'arrive qu'à B ; B s'arrête (`exit`) et A continue (GLFW toujours initialisé, fenêtre de A affichée) ; A s'arrête et `glfwTerminate` a lieu une fois ; aucun ERROR, aucune fuite GL dans les deux groupes de partage.
   - Sans GL : ignoré comme les autres tests GL.
10. **Démo `TwoEnginesScene`** (dans `DemoScenes` avec sa description ; `DemoCamera.free(this)` au `launch` ; texte fixe par `setReferenceCamera`).
    - Touche L (ou une touche libre que la caméra n'utilise pas, aide affichée) : lance un second moteur de la démo, avec un autre titre, sans serveur de debug et avec un sous-dossier du joueur. Sa scène de départ est une scène 2D existante qui joue un son à une touche.
    - Texte : état du second moteur (en cours, code de sortie lu du futur).
    - Test de fumée : la scène seule ne lance rien (pas de `SmokeCases`, sauf besoin avec sa raison).
    - Vérifier en jeu (prévenir l'utilisateur) : `python tools/scenario.py "scene TwoEnginesScene" wait-loaded "input key L" "wait 2" "?engines" "?gl summary"` → deux moteurs en cours, deux fenêtres ; puis `leakcheck TwoEnginesScene`. Le second moteur se ferme par sa fenêtre (à la main) ; `?engines` n'en liste plus qu'un.
11. **Docs** (liste ci-dessous) et `CLAUDE.md` (tests couverts) ; plancher de couverture relevé si les tests le font monter. Ne pas supprimer ce plan.

## Démo
`TwoEnginesScene` (étape 10). Aucune scène existante modifiée.

## Documents à mettre à jour à la fin
- `architecture.md`, au présent :
  - « Démarrage » : setup sous activation, GLFW par `GlfwProcess`.
  - « Boucle » : boucle commune, `launch`, fin au dernier, exception isolée.
  - « Threads » : thread GLFW, phrase sur la boucle de plusieurs moteurs.
  - « Moteur et vue courante » : sens d'`Engine.current()`, activation, statiques restants (`Logger.isGLErrorCheck` seulement, `MainLoop.getMode` retiré).
  - « Plateforme GLFW » : du processus.
  - « Entrées » : rappels liés au moteur de leur fenêtre, manettes du processus, mappings du processus.
  - « Services » / son : contexte OpenAL par moteur.
  - « Kit de test » : réglages du moteur posés par le kit, plus de remise à zéro du mode ni des fenêtres cachées.
- `debug-tools.md` : commande `engines` ; port de debug d'un second moteur.
- `decisions.md` : réécrire « `Engine` unique par processus… » (plusieurs moteurs par processus, GLFW et périphériques du processus partagés ; ce qui reste statique) ; mettre à jour « Un moteur de test par JVM… » (ce qui reste statique : `Logger`).
- `later.md` :
  - moteur sans fenêtre dans la boucle commune (point « réseau et serveur dédié ») ;
  - setup bloquant d'un moteur ajouté, qui fige les autres pendant son chargement initial ;
  - vsync de plusieurs fenêtres sur un thread (FPS divisés, déjà vrai en multi-fenêtre) ;
  - mappings de manettes par moteur (GLFW global) ;
  - écritures du joueur ordonnées entre moteurs d'un même dossier.
- `current.md` : supprimer la ligne « GLFW partagé, son et réglages », et retirer « une scène ou un exemple de deux moteurs à fenêtres sur un même thread » de la ligne « Acceptation ». Mettre à jour le critère de fin si besoin.
- `CLAUDE.md` : tests couverts (`GlfwProcessTest`, dispatcher des manettes, `EngineLoopTest`, son à deux moteurs, ressources uniques, `EnginesGenComTest`, `TwoEnginesWindowedGLTest`).
- `licence.md` : rien (aucune dépendance nouvelle).
- **Supprimer ce plan** (discussion B).

## Hors périmètre
- Journal par moteur (`Logger`, `isGLErrorCheck`, `LogCapture`, fichier, problèmes) : ligne « Journal » de `current.md`.
- Tests GL en parallèle dans une JVM : ligne « Tests GL en parallèle » de `current.md`.
- Refus du kit levés, exécution parallèle de JUnit, test serveur + client : ligne « Acceptation » de `current.md`.
- Moteur sans fenêtre dans la boucle, setup non bloquant, vsync multi-fenêtres, mappings par moteur, ordre des écritures du joueur entre moteurs : `later.md` (à noter par l'étape 11).
- Partage des buffers OpenAL entre moteurs (un périphérique commun) : non prévu, le gain est faible.

## Questions restantes
Aucune. À la lecture du code de l'étape 3, si un rappel d'entrée ne peut pas retrouver le moteur de sa fenêtre sans élargir l'API publique, s'arrêter et demander.

## Modèles recommandés
- Discussion A :
  - Étapes 0-1 (migration mécanique des réglages) : Claude Sonnet 5.5, effort `medium`.
  - Étapes 2-6 (état GLFW du processus, activation, boucle commune, son par thread : modèle durable et logique délicate) : Claude Opus 5.5, effort `high`.
  - Étapes 7-11 (ressources uniques, commande, test GL, démo, docs) : Claude Sonnet 5.5, effort `medium`. Le test GL de l'étape 9 peut demander Opus si les deux moteurs se gênent.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff qui touche la boucle, les threads et l'API à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/glfw-partage-son-reglages.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/glfw-partage`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`TwoEnginesScene` : L lance le second moteur, deux fenêtres ; touches et souris de chaque fenêtre ne vont qu'à son moteur ; son du second moteur et du premier en même temps ; fermer la fenêtre du second laisse le premier tourner ; fermer le premier en dernier ; une manette branchée pendant que les deux tournent est vue par les deux). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/glfw-partage`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan

### Fait
Toutes les étapes 0 à 11, un commit chacune, sur `feature/glfw-partage`.
- **Réglages par moteur** : le mode, les fenêtres cachées et les périphériques réels ignorés sont des réglages de l'`Engine`. `MainLoop.getMode`, `isDebug` et `setMode` sont supprimés, ainsi que `KitInputAccess`. `RealDevices` ne fait plus que lire le moteur lié au thread.
- **GLFW du processus** : `GlfwProcess`, avec un seul rappel d'erreur et un thread GLFW. Un moteur à fenêtres lancé sur un autre thread échoue avec `LIBRARIES_LOAD_FAIL`, et une ERROR nomme les deux threads.
- **Rappels GLFW** : ceux des fenêtres (clavier, souris, taille, réduction, rafraîchissement) s'exécutent sous l'activation du moteur de leur fenêtre. Les connexions des manettes passent par un seul rappel du processus (`GamepadConnections`), donné à chaque moteur.
- **Activation** : `Engine.Activation` regroupe le moteur du thread, la vue et le contexte OpenAL. Elle entoure le setup, chaque tick et frame, le `shutdown` et les rappels. Le kit active son moteur de `start` à `close`.
- **Boucle commune** : `EngineLoop`, avec `MainLoop.launch` (rend un `CompletableFuture<Integer>`). Une exception n'arrête que son moteur ; la boucle finit avec le dernier moteur.
- **Son** : un contexte OpenAL par service, courant pour le thread (`ALC_EXT_thread_local_context`), y compris pour les buffers créés sur les workers. Sans l'extension, le premier service prend le contexte du processus ; les suivants prennent le repli muet.
- **Ressources uniques** (`EngineProcess`) : dossier du joueur, port de debug et entrée standard.
- **Commande `engines`** (`DEV`).
- **Test GL du kit** : `TwoEnginesWindowedGLTest`.
- **Démo** : `TwoEnginesScene`.
- **Docs** : `architecture.md`, `debug-tools.md`, `decisions.md`, `later.md`, `current.md`, `CLAUDE.md`, ainsi que la Javadoc d'`Engine` et de `MainLoop`.

### Écarts au plan, et pourquoi
- **Dispatcher des manettes** : c'est une classe à part, `GamepadConnections`, tenue par `GlfwProcess`, et non du code dans `GlfwProcess`. Elle se teste sans GLFW avec une accroche factice (`IHook`).
- **Refus du thread GLFW** : pas de nouveau code `ListError`. Le code existant `LIBRARIES_LOAD_FAIL` suffit, puisque c'est GLFW qui ne peut pas servir ce moteur.
- **Sommeil de la boucle** : 0,7 fois le pas le plus proche, comme l'ancienne boucle, et non le minimum exact des temps restants (`Thread.sleep` peut durer plus longtemps que demandé). Après un `launch`, la boucle ne dort pas : le nouveau moteur est préparé dès le tour suivant.
- **Port de debug** : il est réservé dans `EngineProcess` avant l'ouverture du serveur, au lieu d'être détecté par l'échec du `bind`. Le WARNING ne vise donc qu'un port tenu par un autre moteur du processus ; un port pris par un autre programme garde le comportement d'avant (port libre suivant). Un port `0` désactive le serveur, comme `-1` : le second moteur de la démo l'utilise.
- **Son sans l'extension** : le WARNING est celui de la fabrique du service (« The factory of the service … failed »), avec l'`IllegalStateException` qui explique la cause. Il est suivi de la ligne INFO du repli.
- **Buffers créés sur les workers** : `createBuffer` et `deleteBuffer` rendent le contexte de leur service courant le temps de l'appel. Le plan disait qu'aucun appel AL ne se faisait hors du thread principal, mais `alBufferData` se fait sur les workers (étapes `THREAD_CONTEXT` de `Resources`).
- **Test GL** : la touche de B passe par le vrai rappel GLFW de la fenêtre de B, appelé depuis un pas de A. A ignore les vrais périphériques, B non : une touche reçue sous l'activation de A serait jetée. B sort avec le code 42, et la seule ERROR attendue est « Exit with error 42 ». Aucun autre problème n'est accepté (WARNING compris, donc aucune fuite GL signalée à l'arrêt de l'un ou l'autre groupe de partage).
- **`TwoEnginesScene`** : le second moteur démarre sur le menu de la démo, dont les flèches jouent un son, plutôt que sur une scène 2D précise. On peut aussi y choisir n'importe quelle scène.
- **`MainLoop.run(Engine)`** : surcharge package-private, utilisée par le test GL pour régler le moteur avant son lancement.
- **États d'un moteur** : `describe()` et la commande `engines` donnent `created`, `setup`, `running` et `stopping`.

### Vérifié, et comment
- **Tests** : `mvn -o -q test` complet (GL compris) en `BUILD SUCCESS` après chaque étape, avec les tests nouveaux ou adaptés listés dans `CLAUDE.md`. Tests existants adaptés : `HeadlessEngineTest` (moteur lié pendant ses pas seulement, exception par une `EngineLoop`), `TwoEnginesHeadlessTest` (activation de chaque moteur dans `Driven`), `RealDevicesKitTest`.
- **Construction du manuel** : `python tools/manual.py build` (Javadoc avec doclint, deux langues) passe sans avertissement.
- **En jeu** (`tools/scenario.py`) :
  - `Scene2D` : la caméra bouge.
  - `SoundFormatsScene` : son OpenAL, et `leakcheck` sans fuite.
  - `TwoEnginesScene` puis `input key L` : `?engines` donne 2 moteurs sur le thread `main`, tous deux en OpenAL, et aucun problème. Le scénario ne se ferme pas seul tant que le second moteur tourne, ce qui est attendu.
  - `leakcheck TwoEnginesScene` : sans fuite.
  - `TwoEnginesScene` : la caméra bouge (`input key hold D`, molette).
- **Couverture** : `python tools/coverage.py` complet, GL compris, avec tous les tests verts après le commit des docs : 84,97 % des lignes (24 658/29 020). Le plancher `tools/coverage_floor.json` reste à 84 (pas encore 85).

### À vérifier à la main
Dans `TwoEnginesScene` (`python tools/scenario.py "scene TwoEnginesScene" wait-loaded`, ou bien le menu de la démo) :
1. **Lancement** : L lance le second moteur ; deux fenêtres s'ouvrent.
2. **Entrées** : les touches et la souris de chaque fenêtre ne vont qu'à son moteur. La caméra ne bouge que dans la fenêtre qui a le focus, et le menu du second ne réagit qu'à sa fenêtre.
3. **Son** : les deux moteurs jouent du son en même temps (flèches du menu du second, et une scène à son dans le premier).
4. **Fermeture du second** : fermer la fenêtre du second laisse le premier tourner. Le texte de `TwoEnginesScene` donne son code de sortie, et `?engines` n'en liste plus qu'un.
5. **Fermeture du premier en dernier** : le processus se termine proprement, sans ERROR dans le journal.
6. **Manette** : une manette branchée pendant que les deux moteurs tournent est vue par les deux (commande `gamepad` dans chacun).
