# Scène de démo à deux joueurs (`Duel2D`)

**Statut : validé** (2026-12-24).

Dernier objectif de `docs/current.md`, « Briques de jeu en Java : scène à deux joueurs », dont c'est le test d'acceptation. Critère de fin du point : une scène fait jouer deux joueurs avec les mêmes actions, sur un clavier partagé et sur deux manettes, enchaîne ses phases par des actions différées et joue des effets ponctuels, sans action déclarée en double, sans minuterie mise à jour à la main et sans entité montée à la main pour un effet.

## Pour démarrer
- Lire : `demo/CLAUDE.md` ; `docs/architecture/actions-differees.md` ; dans `docs/architecture/entrees.md`, « Qui lit », « Schémas », « Joueurs », « Liaisons courtes » ; dans `docs/architecture/entites.md`, « Horloge » et « Effet ponctuel » ; `docs/architecture/combat.md` (boîtes, filtre) ; dans `docs/architecture/kit-de-test.md`, « Entrées simulées » et `SceneRunner`.
- Branche de sujet, depuis `dev` : `feature/two-player-duel`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py`, en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Actions par joueur** : `demo:duel_left|right|up|down|fire` (`main/ActionId`), schémas `SchemeId.DUEL_LEFT` (ZQSD par position et Espace, joueur 0) et `DUEL_RIGHT` (flèches et Entrée, joueur 1), liés dans `DemoPlugin` (méthode `duel`), manette comprise. **Rien à déclarer de plus.** Elles ne servent aujourd'hui qu'à la zone d'affichage `players` d'`Inputs2D`.
- **Rejoindre** : `IInputManager.joining(action)` rend le périphérique sans joueur qui commence l'action à ce tick (schémas, puis manettes) ; `players().assign|unassign|playerOf|reset`. Sans fenêtre, il rend toujours `null`.
- **Phases et temps** : `Scene.phases(Enum)`, `phases.scheduler()`, `Sequence`, `Cooldown`, `Entity.scheduler()`. Ordre d'un tick : `scheduler()`, `phases`, puis `Scene.update()` ; en pause, seul `update()` est appelé. Modèle de code : `DuelPhases` du manuel.
- **Effets** : `EntityWorld.effect(set, clip, x, y[, EffectOptions])` ; clip `burst` de `resources/animations/demoSpark.anim` (texture `luaanim`, 16 × 16).
- **Combat** : `Hitbox`, `Hurtbox` (invincibilité comprise), `Entity.onHit`, `onHitLanded` ; masques par `CollisionCategories`.
- **Défaut 1** (`GamepadManager.setAutoAssign`, simple affectation du champ) : le remettre à `true` ne donne aucun joueur aux manettes déjà branchées qui n'en ont pas. Une scène qui a un écran « appuyez pour rejoindre » ne peut pas rendre simplement les entrées comme elle les a trouvées.
- **Défaut 2, à traiter par la scène** (`GamepadManager.onConnected`) : quand l'attribution automatique est coupée, une manette rebranchée revient sans joueur.
- **Piège** : `InputScheme.KEYBOARD_MOUSE` est au joueur 0 d'office, donc `players().schemes(0)` n'est jamais vide. « Ce joueur a-t-il encore un périphérique ? » se lit sur le périphérique donné à l'arrivée, pas sur cette liste.
- Tests voisins : `JoiningTest`, `GamepadManagerTest` (`noAutoAssignLeavesGamepadsWithoutPlayer`), `GamepadSlotsTest`, `Inputs2DTest`, `DemoScenesTest`, `SmokeCases`, `DuelPhasesTest` (manuel).

Ailleurs : Unity donne le clavier partagé par des schémas, mais son écran d'arrivée (`PlayerInputManager`) ne le gère pas d'origine ; sur Godot, l'usage est de copier les actions par joueur, et le numéro d'une manette peut changer après un débranchement. D'où l'essai du débranchement dans la scène.

## Décisions
1. **Scène `Duel2D`**, groupe `GAMES`, sorte `SAMPLE_GAME`, fenêtre principale, caméra fixe (exception « jeu » de `demo/CLAUDE.md`), sans zones. Une fenêtre à part cacherait l'aide F1 (`limites.md`, Démo).
2. **Tout périphérique est libre au départ** : le premier qui appuie sur `DUEL_FIRE` devient le joueur 0, le suivant le joueur 1, puis le décompte part. Clavier et manette se mélangent sans réglage.
3. **Périphérique perdu en partie** (décompte, duel ou résultat) : temps du jeu en pause, « Player 2: press fire to come back », score et manche gardés ; n'importe quel périphérique libre reprend la place. Dualz en a besoin. Pendant l'attente, la place redevient seulement libre, sans pause.
4. **`setAutoAssign(true)` donne aussitôt un joueur** (le plus petit libre, dans l'ordre de connexion) à chaque manette branchée et reconnue qui n'en a pas. Quitter un écran d'arrivée tient en deux appels, avec `players().reset()`.
5. **Règles minimales** : chaque tank bouge dans sa moitié et tire droit vers l'autre, avec une recharge ; trois touches font perdre la manche ; score affiché, puis nouvelle manche.
6. **Obus en `Entity` avec `Hitbox`**, tanks avec `Hurtbox`, sans physique arcade (positions bornées à la moitié). Le retrait de l'obus au premier coup dit si l'aide aux projectiles (`limites.md`, Combat) manque vraiment.
7. **Aucune nouvelle image** : tanks et obus en formes, impacts avec `burst`.
8. **Tests en deux parts** : règles sans GL (`DuelLevelTest`), arrivée et débranchement avec fenêtre (`Duel2DTest`), parce que `joining` n'existe pas sans fenêtre.
9. **Manuel : une page à part**, `guides/local-multiplayer.md`, avec son exemple testé ; la section « Players » de `gamepads.md` s'y réduit à un renvoi. Le sujet concerne autant le clavier que les manettes.
10. **La zone `players` d'`Inputs2D` reste** : elle montre l'état brut des lectures et l'échange des côtés, ce qu'un jeu ne montre pas.
11. **Vibration de la manette du joueur touché**, un appel par joueur de `GamepadManager` ; aucun son.

## Étapes (un commit chacune)

### 1. Bibliothèque : l'attribution automatique remise sert les manettes branchées
- `mightylib/.../inputs/GamepadManager.java` : `setAutoAssign(true)` parcourt les manettes connectées dans leur ordre et donne `firstFreePlayer()` à celles qui sont reconnues et sans joueur ; `false` ne retire rien. Javadoc : les deux effets, et l'usage en sortie d'écran d'arrivée.
- Tests (`GamepadManagerTest`) : deux manettes branchées sans joueur en reçoivent un, dans l'ordre ; un joueur déjà donné ne bouge pas et sa place n'est pas reprise ; un joystick non reconnu reste sans joueur ; `false` garde les joueurs. Relancer aussi `GamepadSlotsTest`, `GamepadModelTest`, `JoiningTest`, `GamepadGenComTest` (`gamepad autoassign on` en profite).
- Fusionnable seule.

### 2. Démo : règles du duel sans GL
- Nouveau package `demo/.../scenes/duel/` :
  - `EDuelPhase` : `WAITING`, `COUNTDOWN`, `FIGHT`, `RESULT` ;
  - `DuelLevel` : `EntityWorld` « duel », deux tanks, vies, score, message et phases. Reçoit les `Phases<EDuelPhase>`, l'`AnimationSetData` des impacts et un `IInputs` par joueur : il ne sait ni quel joueur est lu, ni par quel périphérique ;
  - `DuelTank` : lit son `IInputs`, bouge seulement en `FIGHT` et dans sa moitié, tire tant que `DUEL_FIRE` est tenue (`Cooldown.tryUse()`), `Hurtbox` ; `onHit` retire une vie ;
  - `DuelShell` : avance, `Hitbox` qui ne vise que l'adversaire, `onHitLanded` = `effect("burst")` au contact puis retrait ; sorti du terrain, il se retire (`Entity.scheduler()` ou position).
- Phases : `WAITING` → `COUNTDOWN` quand les deux joueurs sont là (`DuelLevel.start()`) ; décompte par `phases.scheduler().sequence()` ; `FIGHT` → `RESULT` à la dernière vie, avec plusieurs `burst` agrandis étalés par des actions différées ; `RESULT` → `COUNTDOWN` par `after`. Deux tanks détruits au même tick : manche nulle, aucun point.
- Aucun `if (joueur == 1)` dans la lecture des entrées, aucune minuterie tenue à la main : c'est le critère du point.
- Tests `DuelLevelTest` (`MightyTest.headless(new DemoTestConfig().get())`, `engine.player(n).hold("duel_fire")`) : enchaînement des phases et durées ; un joueur n'agit que sur son tank ; tank borné à sa moitié ; cadence de tir ; un obus fait un seul coup, un effet, et disparaît ; trois touches finissent la manche ; manche nulle ; nouvelle manche à vies pleines et score gardé, sans obus restant ; pause : rien n'avance.

### 3. Démo : la scène, l'arrivée et le débranchement
- `duel/DuelSeats` : le périphérique (`IInputDevice`) de chaque joueur.
  - `open()` : `setAutoAssign(false)`, puis libère les deux schémas du duel et toutes les manettes (copier la liste avant de la parcourir) ;
  - `join()` : tant que `joining(DUEL_FIRE)` rend un périphérique et qu'une place est libre, le donne au premier joueur sans périphérique ;
  - `missing()` : le premier joueur dont le périphérique n'est plus le sien (manette déconnectée ou passée à un autre joueur, schéma retiré), sinon `NO_PLAYER` ;
  - `close()` : `players().reset()` puis `setAutoAssign(true)` (étape 1), l'état trouvé à l'arrivée étant rendu s'il était à `false`.
- `Duel2D` : `launch` (lot, caméra, textes, `DemoHelp`, `DuelSeats.open()`), `update` (`super.update()`, `world.update()`, arrivée, pause), `display`, `unload` (monde désinscrit, `DuelSeats.close()`, pause levée).
- **Pause** : la scène ne lève que celle qu'elle a mise (`time pause` de la console reste au développeur), et toujours dans `unload()`. L'arrivée se lit dans `Scene.update()`, seul appelé en pause.
- Nouveau lot `resources/batchs/duel.batch` (`demoSpark`, `luaanim`), sur le modèle de `luaplatformer.batch`.
- `DemoScenes` : entrée après `JavaPlatformer2D`, deux phrases et 250 caractères au plus, sans touche. `DemoScenesTest` : ligne `SEPARATE` avec sa raison (deux joueurs, aucune carte, là où les autres jeux de la démo n'en ont qu'un).
- Aide F1 : touches des deux côtés par `demoHelp.key(...)`, manette, commandes `gamepad connect`, `gamepad disconnect 16`, `input players`, `scheduler`, `combat`, `entities list`.
- Tests `Duel2DTest` (`@MightySceneTest`, tag `gl`) :
  - Espace puis Entrée font partir le décompte, dans les deux ordres ;
  - deux manettes virtuelles, puis un clavier et une manette ;
  - une manette débranchée en duel met en pause, garde le score ; une autre, ou une moitié de clavier libre, reprend la place et la partie continue ;
  - une pause mise par la console n'est pas levée par la scène ;
  - scène quittée, en pause aussi : temps relancé, schémas à leur premier joueur, manettes avec un joueur, attribution automatique remise. Chaque test débranche ses manettes virtuelles.
- `SmokeCases` : variante `players` de `Duel2D` (deux arrivées, tirs, scène quittée pendant qu'un effet joue), pour le contrôle des fuites.
- Vérification en jeu, un seul appel : `python tools/scenario.py "scene Duel2D" wait-loaded "gamepad connect" "gamepad connect" "gamepad 16 button SOUTH" "gamepad 17 button SOUTH" sleep:4 "gamepad 16 hold SOUTH" sleep:2 "?entities list" "gamepad disconnect 16" sleep:1 "?time" "?input players"`, avec une capture de la zone de jeu (cadrage et lisibilité ne se lisent pas en texte).

### 4. Manuel
- Exemple `manual/examples/.../LocalMultiplayer.java` et son test : schémas et actions déclarés une fois, écran d'arrivée, contrôleur qui reçoit un `IInputs`, périphérique perdu, sortie de l'écran.
- Page `manual/en/guides/local-multiplayer.md`, ajoutée à `nav` de `manual/mkdocs.yml` ; `gamepads.md` (« Players ») y renvoie ; liens croisés avec `scheduling.md` et `animations.md` (effets).
- Relire les trois pages des briques avec ce que la scène a appris.

### 5. Documents et vérifications finales
- Documents ci-dessous, puis, sur le dernier commit : `mvn -o -q test`, `scenario.py` (ci-dessus, et `leakcheck Duel2D`), `manual.py build`.

## Documents à mettre à jour à la fin
- `docs/architecture/entrees.md` : `setAutoAssign(true)`, sortie d'un écran d'arrivée. `docs/architecture/demo.md` : `Duel2D` et son package. `docs/architecture/actions-differees.md`, ligne « Démo » : `Duel2D`.
- `docs/decisions.md` (Entrées) : l'attribution automatique remise s'applique aux manettes branchées, et pourquoi.
- `docs/limites.md` : ce que la scène a montré d'impossible ou de pénible, dont l'aide aux projectiles (confirmée ou non).
- `docs/later.md`, « Options et menus du jeu » : la ligne « Pause à la perte de focus et manette débranchée » ne garde que le focus sans API publique et une aide toute faite si elle manque encore.
- `docs/tests.md` : `GamepadManagerTest`, `DuelLevelTest`, `Duel2DTest`, variante de fumée, exemple du manuel.
- `docs/current.md` : dernière puce supprimée, le fichier ne garde que son en-tête ; le point suivant se discute (`later.md`, « Effets 2D : particules et post-traitement »).
- `C:\Autres\Projet\Dualz\docs\notes-moteur.md`, « Deux joueurs » : « (moteur, branche `feature/two-player-duel`) », modèle = `Duel2D` (arrivée, manette débranchée, sortie de l'écran) à la place de la zone d'`Inputs2D`.
- Boîtes `manques-moteur.md` d'Historia et de Dualz : vides à la planification, rien à supprimer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Pause à la perte de focus : `later.md`, « Options et menus du jeu ».
- Menus par joueur, deux claviers physiques distingués, arrivée simulée sans fenêtre : `limites.md`, « Entrées et manettes ».
- Traces, débris, flash du tank touché : `later.md`, « Effets 2D ».
- Plus de deux joueurs, sons, adversaire dirigé par le programme.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 3 : Opus 5.6, effort `high` (changement d'API, pause et arrivées qui se croisent).
- Discussion A, étapes 4 et 5 : Sonnet 5.6, effort `medium` (manuel et docs à partir d'un code écrit).
- Discussion B : Opus 5.6, effort `medium` (diff moyen, à relire au regard du critère de fin).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/duel-deux-joueurs.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/two-player-duel`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Duel2D` à deux sur le clavier ; deux vraies manettes ; une vraie manette débranchée puis rebranchée en plein duel ; vibration du joueur touché). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/two-player-duel`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
Les cinq étapes, un commit chacune (plus une constante de `DuelLevel` passée en `private`). Étapes 4 et 5 faites dans la même discussion, avec le modèle et l'effort des étapes 1 à 3.

### Écarts au plan
- **`DuelSeats` ne retient aucun périphérique** : `device(player)` le lit dans `players()` à chaque appel. Une manette débranchée ou un périphérique donné à un autre par la console libère sa place sans état à recaler. Le piège du joueur 0, qui a toujours le schéma `keyboard_mouse`, est évité : seules les deux moitiés du clavier et la manette sont lues.
- **Deux catégories de collision ajoutées** dans `DemoPlugin` (`tank_left`, `tank_right`) : chaque obus ne touche que le char d'en face.
- **Pas d'invincibilité** après un coup : le rechargement du canon suffit.
- **Fin de manche décidée dans l'`onUpdate` de `FIGHT`**, au tick suivant les coups : deux chars détruits au même tick donnent un match nul.
- **Vibration par un écouteur** (`DuelLevel.setHitListener`) : les règles ne connaissent ni joueur ni manette.
- **Navigation du manuel** dans `NAV` de `tools/manual.py`, pas dans `mkdocs.yml` (`docs/manuel.md` corrigé).
- **Limite trouvée en route**, inscrite dans `limites.md` (Temps) : une seule pause par horloge, sans propriétaire.

### Vérifié (sur `6a4b7780`)
- `mvn -o -q test` : 5 245 tests, aucun échec, 24 ignorés.
- `scenario.py`, la commande de l'étape 3 : deux chars et deux obus, temps en pause après `gamepad disconnect 16`, manette 17 toujours au joueur 1, 0 erreur, 0 avertissement ; `leakcheck Duel2D` : aucune fuite. Lisibilité vue sur une capture à l'étape 3.
- `manual.py build` sans avertissement ; `python -m unittest discover -s tools/tests` : 216 tests, aucun échec.

### À vérifier à la main (`Duel2D`)
- À deux sur un clavier : chacun rejoint avec son tir, bouge et tire en même temps que l'autre (certains claviers bloquent des touches tenues ensemble).
- Avec deux vraies manettes : chacune prend sa place et dirige son char.
- Une vraie manette débranchée en plein duel : le jeu se met en pause et nomme le joueur ; rebranchée, son tir rend la place et le jeu reprend.
- La manette du joueur touché vibre, pas l'autre.

### Hors du dépôt
`C:\Autres\Projet\Dualz\docs\notes-moteur.md`, « Deux joueurs » : note mise à jour vers `Duel2D`, **non commitée** (dépôt du jeu, branche `portage`).
