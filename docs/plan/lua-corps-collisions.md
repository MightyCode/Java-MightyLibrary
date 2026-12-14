# Plan — Lua : API du moteur, corps et collisions

**Statut : implémenté (branche `feature/lua-bodies`), à relire par `/pr-ml`** (premier sous-objectif « (U) Lua : API du moteur, corps et collisions » de `current.md`).

Décisions prises :
- Catégories de collision nommées, déclarées par le projet dans le registre, gelées en bits ; les mêmes pour Java, Lua et LuaLS ; nom inconnu refusé (à la ligne pour un script).
- Filtrage **dirigé** (comme Godot) : un acteur qui bouge est bloqué par B si `masque(acteur) & catégories(B)` ; catégories réservées `solid` et `actor` ; `blocksActors` retiré.
- Le monde d'entités reçoit son monde de physique de la scène (`EntityWorld.setPhysics`).
- Déclaration d'un composant par le script : `Thief.components = { body = {…} }` ou `function(props) return {…} end`, lue par des lecteurs injectables (`declarable`).
- `self.body:move(dx, dy)` rend `x, y, blocked` ; catégories et masque changeables en jeu.
- Même modèle en Java ; Lua n'en est que la façade.
- Zones de déclenchement hors de ce plan. Démo : `LuaApi2D` étendue.

## Pour démarrer
- Lire dans `docs/architecture.md` : « Scripts » (points d'injection, tables d'entité, sous-objets), « Entités », la section de la physique arcade (Grep `arcade`) ; dans `docs/decisions.md` les lignes sur Lua et l'arcade ; `docs/tests.md` par extraits (Grep `Script`, `Arcade`).
- Branche de sujet : `feature/lua-bodies`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` à chaque étape ; vérifier en jeu avec `tools/scenario.py` (une fenêtre s'ouvre chez l'utilisateur : le prévenir).

## Contexte : ce qui existe
- **Physique arcade** (`mightylib/.../physics/arcade`, `EXPERIMENTAL`) : `ArcadeWorld2D` (`createActor`, `createKinematic`, `add`, `remove`, gravité, grille `IArcadeGrid`, écouteur), `ArcadeBody` (`moveBy`, `moveTo`, vitesse, `gravityScale`, `blocksActors` l. 317 : vrai par défaut d'un cinématique, faux d'un acteur ; `pushable`, `oneWay`, `dropThrough`, `isOnGround`…). `ArcadeSolver` lit `blocksActors` en trois endroits : `carries` (l. 136, porte un acteur), `pushes` (l. 209, un cinématique pousse l'acteur qu'il entre), `blocksActor` (l. 353). La grille de tuiles bloque toujours.
- Usages de `blocksActors` : `ArcadeBody`, `ArcadeSolver`, `ArcadeWorld2D` ; tests `ArcadeAttachAndOneWayTest`, `ArcadeKinematicTest`, `ArcadePushTest`, `ArcadeScaleTest` ; démo `PhysicsCratesScene`, `physicscrates/CratesLevel`. Historia ne l'utilise pas.
- **Composant** `entities/ArcadeBodyComponent` (`(ArcadeWorld2D, EArcadeRole)` ou `(ArcadeBody)`, `setSolid`), posé aujourd'hui par le code Java (fabrique ou scène).
- **Sous-objet** `self.body` (`entities/internal/EngineEntityScripting`, l. 131) : `velocity`, `setVelocity`, `impulse`, `isOnGround`, `setSolid` ; `Body(component)` lève « the entity has no body yet ».
- **Scripts d'entité** : classe Tiled `LuaScript` (`ScriptComponent.PROPERTY`), `EntityWorld` l. 556 ajoute le `ScriptComponent` ; type d'un script `EntityScripts.ScriptType` (clés gardées dont les noms des composants déclarés : un champ `body` du script est refusé ; `components` sera une clé lue, pas gardée). Colle `assets/mightylib/scripting/entity.lua`.
- **Registre** (`registry/`) : sections `scripting()`, `entities()`… ; pas de section de physique.
- **Démo** `LuaApi2D` (`demo/.../scenes/LuaApi2D.java`, salle faite par le code, `ArcadeWorld2D` l. 69, acteur et porte avec des `ArcadeBodyComponent` posés en Java ; scripts `scripts/demo/api*.lua` ; `luaapi/LuaApiScripting`).
- Demande d'Historia (`C:\Autres\Projet\historia-vision-stone\docs\manques-moteur.md`, « Entité Lua déclarée de zéro ») ; référence C++ : « Collision » de `C:\Autres\Projet\Castle_of_Fate\Content\ScriptLua\DOCUMENTATION.MD` (`_AddCollisionCategory`, `_AddCollisionMask`, `_SetPhysicsHitbox`, `_PhysicsReplace`).
- Autres moteurs : Godot (couches nommées dans le projet, `collision_layer`/`collision_mask`, test dirigé : le corps détecte ce que son masque voit), Defold (`group`/`mask` nommés), Box2D (`categoryBits`/`maskBits`, test symétrique : écarté, il changerait le comportement des caisses).

## Décisions
1. **Catégories** : section `registry.physics()` (`PhysicsSection`), `category("enemy")` ; gel dans `registrations.collisionCategories()` (`CollisionCategories` : `bit(nom)`, `name(bit)`, `names()`), 32 au plus, noms `[a-z][a-zA-Z0-9_]*`, collision de deux plugins refusée en les nommant (comme les autres sections). Réservées par le moteur : `solid` et `actor`.
2. **Corps** : `ArcadeBody.categories()`/`setCategories(int)`, `mask()`/`setMask(int)`. Défauts : cinématique = `solid`, acteur = `actor`, masque = `solid` (comportement actuel). Règle unique du solveur, du point de vue de l'acteur qui bouge ou qu'on pousse : B bloque, porte ou pousse l'acteur si `acteur.mask & B.categories` (`oneWay` garde sa règle propre, combinée avec le masque). `blocksActors`/`setBlocksActors` retirés (sans alias) : une caisse sur laquelle on monte ajoute `solid` à ses catégories. Le masque d'un cinématique n'a pas d'effet (il ne se bloque pas), documenté.
3. **Injection** : `EntityWorld.setPhysics(ArcadeWorld2D)`/`physics()` ; un corps déclaré sans monde de physique = erreur du script à la ligne de `components`, script désactivé (règles des erreurs existantes).
4. **Déclaration** : `registry.scripting().declarable("body", signature des champs, lecteur)` ; la colle lit `components` (table, ou fonction appelée avec `self.props` qui rend la table) quand l'entité entre dans son monde, avant `init` ; chaque clé passe à son lecteur (clé inconnue = erreur à la ligne). Champs vérifiés côté Java (types, noms de catégories), décrits dans `lua api`, sa page du manuel et LuaLS. Un composant déjà posé par Java avec la même clé = erreur (déclaré deux fois).
5. **Champs de `body`** : `role` (`"actor"`/`"kinematic"`, défaut `actor`), `box = { x, y, w, h }` (décalage et taille en unités par rapport au coin haut gauche de l'entité, défaut : la taille de l'entité, donc de l'objet Tiled), `gravity` (échelle, défaut 1), `categories`, `collidesWith` (listes de noms ; défauts de la décision 2), `pushable`, `oneWay`, `dropThrough` (traverse les cases `ONE_WAY`). Le lecteur reçoit la table : premier usage d'un argument table côté Java, limité aux lecteurs de déclaration (lecture par la colle, champ par champ, en valeurs simples ; pas de type `TABLE` général, qui reste au second sous-objectif).
6. **`self.body`** : `move(dx, dy)` → `x, y, blocked` (`ArcadeBody.moveBy`, position de l'entité suivie), `setCategory(nom, actif)`, `setMask(nom, actif)`, `inCategory(nom)`, `collidesWith(nom)` (noms en `SYMBOL`, aucune allocation par appel).
7. **Java** : une fabrique peut faire le même corps (`ArcadeBodyComponent` et les setters de la décision 2) ; les noms se changent en bits par `CollisionCategories`.

## Étapes
1. **Catégories dans le registre** : `PhysicsSection`, `CollisionCategories` (package `physics`, `EXPERIMENTAL`), gel, erreurs de noms et de collision. Tests : `CollisionCategoriesTest` (gel, 32 au plus, réservés, nom invalide, collision entre plugins). Fusionnable seule.
2. **Catégories dans l'arcade** : `ArcadeBody.setCategories/setMask`, défauts, règle unique dans `ArcadeSolver` (`carries`, `pushes`, `blocksActor`), retrait de `blocksActors` ; migration des tests arcade et de la démo `PhysicsCrates`. Tests : `ArcadeCategoriesTest` (acteurs qui se traversent par défaut, ennemi qui bloque le joueur par son masque, fantôme dont le masque ignore `solid`, caisse poussable et portée, plateforme qui ne porte pas un masque qui l'ignore) ; tous les tests arcade existants passent sans changer leur résultat. Vérifier en jeu : `PhysicsCrates2D` (nom réel à vérifier), caisses poussées et portées comme avant.
3. **Monde de physique du monde d'entités** : `EntityWorld.setPhysics`. Test sans GL.
4. **Déclarations de composants** : `declarable` dans `ScriptingSection` (gel, collision, noms), lecture de `components` par la colle (table ou fonction de `props`), moment (entrée dans le monde, avant `init`), erreurs à la ligne ; génération (`ScriptApi` : texte, JSON, LuaLS : `components` typé). Tests : `ScriptDeclarationsTest` (table, fonction, clé inconnue, déclaré deux fois, sans monde de physique, erreur dans la fonction).
5. **Lecteur `body` et `self.body`** : `EngineEntityScripting` (champs de la décision 5, nouvelles fonctions de la décision 6). Tests : `ScriptBodyTest` complété (corps créé à la taille de l'objet, `box`, rôles, catégories par nom, `move` qui rend `blocked`, `setMask` en jeu), `ScriptAllocationsTest` (aucune allocation par `move` ni `collidesWith`).
6. **Démo** (ci-dessous), puis documents et Bilan.

## Démo
`LuaApi2D` étendue : un ennemi déclaré entièrement en Lua (`scripts/demo/api_enemy.lua` ou nom voisin, aucune ligne Java : `components = { body = { categories = {"enemy"}, collidesWith = {"solid"} } }`) qui patrouille par `move` et fait demi-tour quand `blocked` ; une caisse déclarée en Lua (`pushable`, catégories `solid`) ; un fantôme dont le masque ignore `solid` (traverse la porte fermée). La catégorie `enemy` est déclarée par `DemoPlugin`. Texte d'aide et description de `DemoScenes` mis à jour. Test sans GL de la démo s'il existe (`LuaApi2D` : sinon test des scripts par `ScriptBodyTest`). Vérifier en jeu : `scenario.py "scene LuaApi2D" wait-loaded "?physics"` (catégories visibles si la commande `physics` les montre : à ajouter à l'étape 2 dans ses `data`).

## Documents à mettre à jour à la fin
- `architecture.md` (Scripts : déclarations, `self.body` ; Entités : `setPhysics` ; physique arcade : catégories et règle dirigée, au présent), `debug-tools.md` (commande `physics` : catégories), `decisions.md` (filtrage dirigé plutôt que Box2D, et pourquoi ; déclarations injectables), `docs/tests.md` (nouveaux tests), `current.md` (ligne du sous-objectif supprimée ; « Combat générique » : la boîte de dégâts déclarée passera par `declarable`), `later.md` (catégories retirées de la liste de la physique arcade ; zones de déclenchement avec la forme Lua visée `role = "zone"`, `onEnter`/`onExit`), manuel anglais et français (`guides/entity-scripts.md` : déclarer un corps ; page de la physique arcade : catégories), `licence.md` sans changement.
- `docs/later.md` d'Historia, section entités : « (moteur, branche `feature/lua-bodies`) » forme de la déclaration, catégories à déclarer par le plugin du jeu (`player`, `enemy`, `environment`).
- Boîte d'Historia (`docs/manques-moteur.md` du jeu) : supprimer la ligne « Entité Lua déclarée de zéro » (corps faits ici ; boîte de dégâts au « Combat générique » de `current.md`, déjà noté ; zones à `later.md`) ; ranger « Doc du moteur trop lourde à lire par extraits » et « `scenario.py` garde un classpath périmé » dans `later.md` du moteur (outils, docs) puis les supprimer du fichier du jeu.
- Ne pas supprimer ce plan (discussion B).

## Hors périmètre
- Zones de déclenchement et événements de chevauchement : `later.md`, physique arcade.
- Boîtes de dégâts et d'attaque : « Combat générique » de `current.md` (réutilisera `declarable`).
- Corps refait au rechargement à chaud : objectif « rechargement à chaud » de `current.md`.
- Animations, `entities.spawn`, type d'argument `TABLE` général, attentes et coroutines : second sous-objectif de `current.md`.
- Interface `IPhysicsWorld2D` : `later.md`.

## Questions restantes
- Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 5 : Claude Opus 5.5, effort `high` (modèle durable du filtrage, solveur à ne pas régresser, colle Lua et frontière Java).
- Discussion A, étape 6 (démo, docs, manuel) : Claude Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff qui touche le solveur et la colle).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/lua-corps-collisions.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/lua-bodies`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`LuaApi2D` : ennemi qui patrouille et fait demi-tour, caisse poussée, fantôme qui traverse la porte ; `PhysicsCrates` : caisses comme avant). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/lua-bodies`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan ».

## Bilan
### Fait
- Étape 1 : `CollisionCategories` (`physics`, `EXPERIMENTAL`, `solid` et `actor` réservées, 32 au plus) et `PhysicsSection` (`registry.physics().category`), gel dans `registrations.collisionCategories()`.
- Étape 2 : `ArcadeBody.categories()/setCategories`, `mask()/setMask`, `inCategories` ; règle dirigée dans `ArcadeSolver` (`carries`, `pushes`, `blocksActor` : `acteur.sees(B)`), `blocksActors` retiré ; `setPushable(true)` et `setOneWay(true)` ajoutent `solid` ; `ArcadeWorld2D.collisionCategories()` (celles du moteur du thread) ; `physics bodies` montre `categories` et `mask` par nom ; tests arcade et démo `PhysicsCrates` migrés.
- Étape 3 : `EntityWorld.setPhysics/physics`.
- Étape 4 : `ScriptingSection.declarable/replaceDeclarable`, `ScriptFields` et `EScriptFieldType`, `IDeclarationReader`, `DeclaredFields`, `ScriptDeclarable` (`EntityScriptApi.declarables()`) ; colle `glue.declare` (table ou fonction de `self.props`, avant `init`, vérification en Lua, valeurs champ par champ, tout ou rien, déclaré une fois par `ScriptComponent`) ; `ScriptData.componentsLine()` ; génération `lua api` (texte, JSON `declarables`, LuaLS `mightylib.Components`).
- Étape 5 : lecteur `body` (`EngineEntityScripting`), `ArcadeBodyComponent.setOffset/follow`, `self.body:move/setCategory/setMask/inCategory/collidesWith`, `ArcadeBody.move` et `setPassesOneWayCells`.
- Étape 6 : démo `LuaApi2D` (ennemi `apienemy.lua`, caisse `apicrate.lua`, fantôme `apighost.lua`, catégorie `enemy` de `DemoPlugin`, masque du joueur `solid` + `enemy`) ; docs ; manuel (`guides/entity-scripts.md` « Declare a body » en anglais et en français, `guides/arcade-physics.md` « Categories of collision », exemple testé `ThiefScripts` + `thief.lua`) ; boîte et `later.md` d'Historia.

### Écarts au plan et raisons
- `self.body:move` : `ArcadeBody.moveBy` ne vaut que pour un cinématique au pas suivant ; ajout de `ArcadeBody.move(dx, dy)` (acteur déplacé tout de suite par le solveur, rend s'il est arrêté), validé par l'utilisateur ; un cinématique passe par `moveBy` (jamais `blocked`).
- `dropThrough` : réglage durable `ArcadeBody.setPassesOneWayCells`, validé par l'utilisateur.
- Ligne de `components` : Lua ne donne pas la ligne d'une table ; le lexer des `require` (`ScriptRequires.Read`) relève la ligne du premier `components =` (`ScriptData.componentsLine()`), la ligne de la fonction sinon.
- Types des champs : `ScriptSignature` n'a pas de liste ; les déclarations ont leurs propres `ScriptFields`/`EScriptFieldType` (`STRINGS`, `NUMBERS` compris).
- Allocations : vérifiées dans `ScriptBodyTest` (`noAllocationPerMoveNorCollidesWith`) plutôt que `ScriptAllocationsTest`.
- Démo : l'ennemi voit `solid`, la caisse poussable est `solid` : il la pousse jusqu'à la porte avant de faire demi-tour (cohérent avec la règle), textes en conséquence.
- `PhysicsSection` dans `registry`, catégories réservées refusées à la déclaration plutôt que déclarées par le plugin du moteur.
- Tests de `ScriptDeclarationsTest` et `ScriptBodyTest` sur un montage commun `ScriptedWorldFixture`, scripts dans `mightylib/src/test/resources/declared`.

### Vérifié et comment
- `mvn -o -q test` complet vert après chaque étape ; `python tools/manual.py build` et `python -m unittest discover -s tools/tests` verts ; couverture 89 % (plancher inchangé).
- En jeu (`scenario.py`) : `PhysicsCratesScene` (`wait 45`, `?physics bodies` : caisses empilées, portées, poussées ; catégories par nom) ; `LuaApi2D` (`?physics bodies` à 1 s et 3 s : ennemi `enemy`/`solid` qui patrouille, caisse `solid, actor` poussée contre la porte, fantôme de masque vide qui avance, joueur `solid, enemy`), sans erreur ni avertissement.

### À vérifier à la main
- `LuaApi2D` : l'ennemi rouge patrouille et fait demi-tour contre un mur, la porte fermée ou la caisse ; le joueur (J L, I) est arrêté par l'ennemi, l'ennemi le traverse ; la caisse se pousse ; le fantôme traverse la porte fermée et les murs entre x 5 et 25 ; K ouvre la porte et l'ennemi passe alors.
- `PhysicsCratesScene` : caisses poussées et portées comme avant, grillage traversé (F), plateforme traversable.
- `lua api --luals` : `components` complété dans VS Code pour un script d'entité.
