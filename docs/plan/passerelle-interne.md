# Passerelle interne : aucun membre interne dans l'API publique

**Statut : validé.** Premier objectif du gros point « Manuel et documentation de l'API » (`docs/current.md`) : prérequis de la Javadoc publique.

Décisions prises :
- Les 38 membres `@API(status = INTERNAL)` des 14 types exportés sortent de l'API publique ; règle durable : **aucun membre `INTERNAL` dans un type exporté**.
- Au cas par cas, dans cet ordre : package-private si tous les appelants sont dans le package ; sinon déplacé dans un type d'un package `internal` ; sinon accès façon JDK.
- Accès façon JDK : une classe d'accès par package propriétaire, dans son package `internal`, renseignée par le propriétaire.
- Types LWJGL (`Icon.getBuffer`, `SoundDataType.readVorbis`) : hors de l'API, comme les autres.
- `IConsoleService.getLog()` retiré de l'interface : le journal de la console n'appartient qu'à l'`Engine`.
- `InputSimulation.UNTIL_RELEASE` devient une constante publique du package `inputs` ; le kit gagne `mouseHold`/`mouseRelease`.
- Le kit gagne une capture publique d'un dessin hors écran ; la démo (tests compris) n'utilise plus aucun type ni membre interne.
- Garde : `ApiStatusTest` vérifie par réflexion les signatures publiques des types exportés ; `-Xlint:exports` réactivé (alerte, pas `-Werror`).

## Pour démarrer
- Lire : `docs/architecture.md`, « API publique » ; `docs/decisions.md`, « Modules Java (JPMS)… » et « Kit de test des jeux dans un module à part » ; `docs/current.md`, objectif « Passerelle interne » ; `CLAUDE.md`, « Conventions de code » (API publique).
- Branche de sujet depuis `dev` : `feature/api-internal-gateway`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; la frontière bibliothèque/démo change : lancer aussi `package` (démo compilée contre les jars). Vérifier en jeu avec `tools/scenario.py` (dont `--modulepath`, qui lance la démo en module), en prévenant l'utilisateur.

## Contexte : ce qui existe
- **Statuts** : `@API` d'apiguardian par `package-info.java` ; un package est `INTERNAL` ⇔ il s'appelle `internal` (`ApiStatusTest`) ; `module-info` exporte tout le reste (`ModuleDescriptorTest`). Le compilateur tient la frontière pour un module qui lit la bibliothèque, mais pas pour les membres publics de types exportés.
- **Membres `INTERNAL` des types exportés** (au 2026-11-30, `grep -rn "status = INTERNAL" mightylib/src/main/java` hors `package-info`) et leurs appelants hors de leur package (relevé approximatif par motif, à reconfirmer à l'étape 1) :

  | Type (package) | Membres | Appelants hors du package |
  |---|---|---|
  | `Engine` (`main`) | `consoleLog()`, `problems()`, `logFile()` | `utils.enginecommand.internal`, kit (`mightylib.test`) |
  | `Window` (`main`) | `createNewWindow(GLContext)`, `getGLContext()` | `utils.enginecommand.internal` (`getGLContext`) |
  | `PlayerData` (`main`) | `awaitPending`, `shutdown`, `pending`, `failures` | `utils.enginecommand.internal` (`pending`, `failures`) |
  | `Console` (`console`) | constructeur, `getLog()` | `main` (constructeur) |
  | `IConsoleService` (`console`) | `getLog()` | `utils.enginecommand.internal` |
  | `GLResources` (`graphics`) | `setStrict`, `isStrict`, `shared` ; implémente `resources.internal.IGLElementSink` | `main`, `resources`, `graphics.internal`, `batch.internal`, `resources.cubemap`, `resources.texture` |
  | `GenDeleteResources` (`graphics.utils`) | `DeleteVertexArrays`/`DeleteFramebuffers`/`DeleteRenderBuffers(GLContext, …)` | `renderer._2D`, `batch.internal` |
  | `Material` (`graphics.renderer`) | `batchPart(BatchStateTable)` | `renderer._2D.batch`, kit |
  | `DrawBatch2D` (`renderer._2D.batch`) | constructeur, `stateTable`, `triangles` ×2, `cullBounds`, `barrier`, `discard`, `endView`, `describe` | `batch.internal`, `renderer`, `console`, `main`, `scenes`, `resources`, kit, test de la démo (`endView`) |
  | `ViewCullBounds` (`renderer._2D.batch`) | `clear(model, owner)`, `pixelToWorld` | aucun dans le code principal (`pixelToWorld` : un test de `renderer._2D.shape`) |
  | `DebugDraw2D` (`graphics.debug`) | constructeur, `updateStarted`, `drawFrame`, `delete` | `main`, `scenes`, kit |
  | `Resources` (`resources`) | `loaders()`, `setGLElementSink(IGLElementSink)` | `main`, `resources.internal`, tests de `registry` |
  | `Icon` (`resources.texture`) | `getBuffer()` (`GLFWImage.Buffer`) | `main` |
  | `SoundDataType` (`sounds`) | `readVorbis(…, STBVorbisInfo, …)` | `resources.sound.decoder` |

- **Types publics qui implémentent une interface interne** : `GLResources` (`IGLElementSink`), `CubeMapPlaceholders` (`resources.cubemap`) et `TexturePlaceholders` (`resources.texture`) (`graphics.internal.IGLSharedState`).
- **Constante interne dans une API publique** : `inputs.internal.InputSimulation.UNTIL_RELEASE`, citée par les méthodes de simulation de `MouseManager.simulateButton`, `KeyboardManager`, `Gamepad`, `IInputManager`, `InputManager`, et utilisée par `SceneRunner` (`press`, `key`) et `GamepadGenCom`.
- **Démo** : `VectorShapes2DTest` importe `InputSimulation` (`mouse.simulateButton(GLFW_MOUSE_BUTTON_RIGHT, InputSimulation.UNTIL_RELEASE)`) ; `TileMapBatchGLTest` importe `graphics.internal.GLContext` (`setViewport`, `ClearColorAndDepth`, `forgetTexture`) et appelle `DrawBatch2D.endView()` pour rendre un dessin dans son propre framebuffer.
- **Kit** : `SceneRunner` a `hold`/`release`/`keyHold`/`keyRelease`, `click`, `capture()` (fenêtre) ; ses tests ont `BatchPictures.Capture` (`mightylib-test/src/test/java/…/test/BatchPictures.java`), capture d'un dessin hors écran. Le kit est classpath seulement et a ses ponts dans les packages du moteur (`KitEngineAccess`, `KitTimeAccess`, `KitInputAccess`) : il atteint le package-private et les packages `internal`.
- **Alerte** : `pom.xml` (racine) coupe `-Xlint:exports` (`<arg>-Xlint:-exports</arg>`, commentaire qui renvoie à `current.md`).
- **Tests de garde existants** : `ApiStatusTest`, `ModuleDescriptorTest`, `ExtensionFieldsTest`, `PublicFieldsTest`, `KitApiTest` (types publics du kit).
- **Modèle externe** : `jdk.internal.access.SharedSecrets` du JDK (membre package-private, interface d'accès dans un package non exporté, renseignée par le propriétaire à son initialisation de classe, qui force cette initialisation si besoin) ; JUnit 5 garde des membres publics `@API(INTERNAL)` (notre état actuel) ; Javadoc `@hidden` ne cache que la documentation.

## Décisions
- **Règle** : aucun membre (méthode, constructeur, champ) d'un type exporté n'a le statut `INTERNAL` ; aucune signature publique ou `protected` d'un type exporté (paramètres, retour, exceptions, supertypes, arguments génériques, champs) ne nomme un type d'un package `internal` ni d'un module lu sans `requires transitive`. Pourquoi : un jeu, un mod ou un projet tiers ne voit que l'API ; le moteur change ses rouages librement ; la Javadoc publique n'a rien à cacher.
- **Ordre de traitement d'un membre** : 1) package-private si tous ses appelants (code, tests et ponts du kit dans le même package) sont dans son package ; 2) déplacé dans un type d'un package `internal` s'il n'a rien à faire dans le type public (rouage, type LWJGL) ; 3) sinon accès façon JDK.
- **Accès façon JDK** : une classe `final` par package propriétaire, dans son package `internal` (noms à fixer, par exemple `main.internal.MainAccess` pour `Engine`, `Window`, `PlayerData`) ; elle porte une interface (les opérations, avec l'instance en premier paramètre) et un champ statique renseigné une seule fois par le bloc statique du propriétaire (implémentation privée imbriquée, qui voit le package-private) ; la lecture force l'initialisation du propriétaire si le champ est vide (`Class.forName(nom, true, chargeur)`), cas des utilitaires statiques comme `GenDeleteResources`. Sans état : compatible avec le futur « État par moteur ».
- **Interfaces internes implémentées par des types publics** : remplacées par un objet privé (composition) qui implémente l'interface, remis au moteur par l'accès du package.
- **Console** : `IConsoleService.getLog()` supprimé ; le constructeur de `Console` reçoit le journal par l'accès de `console` ou est remplacé par une fabrique interne ; les commandes lisent le journal par `Engine` (accès de `main`).
- **Simulation d'entrées** : `UNTIL_RELEASE` devient une constante publique du package `inputs` (par exemple `IInputManager.UNTIL_RELEASE`), commentaires des cinq types mis à jour ; `InputSimulation` garde sa logique, en interne, et lit cette constante. `SceneRunner.mouseHold(button)`/`mouseRelease(button)`, à l'image de `keyHold`/`keyRelease`.
- **Capture d'un dessin dans le kit** : API publique tirée de `BatchPictures.Capture` (par exemple `SceneRunner.captureDrawing(Runnable dessin)` → `CapturedImage`, rendu hors écran à la taille virtuelle de la fenêtre, lot 2D terminé, état GL rendu) ; `BatchPictures` s'en sert ; `KitApiTest` mis à jour.
- **Garde** : `ApiStatusTest` ajoute deux vérifications par réflexion sur les types des packages exportés : aucune annotation `@API(status = INTERNAL)` sur un membre ; aucune signature publique ou `protected` qui nomme un type interne ou non transitif. Pendant la migration, une liste d'exceptions nommées, qui doit être vide à la fin (le test échoue si une exception listée n'existe plus, pour qu'elle soit retirée avec le membre).
- **`-Xlint:exports`** réactivé dans le `pom.xml` (alerte, sans `-Werror`, qui ferait échouer les autres alertes) ; la compilation n'en donne plus aucune.

## Étapes (un commit chacune)
1. **Garde et relevé** : `ApiStatusTest` (deux vérifications ci-dessus) avec la liste d'exceptions = l'état actuel ; relevé exact des appelants (compilation avec `-Xlint:exports` en local, script dans `tools/scripts/`, non versionné) ; classement de chaque membre (package-private, type interne, accès), noté dans le « Bilan ». Peut être fusionnée seule.
2. **Simulation d'entrées** : constante publique, commentaires, `InputSimulation`, `SceneRunner`, `GamepadGenCom` ; `SceneRunner.mouseHold`/`mouseRelease` ; `VectorShapes2DTest` passe par le kit. Tests : un test du kit (bouton maintenu jusqu'au relâchement, à l'image de ceux de `keyHold`), `KitApiTest`. Peut être fusionnée seule.
3. **Capture d'un dessin** : API du kit, `BatchPictures` dessus, `TileMapBatchGLTest` réécrit sans `GLContext` ni `endView`. Tests : un test GL du kit (dessin connu capturé au pixel, état GL rendu : viewport, framebuffer), `KitApiTest` ; `TileMapBatchGLTest` et `DrawBatch2DGLTest` toujours verts.
4. **Package-private** : les membres dont tous les appelants sont dans leur package (premier candidat d'après le relevé : `ViewCullBounds.clear`, `pixelToWorld` ; à reconfirmer). Exceptions retirées de la garde.
5. **Types LWJGL** : `Icon.getBuffer` et `SoundDataType.readVorbis` déplacés dans des types de packages `internal` (lecture Vorbis à côté de son seul appelant `resources.sound.decoder` ou dans `sounds.internal` ; tampon de l'icône lu par `main` par l'accès de `resources.texture` ou par un type interne). Tests du son muet et des icônes toujours verts.
6. **Console et `main`** : `IConsoleService.getLog` supprimé, constructeur de `Console`, `Engine.consoleLog`/`problems`/`logFile`, `Window`, `PlayerData` par l'accès de `main` (et de `console`) ; commandes générales et kit adaptés.
7. **Graphismes et ressources** : `GLResources` (dont `IGLElementSink` par composition), `CubeMapPlaceholders`, `TexturePlaceholders` (`IGLSharedState` par composition), `GenDeleteResources`, `Resources`, `Material.batchPart`. Peut être coupée en deux commits (`graphics`, puis `resources`).
8. **Lot 2D et dessins de debug** : `DrawBatch2D`, `ViewCullBounds` (reste), `DebugDraw2D` par l'accès de leur package ; appelants (`console`, `main`, `scenes`, `resources`, `batch.internal`) et kit adaptés.
9. **Fin** : liste d'exceptions de la garde vide (et supprimée), `-Xlint:exports` réactivé (commentaire du `pom.xml` retiré), compilation sans alerte `exports` ; `mvn -o -q package` ; démo lancée en module (`scenario.py --modulepath "scene Scene2D" wait-loaded "?gl summary"`) ; docs.

À chaque étape : `mvn -o -q test` (GL compris) ; aux étapes 2, 3 et 9 : `package`. Comportement inchangé : aucune vérification en jeu particulière en dehors de l'étape 9 et d'un passage par la console (ouvrir la console, `problems`, `log`, `batch`, `debugdraw`) après les étapes 6 et 8.

## Démo
Aucune scène nouvelle : le changement ne modifie aucun comportement. Les deux tests de la démo deviennent des exemples d'usage du kit.

## Documents à mettre à jour à la fin
- `architecture.md`, « API publique » : plus aucun membre `INTERNAL` dans un type exporté ; classes d'accès par package (forme, initialisation) ; garde de `ApiStatusTest` ; `UNTIL_RELEASE` public ; capture d'un dessin du kit (section du kit).
- `decisions.md`, « Modules Java (JPMS)… » : remplacer « Acceptés : des membres publics de types exportés exposent un type interne… » par la règle et l'ordre de traitement (package-private, type interne, accès façon JDK) avec le pourquoi.
- `CLAUDE.md` : « Conventions de code » (« seul un membre d'un type exporté s'annote `@API(status = INTERNAL)` » devient : aucun membre `INTERNAL`, accès par la classe d'accès du package) ; liste des tests couverts (`ApiStatusTest` : signatures ; `KitApiTest` ; capture d'un dessin ; `mouseHold`).
- `bonnes-pratiques.md`, point 14 si la liste de relecture cite les membres `INTERNAL`.
- `current.md` : supprimer l'objectif « Passerelle interne ».
- `pom.xml` : commentaire de `-Xlint:exports`.
- Supprimer ce plan (`/pr-ml`).

## Hors périmètre
- Javadoc publique et `@hidden` : objectif « Javadoc de l'API publique » de `current.md`.
- Modules automatiques (`jbox2d.library`, `jlayer`, `opensimplex`) : « Distribution et versions » de `later.md`.
- Tests de la bibliothèque et du kit sur le chemin de modules : « Kit de test : suites » de `later.md`.
- État statique des accès : « État par moteur » de `later.md` (les classes d'accès sont sans état, rien à reprendre).

## Questions restantes
Aucune. Fixé à l'étape 1 : constante `inputs.Simulation.UNTIL_RELEASE` (petite classe publique `final`) ; une classe d'accès par package propriétaire, nommée `<Package>Access` dans son package `internal` (`main.internal.MainAccess`, `console.internal.ConsoleAccess`…, nouveau package `internal` si besoin) ; apiguardian passe en `requires static transitive` à l'étape 9 (comme JUnit 5 : `-Xlint:exports` alerte sinon sur les 6 annotations `@API` de type qui restent ; un jeu compile toujours sans apiguardian), `ModuleDescriptorTest` mis à jour.

## Modèles recommandés
- Discussion A, étapes 1 à 3 (garde par réflexion, API du kit) : Claude Opus 5.5, effort `high` (conception de la garde et d'une API publique du kit).
- Étapes 4 à 8 (migration membre par membre selon le modèle fixé) : Claude Sonnet 5.5, effort `medium` ; repasser sur Opus 5.5 `high` si la forme des classes d'accès se révèle délicate (initialisation, kit) à l'étape 6, la première qui en crée.
- Étape 9 (docs, vérifications) : Claude Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff transversal à relire au regard de la règle).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/passerelle-interne.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/api-internal-gateway`. Premier commit : les changements de docs non commités du dépôt principal (`current.md`, `later.md`, `CLAUDE.md`, `decisions.md`, `pom.xml` : point « Manuel et documentation de l'API » dans `current.md`), puis ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (console : `problems`, `log`, `batch`, `debugdraw` ; démo en module par `scenario.py --modulepath` ; scènes `Scene2D`, `VectorShapes2D`, `TileMap*`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/api-internal-gateway`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Étape 1 — garde et relevé
- `ApiStatusTest` : `noInternalMemberInExportedTypes` (aucun `@API(status = INTERNAL)` sur un membre d'un type d'un package exporté) et `publicSignaturesNameOnlyVisibleTypes` (types visibles des packages exportés : supertypes, paramètres de type, membres publics ou `protected` d'un type extensible ; tout type nommé est d'un package exporté, ou d'un module de la fermeture des `requires transitive` du `module-info` compilé, module d'un jar retrouvé par `ModuleFinder`). Listes `INTERNAL_MEMBERS_TO_MOVE` (37 noms, les deux `triangles` en un) et `SIGNATURES_TO_MOVE` (21 noms) ; un nom listé sans problème restant fait échouer le test.
- Relevé exact : `tools/scripts/internal_callers.py` (non versionné ; pool de constantes de `javap -v` de toutes les classes, tests et kit compris) ; `-Xlint:exports` en local donne les mêmes 21 signatures, plus 44 alertes sur `org.apiguardian.api.API` (module `requires static`, non transitif) : les 38 membres `INTERNAL` et **6 annotations de type** qui resteront (`Material`, `IShaderService`, `IColorService`, `StrokeGeometry`, `Stroker`, `Tweening`).
- Classement (appelants hors du package entre parenthèses) :
  - package-private (étape 4) : `GLResources.isStrict`, `PlayerData.awaitPending`/`shutdown`, `Window.createNewWindow` (aucun) ; `ViewCullBounds.pixelToWorld` (un test de `renderer._2D.shape`, à déplacer) ; `Console.getLog` disparaît avec `IConsoleService.getLog` (étape 6).
  - type interne : `Icon.getBuffer` (`main`), `SoundDataType.readVorbis` (`resources.sound.decoder`) (étape 5) ; `GenDeleteResources.Delete…(GLContext, …)` (`graphics.renderer`, `renderer._2D`, `batch.internal` ; n'utilisent que `GLContext` : vers `graphics.internal`, étape 7).
  - accès : `Engine.consoleLog`/`problems`/`logFile`, `Window.getGLContext`, `PlayerData.pending`/`failures` (`utils.enginecommand.internal`, test de `resources`) ; `Console` constructeur (`main`) ; `GLResources.setStrict` (`main`), `shared` (`graphics.internal`, `batch.internal`, `resources.cubemap`, `resources.texture`) ; `Resources.loaders` (`resources.internal`), `setGLElementSink` (`main`) ; `Material.batchPart` (`batch`, tests du kit) ; `DrawBatch2D` constructeur (`batch.internal`, tests du kit), `stateTable` (`renderer`, tests du kit), `triangles`/`barrier`/`discard`/`describe` (`batch.internal`), `cullBounds` (`renderer`), `endView` (`console`, `main`, `scenes`, tests du kit et de la démo) ; `ViewCullBounds.clear` (`renderer`) ; `DebugDraw2D` constructeur/`updateStarted`/`drawFrame`/`delete` (`main`, `scenes`, tests du kit).

### Étape 2 — simulation d'entrées
- `inputs.Simulation.UNTIL_RELEASE` (classe publique `final`) ; `InputSimulation` la lit, commentaires des cinq types et commandes générales à jour. `SceneRunner.mouseHold`/`mouseRelease` ; `VectorShapes2DTest` glisse par le kit. Test du kit : `SceneRunnerTest.aMouseButtonIsHeldUntilReleased` (bouton enfoncé à chaque frame jusqu'au relâchement, appuyé une fois). `package` vert.

### Étape 3 — capture d'un dessin
- `SceneRunner.captureDrawing(Runnable)` et `captureDrawing(int fond, Runnable)` → `CapturedDrawing` (nouveau type public du kit : `image()`, `alpha()`, `background()`, `drawnPixels()`, `assertMatches(attendu, tolérance, quoi)`, `DEFAULT_BACKGROUND`), dessin dans la vue de la scène, framebuffer à la taille virtuelle de la fenêtre (`KitGraphicsAccess.drawOffscreen` : couleur RGBA8, **profondeur et stencil** en plus de l'ancienne capture des tests, comme une fenêtre), lot 2D terminé par `endView`, framebuffer lié, viewport et couleur d'effacement rendus même si le dessin lève. Écart : `CapturedDrawing` plutôt qu'un `CapturedImage` (RVB seulement) parce que les tests du lot comparent aussi l'alpha.
- `BatchPictures.Capture` réduit à une enveloppe de `captureDrawing` ; les tests du kit qui lisaient des `ByteBuffer` lisent des `CapturedDrawing`. `TileMapBatchGLTest` et `BatchStress2DGLTest` de la démo passent par le kit : la démo n'importe plus aucun type interne ni membre `INTERNAL`.
- Tests : `DrawingCaptureGLTest` (marque au pixel en haut à gauche, alpha opaque, fond donné, état GL rendu : framebuffer, viewport du contexte et de GL, couleur d'effacement, cache = GL ; dessin qui lève), `KitApiTest` (`CapturedDrawing`). Référence `VectorShapeBatch-mixed` inchangée et verte. `package` vert.

### Étape 4 — package-private
- `GLResources.isStrict`, `PlayerData.awaitPending`/`shutdown`, `Window.createNewWindow`, `ViewCullBounds.pixelToWorld` : package-private. `ShapeCullBoundsTest` (package `shape`) passe par `CullBoundsForTests` (tests, package `batch`). Tests verts.

### Étape 5 — types LWJGL
- `SoundDataType` (seulement `readVorbis` et sa constante) supprimé : `readVorbis` et `DECODE_CHUNK_SAMPLES` package-private dans `OggDecoder`, son seul appelant ; `SoundDecodingTest` suit dans `resources.sound.decoder`.
- Écart : `Icon` garde ses pixels RGBA (`getPixels()`, `ByteBuffer` en lecture seule, `null` avant chargement) au lieu d'un `GLFWImage.Buffer` ; `Window.setIcon` construit l'image GLFW le temps de l'appel (GLFW copie les pixels), WARNING si l'icône n'est pas chargée. Plus simple qu'un type interne ou un accès : la donnée de l'icône n'a rien de LWJGL. Tests verts ; icône vérifiée en jeu avec l'étape 6.

### Étape 6 — console et `main`
- Forme des accès : `utils.internal.AccessSlot<T>` (renseigné une seule fois par le bloc statique du propriétaire, deuxième `set` refusé ; `get` initialise le propriétaire si besoin, erreur nommée s'il n'a rien renseigné) ; une classe `<Package>Access` par package propriétaire, une interface par type propriétaire (`IEngineAccess`, `IWindowAccess`, `IPlayerDataAccess` dans `main.internal.MainAccess` ; `IConsoleAccess` dans `console.internal.ConsoleAccess`), lecture `MainAccess.engine().consoleLog(engine)`, implémentation imbriquée privée (ou référence de méthode) dans le propriétaire.
- `Engine.consoleLog`/`problems`/`logFile`, `Window.getGLContext`, `PlayerData.pending`/`failures`, `Console.getLog` : package-private ; constructeur de `Console` privé, créé par `ConsoleAccess` (`EnginePlugin`) ; `IConsoleService.getLog` supprimé (`console copy` lit le journal de l'`Engine`). Commandes générales et `ConfigDataLayersTest` par `MainAccess`.
- Tests : `AccessSlotTest` (propriétaire initialisé par la lecture, une seule fois, propriétaire muet, accès du moteur renseignés sans GL), tout vert. En jeu (`scenario.py`, `Scene2D`) : `console log 3`, `console copy 2`, `problems`, `log file`, `log level`, `playerdata`, `windows` répondent, 0 problème.

### Étape 7 — graphismes et ressources
- `GraphicsAccess` (`graphics.internal`) : `setStrict`, `shared`, `elementSink` de `GLResources`, qui n'implémente plus `IGLElementSink` (objet interne privé, remis à `Resources` par l'`Engine`) ; `acquire`/`release` restent publics (API des scènes, utilisée par la démo), `fallbackDataLoaded`/`dataReloaded` package-private.
- `ResourcesAccess` (`resources.internal`) : `loaders`, `setGLElementSink` de `Resources`. `RendererAccess` (nouveau package `graphics.renderer.internal`) : `Material.batchPart` (`DrawBatch2D`, `RectangleBatchGLTest`).
- Écart : `CubeMapPlaceholders` et `TexturePlaceholders` deviennent package-private (seuls leurs packages s'en servent) plutôt qu'une composition. `GenDeleteResources.Delete…(GLContext, …)` remplacés par `GLContext.deleteVertexArray`/`deleteFramebuffer`/`deleteRenderbuffer` (suppression dans le contexte propriétaire : rouage du contexte) ; la règle « créer/détruire via `GenDeleteResources` » de `CLAUDE.md` est à nuancer (étape 9).
- `AccessSlotTest` couvre les nouveaux accès ; tout vert.

### Étape 8 — lot 2D et dessins de debug
- `BatchAccess` (`batch.internal`) : `IDrawBatchAccess` (constructeur, `stateTable`, `triangles` avec région, `cullBounds`, `barrier`, `discard`, `endView`, `describe`) et `IViewCullBoundsAccess` (`clear`) ; `DebugAccess` (nouveau package `graphics.debug.internal`) : constructeur, `updateStarted`, `drawFrame`, `delete` de `DebugDraw2D`. Membres package-private ; appelants (`console`, `main`, `scenes`, `graphics.renderer`, `batch.internal`), kit (`SceneRunner.captureDrawing`, tests du lot et des dessins de debug) et tests de la bibliothèque (`CullBoundsForTests.cleared`, `DebugDrawComTest`) adaptés.
- Listes d'exceptions de la garde vides. Tests verts. En jeu (`Scene2D`) : `batch` (mode, appels, culling), `debugdraw`, `debugdraw on`, `console log` répondent, 0 problème.

### Étape 9 — fin
- Listes d'exceptions de `ApiStatusTest` supprimées (les deux vérifications exigent zéro problème) ; `-Xlint:exports` actif dans le `pom.xml` (commentaire réécrit) ; apiguardian `requires static transitive` (`ModuleDescriptorTest`) : la compilation de `mightylib` ne donne plus aucune alerte. `mvn -o package` vert (1569 tests de la bibliothèque, 184 du kit, 101 de la démo). Démo en module : `scenario.py --modulepath` (`Scene2D` : `gl summary`, `problems` ; `VectorShapes2D` : `batch`), 0 problème.
- Docs : `architecture.md` (packages `internal`, classes d'accès, garde, apiguardian, `captureDrawing`/`CapturedDrawing`, `mouseHold`, `Simulation.UNTIL_RELEASE`, suppression par `GLContext`), `decisions.md` (règle et ordre de traitement, pourquoi), `CLAUDE.md` (conventions, tests couverts, règle `GenDeleteResources` nuancée), `bonnes-pratiques.md` (point 7), `current.md` (objectif retiré), `licence.md` (`OggDecoder.readVorbis`). Plan gardé (supprimé par `/pr-ml`).

### Écarts au plan (résumé)
- `SoundDataType` supprimé (`readVorbis` package-private dans `OggDecoder`) ; `Icon.getPixels()` (RGBA) au lieu d'un type interne.
- `GenDeleteResources.Delete…(GLContext, …)` → `GLContext.delete…` ; placeholders package-private au lieu d'une composition.
- Capture : nouveau type `CapturedDrawing` (couleurs + alpha) ; framebuffer avec profondeur et stencil.
- Un `AccessSlot` commun aux classes d'accès ; nouveaux packages `graphics.renderer.internal` et `graphics.debug.internal`.
- apiguardian transitif (décidé avec l'utilisateur à l'étape 1).
- Toutes les étapes faites sur Opus 5.5 (confirmé par l'utilisateur).

### À vérifier à la main
- Console en jeu : ouvrir la console (overlay) dans `Scene2D`, taper `problems`, `log level`, `batch`, `debugdraw on` (dessins visibles), `console copy 3` (presse-papiers).
- Démo en module : `python tools/scenario.py --modulepath "scene Scene2D" wait-loaded "?gl summary"`.
- Scènes `Scene2D`, `VectorShapes2D` (glisser au clic droit), `TileMap*`, `BatchStress2D` : rendu inchangé.
- Icône de fenêtre (`EngineConfig.setIconName`) : aucune scène de la démo n'en pose ; dans un jeu qui en a une, l'icône apparaît (hors Wayland), sans WARNING.
