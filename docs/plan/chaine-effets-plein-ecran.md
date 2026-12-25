# Plan — Chaîne d'effets plein écran

**Statut : validé.**

Objectif de `docs/current.md` : « Chaîne d'effets plein écran ». Le bloom et la scène d'acceptation sont l'objectif suivant, hors de ce plan.

Décisions prises :
- Une chaîne par scène, créée à la demande, libérée dans `unload()`.
- L'ordre des effets est celui de la liste du jeu ; une passe par effet.
- Par défaut la chaîne s'applique à la fin de la surface (interface comprise) ; un appel explicite du jeu entre le monde et l'interface l'applique plus tôt, et ce qui est dessiné après lui échappe aux effets.
- Des réglages nommés (jeu de valeurs des paramètres des effets) ; la chaîne passe de l'un à l'autre en fondu, deux LUT de même taille mélangées.
- Les effets tournent à la taille virtuelle.
- Une chaîne vide ne coûte rien : aucun FBO, aucune passe, image identique.
- `ScreenFade2D` reste tel quel ; la chaîne reçoit un effet « voile de couleur » avec un flash minuté.
- Réglages construits en code, ajustés par les tweaks et la commande de debug ; le fichier de réglages est une suite inscrite dans `later.md`.
- LUT en bande 2D (PNG), taille déduite de la hauteur ; le moteur fournit la bande neutre.
- Chaîne pour les scènes seulement ; `WindowView` noté dans `limites.md`.

## Pour démarrer
- Lire : `docs/current.md`, `docs/architecture/rendu-couleur.md`, `eclairage-2d.md` (modèle d'accès par scène et de mesure), `ressources-gpu.md` (`FrameBuffer`, pile), `transitions.md`, `api-publique.md` ; points 7, 14 et 16 de `docs/bonnes-pratiques.md` ; `demo/CLAUDE.md` avant de toucher une scène ; `docs/manuel.md` avant le manuel.
- Branche de sujet depuis `dev` : `feature/screen-effects-2d`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).

## Contexte : ce qui existe
Racine `S/` = `mightylib/src/main/java/io/github/mightycode/mightylib/`, `R/` = `mightylib/src/main/resources/assets/mightylib/`.

- **Surface de vue** : `S/graphics/renderer/_2D/VirtualSceneRenderer.java` (`final`, un par vue, créé dans `Scene` avant `launch` et dans `WindowView`) ; FBO à la taille virtuelle, `SRGB8_ALPHA8` + `DEPTH24_STENCIL8`. `Window.setVirtualSize` change la taille sans recréer la surface.
- **Frame d'une scène** (`S/scenes/Scene.java`) : `setVirtualScene()` (image de découpe, image de lumière, bind, viewport) ; le jeu dessine monde, interface et `ScreenFade2D.draw()` dans la même surface, sans frontière connue du moteur ; `setAndDisplayRealScene()` (vues de debug lumière/découpe, unbind, scissor coupé, `Window.beginFinalPass()`, passe finale, `DebugDraw2D`). Console et overlays des services : après, dans la fenêtre.
- **Passe finale** : shader `postProcessing` (`R/shaders/framebuffers/postProcessingV.glsl`, `postProcessingF.glsl`), `IColorService` et `PictureSettings` (réglage du joueur, persisté). `Scene.setFinalPassShader` remplace l'encodage sRGB et les réglages du joueur : les effets ne passent pas par lui.
- **Aucune abstraction de passe plein écran** : `PassRenderer`, privé dans `VirtualSceneRenderer`, et `postProcessingV.glsl` (NDC, sortie `texCoords`) sont le point de départ.
- **`FrameBuffer`** (`S/graphics/renderer/_2D/FrameBuffer.java`, `IRenderTextureBindable`) : formats `SRGB8_ALPHA8`, `RGBA8`, `RGBA16F`, `R8` ; pas de redimensionnement (recréer) ; pile dans `GLContext` (un FBO resté lié = erreur dans `beginFinalPass`) ; bind et unbind vident le lot 2D mais ne touchent pas au viewport.
- **Modèle d'accès à reprendre** : `Scene.enableLighting2D()` / `lighting2D()` (`null` avant, défaut `null` dans `IView`), accès internes par `LightAccess` / `AccessSlot` ; `Lighting2D.render()` pour la sauvegarde du viewport et du scissor, `GpuTimer` et `stats()` ; commande `light` (`LightGenCom`). `WindowView` n'a ni éclairage ni découpe.
- **Tremblement** : sur la caméra (`ShakeCamera2DComponent`, `Shaking2D.value(out)` sans allocation), pas sur l'image.
- **`ScreenFade2D`** (`S/scenes/transition/`) : machine à états sans GL (`alpha()` public), quad dessiné dans la surface là où le jeu appelle `draw()`.
- **Ressources** : shaders déclarés dans `shaders/shaders.json`, chargés par `R/batchs/mightylib.batch` ; `Material` (`addShaderValue`, `setMainTexture`, `setTextureChannel`, `ShaderValue.markChanged()` sans allocation) ; ni texture 3D ni LUT ; une texture de données se déclare `"colorSpace": "linear"` dans `textures.json` ; modèle de fichier rechargeable : `ParticleEffectData` / `ParticleEffectLoader` / `ParticleEffectReader`.
- **Besoin d'Historia** (`documents/04-direction-artistique.md`, `06-besoins-moteur.md` point 7) : deux ambiances (étalonnage neutre ou rouge, vignette légère ou serrée qui bat au rythme de la musique), fondu entre les deux, flash, fondu au noir, option du joueur qui réduit l'intensité de l'étalonnage. Dualz ne demande rien sur l'image entière. Les deux `docs/manques-moteur.md` sont vides.
- **Tests de la zone** : `FrameBufferGLTest`, `ScreenFade2DTest`, `ScreenFade2DGLTest`, `Lighting2D*GLTest`, `ScaleModeGLTest`, `EngineShadersGLTest`, `PictureSettingsTest`, `ColorCommandsTest`, `LightCommandsTest`, `ReferenceImagesGLTest` (trois séries, passe finale comprise) ; garde-fous `ApiStatusTest`, `PublicJavadocTest`, `ExtensionFieldsTest`, `ExtensibleClasses`.

## Décisions
- **Accès** : `Scene.enableScreenEffects2D()` (rappelé = la même chaîne) et `screenEffects2D()` (`null` avant), défaut `null` dans `IView` ; même forme que l'éclairage.
- **Noms** (proposés) : `ScreenEffects2D` (la chaîne), `ScreenEffect2D` (base d'un effet, extensible, inscrite dans `ExtensibleClasses`, sans champ `protected`), `ScreenEffectPreset` (un réglage). Évités parce qu'ils veulent dire autre chose ailleurs : « Volume », « Profile », « Environment », « Glow ».
- **Ordre** : celui de la liste du jeu. Une passe par effet (plusieurs pour un effet qui en déclare, comme le flou). Pas de shader unique fusionné : à 480 × 270 une passe traite environ 130 000 pixels.
- **Interface** : appel explicite (`apply()` de la chaîne) entre le monde et l'interface ; sans appel, la chaîne s'applique à la fin de la surface. Un second appel dans la même frame est une erreur journalisée, sans effet.
- **Réglages** : chaque effet déclare ses paramètres (nom, type interpolable : nombre, vecteur, couleur, texture de LUT) ; un réglage donne des valeurs à des paramètres ; `transitionTo(réglage, secondes)` interpole depuis les valeurs courantes. Un paramètre changé à la main par le jeu à chaque frame reste possible (vignette qui bat avec la musique). Deux LUT de tailles différentes : `Warn` et bascule sans fondu.
- **Temps** : le fondu avance au tick, sur une horloge réglable (comme `ScreenFade2D.setClock`), jamais au dessin (`redrawWindow` redessine hors boucle).
- **Taille** : virtuelle ; les surfaces de la chaîne suivent la taille de la surface de vue et sont recréées quand elle change.
- **Chaîne vide ou inactive** : aucune surface créée, aucune passe ; un effet d'intensité 0, coupé ou dont le shader n'est pas chargé est sauté (le shader de repli masquerait l'image). Les images de référence ne changent pas.
- **Espace de couleur par effet** : déclaré par l'effet (étalonnage, vignette et voile sur les couleurs encodées sRGB ; flou en linéaire). Passes dessinées en `EBlendMode.NONE`, textures lues en clamp.
- **Format de la surface non supposé** : la chaîne lit le format de la surface de vue pour créer les siennes (le bloom la passera en flottants).
- **Effets du moteur** : étalonnage par LUT, vignette, voile de couleur (flash, fondu), flou, inversion, tremblement d'image ; écrits avec la base publique, comme un effet d'un jeu.
- **`ScreenFade2D` inchangé** : il marche sans chaîne et couvre l'interface quand le jeu le dessine après elle. Le voile de couleur de la chaîne mélange l'image vers une couleur (un flash blanc est impossible en multipliant) : intensité réglable, que le jeu peut lier à `fade.alpha()`, et `flash(couleur, secondes)` qui retombe seul, au tick.
- **Réglages en code** : pas de type de ressource dans ce plan. L'API est écrite pour qu'un fichier la remplisse plus tard (paramètres désignés par un nom, effets désignés par un nom dans la chaîne).
- **LUT** : bande 2D de N tranches de N × N (256 × 16, 1024 × 32…), N lu sur la hauteur, une largeur différente de N × N est refusée (`ResourceException`) ; texture déclarée `"colorSpace": "linear"` dans `textures.json` (ses valeurs ne sont pas décodées), une LUT déclarée `srgb` donne un `Warn` ; appliquée aux couleurs encodées sRGB, donc fabricable en colorant une capture du jeu avec la bande neutre dans un logiciel d'image ; interpolation entre deux tranches dans le shader. Bande neutre : construite en code (texture du moteur) et exportable en PNG par la commande de debug. Intensité de l'étalonnage : paramètre de l'effet (option d'accessibilité d'Historia).
- **Pas d'accès Lua du moteur** à la chaîne : un jeu l'appelle depuis son propre module de script (Historia : `room.setAmbiance`).
- **Commande de debug au niveau `DEV`** seulement ; le moteur ne persiste aucun réglage d'effet (l'option d'intensité du joueur est reliée par le jeu).
- **`WindowView` sans chaîne** : la chaîne ne dépend que de la surface de vue et de son contexte GL, pas de `Scene`, pour pouvoir y être branchée.

## Étapes
1. **Passe plein écran et chaîne** : passe plein écran interne réutilisable tirée de `PassRenderer` ; `ScreenEffects2D`, `ScreenEffect2D`, accès par `Scene` ; application à la fin de la surface ou à l'appel explicite ; surfaces créées à la première frame active, recréées au changement de taille, libérées dans `unload()` ; vues de debug lumière/découpe dessinées après la chaîne ; inversion comme premier effet.
   - Après la chaîne, le jeu continue de dessiner (interface) dans une surface qui porte le résultat, avec profondeur-stencil et réception de lumière inchangées : voir « Questions restantes ».
   - Tests sans GL : ordre de la liste, ajout, retrait, effet sauté. Tests GL (kit) : chaîne vide = image identique au pixel, inversion, appel explicite (un dessin fait après n'est pas inversé), pile de FBO équilibrée, `assertNoLeak`.
2. **Effets du moteur** : vignette, voile de couleur, étalonnage par LUT ; shaders dans `shaders.json` et `mightylib.batch` ; paramètres déclarés.
   - Tests sans GL : paramètres, bornes, lecture de la taille d'une LUT. Tests GL : LUT neutre = image identique (±1 niveau), vignette (centre intact, coins assombris), voile à 1 = couleur pleine.
3. **Réglages et fondu** : `ScreenEffectPreset`, `transitionTo`, horloge, courbe (`Tweening`), mélange de deux LUT.
   - Tests sans GL : valeurs aux instants clés, reprise d'un fondu en cours, paramètre absent d'un réglage (garde sa valeur), LUT de tailles différentes, aucune allocation par tick.
4. **Exemples d'effets** : flou (deux passes), tremblement d'image (lit `Shaking2D`), un effet écrit hors de la bibliothèque (démo ou exemple du manuel) par la seule API publique.
5. **Debug et mesure** : commande `DEV` de la scène courante (état en JSON, effet coupé ou remis, intensité, réglage appliqué), tweaks par effet, `stats()` (passes, surfaces, temps GPU par `GpuTimer`, non imbriqué) ; coût mesuré et noté dans `docs/architecture/` ; `leakcheck`.
   - Tests : commandes (modèle `LightCommandsTest`).
6. **Démo, manuel, docs** : voir les deux sections suivantes ; suite complète, `scenario.py`, `manual.py build`.

Chaque étape est un commit ; aucune ne se fusionne seule.

## Démo
- Scène à décider au début de l'implémentation après lecture de `demo/CLAUDE.md` et de `docs/architecture/demo.md` : un groupe nouveau (« effets plein écran ») justifie une scène nouvelle inscrite dans `DemoScenes`, avec deux réglages et le fondu de l'un à l'autre, chaque effet coupable par une touche, une interface dessinée après l'appel explicite. La scène d'acceptation de `current.md` (objectif suivant) la réutilisera.
- Aucune scène `Reference*` modifiée.
- Manuel : un exemple testé dans `manual/examples/` (chaîne, réglage, fondu, effet d'un jeu) et la page du système en anglais, traduite.

## Documents à mettre à jour à la fin
- `docs/architecture/` : nouveau fichier `effets-ecran-2d.md` et sa ligne dans `index.md` ; `rendu-couleur.md` (ordre de la fin d'une frame), `scenes.md`, `transitions.md` si `ScreenFade2D` change, `demo.md`.
- `docs/debug-tools.md` (commande, tweaks), `docs/decisions.md` (ordre par le jeu, appel explicite, réglages séparés des effets, taille virtuelle, LUT en bande sur les couleurs encodées), `docs/tests.md`, `docs/limites.md` (effets à la taille de la fenêtre, shader fusionné, `WindowView`, texture 3D et fichiers `.cube`), `docs/later.md` (fichier de réglages d'effets, rechargé à chaud, lu par la même API), `docs/current.md` (objectif retiré, le bloom reste), `licence.md` si une ressource est ajoutée.
- `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md` : section « Post-traitement », marquée « (moteur, branche `feature/screen-effects-2d`) » : ce que le jeu doit faire (deux réglages, appel avant l'interface, option d'intensité) et que l'ajout demande de réinstaller le moteur.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Bloom, surface de vue en flottants, tone mapping : objectif suivant de `current.md`.
- Effets à la taille de la fenêtre, shader unique fusionné, chaîne dans `WindowView`, texture 3D et fichiers `.cube` : `limites.md`, si un jeu le demande.
- Fichier de réglages d'effets : `later.md`.
- Effets par calque ou par objet : non prévus.

## Questions restantes
À trancher au début de l'implémentation :
- surface du résultat après un appel explicite : échange de deux surfaces de même format dans `VirtualSceneRenderer` (aucune copie, une profondeur-stencil de plus) ou copie de retour dans la surface de vue (une passe de plus) ; vérifier la réception de lumière et le stencil de l'interface dans les deux cas.

## Avancement (relais entre discussions)
Étapes 1 à 3 faites (un commit chacune), tests du système verts sur le commit de l'étape 3 (`ScreenEffectPassesTest`, `ScreenEffectParameterTest`, `ScreenEffectFadeTest`, kit `ScreenEffects2DGLTest`, garde-fous `ApiStatusTest`, `PublicJavadocTest`, `ExtensionFieldsTest`, `EngineShadersGLTest`, `EngineResourcesTest`). Restent les étapes 4 à 6 ; rien n'est écrit dans `docs/` hors de ce plan.

Ce qui est posé (paquet `graphics/renderer/_2D/screeneffect`, `EXPERIMENTAL`, accès `screeneffect/internal/ScreenEffectAccess`) :
- **Question tranchée** : le résultat revient dans la surface de vue. Passes en va-et-vient entre la surface de vue et une ou deux surfaces de la chaîne (même format, sans profondeur, créées à la première frame active) ; la dernière passe écrit dans la surface de vue liée (profondeur et stencil non touchés) ; une passe unique écrit dans une surface de la chaîne puis est recopiée (shader `screenCopy`). Plan des passes sans GL : `ScreenEffectPasses`.
- **Passe interne** : `graphics/renderer/internal/FullScreenPass` (reprise par `VirtualSceneRenderer`), shader de sommets `framebuffers/postProcessingV.glsl`.
- **Chaîne** `ScreenEffects2D` : `add`/`add(index)`/`remove`/`effect(nom)`/`effects()`, `apply()` (appel explicite, une fois par frame, surface liée), `setEnabled`, `setClock` (horloge du jeu par défaut), `transitionTo(réglage, secondes)`, `setCurve`, `isTransitioning`, `preset()`, `lastPasses()`, `surfaceCount()`. Branchée dans `Scene` (`enableScreenEffects2D`, tick avant `update()`, fin de surface avant les vues de debug, `unload`) et `IView.screenEffects2D()`.
- **Effet** `ScreenEffect2D` (extensible, dans `ExtensibleClasses`) : constructeur `(nom, shader)`, paramètres déclarés dans le constructeur (`number`, `vector`, `color`, `lut` → `ScreenEffectParameter`, uniforme nommé), `intensity` commun (`mlIntensity`), accroches `passes()` (0 = sauté), `linear()` (faux : couleurs encodées sRGB), `prepare(passe)`, `update(secondes)` (au tick), `tableReady(table)`. GLSL commun `utils/screenEffect.glsl` (`screenIn`, `screenOut`, `mlScreen`, `mlTexelSize`, `mlPass`) et `utils/lut.glsl`. Un effet nouveau du moteur : classe `final`, shader dans `shaders.json`, `mightylib.batch` et `EngineResources` (constante et liste `SHADERS`).
- **Effets du moteur** : `InvertEffect2D`, `VignetteEffect2D`, `ColorVeilEffect2D` (`flash`), `ColorGradingEffect2D` (table `EngineResources.NEUTRAL_LUT`, `NeutralLutTextureData`, `LutStrip`).
- **Réglages** : `ScreenEffectPreset` (valeurs par nom d'effet et de paramètre), fondu par paramètre `ScreenEffectFade` (sans GL, aucune allocation au tick).

À noter pour les étapes suivantes et les docs :
- La première passe lit la surface de vue avec son propre filtre (au plus proche en mode `INTEGER`) : un flou échantillonne au centre des texels (`mlTexelSize`), un tremblement décale de pixels entiers.
- Un nombre changé (fondu compris) est envoyé par un `Float` neuf au dessin : une allocation par paramètre changé et par frame dessinée, rien au tick (à noter dans `limites.md`).
- Un fondu de table repris en cours repart de la plus proche des deux tables (pas de mélange à trois).
- L'horloge par défaut est celle du jeu (un flash ou un fondu ne bouge pas en pause), contrairement à `ScreenFade2D` (horloge réelle).
- Écart possible à discuter en discussion B : deux tables de tailles différentes pourraient être mélangées (chaque table a sa taille dans le shader) ; le plan demande la bascule sans fondu avec un `Warn`, c'est ce qui est fait.
- Restent pour l'étape 5 : `stats()` et `GpuTimer` (modèle `Lighting2D.render`), commande `DEV` (modèle `LightGenCom`), tweaks, export PNG de la bande neutre (`LutStrip.Neutral`).
- Script local non versionné : `tools/scripts/testsum.py <motifs>` résume les rapports surefire ; lancer les tests du kit avec `-pl mightylib-test -am -Dsurefire.failIfNoSpecifiedTests=false` (sans `-am`, le kit compile contre un vieux jar).

## Modèles recommandés
- Discussion A, étapes 1 à 3 : `claude-fable-5-2`, effort `high` (API publique durable, surfaces et pile de FBO, espaces de couleur, modèle des réglages).
- Discussion A, étapes 4 à 6 : `claude-sonnet-5-6`, effort `medium` (effets écrits sur une base posée, commande sur le modèle de `light`, démo, manuel, docs).
- Discussion B (`/pr-ml`) : `claude-fable-5-2`, effort `high` (gros diff à relire au regard du plan : API publique, GL, images de référence).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/chaine-effets-plein-ecran.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/screen-effects-2d`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène d'effets de la démo : fondu entre les deux réglages, chaque effet coupé puis remis par sa touche, interface nette au-dessus des effets, flash, tremblement d'image, redimensionnement de la fenêtre et changement de mode d'agrandissement pendant un fondu ; une scène sans chaîne inchangée à l'œil). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/screen-effects-2d`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».
