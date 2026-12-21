# Plan — Grille qui change sous un corps

**Statut : validé.** Objectif de `docs/current.md` (gros point « Éclairage 2D et ombres »).

Décisions prises :
- État par acteur `ArcadeBody.isEmbedded()`, relu **à la fin de chaque pas** pour chaque acteur ; aucune version sur les grilles.
- Événement `IArcadeListener.onEmbed(corps)`, **une fois**, au passage libre → pris.
- Requête `ArcadeWorld2D.findFreePlace` : la place libre **la plus proche**, toutes directions, bornée.
- Requête immédiate `ArcadeWorld2D.embeddedBodies` (refuser une fermeture sans attendre le pas).
- **Solveur inchangé** : la règle du bord d'entrée reste ; ce qu'on fait d'un corps pris reste au jeu.
- Nom : **embedded**.
- Lua : `body:isEmbedded()` seul ; pas de rappel de script.
- Démo : zone `cutout` de `Lighting2D` ; exemple `HollowWall` du manuel complété.

## Pour démarrer
- Lire : `docs/architecture/physique-arcade.md` (en entier), `docs/architecture/decoupe-2d.md` (lignes « Découpe d'une case », « Collisions »), `docs/decisions.md` section « Physique arcade », `docs/limites.md` section « Physique arcade », `docs/debug-tools.md` (commande `physics`), `docs/manuel.md` avant l'étape 5.
- Branche de sujet depuis `dev` : `feature/arcade-embedded`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).

## Contexte : ce qui existe
Tout est dans `mightylib/src/main/java/io/github/mightycode/mightylib/physics/arcade/` sauf mention.
- `ArcadeWorld2D.fits(ArcadeBody)` et `fitsPixels(long, long, long, long)` (package-private) : vrai si la boîte ne chevauche aucune case `SOLID` ni boîte d'une telle case ; `ONE_WAY` et corps ignorés ; lève `IllegalArgumentException` au-delà de `MAX_FIT_CELLS` cases ou hors des cases de la grille. C'est **la règle de « pris »** : `isEmbedded` = `!fits(corps)` à la fin du pas.
- `ArcadeSolver.step` : porteurs, cinématiques, acteurs, puis `updateContacts(corps)` pour chaque corps (sondes d'un pixel par côté, `events.ground`), puis `events.dispatch(listener)` dans `ArcadeWorld2D.step(float)`. `ArcadeEvents` : tableaux réutilisés, types `hit`, `ground`, `crush`, envoyés dans l'ordre d'ajout.
- `IArcadeListener` (méthodes `default`) : `onHit`, `onLand`, `onLeaveGround`, `onCrush`. `onCrush` ne vient que d'un solide cinématique qui pousse un acteur coincé (`moveKinematic`).
- Règle du bord d'entrée (`gridBlocks`, `entersCell`) : une case ou une boîte ne bloque que le pixel qui y entre. Un acteur pris bouge donc dans ce qu'il chevauche et bute sur le bord suivant.
- Aucune grille n'a de version. `CutoutArcadeGrid` relit et redécoupe la case à chaque `cell` (mémo de la dernière case). `CutoutSet2D.version()` existe mais le monde ne la lit pas. Un rayon de zone qui change = `CutoutZone2D.setShape` (`Cutout2DComponent.setRadius`) : rien à ajouter, c'est un cas du test à chaque pas.
- Requêtes voisines à imiter (forme, Javadoc, refus, `out` vidé puis rempli dans l'ordre du monde, sans allocation) : `bodiesIn`, `bodiesOverlapping`, `ArcadeSolver.query`.
- États lus après le pas, à imiter : `isOnGround`, `stepsSinceGround` (remis à zéro par `remove`).
- L'écouteur du monde n'est relayé à aucun script d'entité. Le composant Lua `body` (`entities/internal/EngineEntityScripting.java`, vers la ligne 259) expose `isOnGround`, `isInWorld`… ; test `ScriptBodyTest`.
- Commande `physics bodies` : `ArcadeWorld2D.describeBodies()` ; dessin de debug : `ArcadeWorld2D.debugDraw`, couleurs en constantes.
- Démo : `demo/.../scenes/lighting/CutoutRoom.java` (logique sans GL de la zone `cutout` : mur creux `OUTSIDE`, pont `INSIDE`, un acteur, grille empilée), `CutoutRoomTest`, scène `Lighting2D` (`cutoutZone()`, touches de la pierre et du rayon, aide `DemoHelp`). Manuel : `manual/examples/.../HollowWall.java`.
- Tests de la zone : `mightylib/src/test/java/.../physics/arcade/` (`ArcadeFitsTest`, `ArcadeQueryTest`, `ArcadeOneWayAndEventsTest`, `ArcadeScaleTest` : `stepAllocatesNothing`, `cutGridCostsLittleMoreThanThePlainOne`, `CutoutArcadeGridTest`, `StackedArcadeGridTest`, `ArcadeDebugDrawTest`), `PhysicsGenComTest`.
- Ailleurs : Celeste et TowerFall n'ont que `Squish` (solide qui bouge) ; GameMaker donne `place_free` et `move_outside_solid` ; Unreal `EncroachingBlockingGeometry` et `FindTeleportSpot` ; Godot rien de fiable. Modèle commun : un test et une requête de sortie, le jeu décide. `embedded` existe dans Phaser Arcade avec un sens voisin (deux corps qui se chevauchent sans bouger).

## Décisions
- **Test à chaque pas, sans suivi des changements** : voit une zone déplacée, éteinte, de forme changée, une tuile posée, `ArrayArcadeGrid.set`, `setGrid` et une grille écrite par un jeu, sans rien demander aux grilles. Une version sur `IArcadeGrid` est écartée : chaque grille tierce devrait déclarer ses changements, un oubli = corps pris sans événement.
- **La cause n'est pas connue** : un acteur téléporté (`setPosition`, `setSize`) ou créé dans un mur par le jeu reçoit aussi `onEmbed` à la fin du pas suivant. Voulu : un seul état, une seule règle.
- **Acteurs seulement** : un cinématique traverse la grille, il n'est jamais pris. Une caisse `pushable` est un acteur : elle l'est. Un corps hors du monde : faux ; `remove` remet l'état à faux, `add` dans un mur redonne l'événement.
- **Matière de la grille seulement** : `ONE_WAY` ne compte pas ; un acteur qui chevauche un corps solide n'est pas « pris » (c'est `onCrush`, et les événements de chevauchement de `limites.md`).
- **État du dernier pas**, comme les contacts : `isEmbedded()` ne suit pas un `setPosition` ou un `move` fait entre deux pas ; la requête immédiate est `fits(corps)` ou `embeddedBodies`.
- **Le pas ne lève jamais** : la routine du pas n'a pas les refus de `fits` ; un acteur qui couvre plus de `MAX_FIT_CELLS` cases n'est pas testé (état faux), écrit dans la Javadoc et dans `limites.md`.
- **Événement après les autres du corps** : ajouté dans `updateContacts`, donc après `onLand`/`onLeaveGround` du même corps. L'écouteur peut appeler `findFreePlace` et `setPosition` (pas `move`, qui lève pendant le pas).
- **`findFreePlace` ne déplace rien** : elle rend une position, le jeu appelle `setPosition` (téléportation, interpolation remise à zéro) ou tue, ou refuse.
- **Ordre de la place libre** : décalages en pixels entiers `(dx, dy)` dans le disque de la distance, par `dx² + dy²` croissant ; à égalité le plus petit `dy` (vers le haut), puis le plus petit `dx` (vers la gauche). Déterministe.
- **Libre** = `fitsPixels` vrai à la place, et aucun corps du monde dont les catégories ont un bit du masque ne chevauche la boîte (le corps lui-même exclu ; masque 0 = grille seule ; usage courant : `corps.mask()`).
- **Distance bornée** : constante publique `MAX_FREE_PLACE_PIXELS` (256 proposé, à ajuster par la mesure de l'étape 2), `IllegalArgumentException` au-delà : le coût au pire est `(2r + 1)²` tests.
- **Pas de rappel Lua** : aucun événement de physique n'est relayé aux scripts ; en relayer un seul serait incohérent. Noté dans `limites.md`.

## Étapes
Une par commit. Tests du système touché après chaque étape (`-pl mightylib -Dtest=…`).

### 1. État `isEmbedded` et événement `onEmbed`
- `ArcadeBody` : champ package-private `embedded`, `public boolean isEmbedded()` (Javadoc : règle de `fits`, état de la fin du dernier pas, faux pour un cinématique et hors du monde, cause inconnue).
- `IArcadeListener.onEmbed(ArcadeBody body)` (`default`, Javadoc : une fois au passage libre → pris, causes possibles, ce que le jeu peut y faire).
- `ArcadeEvents` : type `embed`.
- `ArcadeWorld2D` : routine package-private en pixels `long` sans refus pour le pas (même parcours que `fitsPixels`, factorisé ; au-delà de `MAX_FIT_CELLS` : non testé).
- `ArcadeSolver.updateContacts` : pour un acteur, après les contacts, calcule l'état ; passage faux → vrai : `events.embed`. `ArcadeWorld2D.remove` : état remis à faux.
- Tests, nouveau `ArcadeEmbedTest` : case posée sur un acteur (`ArrayArcadeGrid.set`) → état vrai et un seul événement à la fin du pas ; pas suivants sans événement ; sorti puis repris → second événement ; zone `OUTSIDE` qui s'éloigne, zone éteinte, rayon réduit par `setShape` ; zone `INSIDE` qui arrive sur l'acteur ; grille empilée ; `setGrid` ; `setPosition` dans un mur ; acteur créé dans un mur ; boîte partielle d'une case (chevauchée ou non, au pixel) ; `ONE_WAY` ignorée ; cinématique jamais ; `remove` puis `add` ; caisse `pushable` ; ordre après `onLand` ; `setPosition` depuis l'écouteur ; mêmes pas = mêmes événements ; l'état égale `!fits(corps)` après chaque pas d'une scène aléatoire à graine fixe.
- `ArcadeScaleTest` : `stepAllocatesNothing` reste vert. **Mesurer** le temps du pas de sa scène (200 corps, grille pleine puis grille découpée) sur `dev` puis sur la branche ; noter les deux rapports pour l'étape 6. Au-delà de 1,15 fois : s'arrêter et demander (problème de conception).
- Fusionnable seule.

### 2. Requêtes `embeddedBodies` et `findFreePlace`
- `ArcadeWorld2D.embeddedBodies(int mask, List<ArcadeBody> out)` : acteurs du monde retenus par le masque (`ALL_BITS` = tous) dont la boîte chevauche la matière **maintenant** ; `out` vidé puis rempli dans l'ordre du monde ; rend le nombre. Javadoc : coût en nombre d'acteurs, `bodiesIn` puis `fits(corps)` pour ne tester qu'une région.
- `ArcadeWorld2D.findFreePlace(ArcadeBody body, float maxDistance, int mask, Vector2f out)` : vrai et `out` = coin haut gauche en unités de la place libre la plus proche (la position du corps s'il est déjà libre) ; faux et `out` inchangé sinon. Corps de son monde, dans le monde ou sorti (objet porté qu'on repose). Refus : distance non finie, négative ou au-delà de `MAX_FREE_PLACE_PIXELS`, corps d'un autre monde, corps trop grand comme `fits(corps)`. Places hors des pixels `int` sautées.
- Algorithme : anneaux de distance de Tchebychev `k` = 1 à `r`, meilleur candidat gardé selon l'ordre décidé, arrêt dès que `k²` dépasse le meilleur `dx² + dy²`. Test des corps du masque par une recherche interne sans liste (`ArcadeSolver`, à côté de `query`). Aucune allocation.
- Tests, nouveau `ArcadeFreePlaceTest` : déjà libre ; sortie dans chacune des quatre directions ; égalités dans l'ordre décidé ; rien dans la distance (faux, `out` inchangé) ; corps du masque refusé, masque 0, corps lui-même exclu ; corps hors du monde ; grille découpée : résultat égal à une recherche exhaustive écrite dans le test (tous les décalages du disque, même ordre) sur des places à graine fixe ; refus ; aucune allocation. `ArcadeQueryTest` complété : `embeddedBodies` (masque, ordre, vu sans pas après une case posée, cinématique jamais, `out` vidé).
- Mesurer un `findFreePlace` au pire (rien de libre) à 64 et à `MAX_FREE_PLACE_PIXELS` pixels pour un corps de 12 × 24 ; ajuster la constante ; noter le chiffre pour l'étape 6.
- Fusionnable seule (après 1).

### 3. Debug
- `ArcadeWorld2D.describeBodies()` : champ `embedded` ; `debugDraw` : couleur propre à un acteur pris (`EMBEDDED_COLOR`).
- Tests : `PhysicsGenComTest`, `ArcadeDebugDrawTest` complétés.
- Fusionnable seule (après 1).

### 4. Lua
- `EngineEntityScripting` : fonction `isEmbedded` du composant `body` (signature et description comme `isOnGround`).
- Tests : `ScriptBodyTest` complété. Fichiers générés ou listes qui citent `isOnGround` à compléter de la même façon (`grep -rn isOnGround manual resources tools`).
- Fusionnable seule (après 1).

### 5. Démo et manuel
- `CutoutRoom` : écouteur du monde ; deux réactions, choisies par un réglage de la salle : **sortir** (défaut : `findFreePlace` à deux tuiles au plus avec `acteur.mask()`, puis `setPosition` ; rien de libre : acteur remis à son départ) et **refuser** (la pierre déplacée ou réduite est remise comme avant si `embeddedBodies` n'est pas vide). Compteur des `onEmbed` reçus, lu par la scène.
- `Lighting2D` : une touche libre de la scène bascule la réaction ; aide `DemoHelp` mise à jour ; texte fixe de la zone (réaction, compteur) en `setReferenceCamera(screenCamera2D())`. Ligne `.zone("cutout", …)` de `DemoScenes` mise à jour si elle ne dit plus ce que la zone montre (100 caractères au plus).
- `CutoutRoomTest` complété : acteur dans le mur creux, la pierre s'éloigne → un événement, acteur à la place libre la plus proche, libre au pas suivant ; rayon réduit ; pont (`INSIDE`) qui arrive sur l'acteur ; réaction « refuser » : zone remise, aucun événement.
- Manuel : `HollowWall` complété (écouteur, sortie à la place la plus proche) avec son test ; section « When the grid changes under a body » dans `manual/en/guides/arcade-physics.md` et sa traduction, selon `docs/manuel.md` ; `body:isEmbedded()` dans `manual/en/guides/entity-scripts.md` et `manual/fr/guides/entity-scripts.md`.
- Vérification en jeu (prévenir l'utilisateur) : `python tools/scenario.py "scene Lighting2D" wait-loaded …` jusqu'à la zone `cutout`, pierre éloignée de l'acteur placé dans le mur, puis `"?physics bodies"` (champ `embedded`, position) ; `leakcheck Lighting2D`.

### 6. Documents, notes du jeu, suite complète
- Documents de la liste ci-dessous.
- Dépôt d'Historia, `docs/notes-moteur.md`, section « Murs creux et découpe », marqué « (moteur, branche `feature/arcade-embedded`) » : brancher `onEmbed` sur l'écouteur de son monde (joueur, ennemis, objets), choisir la réaction (sortie par `findFreePlace`, sinon mort ou salle recommencée) ; la pulsation du rayon de la Pierre est couverte sans rien faire ; `body:isEmbedded()` pour un script.
- Suite complète (`mvn -o -q test`), `python tools/coverage.py` (plancher relevé si la couverture monte), `scenario.py`, `python tools/manual.py build`.

## Démo
Zone `cutout` de `Lighting2D` (groupe éclairage 2D, où vit déjà la découpe) : pas de nouvelle scène. Exemple du manuel : `HollowWall`.

## Documents à mettre à jour à la fin
- `docs/architecture/physique-arcade.md` : état `isEmbedded`, `onEmbed` (place dans le pas, causes), `embeddedBodies`, `findFreePlace` (ordre, libre, borne), coûts mesurés (pas, recherche au pire), tests ajoutés.
- `docs/architecture/decoupe-2d.md` : une phrase à « Collisions » (zone qui s'éloigne ou change de rayon sur un acteur : `physique-arcade.md`).
- `docs/architecture/scripts-entites.md` ou `entites.md` (là où le composant `body` de Lua est décrit) : `isEmbedded`. `docs/architecture/demo.md` : zone `cutout`.
- `docs/debug-tools.md` : champ `embedded` de `physics bodies`, couleur du dessin de debug.
- `docs/decisions.md`, section « Physique arcade » : « Corps pris dans la grille : état relu à chaque pas, le jeu décide » avec la date et le pourquoi (pas de version sur les grilles, solveur inchangé, modèle test + requête de sortie des autres moteurs).
- `docs/limites.md`, section « Physique arcade » : événements de physique (`onLand`, `onCrush`, `onEmbed`) non relayés aux scripts d'entité ; test de chaque acteur à chaque pas, cible si un jeu de milliers d'acteurs le montre : version sur `IArcadeGrid` et test des seuls corps touchés ; `findFreePlace` en `(2r + 1)²` tests, bornée ; acteur de plus de `MAX_FIT_CELLS` cases jamais pris ; un acteur pris bute sur le bord suivant (la phrase sur les boîtes découpées reste).
- `docs/tests.md` : `ArcadeEmbedTest`, `ArcadeFreePlaceTest`, compléments.
- `docs/current.md` : puce « Grille qui change sous un corps » supprimée ; phrase de cadrage complétée (ce qui existe).
- `docs/later.md`, `docs/futur-discussion.md`, `CLAUDE.md`, `licence.md` : rien.
- Supprimer ce plan (dans la discussion B).

## Hors périmètre
- Rappels Lua des événements de physique : `limites.md`, « Physique arcade ».
- Zones de déclenchement, événements de chevauchement entre corps, requêtes par rayon : déjà dans `limites.md`.
- Réaction fournie par le moteur (pousser, tuer) : reste au jeu (`current.md`).
- Version sur `IArcadeGrid` : `limites.md`, si un jeu le montre.
- Corps solides découpés par une zone : déjà dans `limites.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 et 2 : Fable 5.2, effort `high` (API durable, solveur, recherche exacte au pixel).
- Discussion A, étapes 3 à 6 : Sonnet 5.5, effort `medium` (ajouts mécaniques, démo, documents).
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (relecture du diff au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/grille-qui-change-sous-un-corps.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/arcade-embedded`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Lighting2D`, zone `cutout` : entrer dans le mur creux, éloigner la pierre puis réduire son rayon, l'acteur sort à la place la plus proche ; basculer la réaction, la pierre refuse de partir ; sur le pont, pierre approchée pendant un saut à travers ; `physics draw` pour la couleur d'un acteur pris). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/arcade-embedded`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étape 1 : `ArcadeBody.isEmbedded()`, `IArcadeListener.onEmbed`, type `embed` d'`ArcadeEvents`, routine du pas sans refus (`ArcadeWorld2D.overlapsSolidCell`, `fitPixels` commune à `fitsPixels`), état calculé à la fin de `updateContacts` (après `onLand`/`onLeaveGround`), remis à faux par `remove` (`forgetContacts`) et pour un cinématique ; `ArcadeEmbedTest` (13 tests).
- Étape 2 : `embeddedBodies(mask, out)`, `findFreePlace(body, maxDistance, mask, out)` (anneaux de Tchebychev, ordre `dx² + dy²`, `dy`, `dx`), `MAX_FREE_PLACE_PIXELS` = 256, `ArcadeSolver.anyBodyIn` (recherche sans liste) ; `ArcadeFreePlaceTest` (9 tests, dont la recherche exhaustive sur grille découpée), `ArcadeQueryTest.embeddedBodiesSeenAtOnce`.
- Étape 3 : champ `embedded` de `physics bodies`, couleur `EMBEDDED_COLOR` (magenta) de `debugDraw` pour tout acteur pris ; `ArcadeDebugDrawTest`, `PhysicsGenComTest` complétés.
- Étape 4 : `body:isEmbedded()` (`EngineEntityScripting`), `ScriptBodyTest.caughtInTheGrid`, listes du manuel (`entity-scripts.md` anglais et français).
- Étape 5 : `CutoutRoom` (écouteur : sortie à deux tuiles au plus, sinon départ ; réaction `EEmbedReaction` `MOVE_OUT`/`REFUSE`, `accepts()`, compteur `embeds()`), `Lighting2D` (touche M, refus appliqué au déplacement et à la forme de la pierre, texte fixe de la zone), ligne `.zone("cutout", …)` mise à jour ; `CutoutRoomTest` (4 tests de plus) ; `HollowWall` (écouteur, sortie) et `HollowWallTest.theWalkerCaughtInTheWallIsMovedOut` ; section « When the grid changes under a body » de `manual/en/guides/arcade-physics.md`.
- Étape 6 : documents de la liste ; note d'Historia écrite dans son `docs/notes-moteur.md` (section « Murs creux et découpe »), **non commitée** (son dépôt avait déjà une modification non commitée de ce fichier, branche `fix/contournements-arcade`).

### Écarts au plan et raison
- **`CutoutArcadeGrid.hasBoxes` mémorise le compte des zones allumées par version de l'ensemble** (commit de l'étape 1) : la première mesure donnait 1,15–1,16 fois `dev` pour le pas découpé (au seuil du plan) ; le test par acteur payait `CutoutSet2D.enabledCount()`, qui parcourt toutes les zones à chaque lecture. Même résultat, coût constant ; après : 1,0 fois `dev` (découpé), 1,04–1,08 (sans zone).
- `docs/architecture/physique-arcade.md` disait « environ 1,1 fois le pas sans zone » pour la grille découpée ; mesuré 1,65 (63 et 38 µs) sur `dev` comme sur la branche : chiffre corrigé.
- Pas de traduction française de la section du guide : `manual/fr/guides/arcade-physics.md` n'existe pas (le site montre l'anglaise). `manual/fr/guides/entity-scripts.md` était déjà en retard sur l'anglais : aucune empreinte posée (traduction par lot avant une version, `docs/manuel.md`).
- Ligne de zone de `DemoScenes` : « …; caught actor freed » (100 caractères au plus).
- `embeddedBodies` suit la règle de masque de `bodiesIn` (un acteur sans catégorie n'est jamais trouvé, même avec `ALL_BITS`), écrit dans sa Javadoc.

### Mesures (2026-12-21, machine du projet)
- Pas de la scène de `ArcadeScaleTest` (200 corps), `dev` → branche : sans zone 37,0–37,5 → 38,7–40,0 µs (1,04–1,08) ; murs découpés 63,5–64,4 → 62,9–63,6 µs (1,0).
- `findFreePlace` au pire (grille pleine, corps 12 × 24) : 0,32 ms à 64 pixels, 3,0 ms à 256 : constante gardée à 256.

### Vérifié et comment
- Tests du système à chaque étape (`ArcadeEmbedTest`, `ArcadeFreePlaceTest`, `ArcadeQueryTest`, `ArcadeScaleTest`, `CutoutArcadeGridTest`, `StackedArcadeGridTest`, `ArcadeDebugDrawTest`, `PhysicsGenComTest`, `ScriptBodyTest`, `CutoutRoomTest`, `DemoScenesTest`, `HollowWallTest`) : verts.
- Suite complète `mvn -o -q test` : verte. `python tools/manual.py build` : construit (anglais et français) ; `python -m unittest discover -s tools/tests` : 184 tests verts. `python tools/coverage.py` : 90,7 % des lignes (plancher 90 inchangé).
- En jeu : `python tools/scenario.py "scene Lighting2D" wait-loaded "zone cutout" "wait 10" "input key hold J" "wait 128" "input key release J" "wait 5" "input key P" "wait 3" "input mouse 100 100" "input mouse hold left" "wait 4" "input mouse release left" "wait 45" "?physics bodies cutout" "?gl text --contains caught" "leakcheck Lighting2D"` : l'acteur, dans le mur creux (x 271, mur de 264 à 295), est sorti à x 254 (place libre la plus proche, à gauche) quand la pierre part, `embedded` faux au pas suivant, texte « caught 1 », aucune fuite (2 allers-retours), 0 erreur, 0 avertissement.

### À vérifier à la main (scène `Lighting2D`, zone `cutout`, Page Down jusqu'à elle)
- Entrer dans le mur creux avec le cercle porté (J), poser la pierre (P), l'éloigner au clic gauche puis réduire son rayon (R) : l'acteur sort à la place la plus proche, le compteur du texte du haut monte.
- M : la réaction devient « refuser » : la pierre refuse de partir et de rétrécir tant que l'acteur est dans le mur.
- Sur le pont, pierre approchée pendant un saut à travers : l'acteur sort sous le pont ou au-dessus.
- `physics draw on cutout` (ou `physics draw on`) : un acteur pris est dessiné en magenta le temps d'un pas (il est sorti tout de suite en réaction « sortir »).
