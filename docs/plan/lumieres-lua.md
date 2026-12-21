# Lumières des scripts Lua

**Statut : validé.**

Décisions prises :
- Forme : un **déclarable `light`** (`components = { light = { … } }`) → `Light2DComponent` portant une `PointLight2D`, méthodes sur `self.light`, sur le modèle de `occluder` et `cutout`. Une lumière par entité ; plusieurs lumières = des sous-objets. Pas de module global `light`.
- **`drawLight` reporté** : Lua n'a aucune fonction de dessin (le rappel `draw` existant non plus) ; un « dessin depuis Lua » commun à `draw` et `drawLight` est noté dans `limites.md` (Scripts). L'accroche Java `ILightImageDrawer` reste la seule voie de dessin libre.
- **Motif animé = clip d'un set d'animations** : champs `set` et `clip` (comme `animation`), `self.light:play(clip)` ; le motif fixe reste `texture = "nom"`.
- **Couleur en chaîne hexadécimale sRGB** `"#rrggbb"` (comme la propriété `Color` de Tiled et `Color4f(String)`).
- **Taille exigée** : `radius = r` (cercle, `2r × 2r`) ou `size = {w, h}`, l'un des deux, jamais les deux (règle de `cutout`).
- **Pas de miroir automatique** : `offset` depuis le coin haut gauche (centrée sans `offset`), le script la déplace par `setOffset` ; une entité n'a pas d'orientation (seule l'animation a `flipX`). Noté dans `limites.md`.
- **Clip propre à la lumière**, avancé dans `update` du composant au temps du monde (pause, échelle), indépendant de l'animation de l'entité.
- **Tout champ déclaré se change et se relit** par une méthode de `self.light`.
- **Accroche Java publique** : `Light2DComponent.setPattern(Animator)` (exige une `PointLight2D`), dont le déclarable se sert.
- **État restauré** sans API nouvelle : `init` lit `self.saved` et appelle `self.light:setEnabled(true)` / `self.light:show(clip, frame)` ; un test prouve qu'aucune image n'est dessinée avec l'état déclaré avant `init`.
- **Démo** : zone `scripts` de la scène `Lighting2D`, entités tout en Lua (qui exercent aussi `occluder` et `cutout` déclarés).
- **Angles en degrés dans toute l'API Lua** (comme Tiled) : `rotation` d'une lumière est le premier ; règle à écrire dans `decisions.md` (Scripts).

## Pour démarrer
- Lire : `docs/architecture/eclairage-2d.md` (« Lumières », « Entités et cartes », « Occultant d'un script », « Zone de découpe d'un script »), `docs/architecture/scripts-entites.md` (déclarables, composants), `docs/architecture/entites.md` (`Light2DComponent`), `docs/limites.md` sections « Scripts » et « Éclairage 2D », `docs/tests.md` (Grep `éclairage 2D`, `déclar`).
- Code modèle : `entities/internal/OccluderDeclaration.java`, `entities/internal/CutoutDeclaration.java`, `entities/internal/AnimationDeclaration.java` (set et clip, ressources du monde de l'entité), `entities/internal/EngineEntityScripting.java` (l. ~355-410 : composants et déclarables), `entities/Light2DComponent.java`, `graphics/renderer/_2D/light/PointLight2D.java`, `resources/animation/Animator.java`, `Animation.currentTexturePosition`.
- Branche de sujet depuis `dev` : `feature/lua-lights`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- `Light2DComponent` (`entities`, `final`) : porte une `Light2D`, ancre = le composant ; placée à chaque dessin de l'image à `Entity.drawPosition` + milieu de l'entité ou `offset` (`setOffset`, `centerOnEntity`), arrondie au pixel de la caméra de l'éclairage ; rejoint l'éclairage du monde (`EntityWorld.setLighting2D`, `addLight`/`removeLight`) ; sans éclairage, la lumière attend. Aucun `update`.
- `Light2D` : `setColor(Color4f)` (sRGB), `setIntensity` (≥ 0), `setAirIntensity`, `setEnabled`, `setShadows`, `setShadowDepth` (absente : celle de l'éclairage). `PointLight2D` : `setSize(w, h)`, `setFalloff` (2), `setRotation(radians)`, `setTexture(nom)` (textures du moteur), `setTextureRegion(Vector4fc u0, v0, u1, v1)`.
- `Animation.currentTexturePosition(out)` rend **gauche, droite, haut, bas** ; `PointLight2D.setTextureRegion` attend **u0, v0, u1, v1** (x, y, z, w) : conversion à écrire. `AnimationSetData.textureName()` donne la texture du set.
- Déclarables : `ScriptFields.of(description).field(nom, EScriptFieldType, description)` (types `NUMBER`, `INTEGER`, `BOOLEAN`, `STRING`, `STRINGS`, `NUMBERS`), lecteur `Make(Entity, DeclaredFields)` qui lève `ScriptException` (rapportée à la ligne de `components`) ; méthodes du composant par `scripting.component(Classe, "nom").function(nom, ScriptSignature, corps)`. Documentation `lua api` et définitions LuaLS tirées de ces déclarations.
- `AnimationDeclaration.Make` : set cherché dans les ressources du monde de l'entité (`EntitiesAccess.scriptSpawns().resourcesOf(entity)`), set ou clip inconnu refusé (`ScriptException`) ; à reprendre pour `set`/`clip` de la lumière.
- `Color4f(String)` lit `#rrggbb` ou `#rrggbbaa` sans vérifier le `#` ni les chiffres (exception de `Integer.parseInt`) : la déclaration vérifie elle-même la forme `#rrggbb`.
- `MapLightFactory` : mêmes réglages depuis Tiled (`Color`, `Intensity`, `Texture`, `Air`, `Enabled`, `Shadows`, `ShadowDepth`) ; les noms Lua les reprennent en minuscule.
- Tests voisins : `Light2DComponentTest`, `OccluderDeclarationTest` (fichiers `mightylib/src/test/resources/declared/scripts/…`), `Cutout2DComponentTest`, `MapLightFactoryTest`.
- Historia : sa boîte `docs/manques-moteur.md` est vide ; sa note « Lumière des leviers et des portes » (`docs/notes-moteur.md`) attend ce module ; son GDD (`documents/05-outils-et-pipeline.md`) cite `light` et `drawLight(self)`.

## Décisions
- Champs du déclarable `light` :
  - `radius` (NUMBER > 0) ou `size` (NUMBERS `{w, h}`, > 0) : exactement un des deux ;
  - `offset` (NUMBERS `{x, y}` finis) : depuis le coin haut gauche de l'entité ; absent : centrée ;
  - `color` (STRING `"#rrggbb"`, blanc), `intensity` (NUMBER ≥ 0, 1), `air` (NUMBER ≥ 0, 0), `enabled` (BOOLEAN, vrai) ;
  - `shadows` (BOOLEAN, faux), `shadowDepth` (NUMBER ≥ 0 ; absent : celle de l'éclairage) ;
  - `falloff` (NUMBER ≥ 0, 2), `rotation` (NUMBER fini, **en degrés**, 0 ; converti en radians pour `PointLight2D`) ;
  - `texture` (STRING, motif fixe) **ou** `set` (STRING) + `clip` (STRING, premier du set par défaut) + `speed` (NUMBER fini, 1) : `texture` avec `set` refusé.
  - Valeur refusée ou champ inconnu : `ScriptException` à la ligne de `components`, message `champ: raison` (comme `cutout`).
- Méthodes de `self.light` : `setEnabled(b)`/`isEnabled()`, `setColor("#rrggbb")`/`color()` (chaîne), `setIntensity(n)`/`intensity()`, `setAir(n)`/`air()`, `setRadius(r)` et `setSize(w, h)`/`width()`/`height()`, `setOffset(x, y)`/`centerOnEntity()`/`offset()` (deux résultats), `setRotation(a)`/`rotation()`, `setFalloff(e)`/`falloff()`, `setShadows(b)`/`castsShadows()`, `setShadowDepth(d)` (sans argument : celle de l'éclairage)/`shadowDepth()`, `play(clip, restart?)`/`show(clip, frame?)`/`clip()` (pour une lumière à set ; sinon `ScriptException` « no set »). Mêmes refus qu'à la déclaration.
- `Light2DComponent.setPattern(Animator)` (`null` : aucun) : exige une `PointLight2D` (sinon `IllegalStateException`) ; à chaque `update(seconds)`, l'animator avance, la texture de la lumière devient celle du set et la région celle de la frame courante ; set pas encore chargé : lumière sans motif (texture `null`), sans erreur. `pattern()` le rend. Un `Light2DComponent` sans motif garde son comportement (aucun coût par update hors d'un test de nullité).
- Set inconnu ou clip absent du set : refusés à la déclaration (comme `animation`).
- Une lumière dans un monde sans éclairage attend sans message (comme le Java).

## Étapes
1. **Motif animé de `Light2DComponent`** (`entities/Light2DComponent.java`) : `setPattern(Animator)`, `pattern()`, `update(seconds)` ; conversion gauche/droite/haut/bas → u0, v0, u1, v1. Javadoc (unité, thread principal, `null`). Tests sans GL dans `Light2DComponentTest` : région suivie frame après frame, monde en pause = pas d'avance, lumière qui n'est pas une `PointLight2D` refusée, `setPattern(null)` rend la texture d'avant (à préciser : `null`). Fusionnable seule.
2. **Déclarable `light`** (`entities/internal/LightDeclaration.java`, `EngineEntityScripting`) : champs, lecteur, méthodes de `self.light`. Tests `LightDeclarationTest` (fichiers `mightylib/src/test/resources/declared/scripts/light/*.lua`) : champs par défaut et réglés, chaque refus à la ligne de `components` (radius et size ensemble, aucun des deux, couleur `"ffcc88"`, `"#ffcc8"`, `"#gg0000"`, intensité négative, texture et set ensemble, set ou clip inconnus), méthodes (allumer, changer la couleur, `play`), lumière ajoutée à l'éclairage du monde et retirée avec l'entité.
3. **État restauré** : test (dans `LightDeclarationTest` ou un test de carte voisin) qu'une entité dont `init` allume sa lumière depuis `self.saved` (et montre une frame par `show`) a la lumière allumée et sa frame dès la première image de lumière ; si le moteur dessine une image avant `init`, s'arrêter et demander (problème de conception).
4. **Démo** : zone `scripts` de `Lighting2D` (`DemoScenes` : `.zone("scripts", …)`, 100 caractères au plus ; `DemoZones.place`), scripts dans `resources/scripts/demo/lighting/` : un levier qui allume une lampe (état gardé dans `saved`), une torche au motif animé (set de la démo, clip qui vacille), une porte occultant (`occluder`) que le levier ouvre, une zone `cutout` déclarée. Aide F1 mise à jour (touches, commande `light`). Test sans GL si la scène en a un (`DemoScenesTest`, test de la zone).
5. **Docs** (liste ci-dessous) et vérifications finales (suite complète, `scenario.py`, `manual.py build`).

## Démo
- Scène `Lighting2D` (groupe de l'éclairage), nouvelle zone `scripts` ; aucune nouvelle scène.
- Manuel : la page de l'éclairage en anglais est écrite au test d'acceptation du point (`current.md`) ; y prévoir une section « Lights from Lua scripts ». Rien d'autre ici, sauf si `entity-scripts.md` liste les déclarables : y ajouter `light` d'une ligne.

## Documents à mettre à jour à la fin
- `architecture/eclairage-2d.md` : « Lumière d'un script » (déclarable, méthodes), motif animé de `Light2DComponent` ; `architecture/entites.md` : `setPattern` ; `architecture/scripts-entites.md` si elle liste les déclarables ; `architecture/demo.md` (zone).
- `limites.md` : Scripts : remplacer « Lumière déclarée par un script » par « Dessin depuis Lua » (`draw` et `drawLight` sans fonction de dessin ; à concevoir si un jeu le demande, commun aux deux rappels, l'accroche Java `ILightImageDrawer` en attendant) ; ajouter « une lumière par entité » (sous-objets) et « lumière sans miroir » (pas d'orientation d'entité) ; rechargement à chaud : la lumière refaite quand `components` change perd l'état changé par le script (ligne « État gardé au rechargement des composants déclarés », à compléter).
- `current.md` : supprimer la puce « Lumières des scripts Lua » ; dans « Extension », le motif animé passe par `setPattern` (garder `setTextureRegion` dans la ligne si la démo l'exerce aussi).
- `decisions.md` (Scripts) : les angles de l'API Lua sont en degrés, convertis par le moteur.
- `docs/tests.md` : lignes de `Light2DComponentTest` et `LightDeclarationTest`.
- Historia : dans son `docs/notes-moteur.md`, réécrire la note « Lumière des leviers et des portes » (moteur, branche `feature/lua-lights`) : déclarable `light`, méthodes, état restauré dans `init`, `drawLight` non fourni (ce qu'en dit son GDD est à revoir). Sa boîte `manques-moteur.md` n'a aucune ligne à retirer.
- Supprimer ce plan (à `/pr-ml`).

## Hors périmètre
- `drawLight` et tout dessin depuis Lua (`limites.md`, Scripts).
- Lumières autres que `PointLight2D` déclarées en Lua (cône de la démo : test d'acceptation, en Java).
- Plusieurs lumières par entité, miroir avec l'entité (`limites.md`).
- Clip de la lumière lié à celui de l'entité.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A : étapes 1 à 3 → Opus 5.5, effort `high` (API publique de `Light2DComponent`, déclarable et ses refus, ordre `init`/premier dessin) ; étapes 4 et 5 → Sonnet 5.5, effort `medium` (scripts de démo, docs).
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (relecture de l'API Lua et Java au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/lumieres-lua.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/lua-lights`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Lighting2D`, zone `scripts` : levier qui allume la lampe et ouvre la porte, torche qui vacille, lampe restée allumée après rechargement de la salle ; commande `light`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/lua-lights`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan » : zone `scripts` de `Lighting2D` (levier, lampe, porte, torche, état gardé).

## Bilan
### Fait
- Étape 1 : `Light2DComponent.setPattern(Animator)`/`pattern()`, `update` au temps du monde ; motif relu aussi au placement de la lumière pour l'image (une frame posée par `show` avant tout pas est dessinée) ; `setPattern(null)` retire la texture seulement s'il y avait un motif (la texture fixe d'avant gardée sinon).
- Étape 2 : déclarable `light` (`entities/internal/LightDeclaration`), champs et refus du plan, méthodes de `self.light`.
- Étape 3 : l'entité entre (lumière dans l'éclairage) et s'éveille (`init`) dans le même appel (`EntityWorld.applyAdditions`) : aucune image de lumière entre les deux ; test dans `LightDeclarationTest`. Pas de problème de conception.
- Étape 4 : zone `scripts` de `Lighting2D` (carte `lightScripts`, scripts `scripts/demo/lighting/`, texture `lightFlame`, set `demoFlame`, touches K et I).
- Étape 5 : docs (`scripts-entites.md`, `eclairage-2d.md`, `entites.md`, `demo.md`, `limites.md`, `current.md`, `decisions.md`, `tests.md`, `licence.md`), note d'Historia réécrite (fichier non commité dans Historia, qui avait déjà d'autres changements en cours).

### Écarts au plan
- API en plus : `PointLight2D.getTextureRegion(out)` (relire la région, tests), `Light2DComponent.isCenteredOnEntity()` (`offset()` rend le milieu de l'entité quand centrée), `EntityWorld.lightComponentCount()` (package, tests) ; constructeur de `ScriptedWorldFixture` avec d'autres chargeurs (textures, sets).
- Méthodes en plus pour « tout champ se change et se relit » : `setTexture(nom?)`/`texture()` (refusée avec un set), `setSpeed`/`speed` ; `set` ne change pas après la déclaration (`limites.md`).
- Refus en plus : `clip` ou `speed` sans `set`.
- `falloff` par défaut 0 avec une `texture` ou un `set` (motif seul, comme `MapLightFactory`), 2 sinon : décidé pour aligner sur Tiled (le plan disait 2 partout).
- Fichiers de test dans `mightylib/src/test/resources/lights/` (scripts, texture, set) au lieu de `declared/scripts/light/` : textures et sets ne se mêlent pas aux autres tests de scripts déclarés.
- Démo : la porte occulte la torche (toujours allumée) plutôt que la lampe, que le même levier allume quand il ouvre la porte ; le levier baisse aussi la torche (`play`, état restauré par `show`). Pas de commande `light` nouvelle (la commande existante suffit).

### Vérifié
- Tests : `Light2DComponentTest`, `LightDeclarationTest`, `ScriptDeclarationsTest` (liste des déclarables), `DemoScenesTest`, tests d'API (`ApiStatusTest`, `PublicJavadocTest`) ; suite complète `mvn -o -q test` verte ; `leakcheck Lighting2D` : aucune fuite.
- En jeu (`scenario.py`, zone `scripts`) : après K, une lumière dessinée de plus (lampe), un occultant de moins (porte ouverte), une lumière dans l'air de plus ; après I (salle rechargée) les mêmes nombres (état gardé) ; aucune erreur ni WARNING ; capture : ombre nette de la porte sur la lumière de la torche, flamme, lumière bleue de la pierre.
- `manual.py build`.

### À vérifier à la main
- Scène `Lighting2D`, zone `scripts` (Page Down jusqu'à elle, ou commande `zone scripts`) : la torche vacille (flamme qui change de forme) ; la porte fermée coupe sa lumière vers la gauche ; K : le levier bascule, la lampe s'allume, la porte s'ouvre (la lumière de la torche passe), la torche baisse ; I : la salle est rechargée, lampe toujours allumée, porte ouverte, torche basse, levier en bas ; K de nouveau : tout revient. `cutout show` : la zone de la pierre qui respire ; `light show occlusion` : la porte en rouge tant qu'elle est fermée ; `?light`.
