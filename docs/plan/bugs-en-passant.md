# Plan — Bugs relevés en passant

**Statut** : validé.

Décisions prises :
- Un seul plan, sans découpage dans `current.md`. Il traite quatre lignes de « Bugs relevés en passant » (`later.md`) : le test d'allocation instable, l'atlas de police coloré, les tests d'OpenAL, les classes sans démo.
- Tests d'allocation : une aide commune « N contre 4N », publique dans le kit, avec une copie dans les tests de `mightylib`, qui ne dépend pas du kit. Assertion commune : moins de 1 octet par opération.
- Atlas coloré : `coloredTextF.glsl` passe par `textureIn`, comme `sprite2DF.glsl`.
- OpenAL : tests avec le pilote `null` d'OpenAL Soft. S'il est absent de la version de LWJGL, l'étape est abandonnée et le constat est noté.
- Réseau : le serveur de la scène écoute sur le port 0, et `ServerTcp` rend le port obtenu.
- Démos : une scène pour `ReducedGraph`, une pour `Screenshot`, une pour le réseau, et une pour `InputSimulation`, pilotée par les commandes `input`.
- Le reste de la liste est rangé : `setSizePix` et Box2D sont supprimés, la carte partagée part dans `futur-discussion.md`, `Material` et les régions de texture restent conditionnels dans `later.md`.

## Pour démarrer
- À lire : `docs/later.md` (« Bugs relevés en passant », « Couverture : ce qui reste »), `docs/architecture.md` (« Lot de dessins 2D », espaces de couleur, kit de test, « Caméra 2D pilotée »), `docs/debug-tools.md` (Couverture, commandes `input`, `screenshot`), `docs/manuel.md` (pour la page du kit).
- Branche de sujet depuis `dev` : `feature/bugs-en-passant`.
- Compiler et tester avec les commandes de `CLAUDE.md`. Vérifier en jeu avec `tools/scenario.py`, en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Tests d'allocation**, quatre tests et trois méthodes, tous par `com.sun.management.ThreadMXBean.getThreadAllocatedBytes` :
  - `mightylib/src/test/java/.../graphics/renderer/_2D/batch/DrawBatch2DTest.java` : `trianglesAtOnceAllocateNothing` (vers la ligne 1369). Seuil absolu `< 2_000` octets pour 2000 dessins, avec `state("a")` à l'intérieur de la mesure. Il est instable : 2416 octets avec les forks de Surefire au 2026-11-29, 2184 en CI sans forks au 2026-12-01 (`7b64a337`). Cela fait environ 1 octet par dessin : un coût fixe de la JVM (code pas encore compilé par le JIT, lecture du compteur), pas une allocation par dessin.
  - `mightylib/src/test/java/.../registry/IdentifierTest.java` : `theHashAllocatesNothing`, seuil absolu `< 10_000` pour 100 000 appels.
  - `mightylib-test/src/test/java/.../test/Animation2DBatchGLTest.java` : `aFrameChangeAllocatesAndSendsNothing`. Il compare 1000 et 4000 changements sur 4 passes, garde le plus petit écart après la première passe et exige un écart `< 2_000`. C'est le bon modèle.
  - `demo/src/test/java/.../scenes/BatchStress2DGLTest.java` : `aFrameOfTheMixAllocatesNothingPerObject`. Il mesure le minimum de 6 fenêtres de frames (`allocatedBy`) à N puis à 4N objets, écart `< 16_000`. La dimension est le nombre d'objets, pas le nombre d'opérations.
  - Modèle externe : JMH (`-prof gc`, `gc.alloc.rate.norm`) lit le même compteur, réchauffe, puis divise par le nombre d'opérations. La lecture de `ThreadMXBean` peut elle-même allouer, ce qui fausse un seuil absolu.
- **Kit de test** : le package `io.github.mightycode.mightylib.test` (`mightylib-test/src/main/java`) liste ses types publics dans `KitApiTest`. La page du manuel est `manual/en/getting-started/test-your-game.md`. `mightylib` ne peut pas dépendre du kit, car le kit dépend de `mightylib` : ce serait un cycle Maven.
- **Atlas coloré** : `mightylib/src/main/resources/assets/mightylib/shaders/font/coloredTextF.glsl` écrit `texture(ourTexture, texCoords) * decodeColor(color)`, alors que le lien de lot `batch/sprite2DF.glsl` écrit `textureIn(texture(...))`. `textureIn` est dans `utils/colorSpace.glsl`. Le résultat est identique pour les atlas blancs du moteur (rgb = 1), mais diffère en gamma pour un atlas coloré. Test existant : `TextBatchGLTest` (kit).
- **OpenAL** : `mightylib/.../sounds/OpenALSoundService.java` (ouvre le périphérique). Le correctif `04100b60` sur les sources en attente n'a pas de test. Les tests n'ont que le son muet : `SilentSoundService`, `-Dmightylib.sound=silent` (`EngineConfig.SOUND_PROPERTY`), et `RealDevicesKitTest` dans le kit. Couverture de `sounds` : 39 % au 2026-11-29.
- **Réseau** : `mightylib/.../network/ServerTcp.java` (`new ServerSocket(configuration.getPort())`, aucun accès au port obtenu) et `ClientTcp.java`, avec `ServerThread`, `ClientThread` et `CommunicationThread`. Seul `NetworkConfigurationLoader` est testé.
- **Classes sans démo** :
  - `algorithms/graph/ReducedGraph` (`constructFrom(Graph)`, `createCorresponding`, `createCorrespondingSubGraph`) ; `PathfindingScene2D` utilise déjà `Graph`.
  - `graphics/utils/Screenshot` (`request(File, long)`, `request(File, int[] region, float scale, long)`).
  - `inputs/internal/InputSimulation` (`INTERNAL` : la démo ne l'importe pas, elle la pilote par les commandes `input`).
  - Liste des scènes : `demo/.../scenes/DemoScenes.java`. Test de fumée : `DemoScenesSmokeGLTest`, avec `SmokeCases`.

## Décisions
- **Aide d'allocation**, classe publique `final` `Allocations` du kit :
  - `double bytesPerOperation(IntConsumer run, int count)` exécute `run.accept(count)` puis `run.accept(4 * count)` sur plusieurs passes. Il écarte la première passe (réchauffement), garde le plus petit écart et le divise par `3 * count`.
  - `long leastBytes(Runnable run, int windows)` rend le minimum de plusieurs fenêtres après une de réchauffement. Il sert aux mesures d'une autre dimension, comme `BatchStress2D`.
  - `assertNoAllocationPerOperation(IntConsumer run, int count)` vérifie `bytesPerOperation < 1` et donne le détail des passes dans le message.
  - Pourquoi 1 octet par opération : une vraie allocation coûte au moins 16 octets, alors que le bruit fixe divisé par 3N reste bien en dessous. Le seuil est donc le même partout.
- La copie de `mightylib` est une classe de test package-private ou de test seulement, à côté de `TestFiles`, avec un commentaire qui renvoie à la classe du kit.
- `coloredTextF.glsl` inclut `utils/colorSpace.glsl` et applique `textureIn` à l'échantillon de l'atlas, comme `sprite2DF.glsl`. La couverture du glyphe reste dans l'alpha, que `textureIn` ne touche pas.
- OpenAL dans les tests : variable `ALSOFT_DRIVERS=null` dans les `environmentVariables` de Surefire du module `mightylib`. Une variable d'environnement ne se règle pas depuis Java.
- Réseau : port 0 accepté par `NetworkConfiguration`, et `ServerTcp.getLocalPort()` (public, Javadoc : port obtenu après `tryCreateConnection`, `-1` avant).

## Étapes (un commit par étape)
1. **Plan** : commiter ce fichier tel quel.
2. **Aide `Allocations` et tests d'allocation** (peut être fusionnée seule ; c'est la plus urgente) :
   - Créer `mightylib-test/src/main/java/.../test/Allocations.java` (Javadoc : rôle, thread mesuré = thread appelant, unités en octets) et l'ajouter à `KitApiTest`.
   - Test de l'aide : une opération qui alloue un `new byte[16]` donne ≥ 16 octets par opération et échoue à l'assertion ; une opération sans allocation passe.
   - Faire passer `Animation2DBatchGLTest` et `BatchStress2DGLTest` (par `leastBytes`) par l'aide.
   - Copier l'aide dans les tests de `mightylib`. Réécrire `DrawBatch2DTest.trianglesAtOnceAllocateNothing` (état demandé hors de la mesure, `assertNoAllocationPerOperation`) et `IdentifierTest.theHashAllocatesNothing`.
   - Vérifier la stabilité : `-DforkCount=2 -DreuseForks=true`, cinq fois de suite sur `mightylib`.
3. **Manuel** : dans `manual/en/getting-started/test-your-game.md`, une courte section « Check that a frame allocates nothing », avec un exemple dans `manual/examples` et son test, et le lien `[[api:…]]` vers `Allocations` (règles de `docs/manuel.md`, page française selon ses règles de traduction). Lancer `python tools/manual.py build`.
4. **Atlas coloré** :
   - Modifier `coloredTextF.glsl`.
   - Dans `TextBatchGLTest` (kit), ajouter un cas : un atlas coloré de test (ressource du test), dessiné sans lot (`off`, programme `coloredText`) puis regroupé, donne la même image au pixel près dans les deux modes de couleur (sRGB et linéaire).
   - Les images de référence des scènes `Reference*` ne doivent pas changer (atlas blancs). Lancer `ReferenceImagesGLTest`.
5. **Tests d'OpenAL** :
   - Commencer par vérifier le pilote `null` : `ALSOFT_DRIVERS=null` dans Surefire, puis un test qui ouvre `OpenALSoundService`. S'il n'ouvre pas de périphérique, abandonner l'étape. Écrire alors la raison vérifiée dans la ligne `sounds` de « Couverture : ce qui reste » (`later.md`) et le noter dans le Bilan.
   - S'il ouvre, écrire `OpenALSoundServiceTest` : ouverture et fermeture, sources en attente (lire le diff de `04100b60` pour le cas exact), gains, aucune ERROR.
   - Vérifier en CI Linux (sans serveur audio) et sous Windows. Relever le plancher de `tools/coverage_floor.json` dans le même commit (`python tools/coverage.py`).
6. **Port libre du réseau** :
   - Port 0 permis par `NetworkConfiguration` (s'il refuse 0 aujourd'hui) et `ServerTcp.getLocalPort()`.
   - Test sans GL : un serveur sur le port 0, un client sur le port rendu, un message dans chaque sens, fermeture propre.
7. **Scène réseau** `NetworkScene2D` :
   - Le serveur et le client dans le même jeu, sur `localhost`, port libre. Saisie ou touches pour envoyer un message, journal des messages échangés à l'écran.
   - Sockets fermés dans `unload`/`release`. `DemoCamera.free(this)` et textes fixes par `setReferenceCamera`.
   - Ajouter la scène à `DemoScenes`. Vérifier qu'elle passe `DemoScenesSmokeGLTest` sans `SmokeCases`.
8. **Scène `ReducedGraphScene2D`** :
   - Une grille avec des murs, son `Graph` et le `ReducedGraph` (intersections et sous-nœuds) dessinés par-dessus.
   - Clic pour ajouter ou retirer un mur, graphe réduit recalculé. `DemoCamera.free(this, ActionId.MIDDLE_CLICK)` si le clic droit sert. Ajouter à `DemoScenes`.
9. **Scène `ScreenshotScene2D`** :
   - Une touche pour la capture de la fenêtre et une pour une région à l'échelle 0,5, par `Screenshot.request`, dans le dossier `screenshots/` du joueur.
   - Chemin du fichier et état de la `CompletableFuture` affichés. Rien n'est écrit sans touche, donc le test de fumée n'écrit rien. Ajouter à `DemoScenes`.
10. **Scène `InputSimulationScene`** :
    - Elle affiche l'état de chaque action du jeu (`pressed`, `held`, `released`, ticks) et une aide qui liste les commandes `input` à taper dans la console pour la piloter.
    - C'est un écran de test d'entrées : exception à `DemoCamera.free` (`CLAUDE.md`). Vérifier qu'aucune scène d'entrées existante ne fait déjà ce travail (`DemoScenes`) ; sinon, s'arrêter et demander. Ajouter à `DemoScenes`.
    - Vérifier avec `scenario.py "scene InputSimulationScene" wait-loaded "input key hold D" "?gl summary"`.
11. **Documents** (voir la liste ci-dessous) et rangement de « Bugs relevés en passant ».

## Démo
Quatre nouvelles scènes, inscrites dans `DemoScenes` avec leur description : `NetworkScene2D`, `ReducedGraphScene2D`, `ScreenshotScene2D`, `InputSimulationScene`. Aucune scène existante n'est modifiée.

## Documents à mettre à jour à la fin
- `architecture.md` : l'aide `Allocations` du kit (méthode N contre 4N), le décodage de l'atlas dans `coloredText`, le port obtenu de `ServerTcp`, et les tests d'OpenAL par le pilote `null` (ou leur absence).
- `debug-tools.md` : comment écrire un test d'allocation ; Couverture, si OpenAL est testé.
- `decisions.md` : la règle des tests d'allocation (N contre 4N, < 1 octet par opération, jamais de seuil absolu).
- `later.md`, section « Bugs relevés en passant » :
  - supprimer le test instable, l'atlas coloré, la ligne « Corrections de novembre 2026 sans test » et la ligne « Sans démo » ;
  - réduire la ligne OpenAL à la Couverture si l'étape 5 est abandonnée ;
  - garder « `Material` : ce qui reste » et « Régions de texture : ce qui reste » comme conditionnels ;
  - déplacer « État d'une carte partagé entre scènes » ;
  - mettre à jour la ligne `sounds` de « Couverture ».
- `futur-discussion.md` : « État d'une carte partagé entre scènes », à rattacher à « Sauvegardes et réglages » et « Import Tiled ».
- `CLAUDE.md` : tests couverts (`Allocations` et son test, `OpenALSoundServiceTest`, test réseau, cas de `TextBatchGLTest`, `DrawBatch2DTest` réécrit).
- `current.md` : rien (ce plan n'y est pas inscrit).
- Supprimer ce plan (à faire par `/pr-ml`).

## Hors périmètre
- Ce qui reste de `Material`, et l'extrusion des régions de texture : conditionnels, gardés dans `later.md`.
- L'état d'une carte partagée : envoyé dans `futur-discussion.md`.
- Les threads propres du réseau (`ServerThread`, `ClientThread`, pas de `Workers`) : à noter dans « Réseau et serveur dédié » de `later.md` s'ils gênent la scène, pas à corriger ici.

## Questions restantes
- Aucune. L'étape 5 tranche d'elle-même la présence du pilote `null`.

## Modèles recommandés
- Discussion A :
  - Étapes 2 à 5 : **Opus 5.5, effort high**. API publique du kit, mesure délicate, shader et espaces de couleur, essai d'OpenAL.
  - Étapes 6 à 11 : **Sonnet 5.5, effort medium**. Scènes de démo, petit ajout d'API, docs.
- Discussion B : **Opus 5.5, effort high**. Diff large : kit, shader, réseau, quatre scènes.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/bugs-en-passant.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/bugs-en-passant`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur : les quatre scènes (`NetworkScene2D` : messages échangés ; `ReducedGraphScene2D` : murs et graphe réduit ; `ScreenshotScene2D` : fichiers écrits dans `screenshots/` ; `InputSimulationScene` : états suivis au clavier et par `input`), et le texte des scènes existantes inchangé à l'œil. La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/bugs-en-passant`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étape 2 : `Allocations` du kit (`bytesPerOperation`, `assertNoAllocationPerOperation`, `leastBytes`), `AllocationsTest`, `KitApiTest` ; copie dans `mightylib/src/test/java/…/mightylib/Allocations.java` ; `DrawBatch2DTest.trianglesAtOnceAllocateNothing`, `IdentifierTest.theHashAllocatesNothing`, `Animation2DBatchGLTest` et `BatchStress2DGLTest` passent par elle.
- Étape 3 : section « Check that a frame allocates nothing » de `test-your-game.md`, exemple `Sparks` et `SparksTest` (page française non traduite : traduction en lot, `docs/manuel.md`).
- Étape 4 : `coloredTextF.glsl` lit l'atlas par `textureIn` ; cas d'atlas coloré dans `TextBatchGLTest` (ressource `text-atlas` : police de deux glyphes).
- Étape 5 : `ALSOFT_DRIVERS=null` dans Surefire de `mightylib` (natives `lwjgl-openal` en test), `OpenALSoundServiceTest` (7 tests) ; `sounds` de 35 % à 74 % (CI de `dev` → local), plancher à 84 %.
- Étapes 6 à 10 : `ServerTcp.getLocalPort`, format commun `MessageFrames`, `TcpExchangeTest` ; scènes `NetworkScene2D`, `ReducedGraphScene2D`, `ScreenshotScene2D`, `InputSimulationScene` dans `DemoScenes`.
- Étape 11 : `architecture.md`, `debug-tools.md`, `decisions.md`, `later.md`, `futur-discussion.md`, `CLAUDE.md`.

### Écarts au plan, et pourquoi
- `Allocations` a aussi des surcharges avec `after` (exécuté après chaque mesure, hors d'elle) : la fin du lot de `DrawBatch2DTest` copie des octets en proportion du nombre de dessins, et `Animation2DBatchGLTest` lit ses compteurs entre deux mesures.
- Atlas coloré (décision de l'utilisateur) : en plus de `textureIn`, `FontFace` ne force plus l'atlas en `linear` ; il suit `textures.json` (`srgb` par défaut). Avec un atlas `linear`, `textureIn` éclaircissait un atlas coloré en gamma, des deux côtés. Les atlas du moteur sont blancs partout (RGB 255) : rien ne change pour eux.
- Le test de l'atlas attend en linéaire la valeur linéaire de la couleur : la capture du kit est un `GL_RGBA8`, pas un sRGB (bug noté dans `later.md`).
- Réseau (décision de l'utilisateur) : le serveur envoyait et lisait longueur + texte, le client le texte brut ; aucun message ne passait de l'un à l'autre. Format commun (longueur puis UTF-8) des deux côtés, lectures sans blocage, `ServerTcp.closeConnection` ferme aussi le port sans client, `ServerThread.doStop` le ferme toujours.
- `OpenALSoundServiceTest.theNullOutputIsOpenedUnderMaven` vérifie que la sortie `null` est bien celle ouverte (nommée « No Output » sous Linux, « OpenAL Soft on No Output » sous Windows).
- Deux bugs trouvés en route, corrigés à la demande de l'utilisateur : `captureDrawing` du kit dessinait dans un `GL_RGBA8` (un dessin linéaire capturé plus sombre qu'à l'écran) → `GL_SRGB8_ALPHA8` comme une vue, test `DrawingCaptureGLTest.aLinearDrawIsCapturedAsOnTheScreen` (échoue avec `RGBA8`), `TextBatchGLTest` attend la couleur écrite dans les deux modes ; `ReducedGraph.constructFrom` ne réduisait que la composante de son premier nœud de degré ≠ 2 → chaque composante, tests `everyPartOfTheGraphIsReduced` (échoue sur l'ancien code) et `aLoopBesideAPathKeepsOnlyThePath`.

### Vérifié, et comment
- Suite complète `mvn -o test` (Windows, RTX 4080 SUPER) verte après l'étape 4, références d'images comprises ; `mightylib` vert cinq fois de suite avec `-DforkCount=2 -DreuseForks=true` ; le cas d'atlas coloré échoue sur l'ancien code.
- `OpenALSoundServiceTest` vert sous Windows et en CI Linux (sans serveur audio) ; le premier push n'a échoué que sur le nom du périphérique, corrigé.
- `python tools/manual.py build` et `python -m unittest discover -s tools/tests` (121 tests) ; `python tools/coverage.py` (total 84,2 % en local).
- Chaque scène : `DemoScenesSmokeGLTest`, `scenario.py` (`leakcheck` sans fuite, 0 problème ; caméra par `input key hold D`, `input scroll 3`, `?camera` sauf `InputSimulationScene`), capture relue : messages dans les deux sens, graphe réduit, deux PNG écrits (région = cadre jaune), états des actions (`input key hold D`, `input hold enter`).

### À vérifier à la main
- `NetworkScene2D` : C puis V, les quatre lignes (envoyé, reçu) de chaque message.
- `ReducedGraphScene2D` : peindre et effacer des murs au clic gauche, le graphe réduit et les nombres suivent.
- `ScreenshotScene2D` : P et O, fichiers dans `data/screenshots/` (la région = le cadre jaune, à moitié de sa taille), même après avoir déplacé la caméra.
- `InputSimulationScene` : états suivis au clavier, à la manette et par les commandes `input` de la console.
- Le texte des scènes existantes inchangé à l'œil (atlas en sRGB : `Scene2D`, `ColorSpaceSplit2D`, la console).
