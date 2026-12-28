# Liaisons lisibles

**Statut : validé.** Premier objectif du point « Entrées : remappage et manettes » (`docs/current.md`). Les objectifs suivants (choix du joueur enregistrés, page « Controls », acceptation) ont chacun leur plan ; celui-ci leur donne le modèle, le texte des fichiers et les étiquettes.

## Pour démarrer
- Lire : `docs/current.md` (cadrage et critère de fin du point), `docs/architecture/entrees.md` (« Actions et axes », « Qui lit », « Schémas », « Joueurs », « Liaisons courtes », « Inactivité »), la section « Entrées et manettes » de `docs/limites.md`, les points 7, 14 et 16 de `docs/bonnes-pratiques.md`.
- Branche : `feature/readable-bindings`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.
- Le dossier de travail contient, non commités, les changements de docs de la planification (`current.md`, `later.md`, `limites.md`, `futur-discussion.md`, `decisions.md`) : ils vont dans le premier commit avec ce plan.

## Contexte : ce qui existe
Chemins relatifs à `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- **Liaison** : un arbre d'`IAction` (`inputs/inputType/`). Feuilles : `InputSimple` (touche, souris, bouton de manette), `InputGamepadButton`, `InputGamepadAxis` (axe, direction, seuil). Nœuds : `InputOr` et `InputAnd` (deux entrées, **sans accesseur**), `InputOnScheme` (`scheme()`, `input()`), `ActionInput` (`actionInput()`). `Bindings` (`any`, `all`, `key`, `mouse`, `button`, `stick`, `on`) les construit ; `any` emboîte des `InputOr`. Un jeu peut écrire sa propre `IAction`.
- **Défaut** : on peut lire l'état d'une liaison, pas l'énumérer, la nommer ni l'écrire. Une aide de touches est donc écrite à la main à côté de la liaison (Dualz `GamepadHelp`, démo `Duel2D`, `DemoHelp`) et devient fausse dès que la liaison change.
- **Noms existants** : `KeyboardManager.keyLabel(touche)` (lettre de la disposition par `glfwGetKeyName`, sinon `KeyNames.Of`, anglais) ; `Gamepad.buttonText`/`axisText` (selon le modèle, aussi en statique ; un stick n'y a pas de direction) ; identifiants de texte `Gamepad.buttonName`/`parseButton`, `axisName`/`parseAxis`. Les identifiants des touches (fin de `GLFW_KEY_…`) sont lus par réflexion dans `utils/enginecommand/internal/InputGenCom` (`parseKey`, `keyName`, `keyNames`), hors de l'API.
- **Rangée des chiffres** : `keyLabel(GLFW_KEY_1)` rend « & » en AZERTY ; la démo corrige (`DemoHelpText.KeyName`).
- **Qui lit** : `IInputs` (contrat commun), `InputReader` (logique), `EveryoneReader`, `PlayerInputs`, `DeviceReader`. `IInputDevice` = `InputScheme` ou `Gamepad`. Rien ne dit quel périphérique a servi en dernier ; `InputManager.updateIdleTime` lit l'activité brute à la fin d'`updateInputs`.
- **Registre** : `registry/InputsSection` (`action`, `replace`) ; `Entries.replace` écrit une ligne INFO.
- **Lua** : module `input` dans `main/internal/EngineScriptModules` (`held`, `pressed`, `released`, `heldTime`, `idleTime`, `resetIdleTime` ; signature `action`, `player` facultatif).
- **Tests de la zone** (`mightylib/src/test/java/…/inputs/`) : `BindingsTest`, `InputRegistryTest`, `KeyNamesTest`, `GamepadModelTest`, `PlayerInputsTest`, `HeldAndIdleTimeTest`, `ScriptInputModuleTest`, `TestInputs` (aide), `FakeGamepadSource`, `Allocations` (à la racine des tests) ; aucun test de la commande `input` (`InputGenComTest` à créer sur le modèle de `GamepadGenComTest`) ; kit `HeadlessInputsTest` ; démo `DemoHelpTest`, `Inputs2DTest`.

## Décisions
1. **Entrées par groupe** : une action a une liste ordonnée d'entrées pour chaque `InputScheme` (clavier et souris) et une pour les manettes. L'ordre est celui de la déclaration ; il se voit (décision 4).
2. **Une entrée** est une feuille du moteur ou une combinaison (`InputAnd`). Ce que le moteur ne sait pas décrire (`IAction` d'un jeu, combinaison qui mêle clavier et manette) est une entrée « autre » : elle marche, peut avoir une étiquette, ne s'écrit pas en texte et ne sera pas modifiable par le joueur.
3. **Étiquette selon le dernier périphérique utilisé**, à part pour chaque joueur. Touche, clic, bouton, stick ou gâchette poussés au-delà de la moitié : oui ; mouvement de souris, molette, capteurs, pavé tactile, action simulée : non. Le jeu peut aussi demander un périphérique précis.
4. **Une étiquette nomme la première entrée** du périphérique ; une seconde méthode les donne toutes. Aucune entrée pour ce périphérique : la première d'un autre périphérique du même lecteur (mieux vaut « Tab » que rien), `""` seulement sans aucune entrée nommée.
5. **Étiquette d'une `IAction` de jeu** : méthode facultative, `""` par défaut.
6. **Position gardée, lettre montrée** ; pas de liaison par lettre (`limites.md`).
7. **`extend`** ajoute une entrée à la fin de la liaison par défaut d'un plugin précédent.
8. **En Lua dès cet objectif** : `input.text(action, joueur)`.
9. **Noms en anglais** jusqu'au point « Thème, tailles automatiques et langues ».
10. **Rangée des chiffres nommée par son chiffre** par `keyLabel` lui-même : le chiffre est imprimé sur la touche dans toutes les dispositions, le signe est ce qu'elle tape sans Maj. `DemoHelpText.KeyName` disparaît.
11. **Pas d'événement de changement, une version** (`textsVersion`), comme `EngineOptions.version()` : le jeu refait ses textes quand elle change, sans rien allouer sinon.

## Étapes
Un commit par étape. Les étapes 1 à 3 peuvent être fusionnées seules.

### 1. Noms des touches et directions des sticks
- `inputs/KeyboardManager` : `static int parseKey(String)`, `static String keyName(int)`, `static List<String> keyNames()`, sur le modèle de `Gamepad.parseButton`. Table construite une fois dans `KeyNames` (package-private) à partir des constantes de GLFW, `LAST` et `UNKNOWN` exclus ; `InputGenCom` s'en sert et perd sa réflexion.
- `keyLabel` : `GLFW_KEY_0` à `GLFW_KEY_9` rendent leur chiffre. Retirer `DemoHelpText.KeyName` et ses appels (`DemoHelp.key`, `PhysicsCrates2D`), adapter `DemoHelpTest`.
- `inputs/Gamepad` : `axisText(type, axe, direction)` statique et `axisText(axe, direction)` : « Left stick up », « Left stick left », « Right stick down »… ; une gâchette garde son nom (« RT »). Direction : `InputGamepadAxis.POSITIVE`/`NEGATIVE`.
- Tests : `KeyNamesTest` (aller et retour de chaque nom, nombre accepté, `LAST`, `UNKNOWN` et nom inconnu refusés), `GamepadModelTest` (quatre directions de chaque stick, y vers le bas, gâchettes par modèle).

### 2. Entrées d'une action et texte d'une entrée
- `InputOr` et `InputAnd` : accesseurs publics `first()` et `second()`.
- `inputs/inputType/ActionBindings` (`final`, immuable), fabrique `Of(IAction)` : aplatit `ActionInput`, `InputOr` et `InputOnScheme` ; le schéma courant est `InputScheme.KEYBOARD_MOUSE` au départ, celui d'`on` à l'intérieur ; une feuille de manette va aux manettes même sous un schéma. Méthodes : `schemes()` (dans l'ordre où ils apparaissent), `entries(IInputDevice)` (liste d'un schéma ; toute `Gamepad` rend celle des manettes), `gamepads()`, `others()`. Listes non modifiables, jamais `null`.
- `IInputManager.bindings(InputAction)` : les entrées liées dans cette fenêtre, vides si l'action n'est pas liée, `IllegalStateException` si elle n'est pas déclarée. Construites avec la liaison (`bindDefaults`, `init`), pas à chaque appel.
- `Bindings.format(IAction)` et `Bindings.parse(String)`, l'un l'inverse de l'autre pour une entrée :
  - `key:LEFT_SHIFT`, `mouse:LEFT` (`LEFT`, `RIGHT`, `MIDDLE`, `4` à `8`), `button:SOUTH`, `axis:LEFT_X:NEGATIVE`, avec le seuil en plus s'il n'est pas celui par défaut (`axis:LEFT_X:NEGATIVE:0.35`) ;
  - combinaison : `key:LEFT_CONTROL+key:S` ; choix dans une combinaison : `(key:LEFT_SHIFT|key:RIGHT_SHIFT)+key:TAB` (forme de `MenuActions.PREVIOUS` et d'`EngineActions.TOGGLE_FULLSCREEN`).
  - `format` refuse une entrée « autre », un schéma et un `any` seul (`IllegalArgumentException` qui dit quoi) ; `parse` refuse un texte mal formé en nommant la partie fautive. Lecture insensible à la casse, écriture en majuscules. Même texte = même entrée : `InputSimple(…, Controller)` et `InputGamepadButton` s'écrivent pareil. Ce format ira dans le fichier du joueur : il ne contient jamais un numéro quand un nom existe.
- Tests : `ActionBindingsTest` (liaisons de Dualz et de la démo : moitiés de clavier et manette mêlées, `any` emboîtés, `on` autour d'un `any` qui contient un bouton, combinaison, combinaison clavier et manette dans `others`, `IAction` de jeu, ordre gardé, action non liée), `BindingsTest` ou `BindingTextTest` (aller et retour de chaque forme, seuil, casse, chaque erreur ; toute entrée par défaut d'`EnginePlugin` aller et retour).

### 3. `extend` et commande `input bindings`
- `InputsSection.extend(InputAction, IAction)` : `InputOr(liaison existante, ajout)`, ou l'ajout seul si l'action n'a pas de liaison ; action inconnue ou axe : mêmes exceptions que `replace`. Un `replace` d'un plugin suivant enlève l'ajout (ordre des plugins, dit dans la Javadoc). L'ajout ne change pas à qui est l'action : `Entries.update` plutôt que `replace`.
- Commande `input bindings [ACTION]` (niveau de la commande `input`) : une ligne par action (identifiant, puis les entrées de chaque groupe avec leur texte) ; `data` : `actions` → `id`, `schemes` (identifiant → liste de `input` et `label`), `gamepads`, `others` (étiquette seulement). Syntaxe, complétion et description déclarées comme les autres branches d'`InputGenCom`.
- L'étiquette d'une entrée est ajoutée à l'étape 4 : ici, `input` seulement.
- Tests : `InputRegistryTest` ou `EngineRegistryTest` (ajout à la fin, action sans liaison, deux plugins, axe et action inconnue refusés, `replace` suivant), `InputGenComTest` (texte et `data`, action inconnue ou ambiguë).

### 4. Dernier périphérique et étiquettes
- `inputs/IInputNames` : ce qui nomme une entrée pour le joueur : `key(int)`, `mouseButton(int)`, `button(int)`, `axis(int axe, int direction)`. Implémentation du moteur package-private : touches par `keyLabel` (sans clavier : `KeyNames.Of`), « Left click », « Right click », « Middle click », « Mouse 4 », manette d'après le modèle de la manette nommée (`UNKNOWN` sans manette).
- `IAction.text(IInputNames)`, par défaut `""`. `InputSimple`, `InputGamepadButton`, `InputGamepadAxis` : leur nom ; `InputAnd` : « Left Shift + Tab » (`""` si une partie n'en a pas) ; `InputOr` : la première entrée nommée ; `InputOnScheme`, `ActionInput` : celle de leur entrée.
- `inputs/DeviceUses` (package-private, un par `InputManager`) : numéro d'ordre du dernier usage de chaque schéma et de chaque emplacement de manette, mis à jour à la fin d'`updateInputs` à partir des appuis bruts (focus et écrans ignorés, touches simulées comprises, rien si le gestionnaire est bloqué).
  - Touche ou clic : les schémas dont une entrée l'utilise ; `KEYBOARD_MOUSE` seulement si aucun autre schéma ne l'utilise. Une touche qu'aucune liaison n'utilise ne compte que pour la lecture sans joueur (`KEYBOARD_MOUSE`). Pourquoi : dans Dualz, l'Entrée du joueur 2 est aussi une touche de menu, au joueur 0 ; elle ne doit pas changer les aides du joueur 1 qui tient une manette.
  - La table touche → schémas est refaite avec les liaisons, combinaisons comprises ; les entrées « autres » n'y sont pas (dit dans la Javadoc d'`IAction.text`).
  - Manette : appui d'un bouton, ou axe qui passe 0,5 (`InputGamepadAxis.DEFAULT_THRESHOLD`) à ce tick : un stick qui dérive au repos ne prend pas la main. Usage oublié à la déconnexion. Au même tick, clavier avant manette.
  - Aucune allocation par tick.
- `IInputs` (donc le gestionnaire et chaque joueur) :
  - `IInputDevice lastDevice()` : le plus récent parmi les périphériques que le lecteur a **maintenant** ; sans aucun usage, son premier schéma, sinon sa manette ; `null` sans rien. Une attribution (`players().assign`) ou une manette débranchée compte donc tout de suite ;
  - `String text(InputAction)`, `String text(InputAction, IInputDevice)`, `List<String> texts(InputAction)` (celles du dernier périphérique) ; règle de repli de la décision 4 pour `text(InputAction)` seulement : avec un périphérique donné, `""` s'il n'a pas d'entrée ;
  - `int textsVersion()` : change quand `lastDevice()` ou les liaisons changent.
  - Repli, dans l'ordre : dernier périphérique, autres schémas du lecteur, sa manette, entrées « autres ».
  - Lisibles sous un focus ou sous un écran (une aide n'est pas une entrée). Thread principal (`glfwGetKeyName`). `DeviceReader` : son périphérique.
- `input bindings` montre aussi l'étiquette ; `input state` ajoute `lastDevice` à la lecture commune et à chaque joueur.
- Tests : `DeviceUsesTest` (touche d'un schéma partagée avec le menu, touche sans liaison, stick au repos puis poussé, mouvement de souris, molette, action simulée, déconnexion, attribution, usage sous focus, même tick, aucune allocation par `Allocations`), `InputTextTest` (première entrée, toutes, repli, périphérique sans entrée, `IAction` de jeu avec et sans texte, modèle de manette, combinaison, sans fenêtre, version qui ne bouge que sur un vrai changement).

### 5. Lua, démo et exemple du manuel
- Lua : `input.text(action, joueur)` et `input.textsVersion(joueur)` dans `EngineScriptModules`, avec leurs descriptions ; `ScriptInputModuleTest`. La page `reference/lua-api.md` et `.luals/` sont générées, non suivies par git.
- Démo et exemple : voir « Démo ».

### 6. Documents, vérifications, bilan
Voir « Documents à mettre à jour à la fin » et « Déroulé ».

## Démo
- `Inputs2D`, zone `players` : pour chaque joueur, dernier périphérique et étiquette de l'action suivie. Pas de nouvelle scène.
- `Duel2D` : `describe` et `keysOf` nomment le tir et les déplacements par `text(ActionId.DUEL_…, périphérique)` au lieu de `BUTTON_SOUTH` et de touches écrites à la main.
- `DemoHelp` : `camera3DKeys` et la ligne de la caméra 2D prennent les étiquettes des actions, pas des constantes de touches.
- Manuel, `manual/examples` : `GamepadFeedback.jumpPrompt` nomme l'action (`inputs.text(JUMP)`), avec `GamepadFeedbackTest` (Xbox, Switch, PS5) ; adapter la page `gamepads.md` qui l'inclut et citer `input.text` dans `entity-scripts.md`. Le guide complet du remappage vient avec le dernier objectif du point (`docs/manuel.md`).
- Vérification en jeu (prévenir l'utilisateur) : `python tools/scenario.py "scene Duel2D" wait-loaded "gamepad connect --type ps5" "?input bindings" "?input state"` (manette virtuelle).

## Documents à mettre à jour à la fin
- `docs/architecture/entrees.md` : entrées d'une action (`ActionBindings`), texte d'une entrée, dernier périphérique, étiquettes, `extend` ; puce des noms des manettes (`axisText` avec direction).
- `docs/architecture/scripts.md` (fonctions du module `input`), `docs/debug-tools.md` (`input bindings`, `lastDevice`), `docs/tests.md` (nouveaux tests), `docs/decisions.md` (section « Entrées » : liste par groupe plutôt que numéro de liaison comme Unity, qui casse si le jeu réordonne ses défauts ; étiquette selon le dernier périphérique et une touche comptée pour le schéma qui l'utilise).
- `docs/limites.md`, « Entrées et manettes » : disposition du clavier changée pendant le jeu (GLFW ne le signale pas : les textes se relisent au prochain changement de `textsVersion`) ; touches lues par une `IAction` de jeu, inconnues du dernier périphérique ; axes sans étiquette (seules les actions en ont). Y retoucher la ligne de l'écran d'arrivée : le nom d'un schéma peut se composer des étiquettes de ses actions.
- `docs/current.md` : supprimer la puce « Liaisons lisibles » et réduire le paragraphe de cadrage (une liaison s'énumère, se montre et s'écrit).
- Jeux, dans leur `docs/notes-moteur.md`, marqué « (moteur, branche `feature/readable-bindings`) » et « demande de réinstaller le moteur » :
  - Dualz : `extend(MenuActions.UP, key(GLFW_KEY_W))` et `DOWN` avec S au lieu des `replace` ; `GamepadHelp` et l'aide des touches par `player(n).text(…)`, qui répond aussi à la question 4 de `04-questions-ouvertes.md` ;
  - Historia (« Manettes », « Scripts Lua ») : invites et icône de F par `inputs.text(INTERACT)`, `input.text("historia:…")` dans les panneaux.
- `CLAUDE.md` : rien. Supprimer ce plan (discussion B).

## Hors périmètre
- Choix du joueur, fichier, échange, refus, page « Controls », acceptation : objectifs suivants de `docs/current.md`.
- Images des boutons, ensembles d'actions, sensibilité et inversion des axes, liaison par lettre : `docs/limites.md`, « Entrées et manettes ».
- Noms traduits : `docs/later.md`, « Thème, tailles automatiques et langues ».

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.6, effort `high` (modèle durable, format de fichier, règle du dernier périphérique à plusieurs joueurs). Étapes 5 et 6 : Sonnet 5.6, effort `medium` (branchements et docs).
- Discussion B : Opus 5.6, effort `medium` (relire une API publique au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/liaisons-lisibles.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Aucune question ne reste.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier, avec les changements de docs listés dans « Pour démarrer ».
- Branche de sujet depuis `dev` : `feature/readable-bindings`. Premier commit : ce plan tel quel et ces changements de docs.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur : `Duel2D` (une manette et le clavier : chaque joueur voit ses touches, elles changent quand il change de périphérique), `Inputs2D` zone `players` (stick au repos : rien ne bascule ; souris déplacée : non plus), l'aide F1 d'une scène 2D et d'une scène 3D en AZERTY. La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/readable-bindings`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** : les six étapes, un commit chacune (branche `feature/readable-bindings`). Notes écrites dans `docs/notes-moteur.md` de Dualz et d'Historia, non commitées dans leurs dépôts.

**Écarts au plan et raisons**
- Noms des touches écrits à la main dans `KeyNames`, pas lus par réflexion : lire les constantes de la classe `GLFW` chargerait sa bibliothèque native sans fenêtre. `KeyNamesTest` compare la table à toutes les constantes.
- `format` et `parse` refusent aussi une combinaison de deux groupes (touche + bouton de manette) : `ActionBindings` la range dans les autres, un fichier ne saurait pas à quel groupe la rendre.
- Une entrée d'un groupe ne répète pas le schéma posé à l'intérieur de sa combinaison ; une entrée « autre » garde le sien, sans lequel elle ne se lirait plus pareil.
- `DeviceUses` garde le tick du dernier usage, pas un compteur ; au même tick, le clavier l'emporte sur la manette.
- `textsVersion` change aussi quand les autres schémas du lecteur, sa manette ou son modèle changent : le texte de repli en dépend.
- Un bouton de manette a un nom même sans manette (modèle inconnu), en repli ; `keyLabel` sans fenêtre rend le nom fixe.
- `input state` : `players` donne par joueur un objet `{actions, lastDevice}` au lieu d'un tableau.
- La page française `entity-scripts.md` du manuel n'est pas touchée : elle est déjà en retard sur l'anglaise.
- Étapes 5 et 6 faites sur Opus 5.6, dans la même discussion que les premières.

**Vérifié** (dernier état du code : `4da76fd2`, les commits suivants ne changent que des documents)
- Suite complète : 6 600 tests, 0 échec, 26 ignorés (cas déjà écartés). `python tools/manual.py build` et les 249 tests de `tools/tests` passent.
- En jeu (`scenario.py`, manette virtuelle PS5), 0 erreur, 0 avertissement : `Duel2D` et `Inputs2D` ; `input bindings` rend « Space », « Enter », « Cross », « Left Shift + Tab » ; un bouton de la manette puis Espace donnent chacun leur dernier périphérique à leur joueur, sans changer l'autre. Captures regardées : noms de `Duel2D` affichés (« Z Q S D, Space » en AZERTY), zone `players` d'`Inputs2D` sans débordement.
- Couverture non mesurée : plancher laissé à 92 (92,36 au dernier relevé), le CI le vérifie.

**À vérifier à la main**
- `Duel2D`, avec une vraie manette et le clavier : chaque joueur voit ses touches, et elles changent quand il change de périphérique.
- `Inputs2D`, zone `players` : manette posée, sticks au repos, « last used » ne bascule pas ; souris déplacée sans clic : non plus.
- Aide F1 d'une scène 2D et d'une scène 3D, en AZERTY : les touches de la caméra sont « Z Q S D ».
