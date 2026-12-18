# Plan — Animations SMIL des SVG (2/2 : géométrie, tirets, épaisseur, `d`, dégradés)

**Statut : validé.** Second plan de l'objectif « Animations écrites dans le fichier (SMIL) » de `later.md` (« Rendu SVG : suites »). **Prérequis : `feature/svg-smil` (plan `docs/plan/svg-smil.md`) fusionnée dans `dev`** : modèle `SVGAnimation`, `SVGTimeline`, `SVGAnimationPlayer`, calque animé de `SVGElementStates`, commande `svg-time`, zone `smil` et variante `smil` de `ReferenceSVG2D` existent alors. Relire leur état dans `docs/architecture/rendu-svg.md` avant d'écrire une étape.

Décisions prises (celles du plan 1 restent : calque fichier → animation → poignée, lecture par renderer, évaluation au dessin, mode texture comme une poignée, pas de Lua) :
- Attributs animés de géométrie : formes de base (`cx`, `cy`, `r`, `rx`, `ry`, `x`, `y`, `width`, `height`, `x1`, `y1`, `x2`, `y2`), `stroke-dasharray`, `stroke-width`, morphing de `d` (et `points`).
- Dégradés animés : arrêts (`stop-color`, `stop-opacity`, `offset`) et géométrie (`x1`…`y2`, `cx`, `cy`, `r`, `fx`, `fy`, `gradientTransform`), par une ligne de la table des dégradés propre au renderer.
- Fichiers : écrits pour le projet + les icônes de svg-spinners qui animent ces attributs (MIT, `licence.md`).

## Pour démarrer
- Lire : `docs/architecture/rendu-svg.md` (« Géométrie d'instance », « Table des dégradés », « Renderer », animations), `docs/architecture/svg.md` (formes de base, dégradés), `docs/architecture/chemins-vectoriels.md` (tessellateur, `Stroker`, `PathDasher`), `docs/limites.md` « Rendu SVG » et « Chemins vectoriels », `docs/decisions.md` « Chemins vectoriels et SVG ».
- Branche : `feature/svg-smil-geometrie` depuis `dev` (après la fusion du plan 1).
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe (avant le plan 1)
- Formes de base converties en chemins à la lecture (`resources/svg/SVGBasicShapes`, package-private : `rect`, `circle`, `ellipse`, `line`, `points`) : les paramètres d'origine ne sont pas gardés dans `SVGShape`.
- Style de contour dans `SVGStyle` (`strokeWidth`, `strokeDashArray`, `strokeDashOffset`…).
- Géométrie d'instance (`svg/internal/SVGInstanceOverrides` → `SVGGeometryBuilder.buildInstance` → `SVGInstanceGeometry`, plage propre au renderer dans le tampon commun, thread principal, au dessin qui suit le changement) : aujourd'hui trim, décalage des tirets, clip déplacé ; coût mesuré `svg-1k-trim` (13 ms de CPU par frame pour 100 pièces reconstruites).
- Table des dégradés (`SVGGradientRows.allocate(geometry, name)` : lignes par niveau ; `SVGGradientTable` : rampes `RGBA8` et paramètres `RGBA32F`, `sync` par plages) ; le sommet statique porte le numéro de sa ligne ; `SVGGradientMath` calcule rampes et paramètres.
- Tests : `SVGInstanceGeometryTest`, `SVGGeometryTest`, `SVGBasicShapesTest`, `SVGGradientsTest`, `SVGRendererGLTest` (fichier piloté = fichier écrit), `PathGeometryBenchTest`.

## Décisions
- **Formes de base** : `SVGShape` garde sa sorte et ses paramètres d'origine (`SVGBasicShape` immuable, `null` pour `<path>`) ; une animation d'un de ces attributs reconstruit le chemin par `SVGBasicShapes` (rendu accessible au renderer par une classe d'accès ou déplacé en interne) puis la géométrie d'instance de l'élément. `points` animé = morphing de liste de points (même nombre, sinon discret).
- **Morphing de `d`** : valeurs lues en `VectorPath` ; interpolées seulement si les commandes sont identiques une à une (après conversion en absolu ; arcs déjà en cubiques des deux côtés), sinon `discrete` (règle SVG) ; `paced` refusé pour `d` (signalé, `linear` pris). Un tampon de chemin réutilisé par élément animé : aucune allocation par frame une fois grandi.
- **Contour** : `stroke-width` et `stroke-dasharray` animés passent par `SVGInstanceOverrides` (largeur et liste de tirets par élément, en plus du décalage) ; `stroke-dasharray` interpolé terme à terme sur des listes de même longueur (après doublement d'une liste impaire), discret sinon.
- **Niveau et boîte** : une forme animée garde le niveau du document ; boîte de culling = enveloppe calculée une fois par la timeline (rayon et position maximaux, union des chemins de `values` pour `d`), pas à chaque frame.
- **Dégradés animés** : à la publication d'un niveau dont un dégradé est animé, chaque renderer animé reçoit ses propres lignes pour ces dégradés (rendues quand il lâche son niveau, `setSVG`, ou est oublié) ; rampes et paramètres réécrits par `SVGGradientMath` seulement quand une valeur change ; la ligne propre est désignée par la table de l'élément (le sommet statique garde la ligne partagée). Table pleine = couleurs moyennes comme aujourd'hui, un WARNING.
- **Coût** : cas de stress `svg-1k-smil-geometry` (icônes de chargement qui animent `r`, `cy`, `stroke-dasharray`) mesuré et seuil posé ; les pistes de `limites.md` (« Géométrie d'instance : coût ») restent les cibles si le banc les montre.

## Étapes
1. **Plan** : commit de ce fichier tel quel.
2. **Lecture** (`SVGShape`/`SVGBasicShape`, `SVGTreeBuilder`, `SVGReader`, `SVGAnimation`) : ces attributs ne sont plus signalés par le plan 1, valeurs typées (longueurs en unités du document, listes de tirets, chemins, arrêts et attributs de dégradé, `gradientTransform`). Tests : `SVGAnimationReadTest` complété, `SVGBasicShapesTest` (paramètres gardés).
3. **Timeline** : interpolation des longueurs, listes, chemins (même structure / discret), couleurs d'arrêt, transformations de dégradé ; enveloppes. Tests : `SVGTimelineTest` complété (`d` de même structure et différente, `dasharray` impair, `paced` refusé pour `d`).
4. **Géométrie d'instance** (`SVGInstanceOverrides`, `SVGGeometryBuilder.buildInstance`, `SVGElementStates`) : formes reconstruites, largeur et tirets du contour, morphing. Tests : `SVGInstanceGeometryTest` (forme animée = forme écrite avec la valeur de l'instant ; aucune allocation par reconstruction une fois grandi, hors le *bug relevé* déjà `@Disabled`), test GL du kit `SVGRendererGLTest` (fichier animé figé par `seek` = fichier écrit, au pixel près : `kitSmilGeometry.svg` / `kitSmilGeometryWritten.svg`).
5. **Dégradés animés** (`SVGGradientRows`, `SVGGradientTable`, table de l'élément, shader `svg2DV.glsl`/`svg2DF.glsl`, `SVGRenderer`) : lignes propres, réécriture au changement, libération. Tests : sans GL sur l'allocation et la libération des lignes propres, GL du kit (dégradé animé figé = dégradé écrit), `EngineStatsTest` (`svgGradients.rows`).
6. **Démo, stress et références** : zone `smil` complétée (icônes de svg-spinners qui animent la géométrie, téléchargement demandé à l'utilisateur avec nom, source et taille ; un dégradé qui tourne et change de couleurs ; un morphing de `d`) ; cas `svg-1k-smil-geometry` (`Stress2D`, `tools/stress.py`) ; variante `smil` de `ReferenceSVG2D` complétée et références régénérées. Tests : `Vector2DTest`, `Stress2DGLTest`.
7. **Docs et vérification finale** : documents ci-dessous ; suite complète, `scenario.py` (zone `smil`, `"?stats"`, `svg-time`, `leakcheck Vector2D`), `manual.py build`, couverture.

## Démo
Zone `smil` de `Vector2D` complétée ; variante `smil` de `ReferenceSVG2D` complétée. Pas d'exemple du manuel (objectif « Manuel »).

## Documents à mettre à jour à la fin
- `docs/architecture/svg.md` (paramètres des formes gardés, attributs animés), `docs/architecture/rendu-svg.md` (géométrie d'instance animée, lignes de dégradé propres).
- `docs/decisions.md` : ligne des dégradés (lignes propres à un renderer animé), ligne de la géométrie d'instance (attributs animés).
- `docs/debug-tools.md` : cas `svg-1k-smil-geometry`.
- `docs/limites.md` : retirer « attributs du plan 2 » ; ajouter : morphing de structures différentes discret ; coût de la reconstruction animée à chaque frame ; lignes propres comptées dans la table (pleine = couleurs moyennes).
- `docs/later.md` : supprimer la puce « Animations écrites dans le fichier » ; compléter la ligne du test d'acceptation (animation du fichier faite).
- `docs/tests.md`, `licence.md`.
- **Ne pas supprimer ce plan** (la discussion B le fait).

## Hors périmètre
- CSS `@keyframes`, Lua, événements d'entrée sur les éléments : `limites.md` / objectif « SVG dans la GUI ».
- Construction sur les workers des formes animées, voie GPU des clips : `limites.md` (« Géométrie d'instance : coût »).

## Questions restantes
- Où la table de l'élément désigne sa ligne de dégradé propre : bits libres du texel des drapeaux, ou un quatrième texel par élément (coût de la table pour tous les fichiers) ? À trancher en lisant le format de `SVGRenderer` au début de l'étape 5.

## Modèles recommandés
- Discussion A, étapes 2 à 5 : Opus 5.5, effort `high` (géométrie d'instance et table des dégradés : logique délicate dans de gros fichiers, shader).
- Étapes 6 et 7 : Opus 5.5, effort `medium` (démo, stress, docs).
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (gros diff, shader et allocation des lignes à relire).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/svg-smil-geometrie.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/svg-smil-geometrie`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Vector2D`, zone `smil` : points qui rebondissent, cercles qui pulsent, anneau dont les tirets s'allongent, forme qui se transforme, dégradé animé, sans saut ni liseré ; `ReferenceSVG2D smil`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/svg-smil-geometrie`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2026-12-18)

Branche `feature/svg-smil-geometrie`, un commit par étape (2 à 7). L'étape 1 n'a rien commité : ce plan était déjà dans `dev`.

### Fait
- **Lecture** : `ESVGAnimatedAttribute` complété (`stroke-width`, `stroke-dasharray`, chemin `d`/`points`, longueurs `cx` à `fy`, `gradientTransform`, `stop-color`, `stop-opacity`, `offset`) ; `SVGShape.basicShape()` (`SVGBasicShape`, `ESVGBasicShape`) garde la sorte et les longueurs ; `SVGAnimation` porte des listes de longueur quelconque (`valueLength`), des chemins (`pathValue`) et, pour un dégradé, ses cibles (`gradients()`, `stop()`, par `href`).
- **Timeline** : pose des nœuds élargie (largeur du contour, longueurs), tirets et chemins morphés dans des tampons de la lecture (`geometryStamp`), emplacements de dégradé avec leur pose et leurs pistes (`gradientStamp`), enveloppes (`geometryHull`, `strokeWidthBound`).
- **Géométrie d'instance** : formes de base refaites depuis leurs longueurs, chemins morphés, largeur et tirets du contour ; `PathFlattener` lit un `VectorPath.Builder` ou des tableaux sans construire de chemin.
- **Dégradés animés** : lignes propres au renderer dans `SVGGradientRows` (rendues à `unload`, au changement de géométrie, ou après la collecte d'un renderer oublié), désignées par les composantes libres du texel des drapeaux (`svg2DV.glsl`), rampes et paramètres recalculés depuis la pose seulement quand elle change.
- **Démo** : cinq fichiers écrits pour le projet (`smil-bounce`, `smil-rings`, `smil-dashes`, `smil-morph`, `smil-gradient`) dans la zone `smil`, vue `smil-geometry` de `ReferenceSVG2D`, cas `svg-1k-smil-geometry` (N deux fois dans le mode svg de `Stress2D`).
- **Docs** : `architecture/svg.md`, `architecture/rendu-svg.md`, `architecture/chemins-vectoriels.md`, `decisions.md`, `limites.md`, `later.md`, `debug-tools.md`, `tests.md`, `licence.md`.

### Question restante tranchée
La ligne propre est désignée par les composantes `.y` (remplissage) et `.z` (contour) du troisième texel de l'élément, déjà en entiers 32 bits et libres : aucun texel de plus pour les fichiers sans animation.

### Écarts au plan et raison
- **Forme partie de rien** (non prévu, demandé par les icônes de chargement : `r="0"` animé) : une forme dont une animation fait le chemin ou la largeur du contour est construite même quand le fichier n'en dessine rien, et un niveau qui ne dessine rien lui-même est dessiné par sa seule géométrie d'instance (`SVGRenderer` : plage du niveau absente).
- **Boîte de culling** : l'enveloppe calculée une fois par la timeline **et** la boîte de l'instance reconstruite (déjà unie par le renderer) ; l'enveloppe seule aurait suffi, la seconde ne coûte rien.
- **Table pleine pour les lignes propres** : le dégradé reste celui du fichier, non animé (la ligne partagée du niveau existe), plutôt que sa couleur moyenne ; même WARNING unique.
- **Mode texture** : un renderer dont le fichier anime un dégradé est dessiné en vectoriel (l'image ne lit pas ses lignes propres), comme pour un décalage des tirets animé.
- **Références** : une vue de plus, `smil-geometry`, plutôt que la vue `smil` complétée (640 × 360 déjà pleine ; la référence `smil` reste intacte). La série `linux-mesa-llvmpipe` de cette vue reste à prendre de la CI (`python tools/references.py --from-ci`, discussion B).
- **Icônes de svg-spinners à géométrie animée** : `pulse.svg`, `3-dots-bounce.svg`, `3-dots-scale.svg` et `ring-resize.svg` (dossier `svg-smil`, MIT) téléchargées avec l'accord de l'utilisateur et ajoutées à la zone `smil`, au batch `svg` et à `licence.md` (`spinners-*`, couleur claire sur la racine) ; elles ne sont ni dans la vue de référence ni dans le cas de stress, qui gardent les fichiers écrits pour le projet.
- **Hors de la liste du plan, signalés et non animés** : `fr` d'un dégradé radial, `x`/`y`/`width`/`height` d'un `<use>`, `gradientUnits`, `spreadMethod`.
- **Optimisation ajoutée** : la lecture ne regarde que les attributs que chaque nœud anime (`SVGTimeline.slotAttributes`), l'énumération étant passée de 10 à 32 attributs (`svg-1k-smil` revenu à 0,9 ms).
- **Modèle** : discussion menée sur Fable 5.2 à l'effort `medium` au lieu d'Opus 5.5 `high`, sur confirmation de l'utilisateur.

### Bugs relevés (notés dans `limites.md`, non corrigés)
- Contour bien plus large que le rayon d'une petite forme fermée : borne du découpage des croisements dépassée aux niveaux fins, contour non dessiné, un WARNING `gl` et des frames de plusieurs secondes. Trouvé par le cas de stress (tout anneau qui grandit depuis `r="0"` y passe) : **corrigé pour les cercles et ellipses animés** (contour construit comme un disque plein tant que sa demi-largeur atteint le centre, `addStrokeDisc`, test `theStrokeOfAnAnimatedCircleSmallerThanItsWidthIsADisc`), parce qu'il figeait la fonction livrée ; reste noté pour un fichier statique ou un chemin quelconque.
- Le contour d'une forme fermée converti en remplissage à trou alloue ≈ 360 octets par reconstruction (même cause que le *bug relevé* du tessellateur) : test `anAnimatedRingBuiltAgainAllocatesNothingOnceGrown` `@Disabled`, borne dans `Stress2DGLTest`.

### Vérifié et comment
- Tests sans GL : `SVGAnimationReadTest`, `SVGBasicShapesTest`, `SVGTimelineTest`, `SVGInstanceGeometryTest` (forme animée = forme écrite avec la valeur de l'instant, aucune allocation une fois grandi hors le bug relevé), `SVGGradientRowsTest`, `SVGGradientMathTest`, `SVGGeometryTest`, `EngineStatsTest`.
- Tests GL du kit (`SVGRendererGLTest`) : `kitSmilGeometry.svg` et `kitSmilGradient.svg` figés par `seek` à 101 s = leurs fichiers écrits, au pixel près, seuls et regroupés ; remis à 0 = le fichier.
- Démo : `Vector2DTest`, `Stress2DGLTest`, `DemoScenesTest`, `ReferenceImagesGLTest` (les autres références `windows-nvidia` inchangées à la régénération).
- Suite complète (`mvn -o -q test`), `python -m unittest discover -s tools/tests`, `python tools/manual.py build`.
- En jeu (`scenario.py`) : zone `smil` de `Vector2D` (13 lecteurs, 8 plages d'instance, lignes de dégradé), `svg-time 1`, `svg smil-gradient`, `leakcheck Vector2D` : aucune fuite.
- Coût (`tools/stress.py --repeat 3`, 2026-12-18) : `svg-1k-smil-geometry` ≈ 45 ms de CPU de rendu par frame pour 1 000 icônes (seuil 53 ms), `svg-1k-smil` 0,9 à 1,0 ms selon le lancement (0,85 avant ce plan : la pose d'un nœud porte 16 nombres de plus ; seuil relevé de 1,0 à 1,2 ms), `svg-1k-trim` 6,1 ms, `svg-1k` 0,35 ms : tous sous leurs seuils.

### À vérifier à la main par l'utilisateur
- Scène `Vector2D`, zone `smil` (rangée du bas, à droite des trois icônes de svg-spinners) : points qui rebondissent avec leur ombre, anneaux qui grandissent depuis rien en s'estompant autour d'un point qui bat, anneau dont le tiret s'allonge puis file, forme qui passe du carré à l'étoile puis à l'octogone avec son triangle qui se retourne, dégradé qui tourne en changeant de couleurs sous une lueur qui respire : sans saut ni liseré ; P met en pause, V change la vitesse ; zoomer (molette) pour voir les niveaux de détail changer sans à-coup.
- Scène `ReferenceSVG2D`, arguments `smil` et `smil-geometry`.
- Scène `Stress2D`, mode svg (F trois fois), N deux fois : icônes à géométrie animée, compteur « animated geometry ».
