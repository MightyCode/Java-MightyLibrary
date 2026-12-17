# Plan — SVG : géométrie par instance (tracé progressif, tirets animés, clips qui suivent et clips animés)

**Statut : validé** (planification du 2026-12-17).

Objectif isolé du point « Rendu SVG : suites » de `later.md` (puce « Géométrie par instance ») : `current.md` reste vide, le point reste dans `later.md`.

Décisions prises :
1. Périmètre : tracé progressif (trim), décalage des tirets animé, clip d'un ancêtre qui suit un nœud déplacé par une poignée, clip animé par une poignée ; tout sur le CPU. La voie GPU (test analytique d'un clip rectangle ou cercle, profondeur comme Impeller) va dans `limites.md`.
2. Seuls les éléments touchés ont une géométrie propre au renderer, dans une **plage privée** de `SharedGeometry2D` (même format `BatchFormats.SVG`, mêmes numéros d'éléments, même table) ; le dessin **coupe la plage partagée** autour des indices des éléments remplacés pour garder l'ordre du document (2k + 1 morceaux pour k suites remplacées, seulement pour ces instances).
3. Construction sur le **thread principal**, au dessin, en cache jusqu'au changement : jamais de frame fausse. Les workers pour les grosses formes vont dans `limites.md`.
4. Trim : **contour seulement** (comme Rive et l'astuce SVG `stroke-dasharray`), remplissage entier ; fractions 0..1 de la longueur, début, fin et décalage ; extrémités du fichier aux coupures.
5. Trim posé sur un groupe : enum `ESVGTrimMode` : `SEQUENCE` (défaut : longueurs mises bout à bout dans l'ordre du document) et `EACH` (chaque forme coupée aux mêmes fractions, « Synced » de Rive, « Simultaneously » de Lottie).
6. Tirets : **décalage seulement** (`setDashOffset` en unités de la forme, comme `stroke-dashoffset`, qui remplace celui du fichier ; `clearDashOffset`). La liste des tirets changée par le jeu va dans `limites.md`.
7. Clip animé : `element(id)` atteint aussi un `<clipPath>` à `id` et ses formes à `id` ; seules position, rotation, échelle, pivot et matrice y agissent (les autres setters : un WARNING `resources` par poignée et par document) ; un clip partagé fait reconstruire tous ses utilisateurs dans l'instance.
8. Règles par défaut : la poignée de trim la plus intérieure gagne (comme les couleurs) ; décalage pris modulo 1, la partie dessinée repasse par le début d'un chemin (comme Rive) ; début > fin = échangés (comme Lottie) ; un trim compte tous les sous-chemins d'une forme bout à bout (comme Skia) ; les tirets restent posés sur le chemin entier (pas recalés au début du trim : un pointillé qui se dévoile, sans glisser).
9. Démo : nouvelle zone `instances` de `Vector2D` ; un état figé de chaque cas dans `ReferenceSVG2D` (références régénérées).
10. Mesures : compteurs `svgInstances.*` dans `stats`, cas `svg-1k-trim` de `tools/stress.py`, cas « trim » de `PathGeometryBenchTest`.

## Pour démarrer
- Lire : `docs/architecture/rendu-svg.md` (en entier : géométrie, table des nœuds, poignées, renderer), `docs/architecture/svg.md` (références, clips), la partie « Géométrie partagée » et « Culling de vue » de `docs/architecture/rendu-lot-2d.md` (Grep `Géométrie partagée`), `docs/limites.md` sections « Rendu SVG » et « Chemins vectoriels », `docs/later.md` section « Rendu SVG : suites », `docs/tests.md` (Grep `SVG`, `Path`, `Stress2D`), `docs/debug-tools.md` (Grep `stats`, `stress.py`).
- Boîte d'arrivée d'Historia (`C:\Autres\Projet\historia-vision-stone\docs\manques-moteur.md`) : pas lisible pendant la planification (machine Linux). La lire au début ; une ligne qui touche le SVG ou les chemins entre dans ce plan ou dans `limites.md`, et en est retirée à la fin.
- Branche de sujet : `feature/svg-instance-geometry`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Géométrie partagée par fichier et niveau** : `mightylib/.../graphics/renderer/_2D/svg/internal/SVGGeometry` (immuable), construite par `SVGGeometryBuilder` (`build`, `addShape` l. ~446, `addFill`, `addFilled`, `addStroke`, `clipsOfShape`, `dashes`) sur les workers, en cache (`SVGGeometryCache`), envoyée dans une `SharedRange` de `SharedGeometry2D`. Parties dans l'ordre du document : les indices d'un élément, et ceux des éléments d'un nœud de la table, sont **contigus**. Chaque sommet porte son numéro d'élément ; la table d'un dessin (3 texels par élément : modèle, couleurs, drapeaux) est écrite par `SVGRenderer.fillTable`.
- **Poignées** : `SVGElementState` (publique, `final`, thread principal, sans allocation) et `SVGElementStates` (package-private, sans GL : résolution par `SVGGeometry.nodesOf`, composition `C = C(ancêtre) · P · T · P⁻¹`, transformations, visibilité, couleurs par élément). Seuls les nœuds **dessinés** à `id` sont atteints (`SVGDocument.findAll`) : pas les `<clipPath>` ni leurs formes.
- **Défaut précis** : un nœud déplacé sous un ancêtre découpé garde le clip où le fichier le met (intersection cuite dans la géométrie partagée) : un WARNING par poignée (`SVGElementStates`, `limites.md` « Poignées d'éléments »). Aucun trim ni décalage de tirets animable : le décalage du fichier (`SVGStyle.strokeDashOffset`) est cuit.
- **Briques réutilisables** : `graphics/path/PathFlattener` (→ `Polylines`), `PathMeasure` (longueur, point, tangente d'un `VectorPath`), `PathDasher`, `PathTessellator.fillClipped`, `shape/internal/PathStrokes` (`fillStroke`, `dashed`, `outlineStroke`, `FillOutline`), `StrokeOutline` (demi-pixel du niveau).
- **Lot** : `SharedGeometry2D.add/release/drawAlone`, `DrawBatch2D.beginShared(état, couche, profondeur, plage, texels)` puis `putTable` et l'instance ; une plage rendue est réutilisée 3 frames plus tard (`SharedGeometryRanges`) ; aucune façon aujourd'hui de dessiner une **partie** des indices d'une plage, ni de partager la table entre deux dessins.
- **Rendu** : `SVGRenderer.submitToBatch` (l. ~480), `drawAlone` (l. ~600), culling par la boîte de la géométrie et des nœuds déplacés.
- **Tests existants** : `SVGElementStatesTest`, `internal/SVGGeometryTest`, `SVGGeometryCacheTest`, `PathMeasureTest`, `PathDasherTest`, `PathTessellatorClipTest`, `PathGeometryBenchTest` (mightylib) ; `SVGRendererGLTest`, `Stress2DGLTest` (mightylib-test) ; `ReferenceSVG2D` et ses images de référence ; cas `svg-1k*` de `tools/stress.py`.
- **Ailleurs** : Skia `SkTrimPathEffect` (fractions de la longueur de tous les contours, mode inversé), Rive (trim sur un contour, début / fin / décalage, chemin en cache jusqu'au changement, modes séquentiel et synchronisé), Lottie (« Simultaneously » / « Individually »), ThorVG (géométrie refaite sur le CPU à chaque frame d'animation). Tous mesurent le chemin sur le CPU.

## Décisions (détail)
- Le trim coupe les **polylignes aplaties** du niveau (pas les courbes) : mêmes tolérances que le reste, longueur exacte au niveau près (un écart sous le pixel d'un niveau à l'autre, accepté). Classe sans GL dans `graphics/path` (`PolylineTrim`, `internal` si elle ne sert qu'au moteur), réutilisable plus tard par `PathRenderer`.
- Ordre trim / tirets : la coupe donne aussi la distance de son début sur le chemin entier ; les tirets sont posés avec `dashOffset + distance du début` : le motif reste fixé au chemin.
- Sous-chemin fermé coupé à travers son point de départ : un seul morceau, avec une jointure au point de fermeture (pas deux extrémités).
- `non-scaling-stroke` : même règle, la partie extrudée par le shader est seulement coupée (sorte `KIND_STROKE` inchangée).
- La géométrie d'instance est construite **au niveau dessiné** du renderer : un changement de niveau la reconstruit.
- Clé de reconstruction : niveau + valeurs résolues par élément (trim, mode, décalage des tirets, transformations des clips et des nœuds déplacés sous un clip) ; aucune reconstruction quand rien ne change (un setter qui redonne la même valeur ne change rien, comme aujourd'hui).
- Un nœud déplacé sous un ancêtre découpé : ses éléments sont reconstruits avec le clip intersecté dans l'espace de l'élément (régions passées par l'inverse de sa composition) ; la transformation de la table s'applique comme pour les autres éléments. Le WARNING « le clip ne suit pas » disparaît.
- Oracles des tests : la géométrie d'instance d'un nœud déplacé (ou d'un clip déplacé) = la géométrie partagée d'un fichier où la même transformation est écrite dans le fichier ; un trim 0..1 = le contour d'origine.

## Étapes (un commit par étape)

1. **Coupe des polylignes** (`graphics/path`) : `PolylineTrim` : fractions début / fin / décalage, échange, modulo, `SEQUENCE` sur plusieurs sous-chemins (et sur plusieurs entrées pour un groupe : longueurs cumulées données par l'appelant), morceau qui repasse par le début d'un sous-chemin fermé, distance du début rendue. Tableaux réutilisés, aucune allocation une fois grandis. Tests `PolylineTrimTest` (droite, cercle fermé à travers 0, fractions hors de [0, 1], début = fin → rien, plusieurs sous-chemins, aucune allocation). Cas « trim » de `PathGeometryBenchTest` (icône, chemin de 10 000 segments : temps et octets). Fusionnable seul.
2. **API des poignées** : `ESVGTrimMode` (`SEQUENCE`, `EACH`), sur `SVGElementState` : `setTrim(start, end)`, `setTrimOffset(offset)`, `setTrimMode(mode)`, `clearTrim()`, `setDashOffset(units)`, `clearDashOffset()`, getters, `reset()` ; Javadoc (unités, fractions, contour seulement, poignée la plus intérieure). `SVGElementStates` résout par élément le trim et le décalage effectifs et marque les éléments « par instance » ; un drapeau de changement distinct de celui des transformations. Tests dans `SVGElementStatesTest` (poignée intérieure gagne, `SEQUENCE` sur un groupe, même valeur = aucun changement, `reset`, aucune allocation).
3. **Poignées de clips** : la table des nœuds atteint les `<clipPath>` à `id` et leurs formes à `id` (dans `SVGGeometry`, nœuds marqués « clip », avec les nœuds découpés qui les utilisent) ; `SVGElementStates` les résout, ne prend que la transformation (WARNING une fois pour les autres setters), marque « par instance » les éléments des nœuds qui utilisent un clip déplacé et ceux des nœuds déplacés sous un ancêtre découpé ; le WARNING « clip ne suit pas » est retiré. Tests (`SVGElementStatesTest`, `SVGGeometryTest` : table des clips, clip partagé par deux nœuds, `<use>` d'un clip).
4. **Construction de la géométrie d'instance** (`svg/internal`, sans GL) : `SVGGeometryBuilder.addShape` et suivantes découpées pour construire **un élément** avec ses surcharges (trim, décalage des tirets, régions de clip déplacées) dans un tampon à part, mêmes numéros d'éléments, au format des sommets statiques ; résultat : sommets, indices, suites d'éléments remplacés (premier et dernier indice de la plage partagée qu'elles cachent), boîte et marge. Un constructeur réutilisé par moteur (thread principal). Tests `SVGInstanceGeometryTest` : trim 0..1 = parties d'origine ; trim 0..0,5 d'une droite = la moitié ; décalage des tirets ; nœud déplacé sous un clip = fichier où le déplacement est écrit ; clip déplacé = fichier où il est écrit ; aucune allocation une fois grandi.
5. **Dessin coupé** : dans le lot, dessin d'une **tranche** d'une plage partagée et partage de la table entre les morceaux d'un même dessin (API de `DrawBatch2D`/`SharedGeometry2D` à fixer à cette étape : par exemple `beginShared` avec premier indice et nombre d'indices, et une variante qui reprend la table du dessin précédent) ; `drawAlone` de même. `SVGRenderer` : plage privée ajoutée / rendue quand la géométrie d'instance change (`release`, `setSVG`, rechargement, changement de niveau, fermeture du moteur), morceaux dessinés dans l'ordre (partagé, privé, partagé…), boîte de culling avec la géométrie d'instance. Tests GL dans `SVGRendererGLTest` : trim = image attendue, clip qui suit = image du fichier modifié (au pixel), dessiné seul = par le lot, `leakcheck` des plages privées, aucune allocation par frame avec un trim animé. Vérifier `resources` et `stats` (plages, octets).
6. **Mesures** : compteurs `svgInstances.ranges`, `.bytes`, `.rebuilds` (par frame), `.rebuildMs` dans `stats` ; `Stress2D` : en mode svg, une touche libre (vérifier l'aide F1 et `DemoCamera`) anime le trim d'une icône sur dix ; cas `svg-1k-trim` de `tools/stress.py` (seuils CPU et appels fixés sur la machine de l'utilisateur, plus haute passe + 15 %) ; `Stress2DGLTest` : autant d'octets alloués par frame à 1 000 qu'à 250 avec le trim animé.
7. **Démo et références** : zone `instances` de `Vector2D` (`DemoZones.place`, `.zone("instances", …)` dans `DemoScenes`, 100 caractères au plus) : un logo qui se dessine (`SEQUENCE`, boucle), une sélection en fourmis (décalage des tirets), une barre de progression par clip animé, le bras du robot sous un clip qui le suit ; aide F1 mise à jour ; fichiers `assets/demo/svg/` écrits pour le projet (ligne dans `licence.md`). `ReferenceSVG2D` : un état figé de chaque cas, références régénérées (`python tools/references.py`).
8. **Docs** (voir ci-dessous), suite complète, `scenario.py` (zone `instances`, `leakcheck Vector2D`), `manual.py build`, Bilan.

## Démo
- Scène du groupe : `Vector2D`, nouvelle zone `instances` (décision 9) ; `ReferenceSVG2D` pour les références ; mode svg de `Stress2D` pour la mesure. Aucune nouvelle scène.
- Manuel : pas de page ici (objectif « Manuel » du point SVG) ; aucun exemple de `manual/examples` à ajouter.

## Documents à mettre à jour à la fin
- `docs/architecture/rendu-svg.md` : géométrie d'instance (quand, quoi, où, clé, coût), poignées de trim, tirets et clips, dessin coupé, compteurs ; retirer de « Limites » « un clip animé demanderait une nouvelle géométrie ».
- `docs/architecture/rendu-lot-2d.md` : tranche d'une plage partagée et table partagée entre morceaux.
- `docs/architecture/chemins-vectoriels.md` : `PolylineTrim`.
- `docs/debug-tools.md` : compteurs `svgInstances.*`, cas `svg-1k-trim`, touche de `Stress2D`.
- `docs/limites.md` : « Poignées d'éléments » réduite (le clip suit) ; ajouter : workers pour les grosses formes, liste des tirets changée par le jeu, trim du remplissage, voie GPU des clips, beaucoup d'instances reconstruites à chaque frame (une plage privée chacune : tampon de flux par frame si un jeu le montre), trim pour `PathRenderer` et les formes du moteur (section « Chemins vectoriels »).
- `docs/later.md` : retirer la puce « Géométrie par instance » du point « Rendu SVG : suites » ; la puce « Animations écrites dans le fichier » et le test d'acceptation renvoient au nouvel état (tracé progressif fait par les poignées).
- `docs/tests.md` : `PolylineTrimTest`, `SVGInstanceGeometryTest`, ajouts de `SVGElementStatesTest`, `SVGGeometryTest`, `SVGRendererGLTest`, `Stress2DGLTest`, banc, cas de stress.
- `docs/decisions.md` (section du rendu SVG) : contour seulement, `SEQUENCE` par défaut, tirets fixés au chemin, construction au thread principal, plage privée + dessin coupé.
- `licence.md` : nouveaux fichiers SVG de la démo.
- Le `docs/manques-moteur.md` d'Historia : lignes prises par ce plan retirées ; `docs/notes-moteur.md` du jeu seulement s'il y a quelque chose à lui dire.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Animations SMIL, SVG en texture, SVG dans la GUI, page du manuel : puces suivantes de « Rendu SVG : suites » (`later.md`).
- Voie GPU des clips, workers pour les grosses formes, liste des tirets, trim du remplissage, tampon de flux pour de nombreuses reconstructions par frame : `limites.md` (Rendu SVG).
- Trim des renderers de chemins du moteur (`PathRenderer`, formes géométriques) : `limites.md` (Chemins vectoriels).
- Poignées en Lua : `limites.md` (Poignées d'éléments), inchangé.

## Questions restantes
- Forme exacte de l'API du lot pour une tranche de plage et la table partagée (étape 5) : à fixer en lisant `DrawBatch2D.beginShared` et `Batches2D` ; si elle demande de changer une API publique `EXPERIMENTAL` existante plutôt que d'en ajouter, demander.

## Modèles recommandés
- Discussion A, étapes 1 à 5 : **Claude Opus 5.5, effort high** (coupe des polylignes, découpage du constructeur, poignées de clips, API du lot : logique délicate et API durables).
- Discussion A, étapes 6 à 8 : **Claude Sonnet 5.5, effort medium** (compteurs, cas de stress, démo, références, docs).
- Discussion B (`/pr-ml`) : **Claude Opus 5.5, effort high** (gros diff à relire au regard du plan, géométrie et lot).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/svg-geometrie-par-instance.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/svg-instance-geometry`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Vector2D`, zone `instances` : logo qui se dessine en boucle, fourmis qui défilent, barre de progression, bras du robot qui reste dans son clip ; `Stress2D` mode svg avec le trim animé ; `ReferenceSVG2D`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/svg-instance-geometry`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan » (zone `instances` de `Vector2D`, `Stress2D` mode svg, `ReferenceSVG2D`).

## Bilan (discussion A, 2026-12-17)
**Fait** : les 8 étapes, un commit chacune (`a734e14e` coupe des polylignes, `b7fce60e` poignées de trim et de tirets, `24fed17e` poignées des clips, `05eaae4a` géométrie d'instance sans GL, `951e4688` dessin coupé, `44d30546` mesures, `fa6ff049` démo et références, puis le commit des docs). Démo : zone `instances` de `Vector2D` (fichiers `logo`, `ants`, `progress`, `porthole` de `assets/demo/svg`), touche T de `Stress2D` en mode svg, quatre cas figés dans `ReferenceSVG2D`.

**Écarts au plan et raisons** :
- API du lot (question restante) : seulement des ajouts (`SharedRange.slice`/`isSlice`, `DrawBatch2D.beginSharedWithPreviousTable`), aucune API existante changée. En plus, hors du plan : un accès **interne** `BatchAccess.sharedRanges()` (`rewrite` : la plage d'instance reçoit une nouvelle place en gardant le même objet ; `recut` : une tranche recoupée en place). Sans lui, chaque reconstruction créait une `SharedRange` et une tranche par morceau : un trim animé allouait à chaque frame. Conséquence documentée : les dessins de la même frame déjà demandés lisent la nouvelle place.
- `PathDasher` : la phase d'un sous-chemin est maintenant `décalage + distance de son début` (motif fixé aux distances du chemin), pour que les tirets restent posés sur le chemin entier après un trim (décision 8) ; un test existant (`distancesOfTheLineAreKept`) a changé ses distances de départ.
- Test « aucune allocation par frame » de `SVGRendererGLTest` : `endView` mis dans l'« après » de la mesure, comme `aBatchedDrawAllocatesNothing` (la fin de vue seule, sans reconstruction, alloue ≈ 48 octets par frame tant que le JIT n'est pas chaud, puis 0) ; une frame par changement (`Batches2D.frameStarted`) pour que les places rendues soient réutilisées.
- Reconstruction d'un élément **découpé** : alloue encore (tri du tessellateur, *bug relevé* déjà dans `limites.md`) : `SVGInstanceGeometryTest.buildingAgainWithAClipAllocatesNothingOnceGrown` en `@Disabled` avec sa raison ; les contours (trim, tirets) n'allouent rien.
- Coût mesuré plus élevé qu'espéré : le contour reconstruit passe par le tessellateur comme celui du fichier (≈ 0,13 ms par anneau à tirets de pièce, profil JFR : `PathTessellator.findSplits`/`run`/`testPair`) ; 100 reconstructions par frame = ≈ 13 ms de CPU (`svg-1k-trim`, seuil 16,8 ms, 1 202 appels). Noté dans `limites.md` avec ses cibles (workers, contour sans tessellateur, tampon de flux).
- Références : série de cette machine (`linux-mesa-intel`) régénérée ; série `linux-mesa-llvmpipe` rendue **ici** en rendu logiciel (`LIBGL_ALWAYS_SOFTWARE=1`), pas depuis la CI. Le llvmpipe local diffère de celui de la CI sur `ReferenceSprites2D` (non touchée : changement annulé), donc la CI peut encore échouer sur `ReferenceSVG2D` : alors `python tools/references.py --from-ci`. Série `windows-nvidia` non régénérée (machine Windows) : `--update` sur cette machine.
- Boîte d'arrivée d'Historia (`C:\Autres\Projet\historia-vision-stone\docs\manques-moteur.md`) : pas lisible sur cette machine Linux ; à lire en discussion B.

**Vérifié** : tests du système à chaque étape ; suite complète `mvn -o -q test` verte ; `scenario.py` : zone `instances` de `Vector2D` (`svgInstances` : 4 plages, 4 reconstructions par frame en 1,6 ms), `resources`, `leakcheck Vector2D` sans fuite ; `stress.py --case svg-1k-trim --repeat 5` ; `manual.py build` et tests des outils Python ; couverture 89,14 % (plancher 89 inchangé) ; images de référence relues (zoom : les quatre cas visibles).

**À vérifier à la main** :
- `Vector2D`, zone `instances` (Page Down jusqu'à elle) : le logo se dessine en boucle (cercle, puis le M, puis le trait), les fourmis de la sélection défilent, la barre de progression se remplit par son clip, le bras du hublot oscille et reste coupé par le hublot ; la souris sur un fichier le nomme.
- `Stress2D`, mode svg (F trois fois), T : l'anneau d'une pièce sur dix tourne en se coupant ; le compteur « SVG geometries of the renderers » montre les plages et les reconstructions ; T à nouveau : anneaux entiers.
- `ReferenceSVG2D` : rangée sous l'engrenage (logo coupé à 60 %, sélection, barre à 60 %, hublot).
- Sur Windows : `python tools/references.py --update` (série `windows-nvidia` de `ReferenceSVG2D`).
