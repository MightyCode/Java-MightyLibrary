# Plan : écran d'options tout fait

**Statut : validé** par l'utilisateur le 2026-12-27.

Objectif de `docs/current.md` : un `Screen` qui montre les options déclarées, au clavier seul, à la manette seule ou à la souris seule, que le jeu et les mods complètent sans le réécrire.

Décisions en bref : onglets par page ; options à confirmer appliquées ensemble par « Appliquer » ; composant par type d'option dans le registre ; texte des valeurs, condition d'usage et option cachée dans la déclaration ; brouillon public ; défilement général dans la GUI ; question en quittant avec des choix en attente ; défauts par page avec une question.

## Pour démarrer
- Lire : `docs/architecture/options.md`, `ecrans.md`, `gui.md` (`GUI`, `GUIGroup`, `Slider`, `ValueSelector`, `CheckBox`), `entrees.md` (`MenuActions`, lecteurs) ; `docs/bonnes-pratiques.md` points 7, 14 et 16 ; `docs/architecture/api-publique.md` ; `demo/CLAUDE.md` avant l'étape 7 ; `docs/manuel.md` avant l'étape 8.
- Branche : `feature/options-screen`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md`, vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.
- Changer l'API sans alias ni avertissement : aucun produit publié ne dépend du moteur.

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.

- **Déclarations** : `options/Option.java` (immuable, constructeur privé à 8 paramètres recopié par chaque méthode), `OptionType` et ses quatre types, `registry/OptionsSection.java` (`register`, `replace`, `defaultValue`), `OptionDeclaration`.
- **Valeurs** : `options/EngineOptions.java`. `set` change une option et appelle son effet aussitôt. `reset(Collection)` (privé, derrière `resetPage`) change toutes les valeurs **avant** le premier effet : c'est le mécanisme du changement groupé. `version()`, `unconfirmed()`, `confirm()`, `revert()`.
- **Écrans** : `scenes/screen/` : `Screen` (`group()`, `back()`, `drivers()`), `MenuScreen` (modèle des réglages d'aspect : `setFont`, `setFontSize`, `setTextColor`, `setStyle`), `ConfirmOptionsScreen`, `ScreenRegistry` et `registry/ScreensSection` (`register`, `replace`).
- **GUI** : `graphics/gui/GUIGroup.java`, `GUINeighbors`, `GUITick`, `Slider`, `CheckBox`, `ValueSelector` (`setValues`), `Button`. `ScrollList` défile, mais ses lignes sont ses propres boutons.
- **Exemples écrits à la main** : `manual/examples/…/PlayerOptions.java` et `DisplayOptions.java`, `demo/…/scenes/gui/OptionsZone.java`.
- **Tests** : `OptionTest`, `EngineOptionsTest`, `OptionEffectsTest`, `EngineOptionKeysTest`, `OptionGenComTest`, `GUIGroupTest`, `GUINeighborsTest`, `ScreenStackTest`, kit `ConfirmOptionsScreenGLTest`, `PlayerDisplayGLTest`, `EngineOptionsGLTest`, manuel `PlayerOptionsTest`, `DisplayOptionsTest`.

Défauts précis :
1. Un choix n'a qu'un identifiant (`ChoiceType.id` : `windowed`), un volume vaut `0.35` : rien de lisible.
2. Un `ValueSelector` relié à `options.set` applique chaque pas : parcourir les résolutions change le mode de l'écran à chaque valeur.
3. `EngineOptionKeys.Display` passe par `Engine.currentOrNull()` et `PlayerDisplay` : la liste des fréquences lit la résolution **appliquée** (`PlayerDisplay.java`, `case REFRESH_RATES` et `screen()`). Des choix en attente donneraient une liste fausse.
4. La résolution ne sert qu'en plein écran exclusif (`EWindowMode.FULLSCREEN`), seule sa description le dit.
5. `MenuActions` n'a pas d'action de page.
6. Ni `GUIGroup` ni `TextMenu` ne défilent (`limites.md`, « Groupe plus grand que l'écran »). En 480 × 270, une page montre une dizaine de lignes. Un groupe exige la même caméra pour tous ses éléments : faire défiler par une caméra à part est exclu.

Modèle commun ailleurs : Lyra (Unreal) sépare la déclaration de l'affichage par une table « classe de réglage → composant » ; NeoForge construit l'écran depuis les déclarations et laisse un mod fournir le sien ; les règles d'accessibilité Xbox (112) demandent des touches d'onglets constantes dans tout le jeu.

## Décisions
- **Onglets en haut**, un par page ; la rangée glisse quand ils ne tiennent pas. LB/RB changent de page partout dans l'écran ; à la souris et par validation, l'onglet se clique. Survoler ou choisir un onglet ne change pas de page : la souris qui passe ne doit rien changer.
- **Options à confirmer par « Appliquer »**, les autres immédiates : un volume s'entend en le réglant, un mode d'écran ne se parcourt pas.
- **Composant par type d'option dans le registre** : l'option d'un mod se montre dans l'écran du jeu sans que le jeu la connaisse.
- **Lisibilité et condition dans la déclaration**, pas dans l'écran : la commande `option` et l'écran écrit par un jeu en profitent.
- **Une condition fausse estompe, elle n'interdit pas** : `set` et la commande restent permis, la valeur est gardée pour quand elle servira.
- **Les valeurs à lire sont données** (`IOptionValues`) aux listes dynamiques, aux conditions et aux types : le même code sert aux valeurs réelles et au brouillon.
- **Défilement par lignes entières, dans `GUIGroup`** : sans découpe GL ni seconde caméra ; le test d'acceptation suivant (plusieurs centaines d'éléments) s'en sert.
- **Quitter avec un brouillon non vide** : « Apply », « Discard », « Stay ». Changer d'onglet garde le brouillon sans rien demander.
- **Défauts de la page montrée, avec une question** ; seules les options visibles sont rendues : le joueur ne voit pas les autres.
- **`OptionsScreen` est `final`**, réglable comme `MenuScreen`, enregistré par le moteur sous `mightylib:options` : un jeu ou un mod le remplace par `registry.screens().replace`. Le moteur ne l'ouvre jamais seul.
- **Touches de page** : LB/RB et Page précédente/Page suivante (Tab reste au parcours des éléments). Pas de conflit avec les zones de la démo : une scène ne voit aucune entrée sous un écran.
- **Textes en anglais, réglables** ; les clés de langue viendront avec « Thème, tailles automatiques et langues » (`later.md`), sur les identifiants stables.

## Étapes
Chaque étape compile et laisse ses tests verts. Les étapes 1 à 4 peuvent être fusionnées seules ; 5 et 6 vont ensemble.

### 1. Déclaration : texte des valeurs, condition, option cachée
- `options/IOptionValues.java` (interface publique) : `<T> T get(Option<T> option)`. `EngineOptions` l'implémente. `IOptionValues.DEFAULTS` rend `option.defaultValue()` : il sert à vérifier un défaut à la déclaration, sans moteur.
- `OptionType` : `constrain(value, IOptionValues)`, `completions(IOptionValues)`, `allowed(IOptionValues)` remplacent les versions sans valeurs.
- `ChoiceType` : `choices(IOptionValues)` remplace `choices()`. `Option.choice(id, défaut, Function<IOptionValues, List<String>>)` remplace la version à `Supplier`. `read` d'une liste dynamique ne demande toujours pas la liste.
- `EngineOptionKeys.Display`, `MainAccess.displayChoices` et `PlayerDisplay` (`screen`, `RefreshRates`) lisent les valeurs données.
- `Option` : `valueText(Function<? super T, String>)` et `text(value)` ; `enabledWhen(Predicate<IOptionValues>)` et `isEnabled(IOptionValues)` ; `hidden()` et `isHidden()`. Remplacer la recopie des 8 paramètres par une copie interne modifiée une fois, pour que les 11 champs restent lisibles.
- Textes par défaut : enum en mots (`FULLSCREEN` → « Fullscreen »), « On » et « Off », sinon `format`. `RangeType.Percent(Float)` → « 35 % », à donner à `valueText`.
- Options du moteur : pourcentages pour les volumes, le panoramique et les vibrations ; noms clairs des modes d'écran (« Window », « Exclusive fullscreen », « Borderless fullscreen ») ; « Automatic » et « Same as the screen » pour `AUTO_MONITOR` et `SCREEN_VALUE` ; « 144 Hz » ; résolution et fréquence sous la condition `DISPLAY_MODE == FULLSCREEN`.
- `OptionsSection.hide(option)` : un plugin cache l'option d'un précédent, comme `defaultValue`.
- Commande `option` : `text`, `enabled` et `hidden` dans les `data`. `pages()` et `page()` rendent toujours les options cachées.
- Tests : `OptionTest`, `EngineOptionsTest`, `EngineOptionKeysTest`, `OptionGenComTest`, `EngineRegistryTest` (`hide`) ; fréquences calculées sur les valeurs données.

### 2. Brouillon : `options/OptionDraft.java`
- `EngineOptions.draft()` rend un brouillon vide. `OptionDraft` (`final`, `IOptionValues`) : `get` (la valeur en attente, sinon celle du moteur), `set`, `reset`, `options()`, `isEmpty()`, `version()`, `discard()`, `apply()`. Thread principal.
- `set` ramène à une valeur permise comme `EngineOptions.set`. Une valeur égale à celle du moteur sort du brouillon.
- Après chaque `set`, une option à liste dynamique **en attente** dont la valeur n'est plus dans sa liste revient à son défaut ; recommencer tant que quelque chose change (au plus autant de tours que d'options). Une option hors du brouillon n'est jamais touchée.
- `apply()` change toutes les valeurs, puis appelle les effets (mécanisme de `reset(Collection)`), et vide le brouillon. Les options `toConfirm` attendent alors la confirmation comme avec `set`.
- Tests (`OptionDraftTest`) : aucun effet avant `apply` ; tous les effets voient toutes les valeurs ; écran → résolution → fréquence en chaîne ; valeur changée ailleurs pendant le brouillon ; `discard` ; `revert` après `apply` ; effet qui lève.

### 3. Défilement : `graphics/gui/ScrollArea.java`
- `GUIGroup.scrollArea()` rend une `ScrollArea` (`final`) du groupe : `setBounds(x, y, largeur, hauteur)`, `add(élément, haut, hauteur, placement)` (l'élément est ajouté au groupe ; `placement` reçoit le haut à l'écran), `clear()`, `scrollTo(élément)`, `first()`, `isScrollable()`.
- Positions réelles pour tous les éléments : le haut à l'écran = haut dans le contenu − défilement. Le défilement s'arrête sur le haut d'une ligne ; une ligne qui dépasse de la zone n'est ni dessinée ni sous la souris, mais reste utilisable au clavier (drapeau `GUI` package-private distinct de `setVisible`).
- **Navigation** (`GUIGroup.move`) : depuis un élément de la zone, haut et bas cherchent d'abord parmi tous les éléments de la zone, puis hors d'elle. Depuis l'extérieur, seules les lignes montrées comptent. Sans cette règle, une ligne hors de la vue se trouverait sous les boutons du bas de l'écran.
- La sélection au clavier ou par `select` ramène l'élément dans la vue, avec une ligne d'avance quand il y en a une. La molette au-dessus de la zone défile d'une ligne par cran sans changer la sélection ; la direction suivante ramène l'élément choisi dans la vue. Pas de défilement pendant un glisser (`holdsMouse`).
- Barre à droite quand tout ne tient pas : montrée, pas saisissable (comme `ScrollList`).
- `tick` n'est appelé que pour les éléments montrés et celui qui tient la souris ou la saisie. Aucune allocation par `update`.
- Tests sans GL (`ScrollAreaTest`, sur les faux éléments de `GUIGroupTest`) : bouts, passage vers les boutons du bas et retour, grille dans la zone, ligne cachée ou désactivée, molette, hauteurs différentes, zone plus haute que le contenu, 500 éléments sans allocation.

### 4. Actions de page et composants des options
- `MenuActions.PREVIOUS_PAGE` et `NEXT_PAGE` (`EnginePlugin.RegisterMenuActions`) : `BUTTON_LEFT_SHOULDER` / `BUTTON_RIGHT_SHOULDER`, `GLFW_KEY_PAGE_UP` / `GLFW_KEY_PAGE_DOWN`.
- Dans `scenes/screen/` :
  - `IOptionWidget<T>` : `element()` (le `GUI` choisi par le joueur), `place(x, y, largeur, hauteur)`, `show(valeur, IOptionValues)`, `unload()` par défaut vide (l'élément est déchargé par le groupe).
  - `IOptionWidgetFactory<T>` : `create(option, OptionWidgetLook, Consumer<T> changement)`.
  - `OptionWidgetLook` (`final`) : contexte, police et taille, `ButtonStyle`, `SliderStyle`, dessins coché et décoché, couleur du texte.
- `registry.options().widget(Class<? extends OptionType<T>>, fabrique)` et `replaceWidget`. `EnginePlugin` enregistre les quatre : `ToggleType` → `CheckBox`, `RangeType` et `IntegerType` → `Slider`, `ChoiceType` → `ValueSelector` (liste relue à chaque `show` ; une valeur absente de sa liste est montrée en tête).
- Type sans composant : la ligne montre `option.text(valeur)`, désactivée, avec un avertissement au journal (une fois par type).
- Tests : registre (collision, remplacement, type du jeu), liaisons (`EnginePluginTest` ou équivalent), kit `OptionWidgetsGLTest` (un composant par type : montre, change).

### 5. `scenes/screen/OptionsScreen.java`
- Disposition : titre, onglets, lignes dans une `ScrollArea` (libellé à gauche, composant, valeur en texte à droite pour un nombre), description de l'option choisie, puis « Defaults », « Apply » et « Back ». Taille par défaut : hauteur virtuelle / 24, comme `MenuScreen`. Lisible en 480 × 270 et en 1280 × 720.
- Pages d'`engine.options().pages()`, sans options cachées ; une page vide disparaît. `setPages(titres…)` donne l'ordre des premières, les autres suivent (celles d'un mod aussi).
- Changer de page reconstruit les lignes ; LB/RB choisissent la première ligne de la nouvelle page.
- `isEnabled` faux : ligne estompée, sautée par la navigation, relue à chaque changement de valeur.
- Valeurs relues quand `EngineOptions.version()` ou `OptionDraft.version()` bouge, jamais à chaque tick.
- « Defaults » : `MenuScreen` de question, puis `reset` des options visibles de la page, par un changement groupé.
- Réglages avant l'ouverture : `setTitle`, `setFont`, `setFontSize`, `setTextColor`, `setStyle`, `setSliderStyle`, `setPages`, un setter par texte de l'écran.
- `OptionsScreen.IDENTIFIER` = `mightylib:options`, enregistré par `EnginePlugin`.
- Tests kit (`OptionsScreenGLTest`) : pages, ordre, option cachée, condition, valeur changée par la commande, défauts, page qui défile ; ouvrir, régler et fermer au clavier seul, à la manette seule, à la souris seule ; aucune ressource GL restante après la fermeture.

### 6. Options à confirmer dans l'écran
- Une option `needsConfirmation()` écrit dans le brouillon de l'écran, les autres dans `EngineOptions`. Les composants lisent le brouillon.
- « Apply » n'est utilisable que si le brouillon n'est pas vide ; caché quand aucune option montrée n'est à confirmer. Il applique, puis ouvre `ConfirmOptionsScreen` (`setConfirmScreen(fabrique)` pour celui du jeu) si `unconfirmed()` n'est pas vide.
- « Back » ou `MenuActions.BACK` avec un brouillon non vide : question « Apply », « Discard », « Stay ». « Apply » applique et garde l'écran ouvert sous la confirmation.
- « Defaults » sur une page à confirmer remplit le brouillon.
- Écran ouvert comme pause : `MenuActions.PAUSE` suit la même règle.
- Tests kit : parcourir les résolutions n'appelle aucun effet ; un seul changement d'affichage à « Apply » ; annulation par le délai, composants revenus ; les trois réponses à la question.

### 7. Démo
- Zone `screens` de `GUIWidgets2D` (`ScreensZone`) : « Options » ouvre `mightylib:options`. Supprimer `scenes/gui/OptionsScreen.java` et `demo:options` : cet écran ne gardait rien. Vérifier qu'un test couvre encore le champ de texte qui prend le premier Échap dans un écran, sinon l'ajouter au kit.
- `DemoOptions` : texte des valeurs, `enabledWhen` sur les options des sous-titres. `OptionsZone` (`SaveSlots2D`) reste : écran écrit à la main sur les mêmes déclarations.
- `SmokeCases` : ouvrir l'écran et changer de page.
- Vérification en jeu : `scenario.py` sur `GUIWidgets2D` avec `leakcheck`.

### 8. Manuel et documents
- `manual/en/guides/player-options.md`, section « The screen of the options » : l'écran tout fait d'abord, l'écran écrit à la main (`PlayerOptions`) ensuite. Exemple nouveau `OptionsMenu` : ouvrir l'écran, un type d'option du jeu et son composant, et son test. `DisplayOptions` passe au brouillon.
- `gui-navigation.md` : `ScrollArea`. `screens.md` : lien vers l'écran d'options.
- Suite complète, `scenario.py`, `manual.py build`, une fois.

## Documents à mettre à jour à la fin
- `docs/architecture/options.md` (valeurs données, brouillon, textes, condition, cachée, composants), `ecrans.md` (`OptionsScreen`), `gui.md` (`ScrollArea`), `entrees.md` (actions de page), `demo.md` si une zone change.
- `docs/debug-tools.md` : `data` de la commande `option`.
- `docs/decisions.md` : brouillon et valeurs données ; défilement sans découpe ni seconde caméra ; composant par type dans le registre.
- `docs/limites.md` : retirer « Groupe plus grand que l'écran » pour `GUIGroup` (reste `TextMenu`) ; ajouter ce que le point laisse (section suivante).
- `docs/tests.md` : nouveaux tests ; plancher de couverture.
- `docs/current.md` : supprimer l'objectif « Écran d'options tout fait ».
- `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md` et `C:\Autres\Projet\Dualz\docs\notes-moteur.md`, section « Options », marqués « (moteur, branche `feature/options-screen`) » : ouvrir `mightylib:options` depuis le menu et la pause, déclarer texte et condition, ordre des pages ; demande de réinstaller le moteur.
- Boîtes `manques-moteur.md` des deux jeux : vides le 2026-12-27, rien à ranger.
- Supprimer ce plan (`/pr-ml`).

## Hors périmètre
- Page des touches et remappage : `later.md`, « Entrées : remappage et manettes ».
- Clés de langue et thème : `later.md`, « Thème, tailles automatiques et langues ».
- À noter dans `limites.md` : barre de défilement non saisissable ; `ScrollList` dans une `ScrollArea` (la molette va à la liste) ; composant propre à une seule option (il faut un type à elle) ; intertitres dans une page ; écran d'options non ouvrable depuis Lua (déjà noté pour tous les écrans).
- Choix de la sortie audio : `limites.md`, « Son ».

## Questions restantes
Aucune.

## Modèles recommandés
- **Étapes 1 à 6** : Opus 5.6, effort `high` (API publique durable, navigation et défilement délicats, brouillon).
- **Étapes 7 et 8** : Sonnet 5.6, effort `medium` (migration de la démo, manuel, docs).
- **Discussion B** : Opus 5.6, effort `high` (gros diff à relire au regard du plan, API publique).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/ecran-options.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/options-screen`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur : `GUIWidgets2D`, zone `screens`, « Options » ; tout régler au clavier seul, puis avec une vraie manette (LB/RB, stick), puis à la souris seule ; page Display : changer mode, écran, résolution et fréquence, « Apply », laisser passer les 15 s, recommencer en gardant ; quitter avec un choix en attente ; relancer et retrouver les valeurs ; deux écrans de fréquences différentes si possible. La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/options-screen`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Étapes 1 à 6 : faites, un commit chacune
Écarts et ajouts par rapport au plan :
- `ScrollArea` : aussi `isShown(element)` (ce que l'écran dessine à côté d'un élément défile avec lui), `setBar(…)` et `IPlacement` ; `MouseManager.getMouseScroll(Vector2f)` sans allocation.
- `EngineOptions.reset(Collection)` public : « Defaults » remet les options visibles d'une page en un seul changement (`resetPage` toucherait les cachées).
- `OptionsScreen` : aussi `setCheckBoxes(coché, décoché)` (sinon le dessin des cases serait imposé) et `page()` ; pas d'onglet quand il n'y a qu'une page ; les écrans du dessous ne sont pas dessinés (`setHidesBelow(true)`), sinon les textes de la pause se verraient à travers le voile ; page inconnue de `setPages` : un `Warn`.
- Une option qui n'est pas à confirmer, mais dont la valeur choisie n'est possible qu'avec celles du brouillon, attend dans le brouillon elle aussi.
- « Defaults » : la question s'ouvre sur « Cancel ».
- Les quatre options d'affichage appliquées ensemble appellent chacune `PlayerDisplay.apply()`, avec toutes les valeurs déjà changées : il ne refait rien si l'affichage est déjà le bon.

Vérifié : tests des classes touchées à chaque étape, `OptionsScreenGLTest` (20 tests : clavier, manette virtuelle et souris seuls, brouillon, délai, questions, fuites), et une image de l'écran en 480 × 270 relue (page du jeu, page qui défile, page Display).

### Étape 7 : faite
- `ScreensZone` ouvre `mightylib:options` ; `scenes/gui/OptionsScreen.java` et `demo:options` supprimés. `screen open options` (aide de `GUIWidgets2D`) désigne maintenant l'écran du moteur.
- `DemoOptions` : « 24 px », « 35 % », et taille, opacité et couleur sans effet quand les sous-titres sont coupés. En plus du plan, `OptionsZone` suit ces textes et cette condition (ses composants sont désactivés).
- Champ de texte qui prend le premier Échap dans un écran : déjà couvert par `ScreenGroupGLTest.theEscapeThatEndsATypingDoesNotCloseTheScreen`, rien ajouté.
- `SmokeCases` : `GUIWidgets2D#options` (menu, écran, pages, une option changée, retour) ; `SaveSlots2D#options` adapté à la condition.
- Vérifié : `DemoScenesSmokeGLTest` (47 cas), `SmokeCasesTest`, `DemoScenesTest`, `DemoHeadlessTest` ; `scenario.py` sur `GUIWidgets2D` : écran ouvert au clavier, `leakcheck` sans fuite, 0 erreur, 0 avertissement.

### Étape 8 : faite (commit `f0b445d5`)
- Exemples : `OptionsMenu` (écran du moteur ouvert de la pause, texte et condition, type du jeu et son composant, écran remplacé) et `OptionsMenuTest` ; `DisplayOptions` passé au brouillon avec un bouton « Apply » ; `Levels` dans `GUINavigation` pour `ScrollArea`.
- Le type du jeu de l'exemple est une teinte avec un slider, pas un nom de joueur avec un `TextField` : ce composant a une place et une taille fixes, il ne peut pas être placé par l'écran (noté dans `limites.md`, avec sa cible).
- `screens.md` : `screen open options` devient ambigu quand le jeu a un écran `options` à lui ; la page le dit (identifiant entier).
- Plancher de couverture inchangé : 92 % des lignes, la valeur du plancher.
- Notes ajoutées dans `docs/notes-moteur.md` d'Historia et de Dualz, non commitées dans ces dépôts.

Vérifié une fois sur `f0b445d5` (seul ce bilan a changé ensuite) :
- suite complète, lancée par `tools/coverage.py` (les mêmes tests que `mvn test`, avec la mesure) : 6 340 tests, 0 échec, 25 ignorés (bancs, tests lancés par un outil) ;
- `python tools/manual.py build` : les deux langues, sans avertissement ; tests des outils : 236, tous passés ;
- `scenario.py` : écran ouvert dans `GUIWidgets2D`, page changée, fermé par Échap ; zone `options` de `SaveSlots2D` ; `leakcheck` des deux scènes sans fuite, 0 erreur, 0 avertissement.

### À vérifier à la main
Scène `GUIWidgets2D`, zone `screens`, bouton « Options » :
- tout régler au clavier seul, puis avec une vraie manette (gâchettes hautes pour les pages, stick), puis à la souris seule (molette comprise) ; les tests n'ont qu'une manette virtuelle ;
- page Display : changer mode, écran, résolution et fréquence, « Apply » ; laisser passer les 15 s (tout revient), recommencer en gardant ;
- quitter avec un choix en attente : la question propose Apply, Discard, Stay ;
- relancer la démo : les valeurs gardées sont là ;
- si possible, deux écrans de fréquences différentes : la liste des fréquences suit l'écran et la résolution choisis avant « Apply ».
