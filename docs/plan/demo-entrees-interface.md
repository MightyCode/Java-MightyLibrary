# Plan : démo, entrées et interface (`Inputs2D`, `Gamepads2D`, `GUIWidgets2D`, `Sound2D`)

**Statut : à valider** (2026-12-15). Premier objectif de `current.md` (« Démo : scènes regroupées par thème », « Entrées et interface »). Aucune ligne de `manques-moteur.md` d'Historia ne touche le sujet (fichier vide au 2026-12-15).

Décisions prises :
- zones d'écran pour les scènes à interface fixe (`DemoZones.screen`) ;
- zone courante mise en avant par un cadre et son titre, rien d'atténué ;
- toutes les zones réagissent aux entrées, la mise en avant n'est que visuelle ;
- `Inputs2D` en trois zones à lignes compactes (`actions`, `axes`, `keyboard`) ;
- `Gamepads2D` : la zone `players` ne garde que les carrés de `GamepadScene` ;
- `Sound2D` a sa propre source positionnelle (aller-retour, slider de volume) ; `GUIWidgets2D` garde son carré interpolé et secoué, sans son ;
- le champ de texte devient la zone `textfield` de `GUIWidgets2D` (groupe `GUI_SOUND`).

## Pour démarrer
- Lire : `docs/current.md` (objectif « Entrées et interface »), `docs/architecture/demo.md` (zones, aide, `DemoScenesTest`), `docs/decisions.md` lignes « Démo : » (fin de la section « Kit de test et tests »), `docs/limites.md` section « Démo » (« Aide en double », « Zone courante non exposée aux scènes »), `docs/architecture/gui.md` (le GUI dessine sur `screenCamera2D()`, `TextField` et focus), `docs/architecture/entrees.md` (manettes, « Caméra 2D pilotée »).
- Branche de sujet depuis `dev` : `feature/demo-inputs-gui`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Scènes (`demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/`), toutes à interface fixe (aucune caméra libre : exceptions « interface fixe, saisie de texte, test d'entrées » de `CLAUDE.md`) :
- `InputSimulationScene` (167 lignes, groupe `INPUT`) : état de chaque action tick par tick (classe `Followed` : tenue, appuis, relâches avec leur tick, valeur, simulée) et de chaque axe, deux colonnes de 24 lignes en 16 px ; un texte d'aide en haut, double de son `DemoHelp` (commandes `input …`).
- `KeyboardLayoutScene` (116, `INPUT`) : touches tenues (`KEY_CONSTANTS` : noms des `GLFW_KEY_*` lus par réflexion → `KeyboardManager.keyLabel`) et texte tapé (`getTypedText`, 40 caractères gardés) ; pas de `DemoHelp`, « ESC: menu » dans son texte.
- `GamepadFeatures2D` (302, `INPUT`, dans `SEPARATE`) : texte des manettes (modèle, capacités, boutons par étiquette, vibrations), viseur mû par le gyroscope (centre à 75 % × 40 % de l'écran), pavé tactile et doigts (centre à 75 % × 75 %), couleur de la LED ; logique sans GL dans sa classe `Controls` (`GamepadFeatures2DTest`). Nommée par `manual/en/guides/gamepads.md` (l. 123), `docs/tests.md`, `docs/debug-tools.md` et la note « Manettes » du `docs/notes-moteur.md` d'Historia (l. 32).
- `GamepadScene` (155, `INPUT`) : un carré par joueur (4 au plus) mû par les sticks (droit plus vite), gâchette droite = plus grand, `SOUTH` = blanc ; texte des manettes avec boutons et axes ; pas de `DemoHelp`. Nommée par `docs/debug-tools.md`.
- `GUIWidgetsScene` (267, `GUI_SOUND`) : `EnumSelector` du type d'interpolation (relance l'aller-retour), sliders de taille, d'amplitude (verticale) et de volume, carré qui va et vient entre x = 200 et 1000 (`FloatTweening`), secoué par Entrée (`Shaking2D`) ; son positionnel (`ISoundSource` « chime » qui suit le carré, écouteur au centre, `toSoundSpace`, `SOUND_DEPTH`). Nommée par `docs/architecture/entrees.md`.
- `TextFieldScene2D` (109, groupe `INPUT`) : un `TextField`, compteurs de changements et de validations, dernière valeur validée, touche qui a rendu le focus, Entrée vue par la scène ; curseur de la souris montré. Nommée par `entrees.md`, `gui.md`, `debug-tools.md`.
- `SoundFormatsScene` (139, `GUI_SOUND`, dans `SEPARATE`) : le même son en ogg, wav, mp3, flac (`SoundData`), joué au survol de sa ligne ou par Entrée ; aide en français dans la scène, pas de `DemoHelp`.
- Outils de la démo (`demo/…/main/`) : `DemoZones` (zones d'un monde ; `of(scene, freeCamera)` exige la caméra libre, `goTo` cadre la caméra par `DemoZoneList.Frame` ; titres en `Text` du monde ; commande `demo:zone`), `DemoZoneList` (sans GL : déclarées, posées, suivante/précédente, `TitleOf`, `Frame` ; `DemoZonesTest`), `DemoHelp`/`DemoHelpText` (ligne `ZONES` : « Page Down and Page Up go to the next and the previous zone (command zone <name>) »), `DemoCamera`. Le GUI (`GUI`, sliders, `TextField`) dessine en pixels virtuels sur `screenCamera2D()`.
- `DemoScenesTest` : ces sept scènes sont dans `PENDING` (objectif `INPUT_AND_GUI`) ; `SEPARATE` nomme `GamepadFeatures2D` et `SoundFormatsScene` (clés et raisons à revoir). Les groupes `INPUT` et `GUI_SOUND` ne contiennent que ces sept scènes.
- Aucune de ces scènes dans `SmokeCases` ; le test de fumée les lance toutes (une zone déclarée jamais posée l'y fait échouer).
- Taille virtuelle de la démo : 1280 × 720 d'après les constantes des scènes, à confirmer au début (`?gl summary`).

Comparaison : Godot sépare un « Control Gallery » (tous les contrôles sur un écran fixe, chacun étiqueté, modèle des galeries de GTK) et une « Joypads demo » (outil de test des manettes) ; Bevy a de petits exemples séparés (`keyboard_input`, `gamepad_input`, `text_input`), qui sont des exemples d'API (chez nous : `manual/examples`). Notre cible est la galerie : un écran fixe découpé en régions titrées.

## Décisions
- **Zones d'écran** : `DemoZones.screen(scene)` pour une scène à interface fixe, à côté de `DemoZones.of(scene, freeCamera)` : zones en pixels virtuels sur `screenCamera2D()`, titre au-dessus de chaque région (même taille, même écart que le mode monde, en pixels) ; Page Down/Page Up et `zone <nom>` mettent en avant la zone courante au lieu de cadrer la caméra ; même déclaration dans `DemoScenes` (`.zone(nom, ligne)`), même commande (réponse : « Zone <nom> highlighted » ; `data` : la zone, plus `mode` = `world` ou `screen`, aussi dans la liste), même ligne d'aide. Une zone d'écran qui sort de la fenêtre virtuelle : `IllegalArgumentException` à `place`. Pourquoi : le GUI dessine sur `screenCamera2D()`, et dans les scènes d'entrées une caméra libre volerait ce qu'on teste (Z Q S D, molette, clics) ; des pages sont refusées par `decisions.md`.
- **Mise en avant** : un cadre de couleur vive (2 px) autour de la région courante et son titre de la même couleur ; les autres zones restent telles quelles (on compare sans rien cacher). Aucune zone courante au lancement, comme le mode monde.
- **Toutes les zones travaillent** à chaque image, la mise en avant n'est que visuelle (comme `DevTools2D`) ; la limite « Zone courante non exposée aux scènes » reste dans `limites.md`.
- **`Inputs2D`** (`INPUT`, `TESTBED`) en trois zones : `actions` (à gauche, une ligne compacte par action, ex. `> move_right_2d  held 12  ↓3@120 ↑2@118  0.00  sim` ; si ↓ ↑ manquent à la police par défaut, `p3@120 r2@118`), `axes` et `keyboard` (touches tenues : position → étiquette du système, texte tapé) à droite. Le tick courant reste affiché (en tête de `actions`).
- **`Gamepads2D`** (`INPUT`, `TESTBED`, reste dans `SEPARATE`) : zones `pads` (texte des manettes de `GamepadFeatures2D`), `sensors` (viseur du gyroscope, pavé tactile et doigts) et `players` (quatre carrés mus par les sticks, étiquetés par leur joueur ; la liste des boutons et axes de `GamepadScene` disparaît, doublon de `pads`). `SOUTH` à la fois vibre et blanchit le carré : voulu.
- **`GUIWidgets2D`** (`GUI_SOUND`, `TESTBED`) : zones `widgets` (sélecteur d'interpolation, sliders de taille et d'amplitude, carré interpolé et secoué par Entrée, sans son ni slider de volume) et `textfield` (le champ et ses compteurs). Tant que le champ a le focus, la scène ne voit aucune touche (Page Down compris) : c'est ce que la zone montre.
- **`Sound2D`** (`GUI_SOUND`, `TESTBED`, reste dans `SEPARATE`) : zones `formats` (les quatre formats, survol ou Entrée) et `positional` (une source « chime » qui fait l'aller-retour, interpolation simple, écouteur au centre de la zone, slider de volume). L'aide en français passe dans `DemoHelp`, en anglais.
- **Raisons de `SEPARATE`** réécrites : `Gamepads2D` (« needs a gamepad, a fixed interface per gamepad: apart from the actions and the keyboard ») ; `Sound2D` (« a scene to listen to, apart from the widgets to look at »).

## Étapes
Une étape = un commit, dans l'ordre. Commit 0 : ce plan tel quel.

1. **Zones d'écran dans `DemoZones`** (`demo/…/main/DemoZones.java`, `DemoZoneList.java`, `demo/src/test/…/main/DemoZonesTest.java`).
   - `DemoZones.screen(Scene)` : sans caméra ; garde le mode (`world`/`screen`) ; titres et cadre dessinés sur `screenCamera2D()` (`setReferenceCamera`), tailles en pixels virtuels ; `display()` les dessine (la scène l'appelle après son interface, avant `demoHelp.display()`).
   - `goTo` : mode monde inchangé ; mode écran = zone courante mise en avant (cadre de quatre rectangles `colorShape2D` montrés autour d'elle, titre recoloré, l'ancien remis).
   - Logique sans GL dans `DemoZoneList` : rectangles du cadre d'une zone (`OutlineOf(zone, épaisseur)`, autour de la zone et de son titre), zone hors de la fenêtre virtuelle refusée (`checkInside(largeur, hauteur)` ou équivalent).
   - Commande : message et `mode` dans les `data`.
   - Tests JUnit : cadre d'une zone (quatre rectangles, positions), zone hors de l'écran refusée, `mode` rendu par la commande si testable sans GL (sinon par l'étape 2 en jeu).
   - Fusionnable seule (aucune scène ne l'utilise encore), mais à garder avec l'étape 2.
2. **`Inputs2D`** : `git mv InputSimulationScene.java Inputs2D.java` ; le contenu de `KeyboardLayoutScene` (noms des touches, texte tapé) entre comme zone `keyboard`, `KeyboardLayoutScene` supprimée. Lignes compactes produites par une méthode statique sans GL (testée : `Inputs2DTest`, format d'une action tenue, relâchée, simulée). Texte d'aide en double et « ESC: menu » retirés (`DemoHelp` : commandes `input key hold D`, `input scroll 3`, `input ENTER`, et celle qui simule du texte tapé si `debug-tools.md` en décrit une). `DemoScenes` : entrée `Inputs2D` (description, zones), deux entrées retirées. `DemoScenesTest` : lignes `PENDING` retirées. Vérifier : `python tools/scenario.py "scene Inputs2D" wait-loaded "input key hold D" "zone keyboard" "?zone" "?gl summary"`.
3. **`Gamepads2D`** : `git mv GamepadFeatures2D.java Gamepads2D.java`, `GamepadFeatures2DTest` → `Gamepads2DTest` ; zones `pads`, `sensors`, `players` (centres de `Controls` et du pavé recalculés dans leur zone ; carrés de `GamepadScene` bornés à la zone `players`) ; `GamepadScene` supprimée ; `DemoScenes`, `PENDING` retirées, clé et raison de `SEPARATE`. `manual/en/guides/gamepads.md` (l. 123, et sa traduction française si elle nomme la scène). Vérifier : `python tools/scenario.py "scene Gamepads2D" wait-loaded "gamepad connect --type ps5" "zone players" "?gl summary"`.
4. **`GUIWidgets2D`** : `git mv GUIWidgetsScene.java GUIWidgets2D.java` ; son positionnel et slider de volume retirés ; `TextFieldScene2D` entre comme zone `textfield`, puis supprimée ; `DemoScenes`, `PENDING`. Vérifier : `python tools/scenario.py "scene GUIWidgets2D" wait-loaded "zone textfield" "?gl summary"`, puis `leakcheck GUIWidgets2D`.
5. **`Sound2D`** : `git mv SoundFormatsScene.java Sound2D.java` ; zone `positional` (code repris de `GUIWidgetsScene` : source, `toSoundSpace`, `SOUND_DEPTH`, volume) ; aide passée à `DemoHelp` ; `DemoScenes`, `PENDING` (dernière ligne de l'objectif : le bloc `INPUT_AND_GUI` et sa constante disparaissent), clé et raison de `SEPARATE`. Vérifier : `python tools/scenario.py "scene Sound2D" wait-loaded "?resources SoundData" "zone positional" "?gl summary"` et `leakcheck Sound2D`.
6. **Docs et vérification finale** : documents listés plus bas ; suite complète (`mvn -o -q test`), `scenario.py` sur les quatre scènes (avec `leakcheck`), `python tools/manual.py build` (page des scènes générée). Notes pour Historia.

## Démo
- Aucune scène nouvelle : quatre scènes restent (`Inputs2D`, `Gamepads2D`, `GUIWidgets2D`, `Sound2D`), trois sont supprimées (`KeyboardLayoutScene`, `GamepadScene`, `TextFieldScene2D`). Total : 58 → 55 scènes.
- Chaque scène garde ou reçoit son `DemoHelp` (touches, commandes, ligne des zones ajoutée seule).
- Pas d'exemple du manuel à ajouter (`GamepadFeedback` couvre l'API des manettes).

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : zones d'écran (`DemoZones.screen`, mise en avant, refus hors de l'écran, `mode` de la commande) ; liste des scènes à zones (ajouter les quatre).
- `docs/architecture/entrees.md` et `docs/architecture/gui.md` : noms des scènes (`Inputs2D` zone `keyboard`, `GUIWidgets2D` zone `textfield`, `Gamepads2D`).
- `docs/debug-tools.md` : `GamepadScene`, `GamepadFeatures2D`, `TextFieldScene2D` → nouveaux noms et zones.
- `docs/decisions.md` : ligne « Démo : des zones dans un seul monde, pas de pages » complétée (une scène à interface fixe a des zones d'écran, mises en avant au lieu d'être cadrées).
- `CLAUDE.md` : règle de la caméra de la démo, exceptions : « (zones : `DemoZones.screen`) ».
- `docs/tests.md` : `Gamepads2DTest`, `Inputs2DTest`, cas d'écran de `DemoZonesTest`.
- `docs/limites.md` : « Zone courante non exposée aux scènes » couvre aussi les zones d'écran ; « Aide en double » sans les scènes de cet objectif.
- `docs/current.md` : objectif « Entrées et interface » supprimé ; nombre de scènes du cadrage mis à jour (55 au jour de la fusion).
- Historia, `docs/notes-moteur.md` l. 32 (note « Manettes ») : `GamepadFeatures2D` → `Gamepads2D` (moteur, branche `feature/demo-inputs-gui`).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Exposer la zone courante aux scènes (`limites.md`, « Zone courante non exposée aux scènes »).
- `DemoHelp`/`DemoZones` dans la bibliothèque (`limites.md`, « Aide et zones dans la bibliothèque »).
- Plusieurs champs de texte, Tab et focus par composant (`later.md`).
- Libellés des touches dans les aides (`limites.md`, « Libellés des touches dans l'aide »).
- Les autres objectifs de `current.md`.

## Questions restantes
Aucune. À relever au début : taille virtuelle (`?gl summary`) et présence de ↓ ↑ dans la police par défaut.

## Modèles recommandés
- Discussion A, étape 1 (zones d'écran, petit modèle réutilisé par toutes les scènes fixes à venir) : Claude Opus 5.5, effort `high`.
- Discussion A, étapes 2 à 5 (fusions de scènes, mise en page, ressources libérées) : Claude Sonnet 5.5, effort `high` (mise en page et libération des ressources GL à ne pas rater).
- Discussion A, étape 6 (docs, suite complète) : Claude Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (diff de cinq scènes à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-entrees-interface.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-inputs-gui`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Inputs2D` : touches tenues et étiquettes sur un clavier AZERTY, texte tapé, Page Down qui encadre chaque zone ; `Gamepads2D` avec une vraie manette : vibrations, gyroscope, pavé, carrés des joueurs ; `GUIWidgets2D` : sliders, sélecteur, Entrée qui secoue, champ de texte et focus ; `Sound2D` : chaque format entendu, son qui passe de gauche à droite, volume). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-inputs-gui`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étape 1 : `DemoZones.screen(scene)` (zones en pixels virtuels sur `screenCamera2D()`, titre clair, zone courante mise en avant par un cadre orange de 2 px autour d'elle et de son titre, titre recoloré) ; `DemoZoneList.limitTo`, `BoundsOf`, `OutlineOf` ; zone qui sort de la fenêtre virtuelle refusée à `place` ; commande `zone` : « Zone <nom> highlighted », `mode` dans les `data` (liste et zone) ; règle `neverDrawn` de `DemoScenesTest` étendue à `DemoZones.screen`.
- Étape 2 : `Inputs2D` (`actions`, `axes`, `keyboard`) ; `KeyboardLayoutScene` supprimée ; ligne compacte `Inputs2D.Followed.line` (`Inputs2DTest`).
- Étape 3 : `Gamepads2D` (`pads`, `sensors`, `players`) ; `GamepadScene` supprimée ; `Gamepads2DTest` ; page `gamepads` du manuel.
- Étape 4 : `GUIWidgets2D` (`widgets`, `textfield`) ; `TextFieldScene2D` supprimée.
- Étape 5 : `Sound2D` (`formats`, `positional`) ; `PENDING` sans l'objectif ; raisons de `SEPARATE` réécrites.
- Étape 6 : docs (liste du plan), note « Manettes » d'Historia.

### Écarts au plan et raison
- Taille virtuelle : 1280 × 720 (taille de fenêtre par défaut, aucune scène ne la change) ; ↓ ↑ présents dans `engineSans` : lignes `↓3@120 ↑2@118`.
- La ligne compacte est une méthode de la classe sans GL `Inputs2D.Followed` (état d'une action, `tick` puis `line`) plutôt qu'une méthode statique à huit arguments.
- `OutlineOf(zone, above, épaisseur)` prend la place du titre, comme `Frame`.
- Étiquettes des joueurs `P0` à `P3` : le numéro de joueur du moteur, celui que la zone `pads` écrit.
- Le rappel des boutons dans le texte de `Gamepads2D` est retiré (doublon de `DemoHelp`, limite « Aide en double »).
- `Gamepads2D` : la zone `sensors` a un fond pour la région du viseur (bornée à la zone, le pavé à droite).
- `GUIWidgets2D` : sliders sur `screenCamera2D()` (au lieu de `camera2D()`), textes réécrits seulement quand ils changent ; le lot `guiwidgets` (le seul son « chime ») est supprimé et « chime » passe au lot `soundformats` : sans cela `Sound2D` jouait le son de repli (vu par `sounds`).
- Aides : commandes ajoutées à `Inputs2D` (`input text "hello"`, `input move_right_2d 30`, `input axis look_right 0.5 60`, reprises de l'ancien texte), à `GUIWidgets2D` (`input mouse 300 560`, `input click`, `input text`) et à `Sound2D` (`resources SoundData`).
- La note d'Historia (`docs/notes-moteur.md`) est modifiée dans son dépôt, pas commitée.

### Vérifié et comment
- Tests : `DemoZonesTest`, `DemoScenesTest`, `Inputs2DTest`, `Gamepads2DTest` à chaque étape ; suite complète `mvn -o test` verte ; `manual.py build` et `python -m unittest discover -s tools/tests` (160) OK.
- En jeu (`scenario.py`) : `zone <nom>` et `?zone` (`mode` = `screen`, zone courante), Page Down puis Page Up ; `Inputs2D` : `input key hold W` → « W -> Z », `input text "azé"`, flèches dessinées ; `Gamepads2D` : manette virtuelle, `axis LEFT_X` et `RIGHT_TRIGGER` → carré au bord de sa zone, agrandi ; `GUIWidgets2D` : clic dans le champ, texte, Entrée → compteurs, focus rendu par Enter, Entrée vue par la scène ; `Sound2D` : survol et Entrée → ligne `>`, `sounds` : chime joué, chargé (sans repli), position qui avance, libéré au retour au menu ; `leakcheck` des quatre scènes sans fuite, 0 ERROR.

### À vérifier à la main
- `Inputs2D` : touches tenues et leurs étiquettes sur un clavier AZERTY, texte tapé, Page Down qui encadre chaque zone ; les lignes d'actions lisibles (largeur des colonnes).
- `Gamepads2D` avec une vraie manette : vibrations, gyroscope (viseur borné à sa région), pavé et doigts, carrés des joueurs.
- `GUIWidgets2D` : sliders, sélecteur, Entrée qui secoue, champ de texte et focus ; mise en page des deux zones.
- `Sound2D` : chaque format entendu, son qui passe de gauche à droite (casque), volume.
