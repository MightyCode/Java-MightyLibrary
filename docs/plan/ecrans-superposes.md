# Plan — Écrans superposés et pause

**Statut : validé** (2026-12-26).

Une pile d'écrans légers par scène, dessinés au-dessus d'elle : pause, confirmation, options, inventaire. Premier objectif de `docs/current.md` (« Options et menus du jeu »).

## Pour démarrer
- Lire : `docs/architecture/scenes.md`, `gui.md` (`GUIGroup`, `TextMenu`), `entrees.md` (paragraphes « Focus », « Mémoire des appuis », « Durée d'appui », « Actions de menu »), `temps.md` (« Pauses nommées »), `docs/decisions.md` (« GUI », « Entrées », « Plugins, registre, services et scènes »), points 7, 14 et 16 de `docs/bonnes-pratiques.md`, `demo/CLAUDE.md` avant l'étape 8.
- Branche de sujet suggérée : `feature/screen-stack`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Scène unique par contexte** : `scenes/SceneManager` (`update` → commandes, changement de scène, `Scene.updateByManager` ; `display` ; `postUpdate`), `scenes/Scene` (`displayByManager`, `setAndDisplayRealScene` : effets plein écran, puis passe finale). `Scene.update()` n'a pas de pause : la scène tourne toujours, l'horloge du jeu arrête les mondes, le planificateur et les phases.
- **Vues** : `IView` (caméras, lot 2D, `debugDraw`…), la vue courante (`Views.enter`) donne sa caméra à `new GUI()` ; `WindowView` est le modèle d'une vue qui n'est pas une scène (lot créé à la demande, `endView`, commandes retirées par propriétaire).
- **Entrées** : `InputManager.hides` cache toute action quand `InputFocus` est tenu, sauf `EngineActions`. Les actions de menu sont donc cachées **au menu lui-même** s'il prenait le focus : c'est le défaut à corriger. `focusChanged` montre comment abandonner les fronts du tick (`edgesDropped`, `dropEdges`, `forgetHiddenPress`).
- **GUI** : `GUIGroup.setActive(false)` garde la sélection, ne lit rien, ne montre rien de choisi ; au retour, ce qui est tenu n'agit pas avant son relâchement. `TextMenu` a un groupe privé, sans `setActive` public.
- **Temps** : pauses nommées de `Clock` (`pause(Identifier)`, `resume(Identifier)`), une horloge du jeu par **moteur**, pas par contexte.
- **Ressources** : `Resources.loadBatch`/`unloadBatch` sont comptés (`BatchManager`, une liste de chargements par nom) : une scène et un écran peuvent tenir le même lot. `finishedCurrentLoading()` et `GLResources.hasElementsToLoad()` disent si tout est prêt.
- **Focus de la fenêtre** : `ContextManager.hasFocusedWindow` (package-private, toutes les fenêtres de tous les contextes, vrai quand les périphériques réels sont ignorés : kit).
- **Transitions** : `ScreenFade2D` (changement de salle, laissé tel quel).
- **Écrits à la main aujourd'hui** : `PauseMenu` et `RoomScene` d'Historia (`pause != null` testé partout), `LuaPlatformer2D` (Échap, M, texte qui pulse), `Duel2D.pauseWhile` (manette débranchée, garde sa forme).
- **Tests existants** : `InputFocusTest`, `MenuActionsTest`, `GUIGroupTest`, `SceneRegistryTest` ; kit : `SceneLifecycleGLTest`, `SceneBatchesGLTest`, `TextMenuGLTest`, `TextFieldGLTest`, `ScreenFade2DGLTest`, `HeadlessInputsTest`.
- **Ailleurs** (modèle commun) : une pile, entrées à l'écran du dessus, dessin de bas en haut (XNA `GameScreen`), ouvertures et fermetures différées (SFML), restauration des entrées au retour (écueil de CommonUI).

## Décisions
1. **Une pile par scène** (`Scene.screens()`), fermée avec elle, avant `Scene.unload()`. Pas de pile de scènes.
2. **Changements différés** : ouvrir et fermer sont des demandes, appliquées dans leur ordre une fois par tick, après l'`update` de la scène et de l'écran du dessus. La même touche ne peut donc pas ouvrir puis fermer.
3. **Un écran s'ouvre une fois** : ouvrir une instance déjà ouverte ou déjà fermée lève `IllegalStateException` ; un écran fermé n'est pas rouvert, on en crée un autre. Fermer un écran du milieu est permis.
4. **Entrées par lecteur** : le gestionnaire sait quel écran est au-dessus et qui lit (posé par le moteur autour des `update`). Tout ce qui n'est pas l'écran du dessus ne voit rien, comme sous un focus ; les `EngineActions` restent vues. Le focus (console, `TextField`) passe avant. Aucun changement pour `GUIGroup`, `TextMenu`, `TextField`.
5. **Un changement d'écran du dessus oublie** les fronts du tick, la mémoire des appuis (`pressedWithin`) et les durées (`heldTime`) : l'Espace qui valide « Reprendre » n'est pas un saut. Une touche encore tenue se lit tenue (`getState`) : le joueur qui garde une direction repart aussitôt.
6. **Sous un écran** : `Scene.update()` et `postUpdate()` tournent toujours, sans entrées ; un écran couvert est dessiné mais pas mis à jour. `setHidesBelow(true)` : les **écrans** du dessous ne sont pas dessinés (options par-dessus une pause) ; la scène l'est toujours.
7. **Pause par écran** : `setPausesGame(boolean)`, vrai par défaut. La pile tient une seule pause nommée tant qu'un écran ouvert la demande ; son nom porte le contexte (`mightylib:screens/<contexte>`), car l'horloge est commune aux contextes du moteur. Elle ne lève jamais celle d'un autre (console, manette perdue).
8. **Ressources** : `getInvolvedBatch()` de l'écran, tenus de l'ouverture à la fermeture. Pas encore prêts : entrées et pause prises tout de suite, `launch` et dessin une fois chargés ; fermé avant, il ne se lance jamais.
9. **Noms** : package `scenes.screen` (`EXPERIMENTAL`) ; `Screen` (abstraite, extensible, une `IView`), `ScreenStack` (`final`), `MenuScreen` (`final` : titre et message facultatifs, entrées ; pause et confirmation).
10. **Registre facultatif** : `registry.screens()`, comme les scènes (identifiant, classe, fabrique, description, `replace` par un plugin plus tardif) ; `screens().open(Identifier)` ; commande `screen`.
11. **Transitions** : voile en fondu et glissement depuis un bord, en temps réel, aucune par défaut. Les entrées et la pause changent tout de suite, l'animation n'est que visuelle ; un écran qui se ferme est dessiné sans être mis à jour jusqu'à la fin de son glissement. Pas de fondu d'un écran entier (il demande une image de plus).
12. **Pause en une ligne** : `screens().setPauseScreen(fabrique)` ouvre l'écran donné sur `MenuActions.PAUSE` (nouvelle action : Échap et Start) quand aucun écran n'est ouvert ; `setPausesOnFocusLost(true)` (faux par défaut) l'ouvre aussi quand le jeu perd le focus. Le retour du focus ne ferme rien. `WindowContext.isFocused()` et `Context.isFocused()` publics ; une sous-fenêtre du même contexte ou la console détachée garde le focus au jeu.
13. **Fermer** : `MenuActions.BACK` appelle `Screen.back()`, qui ferme l'écran par défaut (redéfinissable, `setClosesOnBack(false)`) ; l'écran de pause se ferme aussi sur `PAUSE`.
14. **Plusieurs joueurs** : tout le monde conduit l'écran par défaut ; `setInputs(player(n))` le réserve à un joueur.
15. **Manette débranchée** : reste écrite par le jeu (pauses nommées, modèle `Duel2D`).
16. **Démo** : la pause de `LuaPlatformer2D` passe à `MenuScreen` ; zone `screens` dans `GUIWidgets2D`.

## Étapes
Une par commit. Aucune ne se fusionne seule, sauf l'étape 1 (sans effet tant qu'aucun écran n'existe).

1. **Entrées par lecteur** (`inputs/InputManager`, `KeyboardManager`, `MouseManager`, accès interne `inputs`).
   - Un écran du dessus (objet, `null` = la scène) et un lecteur courant ; caché si les deux diffèrent. Portée `try` qui rétablit le lecteur, même sur une exception.
   - Changement de l'écran du dessus : mêmes abandons que `focusChanged`, plus la décision 5. `updateInputs` note les appuis pour l'écran du dessus.
   - Tests : `InputLayersTest` (action, axe, touche brute et souris cachées à la scène, vues par l'écran, action du moteur vue par les deux, focus par-dessus un écran, fronts, mémoire et durées oubliés dans les deux sens, touche tenue lue tenue, vue d'un joueur) ; `InputFocusTest` et `MenuActionsTest` inchangés.
2. **Pile, sans GL** (`scenes/screen/ScreenStack`, `Screen`, accès interne vers `Scene`).
   - Demandes en file, appliquées après les `update` (`SceneManager.update`) ; `open`, `close(écran)`, `closeAll`, `top`, `screens()` (copie), `isOpen` ; accroches `launch`, `update`, `display`, `unload`, `onCovered`, `onUncovered`.
   - Pause nommée (décision 7) ; tout fermé avant `closeScheduled` et `unload` d'une scène quittée, et à l'arrêt.
   - Une demande faite par une accroche pendant l'application s'ajoute à la suite du même passage. Ouvrir avant la fin du chargement de la scène : la demande attend son `launch`.
   - Tests : `ScreenStackTest` (ordre, demandes pendant une accroche, fermeture du milieu, écran rouvert refusé, pause tenue et levée une seule fois, pause d'un autre intacte, deux contextes, scène quittée, exception d'une accroche).
3. **Vue, dessin et ressources** (`Screen`, `Scene.setAndDisplayRealScene`, `Scene.displayByManager`).
   - `Screen` est une `IView` : ses caméras (`screenCamera2D`, `camera2D`), son lot 2D à la demande, son `debugDraw`, l'espace de couleur de la scène ; ni lumière, ni découpe, ni effets.
   - Dessin sur la surface virtuelle après les effets plein écran, avant la passe finale ; une scène sans surface virtuelle : à la fin de son `display` (modèle : `debugDrawn`). Lot de la scène vidé avant, état GL (ciseaux) rendu.
   - Lots de l'écran (décision 8).
   - Tests du kit : `ScreenStackGLTest` (pixels : écran au-dessus de la scène, sous-écran caché par `setHidesBelow`, effets plein écran sans effet sur l'écran, scène sans surface virtuelle ; lot partagé avec la scène encore chargé après la fermeture ; fermé pendant son chargement ; `assertNoLeak`) ; aucune allocation par tick ni dessin sans écran ouvert.
4. **Groupe de l'écran** : `Screen.group()`, un `GUIGroup` créé à la demande, mis à jour, dessiné, libéré et rendu actif ou inactif par l'écran ; `back()` (décision 13), `setInputs` (décision 14).
   - Le lecteur est posé **avant** `setActive(true)` : le groupe y lit ce qui est tenu.
   - Tests : `TextField` d'un écran (Échap sort de la saisie, l'Échap suivant ferme l'écran), sélection gardée sous une confirmation, clic qui ferme sans agir dessous.
5. **Pause et focus** : `MenuActions.PAUSE` (`EnginePlugin`), `setPauseScreen`, `setPausesOnFocusLost`, `Context.isFocused`, `WindowContext.isFocused`.
   - La scène ne lit plus Échap elle-même quand elle a un écran de pause. Ouverture sur perte de focus seulement au passage « avait » → « n'a plus », jamais pendant un chargement ni si un écran est ouvert.
   - Le kit simule le focus (`SceneRunner`), les moteurs du kit l'ayant toujours sinon.
   - Tests : Échap ouvre puis ferme, Start aussi, perte et retour du focus, focus passé à une sous-fenêtre.
6. **`MenuScreen`** : titre, message, entrées (`add(libellé, rappel)`), style, police, placement centré, voile noir à 60 % par défaut ; `TextMenu.setActive` ajouté s'il le faut. Une entrée ferme l'écran avant son rappel, sauf demande contraire.
   - Tests : pause (Reprendre, Quitter), confirmation ouverte par une entrée, clavier seul, manette seule, souris seule.
7. **Transitions, registre, commande** : `setVeil(couleur, secondes)`, `setSlide(EDirection, secondes)` (caméras de l'écran décalées, voile fixe ; la souris suit car elle passe par la caméra) ; `ScreenRegistry` et `ScreensSection` sur le modèle de `SceneRegistry` et `ScenesSection` ; commande `screen` (`DEV`) : liste de la pile, `screen open <identifiant>`, `screen close [all]`, détail dans les `data`.
   - Tests : `ScreenRegistryTest`, commande sans moteur, glissement et voile aux instants 0, moitié, fin, fermeture pendant l'ouverture.
8. **Démo et manuel** (sections suivantes).
9. **Vérifications finales et docs** : suite complète, `scenario.py`, `manual.py build`, documents, « Bilan ».

## Démo et manuel
- `LuaPlatformer2D` : la pause par `setPauseScreen` (Reprendre, Menu de la démo) à la place d'Échap, M et du texte qui pulse ; aide des touches à jour.
- `GUIWidgets2D`, zone `screens` : ouvrir une pile (menu, confirmation, options qui cachent le menu), un écran sans pause pendant que le carré bouge, un glissement par bord, un écran qui charge son propre lot. Si la scène devient trop grosse, la zone va dans `scenes/gui/ScreensZone`.
- Exemple `PauseMenu` de `manual/examples` avec son test, guide `manual/en/guides/screens.md` (écran de pause en une ligne, écran écrit par le jeu, pile, pause ou non, ressources, mod qui remplace un écran), liens depuis `text-menus.md`, `gui-navigation.md` et `game-time.md`.

## Documents à mettre à jour à la fin
- `docs/architecture/ecrans.md` (nouveau, et sa ligne dans `index.md`) ; `scenes.md`, `entrees.md` (lecteur courant, `MenuActions.PAUSE`), `gui.md`, `temps.md` (pause des écrans), `contextes-fenetres.md` (`isFocused`), `demo.md`, `kit-de-test.md`, `api-publique.md`.
- `docs/decisions.md` : pile par scène plutôt que pile de scènes, entrées par lecteur, changements différés, écran qui tient ses lots.
- `docs/debug-tools.md` : commande `screen`. `docs/tests.md` : nouveaux tests. Listes à compléter : `ExtensibleClasses` (`Screen`), `module-info.java`.
- `docs/limites.md` : voir « Hors périmètre ». `docs/current.md` : ligne de l'objectif retirée ; vérifier la phrase « Modèle retenu ».
- Jeux, `docs/notes-moteur.md`, marqué « (moteur, branche `feature/screen-stack`) », moteur à réinstaller par le jeu : Historia (section « Interface » : `PauseMenu` et ses tests `pause != null` remplacés par `setPauseScreen` et `MenuScreen`), Dualz (section « Pause » : même chose ; le piège de `heldTime` sous un menu pause disparaît, la manette perdue ne change pas).
- Boîtes `manques-moteur.md` des deux jeux : vides au 2026-12-26, rien à en retirer ; les relire.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Options déclarées, réglages d'affichage, écran d'options, crédits : objectifs suivants de `current.md`.
- Fondu d'un écran entier, écrans dans une sous-fenêtre (`WindowView`), écrans ouverts depuis Lua, son coupé quand la fenêtre n'a pas le focus : à noter dans `limites.md` (sections « GUI », « Scripts », « Son »).
- Message qui ne prend pas les entrées (succès, sauvegarde en cours) : ce n'est pas un écran de la pile ; `later.md`, « Succès ».
- Volet pour un changement de salle : `limites.md`, si un jeu le demande.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A** : étapes 1 à 5, Opus 5.6, effort `high` (modèle des entrées, API durable, cycle de vie) ; étapes 6 à 9, Opus 5.6, effort `medium` (assemblage, démo, manuel, docs).
- **Discussion B** : Opus 5.6, effort `high` (gros diff à relire au regard de ce plan, surtout les entrées et la libération des ressources).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/ecrans-superposes.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/screen-stack`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`LuaPlatformer2D` : Échap et Start ouvrent et ferment la pause, Alt+Tab si le réglage est mis ; `GUIWidgets2D`, zone `screens` : pile à la manette seule, glissements sans saccade). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/screen-stack`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Étapes 1 à 9 faites, une par commit, plus un correctif d'allocation. Documents, notes des deux jeux (`docs/notes-moteur.md` d'Historia et de Dualz, non commitées chez eux) écrits ; leurs `manques-moteur.md` sont vides.

### Écarts au plan
- **`TextField` changé** (décision 4 : « aucun changement ») : il lit la souris brute, donc un champ de la scène prenait un clic fait sur un écran posé dessus. Il ne commence plus de saisie quand son lecteur n'est pas au-dessus.
- **Ajouts à l'API** : `setPauseScreen(Identifier)` (un mod remplace la pause), `removePauseScreen()` (`setPauseScreen(null)` serait ambigu entre les deux formes), `setVeil(couleur)` sans durée, `TextMenu.setActive`/`isActive`/`height()` (centrer et couvrir un menu), et dans le kit `SceneRunner.focus`, `focusMainWindow`, `loseFocus` (une fenêtre cachée n'a jamais le focus du système).
- **`SceneRegistry` remanié** : sa recherche par nom est partagée avec `ScreenRegistry` par `utils/internal/IdentifierNames`.
- **`setVeil` et `setSlide` rendent `Screen`** : sur un `MenuScreen` en chaîne, ses propres réglages s'appellent avant.
- **Correctif hors étape** : `GamepadManager.getButton` et `buttonPressed` créaient un itérateur par lecture, effacé en général par la JVM mais pas toujours : `ValueSelectorGLTest.anUpdateAllocatesNothing` a échoué une fois dans la suite complète. Lecture par index.

### Limites notées dans `limites.md`
Attente de tout chargement en cours (pas des seuls lots de l'écran), relâchement qui traverse un écran, gestionnaire d'entrées écrit par un jeu sans lecteurs, et les points de « Hors périmètre ».

### Vérifié
- Suite complète sur `3bd2c1ad` : bibliothèque (4 837 tests) et kit (581) lancés, un seul échec, l'allocation ci-dessus, qui a arrêté Maven avant la démo et les exemples. Sur `d2ab6b09` (le correctif) : tests des entrées de la bibliothèque (230), `ValueSelectorGLTest`, tous ceux de la démo (391) et des exemples (90), sans échec ; les tests d'allocation de la GUI passent aussi avec `-XX:-DoEscapeAnalysis`. La suite n'a pas été relancée d'un seul tenant : le CI le fera.
- `scenario.py` sur `d2ab6b09` : pause de `LuaPlatformer2D` par Échap (`screen`, `time`), pile et options de la zone `screens`, commande `screen`, `leakcheck` des deux scènes sans fuite, aucun problème au journal.
- `manual.py build` et `tools/tests` (229) passent ; après la construction, seul `PauseMenu` a changé (ses régions), `PauseMenuTest` relancé.
- Couverture non mesurée ici : plancher à revoir d'après la valeur du CI.

### À vérifier à la main
- `LuaPlatformer2D` : Échap puis Start d'une manette ouvrent et ferment la pause ; « Resume » validé par Espace ne fait pas sauter le joueur ; « Menu of the demo » revient au menu.
- Alt+Tab avec `setPausesOnFocusLost(true)` (exemple `PauseMenu`, aucune scène de la démo ne le met) : la pause s'ouvre, le retour ne la ferme pas. Le focus réel de Windows n'est testé que simulé.
- `GUIWidgets2D`, zone `screens` (`zone screens`) : toute la pile à la manette seule (menu, confirmation, options), glissement par chaque bord sans saccade, carré qui continue sous l'écran sans pause.
