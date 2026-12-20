# Requêtes du monde arcade (Java, commande, Lua)

**Statut : validé.** Petite demande d'Historia prise hors du gros point en cours (`current.md` : « Éclairage 2D et ombres », dont l'objectif « Grille qui change sous un corps » s'appuiera sur ces requêtes).

Décisions prises :
- périmètre : requêtes Java + commande + Lua ; pas de zones de déclenchement (`onEnter`/`onExit`) ;
- filtre : masque de catégories + un corps exclu, résultats dans une liste fournie, sans allocation ;
- API Java : `fits(ArcadeBody)`, `bodiesIn(x, y, l, h, masque, exclu, out)`, `bodiesOverlapping(corps, masque, out)` ;
- Lua : module `physics` (`physics.bodiesIn` → entités, `physics.fits`), `self.body:fits()`, `self.body:isInWorld()` ;
- sous-commande de debug `physics query` ;
- démo : touche V de `PhysicsCrates2D` (boîte de requête sous la souris) ; `EntitiesLevel` passe à `fits(corps)` ;
- étape à part : `self.animation:has(clip)` et `frames(clip)` en Lua.

## Pour démarrer
- Lire : `docs/architecture/physique-arcade.md` (« Grille », « Place libre », « Debug »), `docs/architecture/scripts-entites.md` (« Sous-objets », « Animations d'un script »), `docs/architecture/scripts.md` (modules du moteur), `docs/debug-tools.md` (commande `physics`), `docs/limites.md` section « Physique arcade », `docs/tests.md` (Grep `physics/arcade` et `scripts`).
- Branche de sujet depuis `dev` : `feature/arcade-queries`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).

## Contexte : ce qui existe
- `mightylib/.../physics/arcade/ArcadeWorld2D.java` : `fits(x, y, l, h)` (unités arrondies au pixel comme `setPosition`/`setSize`, calculs en `long`, `MAX_FIT_CELLS`, `boxOverlaps` privée) dit si une boîte ne chevauche aucune case `SOLID` ni boîte d'une telle case (`ONE_WAY` et corps ignorés, vrai sans grille). Rien pour un corps tel qu'il est (en pixels), rien pour les corps d'une zone.
- `ArcadeSpatialHash.query(left, top, right, bottom)` (package-private, pixels, bords droit et bas exclus) : corps d'une boîte, chacun une fois (`queryMark`), dans l'ordre du monde, résultats dans un tableau réutilisé (`result(i)`, `releaseResults()`). `ArcadeSolver` l'appelle (ligne ~536) ; son mode `exhaustive` (tests, `ArcadeScaleTest`) parcourt tous les corps. L'écouteur reçoit les événements **à la fin du pas** (`ArcadeEvents`), une fois la requête du solveur relâchée : une requête publique appelée de l'écouteur ne gêne pas le solveur.
- `ArcadeBody` : `categories()`, `mask()`, `pixelX/Y`, `pixelWidth/Height`, `isInWorld()`, `userData()` ; `ArcadeBodyComponent` met l'entité dans `userData` (`entities/ArcadeBodyComponent.java:95`). `CollisionCategories.bit(nom)`/`mask(noms…)`.
- Contournements à remplacer :
  - démo `demo/.../scenes/entities/EntitiesLevel.java:260` `touchesSolid(ArcadeBody)` (copie de `fits` en pixels) ; Historia `RoomPlay.touchesSolid` (copie de celle de la démo) ;
  - Historia `RoomModule.occupied` (`room.occupied(self)`, porte qui attend qu'aucun corps ne la chevauche : `entities.findIn` puis composant cherché à la main) et `RoomModule.frames` (`room.frames(self, clip)`).
- Lua : sous-objet `body` (`entities/internal/EngineEntityScripting.java`, `scripting.component(ArcadeBodyComponent.class, "body")` : `velocity`, `setSolid`, `move`, `setCategory`, `setMask`, `inCategory`, `collidesWith`… ; `Bit(arcade, call, nom)` lit une catégorie) ; un sous-objet se lit sur n'importe quelle entité (`other.body`) par la classe du composant. Module `entities` (`main/internal/EngineScriptModules.java:130`, `findIn` rend `EScriptType.ENTITIES`). Monde physique d'un script : `entity.world().physics()` (`ReadBody`, erreur « no physics world » sinon). Sous-objet `animation` (même fichier, ligne ~174).
- Démo `PhysicsCrates2D` (`demo/.../scenes/PhysicsCrates2D.java`) : une salle, caméra qui suit (pas de `DemoZones`), souris = édition des tuiles (clic, clic droit, C, P) ; touches prises : flèches, WASD, Espace, E, K, F, R, Tab, X (secousse), M, N, B, G. **V est libre.**
- Tests existants : `ArcadeFitsTest`, `ArcadeScaleTest` (hachage = exhaustif), `PhysicsGenComTest` (commande `physics`), `EntityAreaTest` (`findIn`), `ScriptDeclarationsTest`.
- Manuel : `manual/en/guides/arcade-physics.md` ; exemples `manual/examples/.../Platformer.java`, `LuaGoblin.java`.
- Ailleurs : Phaser Arcade `physics.overlapRect(x, y, w, h, includeDynamic, includeStatic)` ; Godot `intersect_shape` avec `collision_mask` et `exclude` ; bump.lua `queryRect` avec filtre. Modèle commun : requête du monde, filtrée par masque, avec exclusion ; notre `fits` = leur test contre le décor statique.

## Décisions
- `fits(ArcadeBody body)` : la boîte en pixels du corps (`pixelX/Y`, `pixelWidth/Height`), là où il est, sans passer par les unités ; même règle que `fits(x, y, l, h)` (routine commune en pixels `long`), corps hors du monde accepté (un corps porté qu'on va reposer).
- `int bodiesIn(float x, float y, float width, float height, int mask, ArcadeBody exclude, List<ArcadeBody> out)` : unités arrondies comme `fits` (mêmes refus), bords exclus (une boîte qui touche un corps ne le trouve pas), corps du monde seulement (acteurs et cinématiques), retenu si `(categories & mask) != 0`, `exclude` peut être `null` ; **`out` vidé puis rempli** dans l'ordre du monde ; rend le nombre. Constante pour « toutes les catégories » (`ALL_CATEGORIES = -1` ou équivalent dans `CollisionCategories`, nom à confirmer en lisant la classe).
- `int bodiesOverlapping(ArcadeBody body, int mask, List<ArcadeBody> out)` : la boîte en pixels du corps, lui exclu ; corps hors du monde accepté.
- Thread des pas, comme `fits` ; appel permis depuis l'écouteur (fin du pas) ; pas réentrant pendant un pas en cours (le solveur ne rappelle pas de code du jeu au milieu d'un pas : rien à garder de plus, le dire dans la Javadoc).
- Sans allocation quand `out` a la place (test) ; même résultat en mode hachage et en mode exhaustif.
- Lua : module `physics` (nom du système) : `physics.bodiesIn(x, y, l, h[, catégories])` → entités (l'`userData` d'un corps qui est une `Entity` ; un corps sans entité est ignoré), l'entité qui appelle exclue ; `catégories` = table de noms facultative (absente = toutes, nom inconnu = erreur à la ligne, comme `Bit`) ; `physics.fits(x, y, l, h)`. Monde = `world().physics()` de l'entité qui appelle, absent = erreur à la ligne (même message que `ReadBody`).
- Sous-objet `body` : `fits()` et `isInWorld()`.
- Sous-objet `animation` : `has(clip)` faux et `frames(clip)` 0 quand l'entité n'a pas d'animation, que le clip n'existe pas ou que son jeu d'animations n'est pas encore chargé (comme `room.frames`) ; la description de la fonction le dit.
- Commande `physics query <x> <y> <l> <h> [catégories…] [monde]` (`DEV`) : `data` = `fits` et `bodies` (`index`, `name`, `role`) ; `message` lisible (nombre de corps, libre ou non).
- Démo : V dans `PhysicsCrates2D` affiche ou cache une boîte de requête de 3 × 2 unités sous la souris (corps trouvés surlignés, contour vert si `fits`, rouge sinon), sans clic ni allocation par frame ; aide mise à jour.

## Étapes
1. **`fits(ArcadeBody)`** — `ArcadeWorld2D` (routine commune en pixels extraite de `fits(x, y, l, h)`), `EntitiesLevel` (`touchesSolid` supprimée, `!physics.fits(body)`). Tests dans `ArcadeFitsTest` : corps au bord d'une case libre, dans une boîte de case, sur une `ONE_WAY`, hors du monde, sans grille, même réponse que `fits` aux unités du corps. Fusionnable seule.
2. **`bodiesIn` et `bodiesOverlapping`** — `ArcadeWorld2D`, `ArcadeSpatialHash` (lecture des résultats copiée dans `out` puis `releaseResults`), branche exhaustive. Nouveau `ArcadeQueryTest` : bords exclus, masque (une catégorie, plusieurs, aucune, toutes), exclu, corps retiré absent, corps déplacé par `setPosition` entre deux pas trouvé à sa nouvelle place, ordre du monde, `out` vidé, hachage = exhaustif sur des scènes aléatoires (modèle de `ArcadeScaleTest`), appel depuis l'écouteur, aucune allocation, boîte refusée comme `fits`.
3. **Commande `physics query`** — classe de la commande `physics` (trouver par Grep `"bodies"` dans `utils/enginecommand/internal`), syntaxe déclarée. Tests dans `PhysicsGenComTest` : corps trouvés, catégories par nom, nom inconnu, monde nommé, `fits`.
4. **Lua : module `physics` et `body:fits()`/`isInWorld()`** — `EngineScriptModules` (module), `EngineEntityScripting` (sous-objet `body`). Tests Lua sans GL (avec ceux de `findIn` : `EntityAreaTest`, ou un `PhysicsScriptModuleTest`) : entités trouvées, appelant exclu, corps sans entité ignoré, catégories, nom inconnu à la ligne, sans monde physique à la ligne, `other.body:isInWorld()` d'une entité Java, `fits`.
5. **Lua : `self.animation:has(clip)` et `frames(clip)`** — `EngineEntityScripting` (sous-objet `animation`). Tests avec ceux des animations de scripts (Grep `"animation"` dans `mightylib/src/test`) : clip présent, absent, nombre d'images. Fusionnable seule.
6. **Démo et manuel** — `PhysicsCrates2D` (V, aide), page `manual/en/guides/arcade-physics.md` (section « Queries » : `fits`, `bodiesIn`, `bodiesOverlapping`, Lua), un exemple testé dans `manual/examples` (Grep `ArcadeWorld2D` : `Platformer.java` ou nouvel exemple). Vérification en jeu (prévenir) : `python tools/scenario.py "scene PhysicsCrates2D" wait-loaded "window \"Physics crates\"" "?physics query 2 2 3 2" "input key V" "wait 2"`, puis une capture `--rect` de la boîte seulement si le texte ne suffit pas.
7. **Docs et Historia** — documents ci-dessous ; dans le dépôt du jeu : supprimer **toutes** les lignes de `docs/manques-moteur.md` rangées par ce plan (les deux de la physique arcade sur le chevauchement et le Lua des clips sont faites ici ; découpe, grille qui change, zone partagée, émissif, normal maps sont dans `current.md` ; bloom, flou, brume dans « Effets 2D » de `later.md`), et écrire dans `docs/notes-moteur.md` (section physique / scripts) « (moteur, branche `feature/arcade-queries`) » : remplacer `RoomPlay.touchesSolid` par `world.fits(body)`, `room.occupied` par `physics.bodiesIn`, `room.frames` par `self.animation:frames`.

## Démo
`PhysicsCrates2D` (groupe des jeux, banc d'essai) : touche V, pas de nouvelle scène ni de zone (la scène n'a pas de `DemoZones`). `EntitiesLevel` passe à `fits(corps)`. Exemple du manuel testé.

## Documents à mettre à jour à la fin
- `docs/architecture/physique-arcade.md` : « Place libre » → « Requêtes » (`fits` des deux formes, `bodiesIn`, `bodiesOverlapping`, règles, thread), tests ; `docs/architecture/scripts-entites.md` (module `physics`, `body:fits`/`isInWorld`, `animation:has`/`frames`), `docs/architecture/scripts.md` si les modules du moteur y sont listés.
- `docs/debug-tools.md` : `physics query`.
- `docs/limites.md`, « Physique arcade » : la ligne « zones de déclenchement, requêtes (boîte, rayon), événements de chevauchement » réduite à ce qui reste (requête par rayon et par point, zones et `onEnter`/`onExit`).
- `docs/later.md` : supprimer la petite demande « Corps d'une autre entité vu d'un script ».
- `docs/tests.md` : `ArcadeFitsTest`, `ArcadeQueryTest`, `PhysicsGenComTest`, tests Lua ; plancher de couverture relevé si besoin.
- `docs/decisions.md` : rien, sauf si la constante « toutes les catégories » devient une règle des catégories.
- `current.md` : rien (le gros point est l'éclairage).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Zones de déclenchement et `onEnter`/`onExit`, requêtes par rayon et par point : `limites.md`, « Physique arcade ».
- Grille qui change sous un corps, place libre la plus proche, zones de découpe : `current.md` (objectifs « Grille qui change sous un corps », « Zone de découpe partagée »).

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 et 2 : Opus 5.5, effort `high` (API publique durable, hachage spatial, pixels en `long`).
- Étapes 3 à 6 : Opus 5.5, effort `medium` (motifs existants : commande, modules Lua, démo).
- Étape 7 : Sonnet 5.5, effort `medium` (docs).
- Discussion B : Opus 5.5, effort `high` (relire l'API et le diff au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/requetes-physique-arcade.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/arcade-queries`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`PhysicsCrates2D` : V, boîte sous la souris, corps surlignés, contour vert ou rouge ; `EntitiesLevel` : carte relue avec un mur sur le joueur ; Historia après `python tools/install.py` : porte qui attend, levier). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/arcade-queries`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Fait, un commit par étape : `fits(ArcadeBody)` (routine commune en pixels `long`, `EntitiesLevel.touchesSolid` supprimée) ; `bodiesIn`, `bodiesOverlapping`, `CollisionCategories.ALL_BITS` ; commande `physics query` ; module Lua `physics` (`bodiesIn`, `fits`), `body:fits()`, `body:isInWorld()` ; `animation:has(clip)`, `frames(clip)` ; touche V de `PhysicsCrates2D`, section « Queries » du manuel, exemple testé (`Platformer#query`, `PlatformerQueryTest`), Lua des pages `entity-scripts` (en, fr) ; docs ; Historia (`manques-moteur.md` vidé de ses huit lignes rangées, note dans `notes-moteur.md`, section « Scripts Lua » ; rien commité dans son dépôt).

Écarts au plan :
- **Hachage spatial** : il suit `add`, `setPosition` et `setSize` tout de suite (`ArcadeSolver.moved`) au lieu d'être resynchronisé sur tous les corps (`syncHash`, O(n)) avant chaque pas, `move` et `dropThrough` : une requête entre deux pas voit un corps déplacé sans parcourir tous les corps (et `move` d'une patrouille n'est plus O(n)). Une requête dont la boîte couvre plus de cases du hachage qu'il n'y a de corps parcourt tous les corps (même résultat, testé).
- **Refus de `bodiesIn`** : ceux de la boîte (position non finie, côté sous un pixel, hors des pixels d'un corps) ; pas `MAX_FIT_CELLS` ni les cases hors des `int`, puisque aucune case de la grille n'est lue.
- **Commande** : `physics query <x> <y> <l> <h> [catégories…] [--world <monde>]` : un argument variadique est le dernier de sa branche, le monde passe donc en option ; sans `--world`, le seul monde, refus s'il y en a plusieurs.
- **Lua, catégories** (décidé avec l'utilisateur) : jusqu'à quatre noms en arguments `SYMBOL` facultatifs (`physics.bodiesIn(x, y, l, h, "actor", "crate")`), pas une table : le pont refuse une liste et lit une table dans de nouveaux objets à chaque appel.
- **`body:fits()`** : hors du monde physique, à la place où `setSolid(true)` mettrait le corps (coin de l'entité plus son décalage), car le corps d'une entité portée ne suit plus l'entité ; dans le monde, `fits(corps)`.
- **Animations** : `Animator.frameCount(nom)` (Java, testé) sert `has` et `frames` ; `Animator.has` garde sa règle (vrai pendant le chargement, pour `play`).
- `LuaGenComTest` compte neuf modules du moteur.

Vérifié : suite complète (`mvn -o test` : 3 505, 337, 252 et 42 tests, aucun échec), `scenario.py` (`PhysicsCrates2D` : `physics query 2 2 3 2` libre et vide, `physics query 0 0 30 17 actor` trois caisses et case solide, touche V, aucune erreur ni avertissement), `manual.py build` sans problème. Couverture non mesurée (`tools/coverage.py` non lancé).

À vérifier à la main :
- `PhysicsCrates2D` : V affiche une boîte de 3 × 2 unités sous la souris qui la suit, corps trouvés surlignés en blanc, contour vert sur du vide, rouge sur une tuile solide ; V la cache ; aide (F1) à jour.
- `EntitiesLevel` (scène des entités) : carte relue avec un mur posé sur le joueur : il repart à son arrivée.
- Historia après `python tools/install.py` et les remplacements de sa note : porte qui attend qu'aucun corps ne la chevauche (`physics.bodiesIn`), levier avec ou sans retour `switchOff` (`self.animation:has`).
