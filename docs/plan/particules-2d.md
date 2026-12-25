# Particules 2D et marques posées

**Statut : validé** (2026-12-25).

Couvre deux objectifs de `docs/current.md` : « Particules » et « Marques posées ».

## Pour démarrer
- Branche de sujet depuis `dev` : `feature/particles-2d`.
- À lire : `docs/architecture/rendu-lot-2d.md`, `entites.md`, `temps.md`, `musique.md` (modèle fichier ou code), `scripts-entites.md` (étape 8), `api-publique.md` ; `docs/limites.md`, section « Rendu 2D : lot et culling » ; points 7, 14 et 16 de `docs/bonnes-pratiques.md` ; `demo/CLAUDE.md` avant l'étape 10.
- Relire les deux `docs/manques-moteur.md` des jeux (vides au 2026-12-25).
- Compiler et tester avec les commandes de `CLAUDE.md`, vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur. Plancher de couverture (`tools/coverage_floor.json`) relevé dans le commit qui ajoute des tests.

## Contexte : ce qui existe

Chemins depuis `mightylib/src/main/java/io/github/mightycode/mightylib/`.

- **Aucun système de particules.** `EntityWorld.effect(AnimationSetData, clip, x, y[, EffectOptions])` (Lua : `entities.effect`, `self:effect`) crée une entité, un `Animator` et un renderer par effet, retirés à la fin du clip ; il vérifie tout avant de créer (ressource chargée, position finie, clip qui finit) et refuse par `IllegalArgumentException`. Il reste : une image animée, pas des milliers de particules.
- **Lot 2D** (`graphics/renderer/_2D/batch`) : `BatchFormat.builder(name).vertex(…).instance(…).template(…)`, 16 attributs au plus ; formats du moteur dans `BatchFormats.engineFormats()` (modèle d'un format à instances : `SPRITE_INSTANCED`, sommet `aCorner` et `template` du carré unité) ; `registry.shaders().batchFormat(shader, format)`, entrée de `assets/mightylib/shaders/shaders.json` avec `"batch"` sur elle-même (modèle : `light2D`), liste `batchs/mightylib.batch`.
  - Écriture sans renderer : `DrawBatch2D.state(material, camera, reception)` (−1 tant que le shader charge ; valable jusqu'à la prochaine barrière, à redemander à chaque dessin), `beginDraw(state, layer, depth)`, `put`/`putInt`/`putColor`, `endDraw`, `isCulled(state, ViewCullBounds)`. Modèle : `graphics/debug/DebugDraw2D.drawCircle`.
  - `put` vérifie chaque valeur (`slotAt`/`slotDone`) : ~155 ns par forme visible, ~38 % de vérification (`docs/limites.md`). Aucune écriture d'instances en bloc. Le tampon `instances` est un `ByteBuffer` en ordre natif qui double ; `putColor` y écrit R, G, B, A dans l'ordre de la mémoire.
  - Deux dessins de même état qui se suivent font un seul appel. Un dessin = une clé d'ordre ; une texture, un mélange, une caméra ou une réception différents = un autre appel. Pas de tableau de textures. `EBlendMode` a `ALPHA` et `ADDITIVE`.
  - Texture blanche du moteur : `batch/internal/Batches2D.whiteTexture()`, pour un dessin de couleur seule.
- **Couleur et lumière** : sRGB, alpha non prémultiplié ; modèle de fragment shader : `2D/batch/sprite2DF.glsl` (`colorSpace`, `textureRegion`, `light2D`, `cutout2D`, puis `lit2D`) ; région = gauche, droite, haut, bas en coordonnées de texture (`utils/textureRegion.glsl`) ; `ELightReception2D` `INHERIT`/`FULL`/`AMBIENT`/`NONE`.
- **Temps** : `IClock` (`delta`, `advanced`, `sinceAdvance`) ; un `EntityWorld` suit `engine.time().game()` par défaut (`setClock`), `update()` ne fait rien si l'horloge n'a pas avancé, `update(float seconds)` sert au monde mis à jour à la main ; `drawFraction()` (calcul privé au monde) interpole le dessin.
- **Monde d'entités** : `final`, sans `unload` (`unregister()` dans le `unload` de sa scène, `clear()`) ; `drawLayers(from, to)` parcourt `drawOrder` (couche, profondeur, ajout), `draw()` et `draw(SlicedTileMapRenderer)` passent par lui ; ses objets prennent leurs ressources de la vue courante.
- **Scène sans monde** : `Scene.display()` dessine les `addDisplayable` dans l'ordre d'ajout ; `Scene.unload` appelle leur `unload`.
- **Fichier ou code, même objet** : `resources/sound` (`Music` immuable, `Music.Builder` qui valide, `MusicReader`, `MusicData(name, path)` et `MusicData(name, Music)`, `MusicLoader`, `createReloadCopy`/`swapContent`) ; listes dans `resources/LibraryLoaders`. `DescriptionFields` y est privé au package. Rechargement : `getVersion()` augmente, pas d'écouteur.
- **Conventions des fichiers** : `.anim` nomme sa texture par `"texture"` et ses cases par `"rect": [x, y, largeur, hauteur]` en pixels ; les couleurs en texte s'écrivent `#RRGGBBAA`. Trois lecteurs de couleur existent déjà (`entities/internal/ScriptColors`, `resources/map/tiled/TiledFormat`, `tweaks/ColorTweak`).
- **Courbes** : `Tweening.Evaluate` (statique, sans allocation) ; aucun type public de courbe à clés ; `resources/svg/SVGGradient` est propre au SVG (unités, transformation).
- **Grille** : `IArcadeGrid.cell(column, row)` rend `EArcadeCell` sans allocation, en pixels de physique, y vers le bas ; `boxCount`/`box` pour les cases partielles ; `ArcadeWorld2D.grid()`, `pixelsPerUnit()`. Ni lancer de rayon ni test d'un point.
- **Lua** : modèle `entities/internal/FlashDeclaration` (`scripting.component`, `scripting.declarable`), enregistré par `EngineEntityScripting` ; `resources/script/ScriptRequires` trouve dans le texte d'un script les noms à précharger (`effect(`, `set = "…"`).
- **Clip par particule** : `AnimationClip.turnLength`/`turnFrame`/`frame(i).duration()`, jamais un `Animator` ; `AnimationSetData` nomme sa texture ; `Animation.FrameTexturePosition` est privé au package.
- **Mesures et tests** : `EngineStats.toJson` (objet imbriqué comme `lights2D`) ; `Stress2D` (modes ajoutés à la fin : `tools/stress.py` compte les appuis sur F) ; bancs `DrawBatch2DBenchTest` (`-Dmightylib.bench=true`, `tools/bench.py`) ; `Allocations` (tests de la bibliothèque et kit) ; tests du modèle `MusicTest`, `DrawBatch2DTest`, `ScriptFlashTest`.

Besoins : Historia (poussière, gouttes, braises, impacts) ; Dualz (débris qui tournent et passent sous les tanks après 1 s, environ 800 traces par tank qui suivent le sol), `Dualz/documents/05-besoins-moteur.md`, point 4.

## Décisions

### Modèle
- **Un effet** (`ParticleEffect`) = description immuable d'un ou plusieurs émetteurs nommés (`ParticleEmitter`), par fichier ou par `builder`, même objet. Ressource : `ParticleEffectData(name, path)` ou `ParticleEffectData(name, effect)` ; les appels prennent la ressource, pour suivre son rechargement.
- **`Particles2D`** = les particules vivantes d'un monde ou d'une scène.
  - `EntityWorld.particles()` en donne un, créé au premier appel : simulé dans `update(float seconds)` du monde (donc aussi pour un monde mis à jour à la main), dessiné avec son `drawFraction()`, avec sa grille de physique ; vidé par `clear()` et `unregister()`.
  - Une scène sans monde en crée un : `IUpdatableDisplayable` (horloge `engine.time().game()` par défaut, `setClock`), et `drawLayers(from, to)` pour le dessiner entre ses propres dessins. Le calcul de `drawFraction` sort du monde vers une aide commune.
- **Réserves partagées** : une par émetteur, couche, profondeur et repère, tableaux de taille fixe (`capacity` de l'émetteur, par réserve), sans objet par particule. Exception : un émetteur continu en repère local a la sienne (ses particules dépendent de lui).
  - **Une réserve vide est recyclée** : ses tableaux vont dans une liste libre de son émetteur, sa référence de texture est rendue. Sans cela, un jeu qui donne la profondeur `y` à chaque `burst` créerait une réserve par appel. Le nombre de réserves est dans `stats`.
  - Références GL : prises à la création d'une réserve, rendues à son recyclage et à `Particles2D.unload()`.
- **Simulation sur le processeur**, thread principal du moteur. Pas de GPU : OpenGL 4.3 exclut macOS (`docs/futur-discussion.md`).
- **Deux appels**, vérifiés avant de créer comme `EntityWorld.effect` : `burst(effet, x, y[, ParticleOptions])` pour un effet ponctuel, `stream(effet, x, y[, ParticleOptions])` pour un émetteur continu (rend un `ParticleStream` : position, débit, `stop`, `start`). Sur une entité : `ParticleComponent`.
- `burst` joue aussi les émetteurs à débit s'ils ont une `duration` finie (fumée de 0,5 s d'une explosion), par des places réutilisées ; sans durée, il refuse en renvoyant vers `stream`.

### Simulation
- **Un pas par tick**, dessin interpolé : position précédente gardée par particule, décalage précédent gardé par repère. La pause arrête l'émission.
- **Hasard** : `Random` injectable (`Particles2D.setRandom`), en attendant le générateur du moteur (`docs/limites.md`).
- **Naissances** : fraction gardée d'un tick à l'autre, réparties sur le trajet de l'émetteur pendant le tick.
- **Préchauffage** : `warmUp` en secondes, simulé au départ d'un `stream` par pas d'un tick, borné à 10 s ; ignoré par `burst`.
- **Évolution** : champs fixes (vitesse, gravité, frottement, taille, couleur, opacité, rotation) ; accroches injectables `IEmissionShape` (où et vers où naît une particule) et `IParticleBehavior` (reçoit toute la réserve et les secondes du pas).
- **Ordre stable** dans une réserve : la plus vieille d'abord ; un seul compactage par tick, qui garde l'ordre (un échange avec la dernière ferait clignoter les particules transparentes ; un décalage par naissance coûterait toute la réserve).
- **Trois repères** : monde (défaut), local à l'émetteur (en `burst`, équivaut au monde), repère du jeu (`ParticleFrame2D`, décalage que le jeu déplace, donné dans les options ; absent = refus clair). Translation seulement.
- **Réserve pleine**, par émetteur (`whenFull`) : `REFUSE` (défaut, compté dans `stats`) ou `REPLACE_OLDEST`.
- **Collisions avec la grille**, par émetteur : `NONE` (défaut), `DIE`, `STOP`, `BOUNCE` ; centre de la particule, avancé d'une case au plus à la fois pour ne rien traverser, boîtes des cases comprises, `ONE_WAY` bloquant seulement vers le bas. Une particule sans collision ne paie rien. Pas de corps ni de plateformes mobiles.
- **Suite** : `then` nomme un émetteur du même effet, qui naît où la particule finit (fin de vie ou `DIE`) et hérite position, rotation, taille et image, dans la réserve de mêmes couche de base, profondeur et repère. Un émetteur visé par `then` ne part pas de lui-même ; une boucle de `then` est refusée à la construction.
- **Marque posée** = un réglage, pas une classe : vie infinie, vitesse nulle, `REPLACE_OLDEST`, repère du jeu.

### Rendu
- Format à instances `PARTICLE`, 40 octets : centre (2 flottants), taille (2), rotation (1), région (4), couleur (4 octets) ; un dessin par réserve et par vue, simulé une fois et écrit à chaque affichage dans le lot de la vue courante.
- **Écriture en bloc** : `DrawBatch2D.putInstances(int[] data, int from, int count)`, un `int` par mot de 4 octets (flottants par `Float.floatToRawIntBits`, couleur dans l'ordre de `putColor`), vérifiée une seule fois ; publique, réutilisable par les formes.
- **Lumière** : `INHERIT` par défaut comme les sprites, réglable par émetteur ; mélange `ALPHA` ou `ADDITIVE` par émetteur. Braises : `NONE` et `ADDITIVE`.
- **Image** : couleur seule (texture blanche), région, plusieurs régions tirées au hasard, ou clip d'un jeu d'animations ; une seule texture par émetteur.
- **Couche** : celle de l'émetteur est un décalage ajouté à la couche donnée par le jeu ; le fichier ne connaît pas les couches du jeu. Débris de Dualz : émetteur `debris` (décalage 1, 1 s), `then` vers une marque (décalage −1).
- À couche et profondeur égales, les particules passent après les entités. Une réserve est un seul dessin : pas d'intercalage particule par particule avec les sprites.
- Culling par réserve entière, avec une boîte calculée pendant la simulation.

### Fichier et scripts
- **JSON `.particles`**. Un nombre ; `[min, max]` = toujours un tirage au hasard ; un couple s'écrit `{"x": …, "y": …}` ; une liste de clés `[temps, valeur]`, temps de 0 à 1 sur la vie, pour ce qui évolue. Couleurs `#RRGGBB` ou `#RRGGBBAA`, lues par un lecteur existant (pas un quatrième). Image : `"texture"` et `"regions"` (liste de `[x, y, largeur, hauteur]` en pixels, comme `.anim`), ou `"animation"` et `"clip"`.
- Trois types publics nouveaux : `FloatRange`, `FloatCurve`, `ColorGradient` (interpolation linéaire, en sRGB non prémultiplié comme la teinte).

```json
{
  "emitters": {
    "drop":   { "burst": 1, "lifetime": 3, "gravity": {"x": 0, "y": 400}, "size": [1, 2], "color": "#8FB8E0",
                "collision": "die", "then": "splash", "capacity": 64 },
    "splash": { "burst": [3, 5], "lifetime": [0.2, 0.4], "speed": [20, 60], "direction": [-150, -30],
                "gravity": {"x": 0, "y": 300}, "alpha": [[0, 1], [1, 0]], "capacity": 256 },
    "ember":  { "rate": 12, "lifetime": [1, 3], "shape": {"type": "rectangle", "width": 480, "height": 10},
                "texture": "effects", "regions": [[0, 0, 4, 4], [4, 0, 4, 4]],
                "color": [[0, "#FFE08A"], [1, "#C03010"]], "blend": "additive", "light": "none", "warmUp": 3 }
  }
}
```
- **Rechargement à chaud** (version de la ressource comparée à chaque tick) : les particules vivantes gardent ce qui a été tiré à leur naissance ; courbes, images et capacité neuves s'appliquent tout de suite (capacité réduite : les plus vieilles partent) ; un émetteur supprimé du fichier perd ses particules.
- **Lua** : `entities.burst(nom, x, y[, options])` et `self:burst(…)`, sur le modèle de `entities.effect` et `self:effect` ; composant déclarable `particles` (`self.particles:start()`, `stop()`, `rate`). Formes et comportements personnalisés : Java seulement.

### Performance
- Cible : 20 000 particules vivantes sous 2 ms de processeur par frame (simulation et écriture, machine de l'utilisateur), sans allocation une fois stable. Une cible, pas une mesure : le banc de l'étape 6 tranche ; si elle est manquée, le dire dans le « Bilan » avec les chiffres.

## Étapes

Packages nouveaux : `graphics.particles` (description, simulation, dessin) et `resources.particles` (fichier), `EXPERIMENTAL`, exportés et cités dans la Javadoc de `module-info.java`. Rien n'y cite un jeu.

1. **Courbes.** `utils.math.FloatRange`, `utils.math.FloatCurve`, `utils.math.color.ColorGradient` : immuables, `evaluate` sans allocation, clés triées et validées. Packages `STABLE` : Javadoc complète. Tests : bornes, clé unique, clés désordonnées refusées, allocation nulle. *Fusionnable seule.*
2. **Description.** `ParticleEffect`, `ParticleEmitter` et leurs builders, `EParticleSpace`, `EParticleCollision`, `EWhenFull`, `IEmissionShape` et ses formes (point, cercle, rectangle, ligne ; cône par `direction`). Tests : chaque refus du builder, dont `then` inconnu ou en boucle, `capacity` nulle.
3. **Fichier.** `ParticleEffectReader`, `ParticleEffectData`, `ParticleEffectLoader` (dépendance vers sa texture ou son jeu d'animations, comme `AnimationSetLoader`), inscrits dans `LibraryLoaders` ; `DescriptionFields` passe dans `resources/internal`, partagé avec le son. Tests : fichier et code donnent le même effet, erreurs avec fichier et endroit, champ inconnu = avertissement, rechargement.
4. **Simulation.** `Particles2D`, `ParticleBuffer` (tableaux lus et écrits par accesseurs), `ParticleStream`, `ParticleOptions` (modèle `EffectOptions` : couche, profondeur, rotation, échelle x/y, teinte, vitesse ajoutée, repère), `ParticleFrame2D`, `IParticleBehavior`. Tests sans GL, `Random` à graine : débit identique à 30, 60 et 144 ticks par seconde, naissances sur le trajet, pause, préchauffage, ordre stable, `REFUSE` et `REPLACE_OLDEST`, `then` et héritage, trois repères, places de `burst` réutilisées, réserve vide recyclée (mille `burst` à mille profondeurs : nombre de réserves borné), rechargement, comportement d'un jeu, exception d'un comportement (signalée, réserve arrêtée, les autres continuent), allocation nulle une fois stable.
5. **Grille.** `Particles2D.setGrid(IArcadeGrid, float pixelsPerUnit)` et les quatre collisions. Tests avec `ArrayArcadeGrid` : particule rapide qui ne traverse pas, rebond, arrêt, case partielle, `ONE_WAY` par-dessus et par-dessous, repère décalé, `DIE` suivi de `then`.
6. **Rendu.** `DrawBatch2D.putInstances`, `BatchFormats.PARTICLE`, shader `particle2D`, dessin interpolé, images et clips (UV calculées une fois, refaites si la version change), culling, références de textures. Tests : `putInstances` (taille fausse refusée, mélange avec `put`, tampon qui grandit), `BatchFormat.check` ; test GL à fenêtre cachée (pixels d'une particule alpha, d'une additive, d'une tournée) ; aucune fuite après `unload` ; banc `ParticlesBenchTest` à 20 000. Vérification en jeu.
7. **Entités.** `EntityWorld.particles()` ; `drawLayers` fusionne l'ordre des entités et celui des réserves, donc aussi entre les tranches d'une carte ; `ParticleComponent` (suit l'entité ; retirée ou inactive, elle n'émet plus, ses particules finissent leur vie ; en repère local elles partent avec elle). Tests : ordre avec couches et profondeurs égales, `drawLayers` par morceaux sans doublon ni oubli, monde mis à jour à la main, retrait de l'entité, `clear`.
8. **Lua.** `entities.burst`, `self:burst`, composant `particles` ; `ScriptRequires` précharge le nom donné à `burst(` et à `effect = "…"` du composant. Tests sur le modèle de `ScriptFlashTest`.
9. **Mesures et commande.** Objet `particles2D` dans `EngineStats` (réserves, vivantes, dessinées, refusées, temps de simulation) ; commande `particles` (`DEV`) : liste des réserves en texte et JSON (vivantes, capacité, pic, refus), `particles burst <effet> <x> <y>` pour essayer un effet sans code. Tests de la commande et du JSON.
10. **Démo** (ci-dessous) et vérification en jeu, `leakcheck Particles2D`.
11. **Manuel** : guide anglais `manual/en/guides/particles.md` (premier effet, fichier, émetteur sur une entité, marques posées, forme et comportement d'un jeu), exemples testés dans `manual/examples` ; `MarksOnTheGround` y montre un sol qui défile.
12. **Documents**, bilan, vérifications finales.

Les étapes 2 à 7 se fusionnent ensemble.

## Démo
- Nouvelle scène `Particles2D` (groupe `RENDERING_2D`, inscrite dans `DemoScenes`) : `Sprites2D` et `Materials2D` ont déjà beaucoup de zones. Même nom que la classe du moteur, écrite alors avec son package, comme la scène `Lighting2D`.
- Zones : `ambient` (poussière éclairée, braises additives), `bursts` (impact au clic, explosion à plusieurs émetteurs), `grid` (gouttes et éclaboussures, rebonds), `marks` (sol qui défile, traces, débris qui passent dessous), `code` (effet construit en Java, forme et comportement de la démo). Compteurs affichés depuis `stats`.
- Images : couleur seule ou textures déjà dans `resources/` ; une image ajoutée s'inscrit dans `licence.md`.
- `Stress2D` : un mode « particules » ajouté **après** les modes existants, avec son seuil dans `tools/stress.py`.

## Documents à mettre à jour à la fin
- `docs/architecture/particules-2d.md` (nouveau) et sa ligne dans `index.md` ; `rendu-lot-2d.md` (`putInstances`, format), `entites.md` (ordre de dessin, `particles()`), `scripts-entites.md`, `demo.md`, `ressources-cpu.md` (type `.particles`).
- `docs/debug-tools.md` (commande `particles`, `stats`), `docs/tests.md`, `docs/decisions.md` (réserves partagées et recyclées, processeur, marque = réglage, `then`).
- `docs/limites.md` : nouvelle section « Particules 2D » (voir « Hors périmètre ») ; ligne « Formes vectorielles écrites valeur par valeur » réécrite (`putInstances` existe, reste à y passer les formes) ; ligne « Réserve d'effets » des Scripts : renvoyer aux particules pour les effets nombreux ; trois lecteurs de couleur en texte à réunir (relevé).
- `docs/current.md` : supprimer « Particules » et « Marques posées » ; retirer du paragraphe d'introduction ce qui parle des particules à faire.
- `Dualz/docs/notes-moteur.md` (traces, débris, repère du sol) et `historia-vision-stone/docs/notes-moteur.md` (poussière, gouttes, braises, impacts), marqués « (moteur, branche `feature/particles-2d`) », en disant que l'ajout demande de réinstaller le moteur.
- Supprimer ce plan : discussion B, pas avant.

## Hors périmètre (à noter dans `limites.md`, « Particules 2D »)
- Traînée laissée par une particule pendant sa vie, ruban continu, émission par distance parcourue.
- Tri particule par particule avec les sprites ; plusieurs textures dans un émetteur ; flash d'une particule.
- Collision avec les corps, les plateformes mobiles, les zones de découpe ; repère qui tourne.
- Réglage global de densité (accessibilité, performance) : à revoir avec « Options et menus du jeu ».
- Marques très nombreuses gravées dans une texture ; décalage d'un repère très grand (précision des `float` après des heures de défilement).
- Simulation sur GPU (`futur-discussion.md`) ; éditeur visuel d'effets ; passage des formes vectorielles à `putInstances`.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A**
  - Étapes 1 à 7 : Fable 5.2, effort `high` (API publique durable, simulation et ordre de dessin délicats, gros fichiers `DrawBatch2D` et `EntityWorld`).
  - Étapes 8 à 12 : Sonnet 5.6, effort `medium` (modèles existants à suivre, démo, manuel, documents).
- **Discussion B** : Fable 5.2, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/particules-2d.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/particles-2d`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Particles2D`, zones `ambient`, `bursts`, `grid`, `marks`, `code` : fluidité du mouvement, pause, débris qui passent sous les sprites, braises lumineuses dans le noir). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/particles-2d`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A)

**Étapes 1 à 12 faites**, un commit par étape sur `feature/particles-2d` (l'étape 12 en deux : relecture du diff, documents). État final : `docs/architecture/particules-2d.md`.

### Écarts au plan, et raison
- **Références GL par émetteur, au premier dessin** (plan : par réserve, à sa création) : la simulation reste sans GL, donc testable sans fenêtre, et une réserve recyclée ne prend ni ne rend sa texture à chaque `burst`. Rendues quand la dernière réserve de l'émetteur part, à `clear()` et à `unload()`.
- **Recyclage d'une réserve après une seconde vide**, pas aussitôt : même raison.
- **`ParticleEffectLoader` obligatoire** (`LibraryLoaders.mandatory`) : `entities.burst` trouve un effet sans que le jeu inscrive rien.
- **Une suite (`then`) vit dans le repère de la particule qui la lance**, quel que soit son propre `space` ; elle hérite aussi de la teinte. Un émetteur visé par `then` doit avoir une salve et pas de débit (refus à la construction).
- **Comportements du jeu non appliqués** pendant le préchauffage ni la part de tick déjà vécue à la naissance : ils reçoivent toute une réserve, pas une particule.
- **Clip dessiné dans le quad de sa première frame**, origines ignorées (particule centrée).
- **API en plus** : `ParticleStream.remove`, `setLayer`, `setDepth` ; `Particles2D.drawBegin`/`drawBefore`/`drawEnd` publics (fusion avec un ordre de dessin), `setCamera`, `Particles2D(nom)` ; fichier : `scale`, `spin`, `rotation`, `drag`, `bounce`, `duration`, `"lifetime": "infinite"`.
- **Émetteurs d'un fichier joués par ordre alphabétique** : un objet JSON n'a pas d'ordre.
- **Lua** : `self.particles:setRate(facteur)` et `rate()` plutôt qu'un champ `rate` (les sous-objets n'ont que des méthodes) ; pas de repère du jeu.
- **`stats.particles2D`** : `groups`, `alive`, `drawnPerFrame`, `refusedPerSecond`, `simulationMsPerFrame` (par frame ou par seconde comme les autres compteurs).
- **Contact avec la grille approché par moitiés** : sans cela, `STOP` arrêtait jusqu'à une case avant le mur.
- **`burst` est un nom réservé des scripts d'entité** (comme `effect`, `spawn`) : un script qui définit une fonction de ce nom est refusé ; aucun dans les jeux ni la démo au 2026-12-25, un script de test renommé.
- **Plancher de couverture** regardé une fois, à la fin, au lieu de chaque commit de tests.

### Vérifié
- **Suite complète** sur `3a5b760d`, par `python tools/coverage.py --check` (même suite que `mvn test`, GL compris) : 5 374 tests, 0 échec ; lignes couvertes 91,83 %, plancher 91 % inchangé (en points entiers).
- `python tools/manual.py build` : construction stricte des deux langues ; `python -m unittest discover -s tools/tests` : 216 tests.
- En jeu (`scenario.py`, scène `Particles2D`) : cinq zones, régions de texture, clip, rotation, traces et débris au sol vus sur deux captures ; aucun problème au journal ; `leakcheck Particles2D` : aucune fuite.
- Performance (machine de l'utilisateur) : 20 000 particules en 0,64 ms par frame (cible 2 ms) ; `tools/stress.py --case particles` : 32 000 particules, 0,17 ms de rendu, un appel ; aucune allocation une fois stable.

### À vérifier à la main (scène `Particles2D`, Page Down passe d'une zone à l'autre)
- `ambient` : la poussière se voit surtout sous la lumière qui passe, les braises restent vives dans le noir.
- `bursts` : clic gauche = impact sous la souris ; X = explosion (débris, éclair, fumée animée).
- `grid` : les gouttes éclaboussent sur le sol et la dalle, les balles rebondissent, rien ne traverse.
- `marks` : les débris passent au-dessus du véhicule, puis dessous une fois au sol ; traces et sol défilent ensemble, sans glisser l'un sur l'autre.
- `code` : le cœur tourne en se défaisant.
- Partout : mouvement fluide ; P fige tout, puis reprend sans saut.

### Pour la discussion B
- `Dualz/docs/notes-moteur.md` et `historia-vision-stone/docs/notes-moteur.md` ont reçu leur note ; non commités (les deux fichiers avaient déjà des changements en attente).
- `python tools/manual.py affected --base dev` : pages à relire ; `manual/fr/guides/entity-scripts.md` et `animations.md` sont en retard sur l'anglais (bandeau, traduction en lot avant une version).
