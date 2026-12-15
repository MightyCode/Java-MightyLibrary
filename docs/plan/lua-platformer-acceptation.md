# Plan — Test d'acceptation `LuaPlatformer2D` (dernier objectif de « Entités et scripts Lua »)

**Statut : à valider.**

Décisions prises (détail en « Décisions ») :
- `LuaPlatformer2D` est le jeu échantillon des entités Lua : une salle Tiled, tout en Lua (joueur compris), logique dans une classe hors scène.
- Elle absorbe `LuaEntities2D`, `LuaApi2D`, `LuaAnimations2D` et `LuaReload2D`, qui sont supprimées (70 → 67 scènes). `Combat2D` reste.
- Deux corrections du moteur d'abord : entrées simulées et animation d'entité dans un moteur sans fenêtre.
- Sons à variantes et module `light` hors de ce point (ils restent dans `later.md`).
- Test d'acceptation sans GL, écrit en Java par intentions, avec attentes bornées.
- Nouvelle règle de la démo : une scène par groupe de fonctionnalités ; le regroupement des autres scènes devient le point suivant de `current.md`.
- Deux branches, ce seul plan : partie 1 (moteur), partie 2 (scène, test, absorption, règle, manuel).

## Pour démarrer

- Lire : `docs/current.md` ; `docs/architecture/index.md`, puis selon la partie `entrees.md`, `kit-de-test.md`, `animations.md`, `entites.md`, `scripts-entites.md`, `combat.md` ; `docs/limites.md`, sections « Scripts », « Animations », « Kit de test » ; `docs/debug-tools.md`, commande `input` ; `docs/manuel.md` (partie 2).
- Branches depuis `dev` : partie 1 `feature/headless-inputs-animation`, partie 2 `feature/lua-platformer` (après la fusion de la partie 1).
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).
- Boîte d'arrivée d'Historia (`C:\Autres\Projet\historia-vision-stone\docs\manques-moteur.md`) : vide au 2026-12-15, rien à ranger ni à supprimer.

## Contexte : ce qui existe

### La ligne de `current.md` et ce qu'elle demande
Levier et porte d'Historia comme cas concret, dans la forme de script donnée en tête de `current.md` ; un script modifié pendant le test, pris sans perdre l'état ; pages du manuel ; notes pour Historia.

| Besoin | État | Où |
|---|---|---|
| `onInteract`, `onHit`, `props.Kind`, `self.saved`, `resetMap` | existe, éparpillé | `resources/scripts/demo/lever.lua`, `apilever.lua`, `combatlever.lua` |
| `self.body:setSolid` | existe | `entities/internal/EngineEntityScripting.java:258`, `apidoor.lua:10` |
| `animation:show` sans événement ni fin, `play`, `onAnimationEvent(name, frame)`, `onAnimationEnd(clip)` | existe | `EngineEntityScripting.java:154-193`, `animdoor.lua`, `animlever.lua` |
| Effet sur un événement de clip (`entities.effect`, `self:effect(set, clip, dx, dy)`) | existe | `animdoor.lua:32`, `animlever.lua:28`, `entities/ScriptSpawns.java:75-110` |
| Porte qui annonce la fin de sa transition | aucun manque du moteur : aucune porte ne le fait | `animdoor.lua:39-46` |
| Rechargement dans un test sans fenêtre | existe dans le manuel | `manual/examples/src/test/.../GardenScriptsTest.java:44-82` (`addSource(@TempDir)`, `lua reload`) |
| Niveau hors scène rejoué sans GL | existe | `demo/.../scenes/combat/CombatLevel.java`, `CombatLevelTest` ; `scenes/entities/EntitiesLevel.java`, `EntitiesLevelTest` |
| Animation d'une entité sans GL | **manque** | voir ci-dessous |
| Entrées dans un moteur sans fenêtre | **manque** | voir ci-dessous |
| Sons à variantes ; module `light` | manquent, rangés dans `later.md` (« Son », « Éclairage 2D ») | hors périmètre |

### Manque 1 : entrées dans un moteur sans fenêtre
- Un `InputManager` par fenêtre, créé par `ContextManager.createWindowContext` (`main/ContextManager.java:114-118`) avec la fabrique du registre ; mis à jour par `Engine.update()` → `contexts.updateInputs()` (`Engine.java:1071`, `ContextManager.java:247-255`). Sans fenêtre : aucun gestionnaire, rien n'est mis à jour.
- `InputManager(KeyboardManager, MouseManager, GamepadManager, InputRegistry)` (`inputs/InputManager.java:53-66`) accepte des `null` pour les périphériques, sauf `updateInputs()` (`:407-408`) et `simulateReleaseAll()` (`:397-399`) qui lèvent une NPE. `simulatePress/Release`, `getState` et la simulation restent sûrs (`ScriptInputModuleTest`).
- Module Lua `input` : `EngineScriptModules.ViewInputs()` (`main/internal/EngineScriptModules.java:387-390`) lit `view.context().getInputManager()` ; sans fenêtre, `inputs()` lève « input: no view here (the scripts of a scene read its inputs) » (`:380-385`).
- Commande `input` (`utils/enginecommand/internal/InputGenCom.java`) : toute la commande exige une fenêtre (`root.requires(CommandCondition.window())`, `:126`) ; elle sait déjà presser une action par son identifiant (`press`, `hold`, `release`, `:285-295`).
- Kit : les entrées simulées sont sur `SceneRunner` (`press`, `hold`, `release`…, `mightylib-test/.../test/SceneRunner.java:262-411`), inaccessible sans fenêtre (`TestEngine.scenes()` lève). `TestEngine` n'a aucune méthode d'entrée.
- Sans fenêtre, `Views.current()` est l'`Engine` (`Engine implements IView`), `context()` rend `null`. `TestEngine.step()` avance l'horloge du kit puis `Engine.update()`.

### Manque 2 : animation d'entité sans GL
- `AnimationComponent` (`entities/AnimationComponent.java`, 224 lignes) exige un `Animation2DRenderer` et lit tout par lui : `animator()`, `show`, `point`/`box`, `update` (`renderer.update`), `draw`, `onRemoved` (`renderer.unload`).
- `new Animation2DRenderer(...)` échoue sans fenêtre : `Mesh` lit `Engine.glResources`, nul (`NullPointerException`, `GLResources.java:265`) ; `Material` et la caméra de `Renderer` échouent ensuite.
- `Animator` et `Animation` avancent sans GL (`AnimatorTest`) ; les événements et la fin partent de `Animation` vers `IAnimationListener`, relayés à l'entité par le composant (`AnimationComponent.java:199-223`).
- `point`/`box` du renderer sont du calcul pur (`PointOf`/`BoxOf`, `Animation2DRenderer.java:404-425`) qui dépend de la position, de l'échelle, de `unit()` (1 / pixels par unité de la texture), des miroirs et de la frame.
- Deux endroits construisent le composant dans la bibliothèque : le déclarable `animation` (`entities/internal/AnimationDeclaration.java:80-99`) et les effets (`ScriptSpawns.java:100-107`).
- Appelants de `AnimationComponent.renderer()` dans la bibliothèque : `EngineEntityScripting.java:205` (`setFlipX`), `combat/BoxSource.java:52` (`flipX`), `AnimGenCom.java:154-155`. Démo : `AnimationEvents2D.java:127,137,168`. Kit : `AnimationScriptGLTest.java:152,167`.
- Détection : `MainAccess.engine().isHeadless(engine)` (`main/internal/MainAccess.java:69`).
- Contournements actuels : `CombatLevel(boolean withDummy, …)` retire son mannequin animé dans les tests (`CombatLevel.java:48-51`) ; `FrameBoxTest` lit un faux lecteur de frames (« an AnimationComponent needs GL ») ; `ScriptDeclarationsTest` remplace le déclarable par un fabricant factice.
- `SpriteComponent` exige aussi un renderer ; il n'y a pas de déclarable `sprite`.

### Les scènes Lua de la démo (70 scènes dans `DemoScenes.ALL`)
| Scène | Ce qu'elle seule montre | Tests |
|---|---|---|
| `LuaEntities2D` (242 l.) | entités par la propriété Tiled `LuaScript`, liens, `Kind`, `self.saved` dans `luaEntities.json`, `resetMap` (R), script en échec (`brokenLever.lua`) | fumée |
| `LuaApi2D` (240 l.) | joueur Lua (`apiactor.lua`, module `input`), `sound`, `log`, `camera.shake`, `entities.find/findIn`, composant `counter` et méthode `speed` de la démo, caisse poussable, fantôme, catégorie `enemy` | fumée |
| `LuaAnimations2D` (185 l.) | `components.animation`, événements, effets, `self:after`/`cancel`, tourelle et tirs (`self:spawn`, `destroy`) | fumée |
| `LuaReload2D` (153 l.) | `onReload`, version affichée, fichier cassé, `tweaks.declare/watch/button`, `commands.declare` | fumée |
| `Combat2D` (178 l.) | hitbox, hurtbox, recul, mannequin à boîtes de frame, tournée rejouée | `CombatLevelTest` |

- Logique de ces scènes couverte par la bibliothèque (`docs/tests.md`, « entités », « scripts ») ; rôle pédagogique tenu par `manual/examples` (`LuaLevers`, `StoneScripts`, `ThiefScripts`, `GardenScripts`, testés).
- Doublons : 5 leviers (`lever`, `animlever`, `apilever`, `combatlever`, `brokenLever`) et 3 portes Lua (`door`, `animdoor`, `apidoor`) ; aucune porte ne réunit corps coupé, animation et état gardé.
- Enregistrements de la démo : `DemoPlugin.java:108-119` (`demo.bounce`, `LuaApiScripting.Register`, catégories `enemy`, `prop`), `luaapi/LuaApiScripting.java` (rappel `onInteract`, composant `counter`, méthode `speed`), `ActionId.java:30-40`.
- Supprimer une scène : sa classe et son entrée de `DemoScenes` (`DemoScenesTest` vérifie les deux sens) ; la page du manuel des scènes est générée.
- Ressources réutilisables : `resources/animations/demoLever.anim`, `demoDoor.anim`, `demoTurret.anim`, `demoSpark.anim`, `demoSmoke.anim`, `knight.aseprite.json`, `slime.anim` ; tilesets de `resources/tiled/`.

### Ce que font les autres moteurs
- Bevy, Godot (GdUnit4 « scene runner »), Unity (PlayMode), Factorio : vrai monde sans fenêtre, pas explicites, entrées injectées au niveau « action », assertions sur l'état. Écueil documenté : le rejeu de touches à pas fixes casse à la moindre retouche du niveau ; remède : intentions et attentes conditionnelles bornées (Riot, « Automated Testing for League of Legends »).
- Un test de bout en bout affirme les jalons d'un parcours, pas ce que les tests unitaires couvrent (Fowler, « The Practical Test Pyramid »).
- Bevy, raylib, libGDX séparent petits exemples et jeux échantillons ; ce qui ne sert qu'à vérifier va dans les tests.
- Rechargement à chaud (Garry's Mod, Defold) : écueils = rappels restés en double, état de module périmé ; à affirmer : nouveau code actif, état gardé, pas de rappel en double, version fautive qui laisse l'ancienne.

## Décisions

1. **Jeu échantillon** : `LuaPlatformer2D` porte le levier et la porte définitifs. Pourquoi : c'est le script qu'Historia copiera ; la démo n'a plus qu'un levier et une porte Lua (hors `Combat2D`).
2. **Tout en Lua**, joueur compris (corps, hitbox, hurtbox, animation déclarés ; entrées par le module `input`). L'interaction est un appel Lua → Lua : le joueur cherche (`entities.findIn`) et appelle `onInteract` de la cible. L'appel Java → Lua (`script.call("onInteract")`) reste couvert par `StoneScriptsTest`.
3. **Dessin par animation déclarée seulement** (aucun `SpriteComponent`) : la salle tourne à l'identique sans GL.
4. **Une salle** ; une sortie retire les entités de la salle et les refait depuis la carte. Les salles voisines viendront avec « Import Tiled : monde et salles voisines » (`later.md`).
5. **Sans réactivation** : au retour, `init` pose l'état final (`animation:show`, `setSolid`) sans animation, son, effet ni signal. Conséquence : une entité qui dépend d'une autre lit son état dans `init` par son lien (l'ennemi lit la porte), elle n'attend pas un signal.
6. **`Saved`** : avec la propriété, l'état est gardé (`EntityStates`) et retrouvé au retour ; sans elle, l'entité revient à l'état de départ au retour ; `resetMap` remet tout à l'état de départ.
7. **Entrées sans fenêtre** : le moteur sans fenêtre a un gestionnaire d'entrées sans périphérique, alimenté par la seule simulation. Pourquoi : tout jeu teste sans GL ses scripts et son code qui lisent des actions.
8. **Animation sans renderer** : le composant d'animation possède son `Animator` ; le renderer est facultatif. Sans fenêtre, frames, événements, fin de clip, `show`, `point`, `box` et miroir fonctionnent ; seul le dessin manque. Pourquoi : correction du modèle, pas un faux composant par jeu.
9. **Test par intentions en Java**, attentes bornées en pas ; pas de fichier de commandes. Il affirme les jalons du parcours, jamais le détail déjà couvert par les tests de la bibliothèque.
10. **Hors de ce point** : sons à variantes (« Son »), module `light` (« Éclairage 2D »).
11. **Non repris des scènes absorbées** : fantôme à masque vide (`ScriptBodyTest`), méthode `speed` du jeu (`EntityMethodsTest`, `StoneScriptsTest`). Le composant `counter` est gardé (zone).
12. **Levier cassé créé à la demande** par une commande d'un script (`commands.declare`), pas posé dans la carte : le parcours du test ne doit voir aucune ERROR.
13. **`Combat2D` garde** sa scène, son levier et son test ; elle entre dans le regroupement suivant.
14. **Règle de la démo** : une scène par groupe de fonctionnalités ; plusieurs scènes si le groupe est trop gros ou trop différent. Elle remplace « une fonctionnalité = une nouvelle scène ».
15. **Suite** : le regroupement des 67 scènes restantes devient le gros point de `current.md` juste après celui-ci.
16. **Deux branches** : la partie 1 est fusionnée seule ; ce plan n'est supprimé qu'à la fin de la partie 2.

## Étapes

### Partie 1 — moteur sans fenêtre (branche `feature/headless-inputs-animation`, fusionnable seule)

**1.1 Entrées simulées sans fenêtre**
- `inputs/InputManager.java` : `updateInputs()` et `simulateReleaseAll()` sûrs sans clavier ni souris (la simulation avance, aucun périphérique lu).
- `main/ContextManager.java`, `main/Engine.java` : sans fenêtre, un gestionnaire créé par la fabrique du registre avec des périphériques `null`, liaisons par défaut posées (`bindDefaults`), mis à jour à chaque tick par `updateInputs()`. Javadoc de la fabrique : clavier et souris `null` sans fenêtre.
- Accès public unique : `IView.inputs()` (méthode par défaut : le gestionnaire de la fenêtre de la vue ; pour l'`Engine` sans fenêtre, le sien). Nom à confirmer, voir « Questions restantes ».
- `main/internal/EngineScriptModules.java` : `ViewInputs()` passe par cet accès ; le message « no view here » reste pour l'absence de vue.
- `utils/enginecommand/internal/InputGenCom.java` : `list`, `state`, `press`, `hold`, `release`, `axis` et le raccourci `input <action>` fonctionnent sans fenêtre ; `mouse`, `click`, `scroll`, `key`, `text` gardent la condition `CommandCondition.window()` (déplacée de la racine vers ces sous-commandes).
- Kit, `mightylib-test/.../test/TestEngine.java` (+ `KitEngineAccess` si un pont manque) : `inputs()`, `press(action, ticks)`, `hold(action)`, `release(action)`, `releaseInputs()`, valables avec ou sans fenêtre (avec fenêtre : la fenêtre principale). Javadoc.
- Tests (sans GL) : action pressée = `inputPressed` un tick puis tenue jusqu'au relâchement ; `input press` et `input state` sans fenêtre ; `input key` refusée « No window » ; script qui lit `input.held` dans un moteur sans fenêtre ; `TestEngine.press` du kit ; fabrique injectée qui reçoit des `null`. Mettre à jour le test qui affirme que `input` répond « No window ».
- Vérification en jeu : `python tools/scenario.py "scene InputSimulationScene" wait-loaded "input press demo:…" "?input state"` (aucune régression avec fenêtre).

**1.2 Animation d'entité sans renderer**
- `entities/AnimationComponent.java` : le composant possède l'`Animator` ; nouveau constructeur `AnimationComponent(Animator)` (aucun dessin) à côté de `AnimationComponent(Animation2DRenderer)`. `update` avance le renderer s'il existe, sinon l'`Animator`. `renderer()` documenté `null` sans dessin. Miroir tenu par le composant (`setFlipX`/`isFlipX`), transmis au renderer s'il existe. `draw` et `debugDraw` sans effet sans renderer.
- `point`/`box` : un seul calcul, partagé par le renderer et le composant (extraire `PointOf`/`BoxOf` de `Animation2DRenderer.java:404-425` ; sans renderer : coin de l'entité + décalage, unité lue dans la donnée de la texture du set).
- Une seule fabrique interne (`entities/internal`) pour le déclarable et les effets (`AnimationDeclaration.Make`, `ScriptSpawns.effect`) : renderer avec fenêtre, `Animator` seul sans (`MainAccess.engine().isHeadless`).
- Appelants de `renderer()` : `EngineEntityScripting.java:205` et `combat/BoxSource.java:52` passent par le composant ; `AnimGenCom.java:154-155` accepte `null`.
- Tests sans GL : `AnimationComponentTest` (frames, ordre des événements et de la fin, `show` sans événement, `removeEntityWhenFinished`, machine d'états, `point`/`box` avec miroir et décalage) ; déclarable réel dans un moteur sans fenêtre (clip de départ vu dans `init`, `onAnimationEvent`, `onAnimationEnd`, set inconnu refusé à la ligne) ; effet retiré à la fin de son clip ; `FrameBoxTest` avec le vrai `BoxSource.ANIMATION`.
- Test GL du kit (`AnimationPointsGLTest`) : `point`/`box` égaux avec et sans renderer.
- Démo : `CombatLevel` perd `withDummy` ; `CombatLevelTest` gagne le coup du mannequin aux boîtes de frame.
- Tests à relancer : `-pl mightylib,mightylib-test,demo -am` sur les classes `Animation*`, `Script*Animation*`, `FrameBoxTest`, `ScriptDeclarationsTest`, `CombatLevelTest`, puis `AnimationScriptGLTest`.

**1.3 Documents de la partie 1** (voir « Documents à mettre à jour », colonne partie 1), notes pour Historia, section « Bilan partie 1 » de ce plan. `python tools/install.py` à rappeler à l'utilisateur après la fusion.

### Partie 2 — scène, test, absorption, règle (branche `feature/lua-platformer`)

**2.1 La salle et son niveau**
- Vérifier d'abord, par un test court de la bibliothèque, qu'un script peut appeler le rappel déclaré d'une autre entité (`target:onInteract(self)`) et lire un rappel absent comme `nil`. Si ce n'est pas le cas : s'arrêter et demander.
- Carte `resources/tiled/luaPlatformerRoom.tmj` (classes `Player`, `Enemy`, `Lever`, `Door`, `Exit` du projet Tiled de la démo, propriété `LuaScript` par classe), batch `resources/batchs/luaplatformer.batch`.
- Scripts sous `resources/scripts/demo/platformer/` :
  - `player.lua` : `input` (`held`, `pressed`), saut, coup (hitbox déclarée), interaction (`entities.findIn` puis `onInteract`), réglables (`tweaks.declare`).
  - `lever.lua` : forme de `current.md` ; `onInteract` et `onHit`, `props.Kind` (`toggle`/`once`), `props.Saved`, `animation:show` dans `init`, `play` au basculement, étincelle sur l'événement du clip, `sound.play`, envoi à la porte liée.
  - `door.lua` : reçoit l'état, joue `opening`/`closing`, coupe ou remet son corps (`setSolid`), fumée sur l'événement du clip, `emit` de la fin de transition dans `onAnimationEnd`, `props.Saved`, `props.CloseAfter` (refermeture par `self:after`, `self:cancel`), `camera.shake`.
  - `enemy.lua` : corps, hurtbox, hitbox de contact (depuis `combatenemy.lua`) ; patrouille quand sa porte liée est ouverte (signal de fin de transition, ou état lu dans `init`).
  - `exit.lua` : appelle la fonction de la démo qui refait la salle.
- `demo/.../scenes/platformer/PlatformerLevel.java` (modèle `CombatLevel`) : monde d'entités et de physique, `spawnMap`, états dans `luaPlatformer.json`, sortie-retour, `resetMap`, un pas par appel.
- `demo/.../scenes/platformer/PlatformerScripting.java`, appelé par `DemoPlugin` : rappel `onInteract`, module de la démo pour la sortie, catégories ; actions dans `ActionId` (gauche, droite, saut, interaction, coup).
- `LuaPlatformer2D` : caméra qui suit le joueur (exception à `DemoCamera.free`), aide à l'écran par `setReferenceCamera(screenCamera2D())`, R = `resetMap`, entrée dans `DemoScenes` avec sa description. Ressources libérées dans `unload()`.
- Vérification : compile, test de fumée de la scène, `python tools/scenario.py "scene LuaPlatformer2D" wait-loaded "?entities list" "leakcheck LuaPlatformer2D"`.

**2.2 Test d'acceptation `LuaPlatformerTest`** (`demo/src/test/.../scenes/platformer/`, moteur sans fenêtre construit à la main comme `GardenScriptsTest` : `MightyTest.headless(config).addSource(@TempDir)`, accès `DEV`)
- Aides par intention, bornées en pas (échec = message qui dit le jalon manqué) : `walkTo(entité)`, `interact()`, `strike()`, `waitUntil(condition, pasMax)`, `leaveAndReturn()`. Un pas = `engine.step()` puis le pas du niveau.
- Jalons affirmés, un test par parcours :
  1. Entrée : porte fermée et solide, ennemi à l'arrêt.
  2. Aller au levier, interagir : levier abaissé ; porte en transition puis ouverte, non solide ; fin de transition reçue (l'ennemi patrouille) ; l'effet du clip a existé puis a disparu.
  3. Frapper le levier `toggle` : relevé, porte refermée et solide. Frapper deux fois le levier `once` : reste abaissé.
  4. Rechargement en cours de visite : `lever.lua` modifié écrit dans la source `@TempDir`, `lua reload demo/platformer/lever` ; état gardé, `init` non rejoué, nouveau comportement pris, une seule bascule par interaction (aucun rappel en double). Puis une version qui ne compile pas : l'ancienne reste active.
  5. Sortir et revenir avec `Saved` : levier abaissé, porte ouverte et non solide dès le premier pas ; aucune transition, aucune entité d'effet, aucun signal reçu (compteur d'un script témoin) ; l'ennemi patrouille (état lu dans `init`). Sans `Saved` : état de départ.
  6. `resetMap` : tout à l'état de départ.
  7. Aucune ERROR ni WARNING sur tout le parcours (`ProblemRecorder`) ; le même parcours deux fois = même nombre de pas.
- Pas d'assertion sur les valeurs de physique, les sons, ni l'API Lua en détail.

**2.3 Traits repris des scènes absorbées** (objets de la salle, sans nouveau jalon de test)
- Tourelle et tirs (`turret.lua`, `shot.lua` : `self:spawn`, champ posé avant `init`, `self:effect`, `destroy`).
- Caisse poussable (`crate.lua`), zone à compteur (`zone.lua`, composant `counter` de la démo, `entities.findIn`).
- Rechargement : version du script et scripts désactivés affichés dans l'aide ; `tweaks.watch`, `tweaks.button` ; une commande de script (`commands.declare`) qui crée le levier cassé (`brokenLever.lua`, déplacé).
- Aide à l'écran mise à jour ; `leakcheck` relancé.

**2.4 Suppression des quatre scènes**
- Classes `LuaEntities2D`, `LuaApi2D`, `LuaAnimations2D`, `LuaReload2D` et leurs entrées de `DemoScenes`.
- Scripts `lever`, `door`, `animlever`, `animdoor`, `animturret`, `animshot`, `apiactor`, `apilever`, `apidoor`, `apienemy`, `apicrate`, `apighost`, `apizone`, `reloadmover`, `reloadspawner` de `resources/scripts/demo/` ; batchs `luaentities`, `luaapi`, `luaanim`, `luareload` ; `resources/tiled/luaEntitiesRoom.tmj` ; sauvegarde `luaEntities.json` si elle est suivie.
- Package `luaapi/` (`LuaApiScripting`, `LuaApiActor` ; `CounterComponent` déplacé en 2.3), actions `actor_*` de `ActionId`, enregistrements de `DemoPlugin`.
- Chaînes `scripts/demo/lever.lua`… des tests de la bibliothèque (`ScriptTweaksTest.java:303-304`, `CommandsTest.java:397-409`) : chemins existants.
- `licence.md` (ressources déplacées ou retirées).
- Vérification : `grep` des noms supprimés dans tout le dépôt (code, `docs/`, `manual/`), `DemoScenesTest`, test de fumée.

**2.5 Manuel**
- `manual/examples` : l'exemple `LuaLevers` prend la forme définitive (animation déclarée, `onInteract`, `Saved` sans réactivation, fin de transition annoncée) ; son test suit (possible sans fenêtre depuis la partie 1).
- `manual/en/guides/entity-scripts.md` : forme d'un script complet, scripts qui s'appellent, état restauré sans réactivation, fin de transition. Page du kit de test : entrées simulées et animations sans fenêtre, avec un exemple testé.
- `python tools/manual.py build`, `python -m unittest discover -s tools/tests`.

**2.6 Règle, documents, notes pour Historia** (voir « Documents à mettre à jour »). Dernière étape : suite complète (`mvn -o -q test`), `scenario.py`, `manual.py build`, `python tools/coverage.py` (plancher relevé si la couverture monte).

## Démo

- Nouvelle scène `LuaPlatformer2D` (groupe « entités Lua »), inscrite dans `DemoScenes`.
- Scènes supprimées : `LuaEntities2D`, `LuaApi2D`, `LuaAnimations2D`, `LuaReload2D`.
- `Combat2D` : `CombatLevel` sans `withDummy` (partie 1).

## Documents à mettre à jour à la fin

| Document | Partie 1 | Partie 2 |
|---|---|---|
| `docs/architecture/entrees.md` | gestionnaire sans fenêtre, accès `inputs()`, commande `input` | |
| `docs/architecture/kit-de-test.md` | entrées de `TestEngine`, animations sans fenêtre | |
| `docs/architecture/animations.md`, `entites.md`, `combat.md` | composant sans renderer, fabrique unique | scène de référence |
| `docs/architecture/scripts.md`, `scripts-entites.md`, `temps.md` | | renvois aux scènes supprimées |
| `docs/debug-tools.md` | commande `input` sans fenêtre | lignes des scènes supprimées (vers 96-123) |
| `docs/decisions.md` | entrées et animation sans fenêtre (pourquoi dans le moteur) | démo : une scène par groupe de fonctionnalités |
| `docs/limites.md` | clavier, souris, texte non simulés sans fenêtre ; `debugDraw` d'animation sans renderer | déclarable `sprite` pour les entités tout en Lua ; `Combat2D` garde son levier ; ligne 137 (`LuaScripts2D`) inchangée |
| `docs/tests.md` | nouveaux tests des entrées et de l'animation | `LuaPlatformerTest`, lignes « test de fumée seulement » des scènes supprimées |
| `CLAUDE.md` | | règle « Tester une fonctionnalité… » réécrite (décision 14) |
| `docs/bonnes-pratiques.md` (point 5 et sa vérification) | | idem |
| `.claude/skills/planification-ml/SKILL.md` (« Démo ») | | idem ; vérifier `/implement-next-objective` |
| `docs/current.md` | inchangé | devient « Gros point actuel — Démo : scènes regroupées par thème » : en-tête et paragraphes fixes gardés, cadrage (67 scènes, règle de la décision 14, critère de fin à fixer par son `/planification-ml`), un objectif « Inventaire par groupe et ordre de fusion » |
| `docs/later.md` | inchangé | inchangé (« Son » et « Éclairage 2D » portent déjà variantes et `light`) |
| `licence.md` | | ressources déplacées ou retirées |
| Historia, `docs/notes-moteur.md` | section « Scripts Lua » : tests sans fenêtre des entités scriptées (entrées, animations), marqué « (moteur, branche `feature/headless-inputs-animation`) » | forme définitive de `Lever`/`Door` (à copier de `resources/scripts/demo/platformer/`), règle « sans réactivation », exemples du GDD à réécrire, marqué « (moteur, branche `feature/lua-platformer`) » |
| Ce plan | « Bilan partie 1 » ; **ne pas le supprimer** | supprimé à la fusion de la partie 2 |

## Bilan partie 1

Branche `feature/headless-inputs-animation`. Modèle : Opus 5.5 pour toute la partie (confirmé par l'utilisateur à la place de Fable 5.2, puis de Sonnet 5.5 pour 1.3). Question restante tranchée : `IView.inputs()`.

**Fait**
- 1.1 : le moteur sans fenêtre crée un gestionnaire d'entrées par la fabrique du registre (clavier, souris, manettes `null`, défauts du jeu liés), mis à jour à chaque tick ; `IView.inputs()` (défaut : fenêtre de la vue ; `Engine` : fenêtre principale, sinon le sien) ; module Lua `input` par cet accès ; commande `input` sans fenêtre (`list`, `state` sans souris ni touches, `press`, `hold`, `release`, `axis`, raccourci), `mouse`/`click`/`scroll`/`key`/`text` gardent « No window » ; kit : `TestEngine.inputs`, `press`, `hold`, `release`, `releaseInputs` (avec ou sans fenêtre), `SceneRunner` délègue.
- 1.2 : `AnimationComponent(Animator)` sans renderer (frames, événements, fins, `show`, machine à états, `point`/`box`, miroir `setFlipX`/`isFlipX`) ; calcul partagé `resources/animation/internal/FramePlacement` ; `Animation.texturePixelsPerUnit()` ; fabrique interne unique `entities/internal/AnimationComponents.Make` (déclarable et effets) ; `BoxSource`, `setFlipX` du script et `anim` passent par le composant ; `CombatLevel` sans `withDummy`, `AnimationEvents2D` par `setFlipX`/`isFlipX`.
- 1.3 : `entrees.md`, `kit-de-test.md`, `animations.md`, `entites.md`, `combat.md`, `moteur-et-vue.md`, `demarrage.md`, `debug-tools.md`, `decisions.md`, `limites.md`, `tests.md` ; note dans `notes-moteur.md` d'Historia (« Scripts Lua »).

**Écarts au plan et raisons**
- `Engine.inputs()` existait (il rendait l'`InputRegistry`) : renommé `Engine.inputRegistry()`, sans alias (règle « pas de changement cassant »), pour que `Engine` implémente `IView.inputs()`.
- Périphériques absents : d'abord un drapeau du gestionnaire qui ne lisait plus aucune liaison si un périphérique manquait ; trop large (des tests construisent des gestionnaires avec une partie des périphériques et des liaisons factices). Modèle retenu : chaque liaison lit son périphérique et un périphérique absent n'est jamais pressé (`InputSimple`, `InputGamepadButton`, `InputGamepadAxis`, `AxisMouse`, `AxisGamepad`, `AxisGamepadGyro`).
- Unité de `point`/`box` sans renderer quand la texture n'en déclare pas : pixels par unité du projet (`EngineConfig.setPixelsPerUnit`, ceux que la caméra du monde reçoit), là où le renderer lit sa caméra ; égaux tant que le jeu ne change pas le PPU de sa caméra.
- Avec renderer, `animator()` reste celui du renderer (le jeu peut l'`init` après) ; le composant ne possède l'`Animator` que sans renderer.
- `AnimationComponentTest` est dans le kit (moteur sans fenêtre, sans GL) : il couvre aussi le déclarable, les rappels du script et l'effet sans fenêtre ; `AnimationResources` (tests de la bibliothèque) rendue publique pour `FrameBoxTest`.

**Vérifié**
- Tests ciblés de chaque étape, puis suite complète `mvn -o -q test` : verte.
- Nouveaux tests : `HeadlessInputsTest`, `AnimationComponentTest` (kit), `FrameBoxTest.theBoxOfTheFramesOfARealAnimation`, `AnimationPointsGLTest.thePointsAndBoxesAreTheSameWithoutRenderer`, `CombatLevelTest.theDummyHitsThePlayerWithTheBoxOfItsFrames`.
- En jeu : `python tools/scenario.py "scene InputSimulationScene" wait-loaded "input hold demo:move_right_2d" "wait 2" "?input state" …` : action tenue puis relâchée, souris et touches présentes avec fenêtre, 0 erreur.
- `python tools/manual.py build` et `python -m unittest discover -s tools/tests`.

**À vérifier à la main**
- `InputSimulationScene` : entrées réelles (clavier, souris, manette) et simulées inchangées.
- `AnimationEvents2D` : le chevalier se retourne avec la marche (miroir par le composant), événements et boîtes (`G`) à leur place.
- `Combat2D` : le mannequin frappe vers la gauche avec ses boîtes de frame, reçoit les coups.
- Après la fusion : `python tools/install.py` pour Historia.

## Bilan partie 2

Branche `feature/lua-platformer`. Modèle : Opus 5.5 pour toute la partie (2.1 à 2.3 comme recommandé, puis 2.4 à 2.6 confirmés par l'utilisateur à la place de Sonnet 5.5).

**Fait**
- 2.1 : vérification d'abord (`ScriptComponentTest.aScriptCallsTheCallbackOfAnotherEntity` : `target:onPoke(...)` d'un script à l'autre, rappel non défini = `nil`). Salle `luaPlatformerRoom.tmj` (classes `LuaPlayer`, `LuaLever`, `LuaDoor`, `LuaEnemy`, `LuaExit` du projet Tiled de la démo), batch `luaplatformer`, scripts `resources/scripts/demo/platformer/` (`player`, `lever`, `door`, `enemy`, `exit`), `PlatformerLevel`, `PlatformerScripting`, scène `LuaPlatformer2D` (caméra qui suit le joueur, R, G, états dans `luaPlatformer.json`), actions `demo:jump`, `demo:strike`, `demo:interact` (E, K).
- 2.2 : `LuaPlatformerTest`, sept parcours (salle de départ, levier tiré, leviers frappés `toggle`/`once`, rechargement de `lever.lua` puis version qui ne compile pas, retour avec et sans `Saved`, `resetMap`, même parcours = mêmes pas), aucune ERROR ni WARNING.
- 2.3 : tourelle et tirs, caisse, zone (déclarable `counter` de la démo), levier cassé créé par la commande `demo:brokenlever` du script du joueur, version de `lever.lua` et scripts désactivés affichés.
- 2.4 : `LuaEntities2D`, `LuaApi2D`, `LuaAnimations2D`, `LuaReload2D`, leurs scripts, batchs, carte et le package `luaapi` supprimés (`CounterComponent` déplacé dans `scenes/platformer`) ; chaînes des tests de la bibliothèque vers des scripts existants ; `licence.md`.
- 2.5 : `LuaLevers` du manuel en forme définitive (animations déclarées, script du joueur qui appelle `onInteract`, action `scripted:use`, `Saved` sans réactivation, fin de transition publiée), `LuaLeversTest` (dont la région `headless`) ; guide `entity-scripts.md` (forme d'un script, scripts qui s'appellent, salle retrouvée) ; section « Test without a window » de `getting-started/test-your-game.md`.
- 2.6 : règle de la démo (`CLAUDE.md`, `bonnes-pratiques.md` point 5, skill `/planification-ml`, `decisions.md`), `current.md` (regroupement des scènes), `limites.md`, `tests.md`, `entites.md`, `scripts.md`, `animations.md`, `combat.md`, `debug-tools.md` ; note pour Historia (« Scripts Lua »).

**Écarts au plan et raisons**
- Moteur : `camera.shake` ne fait rien dans un moteur sans fenêtre (choix de l'utilisateur) : sans caméra il levait une erreur qui désactivait la porte pendant le test ; `camera.position()` reste refusé (`decisions.md`).
- Classes Tiled préfixées `Lua` (choix de l'utilisateur) : `Lever`, `Door`, `Enemy`, `Exit` portent les fabriques Java d'`EntitiesScene2D`, un `LuaScript` par défaut leur aurait donné un script.
- Bus plutôt que `emit` et fonction de module (choix de l'utilisateur) : la porte publie la fin de sa transition sur le sujet de sa propriété `Topic`, l'ennemi s'y abonne dans `init` ; la sortie publie `exit`, que `PlatformerLevel` écoute. Le test compte les publications du sujet par un auditeur Java (aucun compteur dans les scripts).
- Tourelle : sa cadence est un réglable (`tweaks.watch` exige un `tweaks.declare` avant lui, relevé par le test).
- Actions `actor_*` gardées : `Combat2D` les lit.
- Test : ressources non strictes (`allowResourceFailures`) pour la version qui ne compile pas ; effets comptés près du sol seulement (les étincelles des tirs de la tourelle sont en l'air) ; sortie par le joueur placé dans la boîte de la sortie (le parcours jusqu'à elle passe l'ennemi).
- Manuel : pas de page à part du kit ; la section sans fenêtre va dans `test-your-game.md`. L'exemple `LuaLevers` n'a ni étincelle ni fumée (couvertes par `TorchScripts`).
- Relevé en écrivant le test : les résultats d'un `IScriptCall` sont effacés par tout autre appel des scripts avant leur lecture (`limites.md`, « Scripts »).

**Vérifié**
- Tests ciblés de chaque étape (`ScriptComponentTest`, `HeadlessTestEngineTest`, `ScriptCameraModuleTest`, `LuaPlatformerTest`, `CombatLevelTest`, `DemoScenesTest`, tests de fumée, `ScriptTweaksTest`, `CommandsTest`, `LuaLeversTest`), puis suite complète `mvn -o -q test`.
- En jeu : `python tools/scenario.py "scene LuaPlatformer2D" wait-loaded "?entities list" … "leakcheck LuaPlatformer2D"` (aucune fuite, aucun problème) ; une capture (placement du chevalier, des leviers, des portes, du slime) ; `demo:brokenlever` puis interaction : levier désactivé avec son erreur à la ligne (ERROR voulue).
- `python tools/manual.py build`, `python -m unittest discover -s tools/tests`.

**À vérifier à la main**
- `LuaPlatformer2D` : aller au levier de la grille et interagir (E), le frapper (X), regarder la transition de la porte (fumée, étincelle, secousse), l'ennemi qui patrouille une fois la porte ouverte ; sortir par la droite (levier `once` puis la herse qui se referme après 4 s) et revenir : grille et levier posés sans animation, levier `once` et herse à l'état de départ ; R ; modifier `lever.lua` pendant le jeu (état gardé, version affichée) ; tourelle, caisse, zone (compte affiché) ; `tweak window` (période, moniteur, bouton de la tourelle) ; `demo:brokenlever` ; menu de la démo sans les quatre scènes.
- Après la fusion : `python tools/install.py` pour Historia.

## Hors périmètre

- Sons à variantes, son positionnel : `later.md`, « Son ».
- Module `light`, lumière d'une entité restaurée : `later.md`, « Éclairage 2D ».
- Salles voisines et transitions : `later.md`, « Import Tiled ».
- Déclarable `sprite` : `limites.md`, « Scripts » (à ajouter).
- Regroupement des 67 autres scènes, dont `Combat2D` et `GameTime2D` : point suivant de `current.md`.
- Clavier, souris et texte simulés sans fenêtre : `limites.md`, « Entrées ».
- Traduction française des pages du manuel : en lot avant une version (`docs/manuel.md`).

## Questions restantes

1. Nom de l'accès public aux entrées d'une vue, `IView.inputs()` proposé : à confirmer au début de la partie 1 (il s'ajoute à `view.context().getInputManager()`, qui reste).

## Modèles recommandés

- Partie 1 (étapes 1.1, 1.2) : Fable 5.2, effort `high` (modèle durable d'un composant public et des entrées du moteur).
- Partie 2, étapes 2.1 à 2.3 : Opus 5.5, effort `high` (scripts définitifs, test d'acceptation).
- Étapes 1.3, 2.4 à 2.6 : Sonnet 5.5, effort `medium` (suppressions mécaniques, documents).
- `/pr-ml` (les deux parties) : Opus 5.5, effort `high` (gros diff relu au regard du plan).

## Déroulé

Le déroulé ci-dessous se fait **deux fois** : partie 1 sur `feature/headless-inputs-animation`, puis partie 2 sur `feature/lua-platformer` une fois la partie 1 fusionnée dans `dev`.

### Discussion A — implémentation (« Implémente la partie N du fichier docs/plan/lua-platformer-acceptation.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Partie 1 : ce plan n'est pas commité, il n'existe que dans le dossier du dépôt principal (dans un worktree, le copier depuis ce dossier) ; premier commit de la branche : ce plan tel quel. Partie 2 : le plan est déjà dans `dev`, avec son « Bilan partie 1 ».
- Branche de sujet depuis `dev` : celle de la partie.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape de la partie seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape de la partie met à jour les documents de sa colonne mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan partie N » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter.
  - Partie 1, à la main : `InputSimulationScene` (entrées réelles et simulées inchangées), `AnimationEvents2D` et `Combat2D` (animations, mannequin).
  - Partie 2, à la main : `LuaPlatformer2D` — aller au levier et interagir, le frapper, regarder la transition de la porte (fumée, étincelle, secousse), sortir et revenir (état posé sans animation), R, modifier `lever.lua` pendant le jeu (pris sans perdre l'état), tourelle, caisse, zone, `tweak window`, commande du levier cassé ; menu de la démo sans les quatre scènes.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml <branche>`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs, PR vers `dev`, fusion, retour sur `dev` à jour.
- **Partie 1 : ne pas supprimer ce plan** (il pilote la partie 2). Partie 2 : le supprimer.
- Vérifications manuelles : celles du « Bilan » de la partie.
