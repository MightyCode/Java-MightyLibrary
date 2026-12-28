# Choix du joueur : actions modifiables, conflits, enregistrement

**Statut : validé le 2026-12-28.** Objectif « Choix du joueur » de `docs/current.md` (point « Entrées : remappage et manettes »). La page « Controls » et le test d'acceptation sont les deux objectifs suivants, chacun avec son plan.

Une action déclarée modifiable a ses entrées changées à l'exécution dans toutes les fenêtres du jeu, enregistrées, retrouvées au lancement suivant et remises aux défauts. Le jeu décide des conflits (règle globale ou par action), des actions qui ne se gênent pas (ensembles), des entrées interdites et des entrées imposées.

## Pour démarrer
- Lire : `docs/architecture/entrees.md` (« Actions et axes », « Schémas », « Entrées d'une action », « Texte d'une entrée », « Bouton caché jusqu'à son relâchement »), `docs/architecture/options.md`, `docs/decisions.md` section « Entrées », points 7, 14 et 16 de `docs/bonnes-pratiques.md`, `docs/debug-tools.md` (commande `input`).
- Branche : `feature/remap-actions`, depuis `dev` (rien ne dépend de `feature/engine-logo`).
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- `inputs/inputType/ActionBindings` : entrées d'une liaison par groupe (`schemes()`, `entries(schéma | manette)`, `gamepads()`, `others()`), immuable. Pas d'objet pour nommer un groupe (une manette doit être branchée pour `entries(Gamepad)`, sinon `gamepads()`), pas de chemin inverse (listes → liaison).
- `Bindings.format`/`parse` (`BindingText`) : une entrée en texte et retour.
- `registry/InputsSection` : `action`, `axis`, `scheme`, `replace`, `extend`. Au gel, `Registrations.freeze` construit l'`InputRegistry` (défauts figés).
- `inputs/InputManager` (un par fenêtre, plus celui du moteur sans fenêtre) : `bindDefaults(boolean)` lit `registry.defaultActions` ; `init(…)` donne des liaisons par le code (utilisé par les seuls tests). `bindingsChanged()` refait `DeviceUses` et `textsVersion`. `hideHeld(InputAction)` cache ce qui tient une action jusqu'à son relâchement.
- `main/ContextManager` : `createWindowContext` et `createHeadlessInputs` appellent `IInputManagerFactory.create(clavier, souris, joueurs, registre)` puis `bindDefaults`.
- `options/` : `Option.of(identifiant, type, défaut)`, `OptionType<T>`, `EngineOptions` (créées par `Engine.setupCore` juste après le registre, donc avant les fenêtres), `OptionDraft.apply` (toutes les valeurs écrites avant le premier effet), effets appelés au début de `loadResources` puis à chaque changement, un fichier par espace de noms, seules les valeurs hors défaut écrites.
- **Manque** : aucune couche entre les défauts figés et les fenêtres ; aucune notion de conflit. Deux schémas se partagent un seul clavier physique (Dualz : `LEFT` et `RIGHT`) : une touche prise dans l'un agit aussi dans l'autre, donc comparer « dans le même groupe » ne suffit pas.
- Tests de la zone : `ActionBindingsTest`, `BindingTextTest`, `BindingsTest`, `DeviceUsesTest`, `InputTextTest`, `InputRegistryTest`, `HeldBackInputsTest`, `MenuActionsTest`, `EngineRegistryTest`, `EngineOptionsTest`, `OptionDraftTest`, kit `HeadlessInputsTest`, démo `Inputs2DTest`, `Duel2DTest`.
- Ailleurs : Unity garde le défaut et pose le choix par-dessus, sans rien dire des conflits dans sa page de remappage ; Unreal range par nom d'action et par case ; Rewired propose annuler, remplacer, ajouter ou échanger, des touches protégées, et des catégories qui disent quelles actions se gênent. Écueil de Rewired évité ici : une sauvegarde complète ne suit pas les nouveaux défauts.

## Décisions
### Déclaration
```java
registry.inputs()
    .action(JUMP, any(key(GLFW_KEY_SPACE), button(BUTTON_SOUTH)))
    .set(ON_FOOT, JUMP)                        // actions et axes
    .set(DRIVING, HORN)
    .remappable(JUMP, "Jump")                  // page « Controls »
    .remappable(HORN, "Horn", "Vehicle")       // autre page
    .remappable(MenuActions.PAUSE, "Pause")    // action d'un plugin précédent
    .impose(MOVE_LEFT, key(GLFW_KEY_LEFT))     // cette entrée reste, les autres se changent
    .onConflict(EConflictRule.SWAP)            // toutes les actions (défaut)
    .onConflict(EConflictRule.SHARE, MAP)      // celle-ci seulement
    .forbid(key(GLFW_KEY_F12))                 // pour toutes
    .forbid(JUMP, mouse(GLFW_MOUSE_BUTTON_1))  // pour une seule
    .allow(button(Gamepad.BUTTON_GUIDE));      // rendre une entrée interdite à toutes
```
- **Lignes à part de la liaison** : l'ensemble et la règle valent aussi pour une action fixe, l'ensemble pour un axe ; et une action du moteur s'ouvre sans être redéclarée. `replace` et `extend` d'une liaison gardent ces réglages.
- Clé non enregistrée : `IllegalStateException`. `remappable` d'une `EngineActions` (outils, debug, plein écran) : `IllegalArgumentException`. Le dernier plugin gagne (journal INFO), une règle par action l'emporte sur la globale.
- `scheme(clé, joueur, libellé)` : nom d'un schéma pour les messages et la future page (« Left side ») ; sans libellé, les mots de son identifiant.

### Quelles actions se gênent
- **Ensembles** (`ActionSet`, clé `espace:chemin` comme `InputScheme`, sans déclaration) : deux actions se gênent si elles ont un ensemble en commun, ou si l'une n'en a aucun. Une action peut en avoir plusieurs.
- Deux ensembles du moteur font exception. `ActionSet.MENUS` (toutes les `MenuActions` sauf `PAUSE`) ne gêne que les actions qu'on y met : Entrée reste permise pour sauter. `ActionSet.EVERYWHERE` (`PAUSE`, `EngineActions`) gêne tout le monde, menus compris.
- **Deux actions qui partagent une entrée dans leurs défauts peuvent toujours la partager** (`START` et `POWER` de Dualz, `BACK` et `PAUSE`), sans rien déclarer.
- **Tous les schémas sont comparés ensemble** (un seul clavier) ; les manettes à part.
- **Même entrée** = même texte, sans le seuil d'un axe. Une combinaison se compare entière : `Ctrl+S` ne gêne pas `S`.
- **Un axe réserve ses entrées** comme une action fixe (le regard sur le stick droit) : axes de manette d'`AxisGamepad`, touches d'un `AxisButtons` fait de liaisons. Un `AxisButtons` fait de clés d'actions ne réserve rien : il suit ses actions.
- Un ensemble ne s'active pas : il ne sert qu'aux conflits. Le nom est choisi pour que l'activation puisse s'y ajouter.

### Règle de conflit (`EConflictRule`)
La règle est celle de l'action **qui possède déjà** l'entrée demandée.
- **`SWAP`** (défaut) : elle reçoit l'entrée que l'autre quitte, à la même place. Si l'autre remplit une case vide (rien à donner), elle perd l'entrée s'il lui en reste une dans ce groupe, sinon le choix est refusé.
- **`SHARE`** : elle garde son entrée, les deux répondent.
- **`REFUSE`** : le choix est refusé.
- Une action fixe refuse, sauf si le jeu lui donne `SHARE` (la règle globale ne la concerne pas).
- Plusieurs possesseurs : un seul refus refuse tout, sinon chacun suit sa règle.
- Un échange ne crée jamais un autre conflit : si l'entrée rendue est interdite à celle qui la reçoit, ou gêne une troisième action, le choix est refusé. Pas de cascade.
- L'entrée choisie est déjà dans une autre case de la même action : les deux cases s'échangent.
- **Minimum** : une action garde au moins une entrée dans chaque groupe où ses défauts en ont une. Compté par groupe, pour que le joueur au clavier ne perde pas une action qui garde un bouton de manette.

### Entrées interdites
- Interdites à toutes les actions ou à une seule ; une combinaison qui en contient une l'est aussi. Le moteur interdit les touches Windows (`LEFT_SUPER`, `RIGHT_SUPER`) et `BUTTON_GUIDE`, prises par le système ou par Steam ; `allow` les rend.
- L'interdiction ne vaut que pour les choix : un défaut du jeu reste permis à son action (remise aux défauts comprise).

### Entrées imposées
Trois degrés : une action non `remappable` est imposée en entier ; `impose` garde une ou plusieurs entrées d'une action modifiable (les flèches déplacent toujours, Z Q S D se changent) ; le reste est au joueur.
- `impose(action, entrées…)` après `remappable` (sinon `IllegalStateException`). Chaque entrée est une de ses défauts, avec son schéma si elle en a un (`on(LEFT, key(…))`) ; vérifié au gel, sur les défauts laissés par le dernier plugin : absente, elle est ignorée avec un WARNING `config`.
- Jamais remplacée, retirée ni échangée. Pour une autre action, elle est prise comme celle d'une action fixe : refus `FIXED`, sauf `SHARE` donné à son action. La choisir pour sa propre action ne change rien (`UNCHANGED`).
- Elle compte dans le minimum du groupe : le joueur peut alors retirer toutes les autres (liste vide enregistrée).
- `entries` et les index ne donnent que les entrées modifiables, `imposed(action, groupe)` les autres (la page les montrera grisées). Dans la liaison, les imposées viennent après : `IInputs.text` nomme d'abord le choix du joueur.
- Au lancement : un choix du joueur sur une entrée devenue imposée ailleurs revient à ses défauts ; sur une entrée devenue imposée pour la même action, le doublon est retiré.

### Valeur et enregistrement
- **Une option par action** (`ControlType`, valeur immuable `ActionInputs` : groupe → liste d'entrées, pour les seuls groupes changés, sans les entrées imposées ; défaut vide). Un défaut changé par une version suivante s'applique donc aux groupes non changés. Un groupe revenu exactement à ses défauts sort de la valeur.
- Identifiant `<espace de l'action>:controls/<chemin>` ; portée joueur (des positions, valables sur tout clavier et tout modèle de manette). JSON : `{"dualz:left": ["key:SPACE"], "gamepads": ["button:SOUTH", "axis:LEFT_X:NEGATIVE"]}`.
- `remappable` déclare l'option lui-même, dans l'espace de l'action même si un autre plugin l'ouvre : ordre, pages et fichier marchent sans rien de plus. **Cachée des écrans** jusqu'à l'objectif « Page Controls », qui apporte son composant.
- Le seuil d'un axe appartient à l'action, pas à l'entrée : un axe choisi ou reçu prend le seuil du premier axe des défauts de l'action, sinon 0,5 (rail de Dualz à 0,35).
- `EngineOptions.set` ou la commande `option` écrivent la valeur sans règle de conflit : elle s'applique, `conflicts()` la signale.

### Au lancement (mise à jour du jeu, fichier modifié)
Avant la création des fenêtres, chaque choix enregistré est comparé aux autres actions ; un conflit nouveau suit la même règle, avec une ligne INFO, et le résultat est écrit.
- `SWAP` : le choix du joueur reste, l'autre action (à ses défauts) reçoit le premier défaut quitté par la première qui soit libre et permis ; aucun : les deux gardent l'entrée, WARNING, `conflicts()` la donne.
- `SHARE` : les deux la gardent. `REFUSE`, action fixe, ou entrée devenue interdite : le groupe revient à ses défauts.
- Conflit entre deux choix du joueur (fichier modifié à la main) : gardés, WARNING, dans `conflicts()`.
- Option d'une action qui n'est plus modifiable ou d'un mod retiré : clé inconnue, gardée dans le fichier (`options.md`).

### Remise aux défauts
- D'une action (`reset(action)`, `reset(action, groupe)`) : les mêmes règles qu'un choix. Tirer, qui avait reçu Espace, reprend F ; refus possible, avec sa raison.
- De tout (`resetAll()`) : tous les défauts d'un coup, sans règle.

### API du moteur : `engine.controls()` (`Controls`, `final`, package `inputs`)
- `actions()` (ordre d'enregistrement), `isRemappable`, `label`, `page`, `groups(action)`, `entries(action, groupe)`, `imposed(action, groupe)`, `isDefault(action[, groupe])`.
- `choose(action, groupe, index, entrée)` : `index` d'une entrée remplacée, ou la taille de la liste pour en ajouter une ; `remove(action, groupe, index)`, `reset`, `resetAll`. Rendent un `ControlChange`.
- `check(action, groupe, index, entrée)` : le même `ControlChange` sans rien changer (demander avant d'échanger).
- `conflicts()` : les entrées partagées sans y être autorisées. `option(action)` : l'option, pour la placer (`moveAfter`).
- `ControlChange` (immuable) : `isDone()`, `status()` (`EControlStatus` : `DONE`, `UNCHANGED`, `FORBIDDEN`, `FIXED`, `REFUSED`, `ONLY_INPUT`, `NO_SWAP`), `others()` (action, groupe, entrée reçue ou `null`), `message(IInputManager)` en anglais avec les étiquettes du joueur (« Space was Jump, which now has X »).
- `groups(action)` : les schémas de ses défauts (`KEYBOARD_MOUSE` si elle n'en a aucun), puis les manettes, même sans bouton par défaut : on peut en ajouter un.
- `InputGroup` (`final`) : `InputGroup.of(schéma)` ou `InputGroup.GAMEPADS`, `label()`, `accepts(entrée)`. Une entrée qui n'est pas du groupe : `IllegalArgumentException`.
- Une combinaison est acceptée par l'API ; la page n'en proposera pas. Les entrées `others()` d'une action (une `IAction` du jeu) restent toujours liées et ne se changent pas.
- Changements sur le thread principal ; lectures sans allocation tant que rien ne change. Marche sans fenêtre (tests des jeux).

### Application aux fenêtres
- `Controls` est donné à la fabrique (`IInputManagerFactory.create(…, Controls)`, changement cassant assumé) ; `bindDefaults` y lit la liaison du moment. Le constructeur d'`InputManager` sans `Controls` reste (défauts seuls).
- Un choix relie l'action dans chaque fenêtre où elle est liée par le registre, par `IInputManager.rebind(Collection<InputAction>)`. Une liaison donnée par `init` est celle du code : le choix ne la change pas.
- Ce qui tient une action reliée est caché jusqu'à son relâchement (`hideHeld`) et sa durée d'appui repart de 0 : choisir Espace pour sauter ne fait pas sauter à la fermeture du menu.

## Étapes
Une par commit. Les étapes 1 et 2 peuvent se fusionner seules (sans effet sur un jeu).

1. **Groupes d'entrées** : `InputGroup`, `ActionBindings.groups()` et `entries(InputGroup)`, et le chemin inverse (listes par groupe et `others` → liaison ; une liaison inchangée est rendue telle quelle). Classe commune « même entrée » sans seuil. Tests : `ActionBindingsTest` (aller et retour, moitiés, combinaisons, `others` gardées avec leur schéma), `InputGroupTest`.
2. **Déclaration** : `ActionSet`, `EConflictRule`, les méthodes d'`InputsSection`, libellé de schéma, données figées dans `InputRegistry` ; `ActionInputs`, `ControlType` et l'option créée par `remappable`. `EnginePlugin` : ensembles des `MenuActions` et `EngineActions`, entrées interdites, `SHARE` pour `RELOAD_TEXTURE`, et pour `TOGGLE_CONSOLE` et `DETACH_CONSOLE` quand le joueur n'a pas la console. Tests : `RemappableActionsTest` (ordre des plugins, action du moteur ouverte, refus, `replace` qui garde les réglages, entrée imposée absente des défauts), `ControlTypeTest` (JSON, texte invalide refusé avec sa partie, groupe inconnu).
3. **Règles** (`Controls`, logique pure, sans fenêtre) : `check`, `choose`, `remove`, `reset`, `resetAll`, `conflicts`, `ControlChange` et ses messages ; écriture par un `OptionDraft` (un échange = une seule application). Tests `ControlsTest`, un par règle : ensembles, `MENUS`, `EVERYWHERE`, défauts partagés, axes, deux schémas, trois règles, plusieurs possesseurs, case vide, minimum par groupe, interdites, imposées (prise refusée, partagée, minimum, ordre du texte), échange impossible, même action, seuil, remise. Plus un test de propriété : des milliers de choix au hasard (graine fixe) ne laissent jamais une action sans son minimum, un conflit non permis ni une entrée imposée absente.
4. **Fenêtres et lancement** : fabrique, `bindDefaults`, `rebind`, effet des options, résolution au lancement dans `Engine.setupCore` après les options. Tests : `ControlsRebindTest` (deux fenêtres, fenêtre ouverte après le choix, console détachée, `init` non touché, touche tenue cachée, `lastDevice` et `textsVersion`), `ControlsStartTest` (mise à jour : chaque règle, entrée interdite, entrée imposée, fichier modifié), kit `HeadlessInputsTest` (choix retrouvé par un second moteur).
5. **Commandes** : `input bind <ACTION> <GROUPE> <numéro> <entrée>`, `input unbind <ACTION> <GROUPE> <numéro>`, `input reset [ACTION]`, `input conflicts` (numéros à partir de 1 ; `GROUPE` : identifiant ou chemin d'un schéma, ou `gamepads`) ; `input bindings` montre `remappable`, `changed`, les entrées imposées et les ensembles. Niveau `DEV` comme `input`. Message lisible, statut et autres actions touchées dans `data`. Tests : ceux de `InputGenCom`.
6. **Démo** (ci-dessous) et ses tests.
7. **Vérification et docs** : suite complète, `scenario.py`, documents.

## Démo
- `Duel2D` : les actions du duel modifiables, dans un ensemble à elles, schémas nommés « Left side » et « Right side ». C'est le cas des deux moitiés de clavier.
- `Inputs2D` : une zone « controls » montre `JUMP`, `STRIKE`, `INTERACT` (modifiables), leurs entrées par groupe (la touche K d'`INTERACT` imposée) et le message du dernier changement ; elle suit les commandes `input bind`, en attendant la page.
- Les autres actions de la démo dans un ensemble commun ; `ESCAPE`, F1, Page Up et Page Down sans ensemble (touches réservées, `demo/CLAUDE.md`).
- Tests : `Inputs2DTest` (choix, échange, refus de F1 et de K), `Duel2DTest` (le joueur de gauche prend Entrée, chacun ne tire que pour lui).
- Pas d'exemple du manuel ici : le guide s'écrit à la fin du gros point, avec la page.

Vérification en jeu (étape 7) :
```bash
python tools/scenario.py "scene Inputs2D" wait-loaded "input bind JUMP keyboard_mouse 1 key:X" "input bindings JUMP" "input bindings STRIKE" "input key X" "input reset"
```

## Documents à mettre à jour à la fin
- `docs/architecture/entrees.md` : actions modifiables, ensembles, règles, entrées interdites et imposées, application aux fenêtres ; `options.md` : l'option d'une action (type, identifiant, cachée).
- `docs/debug-tools.md` : les commandes. `docs/tests.md` : les tests.
- `docs/decisions.md`, « Entrées » : règle de l'action qui possède l'entrée ; un clavier = tous ses schémas comparés ; ensembles déclarés à part ; même règle au lancement ; choix par groupe changé seulement.
- `docs/limites.md`, « Entrées et manettes » : la ligne « Ensembles d'actions activables » dit qu'`ActionSet` existe et ne sert qu'aux conflits ; retirer « `InputScheme` n'a que son identifiant » ; ajouter : axes non modifiables, règles contournées par `option` et `EngineOptions.set`, messages en anglais jusqu'aux langues.
- `docs/current.md` : retirer « Choix du joueur ». Dans « Page Controls », noter que la remise d'une page passe par `Controls` (`EngineOptions.resetPage` ne suit pas les règles), que les options y deviennent visibles, et que le guide du manuel vient avec elle.
- Jeux, marqué « (moteur, branche `feature/remap-actions`) », avec « demande de réinstaller le moteur » : `docs/notes-moteur.md` de Dualz (« Touches et aides » : déclarer les actions modifiables, nommer les schémas) et d'Historia (« Manettes » : actions modifiables, ensembles). Leurs `manques-moteur.md` sont vides : rien à y retirer.
- Pas de dépendance ni de ressource nouvelle : `licence.md` inchangé.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Écran, attente d'une entrée, annulation, cases : objectif « Page Controls » de `current.md`.
- Jeu d'acceptation et mesure avec des centaines d'actions : dernier objectif de `current.md`.
- Ensembles activables, liaison par lettre, images des boutons, sensibilité et inversion des axes : `limites.md`, « Entrées et manettes ».
- Choix enregistrés par joueur : écarté (un groupe se donne à un joueur, `decisions.md`).
- Textes traduits : `later.md`, « Thème, tailles automatiques et langues ».

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A, étapes 1 à 4** : Opus 5.6, effort `high` (API publique durable, règles qui se croisent, plusieurs fenêtres).
- **Discussion A, étapes 5 à 7** : Sonnet 5.6, effort `medium` (commandes, démo et docs sur un modèle établi).
- **Discussion B** : Opus 5.6, effort `high` (gros diff à relire au regard des règles).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/choix-des-touches.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/remap-actions`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) ; `manual.py build` seulement si le manuel ou un exemple a changé.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur : `Duel2D` à deux au clavier après `input bind` d'une touche de l'autre moitié ; `Inputs2D` avec une vraie manette (bouton choisi, étiquette du modèle) ; relance de la démo, choix retrouvés ; clavier AZERTY, lettres justes dans les messages. La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/remap-actions`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A)
Fait : les sept étapes, un commit chacune, sur `feature/remap-actions`.

**Écarts au plan, et raison**
- `ControlType.option(action)` (statique) en plus de `Controls.option(action)` : pendant l'enregistrement des plugins, `Controls` n'existe pas encore et `moveAfter` demande l'option.
- `scheme(clé, libellé)` sans premier joueur, `InputRegistry.sets(…)` et `InputRegistry.group(schéma)` publics : le libellé d'un schéma sans joueur, et la page à venir.
- `ControlUse` et `ControlConflict` : types de `others()` et de `conflicts()`, que le plan décrivait sans les nommer.
- Choisir pour une action une entrée qui lui est imposée dans un **autre** schéma : `FIXED`, pas `UNCHANGED` (elle n'est pas dans le groupe demandé).
- Un défaut choisi de nouveau garde son propre seuil ; les imposées ne passent après les autres que dans un groupe changé (sinon l'ordre du jeu reste).
- `Inputs2D`, zone `controls` : le dernier changement est composé par la scène (les nouvelles listes), pas par `ControlChange.message` : un choix fait par la commande ne rend son `ControlChange` qu'à elle (noté dans `current.md`, « Page Controls »).
- Démo : trois ensembles (`PLATFORMER`, `DUEL`, `SCENES`) au lieu de deux. Dans un ensemble commun avec la caméra 3D et le lancer, tous deux fixes sur Espace, l'échange `JUMP` ↔ `STRIKE` de l'exemple serait refusé. F7 n'a pas d'ensemble non plus : elle agit dans toutes les scènes.
- `InputRegistry.defaultActions` retiré (interne) : `bindDefaults` lit les actions déclarées et leur liaison du moment.

**Vérifié**
- Suite complète sur `24f26d3e4` : les 807 classes, 6 719 tests, aucun échec (26 sautés, prévus). Lancée en quatre parties en même temps, présence de chaque classe contrôlée dans les rapports. Ensuite, seules la place des zones `keyboard` et `controls` d'`Inputs2D` (`Inputs2DTest`, `DemoScenesTest`, `DemoZonesTest` relancés) et les docs ont changé.
- `scenario.py` de l'étape 7, plus `input conflicts` et le refus de F1 (« F1 is always Help ») : aucun problème au journal ni à l'arrêt. Zone `controls` vue sur une capture.
- `manual.py build` non lancé : ni manuel ni exemple changé. Couverture non mesurée : le plancher (92 %) se relève d'après le CI.

**À vérifier à la main**
- `Duel2D` à deux au clavier, après `input bind duel_fire duel_left_side 1 key:ENTER` dans la console : le joueur de gauche rejoint et tire avec Entrée, celui de droite avec Espace, l'aide (F1) nomme les nouvelles touches après un nouveau lancement de la scène. Puis `input reset`.
- `Inputs2D` avec une vraie manette : `input bind jump gamepads 1 button:EAST`, le bouton de droite saute (zone `actions`), `input bindings jump` le nomme comme il est imprimé.
- Fermer et relancer la démo après un choix : `input bindings jump` le montre encore (`changed`) ; finir par `input reset`.
- Clavier AZERTY : `input bind strike keyboard_mouse 1 key:Q` répond avec la lettre « A ».
