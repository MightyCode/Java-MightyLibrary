# Combat générique — boîtes d'attaque et de dégâts, recul, invincibilité

**Statut : validé.**

Décisions prises :
- Boîtes : `Hitbox` (attaque) et `Hurtbox` (dégâts) ; clés Lua `components = { hitbox = {…}, hurtbox = {…} }`.
- Filtrage par les catégories de collision du registre (mêmes noms que la physique) : catégories de la hurtbox, masque dirigé de la hitbox.
- Rappels : `onHit` (cible) et `onHitLanded` (attaquant), en Java (hooks d'`Entity` et d'`EntityComponent`, objet `Hit`) comme en Lua (arguments positionnels).
- Re-coup : une cible touchée une fois par activation de la hitbox (liste vidée quand la boîte apparaît, jamais à la sortie) ; option `repeat` : retouchée dès qu'elle peut l'être, l'invincibilité espace les coups.
- Un coup porte `damage` (nombre, sens donné par le jeu) et `attack` (nom) ; aucun point de vie dans le moteur.
- Direction : celle de la hitbox quand le code la donne (retournée avec l'animation), sinon le côté horizontal des centres.
- Recul appliqué par le moteur (vitesse du corps posée une fois, avant `onHit`) : force et soulèvement de l'attaque × échelle de la hurtbox (0 = inamovible) ; ensuite état lisible seulement (`knockbackRemaining()`), le moteur ne reprend jamais le contrôle.
- Invincibilité tenue par la hurtbox, en temps du monde d'entités.
- Arrêt sur image laissé au jeu (`time.game():freeze` dans `onHit`), exemple dans le manuel.
- Filtre de coup injectable (`IHitFilter`) ; `Hitbox` et `Hurtbox` extensibles.
- Debug : `debugDraw` des boîtes, commande `combat` (et `combat hit`) ; démo : nouvelle scène `Combat2D`.

## Pour démarrer
- Lire : `docs/architecture.md`, sections « Entités », « Scripts », « Physique arcade » (catégories, filtrage dirigé), « Temps » (horloges, gel), « API publique » ; `docs/decisions.md` (« Composants déclarés par les scripts ») ; `docs/tests.md` (lignes `entities`, `scripting`, par Grep) ; `docs/debug-tools.md` (« Commandes ») ; `manual/en/guides/entities.md` et `entity-scripts.md` ; `docs/manuel.md`.
- Branche de sujet depuis `dev` : `feature/combat`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Entités** (`mightylib/src/main/java/io/github/mightycode/mightylib/entities`) : `Entity` (boîte en unités, y vers le bas, hooks `onAdded`, `onAwake`, `update`, `onSignal`, `onAnimationEvent`, `onAnimationEnd`, `onRemoved`), `EntityComponent` (mêmes hooks, appelés avant ceux de l'entité, dans l'ordre d'ajout), `EntityWorld` (passe puis `applyChanges`, signaux différés `EntitySignals` en tableaux parallèles sans allocation, index spatial `entities/internal/EntitySpatialHash` avec `findIn` trié par ordre d'ajout, zone active, horloge `clock()` : rien n'est appelé en pause ou en gel, `debugDraw`, commande `entities`). Attache `attachTo` (porteur → porté).
- **Boîtes des frames** : `AnimationComponent.box(nom, Vector4f)` / `box(index, …)` (`Animation2DRenderer.box`) : boîte de la frame courante en unités du monde, à la place de l'entité ; les sets `.anim` déclarent des boîtes nommées (`hit`, `hurt`).
- **Corps** : `ArcadeBodyComponent` (`setVelocity`, `impulse`) ; catégories `physics/CollisionCategories` (registre `registry.physics().category(nom)`, 32 bits, `solid` et `actor` réservées, `bit`, `mask(…)`, `name`) ; filtrage dirigé de la physique (masque de celui qui bouge × catégories de l'autre) : même règle ici, du point de vue de la hitbox.
- **Scripts** : composants déclarés par `registry.scripting().declarable(nom, ScriptFields, IDeclarationReader)` (`IDeclarationReader.read(Entity, DeclaredFields)` → `EntityComponent`) ; `body` et `animation` dans `entities/internal/EngineEntityScripting` (modèle à suivre : champs typés, erreur = script désactivé à la ligne de `components`, composants retirés à la sortie du monde et refaits à l'entrée) ; rappels déclarés par `scripting.callback(nom, ScriptSignature)` ; sous-objets par `scripting.component(Classe, nom)` (`self.body`) ; noms internés (`SYMBOL`) ; `tableOf(entité)` donne la table d'une autre entité.
- **Temps** : gel `Clock.freeze(secondes)` (Lua `time.game():freeze`).
- **Homonyme** : `IArcadeListener.onHit` (choc d'un corps contre un obstacle) : autre interface ; les javadocs des deux le précisent.
- **Aucun combat** aujourd'hui. Historia (joueur Java, son `docs/current.md`, « Coups reçus ») attend dégâts, recul, invincibilité, Pierre lâchée ; ses boîtes d'attaque viennent de ses réglables (`player.attack.*` : taille, décalage, direction parmi quatre, délai, durée), pas des frames. Sa boîte `manques-moteur.md` est vide à l'écriture de ce plan.
- **Projet C++ de référence** (`C:\Autres\Projet\Castle_of_Fate\Content\ScriptLua\DOCUMENTATION.MD`) : `__canTakeDamage`, `_SetTakeDamageHitbox`, `TakeDamage(entity, damage, direction)`, `_AttackPlayer(...)` : drapeaux et appels globaux remplacés ici par des composants déclarés et des rappels.
- **Ailleurs** : modèle hitbox/hurtbox commun (Godot : couches/masques dirigés ; jeux de combat) ; écueil documenté : coup compté à chaque frame, réglé par une liste des cibles touchées vidée **au début** du coup (la vider à la sortie laisse passer un second coup dans la même attaque) ; plusieurs hurtbox d'une même cible = un seul coup. Sources : GDQuest « hitbox hurtbox godot4 », uhiyama-lab « multi-hit prevention », docs Godot « Using Area2D ».

## Décisions
- **Package** `io.github.mightycode.mightylib.entities.combat` (`EXPERIMENTAL`, `package-info`, `exports`), interne dans `entities/combat/internal` ; le monde appelle la résolution par une classe d'accès (`CombatAccess` ou `EntitiesAccess`), aucun membre exporté `INTERNAL` (`ApiStatusTest`).
- **`Hitbox`** (`EntityComponent`, extensible, dans `ExtensibleClasses`) : boîte **fixe** (x, y, l, h relatifs au coin haut gauche de l'entité, en unités) ou **de frame** (nom d'une boîte de l'`AnimationComponent` de l'entité, active tant que la frame l'a) ; masque (noms → bits du registre) ; `damage` (float), `attack` (nom, interné pour Lua) ; direction facultative (x, y ; retournée avec `flipX` de l'animation pour une boîte de frame) ; `knockback` (force, unités/s), `lift` (unités/s vers le haut), `knockbackTime` (s) ; `repeat` ; `activate()`/`deactivate()`/`isActive()`. Boîte fixe active par défaut (dégâts au contact, projectiles) ; le joueur Java l'active à chaque coup.
- **Activation** : la liste des cibles touchées est vidée quand la boîte apparaît (`activate()` après inactivité, boîte de frame présente après absence, nouveau clip lancé) ; jamais à la sortie d'une cible. Liste = tableau réutilisé (aucune allocation une fois grandi).
- **`Hurtbox`** (`EntityComponent`, extensible) : boîte fixe (par défaut celle de l'entité) ou de frame (`hurt`) ; catégories ; `knockbackScale` (1 par défaut, 0 = inamovible) ; `invincibleTime` posé après chaque coup reçu (0 par défaut) ; `setInvincible(secondes)`, `isInvincible()`, `invincibleRemaining()`, `knockbackRemaining()`, `setEnabled`. Comptes à rebours dans son `update` (temps du monde : arrêtés en pause, en gel, et hors de la zone active).
- **Plusieurs boîtes** par entité permises en Java ; une hitbox touche **une fois une entité** par résolution, par la première de ses hurtbox (ordre d'ajout) qui chevauche.
- **`Hit`** (`final`, réutilisé, valable pendant le rappel seulement, dit par la javadoc) : attaquant, cible, hitbox, hurtbox, `damage`, `attack`, direction (x, y, unitaire), recul appliqué (x, y), point de contact (centre du chevauchement, pour une étincelle).
- **Résolution** (`world.combat()` → `EntityCombat`, `final`) : après la passe des entités et son `applyChanges`, avant la livraison des signaux ; en deux temps : (1) **collecte** : hitbox actives des entités actives, dans l'ordre du monde, cibles par l'index spatial (triées par ordre d'ajout), candidates retenues par le filtre ; (2) **livraison** dans l'ordre de collecte, en **revérifiant** chaque coup (cible toujours dans le monde, hurtbox activée, pas devenue invincible, filtre) : deux attaquants au même tick = un seul coup si le premier rend la cible invincible. Puis : cible ajoutée à la liste de la hitbox, recul (corps `ArcadeBodyComponent` présent et échelle > 0 : vitesse = direction × force × échelle, plus `-lift × échelle` en y ; `knockbackRemaining = knockbackTime × échelle`), invincibilité par défaut, `onHit` de la cible (composants puis entité, script compris), puis `onHitLanded` de l'attaquant. Les rappels peuvent émettre des signaux, ajouter ou retirer des entités (différé), désactiver des boîtes (vu à la revérification). La cible peut être inactive (hors de la zone active), l'attaquant non.
- **Filtre** `IHitFilter.canHit(Hitbox, Hurtbox)` ; `world.combat().setFilter(…)` ; filtre par défaut public (`HitFilters.DEFAULT`, composable) : masque × catégories, ni soi-même ni la chaîne d'attache (porteur, portés), cible non invincible.
- **Lua** : lecteurs `declarable("hitbox", …)` et `declarable("hurtbox", …)` du plugin du moteur (champs : `box = {x, y, l, h}`, `frame = "hit"`, `mask`/`categories` (listes de noms), `damage`, `attack`, `direction = {x, y}`, `knockback`, `lift`, `knockbackTime`, `repeat`, `active` ; `knockbackScale`, `invincibleTime`, `enabled`), forme fonction `function(props) return {…} end` comme `body` ; une boîte de chaque sorte par script (plusieurs : `later.md`). Sous-objets `self.hitbox` (`activate`, `deactivate`, `isActive`, `setDirection`, `setDamage`, `setAttack`) et `self.hurtbox` (`setInvincible`, `isInvincible`, `knockbackRemaining`, `setEnabled`). Rappels `onHit` et `onHitLanded` déclarés par `scripting.callback`, arguments **positionnels** comme les rappels existants : `onHit(attacker, damage, attack, dx, dy)` et `onHitLanded(target, damage, attack, dx, dy)` (entité = sa table, `nil` pour un coup simulé ; `attack` en nom ; un champ ajouté plus tard va en fin de liste), aucun nouveau type de script ni allocation.
- **Debug** : dans `EntityWorld.debugDraw` : hitbox en rouge (active pleine, inactive en contour), hurtbox en jaune (atténuée invincible), flèche de la direction du dernier coup reçu pendant le recul. Commande `combat` (identifiant `mightylib:combat`, niveau `USER`) : boîtes par monde et entité, invincibilité et recul en cours (`data` détaillées) ; `combat hit <entité> [dégâts] [dx dy]` (`DEV`) : coup simulé sans attaquant (attaquant `null` dans `Hit`, documenté), livré au prochain passage de résolution.

## Étapes
Chaque étape : compiler, tests du système touché en arrière-plan (`-pl mightylib -Dtest=…`) ; `ApiStatusTest`, `PublicJavadocTest` dès qu'un type public est ajouté.

1. **Noyau Java** (fusionnable seul) — `entities/combat` : `Hitbox` (boîte fixe seulement), `Hurtbox`, `Hit`, `IHitFilter`, `HitFilters`, `EntityCombat` ; `world.combat()` ; résolution dans la passe d'`EntityWorld` ; hooks `onHit(Hit)`/`onHitLanded(Hit)` sur `Entity` et `EntityComponent` ; recul et invincibilité ; `package-info`, `module-info`, `ExtensibleClasses`. Tests sans GL (`EntityCombatTest`, `HurtboxTest`) : filtre masque/catégories, pas soi-même ni la chaîne d'attache ; une fois par activation, réactivation qui revide, sortie puis retour dans la même activation = pas de second coup ; `repeat` + invincibilité (coups espacés de `invincibleTime`) ; deux attaquants au même tick = un coup ; plusieurs hurtbox = un coup ; recul (direction, échelle, 0 = inamovible, `lift`), `knockbackRemaining` qui décroît ; direction par défaut depuis les centres ; rien en pause ni en gel ; ordre déterministe ; entité retirée dans `onHit` ; filtre injecté ; aucune allocation par tick (`Allocations`).
2. **Boîtes de frame** — source « boîte de frame » pour `Hitbox` et `Hurtbox` (lue par `AnimationComponent.box` à chaque résolution), activation à l'apparition et au changement de clip, direction retournée avec `flipX`. Tests sans GL si l'`AnimationComponent` se construit sans GL (comme ses tests existants), sinon par un fournisseur de boîte injecté dans le test.
3. **Debug** — `debugDraw` des boîtes, commande `combat` et `combat hit` (syntaxe déclarée, `message` lisible, `data`). Tests de la commande (données, coup simulé livré) ; `debug-tools.md` à la fin.
4. **Lua** — déclarables `hitbox`/`hurtbox` (champs, forme fonction, erreur = script désactivé à la ligne de `components`), sous-objets, rappels `onHit`/`onHitLanded`, comportement au rechargement à chaud (boîtes refaites, invincibilité en cours gardée si le composant est gardé, sinon perdue : à documenter). Tests de scripts (sur le modèle des tests de `body`) : déclaration, champ inconnu, catégorie inconnue, rappels appelés avec les bons arguments, levier frappé (`onHit` → signal), dégâts au contact `repeat`.
5. **Démo `Combat2D`** — voir « Démo ».
6. **Manuel** — page `guides/combat.md` (anglais, et français selon `docs/manuel.md`) : boîtes, filtrage, une fois par activation, `repeat`, recul et `knockbackRemaining` (contrôleur qui ne pose pas sa vitesse pendant le recul), invincibilité, arrêt sur image par le gel dans `onHit`, Lua ; section dans `guides/entity-scripts.md` (« Declaring a hitbox and a hurtbox ») ; exemples testés dans `manual/examples` (Java et Lua).
7. **Fin** — documents (ci-dessous), notes pour Historia, suite complète, `scenario.py`, `manual.py build`, couverture (plancher relevé), « Bilan ».

## Démo
Nouvelle scène `Combat2D` inscrite dans `DemoScenes` (description), `DemoCamera.free(this)` au début du `launch` ; logique sans GL dans `mightylibdemo/scenes/combat` (`CombatLevel`, script de commandes par tick comme `CratesLevel`) ; un attaquant Java aux boîtes fixes en quatre directions (touches qui ne croisent pas celles de la caméra, aide affichée par `setReferenceCamera(screenCamera2D())`), un ennemi Lua (`scripts/demo/combat*.lua` : hurtbox déclarée, dégâts au contact `repeat`, recul, clignotement pendant l'invincibilité), un levier Lua frappé (`onHit` → porte), un mannequin aux boîtes de frame `hit`/`hurt` (set `.anim` de la démo, à ajouter ou réutiliser) ; `CombatLevelTest` (sans GL) rejoue le script et vérifie coups, recul, invincibilité, déterminisme. Vérifier : `python tools/scenario.py "scene Combat2D" wait-loaded "?combat" "combat hit <ennemi> 1 1 0" "?combat"`.

## Documents à mettre à jour à la fin
- `architecture.md` : section « Combat (`entities/combat`, `EXPERIMENTAL`) » au présent (modèle, ordre de résolution, filtre, recul, invincibilité, Lua, debug, tests) ; « Entités » (ordre de la passe : résolution avant les signaux) ; « Scripts » (déclarables et rappels).
- `debug-tools.md` : commande `combat`, `combat hit`.
- `decisions.md` : modèle du combat (moteur sans PV, recul posé une fois, résolution en deux temps revérifiée, une fois par activation).
- `docs/tests.md` : lignes des nouveaux tests ; `tools/coverage_floor.json`.
- `current.md` : supprimer l'objectif « Combat générique » ; le test d'acceptation `LuaPlatformer2D` reste (levier frappé par `onHit`).
- `later.md` : plusieurs boîtes de chaque sorte par script, parade et choc de deux hitbox, coups à travers les murs (filtre par la grille), aide aux projectiles.
- `futur-discussion.md` : rien de prévu.
- Historia : dans son `docs/current.md`, point « Coups reçus », une note « (moteur, branche `feature/combat`) » : `Hurtbox` sur le joueur (`invincibleTime` 1 s, `knockbackScale`), `Hitbox` du joueur activée par coup (boîte et direction de ses réglables, `damage` léger/lourd, `attack` `light`/`heavy`), contrôleur qui ne pose pas sa vitesse tant que `knockbackRemaining() > 0`, Pierre lâchée et arrêt sur image dans `onHit`, `HitFlash` branché sur l'invincibilité ; `python tools/install.py` du moteur après la fusion. Sa boîte `manques-moteur.md` : supprimer les lignes prises par ce plan s'il en est arrivé d'ici là.
- Manuel : `guides/combat.md`, `guides/entity-scripts.md`, index des guides.
- **Supprimer ce plan** (discussion B).

## Hors périmètre
- Points de vie, mort, règles de dégâts, cœurs : au jeu (Historia).
- Plusieurs hitbox ou hurtbox par script Lua, parade (choc hitbox contre hitbox), coups bloqués par les murs (filtre injecté en attendant), projectiles prêts à l'emploi : `later.md`.
- Arrêt sur image intégré : au jeu, par le gel existant.
- 3D : rien.

## Questions restantes
- Aucune.

## Modèles recommandés
- Discussion A, étapes 1, 2 et 4 (modèle de résolution, API publique, liaison Lua) : Claude Opus 5.5, effort `high`.
- Étapes 3, 5, 6 et 7 (debug, démo, manuel, docs) : Claude Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/combat-generique.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/combat`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Combat2D` : coups dans les quatre directions, ennemi au contact qui recule et clignote, levier frappé qui ouvre la porte, mannequin aux boîtes de frame, `debugDraw` des boîtes, commande `combat hit`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/combat`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan » (scène `Combat2D`).

## Bilan
### Fait
- Étapes 1 à 7 dans l'ordre, un commit chacune (plus un commit de nettoyage de `CombatLevelTest`) : noyau Java (`entities/combat` : `Hitbox`, `Hurtbox`, `Hit`, `IHitFilter`, `HitFilters`, `EntityCombat`, `CombatAccess`), boîtes de frame, dessin de debug et commande `combat`/`combat hit`, liaison Lua, démo `Combat2D`, manuel (`guides/combat.md`, section de `guides/entity-scripts.md`), documents.

### Écarts au plan, et pourquoi
- **Champ Lua `repeats`** au lieu de `repeat` : `repeat` est un mot réservé de Lua (`{ repeat = true }` ne se compile pas) ; Java garde `setRepeat`/`isRepeat`.
- **Comptes à rebours de la hurtbox décomptés par la résolution** (au début de chaque résolution, avec la durée de la passe, seulement si l'entité est active), pas dans `Hurtbox.update` : même temps (arrêtés en pause, en gel, hors de la zone active), et une sous-classe qui redéfinit `update` ne les casse pas.
- **Index spatial propre aux hurtbox** dans `EntityCombat` (et non celui des entités) : une hurtbox fixe ou de frame peut dépasser la boîte de son entité ; résultats triés par l'ordre du monde puis d'ajout, comme prévu.
- **Coup simulé** : livré au début de la résolution suivante, sans filtre, sans invincibilité bloquante et sans recul (rien ne donne de force) ; API publique `EntityCombat.simulateHit` (commande et tests).
- **Recul sans corps** : `Hit.knockbackX/Y` donne la vitesse même quand la cible n'a pas d'`ArcadeBodyComponent` (le joueur d'Historia peut l'appliquer lui-même) ; `knockbackRemaining` est posé dès que l'échelle est positive.
- **`activate()` d'une boîte déjà active ne fait rien** (texte du plan) : pour frapper de nouveau sans pause, `deactivate().activate()` (ce que fait le joueur de la démo).
- **Démo** : touches de frappe T F G H (actions `demo:strike_*`), déplacement J L I (celles de `LuaApi2D`), Tab pour le dessin des boîtes ; catégorie `prop` de la démo (levier, mannequin) que l'ennemi ne frappe pas ; le mannequin (animation : GL) n'est pas dans `CombatLevelTest`, seulement dans le test de fumée.

### Vérifié, et comment
- Suite complète (`mvn -o -q test`) verte ; couverture 89,54 % (plancher 89, inchangé) ; `python -m unittest discover -s tools/tests` vert (152 tests).
- En jeu (`scenario.py "scene Combat2D" wait-loaded "?combat" "combat hit enemy 1 1 0" "?combat" … "?problems" "leakcheck Combat2D"`) : boîtes listées, coup simulé qui rend l'ennemi invincible puis l'invincibilité qui s'écoule, ennemi frappé par la visite repoussé vers la droite, boîte `hit` du mannequin présente seulement pendant son coup et retournée à sa gauche, aucune ERROR ni WARNING, aucune fuite.
- Relecture indépendante du code : deux défauts corrigés (entité sortie puis revenue restée « déjà touchée » ; `combat hit` avec une valeur hors des flottants), une limite déjà dans `later.md` (même clip d'une seule frame relancé).
- - Tests du système à chaque étape (`EntityCombatTest`, `HurtboxTest`, `FrameBoxTest`, `CombatDebugDrawTest`, `CombatGenComTest`, `ScriptCombatTest`, `CombatLevelTest`, `ApiStatusTest`, `PublicJavadocTest`, `ExtensionFieldsTest`, tests des scripts et des entités voisins) ; test de fumée GL de la démo (`Combat2D` chargée deux fois sans ERROR).

### Pas fait
- **`python tools/manual.py build`** échoue sur un seul avertissement : `guides/combat.md` n'est pas dans la navigation (`NAV` de `tools/manual.py`, après `guides/entity-scripts.md`) ; la modification de ce fichier a été refusée au sous-agent du manuel, elle attend l'accord de l'utilisateur. Les contrôles qui précèdent mkdocs (exemples, régions, liens d'API) passent.
- Pages françaises du manuel : `fr/guides/combat.md` absente, `fr/guides/entity-scripts.md` et `fr/guides/index.md` non mises à jour (traduites par lot avant une version, `docs/manuel.md` ; `python tools/manual.py translations` les liste).
- Notes d'Historia écrites dans son `docs/current.md` (point « Coups reçus ») sans commit dans son dépôt ; sa boîte `manques-moteur.md` est vide.

### À vérifier à la main (scène `Combat2D`)
- Au lancement, la visite rejouée : le levier frappé passe au vert et la porte disparaît ; l'ennemi frappé recule et clignote ; son contact blesse le joueur (repoussé, une seconde d'invincibilité) ; le joueur passe la porte et le mannequin le frappe de sa boîte de frame.
- À la main (une touche du joueur prend la main) : J L courir, I sauter, T F G H frapper en haut, à gauche, en bas, à droite : un coup par activation (rester collé à l'ennemi ne le refrappe pas sans nouvelle frappe).
- Boîtes dessinées (Tab) : hitbox rouges, épaisses quand actives ; hurtbox jaunes, atténuées pendant l'invincibilité ; flèche du recul.
- Console : `combat`, puis `combat hit enemy 1 1 0` (l'ennemi recule ? non : le coup simulé n'a pas de recul ; il clignote et la commande `combat` le montre invincible).
