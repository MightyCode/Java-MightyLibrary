# SVG dans la GUI

**Statut : validé.**

Objectif « SVG dans la GUI » du point « Rendu SVG : suites » de `docs/later.md`, planifié seul : le point ne passe pas dans `current.md` (décision de l'utilisateur ; l'éclairage reste en tête de `later.md`).

## Décisions prises
1. Objectif planifié seul, sans déplacer le point « Rendu SVG : suites » dans `current.md`.
2. Fonds et icônes des composants : une **interface de dessin dans un rectangle pour un état** (`IGUIDrawable`), implémentations couleur, texture et SVG, portée par un **style de composant** (`ButtonStyle`) que le thème remplira plus tard.
3. États tirés d'un **même fichier SVG par ses ids** : groupes `normal`, `hover`, `pressed`, `disabled` par défaut (ids configurables dans le dessin), montrés/cachés par les poignées ; état absent = `normal` (désactivé absent : `normal` estompé) ; un fichier par état reste possible par la même interface.
4. Fond qui change de taille : **découpe en 9 en mode texture** ; icônes à échelle uniforme (vectoriel ou texture) ; découpe en 9 vectorielle laissée en limite.
5. Mode texture : **clé de l'image partagée par valeur de l'état des poignées** (deux renderers dans le même état partagent leur image, boutons ou non).
6. **Découpe en 9 générique** (toute texture, PNG compris : thème pixel art), l'image du SVG en source ; `SVGTexture` pour sprites et matériaux hors périmètre.
7. **Nouveau `Button`** (fond + icône facultative + texte, par son style) ; `BackgroundlessButton` supprimé ; `ScrollList` et `ValueSelector` dessinent leurs lignes et flèches en `Button`.
8. **Quatre états calculés par `GUI`** : `NORMAL`, `HOVERED` (souris, ou sélection au clavier/manette), `PRESSED` (action tenue pendant la sélection), `DISABLED` (`setEnabled(false)`) ; un état « focus » distinct vient avec la navigation Tab (« Options et menus du jeu »).
9. Marges de la découpe : données par le dessin (unités du viewBox), sinon lues d'un `<rect id="slice">` du fichier, sinon étirement sans découpe.
10. Démo : zone `svg-gui` de `GUIWidgets2D` + variante `gui` de `ReferenceSVG2D` (images de référence).
11. Manuel : un exemple testé dans `manual/examples` ; la page SVG reste l'objectif « Manuel » du point.
12. Mesure : mode `svg-buttons` de `Stress2D` et son cas dans `tools/stress.py`.

## Pour démarrer
- Lire : `docs/architecture/gui.md`, `docs/architecture/rendu-svg.md` (« Mode texture », poignées, coût), `docs/architecture/svg.md` (`find(id)`, alignement `preserveAspectRatio`), `docs/architecture/rendu-lot-2d.md` (format `SPRITE`, `textureRegion`), `docs/architecture/api-publique.md`, `docs/limites.md` (« Rendu SVG », dont « Mode texture : suites »), `docs/decisions.md` (« Chemins vectoriels et SVG »), `docs/later.md` (« Rendu SVG : suites », « Thème, tailles automatiques et langues », « Options et menus du jeu »).
- Branche de sujet depuis `dev` : `feature/svg-gui`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).

## Contexte : ce qui existe
- **GUI** (`mightylib/src/main/java/io/github/mightycode/mightylib/graphics/gui`, package `STABLE` : une Javadoc d'une ou deux phrases sur chaque type public, `PublicJavadocTest`) : `GUI` (base abstraite, accroches `GUIMouseSelected`, `display`, `mouseDisableIt`, `unload` ; `forceSelect`/`forceUnselect`, `isActivated(IInputManager, InputAction...)`, `setTrigger` ; caméra `referenceCamera()`, écran de la vue courante par défaut). Aucun état désactivé ni « appuyé », aucun style : tailles et couleurs en dur. `BackgroundlessButton` (`final`) : un `Text` et un `Text` montré pendant la sélection, survol par le rectangle du texte tourné. Utilisé par `ScrollList` (lignes ; piste et curseur en `RectangleRenderer`), `ValueSelector` (flèches `chooseLeft/Right`), `demo/.../scenes/Menu2D.java` et le jeu Historia (`historia-vision-stone/src/main/java/io/github/mightycode/historia/MainMenuScene.java`). `isActivated` est appelé par `GUI`, `GUIList`, `ScrollList` et `GUIListTest` (14 appels au 2026-12-18). `GUIList` : navigation haut/bas.
- **SVG** (`graphics/renderer/_2D/svg`, `EXPERIMENTAL`) : `SVGRenderer` (`final`, `extends Renderer`) : `setSize`, `setSizeToDocument`, `setReferenceDirection/Point`, `setCurrentColor`, `setOpacity`, `element(id)` → `SVGElementState` (poignée), `setDrawMode(ESVGDrawMode.TEXTURE)`, `setTextureSize`. Mode texture : image **partagée** par clé (`SVGData` et document, taille, `currentColor`, anticrénelage, espace de couleur) tant que toutes les poignées sont à l'état du fichier (`SVGElementStates.atFileState`), sinon image **propre** au renderer, refaite à chaque changement de poignée (`handlesVersion`) ; images rangées dans des pages (un appel pour 76 images partagées dans le cas `svg-1k-texture`) ; paliers `SVGTextureSteps` ; repli vectoriel pendant une géométrie d'instance.
- **Lecture** (`resources/svg`) : `SVGDocument.find(id)`, `findAll(id)`, viewBox, `ESVGAlign` (`preserveAspectRatio`). Un nœud caché à `id` est construit (limite « Formes cachées » de `limites.md`).
- **Lot 2D** : `DrawBatch2D` (format `BatchFormats.SPRITE`, `textureRegion(left, right, top, bottom)` par dessin). Aucune découpe en 9 dans le moteur (ni nine-patch).
- **Démo** : `GUIWidgets2D` (groupe `GUI_SOUND`, zones `widgets`, `textfield`), `Vector2D` (zones SVG), `ReferenceSVG2D` (variantes par argument : `texture`, `smil`, `smil-geometry`), `Stress2D` (modes parcourus par F : `rectangles`, `shapes`, `mix`, `svg`, culling ; T = SVG en texture ; `tools/stress.py`, cas `svg-1k`, `svg-1k-texture`…).
- **Ailleurs** : libGDX (style par composant, un `Drawable` par état `up`/`over`/`down`/`disabled`, images à part `imageUp`…, `NinePatchDrawable`), Godot (`StyleBox` par état dans le thème, `StyleBoxTexture` en 3 × 3, SVG converti en texture), Unity UI Toolkit (SVG en fond vectoriel, découpe en 9 par `-unity-slice-*`, états par pseudo-classes USS). Nom retenu « découpe en 9 » / `NineSlice` (Unity, CSS `border-image-slice`) plutôt que « nine-patch », qui désigne aussi le format `.9.png` d'Android à bordure de pixels.

## Décisions
- **État** (`EGUIState`) calculé par `GUI` à chaque tick par `update(IInputManager, InputAction...)` (une fois par tick, avant `display`) : `isActivated()` sans argument lit le résultat ; l'ancienne `isActivated(inputs, actions)` disparaît (changement cassant permis). `PRESSED` = une des actions tenue pendant que l'élément est sélectionné ; `DISABLED` : jamais activé, ni survolé ; `GUIList` saute un élément désactivé. Raison : état et activation lus d'une seule source, l'état connu au dessin.
- **`IGUIDrawable`** : `draw(x, y, largeur, hauteur, état)` en unités de la caméra de référence du composant (pixels virtuels de l'écran par défaut), `unload()` ; partagé par tous les composants d'un style (comme une `StyleBox` de Godot) : une implémentation qui a besoin d'un état par dessin le garde par état (un renderer par état au plus), pas par composant. Implémentable par le jeu (interface).
- **Implémentations** (`final`) : `ColorDrawable` (rectangle, arrondi facultatif, une couleur par état, repli sur `NORMAL`), `TextureDrawable` (texture ou région, teinte par état, découpe en 9 facultative), `SVGDrawable` (fichier, ids par état, découpe en 9 facultative, alignement uniforme par `ESVGAlign` sinon).
- **Découpe en 9** : calcul sans GL (`NineSlice` : 9 rectangles de destination et leurs régions de texture depuis le rectangle voulu, les marges et la région source ; centre étiré ; marges réduites à proportion quand le rectangle est plus petit que deux marges) ; dessin en 9 quads du format `SPRITE` dans un seul dessin du lot. Coins à la taille de leurs pixels source pour une texture ; pour un SVG, à la taille du document (1 unité du viewBox = 1 pixel virtuel de la caméra du composant), l'image faite à l'échelle de l'écran.
- **SVG en découpe en 9** : `SVGRenderer.setNineSlice(gauche, haut, droite, bas)` (unités du viewBox) / `clearNineSlice()` ; n'agit qu'en `TEXTURE` (en vectoriel : étirement simple, un WARNING `resources` une fois par renderer) ; l'image est faite à la taille du document à l'échelle de l'écran, puis posée en 9 parts. Marges du fichier : `SVGDocument` donne celles d'un `<rect>` d'id donné (`slice` par défaut ; boîte dans l'espace du viewBox, transformation du rectangle comprise) ; le `SVGDrawable` cache ce rectangle par sa poignée s'il est visible.
- **Clé par valeur des poignées** : la clé de l'image partagée ajoute la signature des poignées qui ne sont pas à l'état du fichier (valeurs comparées, pas l'identité) ; un renderer dont le fichier joue une animation SMIL garde son image propre (sa signature changerait à chaque frame) ; le repli vectoriel de la géométrie d'instance est inchangé. Les images partagées entrent dans le budget du cache comme aujourd'hui.
- **`Button`** (`final`, un `GUI`) : rectangle (`setPosition`, `setSize`, coin haut gauche, unités de la caméra de référence), survol par ce rectangle ; style `ButtonStyle` (`final`, champs par setters chaînés : fond, icône, taille et place de l'icône (`LEFT` ou seule), couleur du texte par état, marges intérieures) ; `ButtonStyle.textOnly()` reprend l'aspect de `BackgroundlessButton` (texte, couleur 0,3 sélectionné, aucun fond). Le style est partagé, jamais copié par le bouton ; le thème construira des `ButtonStyle`.
- Rien n'est exposé à Lua dans cet objectif (aucune GUI en Lua aujourd'hui).

## Étapes
1. **États de `GUI`** — `graphics/gui/EGUIState.java` (nouveau), `GUI.java` (`setEnabled`, `isEnabled`, `update(IInputManager, InputAction...)`, `state()`, `isActivated()`), `GUIList.java` (saute les désactivés ; appelle `update`), `ScrollList.java`, `ValueSelector.java`, `Menu2D.java` et les autres appelants migrés ; `GUIListTest` adapté. Tests (moteur sans fenêtre et entrées simulées, `MightyTest.headless`) : `NORMAL` → `HOVERED` par `forceSelect` → `PRESSED` tant que l'action est tenue → activation au déclencheur (`Pressed`/`Released`) ; désactivé : ni survol ni activation, sauté par `GUIList`. Fusionnable seule.
2. **Découpe en 9 générique** — `graphics/renderer/_2D/NineSlice.java` (calcul sans GL) et le dessin en 9 quads `SPRITE` (renderer `NineSliceRenderer` ou méthode du lot, au choix de l'implémentation tant qu'il fait un seul dessin). Tests du calcul : rectangles et régions pour un grand et un petit rectangle (marges réduites), une région d'atlas, marges nulles (un quad). Fusionnable seule.
3. **Dessins de la GUI** — `graphics/gui/IGUIDrawable.java`, `ColorDrawable.java`, `TextureDrawable.java` (découpe en 9 par l'étape 2). Tests sans GL du choix par état (repli sur `NORMAL`, teinte de `DISABLED`).
4. **Clé par valeur des poignées** — `SVGElementStates` (signature par valeur), clé des images de `SVGTextureImage`/du cache (`svg/internal`), statistique des images partagées (`stats`, commande `resources` si elle les montre). Tests sans GL : mêmes valeurs → même clé, une valeur différente → autre clé, retour à l'état du fichier → clé du fichier, renderer animé par SMIL → image propre. Fusionnable seule.
5. **SVG en découpe en 9** — `SVGRenderer.setNineSlice/clearNineSlice`, dessin de l'image en 9 parts (étape 2), `SVGDocument` (marges d'un `<rect>` par id) ; fichiers de test dans `mightylib/src/test/resources` (`TestFiles`). Tests : marges lues (rectangle simple, sous une transformation, id absent → aucune), WARNING du vectoriel.
6. **`SVGDrawable`** — ids par état et repli (`disabled` absent → `normal` estompé), un renderer par état utilisé, alignement uniforme ou découpe en 9 (marges du dessin, sinon du fichier), rectangle `slice` caché. Tests sans GL du choix des ids et des marges.
7. **`Button` et `ButtonStyle`** — `Button.java`, `ButtonStyle.java` ; `BackgroundlessButton.java` supprimé ; `ScrollList` (style de ligne), `ValueSelector` (flèches), `Menu2D` migrés. Tests : survol par le rectangle, couleur du texte par état, style partagé entre deux boutons.
8. **Démo, références, mesure** — zone `svg-gui` de `GUIWidgets2D` (voir « Démo »), fichiers `resources/svg/gui/…` et texture pixel art écrits pour le projet (`licence.md`) ; variante `gui` de `ReferenceSVG2D` et ses références (`python tools/references.py`) ; mode `svg-buttons` de `Stress2D` et cas `svg-1k-buttons` de `tools/stress.py` (seuil et nombre d'appels mesurés). Vérification : `python tools/scenario.py "scene GUIWidgets2D" wait-loaded "?gl summary"` puis la zone (Page Down), `leakcheck GUIWidgets2D`, `?resources` (images SVG partagées = nombre d'états × tailles).
9. **Exemple du manuel** — `manual/examples/.../SVGButtons.java` (un bouton SVG en 4 états, un désactivé, un large en découpe en 9) et son test.
10. **Docs** (liste plus bas), note pour Historia, « Bilan » ; suite complète, `scenario.py`, `manual.py build`.

## Démo
- `GUIWidgets2D`, nouvelle zone `svg-gui` (`DemoScenes` : `.zone("svg-gui", …)`, 100 caractères au plus) : une rangée de boutons d'un même fichier (normal, survolé, appuyé, désactivé), un bouton large en découpe en 9 (fichier avec `<rect id="slice">`), un bouton à icône et un à icône seule, une `ScrollList` à lignes SVG, un bouton pixel art en découpe en 9 d'un PNG ; bascule vectoriel/texture des icônes par une touche (aide F1 mise à jour). Interface fixe : exception à la caméra pilotée (`DemoZones.screen`).
- `ReferenceSVG2D` argument `gui` : les dessins d'un style dans chaque état (`IGUIDrawable.draw` avec l'état donné, sans entrée), un fond en découpe en 9 à trois tailles.
- `Stress2D` mode `svg-buttons` : 1 000 boutons d'états mêlés, survol qui se déplace.

## Documents à mettre à jour à la fin
- `docs/architecture/gui.md` : états, `IGUIDrawable` et ses implémentations, `Button`/`ButtonStyle`, `ScrollList`/`ValueSelector` en `Button` ; `BackgroundlessButton` retiré.
- `docs/architecture/rendu-svg.md` : clé par valeur des poignées, découpe en 9 en texture, coût du cas `svg-1k-buttons` (date) ; `docs/architecture/svg.md` : marges d'un `<rect>` par id ; `docs/architecture/rendu-lot-2d.md` : découpe en 9.
- `docs/decisions.md` : GUI (style + dessin par état, état calculé par `update`), SVG (états par ids, découpe en 9 en texture, clé par valeur).
- `docs/limites.md` : découpe en 9 vectorielle ; centre répété (*tile*) ; état « focus » ; `SVGTexture` pour sprites et matériaux (ligne de `later.md` déplacée ici) ; ce que l'implémentation laisse.
- `docs/later.md`, « Rendu SVG : suites » : puce « SVG dans la GUI » supprimée, test d'acceptation complété de la zone `svg-gui` de `GUIWidgets2D` ; « Thème… » : le thème construit des `ButtonStyle`.
- `docs/tests.md` (tests ajoutés), `docs/debug-tools.md` (statistique des images partagées si une commande la montre), `licence.md` (fichiers de la démo), `docs/architecture/demo.md` (zone).
- Historia : `docs/notes-moteur.md` du jeu, nouvelle section « Interface », note « (moteur, branche `feature/svg-gui`) » : `MainMenuScene` passe de `BackgroundlessButton` à `Button` (`ButtonStyle.textOnly()`), `update(inputs, actions)` puis `isActivated()` ; fonds pixel art par `TextureDrawable` en découpe en 9 ; `python tools/install.py` du moteur après la fusion (le jeu ne compile plus sans cette migration).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Découpe en 9 vectorielle (géométrie coupée aux lignes) : `limites.md`, « Rendu SVG ».
- `SVGTexture` pour sprites et matériaux : `limites.md`, « Rendu SVG ».
- Thème en JSON, `ThemeManager`, tailles automatiques : « Thème, tailles automatiques et langues » de `later.md`.
- État « focus », navigation Tab : « Options et menus du jeu » de `later.md`.
- Page SVG du manuel : objectif « Manuel » du point.

## Questions restantes
- Un `SVGRenderer` peut-il être dessiné plusieurs fois par frame à des positions différentes (un renderer par état partagé par tous les boutons d'un style) ? À vérifier par un test au début de l'étape 6 ; sinon le `SVGDrawable` tient un renderer par composant et par état utilisé (à signaler avant de continuer).

## Modèles recommandés
- Discussion A, étapes 1 à 7 : Claude Opus 5.5, effort `high` (API publique durable de la GUI, clé du cache SVG, découpe en 9 dans le lot).
- Discussion A, étapes 8 à 10 : Claude Sonnet 5.5, effort `medium` (démo, références, exemple, docs).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff à relire contre le plan, API `STABLE`).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/svg-gui.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/svg-gui`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`GUIWidgets2D` zone `svg-gui` : survol, appui tenu, bouton désactivé, bouton large en découpe en 9 sans coins déformés, bascule vectoriel/texture, `ScrollList` à lignes SVG ; `Menu2D` toujours navigable au clavier et à la souris ; menu principal d'Historia après sa migration). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/svg-gui`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait (branche `feature/svg-gui`, un commit par étape)
1. États de `GUI` : `EGUIState`, `update(entrées, actions)`, `state()`, `isActivated()`, `setEnabled` ; `GUIList` met à jour ses éléments et saute les désactivés ; `ScrollList` migré.
2. `NineSlice` (calcul sans GL) et `DrawBatch2D.nineSlice` / `drawNineSlice` (un dessin `SPRITE`).
3. `IGUIDrawable`, `ColorDrawable`, `TextureDrawable` (repli par état commun : `StateColors`, package).
4. Clé par valeur des poignées : `SVGHandleValues` dans `SVGTextureImage.Key`, `SVGElementStates.values()`/`shareableByValue()`, `SVGTextureCache.findShared`/`handlesSharedCount`, compteur dans `svg atlas`.
5. `SVGRenderer.setNineSlice`/`clearNineSlice`/`isNineSlice`, `SVGDocument.nineSliceMargins` (`NINE_SLICE_ID`).
6. `SVGDrawable` (ids par état, repli, marges, alignement, mode texture par défaut).
7. `Button`, `ButtonStyle` (`textOnly`), `EIconPlace` ; `BackgroundlessButton` supprimé ; `ScrollList` (`setRowStyle`), `ValueSelector`, `Menu2D` migrés.
8. Zone `svg-gui` de `GUIWidgets2D` (fichiers `gui-button`, `gui-row`, `gui-play`, cadre `pixelFrame` de `tools/generate_gui_frame.py`, lot `gui`), variante `gui` de `ReferenceSVG2D` et sa référence `windows-nvidia`, mode `svg-buttons` de `Stress2D` et cas `svg-1k-buttons` (0,95 ms, 3 appels).
9. Exemple `manual/examples` `SVGButtons` et `SVGButtonsTest`.
10. Docs : `gui.md`, `rendu-svg.md`, `svg.md`, `rendu-lot-2d.md`, `scenes.md`, `demo.md`, `decisions.md` (section GUI), `limites.md` (découpe en 9, `SVGTexture`, renderer à une image, section GUI, bug relevé), `later.md`, `tests.md`, `debug-tools.md`, `licence.md` ; note « Interface » dans `docs/notes-moteur.md` d'Historia (non commitée : le dépôt du jeu a d'autres changements en cours).

### Écarts au plan et raisons
- `IGUIDrawable.draw` prend la caméra en premier argument (`draw(caméra, x, y, largeur, hauteur, état)`) : un dessin partagé ne connaît pas la caméra de référence de chaque élément.
- Question restante : un `SVGRenderer` se dessine bien plusieurs fois par frame à des places différentes, mais en texture il ne tient qu'une image (deux tailles dans une frame : jamais faite). Décision de l'utilisateur : `SVGDrawable` tient un renderer **par apparence et par taille** (pas par composant) ; limite notée.
- Le normal estompé (`disabled` absent) partage l'image du normal : l'opacité est celle du renderer, posée sur le quad, hors de la clé.
- En vectoriel, un `SVGRenderer` en découpe en 9 est dessiné « comme sans elle » (son `preserveAspectRatio`), pas étiré.
- Tests de l'étape 1 sans `MightyTest.headless` : le kit dépend de la bibliothèque, ses tests ne peuvent pas l'utiliser ; entrées simulées de `GUIListTest`. Tests de `Button` en GL dans le kit (`ButtonGLTest`), sa `Text` demandant une vue.
- `ScrollList` : le survol suit la bande de la ligne (son bouton), plus seulement son texte ; ses lignes n'ont plus les flèches `->…<-` (bande claire survolée, style remplaçable).
- `Menu2D` garde son clic à la souris (`GUIMouseSelected` + clic) : la zone choisie au clavier force la sélection de Quit, un clic ailleurs l'aurait activé.
- Mode `svg-buttons` ajouté en fin de cycle F (après `culling`) pour ne pas décaler les modes existants ; boutons toujours en texture.
- Fichiers d'un `SVGDrawable`/`TextureDrawable` : chargés par le lot de la scène (lot `gui` de la démo, `getInvolvedBatch`) ; l'exemple du manuel enregistre `SVGDataLoader`.
- Vue `gui` de `ReferenceImagesGLTest` avec une tolérance (bords jusqu'à 18 niveaux sur 2,5 % des pixels au plus) : une image partagée faite par `GUIWidgets2D` pendant le test de fumée diffère au bord des formes ; noté *(bug relevé)* dans `limites.md`, cause à chercher.

### Vérifié et comment
- Tests par étape (`GUIListTest`, `NineSliceTest`, `DrawBatch2DTest`, `GUIDrawablesTest`, `SVGElementStatesTest`, `SVGTextureCacheTest`, `SVGDocumentTest`, `SVGGenComTest`, `SVGTextureGLTest`, `ButtonGLTest`, `ScrollListGLTest`, `ValueSelectorGLTest`, `DemoScenesTest`, test de fumée, `Stress2DGLTest`, `ReferenceImagesGLTest`, `SVGButtonsTest`, `PublicJavadocTest`, `ApiStatusTest`) . Dernière étape : `mvn -o -q install` (suite complète, tous modules) vert ; `python -m unittest discover -s tools/tests` vert ; `python tools/manual.py build` sans erreur (Javadoc et doclint compris) ; `Menu2D` en jeu : « ->Quit<- » au survol de Quit, « Quit » quand la souris part (`?gl text --contains Quit`).
- En jeu (`scenario.py`) : zone `svg-gui` capturée (survol, désactivé, découpe en 9 sans coins déformés, icône + texte, icône seule, cadre pixel art, liste à lignes SVG), bascule T et clic, `leakcheck GUIWidgets2D 4` sans fuite, aucun ERROR ni WARNING ; variante `ReferenceSVG2D gui` capturée.
- `python tools/stress.py --case svg-1k-buttons --repeat 3` : 0,95 ms (0,9 à 1,0), 3 appels.

### À vérifier à la main
- `GUIWidgets2D`, zone `svg-gui` (Page Down) : survol (bouton plus clair), appui tenu (bouton plus sombre, décalé d'un pixel), « Locked » gris et jamais activé, bouton large en découpe en 9 aux coins arrondis non déformés, « Start » (icône + texte), icône seule (engrenage), cadre pixel art (coins nets, teinte par état), `ScrollList` à lignes SVG (survol doré, molette, clic : « Activated » en haut à droite) ; T bascule les icônes vectoriel/texture (« Icons: … »).
- `Menu2D` : toujours navigable au clavier (W/S, Entrée) et à la souris ; « ->Quit<- » au survol et quand la zone Quit est choisie au clavier, clic sur Quit seulement sous la souris, « Sort » au clic et par Tab.
- Historia : menu principal après sa migration (note « Interface » de `docs/notes-moteur.md`) et `python tools/install.py` du moteur.
- CI : la série `linux-mesa-llvmpipe` n'a pas `ReferenceSVG2D-gui` : `python tools/references.py --from-ci` après le premier passage rouge de la CI.
