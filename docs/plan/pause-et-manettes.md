# Pause, boutons tenus et manettes perdues

**Statut : validé (2026-12-26).** Vient de cinq manques de Dualz (`C:\Autres\Projet\Dualz\docs\manques-moteur.md`) : « Ouvrir l'écran de pause depuis le code », « Manette perdue et places », « Nom d'un bouton à montrer au joueur », « Relire le titre et le message d'un `MenuScreen` », « Appui qui ferme un écran ». Les deux autres (flash gris, damier) ont leur plan : `chargement-sans-flash.md`.

En bref : le bouton qui ferme un écran ou une scène n'agit plus sur ce qui suit ; le jeu ouvre sa pause par le code ; il sait qu'un joueur a perdu sa manette et comment nommer un bouton.

## 1. Pour démarrer
- Lire : `docs/architecture/ecrans.md`, `docs/architecture/entrees.md` (manettes, qui lit, joueurs, lecteurs), `docs/bonnes-pratiques.md` points 7, 14 et 16, `docs/limites.md` sections « GUI » et « Entrées et manettes ».
- Branche : `feature/pause-and-gamepads`, depuis `dev`. Indépendante de `feature/loading-without-flash`, sauf `SceneManager.changeScene`, que les deux touchent : si l'autre attend sa fusion, partir d'elle.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## 2. Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.

- **Pause** : `scenes/screen/ScreenStack`. `setPauseScreen(fabrique)` ; la méthode privée `openPause()` l'ouvre sur `MenuActions.PAUSE` ou à la perte du focus, si aucun écran n'est ouvert ni demandé. Le champ `pause` garde le seul écran que `PAUSE` referme (`isPause`, lu par `Screen.updateByStack` et `updateWhileLoading`). Un écran ouvert par `open` n'en est jamais un. Dualz ouvre une pause **avec son propre message** : rouvrir la fabrique ne suffit pas.
- **Bouton tenu** : `inputs/InputManager.setTopLayer` oublie appuis, durées et fronts du tick quand l'écran du dessus change, mais son commentaire le dit : « A key still held is read held ». `getState`, `getValue` et `isInput(Press)` rendent donc vrai dans la scène. Au changement de scène, rien n'est oublié.
- **Liaisons** : arbres d'`IAction` (`inputs/inputType/`) qui lisent une `IInputSource` (clavier, souris, manettes, schéma). La source est le bon endroit pour cacher une touche : l'action du jeu (tir) n'est pas celle du menu (validation), seul le bouton physique est commun.
- **Manettes** : `inputs/GamepadManager`, une place par joueur (`players`, trous permis). `onDisconnected` vide la place ; `onConnected` rend sa place à la manette qui revient, sinon la première libre, si `isAutoAssign`. Rien ne dit qu'une place a été perdue.
- **Noms** : `KeyboardManager.keyLabel` pour le clavier ; `Gamepad.buttonLabel` rend un `EGamepadButtonLabel` sans texte, `UNKNOWN` hors des quatre boutons de façade ; `Gamepad.buttonName` rend un nom technique (`"START"`).
- **`MenuScreen`** : `setTitle`, `setMessage` sans lecture. Commande `screen` : `utils/enginecommand/internal/ScreenGenCom`.
- **Tests** : `InputLayersTest`, `PlayerInputsTest`, `InputPlayersTest`, `GamepadManagerTest`, `GamepadSlotsTest`, `GamepadModelTest` (avec `FakeGamepadSource`, `TestInputs`), `ScreenStackTest` (`FakeScreenHost`) ; kit : `PauseScreenGLTest`, `MenuScreenGLTest`, `HeadlessInputsTest`.
- **Ailleurs** : Unreal ignore sur option les touches tenues jusqu'à leur relâchement (`bIgnoreAllPressedKeysUntilRelease`, avec des bugs connus quand un contexte est ajouté touche tenue) ; Unity ne déclenche pas par défaut un bouton déjà tenu quand on active ses actions, et a un événement « périphérique perdu » par joueur.

## 3. Décisions
Prises avec l'utilisateur (2026-12-26) :
1. **Seul le bouton qui ferme est caché** : les entrées de validation, de retour et de pause encore tenues à la fermeture d'un écran, jusqu'à leur relâchement. Une direction tenue continue d'agir. Automatique.
2. **Même règle au changement de scène.**
3. **Manette perdue : un état qui dure**, pas un signal d'un tick.
4. **Resserrer les places : une méthode que le jeu appelle**, jamais automatique.

Déduites, confirmées avec le plan :

5. **Le clic compte comme une validation** (`MenuActions.CLICK`) : cliquer sur « Reprendre » ne tire pas non plus.
6. **Deux façons d'ouvrir la pause** : `openPause()`, celle de la scène ; `openPause(écran)`, un écran donné, refermé par Start comme elle.
7. **L'état « manette perdue » s'oublie aussi à la demande** : un joueur qui continue au clavier ne retrouvera pas de manette, et le jeu ne doit pas le remettre en pause sans fin.
8. **Les noms de boutons sont en anglais**, comme `keyLabel`, et suivent le modèle (« Options » sur PS5, « Menu » sur Xbox, « + » sur Switch). Les gâchettes aussi. Traduction avec le point « langues » de `later.md`.
9. **Pas d'aide toute faite pour l'écran d'arrivée** : Dualz n'en réécrit que deux morceaux, donnés par ce plan ; la limite reste notée, réduite.

## 4. Étapes (une par commit)

### Étape 1 — Le bouton qui ferme reste caché
- À la fermeture d'un écran (`setTopLayer`, quand la couche du dessus se retire) et au changement de scène (nouvel accès dans `InputsAccess`, appelé par `SceneManager.changeScene`) : relever les entrées physiques tenues qui alimentent `VALIDATE`, `BACK`, `PAUSE` et `CLICK`, par appareil. Piste : évaluer ces liaisons avec une source qui note ce qu'elle lit tenu ; elle suit alors les liaisons remplacées par un jeu.
- Une entrée relevée est lue relâchée par la scène et les écrans (`getState`, `getValue`, ancien état, durée), pour toutes les actions qui la lisent, donc aussi `inputReleased`. Elle redevient visible au tick qui suit son relâchement. Oubliée aussi si sa manette se débranche.
- Les actions du moteur vues sous le focus, les valeurs brutes et la console ne changent pas. Une simulation tenue de l'une de ces actions suit la même règle, sinon les tests d'un jeu ne la verraient pas.
- Une validation liée à un axe (gâchette) : lue à 0 jusqu'à repasser sous son seuil.
- Remplacer le commentaire de `setTopLayer`. L'ouverture d'un écran ne change pas.
- Tests (sans GL) : même bouton pour valider et tirer, au clavier, à la souris et à la manette ; direction tenue gardée ; relâché puis rappuyé = vu ; aucun `inputReleased` dans la scène ; deux joueurs, seul le bouton du premier est caché ; écran sur écran ; changement de scène ; manette débranchée pendant l'attente ; élément au déclencheur `Released` sous la souris (limite relevée dans `limites.md`).

### Étape 2 — Pause ouverte par le code, texte d'un menu
- `ScreenStack.openPause()` : ouvre la pause de la scène comme le ferait le joueur et la rend ; `null` si la scène n'en a pas, ou si un écran est ouvert ou demandé.
- `ScreenStack.openPause(T écran)` : comme `open`, et `MenuActions.PAUSE` le referme. L'état « est une pause » passe sur l'écran au lieu du champ unique.
- `MenuScreen.title()` et `message()` ; commande `screen` : `title` et `message` dans les `data`, le titre dans le message.
- Tests : `ScreenStackTest` (les deux formes, refus, pause de focus perdu inchangée), `PauseScreenGLTest`, `MenuScreenGLTest`, test de la commande.

### Étape 3 — Manette perdue, places resserrées
- `GamepadManager` : `isGamepadLost(joueur)`, vrai de la déconnexion de sa manette jusqu'à ce qu'une manette lui soit donnée ; `forgetLostGamepad(joueur)` ; `compactPlayers()`, les manettes gardent leur ordre et prennent les places 0, 1, 2… (schémas du clavier inchangés, tout état « perdue » oublié). `unassignPlayer` ne compte pas comme une perte.
- Commande `gamepad` : l'état des places perdues.
- Tests : `GamepadManagerTest` (perte, même manette qui revient, autre manette, joueur sans manette, `setAutoAssign(false)`, oubli, manette virtuelle, voyant du joueur après `compactPlayers`).

### Étape 4 — Nom d'un bouton
- `EGamepadButtonLabel.text()` (« A », « Cross »), `Gamepad.buttonText(bouton)` et `axisText(axe)` d'après le modèle, plus leurs formes statiques par `EGamepadType` à côté de `buttonLabel(type, bouton)`. Jamais vide : le nom courant (« Start », « Left trigger ») pour un modèle inconnu.
- Tests : `GamepadModelTest`, chaque bouton et chaque axe de chaque modèle a un texte.

### Étape 5 — Démo, manuel, documents
- Sections 5 et 6, bilan, vérifications complètes.

## 5. Démo et manuel
- Démo (lire `demo/CLAUDE.md`) : `Duel2D` met en pause quand un joueur perd sa manette (`openPause(écran)` avec son message, état oublié à la reprise) et nomme les boutons par `buttonText` ; l'action de tir partagée avec la validation montre l'étape 1. Pas de nouvelle scène.
- Manuel anglais : `guides/screens.md` (pause par le code, bouton caché), `guides/gamepads.md` (manette perdue, nom d'un bouton), `guides/local-multiplayer.md` (places resserrées). Compléter les exemples testés `PauseMenu` et `LocalMultiplayer`.

## 6. Documents à mettre à jour à la fin
- `architecture/ecrans.md`, `architecture/entrees.md` (lecteurs, manettes, joueurs), `architecture/scenes.md` (changement de scène).
- `decisions.md` : une ligne, seul le bouton qui ferme est caché, et pourquoi pas tout ce qui est tenu.
- `limites.md` : retirer « Relâchement qui traverse un écran » si l'étape 1 le lève ; réduire « Écran d'arrivée écrit par le jeu » (la perte est dite par le moteur ; reste la classe des places) et « Images des boutons » (le texte existe).
- `docs/tests.md`, `debug-tools.md` (commandes `screen` et `gamepad`), couverture si elle monte. `later.md`, `current.md`, `futur-discussion.md` : rien.
- Dualz : supprimer les cinq lignes de `docs/manques-moteur.md` ; dans `docs/notes-moteur.md`, dire ce qui remplace `ignoreHeldShots`, `watchGamepads`, `giveFirstGamepad`, `GamepadHelp` et `DuelScene.unplugged`, et qu'il faut **réinstaller le moteur**. Ce dépôt a des modifications non commitées de l'utilisateur : n'y toucher qu'à ces deux fichiers, sans commiter.
- Historia : une note dans `docs/notes-moteur.md` si sa pause ou son saut est concerné (même bouton pour valider et sauter).
- Supprimer ce plan (discussion B).

## 7. Hors périmètre
- Images des boutons, texte d'une action d'après sa liaison et le dernier appareil utilisé : `limites.md` et « Entrées : remappage et manettes » (`later.md`).
- Écran d'arrivée tout fait ; exposition à Lua : `limites.md`.

## 8. Questions restantes
Aucune.

## 9. Modèles recommandés
- Étape 1 : Opus 5.6, effort `high` (règle fine, plusieurs appareils et lecteurs).
- Étapes 2 à 5 : Sonnet 5.6, effort `medium` (API courtes, tests, documents).
- Discussion B : Opus 5.6, effort `medium`.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/pause-et-manettes.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet : `feature/pause-and-gamepads` (base : « Pour démarrer »). Premier commit : ce plan tel quel, sans l'autre plan de `docs/plan/`.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Duel2D` avec une vraie manette : débrancher en jeu, reprendre avec A tenu, noms des boutons de son modèle). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/pause-and-gamepads`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2026-12-26)
**Fait** : les cinq étapes, un commit chacune (l'étape 5 en deux : code de la démo et des exemples, puis manuel et documents). Notes écrites chez Dualz et Historia, sans commit chez eux.

**Écarts au plan et raison**
- `IInputSource.isGamepadAxisBeyond(axe, direction, seuil)`, méthode publique par défaut ajoutée : une liaison qui lit un axe comme un bouton doit dire son seuil, sinon une gâchette cachée ne se remontrerait qu'au repos complet.
- Un changement de scène oublie aussi la mémoire des appuis (`pressedWithin`) : même bouton, même défaut.
- `compactPlayers()` oublie aussi l'ancienne place des manettes débranchées : sinon une manette qui revient prendrait la place d'une autre ou laisserait un trou.
- C'est le périphérique qui est caché, pas le joueur : le bouton de validation qu'un autre joueur tient à l'instant de la fermeture l'est aussi. Les lectures directes de `Gamepad` et de `getButton` ne le sont jamais.
- L'exemple `GamepadFeedback` du manuel passe à `buttonText`.
- Fait dans un worktree, en parallèle de `feature/loading-without-flash` : les deux branches touchent `SceneManager.changeScene` (ici un seul appel, après le déchargement de l'ancienne scène) ; petit conflit possible à la seconde fusion.

**Vérifié**
Sur le commit `a2ea27f2` (seul ce bilan vient après) :
- suite complète `mvn -o -q test` : 5 999 tests, aucun échec ;
- `python -m unittest discover -s tools/tests` : 229 tests, aucun échec ;
- `python tools/manual.py build` : anglais et français construits, sans avertissement ;
- `scenario.py` sur `Duel2D` avec deux manettes virtuelles : manette perdue = `SeatLostScreen` ouvert et `lostPlayers: [0]`, Start le ferme avec le bouton de tir tenu ; aucune erreur, aucune fuite (`leakcheck`).
- Pas lancé : couverture (`tools/coverage.py`) et analyse (`tools/analyse.py`), donc le plancher n'est pas relevé ; pas de relecture du diff par un tiers (discussion B).

**À vérifier à la main** (`Duel2D`, avec une vraie manette)
- La débrancher pendant la manche : l'écran « Player N lost their gamepad » s'ouvre, le duel est figé. La rebrancher et tirer : la place est reprise, aucun obus ne part.
- Rouvrir ce cas et reprendre par Start, A encore tenu : rien ne tire avant que A soit relâché puis repressé ; une direction tenue bouge le tank tout de suite.
- Les noms des joueurs montrent le bouton de tir de son modèle (« A », « Cross », « B » sur une Nintendo).
