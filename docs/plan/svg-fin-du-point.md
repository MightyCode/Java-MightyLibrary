# Fin du point « Rendu SVG : suites » : vrais exports dans la démo, manuel du SVG

**Statut : validé.**

Décisions prises :
- Ce plan **clôt le point** « Rendu SVG : suites » de `later.md` en une branche : zone `exports` de `Vector2D` avec de vrais fichiers d'éditeurs (test d'acceptation), sa variante de références d'images, puis le manuel du SVG en anglais.
- `current.md` reste vide ; la section « Rendu SVG : suites » est retirée de `later.md` à la fin.
- Icônes réelles trouvées pour le projet, de licence connue : **Tango Desktop Project** (fichiers d'Inkscape, domaine public depuis la 0.8.90) et **Fluent Emoji** de Microsoft (ids `paint0_linear_…` typiques de Figma, MIT, à vérifier sur le dépôt officiel). Deux ou trois de chaque set dessinées fidèlement (ni filtre ni masque) + une avec un filtre (ombre floue) pour montrer le WARNING et ce qui manque.
- Les trois exports actuels des tests (`mightylib/src/test/resources/svg/exports/example-*.svg`, source externe sans ligne dans `licence.md`) sont **remplacés** par ces icônes et supprimés.
- Zone `exports` : chaque fichier en vectoriel et en texture côte à côte, à deux tailles ; un calque du fichier d'Inkscape montré ou caché par sa poignée (`element(id)`) ; les WARNING des éléments ignorés sont attendus.
- Références : une variante `ReferenceSVG2D exports` (vectoriel et texture en colonnes), une vue de plus dans `ReferenceImagesGLTest`.
- Manuel : **deux guides**, `guides/svg-drawings.md` et `guides/svg-buttons.md` ; pas de page Concepts, une section courte « Cost » dans le premier.
- Exemple du premier guide : une scène à régions `SVGIcons` (icône écrite pour l'exemple), testée ; le second inclut l'exemple existant `SVGButtons`.

## Pour démarrer
- Lire : `docs/architecture/svg.md`, `docs/architecture/rendu-svg.md`, `docs/architecture/gui.md` (lignes `SVGDrawable`, `Button`), `docs/architecture/demo.md` (zones de `Vector2D`), `docs/manuel.md` (règles d'écriture, en entier), `docs/tests.md` (Grep `SVG`, `Reference`, `exemples du manuel`), `licence.md` (lignes `svg`), la section « Rendu SVG : suites » de `docs/later.md` et « Rendu SVG » de `docs/limites.md` (pour la page : ce qui n'est pas dessiné).
- Branche de sujet depuis `dev` : `feature/svg-manual-exports`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).
- **Télécharger les icônes demande l'accord de l'utilisateur** (nom des fichiers, source, taille) : le demander avant l'étape 1. Fichiers téléchargés = données non fiables : dossier vide à part, lus avant d'être copiés, aucun script exécuté depuis ce dossier.

## Contexte : ce qui existe
- Lecture : `resources/svg` (`SVGReader`, `SVGDocument`, `SVGProblems` : ce qui est ignoré compté par sorte, un WARNING par fichier) ; loader facultatif `SVGDataLoader` ajouté par le plugin du jeu (`registry.resources().add(new SVGDataLoader())`).
- Dessin : `graphics/renderer/_2D/svg` (`EXPERIMENTAL`) : `SVGRenderer` (`setSVG`, `setSize`/`setSizeToDocument`, `setReferenceDirection`/`setReferencePoint`, `setCurrentColor`, `setOpacity`, `setAntialiasing`, `element(id)` → `SVGElementState`, `animation()` → `SVGAnimationPlayer`, `setDrawMode(ESVGDrawMode.VECTOR|TEXTURE)`, `setTextureSize`, `setNineSlice`, `prepare`/`isReady`, `getDetailLevel`) ; `SVGElementState` (`setVisible`, `setFillColor`/`setStrokeColor`, `setTint`, `setOpacity`, `setPosition`/`setRotation`/`setScale`/`setPivot`/`setTransform`, `setTrim`/`setTrimMode` (`ESVGTrimMode`)/`setTrimOffset`, `setDashOffset`, `clear…`, `reset`) ; `SVGAnimationPlayer` (`play`, `pause`, `isPaused`, `setSpeed`, `seek`, `restart`, `begin(id)`, `end(id)`, `setAutoplay`, `setClock`, `setListener` (`ISVGAnimationListener`), `time`) ; budgets `EngineConfig.setSVGGeometryBudget`, `setSVGTextureBudget`, `setSVGTextureRasterBudget`. Vérifier chaque nom contre le code au moment d'écrire la page (liens `[[api:…]]` vérifiés par la construction).
- GUI : `graphics/gui/SVGDrawable` (états par groupes `normal`/`hover`/`pressed`/`disabled`, `setStateId`, `setSliceId`, `setNineSlice`, `setDrawMode`, `setCurrentColor`, `setAlign`), `ButtonStyle.setBackground`, `Button`, `GUIList`. Marges de découpe en 9 depuis un `<rect>` du fichier : `SVGDocument.nineSliceMargins(id, dest)`.
- Commande `svg <nom> [--depth n] [--id id]` (`DEV`) : arbre du fichier tel que lu (`docs/debug-tools.md`).
- Démo : `demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/Vector2D.java` (zones placées par `DemoZones.place`, rectangles `{gauche, haut, largeur, hauteur}` en tête de classe ; une classe par zone dans `scenes/vector/` : `SVGZone`, `TextureZone` (vectoriel et texture côte à côte, `MODE_KEY`), `ElementsZone` (poignées, `ALERT_KEY`)… ; touches dans `demoHelp.keys(…)`) ; zones déclarées dans `scenes/DemoScenes.java` (`.zone("svg-texture", …)`, 100 caractères au plus) ; fichiers dans `demo/src/main/resources/assets/demo/svg/` (svg-spinners copiés avec leur `svg-spinners-LICENSE.txt` : modèle à suivre pour Fluent Emoji).
- Références : `ReferenceSVG2D` (variantes par argument : `texture`, `smil`, `smil-geometry`, `gui`), `ReferenceImagesGLTest`, `python tools/references.py` (`docs/tests.md`, « Références d'images »). Une scène `Reference*` ne se modifie jamais sans régénérer ses références.
- Tests des exports : `SVGExportsTest` (`figma`, `illustrator`, `inkscape` : problèmes signalés, taille, nombre de nœuds et de chemins, ids, peintures), `SVGPathGeometryTest.exportsOfTheEditors` (chaque chemin aplati et rempli), `SVGGeometryTest` (ligne ≈ 780 : liste des fichiers `svg/exports/example-<éditeur>.svg`).
- Manuel : `manual/en/guides/` (gabarit : `docs/manuel.md`), `guides/index.md` (une ligne par guide), `guides/world-units.md` (section « SVG drawings » : taille par le PPU, à lier, pas à recopier) ; navigation écrite par `tools/manual.py` (`NAV`) ; exemple `manual/examples/src/main/java/io/github/mightycode/mightylibmanual/SVGButtons.java` (régions `style`, `buttons`, `update` ; sa Javadoc dit « The example of the page about the GUI ») et `SVGButtonsTest`, fichiers `manual/examples/src/main/resources/assets/buttons/`.
- Boîte d'Historia (`manques-moteur.md`) : vide au 2026-12-19, rien à ranger ni à supprimer.

## Décisions
- Fichiers dans `demo/src/main/resources/assets/demo/svg/exports/` (`tango-<nom>.svg`, `fluent-<nom>.svg`, licence MIT de Fluent Emoji copiée en `fluent-emoji-LICENSE.txt`) et leurs copies de test dans `mightylib/src/test/resources/svg/exports/` (mêmes noms : règle des copies de `licence.md`). Fichiers copiés tels quels (aucune retouche : c'est le test de vrais exports) ; une retouche nécessaire est notée dans `licence.md` comme pour les svg-spinners.
- Choix des icônes : Tango avec au moins un calque Inkscape (`inkscape:groupmode="layer"` à `id`) pour la poignée, des dégradés et des transformations ; Fluent avec dégradés linéaires et radiaux ; l'icône « avec filtre » de l'un des deux sets. Vérifier chaque fichier par `svg <nom>` et `SVGDocument.problems()` avant de le garder.
- Tango : prendre les fichiers d'une version ≥ 0.8.90 (domaine public ; les plus anciennes sont en CC BY-SA 2.5), source notée avec sa date de copie.
- La zone ne montre que ce qu'aucune autre ne montre : de vrais exports, les deux modes, un calque d'Inkscape ; pas d'animation (les vrais exports n'en ont pas ; l'animation par le fichier de vrais fichiers est dans la zone `smil` avec les svg-spinners).
- Guides sans rien de la démo (règle du manuel) ; le français viendra en lot avant la version publiée.

## Étapes
1. **Icônes réelles et tests des exports** — télécharger (accord de l'utilisateur), choisir, copier dans les deux dossiers ; `licence.md` (deux lignes : Tango, Fluent Emoji ; retirer toute mention des anciens exports) ; supprimer `example-figma.svg`, `example-illustrator.svg`, `example-inkscape.svg` ; réécrire `SVGExportsTest` (un test par fichier : problèmes attendus exactement, taille, nombre de nœuds et de chemins, un id de calque d'Inkscape trouvé, une peinture de dégradé de Fluent) ; `SVGPathGeometryTest.exportsOfTheEditors` et `SVGGeometryTest` sur les nouveaux noms. Tests : `-pl mightylib -Dtest=SVGExportsTest,SVGPathGeometryTest,SVGGeometryTest`. Une icône mal lue (bug du lecteur ou du tessellateur) : la noter dans `limites.md` (*bug relevé*) et la signaler, ne pas la corriger dans ce plan sauf accord. Fusionnable seule.
2. **Zone `exports` de `Vector2D`** — `scenes/vector/ExportsZone.java` (sur le modèle de `TextureZone`) : par fichier, une rangée : petite taille et grande taille en vectoriel, puis les mêmes en texture ; nom du fichier écrit dessous comme les autres zones ; une touche libre `ExportsZone.LAYER_KEY` montre ou cache le calque choisi du fichier d'Inkscape (`element(id).setVisible`) dans les deux modes ; rectangle libre ajouté en tête de `Vector2D` (sans recouvrir une zone), `zones.place`, ligne d'aide de la touche ; `.zone("exports", "Real exports: icons of Inkscape and Figma in vector and texture, a layer shown or hidden")` (≤ 100 caractères) dans `DemoScenes`. Tests : `DemoScenesTest` ; vérification en jeu : `python tools/scenario.py "scene Vector2D" wait-loaded "zone exports" "?gl summary" "input key <LAYER_KEY>"` puis `leakcheck Vector2D` ; rien en ERROR (les WARNING de l'icône à filtre attendus ; si le test de fumée les refuse, s'arrêter et demander). Fusionnable avec l'étape 1.
3. **Références `ReferenceSVG2D exports`** — variante `exports` (argument comme `texture`) : les icônes de l'étape 1 en deux colonnes (vectoriel, texture), une taille, calque montré ; vue ajoutée à `ReferenceImagesGLTest` ; `python tools/references.py` pour la seule nouvelle vue (les autres vues inchangées et toujours vertes) ; ligne de `docs/tests.md`.
4. **Exemple `SVGIcons`** (`manual/examples`) — scène à régions : `plugin` (loader SVG et fichiers du jeu), `draw` (renderer, `setSize` en unités, point de référence, `setCurrentColor`), `texture` (`setDrawMode(ESVGDrawMode.TEXTURE)`), `element` (une poignée : cacher un élément, changer sa couleur), `animation` (le lecteur du fichier : pause, vitesse, `begin(id)`) ; une icône écrite pour l'exemple dans `manual/examples/src/main/resources/assets/icons/svg/` (un groupe à id, une `<animate>` à `begin="indefinite"`), son lot `.batch` comme `buttons`. `SVGIconsTest` (`@MightySceneTest`, tag `gl`, sur le modèle de `SVGButtonsTest`) : la scène se lance, ni ERROR ni fuite, la poignée cache bien l'élément, l'animation démarre après `begin`. Ligne dans `licence.md` (écrit pour le projet). Tests : `-pl manual/examples -Dtest=SVGIconsTest,SVGButtonsTest -am -Dsurefire.failIfNoSpecifiedTests=false`.
5. **Guide `guides/svg-drawings.md`** — gabarit de `docs/manuel.md` : à quoi sert ; exemple minimal (région `draw`) ; « Load the files » (loader du plugin, lot) ; « Draw » (taille → lien vers `world-units.md#svg-drawings`, point de référence, `currentColor`, opacité, anticrénelage) ; « Vector or texture » (quand choisir : vectoriel pour ce qui change ou s'agrandit, texture pour beaucoup d'icônes fixes ou une opacité de groupe exacte ; `setTextureSize` ; découpe en 9 → guide des boutons) ; « Elements of the file » (poignées par id, ce qu'on peut changer, trim) ; « Animations of the file » (SMIL lu, lecteur, événements `begin(id)`, écouteur) ; « Export from your editor » (Inkscape : SVG simple ou Inkscape, texte en chemins, calques = groupes à id ; Figma : texte vectorisé, ids depuis les noms des calques ; ce qui n'est pas dessiné : texte, filtres, masques, marqueurs, images, motifs, `<svg>` imbriqué, et le WARNING qui les liste) ; « Cost » (géométrie partagée par fichier et par niveau de détail, niveau choisi par la taille à l'écran, budgets `EngineConfig`, renderer animé = travail par frame) ; « Debug » (commande `svg`, `SVGDocument.problems()`) ; « See also ». Ligne dans `guides/index.md`, lien depuis `world-units.md`, navigation.
6. **Guide `guides/svg-buttons.md`** — à quoi sert ; exemple (régions `style`, `buttons`, `update` de `SVGButtons`) ; « The states of the file » (groupes par état, `setStateId`) ; « Nine-slice » (le `<rect>` `slice`, `setSliceId`, coins gardés) ; « Icons and colors » (`setCurrentColor`, `setAlign`, mode texture) ; « See also ». Javadoc de `SVGButtons` : « The example of the guide SVG buttons ». Ligne dans `guides/index.md`, navigation. `python tools/manual.py build` et `python -m unittest discover -s tools/tests`.
7. **Docs, suite complète** — documents ci-dessous ; `mvn -o -q test`, `python tools/scenario.py` (zone `exports`, `leakcheck Vector2D`, `scene ReferenceSVG2D exports`), `python tools/manual.py build`, `python tools/coverage.py` (plancher relevé si les tests l'ont fait monter).

## Démo
- Groupe existant : zone `exports` ajoutée à `Vector2D` (aucune nouvelle scène) ; aide (F1) : la touche du calque.
- Exemples du manuel : `SVGIcons` (nouveau), `SVGButtons` (existant, enfin inclus).

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : zone `exports` dans la liste de `Vector2D`.
- `docs/architecture/svg.md` / `rendu-svg.md` : seulement si une étape a changé le comportement (rien de prévu).
- `docs/tests.md` : `SVGExportsTest` (nouveaux fichiers), `SVGIconsTest`, vue `exports` des références.
- `licence.md` : Tango, Fluent Emoji, icône de `SVGIcons` ; plus aucune trace des anciens exports.
- `docs/later.md` : supprimer la section « Rendu SVG : suites » ; réécrire la phrase de la feuille de route « Un point qui ne sert qu'un autre jeu (le clicker en SVG : « Rendu SVG : suites ») attend son tour plus bas » (le point n'existe plus).
- `docs/limites.md` : retirer « Hors du point « Rendu SVG : suites » de `later.md`. » en tête de la section « Rendu SVG » ; y ajouter ce que les vrais exports ont montré (éléments ignorés, écarts visibles).
- `docs/debug-tools.md` : rien de prévu (aucune commande nouvelle).
- `docs/decisions.md`, `docs/futur-discussion.md`, `CLAUDE.md`, `docs/current.md` : rien de prévu.
- **Supprimer ce plan** (discussion B).

## Hors périmètre
- Traduction française des deux guides : en lot avant la version publiée (`docs/manuel.md`, « Langues ») ; elles s'ajoutent à la liste de « Manuel : pages des systèmes existants et générateur » de `later.md`.
- Toutes les limites de « Rendu SVG » et « Chemins vectoriels » de `limites.md` (filtres, masques, texte, dégradés `linearRGB`, mode texture…) : restent des suites « si un jeu le demande ».
- *(bug relevé)* « Image partagée faite par une autre scène » (`limites.md`, Rendu SVG) : non traité ici.

## Questions restantes
- Aucune (le choix précis des icônes se fait à l'étape 1, selon les critères de « Décisions »).

## Modèles recommandés
- Discussion A, étapes 1 à 3 (choix des fichiers, tests d'exports, zone, références) : Claude Opus 5.5, effort medium (code de démo sur un modèle existant, tests à écrire avec soin).
- Étapes 4 à 6 (exemple et guides) : Claude Opus 5.5, effort high (pages qui doivent dire juste l'API réelle, liens vérifiés).
- Étape 7 (docs) : Claude Opus 5.5, effort medium.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort high (diff de docs, de démo et de fichiers externes à relire contre le plan et les licences).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/svg-fin-du-point.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/svg-manual-exports`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Vector2D`, zone `exports` : les icônes dans les deux modes à deux tailles, la touche du calque ; `ReferenceSVG2D exports` ; les deux guides dans `python tools/manual.py serve`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/svg-manual-exports`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étape 1 : icônes Tango 0.8.90 (`document-new`, `dialog-error`, `face-smile`) et Fluent Emoji (`gem-stone`, `red-apple`), copiées telles quelles dans `assets/demo/svg/exports/` et `mightylib/src/test/resources/svg/exports/` (licence MIT de Fluent jointe) ; `SVGExportsTest` (un test par fichier), `SVGPathGeometryTest` et `SVGGeometryTest` sur tout le dossier `svg/exports` (`SVGTestAccess.exports()`) ; deux lignes de `licence.md`.
- Étape 2 : `scenes/vector/ExportsZone` (petite et grande taille en vectoriel puis en texture, H cache ou montre le calque « new » de `tango-document-new`), zone `exports` dans `Vector2D` et `DemoScenes`, test dans `Vector2DTest`.
- Étape 3 : variante `ReferenceSVG2D exports`, vue `exports` de `ReferenceImagesGLTest`, référence de la série `windows-nvidia`.
- Étape 4 : exemple `SVGIcons` (régions `plugin`, `draw`, `texture`, `element`, `animation`, `update`), icône `assets/icons/svg/gem.svg` et son lot, `SVGIconsTest`.
- Étapes 5 et 6 : guides `guides/svg-drawings.md` et `guides/svg-buttons.md`, index, navigation, lien depuis `world-units.md`, Javadoc de `SVGButtons`.
- Étape 7 : `later.md` (point retiré, phrase de la feuille de route, guides à traduire), `limites.md`, `demo.md`, `tests.md`.

### Écarts au plan et raisons
- Les trois exports `example-*` (dessins de l'auteur, notés dans `licence.md`, seuls tests d'un export d'Illustrator et d'un dégradé maillé) sont **gardés** à côté des icônes, sur décision de l'utilisateur : le plan les croyait de source externe.
- Fluent Emoji : deux icônes au lieu de deux ou trois sans filtre, 7 des 8 essayées ont des filtres ; `red-apple` est l'icône à filtre.
- Icône de `SVGIcons` : le flash prévu en opacité animée est une pulsation (`animateTransform`) : un fichier dont une opacité est animée n'a que des images propres, jamais partagées. Les petites icônes de la région `texture` sont figées (`setAutoplay(false)`) pour partager une image (vérifié par `SVGIconsTest` dans les données de `svg atlas`).
- Étapes 5 et 6 en un commit (la navigation nomme les deux pages).
- Hors plan : `leakcheck Vector2D` signalait par moments une fuite (mesh et texture du rasteriseur SVG) : pas une fuite, des objets de fabrication créés à la demande et gardés tant que l'atlas a des images, faits après le tour de chauffe. `tools/scenario.py` attend désormais que chaque scène ait fait ses géométries et images SVG (`wait_svg_made`, testé dans `test_scenario.py`) ; `debug-tools.md` le dit.
- Bugs relevés (`limites.md`) : objets de l'atlas libérés après le contrôle de fuite du kit (`SVGIconsTest` quitte la scène et attend deux frames) ; `leakcheck Vector2D` voit parfois une référence de police en moins (`Texture.engineSans`).

### Vérifié
- Tests du système à chaque étape, suite complète `mvn -o -q test` verte, couverture `python tools/coverage.py` à 90 % (plancher de 90 inchangé), `python tools/manual.py build` et `python -m unittest discover -s tools/tests` verts.
- En jeu (`scenario.py`) : zone `exports`, touche H, aucune ERROR (4 WARNING attendus de `fluent-red-apple`), `scene ReferenceSVG2D exports` ; `leakcheck Vector2D` propre 6 fois sur 7 après la correction (la 7e : la police ci-dessus).
- Capture de `ReferenceSVG2D exports` regardée : les cinq icônes identiques en vectoriel et en texture.

### À vérifier à la main
- Scène `Vector2D`, `zone exports` : les cinq icônes à deux tailles, en vectoriel à gauche et en texture à droite, sans écart visible ; H cache puis remontre l'étoile « new » de la feuille dans les quatre copies ; zoom (molette) : le vectoriel reste net, la texture se refait par paliers.
- `scene ReferenceSVG2D exports` : deux colonnes identiques.
- `python tools/manual.py serve` : les guides « SVG drawings » et « SVG buttons » (inclusions, liens vers l'API, lien depuis « Units of the world »).
- CI : la vue `exports` n'a de référence que pour `windows-nvidia` ; la série Linux (`linux-mesa-llvmpipe`) se prend par `python tools/references.py --from-ci` après le premier passage rouge.
