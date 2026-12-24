# Actions par joueur

**Statut : validé** (décisions 1 à 17, aucune question restante). Premier objectif de `docs/current.md`.

But : une action déclarée une fois et lue pour un joueur (`inputs.player(1).inputPressed(FIRE)`), clavier partagé compris ; la lecture sans joueur garde son sens pour un jeu solo.

## Pour démarrer
- Lire : `docs/architecture/entrees.md`, `docs/current.md` (« Actions par joueur »), `docs/bonnes-pratiques.md` points 7, 14 et 16 (types publics, code propre), `docs/architecture/api-publique.md`, `demo/CLAUDE.md` avant l'étape 6.
- Branche : `feature/player-actions`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
`I` = `mightylib/src/main/java/io/github/mightycode/mightylib`.
- `I/inputs/IInputManager` (un par fenêtre, un seul sans fenêtre) : lectures sans joueur `getState`, `getValue`, `inputPressed`, `inputReleased`, `pressedWithin`, `consumePressed`, `isInput`, `getAxis` ; simulation `simulatePress`, `simulateRelease`, `isSimulated`, `simulateAxis`, `simulateAxisRelease`, `simulateReleaseAll`. Implémenté par `InputManager` (final), créé par `IInputManagerFactory.create(clavier, souris, manettes, registre)` (`ContextManager`, lignes 124 et 140 ; tout est `null` sans fenêtre sauf le registre).
- `I/inputs/inputType/` : `IAction` et `IAxis` reçoivent l'`IInputManager` et y prennent clavier, souris et manettes. Un périphérique `null` n'est jamais pressé (modèle réutilisé ici). Le joueur est dans la liaison : `InputGamepadButton`, `InputGamepadAxis`, `AxisGamepad`, `AxisGamepadGyro` ; `InputSimple` a `ANY_PLAYER` en dur. `ActionKey` (dans `AxisButtons`) relit une action par sa clé.
- `GamepadManager` (un par moteur) : places de joueur à partir de 0, `assignPlayer` (échange si la place est prise), `unassignPlayer`, `setAutoAssign`, `getPlayerGamepad`, requêtes par joueur ou `ANY_PLAYER`.
- `InputManager` : mémoire des appuis (`lastPress`, `pressCount`, `rememberPresses`) et simulation (`InputSimulation`) indexées par action seulement.
- Registre : `I/registry/InputsSection` (`action`, `axis`, `replace`), gelé dans `InputRegistry`.
- Scripts : module `input` de `I/main/internal/EngineScriptModules` (`held`, `pressed`, `released`). Commandes : `InputGenCom`, `GamepadGenCom`. Kit : `TestEngine` et `SceneRunner` (`press`, `hold`, `release`, relâchement de tout).
- **Défaut** : deux joueurs sur un clavier demandent chaque action en double (`SHOOT1`/`SHOOT2` de l'ancien Dualz), et la lecture sans joueur ne voit pas l'appui d'un joueur quand l'autre tient déjà la même action (`InputOr`, `GamepadManager.buttonPressed` avec `ANY_PLAYER`).
- Seul usage d'un joueur dans une liaison : `GamepadSensorsTest` (ligne 183). Aucun dans la démo, le manuel ni Historia. Implémentations anonymes d'`IAction` : `InputRegistryTest`, `ScriptInputModuleTest`.
- Ailleurs : Unity donne à chaque joueur ses périphériques et partage un clavier par deux *control schemes* ; Godot n'a rien par joueur (actions dupliquées) ; leafwing (Bevy) a une table et un état par joueur.

## Décisions
1. **Vue par joueur** : `IInputManager.player(int)` rend un `IPlayerInputs`. `IInputs` porte les lectures, communes à `IInputManager` et à la vue : un contrôleur reçoit « ses entrées » sans savoir de qui. Pas de paramètre joueur sur chaque méthode.
2. **Clavier partagé par schémas** : `InputScheme.of("dualz:left")`, posé autour d'une liaison et attribué à un joueur. Échanger les côtés ne touche pas aux liaisons. Le remappage se sauvegardera par schéma, pas par joueur.
3. **Schéma par défaut du moteur** `InputScheme.KEYBOARD_MOUSE` (`mightylib:keyboard_mouse`) : toute touche ou souris sans schéma ; au joueur 0 au départ, réattribuable.
4. **Plus de joueur dans les liaisons manette**, sans alias : il vient toujours de la lecture.
5. **Rejoindre** : le moteur dit quel périphérique sans joueur vient de commencer une action ; l'écran et les règles d'arrivée restent au jeu.
6. **Attributions dans `InputPlayers`**, un par moteur, commun aux fenêtres. Un schéma a au plus un joueur, un joueur peut en avoir plusieurs et sa manette. Attribution de départ déclarée par le plugin. L'attribution automatique des manettes ne change pas : la première va au joueur 0, en plus de son clavier ; « clavier contre manette » = `setAutoAssign(false)`.
7. **Simulation sans joueur = joueur 0**, vue aussi par la lecture sans joueur. Autre joueur : `inputs.player(1).simulatePress`, `engine.player(1).press` dans le kit, dernier argument de la commande.
8. **Mémoire des appuis séparée** par joueur et de la lecture sans joueur : consommer l'une n'efface pas les autres. La Javadoc dit de choisir une seule des deux lectures par action.
9. **Lua** : second argument facultatif, numéroté à partir de 0 comme en Java.
10. **Une liaison lit un `IInputSource`**, plus un `IInputManager` : `keyboard()` et `mouse()` (`null` si le schéma courant n'est pas lu), lectures des manettes visibles (bouton tenu, pressé, relâché ; axe, axe du tick précédent ; gyroscope), `in(schéma)` et `actions()` (les lectures du même lecteur, pour `ActionKey`). Une source dit donc *qui* lit : tout le monde, un joueur ou un seul périphérique. Un jeu qui écrit son `IAction` n'a rien à savoir des joueurs.
11. **Un schéma ne filtre que clavier et souris** : une manette dans une liaison à schéma reste lue pour son joueur.
12. **`joining` est sur `IInputManager`**, pas sur `InputPlayers` : les touches sont celles d'une fenêtre. `inputs.joining(JOIN)` rend un `IInputDevice` ou `null`, puis `inputs.players().assign(device, 1)`.
13. **`IInputDevice`** est implémenté par `InputScheme` et `Gamepad` seulement (la Javadoc dit qu'un jeu ne l'implémente pas ; tout autre type est refusé par `assign`).
14. **Une attribution s'applique tout de suite**, comme `assignPlayer`. Le nouveau joueur voit donc l'appui du tick s'il lit la même action ; la mémoire de ce tick ne le garde pas. L'ancien joueur ne voit pas de relâchement.
15. **Focus et blocage inchangés** : ils cachent aussi les vues par joueur, sauf les actions de l'espace `mightylib`, lues sans joueur par la console quel que soit le possesseur du clavier.
16. **`IInputManagerFactory.create(clavier, souris, joueurs, registre)`** : `InputPlayers` remplace `GamepadManager`, qu'il porte (`gamepads()`, `null` sans fenêtre).
17. **`Bindings`**, aides courtes pour déclarer les liaisons (`any`, `all`, `key`, `mouse`, `button`, `stick`, `on`) : la démo et Historia ont chacune réécrit `key` et `any`, et les schémas ajoutent une enveloppe. `any(on(LEFT, key(GLFW_KEY_SPACE)), button(BUTTON_SOUTH))` ; les constructeurs restent publics.

## Étapes (un commit chacune)
### 1. Liaisons lues par une source, lectures communes
- Créer `IInputs` (lectures, Javadoc déplacée d'`IInputManager`) et `IInputSource` dans `inputs` ; `IInputManager extends IInputs`.
- `IAction`, `IAxis`, `AxisBinding` et toutes les liaisons d'`inputType` prennent un `IInputSource`. Retirer les constructeurs et accesseurs `player`.
- `InputManager` : source « tout le monde » (`ANY_PLAYER`), créée une fois (aucune allocation par lecture).
- Tests : adapter ceux de la zone ; `GamepadSensorsTest` (visée du second joueur) attend l'étape 3. Comportement inchangé, étape fusionnable seule.

### 2. Schémas et attributions
- `InputScheme` (clé sur `Identifier`, comme `InputAction`), `KEYBOARD_MOUSE`, `InputOnScheme` et `AxisOnScheme` (liaison à schéma), `IInputDevice`, `InputPlayers` : `assign(device, joueur)`, `unassign(device)`, `playerOf(device)` (ou `NO_PLAYER`), `schemes(joueur)`, `gamepads()`, `reset()` (attributions de départ des schémas ; les manettes ne bougent pas). Une manette passe par `GamepadManager.assignPlayer`.
- `InputsSection.scheme(clé)` et `scheme(clé, joueur)` ; `InputRegistry` garde les schémas dans l'ordre de déclaration. Schéma non déclaré : `IllegalStateException` à la lecture et à l'attribution, comme une action.
- `ContextManager` crée l'`InputPlayers` du moteur (avec ou sans fenêtre) ; nouvelle signature de la fabrique ; `TestInputs` reçoit une aide pour les tests qui passaient `null`.
- La source en cache une par schéma déclaré (`in(schéma)` n'alloue pas).
- Tests : `InputSchemeTest` (déclaration, schéma inconnu, espace de noms), `InputPlayersTest` (départ, réattribution, plusieurs schémas, manette échangée, `reset`, type inconnu refusé, sans manettes).

### 3. Vue par joueur
- `IPlayerInputs extends IInputs` : `player()`, `simulatePress`, `simulateRelease`, `isSimulated`, `simulateAxis`, `simulateAxisRelease`. `IInputManager.player(n)` : même objet à chaque appel, créé à la demande ; négatif → `IllegalArgumentException`.
- Sortir la mémoire des appuis d'`InputManager` dans une classe interne au package, une par lecteur ; compteur de ticks et horloge des appuis communs. Seules les vues déjà demandées sont mémorisées à chaque tick : un appui antérieur au premier `player(n)` n'est pas connu (Javadoc).
- Une simulation par joueur ; celle d'`IInputManager` = joueur 0. Lecture sans joueur : réel ou simulé de n'importe quel joueur ; axe simulé le plus loin de 0. `simulateReleaseAll` relâche et oublie pour tous.
- Tests : `PlayerInputsTest` (deux schémas sur un clavier, deux manettes virtuelles, appui de l'un pendant que l'autre tient, réattribution en cours d'appui, axe par `AxisButtons` de deux actions, focus et blocage, simulation par joueur) ; compléter `PressMemoryTest` (consommer par joueur, pause, ralenti) et `GamepadSensorsTest`.

### 4. Rejoindre
- `IInputManager.joining(action)` : essaie chaque schéma sans joueur (ordre de déclaration), puis chaque manette connectée sans joueur (ordre de connexion), chacun avec sa propre source ; rend le premier qui vient de commencer l'action. Après `assign`, un second appel dans le tick rend le suivant. `null` si l'action est cachée (focus, blocage) ou non liée.
- Tests : `JoiningTest` (moitié de clavier libre pendant que l'autre joueur tient la touche, manette libre avec `setAutoAssign(false)`, deux arrivées dans un tick, périphérique déjà attribué ignoré).

### 5. Commandes, kit, scripts
- `InputGenCom` : joueur facultatif en dernier (`input press <action> [ticks] [joueur]`, `hold` et `release <action> [joueur]`, `axis …` de même) ; `input players` (schémas et manettes avec leur joueur) ; `input assign <schéma> <joueur|none>` ; `input state` ajoute les actions tenues par joueur dans ses `data`. `gamepad assign` ne change pas.
- Kit : `TestEngine.player(n)` et `SceneRunner.player(n)` (`press`, `hold`, `release`, par clé ou par nom) ; attributions des schémas remises au départ avant chaque test, là où il relâche tout.
- Lua : second argument facultatif `player` de `held`, `pressed`, `released` ; négatif → erreur à la ligne du script. Régénérer `.luals/` et la page de l'API (`docs/architecture/scripts.md`, « API générée »).
- Tests : `ScriptInputModuleTest`, `HeadlessInputsTest` (deux joueurs simulés sans fenêtre), test de la commande.

### 6. Démo et liaisons courtes
- `Bindings` (décision 17) dans `inputs.inputType`, avec son test (`BindingsTest`), et `DemoPlugin` qui l'utilise à la place de ses aides (`keys`, `gamepadDirection`).
- Démo : voir plus bas.
- Dernière étape de code : suite complète, `scenario.py`, `manual.py build`.

### 7. Documents
- Voir « Documents à mettre à jour ».

## Démo
- Compléter `Inputs2D` d'une zone `players` : deux colonnes lues par les **mêmes** actions (`demo:duel_*`), schémas gauche (touches W A S D en position, Espace) et droite (flèches, Entrée), manettes par joueur, périphériques de chaque joueur affichés, une touche qui échange les côtés. Compléter `Inputs2DTest`.
- Vérification : `python tools/scenario.py "scene Inputs2D" wait-loaded "input key hold SPACE" "input key ENTER" "zone players" "?zone" "?input players"`.
- La scène à deux joueurs (arrivée, phases, effets) et les pages du manuel sont l'objectif « Scène de démo à deux joueurs » de `current.md`, pas ce plan. Ici, seulement corriger `manual/*/guides/gamepads.md` si une liaison y porte un joueur.

## Documents à mettre à jour à la fin
- `architecture/entrees.md` (source, schémas, joueurs, vue, mémoire et simulation par joueur, rejoindre), `scripts.md` (module `input`), `kit-de-test.md`, `demo.md` si la zone y est listée.
- `debug-tools.md` : commandes `input`. `docs/tests.md` : nouveaux tests.
- `decisions.md`, « Entrées » : schémas plutôt que liaisons par joueur ; joueur donné par la lecture ; simulation sans joueur = joueur 0.
- `later.md`, « Entrées : remappage et manettes » : liaisons sauvegardées **par schéma**, renvoi à `current.md` retiré.
- `limites.md`, « Entrées et manettes » : menus par joueur (les composants de GUI prennent le gestionnaire entier, à cause de la souris) ; `joining` toujours `null` sans fenêtre (aucun périphérique) ; deux claviers physiques non distingués (GLFW).
- `current.md` : supprimer l'objectif, adapter la scène de démo restante.
- Notes pour les jeux, marquées « (moteur, branche `feature/player-actions`) » : `docs/notes-moteur.md` de Dualz (section « Deux joueurs » : une action par intention, deux schémas, `player(n)` donné au contrôleur) et d'Historia (section « Manettes » : rien à changer dans ses lectures ; `Bindings` peut remplacer ses aides `key` et `any` de `HistoriaPlugin`).
- Boîtes `manques-moteur.md` des deux jeux : vides à l'écriture du plan, rien à en retirer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Remappage sauvegardé et écran des touches : `later.md`.
- Ensembles d'actions activables, durée d'appui, inactivité : `limites.md`.
- Menus par joueur : `limites.md` (à écrire).
- `input.value` et `input.axis` en Lua : non demandés.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.6, effort high (API durable, état par lecteur, cas de bord des fronts).
- Discussion A, étapes 5 à 7 : Sonnet 5.6, effort medium (extensions mécaniques, démo, docs).
- Discussion B : Opus 5.6, effort high (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/actions-par-joueur.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Aucune question restante : commencer.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/player-actions`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape de code seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur : `Inputs2D`, zone `players` (deux personnes sur un clavier, appuis simultanés, échange des côtés), deux vraies manettes, une manette débranchée puis rebranchée qui garde son joueur ; lancer Historia, commandes inchangées. La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/player-actions`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Étapes 1 à 7 faites, un commit par étape. Reste la discussion B (relecture, PR, fusion).

**Écarts et précisions**
- `KEYBOARD_MOUSE` est déclaré par `InputRegistry` lui-même, pas par `EnginePlugin` : une touche sans schéma se lit dans tout registre, tests compris.
- Un identifiant peut être à la fois un schéma et une action (deux espaces séparés).
- `InputPlayers` a un constructeur public (`InputPlayers(registre, manettes)`), exigé par la fabrique ; il refuse un registre non gelé, et `InputManager` refuse les joueurs d'un autre registre.
- `KeyboardManager` a un constructeur sans fenêtre, visible du package seulement : touches simulées, pour les tests à deux moitiés de clavier (`TestInputs.KeyboardManager`).
- `Gamepads2D` évaluait `AxisGamepadGyro` à la main avec l'`IInputManager` : elle lit `GamepadManager.getGyroDelta`.
- Une manette débranchée pendant un appui ne donne pas de relâchement à son joueur (déjà le cas des lectures par joueur de `GamepadManager`) ; écrit dans la Javadoc d'`IPlayerInputs`.
- `joining` ignore les actions simulées (elles sont d'un joueur) et les joysticks sans mapping.
- Bug relevé hors sujet, noté dans `limites.md` : `InputOr` rate deux appuis du même tick.
- `IInputManager.playerViews()` (les joueurs déjà demandés à `player(n)`) ajouté : `input state` montre aussi un joueur simulé qui n'a aucun périphérique.
- Kit : les schémas reviennent à leur premier joueur par une méthode à part, `resetPlayers()`, appelée avant chaque test à côté de `releaseInputs()` et `resetGameTime()` : `releaseInputs()` appelé au milieu d'un test ne défait pas un échange de côtés voulu. `player(n)` rend un `TestPlayer` (classe nouvelle du kit).
- Module `input` : la recopie de signature d'`EngineScriptModules.Described` perdait le caractère facultatif d'un argument ; corrigée (aucune autre fonction n'en avait).
- `Bindings.on` existe aussi pour un axe.
- Test de la commande dans `HeadlessInputsTest` (kit) plutôt qu'un `InputGenComTest` : elle lit les entrées d'un moteur démarré. Les manettes de `input players` ne sont vues que par le scénario.
- Zone `players` : touche d'échange R ; la scène rend les schémas à leur premier joueur quand elle se décharge.
- `manual/en/guides/gamepads.md` corrigé (une phrase disait le joueur dans la liaison) ; pas de page française.
- Notes des deux jeux écrites, non commitées dans leurs dépôts (ils avaient déjà des modifications en cours).

**Vérifié**
- Suite complète (`mvn -o -q test`, tests GL compris, 5 115 tests) et `manual.py build` : passent sur `fc2955c8`, dernier commit de code ; après lui, seulement des documents.
- `scenario.py` sur `84f82f78` (seuls un test du kit et des liens du manuel ont changé ensuite) : zone `players` (Espace tenu au joueur 0, puis au joueur 1 après R), `input players` avec deux manettes virtuelles, `input state` par joueur, `leakcheck Inputs2D` sans fuite, aucun problème au journal ; mise en page vue sur une capture ; `.luals/` régénéré.
- Pas lancé : `tools/coverage.py` (plancher non relevé), Historia sur ce moteur (pas de `tools/install.py`).

**À vérifier à la main**
- `Inputs2D`, zone `players` : deux personnes sur un clavier, appuis simultanés (un clavier peut bloquer certaines combinaisons), échange des côtés par R touche tenue.
- Deux vraies manettes : chacune dans la colonne de son joueur ; une manette débranchée puis rebranchée garde son joueur.
- Historia après la fusion et `python tools/install.py` : il compile et ses commandes sont inchangées.
