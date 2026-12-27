# Plan — Test d'acceptation « Options et menus du jeu » : la serre (`Greenhouse2D`)

**Statut : validé (2026-12-27).** Dernier objectif du gros point de `docs/current.md`. Un jeu échantillon de la démo dont les menus sont le jeu, d'un autre genre qu'Historia (plateformer) et Dualz (duel).

**Ce que l'acceptation prouve de plus que les tests par brique** : les briques ensemble, dans un rôle qu'aucune n'a eu. La grille est le terrain de jeu (600 éléments écrits par la démo, pas une liste d'options) ; les panneaux s'ouvrent pendant que le temps passe et leur contenu change sous la sélection ; deux écrans d'options différents montrent les mêmes déclarations, dont celles d'un second plugin.

## 1. Pour démarrer
- Lire : `docs/architecture/ecrans.md`, `options.md`, `gui.md` (`GUIGroup`, `ScrollArea`), `demo.md` (ligne `Throw2D`, le modèle), `demo/CLAUDE.md`, points 7, 14 et 16 de `docs/bonnes-pratiques.md`.
- Branche de sujet depuis `dev` : `feature/menus-acceptance`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## 2. Contexte : ce qui existe
Chemins abrégés : `ML` = `mightylib/src/main/java/io/github/mightycode/mightylib`, `DEMO` = `demo/src/main/java/io/github/mightycode/mightylibdemo`.

- **Écrans** (`ML/scenes/screen`) : `ScreenStack`, `Screen` (`setPausesGame(false)`, `setSlide`, `setInputs`, `onUncovered`), `MenuScreen`, `ConfirmOptionsScreen`, `OptionsScreen` (`final`, 916 lignes), registre `registry.screens()`.
- **Défaut 1, la pause sous un panneau** : `ScreenStack.updatePause`, `openPause()` et `openFocusLostScreen` ne font rien dès qu'un écran est ouvert (`top != null`), même s'il laisse le jeu tourner. Sous un panneau sans pause, ni Start ni la perte de focus n'arrêtent le jeu. Échap est à la fois `MenuActions.BACK` et `PAUSE` (`ML/main/EnginePlugin.java:229`) ; Start n'est que `PAUSE`. Sous un écran, `host.inputs()` ne lit plus rien (entrées cachées par lecteur) : il faut lire celles de l'écran du dessus (`Screen.drivers()`).
- **Défaut 2, les règles d'un écran d'options sont privées** : `OptionsScreen.choose`, `allows` et `setDefaults` (lignes 622 à 652). Un écran écrit par un jeu les recopie. `OptionDraft` (`ML/options`) a `set`, `reset`, `discard`, `apply`, `version`, pas « choisir comme le joueur ».
- **Défaut 3, le composant d'une option** : `registrations().optionWidget(type)` rend la fabrique ou `null` ; le repli en texte (`internal/EngineOptionWidgets.Fixed`) est interne, et `OptionsScreen.Row` retient à part qu'il ne se change pas (`fixed`).
- **GUI** (`ML/graphics/gui`) : `GUI` (accroches `bounds`, `display`, `navigate`, `tick`, `validated`), `GUIGroup` (voisins par la géométrie), `ScrollArea` (verticale, par lignes ; plusieurs éléments au même `top` font une ligne). Mesuré jusqu'ici : 500 éléments d'une colonne, sans GL (`ScrollAreaTest.hundredsOfElementsCostNoAllocationPerTick`). Élément écrit par la démo : `DEMO/scenes/gui/ColorSwatches.java`.
- **Modèle de jeu échantillon** : `DEMO/scenes/Throw2D.java` et `scenes/throwing/` (`ThrowLevel` sans GL, phases, tirages donnés), `Throw2DTest`, `ThrowLevelTest`, `tools/generate_throw_images.py`, `tools/make_throw_sounds.py`.
- **Tests par périphérique** : `OptionsScreenGLTest` (`theKeyboardAlone`, `aGamepadAlone` avec `connectVirtual` et `simulateButton`, `theMouseAlone`).
- **Boîtes d'arrivée des jeux** : vides (Historia et Dualz, lues le 2026-12-27) ; rien à y supprimer.
- **Ailleurs** : Godot et uGUI devinent les voisins et permettent de les imposer, comme nous ([Godot](https://docs.godotengine.org/en/stable/tutorials/ui/gui_navigation.html), [uGUI](https://docs.unity3d.com/Packages/com.unity.ugui@2.0/manual/script-SelectableNavigation.html)) ; Unreal CommonUI donne les entrées à l'arbre du dessus, laisse vivre les couches du dessous et rend la sélection au retour ([CommonUI](https://dev.epicgames.com/documentation/en-us/unreal-engine/overview-of-advanced-multiplatform-user-interfaces-with-common-ui-for-unreal-engine)) ; Lyra sépare le registre des réglages de leur écran ([Lyra](https://dev.epicgames.com/documentation/en-us/unreal-engine/lyra-sample-game-settings-in-unreal-engine)) ; Frostpunk sur console a préféré des raccourcis contextuels au portage tel quel de l'interface à la souris ([article](https://gamedeveloper.com/design/the-simple-most-difficult-challenge-of-bringing-frostpunk-to-consoles)). Aucune source trouvée sur le coût d'une grande grille : à mesurer.

## 3. Décisions
**Jeu**
1. Une serre en temps réel : planter, laisser pousser, récolter avant que ça fane, remplir des commandes. Le temps passe sous les panneaux.
2. Valider une case fait l'action évidente (planter la graine en main, récolter, nettoyer) ; une seconde action ouvre sa fiche.
3. 600 cases (20 colonnes × 30 rangées) dans une `ScrollArea`, une douzaine de rangées à l'écran.
4. Une saison courte (180 s par défaut), un objectif de pièces, un écran de résultat, rejouer ou quitter.
5. Images et sons générés par un script du dépôt, textes en anglais, un joueur ; ni record gardé, ni Lua.

**Moteur**
6. **La pause passe par-dessus un panneau** : Start et la perte de focus ouvrent la pause tant qu'aucun écran ouvert ou demandé n'arrête le jeu. Échap ferme d'abord le panneau. La pause fermée, le joueur retrouve son panneau et sa sélection. Rien ne change pour les écrans qui mettent en pause (le défaut).
7. **Les règles du choix vont dans `OptionDraft`** : `OptionsScreen` les appelle aussi. Une seule version des cas délicats, testée sans fenêtre.
8. **Un appel crée le composant d'une option**, sur `OptionWidgetLook`, repli compris.
9. `OptionsScreen` reste `final` : l'ouvrir figerait sa mise en page interne dans l'API.

**Démo**
10. Un `GreenhousePlugin` (espace `greenhouse`) à côté de `DemoPlugin` : options, actions, écran d'options sous son propre nom (`greenhouse:options`). `mightylib:options` reste celui du moteur et montre aussi ces options.
11. Coût : le test échoue si un tick ou une image alloue, ou si une case hors de la vue est dessinée ; le temps est affiché et noté, jamais un seuil.

## 4. Étapes (un commit chacune)

### Étape 1 — La pause par-dessus un écran qui laisse le jeu tourner (fusionnable seule)
- `ScreenStack` : remplacer « aucun écran ouvert ni demandé » par « aucun écran ouvert ou demandé n'arrête le jeu » dans `updatePause`, `openPause()` et `openFocusLostScreen`. L'écran du dessus sans pause : lire `PAUSE` par ses entrées (`drivers()`), et l'ignorer si `BACK` est pressé au même tick (Échap). Lire avant que l'écran ait pu se fermer ou rendre ses entrées dans le même tick.
- La perte de focus pendant un écran qui arrête le jeu reste traitée comme aujourd'hui (rien à sa fermeture).
- Un écran encore en chargement compte selon son `isPausingGame()`.
- Javadoc de `setPauseScreen`, `setPausesOnFocusLost`, `setFocusLostScreen`, `openPause()` : « unless an open screen pauses the game already ».
- Tests (`ScreenStackTest`) : Start sur un panneau sans pause ouvre la pause, la referme, panneau rendu ; Échap ferme le panneau sans ouvrir la pause, l'appui suivant ouvre la pause ; `setClosesOnBack(false)` et Échap : ni l'un ni l'autre ; perte de focus sous un panneau sans pause (`setPausesOnFocusLost` et `setFocusLostScreen`) ; panneau sans pause au-dessus d'un écran en pause : rien ; `openPause()` sur un panneau. `PauseScreenGLTest` : un cas à Start réel. Relancer `PauseMenuTest` (sac sans pause).

### Étape 2 — Choisir une option comme le joueur (fusionnable avec l'étape 3)
- `OptionDraft.choose(option, valeur)` : règles de `OptionsScreen.choose`. À confirmer, ou possible seulement avec les valeurs en attente : gardée dans le brouillon ; sinon donnée au moteur aussitôt et retirée du brouillon ; refusée par la liste du moment : rien. Rend `true` si la valeur montrée est celle demandée, `false` si l'écran doit remontrer ses valeurs (aucune version ne bouge alors).
- `OptionDraft.chooseDefaults(Collection<? extends Option<?>>)` : règles de `setDefaults` (tout de suite, sauf celles à confirmer qui attendent ; une valeur refusée du fichier est oubliée).
- `OptionsScreen` appelle les deux ; `choose`, `allows` et l'essentiel de `setDefaults` y disparaissent.
- Tests (`OptionDraftTest`) : chaque branche ci-dessus, dont un choix permis seulement par une autre valeur en attente, une valeur qui revient à celle du moteur, une liste dynamique qui a changé, un effet qui lève. `OptionsScreenGLTest` passe sans changement.

### Étape 3 — Le composant d'une option en un appel
- `OptionWidgetLook.widget(option, changement)` : prend l'option telle qu'enregistrée, rend le composant de son type ou le texte en lecture seule. Le moteur vient de la vue courante (`Views.engine()`), lu sur le thread principal comme les fabriques.
- `IOptionWidget.isReadOnly()`, méthode par défaut `false`, `true` pour le repli : l'écran sait qu'il ne doit pas activer l'élément. `OptionsScreen.Row` perd `fixed` et sa recherche de fabrique.
- Avertissement une fois par type : inchangé.
- Tests : composant du moteur, composant d'un plugin, repli lu et non choisi (`OptionWidgetsGLTest`) ; `ApiStatusTest`, `PublicJavadocTest`, `ExtensionFieldsTest`.

### Étape 4 — Les règles, sans GL
- `DEMO/scenes/greenhouse/GreenhouseLevel` : phases `EGreenhousePhase` (`SEASON`, `RESULT`), temps et tirages donnés par l'appelant ; `Bed` (`EMPTY`, `GROWING`, `RIPE`, `WITHERED`), `ESeed` (quatre graines : prix, pousse, durée mûre, vente), pièces, réserve, commandes (graine, nombre, prime, échéance). Valeurs de départ, à régler en jouant :

| Graine | Prix | Pousse | Mûre pendant | Vente |
|---|---|---|---|---|
| Lettuce | 2 | 8 s | 12 s | 4 |
| Carrot | 4 | 15 s | 15 s | 9 |
| Tomato | 8 | 25 s | 15 s | 20 |
| Pumpkin | 15 | 45 s | 20 s | 42 |

  Départ : 20 pièces ; objectif : 200 ; une commande toutes les 15 s environ, quatre au plus, échéance 40 à 70 s. Récolter met en réserve ; livrer une commande paie la vente et la prime ; le reste se vend au prix de base.
- `act(case)` = l'action évidente ; elle rend ce qui s'est passé (planté, récolté, nettoyé, refusé faute de pièces, rien) pour les sons et les messages.
- Une horloge par case ne suffit pas à 600 cases si chacune est mise à jour : garder l'instant de plantation et calculer l'état à la lecture, plus un compteur `version()` quand un état change.
- `trace()` : l'état qui décide la partie, en une ligne (tests, commande).
- Tests (`GreenhouseLevelTest`) : chaque transition d'une case, action évidente par état, pièces insuffisantes, commande livrée, expirée, réserve partagée entre deux commandes, vente du reste, fin de saison, objectif atteint ou non, mêmes tirages = même partie, rien ne bouge quand le temps ne passe pas.

### Étape 5 — Le plugin, la scène et la grille
- `DEMO/main/GreenhousePlugin` (ajouté dans `Main.createBaseConfig` après `DemoPlugin`) et `GreenhouseOptions` :
  - `greenhouse:season` (entier, 60 à 300 s, pas de 1, défaut 180, prise à la partie suivante) ;
  - `greenhouse:hints` (oui/non : le nom de l'action évidente à côté de la sélection) ;
  - `greenhouse:palette` (choix `NORMAL`, `CONTRAST`) ;
  - `greenhouse:bed_size` (choix `SMALL`, `LARGE`, **`toConfirm()`** : trop grand, on perd la vue d'ensemble) ;
  - `greenhouse:marker` (type à lui, `MarkerType`, une couleur parmi six, avec son composant écrit par la démo, enregistré par `registry.options().widget`) ;
  - pages « Greenhouse » et « Greenhouse view ».
  - Actions : `greenhouse:details` (E, bouton ouest, clic droit), `greenhouse:catalog` (C, bouton nord), `greenhouse:orders` (O, bouton arrière). Vérifier qu'aucune n'est réservée (`demo/CLAUDE.md`).
- `DEMO/scenes/Greenhouse2D` (groupe `GAMES`, sorte `SAMPLE_GAME`, enregistrée par `DemoScenes`) et sa ligne dans `SEPARATE` de `DemoScenesTest` (« played in its menus, the only sample game without a character »). Interface fixe : exception à la caméra libre.
- `scenes/greenhouse/BedElement` : un `GUI` écrit sur les seules accroches, sans renderer à lui ; `BedDrawings` tient les dessins partagés des 600. La grille est dans le `GUIGroup` de la scène ; à droite, les boutons `Catalog`, `Orders`, `Pause` et l'état (pièces, objectif, temps, graine en main). Page précédente et suivante sautent d'une vue (`GUIGroup.select`).
- Images par `tools/generate_greenhouse_images.py`, sons par `tools/make_greenhouse_sounds.py`, lignes de `licence.md`.
- Commande `demo:greenhouse` (`DEV`) : l'état par `trace()` et en `data` (`docs/debug-tools.md`).
- Tests : `SmokeCases` si besoin, `GreenhouseOptionsTest` sans GL (deux moteurs de suite sur le même dossier du joueur : valeurs de `greenhouse` et de `demo` retrouvées, chacune dans son fichier).

### Étape 6 — Les panneaux sans pause
- `CatalogScreen` (graines, prix, durée ; valider prend la graine en main), `BedScreen` (fiche d'une case qui vit : état, temps restant, `Harvest`/`Clear`/`Plant`, et `Choose a seed` qui ouvre le catalogue **par-dessus**), `OrdersScreen` (`ScrollArea` de commandes ; `Deliver` activé dès que la réserve suffit ; une commande expirée est retirée, même choisie). Tous `setPausesGame(false)`, glissement depuis un bord.
- Pause : `MenuScreen` (« Resume », « Options », « Engine options », « Leave »), `setPausesOnFocusLost(true)` ; résultat : `MenuScreen` (« Again », « Leave »).
- Tests GL (`Greenhouse2DTest`) : le temps passe sous deux panneaux ; retour au panneau du dessous puis à la grille, sélection gardée ; commande retirée sous la sélection ; bouton désactivé sous la sélection ; Start et perte de focus sous un panneau (étape 1).

### Étape 7 — L'écran d'options de la démo
- `GreenhouseOptionsScreen` (`greenhouse:options`), autre disposition que celle du moteur : pas d'onglets, une seule `ScrollArea` avec un intertitre par page, la description à droite. Uniquement l'API publique : `EngineOptions.pages/page`, `OptionDraft.choose/chooseDefaults/apply`, `OptionWidgetLook.widget`, `ConfirmOptionsScreen`, question avant de perdre un brouillon.
- **Critère** : le code hors mise en page et textes tient en une cinquantaine de lignes. S'il en faut plus, s'arrêter et dire ce qui manque à l'API.
- Tests GL : les options du moteur, de `demo` et de `greenhouse` y sont toutes, comme dans `OptionsScreen` ; même suite de choix dans les deux écrans = mêmes valeurs et mêmes fichiers ; `bed_size` non confirmée s'annule seule ; le type `MarkerType` se change dans les deux.

### Étape 8 — L'acceptation et la mesure
- `Greenhouse2DTest` : une partie entière (saison de 60 s) jusqu'au résultat, options et pause comprises, par `theKeyboardAlone`, `aGamepadAlone`, `theMouseAlone`. Avancer par `runner.ticks(n)`, dessiner seulement là où le test regarde l'écran (`docs/tests.md`, « Partie entière ou longue attente »).
- Coût de la grille : `Allocations` sur l'`update` du groupe, direction tenue comprise, et sur le dessin ; nombre de cases dessinées = celles des rangées montrées ; temps moyen d'un tick, d'un pas de direction et d'une image, écrit au journal. Comparer 150 et 600 cases.
- Un coût qui gêne (référence : un tick dure 14 ms à 70 ticks par seconde) : s'arrêter et en parler. Suspects : `GUIGroup.readRects` et `GUINeighbors` relisent tous les éléments à chaque pas ; `ScrollArea.place` replace toutes les cases à chaque défilement ; `add` parcourt le groupe à chaque ajout.

### Étape 9 — Manuel et documents
- Manuel (anglais) : `guides/player-options.md`, « A page written by hand » récrite sur `choose` et `OptionWidgetLook.widget` (exemple `PlayerOptions`, son test) ; `guides/screens.md` : la pause par-dessus un écran qui laisse le jeu tourner (exemple `PauseMenu`, le sac).
- Documents de la section 6, puis suite complète, `scenario.py` et `manual.py build`.

## 5. Démo
Nouvelle scène `Greenhouse2D` : aucun jeu échantillon ne se joue dans ses menus. `GUIWidgets2D` ne change pas.

## 6. Documents à mettre à jour à la fin
- `docs/architecture/` : `ecrans.md` (règle de la pause, composants), `options.md` (`choose`, `chooseDefaults`, `widget`, `isReadOnly`), `demo.md` (`Greenhouse2D`, second plugin). `gui.md` seulement si la mesure change le code.
- `docs/decisions.md` : la pause passe par-dessus un écran qui laisse le jeu tourner ; les règles du choix dans le brouillon ; `OptionsScreen` reste fermé.
- `docs/limites.md` : coût mesuré d'un grand groupe (nombre d'éléments, temps, machine), `ScrollArea` verticale seulement (déjà notée), ce que le jeu montre d'autre.
- `docs/tests.md`, `docs/debug-tools.md` (commande), `licence.md` (images et sons).
- `docs/current.md` : le point est fini ; vider le fichier selon son en-tête. Le point suivant se discute (`later.md`, « Entrées : remappage et manettes »).
- Notes pour les jeux, `docs/notes-moteur.md` d'Historia et de Dualz, marquées « (moteur, branche `feature/menus-acceptance`) » : écran d'options à soi en quelques appels ; pause par-dessus un panneau. Dire que l'ajout demande de réinstaller le moteur. Ne pas lancer `tools/install.py`.
- Supprimer ce plan : discussion B.

## 7. Hors périmètre
- Défilement horizontal ou carte plus large que l'écran : `limites.md`, « GUI » (`ScrollArea`).
- Remappage des touches : `later.md`, « Entrées : remappage et manettes ».
- Langues et thème : `later.md`, « Thème, tailles automatiques et langues ».
- Licences des bibliothèques livrées : `later.md`, « Distribution et versions ».
- Branchement dans Historia et Dualz : fait par les jeux.

## 8. Questions restantes
Aucune. Les valeurs du jeu (tableau de l'étape 4) se règlent en jouant.

## 9. Modèles recommandés
- Étapes 1 à 3 : Opus 5.6, effort `high` (API publique et ordre délicat des entrées dans un tick).
- Étapes 4 à 7 : Opus 5.6, effort `medium` (code de jeu sur un modèle existant).
- Étape 8 : Opus 5.6, effort `high` (mesure, tests par périphérique).
- Étape 9 : Sonnet 5.6, effort `medium` (docs et manuel).
- Discussion B : Opus 5.6, effort `high` (gros diff à relire au regard du plan).

## 10. Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/acceptation-menus.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/menus-acceptance`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, coût mesuré, vérifié et comment, à vérifier à la main par l'utilisateur (`Greenhouse2D` : une partie avec une vraie manette, une à la souris ; Alt+Tab panneau ouvert ; taille des cases changée puis non confirmée ; options retrouvées après relance). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/menus-acceptance`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## 11. Bilan
**Fait** : les neuf étapes, un commit chacune, plus un commit pour le moteur trouvé par la mesure (étape 8).

**Écarts au plan**
- Étape 1 : une pause qui laisse le jeu tourner (partie en réseau) empêche aussi d'en ouvrir une autre : sinon Start empilerait des pauses.
- Étape 2 : le défaut d'une option est toujours permis (comme avec `set`) ; si l'effet lève, la valeur en attente est oubliée quand même ; un choix fait depuis son propre effet est refusé avant tout changement.
- Étape 4 : pas de classe `Bed` : des tableaux dans `GreenhouseLevel` et `EBedState`. Le stock se vend par un bouton des commandes, et seul à la fin de la saison.
- Étape 5 : 600 cases en 20 colonnes × 30 rangées (petites) ou 10 × 60 (grandes) : la largeur de la grille reste la même.
- Étape 7 : le code hors mise en page et textes fait 55 lignes (sans compter les accolades seules), pour une cinquantaine demandée ; rien ne manque à l'API. « Apply » est au milieu des boutons : c'est là que « bas » arrive depuis la dernière ligne.
- Étape 8 : un pas de direction allouait 40 octets (`GUINeighbors`) et la barre d'une `ScrollArea` deux vecteurs par image : corrigés dans le moteur. Les temps sont écrits par un test actif avec `-Dmightylib.bench=true` seulement, comme les autres bancs. Les textes ne sont pas dans la mesure d'allocation du dessin : le moteur les note jusqu'à l'image suivante, et la mesure n'en commence aucune.

**Coût mesuré** (machine de développement, un tick dure 14 ms)

| Éléments | Ajout | Tick | Pas de direction | Image |
|---|---|---|---|---|
| 150 | 1,0 ms | 0,006 ms | 0,012 ms | 0,033 ms (150 dessinés) |
| 600 | 0,8 ms | 0,006 ms | 0,013 ms | 0,062 ms (280 dessinés) |
| 2 400 | 6,2 ms | 0,024 ms | 0,055 ms | 0,106 ms (280 dessinés) |

Rien d'alloué par tick, par pas ni par image ; seules les cases montrées sont dessinées. Aucun coût ne gêne.

**Vérifié**
- Sur `bef8ce08` : suite complète (`mvn -o -q test`, 783 classes de test, aucun échec), tests des outils (238), `manual.py build` (anglais et français, sans avertissement bloquant).
- En jeu par `scenario.py` : planter, catalogue, écran d'options, `leakcheck Greenhouse2D` sans fuite, aucune erreur ni avertissement. La capture a montré la valeur de l'option choisie presque illisible : corrigée dans le commit suivant, puis seulement `GreenhouseOptionsScreenTest`, `Greenhouse2DGameTest` et une nouvelle capture (la suite complète n'a pas été relancée sur ce commit : le CI la refait).
- Non fait : couverture (`tools/coverage.py`), plancher inchangé.

**À vérifier à la main** (`Greenhouse2D`)
- Une saison avec une vraie manette, une autre à la souris ; dire si les prix et les durées donnent envie de rejouer.
- Alt+Tab pendant que le catalogue ou les commandes sont ouverts : la pause s'ouvre, puis le panneau revient avec sa sélection.
- Pause, « Options » : taille « Large », « Apply », attendre 15 s sans répondre : les cases reprennent leur taille.
- Changer la couleur du repère et le volume, relancer la démo : les valeurs sont retrouvées.
- Écouter les sons des gestes et des commandes.

**Pour la discussion B** : les notes ajoutées à `docs/notes-moteur.md` d'Historia et de Dualz ne sont pas commitées dans ces deux dépôts.
