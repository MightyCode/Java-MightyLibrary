# Ordre des options, sons des écrans, survol d'un libellé, `textOnly()`

Statut : **validé** (2026-12-28).

Demandes de Dualz (`docs/manques-moteur.md` du jeu, 2026-12-27) : l'ordre des options dans une page ne se change pas ; l'écran d'options n'a pas de son de déplacement (à lever avant sa sortie sur Steam). Pris avec elles, sur décision de l'utilisateur : le survol d'un libellé, le bug relevé de `ButtonStyle.textOnly()` et un son de retour.

Décisions en bref :
1. Ordre des options dans le registre, par placement relatif : `moveAfter`, `moveBefore`.
2. Ordre des pages dans le registre : `pages(...)` ; `OptionsScreen.setPages` disparaît.
3. Sons sur `Screen`, par nom : `setMoveSound`, `setValidateSound`, `setBackSound`.
4. Changer de page par `PREVIOUS_PAGE`/`NEXT_PAGE` joue le son de déplacement.
5. Survoler ou cliquer un libellé choisit sa ligne, sans changer la valeur (`GUI.setHoverArea`).
6. Bouton « Back » : son de validation, comme tout bouton.
7. `textOnly()` : couleur de l'élément choisi déduite de celle du texte.

## Pour démarrer
- Lire : `docs/architecture/options.md`, `docs/architecture/ecrans.md` (puces `Screen`, `MenuScreen`, `OptionsScreen`, `ConfirmOptionsScreen`), `docs/architecture/gui.md` (`GUIGroup`, États, `Button`), `docs/decisions.md` (« Options du joueur »), points 7, 14 et 16 de `docs/bonnes-pratiques.md`, `demo/CLAUDE.md` avant l'étape 5, `docs/manuel.md` avant les pages du manuel.
- Branche : `feature/options-order-and-sounds`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Chemins abrégés : `ml/` = `mightylib/src/main/java/io/github/mightycode/mightylib/`, `kit/` = `mightylib-test/src/test/java/io/github/mightycode/mightylib/test/`.

- **Ordre** : `ml/registry/OptionsSection.java` (`register`, `replace`, `defaultValue`, `hide`, `widget`…) écrit dans `Registrations.options` (`Entries`, ordre d'enregistrement ; une entrée remplacée garde sa place). `Engine` (setupCore) passe `registrations.options()` à `OptionsAccess.create`, donc à `ml/options/EngineOptions.java` : `list()`, `pages()` (ordre de la première option de chaque page) et `page(nom)` suivent cette liste, et `applyEffects` aussi (par `states`). `EnginePlugin` enregistre en premier : les options d'un jeu sont toujours après celles du moteur.
- **Pages** : `OptionsScreen.setPages(String...)` (`firstPages`, `findPages`, avec un WARNING `config` pour une page inconnue). Un écran écrit par un jeu (`GreenhouseOptionsScreen` de la démo) lit `options.pages()` et ne voit pas cet ordre.
- **Sons** : `GUIGroup.setMoveSound`/`setValidateSound(SoundData)` ; `TextMenu` les relaie. `Screen.group()` n'existe qu'à partir de `launch()`, donc une fabrique d'écran (`registry.screens().replace(…, () -> new OptionsScreen()…)`) ne peut rien donner. `MenuScreen` et `ConfirmOptionsScreen` ont un `TextMenu` à eux et passent par `setupMenu`. `OptionsScreen` ouvre deux `MenuScreen` (`question`) et un `ConfirmOptionsScreen` (`ownConfirmScreen`), auxquels il donne police, taille, couleur, style et entrées, mais aucun son. `turnPages` choisit la ligne par le code : muet.
- **Retour** : `Screen` appelle `back()` à trois endroits : `pauseAgain` et `MenuActions.BACK` sans groupe (`updateByStack`), et `GUIGroup.onBack(this::back)` (`group()`). `updateWhileLoading` ferme sans appeler `back()`.
- **Survol** : `GUIGroup.moveByMouse` cherche, du dernier élément au premier, celui dont `GUIMouseSelected()` est vrai ; `tick.setPointed(élément)` dit qu'il est sous la souris, donc que les clics sont pour lui. Dans `OptionsScreen.Row`, seul le composant (à droite) est un élément ; le libellé est un `Text`.
- **`textOnly()`** : `ml/graphics/gui/ButtonStyle.java`, `HOVERED` et `PRESSED` fixés à (0,3) gris, quel que soit le texte. Repris par `TextMenu` (son style par défaut), `ScrollList.DefaultRowStyle` et plusieurs exemples du manuel sur fond sombre. Couleurs par état : `ml/graphics/gui/StateColors.java` (`null` retire la couleur d'un état, `faded` est déduite de `NORMAL` pour `DISABLED`). `MenuScreen` et `ConfirmOptionsScreen` retirent `HOVERED` et `PRESSED` par `null` pour garder la couleur du texte.
- **Tests de la zone** : `EngineRegistryTest`, `EngineOptionsTest`, `GUIGroupTest` et `ScrollAreaTest` (sans GL), `ScreenStackTest` (`FakeScreenHost`, sans GL), kit `OptionsScreenGLTest`, `MenuScreenGLTest`, `ConfirmOptionsScreenGLTest`, `TextMenuGLTest` (modèle `HeardSounds`, un `ForwardingSoundService` qui note les sons demandés), `ButtonGLTest`, manuel `OptionsMenuTest`, démo `GreenhouseOptionsScreenTest`, `SmokeCases` (`GUIWidgets2D#options`).

## Décisions
**Ordre**
- **Dans le registre, pas dans l'écran** : l'ordre est une donnée de la déclaration, comme la page ou `hide` ; tout écran d'options le suit, celui du moteur, celui d'un jeu ou celui d'un mod.
- **Placement relatif** (comme les `insertAfter`/`insertBefore` de Fabric) plutôt qu'un poids ou une chaîne de tri (Factorio) : un mod se place à côté d'une option qu'il connaît sans connaître les autres.
  - `moveAfter(Option<?> anchor, Option<?>... options)` : les options, dans l'ordre donné, juste après `anchor`. `moveBefore` : juste avant.
  - `moveAfter(MASTER_VOLUME, MUSIC, EFFECTS)` donne Volume, Music, Effects, puis les autres.
  - Option ou ancre jamais enregistrée : `IllegalStateException`, comme `replace` et `hide`. Ancre parmi les options, option donnée deux fois, ou aucune option : `IllegalArgumentException`.
  - Option d'une autre page que l'ancre (pages des déclarations actuelles, pas celles des constantes reçues : `replace(option.page(…))` compte) : WARNING `config`, cette option ne bouge pas, les autres oui. Une exception ferait planter un mod au lancement parce que le jeu a changé une page.
  - Une option enregistrée ensuite va à la fin ; `replace`, `hide` et `defaultValue` gardent la place.
- **Pages** : `pages(String... pages)`, les premières pages dans cet ordre ; les autres suivent, dans l'ordre d'enregistrement de leur première option (déplacer une option ne change jamais l'ordre des pages). Appelé par plusieurs plugins : les pages du dernier passent devant, celles données avant suivent. Un mod écrit donc `pages("Sound", "Mod")` pour se placer après « Sound » sans effacer l'ordre du jeu.
  - Page sans aucune option : WARNING `config`, une fois tous les plugins enregistrés (un plugin suivant peut la créer). Page dont toutes les options sont cachées : pas d'avertissement.
- **`EngineOptions`** : `page(nom)` et `pages()` suivent le nouvel ordre ; `list()` et l'appel des effets gardent l'ordre d'enregistrement (la Javadoc le dit).
- **`OptionsScreen.setPages` supprimé**, sans alias (rien de publié) : un seul endroit pour l'ordre.

**Sons**
- **Sur `Screen`** : `setMoveSound(String)`, `setValidateSound(String)`, `setBackSound(String)`, `null` pour aucun (défaut). Tout écran les a, y compris ceux d'un jeu : son `group()` les reçoit à sa création.
- **Par nom**, comme la police : une fabrique n'a pas accès aux ressources. Le son est dans un lot de la scène ou de l'écran. Nom introuvable au moment de s'en servir : WARNING `sound`, une fois par écran et par nom, puis silence.
- À donner avant l'ouverture ou dans `launch` (même règle que `setInputs`).
- `Screen` rend un `Screen` : `OptionsScreen`, `MenuScreen` et `ConfirmOptionsScreen` redéfinissent les trois méthodes avec leur propre type de retour (`registry.screens().replace` demande un `Supplier<? extends T>`, la chaîne d'appels d'une fabrique ne compilerait pas sinon). Elles ne sont donc pas `final` dans `Screen`.
- `MenuScreen` et `ConfirmOptionsScreen` donnent les sons à leur `TextMenu` avant `setupMenu`, qui l'emporte.
- `OptionsScreen` donne ses trois noms aux questions et à l'écran de confirmation qu'il crée ; pas à celui de `setConfirmScreen`, qui est au jeu.
- **Son du retour** : joué par `Screen` juste avant `back()`, sur `BACK` ou sur `PAUSE` d'une pause, si `isClosingOnBack()`. Rien pendant le chargement de l'écran (ses sons peuvent manquer), ni quand un élément se sert de la touche. Les boutons et entrées qui ferment (« Back », « Resume », « Cancel ») jouent le son de validation : le moteur ne sait pas reconnaître une entrée de retour.
- **Changement de page** par `PREVIOUS_PAGE`/`NEXT_PAGE` : son de déplacement. Un onglet validé ou cliqué : son de validation.

**Survol**
- **`GUI.setHoverArea(x, y, largeur, hauteur)`** (unités de sa caméra) et `removeHoverArea()` : une zone de plus que la souris peut survoler pour choisir l'élément dans son groupe. Générique : libellé, icône ou ligne entière dessinés par le jeu à côté d'un composant.
- Elle ne fait que choisir : l'élément n'y est pas « sous la souris » (`tick.setPointed` reste nul), sinon un clic sur le libellé d'un slider le mettrait à son minimum. `GUIMouseSelected`, `GUITick.isMouseOver` et `isClicked` ne changent pas.
- Un élément directement sous la souris passe avant toute zone. Élément désactivé, caché ou hors de la vue de sa `ScrollArea` : sa zone ne compte pas.

**`textOnly()`**
- Couleur de `HOVERED` et `PRESSED` déduite de `NORMAL` : rapprochée de 30 % du blanc si le texte est sombre, du noir s'il est clair (luminance 0,5). Texte noir : gris 0,3, comme avant ; texte blanc : 0,7, lisible sur fond sombre. L'opacité est gardée.
- Suit un `setTextColor(NORMAL, …)` donné après. `setTextColor(HOVERED, couleur)` l'emporte ; `setTextColor(HOVERED, null)` retire aussi la couleur déduite (retour à `NORMAL`, ce dont `MenuScreen` dépend). Seul `textOnly()` a cette déduction, pas `new ButtonStyle()`.

## Étapes (un commit chacune ; chacune peut être fusionnée seule)

### 1. Ordre des options et des pages dans le registre
- `OptionsSection` : `moveAfter`, `moveBefore`, `pages`. `Registrations` garde l'ordre d'affichage (identifiants) et les premières pages, à côté de `options()` inchangé. `Engine`, `OptionsAccess.create` et `EngineOptions` reçoivent les deux ; garder une surcharge de `create` sans ordre pour les tests existants.
- `EngineOptions` : `page()`, `pages()`, Javadoc de `list()` ; l'avertissement de page inconnue y passe depuis `OptionsScreen.findPages`.
- `OptionsScreen` : `setPages` et `firstPages` retirés, `findPages` lit `options.pages()` sans les pages vides ou toutes cachées.
- Appels à changer : exemple `manual/examples/…/OptionsMenu.java` (région `look`, `pages` dans la région `register`) ; `OptionsScreenGLTest`, qui ouvrait chaque test sur une page par `setPages` : `pages("Game", "Long")` dans son `Config` et un assistant qui va à une page (`NEXT_PAGE` jusqu'à `screen.page()`). Attention aux tests qui comptent les onglets voisins (`theTabsSlideWhenTheyDoNotFit`, `openImage`).
- Tests sans GL : `EngineRegistryTest` (après, avant, plusieurs options, ancre inconnue, ancre parmi les options, doublon, autre page, place gardée par `replace` et `hide`, page changée par `replace` avant le déplacement) ; `EngineOptionsTest` (`page` et `pages` dans le nouvel ordre, `list` et effets dans celui d'enregistrement, page inconnue avertie, page cachée non avertie). **Trois plugins** : le jeu ordonne ses volumes et ses pages, un mod glisse une option entre deux du jeu et une page après la première, sans changer le reste.

### 2. Sons des écrans
- `Screen` : les trois réglages, la recherche du son par nom (avertissement une fois), `group()` qui les reçoit, un seul passage pour les trois appels de `back()` (nom distinct du `goBack` privé d'`OptionsScreen`). Passer par `IScreenHost` pour trouver et jouer un son si cela permet de le tester avec `FakeScreenHost`.
- `MenuScreen`, `ConfirmOptionsScreen`, `OptionsScreen` : redéfinitions, transmission aux questions, son de `turnPages`.
- Tests sans GL (`ScreenStackTest`) : son du retour sur `BACK`, sur `PAUSE` d'une pause, une seule fois quand Échap est les deux, rien avec `setClosesOnBack(false)` ni pendant le chargement.
- Kit (modèle `HeardSounds`) : `OptionsScreenGLTest` (déplacement au clavier et à la souris, changement de page, validation d'un onglet et de « Back », question et confirmation sonores, nom introuvable averti une fois), `MenuScreenGLTest` et `ConfirmOptionsScreenGLTest` (les trois sons ; `setupMenu` l'emporte).

### 3. Zone de survol
- `GUI` : `setHoverArea`, `removeHoverArea`. `GUIGroup.moveByMouse` : une seconde recherche, sur les zones, seulement si aucun élément n'est sous la souris. Conversion de la souris par la caméra de l'élément, comme `ScrollArea.isOver` (caméra nulle : coordonnées brutes). Rien d'alloué par tick.
- `OptionsScreen.Row.placeAt` : zone = la ligne entière (`left`, `top`, `rowWidth()`, `height`), redonnée à chaque placement.
- Tests sans GL (`GUIGroupTest`, `ScrollAreaTest`) : la zone choisit, le clic n'y valide rien, un élément dessous passe avant, désactivé, caché ou hors de vue ignoré, souris immobile sans effet, son de déplacement joué. Kit : `OptionsScreenGLTest`, survol puis clic du libellé d'une case, d'un slider et d'une liste : ligne choisie, valeur inchangée ; ligne désactivée ignorée ; après un défilement, la zone suit la ligne.

### 4. `textOnly()`
- `StateColors` : couleur déduite par état, coupée par tout `set` de cet état ; `ButtonStyle.textOnly()` et sa Javadoc ; commentaire de `ScrollList.DefaultRowStyle`.
- Tests sans GL : un test de `ButtonStyle` (texte noir → 0,3 exactement, blanc → 0,7, `NORMAL` changé après, couleur donnée, `null`, opacité gardée, `new ButtonStyle()` sans déduction). Relancer `ButtonGLTest`, `TextMenuGLTest`, `MenuScreenGLTest`, `OptionWidgetsGLTest`, `ValueSelectorGLTest`.
- Les exemples du manuel qui ne donnent que `NORMAL` blanc (`PauseMenu`, `GUINavigation`, `PlayerOptions`, `DisplayOptions`) en profitent sans changer.

### 5. Démo, manuel, documents
Voir les deux sections suivantes. Puis suite complète, vérification en jeu et `manual.py build`, une fois.

Vérification en jeu : `GUIWidgets2D`, zone `screens`, « Stack » puis « Options » ; `Greenhouse2D`, pause puis « Options » et « Engine options ». `scenario.py` ouvre les écrans et vérifie qu'aucune erreur ni fuite n'apparaît ; l'ordre et les sons demandés sont vérifiés par les tests, ce qui s'entend et se voit par les vérifications manuelles.

## Démo
Pas de scène nouvelle.
- `DemoOptions.Register` : `moveAfter(EngineOptionKeys.MASTER_VOLUME, MUSIC_VOLUME, EFFECTS_VOLUME)` et les premières pages. `DemoPlugin` remplace l'écran `mightylib:options` par le même avec les sons `menumove` et `menuvalidate`.
- `GreenhousePlugin`, second plugin : `pages(DemoOptions.SUBTITLES_PAGE, RULES_PAGE, VIEW_PAGE)`, ses pages glissées après une page du premier.
- `GreenhouseOptionsScreen` : les trois sons par `Screen`, `setHoverArea` sur ses lignes ; même chose pour les sons du menu de pause de `Greenhouse2D` et de `ScreensZone`. Ajouter `menuvalidate` au lot `resources/batchs/greenhouse.batch` (il n'a que `menumove` ; `gui.batch` a les deux).
- **Test d'acceptation** (autre genre que Dualz : jeu de gestion, écran écrit par le jeu, deux plugins) : `GreenhouseOptionsScreenTest` vérifie que l'écran de la serre et celui du moteur montrent le même ordre d'options et de pages sans code d'ordre à eux, et que le survol d'un libellé choisit sa ligne dans les deux. Il prouve de plus que Dualz : un second plugin s'insère sans réécrire l'ordre du premier, et les ajouts servent hors d'`OptionsScreen`.
- Manuel : l'exemple `OptionsMenu` montre `pages`, `moveAfter` et `setMoveSound` ; `OptionsMenuTest` vérifie l'ordre.

## Documents à mettre à jour à la fin
- `docs/architecture/options.md` (déclaration : `moveAfter`, `moveBefore`, `pages` ; ordre de `list`, `page`, `pages` et des effets), `ecrans.md` (sons de `Screen`, `OptionsScreen` sans `setPages`, survol d'une ligne), `gui.md` (`setHoverArea`, `textOnly`).
- `docs/decisions.md`, « Options du joueur » : ordre relatif dans le registre, pourquoi ni poids ni liste dans l'écran. « GUI » : sons par nom sur `Screen` ; zone de survol qui choisit sans cliquer.
- `docs/limites.md` : retirer de « Écran d'options tout fait » les sons donnés après `launch` et le survol d'un libellé ; retirer le bug relevé de `textOnly()`. Ajouter :
  - « Écran d'options tout fait » : changer une valeur (slider, liste) ne joue aucun son ; il faudrait une accroche dans les composants et une règle quand la touche reste tenue.
  - GUI : pas de sons par défaut pour tout le moteur, chaque écran ou menu donne les siens (cible : le thème).
- `docs/later.md`, « Thème, tailles automatiques et langues », puce « Thème » : le thème porte aussi les sons par défaut des menus.
- `docs/tests.md` : lignes des options, des écrans, de la GUI et de la serre.
- Manuel anglais : `guides/player-options.md` (« Its order, its texts and its look » : `pages`, `moveAfter`, sons), `guides/screens.md` (sons d'un écran), `guides/gui-navigation.md` (« Sounds » : renvoi à `Screen` ; zone de survol).
- Dépôts des jeux (seules écritures permises, marquées « (moteur, branche `feature/options-order-and-sounds`) », en disant que l'ajout demande de réinstaller le moteur) :
  - `C:\Autres\Projet\Dualz\docs\manques-moteur.md` : supprimer les deux lignes (ordre des options, son de déplacement).
  - `C:\Autres\Projet\Dualz\docs\notes-moteur.md`, « Menus et options » : **`setPages` n'existe plus**, `DualzPlugin.registerOptions` ne compile pas après réinstallation ; le remplacer par `registry.options().pages(…)`, ajouter `moveAfter(EngineOptionKeys.MASTER_VOLUME, Options.MUSIC_VOLUME, Options.EFFECTS_VOLUME)` et `.setMoveSound("select")` sur l'écran ; le lot du son doit être chargé dans le menu et dans le duel.
  - `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md`, « Interface » : les écrans (`MenuTexts.screen`) peuvent donner leurs sons par `setMoveSound`, `setValidateSound` et `setBackSound`, et les options auront leur ordre dans le registre. Rien à changer pour compiler.
- `docs/current.md` : rien (le point n'y est pas inscrit).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Son au changement d'une valeur, sons par défaut du moteur : notés dans `limites.md` et `later.md` (ci-dessus).
- Clic sur un libellé qui cocherait une case : écarté (une seule règle pour tous les types).
- Les autres limites d'« Écran d'options tout fait » (intertitres, composant pour une seule option, clic sur « < » et « > ») : restent dans `limites.md`.
- Remappage des touches et sa page d'options : premier point de `later.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A**, étapes 1 à 4 : Claude Opus 5.6, effort `high` (API publique durable, cas délicats du retour et de la souris). Étape 5 : Claude Sonnet 5.6, effort `medium` (démo, manuel et documents, tout est décrit ici).
- **Discussion B** (`/pr-ml`) : Claude Opus 5.6, effort `medium` (diff moyen sur quatre sujets, à relire au regard des cas limites de ce plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/ordre-options-et-sons-ecrans.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/options-order-and-sounds`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. Vérifications manuelles à y reprendre :
  - `GUIWidgets2D`, zone `screens`, « Stack » puis « Options » : son en changeant de ligne, en changeant de page (Page Up, Page Down, gâchettes hautes), en validant et avec Échap ; page « Sound » dans l'ordre Volume, Music, Sounds, puis les autres.
  - Même écran, à la souris : passer sur un libellé choisit la ligne ; cliquer le libellé d'un slider ne change pas sa valeur.
  - `Greenhouse2D`, pause, « Options » puis « Engine options » : même ordre des pages et des options dans les deux.
  - Un menu à texte blanc sur fond sombre : l'élément choisi se lit bien (gris clair).
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/options-order-and-sounds`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (2026-12-28)
Branche `feature/options-order-and-sounds`, poussée, sans PR.

**Fait** : les cinq étapes, un commit chacune (`8e6c5c53`, `6d441215`, `cd634eff`, `b864a6b6`, `aa64d0c9`). Notes écrites, non commitées, dans `docs/` de Dualz (`manques-moteur.md` vidé de ses deux lignes, `notes-moteur.md`) et d'Historia (`notes-moteur.md`).

**Écarts au plan** :
- `EngineOptions.resetPage` et `reset(collection)` appellent toujours les effets dans l'ordre d'enregistrement : sans cela, l'ordre montré aurait changé celui des effets.
- Démo : une petite classe `MenuSounds` donne les trois sons à un écran, au lieu de les répéter ; aussi sur l'écran de fin de saison et les questions de la serre. Les panneaux de jeu de la serre (`GreenhousePanel`) restent muets.
- Manuel : `OptionsMenu` a une option « Music », un arbre de gains et un son à lui (`assets/cards`), pour montrer `moveAfter` et `setMoveSound` sur un exemple qui marche. Le son a sa ligne dans `licence.md`.

**Vérifié** :
- Sur `aa64d0c9` : suite complète (`mvn -o -q test`), 6 441 tests, 0 échec, 26 sautés ; `manual.py build` ; `scenario.py` : écran du moteur dans `GUIWidgets2D` (zone `screens`), pause, `greenhouse:options` et `mightylib:options` dans `Greenhouse2D`, ouverts et quittés au clavier, 0 erreur, 0 avertissement, aucune fuite dans les deux scènes.
- Les écrans du scénario sont ouverts par la commande `screen open`, pas par les boutons « Stack », « Options » et « Engine options ».
- Ordre et survol dans les deux écrans : `GreenhouseOptionsScreenTest` ; sons demandés : tests du kit. Aucun son n'a été écouté.
- Couverture (`tools/coverage.py`) non mesurée, plancher non relevé.

**À vérifier à la main** :
- `GUIWidgets2D`, zone `screens`, « Stack » puis « Options » : son en changeant de ligne, en changeant de page (Page Up, Page Down, gâchettes hautes), en validant et avec Échap ; page « Sound » dans l'ordre Volume, Music, Sounds, puis les autres.
- Même écran, à la souris : passer sur un libellé choisit la ligne ; cliquer le libellé d'un slider ne change pas sa valeur.
- `Greenhouse2D`, pause, « Options » puis « Engine options » : même ordre des pages et des options dans les deux.
- Un menu à texte blanc sur fond sombre : l'élément choisi se lit bien (gris clair).
