# Plan : démo, ressources et chargement réunis dans `Resources2D`

**Statut : validé** (2026-12-15). Objectif « Ressources et chargement » de `docs/current.md` (gros point « Démo : scènes regroupées par thème »). Aucune ligne de `manques-moteur.md` d'Historia ne le touche (boîte vide au 2026-12-15) ; rien à écrire dans le `notes-moteur.md` du jeu.

Décisions prises :
- **Une seule scène `Resources2D`** (groupe `RESOURCES`, sorte `TESTBED`) au lieu de `Resources2D` + `Loading2D` : un monde à la caméra libre, cinq zones (sources, calques, replis, chargement en jeu, préchargement). Pas de ligne `SEPARATE`.
- **Replis à la demande** : la zone des replis charge ses ressources cassées sur la touche B (B de nouveau les libère). Sans B, la scène ne fait échouer aucune ressource : son contrôle reste strict.
- **Test de fumée à variantes** : `SmokeCases` accepte plusieurs cas par scène ; `Resources2D` a un cas strict et une variante tolérante `Resources2D#fallbacks` qui appuie B.
- **Chargement en jeu sur touche** (ce que montrait `GLLoading` sous l'écran de chargement) : L charge les grosses textures pendant que la scène tourne (part de frame `setInGameLoadingShare`), L de nouveau les libère ; images générées sur les workers ; un témoin animé montre que le jeu ne gèle pas.
- **Préchargement sur touche** : P lance ou annule le préchargement de `Scene2D` (`preloadScene`/`cancelPreload`), la zone affiche l'avancement, Entrée passe à la scène.
- **Écran de chargement de la démo** : `scenes/loadingScenes/LoadingSceneImplementation` devient `main/DemoLoadingScene` ; le paquet `loadingScenes` disparaît.

## Pour démarrer
- Lire : `docs/current.md` (objectif « Ressources et chargement » et cadrage du gros point), `docs/architecture/demo.md`, `docs/architecture/kit-de-test.md` (« Test de fumée de la démo »), `docs/architecture/ressources-cpu.md` (budget de frame, préchargement) et `ressources-gpu.md` (envoi par bandes), `docs/decisions.md` section « Kit de test et tests » (démo), `docs/debug-tools.md` (lignes `FallbackScene`, `GLLoading`, `PreloadScene`).
- Modèle de scène à zones : `DevTools2D` et ses classes `scenes/devtools/*Zone` (`DemoZones.of(this, DemoCamera.free(this))`, `zones.place`, `.zone(nom, ligne)` dans `DemoScenes`, `DemoHelp`).
- Branche de sujet : `feature/demo-resources`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Scènes (`demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/`), toutes dans `PENDING` de `DemoScenesTest` (objectif `RESOURCES_AND_LOADING`) :
- `FallbackScene` (154 lignes) : dans `init`, `addResourceAndSetUp` d'une texture au fichier absent, d'un shader aux fichiers absents, d'un shader qui ne compile pas (`resources/shaders/fallbackDemo/notCompilingF.glsl`), d'un shader à l'`#include` absent (`missingIncludeF.glsl`) ; dans `launch`, des carrés sur une texture inconnue, une animation inconnue, un texte à police inconnue ; Entrée joue un son inconnu ; `release` supprime les données. Cas de fumée **tolérant**.
- `LayeredTexture2D` (113 lignes) : le héros (`LayeredTextureData` de la démo, `resources/layered/hero`, batch `layered`, rechargeable : `tools/generate_layers.py` puis `reload LayeredTextureData hero`), un calque inconnu (rayures bleues, repli du type) et une texture inconnue (damier). Cas de fumée **tolérant** à cause des deux derniers. Testé sans GL par `LayeredTextureLoaderTest`.
- `ResourceSourcesScene2D` (120 lignes) : source classpath `assets/demo/` de la démo (`DemoPlugin`, commentaire ligne 86) au-dessus du dossier du jeu ; texture remplacée (verte), texture seulement dans la démo (bleue), puis les sources de quatre fichiers (`ResourceSources.layers`/`resolve`). Batch `resourceSources`. Cas de fumée strict.
- `GLLoading` (94 lignes) : six `TextureData` 2048² générées par Java2D dans `init` sur le thread principal (`setPreloaded`, `addPreLoadedResource`), envoyées par bandes (`TextureUploader`) sous l'écran de chargement ; supprimées dans `release`. Mesure : `debug-tools.md`, « Fluidité d'un chargement ». Commentaire dans `mightylib/src/test/.../resources/ResourcesManualTest.java:66`.
- `PreloadScene` (91 lignes) : `sceneManager().preloadScene(new Scene2D())` au `launch`, avancement par `resources().describeBatch` des batches de la scène suivante, Entrée `setNewScene(next)`. Cas de fumée : Entrée, puis chargement.
- `loadingScenes/LoadingSceneImplementation` : l'écran de chargement de toute la démo (`Main`, `setLoadingScene`), progression par `resources().wantedProgress()`.

Moteur, réutilisable tel quel : `Resources.loadBatch`/`preloadBatch`/`cancelPreloadBatch`/`unloadBatch`/`wantedProgress`/`addPreLoadedResource`/`addResourceAndSetUp`/`deleteResource`/`getResourceOrFallback` ; `SceneManagerInterface.preloadScene`/`cancelPreload` (une scène changée met fin au préchargement) ; `engine().workers()` pour le CPU, `engine().mainThread().execute` pour revenir au thread principal ; budget de frame en jeu `EngineConfig.setInGameLoadingShare` (30 %).

Tests : `SmokeCases` (un `Case` par classe : `of(type)`, champs `args`, `lenient`, `afterSteps`…), `SmokeRun.Scenes(lenient)` et `TypeOf(name)`, `DemoScenesSmokeGLTest`/`DemoScenesLenientSmokeGLTest` (paramétrés par nom), `SmokeCasesTest`, `DemoScenesTest` (`PENDING`, un banc par groupe), `SceneChoicesTest` (cite `GLLoading` comme simple nom à trier).

Aucun exemple ni page du manuel sur ces sujets (la page des scènes de la démo est produite depuis `DemoScenes`).

## Décisions
- Une scène `Resources2D`, cinq zones dans cet ordre (du plus simple au plus vivant) : `sources`, `layers`, `fallbacks`, `loading`, `preload`. Ligne de chaque zone ≤ 100 caractères, description de la scène ≤ 250 caractères en deux phrases, sans touche ni commande (elles vont dans `DemoHelp`).
- Classes des zones dans `scenes/resources/` (comme `scenes/devtools/`) ; `Resources2D` ne fait que les créer, les placer et les relayer.
- Zone `fallbacks` : tout ce que montraient `FallbackScene` et les deux replis de `LayeredTexture2D` (rayures du calque inconnu, damier de la texture inconnue), créé sur B et libéré sur B ou au `unload` ; le son inconnu est joué à l'appui sur B (Entrée sert au préchargement). Avant B, la zone dit ce que B montre.
- Zone `layers` : le seul héros (batch `layered`), toujours chargé.
- Zone `sources` : `ResourceSourcesScene2D` tel quel (batch `resourceSources`).
- Zone `loading` : six textures 2048² (comme `GLLoading`), générées sur les workers puis ajoutées sur le thread principal ; L charge (renderers créés : envoi par bandes en jeu), L libère (renderers et données). Avancement affiché (textures prêtes / 6) et un témoin animé (carré qui tourne, durée de la dernière frame). Les textures ne vivent que dans la zone : rien dans `init`.
- Zone `preload` : P lance le préchargement de `Scene2D` (instance gardée) ou l'annule (`cancelPreload`) ; avancement par `describeBatch` (comme `PreloadScene`) ; Entrée passe à la scène seulement si le préchargement est lancé (sinon la zone le rappelle). `Scene2D` deviendra `Sprites2D` dans l'objectif « Rendu 2D », qui suivra ce nom.
- Touches de la scène lues au clavier comme `DevTools2D` (`keyboard.keyPressed(GLFW_KEY_B)`, `L`, `P`) ; Entrée par `ActionId.ENTER`. Ni Page Up/Down, ni F1, ni les touches de la caméra.
- Variantes de fumée : `Case.variant(String nom)` ; un cas sans variante reste le cas par défaut de la scène (implicite si non déclaré) ; nom paramétré `Scène#variante` ; `SmokeCases.of(type)` devient la liste des cas d'une scène ; `TypeOf` retire le suffixe.
- `LoadingSceneImplementation` → `main/DemoLoadingScene`, même comportement.

## Étapes (un commit chacune)
1. **Test de fumée à variantes** (`demo/src/test/.../scenes/` : `SmokeCases`, `SmokeRun`, `DemoScenesSmokeGLTest`, `DemoScenesLenientSmokeGLTest`, `SmokeCasesTest`). `Case.variant(nom)`, liste des cas par scène, noms `Scène#variante`, `SmokeRun.Scenes(lenient)` rend un nom par cas. `SmokeCasesTest` : nom de variante unique par scène, sans `#` ni espace, au plus un cas par défaut par scène, chaque cas sur une scène de `DemoScenes`. Aucun cas existant ne change. Tests : `-pl demo -Dtest=SmokeCasesTest,DemoScenesSmokeGLTest,DemoScenesLenientSmokeGLTest`. Fusionnable seule.
2. **Écran de chargement de la démo** : `main/DemoLoadingScene` (déplacé, javadoc courte), `Main` mis à jour, paquet `scenes/loadingScenes` supprimé. Compiler ; `scenario.py "scene Scene2D" wait-loaded "?gl summary"` à la dernière étape suffit. Fusionnable seule.
3. **`Resources2D` : zones `sources`, `layers`, `fallbacks`** : nouvelle scène et `scenes/resources/{Sources,Layers,Fallbacks}Zone` (+ un utilitaire de zone si besoin, comme `devtools/ZoneArea`) ; `getInvolvedBatch` = `layered`, `resourceSources` ; `DemoScenes` : entrée `Resources2D` avec ses zones, retrait de `FallbackScene`, `LayeredTexture2D`, `ResourceSourcesScene2D` (fichiers supprimés) ; `PENDING` : ces trois noms retirés ; `SmokeCases` : `Resources2D` strict (défaut, sans entrée si rien de particulier) et variante `fallbacks` tolérante (`afterSteps` : B, quelques frames) ; renvois : commentaires de `notCompilingF.glsl`, `missingIncludeF.glsl`, `DemoPlugin` (ligne 86), docstring de `tools/generate_layers.py`. `DemoHelp` : touches (B, Échap) et commandes (`resources`, `?gl summary`, `resources sources textures/sources/replaced.png`, `reload LayeredTextureData hero`, `?resources LayeredTextureData`). Tests : `DemoScenesTest`, `SmokeCasesTest`, `DemoScenesSmokeGLTest`, `DemoScenesLenientSmokeGLTest`, `LayeredTextureLoaderTest`.
4. **`Resources2D` : zones `loading` et `preload`** : `scenes/resources/{Loading,Preload}Zone` ; retrait de `GLLoading` et `PreloadScene` (`DemoScenes`, fichiers, `PENDING` : l'objectif n'y a plus de ligne, sa constante `RESOURCES_AND_LOADING` disparaît) ; `SmokeCases` : le cas strict de `Resources2D` appuie L, attend les textures, appuie P, attend, puis Entrée et attend le chargement de `Scene2D` (remplace le cas de `PreloadScene`) ; `SceneChoicesTest` : `GLLoading` remplacé par `Resources2D` (attendus retriés) ; commentaire de `ResourcesManualTest:66`. `DemoHelp` : L, P, Entrée ; commandes `stats`, `resources batch <batch de Scene2D>`. Vérifier : aucune texture générée sur le thread principal, rien dans `resources` après L puis L, ou après avoir quitté la scène textures chargées. Tests : comme l'étape 3, plus `SceneChoicesTest`.
5. **Docs et vérification finale** : documents ci-dessous ; suite complète `mvn -o -q test` ; `scenario.py` (voir « Vérification en jeu ») ; `python tools/manual.py build` et `python -m unittest discover -s tools/tests`.

### Vérification en jeu (étape 5, prévenir l'utilisateur)
- `python tools/scenario.py "scene Resources2D" wait-loaded "?resources" "input key B" "?resources" "?gl summary" "input key B" "?resources"` : `usingFallback` liste les données cassées après B, plus rien après le second B ; `gl summary` liste le `Shader` `notCompilingShader` en échec.
- Chargement en jeu : `"scene Resources2D" wait-loaded "stats reset" "input key L"`, attendre les textures (`wait-loaded` ou attente en frames, selon ce que `scenario.py` permet), `stats` : `maxFrameIntervalMsSinceReset` reste proche d'une frame (pas de gel).
- Préchargement : `"input key P"`, `?resources`, `"input ENTER"`, `wait-loaded` : `Scene2D` chargée, écran de chargement court.
- `leakcheck Resources2D`.

## Démo
- La scène du groupe `RESOURCES` est `Resources2D`, seul banc du groupe ; aucune nouvelle scène ailleurs. Description à écrire (ce que la scène montre : sources, calques, replis, chargement et préchargement en jeu).
- Pas d'exemple du manuel dans ce point.

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : `Resources2D` et ses zones si la liste des scènes y figure, `main/DemoLoadingScene`.
- `docs/architecture/kit-de-test.md` (« Test de fumée de la démo ») : variantes `Scène#variante`.
- `docs/tests.md` (ligne des exemples de la démo, ligne 9) : variantes du test de fumée.
- `docs/debug-tools.md` : ligne `--strict` (« démo : `FallbackScene` sans `--strict` » → `Resources2D`, touche B ; avec `--strict`, B arrête le jeu) ; ligne « Fluidité d'un chargement » (mesure en jeu par L) et « Préchargement » (touche P).
- `docs/architecture/ressources-cpu.md` : renvois aux anciennes scènes (à chercher avec Grep).
- `docs/limites.md` (section des ressources GPU ou de la démo) : plus aucune scène ne provoque un long écran de chargement à mesurer ; suite « si un jeu le demande ».
- `docs/current.md` : supprimer la puce « Ressources et chargement » ; compte de scènes du cadrage (55 au 2026-12-15) à mettre à jour s'il est cité ailleurs comme état.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Exemple du manuel sur les ressources, replis ou préchargement : rien de prévu ; à proposer dans `later.md` seulement si l'utilisateur le demande.
- Renommage de `Scene2D` en `Sprites2D` : objectif « Rendu 2D » de `current.md`.
- Mesure de la fluidité d'un écran de chargement : notée dans `limites.md` (étape 5).

## Questions restantes
- Avancement de l'envoi GPU des textures de la zone `loading` : vérifier au début de l'étape 4 ce que l'API publique permet de lire (état chargé d'un élément GL, `wantedProgress` ne compte que les données CPU) ; si rien ne le donne, afficher « textures prêtes » par l'état de chaque élément, sans ajouter d'API au moteur.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.5, effort `high` (modèle des variantes du test de fumée, chargement en jeu entre workers et thread principal, libérations sans fuite).
- Discussion A, étape 5 : Opus 5.5, effort `medium` (docs et vérifications).
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (relire environ un millier de lignes de démo et de tests au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-ressources-chargement.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-resources`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Resources2D` : zone `fallbacks` avec B (carrés magenta, damier, rayures bleues, boîtes de la police, bip), zone `loading` avec L (le témoin tourne sans à-coup pendant l'envoi), zone `preload` avec P puis Entrée (écran de chargement court), Page Down/Up entre les zones, F1). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-resources`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan » : zones `fallbacks` (B), `loading` (L), `preload` (P, Entrée), navigation entre zones, aide F1.

## Bilan (discussion A, 2026-12-15)
### Fait
- Étape 1 : `SmokeCases` à variantes (`Case.variant`, `SmokeCases.of` → liste, défaut implicite en tête, `NameOf` → `Scène#variante`) ; `SmokeRun.Scenes` rend un nom par cas, `SceneOf`/`TypeOf`/`CaseOf` retrouvent le cas ; `SmokeCasesTest` : nom de variante unique sans `#` ni espace, un seul cas par défaut par scène, nom rendu par son test, coupure du suffixe.
- Étape 2 : `main/DemoLoadingScene` (final, javadoc), paquet `loadingScenes` supprimé.
- Étapes 3 et 4 : `Resources2D` et `scenes/resources/{Sources,Layers,Fallbacks,Loading,Preload}Zone` + `ZoneArea` ; cinq scènes retirées ; `PENDING` sans l'objectif ; deux cas de fumée (`Resources2D` strict : L, attente des 6 textures sur le GPU, P, Entrée vers `Scene2D` textures encore chargées ; `Resources2D#fallbacks` tolérant : B, B, B).
- Étape 5 : documents de la liste ; `current.md` sans l'objectif.

### Écarts au plan et raisons
- Utilitaire de zone : au lieu d'une copie de `devtools/ZoneArea` dans `scenes/resources/`, une seule `main/DemoZoneArea` publique (accesseurs `x()`, `y()`, `width()`, `height()`) sert aux zones de `DevTools2D` et de `Resources2D` (demandé par l'utilisateur).
- `devtools.CommandsZone` remplace `LoadingSceneImplementation` dans `DemoScenesTest.identifierIsTheRelativeClassName` comme exemple de classe d'un sous-paquet (plus aucune scène n'est dans un sous-paquet), et `DemoLoadingScene` y montre le nom complet d'une classe hors de `scenes`. `SceneChoicesTest.hiddenScenesAreNotOffered` prend un nom fictif `loading.LoadingScreen`.
- Zone `loading` : le rappel posté par un worker sur le thread principal n'a pas de vue (`MainThread.execute` capture la vue de l'appelant), donc pas de caméra pour créer un renderer. La zone range l'image et la transforme en donnée et en renderer à son `update`. Le test de fumée attend les textures pendant 30 s au plus, sur une durée et non un nombre de frames.
- `Resources2D.loadedTextures()` (package-private) sert seulement au cas de fumée, pour savoir quand les textures sont sur le GPU (`GLElement.isLoaded()`, sans nouvelle API du moteur : la question restante est réglée ainsi).
- Le banc des replis remplace les deux damiers (`FallbackScene`, `LayeredTexture2D`) par un seul ; le son inconnu joue sur B.
- `ResourcesManualTest:66` : commentaire réécrit (la zone ne supprime puis ne recrée plus dans la même frame).

### Vérifié
- Tests du système à chaque étape ; suite complète `mvn -o -q test` passée ; `python -m unittest discover -s tools/tests` (160 OK) ; `python tools/manual.py build` passé.
- `scenario.py` : B → 76 données au lieu de 72 et quatre replis annoncés (`brokenTexture`, `brokenShader`, `missingIncludeShader`, `Shader notCompilingShader` en échec), second B → 72, 0 erreur ; L → 6 `resources2DLoading*`, second L → 0 ; P → `resources batch anim` 15/15, Entrée → `Scene2D` chargée, 0 erreur ni avertissement ; `leakcheck Resources2D` : aucune fuite.
- Fluidité de L : `maxFrameMsSinceReset` vaut 7,4 ms. `maxFrameIntervalMsSinceReset` vaut 30 ms avec L, mais 54 ms sans L : ces pics ne viennent pas du chargement (`debug-tools.md` le dit).

### À vérifier à la main (`scene Resources2D`)
- Zone `fallbacks` : B montre des carrés magenta, un damier, des rayures bleues, la police en boîtes et un bip ; B de nouveau efface tout.
- Zone `loading` : L, le carré orange tourne sans à-coup pendant l'envoi ; avancement 6/6 ; L de nouveau retire les textures.
- Zone `preload` : P montre l'avancement ; Entrée sans P le rappelle ; P puis Entrée donne un écran de chargement court vers `Scene2D`.
- Page Down/Up entre les cinq zones (titres lisibles, rien qui déborde), F1 (touches B, L, P, Entrée et commandes).
