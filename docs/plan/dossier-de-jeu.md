# Dossier de jeu : livrer un jeu avec son Java

**Statut : validé** (2026-12-28).

But : `mvn package -P game-folder`, dans le projet d'un jeu, fabrique un dossier autonome (exécutable, jars, Java réduit) et son archive, prêts pour itch.io et Steam. Le joueur n'a pas besoin de Java. Pas d'installeur : Steam et l'application itch installent eux-mêmes ce dossier.

## Pour démarrer
- Lire : `docs/architecture/structure.md` (`game-parent`), `demarrage.md`, `donnees-joueur.md`, `boucle.md` ; `docs/later.md`, « Distribution et versions » ; points 7, 14 et 16 de `docs/bonnes-pratiques.md` ; `manual/en/getting-started/share-your-game.md` ; `docs/debug-tools.md`, « `scenario.py` ».
- Branche : `feature/game-folder`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.
- **Réseau nécessaire une fois** : `maven-antrun-plugin` 3.1.0 demande `ant` 1.10.12 et `plexus-utils` 3.4.1, absents du dépôt Maven local. Demander l'accord de l'utilisateur, puis un premier build sans `-o`.

## Contexte : ce qui existe
- **`game-parent/pom.xml`** : parent de tout jeu ; natives LWJGL de la machine, `mightylib.mainClass`, profil `game-jar` (jar complet, actif si `src/main` existe), profil `all-natives`. Rien ne livre Java.
- **Dossier du joueur** : `EngineConfig.setPlayerDataFolder` (`DEFAULT_PLAYER_DATA_FOLDER` = `data/`, relatif au dossier de lancement), lu par `Engine.setupCore` (création de `PlayerData`, et source `FilteredSource` de `configs/`). Défaut : un jeu installé dans un dossier protégé ne peut pas écrire, et supprimer ou remplacer le dossier du jeu perd les sauvegardes.
  - `TestEngine.usePlayerDataFolder` (kit) compare `getPlayerDataFolder()` au défaut pour prendre un dossier temporaire.
  - `EnginesZone` (démo) construit son dossier avec `DEFAULT_PLAYER_DATA_FOLDER + "second-engine/"`.
- **Échec du moteur** : `EngineLoop.setUpAdded` (statut de `setup()` différent de `NO_ERROR`, ou exception) et `EngineLoop.uncaught` écrivent un ERROR et rendent un code de sortie (`ListError`). Sans console, le joueur ne voit rien.
- **SDL 3** est déjà livré (manettes, `SdlProcess`, `requires org.lwjgl.sdl`) ; ses liaisons ont `SDLMessageBox.SDL_ShowSimpleMessageBox(flags, title, message, window)`.
- **Entrée standard** : en `DEBUG`, `Engine` (`commands.startConsole()`) lit `System.in` ; dans un exécutable Windows sans console, la lecture échoue : WARNING « Console commands stopped: java.io.IOException: Descripteur non valide ».
- **Ressources dans le jar** : `ResourcesSection.classpath()` lit `assets/<espace de noms>/` du jar du plugin. Dualz les a déjà là ; Historia lit `resources/` du dossier de lancement ; la démo aussi (`resources/` à la racine), son `DemoPlugin` appelle déjà `classpath()`.
- **Tests** : `PlayerDataTest`, `PlayerDataFolderKitTest`, `HeadlessEngineTest`, `EngineLoopTest`, `BuildVersionsTest` ; `python tools/manual.py getting-started` installe le moteur et construit le jeu de la leçon (lancé par la CI, partie `examples`, `ubuntu-24.04` avec `xvfb-run`).

### Essais faits (Windows 11, JDK Microsoft 21.0.9)
- Dualz, jar complet et `jpackage --type app-image` : dossier de 68 Mo, zip de 54 Mo. Lancé : menu ouvert en 2 s environ, manette vue, arrêt sans erreur ; `data/` créé dans le dossier de lancement.
- Jeu de la leçon, jars séparés (`dependency:copy-dependencies`, portée `runtime`, 26 jars) : dossier de 65 Mo fabriqué, **pas lancé**.
- Modules Java suffisants pour le menu de Dualz : `java.desktop, java.logging, java.xml, jdk.jfr, jdk.zipfs, jdk.httpserver, jdk.unsupported`.
- `--app-version 1.0-SNAPSHOT` est refusé : seulement des nombres.
- La partie Ant du profil n'a **pas** pu être essayée (hors ligne).

### Ce que font les autres
Même forme partout, un exécutable, les jars et un `jre`/`runtime` : [packr et Construo](https://libgdx.com/wiki/deployment/bundling-a-jre) pour libGDX, [Mindustry](https://raw.githubusercontent.com/Anuken/Mindustry/master/desktop/build.gradle) avec packr. packr recommande `jpackage` comme alternative. itch.io veut [un dossier ou un zip, pas d'installeur](https://itch.io/docs/itch/integrating/compatibility-policy.html), et lance seul [l'unique exécutable de la racine](https://itch.io/docs/itch/integrating/quickstart.html). Steam veut [un dossier et le chemin de l'exécutable](https://partner.steamgames.com/doc/sdk/uploading). `jpackage` ne fabrique que [pour le système où il tourne](https://docs.oracle.com/en/java/javase/21/jpackage/packaging-overview.html).

## Décisions
1. **Le livrable est le dossier et son archive**, pas un installeur.
2. **`jpackage --type app-image`**, fourni avec le JDK : aucun outil à installer.
3. **Un profil Maven de `game-parent`**, `game-folder` : tout jeu l'a par son parent, sans le dépôt du moteur. Seulement des plugins standard (dependency, antrun), pas de plugin Maven maison.
4. **Windows et Linux** ; macOS hors périmètre. Chaque système fabrique le sien.
5. **Jars séparés dans `app/`, sur le classpath**, jamais le jar complet : JLayer (LGPL) reste remplaçable, chaque jar garde son manifeste (`Multi-Release`), les natifs de Lua restent sur le classpath, et `jlink` ne reçoit que des modules du JDK (il refuse les modules automatiques du moteur).
6. **Un jeu livré se reconnaît à `-Dmightylib.packaged=true`**, écrit par le profil dans l'exécutable. Une propriété du moteur plutôt que `jpackage.app-path` : un autre lanceur (packr) peut la donner.
7. **Dossier du joueur d'un jeu livré** : `%APPDATA%\<nom>` sous Windows, `$XDG_DATA_HOME/<nom>` ou `~/.local/share/<nom>` sous Linux, `~/Library/Application Support/<nom>` sous macOS (calculé, non testé). En développement, `data/` ne change pas. `setPlayerDataFolder` appelé par le jeu gagne toujours.
8. **Nom de ce dossier** : le nom du projet (`setProjectName`), ou `EngineConfig.setPlayerFolderName` pour le fixer à part. Pas de dossier d'éditeur au-dessus.
9. **Échec d'un jeu livré : une boîte de message**, après la fermeture des fenêtres, en anglais par défaut, avec le chemin du journal ; remplaçable en entier par le jeu (`EngineConfig.setFailureHandler`), qui peut ainsi la traduire. Jamais en développement ni sous le kit de test, où elle bloquerait.
10. **Icône de l'exécutable** : `src/main/package/icon.ico` (Windows) et `icon.png` (Linux), pris s'ils existent, sinon l'icône de Java. `tools/make_icon.py` les fait à partir de l'icône pixel art du jeu.
11. **La démo se livre aussi** : elle prouve ce que la leçon (sans ressource, son ni script) ne montre pas. La CI construit et lance les deux sous Linux.
12. **Jeu livré en `DEBUG`** : permis, avec un WARNING `config` au démarrage (console, serveur de debug ouvert).

## Étapes (un commit chacune)

### 1. Jeu livré et dossier du joueur du système
- `EngineConfig` : `PACKAGED_PROPERTY = "mightylib.packaged"` ; `setPlayerFolderName(String)` (refuse par `IllegalArgumentException` un nom vide, `.`, `..`, un caractère interdit par Windows `\ / : * ? " < > |` ou de contrôle, un point ou une espace à la fin, un nom réservé `CON`, `NUL`…) ; `playerDataFolder` vaut `null` tant que le jeu n'a rien donné, `getPlayerDataFolder()` rend le chemin effectif. Sans `setPlayerFolderName`, le nom vient de `setProjectName`, ses caractères interdits remplacés par `-`. Javadoc : changer ce nom après la sortie fait perdre les sauvegardes de vue.
- `main/internal/PlayerFolders` : calcul pur (système, variables d'environnement, dossier personnel, nom) → `Path`. `APPDATA` absent → `<home>/AppData/Roaming` ; `XDG_DATA_HOME` vide ou relatif → `~/.local/share`.
- `Engine.setupCore` : INFO `playerData` avec le dossier retenu, WARNING `config` si livré et `DEBUG` ; entrée standard non lue quand le jeu est livré.
- `EnginesZone` (démo) : dossier du second moteur sous `getPlayerDataFolder()` de la configuration.
- Tests : `PlayerFoldersTest` (trois systèmes, variables absentes ou relatives), `EngineConfigTest` ou équivalent (noms refusés, nom remplacé, `setPlayerDataFolder` gagne, développement inchangé), `PlayerDataFolderKitTest` (le kit garde son dossier temporaire, propriété posée comprise).
- Fusionnable seule.

### 2. Échec visible par le joueur
- API publique (package `main`, déclarée dans les listes `@API`, `ExtensibleClasses` si besoin) : `IFailureHandler` (`void failed(EngineFailure failure)`), `EngineFailure` (`final` : nom du projet, code `ListError`, exception ou `null`, `Path` du journal ou `null`), `EngineConfig.setFailureHandler`, `ERROR_DIALOG_PROPERTY = "mightylib.errorDialog"` (`true`/`false`, défaut : la valeur de `mightylib.packaged`).
- `EngineLoop.ILoopEntry` : l'échec (statut de setup ou exception) est donné à l'entrée, séparé du code de sortie, car une scène peut rendre n'importe quel nombre. `MainLoop.run(EngineConfig)` appelle le gestionnaire **après** `loop.run()`, sur le même thread : fenêtres détruites (un plein écran cacherait la boîte), journal fermé, autres moteurs finis. Seulement pour le moteur de `run`, pas pour ceux de `launch`. Une exception du gestionnaire : `Logger.LogException`, code de sortie inchangé.
- `FailureDialog` (interne, gestionnaire par défaut) : `SDL_ShowSimpleMessageBox`, sans fenêtre parente. Texte : titre = nom du projet ; « <jeu> could not start » pour `LIBRARIES_LOAD_FAIL` et `WINDOW_CREATION_FAIL` avec le conseil sur OpenGL 3.3 et le pilote ; « <jeu> has stopped because of an error » sinon ; puis le chemin du journal. SDL absent ou en échec (`UnsatisfiedLinkError` compris) : WARNING, jamais une seconde erreur.
- Tests : `EngineLoopTest` (statut de setup, exception de setup et de tick signalés une fois ; sortie voulue avec un code quelconque et interruption non signalées), `FailureDialogTest` (textes par code, sans SDL), gestionnaire du jeu appelé après l'arrêt, gestionnaire qui lève.
- À vérifier à la main : la boîte sous Windows (`-Dmightylib.errorDialog=true` et une scène qui lève une exception).
- Fusionnable seule.

### 3. Profil `game-folder`
- `base-parent` : versions de `maven-dependency-plugin` (3.7.0) et `maven-antrun-plugin` (3.1.0) dans `pluginManagement`.
- `game-parent`, profil `game-folder` (activé par `-P`), propriétés que le jeu peut changer :
  - `mightylib.package.name` : nom de l'exécutable et du dossier, défaut `${project.name}` ;
  - `mightylib.package.modules` : modules du JDK du moteur (liste des essais ; contrôlée par l'étape 5) ; `mightylib.package.extraModules` : ceux du jeu (`jdk.localedata`, `jdk.crypto.ec`…), vide ;
  - `mightylib.package.jvmOptions` : options de la JVM en plus, vide.
- Phase `package`, dans l'ordre : `dependency:copy-dependencies` (portée `runtime`) dans `target/game-folder/lib`, dossier vidé avant (un ancien jar ne doit pas rester) ; puis `antrun` : jar du jeu ajouté ; version sans ce qui suit le premier `-` ; ancien dossier supprimé (`jpackage` refuse d'écraser) ; `${java.home}/bin/jpackage` avec `--jlink-options "--strip-debug --no-header-files --no-man-pages --compress zip-6"`, `--java-options -Dmightylib.packaged=true`, `--icon` si le fichier existe ; contenu de `src/main/package/files/` copié à la racine du dossier (licences, lisez-moi) ; archive.
- Résultat : `target/game-folder/out/<nom>/` et `target/<artifactId>-<version>-windows-x64.zip` ou `-linux-x64.tar.gz` (`tar` du système, pour garder le droit d'exécution ; architecture lue dans `os.arch`).
- `jpackage` absent (JRE, JDK < 16) ou `mightylib.mainClass` vide : arrêt avec un message qui dit quoi faire.
- Une exécution optionnelle par `if:set`/`unless:set` d'Ant. Si Ant ne le permet pas proprement : s'arrêter et demander, ne pas écrire de plugin Maven.
- Vérification : jeu de la leçon fabriqué par `python tools/manual.py getting-started` avec le profil (seule commande du moteur autorisée à installer).
- Fusionnable avec l'étape 4 ou seule.

### 4. Démo livrable et icônes
- `demo/pom.xml`, dans le profil `game-folder` seulement : `../resources` ajouté aux ressources sous `assets/<espace de noms de DemoPlugin>/`, sans `models/backpack` (36 Mo, licence à part : `Scene3D` affiche son message). Le jar normal ne change pas, le rechargement à chaud en développement non plus. Vérifier que les deux `<resource>` de `game.properties` du parent restent actives.
- `tools/make_icon.py <image.png> <dossier>` (bibliothèque standard) : agrandit l'image d'un facteur entier sans lissage jusqu'à 256 × 256, écrit `icon.png` et `icon.ico` (un `.ico` peut contenir un PNG). Refuse une image non carrée ou qui ne divise pas 256. Tests dans `tools/tests`. Icône de la démo (32 × 32) générée dans `demo/src/main/package/`.

### 5. Vérifier un dossier livré, en local et dans la CI
- `scenario.py --packaged <dossier>` : lance l'exécutable d'un dossier fabriqué, depuis un dossier de travail vide et avec un dossier du joueur temporaire (`APPDATA` ou `XDG_DATA_HOME`), options de la JVM par `JAVA_TOOL_OPTIONS` (`-Dmightylib.errorDialog=false` : une boîte bloquerait la CI). Mêmes étapes que d'habitude par le serveur de debug (jeu en `DEBUG`). En plus : code de sortie 0, journal écrit dans le dossier du joueur, rien dans le dossier de travail.
- CI, partie `examples` : dossier de la leçon ; partie `demo` : dossier de la démo ; chacun lancé une fois sous `xvfb-run`. Étapes de la démo : une scène de sprites, une de texte, `Sound2D`, une de scripts, une de SVG, puis `problems` vide. Archives gardées comme artefacts du workflow. Surveiller la durée de chaque partie.
- **Ce que l'acceptation prouve de plus que Dualz** : Dualz (duel à écran fixe, ressources dans son jar) a déjà démarré en essai. La démo ajoute les scripts Lua, les cartes, les SVG et la commande `screenshot` ; la leçon, un jeu tiers sans aucune ressource ; la CI, Linux.

### 6. Manuel, documents, notes des jeux
- Manuel anglais : `share-your-game.md` commence par le dossier livré (commande, contenu, icône, version, dossier du joueur, essai sur une machine sans Java, itch.io et Steam en quelques lignes) ; le jar complet devient la variante pour qui a Java. Page française : en lot plus tard (`docs/manuel.md`).
- Documents ci-dessous, bilan, vérifications finales.

## Démo
Pas de nouvelle scène : rien ne se voit en jeu. La démo est elle-même livrée (étapes 4 et 5). Pas d'exemple dans `manual/examples` : la page montre des commandes et un pom.

## Documents à mettre à jour à la fin
- `architecture/` : nouveau `dossier-de-jeu.md` (profil, contenu, propriétés, limites) et sa ligne dans `index.md` ; `structure.md` (`game-parent`), `demarrage.md` (jeu livré, WARNING `DEBUG`), `donnees-joueur.md` (emplacement par système ; retirer le renvoi à `futur-discussion.md`), `boucle.md` (échec signalé après la boucle).
- `later.md`, « Distribution et versions » : retirer « Erreur lisible par le joueur », « Dossier du joueur par système », « Image `jlink` » et la part « script de paquet » et « page du manuel » de « Outils de sortie d'un jeu » (il reste le modèle de CI d'un jeu tiers) ; réduire « Natifs de Lua » et « Jar multi-release » à ce qui concerne la publication du jar.
- `futur-discussion.md`, « Production et distribution » : l'installeur seulement si un jeu se distribue hors de Steam et d'itch.io (Inno Setup, à partir du dossier).
- `limites.md`, « Poms et build » : macOS (`-XstartOnFirstThread`, signature), un dossier par système, exécutable non signé (avertissement SmartScreen possible), textes de la boîte en anglais.
- `decisions.md` : décisions 2, 3, 5 et 6 avec leur pourquoi. `debug-tools.md` : `--packaged`, `make_icon.py`, étapes de la CI. `docs/tests.md` : tests ajoutés. `licence.md` : les jars séparés remplissent la demande de la LGPL ; `runtime/legal` contient les licences de Java.
- `docs/notes-moteur.md` des jeux, marqué « (moteur, branche `feature/game-folder`) », en rappelant que l'ajout demande de réinstaller le moteur :
  - Dualz : la commande, `mightylib.package.name`, l'icône à générer (64 × 64), passer en `RELEASE`, le dossier du joueur, l'essai de l'overlay de Steam (ci-dessous) ;
  - Historia : mettre `resources/` dans `src/main/resources/assets/<espace de noms>/` et appeler `classpath()`, puis la même commande.
- Boîtes `manques-moteur.md` : vides, rien à ranger ni à supprimer.
- Supprimer ce plan (`/pr-ml`).

## Hors périmètre
- Installeur, signature de l'exécutable, mises à jour automatiques : `futur-discussion.md` et `limites.md`.
- Liste des licences des bibliothèques, rapport de plantage, publication du moteur, modèle de CI d'un jeu tiers : restent dans `later.md`.
- SDK de Steam : `later.md`, « Intégrations plateformes ».
- Paquets Dualz et Historia : faits par la discussion de chaque jeu.

## Questions restantes
Aucune. Seul accord à demander au début : le téléchargement d'Ant par Maven (« Pour démarrer »).

## Modèles recommandés
- **Discussion A**, étapes 1 à 3 : Claude Opus 5.6, effort `high` (API publique durable, fin de boucle délicate, profil Maven dont une partie n'est pas éprouvée). Étapes 4 à 6 : Claude Sonnet 5.6, effort `medium` (outil court, CI, docs).
- **Discussion B** : Claude Opus 5.6, effort `high` (diff réparti entre moteur, poms, outils et CI).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/dossier-de-jeu.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/game-folder`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur :
  - le zip de la démo, décompressé et lancé sur un PC Windows sans Java ;
  - la boîte de message (exécutable de la démo avec une erreur provoquée) ;
  - l'icône de l'exécutable dans l'explorateur ;
  - l'overlay de Steam : « Ajouter un jeu non Steam » sur l'exécutable, puis Maj+Tab en jeu. Le lanceur de `jpackage` [démarre un second processus](https://bugs.openjdk.org/browse/JDK-8301247) sous Windows, et rien ne dit si l'overlay s'y accroche. En cas d'échec : ligne dans `limites.md`, autre lanceur (packr) à étudier.
  La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/game-folder`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2026-12-28)
**Fait** : les six étapes, un commit chacune, sur `feature/game-folder`. Notes laissées, non commitées, dans `docs/notes-moteur.md` de Dualz et d'Historia.

### Écarts au plan
- **Ressources de la démo dans un jar à part** (`mightylib-demo-resources.jar`, préfixe `assets/demo-resources/`, ajouté par `DemoPlugin` s'il est là), pas en `<resource>` : `textures/textures.json` et `textures/sources/replaced.png` existent dans les deux dossiers, et une copie dans `target/classes` cacherait `resources/` aux lancements suivants (plus de rechargement à chaud). Modèles hors de git exclus aussi (`basicShape`, `weapon`, `world`), pas seulement `backpack`.
- **`target/game-folder` supprimé en `process-classes`**, pas en `package` : un jeu peut ainsi y mettre ses propres jars en `prepare-package`.
- **`jlink`** : `--strip-native-commands` en plus ; compression `2` avant le JDK 21, qui n'a pas `zip-6`.
- **`mightylib.errorDialog` vaut aussi pour le gestionnaire du jeu**, pas seulement pour la boîte du moteur : une boîte traduite bloquerait sinon le développement et la CI.
- **`tools/manual.py getting-started --game-folder`** : option ajoutée, pour la CI et la vérification de la leçon.
- Artefacts de la CI : seulement les archives Linux, gardées 7 jours.

### Vérifié (Windows 11, JDK 21.0.9)
- Sur `771b7820` (dernier commit hors ce bilan) : suite complète, `mvn -o -T 2 test`, 6 508 tests, 0 échec, 26 ignorés ; `tools/tests`, 249 tests ; démo en développement par `scenario.py --strict` (`Sprites2D`, second moteur de `Windows2D`, `Resources2D`) : 0 erreur, 0 avertissement, `data/` et `data/second-engine` inchangés. `manual.py build` : fait sur le même contenu, juste avant ce commit.
- Dossier de la démo (zip de 55 Mo) et de la leçon (50 Mo) fabriqués puis lancés par `scenario.py --packaged` : 0 erreur, journal dans le dossier du joueur, rien dans le dossier de travail (étape 5). Reconstruction par-dessus un ancien dossier, nom avec une espace, options de JVM, module en plus, `files/`, classe principale vide (étape 3).
- Boîte de message : une seule, après la fermeture de la fenêtre, code de sortie 7 ; son texte n'est vérifié que par les tests.
- `ci.yml` lu par un analyseur YAML ; ses nouvelles étapes n'ont jamais tourné.

### Non vérifié
- **Linux** : aucun essai local ; la CI de la branche est la première preuve (`tar.gz`, `bin/`, `xvfb-run`).
- JDK 16 à 20, macOS (hors périmètre), couverture (plancher de 92 % ni mesuré ni relevé ici ; le job `coverage` de la CI le contrôle).

### À vérifier à la main
1. **Sans Java** : `mvn -P game-folder package -DskipTests -pl demo -am`, puis `demo/target/mightylib-demo-1.1-SNAPSHOT-windows-x64.zip` décompressé et lancé sur un PC Windows sans Java.
2. **Boîte de message** : l'exécutable de la démo lancé avec `JAVA_TOOL_OPTIONS=-Dmightylib.resources.strict=true`, scène `Resources2D`, touche B : la fenêtre se ferme, puis la boîte dit que la démo s'est arrêtée, avec le chemin du journal.
3. **Icône** de `mightylib-demo.exe` dans l'explorateur, nette en petit et en grand.
4. **Overlay de Steam** : « Ajouter un jeu non Steam » sur l'exécutable, puis Maj+Tab en jeu. En cas d'échec : ligne dans `limites.md`, autre lanceur (packr) à étudier.
