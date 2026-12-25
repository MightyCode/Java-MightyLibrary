# Plan — Fond défilant

**Statut : validé.** Objectif « Fond défilant » de `docs/current.md` (gros point « Briques de jeu demandées par Dualz »).

Décisions prises :
- Répétition **par la géométrie** (un quad par copie, coupé à la zone), plus un réglage `"wrap"` de `textures.json` à part de la qualité.
- **Deux pièces publiques** : un renderer de zone remplie d'une image répétée, et un défilement séparé qui lui donne son décalage.
- Le défilement **pilote aussi un `ParticleFrame2D`** ; la limite de précision de ce repère reste dans `limites.md`.
- Le défilement automatique des **calques d'image de Tiled** reste dans `limites.md` ; leur renderer partage le code des copies.

## Pour démarrer
- Lire : `docs/current.md` (objectif « Fond défilant »), `docs/architecture/rendu-formes-2d.md`, `rendu-lot-2d.md`, `cartes.md` (lignes des calques d'image), `particules-2d.md` (ligne « Repères »), `temps.md` (horloges, `ticksMoved`, temps de la frame), `camera-2d.md` (arrondi au pixel, `EPixelSnap`) ; `docs/bonnes-pratiques.md` points 7, 14 et 16 ; `demo/CLAUDE.md` avant la démo ; `docs/manuel.md` avant le manuel.
- Branche de sujet depuis `dev` : `feature/scrolling-background`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- `graphics/game/ImageLayerRenderer.java` (package-private, `MeshRenderer`) : un quad par copie d'une image dans la vue (`Copies`, `findCopies`, `limitCopies` à `MAX_COPIES` = 65 536 avec WARNING), passe par le lot 2D (`submitToBatch`) ou dessine son propre mesh (`buildMesh`). Le modèle est déplacé à la première copie dessinée (coordonnées petites). Lié à une `TileMap` et à un `ImageLayer`, couvre toute la vue sans la couper, image entière seulement (pas de région). Placé par `SlicePlacement` (parallaxe, arrondi de la place à l'écran).
- `graphics/surface/TextureParameters.java` : trois jeux de paramètres ; seul `pixelart` met `GL_REPEAT`, `realistic` et `linear` bornent. `resources/texture/TextureDataLoader.java` (`create`) lit `qualityType`, `colorSpace`, `pixelsPerUnit` de `textures.json` vers `TextureData` ; `Texture` applique `TextureParameters.applyParameters`.
- `graphics/renderer/_2D/shape/Shape2DRenderer.java` : `setTexturePosition` (sans limite, au-delà de 0..1 : ne répète que si la texture est en `GL_REPEAT`, jamais une région d'atlas) et `setTextureRegion`.
- `graphics/particles/ParticleFrame2D.java` : repère que le jeu déplace (`setPosition`, `teleport`), les réserves gardent le décalage précédent et le courant pour l'interpolation. Exemple du manuel : `manual/examples/.../MarksOnTheGround.java` (repère déplacé à la main).
- Temps : `IClock`, `GameTime.ticksMoved(horloge)`, `fixedDeltaTime()`, `tickFraction()` ; modèle d'un composant qui lit une horloge réglable : `scenes/camera/cameraComponents/FollowCamera2DComponent.java` (`setClock`, travail par `fixedDeltaTime() × ticksMoved`). `IUpdatable` (`main/utils`), `WindowView.addUpdatable`.
- Arrondi au pixel : `scenes/camera/EPixelSnap.java`, `Camera2D`.
- Tests existants : `graphics/game/ImageCopiesTest` (calcul des copies), `resources/texture/TextureDataLoaderTest`, `graphics/particles/Particles2DTest` (repères).
- Démo : `Duel2D` n'a pas de sol (rectangle de couleur) ; le sol qui défile sous les tanks appartient à l'objectif « Test d'acceptation », pas à ce plan.
- Ailleurs : Godot 4 répète par copies (`Parallax2D.repeat_size`, `autoscroll`) et règle la répétition par nœud ; Phaser `TileSprite` (zone, `tilePosition`, frame d'atlas acceptée) ; libGDX et Defold documentent l'écueil de la répétition par la texture pour une région d'atlas. Les mots « tile » et « tiled » désignent déjà les tuiles et Tiled dans le moteur : ne pas les employer ici.

## Décisions
- **Renderer `RepeatedImageRenderer`** (`graphics/renderer/_2D/shape`, `public final`, `MeshRenderer`) : une zone rectangulaire (position, taille en unités ou en pixels comme `RectangleRenderer`) remplie d'une texture ou d'une région de texture répétée, avec un décalage en pixels de l'image (`setOffset(x, y)`). Les copies des bords sont coupées à la zone (positions et coordonnées de texture ajustées, quads alignés aux axes). Taille d'une copie = taille de l'image (ou de la région) en pixels de l'image, par les pixels par unité de la texture, multipliée par une échelle réglable. Passe par le lot 2D comme `ImageLayerRenderer`, garde sa limite de copies et son WARNING.
- **Code des copies partagé** : le calcul et l'écriture des quads sortent d'`ImageLayerRenderer` vers une classe d'un package `internal`, utilisée par les deux renderers ; `ImageLayerRenderer` garde son placement (`SlicePlacement`, vue entière) et son comportement actuel, à l'identique.
- **Défilement `Scroll2D`** (`public final`, `IUpdatable`, sans GL) : vitesse en unités par seconde (`setSpeed(x, y)`), horloge du jeu de son moteur par défaut, `setClock(IClock)`. Avance au tick par le même pas que `FollowCamera2DComponent` (`fixedDeltaTime() × ticksMoved(horloge)`), cumule en `double`, garde le décalage précédent et le courant. Lecture interpolée pendant une frame (`tickFraction()`), état du tick sinon. `setOffset` saute sans interpolation.
  - Pourquoi séparé : le même défilement sert au fond, au repère des marques et à ce que le jeu y accroche ; le renderer reste utile sans défilement.
- **Lien fond ↔ défilement** : `RepeatedImageRenderer.setScroll(Scroll2D)` : à chaque dessin, décalage lu du défilement, converti en pixels de l'image, pris modulo la taille d'une copie (exact après des heures). `null` = décalage fixe de `setOffset`.
- **Arrondi au pixel** : le décalage dessiné suit `EPixelSnap` (`AUTO` = comme la caméra du renderer), arrondi au pixel de l'image, après l'interpolation.
- **Lien repère ↔ défilement** : `Scroll2D.drive(ParticleFrame2D)` (plusieurs repères possibles, `release(repère)` pour l'arrêter) : à chaque tick, `setPosition` du repère au décalage courant ; un saut (`setOffset`) = `teleport`. Même sens que le fond : une marque posée reste sur le même pixel du sol. Le repère garde le décalage complet en `float` (pas de modulo : les marques sauteraient) : sa limite de précision reste dans `limites.md`.
- **Réglage `"wrap"` de `textures.json`** : facultatif, `"repeat"` ou `"clamp"` ; absent = celui de la qualité (fichiers existants inchangés). Porté par `TextureData` (réglable en code par la même API, enum `ETextureWrap`), appliqué après les paramètres de qualité, y compris au rechargement à chaud. Valeur inconnue : `Logger.Warn` et valeur de la qualité.
  - Pourquoi en plus de la géométrie : sépare la répétition de la qualité (cible de `current.md`), et évite le liseré entre copies d'une texture en filtre linéaire pour qui passe par `setTexturePosition`.
- **Statut `@API`, Javadoc, `final`** : règles des points 7 et 16 de `docs/bonnes-pratiques.md` ; aucun type interne exposé.

## Étapes
Une par commit, dans l'ordre. Aucune n'est à fusionner seule.

1. **Réglage `wrap`** — `ETextureWrap` (`graphics/surface`), `TextureData`, `TextureDataLoader.create`, `Texture` (application après `applyParameters`), `TextureParameters` (Javadoc). Tests : `TextureDataLoaderTest` (lu, absent, inconnu avec WARNING). Vérification GL : un test `gl` existant des textures si l'un s'y prête, sinon à la démo (étape 5).
2. **Code des copies partagé** — extraction depuis `ImageLayerRenderer` (calcul des copies visibles, limite, écriture des quads au lot et au mesh), avec la coupe à une zone et la région de texture en plus. Tests : `ImageCopiesTest` étendu (copies d'une zone avec décalage, copie du bord coupée : position et coordonnées de texture, région d'atlas, décalage négatif et supérieur à la taille). Relancer les tests des cartes (`-Dtest=ImageCopiesTest` et ceux de `graphics/game`) : aucun changement pour les calques d'image.
3. **`RepeatedImageRenderer`** — la classe publique, son statut `@API`. Tests sans GL sur la logique (taille d'une copie selon les pixels par unité et l'échelle, modulo, arrondi selon `EPixelSnap`) ; ligne de `docs/tests.md`.
4. **`Scroll2D`** — avance, interpolation, saut, horloge réglable, `drive`/`release`, `setScroll` du renderer. Tests (kit de test, temps manuel) : avance à la vitesse donnée, rien en pause ni en gel, ralenti, horloge fille, lecture interpolée pendant une frame, saut sans interpolation, décalage exact après dix heures simulées (modulo), repère piloté au même décalage et `teleport` au saut ; `Particles2DTest` : une marque posée suit le sol d'un `Scroll2D`.
5. **Démo** — zone `scrolling` de `Sprites2D` (`scenes/sprites/ScrollingZone`) : un sol pixel art qui défile dans une zone plus petite que l'écran (coupe visible), une région d'atlas répétée, une texture `linear` avec `"wrap": "repeat"` décalée par `setTexturePosition`, des marques de particules posées sur le sol ; touches selon `demo/CLAUDE.md`, aide `DemoHelp`. Ressources : réutiliser celles de la démo ; toute image nouvelle dans `licence.md`. `leakcheck Sprites2D`.
6. **Manuel** — exemple `ScrollingGround` dans `manual/examples` avec son test ; `MarksOnTheGround` réécrit avec `Scroll2D.drive` ; page ou section du manuel anglais (et sa traduction selon `docs/manuel.md`) ; `"wrap"` dans la page des textures.
7. **Docs et boîtes des jeux** — liste ci-dessous. Puis suite complète, `scenario.py` et `manual.py build`, une fois (règle de `CLAUDE.md`).

## Démo
Zone `scrolling` de `Sprites2D` (groupe `RENDERING_2D`), pas de scène nouvelle. Exemple du manuel : `ScrollingGround`. Le sol de `Duel2D` vient avec l'objectif « Test d'acceptation ».

## Documents à mettre à jour à la fin
- `docs/architecture/rendu-formes-2d.md` : `RepeatedImageRenderer`, `Scroll2D` (au présent) ; `ressources-gpu.md` ou le fichier des textures : `wrap` ; `cartes.md` : code des copies partagé ; `particules-2d.md` : repère piloté par un défilement ; `demo.md` : zone `scrolling` ; `api-publique.md` si la liste des types y figure.
- `docs/decisions.md` : répétition par la géométrie et `wrap` à part de la qualité ; défilement séparé du renderer.
- `docs/limites.md` : « Cartes » (défilement automatique des calques d'image : reste, avec la piste « propriété du calque lue vers un `Scroll2D` ») ; « Particules 2D » (précision du repère : reste, cible = recaler les particules) ; nouvelles limites : liseré possible entre copies en filtre linéaire sans `wrap`, zone non tournée si c'est le cas, pas d'accès depuis Lua.
- `docs/tests.md` : lignes des tests ajoutés ; plancher de `tools/coverage_floor.json` si la couverture monte.
- `docs/current.md` : objectif « Fond défilant » supprimé ; mention du sol dans « Test d'acceptation » gardée.
- `docs/later.md` : retirer la ligne « Options de lancement (Dualz) » (demande retirée par Dualz).
- `C:\Autres\Projet\Dualz\docs\manques-moteur.md` : supprimer la ligne « Options de lancement : demande retirée ».
- `C:\Autres\Projet\Dualz\docs\notes-moteur.md` : section « Fond défilant », marquée « (moteur, branche `feature/scrolling-background`) » : remplacer `setTexturePosition` décalé à la main par `RepeatedImageRenderer` + `Scroll2D`, piloter le repère des marques par `drive`, la vitesse et son démarrage progressif restent au jeu ; l'ajout demande de réinstaller le moteur (le jeu le fait).
- `licence.md` si une ressource est ajoutée.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Défilement automatique des calques d'image de Tiled (`limites.md`, « Cartes »).
- Recalage des particules d'un repère pour la précision après des heures (`limites.md`, « Particules 2D »).
- Accès depuis Lua, zone tournée, parallaxe de plusieurs fonds hors carte (`limites.md`).
- Sol de `Duel2D` et rejeu à graine fixe (objectifs « Test d'acceptation » et « Hasard à graine » de `current.md`).

## Questions restantes
- Aucune. Si l'extraction de l'étape 2 change le rendu des calques d'image (références d'images), s'arrêter et demander.

## Modèles recommandés
- Discussion A, étapes 1 à 4 (API publique durable, géométrie coupée, interpolation) : Opus 5.6, effort `high`.
- Discussion A, étapes 5 à 7 (démo, manuel, docs) : Sonnet 5.6, effort `medium`.
- Discussion B (`/pr-ml`) : Opus 5.6, effort `medium` (diff moyen à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/fond-defilant.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/scrolling-background`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Sprites2D`, zone `scrolling` : sol qui défile sans à-coup ni couture, coupe nette aux bords de la zone, région d'atlas répétée sans ses voisines, marques qui restent sur le sol, pause de l'horloge ; une carte de Tiled à calque d'image répété, inchangée). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/scrolling-background`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Étapes 1 à 7 faites, un commit chacune.
- **Écarts et précisions** :
  - `RepeatedImageRenderer` : le code des copies est `graphics/renderer/_2D/shape/internal/ImageCopies`, en espace local 1 × 1 mis à l'échelle de la taille ; la zone **se tourne** donc avec ses copies (`setRotationZ`) : pas de limite « zone non tournée » à écrire dans `limites.md`. Seules les copies dans la vue sont dessinées. En plus du plan : référence (`setReferenceDirection`), teinte et flash, comme `RectangleRenderer`.
  - `TileVisibility.LocalBox` est passé dans `BatchGeometry2D.LocalBox` (lu aussi par `ImageCopies`).
  - Sens du décalage : positif = l'image va à droite et en bas, le même pour `setOffset` (pixels de l'image), `Scroll2D` (unités) et le repère des particules.
  - `Scroll2D` avance dans `update()` : l'ajouter à la scène avant ce qui le lit dans son propre `update` (particules, monde d'entités), sinon le repère a un tick de retard sur le fond ; à dire dans le manuel. `drive` et `release` sont `EXPERIMENTAL`, comme les particules. `drive` pose aussitôt le repère au décalage courant (`teleport`).
  - Démo : l'eau reprend `water1.jpg` sous une seconde entrée (`waterRepeated`, lot `scrolling.batch`), sans nouvelle image. Manuel : page à part (`guides/scrolling-backgrounds.md`, où `"wrap"` est décrit : il n'y a pas de page des textures) ; deux petites images générées pour l'exemple (`licence.md`) ; anglais seulement, la traduction vient en lot avant une version (`docs/manuel.md`).
- **Vérifié** (tests du système touché, à chaque étape) : `TextureDataLoaderTest`, `TextureWrapGLTest` (paramètres lus sur la carte, rechargement à chaud), `ImageCopiesTest`, tests GL des cartes inchangés (`TileMapSlicesGLTest`, `TileMapAttributesGLTest`, `TileMapBatchGLTest`), `RepeatedImageRendererTest`, `RepeatedImageGLTest` (chaque pixel, chaque mode du lot), `Scroll2DTest`, `Particles2DTest`, tests de garde de l'API.
- **Vérifié à la fin** :
  - Suite complète (`mvn -o -q test`) sur `4ba0230a` : 5 579 tests, aucun échec, 24 ignorés ; seuls des documents changent après.
  - `manual.py build` (anglais et français) sur le contenu de `4ba0230a`, tests de `tools/` (223).
  - `scenario.py` sur `0b92216c` : `Sprites2D` zone `scrolling` et `JavaPlatformer2D` (salle à calque d'image) sans erreur ni avertissement, `leakcheck Sprites2D` sans fuite ; le ciel de `JavaPlatformer2D` (calque d'image répété, seconde fenêtre) regardé à l'arrêt : copies jointes ; une capture de la zone regardée : copies jointes, coupe nette, région sans ses voisines, traces sur le sol.
- **Boîtes de Dualz** : note « Fond défilant » ajoutée et ligne « Options de lancement » retirée, non commitées dans le dépôt de Dualz.
- **À vérifier à la main** : `Sprites2D`, zone `scrolling` (Page Down) : le sol défile sans à-coup ni couture, il est coupé net aux bords, la pierre tournée ne montre pas les tuiles voisines, l'eau n'a pas de couture, les traces restent sur le même point du sol, P arrête tout puis relance ; `JavaPlatformer2D` : le ciel répété suit la caméra sans à-coup, comme avant.
