# Dossier de jeu

`mvn package -P game-folder`, dans le projet d'un jeu (parent `mightylib-game-parent`), fabrique le dossier donné au joueur (exécutable, jars, Java réduit) et son archive, pour itch.io et Steam, sans installeur. Page du manuel : « Share your game ».

- **Profil `game-folder`** (`game-parent/pom.xml`), activé par `-P`, en plugins standard (dependency, antrun, versions dans `base-parent`) ; sans effet dans un projet sans `src/main` (ce pom lui-même). Dans l'ordre :
  1. `process-classes` : `target/game-folder/` supprimé (un ancien jar ne reste pas, `jpackage` refuse d'écraser) ;
  2. `package` : dépendances de portée `runtime` et jar du jeu dans `target/game-folder/lib/`. Un jar que le jeu y écrit en `prepare-package` part avec les autres ;
  3. `jpackage --type app-image` du JDK du build, avec `-Dmightylib.packaged=true` parmi les options de l'exécutable, puis `src/main/package/files/` copié à la racine du dossier ;
  4. archive `target/<artifactId>-<version>-<windows|linux>-<x64|arm64>` : `.zip` sous Windows, `.tar.gz` par le `tar` du système sous Linux (droit d'exécution gardé).
- **Résultat** : `target/game-folder/out/<nom>/`. Windows : `<nom>.exe`, `app/` (jars sur le classpath, jamais le jar complet), `runtime/` ; Linux : `bin/<nom>`, `lib/app/`, `lib/runtime/`. Environ 65 Mo, archive de 50 Mo, sans les ressources du jeu.
- **Propriétés** que le jeu peut changer : `mightylib.package.name` (défaut `${project.name}`), `mightylib.package.modules` (modules du JDK dont le moteur a besoin), `mightylib.package.extraModules` (ceux du jeu), `mightylib.package.jvmOptions`. Icône : `src/main/package/icon.ico` (Windows) ou `icon.png` (Linux), faites par `tools/make_icon.py`.
- **Version** donnée à `jpackage` : celle du pom sans ce qui suit le premier `-` (il ne veut que des nombres) ; l'archive et le jeu gardent la version entière.
- **Arrêts avec un message** : système autre que Windows ou Linux, `mightylib.mainClass` vide, JDK sans `jpackage` ou plus ancien que 16.
- **Un nouveau `requires` d'un module du JDK dans le moteur s'ajoute à `mightylib.package.modules`** : `jlink` ne le voit pas, les jars étant sur le classpath.
- **Jeu livré** (`EngineConfig.isPackaged`, propriété `mightylib.packaged`) : dossier du joueur du système (`donnees-joueur.md`), boîte de message d'un échec (`boucle.md`), entrée standard non lue et WARNING en `DEBUG` (`demarrage.md`). Un autre lanceur (packr) obtient le même comportement en donnant la propriété.
- **Ressources** : celles du jeu doivent être dans son jar (`assets/<espace de noms>/`, `classpath()`). La démo lit `resources/` à la racine du dépôt : son profil les met dans un jar à part (`mightylib-demo-resources.jar`, préfixe `assets/demo-resources/`, sans les modèles gardés hors de git), que `DemoPlugin` ajoute à ses sources s'il est là. Déclarées en `<resource>`, elles seraient copiées dans `target/classes` et cacheraient `resources/` aux lancements suivants, sans rechargement à chaud.
- **Vérification** : `scenario.py --packaged <dossier>` (`debug-tools.md`), lancé par la CI sur la leçon et sur la démo (Linux).
