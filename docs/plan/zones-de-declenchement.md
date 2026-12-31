# Zones de déclenchement de la physique arcade

**Statut : validé** (2026-12-31).

Une zone détecte les corps qui y entrent et en sortent, sans rien bloquer : salle mortelle, sortie de salle, détection d'un ennemi, plaque de pression, déclencheur de dialogue.

Décisions de l'utilisateur (2026-12-31) :
1. Un **objet à part** (`ArcadeZone`), pas un rôle de corps : une entité a son corps et sa zone.
2. Rappels Lua **`onZoneEnter(self, other)`** et **`onZoneExit(self, other)`**.
3. **Chaque entrée a exactement une sortie**, disparition comprise (`other` = `nil` pour une entité qui n'est plus dans un monde).
4. Par défaut, une zone détecte la catégorie **`actor`**.

## Pour démarrer
- Lire : `docs/architecture/physique-arcade.md` (Grille « Requêtes », « Corps », « Événements d'un corps pour son entité »), `docs/architecture/entites.md` (« Événements du corps », « Zone de découpe portée »), `docs/architecture/scripts-entites.md` (déclarables), points 7, 14 et 16 de `docs/bonnes-pratiques.md`.
- Branche : `feature/arcade-zones`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Chemins depuis `mightylib/src/main/java/io/github/mightycode/mightylib/`.

- **Le manque** : le test est réécrit à la main à chaque tick (`resources/scripts/demo/platformer/zone.lua` et `exit.lua`, `Exit` de `demo/…/scenes/entities/DemoEntities.java`, `touchDeathZones` et les sorties de `RoomPlay` dans Historia), sans entrée ni sortie. `docs/limites.md`, « Physique arcade », le prévoyait par un `role = "zone"` : écarté (décision 1). Aucune ligne en attente dans les `docs/manques-moteur.md` des jeux.
- **À réutiliser** :
  - `physics/arcade/ArcadeSolver.query(gauche, haut, droite, bas, masque, exclu, out)` : corps d'une boîte en pixels, dans l'ordre du monde, sans allocation (derrière `ArcadeWorld2D.bodiesIn`).
  - `ArcadeWorld2D.step(float)` : `solver.step`, puis `events.dispatch(listener)` ; `stepping` interdit un pas réentrant.
  - `entities/ArcadeBodyComponent` et `entities/internal/BodyCallbacks` : événements notés pendant le pas, dits dans l'`update` de l'entité, écouteur du jeu puis script.
  - `entities/Cutout2DComponent` et `EntityWorld.placeCutouts()` : zone portée, replacée à la fin de la passe et après les signaux.
  - `entities/internal/CutoutDeclaration` : modèle d'un déclarable avec ses refus ; `EngineEntityScripting` inscrit composants, déclarables et rappels.
  - `ScriptComponent.redeclare` : reprend la vitesse d'un corps et l'état d'un son au rechargement ; `ScriptComponent.tableOf` rend `null` pour une entité hors d'un monde.
  - `ArcadeWorld2D.debugDraw`, `describe`, `PhysicsAccess`, `utils/enginecommand/internal/PhysicsGenCom`.
- **Tests voisins** : `ArcadeQueryTest`, `EntityBodyEventsTest`, `ScriptModulesTest`, `PhysicsGenComTest`, `EntityMethodsTest` (compte les rappels du moteur : 16).
- **Ailleurs** : Godot (`Area2D`) et Box2D 3.1 (capteurs) mettent la liste à jour une fois par pas et la rendent lisible ; Unity ne garantit pas la sortie d'un objet détruit dans un déclencheur, défaut souvent contourné par une liste tenue à la main.

## Décisions
- **Nom `zone`** : `ArcadeZone`, `ArcadeZoneComponent`, `self.zone`. Les autres zones du moteur ont leur qualificatif (`CutoutZone2D`, `AmbientLightZone2D`).
- **Le solveur, `bodies()`, les requêtes et les rayons ne changent pas** : une zone n'est pas un corps, rien ne la trouve ni ne bute dessus.
- **Seuls les corps du monde arcade sont détectés**, pas la grille, pas les autres zones, jamais le corps de la même entité. Une entité sans corps n'est pas vue (`entities.findIn` reste pour elle).
- **Contenu relu à la fin de chaque pas**, après les contacts, à la place finale des corps. Boîte arrondie au pixel et bords exclus, comme `bodiesIn`. Un corps qui traverse toute la zone en un pas n'est pas vu.
- **Deux niveaux de rappel** : `IArcadeZoneListener` de la zone, à la fin du pas, pour un jeu sans entités ; le composant, dans l'`update` de son entité, où tout est permis (créer, retirer, déplacer).
- **Le composant compare, il ne rejoue pas une file** : à chaque `update`, les entités présentes sont comparées à celles déjà dites ; les différences donnent les sorties, puis les entrées. Pourquoi : c'est ce qui garantit une sortie par entrée quand l'entité dormait hors de la zone active, quand le corps a disparu ou quand la zone a été éteinte. Conséquence : un aller-retour entre deux `update` n'est pas dit.
- **Zone endormie** (entité hors de la zone active) : rien n'est dit ; au réveil, une seule différence avec ce qui avait été dit.
- **Zone éteinte** (`setEnabled(false)`) : vide, donc sorties dites à l'`update` suivant. **Entité de la zone retirée** : rien ne lui est dit, elle a `onRemoved`.
- **Rechargement du script** : la nouvelle zone reprend la liste des entités déjà dites ; personne n'entre une seconde fois.
- **Une entité à plusieurs boîtes compte une fois** ; elle sort quand sa dernière boîte est sortie.
- **Place** : attachée au corps de l'entité tant qu'il est dans le monde de physique (exacte dès la fin du pas), sinon à la position de l'entité, relue en fin de passe comme les zones de découpe.
- **Un rectangle par zone, une zone déclarée par script** ; en Java, autant de composants que voulu ; en Lua, d'autres zones par des entités attachées.
- **Pas de rappel « reste dedans »** : `self.zone:entities()` dans `update`.

## Étapes (un commit chacune)

### 1. La zone du monde arcade
- `physics/arcade/ArcadeZone.java` (`final`, créée par `ArcadeWorld2D.createZone(x, y, largeur, hauteur)`, unités) : `setPosition`, `setSize`, `attachTo(corps, dx, dy)` / `detach()`, `mask` / `setMask` (défaut `ACTOR_BIT`), `setExcluded(corps)` (ce corps et son ensemble de boîtes, même règle que `ArcadeLine.setOf` : la partager), `setEnabled` / `isEnabled`, `bodies()` (vue, ordre du monde), `contains(corps)`, `isEmpty()`, `userData`, nom, `setListener`.
- `physics/arcade/IArcadeZoneListener.java` : `onZoneEnter(zone, corps)`, `onZoneExit(zone, corps)`, vides par défaut.
- `ArcadeWorld2D` : `createZone`, `add` / `remove(zone)`, `zones()` ; dans `step`, relecture des zones après `solver.step`, avant tout écouteur ; puis événements des corps, puis ceux des zones (sorties avant entrées). Un corps sorti du monde n'est plus dans `bodies()` aussitôt ; sa sortie est dite au pas suivant.
- Comparaison par marque entière sur le corps (pas de recherche dans une liste) ; aucune allocation une fois les listes grandies ; aucun coût sans zone.
- Un écouteur peut retirer un corps, une zone, ou changer la zone pendant l'appel.
- Tests `ArcadeZoneTest` : entrée et sortie au bon pas, bords exclus, masque, défaut `actor`, cinématique par `solid`, corps exclu et ses boîtes, corps ou zone retirés, zone éteinte puis rallumée, zone attachée (aucun pas de retard), taille changée, ordre sorties puis entrées, changements dans l'écouteur, unités et refus, aucune allocation ; mondes tirés au hasard : contenu = `bodiesIn`, et entrées moins sorties = contenu.

### 2. Le composant d'entité
- `entities/ArcadeZoneComponent.java` (`final`) : boîte de l'entité par défaut ou `setBox(dx, dy, largeur, hauteur)` ; `setDetects(masque)`, `setEnabled`, `entities()`, `contains(entité)`, `setListener(IZoneListener)`, `zone()`. Monde de physique : celui d'`EntityWorld.physics()`, erreur claire sans lui.
- `entities/IZoneListener.java` : `onZoneEnter(entité)`, `onZoneExit(entité)` ; en Java l'entité est toujours donnée, `isInWorld()` dit si elle a disparu.
- `entities()` et `contains` rendent ce qui a été **dit**, en accord avec les rappels.
- `EntityWorld` : place des zones non attachées avec `placeCutouts()` (même passe, même traitement d'une exception).
- Arrêt des rappels dès que l'un d'eux retire l'entité ou la zone (modèle `EventTeller`).
- Tests `EntityZoneTest` : entrée, sortie, entité détruite dans la zone, objet ramassé (`setSolid(false)`), zone et corps de la même entité, plusieurs boîtes, zone sans corps portée par un porteur mis à jour après elle, hors de la zone active puis réveil, plusieurs pas dans un tick, entité retirée pendant un rappel, moteur sans fenêtre.

### 3. Les scripts
- `entities/internal/ZoneDeclaration.java`, déclarable `zone` : `box` (`{x, y, largeur, hauteur}`), `detects` (noms de catégories, inconnu refusé avec la liste), `enabled`.
- Sous-objet `self.zone` : `entities([out])`, `count()`, `contains(entité)`, `setEnabled`, `isEnabled`, `setBox`.
- Rappels `onZoneEnter(other)` et `onZoneExit(other facultatif)` ; même gestion des tables que `BodyCallbacks.hit` (table prise avant l'appel, relâchée après).
- `ScriptComponent.redeclare` : la nouvelle zone reprend les entités déjà dites, aussi après une version refusée.
- `EntityMethodsTest` : 18 rappels.
- Tests `ScriptZoneTest` et une ressource Lua : déclaration, refus à la ligne, rappels, `other` à `nil`, rechargement sans seconde entrée, script sans rappel.

### 4. Les outils de debug
- `debugDraw` : contour de chaque zone, d'une autre couleur quand elle contient un corps ; zone éteinte non dessinée.
- `physics` : nombre de zones ; `physics zones [monde]` : boîte, catégories, état, corps présents.
- Tests : `PhysicsGenComTest`, `ArcadeDebugDrawTest`.

### 5. La démo (`LuaPlatformer2D`)
- `zone.lua` : déclare `zone`, compte par `onZoneEnter` / `onZoneExit`. Le nombre affiché ne compte plus que des corps : vérifier ses tests et le texte de la scène.
- `exit.lua` : `onZoneEnter`, le joueur seul.
- En jeu : `python tools/scenario.py "scene LuaPlatformer2D" wait-loaded "physics zones"`, puis `leakcheck LuaPlatformer2D`.

### 6. Manuel et documents
- `manual/en/guides/arcade-physics.md` : section « Zones that notice », avec un exemple Java testé. **Réécrire « Not there yet »** : le paragraphe dit encore que le rayon et la vitesse donnée par une plateforme n'existent pas, ce qui est faux depuis `rayCast` et `setKeepsCarrierVelocity`.
- `manual/en/guides/entity-scripts.md` : table des rappels, « Declare a zone », exemple Lua testé (plaque ou piège) dans `manual/examples`.
- Documents ci-dessous.

L'étape 1 peut être fusionnée seule ; les étapes 2 et 3 vont ensemble.

## Documents à mettre à jour à la fin
- `docs/architecture/physique-arcade.md` (zones), `entites.md` (composant), `scripts-entites.md` (déclarable, rappels), `demo.md` si la scène y est décrite.
- `docs/debug-tools.md` : `physics zones`, dessin.
- `docs/decisions.md` : objet à part, comparaison plutôt que file, une sortie par entrée.
- `docs/limites.md`, « Physique arcade » : retirer la ligne `[2]` des zones de déclenchement ; ajouter en `[3]` ce qui reste (« Hors périmètre »).
- `docs/tests.md` : les tests ajoutés.
- `docs/notes-moteur.md` d'Historia, « Joueur et ennemis au sol » : zones mortelles et sorties de `RoomPlay` par `ArcadeZoneComponent`, détection d'un ennemi par `components.zone` ; demande de réinstaller le moteur. Rien pour Dualz, qui n'utilise pas la physique arcade.
- `current.md` et `later.md` : rien à changer.
- Supprimer ce plan (discussion B).

## Hors périmètre
À noter en `[3]` dans `docs/limites.md` :
- zone ronde ou à plusieurs rectangles ; plusieurs zones déclarées par un même script ;
- corps rapide qui traverse une zone en un pas (test balayé) ;
- entités sans corps, autres zones ;
- classe Tiled toute faite qui publie un signal sans script ;
- zones comptées dans l'empreinte des rejeux (`StateProbe`).

Les zones de caméra par salle restent une ligne à part (« Caméra 2D »).

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A** : étapes 1 à 3, Claude Opus 5.6, effort `high` (API durable, ordre des événements, disparitions) ; étapes 4 à 6, Claude Sonnet 5.6, effort `medium` (outils, démo, docs sur des modèles existants).
- **Discussion B** : Claude Opus 5.6, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/zones-de-declenchement.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/arcade-zones`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `LuaPlatformer2D` : passer la grille et ressortir de la zone, le compteur suit ; toucher la sortie, la salle repart ; `physics draw on`, la zone change de couleur). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/arcade-zones`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Discussion A, étapes 1 à 5 (2026-12-31), branche `feature/arcade-zones`, partie de `09e36a7d0`. `dev` a avancé depuis (PR 333, sans conflit avec la branche).

### Fait
- Étape 1 : `ArcadeZone`, `IArcadeZoneListener`, `ArcadeZones` (interne au package), branchés dans `ArcadeWorld2D.step`.
- Étape 2 : `ArcadeZoneComponent`, `IZoneListener`, place des zones avec celle des découpes (`EntityWorld.placeZones`).
- Étape 3 : `ZoneDeclaration`, `ZoneCallbacks`, `self.zone`, reprise au rechargement (`ScriptComponent.redeclare`).
- Étape 4 : `physics zones [monde]`, nombre de zones dans `physics`, contour dans `debugDraw`.
- Étape 5 : `zone.lua` et `exit.lua` de `LuaPlatformer2D`.

### Écarts et précisions
- **Ordre des écouteurs de `ArcadeZone`** : les sorties de toutes les zones du monde d'abord, puis les entrées (le plan ne disait pas si l'ordre valait par zone) : un corps qui passe d'une zone à l'autre sort avant d'entrer.
- **`ArcadeZone` compare aussi, au lieu d'une file** : une zone retirée puis remise, un écouteur remplacé ou une exception dans un écouteur ne perdent ni ne doublent aucun événement.
- **Le composant attend un pas de physique** après la création, le rechargement ou le rallumage de sa zone avant de comparer : elle est encore vide, tout le monde serait dit sorti puis entré (ralenti, `update` sans pas).
- **Une entité dont le retrait est demandé est déjà partie** : sa sortie est dite avec `isInWorld()` faux, donc `other` à `nil` en Lua, même si son corps est encore dans la physique à cet instant.
- **La zone de la démo déclare `detects = { "actor", "enemy" }`** : l'ennemi est de la catégorie `enemy` seule, la valeur par défaut ne le voyait pas. À dire dans le manuel et dans la note d'Historia (un ennemi à catégorie propre échappe à une zone par défaut).
- `setPixelsPerUnit` et `setCollisionCategories` du monde sont refusés dès qu'une zone existe, comme pour un corps.
- `ArcadeLine.setOf` est devenu `ArcadeBody.wholeSolid()`, partagé par le rayon et la zone.
- `physics zones` donne aussi l'entité de chaque zone et de chaque corps présent (`owner`).

### Limite à noter en `[3]` dans `docs/limites.md`, en plus de « Hors périmètre »
- Une zone sans corps, portée par une entité qui en a un, est lue un pas derrière son porteur (sa place est celle de la fin de la passe précédente). Déclarer la zone sur l'entité qui a le corps l'évite.

### Vérifié
- Tests des systèmes touchés, à chaque étape, tous verts : `Arcade*Test` (complet à l'étape 1, puis `ArcadeZoneTest` et `ArcadeDebugDrawTest`), `EntityZoneTest`, `ScriptZoneTest`, `EntityBodyEventsTest`, `Cutout2DComponentTest`, `EntityAttachTest`, `*DeclarationTest`, `EntityMethodsTest`, `ScriptComponentTest`, `ScriptReloadTest`, `ScriptModulesTest`, `PhysicsGenComTest`, `*Command*Test`, `ApiStatusTest`, `PublicJavadocTest`, `ExtensionFieldsTest` ; démo : `LuaPlatformerTest`, `DemoScenesTest`.
- En jeu, sur `14106e8c3` (seuls une Javadoc et un test ont changé ensuite) : `scenario.py "scene LuaPlatformer2D" … "?physics zones" "?lua reload --all" "?physics zones" "leakcheck LuaPlatformer2D"` : deux zones, l'ennemi dans la sienne avant et après le rechargement, aucune fuite, 0 erreur, 0 avertissement.

### Reste à faire
- **Étape 6** : manuel (`arcade-physics.md`, `entity-scripts.md`, exemples testés) et « Documents à mettre à jour à la fin », dont la note à Historia.
- **Suite complète** (`mvn -o -q test`), pas lancée : sur le dernier commit avant la PR.
- **`python tools/manual.py build`**, pas lancé : avec l'étape 6.
- La suppression de ce plan (discussion B).

### À vérifier à la main (scène `LuaPlatformer2D`)
- Ouvrir la grille avec son levier, entrer dans la zone puis en ressortir : « in the zone » passe de 1 à 2, puis revient à 1.
- Casser le mur et toucher la sortie : la salle repart, « visits of the room » augmente de 1.
- `physics draw on` : la zone de l'ennemi est vert clair (un corps dedans), celle de la sortie est grise ; aucune capture n'a été faite des couleurs.
