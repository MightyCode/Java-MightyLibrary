# Tuiles répétées, entité toujours active et particules sur une surface

**Statut : validé (2026-12-29).**

Trois demandes d'Historia (`docs/manques-moteur.md` du jeu, 2026-12-29), hors du point en cours de `current.md` :
1. un motif de tuiles d'un tileset qui remplit la boîte d'une entité, à bords fixes et milieu répété, coupé à une limite du monde, en Java et en Lua ;
2. lire et changer « toujours active » depuis un script ;
3. des particules nées sur toute la surface d'une entité, à densité constante, posées dans Tiled sans script.

Les deux premières bloquent le pilier du jeu (`docs/plan/poussiere-et-pilier.md` du jeu). La troisième ne bloque rien.

## Pour démarrer
- Lire : `docs/architecture/rendu-formes-2d.md` (« Image répétée »), `particules-2d.md`, `entites.md` (« Dessin », « Particules », « Zone active »), `scripts-entites.md` (« Particules d'un script », « Animations d'un script », « Ce qu'un script nomme pour créer est chargé avec lui »), `cartes.md` (« Propriétés de ressource »), `ressources-gpu.md` (« Éléments des batchs »), `api-publique.md` ; points 7, 14 et 16 de `docs/bonnes-pratiques.md` ; `demo/CLAUDE.md` avant l'étape 7 ; `docs/manuel.md` avant l'étape 8.
- Branche : `feature/tile-patterns-and-particle-areas`, depuis `dev`. `feature/safe-player-files` ne touche pas ce code : attendre sa fusion évite seulement des conflits de docs.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py`, en prévenant l'utilisateur.
- Chemins ci-dessous depuis `mightylib/src/main/java/io/github/mightycode/mightylib/`.

## Contexte : ce qui existe
### Tuiles
- `graphics/renderer/_2D/shape/RepeatedImageRenderer` (Java seulement) remplit un rectangle avec **une seule région** de texture (`internal/ImageCopies`). Il ne suffit pas : le fût d'Historia est la rangée 31, 33 de `dungeon`, deux tuiles qui ne sont pas voisines dans l'image, et une plateforme veut deux bouts différents de son milieu.
- `DrawBatch2D.textureRegion` peut changer entre deux sommets d'un même dessin : un motif de plusieurs tuiles reste un seul dessin.
- Un `.tsj` est déjà lu aussi comme un jeu d'animations de son nom (`resources/map/tiled/TiledTileSetAnimationReader`) : un clip par tuile, **dans l'ordre des identifiants**, donc `set.clip(31)` est la tuile 31 ; chaque frame donne sa place en pixels dans la texture.
- `ScriptRequires` relève tout `set = "…"` écrit dans `components` : le jeu d'animations est chargé avec le script. `DataType.drawsDependency` est vrai pour un `AnimationSetData` : sa texture devrait donc être envoyée à la carte graphique même quand un lot la liste en `"gpu": false`. **À prouver par un test** (étape 3), aucun ne le couvre.
- `SpriteComponent.DrawnPlace` : place dessinée (interpolée, tremblement compris), arrondie au pixel de la caméra quand elle arrondit sa vue. C'est elle qui place le motif : il bouge **pixel par pixel**, jamais tuile par tuile.
- `FlashComponent` ne connaît que `SpriteComponent` et `AnimationComponent`.
- Les composants d'un script sont créés dans l'ordre d'inscription des déclarables, et dessinés dans cet ordre.

### Toujours active
- `Entity.setAlwaysActive` et `isAlwaysActive` existent, sans méthode Lua (`entities/internal/EngineEntityScripting`). `EntityWorld.update` les lit à chaque passe. Les signaux sont livrés aussi aux entités inactives : un script peut donc se réveiller lui-même dans `onSignal`.
- Le corps d'une entité inactive garde sa vitesse dans le monde de physique, mais son `update` ne tourne plus.

### Particules
- La forme d'émission est dans l'effet (`ParticleEmitter.shape`). `ParticleOptions` ne la change pas ; `ParticleComponent` et le déclarable `particles` n'ont que `offset`, `rate`, `emitting`.
- **Défaut 1** : les flux d'un même émetteur, à même couche, profondeur et repère, partagent une réserve (`ParticlePool`) de la capacité de l'émetteur, 256 par défaut. Au-delà, `REFUSE` refuse les naissances sans message (compteur `refused` de la commande `particles`). Des zones à densité constante la dépassent vite : une grande salle serait moins dense que prévu.
- **Défaut 2** : `ParticleComponent.follow` arrête le flux d'une entité inactive puis le relance par `ParticleStream.start()`, **sans préchauffage**, salves et durées recommencées. Une zone de poussière quittée puis retrouvée repart vide.
- `registry.mapResources()` charge avec la carte la ressource que nomme une propriété inscrite (`LuaScript`, `Sound`). `MapSoundFactory`, `MapLightFactory` et `MapOccluderFactory` font une entité d'un objet Tiled sans script.

### Tests existants
`ImageCopiesTest`, `RepeatedImageRendererTest`, kit `RepeatedImageGLTest` ; `Particles2DTest`, `ParticleEffectTest`, `EntityParticlesTest`, `ScriptParticlesTest`, kit `Particles2DGLTest` et `ParticleScriptTest` ; `EntityActiveAreaTest`, `EntityMethodsTest`, `ScriptReservedTest` ; `MapSoundFactoryTest` ; `ScriptRequiresTest`.

### Ailleurs
Le modèle commun pour les tuiles est la découpe en 9 à centre répété : [Unity](https://docs.unity3d.com/Manual/sprite/9-slice/9-slice-sprite.html) (`Tiled`), [Godot](https://docs.godotengine.org/en/4.6/classes/class_ninepatchrect.html) (`AXIS_STRETCH_MODE_TILE`), [LDtk](https://docs.rs/ldtk2/latest/ldtk2/struct.EntityDefinition.html) (`Repeat`, `NineSlice`, bords). Pour l'activité, [Stencyl](https://subscription.packtpub.com/book/game-development/9781849695961/4/ch04lvl1sec81/understanding-active-actors) laisse aussi le script rendre un acteur toujours actif. Aucune documentation trouvée d'un moteur qui propose une densité par surface.

## Décisions
### Tuiles
1. **Motif à bords fixes et milieu répété**, le même modèle en Java et en Lua. Sans bords, le motif entier se répète.
2. **Un nouveau renderer**, `TilePatternRenderer`. `RepeatedImageRenderer` reste celui d'une image qui défile.
3. **Les tuiles viennent d'un jeu d'animations**, par leur indice depuis 0 : l'identifiant de Tiled pour un `.tsj`. Rien de nouveau à charger, et cela marche aussi pour un jeu Aseprite. `-1` = case vide (grille).
4. **Placé au pixel** : le motif est accroché au coin haut gauche de la place dessinée de l'entité.
5. **Coupe** : un rectangle du monde, chaque côté facultatif, changé par le script. Le composant le convertit à chaque dessin depuis la place dessinée : le bord coupé ne bouge ni entre deux ticks, ni avec un tremblement. Elle ne touche que le dessin, ni le corps ni l'occultant.
6. **La coupe ne vaut que pour ces tuiles** ; l'étendre aux sprites et aux animations va dans `limites.md`.
7. Une tuile animée est dessinée par sa première frame (`limites.md`).

### Toujours active
8. **Les deux méthodes Lua seulement.** Le corps d'une entité inactive garde sa vitesse : l'arrêter changerait tout ce qui bouge hors de la vue. Le piège est expliqué dans le manuel.

### Particules
9. **`fill`** : les particules naissent partout dans la boîte de l'entité, à la place de la forme de l'effet, et les nombres de l'effet (débit, salve) se lisent **par unité carrée**. `rate` multiplie toujours les débits : avec un effet à débit 1, c'est la densité. Un effet à plusieurs émetteurs garde ses proportions.
10. Une suite (`then`) garde sa forme et son nombre : seuls les émetteurs de départ sont concernés.
11. **`MapParticlesFactory`**, sur le modèle de `MapSoundFactory` : un objet Tiled avec les propriétés `Particles` et `Rate` suffit, sans script. Le moteur inscrit `Particles` dans `mapResources` : l'effet est chargé avec la carte, aussi pour un script qui lit `props.Particles`.
12. **La réserve grandit selon le besoin** des flux qui remplissent une surface, avec un plafond et un WARNING. La capacité de l'effet reste celle de tout le reste.
13. **Au réveil d'une entité, le flux rattrape les naissances manquées** pendant l'absence, dans la limite de `warmUp`, pour tout `ParticleComponent`.
14. **Au réveil, ni les salves ni les durées ne recommencent** : le flux reprend comme s'il avait continué. C'est un changement voulu pour les effets existants : aujourd'hui une salve repart à chaque retour dans la zone active.

## Étapes
Un commit par étape. Les étapes 1, 2-3 et 4-6 sont indépendantes et peuvent être fusionnées séparément.

### 1. « Toujours active » en Lua
- `EngineEntityScripting` : `setAlwaysActive(active)` et `isAlwaysActive()`, méthodes de toute entité. Description : une entité hors de la zone active n'est plus mise à jour, mais son corps garde sa vitesse.
- Tests : lecture et changement ; entité hors de la zone, réveillée par son `onSignal`, mise à jour à la passe suivante ; de nouveau inactive après `setAlwaysActive(false)` ; corps cinématique arrêté exactement à son arrivée loin de la caméra ; noms réservés (`ScriptReservedTest`).

### 2. `TilePattern` et `TilePatternRenderer`
- `graphics/renderer/_2D/shape/TilePattern` (`final`, immuable, sans GL) : colonnes, rangées, taille d'une tuile en pixels, place de chaque tuile dans la texture ou case vide, bords gauche, haut, droite, bas en nombre de tuiles.
  - Fabrique depuis un `AnimationSetData` chargé, un nombre de colonnes et les indices de clips.
  - Refus (`IllegalArgumentException`) : aucune tuile, nombre de tuiles qui n'est pas un multiple des colonnes, indice inconnu, tailles différentes, bord négatif, bords qui ne laissent aucune tuile au milieu d'un axe.
- `shape/internal/PatternCells` (sans GL) : par axe, les tuiles visibles avec leurs places et leurs parties de texture, puis leur produit.
  - Bord gauche (haut) collé à gauche (en haut), bord droit (bas) collé à droite (en bas), milieu répété depuis le bord gauche (haut) et coupé au bord droit (bas).
  - Boîte plus petite que ses deux bords : le bord droit (bas) reste entier et coupe l'autre ; plus petite que le bord droit seul, il est coupé à son début.
  - Limites de la coupe et de la vue appliquées, même plafond que `ImageCopies.MAX_COPIES`, aucune allocation une fois les tableaux grandis.
- `shape/TilePatternRenderer` (`final`, `MeshRenderer`, `IFlashable`, `ITintable`) : `setPattern`, `setSize`, `setReferenceDirection`, `setCut(gauche, haut, droite, bas)` et `clearCut()` en unités depuis le coin haut gauche du rectangle (infini = pas de limite), teinte, flash. Un seul dessin dans le lot (`textureRegion` par tuile), et dessiné seul par son maillage. Modèle : `RepeatedImageRenderer`.
- Ne pas refondre `ImageCopies` : partager seulement ce qui se partage sans changer son comportement.
- Tests : `TilePatternTest` (chaque refus), `PatternCellsTest` (sans bords, bords sur un axe et sur les deux, taille non multiple, plus petite que les bords, coupe de chaque côté au milieu d'une tuile, coupe qui cache tout, case vide, hors de la vue, ni trou ni recouvrement) ; kit `TilePatternGLTest` : pixels exacts seul et dans le lot, tuiles non voisines sans pixel de leurs voisines, un seul dessin, aucune allocation.

### 3. `TilesComponent` et déclarable `tiles`
- `entities/TilesComponent` (`final`) : jeu d'animations, indices, colonnes, bords, décalage, taille (celle de l'entité relue à chaque dessin, sauf `setSize`), visibilité, coupe en unités du monde (`cutTo`, `noCut`).
  - Renderer seulement dans un moteur à fenêtres, choisi comme `AnimationComponent.of` ; libéré au départ de l'entité.
  - Motif refait quand la version du jeu change ; jeu pas encore chargé : rien n'est dessiné. Jeu en échec ou motif refusé à ce moment : ERROR une fois par version, l'entité reste.
  - Dessin : `SpriteComponent.DrawnPlace`, coupe arrondie par la même caméra (`snapToPixel`) puis convertie dans le repère du rectangle, `OrderRenderer`.
- `FlashComponent` : le renderer d'un `TilesComponent` aussi.
- `entities/internal/TilesDeclaration`, inscrite **avant** `animation` (un fond de tuiles passe sous l'animation) :
  `components = { tiles = { set = "dungeon", tiles = {31, 33}, columns = 2, borders = {0, 0, 0, 0}, offset = {0, 0}, size = {l, h} } }`
  `set` et `tiles` exigés ; `columns` = toutes les tuiles sur une rangée par défaut ; `borders` dans l'ordre gauche, haut, droite, bas. Chaque refus à la ligne de `components`.
- `self.tiles` : `cutTo(gauche?, haut?, droite?, bas?)` (`nil` = pas de limite de ce côté, sans argument : plus de coupe), `setVisible`, `isVisible`, `setSize(l, h)`, `setOffset(x, y)`.
- Tests : `TilesDeclarationTest` (champs, refus, sans fenêtre : aucun renderer et mêmes appels), `ScriptRequiresTest` (`set` trouvé dans `tiles`) ; kit `TilesComponentGLTest` :
  - **entité cinématique qui descend de moins d'un pixel par tick** : motif dessiné à chaque pixel de la descente, bord coupé immobile, y compris entre deux ticks et pendant un tremblement ;
  - texture d'un tileset listée en `"gpu": false` dans un lot : présente sur la carte graphique et dessinée dès que le script est tenu, par un lot et par une carte (`LuaScript`). **Si ce test échoue, s'arrêter et demander** ;
  - flash, rechargement du `.tsj`, `leakcheck` au départ de l'entité.

### 4. Particules : surface et réserve
- `ParticleOptions.fill(largeur, hauteur)` : rectangle centré sur le point, tourné par `rotation`, non agrandi par `scale`. Vaut pour `burst` et `stream`. `ParticleStream.setFill(largeur, hauteur)` le change en cours de route. Taille négative ou non finie : refusée ; surface nulle : aucune naissance.
- `Particles2D` : débit et salve des émetteurs de départ multipliés par la surface, préchauffage compris ; partie décimale d'une salve tirée au hasard (sinon une petite zone n'a jamais rien). Sans `fill`, **aucun tirage ne change** : mêmes graines, mêmes particules.
- Capacité portée par `ParticlePool` et non plus lue dans l'émetteur : la plus grande de celle de l'effet et de la somme des besoins de ses flux à surface.
  - Besoin d'un flux : `débit × rate × surface × min(vie la plus longue, durée)` + salve la plus grande × surface ; une suite : le débit de son émetteur × sa salve × sa vie. Vie infinie : la capacité de l'effet, dit dans la Javadoc.
  - Somme refaite à chaque pas en parcourant les flux qui émettent (et avant un préchauffage), donc rien à tenir à jour quand un flux change, dort ou se ferme.
  - Tableaux agrandis par puissances de deux en gardant les particules (généraliser `resize`), jamais réduits tant que la réserve vit ; un tableau agrandi n'est pas rendu à la liste libre de l'émetteur.
  - Plafond de 16 384 particules par réserve : au-delà, WARNING une fois par effet et par version, avec le nombre demandé.
  - La commande `particles` montre la capacité de la réserve.
- Tests (`Particles2DTest`) : naissances ≈ débit × surface sur 20 s ; surface double, naissances doubles ; toutes les places dans le rectangle ; plusieurs zones dans une réserve sans refus au-delà de 256 ; flux fermé ; plafond et WARNING ; surface nulle ; suite ; graine inchangée sans `fill` ; nouvelle version de l'effet ; aucune allocation une fois stable. `ParticlesBenchTest` : pas plus lent qu'avant (une mesure avant, une après).

### 5. Particules : réveil
- Le flux d'une entité endormie retient le temps passé (temps du monde). Au réveil : naissances des `min(warmUp, temps d'absence)` dernières secondes, avec leur âge, par le chemin du préchauffage ; temps des émetteurs avancé de l'absence ; salves non relancées. Passe par `ParticlesAccess` : `ParticleStream.start()` et `stop()` du jeu ne changent pas.
- Tests (`EntityParticlesTest`) : absence plus courte que `warmUp`, plus longue, effet sans `warmUp` ; autant de particules vivantes qu'une zone jamais endormie, à la tolérance du tirage près ; effet à durée terminé pendant l'absence ; arrêt demandé par le jeu pendant l'absence respecté ; monde en pause : aucune absence comptée.

### 6. Particules : entité, Lua et Tiled
- `ParticleComponent.setFill(boolean)` : boîte de l'entité, relue à chaque suivi.
- Déclarable `particles` : champ `fill` (faux par défaut) ; `fill` avec `offset` refusé à la ligne de `components`.
- `entities/MapParticlesFactory` (`final`), inscrite par le jeu sous la classe de son choix. Propriétés : `Particles` (nom de l'effet, exigée), `Rate` (1), `Fill` (vrai ; un point : faux). Ellipse, polygone, rotation : la boîte, avec WARNING, comme `MapSoundFactory`. Propriété inconnue ou valeur invalide : WARNING, défaut gardé. Effet inconnu : WARNING, entité sans particules.
- `EnginePlugin` : `mapResources().resource(MapParticlesFactory.PROPERTY, ParticleEffectData.class)`. Vérifier qu'Historia, Dualz et la démo n'inscrivent pas déjà ce nom.
- Aides de lecture des propriétés d'un objet (texte, nombre, booléen, WARNING), aujourd'hui privées dans `MapSoundFactory` : les sortir dans une classe interne au package, utilisée par elle et par `MapParticlesFactory`. Refactor accepté par l'utilisateur, comportement inchangé (`MapSoundFactoryTest` passe tel quel).
- Tests : `ScriptParticlesTest` (champ, refus, effet nommé par `props.Particles`), `MapParticlesFactoryTest` (chaque propriété, chaque WARNING, effet chargé avec la carte), zone préchauffée à l'entrée de la salle.

### 7. Démo et test d'acceptation
Voir « Démo ».

### 8. Manuel, documents, vérification finale
Voir « Documents à mettre à jour à la fin ». Puis `mvn -o -q test`, `python tools/manual.py build`, `python tools/coverage.py` et `scenario.py`, une seule fois.

## Démo
- `LuaScripts2D` devient une scène à zones : `orbits` (son contenu actuel) et **`factory`**, un atelier vu de dessus fait d'une carte Tiled et de scripts (`tiled/factory.tmj`, `scripts/demo/factory/`), sur le modèle de `scenes/lighting/ScriptsZone`.
- C'est aussi le **test d'acceptation, d'un autre genre que le jeu demandeur** (ni plateformer, ni pilier). Il prouve ce que le pilier ne prouve pas :
  - tapis roulants de longueurs différentes, un seul script : **bords fixes** à gauche et à droite ;
  - grille à cases vides, répétée sur **les deux axes** ;
  - porte coulissante qui rentre dans un mur sur le côté : coupe **horizontale**, dans les deux sens ;
  - porte commandée par un levier loin de la vue : toujours active pendant son trajet, arrivée exacte ;
  - trois zones de vapeur de tailles différentes faites par `MapParticlesFactory`, dont une hors de la vue au départ : même densité, déjà remplies au retour.
- Images dessinées par un nouvel outil `tools/generate_factory_tiles.py`, ligne dans `licence.md`.
- Test sans fenêtre `LuaFactoryTest` (démo) : arrivée de la porte à la position exacte caméra au loin, densité des trois zones, zone retrouvée remplie.
- Manuel : un exemple testé dans `manual/examples`, un pont de toute longueur fait d'un script (`tiles` à bords) et une zone de brume posée dans la carte.
- En jeu : `python tools/scenario.py "scene LuaScripts2D" wait-loaded "zone factory" "?particles" "?gl summary"` et l'étape `leakcheck LuaScripts2D`.

## Documents à mettre à jour à la fin
- `architecture/` : `rendu-formes-2d.md` (motif de tuiles), `entites.md` (`TilesComponent`, flash, `ParticleComponent`, `MapParticlesFactory`), `scripts-entites.md` (déclarable `tiles`, champ `fill`, toujours active), `particules-2d.md` (surface, réserve, réveil), `cartes.md` (propriété `Particles`), `demo.md`.
- `decisions.md` : motif à bords plutôt qu'une seule répétition ; `fill` par unité carrée plutôt qu'un champ densité ; réserve qui grandit ; réveil qui rattrape ; corps d'une entité inactive qui garde sa vitesse.
- `limites.md` :
  - « Rendu 2D » : ligne « Images répétées » reprise (un motif fixe existe en Lua ; le défilement non) ; tuile animée dessinée par sa première frame ; coupe à une limite du monde pour les tuiles seulement.
  - « Particules 2D » : ligne « Lua » (la boîte de l'entité est possible, les autres formes non) ; plafond d'une réserve à surface ; vie infinie non comptée ; une particule née dans un mur de la zone y reste ou y meurt selon sa collision.
  - « Scripts » : ligne « État gardé au rechargement des composants déclarés » : la coupe des tuiles est perdue aussi.
- `docs/tests.md` (tests ajoutés), `tools/coverage_floor.json` si la couverture monte, `licence.md` (images de la démo).
- Manuel anglais : `entity-scripts.md` (tuiles, toujours active et le piège du corps), `particles.md` (surface, réserve, réveil), `tiled-maps.md` (« Particles in the map », sur le modèle de « Sounds in the map »).
- `later.md` et `current.md` : rien (demandes hors des points).
- **Historia** (seules écritures dans son dépôt, à ne pas commiter) :
  - `docs/manques-moteur.md` : supprimer les trois lignes du 2026-12-29. Celui de Dualz est vide.
  - `docs/notes-moteur.md`, marqué « (moteur, branche `feature/tile-patterns-and-particle-areas`) » : réinstaller le moteur ; `tiles = { set = "dungeon", tiles = {31, 33} }` et `self.tiles:cutTo(nil, nil, nil, self:y() + self:height())` calculé une fois dans `init`, `"gpu": false` à garder ; `self:setAlwaysActive(true)` pendant la descente ; poussière : `MapParticlesFactory` remplace le script `ParticleSpawner`, avec `Particles` et `Rate` au lieu de `Effect` et `Density` et un effet à débit 1 ; `Rate` négative = WARNING et 1, `0` = aucune naissance.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Tuiles animées dans un motif, coupe des autres dessins, défilement d'une image en Lua : `limites.md`.
- Particules dans une ellipse ou un polygone, bloquées par les corps : `limites.md` (« Particules 2D »).
- Vitesse maximale de chute et fichier de réglages d'effets : restent dans « Petites demandes d'Historia » de `later.md`.
- Aperçu des tuiles dans Tiled : Tiled n'a pas d'objet qui répète une tuile.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A** :
  - étapes 1 à 5 : Opus 5.6, effort `high` (API durable du motif, géométrie des bords et de la coupe, capacité des réserves et réveil sans allocation) ;
  - étapes 6 à 8 : Opus 5.6, effort `medium` (modèles existants à suivre, démo, manuel, docs).
- **Discussion B** : Opus 5.6, effort `high` (gros diff ; vérifier surtout que les particules sans `fill` et les renderers existants ne changent pas).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/tuiles-et-surfaces-de-particules.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ».
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Vérifier la branche du dossier avant chaque commit (une autre discussion peut la changer).
- Branche de sujet depuis `dev` : `feature/tile-patterns-and-particle-areas`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- Ne jamais lancer `tools/install.py` pour un jeu.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`LuaScripts2D`, zone `factory` : porte qui rentre dans le mur au pixel près, tapis de toutes longueurs, vapeur au retour ; `Particles2D` : zones inchangées). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/tile-patterns-and-particle-areas`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
Les huit étapes, un commit chacune, puis `origin/dev` fusionnée (PR #284, sans conflit). Documents, manuel anglais et notes pour Historia à jour (`docs/notes-moteur.md` et `docs/manques-moteur.md` du jeu, non commités).

### Écarts au plan
- **Réserve qui grandit à la demande** (étape 4), au lieu d'un besoin estimé à chaque pas (débit × vie de tous les flux) : une naissance sur une surface qui trouve la réserve pleine la double, jusqu'à 16 384. Plus simple, et juste aussi pour les suites (`then`) et les vies tirées au hasard. Ses tableaux agrandis ne sont pas recyclés, elle ne rétrécit pas tant qu'elle vit.
- **Corps d'un mécanisme** : le plan finissait par une vitesse `reste / dt` lue sur `self:y()`. Dans `update`, `self:y()` a un tick de retard sur le corps : l'arrivée se fait par `self.body:box()`, `setVelocity(0, 0)` et `self.body:move(0, reste)`. Écrit dans le manuel et dans les notes d'Historia, dont le plan du pilier reprend l'ancienne forme.
- `MapObjectProperties` (package-private) extrait de `MapSoundFactory` pour ne pas recopier la lecture des propriétés ; ses tests n'ont pas changé.

### Vérifié
- Suite complète, OpenGL compris, sur `e23313e1f` (dernier commit de code ; après lui, seulement des documents) par `python tools/coverage.py --check` : 6 929 tests, aucun échec, 28 ignorés ; lignes 92,48 %, plancher de 92 % inchangé.
- `python tools/manual.py build` : les deux langues, sans erreur.
- `scenario.py` sur `LuaScripts2D`, zone `factory` : aucune ERROR ni WARNING, `leakcheck` sans fuite, 210 particules en un groupe. Une capture, levier tiré : tapis, grille et vapeur en place, les deux battants entièrement cachés dans les murs.
- Particules sans surface inchangées : un test compare l'état d'un effet à une valeur relevée sur l'ancien code (mêmes tirages). Banc `ParticlesBenchTest` : 25,6 et 25,2 ns par particule avant, 25,4 après.

### À vérifier à la main
- `LuaScripts2D`, zone `factory` (`zone factory`), touche K : pendant la course, chaque battant disparaît au bord de son mur au pixel près, sans que ce bord tremble.
- Même zone : caméra libre jusqu'à la salle de droite, puis retour ; chaque zone de vapeur est déjà pleine quand elle entre dans la vue. K tiré depuis la salle de droite : la porte est ouverte au retour.
- `Particles2D` : les zones sont comme avant.
