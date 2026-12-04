# Plan — État GL par moteur (groupe de partage, contexte courant par thread)

**Statut** : validé.

Ligne « État GL » du gros point « État par moteur » (`docs/current.md`).

Décisions prises :
1. L'état GL statique (objets suivis, contextes vivants, envoi des textures, débit mesuré) va dans un **groupe de partage** (`GLShareGroup`, interne), un par moteur, tenu par son contexte racine ; le code l'atteint **par le contexte GL courant du thread**, jamais par `Engine.current()`.
2. **Contexte courant par thread** : `ThreadLocal` + entrée en cache (thread, contexte), sur le modèle de `Views`.
3. `GenDeleteResources` : `Gen*`/`Delete*` restent statiques et visent le groupe du contexte courant ; `Init`, `Count`, `Describe`, `DescribeAll` disparaissent ; garde = « un contexte GL est courant sur ce thread » (toujours active), au lieu de `MainThread.IsMainThread()` sous `glErrorCheck`.
4. Comptes publics par `engine.glResources().objects()` (vue en lecture, 0 sans fenêtre).
5. `Delete*` d'un id absent du groupe courant (double suppression, objet d'un autre moteur) : ERROR `gl`.
6. Fin d'un groupe avec des objets encore suivis : un WARNING `gl` qui les compte par type.
7. Périmètre élargi : files de `Screenshot` par fenêtre, `Shader.MATRIX_BUFFER` remplacé par la pile de LWJGL (`MemoryStack`).
8. Indépendance de deux groupes couverte par un test GL du kit qui crée une seconde racine à la main (le kit refuse encore un second moteur).
9. Le cache (thread, valeur) de `Views` et d'`Engine.current()` est mis en commun dans une classe interne, dans un commit à part avant le contexte courant par thread, qui l'utilise.

## Pour démarrer
- Lire : `docs/current.md` (gros point « État par moteur », ligne « État GL » et critère de fin) ; `docs/architecture.md` sections « Threads » (dernier point : garde de `GenDeleteResources`), « Moteur et vue courante » (« Gardés statiques », modèle du cache de `Views` et d'`Engine.current()`), « Ressources GPU » (points `GenDeleteResources`, « Contextes GL », état partagé `IGLSharedState`, `Texture` par bandes) ; `docs/debug-tools.md` (commandes `gl`, `stats`, `textureupload`, `leakcheck`) ; `docs/decisions.md` (« Envoi des textures », « `Engine` unique par processus », « Un moteur de test par JVM »).
- Branche : `feature/etat-moteur-gl` depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` (Windows : Maven d'IntelliJ) ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- `mightylib/.../graphics/internal/GLContext.java` : `private static GLContext current` (lu sur le chemin du dessin : `current()`, `currentState()`, `FlushCurrentDraws`) et `private static final List<GLContext> LIVE` (`live()`, `hasSeveralWindows()`) : ils voient les contextes de **tous** les moteurs. `makeCurrent` fait `glfwMakeContextCurrent` + `GL.setCapabilities` (LWJGL garde déjà les capacités par thread). `createRoot()` (contexte caché 1×1), `ofWindow`, `destroy`, `destroyRoot`. VAO/FBO/RBO sont déjà suivis **par contexte** (ensembles + suppressions différées).
- Le contexte racine est déjà **un par moteur** : `main/ContextManager.rootGLContext()` (créé avec la première fenêtre, `destroyRoot()` après la dernière, ligne ~280). Le groupe de partage GL = le moteur.
- `graphics/utils/GenDeleteResources.java` (STABLE) : ensembles statiques `VBOs`, `EBOs`, `PBOs`, `Textures`, `Programs`, `Initialized` (`Init()` appelé par `Engine` ligne ~664) ; `CheckMainThread` (seulement sous `Logger.isGLErrorCheck()`) ; `Count`/`Describe`/`DescribeAll` additionnent `GLContext.live()`. Utilisateurs de `Count` : `utils/enginecommand/internal/GLGenCom` (`glObjects`, et `describeContexts` sur `GLContext.live()`), `StatsGenCom`, `scenes/SceneManager` (DEBUG après changement de scène), `mightylib-test/src/test/.../SharedMeshTest`, `TextureUnloadGLTest`. Le kit lit les fuites par la commande `gl` (`SceneRunner.leakSnapshot`, données `glObjects`) : à garder identique.
- `resources/texture/TextureUploader.java` : `mode`, anneau `pbos`/`pboCreated`/`nextPbo`, compteurs `strips`/`bytes`/`nanos`, tous statiques ; `setMode` par `Engine` (ligne ~595, depuis `EngineConfig.getTextureUpload`), par la commande `textureupload` (`TextureUploadGenCom`), par le kit (`mightylib-test/.../main/KitEngineAccess`, `DIRECT`) ; `releaseBuffers` par `TexturePlaceholders` (état partagé de `GLResources`, à `loadingIdle` et `delete`) et `TextureUploadBench` ; test sans GL `ETextureUploadTest`.
- `resources/texture/Texture.java` : `private static double bytesPerMillisecond` (débit mesuré, moyenne glissante, choisit la taille des bandes).
- `graphics/shader/Shader.java` : `private static final FloatBuffer MATRIX_BUFFER` (tampon de travail de `glUniformMatrix4fv`, ligne ~445) : course entre deux moteurs qui rendent sur deux threads.
- `graphics/utils/Screenshot.java` : `fileRequests`/`pixelsRequests` statiques, indexées par `windowId` ; appelées par `main/Context` (`captureIfRequested`), `main/Window` (`cancelRequests` à la destruction), `ScreenshotGenCom`, `KitGraphicsAccess` (`requestPixels`, `cancelPixelsRequests`). Tests : `ScreenshotRequestsTest` (sans GL), `ScreenshotGLTest`.
- `graphics/GLResources` (STABLE, `final`, un par moteur : `engine.glResources()`), créé dans `Engine.setupWindow` après la racine ; état partagé par type `IGLSharedState`.
- Modèle du cache (thread, valeur) : `main/Views.java` (`ThreadLocal` + `Last` immuable) et `Engine.current()`.
- Gardés statiques à bon droit (processus) : `Shader.NextProgramStamp` (numéro unique), constantes.
- Ailleurs : LWJGL garde les `GLCapabilities` par thread ([GL](https://javadoc.lwjgl.org/org/lwjgl/opengl/GL.html)) ; jMonkeyEngine suit ses objets natifs par renderer (`NativeObjectManager`) ; three.js compte par renderer (`renderer.info.memory`) ; MonoGame/XNA par `GraphicsDevice`.

## Décisions
- **`GLShareGroup`** (`graphics/internal`, `final`, thread principal) : créé par `GLContext.createRoot()`, tenu par la racine et partagé par chaque `GLContext` du groupe (`context.group()`). Porte : contextes vivants du groupe (remplace `LIVE`), ensembles des VBO/EBO/PBO/textures/programmes, l'envoi des textures (`TextureUploader` instance), le débit mesuré des bandes. Ne fait **aucun appel GL** lui-même (suivi seulement) : testable sans GL.
- **Contexte courant** : `ThreadLocal<GLContext>` + entrée en cache (thread, contexte) lue sans `ThreadLocal` dans le cas courant ; `makeCurrent`/`destroy` l'écrivent pour le thread appelant. `FlushCurrentDraws`, `currentState`, `currentOrNull` inchangés pour l'appelant.
- **`GenDeleteResources`** : chaque `Gen*`/`Delete*` prend le groupe du contexte courant ; sans contexte courant sur le thread → `IllegalStateException` explicite (toujours, la lecture sert de toute façon). `Delete*` : `remove` qui rend `false` → ERROR `gl` (« Deleting … <id> unknown to the current OpenGL share group … »), l'appel GL n'est pas fait. `EGraphicResources` reste imbriquée dans `GenDeleteResources`.
- **Comptes** : nouvelle classe publique `final` `graphics/GLObjectCounts` (nom à garder court), rendue par `GLResources.objects()` : `count(EGraphicResources)`, `describe(EGraphicResources)` (une ligne), `describeAll()`. Sans groupe (moteur sans fenêtre, avant la première fenêtre, après la dernière) : 0 et listes vides. Les VAO/FBO/RBO additionnent les contextes du groupe.
- **Fin du groupe** (`destroyRoot`) : si des objets partagés restent suivis, un WARNING `gl` qui compte par type ; puis les PBO de l'envoi sont supprimés avant la fenêtre racine. Ce que le moteur laisse lui-même à l'arrêt est corrigé dans l'objectif (le kit voit le WARNING comme un problème).
- **Envoi des textures** : `TextureUploader` devient une instance du groupe (mode, anneau de PBO, compteurs) ; mode initial pris d'`EngineConfig` à la création du groupe ; `textureupload` agit sur le groupe du moteur de la commande (`Views.engine()`) ; le kit passe par sa configuration (plus de `setMode` statique) ; `TexturePlaceholders` et `TextureUploadBench` visent le groupe de leur contexte.
- **Captures** : les files de `Screenshot` deviennent une instance par `Window` (type interne si `main` doit le nommer), annulées avec elle ; l'API statique de `Screenshot` prend la fenêtre au lieu de son `windowId`.
- **`Shader.MATRIX_BUFFER`** : remplacé par `MemoryStack.stackPush()` (propre au thread, sans allocation sur le tas).

## Étapes (un commit chacune)
0. **Cache commun (thread, valeur)** — refactor sans changement de comportement : une classe interne (ex. `utils/internal/ThreadValue<T>` ou dans le package `internal` le plus proche de ses utilisateurs ; statut `INTERNAL`) qui porte le `ThreadLocal` et l'entrée immuable (thread, valeur) lue sans `ThreadLocal` dans le cas courant : `get`/`getOrNull`/`set` (et la portée qui restaure la précédente si `Views` et `Engine.bind` la partagent) ; `Views` et `Engine.current()`/`bind` l'utilisent. Tests : `ThreadValueTest` (sans GL : aucune valeur sur un thread neuf, deux threads gardent chacun la leur, entrée du cache d'un autre thread ignorée, portée restaurée et imbriquée) ; `EngineCurrentTest`, `ViewsTest` inchangés et verts. Aucune allocation ajoutée sur la lecture (vérifier avec `Allocations` si un test le permet sans GL). Fusionnable seule.
1. **Contexte courant par thread** — `GLContext` : `current` → la classe commune de l'étape 0, `makeCurrent`, `destroy`, `setVsync` (rétablit le précédent du thread). `LIVE` reste statique à cette étape. Tests : la logique est couverte par `ThreadValueTest` ; un test GL du kit vérifiera le contexte courant à l'étape 5. Vérification : `mvn -o -q test`, puis `python tools/scenario.py "scene MultiWindowScene" wait-loaded "input M" "?gl summary"`. Fusionnable seule.
2. **Groupe de partage et suivi des objets** — `GLShareGroup` ; `GLContext` : `group()`, `createRoot` crée le groupe, `ofWindow(name, handle, root)` rejoint le groupe de la racine (adapter `ContextManager`/`Window.createNewWindow`) ; `live()` et `hasSeveralWindows()` deviennent des méthodes du groupe (`GLResources.process` prend le groupe de son moteur) ; `GenDeleteResources` sur le groupe courant (garde, ERROR des ids inconnus), suppression de `Init`/`Count`/`Describe`/`DescribeAll` et de l'appel dans `Engine` ; `GLObjectCounts` + `GLResources.objects()` ; WARNING de fin de groupe ; migration de `GLGenCom` (`glObjects` et `glContexts` du moteur de la commande, mêmes clés JSON), `StatsGenCom`, `SceneManager`, `SharedMeshTest`, `TextureUnloadGLTest`. Tests sans GL `GLShareGroupTest` : ajout/retrait par type, id inconnu = ERROR sans retrait, comptes, contextes du groupe, rapport de fin (WARNING qui compte par type, rien sans objet restant). Vérification : `leakcheck MultiWindowScene`, `leakcheck GLLoading`, test de fumée de la démo (aucun nouveau WARNING à l'arrêt ; corriger ce que le moteur laisse).
3. **Envoi des textures et débit par groupe** — `TextureUploader` instance du groupe (mode, PBO, compteurs, `describe`), `Texture` lit et met à jour le débit du groupe de son contexte ; `Engine` pose le mode d'`EngineConfig` sur le groupe du moteur ; `TextureUploadGenCom`, `KitEngineAccess` (par la configuration), `TexturePlaceholders`, `TextureUploadBench` ; `ETextureUploadTest` sur une instance (sans GL : mode, `null` → `DIRECT`, `describe` sans PBO). Vérification : `python tools/scenario.py "scene GLLoading" "textureupload pbo" wait-loaded "?textureupload"` (compteurs non nuls), puis `textureupload bench`.
4. **Captures par fenêtre et tampon de matrice** — files de `Screenshot` par `Window` (`Context.captureIfRequested`, `Window` à sa destruction, `ScreenshotGenCom`, `KitGraphicsAccess`) ; `Shader` : `MemoryStack` pour `glUniformMatrix4fv`. Tests : `ScreenshotRequestsTest` adapté (deux fenêtres, annulation de l'une seulement), `ScreenshotGLTest` inchangé et vert ; allocations du chemin de dessin inchangées (`BatchStress2DGLTest`). Vérification : `python tools/scenario.py "scene Scene2D" wait-loaded "screenshot"`.
5. **Test GL de deux groupes** — test du kit `GLShareGroupsGLTest` (`mightylib-test/src/test`) : sur le thread du test, une seconde racine cachée créée à la main (`GLContext.createRoot()`) ; objets créés sous chaque groupe comptés séparément (`GLObjectCounts` du moteur inchangé par la seconde racine) ; `makeCurrent` change le groupe vu par `GenDeleteResources` ; suppression sous le mauvais groupe = ERROR annoncée (problèmes du kit) et objet toujours compté ; seconde racine détruite avec un objet restant = WARNING annoncé ; contexte du moteur rendu courant à la fin. Ajouter le test à la liste de `CLAUDE.md` à l'étape 6.
6. **Docs** — voir « Documents à mettre à jour ». Ne pas supprimer ce plan.

## Démo
Aucune nouvelle scène : `MultiWindowScene` (plusieurs fenêtres d'un groupe), `GLLoading` (envoi par bandes, `textureupload pbo`) et le test de fumée couvrent le comportement. Deux moteurs à fenêtres dans une démo relèvent de la ligne « Acceptation » de `current.md`.

## Documents à mettre à jour à la fin
- `architecture.md` : « Threads » (garde de `GenDeleteResources` = contexte courant du thread), « Moteur et vue courante » (« Gardés statiques » : retirer `GenDeleteResources`, `Screenshot`, `TextureUploader`), « Ressources GPU » (groupe de partage, `GLResources.objects()`, ERROR des ids inconnus, WARNING de fin, envoi et débit par groupe, captures par fenêtre), au présent.
- `debug-tools.md` : `gl`, `stats`, `textureupload` (par moteur), si leur texte change.
- `decisions.md` : « Un moteur de test par JVM » (l'état GL n'est plus statique), « Envoi des textures » si le texte cite le statique.
- `current.md` : supprimer la ligne « État GL » ; ses « À décider » sont tranchés (groupe = moteur, état dans le groupe).
- `CLAUDE.md` : tests couverts (`ThreadValueTest`, `GLShareGroupTest`, `GLShareGroupsGLTest`, `ETextureUploadTest`, `ScreenshotRequestsTest` adapté).
- `later.md`, `futur-discussion.md` : rien de prévu ; y noter ce qui serait découvert hors sujet.
- Supprimer ce plan (discussion B).

## Hors périmètre
- `Logger.isGLErrorCheck()` et le moteur des messages du pilote (`GLContext.SendDebugMessage`) : ligne « Journal » de `current.md`.
- `MainLoop.mode`, `Window.hiddenWindows`, GLFW partagé entre moteurs, boucle commune : ligne « GLFW partagé ».
- Deux moteurs à fenêtres dans le kit ou la démo : ligne « Acceptation ».
- Tests GL en parallèle : ligne « Tests GL en parallèle ».

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 0 à 5 : Claude Opus 5.5, effort `high` (cache lu à chaque dessin, chemin chaud du dessin, modèle durable du groupe, nombreux appelants à migrer sans casser les tests GL).
- Discussion A, étape 6 (docs) : Claude Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff transversal à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/etat-moteur-gl.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/etat-moteur-gl`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`MultiWindowScene` : M, T, C puis fermer chaque fenêtre, aucun WARNING `gl` ; `GLLoading` en `textureupload pbo` ; capture `screenshot` d'une sous-fenêtre). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/etat-moteur-gl`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** (un commit par étape) : `ThreadValue` (cache (thread, valeur) commun à `Views`, `Engine.current()` et au contexte GL courant) ; contexte GL courant par thread ; `GLShareGroup` (contextes, objets partagés suivis par type, états du groupe), `GenDeleteResources` sur le groupe du contexte courant (garde toujours active, ERROR des ids inconnus, `Init`/`Count`/`Describe`/`DescribeAll` supprimés), `GLObjectCounts` par `GLResources.objects()`, WARNING de fin de groupe ; `TextureUploader` et débit des bandes par groupe ; captures par fenêtre (`ScreenshotRequests`), `Screenshot.request(…, Window)` ; matrices de `Shader` par `MemoryStack` ; test GL du kit `GLShareGroupsGLTest` ; docs.

**Écarts au plan et raisons** :
- L'envoi des textures n'est pas un champ de `GLShareGroup` mais un **état du groupe** (`IGLGroupState`, `GLShareGroup.state(classe, fabrique)`, créé au premier usage, `groupEnding` à la fin du groupe) : `graphics/internal` ne dépend pas de `resources/texture` et `TextureUploader` n'a pas de constructeur public. `TextureUploader.of(GLResources)` (public, `null` sans fenêtre) sert la commande ; `current()`/`ofGroup` (package) servent `Texture`, `TexturePlaceholders` et le banc. Le débit mesuré est dans le `TextureUploader` (même état).
- Mode initial : posé par `Engine.setupWindow` sur le groupe juste après la création de la fenêtre principale (le groupe ne connaît pas la configuration). Un groupe recréé plus tard (racine recréée après la dernière fenêtre) repartirait en `DIRECT` : cas que le moteur ne produit pas aujourd'hui (il s'arrête avec sa fenêtre principale).
- Fin du groupe : `destroyRoot` rend la racine courante, les états suppriment leurs objets (PBO de l'envoi) **puis** le WARNING compte ce qui reste (les PBO de l'envoi ne sont pas comptés comme fuite).
- Captures : le type interne est dans `graphics/internal` (`ScreenshotRequests`, avec la lecture des pixels et l'écriture des PNG déplacées de `Screenshot`), atteint par `MainAccess.window().screenshots(window)` ; `ScreenshotRequestsTest` déplacé dans `graphics/internal`.
- `textureupload` sans fenêtre répond « No window » (avant : le mode statique).
- Constat du test GL : deux groupes peuvent donner le même numéro à deux objets ; une suppression dans le mauvais groupe qui tombe sur un id suivi supprime ce dernier (écrit dans `architecture.md`).

**Vérifié** : `mvn -o -q test` à chaque étape, `mvn -o -q package` à la fin (démo contre les jars) ; `python tools/manual.py build` (Javadoc avec doclint) ; en jeu par `scenario.py` : `MultiWindowScene` (M, T, C, `gl summary`, aucun problème), `leakcheck MultiWindowScene` et `leakcheck GLLoading` (aucune fuite, aucun WARNING à l'arrêt), `textureupload pbo` + `GLLoading` (24 bandes, 96 Mo) et `textureupload bench`, `screenshot` dans `Scene2D`.

**À vérifier à la main** : `MultiWindowScene` : M, T, C puis fermer chaque fenêtre (Échap dans chacune), aucun WARNING `gl` (console ou `problems`) ; `GLLoading` lancé après `textureupload pbo` : chargement normal, `textureupload` montre des bandes ; `screenshot` d'une sous-fenêtre (`MultiWindowScene`, fenêtre ciblée par la console) : le PNG est celui de la sous-fenêtre.
