# Plan — Menu de textes

**Statut : validé.** Objectif (U) du gros point « Briques de jeu demandées par Dualz » (`docs/current.md`).

Décisions prises :
- `TextMenu` autonome (ses `Button`, un modèle de sélection sans GL) ; `GUIList` ne change pas.
- Décoration de l'entrée choisie : préfixe et suffixe du texte par état, dans `ButtonStyle`.
- Toujours une entrée choisie ; le survol la déplace, la souris qui sort la laisse.
- Validation : un rappel par entrée, lancé à la fin de `update()`, et l'entrée validée au tick lisible.
- Sons de sélection et de validation donnés au menu, plus un écouteur de changement de sélection.
- Placement : une colonne ancrée (point, espacement, alignement), zone de souris = la ligne sur la largeur de la colonne.
- Entrée désactivée (grisée, sautée) ou cachée (retirée, colonne resserrée), changeable à tout moment.
- Le menu lit un `IInputs` donné (gestionnaire entier ou un joueur) ; souris facultative.

## Pour démarrer
- Lire : `docs/architecture/gui.md` (états, `Button`, `ButtonStyle`, `ScrollList`), `docs/decisions.md` section « GUI », `docs/limites.md` sections « GUI » et « Entrées et manettes » (ligne « Menus par joueur »), points 7, 14 et 16 de `docs/bonnes-pratiques.md` (API publique, Javadoc, analyse), `demo/CLAUDE.md` avant l'étape 4, `docs/manuel.md` avant l'étape 5.
- Branche de sujet depuis `dev` : `feature/text-menu`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).

## Contexte : ce qui existe
Package `mightylib/src/main/java/io/github/mightycode/mightylib/graphics/gui/`.
- `GUI` : état (`EGUIState`) et activation calculés par `update(IInputManager, InputAction...)` ; sélection forcée par `forceSelect(true)`, retirée par `forceUnselect(true)` ; `setEnabled`, `setTrigger` (`Pressed` ou `Released`).
- `Button` (`final`) : rectangle (`setPosition` coin haut gauche, `setSize`), `text()` (un `Text` centré dans le contenu), `setText`, couleur du texte par état donnée par `ButtonStyle`. `GUIMouseSelected()` = souris dans le rectangle.
- `ButtonStyle` (`final`, partagé, setters chaînés) : fond, icône, couleur du texte par état (repli de `StateColors`), marges ; `textOnly()`. Pas de texte par état, texte toujours centré.
- `GUIList` : navigation haut/bas par identifiants entiers, `getActivated()` rend un identifiant. Défauts pour un menu : la sélection s'efface quand la souris bouge hors d'un élément, aucun rappel, aucun son, pas de répétition d'une touche tenue, une action d'activation valide l'élément choisi où que soit la souris.
- À réutiliser : `ScrollList` (modèle : `ListSelection` sans GL, répétition par `inputs/KeyRepeat` avec `update()` et `update(float seconds)`, survol qui ne déplace la sélection que si la souris bouge, clic qui choisit la ligne sous la souris), `Text.measureWidth`, `engine().sound().playOnce(SoundData)` (`ISoundService`), `IInputs` (lecture seule : `inputPressed`, `getState`, `isInput` ; `IInputManager` et `IPlayerInputs` l'étendent).
- Copies que le menu remplace : `MenuButtons` et `PauseMenu` d'Historia (`C:\Autres\Projet\historia-vision-stone\src\main\java\io\github\mightycode\historia\`) : libellés, colonne centrée (largeur 200, hauteur 26, espacement 30), « > label < » refait à chaque tick, « Restart room » absent selon la salle, branchement sur l'identifiant. Dualz : `documents/05-besoins-moteur.md`, point 10.
- Tests existants : `GUIListTest`, `ListSelectionTest`, `GUIDrawablesTest` (`mightylib`), `ButtonGLTest`, `ScrollListGLTest` (`mightylib-test`, fenêtre cachée).
- Ailleurs : pygame-menu lie un son à un type d'événement du menu entier ; Godot n'a pas de menu prêt mais un focus par contrôle, et rien ne répond au clavier tant que rien n'a le focus (d'où « toujours une entrée choisie »).
- Boîtes `docs/manques-moteur.md` d'Historia et de Dualz : vides, rien à ranger ni à supprimer.

## Décisions
- **`TextMenu` ne passe pas par `GUIList`** : son modèle de sélection est le défaut à corriger, et le point « Options et menus du jeu » (focus) le refera ; le menu reste une seule unité pour ce futur focus (haut/bas à l'intérieur), rien n'est figé pour les quatre directions.
- **Décoration dans `ButtonStyle`** : `setTextDecoration(EGUIState, préfixe, suffixe)`. Repli : `PRESSED` sans la sienne prend celle de `HOVERED` (sinon l'entrée clignote à l'appui), `DISABLED` et `HOVERED` sans la leur n'en ont pas. Une donnée, que le thème pourra décrire.
- **`Button` garde son libellé** : `setText(libellé)` et `label()` ; le `Text` affiche le libellé décoré de l'état, refait seulement quand l'état ou le libellé change. `text().text()` rend donc le texte décoré (à dire dans la Javadoc).
- **Alignement du texte dans `ButtonStyle`** : `setTextAlign` (gauche, centre par défaut, droite, dans le contenu), nécessaire à une colonne alignée à gauche ou à droite.
- **`GUI.update` prend un `IInputs`** au lieu d'un `IInputManager` (il ne fait que lire) : sans effet pour les appelants.
- **Sélection** : la première entrée visible et active est choisie à la construction et après chaque changement qui retire l'entrée choisie (cachée ou désactivée : la suivante, sinon la précédente) ; aucune entrée possible = aucune sélection. Navigation en boucle par défaut (`setLooping`), entrées cachées ou désactivées sautées.
- **Souris** : le survol déplace la sélection seulement quand la souris bouge ; un clic valide seulement si la souris est sur l'entrée choisie. Les actions de clic sont donc données à part des actions de validation (`setClickActions`), jamais validées hors d'une ligne.
- **Rappel en fin de `update()`** : le menu ne touche plus à rien après lui (le rappel peut changer de scène ou décharger le menu). Une entrée sans rappel est permise (lecture par `activated()`).
- **Sons** : `setMoveSound(SoundData)` (sélection déplacée par une action ou par le survol, pas à la construction ni par `select` du code) et `setValidateSound(SoundData)`, joués par `playOnce` du service de son ; `null` = aucun. Le menu ne charge rien : les sons sont dans le lot de la scène. Écouteur `onSelectionChanged(Consumer<TextMenuEntry>)` pour le reste (vibration, texte d'aide).
- **Entrées lues** : `IInputs` et `MouseManager` du `WindowContext` par défaut ; `setInputs(IInputs)` pour un joueur, `setMouse(null)` pour un menu sans souris (deux joueurs, deux menus).
- **Répétition** : Haut ou Bas tenu répète (`KeyRepeat`, réglable), sur le temps réel par `update()` (le menu de pause tourne horloge du jeu arrêtée), ou sur le temps donné par `update(float seconds)`.
- **Placement** : `setPosition(x, y)` = centre de la première ligne, unités de la caméra (caméra d'écran par défaut, constructeur avec `Camera2D` comme `Button`) ; `setSpacing` (écart entre les centres de deux lignes) ; `setAlignment` (gauche, centre, droite : le point est alors le bord ou le centre de la colonne) ; `setRowSize(largeur, hauteur)`, par défaut le libellé décoré le plus large plus les marges, et l'espacement. La zone de souris ne dépend pas du texte affiché. Une entrée cachée ne laisse pas de trou.
- **Style** : par défaut un style du menu (`textOnly` avec « > » et « < » sur `HOVERED`), déchargé par le menu ; un style donné (`setStyle`) reste à son propriétaire, comme pour `Button`. Taille de police par `setFontSize` du menu (la police et la taille restent dans le `Text` de chaque bouton jusqu'au thème).
- **Libellés changeables** : `TextMenuEntry.setLabel` refait la largeur par défaut de la colonne ; les clés de langue s'y brancheront sans changer l'API.
- `TextMenu` et `TextMenuEntry` sont `final` ; le modèle `TextMenuModel` est de package.

## Étapes
Une étape = un commit. Tests du système après chaque étape : `-pl mightylib -Dtest=<classes>` ; ceux à fenêtre cachée sont dans `mightylib-test` (`-pl mightylib-test -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=<classes>`).

1. **`Button` et `ButtonStyle` : libellé, décoration par état, alignement** (fusionnable seule).
   - `ButtonStyle` : `setTextDecoration(EGUIState, String prefix, String suffix)`, `textPrefix(state)`, `textSuffix(state)` (repli ci-dessus), `setTextAlign`/`textAlign`.
   - `Button` : libellé gardé, `label()`, texte décoré refait au changement d'état ou de libellé (aucune allocation par frame), place du texte selon l'alignement (`textCenter` devient le point d'ancrage du texte dans le contenu).
   - Tests sans GL : décoration et replis par état, point d'ancrage pour les trois alignements (fonctions statiques de package, comme `Button.textCenter`) ; `ButtonGLTest` complété : texte affiché par état, zone de souris inchangée quand le texte s'élargit.
   - Vérifier que `ScrollList`, `ValueSelector` et `Menu2D` ne changent pas (aucune décoration par défaut).
2. **`GUI.update(IInputs, …)` et `TextMenuModel`** (sans GL).
   - `TextMenuModel` : entrées (active, visible), index choisi, `move(±1)` avec ou sans boucle, `select(index)`, réparation de la sélection quand l'entrée choisie est cachée ou désactivée, liste des entrées visibles dans l'ordre (pour le placement).
   - `TextMenuModelTest` : boucle et bornes, entrées sautées, sélection réparée (suivante, sinon précédente, sinon aucune), entrée réapparue, menu vide.
3. **`TextMenu` et `TextMenuEntry`**.
   - `TextMenu(WindowContext)` et `TextMenu(WindowContext, Camera2D)` ; `add(String label)` et `add(String label, Runnable action)` rendent l'entrée ; `setupActions(up, down, validate...)`, `setClickActions(...)`, `setTrigger`, `setInputs`, `setMouse`, `setKeyRepeat`, `setLooping`, placement et style ci-dessus, `setMoveSound`, `setValidateSound`, `onSelectionChanged`, `selected()`, `select(entry)`, `activated()` (entrée validée à ce tick, sinon `null`), `update()`, `update(float seconds)`, `display()`, `unload()`.
   - `TextMenuEntry` : `label`/`setLabel`, `setEnabled`/`isEnabled`, `setVisible`/`isVisible`, `setAction`, `state()`.
   - Le menu force la sélection de ses boutons (`forceSelect`, `forceUnselect`) et les met à jour lui-même ; une entrée cachée n'est ni mise à jour ni dessinée.
   - `TextMenuGLTest` (`mightylib-test`, entrées simulées) : navigation et répétition, rappel lancé une fois et en dernier (un rappel qui décharge le menu ne casse rien), `activated()`, clic sur la ligne valide, clic hors du menu ne valide pas, survol sans mouvement de souris ne reprend pas la sélection, entrée cachée resserre la colonne, entrée désactivée sautée, menu lu par un `IPlayerInputs` et sans souris, sons comptés par un `ForwardingSoundService` (déplacement, validation, rien à la construction), écouteur appelé.
4. **Démo** : zone `menu` de `GUIWidgets2D` (voir « Démo »).
5. **Manuel** : exemple `TextMenuExample` dans `manual/examples` avec son test, page de guide en anglais (un menu en dix lignes, entrée désactivée ou cachée, sons, style et décoration, menu par joueur), lien depuis l'index des guides ; `python tools/manual.py build`.
6. **Documents et notes des jeux** (voir plus bas), puis suite complète, `scenario.py` et « Bilan ».

## Démo
- `GUIWidgets2D` (groupe GUI) : nouvelle zone `menu`, déclarée dans `DemoScenes` (ligne de 100 caractères au plus). Un menu de quatre entrées : une qui écrit son nom dans un texte « Last: … », une qui grise la suivante, une qui cache ou montre une autre, une désactivée au départ ; sons de sélection et de validation pris dans les sons de la démo ; décoration « > … < ». Actions de la démo (`ActionId.SELECT_UP`, `SELECT_DOWN`, validation et clic existants).
- `Menu2D` garde ses boutons Quit et Sort en `Button` : ils ne forment pas une colonne et sa navigation champ → liste → Quit attend le point « focus ».
- `Duel2D` : le menu avant le duel et au résultat appartient à l'objectif « Test d'acceptation » de `current.md`, pas à ce plan.
- Vérification en jeu : `python tools/scenario.py "scene GUIWidgets2D" wait-loaded "zone menu" "input action demo:select_down" … "leakcheck GUIWidgets2D"` (adapter aux étapes réelles de `scenario.py --help`).

## Documents à mettre à jour à la fin
- `docs/architecture/gui.md` : `TextMenu`, `TextMenuEntry`, libellé, décoration et alignement de `Button`/`ButtonStyle`, `GUI.update(IInputs)`, zone `menu`.
- `docs/decisions.md`, « GUI » : menu autonome plutôt qu'au-dessus de `GUIList`, décoration comme donnée du style, clic validé seulement sur la ligne.
- `docs/limites.md` : « GUI » (ligne « Texte d'un `Button` » mise à jour ; `TextMenu` : colonne verticale seulement, pas de rangée ni de sous-menu, pas de valeur à gauche ou à droite d'une entrée ; `GUIList` garde sa sélection effacée par la souris jusqu'au point « focus ») ; « Entrées et manettes », « Menus par joueur » : vrai pour les autres composants, plus pour `TextMenu`.
- `docs/current.md` : objectif « Menu de textes » supprimé (le suivant devient (U) selon l'utilisateur) ; `docs/later.md`, « Options et menus du jeu » : retirer « le menu de textes prêt est dans `current.md` ».
- `docs/tests.md` : `TextMenuModelTest`, `TextMenuGLTest`, tests de `Button` complétés, test de l'exemple du manuel ; plancher de couverture relevé (`tools/coverage_floor.json`) dans le commit qui ajoute les tests.
- `docs/architecture/demo.md` si la liste des zones y figure ; `docs/debug-tools.md` : rien (aucune commande).
- Notes aux jeux, marquées « (moteur, branche `feature/text-menu`) », en disant que l'ajout demande de réinstaller le moteur : `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md`, section « Interface » (remplacer `MenuButtons` et `PauseMenu` par `TextMenu` : entrée « Restart room » cachée, fond et titre de la pause restent au jeu) ; `C:\Autres\Projet\Dualz\docs\notes-moteur.md`, nouvelle section « Menus ».
- Supprimer ce plan (fait par `/pr-ml`).

## Hors périmètre
- Focus par composant, Tab, quatre directions, `GUIList` refait, `ScrollList` en `GUI` : `later.md`, « Options et menus du jeu ».
- Rangée horizontale, sous-menus, entrée à valeur (gauche/droite) : `limites.md`, « GUI ».
- Ancres, pourcentages, thème, police dans le style, clés de langue : `later.md`, « Thème, tailles automatiques et langues ».
- Actions de menu par défaut livrées par le moteur, ensembles d'actions « jeu » et « menu » : `limites.md`, « Entrées et manettes ».
- Menu de `Duel2D` : objectif « Test d'acceptation » de `current.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 3 (API publique durable, sélection et souris délicates) : `claude-fable-5-2`, effort `high`.
- Discussion A, étapes 4 à 6 (démo, manuel, docs) : `claude-sonnet-5-6`, effort `medium`.
- Discussion B (`/pr-ml`, diff d'API à relire au regard du plan) : `claude-opus-5-6`, effort `high`.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/menu-de-textes.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/text-menu`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`GUIWidgets2D`, zone `menu` : flèches et touche tenue, souris qui sort sans effacer la sélection, clic hors du menu sans effet, entrée grisée puis cachée, sons de sélection et de validation ; manette si branchée). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/text-menu`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** : étapes 1 à 6, sur `feature/text-menu`. Toutes les étapes par `claude-opus-5-6`, sur décision de l'utilisateur (au lieu des modèles recommandés).

**Écarts au plan, avec leur raison**
- `TextMenu.setFont` ajouté à `setFontSize` : une entrée ne donne pas son `Button`, la police n'aurait pas été réglable.
- `TextMenu.style()` et `entries()` ajoutés : retoucher une couleur du style par défaut sans en écrire un, parcourir les entrées.
- `GUI.showSelected` (package) : une sélection changée par le code (`select`, `setEnabled`, `setVisible`) ou la sélection d'ouverture se voit au dessin suivant, sans une image de retard.
- `onSelectionChanged` est appelé en fin d'`update`, avant le rappel de l'entrée, pour tout changement depuis l'`update` précédent (même fait par le code ; `null` si plus rien n'est choisissable), pas pour la sélection d'ouverture. Un seul écouteur.
- Un clic choisit d'abord la ligne sous la souris, même immobile, puis la valide (comme `ScrollList`) : sinon un clic après une navigation au clavier serait perdu.
- Libellé vide : pas de décoration (bouton à icône seule).
- Espacement par défaut (non précisé dans le plan) : 1,5 ligne de la police.
- Démo : deux descriptions de sons (`resources/sounds/menumove.sound`, `menuvalidate.sound`), courtes et peu fortes ; les sons bruts sont trop forts ou trop longs (`chime` dure 8 s).
- Démo : la zone `menu` prend la droite de la zone `textfield`, réduite à 940 pixels. Entrée y valide le menu et secoue aussi le carré (toutes les zones travaillent à la fois, `limites.md`).
- Objectif suivant de `current.md` : aucun n'est marqué (U), au choix de l'utilisateur.

**Vérifié** (code du commit `662fc1db`)
- Suite complète, tests à fenêtre compris, par `python tools/coverage.py --check` (`mvn -P coverage test` de tous les modules) : verte ; couverture des lignes 91,99 %, plancher laissé à 91.
- `python tools/manual.py build` sur le commit `02417dee` (seul `docs/` a changé ensuite) et `python -m unittest discover -s tools/tests` : verts.
- `python tools/analyse.py` : rien sur les classes touchées.
- En jeu, `scenario.py` sur `GUIWidgets2D` au commit de la démo (depuis, une Javadoc, le manuel et les docs) : navigation, entrée grisée puis sautée, boucle, libellé changé par sa propre action, `leakcheck` sans fuite, 0 erreur et 0 avertissement.

**À vérifier à la main** (`GUIWidgets2D`, zone `menu`, en bas à droite)
- Haut et Bas (touches W et S en position QWERTY, Z et S sur un AZERTY ; croix ou stick d'une manette) ; tenue, la touche répète après une demi-seconde.
- La souris qui sort du menu laisse l'entrée choisie ; un clic hors du menu, ou entre deux lignes, ne fait rien.
- « Lock the next » grise l'entrée du dessous ; « Hide the last » retire la dernière.
- Un son à chaque déplacement, un autre à la validation, tous deux discrets.
- Aspect : « > … < » jaune, textes centrés, rien qui déborde du cadre de la zone.
