# Plan — SVG : éléments modifiables par le jeu

**Statut : validé** (2026-12-17). Premier objectif de « Rendu SVG : suites » (`docs/later.md`), planifié seul : le point **ne passe pas** dans `current.md` (la feuille de route « Historia d'abord » reste inchangée).

Décisions prises :
- Objectif limité à ce qui **ne change jamais la géométrie partagée** : transformation, opacité, couleurs, teinte, visibilité. Le tracé progressif, le décalage des tirets et l'élément découpé qui bouge deviennent un objectif séparé (« géométrie par instance »), avant les animations SMIL qui en ont besoin.
- API : une **poignée** `SVGElementState`, obtenue une fois par `renderer.element("bras")`, propre au renderer, sans allocation par frame.
- Un nœud copié par `<use>` suit son original (comme le DOM : les copies sont vivantes) ; pour piloter une seule copie, on vise l'`id` du `<use>`.
- Transformation **relative à la pose du fichier**, dans le repère du parent du nœud, en unités du SVG : décalage, rotation, échelle autour d'un pivot (centre de la boîte du nœud par défaut) ; `setTransform` pour un cas avancé.
- Les nœuds cachés dans le fichier (`display: none`, `visibility: hidden`) sont **construits** et marqués cachés : le jeu peut les montrer.
- Couleurs : `setFillColor`/`setStrokeColor` **remplacent** la peinture (un dégradé devient la couleur, `none` reste `none`), `setTint` **multiplie** (dégradés compris), `clear…` rend la valeur du fichier.
- Clip posé sur un ancêtre d'un nœud que le jeu transforme : **limite + WARNING** (le clip, cuit dans la géométrie, suit l'élément) ; juste quand le clip est sur le nœud ou sous lui.
- `setSVG` (autre fichier) et le rechargement **gardent les poignées** : chacune cherche son `id` dans le nouveau document et garde son état.
- Démo : une zone `elements` dans `Vector2D` et une pose figée dans `ReferenceSVG2D` (références régénérées).

## Pour démarrer
- Lire : `docs/architecture/rendu-svg.md` et `svg.md` (en entier, deux fichiers courts mais denses), `docs/decisions.md` lignes « Fichier SVG écrit par sommets… » et « Contours sans double couleur… », `docs/limites.md` section « Rendu SVG », `docs/later.md` section « Rendu SVG : suites », `docs/tests.md` lignes 89–92 (SVG), `docs/architecture/api-publique.md` (classe `final`, statut du package, Javadoc).
- Branche de sujet depuis `dev` : `feature/svg-elements`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Arbre** (`mightylib/.../resources/svg`, `EXPERIMENTAL`) : `SVGDocument` immuable, partagé ; `find(id)` ne rend que l'original (premier `id` gagne, doublon signalé). `SVGNode` : `id()`, `transform()` local, `style()`, `parent()`. Les copies de `<use>` sont reconstruites depuis l'élément source par `SVGTreeBuilder.node(…, copy = true, …)` (ligne ≈ 599) et **gardent l'`id` de leur original**, sans lien vers lui.
- **Géométrie** (`graphics/renderer/_2D/svg/internal/SVGGeometry`, immuable, sans GL, construite par `SVGGeometryBuilder` sur les workers) : un `Element` par **forme** dessinée (les groupes y sont aplatis), avec `transform()` cumulée racine ← forme, peintures, opacité cumulée (groupes multipliés). Parties (`PART_*`) en ordre du document, référencent leur élément. `SVGGeometryBuilder.visit` saute un nœud `!displayed()` (ligne ≈ 139) et `addShape` une forme `!style.visible()` (ligne ≈ 296). Clips intersectés dans la géométrie (`fillClipped`). Boîte de la géométrie + marge en pixels pour le culling.
- **Renderer** (`graphics/renderer/_2D/svg/SVGRenderer`, `final`, 700 lignes) : `computeRows()` calcule, par élément, les deux lignes du modèle (renderer × `viewportTransform` × `Element.transform()`) dans `rows` (6 floats par élément) ; `writeBatchDraw` et `fillMesh` (dessin seul) écrivent chaque sommet avec la ligne de son élément et la couleur de `color(shape, kind, gradient)` (peinture, `currentColor`, alpha × opacités forme et renderer ; blanc × opacités pour un dégradé) ; une partie d'alpha nul n'est pas écrite. Niveau de détail par `level()` (pixels à l'écran par unité de la racine), culling par `viewCullBounds` (boîte de la géométrie). Le dessin seul renvoie seulement modèles, couleurs et épaisseurs quand rien d'autre ne change.
- **Tweenings** (`physics/tweenings`) : modèle « tirer » (`update`, `value()`), `FloatTweening`, `Vector2fTweening` : le jeu recopie la valeur dans un setter. Aucune liaison à prévoir : des setters `float` suffisent.
- **Lua** : aucun renderer n'est exposé aux scripts (`scripting/`) : les poignées non plus (hors périmètre).
- **Tests** : `SVGGeometryTest` (sans GL), `SVGReferencesTest` (`use`/`symbol`), `SVGRendererGLTest` (kit : seul = lot au pixel près, `currentColor`, opacité…), `BatchFormatTest` ; références d'images `ReferenceSVG2D` ; banc `tools/stress.py` cas `svg` (≈ 84 ms pour 1 000 icônes, 11 ms à 10 % visibles, 2026-12-16).
- **Ailleurs** : ThorVG (`Picture::paint(Accessor::id("nom"))`, objet persistant qu'on transforme), Lottie (`KeyPath` + propriété + rappel, `null` retire la surcharge), Rive (trim path recalculé sur le CPU, en cache jusqu'au changement) ; Unity Vector Graphics et Godot n'ont pas d'accès aux éléments. Modèle commun repris ici : poignée obtenue une fois, état par instance, surcharge qu'on retire.

## Décisions (détail)
1. **Nœuds visés** : une poignée vise un `id` ; elle agit sur le nœud original qui le porte (`find`) **et sur ses copies** par `<use>` (lien `SVGNode.original()`, étape 1). Un doublon d'`id` non trouvé par `find` (deuxième élément du fichier au même `id`) n'est pas visé.
2. **Table des nœuds dans la géométrie** : pour chaque nœud qui porte un `id` (originaux et copies), la plage contiguë de ses éléments (ordre du document), la transformation cumulée racine ← parent du nœud (`P`) et son inverse, la boîte de la pose du fichier dans le repère du parent (pivot par défaut, culling), sa visibilité dans le fichier, et s'il a un ancêtre strict découpé (WARNING). Index `id` → nœuds de la table. Les plages sont imbriquées (arbre) : un parcours en ordre du document avec une pile suffit pour composer.
3. **Transformation** : état `T` dans le repère du parent du nœud = `translate(position) · translate(pivot) · rotate(rotation) · scale(sx, sy) · translate(-pivot)`, ou la matrice de `setTransform` (qui remet position, rotation et échelle à zéro). Pour un élément sous les nœuds modifiés `N1` (extérieur) … `Nk` (intérieur) : `E' = P1·T1·P1⁻¹ · … · Pk·Tk·Pk⁻¹ · E` (conjugués composés de l'extérieur vers l'intérieur : exact, car `P2` part de la pose du fichier). Rotation en radians, unités du SVG (racine du nœud), pivot dans le repère du parent ; boîte vide = pivot à l'origine du nœud.
4. **Opacité et teinte** : multipliées (celles du fichier, des groupes, du renderer et des poignées englobantes). **Couleurs** de remplacement : la poignée la plus intérieure gagne ; s'applique aux formes du nœud qui ont cette peinture (`none` reste `none`) ; remplace un dégradé (numéro de ligne 0) et `currentColor`. Teinte : RGB et alpha multipliés à la couleur finale, dégradés compris (le shader multiplie déjà la rampe par la couleur du sommet).
5. **Visibilité** : un élément est dessiné si tous les nœuds à poignée de sa chaîne sont visibles (état de la poignée, sinon visibilité du fichier) et si le fichier ne le cache pas par un nœud sans `id`. Sont construits tous les éléments qu'une poignée peut montrer : un élément caché seulement par des nœuds sans `id` (aucune poignée ne peut le montrer) n'est pas construit. Un élément caché par `visibility` (héritée) est attribué au plus proche nœud à `id` parmi lui et ses ancêtres. Construits mais cachés, ils ne sont pas écrits (comme une partie d'alpha nul) ; ils comptent dans la boîte de la géométrie, ses octets et la table des dégradés.
6. **État sans allocation** : `SVGElementState` garde ses valeurs en champs primitifs ; le renderer garde des tableaux plats par élément (lignes du modèle, couleur et teinte par élément, visibilité), recalculés seulement quand un état, la géométrie ou le modèle change. Forme prête pour la table des éléments de la « géométrie GPU instanciée » (`later.md`). Un renderer sans poignée garde exactement le coût actuel (chemin rapide), vérifié par `tools/stress.py` cas `svg` avant et après.
7. **Résolution** : la poignée retrouve ses nœuds à chaque nouvelle géométrie (niveau changé compris : même table d'un niveau à l'autre), après `setSVG` ou un rechargement ; `id` absent = poignée vide, sans effet, un WARNING `resources` par poignée et par document ; `isResolved()` le dit. Une poignée demandée deux fois pour le même `id` rend le même objet.
8. **Niveau de détail et culling** : `level()` multiplie l'échelle par la plus grande valeur singulière des `T` en cours (un élément agrandi par le jeu reste fin) ; la boîte de culling = boîte de la géométrie hors nœuds modifiés ∪ boîtes des nœuds modifiés passées par leur `E'` (calculée quand un état change, pas à chaque frame).
9. **Clip d'un ancêtre** : un `T` non identité posé sur un nœud dont un ancêtre strict est découpé → un WARNING par poignée (« clip of an ancestor moves with the element ») ; le dessin reste celui du clip cuit. Ligne dans `limites.md`, correction dans l'objectif « géométrie par instance ».

## Étapes (un commit chacune)
1. **Lien des copies `<use>`** — `resources/svg/SVGNode` (`original()` : null pour un original, le nœud original pour une copie ; posé avant la publication du document, références en avant comprises), `SVGTreeBuilder`. Javadoc. Tests : `SVGReferencesTest` (copie de groupe et de forme, `<use>` d'un `<use>`, `<symbol>`, original défini après le `<use>`, doublon d'`id`). Fusionnable seule.
2. **Nœuds cachés construits** — `SVGGeometryBuilder` (`visit`, `addShape`), `SVGGeometry.Element` (visibilité du fichier et nœud responsable, décision 5). Le rendu ne change pas : `SVGRenderer` n'écrit pas les éléments cachés. Tests `SVGGeometryTest` : `display: none` avec et sans `id`, `visibility: hidden` sur groupe à `id` et enfant `visible`, octets et boîte. Vérifier `ReferenceSVG2D` inchangée (`python tools/references.py`).
3. **Table des nœuds** — `SVGGeometry` (classe interne `Node` ou tableaux plats : plage, `P` et inverse, boîte dans le repère du parent, visibilité, ancêtre découpé), index par `id` (original + copies). Tests `SVGGeometryTest` : plages imbriquées, `<use>` d'un groupe à `id`, boîte d'un groupe tourné, ancêtre découpé, nœud à `id` sans forme.
4. **État sans GL** — `graphics/renderer/_2D/svg/SVGElementState` (public `final`, Javadoc : unités, repère, radians, `null`, thread principal) et `svg/internal/SVGElementStates` (sans GL : résolution par `id` sur une géométrie, composition des décisions 3 à 5 dans des tableaux plats, échelle maximale, boîte de culling). API : `setPosition(x, y)`, `setRotation(radians)`, `setScale(s)`/`setScale(sx, sy)`, `setPivot(x, y)`/`resetPivot()`, `setTransform(Matrix3x2fc)`, `setOpacity`, `setVisible`, `setFillColor`/`setStrokeColor`/`setTint(Color4f)`, `clearFillColor`/`clearStrokeColor`/`clearTint`, `reset()`, getters, `id()`, `isResolved()` ; setters chaînables. Tests sans GL (nouveau `SVGElementStatesTest`) : rotation autour du pivot par défaut, imbrication groupe + enfant (égal à la transformation écrite dans le fichier), copie `<use>` suivie, couleur intérieure qui gagne, teinte × opacité, visibilité (groupe caché, enfant montré dans groupe caché), résolution après changement de document (même état, `id` disparu → vide), aucun recalcul sans changement.
5. **Renderer** — `SVGRenderer.element(id)`, écriture par lot et dessin seul avec les tableaux de l'étape 4 (chemin rapide sans poignée), `level()` et `viewCullBounds` (décision 8), `setSVG`/rechargement (décision 7), WARNING du clip d'ancêtre. Test GL `SVGRendererGLTest` : pour chaque propriété, un fichier piloté par une poignée = au pixel près le même fichier où la valeur est écrite (`transform`, `opacity`, `fill`, `display`) ; seul = lot ; élément agrandi → niveau plus fin ; culling d'un élément sorti de la boîte du fichier ; poignée vide sans ERROR. Mesure `tools/stress.py` cas `svg` avant et après (aucune hausse sans poignée). Fichiers du kit nouveaux notés dans `licence.md`.
6. **Démo et références** — nouveau SVG écrit pour le projet (`resources/assets/demo/svg/`, par exemple un petit robot : bras, yeux, calque « alerte » caché, ids sur les groupes, un `<use>` de l'œil) ; zone `elements` de `Vector2D` (`DemoScenes` `.zone("elements", …)`, 100 caractères au plus ; `vector/ElementsZone.java` sur le modèle de `SVGZone`) : bras tourné par un `FloatTweening`, teinte au survol (`VectorHover`), calque caché montré par une touche (déclarée dans l'aide `DemoHelp`, ni Page Up/Down ni F1 ni les touches de `DemoCamera`), trois instances du même fichier dans des états différents ; pose figée dans `ReferenceSVG2D` et références régénérées (`python tools/references.py`). `licence.md` (ligne `assets/demo/svg/*`). Exemple du manuel : hors de cet objectif (page SVG du manuel = objectif « Manuel » du point).
7. **Docs** — voir ci-dessous. Suite complète, `scenario.py`, `manual.py build`.

Les étapes 1 à 3 sont fusionnables seules (rien de visible) ; 4 et 5 vont ensemble.

## Démo
- Scène du groupe : `Vector2D` (zone `elements`), pas de nouvelle scène. `DemoCamera.free(this)` déjà présent.
- Vérification en jeu : `python tools/scenario.py "scene Vector2D" wait-loaded "?gl summary"` puis la zone `elements` (Page Down), la touche du calque, survol ; `leakcheck Vector2D`.

## Documents à mettre à jour à la fin
- `docs/architecture/rendu-svg.md` : table des nœuds, éléments cachés construits, `SVGElementState` et composition, niveau et culling ; `svg.md` : `SVGNode.original()`, phrase « Les instances d'un même fichier dans des états différents viendront de l'état des renderers » réécrite au présent.
- `docs/decisions.md` : poignée par renderer, transformation relative à la pose dans le repère du parent, copies vivantes, couleurs remplacées / teinte multipliée.
- `docs/limites.md` (« Rendu SVG ») : clip d'un ancêtre qui suit l'élément ; élément caché par un nœud sans `id` non construit ; poignées non exposées à Lua.
- `docs/later.md` (« Rendu SVG : suites ») : puce « Éléments modifiables… » réduite à son reste → nouvelle puce **Géométrie par instance** (tracé progressif, décalage des tirets, élément découpé qui bouge ou clip animé : petite géométrie propre au renderer pour ces éléments, construite sur les workers ou sur le thread principal, en cache jusqu'au changement comme Rive ; voie GPU des clips) placée avant « Animations écrites dans le fichier » ; critère d'acceptation mis à jour (zone `elements`).
- `docs/tests.md` : `SVGElementStatesTest`, ajouts de `SVGGeometryTest`, `SVGReferencesTest`, `SVGRendererGLTest`.
- `docs/architecture/demo.md` si la liste des zones y figure ; `licence.md`.
- `docs/current.md` : inchangé (le point n'y est pas).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Tracé progressif, décalage des tirets, élément découpé qui bouge, clip animé → nouvelle puce « Géométrie par instance » de `later.md` (étape 7).
- Animations SMIL, SVG en texture, SVG dans la GUI, géométrie GPU instanciée, manuel → puces existantes de `later.md`.
- Poignées dans Lua → `limites.md` (aucun renderer n'est exposé aux scripts).
- Peinture d'un dégradé choisie par le jeu (seulement couleur, teinte) → `limites.md` si un jeu le demande.
- Boîte d'Historia (`manques-moteur.md`) : non lue (dépôt du jeu absent de la machine Linux de la planification) ; à relire au début de l'implémentation sur Windows, une ligne SVG y serait improbable (Historia ne demande pas de SVG).

## Questions restantes
- Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 5 : **Claude Opus 5.5, effort high** (API publique durable, composition de matrices imbriquées, `SVGRenderer` de 700 lignes et géométrie partagée délicate).
- Discussion A, étapes 6 et 7 : **Claude Sonnet 5.5, effort medium** (zone de démo sur un modèle existant, docs).
- Discussion B (`/pr-ml`) : **Claude Opus 5.5, effort high** (gros diff à relire au regard du plan, maths et chemin rapide à vérifier).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/svg-elements-modifiables.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/svg-elements`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Vector2D` zone `elements` : bras qui tourne, teinte au survol, calque montré par sa touche, trois instances différentes ; `ReferenceSVG2D` ; `Stress2D` cas svg sans hausse). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/svg-elements`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan » (zone `elements` de `Vector2D`, `ReferenceSVG2D`, `Stress2D` cas svg).

## Bilan
### Fait
- Étape 1 (`044df920`) : `SVGNode.isCopy()`, `original()` ; `SVGDocument.findAll(id)` (nœuds dessinés de l'élément qui porte l'`id` : original puis copies, même d'un élément de `<defs>`). `find(id)` ne rend plus un second élément au même `id` (il rendait le nœud dessiné du doublon quand le premier était dans `<defs>`).
- Étape 2 (`e4be80b1`) : formes cachées qu'une poignée peut montrer construites, marquées cachées (`Element.visibleInFile`, `visibilityNode`).
- Étape 3 (`ee9062fa`) : table `SVGGeometry.Node`, `nodesOf(id)`, `innermostNode(element)`.
- Étapes 4-5 (`ac1f4c67`) : `SVGElementState` (public `final`), `SVGElementStates`, `SVGRenderer.element(id)` ; écriture par lot et dessin seul, niveau, culling, WARNING (`id` absent, clip d'un ancêtre).
- Étape 6 (`27ea3895`) : `robot.svg`, zone `elements` de `Vector2D` (`ElementsZone`, `VectorHover.isHovered`, touche L), deux robots dans `ReferenceSVG2D`, série `linux-mesa-llvmpipe` régénérée.
- Étape 7 (`5ebe8ad1`) : docs et `Vector2DTest` ; `4eea9e88` : niveau des poignées dès `prepare()` et dans la même frame, référence régénérée.

### Écarts au plan et raisons
- `SVGElementStates` est package-private dans `graphics/renderer/_2D/svg`, pas dans `svg/internal` : il lit l'état des poignées (accesseurs package-private) sans membre public ni classe d'accès. Test : `SVGElementStatesTest` dans le même package.
- `findAll(id)` et `isCopy()` ajoutés à `original()` : un élément de `<defs>` ou d'un `<symbol>` n'a pas de nœud original, `original()` seul ne permettait pas de savoir ce qu'une poignée vise.
- Forme cachée par `visibility` : le nœud qui la montre est le plus haut nœud à `id` parmi la forme et les groupes dont elle hérite `hidden` (montrer un calque montre ses formes, même celles à `id`), sinon le plus proche au-dessus (approximation du plan, notée dans `limites.md`) ; une poignée visible sur n'importe quel nœud entre la forme et ce nœud la montre (comme le DOM). Le plan disait « le plus proche nœud à `id` parmi lui et ses ancêtres », ce qui empêchait un calque de montrer une forme à `id`.
- Un nœud à `id` sans géométrie (forme à chemin vide, groupe vide) a sa place dans la table (plage vide).
- `setTransform` compose : `T = translate(position) · pivot · rotate · scale · pivot⁻¹ · matrice` ; la matrice remet position, rotation et échelle à zéro, un `setPosition` ensuite s'y ajoute.
- Niveau de détail : une composition qui change l'échelle redemande le niveau dans la même frame, et `prepare()` mesure l'échelle des poignées sur l'arbre du document avant toute géométrie (la partie linéaire de `P · T · P⁻¹` ne dépend ni du pivot ni de la géométrie). Trouvé par `aReferenceSceneGivesTheSameImageEachTime` : le robot posé de `ReferenceSVG2D` était d'abord dessiné au niveau sans les poignées, puis plus fin.
- `robot.svg` ajouté au lot `svg` de la démo (sans lui, jamais chargé).

### Vérifié
- Tests ciblés à chaque étape ; `SVGRendererGLTest` : robot piloté par ses poignées = `kitRobotWritten.svg` au pixel près (seul et regroupé), contre-épreuve sans les poignées en échec ; `Vector2DTest`, `DemoScenesTest`, tests d'API publique.
- `ReferenceSVG2D` inchangée par les étapes 1-5, puis nouvelle référence : comparaison avec llvmpipe local (`LIBGL_ALWAYS_SOFTWARE=1`), qui rend `ReferenceSVG2D` comme la CI (seule `ReferenceSprites2D` diffère, autre version de Mesa : sans lien).
- Suite complète `mvn -o -q test` (2026-12-17) : tout passe. `python tools/manual.py build` : construit.
- En jeu (`scenario.py`) : zone `elements`, trois états, L montre l'alerte, `ReferenceSVG2D`, `leakcheck Vector2D` sans fuite ; 0 ERROR, 0 WARNING.

### À vérifier à la main
- `Vector2D`, zone `elements` (Page Down) : bras du premier robot qui se lève et redescend, corps vert et tête tournée du deuxième (pupilles des deux yeux de côté), troisième estompé avec l'œil droit agrandi et l'antenne levée ; robot sous la souris teinté jaune ; L montre puis cache l'alerte rouge des trois.
- `ReferenceSVG2D` : deux petits robots en bas à gauche (posé : bras levé, corps vert, alerte ; teinté). **Série `windows-nvidia` à régénérer sur Windows** (`python tools/references.py --update --module demo --test ReferenceImagesGLTest`, puis ne garder que `ReferenceSVG2D-default.png`).
- `Stress2D` cas svg : mesuré le 2026-12-17 machine au repos, six passes alternées par version. `svg-1k-10%` en deux paliers sur les deux versions (≈ 12 ou ≈ 23 ms : `dev` 2 fois sur 6, la branche 3 fois sur 6), défaut de `dev` noté dans `limites.md` ; `svg-1k` médiane ≈ 101 ms sur `dev` et ≈ 105 sur la branche, de 90 à 110 dans chaque série : écart dans le bruit, `dev` au-dessus de son seuil de 97 lui aussi. Sans poignée, le rendu ne fait que quelques tests de plus par partie, aucun par sommet. Aucune hausse mesurable.
