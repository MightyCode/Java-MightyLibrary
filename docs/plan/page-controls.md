# Page « Controls » : le joueur change ses touches et ses boutons

**Statut : validé** quand l'utilisateur lance la discussion A (les deux lots de décisions sont pris). Premier objectif de `docs/current.md`.

Règle donnée par l'utilisateur : **rester généraliste pour n'importe quel jeu**. Rien de propre à Historia, à Dualz ou à la démo dans la bibliothèque ; ce que la page du moteur fait, un jeu peut le refaire par la même API publique.

## Pour démarrer
- Lire : `docs/current.md` ; `docs/architecture/entrees.md` (« Entrées d'une action », « Actions modifiables », « Choix du joueur », « Étiquette d'une action », « Bouton caché jusqu'à son relâchement ») ; `docs/architecture/options.md` (« Option d'une action », « Composants ») ; `docs/architecture/ecrans.md` (`OptionsScreen`) ; `docs/architecture/gui.md` (accroches de `GUI`, `GUIGroup`, `ScrollArea`).
- Branche : `feature/controls-page`, depuis `dev` (qui contient `feature/remap-actions`, fusionnée le 2026-12-28).
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py`, en prévenant l'utilisateur.

## Contexte : ce qui existe
- `inputs/Controls` : `actions`, `groups`, `entries`, `imposed`, `isDefault`, `choose`, `check`, `remove`, `reset`, `resetAll`, `conflicts` ; chaque choix rend un `ControlChange` (`message(IInputManager)`). Les règles sont faites : la page n'en ajoute aucune.
- `scenes/screen/OptionsScreen` : une `Row<T>` privée par option, un seul élément par ligne (`IOptionWidget.element`), voisins verticaux imposés par `linkRows`, Gauche et Droite bloquées, « Defaults » par `OptionDraft.chooseDefaults`.
- Les options des actions (`ControlType`, page `InputsSection.CONTROLS_PAGE` ou celle donnée à `remappable`) sont cachées des écrans ; une page dont toutes les options sont cachées n'a pas d'onglet (`findPages`).
- `inputs/InputManager.hideHeld` / `hideHolders` (interne) : ce qui tient une action se lit relâché jusqu'à son relâchement ; `HeldScan` note les entrées tenues. `rebind` s'en sert déjà pour l'action reliée. `InputFocus` : un propriétaire prend les entrées, la scène ne lit plus rien.
- `PAUSE` = Échap et `BUTTON_START`, fixe et dans `ActionSet.EVERYWHERE` : les règles refusent donc ces deux entrées à toute action, tant qu'un jeu ne rend pas `PAUSE` modifiable.
- Manque : `texts(action, périphérique)` ; `text(action, périphérique)` ne donne que la première entrée.
- Tests : `ControlsTest`, `ControlsRebindTest`, `ControlsStartTest`, `RemappableActionsTest`, `HeldBackInputsTest`, `InputFocusTest`, `OptionsScreenGLTest`, `OptionWidgetsGLTest`.
- Ailleurs : Unity (`RebindingOperation` : touche d'annulation, délai, seuil d'axe ; écueils relevés sur son forum : annulation limitée au périphérique attendu, bouton de validation qui relance l'écoute) ; Rewired (`ControlMapper` : colonnes par périphérique, nombre de cases réglable, délai, échange, action d'annulation non modifiable) ; Xbox XAG 107 (page entièrement accessible, pas de combinaison ni de maintien exigés).

## Décisions
Les noms marqués (p) sont provisoires : à garder s'ils vont, sinon à changer sans demander.

**La page**
1. **Un groupe à la fois**, choisi par un sélecteur en haut des actions, ouvert sur le groupe du dernier périphérique utilisé par ceux que l'écran lit, puis laissé au choix du joueur. Pourquoi : trois groupes de deux cases ne tiennent pas dans 480 ou 640 pixels. Sélecteur absent s'il n'y a qu'un groupe.
2. **Un groupe n'est montré que si une action de la page y a une entrée par défaut** (ou en a une en ce moment). Automatique : un jeu sans manette n'a pas de groupe « Gamepads » vide (`Controls.groups` le rend toujours). Une ligne n'est montrée que si l'action a ce groupe.
3. **Cases** : deux par défaut, `registry.inputs().slots(n)` (p) le change, lu par `Controls.slots()` ; davantage si une action montrée dans ce groupe a plus d'entrées. Aucune entrée n'est jamais cachée. Une entrée imposée est montrée estompée, non choisissable. `Controls.choose` n'est pas borné par ce nombre : c'est un réglage d'écran.
4. **Conflit** : échange immédiat et `ControlChange.message` montré à la place de la description, sans question. `Controls.check` reste pour un jeu qui veut demander. Une entrée partagée sans y être autorisée (`Controls.conflicts`) est dite dans la description de la ligne.
5. **Vider une case** : nouvelle action de menu `MenuActions.CLEAR` (p) (Suppr, Retour arrière, `BUTTON_WEST`), dans `ActionSet.MENUS`, rappelée dans la description. Retour arrière en plus : un portable Mac n'a pas de Suppr. Vider la première case fait avancer la seconde.
6. **« Defaults »** remet toute la page, tous groupes compris, options ordinaires avec. Pas de bouton de remise par ligne : `Controls.reset(action)` suffit à un jeu qui le veut.
7. **Sans manette branchée**, le groupe des manettes reste visible ; choisir une case dit « No gamepad connected » au lieu d'attendre. N'importe quelle manette branchée répond.

**Ce qui est général**
8. **Bloc par type d'option** (`IOptionBlock`, `IOptionRow`, `IOptionBlockFactory` (p) ; `registry.options().block(classe du type, fabrique)`, `replaceBlock`) : dans toute page, les options d'un type qui a un bloc sont confiées ensemble à ce bloc, qui en fait des lignes, à la place de la première d'entre elles. Pourquoi pas une page remplaçable : `remappable(action, libellé, page)` met déjà des actions sur plusieurs pages, et la vibration doit rester à côté sans rien faire de spécial. Un composant (`widget`) vaut pour une option, un bloc pour toutes celles d'un type. Un écran d'options écrit par un jeu obtient le bloc par `OptionWidgetLook` comme il obtient un composant.
9. **Intertitres pour toutes les options** : `Option.heading(texte)`, et `registry.inputs().heading(texte, actions…)` pour les actions modifiables. Les options d'un même intertitre se suivent, à la place de la première ; celles qui n'en ont pas viennent en tête de page. L'ordre est donné par `EngineOptions.page(nom)`, donc suivi par tout écran.
10. **Écoute de la prochaine entrée d'un groupe, publique** (`InputPicker` (p)) :
    - une seule entrée, prise dès l'appui (Maj seule est possible) ; une combinaison par défaut est montrée et ne se remplace que par une entrée simple, `Controls.choose` accepte toujours une combinaison ;
    - ce qui est tenu au départ ne compte pas avant d'avoir été relâché (et n'empêche pas de prendre autre chose : une touche coincée ou un stick qui dérive ne bloque rien) ; un axe compte au-delà de la moitié ;
    - pendant l'écoute, menus, console et jeu ne lisent rien (`InputFocus`, comme `TextField`) ; l'entrée prise ou qui a annulé reste cachée jusqu'à son relâchement, que le choix soit accepté ou refusé ;
    - annulée par `PAUSE` (Échap ou Start) quel que soit le périphérique attendu, sauf si `PAUSE` est modifiable, et par un délai de 5 s montré ; délai et action d'annulation réglables ; annulée aussi si la dernière manette se débranche, si la fenêtre perd le focus ou si l'écran se ferme.
11. **Tous les textes et l'aspect se changent** : textes de la page par des setters sur le bloc du moteur (remplacé par `replaceBlock` avec un bloc réglé), styles de l'écran (`OptionWidgetLook`). Rien ne nomme une touche en dur : les rappels passent par `IInputs.text(action, périphérique)`.
12. **`OptionsScreen` s'ouvre sur une page donnée** (`setFirstPage(nom)` (p)) : un jeu ouvre ses touches depuis son menu de pause.
13. **Options des actions visibles** : `ControlType.option(action)` n'est plus cachée ; `registry.options().hide` la cache comme une autre. Un écran de jeu qui n'utilise pas les blocs montre le texte en lecture seule d'un type sans composant.
14. Le test d'acceptation (petit jeu de gestion ou de stratégie de la démo, plusieurs pages, second plugin, centaines d'actions) est **un autre plan**.

## Étapes
Un commit par étape. Les étapes 1 à 5 se fusionnent seules ; 6 dépend de toutes. Bibliothèque : `mightylib/src/main/java/io/github/mightycode/mightylib/`.

1. **Noms des entrées et remise de plusieurs actions** (`inputs/IInputs`, `InputReader`, `IInputManager`, `Controls`, `ControlBoard`, `ControlChange`, `registry/InputsSection`, `inputs/internal/ControlRules`).
   - `IInputs.texts(action, périphérique)` : toutes les entrées, mêmes règles que `text(action, périphérique)`.
   - Un moyen public de nommer une entrée d'un groupe comme `ControlChange.message` le fait (aujourd'hui `InputsAccess.names()`, interne) : `IInputManager.names()` rend l'`IInputNames` à donner à `IAction.text`.
   - `Controls.reset(Collection<InputAction>)` : les défauts de toutes à la fois, dans une seule écriture ; les actions du dehors suivent leur règle de conflit, celles qui empêchent quelque chose sont dans `others()`. Reprendre `ControlBoard.move` action par action sur le même tableau, jusqu'à ce que plus rien ne change (une remise refusée peut devenir possible après une autre).
   - `slots(n)` et `Controls.slots()`.
   - Tests (sans GL) : `InputTextTest`, `ControlsTest` : deux actions échangées, cycle de trois, action du dehors qui a pris un défaut (`SWAP`, `REFUSE`, `SHARE`), ensemble complet = même état que `resetAll`, aucune nouvelle entrée dans `conflicts()`, un seul effet par option.
2. **`InputPicker`** (`inputs/`), sur l'interface `IInputManager` et ce qui cache une entrée (`HeldBack`, `HeldGamepads`, étendus d'une action à une entrée). Créé par l'appelant, avancé par lui à chaque tick (`update(secondes)`), résultat lu (`entry()`, `timeLeft()`, état) ; fermer l'écran rend le focus (propriétaires de la couche, `setTopLayer`).
   - Tests (sans GL, `FakeGamepadSource`, `TestInputs`, `FakeMouse`) : chaque puce de la décision 10 ; entrée tenue au départ ; stick qui dérive ; gâchette ; souris pour un schéma ; touche sans nom ignorée ; mauvais périphérique ignoré ; Échap pendant l'attente d'un bouton ; `PAUSE` modifiable ; entrée prise non relue par `MenuActions.VALIDATE`, `BACK` ni par la console tant qu'elle est tenue ; touches simulées (`input key`) prises comme les vraies.
3. **`MenuActions.CLEAR`** (`inputs/MenuActions`, `main/EnginePlugin`) : liaison, ensemble `MENUS`, aide, liste des actions du moteur dans la doc. Vérifier que la console et `TextField` gardent Suppr et Retour arrière (ils ont le focus). Test : celui des actions de menu.
4. **Lignes et blocs dans `OptionsScreen`**, sans changer ce qu'il montre aujourd'hui (`scenes/screen/`, `registry/OptionsSection`, `Registrations`).
   - `IOptionRow` : éléments de gauche à droite (aucun pour un intertitre), hauteur, placement, dessin, description de l'élément choisi, libération. `Row<T>` devient la ligne d'une option ordinaire.
   - `IOptionBlock` : ses lignes du moment, valeurs à remontrer, travail de chaque tick (dit quand les lignes ont changé), remise aux défauts, libération.
   - `linkRows` généralisé : Haut et Bas gardent la colonne la plus proche, Gauche et Droite restent dans la ligne ; la sélection survit à des lignes refaites (même action, même colonne). La zone de description garde deux lignes au moins quand la page a un bloc.
   - « Defaults » : `OptionDraft.chooseDefaults` pour les options ordinaires, le bloc pour les siennes. Les choix du bloc du moteur passent par `Controls`, jamais par le brouillon.
   - `setFirstPage`.
   - Tests (kit, GL) : `OptionsScreenGLTest` inchangé et vert, plus un bloc de test à lignes de deux éléments pour un type du test (navigation, défilement, page changée, défauts, `replaceBlock`).
5. **Intertitres** (`options/Option`, `EngineOptions.page`, `InputsSection.heading`, `OptionsScreen`). Tests : `OptionTest`, `EngineOptionsTest` (regroupement, ordre avec `moveAfter`, intertitre donné par un second plugin) ; `OptionsScreenGLTest` (intertitre dessiné, sauté par la navigation, visible quand on remonte à la première ligne).
6. **Bloc des touches** (`scenes/screen/`, enregistré par `EnginePlugin` pour `ControlType`) : sélecteur de groupe, intertitres, une ligne par action, cases, écoute, `CLEAR`, messages, conflits, `texts` refaits quand `textsVersion()` ou `EngineOptions.version()` bouge. Écrit **seulement avec l'API publique** (hors du package `internal` ou vérifié par un test qui le recopie : un jeu doit pouvoir l'écrire). Options des actions visibles.
   - Tests (kit, GL, `ControlsBlockGLTest`) : tout au clavier seul ; tout à la manette virtuelle seule ; à la souris ; échange et message ; refus ; vider ; case ajoutée ; entrée imposée ; combinaison remplacée ; annulation des trois façons ; groupes cachés ; deux pages de touches ; défauts de la page ; schémas de deux joueurs ; valeurs relues par un second moteur sur le même dossier ; jeu qui change `slots`, les textes et le style.
   - **Coût** : banc de l'ouverture d'une page de 500 actions, modèle des bancs de `docs/tests.md`. Au-dessus de 100 ms sur la machine de l'utilisateur : ne créer les textes et les cases qu'au moment où leur ligne devient visible. Mesure notée dans le bilan.
7. **Démo** : voir plus bas. **Manuel** : guide anglais `manual/en/guides/player-controls.md` (actions modifiables, ensembles, règles de conflit, entrées imposées et interdites, page, intertitres, écoute dans sa propre page, texte d'aide du jeu), exemple testé `manual/examples` ; `player-options.md` et `gui-navigation.md` complétés (blocs, intertitres, `CLEAR`). Le français suit en lot, avant une version (`docs/manuel.md`).
8. **Docs, bilan, suite complète**, `scenario.py`, `manual.py build`.

Vérification en jeu (étape 8, prévenir l'utilisateur) : un seul `scenario.py` qui ouvre les options sur « Controls » depuis `Inputs2D`, choisit une touche par `input key`, l'échange avec une autre, vide une case, remet les défauts, lit `?input bindings` entre chaque, puis `leakcheck Inputs2D`.

## Démo
Pas de nouvelle scène. Zone `controls` d'`Inputs2D` : un bouton ouvre `OptionsScreen` sur « Controls ». `DemoPlugin` : intertitres « Platformer » et « Duel » (les deux moitiés du clavier y donnent trois groupes). `GreenhouseOptionsScreen`, écran d'options écrit par un jeu qui liste toutes les pages, doit montrer le bloc par l'API publique : c'est la preuve que les blocs ne dépendent pas d'`OptionsScreen`. Lire `demo/CLAUDE.md` avant.

## Documents à mettre à jour à la fin
- `docs/architecture/options.md` (blocs, intertitres, option d'une action visible), `ecrans.md` (`OptionsScreen` : lignes, blocs, première page), `entrees.md` (`InputPicker`, `texts`, `names`, `slots`, remise de plusieurs actions, `CLEAR`), `gui.md` si une accroche change, `demo.md`.
- `docs/decisions.md` : bloc par type plutôt que page remplaçable ; un groupe à la fois ; une seule entrée prise à l'appui ; annulation par `PAUSE` et délai ; échange sans question.
- `docs/limites.md` : retirer « pas d'intertitre dans une page » d'`OptionsScreen` ; ajouter ce qui suit dans « Hors périmètre ».
- `docs/current.md` : retirer la ligne « Page « Controls » », garder le test d'acceptation avec son genre décidé (petit jeu de gestion ou de stratégie). `docs/tests.md`, `tools/coverage_floor.json`, `docs/debug-tools.md` si une commande change.
- `CLAUDE.md` : rien de prévu.
- `docs/notes-moteur.md` d'Historia (section « Manettes ») et de Dualz : page des touches, intertitres, `setFirstPage`, `texts(action, périphérique)`, marqués « (moteur, branche `feature/controls-page`) » et « demande de réinstaller le moteur ». Leurs `docs/manques-moteur.md` étaient vides à la planification : rien à y supprimer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- **Axes modifiables** (inversion, stick échangé, sensibilité) : déjà dans `limites.md`, « Axes non modifiables par le joueur » et « Sensibilité du regard réglable ». Xbox (XAG 107) les recommande : un jeu 3D ou à visée en aura besoin.
- **Saisir une combinaison** dans la page : à noter dans `limites.md` (l'API l'accepte, `input bind` aussi).
- **Images des boutons** dans les cases : déjà dans `limites.md` ; une case montre le texte.
- **Choix par joueur** : deux joueurs à la manette partagent les mêmes boutons (modèle d'`InputGroup.GAMEPADS`) ; à noter dans `limites.md`.
- **Profils de touches** (préréglages « gaucher », exports) : à noter dans `limites.md`, « si un jeu le demande ».
- **Traduction** des textes : avec les langues (`later.md`).
- **API Lua** des choix : rien de demandé.

## Questions restantes
Aucune.

## Modèles recommandés
- Étapes 1 à 6 : **Claude Opus 5.6, effort high** (API publique durable, entrées cachées et focus délicats, `OptionsScreen` de 900 lignes à généraliser sans rien changer à l'écran).
- Étapes 7 et 8 : **Claude Sonnet 5.6, effort medium** (démo, manuel et docs sur une API fixée).
- Discussion B : **Claude Opus 5.6, effort high** (gros diff à relire au regard de quatorze décisions).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/page-controls.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/controls-page`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (page « Controls » ouverte depuis `Inputs2D` : une vraie manette seule, du début à la fin ; un vrai clavier AZERTY, dont Maj, Suppr et une touche accentuée ; débrancher la manette pendant l'attente ; page à la taille virtuelle d'un petit jeu, 480 × 270 ; lisibilité des intertitres). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/controls-page`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A)
Branche `feature/controls-page`, poussée, sans PR. Étapes 1 à 8 faites, un commit par étape, plus un pour un défaut du bloc trouvé à l'étape 7 et un pour un défaut de `Button` trouvé par la suite complète.

**Écarts avec le plan**
- Étape 1 : la remise de plusieurs actions ne compare pas les actions demandées entre elles ; une remise refusée est retentée groupe par groupe.
- Étape 2 : `InputPicker` n'a pas d'enum d'état (`isWaiting()` et `entry()` suffisent) ; `cancelAction()` se lit. La fenêtre n'annule que si elle *perd* le focus. Une `IAction` écrite par un jeu pour `PAUSE` n'annule pas (`limites.md`).
- Étape 4 : la ligne d'un intertitre a un élément jamais activé (le plan disait « aucun ») : une `ScrollArea` travaille par éléments. Les lignes sont neuves à chaque `createRows()` et déchargées par l'écran ; `key()` garde la sélection ; un bloc reçoit le brouillon. Ajouts : `ScrollArea.setFirst`, `OptionWidgetLook.inputs()`.
- Étape 5 : un bloc aux options avec et sans intertitre passe entier après les autres options sans intertitre (`limites.md`).
- Étape 6 : les entrées imposées comptent dans les cases ; seule la première case vide se choisit. `Button` crée son texte à la première lecture ou au premier dessin (changement de la bibliothèque, pour le coût ci-dessous).
- Étape 7 : `GreenhouseOptionsScreen` a trouvé un défaut du bloc : le premier bouton d'un autre périphérique changeait de groupe et faisait lire aux anciennes lignes un groupe que leur action n'a pas (exception). Corrigé, avec un test qui le reproduit.

**Coût** (page de 500 actions, `ControlsPageCostBenchTest`) : première ouverture 161 à 185 ms au départ, au-dessus du seuil de 100 ms ; 69 ms une fois les textes créés à la première vue ; 19 ms ensuite ; un choix 7 ms ; un tick au repos 0,6 ms.

**Vérifié**
- Suite complète avec la couverture (`python tools/coverage.py --check`) sur `da68e776a` : 6793 tests, aucun échec, 27 ignorés ; lignes 92,92 %, plancher 92 % inchangé. Un premier passage avait trouvé que `Button.text()` échouait hors de la vue de la scène (suite du texte créé à la demande) : corrigé, couvert par `TextMenuGLTest`.
- `python tools/manual.py build` (sur `a86ca5d34`) et `python -m unittest discover -s tools/tests` (252 tests, sur `ea5f3b9cd`) : passent. Pages françaises en retard : `player-options`, `gui-navigation`, `gamepads`, `index` ; `player-controls` manque (en lot, avant une version).
- En jeu (`scenario.py`, sur `ea5f3b9cd`, avant la correction de `Button`) : page ouverte par le bouton d'`Inputs2D`, touche choisie, échangée, ajoutée, vidée, remise des défauts par `input reset` (le bouton « Defaults » est couvert par les tests), `leakcheck Inputs2D` sans fuite, aucune erreur ni avertissement.

**À vérifier à la main** (page « Controls » ouverte par le bouton de la zone `controls` d'`Inputs2D`)
- Une vraie manette seule, du début à la fin ; la débrancher pendant l'attente.
- Un vrai clavier AZERTY : Maj, Suppr, une touche accentuée.
- La page à la taille virtuelle d'un petit jeu (480 × 270), et la lisibilité des intertitres.
