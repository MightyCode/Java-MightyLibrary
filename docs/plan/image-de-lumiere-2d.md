# Plan — Image de lumière 2D et émissif

**Statut : validé.** Objectifs « Image de lumière » et « Émissif » du gros point « Éclairage 2D et ombres » (`docs/current.md`), avec la lumière visible dans l'air et la réception par calque demandées par Historia. Les ombres, la zone de découpe et le module Lua `light` sont d'autres objectifs.

Décisions prises :
- L'image de lumière est dessinée **avant** le monde ; les shaders 2D la lisent à la position du fragment et multiplient (modèle d'Unity 2D), pas de quad plein écran multiplié.
- Réception par dessin : toute la lumière, ambiante seule, aucune ; par défaut selon la caméra (éclairé seulement avec la caméra de l'éclairage).
- Émissif = réception « aucune ».
- Image de lumière à la taille virtuelle de la vue, lue pixel pour pixel.
- Format `RGBA16F`, lumières additionnées en linéaire, intensité > 1 permise, couleurs données en sRGB.
- Lumières = objets gardés par l'éclairage de la scène (base `Light2D` extensible, `PointLight2D` texturée), plus une accroche de dessin libre dans l'image.
- Lumière dans l'air : intensité par lumière, redessinée en additif par un appel que la scène place après le monde.
- Tiled : composant de lumière d'entité et fabrique du moteur, enregistrée par le jeu sous le nom de classe de son choix.
- Bandes : tramage ordonné en option, coupé par défaut.
- Fond effacé (`clear()`) éclairé comme le monde, réglable.

## Pour démarrer
- Lire : ce plan ; `docs/architecture/rendu-couleur.md` ; dans `docs/architecture/rendu-lot-2d.md`, par Grep, ce qui touche `BatchStateTable`, `MaterialBatchPart`, `withLinear` et les barrières ; `docs/architecture/entites.md` (dessin, `drawPosition`) ; `docs/architecture/cartes.md` (objets, fabriques) ; `docs/decisions.md` (philosophie, démo : une scène par groupe) ; point 14 de `docs/bonnes-pratiques.md`.
- Branche de sujet depuis `dev` : `feature/light-image-2d`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/` (noté `M/`) et `mightylib/src/main/resources/assets/mightylib/shaders/` (noté `S/`).

- **Image d'une scène** : `Scene.launchByManager` crée un `VirtualSceneRenderer` (`M/graphics/renderer/_2D/VirtualSceneRenderer.java`) dont le `FrameBuffer` (`M/graphics/renderer/_2D/FrameBuffer.java`) a la taille virtuelle (480 × 270 pour Historia), une texture `GL_SRGB8_ALPHA8` codée en dur (ligne 50) et un renderbuffer profondeur-stencil. La scène écrit sa frame à la main : `setVirtualScene()` (liaison + viewport), `clear()`, dessins, `setAndDisplayRealScene()` (passe finale, `M/scenes/Scene.java:517-533` ; mêmes méthodes dans `M/main/WindowView.java`).
- **Défauts de `FrameBuffer`** : format non réglable (aucun format flottant dans le moteur) ; `unbindFrameBuffer` lie toujours 0 (la fenêtre), sans rendre la cible précédente (la démo `Game3D2D` relie la scène à la main ; seul `SVGRasterizer` sauve `GL_FRAMEBUFFER_BINDING`). La liaison d'un framebuffer est une barrière du lot (`GLContext.FlushCurrentDraws`).
- **Lot 2D** : l'état d'un dessin = part de matériau (`M/graphics/renderer/MaterialBatchPart.java` : programme, textures, `EBlendMode`…) + place de caméra + mode de couleur, interné par `BatchStateTable` (`M/graphics/renderer/_2D/batch/internal/BatchStateTable.java` : `state(part, camera, linear)`, `withLinear`). `Renderer.batchPlace`/`batchState` (`M/graphics/renderer/Renderer.java:360-381`) ; l'uniform optionnel `mlLinearColors` (`ShaderUniforms.LINEAR_COLORS`) est envoyé par `Renderer` et par `MaterialBatchPart` : c'est le modèle à suivre pour la réception de lumière.
- **Couleur** : mode d'un dessin `ERenderColorSpace` résolu à trois niveaux (renderer, vue, moteur), `S/utils/colorSpace.glsl` (`toLinear`, `toSRGB`, `colorIn`, `textureIn`), inclus par les shaders 2D. Défaut du moteur : `GAMMA` (le framebuffer sRGB reçoit alors les valeurs telles quelles).
- **Mélanges** : `EBlendMode.ADDITIVE` (`SRC_ALPHA, ONE`) et `MULTIPLY` existent.
- **Monde et HUD** : aucune séparation dans le moteur, seulement l'ordre des appels et la caméra : `Scene.camera2D()` (monde) et `Scene.screenCamera2D()` (PPU 1, jamais déplacée ; GUI et `setReferenceCamera(screenCamera2D())`).
- **Shaders de fragment 2D** à éclairer : `S/2D/batch/sprite2DF.glsl`, `S/2D/essential/texture2DF.glsl`, `colorShape2DF.glsl`, `S/2D/complex/multiColoredShape2DF.glsl`, `S/2D/shape/*F.glsl` (dont `shape2DBatchF`, `stroke2DF`), `S/2D/svg/svg2DF.glsl`, le texte (`S/font/`). Les morceaux communs sont dans `S/utils/` (inclus, remplaçables par une source plus haute).
- **Entités** : `EntityComponent.draw()`, `Entity.drawPosition(out)` (position entre deux pas, porteur compris), `SpriteComponent.draw` (décalage puis `Camera2D.snapToPixel`). `EntityWorld.draw(SlicedTileMapRenderer)` intercale entités et tranches.
- **Cartes** : `MapObject` (forme, boîte, `properties()`, `boxInUnits`), fabriques `registry.entities().register(classe, fabrique)` + `EntityWorld.spawnMap`. `TileMapRenderer` dessine une catégorie ou une tranche en un seul dessin du lot. Opacité, teinte et parallaxe des calques sont lues mais pas dessinées (`docs/limites.md`, « Cartes »).
- **3D** : `M/graphics/lighting` est le Phong de la 3D (`PointLight`, `SpotLight`…), à ne pas toucher : les types 2D portent le suffixe `2D` et vivent ailleurs.
- **Historia** (`C:\Autres\Projet\historia-vision-stone`) : aucun éclairage dessiné. `RoomLight` (entité de données : `Color`, `Width`, `Height` d'un objet point de classe `Light`) et `Room.lighting()` (propriété `Lighting` de la carte) sont lus, pas dessinés ; aucun module Lua `light` n'existe (il est seulement décrit dans `documents/05-outils-et-pipeline.md`). `RoomScene.display` dessine entités, HUD, fondu, pause, puis `setAndDisplayRealScene()`.
- **Autres moteurs** : tous accumulent les lumières dans une texture vidée à l'ambiante. box2dlights et GameMaker multiplient un quad plein écran ; Unity 2D fait lire la texture de lumière par les sprites en coordonnées d'écran, Godot calcule dans le shader de l'objet (masques de réception par objet et par calque, `unshaded`). Écueils : bandes des dégradés sombres en 8 bits, saturation des recouvrements, lumière plus fine que les pixels du jeu. Sources : docs Godot « 2D lights and shadows », Unity « 2D Renderer Data » et « Light 2D properties », libgdx/box2dlights, slembcke.net « 2D Lighting Techniques ».
- **Tests voisins** : `MaterialTest`, `RectangleBatchGLTest`, `ColorSpaceTest`, `ScaleModeGLTest`, `EntityDrawGLTest`, `TileMapSlicesGLTest` ; aucun test d'un `FrameBuffer` seul.

## Décisions
- **Package** `graphics/renderer/_2D/light` (`EXPERIMENTAL`, exporté, `package-info`), détails GL dans `light/internal`. Noms : `Lighting2D` (l'éclairage d'une vue), `Light2D`, `PointLight2D`, `ELightReception2D`, « light image » dans la Javadoc (pas « lightmap », qui veut dire précalcul ailleurs), `intensity` (pas `energy`).
- **`Lighting2D`** : `final`, créé à la demande par `Scene.enableLighting2D()` (aucun coût pour une scène sans éclairage ; `Scene.lighting2D()` rend `null` avant). Tient l'image de lumière, l'ambiante (`setAmbient(Color4f)`, donnée en sRGB), sa caméra (`camera2D()` de la scène par défaut, `setCamera`), la liste des lumières (`add`/`remove`), les accroches de dessin libre, le tramage (`setDither`), et libère ses objets GL avec la scène.
- **`Light2D`** : classe abstraite extensible (déclarée dans `ExtensibleClasses`, aucun champ `protected`) : position en unités du monde, couleur, intensité (≥ 0, > 1 permis), allumée, intensité dans l'air (0 par défaut), ancre optionnelle (interface à une méthode qui donne la position au moment du dessin de l'image), boîte englobante pour le culling, accroche `draw` (dessin additif dans l'image). Les données de chaque lumière restent lisibles (`Lighting2D.lights()`) : les ombres et les normal maps en auront besoin.
- **`PointLight2D`** : `final`, taille en unités, atténuation radiale calculée par le shader (rayon, exposant) ou texture/région d'atlas (motif : halo, vitrail), rotation. La région peut changer à chaque frame (image animée).
- **Dessin de l'image** : dans `Scene.setVirtualScene()` quand l'éclairage est actif : liaison de l'image, effacement à l'ambiante décodée en linéaire, lumières visibles dessinées en additif avec la caméra de l'éclairage (par le lot : des dizaines de lumières en peu d'appels), accroches, puis retour au framebuffer de la scène. Une seule fois par frame : un second `setVirtualScene()` dans la même frame ne redessine pas l'image (`Lighting2D.render()` la redessine sur demande, pour une scène qui déplace sa caméra après coup). L'effacement passe par `glClearBufferfv` (la couleur d'effacement est un état GL global que la scène garde et remet : ne pas y toucher), scissor de la scène suspendu pendant le dessin de l'image. Les valeurs de la vue (unité de l'image, ambiante, tramage) sont envoyées avec l'état par `MaterialBatchPart.apply` (optionnelles, `SendIfPresent`) : le lot d'une vue connaît l'éclairage de sa vue. Un dessin par lumière reste possible (accroche `draw` par lumière) : les ombres masqueront chaque lumière.
- **Réception** `ELightReception2D` : `INHERIT` (défaut), `FULL`, `AMBIENT`, `NONE`. `Renderer.setLightReception`. `INHERIT` se résout en `FULL` si le dessin utilise les matrices de la caméra de l'éclairage (comparaison par identité des `ShaderValue`, comme la table d'états), sinon `NONE`. Sans éclairage actif, ou quand la cible liée n'est pas le framebuffer de la vue (dessin dans un autre `FrameBuffer`) : toujours `NONE`. La réception résolue entre dans l'état du lot (deux bits à côté du mode de couleur) et part en uniform optionnel `mlLightMode` ; un shader sans l'uniform n'est pas éclairé. **L'entier d'état est plein** (1 bit de couleur + `CAMERA_BITS` 10 + `MATERIAL_BITS` 16 + 4 de génération = 31, le signe sert à `isCurrent`) : prendre les deux bits aux caméras (`CAMERA_BITS` 10 → 8, soit 256 places), en abaissant le seuil de vidage des caméras (256 aujourd'hui) sous la nouvelle capacité ; ne pas toucher aux parts de matériau ni à la génération.
- **GLSL** : morceau `S/utils/light2D.glsl` (remplaçable) : fonction qui prend la couleur finale du fragment dans le mode du dessin et rend la couleur éclairée : lecture `texelFetch` de l'image à `gl_FragCoord` (unité de texture fixe réservée, sous 16 car GL 3.3 n'en garantit pas plus par shader de fragment : 14, à côté de `DrawBatch2D.TABLE_UNIT` = 15, refusée comme elle par `Material.setTextureChannel`), `AMBIENT` = uniform de l'ambiante, multiplication **en linéaire dans les deux modes** (en `GAMMA` : décoder, multiplier, réencoder), tramage 4 × 4 ordonné d'un pas de 8 bits si `mlLightDither`. Pourquoi en linéaire : même image en `GAMMA` et en `LINEAR`, recouvrements justes.
- **Fond effacé** : `Scene.clear()` n'est pas un dessin, sa couleur ne passerait par aucun shader et resterait en pleine lumière. Avec un éclairage actif, `clear()` efface puis dessine la couleur d'effacement éclairée (un rectangle de toute la vue, réception `FULL`) ; `Lighting2D.setClearLit(false)` rend l'effacement brut.
- **Dans l'air** : `Lighting2D.drawAir()`, appelé par la scène après le monde et avant le HUD : redessine en `ADDITIVE` sur la scène les lumières dont l'intensité dans l'air est > 0 (même motif, couleur × cette intensité). En `GAMMA` l'addition se fait sur les valeurs encodées (approximation acceptée, notée dans `limites.md`).
- **`FrameBuffer`** : format réglable (`SRGB8_ALPHA8` par défaut, `RGBA8`, `RGBA16F`), profondeur-stencil facultative, et `unbindFrameBuffer` rend la cible liée avant lui (pile tenue par le contexte GL) au lieu de lier 0 : corrige le modèle plutôt que relier à la main.
- **Entités** : `Light2DComponent` (`entities`, à côté de `SpriteComponent`) tient une `Light2D`, un décalage, s'ajoute à l'éclairage de son monde à l'attache et s'en retire au détachement (`EntityWorld.setLighting2D(Lighting2D)`, donné par la scène : `EntityWorld` ne connaît pas sa vue ; sans éclairage, la lumière attend et rien n'est dessiné) ; ancre = `entity.drawPosition` + décalage, arrondi comme `SpriteComponent` (une lumière portée par une plateforme mouvante bouge entre deux pas comme elle).
- **Tiled** : fabrique du moteur d'une entité-lumière, que le jeu enregistre sous sa classe (`registry.entities().register("Light", …)`). Propriétés lues : `Color` (blanc), `Intensity` (1), `Texture` (nom de texture, sinon atténuation radiale), `Air` (0), `Enabled` (vrai) ; taille = boîte de l'objet (rectangle, ellipse) ; pour un objet point, `Width`/`Height` en unités (2 par défaut : le gabarit `Light.tj` d'Historia reste valable). Propriété inconnue ou invalide : `Warn`.
- **Tuiles** : la réception se règle par `TileMapRenderer` (une catégorie ou une tranche) ; tuiles émissives = une catégorie ou un calque à part en `NONE`, fond lointain en `AMBIENT`.
- **Commande** `light` (niveau `DEV`, espace de noms du moteur) : `?light` (actif, taille de l'image, ambiante, lumières totales/dessinées, temps du dessin de l'image), `light ambient <r> <g> <b>`, `light dither on|off`, `light off|on` (coupe la réception pour comparer).
- **Vues couvertes** : `Scene` seulement ; `WindowView` (sous-fenêtres) dans `limites.md`.

## Étapes
Une par commit. L'étape 1 peut être fusionnée seule ; les autres forment un tout.

1. **`FrameBuffer` : format, profondeur facultative, cible précédente rendue.** `FrameBuffer.java`, `GLContext` (pile des framebuffers liés), `VirtualSceneRenderer` (inchangé en apparence), `Game3D2D` de la démo et `SVGRasterizer` (retirer leurs remises à la main si elles deviennent inutiles). Test GL (fenêtre cachée) `FrameBufferGLTest` : une valeur 2,5 écrite dans un `RGBA16F` se relit ; `unbind` d'un framebuffer lié par-dessus un autre rend le premier ; sans profondeur, complet. Ligne dans `docs/tests.md`.
2. **Réception dans l'état d'un dessin.** `ELightReception2D`, `Renderer.setLightReception`/résolution, `BatchStateTable` (bits de réception, `withLight` sur le modèle de `withLinear`), `MaterialBatchPart` et `Renderer` (uniform `mlLightMode`), `ShaderUniforms`. `S/utils/light2D.glsl` et son inclusion dans tous les shaders de fragment 2D listés plus haut ; sans éclairage : mode 0, aucune lecture de texture, image inchangée (les références d'images ne bougent pas : `python tools/references.py` le vérifie). Tests JUnit : `BatchStateTableTest` complété (deux réceptions = deux états, même réception = même état, 256 caméras tiennent et la table se vide avant d'en manquer), `LightReceptionTest` (résolution : explicite, caméra de l'éclairage, autre caméra, pas d'éclairage).
3. **`Lighting2D`, `Light2D`, `PointLight2D` et l'image.** Package `light` + `internal`, shader `S/2D/light/light2D*.glsl`, `BatchFormat` des lumières, `Scene.enableLighting2D()`/`lighting2D()`, dessin de l'image dans `setVirtualScene()`, libération dans la scène (commande `resources` : aucun objet GL après `unload`), `ExtensibleClasses`, `module-info`. Tests JUnit sans GL : `Light2DTest` (valeurs bornées, boîte englobante, ancre lue au dessin, ajout/retrait pendant le parcours), `Lighting2DCullTest` (lumière hors de la vue non dessinée). Tests GL `Lighting2DGLTest` (lecture de pixels) : ambiante seule → pixel = couleur × ambiante ; une lumière blanche d'intensité 1 au centre → couleur d'origine ; deux lumières superposées d'intensité 1 → plus clair que l'origine, sans dépasser 255 ; `NONE` et caméra d'écran → inchangé ; `AMBIENT` → ambiante même sous une lumière ; même pixel à ± 2 en `GAMMA` et en `LINEAR` ; fond effacé assombri par l'ambiante, brut avec `setClearLit(false)` ; deux `setVirtualScene()` dans la frame : image dessinée une fois.
4. **Tramage et lumière dans l'air.** `Lighting2D.setDither`, `drawAir()`, intensité dans l'air. Tests GL : un pixel noir du fond sous une lumière d'air > 0 s'éclaircit après `drawAir()` et pas avant ; tramage : deux pixels voisins d'un dégradé sombre diffèrent d'au plus un pas.
5. **Entités, Tiled, tuiles.** `Light2DComponent`, fabrique d'entité-lumière, réception sur `TileMapRenderer`/`SlicedTileMapRenderer`. Tests JUnit : `Light2DComponentTest` (ajout à l'attache, retrait au détachement, position = `drawPosition` + décalage entre deux pas, sur un porteur), `MapLightFactoryTest` (propriétés lues, défauts, objet point, valeur invalide → `Warn`), carte de test dans `mightylib/src/test/resources`.
6. **Commande `light` et mesures.** Commande, syntaxe déclarée, `data` détaillées ; compteurs et temps du dessin de l'image dans `stats`. Test `LightCommandsTest`.
7. **Démo.** Voir « Démo ». Test de fumée et `leakcheck Lighting2D`.
8. **Docs, rangement, bilan.** Voir « Documents à mettre à jour à la fin ». Suite complète, `scenario.py`, `manual.py build`, `python tools/install.py` (Historia doit voir le changement).

Vérification en jeu (dernière étape) : `python tools/scenario.py "scene Lighting2D" wait-loaded "?light" "?gl summary" "input key hold D" "?camera"` puis `leakcheck Lighting2D` ; une seule capture cadrée sur la zone des réceptions si un doute reste.

## Démo
Groupe nouveau (éclairage 2D) : nouvelle scène **`Lighting2D`**, inscrite dans `DemoScenes` (groupe, sorte, description de deux phrases), raison dans la table `SEPARATE` de `DemoScenesTest` (elle sera complétée par les objectifs suivants : occultants, mur creux). `DemoCamera.free(this)`, aide `DemoHelp`, zones `DemoZones.place` :
- ambiante et lumières ponctuelles (atténuation radiale, motif texturé, intensité > 1, recouvrement) ;
- réceptions côte à côte : `FULL`, `AMBIENT`, `NONE` (émissif), texte fixe à la caméra d'écran jamais assombri ;
- lumière dans l'air sur fond noir, tramage basculé par une touche ;
- carte Tiled avec lumières posées en objets et lumière portée par une plateforme mouvante.
Exemple du manuel : un exemple testé dans `manual/examples/` (scène minimale : `enableLighting2D`, une ambiante, une `PointLight2D`) ; la page du manuel elle-même est écrite à l'objectif « Démo et manuel » du point.

## Documents à mettre à jour à la fin
- `docs/architecture/eclairage-2d.md` (nouveau, état au présent) et sa ligne dans `architecture/index.md` ; `rendu-lot-2d.md` (réception dans l'état) ; `ressources-gpu.md` ou `rendu-couleur.md` (formats de `FrameBuffer`, pile des cibles) ; `entites.md` (`Light2DComponent`) ; `cartes.md` (fabrique, réception des renderers de tuiles) ; `demo.md`.
- `docs/debug-tools.md` : commande `light`.
- `docs/decisions.md` : section « Éclairage 2D » (image lue par les shaders plutôt que multiplication plein écran ; linéaire en 16 bits flottants ; réception selon la caméra ; pourquoi).
- `docs/limites.md`, nouvelle section « Éclairage 2D » : facteur de réduction de l'image ; lumière en paliers nets ; masque émissif par sprite (partie d'un sprite) ; drapeau émissif par tuile et propriété de réception par calque Tiled ; masque de calques par lumière ; `WindowView` ; un seul éclairage et une seule caméra éclairée par scène (écran partagé) ; caméra déplacée après le dessin de l'image (`render()` à rappeler) ; un shader 2D d'un jeu doit inclure `light2D.glsl` ; addition dans l'air approchée en `GAMMA` ; HDR de l'image de la scène (bloom). Section « Cartes » : la parallaxe d'un fond éclairé demande `AMBIENT`.
- `docs/current.md` : supprimer les puces « Image de lumière » et « Émissif » ; « Lumières des scripts Lua » : Historia n'a pas de module `light`, la forme part de `documents/05-outils-et-pipeline.md` du jeu et de `Light2D`, le rappel `drawLight` se branche sur l'accroche de dessin libre ; « Ombres et occultants » : ajouter les occultants rectangulaires portés par un corps ou une entité (porte, plateforme, caisse), activables, déclarables en Lua ; « Zone de découpe partagée » : ajouter les sept cas non tranchés relevés par le jeu (le cas du rayon qui change va sous « Grille qui change sous un corps ») ; critère de fin : « Historia branche son éclairage sur celui du moteur » (il n'a pas de module local à remplacer).
- `docs/later.md` : « Effets 2D », « Ce qu'Historia demande » : retirer le flou de profondeur et la brume par plan, bloom « à essayer, coupable par scène », en pixels du jeu ; « Petites demandes d'Historia » : ajouter « suivi de chemin d'une entité » (composant, corps arcade par `moveTo`) et « forme, boîte et points de l'objet Tiled lisibles en Lua ».
- `docs/tests.md` : les tests ajoutés (liste « Éclairage 2D ») ; plancher de couverture relevé (`tools/coverage_floor.json`).
- `licence.md` : seulement si une texture de lumière est ajoutée aux ressources.
- Dépôt d'Historia (seules écritures) : supprimer de `docs/manques-moteur.md` les sept lignes rangées ci-dessus ; dans `docs/notes-moteur.md`, section « Éclairage », marqué « (moteur, branche `feature/light-image-2d`) » : appeler `enableLighting2D()`, ambiante depuis `Room.lighting()`, remplacer `RoomLight` par la fabrique du moteur, `drawAir()` avant le HUD dans `RoomScene.display`, réception `AMBIENT` du fond lointain et `NONE` des émissifs.
- **Ne pas supprimer ce plan** à cette étape (voir « Déroulé »).

## Hors périmètre
- Ombres et occultants, zone de découpe, grille qui change sous un corps, module Lua `light` et rappel `drawLight` : objectifs suivants de `current.md`.
- Normal maps, bloom, chaîne de post-traitement : `later.md` (« Effets 2D », « Techniques de rendu ») ; rien ici ne les empêche (données des lumières lisibles, image de lumière en flottant).
- Dessin de la parallaxe, de la teinte et de l'opacité des calques : `limites.md`, « Cartes ».
- Page du manuel : objectif « Démo et manuel ».

## Questions restantes
Aucune.

## Modèles recommandés
- Étapes 1 à 4 (modèle de l'état du lot, shaders, image de lumière, API durable) : **Fable 5.2, effort `high`**.
- Étapes 5 et 6 (entités, Tiled, commande) : **Opus 5.5, effort `medium`**.
- Étapes 7 et 8 (démo, docs) : **Sonnet 5.5, effort `medium`**.
- Discussion B (`/pr-ml`) : **Fable 5.2, effort `high`** (gros diff touchant tous les shaders 2D et l'état du lot).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/image-de-lumiere-2d.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/light-image-2d`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Lighting2D` : chaque zone, Page Down/Page Up ; texte fixe jamais assombri ; lumière portée par la plateforme sans saccade ; même image avec `-Dmightylib.colorSpace=linear` ; une scène sans éclairage inchangée, par exemple `Sprites2D`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/light-image-2d`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Fait : les huit étapes, un commit chacune (le plan en premier, les docs à la fin), sur `feature/light-image-2d`.
1. `FrameBuffer` : `EFrameBufferFormat` (`SRGB8_ALPHA8`, `RGBA8`, `RGBA16F`), profondeur-stencil facultative, pile des framebuffers liés dans `GLContext` (`bindFramebuffer`/`unbindFramebuffer`/`boundFramebuffer`/`bindWindowFramebuffer`), `FrameBuffer.isBound`. `SVGRasterizer`, `KitGraphicsAccess.drawOffscreen`, `Window.beginFinalPass`, la console et la capture passent par la pile.
2. Réception dans l'état : `ELightReception2D`, `Renderer.setLightReception`, `LightModes.Resolve`, `BatchStateTable.withLight`/`lightOf` (caméras sur 8 bits, seuil de vidage 192), `mlLightMode`, `utils/light2D.glsl` (`lit2D`) dans les 15 shaders de fragment 2D, unité 14 refusée aux matériaux.
3. `Lighting2D`, `Light2D`, `PointLight2D`, `ILightAnchor2D`, `ILightImageDrawer`, programme `light2D` et format `BatchFormats.LIGHT`, `Scene.enableLighting2D`/`lighting2D`, `IView.lighting2D`, image dessinée dans `setVirtualScene`, fond effacé éclairé, libération dans `Scene.unload`.
4. `setDither`, `Light2D.setAirIntensity`, `Lighting2D.drawAir`.
5. `Light2DComponent`, `EntityWorld.setLighting2D`, `MapLightFactory`, `SlicedTileMapRenderer.setLightReception`.
6. Commande `light`, `lights2D` dans `stats` (`EngineStats.countLightImage`).
7. Scène `Lighting2D` (zones `points`, `receptions`, `glow`, `map`), exemple `LitRoom` du manuel.
8. Docs : `architecture/eclairage-2d.md` (nouveau) et son index, `rendu-lot-2d.md`, `ressources-gpu.md`, `rendu-couleur.md`, `entites.md`, `cartes.md`, `demo.md`, `debug-tools.md`, `decisions.md`, `limites.md`, `current.md`, `later.md`, `tests.md` ; Historia : `docs/manques-moteur.md` vidé (sept lignes), `docs/notes-moteur.md` (section « Éclairage »).

Écarts au plan, et pourquoi :
- **Groupe de la démo sans ligne `SEPARATE`** : la scène est seule dans son groupe nouveau (`LIGHTING_2D`) ; `DemoScenesTest.separateLinesAreNeeded` refuse une ligne pour une scène seule. La raison sera à écrire quand une autre scène rejoindra le groupe.
- **Cartes de test construites en Java** (`MapLightFactoryTest`, zone `map` de la démo) au lieu d'un fichier de `src/test/resources` : comme `MapEntitiesTest`, la lecture des fichiers Tiled est couverte ailleurs ; la démo n'a pas de nouveau fichier de carte.
- **Ajout et retrait d'une lumière d'entité dans l'éclairage** testés par `Lighting2DGLTest` (kit) : un `Lighting2D` ne se crée pas sans GL ; `Light2DComponentTest` couvre sans GL la place (milieu, décalage, porteur, entre deux pas) et l'attente sans éclairage.
- **Commande** : `LightCommandsTest` (sans GL) couvre la syntaxe et le refus sans éclairage ; l'effet sur un éclairage est dans `Lighting2DGLTest`.
- **Ambiante blanche par défaut** (non fixé par le plan) : activer l'éclairage n'assombrit rien tant que le jeu n'a pas réglé l'ambiante.
- **Accroche `Light2D.draw` avec l'intensité à dessiner** : la même accroche dessine la lumière dans l'image (son intensité) et dans l'air (son intensité dans l'air).
- **`Game3D2D` inchangée** : sa liaison de la scène (`super.setVirtualScene()`) règle aussi le viewport et efface, elle reste utile.
- **Bug trouvé en route, corrigé** : `light2D` manquait dans `batchs/mightylib.batch` (le matériau prenait le shader de repli) ; aucun test ne compare ce lot à `EngineResources.shaders()` : noté dans `limites.md`, « Éclairage 2D ».

Vérifié :
- tests de chaque étape pendant l'écriture ; suites de `mightylib` et du kit après l'étape 3 ; suite complète (`mvn -o -q test`) à la fin ; tests d'images de référence (`ReferenceImagesGLTest`, `TileMapBatchGLTest`, `VectorShapeBatchGLTest`) inchangés après l'étape 2 ;
- `python tools/scenario.py "scene Lighting2D" wait-loaded "?light" "?gl summary" "input key hold D" "?camera" "leakcheck Lighting2D"` : 13 lumières (11 dessinées), image 1,2 ms, caméra déplacée, aucune fuite, aucun ERROR ni WARNING ;
- test de fumée de la démo (`Lighting2D` chargée deux fois sans fuite ni ERROR), `manual.py build`, `python -m unittest discover -s tools/tests` ;
- couverture des lignes 90,62 % (`coverage.py --check`), plancher de 90 % gardé (pas un point entier de plus) ; moteur installé (`tools/install.py`) pour Historia.
- Historia : `docs/manques-moteur.md` et `docs/notes-moteur.md` modifiés dans son dossier mais **pas commités** (le dépôt du jeu est sur la branche `fix/contournements-arcade` d'un autre travail).

À vérifier à la main (scène `Lighting2D`, Page Down/Page Up pour les zones, F1 pour l'aide) :
- `points` : halo blanc, orange plus fort que sa couleur (intensité 2,5), motif de l'hexagone, recouvrement rouge et bleu plus clair ;
- `receptions` : `FULL` suit la lumière qui passe, `AMBIENT` reste à l'ambiante, `NONE` jamais assombri ; le texte du bas de l'écran (caméra d'écran) jamais assombri ;
- `glow` : halos visibles sur le noir, G les coupe ; T bascule le tramage sur la bande grise (bandes du dégradé sombre adoucies) ;
- `map` : trois lumières posées par la fabrique, la lampe de la plateforme la suit sans saccade (lumière et ampoule ensemble) ;
- L éteint et rallume l'éclairage ; même image avec `-Dmightylib.colorSpace=linear` ;
- une scène sans éclairage inchangée, par exemple `Sprites2D`.
