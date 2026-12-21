# Plan — Éclairage 2D : démo et manuel (test d'acceptation)

**Statut : validé.** Dernier objectif du gros point « Éclairage 2D et ombres » (`docs/current.md`). Il prouve le système pour plusieurs jeux : chaque accroche publique exercée par la démo et par un exemple du manuel, coût mesuré à l'échelle d'un vrai jeu, deux pages du manuel.

Décisions prises :
- Échelle : une nouvelle zone `scale` de `Lighting2D`, générée par code ; `shadows` et `cutout` restent des zones de démonstration.
- Mesure : une ligne `scenario.py` reproductible ; le placement des lumières hors de la vue est corrigé dans cet objectif s'il pèse et que la correction est locale, sinon inscrit dans `limites.md`.
- Extension : une zone `custom` dans la démo et deux exemples testés du manuel.
- Manuel : deux pages anglaises, « 2D lighting and shadows » et « Cutout zones » ; pas de français.
- Organisation : toutes les zones de `Lighting2D` sortent dans `scenes/lighting/`, dans une étape à part sans changement de comportement.
- Javadoc : exemples neutres, et `PublicJavadocTest` refuse le nom du jeu dans les sources de la bibliothèque.
- Pas d'image de référence pour l'éclairage (ligne dans `limites.md`).
- Dessin seul de la découpe : un calque de premier plan qui s'efface autour de l'acteur, avec la bande tramée.

## Pour démarrer
- Lire : `docs/current.md` (l'objectif), `docs/architecture/eclairage-2d.md`, `docs/architecture/decoupe-2d.md`, `docs/architecture/demo.md`, `docs/manuel.md`, section « Éclairage 2D » de `docs/limites.md`, lignes de l'éclairage dans `docs/tests.md` (Grep `Lighting2D`, `Cutout`).
- Branche de sujet depuis `dev` : `feature/lighting-acceptance`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Scène** `demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/Lighting2D.java` (689 lignes), zones `points`, `receptions`, `glow`, `map`, `shadows`, `cutout`, `scripts`, déclarées dans `scenes/DemoScenes.java` (`.zone(nom, ligne)`) et placées par `DemoZones.place`. Seule `cutout` a sa classe : `scenes/lighting/CutoutRoom.java` (testée sans GL par `CutoutRoomTest`).
- **Zone `shadows`** : carte Tiled `shadowsRoom` de 120 × 45 tuiles, 55 torches à ombres (65 avec N), porte `Occluder2D` (O), plateforme à `Occluder2DComponent`, tuile changée (B). Coût déjà écrit dans `eclairage-2d.md` (« Coût mesuré » : 0,60 ms GPU et 0,12 ms CPU pour 55 torches, carte entière dans la vue) : rien sur des centaines de lumières ni sur les lumières hors de la vue.
- **Zone `cutout`** : collisions des deux côtés (`CutoutArcadeGrid` `OUTSIDE` pour le mur creux, `INSIDE` pour le pont), dessin des deux côtés (`SlicedTileMapRenderer.setCutout(tranche, côté)`), ombres du seul côté `OUTSIDE` (`CutoutOccluderGrid(hollow, OUTSIDE)`) : le pont n'occulte rien. Aucun usage du dessin seul.
- **Accroches jamais utilisées hors des tests de `mightylib`** (paquet `graphics/renderer/_2D/light`) :
  - `Light2D` (abstraite, dans `ExtensibleClasses`) : `bounds(x, y, out)`, `draw(lighting, batch, x, y, intensity)`, `linearColor(out)` ; une lumière d'un jeu crée et libère son matériau `EngineResources.LIGHT_2D`. Seul `Light2DTest` l'étend.
  - `IOcclusionDrawer.drawOcclusion(lighting, batch, camera)`, branché par `Lighting2D.addOcclusionDrawer` : aucun utilisateur, **aucun test**.
  - `ILightImageDrawer.drawLights(lighting, batch)`, branché par `Lighting2D.addImageDrawer`.
  - `PointLight2D.setTextureRegion` ; `Light2DComponent.setPattern(Animator)` n'est utilisé que par le déclarable Lua (`LightDeclaration`, torche `resources/scripts/demo/lighting/torch.lua`).
  - GLSL : `utils/shadow2D.glsl` (`shadow2D(fragment, light, depth)`) inclus par le seul `2D/light/light2DF.glsl` ; `utils/light2D.glsl` (`lit2D`) inclus par tous les shaders 2D du moteur, par aucun shader de la démo (`resources/shaders/`).
- **Mesures disponibles** : `stats` → `lights2D` (`imagesPerFrame`, `lightsPerFrame`, `drawnPerFrame`, `imageCpuMs`, `imageGpuMs`) ; commande `light` (`data.image.cpuMs`/`gpuMs`, `lights`, `drawnLights`, `shadowLights`, `occlusionRects`…), `light shadows on|off`. Une lumière allumée est placée à chaque dessin de l'image, même hors de la vue (`LightList`, culling par `LightCulling` après le placement).
- **Manuel** : aucune page sur l'éclairage ni la découpe. Exemples testés mais cités par aucune page : `manual/examples/src/main/java/io/github/mightycode/mightylibmanual/LitRoom.java`, `ShadowedRoom.java`, `HollowWall.java` (tests `LitRoomTest`, `ShadowedRoomTest`, `HollowWallTest`). Lumières depuis Lua : `TorchScripts` et quelques lignes de `en/guides/entity-scripts.md`. Navigation : `NAV` de `tools/manual.py` (section `guides/`) ; `extending/index.md` existe.
- **Javadoc à exemples du jeu** : `entities/Cutout2DComponent.java` (« the stone that opens hollow walls »), `entities/internal/CutoutDeclaration.java`, `registry/ScriptingSection.java` (`self:takeStone()`, `module("stone")`, `entityMethod(Player.class, "takeStone"…)`), `entities/IEntityMethod.java`, `entities/EntityMethod.java` (`Player:takeStone()`), `tweaks/TweakFile.java` (`historia:player.speed`).
- **Tests** : unitaires et GL de l'éclairage et de la découpe (`docs/tests.md`, lignes `Light2DTest`…`Lighting2DCutoutGLTest`) ; `Lighting2D` passe par le cas par défaut du test de fumée (chargée deux fois, sans fuite ni ERROR) ; `DemoScenesTest` vérifie zones et descriptions.
- **Ailleurs** : Godot documente des facteurs de coût (taille des lumières, distance des ombres), pas de plafond ; Unity URP 2D rend ses images de lumière à 0,5 × l'écran par défaut ; box2dlights garde les lumières éteintes hors de toute boucle par frame. Nos écarts (image pleine taille, pas de masques, occultants rectangles) sont dans `limites.md` et n'entrent pas dans ce plan.

## Décisions
- **`scale` générée par code** : la mesure ne dépend pas d'une carte dessinée à la main, et le nombre de lumières se règle. `scale` porte ombres et découpe ensemble : c'est elle qui répond à « zones `shadows` et `cutout` réunies ».
- **Cible de la mesure** : 500 lumières à ombres allumées sur une carte d'au moins 8 écrans, 40 à 60 dans la vue, des occultants qui changent, une zone de découpe (`CutoutOccluderGrid` + `CutoutArcadeGrid` + dessin). Seuil de correction du placement hors de la vue : plus de 0,1 ms CPU par frame attribuable aux lumières hors de la vue. Correction « locale » = dans `light/` et `light/internal`, sans changer l'API publique ni le contrat de l'ancre ; au-delà : s'arrêter et demander.
- **Accroche pénible ou impossible** : corrigée dans l'étape si le changement tient dans le paquet `light` (changement d'API permis, sans alias), sinon inscrite dans `limites.md` et signalée dans le bilan.
- **Lumière en cône, occultant tourné** : écrits par la démo et par les exemples du manuel, pas ajoutés au moteur (ils prouvent les accroches ; un `ConeLight2D` du moteur reste une suite « si un jeu le demande » dans `limites.md`).
- **« hollow wall » et « bridge »** restent dans la Javadoc de la découpe (`ECutoutSide`, `Material`, `cutout2D.glsl`…) : ils décrivent les deux côtés, pas un jeu.
- **Exemples neutres** : `Player:takeKey()`, module `key`, `mygame:player.speed`.
- **« Écrire sa lumière / son occultant »** : sections de la page « 2D lighting and shadows », avec un lien depuis `extending/index.md`.

## Étapes (un commit chacune)

### 1. Démo : les zones de `Lighting2D` dans `scenes/lighting/`
- Chaque zone (`points`, `receptions`, `glow`, `map`, `shadows`, `scripts`) devient une classe de `demo/.../scenes/lighting/` sur le modèle de `CutoutRoom` (création dans `launch`, mise à jour, libération dans `unload`) ; `Lighting2D` garde l'assemblage, la caméra (`DemoCamera.free`), l'aide (`DemoHelp`), les touches et le texte de mesure.
- Aucun changement de comportement, de touche ni de description. Vérification : `DemoScenesTest`, test de fumée de la démo, `scenario.py "scene Lighting2D" wait-loaded "?light" "leakcheck Lighting2D"`.
- Fusionnable seule.

### 2. Javadoc : exemples neutres et garde-fou
- Les six fichiers du contexte : exemples remplacés (voir Décisions).
- `PublicJavadocTest` (ou un test voisin de `mightylib`) : aucun fichier de `mightylib/src/main` (Java, GLSL, ressources texte) ne contient « historia », sans tenir compte de la casse. Ligne dans `docs/tests.md`.
- Fusionnable seule.

### 3. Découpe : ombres du côté `INSIDE` et dessin seul (zone `cutout`)
- Le pont reçoit `CutoutOccluderGrid(bridge, INSIDE)` : il arrête la lumière là où il existe ; une torche à ombres placée pour le montrer.
- Un calque de premier plan (tranche de la carte ou carte faite par code) devant l'acteur, `setCutout(OUTSIDE)`, sans grille de collision ni d'ombre ; `Cutout2D.setEdge` > 0 pour la bande tramée. Aide (F1) et ligne de zone mises à jour.
- Tests : `CutoutRoomTest` complété (le pont occulte les mêmes pixels qu'il bloque : `EOccluderCell`/boîtes de la grille d'ombre = boîtes de la grille de collision, pour les deux côtés) ; rien de neuf sans GL pour le dessin seul (couvert par `CutoutReadGLTest`).
- En jeu : `cutout show on`, `light show occlusion on`, vérifier que les trois images coïncident sur le mur creux et sur le pont.

### 4. Extension : zone `custom`
Classe `scenes/lighting/CustomLightsRoom` (nom libre), zone `custom` déclarée dans `DemoScenes`, avec :
- **`ConeLight`** de la démo : étend `Light2D`, direction et demi-angle, son shader de fragment dans `resources/shaders/` de la démo (inclut `utils/shadow2D.glsl` pour ses ombres, comme `light2DF.glsl`), son matériau `EngineResources.LIGHT_2D`, libéré avec la zone ; `bounds` = boîte du cône. Une touche la fait tourner.
- **Occultant tourné** : un `IOcclusionDrawer` qui dessine un rectangle tourné (qui tourne) dans l'image d'occultation, et le même rectangle dessiné dans le monde.
- **Dessin libre** : un `ILightImageDrawer` (par exemple une bande de lumière sous une fenêtre, forme additive).
- **Motif animé en Java** : `Light2DComponent.setPattern(Animator)` sur une entité Java, et une `PointLight2D` dont la région change à la main par `setTextureRegion`.
- **Shader de la démo éclairé** : un shader de fragment 2D de la démo (effet simple : ondulation, dégradé) qui inclut `utils/light2D.glsl` et `utils/cutout2D.glsl` et passe sa couleur par `lit2D`.
- Tests du moteur ajoutés si absents : `IOcclusionDrawer` (kit GL : un dessin de l'accroche arrête une lumière à ombres ; retiré, il ne l'arrête plus ; refus après `unload`). Ligne dans `docs/tests.md`.
- Noter chaque point pénible rencontré (matériau, état du lot, repères, libération) : corrigé ou inscrit dans `limites.md` (règle des Décisions).
- En jeu : `scenario.py "scene Lighting2D" wait-loaded` + touche de zone, `?light`, `light show occlusion on`, `leakcheck Lighting2D`.

### 5. Échelle : zone `scale` et mesure
- Classe `scenes/lighting/ScaleRoom` : carte générée par code (grille de salles sur au moins 8 écrans, tuiles opaques, déterministe), 500 torches à ombres (nombre réglable par un `tweak` ou une commande de la démo au niveau `DEV`, espace de noms de la démo), occultants mobiles (plateformes à `Occluder2DComponent`), tuiles qui changent à intervalle, une zone de découpe portée par un acteur (grilles de collision et d'ombre découpées, dessin coupé).
- Mesure par une ligne `scenario.py` écrite dans `docs/debug-tools.md` ou `eclairage-2d.md` (elle se relance) : `?stats` et `?light` pour quatre cas : toutes les lumières allumées / seules celles de la vue allumées (différence = coût du placement hors de la vue) ; ombres coupées ; zoom 2. CPU (`imageCpuMs`), GPU (`imageGpuMs`), `lightsPerFrame`, `drawnPerFrame`. Si `stats` ne sépare pas le placement du dessin, ajouter le temps de placement aux `data` de `light` et à `lights2D`.
- Si le seuil est dépassé (Décisions) : corriger dans `light/internal` en rendant le placement moins cher (sauter les lumières d'après leur dernière boîte connue n'est pas sûr : une lumière peut se téléporter dans la vue) ; test sans GL du comportement gardé (`Lighting2DCullTest`). Sinon, ou si la correction n'est pas locale : ligne dans `limites.md` avec les chiffres.
- Chiffres écrits dans `eclairage-2d.md` (« Coût mesuré », machine et taille de vue), au présent.

### 6. Manuel : exemples et pages
- Exemples testés dans `manual/examples` : `ConeLightRoom` (une lumière écrite par le jeu, avec ombres) et `RotatedOccluderRoom` (un `IOcclusionDrawer`), courts, chacun avec son test sur le modèle de `ShadowedRoomTest` ; ressources GLSL dans les ressources du module.
- `manual/docs/en/guides/lighting-2d.md` « 2D lighting and shadows » : activer l'éclairage, ambiante, lumières ponctuelles, réception par dessin et émissif, lumière dans l'air, lumières d'une carte Tiled, ombres (grilles, occultants, profondeur), « Lights from Lua scripts » (`TorchScripts`, renvoi à `entity-scripts.md`), « Write your own light », « Write your own occluder », shader d'un jeu éclairé (`lit2D`), commande `light`. Exemples cités : `LitRoom`, `ShadowedRoom`, `ConeLightRoom`, `RotatedOccluderRoom`.
- `manual/docs/en/guides/cutout-zones.md` « Cutout zones » : zones et formes, côté gardé, dessin (tuiles, renderer, bande tramée, dessin seul), collisions, ombres, les trois ensemble (`HollowWall`), composant d'entité et déclarable Lua, commande `cutout`. Lien croisé avec `arcade-physics.md` (« When the grid changes under a body »).
- `NAV` de `tools/manual.py`, `guides/index.md`, `extending/index.md` (lien vers les deux sections « Write your own… »), `reference/demo-scenes.md` s'il liste les zones. Règles de `docs/manuel.md` (gabarit, ton, exemples liés).
- Vérification : `python tools/manual.py build`, `python -m unittest discover -s tools/tests`.

### 7. Docs, suite complète, bilan
- Documents ci-dessous ; suite complète `mvn -o -q test`, `scenario.py` (zones `cutout`, `custom`, `scale`, `leakcheck Lighting2D`), `manual.py build`, `python tools/coverage.py` (plancher relevé si des tests ont été ajoutés).

## Démo
Scène `Lighting2D` (groupe « 2D lighting ») : zones `custom` et `scale` ajoutées, `cutout` complétée ; description de la scène relue (deux phrases, 250 caractères), lignes de zone de 100 caractères au plus, touches dans `DemoHelp` seulement. Pas de nouvelle scène. Exemples du manuel : `ConeLightRoom`, `RotatedOccluderRoom`.

## Documents à mettre à jour à la fin
- `docs/architecture/eclairage-2d.md` : « Coût mesuré » à l'échelle, ligne « Démo » (zones, classes de `scenes/lighting/`), exemples du manuel, tests ; toute accroche changée.
- `docs/architecture/decoupe-2d.md` : ligne « Démo » (pont occultant, dessin seul).
- `docs/architecture/demo.md` : zones de `Lighting2D`, organisation en classes de zone.
- `docs/debug-tools.md` : ligne de mesure `scenario.py`, nouvelles données de `light`/`stats` s'il y en a, commande ou tweak de la démo.
- `docs/limites.md` (section Éclairage 2D) : ce que les accroches laissent, placement hors de la vue si non corrigé, « image de référence de l'éclairage : absente, si une régression visuelle passe les tests GL », « `ConeLight2D` du moteur si un jeu le demande » ; lignes devenues fausses retirées.
- `docs/tests.md` : tests ajoutés (garde-fou du nom du jeu, `IOcclusionDrawer`, `CutoutRoomTest`, exemples du manuel).
- `docs/current.md` : l'objectif supprimé → le fichier ne garde que son en-tête et ses paragraphes fixes (le point suivant de `later.md` se discute dans une autre planification).
- `docs/later.md` : rien, sauf renvoi devenu faux vers ce point.
- Dépôt du jeu, `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md`, section de l'éclairage : « (moteur, branche `feature/lighting-acceptance`) » : brancher Historia sur l'éclairage et la découpe du moteur, pages du manuel à lire, exemples renommés de la Javadoc sans effet sur le jeu ; après `python tools/install.py`.
- Supprimer ce plan (fait par `/pr-ml`).

## Hors périmètre
- Français du manuel : point « Manuel » de `later.md`.
- Image réduite, masques lumière/occultant, occultants polygonaux du moteur, HDR : `limites.md`, inchangés.
- Image de référence de l'éclairage : `limites.md`.
- Branchement d'Historia : dans le dépôt du jeu (note ci-dessus).
- Bug relevé du culling d'une caméra tournée loin de l'origine (`limites.md`) : non pris, sauf s'il fausse la mesure (alors s'arrêter et demander).

## Questions restantes
- Nombre de lumières de `scale` : **un `tweak`** de la démo (réponse de l'utilisateur).

## Modèles recommandés
- Étapes 1 à 3 (refactor mécanique, Javadoc, découpe) : Opus 5.5, effort `medium` (déplacements de code et compléments guidés par l'existant).
- Étapes 4 et 5 (accroches du moteur exercées pour la première fois, mesure et correction éventuelle du placement) : Fable 5.2, effort `high` (jugement sur l'API, GLSL, logique de l'image de lumière).
- Étapes 6 et 7 (manuel anglais, docs) : Opus 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Fable 5.2, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/eclairage-2d-acceptation.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/lighting-acceptance`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Lighting2D` : zone `cutout` (pont qui fait de l'ombre, premier plan qui s'efface avec sa bande tramée), zone `custom` (cône qui tourne et ses ombres, occultant tourné, dessin libre, motif animé, shader éclairé), zone `scale` (fluidité en traversant la carte, chiffres affichés) ; pages du manuel relues dans le site construit). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/lighting-acceptance`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait (un commit par étape)
1. Zones de `Lighting2D` dans `scenes/lighting/` (`PointsZone`, `ReceptionsZone`, `GlowZone`, `MapLightsZone`, `ShadowsZone`, `CutoutZone`, `ScriptsZone`, aides `ZoneShapes`, `Torches`, `MovingPlatform`) ; la scène garde assemblage, caméra, aide, touches et texte de mesure.
2. Javadoc neutre (`Player:takeKey()`, module `key`, `mygame:`) ; `PublicJavadocTest` refuse « historia » (casse ignorée) dans tout fichier texte de `mightylib/src/main`.
3. Zone `cutout` : `CutoutRoom.shadowGrids()` (mur creux `OUTSIDE` et pont `INSIDE`, mêmes bases et côtés que les collisions), torche sous le pont ; calque `Foreground` de `cutoutRoom.tmj` dessiné seul après les entités en `OUTSIDE`, bande tramée de 2 px au départ. `CutoutRoomTest` compare pixel par pixel ombres et collisions des deux côtés.
4. Zone `custom` : `ConeLight` (shader `coneLight2DF.glsl`, format `LIGHT` enregistré par `DemoPlugin`), `RotatedOccluder` (`IOcclusionDrawer`), `WindowShaft` (`ILightImageDrawer`), brasero Java à `setPattern`, `PointLight2D` à région changée à la main, rectangle au shader `litWaves2D` (`lit2D` + `cutout2D`). Moteur : `Lighting2D.shadowOf` public, `Lighting2D.bindOcclusion(Material)` ajouté (`PointLight2D` y passe). Tests GL : dessin d'occultation qui arrête la lumière puis retiré ; lumière écrite comme un jeu ombrée.
5. Zone `scale` : `ScaleRoom` (sans GL, `ScaleRoomTest`), `ScaleZone` (500 torches, tweaks `demo:lighting.scale_torches` et `demo:lighting.scale_view_only`, plateformes occultantes, portes, acteur qui traverse les murs creux). Temps de placement séparé : `Lighting2D.lastPlaceMillis`, `light` → `image.placeMs`, `stats` → `lights2D.placeCpuMs` (signature de `EngineStats.countLightImage` changée). Mesure dans `eclairage-2d.md`, ligne `scenario.py` dans `debug-tools.md`.
6. Manuel : `guides/lighting-2d.md`, `guides/cutout-zones.md`, exemples testés `ConeLightRoom` (shader et format apportés par son plugin) et `RotatedOccluderRoom` ; navigation, `guides/index.md`, `extending/index.md`, voir-aussi de `arcade-physics.md` et `entity-scripts.md`.
7. Docs (`eclairage-2d.md`, `decoupe-2d.md`, `demo.md`, `debug-tools.md`, `limites.md`, `tests.md`, `current.md` vidé) ; notes d'Historia (commit local `5be551e` dans son dépôt, non poussé).

### Écarts au plan et raisons
- Zone `custom` nommée `CustomLightsZone` (pas `CustomLightsRoom`) et `ScaleZone` + `ScaleRoom` : même découpage que `CutoutZone` (dessin) / `CutoutRoom` (logique sans GL, testée).
- Accroches pénibles corrigées dans le paquet `light` : `shadowOf` était réservé au paquet, et l'image d'occultation d'un matériau de jeu demandait de recopier l'uniforme et le suivi de sa texture → `bindOcclusion`. Restent dans `limites.md` : pas d'attribut libre par lumière dans `LIGHT` (demi-angle du cône = valeur du matériau, un état par cône), couleur 8 bits par sommet d'un dessin libre, `ConeLight2D` du moteur absente, image de référence de l'éclairage absente.
- Une lumière d'un jeu à son propre shader doit enregistrer le format de son programme de lot (`registry.shaders().batchFormat`) : documenté dans la page du manuel, pas changé.
- Placement hors de la vue : 500 torches hors de la vue ≈ 0,01 ms CPU, sous le seuil de 0,1 ms → non corrigé, ligne dans `limites.md` avec les chiffres.
- La commande `zone scale` cadrait toute la carte (6400 px de large) : image d'occultation rognée à 4096 px avec WARNING ; la zone est cadrée sur ses quatre premiers écrans.
- Description de la scène relue : « stopped by the occluders », « a game writes its own lights » ajoutés (219 caractères).

### Vérifié
- Suite complète `mvn -o -q test` : verte (GL compris). Tests ciblés à chaque étape (`DemoScenesTest`, test de fumée, `CutoutRoomTest`, `ScaleRoomTest`, `PublicJavadocTest`, `ApiStatusTest`, `Lighting2D*GLTest`, exemples du manuel).
- `python tools/manual.py build` : les deux langues, construction stricte sans erreur ; `python -m unittest discover -s tools/tests` : 184 tests OK.
- En jeu (`scenario.py`) : zones `custom` (4 lumières dessinées, 2 à ombres ; capture : cône ombré par la barre et le pilier, rayon de fenêtre, rectangle au shader de la démo éclairé, brasero, lumière à planche), `cutout` (bande de 2 px, zone portée), `scale` (234 lumières à ombres dessinées en vue large) ; `leakcheck Lighting2D` : aucune fuite ; aucun ERROR ni WARNING.
- `python tools/coverage.py` : 90,8 % des lignes, 80 % des branches ; plancher de 90 inchangé (91 non atteint).
- Mesure de l'étape 5 : la ligne de `debug-tools.md` (quatre cas), chiffres dans `eclairage-2d.md`.

### À vérifier à la main (scène `Lighting2D`, Page Down jusqu'à la zone)
- `cutout` : marcher (H, J, U) sur le pont : la torche du trou projette l'ombre du pont seulement dans le cercle ; passer derrière le bloc de premier plan à gauche : il s'efface dans le cercle avec sa bande tramée (Y change la bande) ; `cutout show on` et `light show occlusion on` : les trois images coïncident sur le mur creux et sur le pont.
- `custom` : V tenu fait tourner le cône, ses ombres suivent ; la barre tourne seule et son ombre coïncide avec son dessin ; le rayon sous la fenêtre ; la flamme du brasero vacille (motif animé), la lumière bleue change d'image ; les ondulations du rectangle sont éclairées par le brasero.
- `scale` : traverser la carte (caméra libre) sans à-coup ; le texte du haut donne le temps de l'image et du placement ; l'acteur du bas traverse les murs creux ; `tweak set demo:lighting.scale_torches 1500` puis `tweak set demo:lighting.scale_view_only true`.
- Manuel : relire « 2D lighting and shadows » et « Cutout zones » dans le site construit (`python tools/manual.py serve`).
