# Lumière 2D en pixels virtuels sous une surface fine

**Statut** : validé le 2026-12-31. Objectif (U) de `docs/current.md` (« Défilement au pixel d'écran sous `INTEGER` »), premier point.

En une phrase : avec `ESurfaceResolution.WINDOW`, la lumière, les zones d'ambiante, les ombres et la lueur dans l'air gardent leurs gros pixels et restent collées au monde pendant un défilement, au pixel de la fenêtre près. Réglage éteint, rien ne change.

Notations : `k` = `WindowInfo.getSurfaceScale()` (pixels de la surface par pixel virtuel), `W × H` = taille virtuelle, `m` = marge de l'image de lumière en pixels virtuels.

## Pour démarrer
- Lire : `docs/architecture/eclairage-2d.md` (« Éclairage d'une vue », « Ombres et occultants », « GLSL », « Lumière dans l'air »), « Finesse de la surface » de `docs/architecture/contextes-fenetres.md`, « Arrondi au pixel » de `docs/architecture/camera-2d.md`, la décision « Défilement au pixel de la fenêtre » de `docs/decisions.md`.
- Branche : `feature/light-virtual-pixels`, depuis `dev` **mis à jour** (le `dev` local avait un retard sur `origin/dev`, PR #341).
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Paquet `mightylib/…/graphics/renderer/_2D/light/`, shaders `mightylib/src/main/resources/assets/mightylib/shaders/`.

- `Lighting2D.render()` dessine, une fois par frame (`frameStarted`, dans `setVirtualScene()`), l'image d'occultation, l'image de l'ambiante seule (s'il y a une zone visible) puis l'image de lumière (`RGBA16F`, `W × H`). Tout passe par `lighting.getCamera()`.
- `utils/light2D.glsl` lit l'image au pixel `gl_FragCoord / mlSurfaceScale` (`lightPixel()`), et le tramage au même pixel.
- `Camera2D.writeView` arrondit la vue à 1/`k` pixel virtuel.
- `OcclusionCamera` : modèle à réutiliser. Elle reprend les matrices d'une autre caméra et ne change que la projection (rectangle plus grand). `OcclusionRect.ToPixel` donne la place d'un point du monde dans une cible, depuis les matrices.
- `drawAir()` redessine les lumières d'intensité dans l'air directement sur la surface, avec la caméra de l'éclairage.

**Défauts à `k` > 1**
1. L'image est dessinée avec la vue fine puis lue sur une grille collée à l'écran : pendant un défilement, les blocs de lumière glissent sur le décor (un pixel virtuel au plus) et les occultants changent de pixels dans l'image d'occultation d'un pas à l'autre.
2. `drawAir()` dessine à la finesse de la surface : lueur et ombres plus fines que les pixels du jeu, et marche des ombres faite sur `k²` fois plus de fragments. Historia l'appelle (`RoomScene.display`).

**Pièges relevés dans le code**
- `followSurface()` déduit `k` de `surface.getWidth() / image.getWidth()`, et `cleared()` prend la taille de l'image pour celle de la vue : faux dès que l'image a une marge. Les deux doivent lire la taille virtuelle.
- `hasVirtualSize()` décide de refaire l'image : à étendre à la marge et au `k` du dernier dessin.
- `OcclusionImage.drawOverlay` place le rectangle d'occultation en pixels de la vue.
- `EBlendMode.ADDITIVE` = `(GL_SRC_ALPHA, GL_ONE)` : l'alpha écrit par le shader compte.

**Tests existants** : `FineSurfaceLightGLTest` (kit, `k` = 2 : image à l'arrêt identique, découpe collée au mur **éclairage éteint**, frame du changement de finesse, tailles sans fuite), `Lighting2DGLTest`, `Lighting2DShadowGLTest`, `Lighting2DShadowEdgeGLTest`, `Lighting2DSkipGLTest`, `Lighting2DSourceGLTest`, `Lighting2DOcclusionGLTest`, `Lighting2DAmbientZoneGLTest`, `Lighting2DCutoutGLTest` ; sans GL : `OcclusionRectTest`, `OcclusionCameraTest`, `Lighting2DCullTest`, `Light2DTest`, `LightCommandsTest`. Références d'images : scène `ReferenceLighting2D` (`k` = 1), **qui ne doivent pas changer**.

**Ailleurs** : technique des caméras lissées de GameMaker (vue arrondie, surface plus grande d'un pixel, décalée de la fraction : <https://yal.cc/gamemaker-smooth-pixel-perfect-camera/>), appliquée ici à la seule lumière. Godot laisse ses ombres à la finesse de l'écran ; Unity (Pixel Perfect Camera) arrondit tout au gros pixel. Aucun exemple trouvé de cette technique sur une image de lumière : d'où l'essai de l'étape 2.

## Décisions
1. **Lumière à la taille virtuelle, vue arrondie au pixel virtuel, décalage à la lecture.** Repli si l'essai échoue : lumière à la taille de la surface (au moins `k²` fois plus de pixels à éclairer). Le choix du repli revient à l'utilisateur.
2. **Marge `m` = 1 si `k` > 1, 0 sinon.** À `k` = 1 : ni marge, ni décalage, ni caméra à part ; la caméra donnée aux lumières est celle de l'éclairage. Le chemin actuel et ses images ne bougent pas.
3. **L'arrondi se calcule sur les matrices**, pas sur la position de la caméra : juste avec un zoom, une rotation, `invertView`, une caméra qui redéfinit `writeView` ou un arrondi `OFF` (le décalage est alors au pixel de la surface le plus proche).
4. **La caméra du dessin est reçue en paramètre** par `Light2D.draw` et `ILightImageDrawer.drawLights`, comme `IOcclusionDrawer`. Changement cassant sans alias : `lighting.getCamera()` deviendrait fausse d'un pixel sans prévenir, le compilateur montre chaque endroit.
5. **Lueur dans l'air à `k` > 1 : une image à la taille virtuelle, posée d'un coup sur la surface.** Même aspect en gros pixels, coût des ombres indépendant de `k`. Image créée à la première lueur visible. À `k` = 1, dessin direct comme aujourd'hui. Écart accepté entre les deux : un niveau sur 255 (somme en flottants puis un seul arrondi).
6. **Une lumière portée avance au pixel de la fenêtre**, comme son porteur (`Light2DComponent` garde `snapToPixel`) : les blocs restent collés au monde, leur intensité change en douceur.
7. **Un occultant mobile entre deux pixels virtuels** tombe sur le plus proche dans l'image d'occultation : un demi-pixel virtuel d'écart au plus avec son dessin. Accepté, inscrit dans `limites.md`.

## Le calcul
En pixels virtuels, y vers le bas (`OcclusionRect.ToPixel`), pour une vue plane :
- `p` = place de l'origine du monde (0, 0) dans la vue `W × H`, avec les matrices de la caméra de l'éclairage ;
- `c` = `p` arrondi au pixel entier, une moitié arrondie comme `Camera2D.snap` le fait de la position (`c = ceil(p − 0,5)` sur un axe non inversé) ;
- `d = c − p`, entre −0,5 et 0,5 : multiple de 1/`k` quand la caméra est arrondie.

Un point vu en `s` est dans l'image de lumière en `s + d + m` (image de `W + 2m` par `H + 2m`). À la lecture, `gl_FragCoord` a son y vers le haut :

```glsl
// mlLightOffset, entier, en pixels de la surface : x = round(k * (m + d.x)), y = round(k * (m - d.y))
ivec2 lightPixel() {
    return (ivec2(gl_FragCoord.xy) + mlLightOffset) / max(mlSurfaceScale, 1);
}
```

Avec `m` = 1 le décalage reste positif et le pixel lu reste dans l'image. Vue non plane (perspective) : `d = 0`. Le tramage prend le pixel de la lumière **moins la marge**, pour garder à l'arrêt le motif de `VIRTUAL`.

## Étapes (un commit chacune)

### 1. La caméra du dessin en paramètre (peut être fusionnée seule)
- `Light2D.draw(Lighting2D lighting, DrawBatch2D batch, Camera2D camera, float x, float y, float intensity)` et `ILightImageDrawer.drawLights(Lighting2D lighting, DrawBatch2D batch, Camera2D camera)` ; `Lighting2D` passe `getCamera()` pour l'instant. `AmbientLightDrawing.draw` et `OcclusionImage.draw` la reçoivent aussi.
- À migrer : `PointLight2D` ; démo `ConeLight`, `WindowShaft` ; manuel `ConeLightRoom` et le guide `lighting-2d.md` (vers la ligne 210) ; tests `Lighting2DGLTest` (dont l'effaceur, qui se dessine par `display()` : lui donner la caméra par `setReferenceCamera`), `Lighting2DShadowGLTest`, `Lighting2DSkipGLTest`, `Light2DTest`, `Light2DComponentTest`.
- Javadoc : dessiner par cette caméra, jamais par `lighting.getCamera()` ; un renderer dessiné seul la reçoit par `setReferenceCamera` à chaque appel (elle peut changer d'une frame à l'autre).
- Aucun changement d'image. Tests : les classes ci-dessus.

### 2. L'essai : image de lumière, ambiante et occultation collées au monde
- **Test d'abord**, dans `FineSurfaceLightGLTest` : éclairage allumé, tramage éteint, caméra avancée d'un pixel de la fenêtre en x, puis en y : l'image est celle d'avant décalée d'un pixel, exactement. Il doit échouer sur le code actuel.
- Nouvelle classe sans GL (nom proposé `LightGrid`, package-private) : `d`, `m` et décalage de lecture depuis les matrices, `W`, `H`, `k`.
- Nouvelle caméra interne (nom proposé `LightImageCamera`) : vue de la caméra de l'éclairage, projection déplacée de `d` et élargie de `m`, sur le modèle d'`OcclusionCamera`. Partager leur partie commune plutôt que la recopier.
- `Lighting2D` : à `k` > 1, `render()` passe cette caméra au culling, à `OcclusionRect.viewOf` (avec la taille de l'image), à l'occultation, aux zones, aux lumières et aux accroches. À `k` = 1, la caméra de l'éclairage.
- Tailles : image `W + 2m` par `H + 2m`, image de l'ambiante pareille ; `followSurface()` et `cleared()` lisent la taille virtuelle. `frameStarted()` redessine si la taille ou `k` a changé depuis le dernier dessin.
- `utils/light2D.glsl` : uniform `mlLightOffset` (`ShaderUniforms.LIGHT_OFFSET`, envoyé par `ViewLight.send` avec `mlSurfaceScale`), tramage sans la marge.
- `IOcclusion2D` : `x`, `y` se comptent dans l'image de lumière (Javadoc). `drawOverlay` replace le rectangle dans la vue : `x − m − d.x`, `y − m − d.y`.
- Javadoc de `getImage()`, `imageWidth()`, `imageHeight()` : taille virtuelle, plus un pixel de chaque côté quand la surface est plus fine.
- **Critère** : le test passe avec une lumière à ombres, une zone d'ambiante, un mur et la découpe. **S'il ne peut pas passer : s'arrêter, dire pourquoi à l'utilisateur et lui proposer le repli** (décision 1).
- Autres tests, kit : `k` = 2 et 3 ; un pixel virtuel entier parcouru pas à pas (passage de l'arrondi compris, un niveau d'écart toléré à ce pas) ; zoom 2 et zoom 1,5 ; caméra tournée ; à l'arrêt identique à `VIRTUAL` (test existant, tailles attendues à corriger : `WIDTH + 2`) ; vue de debug de l'occultation décalée avec le monde ; frame du changement de finesse ; aucune fuite. Sans GL : `LightGridTest` (`k` = 1, 2, 3, 5, moitiés, `invertView`, caméra loin de l'origine, arrondi `OFF`, perspective) et la caméra (un point du monde tombe au pixel attendu, sur le modèle d'`OcclusionCameraTest`).

### 3. Lueur dans l'air en pixels virtuels
- À `k` > 1, `drawAir()` : s'il y a une lueur visible, la dessiner dans une image `RGBA16F` de la taille de l'image de lumière (créée à la demande, effacée à 0, libérée avec l'éclairage), par la même caméra, puis poser un rectangle additif sur la surface par la caméra d'écran. Aucune lueur visible : aucune cible liée.
- Nouveau programme (nom proposé `airLight2D`, `shaders.json` et `mightylib.batch`) : `texelFetch` au même pixel que `lightPixel()`, valeurs linéaires ajoutées telles quelles, comme aujourd'hui en `GAMMA` et en `LINEAR`. Alpha à 1 pour le mélange (`GL_SRC_ALPHA`) ; vérifier ce que `light2D` laisse dans l'image de brillance et faire pareil.
- Garder : l'ordre dans une vue triée (`KeepOrder` avant et après), la cible, le viewport et le scissor d'avant. Le scissor de la scène coupe le rectangle posé, pas l'image. Partager cette sauvegarde avec `render()`.
- Temps GPU de cette image : un second `GpuTimer`, lu par `lastAirGpuMillis()` et par `airGpuMs` dans les `data` de `light` (−1 à `k` = 1 : dessin direct, non mesuré).
- Tests, kit : à l'arrêt, même image que `VIRTUAL` à un niveau près, ombre de la lueur comprise ; vue avancée d'un pixel de la fenêtre = image décalée d'un pixel ; vue triée ; scissor ; aucune image créée sans lueur ni à `k` = 1 ; aucune fuite.

### 4. Mesures, démo et documents
- Coût GPU (`light`, `imageGpuMs` et `airGpuMs`), réglage éteint et allumé, à `k` = 2, 4 et 5, vue 480 × 270, plusieurs lumières à ombres, avec et sans lueur. Attendu : l'image de lumière reste proche du réglage éteint. Noter les chiffres et la carte dans `eclairage-2d.md`.
- Suite complète, `scenario.py`, `manual.py build`, une fois, sur le dernier commit.
- Documents ci-dessous.

## Démo
- Pas de nouvelle scène ni de nouvelle touche : `Lighting2D` se règle par les commandes `window scale integer` et `window surface window`. Sa vue de 1280 × 720 demande une fenêtre d'au moins 2560 × 1440 pour `k` = 2.
- `JavaPlatformer2D` et `PhysicsCrates2D` (touche H) montrent la finesse dans une `WindowView`, qui n'a pas d'éclairage : elles ne servent pas ici. Le jeu d'acceptation de `current.md`, en petite taille virtuelle, montrera la lumière à grand `k`.
- Manuel : l'exemple `ConeLightRoom` suit la nouvelle signature ; pas de nouvel exemple.

## Documents à mettre à jour à la fin
- `docs/architecture/eclairage-2d.md` : taille et marge de l'image, caméra de l'image, décalage de lecture, signatures, lueur dans l'air, coût mesuré ; retirer « juste à un pixel virtuel près ».
- `docs/architecture/contextes-fenetres.md` (« Finesse de la surface ») et `decoupe-2d.md` si elles citent la lumière.
- `docs/decisions.md` : compléter « Défilement au pixel de la fenêtre » et « Image à la taille virtuelle » (vue arrondie et décalage, caméra en paramètre, pourquoi pas la taille de la surface).
- `docs/limites.md`, « Éclairage 2D » : ajouter l'occultant mobile (demi-pixel virtuel, `[3]`) ; revoir « Taille de l'image de lumière » et « Lumière dans l'air en `GAMMA` ».
- `docs/debug-tools.md` : `airGpuMs`, taille de l'image. `docs/tests.md` : nouveaux tests.
- `docs/current.md` : supprimer le point « Lumière en pixels virtuels ». Garder pour « Traits » et « Effets plein écran » ce qui les concerne.
- Manuel anglais : `guides/lighting-2d.md` (caméra reçue, taille de l'image) et `guides/pixel-perfect-display.md` (la lumière garde ses gros pixels).
- `docs/notes-moteur.md` d'Historia, section de l'éclairage ou de l'affichage, « (moteur, branche `feature/light-virtual-pixels`) » : rien à changer dans son code (`drawAir()` garde son appel) ; une lumière ou un dessin libre écrit plus tard reçoit la caméra en paramètre ; l'ajout demande de réinstaller le moteur. Même note courte pour Dualz seulement s'il utilise l'éclairage.
- Boîtes `manques-moteur.md` d'Historia et de Dualz : vides le 2026-12-31, rien à en retirer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Traits en `SCREEN_PIXELS`, effets plein écran, jeu d'acceptation : points suivants de `current.md`.
- Éclairage dans une `WindowView`, image de lumière réduite ou filtrée : `limites.md`, déjà notés.
- Coût sur une petite carte graphique : mesuré avec le jeu d'acceptation.

## Questions restantes
Aucune. Seul l'échec de l'essai (étape 2) redonne une décision à l'utilisateur.

## Modèles recommandés
- **Discussion A, étapes 1 à 3** : Opus 5.6, effort `high` (repères et arrondis délicats, ordre des cibles GL, API publique).
- **Discussion A, étape 4** : Sonnet 5.6, effort `medium` (mesures et documents).
- **Discussion B** : Opus 5.6, effort `high` (relire les repères et l'état GL au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/lumiere-pixels-virtuels.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/light-virtual-pixels`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. Exception : le résultat du test de l'essai (étape 2) s'attend avant l'étape 3. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. Vérification manuelle prévue : scène `Lighting2D` dans une fenêtre d'au moins 2560 × 1440, commandes `window scale integer` puis `window surface window`, caméra déplacée lentement dans la zone `shadows` : les blocs de lumière et le bord des ombres ne glissent pas sur le décor ; G (lueur dans l'air) : même aspect qu'avec `window surface virtual`.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/light-virtual-pixels`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** : les quatre étapes, un commit chacune (`fc5a9b7c7` caméra en paramètre, `9acd9d735` image collée au monde, `a4811311a` lueur dans l'air, `a7959cf5a` mesures et documents). L'essai de l'étape 2 a réussi : une vue avancée d'un pixel de la fenêtre donne la même image décalée d'un pixel, exactement. Le repli (décision 1) n'a pas servi.

**Écarts au plan**
- **Lueur, tolérance de deux niveaux en `LINEAR`** au lieu d'un, sur 3 ou 4 pixels où deux lueurs se superposent : en dessin direct, la carte arrondit la surface sRGB à chaque lumière, l'image une seule fois. Une seule lueur est identique au pixel ; en `GAMMA`, un niveau au plus.
- **Lueur posée par `FullScreenPass`**, pas par un rectangle de la caméra d'écran ; son shader n'écrit rien là où rien n'éclaire (`discard`).
- **`utils/lightPixel.glsl`** en plus : la lecture au pixel de la lumière, commune à `light2D.glsl` et à `airLight2DF.glsl`. Un uniform `Vector2i` s'envoie maintenant par `ShaderValue` (`Shader.sendValue`).
- **Place ramenée au pixel de la surface** quand elle en est à moins de 1/64 de pixel virtuel (`LightGrid`) : les matrices en flottants donnaient un décalage inexact aux facteurs 3 et 5.
- **Mesures** faites par un banc hors du dépôt : l'écran branché (1920 × 1080) ne contient pas `k` = 4 ou 5, la taille a donc été donnée au moteur sans agrandir la fenêtre ; la surface a bien la taille voulue.

**Coût** (RTX 4080 Super, vue 480 × 270, 8 lumières à ombres) : image de lumière 0,075 ms à `k` = 2, 4 et 5, contre 0,074 réglage éteint ; `drawAir()` 0,046 à 0,053 ms, contre 0,031.

**Vérifié, sur `a7959cf5a`**
- `mvn -o -q test` : 8 277 tests, aucun échec, 34 ignorés ; références d'images inchangées.
- `python tools/manual.py build` : anglais et français construits.
- `scenario.py`, scène `Lighting2D` (zones `shadows` et `glow`), réglage éteint et allumé : aucune erreur ni avertissement, mais `k` = 1 sur cet écran. Relancé avec une taille virtuelle de 960 × 540 (modification locale de `Main`, annulée) : `k` = 2, image de 962 × 542, lueur mesurée, aucune erreur ; captures de la zone `shadows` éteint et allumé de même aspect, décor plus fin.

**À vérifier à la main** (le mouvement n'a été vu que par les tests)
- Scène `Lighting2D` dans une fenêtre d'au moins 2560 × 1440 (`window mode borderless`), `window scale integer` puis `window surface window` ; `?window` doit donner `surfaceScale` 2. Sur un écran de 1920 × 1080, `k` reste à 1 et rien ne se voit : ajouter `.setVirtualSize(960, 540)` dans `Main.createBaseConfig`, le temps de l'essai.
- `zone shadows`, caméra déplacée lentement : les blocs de lumière et le bord des ombres ne glissent pas sur le décor. L'ombre de la plateforme mobile peut avancer par pixels virtuels (`limites.md`).
- `zone glow`, G : même aspect qu'avec `window surface virtual`.
