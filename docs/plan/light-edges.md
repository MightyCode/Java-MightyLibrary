# Bords de la lumière 2D : pixels justes à tout zoom, matière sombre, dégradée ou éclairée

**Statut : validé** par l'utilisateur le 2026-12-28.

En bref :
1. L'image d'occultation est dessinée **avec la caméra de la vue** (zoom, rotation, décalage) : plus aucun pixel de la forme pris pour du sol.
2. L'aspect de la matière se choisit : **dégradé** (l'actuel, conseillé), **sombre**, **éclairée en entier**.
3. La marche **saute les zones vides** par une image réduite : le coût ne suit plus le zoom.
4. `Occluder2D` se **tourne** ; une scène `ReferenceLighting2D` **fige le rendu** de l'éclairage.
5. Deux PR : `feature/light-edges` → `feature/shaped-glow`, puis `feature/shaped-glow` → `dev`.

## Pour démarrer
- Lire : `docs/architecture/eclairage-2d.md` (puces « Ombres et occultants », « Marche », « Pénombre », « Coût mesuré »), `docs/decisions.md` (« Ombres par une image d'occultation », « Règle de la profondeur »), `docs/limites.md` (« Éclairage 2D »), `docs/bonnes-pratiques.md` points 7, 14 et 16 ; `demo/CLAUDE.md` avant l'étape 6 ; `docs/tests.md` (images de référence) avant l'étape 7.
- Branche : `feature/light-edges`, **depuis `feature/shaped-glow`** (pas `dev`).
- Le dossier contient deux changements **non commités et voulus** : `LightTurn2D.java` et sa ligne dans `DemoScenes.java` (scène temporaire de l'utilisateur : une forme tournée à la souris devant une lumière, zoom 4). Les laisser hors des commits ; elle sert à vérifier les étapes 1 à 5 et disparaît à l'étape 6.
- Compiler et tester avec les commandes de `CLAUDE.md`, vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur qu'une fenêtre s'ouvre.
- **Un défaut de rendu se cherche dans le code et par le calcul, jamais sur une capture d'écran** (demande de l'utilisateur).

## Contexte : ce qui existe
Tout est dans `mightylib/src/main/java/io/github/mightycode/mightylib/graphics/renderer/_2D/light/` et `mightylib/src/main/resources/assets/mightylib/shaders/`.

- `OcclusionImage` (R8, 1 = opaque) est dessinée par `OcclusionCamera` sur le rectangle d'`OcclusionRect` : alignée sur les axes du monde, un texel par pixel de la caméra **à zoom 1** (unités × PPU). `toOcclusion` convertit un point du monde en texels.
- L'image de lumière, elle, est à la taille de la vue : un texel par pixel dessiné, zoom compris.
- `utils/shadow2D.glsl` : `mlWalk` (marche texel par texel), `mlSeen` (part de la source vue), `mlFace` (droite ajustée aux marches d'une face), `mlMatter` (lumière dans un texel opaque), `shadow2D(fragment, light, depth)` et `softShadow2D(fragment, light, depth, segment, radius)`.
- Une lumière donne ses valeurs d'ombre par sommet (`aShadow` : centre en texels, profondeur, drapeau ; `Lighting2D.shadowOf`), pas par uniforme : un uniforme qui change à chaque frame referait l'état du lot de chaque matériau.

**Le défaut.** Dès que le zoom n'est pas 1, que la caméra tourne ou qu'elle est entre deux pixels, un texel d'occultation ne tombe plus sur un pixel dessiné. Au bord, des pixels de la forme lisent un texel clair (éclairés à plein : les pixels clairs) et des pixels de sol un texel opaque. Calculé sur une barre de 90 × 14 tournée de 8° et 20° :

| Vue | Pixels mal classés par pixel de contour |
|---|---|
| Zoom 1, caméra au pixel | 0 |
| Zoom 1, décalage de 0,4 pixel | 0,3 à 0,4 |
| Zoom 2 | 0,5 |
| Zoom 4 | 1,0 |
| Zoom 4, bord lissé par couverture (écarté) | 0,3 |

**Ailleurs.** Godot part du contour géométrique, avec un bord net ; un contour fermé laisse l'intérieur sombre, le « cull mode » change cela ([issue 64939](https://github.com/godotengine/godot/issues/64939), [documentation](https://docs.godotengine.org/en/stable/tutorials/2d/2d_lights_and_shadows.html)). Unity (`ShadowCaster2D`, [Casting Option](https://docs.unity3d.com/6/Documentation/Manual/urp/ShadowCaster2D.html)) choisit entre projeter sur le reste (défaut), sur soi, les deux ou rien. Aucun des deux ne documente de dégradé dans la matière.

**Tests existants** : `OcclusionRectTest`, `OcclusionRunsTest`, `Occluder2DTest`, `Light2DTest`, `LightCommandsTest`, `OccluderDeclarationTest`, `LightDeclarationTest`, `MapLightFactoryTest`, `Occluder2DComponentTest` (bibliothèque) ; `Lighting2DOcclusionGLTest`, `Lighting2DShadowGLTest` (dont `aTurnedSlabHasNoStripe`, 0 à 180°), `Lighting2DSourceGLTest`, `Lighting2DCutoutGLTest`, `Lighting2DGLTest` (kit) ; `CutoutRoomTest`, `ScaleRoomTest`, `ConeLightTest` (démo) ; `ShadowedRoomTest`, `RotatedOccluderRoomTest`, `ConeLightRoomTest`, `HollowWallTest`, `LitRoomTest` (manuel).

## Décisions
- **Occultation dans les pixels de la vue** : mêmes matrice de vue, projection et règle de pixel que les dessins du monde, avec une marge en pixels **entiers** autour de la vue pour les lumières hors champ. L'accord vient de la construction, pas d'un lissage. Écarté : lire l'image avec un bord lissé (0,3 pixel faux à zoom 4, coins arrondis).
- **La profondeur garde son unité** : pixels de la caméra **à zoom 1**. Zoomer agrandit la bande avec le monde ; le moteur convertit en texels.
- **`EOccluderLight2D`** : `FADE`, `DARK`, `LIT`. Réglé par `Lighting2D.setOccluderLight` et `Light2D.setOccluderLight` (`null` = celui de l'éclairage, comme la profondeur négative).
  - `FADE` : règle actuelle, jusqu'à la profondeur. Conseillé.
  - `DARK` : rien n'entre, quelle que soit la profondeur ; limite nette au contour.
  - `LIT` : le premier occultant rencontré est éclairé en entier, ce qui est derrière lui est dans l'ombre. Une masse de tuiles jointives compte pour un seul occultant.
- **Par défaut : `FADE` avec la profondeur 0 d'aujourd'hui**, donc des murs sombres tant que le jeu ne donne pas de profondeur : aucun jeu ne change d'aspect.
- **Échelle portée par le sommet** : `aShadow.w` devient l'échelle (texels par pixel à zoom 1, > 0), négative pour `LIT`, 0 sans ombre. `DARK` = profondeur 0. Aucun attribut ni uniforme de plus.
- **Signature des shaders** : `shadow2D(vec2 fragment, vec4 shadow)` et `softShadow2D(vec2 fragment, vec4 shadow, vec2 segment, float radius)`, `shadow` étant `aShadow` tel quel : un shader de jeu ne peut pas oublier l'échelle. Changement cassant, sans alias.
- **Sauts par image réduite** (« au moins un texel opaque », niveaux 2 × 2) : mêmes positions testées qu'aujourd'hui, donc **résultat identique au bit près** ; ce n'est qu'une accélération.
- **Occultant tourné dans le moteur** : `Occluder2D.setRotation(radians)`, comme `PointLight2D`. Les polygones et les autres formes restent à `IOcclusionDrawer`.

## Étapes
Un commit par étape. Les étapes 1 et 2 vont ensemble (à zoom 4, la 1 seule coûte plus cher) ; 3, 4 et 5 sont indépendantes l'une de l'autre après la 1.

### 0. Mesure de départ (dans le bilan, pas de commit)
Temps GPU de l'image (commande `light`, médiane de 25 relevés, deux tours) sur `Lighting2D`, zone `shadows`, à zoom 1, 2 et 4, et zone `scale` à zoom 1. Repère à zoom 1 : 1,35 à 1,53 ms (`shadows`, RTX 4080). À refaire après les étapes 1 et 2.

### 1. L'image d'occultation dans les pixels de la vue
- `OcclusionRect` : rectangle en **pixels de la vue** (0, 0 = son coin haut gauche ; négatif dans la marge) : la vue ∪ la boîte, dans la vue, des quatre coins de la boîte de chaque lumière à ombres ; marges entières ; plafond et coupe autour de la vue inchangés. Il garde aussi sa boîte englobante dans le monde, pour choisir les cases des grilles.
- `OcclusionCamera` : matrice de vue recopiée de la caméra de l'éclairage (position dessinée, arrondi, zoom, rotation), projection élargie des marges. Le culling des accroches suit tout seul : `ViewBox` se calcule des matrices de la caméra.
- `OcclusionImage` : grilles et occultants dessinés en unités du monde par cette caméra. `OcclusionRuns` reste en pixels à zoom 1 et reçoit la boîte du monde. `drawOverlay` dessine à l'écran, plus dans le monde.
- `IOcclusion2D` : `x`, `y`, `width`, `height` en pixels de la vue ; `pixelsPerUnit()` = PPU × zoom ; `toOcclusion` passe par la caméra. Zoom différent en x et en y : échelle = racine du produit. Javadoc à reprendre.
- `Lighting2D.shadowOf` : profondeur × zoom, échelle dans `w`. `PointLight2D` : rayon de la source par `pixelsPerUnit()`.
- `shadow2D.glsl` : nouvelle signature ; **pas `k` = échelle arrondie, au moins 1**. `mlFace` lit une colonne sur `k` et accepte une marche de `k` texels ; `mlMatter` cherche la face par pas de `k` puis l'affine au texel. Raison : à zoom 4, un escalier de pixel art a des marches de 4 texels (elles redeviendraient des faces séparées, donc des rayures), et la recherche garderait sinon un coût × 4. La bande se mesure au texel près, son dégradé reste continu.
- Appels à changer : `light2DF.glsl`, `resources/shaders/2D/lighting/coneLight2DF.glsl` et `ConeLight` (démo), `coneLight2DF.glsl` et `ConeLightRoom` (manuel), la lumière de test de `Lighting2DShadowGLTest`.
- Tests sans GL : `OcclusionRectTest` réécrit (zoom 2, caméra tournée, entre deux pixels, lumière hors champ, plafond).
- Tests GL : **`theOcclusionHasThePixelsOfTheShape`** : une barre tournée dessinée dans le monde et dans l'occultation, comparées pixel à pixel (0 écart) à zoom 1, 1,5, 2 et 4, caméra décalée de 0,4 pixel, caméra tournée ; même chose pour une rangée de tuiles. À zoom 1,5, un bord peut tomber exactement au milieu d'un pixel : les deux dessins doivent passer par les mêmes calculs de sommets. Puis `aTurnedSlabHasNoStripe` à zoom 1, 2 et 4, un escalier de pixel art (marches de 1 pixel) à zoom 4 sans rayure, et la largeur de la bande à zoom 2 = deux fois celle à zoom 1. `Lighting2DCutoutGLTest` doit passer sans retouche de ses valeurs.
- En jeu : `LightTurn2D`, formes et angles, plus de pixel clair au bord ; `Lighting2D` et `leakcheck`.

### 2. Sauter les zones vides
- Après le dessin de l'image : 4 niveaux réduits (2 × 2, maximum), sur la seule partie dessinée ; la capacité par pas de 64 tombe juste sur 16. Niveaux de la même texture (`GL_TEXTURE_BASE_LEVEL`/`MAX_LEVEL` pendant leur dessin) si `FrameBuffer` s'y prête sans changer son API publique, sinon une seconde texture interne. État GL rendu par `GLContext`, temps compté dans celui de l'image.
- `mlWalk` : quand le niveau réduit est vide autour du prochain tronçon (les deux cases qu'il peut toucher sur le petit axe), avancer du nombre entier de pas correspondant ; sinon descendre d'un niveau. Les positions `light + stepDelta * i` ne changent pas.
- Tests GL : image de lumière **identique** avec et sans sauts, sur des occultants tirés au hasard (graine fixe), zooms 1 et 3, source ponctuelle et étendue. L'interrupteur du test reste interne (surcharge de la source du shader dans le test).
- Critère : à zoom 1 pas plus cher que la mesure de départ (à 10 % près) ; à zoom 4 moins de deux fois le zoom 1 sur la même scène. Sinon, s'arrêter et exposer les chiffres.

### 3. `EOccluderLight2D`
- Enum publique et réglages de « Décisions », `Lighting2D.occluderLightOf(light)` sur le modèle de `shadowDepthOf`.
- `LIT` dans le shader : le trajet, une fois entré dans la matière, reste éclairé tant qu'il n'en sort pas. Un trou est ignoré si chacun de ses texels touche un texel opaque sur le petit axe (un trajet rasant sort et rentre dans les marches d'une face tournée). Même règle pour les points d'une source étendue.
- Lua : champ `occluderLight` du déclarable `light` et `setOccluderLight`, noms en minuscules (`"fade"`, `"dark"`, `"lit"`), `nil` = celui de l'éclairage ; Tiled : propriété `OccluderLight` (`MapLightFactory`, WARNING et valeur ignorée si le nom est inconnu) ; `light` l'affiche et le met dans ses `data` ; `.luals/mightylib.lua` régénéré (`lua api --luals`, `docs/debug-tools.md`).
- Tests : `Light2DTest`, `LightDeclarationTest`, `MapLightFactoryTest`, `LightCommandsTest` ; GL : les trois aspects sur une barre droite et tournée de 0 à 180°, `LIT` plein partout dans la barre et sombre derrière, deux occultants séparés d'un vide (le second sombre), `DARK` avec une profondeur de 16 = profondeur 0.

### 4. `Occluder2D` tourné
- `setRotation(float radians)` / `getRotation()`, autour de son centre, dans le sens de `PointLight2D.setRotation` ; valeur infinie ou NaN refusée. Dessiné par ses quatre coins ; sans rotation, sommets exactement comme aujourd'hui.
- `Occluder2DComponent.setRotation` autour du centre de sa boîte ; Lua : champ `rotation` du déclarable `occluder` et `setRotation`, en **degrés**, comme `light`.
- Tests : `Occluder2DTest`, `Occluder2DComponentTest`, `OccluderDeclarationTest` ; GL : les pixels d'un occultant tourné = ceux du même quad dessiné par une accroche.

### 5. Exemple du manuel
`RotatedOccluderRoom` montre `IOcclusionDrawer` avec un rectangle tourné, que le moteur sait maintenant faire : la passer à une forme qu'il n'a pas (un disque ou un triangle), avec son nom et son test. Le shader de `ConeLightRoom` suit la nouvelle signature.

### 6. Démo
Voir « Démo ». `LightTurn2D` supprimée, sa ligne retirée de `DemoScenes`.

### 7. `ReferenceLighting2D`
- Nouvelle scène de référence (modèle : `ReferenceShapesText2D`, `ReferenceImagesGLTest`) : tuiles, barre tournée de 5° et de 20°, escalier de pixel art, plateforme fine, lampe ovale, les trois aspects côte à côte. Rien d'animé. Vues `default`, `zoom` (4) et `rotation`.
- Références créées par `python tools/references.py` pour la machine ; série de la CI par `--from-ci <run>` après le premier push. Comparer les deux séries avant de commiter.

### 8. Docs, vérifications, bilan
Documents ci-dessous, puis suite complète, `scenario.py`, `manual.py build`, couverture (plancher relevé s'il monte).

## Démo
- `Lighting2D` : nouvelle zone `edges`, reprise de `LightTurn2D` (forme tournée à la souris, forme suivante, cône ou point, taille de la source, profondeur, angle affiché) avec une touche pour l'aspect de la matière. Caméra libre : le zoom de la scène sert à voir les bords. Les touches L, O et P de `LightTurn2D` sont déjà prises par `Lighting2D` : en choisir d'autres selon `demo/CLAUDE.md`, sans effet hors de la zone.
- Zone `custom` : `turning` devient un `Occluder2D` tourné ; `RotatedOccluder` est supprimé si plus rien ne l'utilise, une accroche d'une autre forme gardant `IOcclusionDrawer` à l'essai.
- **Acceptation** : la zone `edges` vue d'en haut, caméra **tournée et zoomée en continu**, ce qu'Historia (pixel art, zoom 1, caméra droite) ne fait jamais. Elle prouve de plus que l'accord des pixels tient hors de la grille.
- Manuel : `manual/en/guides/lighting-2d.md` (pas de page française), les trois aspects, l'occultant tourné, la nouvelle signature pour un shader de jeu.

## Documents à mettre à jour à la fin
- `docs/architecture/eclairage-2d.md` : ombres et occultants, marche (pas `k`, sauts), aspects, coût mesuré, GLSL, commande, démo ; `scripts-entites.md` ; `demo.md`.
- `docs/decisions.md` : « Ombres par une image d'occultation » (pixels de la vue et non du monde), « Règle de la profondeur » (les trois aspects).
- `docs/limites.md`, « Éclairage 2D » :
  - retirer « Grandes lumières » et « Image de référence de l'éclairage » ;
  - réduire « Occultants tournés, polygones, sprites » (polygones et sprites), « Lumière dans la matière », « Grande profondeur d'ombre », « Pénombre d'une source étendue » selon les mesures ;
  - ajouter : au plafond de l'image, un fort zoom rogne plus tôt les lumières hors champ ; un sprite plus étroit que son occultant, ou au bord transparent, garde un liseré (Unity a `Trim Edge` pour cela) ; un occultant plus fin qu'un pixel dessiné peut manquer à zoom < 1 ; zoom différent en x et en y approché.
- `docs/later.md`, « Petites demandes d'Historia » : **vitesse maximale de chute** (`ArcadeBody.setMaxFallSpeed`, champ Lua de `body`, appliquée à chaque pas) et **icône de fenêtre en plusieurs tailles** (`EngineConfig.setIconName`, `Window.setIcon`), urgence faible toutes les deux.
- `docs/debug-tools.md` (`light`), `docs/tests.md`, `docs/bonnes-pratiques.md` seulement si une règle naît.
- Dépôt d'Historia, seules écritures permises : supprimer ces deux lignes de `docs/manques-moteur.md` ; dans `docs/notes-moteur.md`, section de l'éclairage, « (moteur, branche `feature/light-edges`) » : aspect de la matière au choix, `setShadowDepth` garde son unité, réinstaller le moteur. Ce fichier avait des changements non commités : ne rien écraser, ne pas commiter. Dualz : rien en attente.
- `docs/current.md` : rien. Supprimer ce plan (discussion B).

## Hors périmètre
Déjà notés dans `docs/limites.md` et laissés tels quels : profondeur par occultant, masques lumière / occultant, `ConeLight2D` du moteur, lumière en paliers nets, chaînage des lumières, champ de distance (*jump flood* : il donne la face la plus proche, pas la plus proche **éclairée**, et referait une coupure dans une plateforme fine). `docs/later.md` : HDR.

## Questions restantes
Aucune.

## Modèles recommandés
- Étapes 0 à 4 : **Opus 5.6, effort `high`** (caméras et repères, shader délicat, API publique).
- Étapes 5 à 8 : **Sonnet 5.6, effort `medium`** (démo, manuel, références, docs sur un modèle existant).
- Discussion B : **Opus 5.6, effort `high`** (gros diff de shader à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/light-edges.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Aucune question ne reste : commencer.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Travailler **dans ce dossier**, sans worktree (demande de l'utilisateur).
- Branche de sujet depuis `feature/shaped-glow` : `feature/light-edges`. Premier commit : ce plan tel quel, seul (pas `LightTurn2D`).
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. Un seul Maven à la fois. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception, ou le critère de coût de l'étape 2 manqué : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, mesures GPU avant et après, vérifié et comment, à vérifier à la main par l'utilisateur (`Lighting2D`, zone `edges` : tourner chaque forme à zoom 1, 2 et 4, caméra tournée, les trois aspects ; zones `shadows`, `cutout` et `custom`). La commiter.
- Pousser `feature/shaped-glow`, puis `feature/light-edges`. **Pas de PR** : c'est la discussion B. Donner le nom des branches.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/light-edges`)
Deux PR, dans l'ordre :
1. `feature/light-edges` → **`feature/shaped-glow`** : le skill `/pr-ml` s'applique avec `feature/shaped-glow` partout où il dit `dev` (`git diff feature/shaped-glow...feature/light-edges`, `gh pr create --base feature/shaped-glow`, `affected --base feature/shaped-glow`). Relecture au regard de ce plan et de son « Bilan », docs, dont la suppression de ce plan. Le CI tourne à chaque push, quelle que soit la base.
2. Une fois la première fusionnée : `/pr-ml feature/shaped-glow` → `dev`, sans changement du skill. Cette branche porte aussi `PointLight2D.setSource`, `Material.setGlow` et le bloom en flottants, jamais relus : la relecture porte sur eux, pas une seconde fois sur la première PR. `dev` a avancé (dossier de jeu, MightyCode/Java-MightyLibrary#271) : fusionner `dev` dans la branche avant, puis relancer la suite complète une fois sur ce commit.

## Bilan
**Étapes 0 à 8 faites** (un commit chacune, plus un correctif du shader à l'étape 7), branche poussée ; reste la discussion B.

Écarts au plan :
- `theOcclusionHasThePixelsOfTheShape` exige 0 écart pour les tuiles (caméra droite), et au plus 1 pixel de contour sur 1 000 pour les formes tournées, au lieu de 0 : la carte arrondit un sommet à 1/256 de pixel, pas toujours du même côté une fois décalé des marges (mesuré : environ 0,0005 par pixel de contour, contre 0,3 à 1 avant).
- Le parcours de `shadow2D.glsl` est restructuré (peu de points d'appel, boucles de longueur inconnue du pilote) : avec les sauts, la première liaison du shader prenait 30 s (6,4 s avant le plan) ; elle prend 0,6 s.
- `ConeLightRoom` et `coneLight2DF.glsl` (démo, manuel) ont déjà la nouvelle signature (étape 1) : l'étape 5 n'a touché que `RotatedOccluderRoom`, devenue `TriangleOccluderRoom`.
- Méthodes Lua de lecture ajoutées à côté des réglages : `light:occluderLight()`, `occluder:rotation()`. Tiled accepte `OccluderLight` en minuscules ou en majuscules.
- Étape 7, défaut trouvé en lisant les pixels de la nouvelle référence à zoom 4 et corrigé dans `mlFace` : la dernière colonne avant le bout d'une face tournée est son coin coupé ; comptée comme une marche, elle tournait la petite face vers la lumière (quelques pixels clairs dans le noir). Une marche ne compte plus que si la colonne suivante continue la face. Test `theEndOfATurnedSlabHasNoBrightPixel` : échoue avec l'ancien shader, passe avec le nouveau.
- `ReferenceLighting2D` est séparée en trois salles (une par aspect) ; les autres références `windows-nvidia` n'ont pas bougé.

Temps GPU de l'image (RTX 4080, médiane de 25 relevés, deux tours, sans synchronisation verticale) :

| Vue | Départ | Étape 1 | Étape 2 | Étape 3, `FADE` | Étape 3, `LIT` |
|---|---|---|---|---|---|
| `shadows`, zoom 1 | 2,31 / 2,48 ms | 3,04 / 2,19 | 2,12 / 1,88 | 1,82 / 1,97 | 0,80 / 1,60 |
| `shadows`, zoom 2 | 2,65 / 2,82 | 3,74 / 3,72 | 2,52 / 2,30 | 2,32 / 2,38 | 1,70 / 1,95 |
| `shadows`, zoom 4 | 2,65 / 2,72 | 4,17 / 4,15 | 2,82 / 2,73 | 2,73 / 2,74 | 2,95 / 2,84 |
| `scale`, zoom 1 | 3,75 / 3,69 | 3,40 / 3,42 | 3,80 / 3,80 | 3,82 / 3,89 | 1,87 / 1,80 |

Critère de l'étape 2 tenu : zoom 1 pas plus cher, zoom 4 à moins de 1,5 fois le zoom 1.

Après le correctif de l'étape 7 (`FADE`) : zoom 1 : 1,77 / 1,83 ms ; zoom 2 : 2,28 / 2,25 ; zoom 4 : 3,15 / 2,63 ; `scale` : 4,19 / 3,89. Première liaison du shader : 0,69 s.

Vérifié :
- tests du système touché à chaque étape ; zone `edges` pilotée en jeu avec toutes ses touches, caméra tournée, `leakcheck Lighting2D` sans fuite ;
- sur le code final : suite complète sans échec (`mvn -o -q test`, sur `f006218b`, seuls des documents et des images de référence ont suivi), `manual.py build`, couverture 92,6 % des lignes (plancher 92 inchangé), scénario des zones `edges`, `shadows`, `cutout`, `custom`, `scale` de `Lighting2D` : 0 erreur, 0 avertissement, aucune fuite ;
- CI du premier push : moteur, exemples et manuel verts ; démo rouge pour les seules références `linux-mesa-llvmpipe` manquantes, ajoutées depuis.

Reste à faire avant la fusion :
- références de la CI `linux-mesa-llvmpipe` : ajoutées ; écart avec `windows-nvidia` : 2 niveaux sur 255 au plus, sauf 16 pixels entre 3 et 8. Vérifier que le CI du dernier push est vert ;
- références `linux-mesa-intel` : à rendre par l'utilisateur sur sa machine Linux (`python tools/references.py --update`).

À regarder à la main (scène `Lighting2D`) : zone `edges`, chaque forme à zoom 1, 2 et 4, caméra tournée (3), les trois aspects (X) : aucun pixel de la forme d'une autre couleur que la forme au bord de la lumière, aucun saut en tournant ; zones `shadows`, `cutout` et `custom` : même aspect qu'avant, bords justes au zoom.
