# Plan : animations des tuiles de Tiled pour les entités, propriétés liste, objet de carte et mode sans fenêtre publics

**Statut : validé.**

Décisions prises :
- Un tileset de Tiled (`.tsj`) est aussi un jeu d'animations (`AnimationSetData`), lu par un lecteur de plus, inscrit par `Tiled.register` : aucun nouveau composant, l'`AnimationComponent` et le déclarable `animation` le jouent.
- Clip d'une tuile : nommé par la propriété texte `clip` de la tuile, sinon `tile<id>` (id sans orientation).
- Toutes les tuiles donnent un clip : une tuile animée, son animation ; une tuile fixe, un clip d'une image.
- Sens et nombre de tours : propriétés `repeat` (entier, 0 = boucle, par défaut) et `direction` (`forward`, `backward`, `pingpong`) de la tuile ; le chemin du retour d'un levier : vitesse négative (existe).
- Déclarable `animation` d'une entité née d'un objet tuile : `set` facultatif, le jeu d'animations du tileset de l'objet et le clip de sa tuile par défaut.
- Propriété `list` de Tiled 1.12 : `EPropertyType.LIST` et `MapPropertyList` (immuable, lectures par indice comme `MapProperties`).
- Une liste d'objets donne plusieurs liens du même nom : `link(nom)` = le premier, `links(nom, out)` = tous, `send(nom, …)` envoie à tous et rend un booléen (au moins un envoyé), `emit` inchangé ; en Lua, `self.props.<liste>` = table d'entités, `self:send(nom, …)` à tous.
- `Entity.mapObject()` public : l'objet de carte de l'entité, `null` hors carte.
- `Engine.isHeadless()` public (nom existant).

## Pour démarrer
- Lire : `docs/architecture/animations.md`, `cartes.md`, `entites.md`, `scripts-entites.md`, `moteur-et-vue.md` ; `docs/limites.md`, sections « Cartes », « Animations », « Scripts » ; `docs/tests.md` par Grep (`Tiled`, `MapProperties`, `ScriptComponent`, `MapEntities`, `Animation`).
- Côté jeu : `C:\Autres\Projet\historia-vision-stone\docs\manques-moteur.md` (lignes « Entité dessinée par sa tuile Tiled », « Propriétés liste de Tiled »), contournements `src/main/java/io/github/mightycode/historia/TileSprite.java`, `RoomModule.java` (`objectOf`, `links`, `send`), `resources/scripts/historia/mechanisms/lever.lua`.
- Branche : `feature/historia-tiled-gaps`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Jeux d'animations** (`resources/animation`) : `AnimationSetData.setContent(texture, clips)`, `AnimationClip.builder(nom)` (`frame(x, y, l, h, durée)`, `direction`, `repeat`, `defaultOrigin`) ; lecteurs par extension (`AnimationSetReader` `.anim`, `aseprite/AsepriteAnimationReader` `.aseprite.json`), un lecteur par type et extension (deux types peuvent lire `.tsj`), nom unique par type. Vitesse négative = recul (`animation:setSpeed`, champ `speed`). `Animation.show`/`Animator.show(clip, frame)`, `-1` = dernière frame.
- **Tilesets de Tiled** : `resources/map/tiled/TiledTileSetReader` (`.tsj` → `TileSet`), `TiledTileSets.fill` (texture de `textures.json`, taille, propriétés et zones des tuiles, animations `TileSet.TileAnimation` : ids × 16 quand le tileset a rotations et retournements, durées ms → s). `TileSet.tileProperties` par tuile. `Tiled.register(registry, projets…)` inscrit les lecteurs. Tilesets écrits dans une carte : `<carte>#<nom>`, hors du registre.
- **Objet tuile** : `MapObject.tileSet()`, `tileId()` (sans orientation), `tileOrientation()` (retournement × 4 + rotation) ; placé par le lecteur au coin haut gauche (Tiled le place par son coin bas gauche ; l'`objectalignment` du tileset n'est pas lu).
- **Déclarable `animation`** : `entities/internal/AnimationDeclaration` (`set` obligatoire, `clip`, `offset`, `flipX`, `speed`, `signalEvents`) ; `Make(entity, fields)` cherche le jeu dans les `Resources` des scripts du monde, fabrique `entities/internal/AnimationComponents.Make` (renderer avec fenêtre, animateur seul sans fenêtre par `MainAccess.engine().isHeadless`).
- **Propriétés** : `resources/map/MapProperties` (types `EPropertyType` : BOOL, INT, FLOAT, STRING, COLOR, FILE, OBJECT, CLASS ; `Builder`, `toJSON`) ; `resources/map/tiled/TiledProperties.put` : le type `list` tombe dans `default` → texte du tableau JSON. Format de Tiled 1.12 (`.tmj`) : `{"name":…, "type":"list", "value":[{"type":…, "propertytype":…, "value":…}, …]}`, éléments sans nom, types mêlés, `class` = objet JSON, `list` imbriquée = tableau, objet = `{"type":"object","value":id}` (0 = aucun).
- **Liens** : `EntityWorld.spawnMap` (vers la ligne 680) résout chaque propriété OBJECT de premier niveau en `Entity.setLink(nom, cible)` (listes parallèles `linkNames`/`linkTargets`, déjà capables de plusieurs entrées) ; `Entity.link`, `linkNames`, `send(propriété, signal, valeur)` (booléen), `emit` (tous, ignore les cibles retirées) ; commande des entités et `debugDraw` parcourent les liens par indice (`linkTarget`).
- **Lua** : `ScriptComponent.Fill` (vers la ligne 978) remplit `self.props` : OBJECT de premier niveau = `LINK` relu par `Entity.link` à chaque accès, dans une classe imbriquée = entier ; glue `EntityScripts` (`send`, `link`, `emit`) ; descriptions des signatures (`ScriptSignature`, page `reference/lua-api.md`, LuaLS).
- **Objet d'une entité** : rien de public ; `EntityId(carte, objet)` posé par `spawnMap` ; le jeu relit la carte par `Resources` (`RoomModule.objectOf`).
- **Sans fenêtre** : `Engine.isHeadless()` package-private (`setupHeadless`), accès interne `MainAccess.engine().isHeadless(engine)` (`EngineScriptModules`, `AnimationComponents`) ; le jeu lit `contexts().getMainWindow() == null`.
- **Tests** : `MapPropertiesTest`, `MapObjectTest`, `resources/map/tiled/TiledMapReaderTest`, `TiledTileSetReaderTest`, `TiledTestResources` (fichiers dans `mightylib/src/test/resources/tiled`), `entities/MapEntitiesTest`, `EntitySignalsTest`, `ScriptComponentTest`, `ScriptSpawnTest`, `AnimationSetDataTest`, kit `AnimationComponentTest` (sans fenêtre), démo `LuaPlatformerTest`, manuel `LuaLeversTest`.
- **Ailleurs** : aucun moteur ne convertit en standard l'animation d'une tuile en clip de sprite (Godot/YATI : `Sprite2D` fixe ; Phaser `createFromObjects` : animation à refaire ; libGDX : boucle seule) ; Defold, seul modèle proche (animations d'une tile source pour les sprites, mode Once/Loop × Forward/Backward/PingPong dans l'animation). LDtk : tableaux de références d'entités ; Unity `UnityEvent` : appel de toutes les cibles.

## Décisions
1. `Engine.isHeadless()` public, documenté (vrai pour un moteur lancé par `setupHeadless` : ni fenêtre ni GL, tests et serveurs ; lisible de tout thread) ; l'accès `MainAccess.isHeadless` disparaît, ses appelants lisent la méthode publique.
2. `Entity.mapObject()` public, `final` : l'objet gardé par `spawnMap` (référence posée avec l'`EntityId`), `null` pour une entité hors carte (`entities.spawn`, `add`). Une carte relue ne change pas l'objet gardé (limite existante : entités non recréées).
3. `EPropertyType.LIST` ; `MapPropertyList` (`resources/map`, `final`, immuable, même statut que `MapProperties`) : `size()`, `isEmpty()`, `type(i)`, `customType(i)`, `getBool/getInt/getLong/getFloat/getDouble/getString/getFile/getObject/getColorArgb/getColor(i, …)`, `getNested(i)`, `getList(i)`, `toJSON()` (tableau) ; indice hors liste ou autre type = la valeur par défaut, comme `MapProperties`. `MapProperties.getList(nom)` (liste vide `MapPropertyList.EMPTY` si absente ou d'un autre type), `Builder.list(nom, liste)`, `MapPropertyList.builder()` (mêmes méthodes que `MapProperties.Builder`, sans nom). `toJSON` d'une propriété LIST = tableau JSON.
4. `TiledProperties.put`, cas `list` : chaque élément typé par son `type` et son `propertytype` (classe du projet par `classValue`, liste imbriquée récursive) ; un élément sans `type` : deviné comme un membre de classe inconnu (`guessedType`, tableau = `list`) ; valeur qui n'est pas un tableau = `ResourceException` nommant la propriété.
5. Liens : dans `spawnMap`, une propriété LIST **de premier niveau dont tous les éléments sont des objets** donne un lien par élément, dans l'ordre, sous le nom de la propriété (objet absent du groupe ou 0 : sauté). `Entity.link(nom)` = première cible vivante de ce nom ; `links(nom, List<Entity> out)` (vidée puis remplie des cibles vivantes, rend `out`, sans allocation) ; `send(nom, …)` envoie à chaque cible vivante du nom, rend vrai si au moins une ; `linkNames()` = chaque nom une fois, ordre de première apparition ; la commande et `debugDraw` montrent chaque lien. Une liste mêlée (objets et autres valeurs) reste une donnée : pas de lien.
6. Lua, `self.props` : une liste = table en lecture seule, indices à partir de 1 (`#`, `ipairs`) ; liste de liens (règle 5) = entités vivantes relues à chaque accès (cible retirée sautée, comme `emit`) ; autre liste = valeurs remplies une fois (objet = son id, classe = table en lecture seule, liste imbriquée = table). `self:send(nom, signal, valeur)` envoie à tous les liens du nom (booléen inchangé). Signatures, descriptions et types LuaLS mis à jour.
7. Jeu d'animations d'un tileset : conversion publique `TileSetAnimations` (`resources/map`, `final`, `EXPERIMENTAL`) qui part d'un `TileSet` quel que soit son format : `clips(tileSet)` → liste d'`AnimationClip` (une par tuile, ordre des ids), `clipName(tileSet, tuile)` → nom du clip d'une tuile. Clip : frames = l'animation de la tuile (tuile de chaque frame sans orientation, durée en secondes), sinon la tuile seule (durée 1 s, sans effet en lecture), origine (0, 0) (coin haut gauche : la tuile couvre la boîte de l'objet), `repeat` et `direction` lus dans les propriétés de la tuile (valeur invalide : WARNING nommant le tileset et la tuile, valeur par défaut). Nom : propriété texte `clip` non vide, sinon `tile<id>` ; deux tuiles du même `clip` (ou un `clip` égal à un `tile<id>`) : WARNING, la seconde garde `tile<id>`.
8. Lecteur `TiledTileSetAnimationReader` (`resources/map/tiled`, `.tsj` → `AnimationSetData`), inscrit par `Tiled.register` : lit le tileset dans un `TileSet` hors du registre (`TiledTileSets.fill`), puis `setContent(texture du tileset, TileSetAnimations.clips(…))` ; dépend de la texture et du projet comme le lecteur des tilesets ; rechargé à chaud avec le fichier. Coût : chaque `.tsj` est aussi un nom d'`AnimationSetData` ; ses clips ne sont construits qu'au chargement, demandé par une entité.
9. Déclarable `animation` : `set` facultatif quand l'entité a un objet tuile (`mapObject().tileSet() != null`) : jeu d'animations du nom du tileset, `clip` par défaut = `clipName` de sa tuile, `flipX` par défaut = retournement horizontal de l'objet (`tileOrientation`) ; tileset écrit dans la carte (`<carte>#<nom>`) = erreur du script « exporter le tileset (.tsj) » ; objet tuile tourné ou retourné verticalement : WARNING, dessiné sans. Sans objet tuile, `set` reste obligatoire (erreur actuelle).

## Étapes (un commit par étape)
1. **Mode sans fenêtre public** : `main/Engine.java` (`isHeadless` public, Javadoc), `MainAccess` et ses appelants (`main/internal/EngineScriptModules`, `entities/internal/AnimationComponents`). Test : un test du kit ou de `Engine` existant lit `isHeadless()` vrai sans fenêtre (Grep `setupHeadless` dans les tests). Fusionnable seule.
2. **`Entity.mapObject()`** : `entities/Entity.java` (champ, accès, setter package-private), `EntityWorld.spawnMap`. Test `MapEntitiesTest` : objet rendu pour une entité de carte, `null` pour `add`/`spawn`.
3. **Propriétés liste** : `resources/map/EPropertyType`, `MapProperties`, nouveau `MapPropertyList`, `resources/map/tiled/TiledProperties`. Tests : `MapPropertiesTest` (lectures par indice, défauts, imbrication, `toJSON`), `TiledMapReaderTest` (fichier de test `.tmj` avec liste mêlée, liste d'objets, liste de classes du projet, liste imbriquée, valeur non tableau refusée). Vérifier le format exact sur un fichier enregistré par Tiled 1.12 (un exemple d'Historia : propriété `Activates` d'un levier).
4. **Liens multiples** : `Entity` (`link`, `links`, `send`, `linkNames`), `EntityWorld.spawnMap`, commande des entités et `debugDraw` (Grep `linkTarget`). Tests `MapEntitiesTest`/`EntitySignalsTest` : deux cibles, ordre, cible retirée sautée, liste mêlée sans lien, `send` vrai/faux.
5. **Listes en Lua** : `ScriptComponent.Fill`, glue `EntityScripts` (accès d'une liste de liens, `send` à tous), `entities/internal/EngineEntityScripting` (signatures, docs). Tests `ScriptComponentTest` : `#self.props.L`, `ipairs`, entités relues après un retrait, liste de valeurs, imbrication, écriture refusée, `self:send` à deux cibles.
6. **Jeu d'animations d'un tileset** : `resources/map/TileSetAnimations`, `resources/map/tiled/TiledTileSetAnimationReader`, `Tiled.register`. Tests (sans GL, comme `TiledTileSetReaderTest`) : nom par `clip` et par id, doublon, tuile fixe, frames et durées, tileset orienté (ids × 16), `repeat`/`direction` et valeurs invalides, rechargement.
7. **Déclarable `animation` depuis l'objet tuile** : `entities/internal/AnimationDeclaration` (champ `set` facultatif, défauts), `EngineEntityScripting` (description du champ). Tests (kit, sans fenêtre, `AnimationComponentTest` ou `ScriptComponentTest`) : objet tuile animé et fixe, clip par défaut, retournement H, objet non tuile sans `set` refusé, tileset écrit dans la carte refusé.
8. **Démo et manuel** : voir « Démo » ; pages du manuel ; `python tools/manual.py build`.
9. **Docs, jeu, fin** : documents ci-dessous ; suite complète `mvn -o -q test`, `scenario.py` sur `LuaPlatformer2D` (`leakcheck LuaPlatformer2D`), `python tools/install.py` ; côté Historia (seules écritures dans le dépôt du jeu) : section du sujet dans son `docs/notes-moteur.md`, marquée « (moteur, branche `feature/historia-tiled-gaps`) » (remplacer `TileSprite` et le déclarable `tile` par `animation = {}` avec `clip`/`repeat` dans le tileset du levier, `room.links`/`room.send` par `self.props.Activates` et `self:send`, `RoomModule.objectOf` par `Entity.mapObject()`, `getMainWindow() == null` par `Engine.isHeadless()`) ; dans son `docs/manques-moteur.md`, supprimer les lignes « Entité dessinée par sa tuile Tiled » et « Propriétés liste de Tiled », et ranger les autres lignes lues (voir « Hors périmètre ») puis les supprimer.

Étapes 1 et 2 fusionnables seules ; 3 → 4 → 5 et 6 → 7 dépendent dans cet ordre.

## Démo
- `LuaPlatformer2D` (groupe des jeux, scène de la démo en Lua) : un levier dessiné par sa tuile (tileset `.tsj` de la démo avec une animation, `clip` `switchOn`/`switchOff`, `repeat = 1`), dont une propriété liste ouvre deux portes ; le levier existant (jeu `.anim` `demoLever`, propriété `Door`) reste, exemple du `.anim`. Aide F1 mise à jour si une touche s'ajoute. Si `LuaPlatformerTest` compare des images, les régénérer (`python tools/references.py`). `DemoScenesTest` : description de la scène à revoir (250 caractères au plus).
- Manuel : exemple `manual/examples` `LuaLevers` (ou un exemple voisin) avec un levier qui active une liste de portes et une animation de tuile ; pages anglaises des systèmes (animations : source tileset ; cartes : propriétés liste ; scripts des entités : listes et `send` à tous), règles de `docs/manuel.md`.

## Documents à mettre à jour à la fin
- `architecture/animations.md` (troisième source, conversion), `cartes.md` (type LIST, lecteur d'animations des tilesets), `entites.md` (`mapObject`, liens multiples), `scripts-entites.md` (listes de `self.props`, `send` à tous, `set` facultatif), `moteur-et-vue.md` (`isHeadless` public).
- `limites.md` : Cartes — `objectalignment` du tileset non lu (objet tuile supposé bas gauche) ; tileset écrit dans une carte sans jeu d'animations ; zones de collision d'une tuile non reprises en boîtes des frames ; objet tuile tourné ou retourné verticalement dessiné sans ; Animations — aucun point ni événement par frame dans un clip de tileset.
- `docs/tests.md` (lignes des tests ajoutés), `debug-tools.md` (commande des entités si son affichage des liens change), `decisions.md` (Animations : un tileset est une source de jeux d'animations comme Aseprite ; Entités : une liste d'objets = plusieurs liens d'un même nom).
- `later.md`, « Petites demandes d'Historia » : lignes rangées (voir « Hors périmètre »). `futur-discussion.md`, « Sauvegardes et réglages » : besoins d'Historia.
- `current.md` : rien à retirer (objectif hors du fichier).
- Supprimer ce plan (à la fusion, `/pr-ml`).

## Hors périmètre
- **Découpe d'une planche non alignée** (outil, manque d'Historia) → `later.md`, « Petites demandes d'Historia ».
- **Corps d'une autre entité vu d'un script** (requête de zone de la physique en Lua) → `later.md`, « Petites demandes d'Historia ».
- **Sauvegardes : ce qu'attend Historia** → `futur-discussion.md`, « Sauvegardes et réglages ».
- Points et boîtes des frames d'un clip de tileset (zones de collision des tuiles), lecture de l'`objectalignment`, jeu d'animations d'un tileset écrit dans une carte, lecture au format texte des tilesets du moteur (la conversion `TileSetAnimations` les accepte déjà, sans lecteur) → `limites.md`.
- Listes d'objets dans une classe imbriquée ou une liste imbriquée : des ids, pas des liens (comme les objets d'une classe imbriquée).

## Questions restantes
- Aucune.

## Modèles recommandés
- Discussion A, étapes 1–2 : Claude Sonnet 5.5, effort medium (mécanique).
- Étapes 3–7 : Claude Opus 5.5, effort high (modèle durable de propriétés et de liens, glue Lua, nouveau lecteur).
- Étapes 8–9 : Claude Sonnet 5.5, effort medium (démo, manuel, docs).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort high (gros diff sur plusieurs systèmes, à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/historia-tiled-tuiles-listes.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/historia-tiled-gaps`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`LuaPlatformer2D` : le levier dessiné par sa tuile joue son animation une fois, à l'aller puis au retour, et ouvre les deux portes de sa liste ; `?entities` montre ses deux liens). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/historia-tiled-gaps`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** (branche `feature/historia-tiled-gaps`, un commit par étape) : `Engine.isHeadless()` public, l'accès interne retiré ; `Entity.mapObject()` ; type `LIST` et `MapPropertyList` (valeur partagée `PropertyValue`), lecture des listes de Tiled 1.12 ; liens multiples (`link` = premier vivant, `links`, `send` à tous, commande et `debugDraw`) ; listes de `self.props` en Lua (liste de liens relue à chaque accès, listes de valeurs) et `self:send` à tous ; `TileSetAnimations` et `TiledTileSetAnimationReader` inscrit par `Tiled.register` ; déclarable `animation` sans `set` pour un objet tuile ; levier `tileLever` de `LuaPlatformer2D`, panneau `panel` de l'exemple `LuaLevers`, pages anglaises (entity scripts, animations, Tiled maps, entities) ; documents ; note et manques d'Historia.

**Écarts au plan et raison**
- **Chargement du jeu d'animations d'un tileset par la carte** (décision de l'utilisateur pendant l'étape 8) : sans `set` écrit, le chargeur des scripts ne voyait aucun nom à charger ; avec des lots, l'entité restait dessinée par l'animation de secours. `TiledMapReader` fait du jeu d'animations du tileset (exporté) de chaque objet tuile une dépendance libre de la carte (commit à part, test dans `TiledMapReaderTest`, limite de coût dans `limites.md`).
- **Noms des clips calculés jusqu'à la dernière tuile décrite** : un tileset du registre ne compte ses tuiles qu'une fois sa texture chargée ; sans cela `clipName` rendait `tile0` avant le chargement.
- **Démo** : la liste du levier ouvre les deux portes existantes (`gate`, `shutter`) plutôt que deux nouvelles, qui auraient barré le parcours de `LuaPlatformerTest` ; levier placé à x = 4 unités, hors de portée du départ du joueur (le levier cassé de la commande y est tiré) et de `gateLever`.
- **Pose d'un levier-tuile** : `show(clip, 0)` laisse jouer le clip ; les scripts posent la fin de `switchOff` (`show("switchOff", -1)`, levier éteint et immobile), écrit dans le manuel et la note d'Historia.
- Petits choix : dans une liste, une couleur ou un fichier vide garde sa place en texte vide ; `direction` accepte aussi les noms de `EAnimationDirection.FromJson` ; la commande `entities info` montre un tableau quand une liste a plusieurs entités vivantes ; `Entity.setId(id, objet)` pose l'objet avec l'identifiant ; l'exemple `LuaLevers` inscrit `TileSetLoader` ; `isHeadless` décrit dans `architecture/demarrage.md` (où est `setupHeadless`), pas `moteur-et-vue.md`.

**Vérifié**
- Suite complète `mvn -o test` : 4 103 tests, aucun échec (puis tests de `LuaPlatformerTest` et `LuaLeversTest` après le dernier correctif).
- `scenario.py` sur `LuaPlatformer2D` : `entities info tileLever` montre `Doors -> [luaPlatformerRoom#4, luaPlatformerRoom#5]`, `anim entity tileLever` le montre posé à la fin de `switchOff` (jeu `leverTiles`), `leakcheck LuaPlatformer2D` sans fuite, 0 erreur et 0 avertissement.
- `python tools/manual.py build` sans erreur ; `python tools/install.py` fait.
- Non lancés : `tools/coverage.py` (plancher non relevé), `tools/references.py` (aucune scène `Reference*` touchée), tests de `tools/` (inchangés).

**À vérifier à la main** (`LuaPlatformer2D`) : le levier dessiné par sa tuile, entre le départ et `gateLever`, est éteint au départ ; E joue `switchOn` une fois et ouvre les deux portes de sa liste (`gate`, `shutter`) ; E de nouveau joue `switchOff` une fois et les referme (`shutter` se referme aussi seule après 4 s) ; `?entities info tileLever` montre ses deux liens ; `entities draw on` dessine les deux flèches.
