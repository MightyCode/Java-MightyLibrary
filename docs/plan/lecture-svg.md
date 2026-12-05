# Plan — Lecture du SVG

**Statut : validé.**

Objectif « Lecture du SVG » (U) de `docs/current.md` (gros point « Rendu SVG »). Ce plan lit les fichiers SVG en un arbre résolu ; la géométrie (aplatissement, triangulation, contours), le rendu, les dégradés dessinés, la découpe, l'animation et la texture sont les objectifs suivants de `current.md`.

## Décisions prises
1. **Arbre résolu à la lecture**, immuable, partagé par toutes les instances et lisible par tout thread (modèle d'usvg) : styles calculés, unités en unités utilisateur, `<use>` développé, formes de base et arcs convertis en chemins absolus M/L/Q/C/Z (type d'origine gardé pour le debug), `id`, groupes et transformations par nœud gardés.
2. **CSS** : attribut `style` en ligne et `<style>` interne avec sélecteurs de type, `.classe`, `#id`, listes `a, b` (et `*`), spécificité et `!important` respectés ; combinateurs, pseudo-classes, attributs, `@media`… signalés.
3. **Lus dès cet objectif** (rendu dans son objectif) : `<defs>`, `<use>`, `<symbol>` ; dégradés linéaires et radiaux ; `clipPath`.
4. **Repli** : un `SVGData` généré nommé `error` (damier magenta et noir), `Resources.usable` comme pour les textures.
5. **Rendu du `clipPath`** : nouvel objectif « Découpe (clipPath) » de `current.md`, après « Contour semi-transparent ». À la lecture, un clip qui ne coupe rien (rectangle sans transformation qui contient le cadre du document, cas de Figma) est retiré sans WARNING ; les autres sont gardés dans l'arbre et listés dans le WARNING du fichier tant que le rendu manque.
6. **`currentColor`** : peinture dynamique gardée dans l'arbre, résolue au dessin par la couleur donnée au renderer, sinon par la propriété `color` calculée du nœud.
7. **Commande DEV `svg`** : arbre lu en texte (et en JSON dans les `data`), plus un résumé dans `resources SVGData <nom>`.
8. **Loader facultatif** : `SVGDataLoader` dans `LibraryLoaders.all()`.
9. **Chemins en tableaux compacts** : `byte[]` des commandes, `float[]` des coordonnées, parcours sans allocation.
10. **Arbre public en lecture** : package `io.github.mightycode.mightylib.resources.svg`, `EXPERIMENTAL`, classes `final` (ou abstraites à constructeur package-private), immuables ; un projet peut écrire son propre renderer ou outil.
11. **Hors champ signalés** : `<marker>`, `<image>`, `<pattern>`, `<svg>` imbriqué, `<switch>`, `<text>`, `<filter>`, `<mask>`, animations SMIL (jusqu'à leur objectif) ; listés dans le WARNING du fichier ; `<a>` lu comme un groupe. Ajoutés à « Rendu SVG : suites » de `later.md` (sauf SMIL, qui a son objectif).
12. **Fichiers de test** : petits fichiers écrits pour chaque cas, plus trois icônes exportées par l'utilisateur d'Inkscape, d'Illustrator/Affinity et de Figma (ses dessins, licence notée dans `licence.md`).
13. **Conventions fixées** (sans objection de l'utilisateur) : unités absolues à 96 dpi (`px`, `pt`, `pc`, `mm`, `cm`, `in`), `%` rapporté au `viewBox` (largeur, hauteur, ou diagonale normalisée `sqrt((w²+h²)/2)` selon l'attribut), `em`/`ex` selon `font-size` hérité (16 par défaut, `ex` = 0,5 em) ; sans `width`/`height`, la taille vient du `viewBox` (sans les deux : 100 × 100 et WARNING) ; arcs convertis en cubiques à la lecture (segments ≤ 90°) ; transformations par nœud en `Matrix3x2f` de JOML ; un seul WARNING `resources` par fichier qui liste les éléments, attributs et valeurs non pris en charge avec leur nombre ; ignorés sans rien dire : espaces de noms étrangers (`inkscape:`, `sodipodi:`, `serif:`, `xlink:` sauf `href`…), `data-*`, `<metadata>`, `<title>`, `<desc>`, `xml:space`, `version`, `enable-background` ; sécurité : entités externes et DTD externes refusées, limites d'expansion d'entités du JDK, cycles de références refusés, bornes de taille (voir étape 5).

## Pour démarrer
- Lire : `docs/current.md` (point « Rendu SVG »), `docs/architecture.md` sections « Ressources CPU (`Resources`) » (types de données, loaders, échec, placeholders, rechargement à chaud) et « API publique », `docs/debug-tools.md` section « Commandes », `docs/decisions.md` (formes 2D : contour centré, `EStrokeJoin`/`EStrokeCap`).
- Modèles de code : `resources/animation/AnimationDataLoader.java` (loader par extension, `initWithFile` sur les workers, `TextFormat`/`ResourceException`), `SingleSourceDataType`, `LibraryLoaders`, `FallbackAnimationData` (repli généré), `utils/enginecommand/internal/PlayerDataGenCom.java` et `ListGeneralCommand` (commande et enregistrement), `TextFormatLoadersTest` et `ResourcesTestBase` (tests des loaders).
- Branche : `feature/lecture-svg` depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- Aucune lecture de XML ni de SVG : `module-info.java` ne requiert pas `java.xml`, aucun `javax.xml` dans le code.
- Ressources : `DataType` + `ResourceLoader` ; `SingleSourceDataType(TYPE_SET_UP, nom, chemin)` ; `filterFile` choisit par extension ; `initWithFile` lit par `FileMethods.readString(resources().sources(), path)` (`ResourceException` si absent) ; un `ResourceException` = un WARNING `resources`, toute autre exception = ERROR ; rechargement par `createReloadCopy`/`swapContent`, `getVersion()` ; poids par `estimatedCpuBytes` ; replis par `createFallback` (nommés `error`).
- Couleurs : `Color4f(String)` ne lit que `#rrggbb`/`#rrggbbaa` ; `EColor` n'a que 7 noms. À ne pas modifier ici : le parseur des couleurs CSS du SVG est propre au package (package-private).
- Contours : `graphics/renderer/_2D/shape/EStrokeJoin` (`MITER`, `ROUND`, `BEVEL`) et `EStrokeCap` (`BUTT`, `ROUND`, `SQUARE`) ont déjà les valeurs du SVG : l'arbre les réutilise (`miter-clip`/`arcs` du SVG 2 → `MITER` et signalés).
- Journal : `Logger.Warn(Logger.CATEGORY_RESOURCES, …)`.
- Démo : `DemoPlugin` inscrit tous les loaders facultatifs (comme `LibraryLoaders.all()`) ; sources `resources/` (dossier du jeu) et `demo/src/main/resources/assets/demo/`.
- Tests des fichiers de la bibliothèque : `mightylib/src/test/resources`, lus par le classpath (`TestFiles`).

## Décisions (détail de l'API)
- **Types publics** (`resources.svg`) : `SVGData` (donnée, `document()` rend le `SVGDocument` courant, jamais `null` une fois chargée), `SVGDataLoader`, `SVGDocument` (taille, `viewBox`, `preserveAspectRatio`, racine, `find(id)` (table construite à la lecture), dégradés et clips par id, `viewportTransform(largeur, hauteur, Matrix3x2f dest)`), `SVGNode` (abstraite : `id` ou `null`, transformation locale, `opacity`, `display`/`visibility`, nœud parent, type d'origine), `SVGGroup` (enfants, rend une `List` non modifiable), `SVGShape` (un `SVGPath` + son `SVGStyle`), `SVGPath` (commandes et coordonnées, `iterator`/`forEach` sans allocation, boîte des points de contrôle), `SVGStyle` (propriétés calculées : `fill`, `fill-opacity`, `fill-rule`, `stroke`, `stroke-opacity`, `stroke-width`, `stroke-linejoin`, `stroke-linecap`, `stroke-miterlimit`, `stroke-dasharray`, `stroke-dashoffset`, `vector-effect` (`non-scaling-stroke`), `color`, `clip-path`, `clip-rule`, `paint-order`), `SVGPaint` (aucune, couleur RGBA, `currentColor`, référence de dégradé avec couleur de repli), `SVGGradient` (linéaire ou radial, `gradientUnits`, `gradientTransform`, `spreadMethod`, arrêts : position, couleur, opacité ; attributs hérités par `href` déjà résolus), `SVGClipPath` (`clipPathUnits`, formes avec leur `clip-rule` et transformation). Énumérations préfixées `E` (`ESVGFillRule`, `ESVGGradientUnits`, `ESVGSpread`…).
- **Noms** : acronyme en capitales comme `JSONLoader` (`SVGData`, pas `SvgData`). `SVGDocument` est aussi une interface du DOM SVG (`org.w3c.dom.svg`, absente du JDK) : accepté, le package suffit à les distinguer.
- **Copie et immutabilité** : tableaux jamais rendus tels quels hors du package (copie ou accès par indice), listes non modifiables ; les instances d'un même fichier dans des états différents viendront de l'état des renderers, pas de l'arbre.
- **Peintures** : `fill` noir par défaut, `stroke` aucun ; `url(#id) repli` ; dégradé sans arrêt = aucune peinture, à un arrêt = couleur unie (spécification) ; référence inconnue = repli, sinon aucune, signalée.
- **Opacité de groupe** : lue et gardée sur le groupe ; sa sémantique de rendu (composition hors écran ou multiplication) se décide dans l'objectif `SVGRenderer`.
- **Erreurs de chemin** : comme la spécification, le chemin est gardé jusqu'à la première erreur et le fichier la signale ; XML mal formé, racine qui n'est pas `<svg>` ou dépassement des bornes = `ResourceException` (le fichier échoue).

## Étapes (un commit chacune)
Chaque étape compile (`mvn -o -q compile`) et lance les tests de `mightylib` (`-pl mightylib -am`). Les étapes 2 à 5 n'ont aucun effet visible et peuvent être fusionnées ensemble ; la donnée devient utilisable à l'étape 6.

### 1. Plan
Ce fichier tel quel.

### 2. Package, lecteur XML sûr, valeurs de base
- `module-info.java` : `requires java.xml;` (pas `transitive` : aucun type XML dans l'API), `exports io.github.mightycode.mightylib.resources.svg;`, ligne du package dans la liste des packages `EXPERIMENTAL` de sa Javadoc ; `package-info.java` `EXPERIMENTAL` avec sa Javadoc.
- Lecteur StAX (package-private) : `XMLInputFactory` avec `IS_SUPPORTING_EXTERNAL_ENTITIES=false`, `SUPPORT_DTD=true` mais résolveur qui refuse tout ce qui est externe (les DTD internes d'Illustrator, à entités internes, restent lues), `IS_COALESCING=true` ; propriétés `jdk.xml.*` du JDK gardées (expansion bornée).
- Valeurs (package-private, sans état) : nombres (grammaire SVG : `1.5.5`, `-1-2`, exposants), longueurs et unités (décision 13), listes, couleurs CSS (`#rgb`, `#rgba`, `#rrggbb`, `#rrggbbaa`, `rgb()`/`rgba()` en entiers, pourcentages et syntaxe sans virgule, `hsl()`/`hsla()`, 147 noms CSS + `transparent`, `currentColor`, insensibles à la casse), listes de transformations (`matrix`, `translate`, `scale`, `rotate` avec centre, `skewX`, `skewY`, séparateurs libres) vers `Matrix3x2f`.
- Tests sans GL : `SVGValuesTest` (nombres, unités, couleurs, transformations, valeurs invalides rendues comme invalides sans exception).

### 3. Données des chemins
- `SVGPath` (tableaux compacts, décision 9) et son parseur de `d` : toutes les commandes en absolu et relatif, répétitions implicites, `S`/`T` qui reflètent le point de contrôle précédent, `H`/`V`, `Z` qui ramène au début du sous-chemin, arcs (`A`/`a` : drapeaux collés `a1 1 0 00 1 1`, rayons corrigés quand trop petits, rayon nul = segment, conversion centre + cubiques ≤ 90° selon l'annexe « implementation notes » de SVG), erreur = chemin gardé jusqu'à elle.
- Formes de base vers `SVGPath` : `rect` (`rx`/`ry` : auto, bornés à la moitié, coins en cubiques), `circle`, `ellipse` (quatre cubiques), `line`, `polyline`, `polygon` (nombre impair de coordonnées : dernière ignorée, signalé) ; taille nulle ou négative = forme non dessinée (négative signalée).
- Tests sans GL : `SVGPathParseTest` (chaque commande, relatif/absolu, réflexions, arcs contre des points connus à 1e-4 près, grammaire compacte, erreur au milieu), `SVGBasicShapesTest`.

### 4. Arbre, styles et CSS
- Construction de l'arbre (`SVGDocument`, `SVGNode`, `SVGGroup`, `SVGShape`, `SVGStyle`, `SVGPaint`) : racine `<svg>` (`width`, `height`, `viewBox`, `preserveAspectRatio` : alignement et `meet`/`slice`), `<g>`, `<a>` comme groupe, formes de l'étape 3.
- Cascade : attributs de présentation < `<style>` (sélecteurs de la décision 2, ordre puis spécificité) < `style` en ligne, `!important` ; héritage des propriétés héritées (`fill`, `stroke*`, `color`, `font-size`, `visibility`, `clip-rule`, `fill-rule`, `paint-order`), non héritées par nœud (`opacity`, `display`, `clip-path`, `transform`) ; `inherit` ; `display:none` = nœud gardé mais marqué (sa sous-arborescence non dessinée).
- Signalement : collecteur par fichier (élément, attribut ou valeur → nombre), un WARNING à la fin de la lecture ; liste d'ignorés silencieux (décision 13).
- Tests sans GL : `SVGStyleCascadeTest` (ordre, spécificité, `!important`, héritage, `inherit`, `currentColor` dynamique), `SVGDocumentTest` (taille, `viewBox`, `preserveAspectRatio` et `viewportTransform` pour chaque alignement), `SVGUnsupportedTest` (un WARNING par fichier avec les nombres, silencieux pour Inkscape).

### 5. Références : `defs`, `use`, `symbol`, dégradés, `clipPath`, bornes
- Table des `id` (doublon : le premier gagne, signalé) ; `<defs>` lus sans être dessinés ; `<use>` (`href` et `xlink:href`, `x`/`y` ajoutés à la transformation, `width`/`height` pour un `<symbol>` avec son `viewBox`) développé en groupe nommé par l'`id` du `<use>`, ids intérieurs du clone non adressables, styles du `<use>` hérités par le clone ; références en avant permises (résolution après la lecture du fichier).
- Dégradés : `linearGradient` (`x1`…`y2`), `radialGradient` (`cx`, `cy`, `r`, `fx`, `fy`, `fr`), `gradientUnits`, `gradientTransform`, `spreadMethod`, arrêts (`offset` borné et croissant, `stop-color`, `stop-opacity`, par attribut ou `style`), chaîne `href` résolue (attributs et arrêts hérités).
- `clipPath` : formes et `<use>` enfants, `clipPathUnits`, `clip-rule`, transformation ; clip trivial retiré (décision 5).
- Cycles (`use` qui contient un ancêtre, `href` de dégradés en boucle) refusés : référence ignorée et signalée. Bornes, constantes du lecteur : taille du fichier (16 Mio), nœuds après développement (100 000), coordonnées de chemin (4 millions), profondeur d'imbrication (256) ; dépassement = `ResourceException` qui la nomme.
- Tests sans GL : `SVGReferencesTest` (use, symbol, ordre, cycles, bombe de `use` imbriqués arrêtée par la borne), `SVGGradientsTest`, `SVGClipPathTest` (dont le cadre de Figma retiré), `SVGSecurityTest` (entité externe non lue, DTD interne d'Illustrator acceptée).

### 6. `SVGData` et `SVGDataLoader`
- `SVGData extends SingleSourceDataType` (`THREAD_CONTEXT`), lue sur les workers ; `SVGDataLoader` (`.svg`, nom = fichier sans extension, exploration depuis la racine comme les animations), inscrit dans `LibraryLoaders.all()` (et la Javadoc qui énumère les loaders) ; aucune ressource GL (pas de `GLElement` dans cet objectif).
- Repli : `FallbackSVGData`, document généré 16 × 16 (carré noir et sous-chemins magenta en damier), nommé `error`.
- Rechargement : `createReloadCopy`/`swapContent` (le document échangé), version augmentée ; échec du rechargement = document précédent gardé.
- `estimatedCpuBytes` (tableaux des chemins, nœuds estimés) ; résumé dans la description de `resources SVGData <nom>` (taille, `viewBox`, nœuds, chemins, coordonnées, dégradés, clips, non pris en charge).
- Fichiers de la démo : quelques icônes dans `demo/src/main/resources/assets/demo/svg/` et un batch qui les charge.
- Tests : `SVGDataLoaderTest` (sur `ResourcesTestBase` ou comme `TextFormatLoadersTest` : chargement, XML mal formé = WARNING et repli, rechargement, version, strict), fichiers dans `mightylib/src/test/resources/svg/`.

### 7. Commande `svg`
- `SVGGenCom` (`utils/enginecommand/internal`, inscrite par `ListGeneralCommand`, niveau `DEV`) : `svg <nom>` (complétion sur les noms de `SVGData`) rend l'arbre en texte (une ligne par nœud : type d'origine, `id`, nombre de commandes, peintures) ; `--depth <n>`, `--id <id>` (sous-arbre) ; `data` = arbre en JSON ; sans loader inscrit : message qui nomme `SVGDataLoader` ; donnée en échec ou en chargement : le dire.
- Tests sans GL : `SVGGenComTest`.
- Vérification en jeu : `python tools/scenario.py "?svg <icône de la démo>" "?resources SVGData <icône>"` (prévenir l'utilisateur).

### 8. Vrais exports
- Les trois icônes de l'utilisateur (Inkscape, Illustrator/Affinity, Figma) dans `mightylib/src/test/resources/svg/exports/`, ligne dans `licence.md` ; `SVGExportsTest` : chaque fichier lu sans WARNING (ou avec seulement ce qui est attendu et listé), nombres de nœuds, couleurs et `id` attendus.

### 9. Documents
Voir « Documents à mettre à jour à la fin ».

## Démo
Aucune scène dans cet objectif : rien ne se dessine encore (`SVGScene` est le test d'acceptation du point). Icônes de démonstration dans la source de la démo (étape 6), lisibles par la commande `svg` en jeu ; elles serviront à `SVGScene`.

## Documents à mettre à jour à la fin
- `architecture.md` : section « Ressources CPU » (type `SVGData`, arbre résolu, repli, bornes) ou nouvelle sous-section « SVG » au présent.
- `debug-tools.md` : commande `svg`.
- `decisions.md` : arbre résolu à la lecture (modèle d'usvg) plutôt qu'arbre brut ; StAX maison plutôt que NanoSVG ; tableaux compacts.
- `current.md` : retirer la puce « Lecture du SVG » ; ajouter l'objectif « Découpe (clipPath) » après « Contour semi-transparent » (stencil, clips non rectangulaires, clip animé) ; noter dans « Dégradés » que la lecture est faite (ne garder que le rendu) ; noter dans « `SVGRenderer` » la décision à prendre sur l'opacité de groupe et l'usage de `currentColor`.
- `later.md`, « Rendu SVG : suites » : `<marker>`, `<image>`, `<pattern>`, `<svg>` imbriqué, `<switch>`, CSS complexe (combinateurs, pseudo-classes).
- `licence.md` : icônes de la démo et exports de test.
- `CLAUDE.md` : tests couverts (`resources/svg` : valeurs, chemins, formes, cascade, références, dégradés, clips, sécurité, loader, exports ; commande `svg`).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Aplatissement, triangulation, contours, tirets : objectif « Géométrie des chemins ».
- Dessin, opacité de groupe, `currentColor` au dessin : objectif « `SVGRenderer` ».
- Dégradés dessinés : objectif « Dégradés ». Découpe dessinée : nouvel objectif « Découpe (clipPath) ».
- SMIL : objectif « Animations écrites dans le fichier ».
- Texte, filtres, masques, CSS externe, `<marker>`, `<image>`, `<pattern>` : `later.md`, « Rendu SVG : suites ».

## Questions restantes
- Au début de la discussion A : l'utilisateur a-t-il ses trois exports (Inkscape, Illustrator/Affinity, Figma) ? Sinon l'étape 8 attend, les étapes 1 à 7 avancent.

## Modèles recommandés
- Discussion A, étapes 2 à 5 (parseurs, cascade CSS, références, API publique durable) : Opus 5.5, effort `high`.
- Étapes 6 à 8 (loader sur un modèle existant, commande, tests) : Opus 5.5, effort `medium`.
- Étape 9 (documents) : Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (gros diff de parseurs à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/lecture-svg.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/lecture-svg`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`svg <icône>` et `resources SVGData <icône>` en jeu sur les icônes de la démo ; `reload` d'une icône modifiée avec `watch` ; un fichier cassé qui donne un WARNING et le repli). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/lecture-svg`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A)
### Fait
- Étapes 1 à 9 sur `feature/lecture-svg`, un commit chacune, sauf les étapes 4 et 5 réunies (`3fa732ae`) : la cascade et la résolution des références sont écrites dans le même constructeur d'arbre (`SVGTreeBuilder`), séparer les deux aurait laissé un commit intermédiaire sans `use` ni peinture résolue.
- Package `resources/svg` (`EXPERIMENTAL`, exporté) : lecteur StAX sans lecture externe, valeurs (nombres, longueurs, couleurs, transformations), chemins compacts (`SVGPath`, arcs en cubiques), formes de base, cascade CSS (attributs, `<style>`, `style`, `!important`, spécificité), `<use>`/`<symbol>`, dégradés, `clipPath`, bornes ; `SVGData`/`SVGDataLoader` (dans `LibraryLoaders.all()`, repli, rechargement) ; commande `svg` ; icônes de la démo (`assets/demo/svg/`, batch `svg`) ; documents (`architecture.md`, `decisions.md`, `debug-tools.md`, `current.md`, `later.md`, `CLAUDE.md`, `licence.md`).

### Écarts au plan et raison
- `SVGData` est `final`, le repli vient de la fabrique `SVGData.fallback()` et de son générateur package-private `FallbackSVG`, au lieu d'une sous-classe `FallbackSVGData` : `ExtensionFieldsTest` impose `final` à toute classe publique concrète non extensible, et une sous-classe n'apportait rien de plus que le document qu'elle génère.
- `rebeccapurple` ajouté aux couleurs nommées (CSS Color 4, présent dans les exports récents).
- `currentColor` d'un arrêt de dégradé résolu à la lecture (couleur du dégradé là où il est défini), pas dynamique par forme : la question de la teinte par le renderer va dans `current.md` (`SVGRenderer`, à décider).
- Message d'échec d'un fichier préfixé par son chemin (`icons/broken.svg: …`) : sans lui, le WARNING du loader ne nommait pas le fichier.
- `<switch>` et `<script>` signalés et ignorés avec tout leur contenu (rien n'en est dessiné).
- Étape 8 faite dans cette discussion : l'utilisateur a fourni trois exports réels (Figma, Illustrator, Inkscape) dans `mightylib/src/test/resources/svg/exports/`.
- Documents (étape 9) écrits sur Opus 5.5 au lieu de Sonnet, signalé à l'utilisateur.

### Vérifié et comment
- `mvn -o -q test` complet (bibliothèque, kit, démo, manuel) vert ; tests SVG sans GL (`SVG*Test`, `SVGGenComTest`) ; gardes de l'API (`PublicFieldsTest`, `ExtensionFieldsTest`, `ApiStatusTest`, `PublicJavadocTest`, `ModuleDescriptorTest`).
- `python tools/manual.py build` : Javadoc avec doclint et manuel sans avertissement.
- `python tools/coverage.py --check` : 85,65 % des lignes (plancher 85, inchangé) ; `resources/svg` à 90 % des lignes, 81 % des branches.
- En jeu (`scenario.py`) : `resources preload svg`, `svg coin`, `svg button`, `svg gear`, `resources SVGData heart` : 0 ERROR, 0 WARNING.
- Exports réels (`SVGExportsTest`) : Figma 13 nœuds, 11 chemins, aucun problème, clip du cadre retiré ; Illustrator 12 nœuds, aucun problème ; Inkscape 8 nœuds, 6 chemins, `<meshgradient>`, `<script>` et une peinture vers un id non pris en charge signalés.

### À vérifier à la main par l'utilisateur
- En jeu, console ouverte : `resources preload svg`, puis `svg coin`, `svg heart`, `svg button`, `svg gear` (arbre lisible, aucune ligne « Left out ») et `resources SVGData coin` (état chargé, taille, nœuds).
- Rechargement : `watch SVGData` (observe les SVG), modifier `demo/src/main/resources/assets/demo/svg/coin.svg` (une couleur, un `id`), puis `svg coin` montre la nouvelle valeur (`reload SVGData coin` si le dossier n'est pas observé).
- Fichier cassé : remplacer le contenu d'une icône par du XML invalide (balise non fermée) : un WARNING nomme le fichier, `svg <icône>` dit que la donnée a échoué et que ses utilisateurs ont le repli ; remettre le fichier, il se recharge.
