# Chargement sans flash ni damier

**Statut : validé (2026-12-26).** Vient de deux manques de Dualz (`C:\Autres\Projet\Dualz\docs\manques-moteur.md` : « Flash gris à chaque changement de scène », « Damier au premier dessin »). Les cinq autres manques de Dualz (pause ouverte par le code, manette perdue, nom d'un bouton, titre et message d'un `MenuScreen`, appui qui ferme un écran) forment une seconde branche, hors de ce plan.

En bref : au changement de scène, la dernière image reste affichée et l'écran de chargement n'apparaît que si l'attente dure ; ce qui charge ne se dessine pas (le magenta signale un échec) ; une donnée tenue tient aussi les textures qu'elle dessine.

## 1. Pour démarrer
- Lire : `docs/architecture/scenes.md`, `ressources-gpu.md`, `ressources-cpu.md` (placeholders, références par lot et par propriétaire), `rendu-texte.md` ; `docs/bonnes-pratiques.md` points 7, 14 et 16 ; `docs/decisions.md`, section « Ressources ».
- Branche : `feature/loading-without-flash`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## 2. Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.

### Changement de scène
- `scenes/SceneManager.changeScene` : `unloadByManager` de l'ancienne scène, lots, puis `initByManager` de la nouvelle.
- `scenes/Scene.initByManager` crée et lance la scène de chargement. `Scene.display0` la dessine à chaque image tant que `isWaitingForLoading` : une image où `launch` est appelé après elle, puis au moins une autre où l'on constate que plus aucun élément GL n'est attendu. **Le minimum est donc de deux images grises, même quand tout est prêt** (Dualz en a mesuré trois).
- `createLoadingScene` qui rend `null` : rien n'est dessiné, mais les tampons sont échangés ; le contenu de la fenêtre est alors indéfini.
- `graphics/renderer/_2D/VirtualSceneRenderer` : la surface d'une scène et sa passe finale, créée dans `Scene.launchByManager`, libérée dans `Scene.unload()` (`scRenderer.unload()`). Son `display()` relit le shader final et les réglages d'image de la vue courante.
- Écrans posés sur la scène (pause) et effets : dessinés sur la surface avant la passe finale, donc présents dans la dernière image.
- `ISceneManager.isCurrentSceneLoading` : lu par `MainLoop` (budget), `wait`, `screen`, `scheduler`, `SceneRunner.untilLoaded`.

### Repli pendant le chargement
- `resources/texture/Texture.getFallbackId` : damier si l'élément n'est pas chargé, **en cours ou en échec** ; 1×1 transparent (`TexturePlaceholders`) seulement tant que le damier n'est pas envoyé. Même forme dans `resources/cubemap/CubeMapTexture.currentId`.
- `graphics/text/Text.usedFont` et les autres appelants de `Resources.usable` (jeux d'animations…) : donnée de repli tant que la vraie n'est pas chargée.
- `graphics/shader/Material.getShader` : programme de repli magenta tant que le vrai n'est pas lié.
- `GLElement.hasFailed()` et `blockedByFailure()` (package-private), `DataType.hasFailed()` distinguent déjà l'échec du chargement.

### Qui garde une texture sur la carte
- `resources/BatchManager` et `resources/OwnerReferences` acquièrent par `GLElementHolds` l'élément GL des seules données listées ou tenues ; pas ceux de leurs dépendances. Un lot qui liste un `AnimationSetData` doit donc lister aussi sa `TextureData` (Historia le fait à la main).
- `AllResourcesMethod` (**méthode par défaut** d'`EngineConfig`) : `Resources.loadFirst` charge toutes les données, mais n'acquiert que les éléments du lot du moteur. Toute texture part à la carte à son premier renderer et en sort avec le dernier.
- Dépendances (`addDependency`, `addLooseDependency`) dessinées : `AnimationSetData` → texture, `FontFace` → atlas, `ParticleEffectData` → texture ou animation, `Model` → textures, script → jeux d'animations et effets, `TileMap` → images des calques d'images et des tuiles isolées. **Non dessinées** : images qui ne servent qu'à construire un atlas (`TileSet` et tileset écrit dans la carte → `TextureData`, `TextureDataAtlas` → `TextureData`).
- Les liens lâches peuvent former des cycles (un script qui se crée lui-même).

### Tests existants
`SceneLifecycleGLTest`, `SceneBatchesGLTest`, `SceneSchedulerGLTest`, `SceneLoadingFailureGLTest`, `TextureUnloadGLTest` (kit) ; `GLResourcesFallbackTest`, `ResourcesGLElementsTest`, `ResourcesOwnerReferencesTest` ; `SceneLifeCycleTest` (manuel) ; `DemoScenesSmokeGLTest`.

### Ailleurs
- Godot : même image grise entre deux scènes ; conseil courant, un cache opaque gardé jusqu'au premier dessin de la nouvelle ([forum](https://forum.godotengine.org/t/scene-transition-lag-flashes/75532)). Notre modèle fait la même chose sans code du jeu.

## 3. Décisions
Prises avec l'utilisateur (2026-12-26) :
1. **Ce qui charge ne se dessine pas ; le magenta signale un échec.** Vaut pour textures, cubemaps, textes, animations et shaders. Remplace « aussi pendant le chargement » de `decisions.md`.
2. **Une donnée tenue tient les textures qu'elle dessine**, par `Resources.reference`/`preload` comme par un lot : une seule règle.
3. **`AllResourcesMethod` envoie tout au démarrage** et l'y garde.
4. **La dernière image de l'ancienne scène reste affichée** ; l'écran de chargement n'apparaît qu'après **0,25 s**, réglable.
5. **Une fois montré, l'écran de chargement reste au moins 0,3 s**, réglable.
6. **Sans dernière image** (lancement du programme, scène qui dessine directement dans la fenêtre) : la fenêtre prend la couleur des bords pendant le délai.

Déduites, confirmées avec le plan :

7. **Les ressources du moteur ne sont pas concernées par la décision 3** : seul son lot reste envoyé. Ses styles de police gras et italiques pèsent environ 4 Mo de texture chacun, pour des jeux qui ne s'en servent pas.
8. **La scène de chargement est créée et mise à jour dès le début**, montrée plus tard : `addElementToLoad`, son compteur et sa touche pour quitter marchent comme avant.
9. **Délais en temps réel du moteur** (`GameTime.realTime`), pas en `System.nanoTime` : le kit les fait passer tick par tick.
10. **Réglage à deux endroits** : `EngineConfig` pour tout le jeu, la scène de chargement pour elle seule.
11. **`"gpu": false` exclut l'entrée et ce qu'elle dessine** ; une texture atteinte par une autre entrée est envoyée quand même.

## 4. Étapes (une par commit)

### Étape 1 — Ce qui charge ne se dessine pas
- `Texture`, `CubeMapTexture` : repli voyant seulement si l'élément ou une de ses données a échoué (`blockedByFailure`), sinon transparent.
- `Text` : police en cours = mise en page gardée (mesures inchangées), rien de dessiné. Relire chaque appelant de `Resources.usable` qui dessine et lui appliquer la règle.
- `Material`/`Renderer` : programme en cours = dessin sauté, seul et par lot (`DrawBatch2D`). Exception : la passe finale et le reste du démarrage gardent leur comportement (écran noir).
- Journal : une ligne DEBUG (`gl`) par élément urgent demandé alors qu'aucune scène ne charge, avec son nom et l'aide à suivre (le tenir par un lot ou par `reference`). Une fois par nom.
- Tests : `GLResourcesFallbackTest` (en cours, en échec, donnée en échec) ; test GL du kit qui lit les pixels à la première image d'une texture, d'un texte et d'un shader nouveaux (aucun magenta), puis d'une texture en échec (damier).
- Fusionnable seule.

### Étape 2 — Une donnée tient ce qu'elle dessine
- `DataType` : accroche protégée qui dit si une dépendance est dessinée avec elle, vraie par défaut ; fausse pour les images d'atlas de `TileSet`, de `TileMap` et de `TextureDataAtlas`. Un jeu peut la redéfinir pour ses types.
- `GLElementHolds` devient une prise à état : une donnée racine, les éléments acquis en suivant les dépendances dessinées, strictes et lâches, avec un ensemble des données visitées (cycles). Complétée quand une donnée est lue (dépendances alors connues) et refaite à son rechargement ; rendue d'un bloc avec la même urgence.
- `BatchManager` et `OwnerReferences` l'utilisent. `isReady` (`MapWorldPreloader`) et l'écran de chargement attendent ces éléments.
- Tests (sans GL, `ResourcesGLElementsTest`, `ResourcesOwnerReferencesTest`) : jeu d'animations tenu puis rendu, police, particules, script en cycle, image d'atlas exclue, `"gpu": false`, rechargement qui change de texture, deux propriétaires, préchargement annulé avant la lecture ; comptes de références revenus à zéro.
- Fusionnable seule.

### Étape 3 — `AllResourcesMethod` envoie tout
- `Resources.loadFirst` : après le chargement synchrone (toutes les dépendances sont connues), prise sur chaque donnée à élément GL dont le fichier ne vient pas de la source du moteur (`ResourceSources.owner`) ; une texture que toutes ses utilisatrices ne prennent que pour un atlas est laissée de côté. L'écran de chargement de la première scène attend l'envoi.
- Javadoc d'`AllResourcesMethod` : tout est lu et envoyé au démarrage, pour un petit jeu ; les lots au-delà.
- Tests : éléments demandés au puits sans GL (texture du jeu oui, police grasse du moteur non, image d'atlas non) ; test GL : un effet né en jeu dessine sa texture dès sa première image.
- Mesurer sur Dualz n'est pas possible d'ici (le jeu installe son moteur) : le noter dans sa boîte.

### Étape 4 — Dernière image gardée, écran de chargement retardé
- `SceneManager` garde la surface de la scène quittée si son dernier dessin est passé par `setAndDisplayRealScene`. `Scene.unload()` ne la libère alors pas ; le reste de la scène est libéré comme avant.
- `VirtualSceneRenderer` : redessiner la surface avec le shader et les réglages de sa dernière passe finale, sans relire la vue. Vérifier que son programme reste valable une fois les lots de l'ancienne scène rendus.
- `Scene.display0` pendant l'attente : la surface gardée, ou la fenêtre à la couleur des bords ; la scène de chargement une fois le délai passé ; la nouvelle scène dès qu'elle est prête, durée minimale comprise si l'écran a été montré.
- Le premier `launch` n'attend plus que la scène de chargement ait été dessinée.
- `createLoadingScene` à `null` : l'image gardée jusqu'au bout.
- Scène quittée pendant son chargement : l'image gardée passe à la suivante, ou celle de la scène de chargement si elle était montrée ; le délai repart.
- Surface libérée dès que la nouvelle scène ou l'écran de chargement est affiché, à la fin du moteur et à la fermeture du contexte (`releaseSceneResources`). Un `Context` = une image gardée.
- API : `EngineConfig.setLoadingScreenDelay(float)` et `setLoadingScreenMinimumTime(float)` (secondes ; négatif = `IllegalArgumentException`), mêmes réglages sur `TemplateSceneLoading`, qui l'emportent.
- Tests : `SceneLifecycleGLTest` (les tests existants qui attendent `loading.display` en quelques images prennent un délai nul) ; nouveaux tests : changement court sans aucune image de chargement (pixels de l'ancienne scène puis de la nouvelle), attente plus longue que le délai, durée minimale tenue, `null`, première scène à la couleur des bords, scène sans surface, fenêtre redimensionnée pendant l'attente, chaîne de deux changements, comptes d'objets GL revenus à leur état d'avant.
- Vérification en jeu : `python tools/scenario.py "scene Sprites2D" wait-loaded "scene Resources2D" wait-loaded "?gl summary"`, avec `leakcheck` sur une scène.

### Étape 5 — Démo, manuel, documents
- Sections 5 et 6, bilan, vérifications complètes.

## 5. Démo et manuel
- Démo : zone `fallbacks` de `Resources2D` (`FallbacksZone`), une ressource en cours à côté de celles en échec (transparente puis dessinée). Pas de nouvelle scène ; lire `demo/CLAUDE.md`. Vérifier que `DemoLoadingScene` et le démarrage de `Menu2D` gardent un sens avec le délai.
- Manuel anglais : `concepts/scene-life-cycle.md` (ce qui est affiché pendant le chargement, les deux réglages, le schéma en tête de page). La règle « tenir une donnée tient ses textures » dans la page des ressources si elle existe, sinon dans celle-ci.

## 6. Documents à mettre à jour à la fin
- `architecture/scenes.md` (dernière image, délai, durée minimale), `ressources-gpu.md` (éléments des lots, `Texture`, `Shader`, cubemaps), `ressources-cpu.md` (placeholders, références, `AllResourcesMethod`), `rendu-texte.md`, `rendu-lot-2d.md` si le dessin sauté le touche.
- `decisions.md` : ligne des placeholders réécrite (décision 1) ; une ligne pour la dernière image gardée, une pour « une donnée tient ce qu'elle dessine ».
- `limites.md` : retirer « Éléments GL des dépendances d'une référence de propriétaire » ; ajouter : les styles de police du moteur envoyés à l'usage avec `AllResourcesMethod`, et une ressource que rien ne tient manque encore à sa première image (transparente au lieu de magenta).
- `docs/tests.md`, `debug-tools.md` (ligne DEBUG), couverture si elle monte. `later.md`, `current.md` et `futur-discussion.md` : rien.
- Dualz : supprimer les deux lignes de `docs/manques-moteur.md` ; dans `docs/notes-moteur.md`, section « Images », noter que `DuelView.holdFightTextures` et `FIGHT_TEXTURES` ne servent plus, que le flash est à revérifier, et qu'il faut **réinstaller le moteur**. Ce dépôt a des modifications non commitées de l'utilisateur : n'y toucher qu'à ces deux fichiers, sans commiter.
- Historia : dans `docs/notes-moteur.md`, noter que les lots peuvent ne plus lister les textures d'un jeu d'animations listé.
- Supprimer ce plan (discussion B).

## 7. Hors périmètre
- Les cinq autres manques de Dualz : seconde branche, laissés dans son `docs/manques-moteur.md`.
- Fondu entre l'image gardée et la nouvelle scène : non demandé ; `ScreenFade2D` reste au jeu.
- Ancienne scène qui continue de tourner pendant le chargement de la suivante : changerait le modèle « une scène courante par contexte ».
- Préchargement GL des maillages 3D : déjà dans `limites.md`.

## 8. Questions restantes
Aucune.

## 9. Modèles recommandés
- Étapes 1 à 4 : Opus 5.6, effort `high` (comptes de références, cycles, durée de vie d'une surface GL).
- Étape 5 : Sonnet 5.6, effort `medium` (démo, manuel, documents).
- Discussion B : Opus 5.6, effort `high` (relecture d'un diff qui touche ressources, rendu et scènes).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/chargement-sans-flash.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/loading-without-flash`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (changements de scène de la démo à l'œil, démarrage de la démo, menu vers duel de Dualz une fois le moteur réinstallé). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/loading-without-flash`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étape 1 (`79a072b7`) : ce qui charge ne se dessine pas, le repli ne montre qu'un échec, ligne DEBUG (`gl`) pour ce qui est demandé trop tard.
- Étape 2 (`c2e7bced`) : un lot, un propriétaire et le préchargeur des salles tiennent les éléments GL de ce qu'une donnée dessine (`GLElementHold`, `DataType.drawsDependency`).
- Étape 3 (`8b85d19f`) : `AllResourcesMethod` envoie au démarrage ce que dessine le jeu.
- Étape 4 (`1e99b524`) : dernière image gardée, délai (0,25 s) et durée minimale (0,3 s) de l'écran de chargement.
- Étape 5 (`0a1fce3c`) : zone `fallbacks` de `Resources2D`, manuel, documents ; notes laissées dans Dualz et Historia (non commitées là-bas).

### Écarts au plan
- **Bug corrigé en route** (`b5059e48`, commit à part) : une police lue perdait son atlas de ses dépendances ; sans lui, tenir une police ne tenait pas son atlas (`DrawnDependenciesTest.aFontHoldsItsAtlas`).
- `GLElementHolds` est remplacé par `GLElementHold` : une tenue par lot ou par référence, pas par donnée, pour qu'un élément partagé ou un cycle ne soit compté qu'une fois.
- Avec Tiled, un `.tsj` externe est aussi un `AnimationSetData`, donc dessinable : son image part à la carte avec `AllResourcesMethod` en plus de l'atlas. Celle d'un jeu de tuiles au format du moteur est laissée de côté.
- Rechargement à chaud sur place : ce que la donnée dessine quitte la carte puis y revient (donnée vidée pendant la lecture) ; rien n'est dessiné entre les deux.
- Le kit (`SceneRunner.leakSnapshot`) affiche une image avant de compter : la dernière image de la scène quittée n'est rendue qu'au premier affichage de la suivante.
- `SceneLifecycleGLTest` : délai nul pour sa scène de chargement, comme prévu.

### Bugs relevés, non corrigés (`docs/limites.md`)
- Cycle mixte de scripts (`require` d'un côté, `spawn` de l'autre) jamais déchargé.
- `TileMap` relue après une lecture annulée : garde les jeux de tuiles de la première lecture.

### Vérifié
Sur `0a1fce3c` (dernier commit de code ; ce bilan ne change que ce fichier) :
- Suite complète (`mvn -o -q test`) : 5 991 tests, aucun échec, 25 ignorés.
- `tools/manual.py build` (anglais et français) et `tools/tests` (229) : passent.
- En jeu (`scenario.py`) : `Sprites2D`, `Resources2D`, B dans la zone `fallbacks` (la texture tardive arrive sur la carte), aucune erreur, `leakcheck` de `Resources2D` et `Sprites2D` sans fuite.
- Images d'un changement de scène vérifiées au pixel par `SceneTransitionGLTest` ; pas de contrôle à l'œil.
- Non vérifié : effet sur Dualz (moteur à réinstaller par le jeu) et durée de son démarrage ; couverture non mesurée, plancher inchangé ; traduction française du manuel non faite (lot avant une version).

### À vérifier à la main
- Démarrage de la démo : la fenêtre passe de la couleur de ses bords au menu, écran gris seulement si le chargement dure plus de 0,25 s.
- Changements de scène de la démo, à l'œil : du menu à `Sprites2D`, `Particles2D`, `Resources2D` et retour ; pas de flash gris ni de damier.
- `Resources2D`, zone `fallbacks`, touche B : le dernier carré reste vide deux secondes, puis apparaît en dégradé bleu ; jamais de damier à sa place.
- Dualz, une fois le moteur réinstallé par sa discussion : menu vers duel, impact, laser, duel vers résultat ; durée du démarrage (toutes les images envoyées d'avance).
