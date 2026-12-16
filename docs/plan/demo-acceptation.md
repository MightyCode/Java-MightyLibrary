# Plan — Démo : acceptation du regroupement des scènes

**Statut** : validé (2026-12-16).

Dernier objectif du gros point « Démo : scènes regroupées par thème » (`docs/current.md`, puce « Acceptation »). La table `PENDING` de `DemoScenesTest` est vide ; il reste à tenir le critère de fin : aucune scène ne double un exemple du manuel, `SEPARATE` ne garde que de vraies exceptions, plus de résidus de l'ancienne aide, docs à jour, tous les tests passent.

Décisions prises :
- `Animations2D` (doublon de l'exemple `KnightAnimations` du manuel) devient la zone `aseprite` de `Sprites2D`, à côté de `animations` ; la scène est supprimée.
- Le chevalier fait une ronde seul dans sa zone ; Espace déclenche une attaque, G garde le dessin des points et boîtes ; la teinte (T) est retirée.
- La table `PENDING` de `DemoScenesTest` est retirée (outil de transition).
- Un test refuse une ligne de `SEPARATE` inutile (scène seule dans son groupe et sa sorte) ; la ligne de `PhysicsCrates2D` part donc.
- Résidus de l'aide (texte d'aide en double, touches nommées par une lettre écrite en dur) corrigés dans ce point, avec un test qui lit les sources.
- `current.md` ne garde que son en-tête à la fin ; le prochain gros point est discuté plus tard, dans son propre `/planification-ml`.

## Pour démarrer
- Lire : `docs/architecture/demo.md` (en entier, 26 lignes), `docs/decisions.md` lignes « Démo : … » (section « Kit de test et tests »), `docs/limites.md` section « Démo », `docs/architecture/animations.md` (premier point), `docs/tests.md` par Grep sur `DemoScenes`, `Sprites2D`, `Animations2D`.
- Code : `demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/Animations2D.java` (203 lignes), `scenes/Sprites2D.java` et `scenes/sprites/*Zone.java`, `scenes/DemoScenes.java` (entrées `Animations2D` et `Sprites2D`), `demo/src/test/.../scenes/DemoScenesTest.java`, `Animations2DTest.java`, `Sprites2DTest.java`.
- Branche de sujet depuis `dev` : `feature/demo-acceptance`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- 34 scènes dans `DemoScenes.ALL` (au 2026-12-16) : 25 de 2D, 6 références, 3 de 3D.
- `DemoScenesTest` : tables `SEPARATE` (nom → raison) et `PENDING` (vide, `Map.of()`), tests `tablesNameRegisteredScenes`, `oneScenePerGroupAndKind` (ignore `REFERENCE`, `SEPARATE`, `PENDING`), règle des noms (`PENDING` exemptée, vers la ligne 304).
- `Animations2D` (GAMES / TESTBED) : chevalier `knight.aseprite.json` (clips des tags, origine, point `hand`, boîtes `hurt` et `hit` des slices, événements), entité `Knight` (liste ses `onAnimationEvent`) dans un `EntityWorld`, `AnimationComponent` + `AnimationStateMachine` (idle, walk, attack), déplacé par `ActionId.MOVE_LEFT/RIGHT_2D` (les actions de la caméra libre `DemoCamera`), Espace attaque, G `world.setAnimationDebugDrawEnabled` (commande `anim draw`), T teinte, texte d'état (state, clip, frame, 10 derniers événements), un `Text help` en plus du `DemoHelp`. `Animations2DTest` (GL) : idle, walk à gauche retourné, événement `walk frame 1: step`, attaque puis retour à idle.
- L'exemple `manual/examples/.../KnightAnimations.java` (testé par `KnightAnimationsTest`) montre le même chevalier, la même machine d'états et les événements : `Animations2D` le double. Ce qu'elle seule montre : le dessin des points et boîtes, la liste des événements à l'écran.
- `Sprites2D` (RENDERING_2D / TESTBED) : zones `tiles` (T change une tuile : `TilesZone.CHANGE_TILE`), `animations` (slimes, `AnimationsZone`), `texts`, `debug` ; caméra libre `DemoCamera.free(this)` ; classes de zone dans `scenes/sprites/`, `public final`, rectangle reçu, `launch`/`update`/`display`/`unload`, fond `DemoZoneArea`.
- Groupes après le retrait d'`Animations2D` : GAMES / TESTBED ne contient plus que `PhysicsCrates2D`, dont la ligne de `SEPARATE` devient inutile. Les autres lignes de `SEPARATE` partagent chacune leur groupe et leur sorte avec la scène principale (vérifié le 2026-12-16).
- Résidus de l'aide relevés le 2026-12-16 : `LuaScripts2D.java:43` (texte « Z Q S D / arrows, right drag, wheel: camera   ESCAPE: menu » à côté du `DemoHelp`), `LuaScripts2D.java:67` (`"F calls…"`), `Network2D.java:44` (`"C sends…"`) ; liste complète à refaire par Grep à l'étape 3.
- Mentions d'`Animations2D` hors du code : `docs/architecture/animations.md`, `docs/tests.md`, `licence.md` (ligne du chevalier), `tools/generate_knight.py` (commentaire d'en-tête). Aucune dans `SmokeCases`, le manuel ou les scénarios.
- Boîte d'Historia (`manques-moteur.md`) vide au 2026-12-16 : rien à ranger.

## Décisions
- Zone `aseprite` dans `Sprites2D`, à côté de `animations` : une fonctionnalité par zone (import Aseprite, machine d'états, événements, points et boîtes), ligne de 100 caractères claire.
- Ronde automatique plutôt que les flèches : les actions `MOVE_*_2D` sont celles de la caméra libre (une touche n'a qu'un sens par scène) ; la ronde se teste sans touches rejouées.
- Teinte retirée : la couleur d'un renderer est montrée par la zone `colors` de `Materials2D`.
- Règle de `SEPARATE` : une ligne n'est permise que si une autre scène non `REFERENCE` a le même groupe et la même sorte.
- `PENDING` retirée : plus aucun objectif de réorganisation en cours ; une prochaine réorganisation la recréera si besoin.

## Étapes
Premier commit : ce plan tel quel.

1. **Zone `aseprite` de `Sprites2D`, `Animations2D` supprimée.**
   - `scenes/sprites/KnightPatrol` (sans GL, package-private ou `public final` selon l'usage) : ronde entre deux bornes x (vitesse, pause en idle à chaque bord, retournement), demande d'attaque (pas de déplacement pendant `attack`). Sortie : direction (-1, 0, 1), retourné ou non, état voulu.
   - `scenes/sprites/AsepriteZone` (`public final`) : reçoit son rectangle ; `launch(AnimationSetData knight, …)` crée l'`EntityWorld`, l'entité qui liste ses événements, l'`AnimationComponent` et la machine d'états (reprise d'`Animations2D`) ; `update` lit Espace (attaque) et G (dessin des points et boîtes), avance la ronde, `world.update()`, dessin de debug par le `debugDraw()` de la scène (le passer en paramètre) ; texte du monde (état, clip, frame, derniers événements) dans sa `DemoZoneArea` ; `unload` (monde vidé, textes libérés). Constantes publiques `ATTACK = GLFW_KEY_SPACE`, `DEBUG_DRAW = GLFW_KEY_G` pour l'aide. Échelle du chevalier choisie pour la taille de la zone.
   - `Sprites2D` : charge le jeu d'animations `knight` dans son lot, place la zone, ses touches dans `demoHelp` (`demoHelp.key(AsepriteZone.ATTACK)`…), appelle `update`/`display`/`unload`. Vérifier que Espace et G ne servent à rien d'autre dans la scène.
   - `DemoScenes` : entrée `Animations2D` retirée ; `.zone("aseprite", "…")` après `animations` (≤ 100 caractères) ; description de `Sprites2D` relue (≤ 250, deux phrases).
   - Supprimer `Animations2D.java` et `Animations2DTest.java`. Dans `Sprites2DTest`, un test de la zone (`zone aseprite`) : idle au départ, walk puis retourné au bord, événement `walk frame 1: step`, Espace → attack puis idle, G bascule le dessin de debug ; accesseurs de test sur la zone (comme ceux d'`Animations2D`). `KnightPatrolTest` sans GL : marche vers un bord, pause, retournement, aucune marche pendant l'attaque, bornes jamais dépassées.
   - `licence.md` (« chevalier de `Sprites2D` (zone `aseprite`) et de `LuaPlatformer2D` »), commentaire de `tools/generate_knight.py`.
   - Vérification : `python tools/scenario.py "scene Sprites2D" wait-loaded "zone aseprite" "input key SPACE" "?gl summary"` puis `leakcheck Sprites2D`.

2. **`DemoScenesTest` : `PENDING` retirée, lignes de `SEPARATE` vérifiées.**
   - Retirer la table `PENDING`, sa boucle dans `tablesNameRegisteredScenes`, son exception dans `oneScenePerGroupAndKind` et dans la règle des noms, les commentaires qui la nomment.
   - Nouveau test `separateLinesAreNeeded` : pour chaque scène de `SEPARATE`, une autre scène non `REFERENCE` a le même groupe et la même sorte ; sinon échec qui nomme la ligne à retirer.
   - Retirer la ligne de `PhysicsCrates2D` (seule dans GAMES / TESTBED après l'étape 1).
   - Peut être fusionnée seule après l'étape 1.

3. **Résidus de l'aide.**
   - Grep dans `demo/src/main/java` : textes d'aide à côté d'un `DemoHelp` (champ `Text help`, « ESCAPE: menu », « camera » écrit en dur), touches écrites par une lettre ou un nom QWERTY dans `keys(…)` au lieu de `demoHelp.key(GLFW_KEY_…)` (`"F calls…"`, `"C sends…"`, « Z Q S D » en dur).
   - Corriger chaque cas (supprimer le texte en double, nommer la touche par `demoHelp.key`).
   - Test qui lit les sources des scènes (comme `HELP_OR_ZONES` dans `DemoScenesTest`) : une chaîne passée à `keys(` ne commence pas par une lettre seule suivie d'une espace ni ne contient « Z Q S D » / « W A S D » écrits. Garder la règle simple ; un cas voulu se déclare dans une table du test avec sa raison.

4. **Acceptation et docs (dernière étape).**
   - Suite complète `mvn -o -q test` (dont `DemoScenesSmokeGLTest`, `ReferenceImagesGLTest`), `python tools/references.py` si une référence bouge (aucune scène `Reference*` n'est touchée : rien ne doit bouger), `python tools/manual.py build`, `python tools/coverage.py` (relever le plancher si les tests ajoutés le montent), vérification en jeu (`scenario.py`, prévenir l'utilisateur).
   - Relire chaque raison de `SEPARATE` : elle tient encore (raisons relues le 2026-12-16 : toutes tiennent).
   - Mettre à jour les documents ci-dessous, puis la section « Bilan ».

## Démo
- Scène complétée : `Sprites2D` (zone `aseprite`). Aucune nouvelle scène. Aucun exemple du manuel à ajouter : `KnightAnimations` existe.

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : retirer `PENDING` (règles vérifiées), décrire la règle des lignes de `SEPARATE` et le test des résidus de l'aide ; zones de `Sprites2D` (`tiles`, `animations`, `aseprite`, `texts`, `debug`) ; ronde et touches de la zone `aseprite`.
- `docs/architecture/animations.md` : `Animations2D` → zone `aseprite` de `Sprites2D`.
- `docs/decisions.md` : ligne « Démo : fusionner, supprimer ou garder seule » (une ligne de `SEPARATE` n'existe que pour une scène qui partage son groupe et sa sorte).
- `docs/tests.md` : `DemoScenesTest` (sans `PENDING`, lignes de `SEPARATE` nécessaires, résidus de l'aide), `Sprites2DTest` (zone `aseprite`), `KnightPatrolTest`, `Animations2DTest` retiré.
- `docs/limites.md`, section « Démo » : retirer « Aide en double » et « Libellés des touches dans l'aide » (traités) ; relire « Liste du menu sans intertitre de groupe » (« après les fusions » : la fusion est finie, garder la ligne conditionnelle sans ce renvoi).
- `docs/current.md` : retirer la puce « Acceptation » et le cadrage du point ; ne garder que l'en-tête (titre générique, paragraphes de règles et de philosophie).
- `licence.md`, `tools/generate_knight.py` (étape 1).
- `CLAUDE.md` : rien (la règle `SEPARATE` y est déjà).
- Ne pas supprimer ce plan (discussion B).

## Hors périmètre
- Prochain gros point (en tête de `later.md` : « Feuille de route : Historia d'abord ») : discuté dans un `/planification-ml` à part.
- `PhysicsCrates2D` recouvre en partie l'exemple `Platformer` mais montre bien plus (bac à sable de tuiles, objets ramassés, recul, grille, modes d'affichage) : gardée.
- Bugs relevés de la section « Démo » de `limites.md` (`TileMapBatchGLTest`, `EntitiesLevelTest`) : hors sujet, restent notés.

## Questions restantes
- Aucune.

## Modèles recommandés
- Discussion A, étape 1 (nouvelle zone, logique de ronde, test GL repris) : Claude Opus 5.5, effort `high`.
- Étapes 2 à 4 (tests de sources, corrections mécaniques, docs) : Claude Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `medium` (diff moyen, relu au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-acceptation.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-acceptance`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Sprites2D` zone `aseprite` : ronde, retournement au bord, Espace attaque, G dessine points et boîtes, événements listés ; aides F1 de `LuaScripts2D` et `Network2D` : touches nommées par leur étiquette en AZERTY ; menu : `Animations2D` absente, `Sprites2D` liste la zone `aseprite`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-acceptance`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étape 1 : zone `aseprite` de `Sprites2D` (`scenes/sprites/AsepriteZone`, ronde `KnightPatrol` sans GL), entrée `.zone("aseprite", …)` dans `DemoScenes` et description de `Sprites2D` relue ; `Animations2D` et `Animations2DTest` supprimées ; test GL de la zone dans `Sprites2DTest`, `KnightPatrolTest` (6 tests) ; `licence.md`, `tools/generate_knight.py`.
- Étape 2 : `PENDING` retirée de `DemoScenesTest` ; `separateLinesAreNeeded` ; ligne de `PhysicsCrates2D` retirée.
- Étape 3 : touches nommées par `demoHelp.key` dans `DevTools2D`, `Resources2D` (constantes publiques des zones : `DebugDrawZone.LINE/CIRCLE/RECTANGLE`, `ScreenshotZone.WINDOW/REGION`, `ConsoleFeedZone.FEED`, `FallbacksZone.CREATE`, `LoadingZone.LOAD`, `PreloadZone.PRELOAD`), `LuaScripts2D`, `Network2D`, `SaveSlots2D` ; textes d'aide en double retirés (`LuaScripts2D`, `Network2D`, `JavaPlatformer2D`, `PhysicsCrates2D` : réduits à leur légende, champ `help` renommé `caption` ; `SaveSlots2D` : texte supprimé, ses touches passées dans le panneau) ; « R: replay » de la fenêtre de `PhysicsCrates2D` nommé par l'étiquette ; test `helpNamesKeysByTheirLabelAndIsNotRepeated` (+ `theKeyRuleFindsHardCodedKeys`), table `LETTER_ALLOWED` (article « A » de `JavaPlatformer2D` et `GUIWidgets2D`).
- Étape 4 : docs (`demo.md`, `animations.md`, `decisions.md`, `tests.md`, `limites.md`, `current.md` réduit à son en-tête).

### Écarts au plan et raisons
- Lot `animevents` renommé `knight` et réduit à la planche du chevalier : le lot `anim` de `Sprites2D` charge déjà tous les jeux d'animations (dont `knight`), un lot nommé d'après l'ancienne scène n'avait plus de sens.
- Le monde de la zone est nommé (`aseprite`) et retiré de la liste des mondes au `unload` (`unregister`), ce qu'`Animations2D` ne faisait pas.
- Le chevalier démarre au bord gauche, face à lui, dans sa pause (idle au départ, comme le demande le test), puis fait demi-tour.
- Étape 3 plus large que les trois cas relevés : `DevTools2D` (C, R, P, O, F) et `Resources2D` (B, L, P) écrivaient aussi leurs touches en lettres ; `SaveSlots2D`, `JavaPlatformer2D` et `PhysicsCrates2D` répétaient aussi l'aide. Les textes d'état des zones `fallbacks`, `loading`, `preload` écrivent encore leur lettre : noté dans `limites.md` (« Touches nommées en dur dans les textes des zones »), pas corrigé (hors de l'aide, même lettre en AZERTY).
- `SaveSlots2D` : + et − nommés par le pavé numérique d'abord (règle de `decisions.md`).

### Vérifié et comment
- Suite complète `mvn -o -q test` verte (dont `DemoScenesSmokeGLTest`, 33 scènes, et `ReferenceImagesGLTest` : aucune scène `Reference*` touchée, références non régénérées) ; tests ciblés à chaque étape (`KnightPatrolTest`, `Sprites2DTest`, `DemoScenesTest`, `DemoHelpTest`, `SaveSlots2DTest`, `ScreenshotZoneTest`, `LuaScripts2DTest`).
- `python tools/manual.py build` : construit ; la page `reference/demo-scenes` liste la zone `aseprite` et plus `Animations2D`.
- En jeu (`scenario.py`) : `Sprites2D`, `zone aseprite`, Espace, G, `anim entity knight` (état, point `hand`, boîte `hurt`), une capture de la zone (chevalier, boîte `hit` et point dessinés à leur place sous la caméra libre, événements listés) ; `LuaScripts2D`, `Network2D`, `SaveSlots2D`, `DevTools2D`, `Resources2D` lancées ; `leakcheck Sprites2D` : aucune fuite ; 0 erreur, 0 avertissement.
- Raisons de `SEPARATE` relues : toutes tiennent ; chaque ligne restante partage son groupe et sa sorte (le test le vérifie).

### À vérifier à la main
- `Sprites2D`, zone `aseprite` (Page Down jusqu'à elle ou commande `zone aseprite`) : ronde du chevalier, pause puis demi-tour à chaque bord, Espace attaque sans avancer, G cache puis remontre points et boîtes, événements listés dans la zone.
- Aides F1 de `LuaScripts2D`, `Network2D`, `SaveSlots2D`, `DevTools2D`, `Resources2D` : touches nommées par leur étiquette en AZERTY (`SaveSlots2D` : chiffres et signes du pavé), plus de texte qui répète l'aide à côté du panneau (légende seule en haut de `LuaScripts2D`, `Network2D`, `JavaPlatformer2D`, `PhysicsCrates2D`) ; fenêtre « Physics crates » : « Sandbox   R: replay ».
- Menu : `Animations2D` absente, `Sprites2D` liste la zone `aseprite`.
