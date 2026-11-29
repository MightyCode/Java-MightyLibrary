# Kit de test : suites (références du kit, garde du parallèle, macOS)

**Statut : validé.**

Décisions prises :
- Périmètre : références d'images pour les tests GL du kit, garde contre l'exécution parallèle de JUnit, profil macOS de Surefire. Rien d'autre de la section « Kit de test : suites » de `later.md`.
- Plusieurs moteurs par JVM (sortir `MainThread`, `Workers`, `GameTime`, `Views`… de l'état statique) : gros point à part dans `later.md`, avec sa cible durable ; pas dans ce plan.
- Exécution parallèle de JUnit : le kit la refuse avec un message clair qui conseille les forks de Surefire (un moteur par JVM).
- `TestEngine` utilisé depuis un autre thread que celui qui l'a démarré : `IllegalStateException` qui nomme les deux threads.
- Premier usage des références dans le kit : l'image `off` de `VectorShapeBatchGLTest`.
- Le gros point « État par moteur » se place dans `later.md` juste avant « Modding ».
- Le « Serveur dédié » quitte « Kit de test : suites » pour une nouvelle section « Réseau et serveur dédié » de `later.md`.
- Ce point est inscrit dans `current.md` par la discussion A (deuxième commit) et retiré par sa dernière étape.

## Pour démarrer
- Lire : `docs/architecture.md`, section « Kit de test (`mightylib-test`) » ; `docs/debug-tools.md`, « Références d'images » ; `docs/decisions.md`, puces « Kit de test des jeux dans un module à part » et « Images de référence » ; `docs/later.md`, « Kit de test : suites ».
- Branche de sujet depuis `dev` : `feature/kit-suites`.
- Compiler et tester avec les commandes de `CLAUDE.md` (ici surtout `-pl mightylib-test -am`, puis `package` à la fin, car les poms changent). Ce plan ne touche aucune scène : `scenario.py` n'est pas nécessaire, sauf un test de fumée final si l'on veut (prévenir l'utilisateur qu'une fenêtre s'ouvre).

## Contexte : ce qui existe
- `mightylib-test/src/main/java/io/github/mightycode/mightylib/test/ReferenceImages.java` : `assertMatches(image, nom[, tolérance])`. La série est lue sur le classpath (`references/<clé>/<nom>.png`) et écrite par `-Dmightylib.test.updateReferences=true` dans `src/test/resources/references` (relatif au dossier du module, `DEFAULT_FOLDER`, surchargeable par `mightylib.test.referencesFolder`). Les échecs vont dans `target/references/<clé>/` (`.actual.png`, `.expected.png`, `.diff.png`). Rien n'est propre à la démo : un test du kit peut déjà s'en servir, mais aucun ne le fait.
- `tools/references.py` : `--key`, `--update [--test Classe]` (fixé à `-pl demo`, test par défaut `ReferenceImagesGLTest`), `--from-ci [RUN]`. Ce dernier télécharge l'artefact `references` et copie les `.actual.png` de la clé `linux-mesa-llvmpipe` dans `demo/src/test/resources/references` (constante `SERIES`).
- `.github/workflows/*.yml` : l'étape « Images of the failed comparisons » ne téléverse que `demo/target/references/`. La CI lance `-Dmightylib.test.requireReferences=true` : un test d'image sans série échoue au lieu d'être ignoré.
- `mightylib-test/src/test/java/io/github/mightycode/mightylib/test/VectorShapeBatchGLTest.java` et `BatchPictures.java` : `Capture` dessine dans un framebuffer hors écran (`capture.draw(scene, dessin)` → `ByteBuffer`), `capture.image(buffer)` → `CapturedImage`, et `assertEveryModeDrawsTheSame` compare les modes entre eux seulement. Une régression commune à tous les modes (forme mal tracée, mauvaise épaisseur) passe donc.
- `TestEngine.start()` : `RUNNING` (un seul moteur à la fois) et `SHARED` (moteur à fenêtre gardé par `@MightySceneTest`, fermé quand un autre démarre). `MainThread` garde le thread du moteur (`mainThread`, `isMainThread()`). Avec l'exécution parallèle de JUnit (`junit.jupiter.execution.parallel.enabled=true` et des classes `concurrent`), deux tests démarrent en même temps (« Another test engine runs »), ou le moteur gardé est repris sur un autre thread (contexte GL non courant, erreur GL ou plantage loin de la cause).
- Extensions : `MightyEngineExtension.java`, `MightySceneExtension.java` ; annotations `MightyEngineTest.java`, `MightySceneTest.java` (méta-annotée `@Tag("gl")`). JUnit 5.10.2 (`bom/pom.xml`).
- `base-parent/pom.xml` : Surefire 3.2.5 (`useModulePath=false`), profils par OS pour `lwjgl.natives` (activation `<os>`). Aucun `argLine` déclaré : le profil `coverage` du pom racine passe l'agent JaCoCo par la propriété `argLine` de `prepare-agent` (commentaire du pom racine : un `argLine` ajouté doit écrire `@{argLine}`).
- Tests existants : `ReferenceImagesTest` (sans GL), `EngineExtensionTest`, `SceneRunnerTest`, `SharedShutdownTest`, `KitApiTest` (liste des types publics du kit).

## Décisions
- **Références du kit** : même API (`ReferenceImages`), série dans `mightylib-test/src/test/resources/references/<clé>/`. L'image est celle du framebuffer de `Capture` (pas la fenêtre) : c'est ce que le test vérifie déjà, et la passe finale n'y a pas de rôle.
- **Nom de la vue** : `VectorShapeBatch-mixed` (les sept formes mêlées, mode `off`) ; un nom par vue, préfixé par la classe.
- **`tools/references.py` par module** : `--module demo|kit|all` (défaut `all`) pour `--update` et `--from-ci`. Les classes à lancer pour `--update` se trouvent seules : les classes de test du module dont la source appelle `ReferenceImages.assertMatches` (pas de liste à tenir) ; `--test` reste possible et réduit au besoin.
- **Artefact de la CI** : deux chemins (`demo/target/references/`, `mightylib-test/target/references/`). `upload-artifact` garde l'ancêtre commun, donc l'artefact contient `demo/target/references/<clé>/…` et `mightylib-test/target/references/<clé>/…`, et `--from-ci` copie chaque module dans sa série.
- **Parallèle refusé sur le mode effectif, pas sur la propriété** : `junit.jupiter.execution.parallel.enabled=true` avec tout en `same_thread` reste séquentiel et accepté. Les annotations du kit sont méta-annotées `@Execution(ExecutionMode.SAME_THREAD)` (les méthodes suivent leur classe) ; l'extension échoue dans `beforeAll` si le contexte de la classe est `CONCURRENT` (`ExtensionContext.getExecutionMode()`). Message : le kit tient un moteur par JVM et sur un seul thread ; pour aller plus vite, des forks de Surefire (`forkCount`, `reuseForks=true`), ou `@Execution(SAME_THREAD)` sur les classes du jeu qui utilisent le kit.
- **Vérification du thread dans `TestEngine`** : le thread de `start` est gardé ; toute méthode publique qui touche le moteur (`step`, `frames`, `advance`, `execute`, `loadUntilDone`, `scenes`, `resources`, `engine`, `close`) lève `IllegalStateException("Test engine started on <A>, used from <B>: …")`. La reprise du moteur gardé `SHARED` par une classe sur un autre thread donne la même erreur (avec la piste du parallèle dans le message), au lieu de le fermer depuis le mauvais thread. Seule exception : `close` appelé par un crochet d'arrêt de la JVM (le chemin existant de fermeture en fin d'exécution) garde son comportement actuel, à vérifier dans `SharedShutdownTest`.
- **macOS** : profil `macos-first-thread` dans `base-parent` (activation `<os><family>mac</family></os>`) qui déclare la propriété vide `argLine` et configure Surefire avec `<argLine>@{argLine} -XstartOnFirstThread</argLine>`. Avec la propriété vide, `@{argLine}` n'est jamais laissé tel quel sans JaCoCo, et JaCoCo l'écrase quand il est actif. Surefire lance les tests sur le thread `main` du fork, qui est alors le premier thread. Non vérifiable ici (aucun Mac) : le dire dans le commentaire du pom et dans `later.md`.

## Étapes
1. **Plan** : ce fichier tel quel (premier commit).
1b. **`current.md` et `later.md`** (commit de docs) :
   - `current.md` : titre `# Gros point actuel — Kit de test : suites`, paragraphes fixes recopiés, un cadrage (pourquoi maintenant : les jeux vont utiliser le kit, un usage parallèle ou sur macOS casserait loin de la cause ; critère de fin : un test GL du kit comparé à ses deux séries dans la CI, le parallèle effectif refusé par un test, le profil macOS présent), et un seul objectif, « Références du kit, garde du parallèle, macOS », qui renvoie à ce plan.
   - `later.md` :
     - nouvelle section « Réseau et serveur dédié » (le serveur dédié sur `Engine.setupHeadless` : boucle sans fenêtre, `MainLoop.tick` à cadence fixe, arrêt propre, lancement sans fenêtre comme le `--headless` de Godot ; le bug « `network` n'est pas sûr entre threads » y est déplacé depuis « Bugs relevés en passant ») ;
     - nouveau gros point « État par moteur » juste avant « Modding » (contenu dans « Documents à mettre à jour ») ;
     - « Kit de test : suites » garde seulement ses lignes conditionnelles et celles de ce plan, jusqu'à la dernière étape.
2. **Garde du thread et du parallèle** (fusionnable seule)
   - `TestEngine` : thread de démarrage gardé, vérification dans les méthodes listées plus haut, message qui nomme les deux threads ; reprise de `SHARED` depuis un autre thread refusée.
   - `MightyEngineTest`, `MightySceneTest` : méta-annotation `@Execution(ExecutionMode.SAME_THREAD)`. `MightyEngineExtension`, `MightySceneExtension` : refus dans `beforeAll` d'un contexte de classe `CONCURRENT`, avec le message des décisions.
   - Tests (sans GL, dans `mightylib-test`) : `HeadlessTestEngineTest` (ou un nouveau `TestEngineThreadTest`) : `step` et `execute` depuis un autre thread lèvent l'exception et nomment les deux threads, le moteur reste utilisable depuis son thread puis se ferme sans fuite. `EngineExtensionTest` : une classe imbriquée lancée par le `EngineTestKit` de JUnit avec `parallel.enabled=true` et `mode.classes.default=concurrent` échoue avec le message ; avec tout en `same_thread`, elle passe. Si `junit-platform-testkit` n'est pas encore une dépendance de test du kit, l'ajouter (portée `test`, version du `bom`) et le noter dans `licence.md` (EPL 2.0, comme JUnit).
   - Vérifier une fois à la main que les forks marchent : `mvn -o -q test -pl mightylib-test -am -DforkCount=2 -DreuseForks=true` (puis la même chose avec `-P coverage` : JaCoCo ajoute à `jacoco.exec` depuis plusieurs forks). Noter le résultat dans le « Bilan ».
3. **Références du kit** (fusionnable seule)
   - `VectorShapeBatchGLTest.mixedShapesAreOneDrawCall` (ou le test qui dessine les sept formes mêlées) : `ReferenceImages.assertMatches(capture.image(<image off>), "VectorShapeBatch-mixed")` après la comparaison des modes.
   - `tools/references.py` : `--module demo|kit|all`, classes trouvées par recherche de `ReferenceImages.assertMatches` dans `<module>/src/test/java`, `SERIES` par module, `--from-ci` qui lit les deux sous-arbres de l'artefact. Mettre à jour la docstring et `--help`.
   - `.github/workflows/*.yml` : deux chemins dans l'étape des images des comparaisons échouées, et son commentaire.
   - Séries : `python tools/references.py --update --module kit` sur la machine de l'utilisateur (image relue avant le commit), puis la série `linux-mesa-llvmpipe` par `--from-ci --module kit` après la première CI rouge (elle échoue d'abord sur la série absente : `requireReferences`). Les deux séries dans la même branche.
   - Tests : `ReferenceImagesTest` couvre déjà l'API ; rien de neuf sans GL. Vérifier `python tools/references.py --update` sans `--module` (les deux modules) et `--key`.
4. **Profil macOS** (fusionnable seule) : `base-parent/pom.xml`, profil `macos-first-thread` et son commentaire (non testé, pourquoi la propriété vide). Vérifier sur Windows que rien ne change : `mvn -o -q test -pl mightylib-test -am` et `-P coverage` (l'agent JaCoCo toujours passé : `jacoco.exec` présent), puis `package`.
5. **Documents** : ceux de la liste plus bas, plus le « Bilan ».

## Démo
Aucune scène : le plan ne touche que le kit, ses outils et les poms.

## Documents à mettre à jour à la fin
- `architecture.md`, « Kit de test » : un moteur par JVM et un seul thread (refus du parallèle effectif, thread vérifié), forks conseillés ; références possibles dans les tests du kit (dossier, premier usage) ; profil macOS.
- `debug-tools.md`, « Références d'images » : `--module`, classes trouvées seules, artefact à deux modules.
- `decisions.md` : puce « Un moteur de test par JVM, parallélisme par forks » (pourquoi : état statique et thread du contexte GL ; ce qui la lèverait : le gros point « état par moteur »).
- `later.md` :
  - « Kit de test : suites » : retirer les références du kit, le profil macOS (le remplacer par « profil `macos-first-thread` non vérifié sur un Mac ») et la phrase « l'exécution parallèle de JUnit reste à éteindre » ; garder `STABLE`, le chemin de modules, les séries macOS et d'autres pilotes, FLIP et le repli par le framebuffer.
  - Nouveau gros point « État par moteur (plusieurs moteurs par JVM) » : cible durable (un état par moteur, comme l'`App` de Bevy, plutôt que des statiques comme les `Gdx.*` de libGDX), classes concernées (`MainThread`, `Workers`, `GameTime`, `Views`, `GLResources`, `GenDeleteResources`, `Window`, `RealDevices`, `Logger`…), coût, et ce qu'il permettrait (tests en parallèle dans une JVM, plusieurs moteurs dans un outil). Ce point est écrit à l'étape 1b, juste avant « Modding » : c'est un changement cassant de tout le moteur, à faire avant que Lua, la physique et les mods ne s'appuient sur les statiques. La dernière étape le relit seulement.
  - « Réseau et serveur dédié » : écrite à l'étape 1b, rien à faire de plus.
- `CLAUDE.md` : liste des tests couverts (thread et parallèle du kit, référence `VectorShapeBatch`) ; `references.py --module` dans « Références d'images ».
- `current.md` : supprimer l'objectif et le point (le fichier ne garde que son en-tête).
- `licence.md` : `junit-platform-testkit` s'il a été ajouté.
- Supprimer ce plan (à la fusion, par `/pr-ml`).

## Hors périmètre
- Plusieurs moteurs par JVM : gros point à part (`later.md`).
- Statut `STABLE`, tests sur le chemin de modules, séries macOS et d'autres pilotes, comparaison perceptuelle (FLIP), repli par le framebuffer de la scène : conditionnels, restent dans `later.md`, « Kit de test : suites ».
- Lancement de la démo sur macOS (`exec:java` sans `-XstartOnFirstThread`) : `later.md`, « Poms des jeux : suites ».
- Forks dans la CI pour aller plus vite : non demandé, la durée actuelle suffit.

## Questions restantes
- Aucune.

## Modèles recommandés
- Discussion A :
  - étape 1b (docs) : Sonnet 5.5, effort `medium` ;
  - étape 2 (garde du thread et du parallèle, tests avec le `EngineTestKit` de JUnit) : Opus 5.5, effort `high`, parce que le cycle de vie du moteur gardé et l'arrêt sont délicats ;
  - étapes 3 et 4 (script, CI, pom) : Sonnet 5.5, effort `medium`, travail mécanique ;
  - étape 5 (docs) : Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (relire la garde au regard du cycle de vie du kit).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/kit-de-test-suites.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/kit-suites`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (image `VectorShapeBatch-mixed` de sa série relue ; `python tools/references.py --update` et `--from-ci` sur les deux modules ; profil macOS sur un Mac si l'occasion se présente). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/kit-suites`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan » : image `VectorShapeBatch-mixed` relue, `references.py` sur les deux modules, profil macOS non vérifié.

## Bilan
### Étape 2 — garde du thread et du parallèle
- Fait : `TestEngine` garde le thread de `start` ; `step`, `frames`, `advance`, `execute`, `loadUntilDone`, `scenes`, `resources`, `engine` et `close` lèvent `IllegalStateException` (les deux threads nommés, nom et id, et la piste des forks) depuis un autre thread. Le démarrage d'un moteur qui fermerait le moteur gardé `SHARED` depuis un autre thread est refusé de même, et `MightySceneExtension.Kept.closeEngine` garde le moteur (au lieu de le perdre) quand il est fermé depuis le mauvais thread. `MightyEngineTest` et `MightySceneTest` sont méta-annotées `@Execution(SAME_THREAD)` ; les deux extensions refusent un contexte `CONCURRENT` quand `junit.jupiter.execution.parallel.enabled=true`. `junit-platform-testkit` 1.10.2 ajouté (portée `test` du kit, version au `bom`, propriété `junit.platform.version`), noté dans `licence.md` avec AssertJ (sa dépendance, Apache 2.0).
- Écarts au plan :
  - Le refus est vérifié dans `beforeAll` (classe) **et** dans `beforeEach` (méthode) : une méthode `@Execution(CONCURRENT)` dans une classe du kit tourne aussi en parallèle de ses sœurs.
  - Aucun crochet d'arrêt de la JVM n'existe : la fermeture en fin d'exécution est celle du magasin racine de JUnit (`Kept.close`), sur le thread de l'exécution, le même que celui des classes `SAME_THREAD`. `close` est donc vérifié partout ; `SharedShutdownTest` passe sans changement.
  - Tests : un nouveau `TestEngineThreadTest` (plutôt que `HeadlessTestEngineTest`) ; `EngineExtensionTest` lance quatre classes imbriquées par `EngineTestKit` : classe du kit sous `mode.default` et `mode.classes.default` `concurrent` = acceptée (deux tests réussis), classe `CONCURRENT`, méthode `CONCURRENT` et classe `@MightySceneTest` `CONCURRENT` = refusées avec le message, classe `CONCURRENT` sans le parallèle activé = acceptée. Avant chaque lancement, le test ferme le moteur gardé des tests GL de l'exécution (sinon la JUnit lancée, sur les threads de son pool, refuse à bon droit de le fermer).
- Vérifié : `mvn -o -q test` (tous les modules, GL compris) ; forks `mvn -o -q test -pl mightylib-test -am -DforkCount=2 -DreuseForks=true` : kit vert, mais `DrawBatch2DTest.trianglesAtOnceAllocateNothing` (bibliothèque) instable sous les forks (un passage sur deux), noté dans `later.md`, « Bugs relevés en passant » ; avec `-P coverage` : deux sessions (une par fork) dans `jacoco.exec` de `mightylib` et de `mightylib-test`.

### Étape 3 — références du kit
- Fait : `VectorShapeBatchGLTest.mixedShapesAreOneDrawCall` compare l'image `off` des sept formes mêlées à `VectorShapeBatch-mixed` (série `windows-nvidia` écrite, relue : sept formes sur trois rangées, contours variés). `tools/references.py` : `--module demo|kit|all`, classes trouvées par recherche de `ReferenceImages.assertMatches` (les tests de `ReferenceImages` lui-même exclus : ils posent ses propriétés), `SERIES` par module, `--from-ci` qui lit `<module>/target/references/<clé>/`. `ci.yml` téléverse `*/target/references/`.
- Écart au plan : le chemin de l'artefact est le joker `*/target/references/` et non deux chemins, pour que le module soit toujours dans l'arborescence de l'artefact (avec deux chemins, la racine commune dépend de ceux qui contiennent des fichiers ; non vérifié, car la CI n'a pas tourné). `--from-ci` ne reconnaît plus l'ancienne disposition (clés à la racine de l'artefact).
- Vérifié : `--update --module kit` (série créée), `--update --test Nothing` (message), `--key`, `VectorShapeBatchGLTest` avec `requireReferences=true` (exit 0).

### Étape 4 — profil macOS
- Fait : profil `macos-first-thread` dans `base-parent` (propriété `argLine` vide, `<argLine>@{argLine} -XstartOnFirstThread</argLine>`), commentaire qui dit « non testé » et pourquoi la propriété vide. Vérifié sur Windows : `mvn -o -q test` et `-P coverage` (`jacoco.exec` du kit présent), `package`, et `help:effective-pom -Pmacos-first-thread` donne bien l'`argLine`.

### Étape 5 — documents
- Fait : `architecture.md` (deux puces et la mention macOS du kit), `debug-tools.md`, `decisions.md` (puce « Un moteur de test par JVM »), `later.md` (références du kit et profil macOS retirés de « Kit de test : suites », section « État par moteur » relue), `CLAUDE.md`, `licence.md` (étape 2), `current.md` rendu à son en-tête. Le plan n'est pas supprimé (`/pr-ml`).

### À vérifier à la main par l'utilisateur
- L'image `mightylib-test/src/test/resources/references/windows-nvidia/VectorShapeBatch-mixed.png` (relue ici, à regarder aussi).
- Pousser la branche : la CI échoue d'abord sur la série `linux-mesa-llvmpipe` absente du kit (`requireReferences`) ; puis `python tools/references.py --from-ci --module kit`, relire l'image, commiter, pousser ; vérifier au passage la disposition de l'artefact (`<module>/target/references/<clé>/`). `python tools/references.py --update` sans `--module` (les deux modules) à lancer une fois sur la machine.
- Profil macOS sur un Mac si l'occasion se présente.
- Forks de Surefire : `DrawBatch2DTest.trianglesAtOnceAllocateNothing` instable (`later.md`).

