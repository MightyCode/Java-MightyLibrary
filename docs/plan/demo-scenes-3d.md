# Plan — Démo : fusion des scènes 3D dans `Scene3D`

**Statut** : validé (2026-12-16).

Objectif « 3D » de `docs/current.md` (gros point « Démo : scènes regroupées par thème ») : `Scene3D` ← `Scene3DBis`, `ColorSpaceSplit3D`.

Décisions prises :
- `ColorSpaceSplit3D` devient une touche de `Scene3D` : V (`ActionId.SPLIT_VIEW`) scinde toute la vue, linéaire à gauche, gamma à droite.
- `DemoZones` gagne un mode 3D (code de la démo seulement) ; `Scene3D` a des zones.
- `Scene3DBis` devient la zone `lights` de `Scene3D`.
- La scène garde le nom `Scene3D`.
- Zones : `cubes`, `lights`, `models`, `terrain`.
- Aide F1 ajoutée à `Scene3D`, `Game3D2D` et `TerrainGeneration3D` dans cette branche.
- Aller à une zone 3D place la caméra tout de suite (pas de transition).
- Une classe par zone dans `scenes/scene3d/` (règle existante de `docs/architecture/demo.md`).

## Pour démarrer
- Lire : `docs/architecture/demo.md` (Liste des scènes, Règles vérifiées, Aide d'une scène, Zones d'une scène), `docs/decisions.md` (lignes « Démo : … », section Kit de test et tests), `docs/current.md`, la ligne `DemoScenes` et la ligne des zones de `docs/tests.md` (`grep -n "DemoScenes\|DemoZones" docs/tests.md`).
- Branche de sujet depuis `dev` : `feature/demo-3d`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).
- La 3D est secondaire (`CLAUDE.md`, « Priorités ») : aucun changement de la bibliothèque 3D (`Camera3D.setPos` et `lookAt` suffisent) ; le travail est dans `demo/`.

## Contexte : ce qui existe
Scènes (`demo/src/main/java/io/github/mightycode/mightylibdemo/scenes/`) :
- `Scene3D.java` (566 lignes) : cubes éclairés par une lumière (couleur `cubeColorLighting`, matériau `cubeColorMaterial`, texture `cubeTexturedMaterial`), plateforme de caisses (`placeCrates`, `placeCoord`, `placeText`… et une texture de déplacement tweenée), sphère (`computeSphere`), modèle `stall` (`stand`), sac à dos Assimp du paquet de démonstration (`createBackpack` : trois lumières ponctuelles colorées et un spot qui suit la caméra, `MultiLightingManager` ; étiquette `missingBackpackLabel` sans le paquet), heightmap (`HeightMapRenderer`), étiquette d'origine. `FreeCamera3DComponent`, ESC (menu), TAB (verrou du regard). Ni aide F1 ni zones.
- `Scene3DBis.java` (289 lignes) : amas de caisses texturées éclairés par une lumière directionnelle (`cubeTexturedMaterialsDirectional`, matériau partagé), par une lumière ponctuelle (`cubeTexturedMaterialsPoint`) et par plusieurs lumières (`cubeMultiLights`, `MultiLightingManager`, `lightPoints`). Une méthode recrée « le cube texturé de la démo » (textures `container2`, échantillonneurs, caméra, brillance) : double de `Scene3D`.
- `ColorSpaceSplit3D.java` (151 lignes) : les trois cubes à une lumière dessinés deux fois, `setScissor` sur chaque moitié, `setColorSpace(LINEAR)` puis `GAMMA`, mode de la vue rétabli après (`colorSpace()`). Seule des trois avec `DemoHelp`.
- `Game3D2D`, `TerrainGeneration3D` : restent seules (`SEPARATE` de `DemoScenesTest`), sans aide F1.
- F7 (`ColorSpaceToggleService`, `ActionId.TOGGLE_COLOR_SPACE`) bascule déjà le mode de toute la scène ; `ReferenceColorSpace2D` est la référence d'images du gamma.

Démo (`demo/src/main/java/io/github/mightycode/mightylibdemo/main/`) :
- `DemoZones` (262 lignes) : `of(scene, FreeCamera2DComponent)` (monde 2D, cadrage par `DemoZoneList.Frame(Camera2D, zone)`) et `screen(scene)` (interface fixe, mise en avant) ; `place(nom, x, y, largeur, hauteur)` ; titres `Text` et cadres `RectangleRenderer` ; commande `demo:zone` (`ZoneCommand`, `data.zones` : `name`, `title`, `line`, `x`, `y`, `width`, `height`, `data.current`) ; Page Down et Page Up (`ActionId.ZONE_NEXT`, `ZONE_PREVIOUS`).
- `DemoZoneList` (227 lignes, sans GL) : `Zone` (nom, ligne, rectangle), `place`, `missing`, `next`, `previous`, `indexOf`, `TitleOf`, `limitTo`. Testée par `demo/src/test/java/.../main/DemoZonesTest.java`.
- `ActionId` : actions de la démo (`InputAction.of("demo:…")`), liées dans `DemoPlugin` (`.action(ActionId.TOGGLE_COLOR_SPACE, new InputSimple(GLFW_KEY_F7, …))`). V n'est lié nulle part (`Network2D` lit `GLFW_KEY_V` en direct, dans sa propre scène).
- `DemoHelp.of(this).keys(…).commands(…)`, `demoHelp.display()` en dernier dessin.
- `DemoScenes` : entrées `scene(…)` avec `.zone(nom, ligne)` ; `Scene3D` : « The main 3D test scene: … », `Scene3DBis`, `ColorSpaceSplit3D` enregistrées dans `RENDERING_3D`.

Tests et autres mentions :
- `DemoScenesTest` : `PENDING` (`RENDERING_3D` → `Scene3DBis`, `ColorSpaceSplit3D`) ; `SEPARATE` (`Game3D2D`, `TerrainGeneration3D` : « apart from the scene of the 3D lighting », toujours vrai).
- `SceneChoicesTest` (l. 73-77) : chaîne `"Scene3DBis"` comme donnée de filtre.
- `SmokeCases` : cas `Scene3D` (sac à dos du paquet de démonstration), inchangé.
- `docs/debug-tools.md`, `CLAUDE.md` (« Priorités » : `Scene3DBis`), `docs/current.md`.
- `tools/scripts/add_demo_help.py`, `descriptions.py` : scripts locaux non versionnés, à ignorer.

## Décisions
- **Mode 3D de `DemoZones`** : `DemoZones.of3D(scene, FreeCamera3DComponent)` puis `place(nom, œil, cible)` (`Vector3f`) ; aller à une zone : `camera3D().setPos(œil)`, `lookAt(cible)`, `updateView()`, tout de suite. Le titre de la zone courante s'affiche à l'écran (en haut, sur `screenCamera2D()`, couleur des titres d'écran) ; pas de titres dans le monde 3D. Pourquoi : la commande `zone` et Page Down suffisent à parcourir la scène et à la cadrer depuis `scenario.py`.
- **`DemoZoneList`** reste sans GL : une zone porte soit un rectangle (2D, écran), soit un œil et une cible (3D) ; les deux places ne se mélangent pas dans une liste (erreur au `place` du mauvais type). La commande rend `eye` et `target` (tableaux de trois nombres) pour une zone 3D au lieu de `x`, `y`, `width`, `height`.
- **Vue scindée** : V (`ActionId.SPLIT_VIEW`, `demo:split_view`, lié dans `DemoPlugin`) bascule ; scindée, `Scene3D` dessine tout son monde deux fois (moitié gauche `LINEAR`, moitié droite `GAMMA`, scissor), rétablit le mode de la vue, puis dessine le titre de zone et l'aide sur toute la largeur. F7 garde son sens (mode de toute la vue quand la vue n'est pas scindée).
- **Une classe par zone** dans `scenes/scene3d/` : `CubesZone3D` (cubes à une lumière, plateforme, déplacement, sphère), `LightsZone3D` (amas de `Scene3DBis`), `ModelsZone3D` (stall, sac à dos), `TerrainZone3D` (heightmap) ; chacune crée, met à jour, dessine et libère ses objets ; `Scene3D` les assemble. Le cube texturé de la démo (textures `container2`, échantillonneurs, brillance) n'existe qu'une fois (méthode statique du package).
- **Nom et description** : `Scene3D` reste ; description en deux phrases, sous 250 caractères, sans touche (ex. « The 3D scene: cubes, crates and models lit by directional, point and spot lights, and a heightmap. Linear and gamma lighting compare side by side. »).
- **Lignes de zones** (100 caractères au plus, titre avant les deux-points), par exemple : `cubes` « One light: color, material, texture, a platform of crates and a displaced sphere », `lights` « Lights: directional, point and several at once on crates », `models` « Models: stall.obj and the backpack loaded by Assimp », `terrain` « Terrain: a heightmap ». À ajuster à ce que montre chaque zone.

## Étapes (un commit chacune)
1. **Mode 3D de `DemoZones`** — `DemoZoneList` (zone à rectangle ou à œil et cible, garde contre le mélange), `DemoZones.of3D`, `place(String, Vector3f, Vector3f)`, titre courant à l'écran, données `eye`/`target` de la commande, javadoc de la classe (troisième mode). Tests : `DemoZonesTest` (place 3D, `missing`, `next`/`previous` sur des zones 3D, refus du mélange 2D/3D, données de la commande si elles sont testées sans GL). Fusionnable seule (inutilisé mais testé). Tests : `-pl demo -Dtest=DemoZonesTest`.
2. **`Scene3D` découpée en zones, aide F1** — classes `CubesZone3D`, `ModelsZone3D`, `TerrainZone3D` dans `scenes/scene3d/` (contenu existant déplacé, positions inchangées), `Scene3D` les assemble ; `DemoZones.of3D` avec trois zones placées (œil et cible qui montrent chaque groupe) ; `DemoHelp` (WASD et la souris, TAB, Page Down et Page Up, F7 ; commande `zone`) ; `.zone(…)` dans `DemoScenes`. Libération : chaque zone dans `unload()`. Vérifier : `python tools/scenario.py "scene Scene3D" wait-loaded "zone" "zone models" "?camera" "leakcheck Scene3D"` (adapter à la syntaxe de `--help`).
3. **Zone `lights` (← `Scene3DBis`)** — `LightsZone3D` reprend les amas de `Scene3DBis` à un endroit libre du monde, avec le cube texturé commun ; zone placée et déclarée ; `Scene3DBis` supprimée de `DemoScenes` et des sources ; ligne retirée de `PENDING` ; `SceneChoicesTest` : `"Scene3DBis"` remplacé par une autre scène 3D existante (attentes du filtre adaptées). Tests : `-pl demo -Dtest=DemoScenesTest,SceneChoicesTest,DemoZonesTest`. Vérifier : `zone lights`, `leakcheck Scene3D`.
4. **Vue scindée (← `ColorSpaceSplit3D`)** — `ActionId.SPLIT_VIEW` lié à V dans `DemoPlugin` ; dans `Scene3D`, le dessin du monde dans une méthode appelée une ou deux fois (scissor et mode par moitié, mode de la vue rétabli) ; ligne de l'aide ; `ColorSpaceSplit3D` supprimée (sources, `DemoScenes`, `PENDING` : la ligne `RENDERING_3D` disparaît) ; description finale de `Scene3D`. Vérifier : `input key V`, `colorspace` (le mode de la vue est rétabli après le dessin), une capture `screenshot --rect` de la couture seulement si le texte ne suffit pas.
5. **Aide F1 de `Game3D2D` et `TerrainGeneration3D`** — `DemoHelp.of(this).keys(…)` (touches qu'elles lisent déjà) et `demoHelp.display()` en dernier dessin. Vérifier : `input key F1` dans chacune.
6. **Docs et vérification finale** — documents ci-dessous ; suite complète (`mvn -o -q test`), test de fumée inclus ; `scenario.py` sur `Scene3D` (zones, V, F7, `leakcheck`) ; `python tools/manual.py build` (la page `reference/demo-scenes.md` est écrite par `ManualDemoScenesTest`).

## Démo
Pas de nouvelle scène : `Scene3D` est la scène du groupe `RENDERING_3D` ; `Game3D2D` et `TerrainGeneration3D` restent seules (`SEPARATE`). Pas d'exemple du manuel à ajouter (3D secondaire).

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : mode 3D des zones (`of3D`, `place(nom, œil, cible)`, titre à l'écran, données `eye`/`target`), `Scene3D` dans « Scènes à zones » et « Une classe par zone » (`scenes/scene3d/`), action `SPLIT_VIEW`.
- `docs/decisions.md` : ligne « Démo : des zones dans un seul monde » (une scène 3D fusionnée a des zones 3D, caméra placée).
- `docs/debug-tools.md` : mention de `Scene3DBis`/`ColorSpaceSplit3D` remplacée (vue scindée : V dans `Scene3D`).
- `docs/tests.md` : ligne de `DemoZonesTest` (zones 3D), ligne `DemoScenes` si elle cite des scènes.
- `CLAUDE.md` (« Priorités ») : `Scene3DBis` retirée de la liste.
- `docs/current.md` : puce « 3D » supprimée.
- `docs/limites.md` : ce que laisse le point s'il y a lieu (ex. titres de zones 3D seulement à l'écran).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Toute évolution de la bibliothèque 3D (`Camera3D`, `FreeCamera3DComponent`, rendu 3D).
- Transition animée vers une zone 3D (pas demandée).
- Acceptation du gros point (`PENDING` vide, relecture de `SEPARATE`, docs et page du manuel) : objectif « Acceptation » de `current.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Claude Opus 5.5, effort `high` (modèle de zones 2D/3D sans GL, découpage d'un gros fichier GL, libération des ressources).
- Discussion A, étapes 5 et 6 : Claude Sonnet 5.5, effort `medium` (aide mécanique, docs).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (relire un gros diff de déplacement de code au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/demo-scenes-3d.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/demo-3d`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Scene3D` : Page Down et Page Up sur les quatre zones, V puis F7, le sac à dos avec le paquet de démonstration ; F1 dans `Scene3D`, `Game3D2D`, `TerrainGeneration3D`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/demo-3d`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan » : `Scene3D` (quatre zones, V, F7, sac à dos), F1 dans les trois scènes 3D.

## Bilan
**Fait** (un commit par étape) : mode 3D de `DemoZones` (`of3D`, `place(nom, œil, cible)`, titre de la zone courante en haut de l'écran, `eye`/`target` dans la commande, mode `world3d`) ; `Scene3D` découpée en `CubesZone3D`, `LightsZone3D`, `ModelsZone3D`, `TerrainZone3D` (`scenes/scene3d/`) avec les zones `cubes`, `lights`, `models`, `terrain` ; `Scene3DBis` et `ColorSpaceSplit3D` supprimées, `PENDING` vide ; V (`ActionId.SPLIT_VIEW`) scinde la vue ; aide F1 dans les trois scènes 3D ; docs.

**Écarts au plan et raisons** :
- Heightmap abaissé de 250 unités (y = -1170 au lieu de -920) : ses sommets (un tous les 20 unités, jusqu'à y = 105 autour de l'origine) traversaient cubes, caisses et modèles ; chaque zone en était masquée (constaté sur captures). Aucune autre position ne change. Son « height mapper » ne retire plus la valeur du déplacement (elle valait 0 au seul moment où il est appelé, au `load`).
- Amas de `lights` posés autour de `LightsZone3D.ORIGIN` = (-60, 4, 0) (+4 en y pour rester au-dessus du sol des autres zones).
- `DemoHelp.camera3DKeys()` ajoutée : la ligne de la caméra libre 3D, commune aux trois scènes (au lieu de la recopier).
- Le cube texturé commun est `TexturedCube3D.Material(shader, caméra)` (package-private) : utilisé par le cube texturé de `cubes` et par les trois amas de `lights` (les caisses à plusieurs lumières partagent désormais aussi un matériau, leurs lumières restant des valeurs de chaque caisse).
- Points de vue choisis sur captures réduites : `cubes` vu depuis z < 0 (le stall boucherait la vue), `models` depuis x < 0 (l'œil était dans la sphère de rayon 10).

**Vérifié** : `DemoZonesTest` (18 tests dont 4 sur les zones 3D), `DemoScenesTest`, `SceneChoicesTest`, `DemoHelpTest`, `SmokeCasesTest` ; suite complète `mvn -o -q test` ; `scenario.py` : `zone`, `zone <nom>` sur les quatre zones (captures), V et F7 (`colorspace` : mode de la vue rendu après le dessin scindé, F7 bascule la vue), F1 dans `Game3D2D`, `TerrainGeneration3D`, `Scene3D` (panneau en AZERTY : « Z Q S D »), `leakcheck` de `Scene3D`, `Game3D2D`, `TerrainGeneration3D` sans fuite, 0 erreur ; `manual.py build`.

**À vérifier à la main** : `Scene3D` : Page Down et Page Up sur les quatre zones (titre en haut, caméra placée), V puis F7 (couture au milieu, gauche plus claire en linéaire), le sac à dos avec le paquet de démonstration (zone `models`), la souris et TAB après un saut de zone ; F1 dans `Scene3D`, `Game3D2D`, `TerrainGeneration3D`.
