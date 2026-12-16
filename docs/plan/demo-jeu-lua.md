# Plan : démo, jeu Lua (`LuaPlatformer2D` ← `Combat2D`, `GameTime2D`)

**Statut : validé** (2026-12-16). Objectif « Jeu Lua » du gros point « Démo : scènes regroupées par thème » (`docs/current.md`). Le jeu échantillon Lua absorbe le combat et le temps du jeu, écrits en Lua comme le ferait Historia ; les bancs isolés disparaissent (le manuel et les tests les couvrent). La boîte d'arrivée d'Historia (`docs/manques-moteur.md` du jeu) était vide : rien à y supprimer.

Décisions prises :
- **Joueur Java de `Combat2D` supprimé**, avec `scenes/combat/*` (`CombatLevel`, `CombatPlayer`, `CombatInput`, `CombatScript`, `CombatDoor`) et `CombatLevelTest` : le combat en Java est l'exemple `SwordFight` du manuel et les tests du moteur. Les cas Lua de `CombatLevelTest` passent dans `LuaPlatformerTest`.
- **Coups dans quatre directions en Lua** : le moteur expose `hitbox:setBox(x, y, width, height)` (`Hitbox.setBox` existe en Java). Haut + X frappe vers le haut, bas + X vers le bas **en l'air seulement**, sinon du côté où le joueur regarde.
- **Clignotement** : `AnimationComponent.setVisible`/`isVisible` (par son renderer, comme `SpriteComponent`), exposés au Lua (`animation:setVisible`, `animation:isVisible`) ; le joueur et l'ennemi clignotent pendant leur invincibilité.
- **Temps du jeu dans le jeu Lua** : Échap ouvre un menu pause animé en temps réel (M ramène au menu de la démo, Échap reprend) ; un coup d'épée qui porte gèle le jeu 0,1 s (`time.freeze` dans `player.lua`) ; 1 2 3 donnent l'échelle 0,25, 0,5, 1. **Pas d'échelle 2** : la limite « Action pressée vue à chaque pas d'un tick » (`limites.md`) reste.
- **Son** : une boucle douce de `chime` sous le nœud `music` continue en pause ; les sons des scripts (nœud par défaut de `sound.play`) s'arrêtent avec le temps du jeu.
- **Abandonnés** : la rangée à horloge enfant (touche P) et la vibration au gel. L'exemple `GameClock` du manuel (« a world paused alone ») et `ClockTest` couvrent l'horloge enfant ; `Gamepads2D` et l'exemple `GamepadFeedback` montrent la vibration, que le Lua n'a pas.
- **Mannequin** dans un coin d'entraînement : la salle est élargie après le volet (`shutter`), la sortie repoussée au bout.
- **Textes** : le long texte d'aide disparaît (touches dans le panneau F1, nommées par `keyLabel`) ; restent la ligne d'état et le menu pause.
- Décidé dans la discussion, sans objection :
  - le gel suit **chaque coup d'épée qui porte** (leviers compris), durée réglable `hitStop` dans les réglables du joueur (0 : pas de gel) ;
  - un coup vers le bas qui porte fait rebondir le joueur (vitesse verticale vers le haut, réglable `bounce`).

## Pour démarrer
- Lire :
  - `docs/architecture/demo.md` (aide, règles de `DemoScenesTest`, exceptions à la caméra libre : jeu à caméra qui suit) ;
  - `docs/decisions.md` (« Kit de test et tests », lignes « Démo ») ;
  - `docs/limites.md`, sections « Combat », « Scripts » (lignes « Action pressée vue à chaque pas d'un tick », « Second levier Lua de la démo »), « Animations » (« Unité des points et boîtes sans renderer »), « Démo » (« Libellés des touches dans l'aide ») ;
  - `docs/architecture/combat.md`, `temps.md`, `entites.md`, `scripts.md`, `animations.md` (lignes de la démo) ;
  - `docs/debug-tools.md` (commandes `time`, `combat`, `physics`, `tweak`, exemples de `scenario.py` de `GameTime2D` et `Combat2D`).
- Branche de sujet depuis `dev` : `feature/demo-lua-game`.
- Compiler et tester avec les commandes de `CLAUDE.md`. Vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Racine de la démo : `demo/src/main/java/io/github/mightycode/mightylibdemo/`.

- **`scenes/LuaPlatformer2D`** (230 lignes, `GAMES`, `SAMPLE_GAME`)
  - Caméra qui suit le joueur (`FollowCamera2DComponent`, zoom 3), pas de `DemoCamera.free` (exception « jeu » de `demo.md`).
  - Touches : A D / flèches courir, Espace sauter, E tirer un levier, X frapper, R salle neuve, G dessin des entités et des corps ; Échap ramène au menu.
  - Un pas du niveau au plus par tick, quand `level.physics().stepsDue() > 0` : la pause, le gel et une échelle sous 1 sont donc déjà suivis.
  - Textes : `help` (quatre lignes, touches en dur « A D ») et `status` (état des leviers, portes, ennemi, zone, visites, version de `lever.lua`, scripts désactivés) ; `DemoHelp` avec ses touches et commandes.
  - Logique sans GL : `scenes/platformer/PlatformerLevel` (carte `luaPlatformerRoom`, lot `luaplatformer`, gravité 40, sortie qui refait la salle) ; `PlatformerScripting` (rappel `onInteract`, composant `counter`).
- **Carte `resources/tiled/luaPlatformerRoom.tmj`** : 30 × 17 tuiles de 16 px, calques `Ground` (tuiles) et `Logic` (objets). Objets : `player` (2 ; 14,1), `gateLever` (6), `onceLever` (9), `gate` (12), `shutter` (22), `enemy` (17, patrouille 14 à 19,5), `exit` (27 ; 13), `turret` (1 ; 9), `crate` (24), `zone` (13 ; 10). Les classes (`LuaPlayer`, `LuaLever`, `LuaDoor`…) sont déclarées dans `resources/tiled/demo.tiled-project` et nomment leur script.
- **Scripts `resources/scripts/demo/platformer/`** :
  - `player.lua` : réglables `speed`, `jump`, `reach` ; `hitbox = { box = { -0.6, 0.1, 1.95, 0.7 }, mask = { "enemy", "prop" }, … }`, coup de 0,25 s des deux côtés ; hurtbox `invincibleTime = 1` ; actions `demo:move_left_2d`, `demo:move_right_2d`, `demo:jump`, `demo:interact`, `demo:strike`.
  - `enemy.lua` : patrouille ouverte par sa porte, contact qui blesse, recul ; **ne clignote pas** (pas de sprite, une animation `slime`).
  - `lever.lua` : tiré (`onInteract`) **ou frappé** (`onHit`) ; le `combatlever.lua` de `Combat2D` fait donc double emploi (`limites.md`, « Second levier Lua de la démo »).
- **`scenes/Combat2D`** (191 lignes, `GAMES`, `TESTBED`) et `scenes/combat/*` (523 lignes) :
  - joueur Java (`CombatPlayer`) qui frappe dans quatre directions (touches T F G H, actions `ActionId.STRIKE_UP/LEFT/DOWN/RIGHT`), court par J L, saute par I (`ActionId.ACTOR_LEFT/RIGHT/JUMP`), tour rejoué au début (`CombatScript`) ;
  - scripts `resources/scripts/demo/combatenemy.lua` (clignote par `sprite:setVisible`), `combatlever.lua`, `combatdummy.lua` (mannequin : hurtbox et hitbox de frames `hurt` et `hit` du set `demoDummy`, `jab` toutes les 1,5 s, tourné vers la gauche, catégorie `prop`, `knockbackScale = 0`) ; lot `resources/batchs/combat.batch` (les trois scripts) ;
  - `DemoPlugin` enregistre la catégorie `CombatLevel.PROP` (« prop ») : la constante doit changer de propriétaire (les leviers Lua s'en servent) ;
  - `CombatLevelTest` : levier frappé, ennemi frappé reculé et invincible, contact qui blesse, mannequin qui frappe par la boîte de ses frames, tour reproductible.
- **`scenes/GameTime2D`** (282 lignes, `GAMES`, `TESTBED`) : menu pause (Échap, M menu, texte qui pulse par `GameTime.RealTime()`), gel 0,1 s et vibration au clic sur une caisse, échelles 0,25/0,5/1/2 (touches 1 à 4), rangée à horloge enfant (P), boucle `chime` sous `music` et boucle `selectogg` sous `noise` (`setNodeFollowsGameTime("noise", true)`) ; scripts `timejumper.lua`, `timeswing.lua`, lot `resources/batchs/gametime.batch`. À l'`unload` : temps du jeu remis (`resume`, `setScale(1)`, `unfreeze`), nœud rendu, sons libérés.
- **Moteur** :
  - module Lua `time` : `now`, `delta`, `real`, `scale`, `setScale`, `freeze`, `pause`, `resume`, `isPaused`, `isFrozen` (`main/internal/EngineScriptModules`) ;
  - `sound.play(name, node?, volume?)` : nœud par défaut `DefaultNode(service)` (à lire pour savoir lequel suivra le temps du jeu) ;
  - composants Lua (`entities/internal/EngineEntityScripting`) : `hitbox` a `activate`, `deactivate`, `isActive`, `setDirection`, `setDamage`, `setAttack`, **pas `setBox`** ; `animation` a `play`, `show`, `clip`, `isFinished`, `setSpeed`, `setFlipX`, `point`, `box`, **pas de visibilité** ; `sprite` a `setVisible`/`isVisible` ;
  - `Hitbox.setBox(x, y, width, height)` (Java, `final`) ; `AnimationComponent` tient un `Animation2DRenderer` (`renderer()`), sans `setVisible`.
- **Tests** : `ScriptCombatTest` (fonctions Lua du combat, `mightylib`), `LuaPlatformerTest` (salle jouée sans fenêtre par intentions bornées en pas : `walkTo`, `strike`, `interact`, `putPlayerAt`…), `DemoScenesTest` (`PENDING` : `Combat2D`, `GameTime2D` sous `LUA_GAME`).
- **Manuel** : `manual/en/guides/combat.md`, `manual/en/guides/entity-scripts.md` et `manual/fr/guides/entity-scripts.md` décrivent les fonctions Lua du combat et de l'animation ; exemples `SwordFight` (combat Java, gel au coup) et `GameClock` (pause, gel, ralenti, monde à horloge enfant) : la scène fusionnée ne doit pas les doubler.
- Les scripts locaux non versionnés (`tools/scripts/add_demo_help.py`, `descriptions.py`) citent ces scènes : ignorés.

## Décisions
- **Ajouts au moteur, génériques** :
  - `hitbox:setBox(x, y, width, height)` : boîte fixe relative au coin haut gauche de l'entité, unités, même sens que `Hitbox.setBox` (remplace une boîte de frame) ;
  - `AnimationComponent.setVisible(boolean)`/`isVisible()` (Java, par le renderer), `animation:setVisible(visible)`/`animation:isVisible()` (Lua). Pas de `hurtbox:setBox` (aucun besoin).
- **Joueur Lua** : la direction du coup est lue au moment de frapper : haut (`demo:move_up_2d`) → boîte au-dessus et `setDirection(0, -1)` ; bas (`demo:move_down_2d`) en l'air → boîte en dessous et `setDirection(0, 1)` ; sinon boîte du côté regardé (`setDirection(±1, 0)`). Plus de balayage des deux côtés. Clignotement pendant l'invincibilité de sa hurtbox. `onHitLanded` : `time.freeze(T.hitStop)`, et rebond si le coup allait vers le bas.
- **Ennemi Lua** : clignote pendant son invincibilité (`animation:setVisible`).
- **Mannequin** : `resources/scripts/demo/platformer/dummy.lua` (repris de `combatdummy.lua`), classe Tiled `LuaDummy`, placé dans le coin d'entraînement, tourné vers le joueur qui arrive. Sa catégorie `prop` reste (l'ennemi ne le frappe pas).
- **Salle** : élargie après le volet (largeur choisie à l'implémentation, environ 38 tuiles), sol prolongé, sortie au bout. Édition par Tiled ou par un script Python temporaire dans le dossier de brouillon (jamais le tableau `data` à la main) ; les limites de la caméra suivent la carte.
- **Catégorie `prop`** : sa constante passe de `CombatLevel` à `PlatformerLevel` (ou à `DemoPlugin`, à côté de `ENEMY`).
- **`LuaPlatformer2D`** :
  - Échap bascule la pause du temps du jeu (`engine().time().game()`) ; en pause, un texte qui pulse en temps réel (« PAUSE   Échap : reprendre   M : menu ») et M ouvre le menu de la démo ;
  - 1 2 3 : échelle 0,25, 0,5, 1 ;
  - au `launch` : le nœud par défaut des sons des scripts suit le temps du jeu, boucle `chime` sous `music` ; à l'`unload` : temps du jeu remis (`resume`, `setScale(1)`, `unfreeze`), nœud rendu, boucle libérée (comme `GameTime2D`) ;
  - ligne d'état : ce qu'elle montre déjà, plus le temps du jeu (échelle, pause, gel) ;
  - texte d'aide retiré ; `DemoHelp` : touches nommées par `keyLabel` (courir, sauter, haut/bas + frapper, tirer, R, G, Échap, 1 2 3), commandes (`time`, `time scale 0.5`, `time freeze 0.5`, `combat`, `combat hit <entity> [damage] [dx dy]`, et celles d'aujourd'hui) ;
  - description dans `DemoScenes` (deux phrases, 250 caractères au plus, ni touche ni commande) : le jeu tout en Lua, avec mannequin, coups dans quatre directions, pause, gel et ralenti, script relu en jeu.
- **Actions de la démo** : `ActionId.ACTOR_LEFT/RIGHT/JUMP` et `STRIKE_UP/LEFT/DOWN/RIGHT` retirées (seul `Combat2D` s'en sert, à vérifier par Grep) avec leurs liaisons de `DemoPlugin`.

## Étapes
Une étape = un commit. L'étape 1 peut être fusionnée seule.

1. **Moteur : `hitbox:setBox` et visibilité de l'animation**
   - `entities/AnimationComponent` : `setVisible(boolean)` (rend `this`) et `isVisible()`, par le renderer ; javadoc.
   - `entities/internal/EngineEntityScripting` : `hitbox` `setBox` (quatre `NUMBER`, signature décrite en unités et repère) ; `animation` `setVisible`, `isVisible`.
   - Tests : `ScriptCombatTest` (une hitbox déplacée par `setBox` touche à sa nouvelle place, plus à l'ancienne) ; test de la visibilité de l'animation (Java et Lua) dans le test qui couvre les fonctions Lua de l'animation (le trouver par Grep sur `"setFlipX"` dans `mightylib/src/test`). Lignes de `docs/tests.md`.
   - Manuel : fonctions ajoutées dans `manual/en/guides/combat.md`, `manual/en/guides/entity-scripts.md`, `manual/fr/guides/entity-scripts.md` (là où sont listées les fonctions des composants).
   - Tests : `-pl mightylib -Dtest=ScriptCombatTest,<test de l'animation>,ApiStatusTest,PublicJavadocTest`.
2. **Jeu Lua : combat**
   - Carte élargie, coin d'entraînement, objet `dummy` de classe `LuaDummy` (`demo.tiled-project`), sortie au bout.
   - `scripts/demo/platformer/dummy.lua` ; `player.lua` (directions, `setBox`, clignotement, `hitStop`, `bounce`) ; `enemy.lua` (clignotement) ; lot `luaplatformer.batch` complété si le set `demoDummy` y doit être chargé.
   - Supprimer `scenes/Combat2D`, `scenes/combat/*`, `CombatLevelTest`, `combatenemy.lua`, `combatlever.lua`, `combatdummy.lua`, `combat.batch`, les actions de la décision plus haut ; catégorie `prop` déplacée ; ligne `Combat2D` de `PENDING`.
   - `LuaPlatformerTest`, nouveaux cas (intentions bornées en pas, comme les autres) :
     - coup vers le haut et coup vers le bas en l'air : la boîte de l'épée est au-dessus / en dessous, la direction du recul suit ; au sol, bas + X frappe de côté ;
     - l'ennemi frappé recule et devient invincible, son contact blesse le joueur (invincible ensuite) ;
     - joueur et ennemi invincibles clignotent (`animation:isVisible` faux à un pas au moins), visibles à la fin ;
     - le mannequin frappe le joueur par la boîte de ses frames ;
     - un coup qui porte gèle le temps du jeu (`engine.time().game().isFrozen()` après le tick qui suit) ;
     - un coup vers le bas qui porte fait rebondir le joueur ;
     - les cas existants suivent la nouvelle carte (positions par nom).
   - Tests : `-pl demo -Dtest=LuaPlatformerTest,DemoScenesTest`.
3. **Jeu Lua : temps du jeu**
   - `LuaPlatformer2D` : pause et menu pause, M, 1 2 3, son, ligne d'état, aide, description (décisions plus haut).
   - Supprimer `scenes/GameTime2D`, `timejumper.lua`, `timeswing.lua`, `gametime.batch` ; ligne `GameTime2D` de `PENDING` et la constante `LUA_GAME`.
   - `LuaPlatformerTest` : en pause, la salle ne fait aucun pas (`stepsDue` nul) et reprend ensuite, si le test passe par les pas du moteur ; sinon le laisser à la vérification en jeu et le dire dans le « Bilan ».
   - Tests : `-pl demo -Dtest=LuaPlatformerTest,DemoScenesTest,DemoHelpTest`.
4. **Docs et vérification finale** : documents listés plus bas, suite complète (`mvn -o -q test`), `scenario.py` (vérifications ci-dessous), `python tools/manual.py build`, section « Bilan ».

Vérifications en jeu (dernière étape, prévenir l'utilisateur) :
- `python tools/scenario.py "scene LuaPlatformer2D" wait-loaded "?time" "input key ESCAPE" sleep:1 "?time" "input key ESCAPE" "input key 2" sleep:1 "?time"` : en pause puis reprise, échelle 0,5.
- `python tools/scenario.py "scene LuaPlatformer2D" wait-loaded "input key 1" "input key ESCAPE" "input key M" sleep:1 "?time"` : de retour au menu, le temps du jeu est remis (échelle 1, ni pause ni gel).
- `python tools/scenario.py "scene LuaPlatformer2D" wait-loaded "?combat" "combat hit enemy 1 1 0" "?combat" "leakcheck LuaPlatformer2D"` (syntaxe exacte de `leakcheck` : `docs/debug-tools.md`).
- Une capture cadrée (`screenshot --rect`) du coin d'entraînement seulement si le dessin du mannequin ne se vérifie pas autrement.

## Démo
- Pas de nouvelle scène : `LuaPlatformer2D` remplace trois scènes. `GAMES` garde `LuaPlatformer2D`, `JavaPlatformer2D` (`SEPARATE`) et `PhysicsCrates2D` (`SEPARATE`).
- Pas d'exemple du manuel à ajouter : `SwordFight` et `GameClock` existent ; seules les pages des fonctions Lua changent (étape 1).

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : la liste des scènes du groupe `GAMES` (plus de `Combat2D` ni `GameTime2D`) ; `LuaPlatformer2D` montre aussi le combat et le temps du jeu.
- `docs/architecture/combat.md` (l. 14 : plus de `CombatLevelTest` ni de `Combat2D` ; `LuaPlatformerTest` couvre coups dirigés, mannequin, gel ; fonction Lua `setBox`), `temps.md` (l. 8 : démo `LuaPlatformer2D`), `entites.md` (l. 17 : catégorie `enemy` plus partagée avec `Combat2D`, mannequin), `animations.md` (visibilité de `AnimationComponent`, en Lua aussi), `scripts.md` si la liste des fonctions des composants y est.
- `docs/debug-tools.md` : exemples de `scenario.py` de `GameTime2D` (l. 98) et `Combat2D` (l. 106) passés à `LuaPlatformer2D`.
- `docs/limites.md` :
  - « Second levier Lua de la démo » supprimée ;
  - « Unité des points et boîtes sans renderer » sans l'exemple de `Combat2D` (la limite reste) ;
  - « Action pressée vue à chaque pas d'un tick » : `LuaPlatformer2D` propose donc les échelles 0,25 à 1 ;
  - « Libellés des touches dans l'aide » : `LuaPlatformer2D` retirée de la liste ;
  - « plusieurs boîtes de chaque sorte par script Lua » : dire qu'une boîte se déplace par `setBox`.
- `docs/tests.md` : `LuaPlatformerTest` (nouveaux cas), `CombatLevelTest` retiré, `ScriptCombatTest` (`setBox`), test de la visibilité de l'animation.
- `licence.md` (l. 105) : mannequin de `LuaPlatformer2D`.
- `docs/current.md` : supprimer la puce « Jeu Lua » et mettre à jour le nombre de scènes du cadrage (« au » date du jour).
- `CLAUDE.md` : rien (aucune de ces scènes n'y est nommée).
- Historia, `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md` : section « Temps du jeu », la scène devient `LuaPlatformer2D` ; nouvelle note (section du combat ou des scripts) : `hitbox:setBox` et `animation:setVisible` en Lua, coups dirigés et clignotement d'invincibilité à la manière de `player.lua` (moteur, branche `feature/demo-lua-game`).
- Supprimer ce plan (discussion B).

## Hors périmètre
- **Échelle du temps au-dessus de 1 dans le jeu Lua** : `limites.md`, « Action pressée vue à chaque pas d'un tick ».
- **Vibration des manettes en Lua** : `limites.md` (« Exposition des vibrations, capteurs et étiquettes aux scripts Lua »).
- **Plusieurs hitbox ou hurtbox par script Lua** : `limites.md`, « Combat ».
- **Horloge enfant dans la démo** : exemple `GameClock` du manuel et `ClockTest`.
- **Objectif « 3D »** : `current.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A :
  - étapes 1 à 3 : Opus 5.5, effort `high` (API Lua du moteur, scripts de combat et tests par intentions délicats, carte à élargir sans casser les cas existants) ;
  - étape 4 : Sonnet 5.5, effort `medium` (docs et vérifications).
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (relire un diff moteur + démo + scripts + carte au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-jeu-lua.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-lua-game`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`LuaPlatformer2D` : haut + X et bas + X en l'air, rebond, clignotement du joueur et de l'ennemi, mannequin qui frappe, gel au coup, Échap → menu pause qui pulse, musique qui continue et levier muet en pause, M → menu, 1 2 3, retour au menu avec le temps remis). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-lua-game`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Fait (branche `feature/demo-lua-game`, un commit par étape) :
1. Moteur : `AnimationComponent.setVisible`/`isVisible` (par le renderer, retenu sans renderer), fonctions Lua `hitbox:setBox`, `animation:setVisible`, `animation:isVisible` ; `ScriptCombatTest` (boîte déplacée qui touche à sa nouvelle place seulement, taille négative refusée ; visibilité en Java et en Lua, script `combat/blinker.lua`) ; manuel anglais (`combat.md`, `entity-scripts.md`) et français (`entity-scripts.md`).
2. Combat : salle élargie à 38 tuiles (8 colonnes après la caisse, script temporaire), mannequin `dummy` (classe `LuaDummy`) en colonne 30 tourné vers la gauche, sortie au bout ; `player.lua` (coups dirigés par `setBox`, `hit_stop`, `bounce`, clignotement), `enemy.lua` (clignotement), `dummy.lua` ; `Combat2D`, `scenes/combat/*`, `CombatLevelTest`, `combat*.lua`, `combat.batch`, actions `ACTOR_*` et `STRIKE_UP/LEFT/DOWN/RIGHT` supprimés ; `prop` passe dans `DemoPlugin.PROP`.
3. Temps du jeu : `LuaPlatformer2D` (Échap pause, menu qui pulse, M menu, 1 2 3, ligne d'état avec le temps du jeu, boucle `chime` sous `music`, temps remis à l'`unload`, aide F1 par `keyLabel`, nouvelle description) ; `GameTime2D`, `timejumper.lua`, `timeswing.lua`, `gametime.batch` supprimés ; `PENDING` et `LUA_GAME` retirés de `DemoScenesTest`.
4. Docs (architecture `combat`, `entites`, `temps`, `animations`, `scripts` ; `debug-tools`, `limites`, `tests`, `current`, `licence`) et note d'Historia.

Écarts au plan, et raison :
- Réglable `hit_stop` au lieu de `hitStop` : un nom de réglable n'accepte que `a-z 0-9 _ -`.
- Nœud `sfx` ajouté à l'arbre des gains de la démo (`sounds.gaintree`) : sans lui, le nœud par défaut de `sound.play` est la racine `global`, dont la musique descend ; le faire suivre la pause aurait arrêté la musique. `sfx` est le nom que le moteur cherche d'abord.
- Mannequin : `offset = { 1, 0 }` sur son animation. Une animation tournée par `setFlipX` est mise en miroir autour de son ancre (origine de la frame, ici son coin haut gauche) : sans décalage, ses boîtes et son dessin passaient une tuile à gauche de l'entité.
- `docs/architecture/demo.md` ne liste pas les scènes du groupe `GAMES` : rien à y retirer.
- Pas de test du menu pause lui-même (scène à fenêtre) : `LuaPlatformerTest` vérifie qu'une pause du temps du jeu n'accorde aucun pas à la salle (`stepsDue`), ce que la scène demande avant chaque pas.

Vérifié :
- tests ciblés à chaque étape (`ScriptCombatTest`, `FrameBoxTest`, `ApiStatusTest`, `PublicJavadocTest` ; `LuaPlatformerTest` 15 cas, `DemoScenesTest`, `DemoHelpTest`) ;
- suite complète `mvn -o -q test` verte ; `python -m unittest discover -s tools/tests` (160 tests) ; `python tools/manual.py build` sans erreur ;
- `scenario.py` : pause puis reprise et échelle 0,5 (`?time` : `paused` puis `scale 0.5`) ; 1, Échap, M : de retour au menu, temps du jeu remis (échelle 1, ni pause ni gel) ; `combat hit enemy 1 1 0` rend l'ennemi invincible 0,6 s, le mannequin a sa hurtbox `prop` et sa hitbox `jab` ; `leakcheck LuaPlatformer2D` : aucune fuite (2 allers-retours) ; 0 erreur, 0 avertissement ;
- pas de capture : la caméra suit le joueur, loin du mannequin ; son dessin à sa place reste à vérifier à la main.

À vérifier à la main (`LuaPlatformer2D`) : haut + X et bas + X en l'air (épée au-dessus, en dessous), rebond sur l'ennemi ou le mannequin, clignotement du joueur et de l'ennemi, mannequin qui frappe et dessiné sur sa place (tourné à gauche), gel au coup, Échap → menu pause qui pulse, musique qui continue et levier muet en pause, M → menu, 1 2 3, retour au menu avec le temps remis.
