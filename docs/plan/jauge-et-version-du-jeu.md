# Jauge et version du jeu à l'exécution

**Statut : validé le 2026-12-26.** Deux petits ajouts indépendants dans une seule branche ; ils retirent les deux derniers contournements de Dualz (`C:\Autres\Projet\Dualz`, `documents/05-besoins-moteur.md`, points 11 et 16).

En bref :
- **Jauge** : `GaugeRenderer` (`graphics.renderer._2D.shape`), un rectangle coupé en deux parties, la remplie et le reste, chacune avec sa couleur ; couleur, texture ou région ; quatre sens droits et deux radiaux ; valeur brute, bord au pixel.
- **Version** : écrite dans le seul pom du jeu, portée par un fichier filtré (`META-INF/mightylib/game.properties`), lue par `engine.projectVersion()` (`ProjectVersion`), écrite dans l'en-tête du journal avec le moteur, Java et le système.

## Pour démarrer
- Branche : `feature/gauge-game-version`, depuis `dev`.
- Lire : `docs/architecture/rendu-formes-2d.md`, `docs/architecture/demarrage.md`, `docs/architecture/structure.md` (poms) ; points 7, 14 et 16 de `docs/bonnes-pratiques.md` ; `demo/CLAUDE.md` ; `docs/manuel.md` pour les pages.
- Compiler et tester avec les commandes de `CLAUDE.md`. Vérifier en jeu avec `tools/scenario.py`, en prévenant l'utilisateur. Ne jamais lancer `tools/install.py` pour un jeu.

## Contexte : ce qui existe

### Jauge
- Rien dans la bibliothèque (`docs/limites.md`, GUI, « Jauge »). `ArcRenderer` fait déjà un anneau ou un secteur de couleur lissé, mais pas une icône carrée qui se remplit.
- **Modèle à suivre : `RepeatedImageRenderer`** (même package, `final`, `extends MeshRenderer implements IFlashable`) : espace local de 1 × 1 mis à l'échelle de la taille, `setPosition(x, y)`, `setSize`, `setSizePix`, `setReferenceDirection`, `setTextureRegion` (gauche, droite, haut, bas, copiée, `null` = entière), `setPixelSnap`/`isPixelSnapped`, `submitToBatch` par `beginDraw`/`flash`/`vertex`/`index`/`endDraw`, dessin seul par le mesh.
- `Renderer.batchColor()` donne la couleur du dessin : `setColorMode` pour un programme de couleur (`COLOR_SHAPE_2D`), la teinte (`setTintColor`) pour un programme de texture (`TEXTURE_2D`). Le lot prend une couleur par dessin et un nombre libre de sommets : deux dessins de même état partent dans un même appel.
- Aides : `Direction.AnchorOffset` (référence), `imagePixelsPerUnit`, `cameraPixelsPerUnit`, `EPixelSnap` (`AUTO` suit la caméra, qui arrondit en mode d'échelle `INTEGER`), `RepeatedImageRenderer.CopyPixels` (pixels d'une région, arrondis au nombre entier).
- Contournements écrits à la main : `PowerHud` de Dualz (rectangle sombre dont hauteur et position sont recalculées à chaque tick) et `ThrowField.display` de la démo (deux `fill` pour la force du lancer, `GAUGE_WIDTH`).
- Tests modèles : `RepeatedImageRendererTest` (`mightylib`, sans GL), `RepeatedImageGLTest` (`mightylib-test`, pixels relus).

### Version
- `EngineConfig` a `setProjectName`, pas de version. `Engine.setupCore` pose `logFile` puis la console, puis écrit « Start program » : aucune ligne ne dit quel jeu ni quelle version tourne. `Engine.describe()` (commande `engines`) donne `project`, sans version.
- Aucun `<resources>` ni filtrage dans les poms. `demo/`, `manual/examples/`, `manual/getting-started/` et Dualz héritent de `game-parent/pom.xml` ; `mightylib/` hérite de la racine.
- Vérifié sur un projet jetable (Maven d'IntelliJ, hors ligne) : deux `<resource>` déclarées dans un pom qui hérite de `mightylib-game-parent` passent à un jeu enfant ; `version=@project.version@` devient `version=1.6.0-SNAPSHOT` (la version de l'enfant), et un autre fichier qui contient `${project.version}` reste intact. **Pas vérifié : un lancement depuis IntelliJ.**
- Dans le kit de test, seul un ERROR non annoncé fait échouer un test ; un WARNING, non.

### Ailleurs
- Godot : `TextureProgressBar`, trois textures (dessous, remplissage, dessus), sens droits et radiaux, composant d'interface. Notre jauge s'en écarte : simple renderer (nos composants `GUI` servent à être sélectionnés), deux parties d'une même image plutôt que trois textures ; un cadre reste un renderer à part.
- Spring Boot : son pom parent hérité active le filtrage avec `@…@`, pour ne pas toucher aux `${…}` des fichiers du projet. Le manifeste (`getImplementationVersion`) rend `null` hors d'un jar. IntelliJ oublie parfois le filtrage jusqu'à « Reload All Maven Projects » : ce cas doit se voir.

## Décisions

### Jauge
1. **Un renderer, pas un composant GUI** : `GaugeRenderer`, `final`, package `shape`, utilisable dans un HUD, un monde ou un écran de chargement, sans menu ni souris.
2. **Deux parties** : `setColors(remplie, reste)`, copiées ; blanc et transparent par défaut ; une partie d'alpha 0 n'est pas dessinée. Le même objet fait une barre avec son fond, une icône qui se remplit, une ombre qui se retire.
3. **Contenu** : couleur (`COLOR_SHAPE_2D`), texture ou région (`TEXTURE_2D` ; les couleurs sont alors des teintes). Un clip d'animation reste dessiné par `Animation2DRenderer`, avec une jauge de couleur posée dessus.
4. **Sens** : `EGaugeFill` = `LEFT_TO_RIGHT` (défaut), `RIGHT_TO_LEFT`, `BOTTOM_TO_TOP`, `TOP_TO_BOTTOM`, `CLOCKWISE`, `COUNTER_CLOCKWISE` (radiaux : depuis le milieu du haut, autour du centre). L'angle se compte sur le rectangle ramené à un carré : à 1/8, l'aiguille est toujours dans le coin, quelle que soit la forme.
5. **Valeur brute** : `setValue(float)` bornée à 0..1, `NaN` refusé (`IllegalArgumentException`). Pas d'`update`, pas d'horloge. Un lissage se fait avec un `FloatTweening` du jeu, montré dans le manuel.
6. **Bord au pixel** : `setPixelSnap(EPixelSnap)`, `AUTO` par défaut, comme `RepeatedImageRenderer`. Arrondi au pixel de l'image (texture) ou de la caméra (couleur), sur les sens droits. Arrondie, une valeur strictement entre 0 et 1 laisse au moins un pixel à chaque partie : pleine seulement à 1, vide seulement à 0. Pas d'arrondi si l'axe a moins de deux pixels, ni pour un radial (son bord n'est pas lissé, donc déjà net dans l'image virtuelle).
7. **Pas d'accès Lua** : les scripts n'ont aucun dessin de HUD ; la jauge y viendra avec lui.

### Version
8. **Fichier filtré** : le jeu a `src/main/resources/META-INF/mightylib/game.properties`, une ligne fixe `version=@project.version@`. `game-parent` active le filtrage pour ce seul fichier ; toutes les autres ressources restent copiées telles quelles.
9. **`ProjectVersion`** (`main`, `final`, immuable) : `of(texte)`, `unknown()`, `full()` (`1.6.0-SNAPSHOT`), `release()` (`1.6.0` : seul le suffixe `-SNAPSHOT` est retiré, `1.6.0-beta.2` reste), `isSnapshot()`, `isKnown()`, `equals`/`hashCode`, `toString()` = `full()`. Lue par `EngineConfig.getProjectVersion()` et `Engine.projectVersion()`.
10. **Priorité** : `EngineConfig.setProjectVersion(String)` (non vide, `null` = reprendre le fichier), puis le fichier, puis inconnue. Un jeu qui n'hérite pas de `game-parent` copie le bloc `<resources>` donné par le manuel ou appelle ce setter.
11. **Inconnue** : `isKnown()` faux, les deux textes valent `unknown`, jamais `null`, le jeu démarre. Fichier absent : seul l'en-tête le dit. Fichier non remplacé (la valeur contient `@` ou `${`), vide ou illisible : WARNING `config`, qui dit de recharger les projets Maven ou de vérifier le filtrage du pom.
12. **En-tête du journal** : un INFO `engine` juste avant « Start program », donc vu aussi par la console : `Dualz 1.6.0-SNAPSHOT, MightyLibrary 1.1-SNAPSHOT, Java 21.0.9, Windows 11`. La version du moteur suit le même chemin (`META-INF/mightylib/engine.properties`, filtré par `mightylib/pom.xml`) et reste interne.

## Étapes (un commit chacune)

### 1. `GaugeRenderer`
- Créer `EGaugeFill` et `GaugeRenderer` dans `graphics/renderer/_2D/shape`, et la découpe sans GL dans `shape/internal/GaugeCut` : à partir de la valeur et du sens, les sommets (repère du rectangle 0..1) et les triangles de chaque partie, dans des tableaux réutilisés (aucune allocation par dessin). Droit : un quad par partie. Radial : éventail depuis le centre, coins du carré compris (au plus 5 triangles par partie) ; les deux parties partagent exactement les sommets de la coupe, donc ni trou ni recouvrement.
- `display()` dessine la partie remplie puis le reste : couleur ou teinte de la partie, puis `super.display()`, ce qui garde un seul chemin pour le lot et le dessin seul. Partie vide ou d'alpha 0 : rien. Coordonnées de texture prises dans la région, qui les borne aussi (`textureRegion` du lot).
- Setters chaînés : `setPosition`, `setSize`, `setSizePix`, `setReferenceDirection`, `setTextureRegion`, `setFill`, `setColors`, `setValue`, `setPixelSnap`, `setFlash`/`clearFlash` ; getters. Javadoc avec un exemple de barre de vie en quatre lignes.
- Tests sans GL (`GaugeCutTest`, `GaugeRendererTest`) : quatre sens droits ; radial à 0, 1/8, 1/4, 1/2, 7/8 et 1, dans les deux sens ; somme des aires des deux parties = 1 ; coupe partagée ; arrondi (0,001 → un pixel, 0,999 → un pixel de reste, 0 et 1 exacts, axe d'un pixel) ; valeur bornée, `NaN` refusé ; région retournée.
- Test GL (`GaugeGLTest`, `mightylib-test`, sur le modèle de `RepeatedImageGLTest`) : pixels des deux parties pour une couleur, une région d'atlas et un radial ; mêmes pixels dans le lot et dessiné seul ; aucun pixel des régions voisines.

### 2. Démo de la jauge
Voir « Démo ». Compléter `Throw2DTest` (la jauge montre la force du niveau).

### 3. Version : fichiers filtrés et lecture
- `game-parent/pom.xml` : deux `<resource>` sur `src/main/resources`, l'une filtrée qui n'inclut que `META-INF/mightylib/game.properties`, l'autre qui l'exclut, avec un commentaire (un jeu qui déclare ses propres `<resources>` remplace celles-ci et doit les recopier). `mightylib/pom.xml` : pareil pour `engine.properties`.
- Ajouter `game.properties` à `demo/`, `manual/examples/` et `manual/getting-started/` ; `engine.properties` à `mightylib/`.
- `ProjectVersion` (`main`) et le lecteur interne `main/internal/BuildVersions` (chargeur de classes du moteur ; `META-INF` n'est pas un package, donc lisible aussi en modules : le vérifier). Plusieurs `game.properties` de versions différentes : la première trouvée et un WARNING `config` qui nomme les adresses et `setProjectVersion`.
- `EngineConfig.setProjectVersion`/`getProjectVersion`, `Engine.projectVersion()`. Les WARNING partent de `setupCore`, pas du getter.
- Tests : `ProjectVersionTest` (suffixe, préversion, inconnue, égalité), `BuildVersionsTest` (valeur, absent, `@project.version@`, `${project.version}`, vide, deux fichiers), configuration qui gagne sur le fichier. Dans la démo, `engine.projectVersion().full()` égale la version de son pom, lue par le test : c'est la preuve du filtrage par `game-parent`.

### 4. En-tête du journal
- L'INFO de la décision 12 ; champ `version` dans `Engine.describe()` (commande `engines`, `docs/debug-tools.md`).
- Tests : `HeadlessEngineTest` (la ligne avec version connue puis inconnue, présente dans `logs/latest.log`), test de la commande `engines`.
- Menu de la démo (`Menu2D`) : `release()` en petit dans un coin.

### 5. Manuel et documents
- Guide anglais `manual/en/guides/gauges.md` avec un exemple testé `GaugeExample` dans `manual/examples` : barre de vie, icône radiale, retard d'une barre par `FloatTweening`, clip animé sous une jauge. Le lier dans `guides/index.md`, `hold-and-idle.md`, `menu-to-result.md` et `scheduling.md` (`Cooldown.progress()`).
- `getting-started/create-a-game.md` : le fichier `game.properties`, son rôle, `engine.projectVersion()`. `share-your-game.md` : section « The version of your game » (changer le pom, `full()` ou `release()`, bloc `<resources>` d'un jeu sans `game-parent`, « Reload All Maven Projects »).
- Documents de la section plus bas, bilan de ce plan, note pour Dualz.
- Vérifications finales : suite complète, `scenario.py`, `python tools/manual.py build`, `python tools/manual.py getting-started` (la leçon change), et le jar complet (`package`) : il contient les deux fichiers, remplacés.

Les étapes 1 et 2 peuvent être fusionnées sans les étapes 3 et 4, et l'inverse.

## Démo
- **`DemoLoadingScene`** : une barre de chargement sous « LOADING n / total » (couleur, gauche à droite).
- **`Sprites2D`, nouvelle zone `gauges`** (sous `scrolling`, déclarée dans `DemoScenes`) : une barre par sens droit, une région d'atlas qui se remplit en radial dans les deux sens, une image assombrie qui reprend ses couleurs ; valeur qui va et vient, une touche qui la fige.
- **Acceptation, autre genre que Dualz** : `Throw2D` (concours de lancer) remplace ses deux `fill` par une `GaugeRenderer`. La jauge y montre une force tenue par le joueur, qui monte puis redescend, dans le monde et en tuiles, et non une recharge en pixels sur un HUD : cela prouve en plus la taille en unités, la valeur qui baisse et la couleur changée à chaque tour.
- Vérification : `python tools/scenario.py "scene Sprites2D" wait-loaded "zone gauges" "?gl summary"`, puis `Throw2D`.

## Documents à mettre à jour à la fin
- `docs/architecture/rendu-formes-2d.md` (la jauge et ses tests), `demarrage.md` (version, priorité, en-tête), `journal.md` (première ligne du fichier), `structure.md` (ressources filtrées des poms), `demo.md` (zone, chargement, menu).
- `docs/decisions.md` : jauge = renderer à deux parties, pas composant GUI ; version par fichier filtré plutôt que manifeste ou fichier généré.
- `docs/limites.md` : supprimer la ligne « Jauge ». Ajouter, « si un jeu le demande » : jauge en découpe en 9 ou qui suit un clip d'animation, départ radial ailleurs qu'en haut, jauge en Lua (avec un HUD de script).
- `docs/later.md`, « Distribution et versions » : supprimer « Version du jeu à l'exécution » ; dans « Rapport de plantage », le résumé reprend l'en-tête du journal.
- `docs/tests.md`, `docs/debug-tools.md` (`engines`).
- `C:\Autres\Projet\Dualz\docs\notes-moteur.md`, sections « Interface du duel » et « Version », marquées « (moteur, branche `feature/gauge-game-version`) ». Dire que les deux demandent d'abord de réinstaller le moteur depuis la discussion du jeu :
  - `PowerHud` : remplacer `shadow` par une `GaugeRenderer` de couleur de 32 × 32, `setFill(TOP_TO_BOTTOM)`, `setColors(transparent, SHADOW)`, `setValue(slot.drawn() != null ? 1 : slot.reloadProgress())` ; plus de hauteur ni de position recalculées.
  - Version : ajouter `src/main/resources/META-INF/mightylib/game.properties`, supprimer `Main.VERSION`, afficher `engine().projectVersion().release()` dans `MenuScene`. Le menu montrera `1.6.0` au lieu de `1.6`.
- Les `manques-moteur.md` d'Historia et de Dualz étaient vides à l'écriture de ce plan : rien à y retirer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Lissage intégré, découpe en 9, clip d'animation dans la jauge, Lua (`limites.md`).
- Rapport de plantage, dossier du joueur par système, paquets : restent dans `later.md`, « Distribution et versions ».
- API publique pour la version du moteur : aucun jeu ne la demande.
- Traduction française des pages : en lot, avant une version publiée (`docs/manuel.md`).

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A, étapes 1 et 2** : Opus 5.6, effort `high` (API publique durable, découpe radiale, deux chemins de dessin). **Étapes 3 à 5** : Sonnet 5.6, effort `medium` (choix déjà faits, poms et docs).
- **Discussion B** : Opus 5.6, effort `medium` (diff moyen, à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/jauge-et-version-du-jeu.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/gauge-game-version`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. Vérifications à la main prévues :
  - lancer la démo depuis IntelliJ après « Reload All Maven Projects » : la première ligne du journal montre la version du pom, sans WARNING ;
  - zone `gauges` de `Sprites2D` : bords nets, aucun trou entre les deux parties, radial qui part du haut ;
  - `Throw2D` : la jauge de force monte, redescend et prend la couleur du joueur ;
  - barre de l'écran de chargement au premier chargement d'une scène lourde.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/gauge-game-version`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
Les cinq étapes, un commit chacune, sur `feature/gauge-game-version` : `GaugeRenderer`, démo de la jauge, version du jeu et du moteur à l'exécution, en-tête du journal, manuel et documents. Note laissée dans `Dualz/docs/notes-moteur.md` (sections « Interface du duel » et « Version »), **non commitée** dans ce projet.

### Écarts au plan
- Pas de `GaugeRendererTest` sans GL : un renderer ne se construit pas sans vue. La valeur bornée, `NaN` et les couleurs copiées sont testés dans `GaugeGLTest`, la région retournée dans `GaugeCutTest`.
- Deux fonctions de `RepeatedImageRenderer` (alignement sur les pixels) sont partagées avec la jauge, visibles dans leur package seulement.
- Le WARNING d'une version absente ou non remplacée s'écrit juste après « Start program », pour que l'en-tête reste la première ligne ; la version y est alors écrite `(version unknown)`.
- Étapes 3 à 5 faites avec Opus 5.6 au lieu de Sonnet 5.6.

### Vérifié (sur `62352203`)
- Suite Java complète, lancée en trois parties à la fois (moteur et kit de test, démo, exemples du manuel) : aucun échec.
- `python tools/manual.py build` (juste avant ce commit, `manual/` inchangé depuis), `python tools/manual.py getting-started` et les tests de `tools/tests` : sans erreur.
- `package` sans les tests : le jar complet de la démo contient `game.properties` et `engine.properties`, à la version du pom.
- `scenario.py`, démo lancée en modules : première ligne du journal `Java-MightyLibrary 1.1-SNAPSHOT, MightyLibrary 1.1-SNAPSHOT, Java 23, Windows 11`, même version par `engines`, aucune fuite dans `Sprites2D`, 0 erreur et 0 warning.
- Captures : zone `gauges` (bords nets, pas de trou, radial qui part du haut), jauge de `Throw2D` à la couleur du joueur 1, version `1.1` en bas à droite du menu.

### À vérifier à la main
- Démo lancée depuis IntelliJ après « Reload All Maven Projects » : la première ligne du journal montre la version du pom, sans WARNING.
- `Throw2D` : la jauge monte puis redescend tant que la touche est tenue, et prend la couleur du joueur 2 à son tour.
- Barre de l'écran de chargement au premier chargement d'une scène lourde.
- Zone `gauges` de `Sprites2D` en mouvement (`H` fige la valeur).
