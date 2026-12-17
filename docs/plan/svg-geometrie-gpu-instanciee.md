# Géométrie SVG sur le GPU, dessinée par instances

**Statut : validé.** Objectif « Géométrie GPU instanciée par fichier » de la section « Rendu SVG : suites » de `later.md` (le point reste dans `later.md` : seul cet objectif est planifié, sa puce est retirée à la fin).

Décisions prises :
- Objectif suivant du point SVG : la géométrie GPU instanciée, **avant** la géométrie par instance, le SMIL et la texture (qui passent tous par le chemin d'écriture du `SVGRenderer` : les bâtir sur l'écriture par sommets serait les refaire).
- Le point « Rendu SVG : suites » reste dans `later.md` ; `current.md` reste vide (les points d'Historia gardent la tête).
- Géométrie statique dans **un grand tampon commun** (VBO + IBO partagés par le groupe de contextes), une plage par fichier × niveau, dessin par `glDrawElementsInstancedBaseVertex`.
- État des éléments dans **une table écrite à chaque frame** par chaque dessin (avec ou sans poignées : un seul chemin), lue par le vertex shader dans un tampon texture.
- Dessin seul (mode `off`, test de profondeur) : **la même géométrie GPU**, une instance ; le `Mesh` propre au renderer disparaît.
- Dans les modes triés par état, **la plage de géométrie entre dans la clé** sous l'état : les instances d'un même fichier se regroupent.
- **Capacité générique du lot 2D** (« géométrie partagée » + « table par dessin ») : le SVG en est le premier client.
- Tableaux de sommets CPU d'un niveau **lâchés** après l'envoi au GPU ; le budget du cache compte les octets du GPU.
- Le bug relevé « cas `svg` de `tools/stress.py` en deux paliers » entre dans l'objectif : mesures avant/après, seuils sur la médiane de plusieurs passes ; cible : au moins 5 fois moins de CPU de rendu pour 1 000 icônes visibles.
- Boîte d'arrivée d'Historia (`manques-moteur.md`) non lue pour ce plan (dépôt du jeu absent de la machine Linux) ; le sujet n'est pas demandé par Historia.

## Pour démarrer
- Lire : `docs/architecture/rendu-svg.md` (en entier), `docs/architecture/rendu-lot-2d.md` (formats, gabarits, modes, tri, barrières, uploaders), `docs/architecture/ressources-gpu.md` (groupe de partage, `IGLSharedState`, VAO par contexte), `docs/decisions.md` section « Chemins vectoriels et SVG » (ligne « Fichier SVG écrit par sommets… », à réécrire), `docs/limites.md` sections « Rendu SVG » et la ligne « Cas `svg` de `tools/stress.py` en deux paliers », `docs/debug-tools.md` (« JFR en un appel », « Bancs », « Seuils de la scène d'acceptation du lot 2D »), `later.md` section « Rendu SVG : suites ».
- Branche de sujet depuis `dev` : `feature/svg-gpu-instancing`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` (prévenir l'utilisateur : une fenêtre s'ouvre).

## Contexte : ce qui existe
- **`SVGRenderer`** (`mightylib/.../graphics/renderer/_2D/svg/SVGRenderer.java`) : `display()` choisit le niveau, met à jour les poignées (`SVGElementStates.update`), calcule les modèles par élément (`computeRows`, `rows[element * 6]`), puis `writeBatchDraw` recopie **chaque sommet** de la géométrie dans le lot (format `BatchFormats.SVG`, 88 octets par sommet : `aBase`, `aExtrusion`, `aCoverage`, `aPaint` (sorte, unité), `aModel0/1`, `aColor`, `aStroke` (épaisseur, anticrénelage), `aGradient`), modèle et couleur répétés dans chaque sommet d'un élément. Dessiné seul : `createMesh`/`fillMesh`, un `Mesh` à lui. Couleur d'une partie : `color(shape, element, kind, gradient)` ; ligne de dégradé : `gradientOf` ; partie cachée ou d'alpha nul non écrite (`drawn`).
- **Shaders** : `assets/mightylib/shaders/2D/svg/svg2DV.glsl` (`SHAPE_BATCH`, `strokeVertexWith` de `utils/stroke2DVertex.glsl`), `svg2DF.glsl` ; programmes `svg2D` et `svg2DBatch` (`shaders.json`, lien `"batch"`).
- **Géométrie** : `svg/internal/SVGGeometry` (immuable, tableaux `bases`, `extrusions`, `coverages`, `indices`, parties `PART_*`, éléments, table des nœuds, `releaseGradientRamps`), construite par `SVGGeometryBuilder` sur les workers, publiée par `SVGGeometryCache` (un par moteur, budget en octets, LRU, `beginFrame`, `Entry.gradientRows(geometry)`).
- **Table des dégradés** : `SVGGradientRows` (sans GL, lignes libres à la frame suivante, agrandie en doublant) et `SVGGradientTable` (`IGLSharedState` de `GLResources`) : **modèle à reprendre** pour l'allocateur de plages (sans GL) et le tampon commun (GL).
- **Lot 2D** (`graphics/renderer/_2D/batch`, `EXPERIMENTAL`) : `DrawBatch2D` (écriture valeur par valeur `beginDraw`/`put`/`index`/`endDraw`, formats `BatchFormat` à sommets ou à instances avec un **gabarit fixe par format**, instances par `glDrawElementsInstanced` attributs pointés sur la première instance de la série, pas de base instance en 3.3), modes `EBatch2DMode` (`OFF`, `ORPHAN`, `RING` avec barrières, `INSTANCED`), tri `DrawSortKeys.layerThenDepth()`/`layerThenState()` (24 bits bas = indice d'appel), barrières, `internal/` : `RingUploader`, `OrphanUploader`, `BatchLayouts`, `BatchStateTable`, `FormatArrays`.
- **GL 3.3 core** : `glDrawElementsInstancedBaseVertex` (3.2), tampons texture `GL_TEXTURE_BUFFER`/`texelFetch(samplerBuffer…)` (3.1), `glCopyBufferSubData` (3.1) disponibles ; ni base instance (4.2) ni draw indirect (4.0). Aucun de ces appels n'est encore utilisé dans le moteur.
- **Coût mesuré** (`architecture/rendu-svg.md`, `later.md`) : 1 000 icônes du cas `svg` de `Stress2D` ≈ 84 ms de CPU de rendu par frame (75 à 90), ≈ 11 ms à 10 % visibles ; seuils de `tools/stress.py` 97 et 13 ms ; palier double non expliqué (`limites.md`).
- **Tests** : `SVGRendererGLTest` (seul = regroupé au pixel, fichiers en un appel, aucune allocation par dessin, poignées, culling, niveaux…), `SVGGradientsGLTest`, `ReferenceImagesGLTest` (`ReferenceSVG2D`), `Stress2DGLTest` (fichiers SVG de chaque mode = `off` en 1 appel), `SVGGeometryTest`, `SVGGeometryCacheTest`, `SVGGradientRowsTest`, `SVGElementStatesTest`, `BatchFormatTest`, bancs `Batch2DCostBenchTest`/`DrawBatch2DBenchTest`.

## Décisions
- **Géométrie partagée du lot** (générique) : un tampon de sommets et un tampon d'indices communs par moteur (`IGLSharedState`, partagés par le groupe de contextes ; VAO par contexte), un tampon par **format** de géométrie partagée (les sommets d'un format ont une seule taille). Une plage = (premier sommet, nombre, premier indice, nombre) ; indices relatifs au premier sommet de la plage, dessinée par `glDrawElementsInstancedBaseVertex`. Allocateur de plages **sans GL** (liste de plages libres fusionnées, premier qui convient ; plage rendue libre seulement après `MAX_FRAMES` frames, comme les lignes des dégradés mais en tenant compte des images en vol), agrandi en doublant (nouveau tampon, `glCopyBufferSubData`, ancien supprimé, VAO de chaque contexte reconstruits). Pas de compactage (limite notée).
- **Format à géométrie partagée** : `BatchFormat` gagne une sorte « instances d'une géométrie partagée » : ses attributs par sommet viennent de la plage (pas d'un gabarit), ses attributs par instance sont écrits par le dessin. Un dessin = `état + plage + une instance` ; la plage entre dans la série : une série d'un même état = un VAO lié, **un appel par suite d'instances de la même plage**, sans changement d'état GL entre deux plages. Dans `layerThenState`, la plage est dans la clé sous l'état (instances d'un même fichier regroupées) ; ordre des appels gardé dans les modes sans tri.
- **Table par dessin** (générique) : un dessin peut réserver `n` lignes d'une table de la frame (tampon texture `GL_RGBA32UI`, lu par `usamplerBuffer` + `texelFetch`, floats par `uintBitsToFloat`) et reçoit son décalage, écrit comme attribut d'instance. `RGBA32UI` plutôt que `RGBA32F` : des couleurs entières rangées dans des bits de float seraient des dénormaux, mis à zéro par certains pilotes. La table est envoyée avec le flush du lot, dans le même mode (`ORPHAN` : tampon orphelin ; `RING` : anneau et barrière de la frame) : valide jusqu'à l'appel.
- **Sommet SVG statique** : base (2), extrusion (4), couverture (4), sorte et unité (2), épaisseur (1), élément (int), ligne de dégradé + 1 (int) : 60 octets, écrits une fois. Les lignes de dégradés, allouées à la publication du niveau, sont posées dans les sommets avant l'envoi (0 si la table est pleine : couleur moyenne).
- **Ligne de la table des éléments** (une par élément de la géométrie, 3 texels `RGBA32UI`) : modèle complet (renderer × `viewportTransform` × transformation de l'élément, poignées comprises : `rows` de `computeRows`), couleur de remplissage et de contour résolues pour l'instance (comme `color()` : blanc × opacités pour un dégradé dessiné par sa ligne, couleur moyenne sinon, couleur d'une poignée qui le remplace), drapeaux (dessiné ; dégradé de remplissage / de contour ignoré parce qu'une poignée le remplace). **Instance** : décalage de la table, anticrénelage. Un élément caché ou d'alpha nul : sommets envoyés hors du clip par le vertex shader (rien de dessiné, aucun fragment).
- **Dessin seul** : la même plage et le même programme, une instance, la table écrite de même (par le chemin commun du lot pour un dessin seul) ; `createMesh`/`fillMesh` supprimés. `svg2D` et `svg2DBatch` gardent le même vertex shader : rendu identique par construction.
- **Envoi au GPU** : sur le thread principal à la publication du niveau par `SVGGeometryCache` (après l'allocation des lignes de dégradés), puis tableaux de sommets et d'indices CPU lâchés (gardés : parties, éléments, table des nœuds, boîte, marge). Sans GL (kit sans fenêtre, `HeadlessEngine`) : pas d'envoi, tableaux gardés. Budget du cache = octets du GPU du niveau + ce qui reste sur le CPU ; plage rendue quand le cache lâche le niveau.
- **Culling** : inchangé (par renderer sur le CPU, boîte de la géométrie et des nœuds déplacés).
- **Décision de `decisions.md` à réécrire** : « Fichier SVG écrit par sommets dans le lot… » devient « géométrie statique sur le GPU dans un tampon commun, instances regroupées par plage, table des éléments par frame » (pourquoi : 1 000 icônes ≈ 84 ms ; ce qui a levé l'objection « couperait la série » : le tampon commun et la base de sommet).
- **Forme pour la suite** : la « géométrie par instance » (tracé progressif, tirets animés, clip qui suit) sera une plage propre au renderer dans le même tampon commun ; le SMIL écrira dans les poignées, donc dans la table : rien à prévoir de plus ici.

## Étapes
Une étape = un commit. Les noms de classes sont des suggestions, à garder cohérents avec le lot.

1. **Mesures avant et `stress.py` en plusieurs passes** (`tools/stress.py`, `docs/debug-tools.md`) : option `--repeat N` (N lancements par cas, médiane des médianes, écart rapporté) ; mesurer le cas `svg` (`svg-1k`, `svg-1k-10%`) sur `dev` avec `--repeat 5` et un profil JFR de chaque palier (`scenario.py --jfr`, `jfr_summary.py --root SVGRenderer`) ; noter les chiffres et la cause trouvée du palier haut dans le « Bilan » du plan. Fusionnable seule. Tests : `python -m unittest discover -s tools/tests` si `stress.py` a des tests.
2. **Allocateur de plages sans GL** (`batch/internal/SharedGeometryRanges` ou proche) : allocation sommets + indices, plages rendues libres après `MAX_FRAMES` frames, fusion des voisines, agrandissement en doublant signalé à l'appelant, octets utilisés et capacité. Tests JUnit : allocation et libération, fusion, réemploi seulement après les frames en vol, agrandissement, aucune allocation Java une fois stable, plages jamais recouvertes (aléatoire).
3. **Tampon commun sur le GPU** (`batch/internal/SharedGeometryBuffers`, `IGLSharedState` de `GLResources`) : un tampon de sommets et d'indices par format de géométrie partagée, envoi d'une plage (`glBufferSubData`), agrandissement (`glCopyBufferSubData`), VAO par contexte reconstruits, suppression avec `GLResources` ; objets par `GenDeleteResources`/`GLContext` ; `Logger.CheckOpenGLError`. `stats` : octets et capacité par format. Test GL du kit : plage envoyée relue (`glGetBufferSubData`) après un agrandissement.
4. **Lot : format à géométrie partagée et table par dessin** (`BatchFormat`, `DrawBatch2D`, `DrawSortKeys`, uploaders, `BatchLayouts`) : sorte de format, API de dessin (suggestion : `beginShared(état, couche, profondeur, plage)` puis les valeurs de l'instance ; `tableRows(n)` qui rend le décalage, puis `putTable…`), séries par plage (`glDrawElementsInstancedBaseVertex`, attributs d'instance pointés sur la première instance de la suite), plage dans la clé de `layerThenState`, table envoyée avec le flush dans chaque mode et liée à une unité de texture réservée, dessin seul d'une plage. Javadoc publique (package `EXPERIMENTAL`), `ApiStatusTest`/`PublicJavadocTest`. Tests JUnit sans GL : `BatchFormatTest` (nouvelle sorte, refus des mauvais usages), clés de tri (plage sous l'état), découpe en appels (faux envoi, comme `DrawBatch2DBenchTest`) : plages alternées non triées = un appel chacune, triées = un par plage ; aucune allocation. Test GL : une petite géométrie partagée (deux triangles) dessinée en 100 instances, seul = regroupé au pixel dans chaque mode.
5. **SVG : sommets statiques envoyés à la publication** (`SVGGeometry`, `SVGGeometryBuilder`, `SVGGeometryCache`, nouveau format `BatchFormats.SVG` à géométrie partagée) : sommets de 60 octets écrits par le builder sur le worker, lignes de dégradés posées à la publication, envoi dans le tampon commun, tableaux CPU lâchés, budget en octets du GPU, plage rendue quand le cache lâche le niveau (rechargement, budget, fermeture). Tests : `SVGGeometryTest` (sommets statiques : élément, sorte, dégradé), `SVGGeometryCacheTest` (plage tenue et rendue, tableaux lâchés après l'envoi, gardés sans GL, budget).
6. **SVG : renderer par instance et table des éléments** (`SVGRenderer`, `svg2DV.glsl`, `svg2DF.glsl` si besoin, `shaders.json`) : `writeBatchDraw` réserve la table et écrit une ligne par élément (modèle, couleurs, drapeaux) puis une instance ; vertex shader : lit la ligne de son élément, rejette un élément caché, reste identique pour le reste (`strokeVertexWith`) ; dessin seul par le même chemin, `Mesh` supprimé. Tests GL : `SVGRendererGLTest`, `SVGGradientsGLTest`, `Stress2DGLTest` passent sans changer leurs attentes (seul = regroupé, un appel pour les fichiers d'un même état, aucune allocation par dessin) ; nouveau cas : 100 instances de deux fichiers alternés, triés par état = 2 appels ; `ReferenceImagesGLTest` passe **sans régénérer** les références de `ReferenceSVG2D` (preuve que l'image n'a pas changé ; une différence = un bug à trouver, pas une référence à refaire).
7. **Mesures après et seuils** : `stress.py --case svg --repeat 5`, profil JFR ; nouveaux seuils (médiane + ~15 %) et commentaire du cas dans `stress.py` ; paliers expliqués (ou, s'ils restent, cause notée dans `limites.md`) ; cas SVG ajouté à `Batch2DCostBenchTest` (icône dans la vue, hors de la vue) si simple. Cible : `svg-1k` au moins 5 fois sous 84 ms ; sinon s'arrêter et en parler.
8. **Docs** (voir plus bas) et « Bilan ».

Les étapes 2 et 3 peuvent être fusionnées seules (rien ne s'en sert encore) ; 4 aussi (capacité du lot sans client hors des tests) ; 5 et 6 vont ensemble (la 5 seule casse le dessin SVG : les faire dans deux commits consécutifs, la suite ne passe qu'après la 6).

## Démo
- Aucune scène ni zone nouvelle : le cas `svg` de `Stress2D` mesure, les zones `svg`, `gradients`, `clips`, `elements` de `Vector2D` et `ReferenceSVG2D` montrent que l'image n'a pas changé.
- Vérification en jeu (dernière étape) : `python tools/scenario.py "scene Vector2D" wait-loaded "?gl summary" "?batch"` (appels par frame), puis zone `elements` (robots animés, L, survol) ; `leakcheck Vector2D` et `leakcheck Stress2D`.
- Manuel : pas de page du SVG ni du lot aujourd'hui (la page du SVG est un autre objectif du point) : rien à ajouter.

## Documents à mettre à jour à la fin
- `docs/architecture/rendu-svg.md` : renderer (instance, table des éléments, sommet statique de 60 octets, dessin seul sans `Mesh`), cache (envoi à la publication, tableaux lâchés, budget GPU), coût mesuré (nouveaux chiffres datés), limites.
- `docs/architecture/rendu-lot-2d.md` : format à géométrie partagée, tampon commun, table par dessin, séries par plage, clé de tri, `stats`.
- `docs/architecture/ressources-gpu.md` : le nouvel `IGLSharedState` si la liste y est tenue.
- `docs/decisions.md` : ligne « Fichier SVG écrit par sommets… » réécrite ; ligne « Dégradés SVG » (numéro « prêt pour la géométrie GPU instanciée » : devenu vrai, au présent).
- `docs/limites.md` : ligne des paliers de `stress.py` retirée (ou réécrite avec la cause) ; nouvelles limites : tampon commun jamais compacté ni réduit, un appel par plage (pas de draw indirect en 3.3), ce qui reste de la ligne « Moins de sommets ».
- `docs/later.md` : puce « Géométrie GPU instanciée par fichier » retirée ; « Moins de sommets par petite icône » relue (le coût CPU par sommet a disparu, reste la mémoire et le remplissage) ; mention de la texture comme « alternative partielle » relue ; le paragraphe d'introduction (« géométrie partagée… ») au présent.
- `docs/debug-tools.md` : `stress.py --repeat`, seuils, `stats` du tampon commun et de la table.
- `docs/tests.md` : tests ajoutés (allocateur, format, découpe en appels, cache, GL), `Stress2DGLTest` et `SVGRendererGLTest` complétés.
- `tools/coverage_floor.json` relevé si la couverture monte.
- `current.md` : inchangé (vide).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Géométrie par instance, SMIL, SVG en texture, SVG dans la GUI, manuel du SVG : autres objectifs du même point (`later.md`, « Rendu SVG : suites »).
- Moins de sommets par petite icône : reste dans `later.md`, relu à la fin.
- Draw indirect, base instance, `gl_DrawID` (GL 4.x) : pas en 3.3 core ; un appel par plage (`limites.md`).
- Compactage et réduction du tampon commun : `limites.md`.
- Formes géométriques du moteur (`GeometricShape2DRenderer`) sur la géométrie partagée : possible plus tard, pas demandé.

## Questions restantes
- Aucune, sauf si les mesures de l'étape 1 montrent que le palier haut vient d'ailleurs que de l'écriture par sommets (alors en parler avant l'étape 2).

## Modèles recommandés
- Étapes 1 : Sonnet 5.5, effort `medium` (outil Python et mesures).
- Étapes 2 à 6 : Opus 5.5, effort `high` (conception d'une capacité générique du lot, GL multi-contextes, shaders identiques au pixel ; `xhigh` pour l'étape 4 si la découpe en séries résiste).
- Étapes 7 et 8 : Sonnet 5.5, effort `medium` (mesures, seuils, docs).
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (gros diff du lot et du SVG à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/svg-geometrie-gpu-instanciee.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/svg-gpu-instancing`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Vector2D` zones `svg`, `gradients`, `clips`, `elements` : même image qu'avant, robots animés, L, survol ; `Stress2D` mode svg (F jusqu'à svg) : fluidité et appels par frame ; une seconde fenêtre (`Windows2D`, T) qui dessine un SVG après un agrandissement du tampon). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/svg-gpu-instancing`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Étape 1 : mesures avant (`dev`, 2026-12-17, `stress.py --case svg --repeat 5`)
- `svg-1k` : médiane 134,7 ms (passes : 138,4, 134,7, 141,9, 119,6, 132,0), au-dessus du seuil de 97 ms (machine plus chargée que le 2026-12-16 : 4 Go de mémoire disponible). Profil JFR : frame ≈ 100 ms, dont `BatchSend` ≈ 24 ms (≈ 98 Mo de sommets envoyés par frame) ; le reste est l'écriture valeur par valeur (`DrawBatch2D.slotAt`, `slotDone`, `put` ≈ 55 % des échantillons, `SVGRenderer.writeBatchDraw` ≈ 6 %).
- `svg-1k-10%` : deux paliers nets, 12,7 et 13,5 ms ou 33,5 à 34,2 ms (3 passes sur 5 au palier haut), médiane 33,5 ms.
- **Cause du palier haut** : les deux paliers écrivent autant (même écriture CPU ≈ 12 ms, ≈ 13,9 Mo de sommets envoyés par frame) ; au palier haut, `BatchSend` (envoi `glBufferSubData` du tampon orphelin, appels) prend ≈ 18 ms par frame (médiane) contre ≈ 1 ms au palier bas, selon le lancement : le pilote traite l'envoi de ces ≈ 14 Mo par frame de deux façons (stockage ou copie). Le palier vient donc du volume des sommets écrits à chaque frame : la géométrie GPU le supprime (le plan continue).

### Étapes 2 à 8 : fait
- **Lot** : allocateur de plages sans GL (`SharedGeometryRanges`), tampons GPU partagés par format agrandis par copie (`SharedGeometryBuffers`, stats `sharedGeometry`), formats à géométrie partagée, `beginShared`/`putTable`, table des dessins en tampon texture `GL_RGBA32UI` (unité 15), un appel `glDrawElementsInstancedBaseVertex` par suite d'instances d'une même plage, plages regroupées par `layerThenState`, dessin seul par `SharedGeometry2D.drawAlone`.
- **SVG** : sommets statiques de 60 octets écrits sur le worker, lignes de dégradés posées et envoi à la publication, tableaux de sommets lâchés (budget = octets du GPU et du CPU), plage rendue quand le niveau est lâché ; `SVGRenderer` n'écrit plus qu'une table (3 texels par élément) et une instance ; `Mesh` du dessin seul supprimé.
- **Mesures après** (2026-12-17, `stress.py --case svg --repeat 5`, deux séries) : `svg-1k` 1,19 et 1,20 ms de CPU de rendu (contre 134,7 : ≈ 110 fois moins, cible « 5 fois sous 84 ms » atteinte), `svg-1k-sorted` (nouveau) 0,87 ms en 19 appels, `svg-1k-10%` 0,65 et 0,68 ms sans palier (contre 12,7 ou 33,5). JFR du mode svg : frame médiane 1,02 ms (≈ 100 avant), `BatchSend` 0,42 ms, ≈ 0,24 Mo envoyés par frame (≈ 98 Mo avant), aucune allocation du chemin SVG. Seuils : la plus haute passe + ~15 % (3,2, 1,2 et 0,8 ms ; 1 002 appels pour `svg-1k`).

### Écarts au plan et raisons
- **Un appel pour les fichiers d'un même état** (attente de `SVGRendererGLTest`, `SVGGradientsGLTest`, `Stress2DGLTest` et du seuil `svg-1k` ≤ 3 appels) : impossible avec la conception du plan lui-même (« un appel par suite d'instances d'une même plage », pas de draw indirect en 3.3) : des fichiers différents en alternance font un appel par dessin (1 002 appels pour `svg-1k`, 500 pour `Stress2DGLTest`). Les tests comptent désormais les suites de plages ; images inchangées au pixel ; nouveau cas trié par état (`svg-1k-sorted`, 19 appels ; `Stress2DGLTest` 5 à 25 triés). Limite écrite dans `limites.md` avec sa cible (draw indirect ou base instance derrière une capacité détectée).
- **Table envoyée par un tampon orphelin dans tous les modes**, `RING` compris : GL 3.3 n'a pas `glTexBufferRange` (une plage du tampon en anneau ne peut pas être lue comme texture).
- **Cas SVG de `Batch2DCostBenchTest` non ajouté** : pas « simple » (le moteur du banc n'enregistre aucun fichier SVG et la géométrie se construit en arrière-plan) ; `stress.py` et le JFR mesurent le cas.
- **Ajouts hors liste** : `SharedGeometryBuffers.delete` supprime les VAO du format dans chaque contexte (formats de test, contrôle de fuites du kit) ; fermeture du cache SVG avant le déchargement des ressources GL (plages rendues avant) ; relecture indépendante du diff : plage d'un format supprimé tenue pour relâchée, sommets rendus quand les indices débordent, envoi refusé = niveau en échec, table trop grande refusée par `drawAlone`, `glFlush` après l'envoi d'une plage (autres fenêtres) ; restes notés dans `limites.md` (ancien tampon retenu par un VAO qui ne redessine pas, plage d'un autre moteur non refusée).
- **Bug relevé hors sujet** : `EngineLoop.setUpAdded` alloue à chaque tour de boucle (≈ 53 Mo en 6 s à frame libre, JFR) : noté dans `limites.md`, non corrigé.

### Vérifié et comment
- Suite complète par `python tools/coverage.py --check` (les trois modules, GL compris) : verte après la correction de `Stress2DGLTest`, couverture des lignes 89,00 % (plancher 89 % inchangé) ; puis tests ciblés après les corrections de la relecture (sans GL : lot, allocateur, géométrie, cache, `ApiStatusTest`, `PublicJavadocTest` ; GL : `SVG*GLTest`, `DrawBatch2DGLTest`, `SharedGeometryBuffersGLTest`, `Stress2DGLTest`, `ReferenceImagesGLTest`) ; tests Python verts.
- `ReferenceImagesGLTest` passe **sans régénérer** les références de `ReferenceSVG2D`.
- En jeu (`scenario.py`) : `Vector2D` zones `svg`, `gradients`, `elements` dessinées par le lot (`?batch`), `stats sharedGeometry` = 22 plages, 4,4 Mo de tampons ; `leakcheck Vector2D` et `leakcheck Stress2D` : aucune fuite ; aucune erreur ni WARNING. `python tools/manual.py build` : construit.

### À vérifier à la main
- `Vector2D`, zones `svg`, `gradients`, `clips`, `elements` (Page Down) : même image qu'avant ; robots animés (bras), L montre l'alerte, teinte au survol.
- `Stress2D`, F jusqu'au mode svg : fluide, appels par frame (`?batch`) ≈ 1 000 sans tri, une vingtaine avec O (tri par état).
- Une seconde fenêtre (`Windows2D`, T) qui dessine un SVG après un agrandissement du tampon commun (par exemple après la zone `svg` de `Vector2D` puis `Stress2D` en mode svg) : rien ne manque ni ne clignote.
