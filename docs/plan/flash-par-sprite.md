# Plan — Flash par sprite

**Statut : validé.** Premier objectif du gros point « Effets 2D : particules et post-traitement » (`docs/current.md`).

Décisions prises :
- Le gros point est découpé en cinq objectifs, dans cet ordre : flash par sprite, particules, marques posées, chaîne d'effets plein écran, bloom et scène d'acceptation.
- Le flash est une couleur et une quantité de 0 à 1 : le dessin est mélangé vers la couleur, après la teinte, l'alpha gardé.
- La valeur est portée par le format commun des sprites du lot (4 octets de plus par sommet), pas par un shader à part.
- Le flash s'applique avant la lumière : un sprite dans le noir reste sombre.
- La désaturation n'est pas faite (aucun jeu n'en a besoin : le gris de Dualz se fait avec la teinte).
- Flashent : les sprites animés (`Animation2DRenderer`) et les rectangles texturés (`RectangleRenderer`), qui reçoit aussi un `setTint` public. Formes, textes, SVG et tranches de carte : non.
- Le temps est tenu par une classe sans GL, `SpriteFlash` (`play`, `blink`, `stop`, `update(secondes)`, courbe facultative), que le jeu applique à son renderer.
- Entités : un composant `FlashComponent`, un par entité, qui flashe tous ses sprites et animations d'un coup.
- Lua dans cet objectif : déclarable `flash` et sous-objet `self.flash`.
- Une interface `IFlashable` porte `setFlash` : `SpriteFlash` et `FlashComponent` passent par elle, le renderer d'un jeu peut l'implémenter.
- Le programme décide : un dessin flashe si son shader déclare l'uniform du flash, comme pour la teinte.
- Démo : une zone `flash` dans `Sprites2D` (Java) et le mannequin de `LuaPlatformer2D` (Lua).
- `ReferenceSprites2D` n'est pas modifiée : le flash est vérifié par des tests au pixel près dans le kit.
- Le manuel est écrit dans cet objectif (section « Flash » du guide des animations, anglais et français).
- Aucune commande de debug pour le flash.

## Pour démarrer
- Lire : `docs/current.md` (objectif « Flash par sprite »), `docs/architecture/rendu-lot-2d.md` (formats, `vertex`, mode `INSTANCED`), `docs/architecture/rendu-materiaux.md` (valeurs d'un renderer), `docs/architecture/entites.md` et `scripts-entites.md` (composants, déclarables Lua), `docs/bonnes-pratiques.md` points 7, 14 et 16, `demo/CLAUDE.md`.
- Branche de sujet depuis `dev` : `feature/sprite-flash`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).
- Le passage du point dans `docs/current.md` et la règle de `tools/install.py` (`CLAUDE.md`) sont commités sur `dev` : seul ce plan reste non suivi.

## Contexte : ce qui existe
- **Teinte** : `Renderer` tient `tint` (`Color4f`), `tintRGBA` et la valeur `mlTint` (`ShaderUniforms.TINT`), envoyée par chaque renderer ; `setTintColor`/`tintColor` sont `protected final`. Public : `Animation2DRenderer.setTint`, `SlicedTileMapRenderer.setTint(tranche, …)`, `SVGElementState.setTint`, `TextureDrawable.setTint`. La teinte **multiplie** : aucun blanc possible.
- **Dessin seul** : `shaders/2D/essential/texture2DF.glsl` = `lit2D(textureIn(texture) * decodeColor(mlTint))`.
- **Dessin par le lot** : `Renderer.batchColor()` rend la teinte (programme de texture) ou la couleur (programme qui lit `color`) ; elle devient la couleur de sommet. `shaders/2D/batch/sprite2DF.glsl` = `lit2D(textureIn(texture) * colorIn(vertexColor))`, sommets par `sprite2DV.glsl` et `sprite2DInstancedV.glsl`.
- **Un programme de lot pour quatre programmes** (`shaders/shaders.json`) : `sprite2D` (et `sprite2DInstanced`) est le programme de lot de `texture2D`, `colorShape2D`, `multiColoredShape2D` et `coloredText`. L'attribut de flash traverse donc aussi les formes de couleur et les textes dans le lot ; un renderer que le flash ne concerne pas écrit la quantité 0, pour que son dessin par le lot reste celui de son dessin seul.
- **Rectangle texturé** : `RectangleRenderer` (classe non `final`, `Shape2DRenderer` → `MeshRenderer`) construit avec le programme `texture2D` ; il n'a aucune teinte publique (`setTintColor` est `protected`).
- **Formats** (`graphics/renderer/_2D/batch/BatchFormats.java`) : `SPRITE` (36 octets par sommet : `aPos`, `inTexCoords`, `inTexRegion`, `inColor`) et `SPRITE_INSTANCED` (`aRow0`, `aRow1`, `aTexOrigin`, `aTexAxes`, `aTexRegion`, `aColor`). `BatchFormat.SPRITE_SLOTS`/`hasSpriteValues()` reconnaît un format de projet aux mêmes valeurs.
- **Écritures de `SPRITE`** dans `DrawBatch2D` : `vertex(x, y, u, v, rgba)` (chemin direct de 36 octets, région donnée avant par `textureRegion`, remise à zéro par `beginDraw`), `quad(…)`, `triangles(…)` (interne, par `BatchGeometry2D.WriteTriangles`), le nine-slice, et `writeInstance` (mode `INSTANCED` : un quad devient une instance si ses quatre coins ont la même couleur et la même région). Constante `VERTEX_BYTES`.
- **Qui écrit `SPRITE`** : `Animation2DRenderer`, `MeshRenderer` (dont `Text`), `Shape2DRenderer`, `TileMapRenderer`, `ImageLayerRenderer`, `SVGRenderer` (mode texture), `DebugDraw2D`, `Cutout2D`, `OcclusionImage`.
- **Entités** : `SpriteComponent` (un `Renderer` quelconque, `setColor`), `AnimationComponent` (`Animation2DRenderer`, `setVisible`) ; Lua : sous-objets `sprite` et `animation` (`entities/internal/EngineEntityScripting`).
- **Temps** : `scheduling` (`Scheduler`, `Cooldown`, `IClock`) ; modèles proches sans GL : `ScreenFade2D` (`scenes/transition`), `Shaking2D`.
- **Dans les jeux** : Historia a `HitFlash` (clignote tant que le joueur est invincible, période réglable, coloré la première moitié ; appliqué par `PlayerSprite` à un `Animation2DRenderer("texture2D")` avec `setTint`, donc en rouge qui multiplie) et son test `HitFlashTest`. Dualz veut un flash d'une durée : tank 0,1 s (sprite), chiffre des vies 0,2 s (un `Text`, dont le jeu change la couleur).
- **Tests de la zone** : `BatchFormatTest`, `DrawBatch2DTest` (régions écrites avec chaque sommet et remises à zéro par `beginDraw` : le modèle des tests du flash), `DrawBatch2DGLTest` (kit : programmes du moteur conformes à leur format), `Animation2DBatchGLTest` (kit, teintes), `tools/stress.py` (seuils de `renderCpuMs` : `rect-16k`, `rect-128k`, `mix-16k`).
- **Formats de projet** : hors du moteur, seuls les formats d'essai de `DrawBatch2DGLTest` déclarent des formats de lot (le manuel réutilise `BatchFormats.LIGHT`, non touché).
- **Ailleurs** : Phaser 4 a un mode de teinte « fill » à côté de « multiply » ; Godot et Unity passent par un shader dédié avec une quantité. Un mélange partiel vers le blanc rend un sprite noir gris : la quantité doit pouvoir valoir 1.

## Décisions
- Couleur de flash (sRGB) et quantité dans quatre octets normalisés : RGB = couleur, A = quantité. Quantité 0 = dessin inchangé.
- Formule, dans le fragment shader, avant `lit2D` : `rgb = mix(rgb, couleur du flash, quantité)`, alpha inchangé ; la couleur passe par `colorIn` comme les couleurs de sommets.
- La valeur se donne au lot comme la région : un état du dessin en cours (`DrawBatch2D.flash(rgba)`, remis à zéro par `beginDraw`), pour ne pas changer la signature de `vertex` ni de `quad`.
- Un format de projet « aux valeurs de `SPRITE` » doit ajouter l'attribut : changement cassant accepté (aucun alias).
- La fonction GLSL du mélange est dans un fichier de `shaders/utils/`, remplaçable par une source plus haute, comme `colorSpace.glsl`.
- Le mélange se fait dans l'espace de couleur du dessin, comme la teinte : aux quantités 0 et 1 l'image est la même en `GAMMA` et en `LINEAR`, entre les deux elle diffère un peu (à écrire dans `limites.md`).
- Le mélange suppose le mode `EBlendMode.ALPHA` (défaut) : avec `PREMULTIPLIED`, la couleur du flash n'est pas multipliée par l'alpha et les bords transparents s'éclaircissent (à écrire dans `limites.md`).

## Étapes
Une étape = un commit. Aucune ne se fusionne seule : les étapes 1 et 2 changent le format commun sans rien montrer, les suivantes en dépendent.
1. **Format du lot et shaders** : attribut de flash dans `SPRITE` et `SPRITE_INSTANCED`, `DrawBatch2D.flash`, toutes les écritures de `SPRITE`, `writeInstance` (même flash aux quatre coins), shaders du lot. Tests sans GL : taille et attributs des formats, valeur écrite par `vertex`, `quad` et `triangles`, remise à zéro par `beginDraw`. Mesure avant et après : `python tools/stress.py` (cas `rect-16k`, `mix-16k`, `rect-128k`), seuils relevés seulement si la mesure le demande, écart noté au bilan.
2. **Renderer** (`graphics/renderer`) :
   - État du flash dans `Renderer`, à côté de la teinte : `protected final setFlashColor(Color4f, float quantité)` (couleur copiée, quantité bornée à [0, 1], `NaN` refusé), valeur `mlFlash` (`ShaderUniforms.FLASH`, vec4 : couleur sRGB et quantité) envoyée comme `mlTint`, ajoutée à `BATCH_HANDLED_VALUES`.
   - `texture2DF.glsl` applique le mélange (même fichier de `shaders/utils/` que le lot). Un programme sans l'uniform ignore le flash, comme la teinte.
   - `Renderer.batchFlash()` : le flash du renderer si le programme de son matériau a l'uniform `mlFlash` (repéré comme `Material.batchReadsColor`), 0 sinon : un dessin de couleur ou un texte garde par le lot l'image de son dessin seul.
   - Interface publique `IFlashable` (`setFlash(Color4f couleur, float quantité)`, `clearFlash()`), implémentée par `Animation2DRenderer` et `RectangleRenderer` ; `RectangleRenderer.setTint`/`getTint` publics, comme `Animation2DRenderer`. Un renderer d'un jeu peut l'implémenter (`setFlashColor` est `protected`).
   - Tests : sans GL, bornes et copie de la couleur ; test GL du kit (dans `Animation2DBatchGLTest` ou à côté) : lot = dessin seul au pixel près pour les quantités 0, 0,5 et 1 ; blanc exact à quantité 1 sur un texel sombre, alpha gardé (texel transparent resté transparent) ; teinte puis flash ; sprite flashé sous une lumière noire resté noir, et flashé avec la réception `NONE` ; rectangle texturé ; rectangle de couleur inchangé par `setFlash`.
3. **Temps** : `SpriteFlash` (`graphics/renderer/_2D`, `final`, sans GL, aucune allocation par tick) :
   - `play(couleur, secondes)` : quantité 1 pendant la durée, puis 0 ; `setCurve(ETweeningType, ETweeningBehaviour)` : la quantité descend de 1 à 0 sur la durée (`Tweening.Evaluate`, bornée à [0, 1]) ; `null` = constante (défaut).
   - `blink(couleur, période)` : jusqu'à `stop()` ; `blink(couleur, période, secondes)` : pendant la durée. Coloré la première moitié de chaque période, dès le premier tick.
   - `stop()` (quantité 0 tout de suite), `update(secondes)`, `isActive()`, `amount()`, `color()` (à ne pas modifier), `applyTo(IFlashable)`.
   - Un `play` ou un `blink` pendant un autre le remplace ; durée ou période ≤ 0, négative ou non finie = `IllegalArgumentException`.
   - Tests `SpriteFlashTest` : les cas de `HitFlashTest` d'Historia (quatre clignotements en une seconde à 0,25 s de période, seconde moitié normale, nouveau départ au premier clignotement, `stop`), flash d'une durée fini au bon tick, courbe aux instants clés, remplacement, aucune allocation.
4. **Entités et Lua** (`entities`) :
   - `FlashComponent` (`final`) : tient un `SpriteFlash` (`flash()`), `play`/`blink`/`stop` qui le délèguent ; dans son `update(secondes)`, l'avance puis l'applique au renderer de chaque `SpriteComponent` et `AnimationComponent` de son entité qui est `IFlashable` (parcours de `Entity.components()`, sans allocation) ; `onRemoved` remet leur quantité à 0. Il s'ajoute après les composants de dessin ou avant, sans importance : le dessin vient après la passe.
   - Lua (`entities/internal`) : déclarable `flash` (sans champ obligatoire) et sous-objet `self.flash` : `play(couleur, secondes)`, `blink(couleur, période[, secondes])`, `stop()`, `isActive()` ; couleur `"#rrggbb"` en sRGB, lue par l'outil que `LightDeclaration` utilise déjà (à mettre en commun) ; durée ou couleur refusée = erreur du script à sa ligne.
   - Tests : `FlashComponentTest` (les deux sortes de composants de dessin, composant d'un autre renderer ignoré, retrait, entité hors de la zone active gelée), `ScriptFlashTest` (déclaration, appels, erreurs).
5. **Démo** (lire `demo/CLAUDE.md` avant) : voir « Démo » ci-dessous. Tests : `Sprites2DTest` complété (la zone se lance, une touche lance un flash lu par `SpriteFlash.isActive`), `LuaPlatformerTest` complété (mannequin frappé : son flash est actif, puis fini). Vérification en jeu, une fois, sur ce commit ou le dernier : `python tools/scenario.py "scene Sprites2D" wait-loaded …` jusqu'à la zone `flash` (prévenir l'utilisateur), `leakcheck Sprites2D`. Références d'images de `LuaPlatformer2D` : relancer ses tests d'images ; si une image change, régénérer les deux séries (`python tools/references.py`, `docs/tests.md`) et le dire au bilan.
6. **Manuel, docs, notes pour les jeux** : voir « Documents à mettre à jour à la fin ». `python tools/manual.py build` une fois, `python tools/coverage.py` (plancher relevé si les tests ajoutés le permettent). **Ne pas lancer `python tools/install.py`** : le moteur d'un jeu est mis à jour par le jeu lui-même.

## Démo
- **`Sprites2D`, zone `flash`** (`scenes/sprites/FlashZone`, `public final`, déclarée dans `DemoScenes` par `.zone("flash", …)`, 100 caractères au plus ; `docs/architecture/demo.md`) : trois chevaliers animés et un rectangle texturé, chacun avec son texte du monde. Une touche de la zone (libre dans `Sprites2D`, ni F1 ni Page Up ni Page Down, écrite dans l'aide) relance les quatre : flash blanc de 0,15 s, clignotement rouge de 1 s à 0,2 s de période, flash blanc qui s'estompe en 0,5 s (courbe), flash du rectangle texturé. Un chevalier au moins passe par un `EntityWorld` et un `FlashComponent`, les autres par `SpriteFlash.applyTo`. Ressources GL libérées dans `unload` de la zone.
- **`LuaPlatformer2D`** : `resources/scripts/demo/platformer/dummy.lua` déclare `flash` et appelle `self.flash:play("#ffffff", 0.1)` dans son `onHit`. Le joueur et l'ennemi gardent leur clignotement par `setVisible`.
- **Manuel** : région `flash` ajoutée à l'exemple `KnightAnimations` (`manual/examples`, testé par `KnightAnimationsTest` : le flash lancé est actif puis fini).

## Documents à mettre à jour à la fin
- `docs/architecture/rendu-lot-2d.md` (formats, `flash`), `rendu-materiaux.md` (valeur du renderer), `animations.md`, `entites.md`, `scripts-entites.md` selon les étapes.
- `docs/tests.md` (nouveaux tests), `docs/limites.md` (ce que le flash ne couvre pas), `docs/decisions.md` (flash avant la lumière, valeur dans le format commun).
- `docs/current.md` : puce « Flash par sprite » supprimée.
- Manuel (`docs/manuel.md`) : section « Flash » après « Tint » dans `manual/en/guides/animations.md` (`setFlash`, `SpriteFlash`, `FlashComponent`, extrait `[[example:KnightAnimations#flash]]`, une ligne sur Lua), et la phrase de « Tint » corrigée (la teinte multiplie : elle ne donne pas de flash blanc) ; même chose dans `manual/fr/guides/animations.md`, puis `python tools/manual.py stamp manual/fr/guides/animations.md`. La page de l'API Lua est générée.
- `docs/limites.md`, à vérifier avant d'écrire : `SpriteComponent.setColor` semble sans effet sur un rectangle du programme `texture2D` (il ne lit pas `color`) ; si c'est confirmé, l'inscrire dans la section « Entités » comme *(bug relevé)*, sans le corriger ici.
- Notes pour les jeux, marquées « (moteur, branche `feature/sprite-flash`) » : `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md`, section « Animations » (remplacer `HitFlash` et son test par `SpriteFlash.blink` lancé avec la durée d'invincibilité ; le rouge qui multiplie reste possible par `setTint`) ; `C:\Autres\Projet\Dualz\docs\notes-moteur.md`, nouvelle section « Flash » (tank : `FlashComponent.play`, 0,1 s ; chiffre des vies : un `SpriteFlash` lu par le jeu, qui change la couleur de son `Text`). Seules écritures dans les dépôts des jeux.
- Règle générale à écrire : le moteur ne met jamais à jour le moteur installé d'un jeu, c'est la discussion du jeu qui lance `python tools/install.py` quand elle veut un ajout. `CLAUDE.md` le dit (« Build et vérification ») ; corriger ce qui dit le contraire dans `docs/debug-tools.md` (« Installer le moteur dans le dépôt Maven local ») et `docs/architecture/structure.md` (« Jeux hors du dépôt »). Chaque note laissée à un jeu dit que l'ajout demande de réinstaller le moteur.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Désaturation, flash des formes vectorielles, des textes, des SVG et des tranches de carte : `docs/limites.md`.
- Flash d'une partie seulement des dessins d'une entité (`FlashComponent` les prend tous), teinte et flash d'un effet ponctuel (`EffectOptions`) : `docs/limites.md`.
- Le lien entre un coup reçu et le flash reste au jeu (son `onHit`) : le moteur n'impose aucune règle.
- Flash de l'image entière : objectif « Chaîne d'effets plein écran » de `docs/current.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 et 2 (format commun du lot, gros fichier `DrawBatch2D`, chemins directs en octets, shaders) : Fable 5.2, effort `high`.
- Discussion A, étapes 3 à 6 (classes sans GL, composant, Lua, démo, manuel, docs) : Sonnet 5.6, effort `medium`.
- Discussion B (`/pr-ml`) : Opus 5.6, effort `high` (relire un diff qui touche le format commun du lot).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/flash-par-sprite.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/sprite-flash`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Sprites2D`, zone `flash` : flash blanc net sur les parties sombres du chevalier, contour transparent intact, clignotement régulier, flash qui s'estompe ; scène `LuaPlatformer2D` : le mannequin flashe en blanc quand l'épée le touche).
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/sprite-flash`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Discussion A, sur Opus 5.6 du début à la fin (choix de l'utilisateur). Branche `feature/sprite-flash`, un commit par étape.

### Fait
Les six étapes, comme écrites : format commun (40 octets par sommet, 72 par instance), `IFlashable`, `SpriteFlash`, `FlashComponent` et Lua, zone `flash` de `Sprites2D`, mannequin de `LuaPlatformer2D`, exemple et pages du manuel, docs, notes pour Historia et Dualz (non commitées dans leurs dépôts).

### Écarts et ajouts
- **`SVGRasterizer` envoie un flash nul** : il dessine avec le programme `texture2D` sans passer par un `Renderer`, une image SVG aurait gardé le flash du dernier sprite. Test : `SVGTextureGLTest.theFlashOfASpriteIsNotInTheImages`.
- **`FlashValue`** (interne au package) : l'uniform tient les mêmes valeurs sur 8 bits que les sommets, sinon seul et en lot différaient d'un niveau.
- **`ScriptColors`** : lecture de `"#rrggbb"` sortie de `LightDeclaration`.
- **`FlashComponent` ne touche pas aux renderers tant que rien ne flashe** : un flash posé à la main par le jeu reste.
- **Seuil `rect-128k` de `tools/stress.py`** : 38,0 → 42,0 ms (mesure à 37,98, de 37,3 à 38,7 : au ras de l'ancien seuil).
- `SpriteComponent.setColor` sans effet sur un rectangle `texture2D` : confirmé par lecture du code seulement, inscrit dans `limites.md` comme *(bug relevé)*.

### Mesure du lot (`tools/stress.py --repeat 3`, `renderCpuMs` médian, avant → après)
`rect-16k` 2,47 → 2,41 ; trié 1,96 → 1,93 ; 10 % 1,05 → 1,06 ; `rect-128k` 36,11 → 37,98 (+5 %) ; 10 % 20,69 → 19,08 ; `mix-16k` 2,96 → 3,06 (+3 %) ; trié 2,84 → 2,87 ; 10 % 1,54 → 1,60 ; 10 % trié 1,46 → 1,52. Tous sous leurs seuils d'avant.

### Vérifié
- Suite complète (`mvn -o -q test`) sur `d8f59397`, dernier commit de code : 5 281 tests, 0 échec, 24 ignorés ; références d'images comprises, aucune à régénérer. Les commits suivants ne changent que les docs, le manuel et un seuil de `tools/stress.py`.
- En jeu sur `d8f59397` (`scenario.py`, temps ralenti, une capture) : les quatre flashs de la zone `flash` vus en cours, transparence gardée ; `leakcheck Sprites2D` sans fuite ; 0 erreur, 0 avertissement. `LuaPlatformer2D` n'a pas été ouverte : son mannequin est vérifié sans fenêtre par `LuaPlatformerTest`.
- `python tools/manual.py build` (deux langues, strict) et `python -m unittest discover -s tools/tests` (216 tests) : verts.
- `tools/stress.py` n'a pas été relancé après le nouveau seuil.
- Couverture : 91,7 % des lignes (67 947 / 74 062), plancher gardé à 91.

### À vérifier à la main
- `Sprites2D`, `zone flash`, touche F : flash blanc net sur les parties sombres du chevalier, contour transparent intact, clignotement rouge régulier (cinq en une seconde), flash qui s'estompe, rectangle texturé blanc.
- `LuaPlatformer2D` : le mannequin flashe en blanc quand l'épée le touche.
