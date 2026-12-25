# Plan — Bloom 2D et scène d'acceptation des effets

**Statut : validé.**

Dernier objectif du gros point « Effets 2D : post-traitement » (`docs/current.md`). À sa fusion, `current.md` est vide : le point suivant (« Options et menus du jeu », `later.md`) se discute avant d'y entrer.

Décisions prises :
- Le bloom lit la **surface de vue 8 bits** avec un seuil sous 1 ; la surface de vue en flottants sort de ce point (gros point de `later.md`).
- La **base publique `ScreenEffect2D` est étendue** (surfaces de travail réduites, passes routées, seconde image lue) ; `BloomEffect2D` est écrit dessus, comme un jeu l'écrirait.
- La scène d'acceptation est une **nouvelle scène de la démo, `Effects2D`** (groupe `RENDERING_2D`, sorte `TESTBED`), un **tableau automatique** (rien à jouer) ; le bloom a aussi sa zone dans `ScreenEffects2D`.
- Les passes d'un effet se décrivent par une **accroche appelée à chaque frame**, `route(pass, route)`.
- Le seuil du bloom compare **la plus forte composante** de la couleur.
- L'**allocation par frame** d'un paramètre d'effet qui change est retirée dans ce point.

## Pour démarrer
- Lire : `docs/architecture/effets-ecran-2d.md` (entier), `docs/architecture/rendu-couleur.md`, les sections « Effets plein écran 2D » de `docs/limites.md` et de `docs/decisions.md`, `demo/CLAUDE.md`, `docs/architecture/demo.md` (zones, `DemoScenes`), les points 7, 14 et 16 de `docs/bonnes-pratiques.md` avant tout type public, `docs/manuel.md` avant l'étape du manuel.
- Branche de sujet depuis `dev` : `feature/bloom-2d`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).

## Contexte : ce qui existe
Paquet `mightylib/src/main/java/io/github/mightycode/mightylib/graphics/renderer/_2D/screeneffect/` :
- `ScreenEffects2D` (chaîne d'une scène). `run()` : plan des passes (`ScreenEffectPasses.build`), viewport mis **une fois** à la taille de la surface de vue, chaque passe liée à sa cible puis `effect.draw(index, source)`. Deux surfaces de chaîne au plus (`first`, `second`), **de la taille et du format de la surface de vue**, filtre linéaire, sans profondeur.
- `ScreenEffectPasses` (sans GL, testé par `ScreenEffectPassesTest`) : la première passe lit la vue, la dernière y écrit, ping-pong entre les deux ; passe unique = copie.
- `ScreenEffect2D` (abstraite, extensible) : accroches `passes()`, `linear()`, `prepare(pass)`, `update(secondes)` ; `draw` met **une seule** texture (`setMainTexture(source)`), mélange `EBlendMode.NONE`, `mlTexelSize` = texel de l'image lue. Passe = `graphics/renderer/internal/FullScreenPass`.
- `BlurEffect2D` : modèle d'un effet linéaire à plusieurs passes. `ScreenEffectParameter` : `number`, `vector`, `color`, `lut`, réglages (`ScreenEffectPreset`), fondus, réglables.
- GLSL : `assets/mightylib/shaders/utils/screenEffect.glsl` (`mlScreen`, `screenIn`, `screenOut`, `mlIntensity`, `mlTexelSize`, `mlPass`).

Défauts précis :
1. Un bloom demande des surfaces **réduites** (pyramide), des passes qui écrivent ailleurs que dans l'image de la chaîne, un mélange additif, et une passe finale qui lit **deux** images (l'entrée de l'effet et le flou) : rien de cela ne s'écrit sur la base publique.
2. `ScreenEffectParameter.send()` fait `value.setObject(sentNumber)` : un `Float` neuf par paramètre changé et par frame (`ShaderValue` tient un `Object` ; `Shader.java` vers la ligne 440 relit `getObjectTyped(Float.class)`). Le critère de fin de `current.md` demande zéro allocation par frame une fois stable, fondu compris.
3. Surface de vue `SRGB8_ALPHA8` (`FrameBuffer`, `VirtualSceneRenderer`) : une couleur éclairée au-dessus de 1 sature. Les deux modes de couleur y stockent la même chose (sRGB encodé : `GAMMA` écrit brut, `LINEAR` laisse la carte encoder par `GL_FRAMEBUFFER_SRGB`). Une surface `RGBA16F` n'encode ni ne décode : il faudrait une fonction de sortie dans tous les shaders de fragment 2D (moteur et jeux), un des deux modes y perdrait son mélange actuel, et la passe finale, `screenIn` et les références d'images changeraient. **Hors de ce point.**

Modèle retenu, connu ailleurs (ne rien recopier) : pyramide réduire/agrandir de Jimenez (Call of Duty: Advanced Warfare), reprise par Unity, EEVEE et LearnOpenGL (« Phys. Based Bloom ») : première passe = seuil + réduction de moitié, réductions successives avec un filtre large, remontées avec un filtre 3 × 3 ajoutées au niveau du dessus, puis ajout à l'image. Unity donne le seuil en valeur gamma et compare la plus forte composante. Les « lucioles » (moyenne de Karis) sont un problème du HDR : sans objet sur 8 bits.

Tests existants : `ScreenEffectPassesTest`, `ScreenEffectParameterTest`, `ScreenEffectFadeTest`, `ScreenEffectTweaksTest`, `ScreenEffectsCommandsTest`, kit `ScreenEffects2DGLTest`, manuel `AmbianceRoomTest`, démo `DemoScenesTest`, fumée `DemoScenesSmokeGLTest`. Méthode des tests « sans allocation » : celle de `Animation2DBatchGLTest`.

## Décisions
- **Seuil sur 8 bits** : `threshold` donné en valeur sRGB (0 à 1, défaut 0,8), comparé à la plus forte composante (un néon rouge pur a une luminance de 0,21 : il ne brillerait jamais) ; genou doux `knee`. Le calcul se fait en linéaire (`linear()` vrai, comme le flou).
- **Taille virtuelle** : le halo est en pixels du jeu, agrandi avec l'image (`current.md`). Un halo lisse à la taille de la fenêtre reste la limite « Taille de la fenêtre » de `limites.md`.
- **Surfaces de travail d'un effet** : déclarées par l'effet avec une échelle, au format de la surface de vue, filtre linéaire, bord en clamp, sans profondeur ; créées à la première frame où l'effet dessine, refaites si la taille ou le format de la vue change, libérées quand l'effet quitte sa chaîne ou que la chaîne est libérée ; comptées par `surfaceCount()`.
- **Routage par passe, par une accroche appelée à chaque frame** (comme `passes()` et `prepare`) : source, cible, mélange, images de plus. Sans redéfinition : le comportement actuel, aucun effet existant ne change. Un effet qui route n'écrit l'image de la chaîne **que dans sa dernière passe** (son entrée reste lisible jusque-là, sans troisième surface de chaîne) ; sinon ERROR `gl` une fois et effet sauté.
- **Le bloom est un effet comme un autre** dans l'ordre du jeu ; le manuel conseille de le placer avant l'étalonnage. L'interface y échappe par `apply()`.
- **Nombre de niveaux continu** : `spread` est un nombre (1 à 6, défaut 4), la part fractionnaire pèse le dernier niveau : un fondu de réglage ne saute pas.

## Étapes (un commit chacune)

### 1. Flottants des uniforms sans allocation — fusionnable seule
- `graphics/shader/ShaderValue.java`, `Shader.java` : une valeur de type `Float` se pose et se lit sans boîte (`setFloat(float)`, `getFloat()` ; `setObject(Float)`, `hasSameValue`, `copyValueFrom`, `copy` gardent leur sens ; version changée seulement quand la valeur change, comme aujourd'hui). `ScreenEffectParameter.send()` passe par là (nombre et mélange de table).
- Tests : test de `ShaderValue` (égalité, version, copie par les deux chemins) ; dans `ScreenEffectParameterTest` ou le kit, un fondu de réglage dessiné sur N frames n'alloue rien (méthode de `Animation2DBatchGLTest`).
- Retirer la ligne « Allocation » de `limites.md` (« Effets plein écran 2D »).

### 2. Base publique : surfaces de travail et passes routées
- Nouveaux types publics du paquet (statut du paquet, `final`, Javadoc) : `ScreenEffectSurface` (poignée d'une surface de travail : échelle, largeur et hauteur une fois créée) et `ScreenEffectRoute` (objet réutilisé, rempli par l'effet pour une passe).
- `ScreenEffect2D` : `protected final ScreenEffectSurface surface(float scale)` (à la construction ; échelle dans ]0 ; 1], taille = vue × échelle arrondie au-dessus, 1 au moins) ; accroche `protected void route(int pass, ScreenEffectRoute route)` (la base ne fait rien). `ScreenEffectRoute` : lire l'entrée de l'effet ou une surface de travail (défaut : le résultat de la passe d'avant), écrire dans une surface de travail (défaut : l'image de la chaîne), mélange (`EBlendMode`, défaut `NONE`), image de plus sur un uniform et une unité (entrée de l'effet ou surface de travail).
- `ScreenEffectPasses` : le plan porte, par passe, source, cible, mélange et images de plus ; l'entrée d'un effet routé est gardée jusqu'à sa dernière passe ; règle « dernière passe seulement » vérifiée ici (sans GL). `ScreenEffects2D.run()` : viewport **par passe** à la taille de la cible, mélange par passe, surfaces de travail créées, refaites et libérées avec les règles ci-dessus, tout rendu dans le `finally` existant. `mlTexelSize` reste le texel de l'image lue ; ajouter dans `utils/screenEffect.glsl` de quoi lire une image de plus avec le même clamp au bord.
- Commande `effects` et `stats` : surfaces de travail comptées (`docs/debug-tools.md`).
- Tests : `ScreenEffectPassesTest` (plan d'un effet routé seul, en tête, au milieu et en fin de chaîne ; entrée gardée ; écriture de la chaîne avant la dernière passe refusée ; effet non routé inchangé) ; kit `ScreenEffects2DGLTest` (un effet de test à une surface à ½ : tailles, viewport rendu, surface refaite au changement de taille, libérée à la sortie de la chaîne, aucune fuite) ; `ApiStatusTest`, `PublicJavadocTest`, `ExtensionFieldsTest` passent.

### 3. `BloomEffect2D`
- `BloomEffect2D` (`final`, `NAME = "bloom"`), shader `EngineResources.SCREEN_BLOOM` (`shaders.json`, lot du moteur, comme `SCREEN_BLUR`), un fichier de fragment à étapes par `mlPass` ou uniform d'étape.
- Paramètres (tous réglables et en fondu) : `threshold` (0 à 1, 0,8), `knee` (0 à 1, 0,5), `strength` (0 à 4, 1 ; multiplié par l'intensité de la base), `spread` (1 à 6, 4), `tint` (couleur, blanc).
- Passes pour N niveaux (2N) : seuil + réduction de l'entrée vers le niveau 1 ; réductions jusqu'au niveau N ; remontées en additif du niveau i+1 vers le niveau i ; dernière passe : entrée + niveau 1 × `strength` × `tint` dans l'image de la chaîne. Sauté (`passes()` à 0) si `strength` × intensité est nul. Niveaux bornés pour qu'aucun ne descende sous 2 pixels de côté.
- Tests sans GL : bornes, nombre de passes selon `spread`, saut. Kit `BloomEffect2DGLTest` : un pixel blanc sur fond noir éclaircit ses voisins et reste blanc ; un gris sous le seuil ne change rien (image identique) ; `strength` 0 : aucune passe ni surface ; ce qui est dessiné après `apply()` n'est pas touché ; même image en `GAMMA` et en `LINEAR` ; aucune allocation par frame, fondu compris.
- Mesure : coût GPU et CPU à 480 × 270 et à 1280 × 720 (commande `effects`), pour `architecture/effets-ecran-2d.md`.

### 4. Démo : zone du bloom et scène d'acceptation
- `demo/…/scenes/ScreenEffects2D.java` : zone `bloom` (dessins clairs et sombres, lumières, réglages du bloom au clavier, aide `DemoHelp`), déclarée dans `DemoScenes` par `.zone`.
- Nouvelle scène `Effects2D` (`EDemoGroup.RENDERING_2D`, `EDemoKind.TESTBED`), inscrite dans `DemoScenes`, raison dans la table `SEPARATE` de `DemoScenesTest` (les effets des sprites, des particules et de l'écran ensemble, mesurés à l'échelle d'un jeu), `DemoCamera.free`, aide F1. **Tableau automatique et déterministe** : le sol défile seul, des cibles flashent à intervalle, les émetteurs tournent ; touches pour changer d'ambiance en fondu, couper la chaîne, monter les compteurs (hors F1, Page Up, Page Down et touches de la caméra). Elle montre ensemble : sprites qui flashent (`FlashComponent`, teinte et flash d'un renderer), plusieurs émetteurs chargés de fichiers `.particles` et construits en code, marques posées sur un sol qui défile, chaîne d'effets qui passe d'un réglage à un autre en fondu (bloom compris), chaîne coupable (touche), interface hors des effets (`apply()`). Elle contient un **effet routé écrit par la démo** (accroches `surface` et `route` exercées comme par un jeu). Compteurs réglables (`tweak`) pour la mesure à l'échelle d'un jeu ; un texte donne passes, temps CPU et GPU.
- Ce qui se révèle impossible ou pénible par l'API publique : corrigé dans l'étape, ou inscrit dans `limites.md`.
- Tests : `DemoScenesTest`, fumée (`SmokeCases` si un cas particulier), `leakcheck` de `scenario.py`.

### 5. Manuel
- `manual/en/guides/screen-effects.md` : section du bloom (paramètres, place dans la chaîne, seuil sur 8 bits, halo en pixels du jeu) et section « effet à surfaces de travail ». Exemple testé dans `manual/examples` (bloom dans un réglage et effet routé d'un jeu), avec son test. Français : en lot avant une version (`docs/manuel.md`).

### 6. Documents, notes aux jeux, bilan
- Voir « Documents à mettre à jour ». Suite complète, `scenario.py`, `manual.py build`, une fois, sur ce dernier commit.

## Démo
Zone `bloom` dans `ScreenEffects2D` (groupe existant) ; la scène nouvelle `Effects2D` pour l'acceptation (croise sprites, particules, éclairage et effets : trop différente d'un groupe seul). Exemple du manuel : étape 5.

## Documents à mettre à jour à la fin
- `docs/architecture/effets-ecran-2d.md` : surfaces de travail, routage, `BloomEffect2D`, coûts mesurés, démo, tests. `docs/architecture/demo.md` : la zone et la scène. `docs/architecture/rendu-materiaux.md` si `ShaderValue` y est décrit.
- `docs/debug-tools.md` : commande `effects` (surfaces de travail).
- `docs/decisions.md` (« Effets plein écran 2D ») : bloom sur 8 bits et pourquoi la surface flottante est à part ; routage par accroche, dernière passe seule dans la chaîne.
- `docs/limites.md` : ligne « Allocation » retirée ; ajouter : seuil sur 8 bits (rien ne distingue un émissif d'un dessin clair éclairé, une lumière au-dessus de 1 sature), halo à la taille virtuelle, ce que la scène d'acceptation a révélé.
- `docs/later.md` (« Techniques de rendu ») : ligne « HDR + bloom » réécrite : surface de vue en flottants et tone mapping, avec le coût (fonction de sortie de tous les shaders 2D, mélange des modes `GAMMA`/`LINEAR`, passe finale, références) ; le bloom n'aura qu'à lever son seuil.
- `docs/tests.md` : nouveaux tests ; `tools/coverage_floor.json` relevé si la couverture monte.
- `docs/current.md` : vidé (le gros point est fini ; garder l'en-tête générique du fichier). Pages du manuel du système relues en anglais (fin de gros point).
- `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md`, section du post-traitement, marqué « (moteur, branche `feature/bloom-2d`) » : le bloom existe, comment l'essayer dans les deux ambiances (paramètres dans les réglages, place avant l'étalonnage), demande de réinstaller le moteur. Ne pas lancer `tools/install.py`.
- Supprimer ce plan (dans la discussion B).

## Hors périmètre
- Surface de vue en flottants, tone mapping : `later.md`, « Techniques de rendu ».
- Image d'émission à part (choisir ce qui brille dessin par dessin), émissif partiel d'un sprite : `limites.md` (« Éclairage 2D », « Émissif partiel » existe déjà).
- Effets à la taille de la fenêtre, chaîne d'une `WindowView`, accès Lua : lignes existantes de `limites.md`.

## Questions restantes
- Aucune. Les noms `ScreenEffectSurface`, `ScreenEffectRoute`, `surface(scale)` et `route(pass, route)` sont des propositions : l'implémentation peut les ajuster aux règles de `docs/bonnes-pratiques.md` (points 7 et 16) en le disant dans le « Bilan ».

## Bilan
Discussion A, branche `feature/bloom-2d`, toutes les étapes sur Opus 5.6 (demande de l'utilisateur).

### Fait
- `ShaderValue` sans boxing ; surfaces de travail et routage d'un effet (`surface`, `route`, `ScreenEffectSurface`, `ScreenEffectRoute`) ; `BloomEffect2D` sur la base publique ; zone `bloom` et scène `Effects2D` ; manuel anglais (bloom, effet à surfaces de travail, exemple `Dream`) ; docs et note pour Historia.

### Écarts au plan et précisions
- Le genou est **au-dessus** du seuil : rien au seuil ou en dessous ne brille, tout brille à `seuil + genou × (1 − seuil)`.
- Les niveaux sont divisés par l'étalement : le halo s'élargit sans s'éclaircir, et ne sature pas sur 8 bits.
- La première réduction seuille 16 pixels exacts un à un : un pixel isolé brille.
- API ajoutée en plus : `ScreenEffect2D.surfaces()`, `ScreenEffectSurface.isCreated()`, uniform `mlPassCount`. Surfaces créées seulement si une passe s'en sert, contenu gardé entre les frames.
- « Sans allocation » a demandé deux corrections hors du plan : messages de `FrameBuffer` construits seulement si le contrôle GL est allumé, requêtes de `GpuTimer` lues par adresse.
- Les touches T et P d'`Effects2D` ne changent pas les `tweak` (gardés dans `data/tweaks.txt` d'un lancement à l'autre) : ils ne donnent que le nombre de départ.
- Relevé pour `limites.md` : les réglages de `Light2D` rendent `Light2D`, pas la sorte de lumière.

### Vérifié
- Suite complète une fois (`python tools/coverage.py --check`, qui lance tous les tests, GL compris), sur `6dd99f0f` : 5 461 tests, 0 échec, 25 ignorés ; lignes couvertes 91,96 % (plancher 91, inchangé). Ensuite, seuls l'exemple `dreamF.glsl` (une branche en double) et des docs ont changé : `AmbianceRoomTest` relancé, 2 sur 2.
- `python tools/manual.py build` : anglais et français construits. La page française `screen-effects.md` est en retard sur l'anglaise (bandeau), à traduire en lot.
- En jeu (`scenario.py`), en `gamma` et en `linear` : `Effects2D` et zone `bloom`, 0 erreur, 0 avertissement ; `leakcheck` sans fuite sur `Effects2D` (deux modes) et `ScreenEffects2D` (une fois) ; captures comparées à l'œil, sans différence visible entre les modes.
- `Effects2D` à 1 000 chevaliers et 20 000 particules : 70 images par seconde, 0,8 ms par tick, 0,4 ms CPU par image. Coûts du bloom : `docs/architecture/effets-ecran-2d.md`.
- Sans allocation : mesuré par les tests du kit sur une chaîne (fondu, bloom), pas sur la scène `Effects2D` entière.
- Pas vérifié : autre carte que la RTX 4080.

### À vérifier à la main
- `ScreenEffects2D`, zone `bloom` (Page Down) : halo autour des enseignes et des pixels isolés, aucun autour des gris jusqu'à 0,80, blocs ternes qui brillent sous la lampe ; T/G seuil, Y/H force, U/J étalement ; 3 éteint le bloom.
- `Effects2D` : fondu entre `dusk` et `alarm` (E, ou toutes les 8 s) sans saut, C coupe la chaîne, texte et aide toujours nets, temps affichés ; T et P jusqu'à 1 000 chevaliers et 20 000 particules.
- Les deux avec `-Dmightylib.colorSpace=gamma` puis `linear`.

## Modèles recommandés
- Discussion A, étapes 1 à 3 (API publique durable, plan des passes, shader) : Fable 5.2, effort `high`.
- Discussion A, étapes 4 à 6 (scène de démo, manuel, docs) : Opus 5.6, effort `medium`.
- Discussion B (`/pr-ml`, gros diff relu au regard du plan) : Fable 5.2, effort `high`.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/bloom-2d.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/bloom-2d`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (zone `bloom` de `ScreenEffects2D` : halo autour des dessins clairs, rien sous le seuil, réglages au clavier ; scène d'acceptation : fondu entre les deux réglages, chaîne coupée, interface nette, temps affichés ; les deux modes `-Dmightylib.colorSpace`).
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/bloom-2d`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».
