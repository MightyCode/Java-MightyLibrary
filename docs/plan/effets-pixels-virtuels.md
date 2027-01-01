# Plan — Effets plein écran en pixels virtuels sous une surface fine

**Statut : implémenté, à relire** (discussion B ; voir « Bilan »). Objectif (U) de `docs/current.md`.

`k` = pixels de la surface par pixel virtuel (`WindowInfo.getSurfaceScale()`), plus grand que 1 seulement avec `ESurfaceResolution.WINDOW` en `INTEGER`. « Image fine » = la surface de vue, les surfaces de la chaîne et l'image de brillance (taille virtuelle × `k`).

## Pour démarrer
- Lire : `docs/current.md` ; `docs/architecture/effets-ecran-2d.md` ; `docs/architecture/contextes-fenetres.md` (« Finesse de la surface ») ; `docs/decisions.md` (« Défilement au pixel de la fenêtre », « Les traits comptent en pixels virtuels », section « Effets plein écran 2D ») ; points 7, 14 et 16 de `docs/bonnes-pratiques.md` (API publique).
- Branche de sujet : `feature/effects-virtual-pixels`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Package `graphics/renderer/_2D/screeneffect` de `mightylib`, shaders dans `mightylib/src/main/resources/assets/mightylib/shaders` (`screeneffect/`, `utils/screenEffect.glsl`, `shaders.json`).

- **Défaut** : `ScreenEffect2D.draw` calcule `mlTexelSize` = 1 / taille réelle de l'image lue. À `k` > 1, tout ce qu'un shader compte en texels est `k` fois plus court : `blurF.glsl` (rayon), `shakeF.glsl` (décalage), `bloomF.glsl` (étalement), shaders des jeux.
- **Surfaces de travail** : `ScreenEffectSurface.size(largeur, hauteur)` reçoit la taille réelle de la surface (`ScreenEffects2D.applyEffects` → `ScreenEffectPasses.build(effects, ready, surface.getWidth(), surface.getHeight())` → `ScreenEffect2D.sizeSurfaces`) : `k²` fois plus de pixels.
- **Viewport des passes** : `GLContext.setViewport(0, 0, largeur, hauteur)` sans `k` dans `applyEffects` (deux endroits), donc `viewportScale()` et `mlPixelScale` valent 1 pendant une passe. `FineSurfaceGLTest.theScaleOfTheSurfaceGoesWithItsViewport` fixe `"pass of an effect", 1`.
- **Première réduction du bloom** (`firstLevel()`) : 16 pixels lus à un pas de `mlTexelSize`, chacun seuillé avant la moyenne. Si `mlTexelSize` devenait virtuel sans autre changement, un pixel réel sur `k` serait lu : le halo avancerait par pixels virtuels et tremblerait autour de sa source.
- **Sans unité en pixels, rien à changer** : `ColorGradingEffect2D`, `VignetteEffect2D`, `ColorVeilEffect2D`, `InvertEffect2D`, `copyF.glsl`.
- **Transitions** (lecture du code, à prouver par un test) : `ScreenFade2D` dessine à la taille de la caméra d'écran (virtuelle) ; `LastImage.display` redessine l'ancienne surface dans le rectangle actuel de la fenêtre (`VirtualSceneRenderer.displayAgain`), quelle que soit sa taille.
- **À réutiliser** : `GLContext.viewportScale()` et `SavedViewport` (`k` voyage avec le viewport), `FullScreenPass`, `copyReady()` comme modèle de passe interne, `textureSize` déjà utilisé par `screenAt`.
- **Tests existants** : `ScreenEffectPassesTest`, `BloomEffect2DTest` (sans GL) ; kit : `ScreenEffects2DGLTest` (`SmallChain` 64 × 64), `BloomEffect2DGLTest`, `GlowGLTest`, `FineSurfaceGLTest` (480 × 270, `k` = 2), `SceneTransitionGLTest` ; manuel : `AmbianceRoomTest`.
- **Ailleurs** : Godot définit `SCREEN_PIXEL_SIZE` comme l'inverse de la résolution et `canvas_items` dessine à celle de la fenêtre ; des utilisateurs d'Unity voient le bloom rétrécir quand la résolution monte et proposent de flouter à une taille fixe ou de rapporter le texel à une résolution de référence. Nous faisons les deux.

## Décisions
- **D1. Halo lisse, au pixel d'écran.** La dernière passe lit le premier niveau aux coordonnées fines. Au repos, même taille et même force que la petite surface, sans gros pixels. En gros pixels, il faudrait le coller au monde comme la lumière, donc donner une caméra à la chaîne.
- **D2. Le moteur réduit l'image fine, d'office.** À `k` > 1, une passe qui écrit dans une surface de travail reçoit l'image donnée à l'effet et la brillance réduites à la taille virtuelle (moyenne exacte de `k × k` pixels, en linéaire). Le shader d'un jeu y voit la même petite image qu'à `k` = 1, sans scintiller. Une passe qui écrit l'image de la chaîne lit toujours l'image fine.
- **D3. Demande explicite de l'image fine** : `ScreenEffectRoute.readFine()` ; le bloom s'en sert.
- **D4. `ShakeEffect2D` arrondit au pixel de l'écran** ; l'amplitude reste en pixels virtuels.
- **D5. Pixel réel dans un shader : fonction `screenPixel()`** de `utils/screenEffect.glsl`, `1.0 / vec2(textureSize(mlScreen, 0))` ; aucun uniform de plus. Pas de surface de travail fine : notée `[3]` dans `limites.md`.
- **D6. Surfaces de travail à la taille virtuelle** × leur échelle, quel que soit `k`. `width()` et `height()` ne changent donc pas avec `k`.
- **D7. `mlTexelSize` = un pixel virtuel** quand l'image lue est fine (`k` / taille réelle), un texel quand c'est une surface de travail ou une image réduite. `screenIn` borne ses coordonnées avec `screenPixel()`.
- **D8. Le bloom seuille avant de réduire.** À `k` > 1, une passe de plus en tête (`readFine()`) : chaque pixel réel est seuillé (le plus fort entre la couleur et la brillance), puis la moyenne de `k × k` va dans une surface de travail d'échelle 1 (`RGBA16F`). Dans l'ordre inverse, un pixel brillant isolé entre quatre pixels virtuels tomberait au quart de sa valeur, sous le seuil, et son halo clignoterait au défilement. Le niveau 1 lit ensuite cette surface avec les mêmes 16 poids, sans seuil.
- **D9. `k` donné aux effets** : `protected final int pixelScale()` de `ScreenEffect2D` (pixels de l'image de la vue par pixel virtuel, 1 le plus souvent), connu dès `passes()`. Le bloom et la secousse n'utilisent ainsi que la base publique.
- **D10. `k` lu avec le viewport** (`GLContext.viewportScale()` au début de `applyEffects`, surface de vue liée) et donné au viewport des passes qui écrivent une image fine ; 1 pour une surface de travail ou une image réduite.
- **D11. À `k` = 1, rien ne change** : ni passe, ni surface, ni image différente.

## Étapes
Une par commit. Les étapes 1 à 3 ne se fusionnent pas séparément : entre elles, un bloom à `k` > 1 est faux.

### 1. Unités de la chaîne : texel virtuel, surfaces de travail virtuelles
- `ScreenEffects2D.applyEffects` : lire `k`, construire le plan avec la taille virtuelle (taille de la surface / `k`) et `k`, donner `k` aux viewports (D10).
- `ScreenEffectPasses.build(list, ready, largeur, hauteur, k)` ; `ScreenEffect2D` : `pixelScale()` (D9), `mlTexelSize` selon la source (D7).
- `utils/screenEffect.glsl` : `screenPixel()`, borne de `screenIn`, commentaire de `mlTexelSize`. `ShaderUniforms` : Javadoc de `SCREEN_TEXEL_SIZE`.
- `shakeF.glsl` : décalage arrondi en pixels réels ; `ShakeEffect2D.passes()` : sauté si le décalage × intensité × `pixelScale()` s'arrondit à 0 (D4).
- `blurF.glsl` : code inchangé (pas d'un pixel virtuel), commentaire seulement.
- Tests sans GL (`ScreenEffectPassesTest`) : mêmes tailles de surfaces de travail à `k` = 1, 2 et 5 ; `pixelScale()` lu dans `passes()`.
- Tests du kit : nouveau `FineScreenEffectsGLTest` (petite taille virtuelle, pas la vue entière : règle du CI dans `docs/tests.md`), à `k` = 2 et 3 :
  - flou et secousse de valeur entière sur une image en blocs : identiques à l'image de `VIRTUAL` agrandie, à un niveau sur 255 près ;
  - secousse de 0,5 pixel virtuel à `k` = 2 : l'image bouge d'un pixel réel ;
  - source déplacée d'un pixel réel : le flou est le même, déplacé d'un pixel réel.
  - `FineSurfaceGLTest` : `"pass of an effect"` vaut `FACTOR`.

### 2. Réduction d'office des images fines
- `ScreenEffectRoute.readFine()` (rend la route, sans la rendre « routée » ; remis à faux par `reset()`).
- `ScreenEffectPasses` décide sans GL, pour chaque passe, si l'entrée et la brillance sont à réduire : `k` > 1, cible = surface de travail, image lue en source ou ajoutée par `addInput`/`addGlow`, pas de `readFine()`.
- `ScreenEffects2D` : deux images réduites créées à la demande (entrée au format de la vue ; brillance en `RGBA16F`), taille virtuelle, filtre linéaire, refaites si la taille ou le format change, libérées avec la chaîne. Entrée réduite une fois par effet qui la demande, brillance une fois par frame. Comptées dans `surfaceCount()` et `lastPasses()`.
- Shader `screenReduce` (`screeneffect/reduceF.glsl`, `shaders.json`, `EngineResources.SCREEN_REDUCE` et la liste du lot du moteur) : somme de `k × k` `texelFetch`, soit une lecture par pixel de la surface au total. Demandé seulement à `k` > 1 ; pas encore chargé : chaîne sautée, comme `copyReady()`.
- `ScreenEffect2D.draw` et `bindImages` : image réduite à la place de l'image fine ; les unités non déclarées reçoivent la source réellement lue (aucune boucle de lecture).
- Tests sans GL : quelles passes réduisent quoi (source, `addInput`, `addGlow`, `readFine`, dernière passe, `k` = 1 : aucune), une réduction pour deux passes du même effet, aucune allocation par frame.
- Tests du kit : effet routé lisant à l'échelle 1/4 avec des lectures bilinéaires entre deux pixels (comme `tiltShift2DF.glsl`) : contenu de sa surface égal à celui de `k` = 1, à un niveau près ; pixel isolé déplacé d'un pixel réel à la fois : somme de la surface constante ; brillance réduite ; `readFine()` reçoit la taille fine ; aucune fuite après un changement de `k` et à la fin de la scène ; aucune erreur GL.

### 3. Bloom
- `BloomEffect2D` : surface `cut` d'échelle 1 en `RGBA16F`, utilisée (donc créée) à `pixelScale()` > 1 seulement ; `passes()` = 2N, +1 à `k` > 1 ; routes décalées d'une passe ; brillance lue par la passe qui seuille.
- `bloomF.glsl` : passe de seuillage et de moyenne ; un uniform du bloom (donné dans `prepare`) dit si le seuil est fait à part, et décale les numéros de passe. Coordonnées de la dernière passe inchangées (D1).
- Tests sans GL (`BloomEffect2DTest`) : nombre de passes et cibles à `k` = 1 (inchangés) et à `k` = 3.
- Tests du kit, à `k` = 2 et 3 : au repos, moyenne de chaque bloc égale au pixel de `VIRTUAL` (tolérance à fixer sur la mesure, deux niveaux au plus, dite dans le bilan) ; pixel brillant isolé déplacé d'un pixel réel à la fois sur deux pixels virtuels : somme du halo constante à 2 % près, centre du halo qui avance d'un pixel réel à chaque pas, à un quart de pixel réel près ; même chose avec `setGlow` et un seuil à 1.

### 4. Transitions, exemples, mesure
- `SceneTransitionGLTest` : scène quittée à un `k`, fenêtre passée à un autre (`VIRTUAL` ↔ `WINDOW`, autre taille) pendant l'attente : dernière image en blocs exacts, au bon endroit ; fondu `ScreenFade2D` à `k` > 1 : toute l'image couverte. Un défaut trouvé : s'arrêter et demander.
- `heatHazeF.glsl` (manuel) : ligne prise au pixel virtuel, `floor(texCoords.y / mlTexelSize.y) + 0.5` (même image à `k` = 1), sinon une vague coupe un gros pixel. `dreamF.glsl` et `tiltShift2DF.glsl` : rien à changer, c'est la preuve de D2 ; `AmbianceRoomTest` complété par un passage à `k` = 2.
- Mesure (`stats`, `screenEffects2D.gpuMs`), chaîne de `Effects2D`, réglage éteint et allumé : notée dans le bilan, à côté des coûts de `effets-ecran-2d.md`. Un effet non routé coûte `k²` fois plus (le flou de grand rayon surtout) : si c'est gênant, ligne dans `limites.md`, pas de correction ici.
- Vérification en jeu, une fois : `scenario.py` sur `Effects2D`, puis `window surface window`, `?effects`, `?stats`, `leakcheck Effects2D`.

### 5. Documents (voir plus bas), suite complète, `manual.py build`, bilan

## Démo
Pas de nouvelle scène : `Effects2D` (tous les effets) et `ScreenEffects2D` (zones `landscape`, `bloom`) par la commande `window surface window|virtual` ; `JavaPlatformer2D` pour le défilement, son bouton existe. Le jeu d'acceptation est l'objectif suivant de `current.md`.

## Documents à mettre à jour à la fin
- `docs/architecture/effets-ecran-2d.md` : passes, surfaces de travail, réduction, `readFine()`, `pixelScale()`, `screenPixel()`, sens de `mlTexelSize`, passe de plus du bloom, pas de la secousse, coûts.
- `docs/architecture/contextes-fenetres.md` : retirer « pas encore les effets plein écran ». `transitions.md` et `scenes.md` : seulement si l'étape 4 change le code.
- `docs/decisions.md` (section « Effets plein écran 2D ») : D1, D2, D8 avec leur pourquoi ; corriger « créée à la demande, à la taille virtuelle ».
- `docs/limites.md` (même section) :
  - réécrire « Taille de la fenêtre » et « Bloom » ;
  - ajouter en `[3]` : surface de travail fine au choix de l'effet (traînée nette) ; effet non routé qui lit entre deux pixels (le mélange bilinéaire se fait alors au pixel réel) ; shader de passe finale d'un jeu (`finalPassShader`) qui compte en `textureSize` : il voit la surface fine.
- `docs/tests.md` : `FineScreenEffectsGLTest` et les tests complétés.
- Manuel anglais : `guides/screen-effects.md` (`mlTexelSize`, `screenPixel()`, `readFine()` dans la table, taille des surfaces de travail) ; `guides/pixel-perfect-display.md` (effets dans ce qui garde sa taille, halo lisse). Français : `guides/screen-effects.md` si la phrase correspondante change.
- `docs/current.md` : supprimer l'objectif. `CLAUDE.md`, `later.md`, `futur-discussion.md`, `debug-tools.md` : rien de prévu.
- Historia, `docs/notes-moteur.md` (section des effets), marqué « (moteur, branche `feature/effects-virtual-pixels`) » : bloom en pixels virtuels sous `ESurfaceResolution.WINDOW`, rien à changer dans le code du jeu, réinstaller le moteur. Dualz : rien (aucun effet plein écran). Aucune ligne à retirer des `docs/manques-moteur.md` : les deux étaient vides le 2027-01-01.
- Supprimer ce plan (discussion B).

## Bilan

**Fait** : étapes 1 à 5, un commit par étape, sur `feature/effects-virtual-pixels`. Décisions D1 à D11 suivies.

**Écarts au plan**
- **Bloom, seuil fait à part** : pas d'uniform donné dans `prepare()`. La base publique n'envoie que des paramètres, visibles des réglages et de `tweak`, et D9 demande au bloom de n'utiliser qu'elle. Le shader le déduit du nombre de passes : 2N, impair (2N + 1) avec le seuillage à part. Dit en commentaire des deux côtés.
- **`PixelScaleValue`** (hors du plan) : un `Float` était créé à chaque changement de `k`. Un effet à surfaces de travail en change deux fois par frame (32 octets par frame, trouvés par le nouveau test d'allocation) : valeurs préparées jusqu'à `k` = 16.
- **« Pixel brillant isolé » des tests du bloom** : un pixel **virtuel** (`k × k` pixels réels) déplacé d'un pixel réel, comme dans D8. Un détail d'un seul pixel réel garde une lumière constante, mais le centre de son halo avance par pixels virtuels (moyenne par blocs) : noté dans `limites.md`.
- **Fondu `ScreenFade2D` à `k` > 1** : testé dans `FineSurfaceGLTest`, qui a déjà la fenêtre à `k` = 2, et non dans `SceneTransitionGLTest`.
- **Mesure** : par le kit de test et non par `stats` en jeu. L'écran de la machine (1920 × 1080) laisse la démo (1280 × 720 virtuels) à `k` = 1.

**Transitions** : aucun défaut trouvé, aucun code changé.

**Vérifié**
- Suite complète (`mvn -o -q test`) : passée sur `b7d7af76a`, dernier commit de code (7 818 tests, aucun échec, 36 ignorés).
- Tolérances mesurées du bloom (surface en flottants, `k` = 2 et 3) : au repos 0,12 niveau sur 255 au plus (test : 1) ; en mouvement, somme du halo à 0,12 % près (test : 2 %), centre à 0,005 pixel réel près (test : 0,25). Sans `readFine()` dans la passe de seuillage, deux tests échouent (le halo disparaît à un demi-pixel virtuel).
- En jeu, une fois : `scenario.py` sur `Effects2D` (`window scale integer`, sans bordure, réglage de la surface changé, `effects`, `stats`, `leakcheck`) : aucune erreur, aucun avertissement, aucune fuite, mais à `k` = 1. `k` > 1 dans une vraie fenêtre : `FineSurfaceGLTest` et `AmbianceRoomTest` (fenêtres cachées).
- Manuel : `python tools/manual.py build` passé sur les pages du commit de docs, et `python -m unittest discover -s tools/tests` (275 tests).

**Mesures** (RTX 4080, 480 × 270 virtuels, médiane de 500 frames, ms GPU à `k` = 1 / 2 / 4) : chaîne semblable à celle d'`Effects2D` 0,07 / 0,10 / 0,18 ; bloom d'étalement 5 : 0,05 / 0,06 / 0,11 ; flou de rayon 6 : 0,01 / 0,02 / 0,08 ; flou de rayon 32 : 0,035 / 0,09 / 0,32 (ligne dans `limites.md`).

**À vérifier à la main**
- `JavaPlatformer2D` en `INTEGER` : surface fine allumée puis éteinte (H) pendant un défilement.
- `ScreenEffects2D`, zone `bloom`, et `Effects2D` (flou, secousse, tilt-shift) : `window scale integer`, puis `window surface window` et `window surface virtual` ; taille et force du halo identiques, aucun clignotement. Il faut une fenêtre d'au moins 2560 × 1440 (image virtuelle de 1280 × 720).
- `docs/notes-moteur.md` d'Historia : la note est écrite, non commitée, à côté de celles qui attendaient déjà.

## Hors périmètre
- Surface de travail fine, effets après l'agrandissement (grain, lignes d'écran), shader de passe finale en pixels virtuels : `docs/limites.md`.
- `WINDOW` en `FIT` (`k` reste 1) : `docs/limites.md`, déjà noté.
- Jeu d'acceptation et mesure sur une petite carte : objectif suivant de `docs/current.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A, étapes 1 à 3** : Opus 5.6, effort `high` (API publique, échantillonnage exact, risque de boucle de lecture GL).
- **Discussion A, étapes 4 et 5** : Sonnet 5.6, effort `medium` (tests sur des modèles existants, docs).
- **Discussion B** : Opus 5.6, effort `high` (relire shaders et plan de passes au regard des décisions).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/effets-pixels-virtuels.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/effects-virtual-pixels`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, mesures, à vérifier à la main par l'utilisateur : `JavaPlatformer2D` en `INTEGER`, surface fine allumée puis éteinte pendant un défilement ; `ScreenEffects2D` zone `bloom`, même bascule (taille et force du halo identiques, aucun clignotement) ; `Effects2D` (flou, secousse, tilt-shift). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/effects-virtual-pixels`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».
