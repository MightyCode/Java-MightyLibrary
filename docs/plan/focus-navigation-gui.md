# Plan — Focus et navigation de la GUI

**Statut** : validé le 2026-12-26 (premier objectif de `docs/current.md`, « Options et menus du jeu »).

En bref : un conteneur `GUIGroup` garde toujours un élément choisi et le déplace dans les quatre directions, à la souris, au clavier ou à la manette ; tout composant de la bibliothèque devient un `GUI` ; le moteur fournit ses actions de menu ; `GUIList` disparaît et `TextMenu` se pose sur le conteneur.

## Pour démarrer
- Lire `docs/architecture/gui.md`, la ligne « Focus » (`InputFocus`) de `docs/architecture/entrees.md`, les sections « GUI » de `docs/decisions.md` et `docs/limites.md`, les points 7, 14 et 16 de `docs/bonnes-pratiques.md`, `demo/CLAUDE.md` avant l'étape 7, `docs/manuel.md` avant l'étape 8.
- Branche de sujet : `feature/gui-navigation`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.
- Changements cassants permis, sans alias ni avertissement : `GUIList`, `HorizontalSlider`, `VerticalSlider`, `EnumSelector` et `StrSelector` ne servent ni à Historia ni à Dualz. `TextMenu` leur sert : son API publique ne perd aucune méthode (ils se servent entre autres de `setupActions`, `setClickActions`, `setAlignment`, `setRowSize`, `setLooping`, `setSpaceBefore`).

## Contexte : ce qui existe
Package `mightylib/src/main/java/io/github/mightycode/mightylib/graphics/gui/` :
- `GUI` : base extensible. `update(IInputs, InputAction...)` calcule `state()` et `isActivated()` ; `forceSelect` et `forceUnselect` imposent la sélection ; accroches `GUIMouseSelected`, `mouseDisableIt`, `display`, `unload`. Aucun rectangle connu, donc aucun voisin calculable.
- `GUIList` : éléments par numéro, haut et bas seulement ; la souris qui bouge hors d'un élément efface la sélection. Utilisée par `GUIWidgets2D` (démo) et `SVGButtons` (manuel).
- `TextMenu`, `TextMenuEntry`, `TextMenuModel` : colonne de `Button`, une entrée toujours choisie, la souris ne l'efface jamais, un clic ne valide que la ligne sous elle, sélection réparée quand l'entrée est cachée ou désactivée, touche tenue répétée (`KeyRepeat`), lecture par joueur (`setInputs`, `setMouse`). **C'est le modèle de sélection à généraliser.**
- `Slider` (abstraite, huit accroches de géométrie appelées par le constructeur), `HorizontalSlider`, `VerticalSlider` ; `ValueSelector<T>` (abstraite), `EnumSelector`, `StrSelector` : pas des `GUI`, souris seule, couleurs et tailles en dur, gestionnaire entier.
- `ScrollList` : pas un `GUI` ; `moveSelection`, `isSelectionAtStart`, `isSelectionAtEnd`, lignes = `Button`.
- `TextField` : `GUI`, mais son `update()` propre lit les valeurs brutes de sa fenêtre ; saisie = détenteur d'`InputFocus` ; `getLeftWith()` dit la touche qui a rendu le focus (Échap, Entrée, Haut, Bas).
- `ButtonStyle`, `IGUIDrawable` et ses implémentations : dessins partagés par état.

Autour :
- `inputs/InputManager.isEngineAction` : toute action de l'espace `mightylib` reste lue sous un focus. Des actions de menu dans cet espace seraient donc lues pendant la saisie d'un champ ou dans la console : à corriger (étape 1).
- `main/EnginePlugin` déclare les actions du moteur ; `inputs/inputType/Bindings` écrit les liaisons (`any`, `all`, `key`, `mouse`, `button`, `stick`).
- `demo/.../scenes/Menu2D.java` : navigation champ → liste → Quit écrite à la main (`EZone`, `navigateUp`, `navigateDown`, `activateZone`).
- Autres usages : `GUIWidgets2D`, `PathsZone` (`StrSelector`), `PlacedZone` et `VoicesZone` (`HorizontalSlider`), `ThrowMenus` (`TextMenu`), `tweaks/TweakPanel` (`TextField` seul), `ReferenceSVG2D` et `Stress2D` (dessins, `Button`) : **le dessin d'un `Button` ne change pas** (références d'images).
- Tests : `GUIListTest`, `TextMenuModelTest`, `ListSelectionTest`, `SliderPrecisionTest`, `TextFieldModelTest`, `GUIDrawablesTest` (`mightylib`) ; `ButtonGLTest`, `ScrollListGLTest`, `SliderGLTest`, `TextFieldGLTest`, `TextMenuGLTest`, `ValueSelectorGLTest` (`mightylib-test`) ; `TextMenuExampleTest`, `SVGButtonsTest` (manuel) ; `ExtensibleClasses` nomme `GUI`, `Slider` et `ValueSelector`.

Ailleurs : Godot (`Control`) et Unity (`Navigation` automatique ou explicite) trouvent le voisin par la géométrie et laissent le code l'imposer ; Godot déclare des actions `ui_*` toutes faites ; sous Unity, un clic dans le vide efface la sélection et laisse la manette sans repère, d'où la sélection permanente retenue ici. Ne pas recopier de code.

## Décisions
1. **Une seule sélection** pour la souris, le clavier et la manette : la souris qui bouge sur un élément le choisit, en sortir ne l'efface jamais. Pas d'état `FOCUSED` : les quatre états d'`EGUIState` suffisent, les styles restent valables.
2. **Un conteneur `GUIGroup`** (`final`) remplace `GUIList` : éléments donnés par référence, dans leur ordre d'ajout, sans numéro. À plat : pas de groupe dans un groupe ; un écran = un groupe.
3. **Voisin trouvé par la géométrie**, dans les quatre directions, avec un voisin imposable par le code.
4. **Le composant prend d'abord la direction** ; ce qu'il laisse va à la navigation. Un slider horizontal prend gauche et droite même à sa borne : on n'en sort que par haut, bas ou Tab, jamais par surprise en tenant la touche.
5. **Gauche et droite changent la valeur tout de suite**, sans valider d'abord ; touche tenue = répétition.
6. **Au bout** : haut et bas bouclent, gauche et droite s'arrêtent, Tab boucle. Une touche tenue s'arrête au bout, un nouvel appui boucle.
7. **Actions de menu du moteur** (`MenuActions`), lues par défaut par tout groupe ; le jeu peut donner les siennes au groupe ou changer les touches par `registry.inputs().replace`. Elles sont cachées sous un focus, comme celles du jeu.
8. **`Slider` et `ValueSelector` deviennent des classes `final`** qui étendent `GUI`, avec un style ; les sous-classes disparaissent. Un composant vraiment différent étend `GUI`.
9. **`TextMenu` garde son API**, posé sur un `GUIGroup` ; `TextMenuModel` disparaît. La raison de son autonomie (`GUIList` effaçait la sélection) tombe.
10. **Un champ choisi n'est pas en saisie** : valider ou cliquer y entre ; Haut, Bas, Tab et Maj+Tab en sortent et déplacent la sélection, Échap et Entrée en sortent sans la déplacer. Une manette n'y reste donc jamais prise.
11. **Un clic ne valide que l'élément sous la souris** ; les actions de validation valident l'élément choisi où que soit la souris (règle de `TextMenu`, étendue).

## Étapes
Une étape = un commit, qui compile avec la démo et le manuel. Aucune ne se fusionne seule avant l'étape 7 (deux conteneurs coexistent jusque-là).

### 1. Actions de menu du moteur
- `inputs/MenuActions` (`final`, constantes `mightylib:menu/…`) : `UP`, `DOWN`, `LEFT`, `RIGHT`, `VALIDATE`, `BACK`, `NEXT`, `PREVIOUS`, `CLICK`. Déclarées par `EnginePlugin` :
  - directions : flèches, croix, stick gauche ;
  - `VALIDATE` : Entrée, Entrée du pavé, Espace, bouton sud ; `BACK` : Échap, bouton est ;
  - `NEXT` : Tab ; `PREVIOUS` : Maj + Tab (lu avant `NEXT`, qui est vrai aussi à ce moment) ; `CLICK` : clic gauche.
- `InputManager.isEngineAction` : seules les actions d'`EngineActions` restent lues sous un focus (ensemble tenu par `EngineActions`, package-private), plus tout l'espace `mightylib`. Relire les autres usages de l'espace (`InputRegistry`, liaisons d'une fenêtre du moteur) : ceux-là gardent l'espace entier. Mettre à jour la Javadoc d'`EngineActions`.
- Tests : une action de menu est cachée quand un détenteur a le focus et quand la fenêtre est bloquée, `TOGGLE_CONSOLE` ne l'est pas ; Maj+Tab ; remplacement par un plugin ; lecture sans fenêtre par simulation.

### 2. `GUI` et `GUIGroup`
- `GUI`, accroches nouvelles :
  - `bounds(Vector4f destination)`, abstraite : rectangle gauche, haut, droite, bas dans les unités de sa caméra ; sert aux voisins. `GUIMouseSelected()` garde son rôle ;
  - `navigate(EDirection direction)` : rend vrai si l'élément a pris la direction (faux par défaut) ; appelée une fois par pas, répétitions comprises ;
  - `validated()` : l'élément choisi vient d'être validé (rien par défaut) ;
  - `holdsMouse()` : l'élément suit la souris (glisser), qui ne choisit donc rien d'autre (faux par défaut) ;
  - une accroche appelée par `update` pour le travail propre au composant (glisser, molette, saisie), avec les entrées, la souris (`null` permis) et les secondes. Forme exacte au choix de l'implémentation : un seul objet de tick en lecture seule plutôt qu'une liste de paramètres qui grandira ;
  - `setVisible` et `isVisible` : un élément caché n'est ni dessiné par son groupe, ni choisi.
- `update(IInputs, InputAction...)` reste : un composant s'utilise seul, sans groupe. Supprimer `mouseDisableIt` et rendre `forceUnselect` package-private si plus rien ne s'en sert hors du package.
- `GUIGroup` : `add` (rend l'élément), `remove`, `elements()`, `selected()`, `select(element)`, `activated()`, `onSelectionChanged`, `onBack(Runnable)` (action `BACK`), `setNeighbor(depuis, direction, vers)` (`vers` = `null` : direction fermée), `setLooping(vertical, horizontal)`, `setupActions` (les huit actions ; `MenuActions` par défaut), `setClickActions`, `setTrigger`, `setInputs(IInputs)`, `setMouse(MouseManager)` (`null` = sans souris), `setKeyRepeat`, `setMoveSound`, `setValidateSound`, `setActive(boolean)` (inactif : ne lit rien et ne montre pas de sélection, mais la garde), `update()` (temps réel), `update(secondes)`, `display`, `unload` (libère ses éléments).
- Ordre d'un `update` : réparation de la sélection ; élément qui tient le focus d'entrées mis à jour en premier (un clic passe d'un champ à l'autre, dans les deux ordres d'ajout) ; direction donnée à l'élément choisi, puis à la navigation ; Tab ; souris ; état de chaque élément ; sons ; écouteur ; retour ; validation en tout dernier (elle peut décharger le groupe : ne plus rien toucher ensuite).
- Recherche du voisin dans une classe sans GL, package-private, qui ne lit que des rectangles :
  - candidats : visibles, actifs, au-delà de l'élément dans la direction ;
  - d'abord ceux qui recouvrent la bande de l'élément sur l'autre axe, le plus proche dans la direction, puis le plus proche de l'ancre ; sinon les autres, distance dans la direction plus deux fois l'écart ; égalité = ordre d'ajout ;
  - **ancre** : la coordonnée sur l'autre axe du dernier choix fait autrement que par cet axe ; descendre à travers une ligne large puis continuer retrouve sa colonne ;
  - bouclage : le plus éloigné du côté opposé dans la bande, sinon hors d'elle ; seulement au premier pas d'un appui.
- Éléments de caméras différentes dans un même groupe : refusé (`IllegalArgumentException`), leurs rectangles ne se comparent pas.
- Aucune allocation par tick ; coût linéaire, et seulement au tick d'un déplacement pour la recherche.
- Tests (`GUIGroupTest`, sans GL, faux éléments sur le modèle de `GUIListTest`, dont les cas sont repris) : colonne, rangée, grille, grille à trous, deux panneaux, ligne large puis retour dans la colonne, voisin imposé et direction fermée, bouclage et touche tenue, élément choisi caché, désactivé ou retiré, tout désactivé, souris qui sort, souris immobile après un déplacement au clavier, clic à côté, direction prise par l'élément, glisser au-dessus d'un autre, groupe inactif, deux groupes lus par deux joueurs, groupe déchargé par la validation, liste vide.

### 3. `Slider`
- Une classe `final` : `Slider(EOrientation, …)` (enum du package, `HORIZONTAL`, `VERTICAL`), rectangle par `setPosition` et `setSize` comme `Button` ; bornes, `setValue`, `getCurrentValue`, `setMaxPrecision`, `invertMinMax` gardés ; `setStep` (un vingtième de l'étendue par défaut) ; `onChange(DoubleConsumer)`, appelé pour un changement du joueur, pas de `setValue`.
- `SliderStyle` (`final`, partagé, setters chaînés comme `ButtonStyle`) : barre, partie remplie facultative, poignée (`IGUIDrawable`), épaisseur de la barre, taille de la poignée. Style par défaut proche de l'actuel, la poignée changeant de couleur sur `HOVERED` : la sélection au clavier se voit.
- Le clic sur la barre amène la poignée sous la souris et commence le glisser ; le glisser continue hors du rectangle et finit au relâchement, même si le focus d'entrées change entre-temps.
- Migrer `GUIWidgets2D`, `PlacedZone`, `VoicesZone` ; retirer `Slider` et `ValueSelector` d'`ExtensibleClasses` (ici puis à l'étape 4).
- Tests : `SliderGLTest` et `SliderPrecisionTest` repris ; pas au clavier dans les deux orientations, bornes, valeurs inversées, répétition, `onChange`, clic sur la barre.

### 4. `ValueSelector` et `CheckBox`
- `ValueSelector<T>` `final` : `List<T>` et `Function<T, String>` (`String::valueOf` par défaut) ; rectangle comme `Button` ; `setValues` (garde la valeur choisie si elle y est encore, sinon la première : listes qui dépendent de la machine, résolutions) ; `select(valeur)` rend faux si absente (remplace `setIfExists`) ; `setCanLoop` ; `onChange`. Gauche, droite et les deux flèches changent la valeur ; valider passe à la suivante. Styles : un `ButtonStyle` pour le fond et le texte, un pour les flèches.
- `CheckBox` `final` : libellé, `isChecked`, `setChecked`, `onChange` ; valider ou cliquer bascule ; gauche et droite laissées à la navigation. Deux dessins (`IGUIDrawable`), coché et non coché, et un `ButtonStyle` pour le libellé.
- Supprimer `EnumSelector` et `StrSelector` ; migrer `GUIWidgets2D` et `PathsZone`.
- Tests : `ValueSelectorGLTest` repris ; `CheckBoxGLTest` ; liste vide refusée, `setValues` pendant la sélection.

### 5. `ScrollList` et `TextField` dans un groupe
- `ScrollList` étend `GUI` : haut et bas pris tant que la liste peut avancer, laissés à la navigation à ses bouts ; vide, elle ne peut pas être choisie ; `getActivated()` garde son sens ; la molette marche sous la souris sans changer l'élément choisi du groupe.
- `TextField` : décision 10. Tab et Maj+Tab ajoutés aux touches qui rendent le focus, avec le sens lisible par le code du jeu ; le groupe lit cette touche et déplace la sélection au même tick (les appuis de ce tick sont effacés par le changement de détenteur). `TweakPanel` s'en sert seul : comportement inchangé, sauf Tab.
- Tests : `ScrollListGLTest` et `TextFieldGLTest` complétés ; deux champs, clic de l'un à l'autre dans les deux ordres d'ajout ; sortie par chaque touche ; console ouverte par-dessus un champ puis fermée.

### 6. `TextMenu` sur `GUIGroup`
- `TextMenu` tient un `GUIGroup` et garde son placement et son style ; `TextMenuEntry` délègue `setVisible` et `setEnabled` à son `Button`. Supprimer `TextMenuModel`, ses cas passant dans `GUIGroupTest`.
- Sans `setupActions`, il lit maintenant `MenuActions`. `setInputs(player(n))` et `setMouse(null)` inchangés.
- Garder : un changement fait par le code se voit au dessin suivant sans attendre `update`, pas de trou pour une entrée cachée, aucune allocation du placement.
- Tests : `TextMenuGLTest`, `TextMenuExampleTest` et `Throw2DTest` passent, sauf les lignes du bouclage touche tenue (décision 6).

### 7. Démo et fin de `GUIList`
- `Menu2D` sur un `GUIGroup` : champ, bouton de tri, liste, Quit ; `EZone` et sa navigation supprimés. Tab ne change plus le tri : il parcourt les éléments. Vérifier que Entrée dans le champ ouvre toujours la première scène trouvée et que les sons restent.
- `GUIWidgets2D` : zone `navigation` (section « Démo ») ; zone `svg-gui` sur un `GUIGroup`.
- `SVGButtons` (manuel) sur un `GUIGroup`. Supprimer `GUIList` et `GUIListTest`.
- Vérification en jeu : `python tools/scenario.py "scene Menu2D" wait-loaded "input key DOWN" "input key DOWN" "input key ENTER"`, puis la zone `navigation`, puis `leakcheck GUIWidgets2D`.

### 8. Manuel et documents
- Section suivante ; suite complète, `manual.py build`, couverture (`tools/coverage.py`, plancher relevé s'il monte).

## Démo
- Zone `navigation` de `GUIWidgets2D` (groupe existant, pas de nouvelle scène) : deux panneaux côte à côte, l'un en grille de boutons avec un trou et une ligne large, l'autre avec un slider de chaque orientation, un sélecteur, deux cases à cocher, un champ et une liste ; un élément désactivé. Une ligne de texte donne l'élément choisi et la dernière valeur changée, lisible aussi par `demo:zone`.
- Un composant écrit par la démo (par exemple un choix de couleur en rangée de pastilles, qui prend gauche et droite) exerce les accroches de `GUI`.
- Manuel : exemple testé `GUINavigation` (`manual/examples`) et guide anglais `guides/gui-navigation.md` (un écran de réglages : groupe, slider, case, sélecteur, voisin imposé, composant à soi), inscrit dans `NAV` de `tools/manual.py` ; `text-menus.md` et `svg-buttons.md` relus.

## Documents à mettre à jour à la fin
- `docs/architecture/gui.md` : `GUIGroup`, accroches de `GUI`, composants, styles ; retirer `GUIList`, `TextMenuModel` et la phrase sur l'état « focus » à venir. `docs/architecture/entrees.md` : `MenuActions`, quelles actions restent lues sous un focus. `docs/architecture/scenes.md` : la ligne sur l'activation des composants cite `GUIList`. `docs/architecture/demo.md` si la zone y est listée.
- `docs/decisions.md`, « Général » : la ligne sur les champs publics cite `GUIList`. « GUI » : remplacer « `TextMenu` autonome plutôt qu'au-dessus de `GUIList` » et la phrase sur l'état « focus » par les décisions 1, 3, 4, 7 et 10, avec leur pourquoi.
- `docs/limites.md` : « GUI », ligne `TextMenu` réduite (une rangée ou une entrée à valeur se fait par un `GUIGroup`) ; ajouter « groupe plus grand que l'écran sans défilement (avec l'écran d'options tout fait, `current.md`) » et « `GUIGroup` et composants pas exposés à Lua » ; « Entrées et manettes », retirer « Menus par joueur ».
- `docs/tests.md` : lignes de la GUI et des actions de menu. `docs/debug-tools.md` si la zone y est citée.
- `docs/current.md` : supprimer la puce « Focus et navigation de la GUI » et donner (U) à la suivante.
- Notes pour les jeux, marquées « (moteur, branche `feature/gui-navigation`) », en disant que l'ajout demande de réinstaller le moteur :
  - Historia, `docs/notes-moteur.md`, « Interface » : `TextMenu` lit `MenuActions` sans `setupActions` ; touche tenue arrêtée au bout ; `GUIGroup`, `Slider`, `CheckBox` et `ValueSelector` pour ses options ;
  - Dualz, `docs/notes-moteur.md`, section « Menus » à créer : les mêmes points.
- `docs/manques-moteur.md` des deux jeux : vides à la planification, rien à y supprimer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Pile d'écrans, pause, qui lit les entrées sous un écran : objectif suivant de `current.md`.
- Défilement d'un groupe plus grand que l'écran : « Écran d'options tout fait » (`current.md`).
- Mise en page automatique, ancres, thème en fichier : « Thème, tailles automatiques et langues » (`later.md`).
- Changement des touches par le joueur : « Entrées : remappage et manettes » (`later.md`).
- Accès depuis Lua : `limites.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A, étapes 1 à 6** : Opus 5.6, effort `high` (API durable, ordre du tick, focus d'entrées, `TextMenu` à garder identique pour deux jeux).
- **Discussion A, étapes 7 et 8** : Sonnet 5.6, effort `medium` (migration de la démo, manuel, documents, sur une API fixée).
- **Discussion B** : Opus 5.6, effort `high` (gros diff à relire au regard des décisions).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/focus-navigation-gui.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant l'étape 7.
- Lire ce plan en entier, puis « Pour démarrer ».
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal, avec quatre documents modifiés par la planification et non commités (`docs/current.md`, `docs/later.md`, `docs/limites.md`, `docs/architecture/gui.md` : le point « Options et menus du jeu » passé dans `current.md`). Dans un worktree, copier ce plan et ces quatre fichiers depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/gui-navigation`. Premier commit : ce plan et ces quatre documents tels quels.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. À y mettre au moins :
  - `Menu2D` et la zone `navigation` de `GUIWidgets2D` conduits à la manette réelle seule (croix, stick, sud, est), puis au clavier seul, puis à la souris seule ;
  - un slider tenu à gauche ou à droite : vitesse agréable, aucune sortie du slider ;
  - passer du clavier à la souris et revenir : un seul élément en évidence à tout moment.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/gui-navigation`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** : les huit étapes, un commit chacune (le manuel et les documents de l'étape 8 en deux commits). Branche `feature/gui-navigation`.

**Écarts au plan et raisons**
- Accroche de plus sur `GUI` : `interrupted()` (désactivé, caché, retiré, groupe inactif) ; sans elle, un glisser ou une saisie survivait à son élément.
- Une validation est sautée si `onBack` a fermé le groupe au même tick ; Tab tenu ne répète pas ; de deux éléments qui se recouvrent, le dernier ajouté est sous la souris.
- Géométrie : les éléments d'une rangée de hauteurs inégales comptent pour une même rangée, et un quart de chevauchement est toléré hors de la bande.
- `Slider` : poignée tenue dans son rectangle, clic accepté partout dans celui-ci, `PRESSED` pendant le glisser, couleurs par défaut plus claires (l'élément choisi doit se voir).
- `ValueSelector` : `setNames` et `setFont` en plus. `CheckBox` : la case a la taille et la place de l'icône du style.
- `TextMenu` : sans `setClickActions`, le clic gauche valide (`MenuActions.CLICK`).
- `Menu2D` : W et S ne déplacent plus la sélection (actions du moteur : flèches, croix, stick) ; Bas depuis Quit revient au champ.
- `GUIWidgets2D` : zones resserrées pour faire la place de `navigation` (carré de 20 à 110 au lieu de 20 à 200). Les touches et la manette vont à la zone `navigation` seulement quand elle est mise en avant (Page Down ou `zone navigation`), sinon le même Entrée validait aussi la zone `menu` et secouait le carré ; la souris y marche toujours. D'où `DemoZones.isCurrent` et `DemoZones.status`.
- Les notes écrites dans `docs/notes-moteur.md` d'Historia et de Dualz ne sont pas commitées : leurs dépôts ont d'autres changements en cours.

**Vérifié**
- Suite complète sur `b19f2330` (par `coverage.py`, tous modules, GL compris) : 5 844 tests, aucun échec, 25 désactivés. Un premier passage avait relevé `PlayerInputsTest`, qui inventait une action `mightylib` : il lit maintenant celle de la console, les seules actions nommées du moteur restant lues sous un focus (décision 7).
- `python tools/manual.py build` (anglais et français) et tests de `tools/tests` sur `b269f774` ; depuis, seuls un appel redondant, un test et des documents internes ont changé.
- En jeu (`scenario.py`) : `Menu2D` aux flèches et à Entrée (scène ouverte), zone `navigation` (grille, trou sauté, passage au second panneau, case, saisie puis Tab, ligne validée), `leakcheck` de `GUIWidgets2D` et de `Menu2D` sans fuite, ni erreur ni avertissement au journal.
- Couverture 92,09 % des lignes ; plancher laissé à 91, le CI mesurant environ 0,2 point de moins que cette machine.

**À vérifier à la main**
- `Menu2D` et la zone `navigation` de `GUIWidgets2D` (Page Down jusqu'à elle, ou `zone navigation`) : à la manette réelle seule (croix, stick, sud, est), puis au clavier seul, puis à la souris seule.
- Zone `navigation`, slider « volume » tenu à gauche puis à droite : vitesse agréable, arrêt à la borne, aucune sortie du slider.
- Passer du clavier à la souris et revenir : un seul élément en évidence à tout moment dans la zone.
- Aspect des trois zones resserrées de `GUIWidgets2D` et de la page « Menus with a gamepad » (`python tools/manual.py serve`).
