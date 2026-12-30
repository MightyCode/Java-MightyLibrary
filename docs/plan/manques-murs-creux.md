# Plan : les trois manques des murs creux d'Historia

**Statut : validé (2026-12-30).** Historia attend les trois : son plan `docs/plan/murs-creux.md` ne commence pas avant leur fusion dans le `dev` du moteur.

1. **Zone de lumière ambiante** : un rectangle du monde où l'ambiante de l'éclairage 2D est remplacée par une autre, les lumières s'y ajoutant comme ailleurs.
2. **Planche derrière un mur découpé** : une planche traversable porte dans la partie percée d'une case pleine d'une autre couche.
3. **Zone de découpe d'un objet porté** : la zone suit le porteur, sans retard.

## Pour démarrer
- Branche : `feature/hollow-wall-gaps`, depuis `dev`. D'autres discussions travaillent dans ce dépôt (worktrees `replays` et `save-summary`) : vérifier la branche courante avant chaque commit.
- Lire : `docs/architecture/eclairage-2d.md` (premier, deuxième et « Réception par dessin »), `decoupe-2d.md`, « Grille » et « Grilles découpées » de `physique-arcade.md`, « Zone de découpe portée » et « Occultant porté » d'`entites.md`, « Occultant d'un script » de `scripts-entites.md`, points 7, 14 et 16 de `docs/bonnes-pratiques.md`, `demo/CLAUDE.md` avant l'étape 5, `docs/manuel.md` avant l'étape 6.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.
- Ne jamais lancer `tools/install.py` pour le jeu.

## Contexte : ce qui existe
Chemins depuis `mightylib/src/main/java/io/github/mightycode/mightylib/`.

- **Ambiante** : `graphics/renderer/_2D/light/Lighting2D.java`. `render()` place les lumières, dessine l'occultation, lie l'image (`RGBA16F`), l'efface à `ambientClear` (linéaire), dessine les lumières en `ADDITIVE`, puis les `ILightImageDrawer`. Un dessin `FULL` lit l'image ; un dessin `AMBIENT` lit l'uniform `mlLightAmbient`, unique pour la vue. `IViewLight.send(program)` (appelé par `MaterialBatchPart.applyWith` et `Renderer.sendLight`) ne connaît pas le mode du dessin.
- **Pourquoi pas une accroche du jeu** : `ILightImageDrawer` passe après les lumières ; `DrawBatch2D.quad` a des couleurs de 8 bits, trop peu pour une ambiante sombre en linéaire (0,05 en sRGB ≈ 0,004). Le format `BatchFormats.LIGHT` porte une couleur en flottants, mais ni alpha ni largeur de fondu : la zone a son programme (étape 3).
- **Modèles à copier** : `Occluder2D`, `OccluderList`, `Occluder2DComponent`, `MapOccluderFactory` (rectangle tourné comme dans l'éditeur, `MapObjectPoints.anchor`), `entities/internal/OccluderDeclaration`, `EntityWorld.setLighting2D`/`addOccluder` ; `MapLightFactory` pour la lecture des propriétés et ses WARNING.
- **Planche** : `physics/arcade/StackedArcadeGrid.java`. `IArcadeGrid` donne un seul genre par case (`cell`), le même pour toutes ses boîtes ; une case `SOLID` à boîtes d'une couche cache donc le `ONE_WAY` d'une autre (limite écrite dans `limites.md`, « Physique arcade », « Zones de découpe »). Lecteurs des boîtes : `ArcadeSolver` (`gridBlocks`, `entersCell`, `oneWayCellUnder`), `ArcadeWorld2D` (`fits` et ses proches par `boxOverlaps`, `debugDrawCells`), `graphics/particles/Particles2D.blocks`, `light/OccluderGrids`, `CutoutArcadeGrid.read`.
- **Zone portée** : `entities/Cutout2DComponent.place()` lit `body.pixelX()`/`pixelY()` dès qu'un corps existe, même sorti du monde de physique (`ArcadeWorld2D.remove`, `ArcadeBodyComponent.setSolid(false)`) : la zone reste où l'objet a été ramassé. Deux défauts voisins :
  - `EntityWorld.updateEntity` appelle les composants d'une entité, puis `placeCarried()` : si le porteur est après l'objet dans la liste, la zone est placée avant que le porteur ait bougé, un pas de retard. Une entité inactive (hors de la zone active) dont le corps ou le porteur bouge n'est pas suivie du tout. Les particules ont le même besoin et sont replacées après la boucle des entités (`particleComponents`, `follow`).
  - un corps décalé de son entité (`ArcadeBodyComponent.setOffset`) : prendre la seule position de l'entité ferait sauter la zone au ramassage.
- **Tests de la zone** : `StackedArcadeGridTest`, `CutoutArcadeGridTest`, `ArcadeOneWayAndEventsTest`, `ArcadeFitsTest`, `ArcadeDebugDrawTest`, `ArcadeScaleTest`, `ParticleGridTest`, `OccluderGridsTest`, `Cutout2DComponentTest`, `MapLightFactoryTest`, `OccluderDeclarationTest`, `LightCommandsTest`, kit `Lighting2DGLTest`, `Lighting2DOcclusionGLTest` ; démo `CutoutRoomTest`.
- **Ailleurs** : ni Unity 2D (une lumière globale par calque de tri) ni Godot (un `CanvasModulate` par canvas) ne semblent avoir de zone d'ambiante ; leurs volumes et ceux d'Unreal se départagent par une priorité. Godot règle le sens unique par polygone de tuile. « Ambient Zone » désigne du son chez Unreal.

## Décisions
1. **Nom** : `AmbientLightZone2D`, `AmbientLightZone2DComponent`, `MapAmbientLightZoneFactory`, déclarable Lua `ambientLight`. « Ambient zone » seul veut dire du son ailleurs, et la démo a une `AmbientZone` de particules.
2. **La zone remplace l'ambiante, avant les lumières** : dessinée dans l'image de lumière après l'effacement, opaque hors de ses bords fondus ; les lumières s'ajoutent ensuite, sans rien savoir d'elle.
3. **Bord net par défaut**, aux mêmes pixels que le même rectangle dessiné dans le monde, à tout zoom et tout angle de caméra.
   **Fondu bord par bord** (`setEdgeFade(gauche, haut, droite, bas)`, en unités, 0 par défaut ; `setEdgeFade(largeur)` pour les quatre) : une zone qui sert de passage fond du côté ouvert et reste nette contre ses murs.
   - Le fondu va **vers l'intérieur** : rien ne change hors du rectangle ; la zone atteint sa couleur à cette distance du bord.
   - Il fond vers **ce qui est dessous** : l'ambiante de la vue, ou une zone d'`order` plus petit.
   - Deux bords fondus se multiplient (coins, bords opposés) ; deux fondus plus larges ensemble que la zone sont permis : elle n'atteint alors jamais toute sa couleur.
   - Les côtés sont ceux du rectangle avant sa rotation.
   - Régulier **à l'écran**, pas en linéaire : avec `t` de 0 au bord à 1 au bout du fondu, part de la zone `1 − (1 − t)²` si elle est plus sombre que l'ambiante de la vue, `t²` si elle est plus claire (même raison que le dégradé au carré de `FADE`).
4. **Couleur absolue en sRGB**, noire par défaut (même décodage que `setAmbient`). Pas de facteur de l'ambiante de la vue : aucun jeu ne le demande.
5. **Chevauchement** : le plus grand `order` (entier, 0 par défaut) l'emporte ; à égalité, la dernière ajoutée. « La plus sombre gagne » interdirait un puits clair dans une cave noire.
6. **Dessins `AMBIENT`** : ils lisent une seconde image, l'ambiante seule (effacée à l'ambiante, puis les zones), dessinée seulement quand une zone allumée touche la vue. Le GLSL des dessins éclairés ne change pas : le shader reçoit le mode 1 et cette image à la place de l'image de lumière (un `utils/light2D.glsl` remplacé par un jeu continue de marcher). Un fond lointain en `AMBIENT` s'assombrit donc derrière une pièce noire : c'est voulu.
7. **Rectangle tourné accepté** (`setRotation`), comme `Occluder2D` : un objet Tiled tourné donne ce qu'on voit dans l'éditeur.
8. **Chaque boîte d'une case a son genre** : `IArcadeGrid.boxKind(colonne, rangée, index)`, par défaut `cell(colonne, rangée)`. `cell` rend `SOLID` dès qu'une boîte est `SOLID`. Corrige le modèle plutôt que la seule grille empilée.
9. **Une couche pleine cache tout** : une case `SOLID` entière d'une couche reste `SOLID` entière ; une planche dessous ne porte que quand la case est percée.
10. **Les zones portées sont replacées à la fin d'`EntityWorld.update`**, entités inactives comprises ; `Cutout2DComponent.update` les place aussi pendant la mise à jour de leur entité, pour les scripts qui les lisent.
11. **Une branche, une PR**, un commit par sujet, les corrections d'abord.

## Étapes

### 1. Zone de découpe d'un objet porté (fusionnable seule)
- `Cutout2DComponent.place()` : corps dans le monde (`body.isInWorld()`) → son coin en pixels, comme aujourd'hui ; corps sorti → coin de l'entité **plus le décalage du corps** (`ArcadeBodyComponent.offsetX()/offsetY()`), arrondi au pixel, avec la taille du corps pour le milieu par défaut ; sans corps → l'entité.
- `EntityWorld.update` : après la boucle des entités, à côté de `particleComponents`, `place()` de chaque `cutoutComponents` ; une exception passe par `fail`. `CutoutZone2D.setPosition` ne change la version que si la place change : rien ne coûte pour une zone immobile.
- Javadoc de la classe : la règle du corps sorti, et le placement à la fin de la mise à jour.
- Tests (`Cutout2DComponentTest`) : corps retiré puis `attachTo`, la zone suit le porteur pixel par pixel ; porteur ajouté avant puis après l'objet, même place au même tick ; `setSolid(false)` puis `true` (reposé) sans saut ; corps décalé, aucune discontinuité au ramassage ; objet inactif porté par une entité active ; zone lue par un script pendant l'`update`.

### 2. Genre par boîte dans les grilles arcade (fusionnable seule)
- `IArcadeGrid.boxKind(column, row, index)`, méthode par défaut ; contrat dans la Javadoc : `SOLID` ou `ONE_WAY`, jamais `EMPTY` ; index 0 d'une case sans boîte = la case. Redéfinie dans les quatre grilles du moteur (le défaut relirait la case, donc la redécouperait pour `CutoutArcadeGrid`).
- `StackedArcadeGrid` : sans couche `SOLID` entière, une case à boîtes = les boîtes de **toutes** les couches non vides, chacune de son genre ; une couche `ONE_WAY` entière compte pour une boîte de la taille de la case dès qu'il y en a d'autres ; seule, la case reste entière (chemin rapide). `cell` = `SOLID` si une boîte l'est, sinon `ONE_WAY`. Javadoc réécrite, sa dernière phrase (planche cachée) retirée.
- `CutoutArcadeGrid` sur une base aux genres mêlés (une grille empilée découpée en entier) : boîtes `SOLID` et `ONE_WAY` découpées à part (deux `CutoutCarver`, le second créé au premier besoin), les secondes par leur bord haut ; résultat remis bout à bout avec leur genre.
- Lecteurs : `ArcadeSolver` (sur l'axe X et vers le haut, boîtes `SOLID` seulement ; vers le bas, `ONE_WAY` selon `oneWayBlocks` ; `oneWayCellUnder` cherche une boîte `ONE_WAY`, même dans une case `SOLID` ; `boxKind` lu seulement pour une boîte dont le côté correspond), `ArcadeWorld2D` (`boxOverlaps` : boîtes `SOLID` seulement ; dessin de debug par boîte), `Particles2D.blocks`, `OccluderGrids` (compte et numérote les seules boîtes `SOLID`).
- Vérifier que `groundAhead`, hauteur de marche et coins arrondis passent par `gridBlocks` ; sinon les corriger de même.
- Conséquence connue, à écrire : un corps à cheval sur le mur et la planche qui demande à descendre reste porté par le mur, puis tombe s'il avance vers la planche, comme entre deux cases voisines.
- Tests : `StackedArcadeGridTest` (genres et boîtes de couches mêlées, deux couches `ONE_WAY`, case pleine qui cache tout ; le cas « `ONE_WAY` caché par des boîtes solides » change de résultat), `CutoutArcadeGridTest` (planche sous un sol creux : corps de 4 pixels porté dans la partie percée d'une case à moitié percée, traversée par-dessous et par `dropThrough`, bloqué par le reste du mur ; `fits` et `isEmbedded` ignorent la planche ; empilée découpée en entier, `OUTSIDE` et `INSIDE` ; aucune allocation), `ParticleGridTest`, `OccluderGridsTest` (planche jamais opaque), `ArcadeDebugDrawTest` (couleurs par boîte), une grille d'un jeu sans `boxKind` inchangée. `ArcadeScaleTest` : coût dans sa borne.

### 3. Zone d'ambiante dans l'éclairage
- `light/AmbientLightZone2D` (`final`, modèle `Occluder2D`) : centre et taille en unités (≥ 0), `setColor`/`getColor` (sRGB, copie), `setOrder`/`getOrder`, `setEdgeFade` et la lecture de chaque côté (largeurs finies ≥ 0), `setRotation`, `setEnabled`, ancre `IAmbientLightZoneAnchor2D` lue une fois par dessin de l'image, `getLighting`. Une zone dans un seul éclairage.
- `Lighting2D.addAmbientZone`/`removeAmbientZone`/`ambientZones()` (lecture seule, ordre d'ajout), `lastDrawnAmbientZones()` ; mêmes exceptions que les occultants après `release`. Liste copiée pour le dessin (`AmbientLightZoneList`, modèle `OccluderList`), triée par `order` de façon stable, sans allocation quand rien ne change.
- `render()` : zones allumées placées, écartées hors de la vue (`LightCulling`) ; si l'une est visible, l'image de l'ambiante (`FrameBuffer` `IMAGE_FORMAT`, créée au premier besoin, libérée dans `release()`) est effacée à l'ambiante et reçoit les zones ; puis l'image de lumière : effacement, zones, lumières, accroches. Programme du moteur `ambientLight2D` (`2D/light/ambientLight2DV.glsl` et `ambientLight2DF.glsl`, dans `shaders.json`, `mightylib.batch` et `EngineResources`) et son format `BatchFormats.AMBIENT_LIGHT` : position, place dans la zone et taille en unités, largeur de fondu des quatre côtés, couleur linéaire en flottants, sens de la courbe ; un quad par zone, part calculée par fragment et écrite en alpha. Matériau en `EBlendMode.ALPHA` (part 1 = remplacement exact), réception `NONE`. `KeepOrder` après les zones (vue triée). Le drapeau « image de l'ambiante lue » ne change qu'une fois les dessins en attente envoyés. Programme encore en chargement : zone dessinée une fois chargé, comme une lumière.
- `IViewLight` : `send(program, mode)` et `shaderMode(mode)` ; pour `AMBIENT` avec zone visible, l'image de l'ambiante est liée à `IMAGE_UNIT` et le mode envoyé est `FULL`. Deux appelants : `MaterialBatchPart.applyWith`, `Renderer` (`applyRenderState`, `sendLight`). L'état du lot garde `AMBIENT`.
- `LightGenCom` : une ligne de plus dans l'état, `data` : `ambientZones` (`x`, `y`, `width`, `height`, `rotation`, `color`, `order`, `edgeFade`, `enabled`), `drawnAmbientZones`. `light ambient` ne change que l'ambiante de la vue.
- Tests sans GL : `AmbientLightZone2DTest` (valeurs refusées, un seul éclairage, ordre et égalité, ajoutée ou retirée pendant le dessin), `LightCommandsTest`. Kit `Lighting2DAmbientZoneGLTest`, petite vue (`setWindowSize`, `setVirtualSize`) : zone noire = 0 et ambiante intacte à un pixel du bord ; ambiante très sombre (0,05) égale à celle de `setAmbient` ; lumière qui s'ajoute dans la zone ; `FULL`, `AMBIENT`, `NONE`, caméra d'écran, en lot et seuls ; mêmes pixels que le même rectangle dessiné, zooms 1, 1,5, 2 et 4, caméra décalée et tournée, zone tournée ; `order` et égalité ; **fondu** : un seul bord fondu, les trois autres nets au pixel, valeurs relues le long du fondu (ambiante au bord, couleur de la zone au bout, régulières une fois en sRGB, zone sombre et zone claire), rien hors du rectangle, coin de deux bords, zone tournée, deux zones superposées, largeur doublée à zoom 2, même fondu pour un dessin `AMBIENT` ; éteinte, hors de la vue : aucune seconde image ; vue triée ; `GAMMA` et `LINEAR` ; éclairage éteint ; sans fuite.

### 4. Zone d'ambiante : entité, Tiled, Lua
- `AmbientLightZone2DComponent` (`final`) : coin haut gauche de l'entité dessinée (`drawPosition`, porteur compris) plus un décalage, arrondi par `snapToPixel` ; taille de l'entité sauf `setSize` ; `setColor`, `setOrder`, `setEdgeFade`, `setRotation`, `setEnabled`. Dans l'éclairage du monde (`EntityWorld.setLighting2D`), retirée avec l'entité.
- `MapAmbientLightZoneFactory` : rectangle (tourné ou non) ; autre forme : sa boîte avec un WARNING ; point : WARNING, aucune zone. Propriétés `Color` (couleur, noir) ou `Level` (gris sRGB de 0 à 1 ; avec `Color` : WARNING, `Color` gardée), `Order` (entier, 0), `EdgeFade` (unités, les quatre bords, 0) et `EdgeFadeLeft`, `EdgeFadeTop`, `EdgeFadeRight`, `EdgeFadeBottom` (un bord, l'emportent sur `EdgeFade`), `Enabled` (vrai). Inconnue ou invalide : WARNING, défaut gardé.
- `entities/internal/AmbientLightDeclaration` : `ambientLight = { color = "#rrggbb", offset, size, rotation, order, edgeFade = {gauche, haut, droite, bas}, enabled }` (`edgeFade = {n}` : les quatre bords), et les méthodes de `self.ambientLight` (`setColor`, `color`, `setOrder`, `order`, `setEdgeFade`, `edgeFade`, `setRotation`, `rotation`, `setEnabled`, `isEnabled`), avec les refus de la déclaration.
- Tests : `AmbientLightZone2DComponentTest` (entre deux pas, porteur, retrait, attente sans éclairage, changement d'éclairage), `MapAmbientLightZoneFactoryTest`, `AmbientLightDeclarationTest`.

### 5. Démo
- Zone `cutout` de `Lighting2D` (`CutoutRoom`, `CutoutZone`, `cutoutRoom.tmj`, `LAYOUT`) : une zone noire (objet Tiled) sur la pièce à droite du mur creux, nette contre le mur et fondue du côté ouvert (`EdgeFadeRight`), un fond `AMBIENT` derrière elle, un sol creux sur des planches au-dessus d'une fosse ; la zone portée est ramassée et reposée par une touche libre (`demo/CLAUDE.md`), corps sorti du monde pendant le port. Zone `receptions` inchangée, scènes `Reference*` non touchées.
- Tests : `CutoutRoomTest` (carte = `LAYOUT`, planche qui porte dans la partie percée, objet porté qui ouvre le mur).

### 6. Manuel et acceptation
- **Acceptation dans un autre genre de jeu** : exemple `DarkCellar` (vue de dessus, sans gravité ni découpe) : une maison à trois pièces, chacune sa `AmbientLightZone2D`, une cave noire avec un puits clair (`order`), un couloir de passage fondu du côté de la pièce éclairée, une lanterne portée. Il prouve de plus : plusieurs zones à la fois, chevauchement, passage d'une ambiante à l'autre, usage sans plateforme ni mur creux. `DarkCellarTest` lit les pixels de chaque pièce.
- `manual/en/guides/lighting-2d.md` : section « A dark room » (exemple, règle de chevauchement, bord fondu d'un passage, fond `AMBIENT`, Tiled, Lua) ; `cutout-zones.md` : planche sous un sol creux, objet ramassé ; `tiled-maps.md` si la liste des fabriques y est.

### 7. Documents et bilan
- Documents ci-dessous, puis suite complète, `scenario.py`, `manual.py build`, et la section « Bilan ».

## Documents à mettre à jour à la fin
- `docs/architecture/` : `eclairage-2d.md` (zones, seconde image, commande, tests), `physique-arcade.md` (genre par boîte, grille empilée), `decoupe-2d.md`, `entites.md` (zone de découpe portée, zone d'ambiante portée), `scripts-entites.md` (`ambientLight`), `cartes.md` (fabrique), `demo.md`.
- `docs/debug-tools.md` : `data` de `light`. `docs/tests.md` : tests ajoutés.
- `docs/decisions.md` : « Éclairage 2D » (zone qui remplace l'ambiante, ordre, fondu par bord vers l'intérieur, seconde image sans changer la lecture des dessins), « Physique arcade » (genre par boîte).
- `docs/limites.md` : retirer « une case `SOLID` à boîtes d'une couche cache le `ONE_WAY` d'une autre » ; ajouter le « Hors périmètre » ci-dessous. `CLAUDE.md`, `current.md`, `later.md`, `licence.md` : rien.
- Historia (seules écritures dans son dépôt, sans commit de code) : supprimer les trois lignes de `docs/manques-moteur.md` ; dans `docs/notes-moteur.md`, marquées « (moteur, branche `feature/hollow-wall-gaps`) », avec le rappel que le jeu doit réinstaller le moteur :
  - « Éclairage » : `registry.entities().register("DarkZone", new MapAmbientLightZoneFactory())`, noire et nette par défaut, propriétés (`EdgeFadeLeft`… pour un passage), `?light` ; un fond `AMBIENT` s'assombrit aussi.
  - « Murs creux et découpe » : la planche porte dans la partie percée, rien à écrire ; `Cutout2DComponent` suit la Pierre portée, `place()` à appeler dans `arrive` et `reloadRoom` avant le premier pas.
- Supprimer ce plan (discussion B).

## Hors périmètre
À noter dans `limites.md` :
- zone d'ambiante en ellipse ou polygone, fondu de couleur dans le temps intégré (le jeu appelle `setColor` à chaque tick), facteur de l'ambiante de la vue ;
- `WindowView` sans éclairage, donc sans zone (limite existante) ;
- `TileMapArcadeGrid.ofTileRule` à plusieurs calques garde le premier calque non vide : une planche et une demi-tuile de deux calques d'une même grille ne se cumulent pas, il faut les empiler ;
- `onHit` donne la case, pas la boîte ni son genre.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A**, étapes 1 à 4 : Opus 5.6, effort `high` (contrat de grille lu par le solveur, ordre des dessins, API publique). Étapes 5 à 7 : Opus 5.6, effort `medium` (démo, manuel, documents).
- **Discussion B** : Opus 5.6, effort `high` (gros diff, solveur et rendu à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/manques-murs-creux.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/hollow-wall-gaps`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur ; `leakcheck Lighting2D` compris) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. Vérifications manuelles prévues, zone `cutout` de `Lighting2D` : pièce noire mur fermé, éclairée quand le mur s'ouvre ; bord de la zone net à plusieurs zooms, fondu régulier du côté ouvert ; fond noir derrière la pièce ; objet ramassé qui ouvre le mur sans retard ; acteur porté par les planches au bord du cercle.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/hollow-wall-gaps`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2026-12-30)
**Fait** : les sept étapes, un commit chacune sur `feature/hollow-wall-gaps`, plus une correction de test (`ScriptDeclarationsTest` liste les déclarables). Manques et notes d'Historia à jour, sans commit dans son dépôt (il a d'autres changements en cours).

**Écarts au plan et raison**
- Zones de découpe portées replacées à la fin d'`EntityWorld.update` **et** après la livraison des signaux : un signal peut déplacer un porteur.
- `boxKind` redéfini dans `StackedArcadeGrid` et `CutoutArcadeGrid` seulement : dans `ArrayArcadeGrid` et `TileMapArcadeGrid`, le défaut rend déjà le bon genre.
- Deux couches `ONE_WAY` dans une case : les boîtes des deux comptent ; deux cases entières n'en font qu'une.
- Démo : la touche P, qui posait déjà la pierre, sert à la ramasser et à la poser ; la pierre (`CutoutStone`) est maintenant un seul objet, à corps cinématique sans catégorie, au lieu de deux zones allumées à tour de rôle. Ambiante de la zone `cutout` relevée (`DIM`) : sous l'ambiante sombre d'avant, la pièce noire ne se distinguait pas.
- `MapObjectPoints.turnedOffset` : calcul du rectangle tourné sorti de `MapOccluderFactory`, commun aux deux fabriques.
- `tiled-maps.md` inchangé : la page ne liste pas les fabriques.

**Conséquences à connaître**
- Un corps à cheval sur le reste du sol et la planche qui demande à descendre reste porté ; il descend une fois sur la planche seule. Dans une case percée, `dropThrough` peut donc répondre vrai sans descente.
- `ambientLight` devient un nom de composant : une fonction de script d'entité de ce nom est refusée, comme pour `light`.

**Vérifié**
- Suite complète sur 761197680 : bibliothèque 5856 tests, un échec, la liste des déclarables ; Maven s'est arrêté là. Test corrigé et rejoué ; puis kit, démo et exemples du manuel lancés en entier, par groupes : aucun échec. Le reste de la bibliothèque n'a pas été rejoué après la correction, qui ne touche que ce test.
- `manual.py build` et `python -m unittest discover -s tools/tests` (258) : passés.
- `scenario.py`, scène `Lighting2D`, zone `cutout` : `light` (une zone, dessinée), mur fermé puis ouvert vus sur capture, `leakcheck Lighting2D` sans fuite, aucune erreur ni WARNING.
- Pas lancés : `coverage.py` (le CI mesure le plancher), `analyse.py`.

**À vérifier à la main**, scène `Lighting2D`, zone `cutout` (H, J, U : acteur ; P : pierre ; R : rayon)
- pièce noire derrière le mur creux fermé (pierre posée loin) ; en passant avec la pierre, le trou s'ouvre sans retard ;
- bord gauche de la pièce net à plusieurs zooms (molette), fondu régulier à droite ; le fond bleu reste noir dans la pièce, même près de la torche ;
- acteur porté par les planches au bord du cercle, à chaque rayon, sans saut ;
- pierre posée, déplacée au clic, ramassée : la zone la suit.
