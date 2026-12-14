# Lua : script d'entité

**Statut : validé.**

Objectif « (U) Lua : script d'entité » de `docs/current.md` (gros point « Entités et scripts Lua ») : une entité de carte pilotée par un script Lua, sur le cœur des entités et le socle des scripts. Les objectifs suivants du même point (API du moteur, rechargement à chaud, combat, temps, `LuaPlatformer2D`) ont chacun leur plan.

Décisions prises :
- Le script d'un objet arrive par une **dépendance générique de la carte** : une section du registre associe un nom de propriété d'objet à un type de données (`LuaScript` → `ScriptData`), le lecteur de carte déclare ces valeurs comme dépendances.
- `EntityComponent` gagne **`onAwake()` et `onSignal(signal, valeur, émetteur)`** (vides par défaut) : le script est un composant comme un autre.
- **Colle en Lua + poignée entière** : un fichier Lua du moteur construit la table d'entité et ses méthodes, qui appellent des fonctions Java avec une poignée (indice + génération).
- Une fonction du script qui porte le nom d'une méthode du moteur est **refusée au chargement** (erreur `fichier:ligne`).
- `self.saved` écrit **immédiatement** dans `EntityStates`.
- Un lien de `self.props` (propriété de type objet) est **relu à chaque accès** (`nil` dès que la cible quitte le monde).
- Objet avec fabrique Java et `LuaScript` : `spawnMap` **ajoute le script après la fabrique**, sauf si elle en a déjà ajouté un.
- Erreur d'un script : message lu par **`ScriptComponent.failure()`** et par les commandes ; le dernier message du service reste dans `later.md`.
- Entité Java sans script atteinte depuis Lua : **table nue créée à la première rencontre**, toujours la même ensuite.
- Valeurs des signaux : **types simples** (entier ↔ `Integer`, `Long` hors bornes ; flottant ↔ `Float` ; booléen ; chaîne ; entité ; `nil` ↔ `null`).
- Script absent ou en échec au chargement : **entité créée, script désactivé** avec le message.

## Pour démarrer
- Lire : `docs/architecture.md`, sections « Entités », « Scripts », « Cartes » (lecteur Tiled, dépendances) ; `docs/decisions.md`, lignes « Entités » et « Scripts » / « Lua » ; `docs/debug-tools.md`, commandes `entities` et `lua` ; dans `docs/current.md`, la forme visée d'un script et l'objectif « (U) Lua : script d'entité ».
- Branche de sujet depuis `dev` : `feature/lua-entity-scripts`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Entités** (`mightylib/.../entities`) : `Entity` (hooks `onAdded`, `onAwake`, `update`, `draw`, `onRemoved`, `onSignal(String, Object, Entity)`, `onAnimationEvent`, `onAnimationEnd` ; `emit`, `send`, `link`, `linkNames`, `state()`, `removeForGood`, position et taille, `attachTo`, `add(composant)`) ; `EntityComponent` (`onAdded`, `update`, `draw`, `onRemoved` seulement) ; `EntityWorld.spawnMap` (fabrique cherchée par `object.className()`, `EntityWorld.java` vers la ligne 502 ; liens résolus avant `onAwake`) ; `EntitySignals` (tableaux parallèles `targets/names/values/senders`, valeurs `Object`) ; `EntityStates`/`EntityState` (booléen, int, float, texte ; valeurs `Object`).
- **Cartes** : `MapObject` (nom, classe, `MapProperties` déjà complétées par la classe du projet Tiled et le template : `TiledObjects`, `TiledClasses`) ; le lecteur déclare déjà des dépendances (tilesets d'objets : `TiledMapReader`).
- **Scripts** (`scripting`, `scripting/internal/LuaScriptService.java`, 1 288 lignes) : `IScriptService` (`load`, `eval`, `symbol`…), `IScriptRef` (`function(nom)`), `IScriptCall` (`arg(…)`, `arg(IScriptRef)`, `invoke(n)`, `ref(i)`), `IHostCall` ; `registry.scripting()` (`ScriptingSection`, modules en lecture seule, signatures `EScriptType`) ; prélude `assets/mightylib/scripting/prelude.lua` (bac à sable, `debug` gardé en local) ; `ScriptData` (valeur rendue par le fichier, `require` = dépendances, repli `error` = table vide). Frontière sans allocation (`ScriptAllocationsTest`), `SYMBOL` converti en Lua par enveloppe.
- Démo : `EntitiesScene2D` (leviers et portes en Java, `mightylibdemo/scenes/entities`), `LuaScripts2D`. Manuel : `LeverRoom`.
- Tests : `EntityWorldTest`, `MapEntitiesTest`, `EntitySignalsTest`, `EntityStatesTest`, `EntitiesSectionTest`, `ScriptFunctionsTest`, `ScriptAllocationsTest`, `ScriptDataTest`, `ScriptingSectionTest`, `LuaGenComTest`, `ScriptingKitTest`.
- Ailleurs : Garry's Mod (table `ENT` = classe, valeurs partagées, état par instance initialisé dans `Initialize`), Defold (`self` par instance, propriétés en haut du fichier, `on_message(self, id, message, sender)`, rappels non définis ignorés). Référence de l'utilisateur : `C:\Autres\Projet\Castle_of_Fate\Content\ScriptLua` (`DOCUMENTATION.MD`) ; défaut à ne pas reprendre : drapeaux `__needBeDestroy`/`__canTakeDamage`.

## Décisions
- **Script = composant** `ScriptComponent` (package `entities`, `final`, `EXPERIMENTAL`) : un script par type (`ScriptData`), une table Lua par entité. Fabrique du moteur pour un objet sans fabrique Java qui a `LuaScript` (une `Entity` nue + le composant) ; après une fabrique Java, ajouté s'il n'y en a pas déjà un.
- **Propriété `LuaScript`** : texte, nom du script (`mechanisms/lever`), lue dans les propriétés complétées (classe et template compris). Constante publique `ScriptComponent.PROPERTY`.
- **Section « propriétés de ressource »** du registre (nom proposé `registry.mapResources()`, `MapResourcesSection`) : `resource("LuaScript", ScriptData.class)` ; collisions refusées en nommant les deux plugins, `replace`, gel, comme les autres sections. Le lecteur de carte déclare chaque valeur texte d'une propriété enregistrée comme dépendance du type donné ; valeur vide = ignorée ; rechargement de la carte = dépendances relues. Le plugin du moteur enregistre `LuaScript` (seulement si le service de scripts est disponible ; sinon les objets ont un script désactivé, message du repli).
- **Table d'entité** : métatable = celle du type de script (`__index` → table du script, puis méthodes du moteur ; `__newindex` refuse le nom d'une méthode du moteur avec `fichier:ligne`). Toujours la même table pour une entité ; relâchée au retrait (la poignée devient invalide : toute méthode du moteur appelée sur elle = erreur « entity removed », sauf `self:isAlive()` qui rend `false`). Les champs du script restent libres (`self.hp = 3`).
- **Poignées** : `entities/internal/EntityHandles` (un par moteur ou par monde : à fixer en étape 3, par moteur recommandé car un état de script par moteur), indice + génération dans un entier ; tableau Lua des tables d'entités indexé par l'indice, tenu par la colle. Aucune allocation pour retrouver une entité.
- **Colle** : `assets/mightylib/scripting/entity.lua`, chargée une fois après le prélude dans l'état neuf ; elle reçoit ses fonctions Java en argument (jamais visibles des scripts, jamais dans les globales). Méthodes du cœur : `send`, `emit`, `publish`, `subscribe`, `unsubscribe`, `destroy` (retrait du monde), `removeForGood`, `x`, `y`, `width`, `height`, `setPosition`, `moveBy`, `name`, `id` (texte `carte#id`), `attachTo`, `detach`, `isAlive`. Noms des signaux passés en `SYMBOL` (aucune `String` allouée en Java).
- **Collision de noms** : à la création du type (première entité du script), chaque champ fonction du script qui porte le nom d'une méthode du moteur = script en échec, message `fichier:ligne` de la définition (`debug.getinfo` gardé par la colle) qui nomme la méthode.
- **`self.props`** : table en lecture seule (écriture = erreur), remplie une fois à la création (noms de Tiled, casse comprise ; booléen, entier, flottant, texte, couleur en entier ARGB, fichier en texte, classe imbriquée en table en lecture seule) ; une propriété de type objet est lue par Java à chaque accès (`Entity.link`) : table de l'entité, `nil` hors du monde.
- **`self.saved`** : mandataire de `Entity.state()` ; lecture = valeur ou `nil`, écriture immédiate (`math.type` : entier → `setInt`, flottant → `setFloat`, booléen, texte), `nil` = `remove` ; table ou fonction = erreur à la ligne. Une entité sans identifiant de carte (créée par code) : accès à `self.saved` = erreur lisible à la ligne (« entity has no map id »).
- **Rappels**, appelés seulement s'ils sont définis (masque calculé à la création du type, aucun appel JNI pour un rappel absent) : `init()` (à l'`onAwake` du composant : toutes les entités de la carte existent, liens résolus ; un signal envoyé ici est une erreur), `update(dt)` (secondes, entités actives seulement, comme Java), `draw()`, `onSignal(name, value, sender)` (liens et bus ; `name` en chaîne Lua), `onRemoved()`. Le jeu appelle ses propres rappels par `ScriptComponent.function(nom)` (ou `call(nom)`), rendus `null` s'ils ne sont pas définis.
- **Valeurs des signaux** : entier ↔ `Integer` (`Long` hors bornes de `int`), flottant ↔ `Float`, booléen, chaîne, table d'entité ↔ `Entity`, `nil` ↔ `null` ; Lua → Java : table non entité ou fonction = erreur à la ligne de l'envoi ; Java → Lua : autre objet = `nil` + un WARNING par nom de signal.
- **Erreurs** : erreur dans un rappel = ERROR `scripts` avec `fichier:ligne`, nom et identifiant de l'entité ; script désactivé (l'entité reste, plus aucun rappel), le jeu continue ; `ScriptComponent.isDisabled()`, `failure()` (message ou `null`). Script absent ou en échec au chargement : même état, message du chargement.
- **Allocation** : aucune allocation Java par tick pour un script qui ne fait que lire ses champs et appeler `x`/`setPosition` (test).

## Étapes
1. **Accroches des composants** : `EntityComponent.onAwake()` et `onSignal(String, Object, Entity)` (vides) ; `EntityWorld` les appelle (onAwake des composants avant celui de l'entité, signaux : composants puis entité, dans l'ordre d'ajout). Tests : `EntityWorldTest`/`EntitySignalsTest` (ordre, composant ajouté pendant la passe, bus). Fusionnable seule.
2. **Section des propriétés de ressource** : `MapResourcesSection` dans le registre (gel → table immuable donnée au lecteur), dépendances déclarées par `TiledMapReader` ; inscription de `LuaScript` → `ScriptData` par le plugin du moteur. Tests : section (collision, `replace`, gel), carte qui dépend de ses scripts (chargés avant, absents = échec du script seul, carte chargée), rechargement. Fusionnable seule.
3. **Poignées et colle** : `EntityHandles` (indice + génération, réutilisation, poignée périmée refusée) ; `entity.lua` chargée par `LuaScriptService` après le prélude ; fonctions Java internes de la colle ; création d'une table d'entité depuis Java (appel d'une fonction de la colle qui rend la table en `IScriptRef`), table nue paresseuse, relâchée au retrait. Tests sans GL : identité de la table, table nue, poignée périmée, `isAlive`, écriture sur une méthode refusée.
4. **`ScriptComponent`** : type de script (masque des rappels, refus des collisions de noms), `props`, `saved`, rappels, méthodes du cœur, conversions des valeurs, désactivation ; fabrique du moteur et ajout après une fabrique Java dans `spawnMap`. Tests : levier et porte d'une carte Tiled de test (`mightylib/src/test/resources`) écrits en Lua (bascule, activable une fois par `props.Kind`, `Saved` relu sans réactivation ni signal, `resetMap`), lien vers une entité retirée = `nil`, script en échec (syntaxe, absent, erreur dans `update`), collision de noms, conversions (`Integer`, `Float`, entité, refus d'une table), aucune allocation par tick (`Allocations`).
5. **Outils** : `entities` (colonne ou ligne « script », désactivés avec leur message) et `lua info` (scripts d'entité : nombre d'entités par script, désactivés) ; `data` des commandes. Tests : `EntitiesGenComTest`, `LuaGenComTest`.
6. **Démo** : scène `LuaEntities2D` (leviers et portes scriptés, deux sortes de levier, `Saved`, `DemoCamera.free(this)`, `debugDraw`, aide à l'écran), inscrite dans `DemoScenes` ; test sans GL de sa logique si elle en a. Vérification : `python tools/scenario.py "scene LuaEntities2D" wait-loaded "entities" "?gl summary"` et `leakcheck LuaEntities2D`.
7. **Manuel et docs** : page anglaise « Entity scripts » (et française) avec exemples testés dans `manual/examples/` (levier en Lua, variable partagée en haut du fichier = constantes seulement) ; documents ci-dessous.

## Démo
Nouvelle scène `LuaEntities2D` (étape 6), inscrite dans `DemoScenes` avec sa description ; `EntitiesScene2D` reste en Java (comparaison).

## Documents à mettre à jour à la fin
- `architecture.md` : « Entités » (accroches des composants, `ScriptComponent`, fabrique du moteur), « Scripts » (colle, poignées, tables d'entité ; retirer « aucune entité n'est encore pilotée par un script »), « Cartes » (propriétés de ressource) ; au présent.
- `debug-tools.md` : `entities`, `lua info`.
- `decisions.md` : table d'entité par métatable et colle Lua avec poignées ; dépendances génériques par propriété.
- `current.md` : supprimer l'objectif « (U) Lua : script d'entité » ; marquer « Lua : API du moteur » en (U) (décidé avec l'utilisateur).
- `later.md` : « Scripts Lua : suites du socle » (message d'erreur du service : composant fait, reste le service) ; ce qui est préparé pour « API du moteur » (sous-objets `self.sprite`, `self.body`, rappels du jeu) et « Rechargement » (le type de script est l'unité à remplacer).
- `docs/tests.md` : nouvelles lignes (composants, section, poignées, `ScriptComponent`, démo, manuel) ; plancher de couverture relevé.
- `licence.md` : inchangé (aucune dépendance).
- Historia : `docs/later.md` du jeu, section Lua : « (moteur, branche `feature/lua-entity-scripts`) propriété `LuaScript`, forme de `init`/`props`/`saved` ». `manques-moteur.md` : vide à la planification, rien à supprimer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Sous-objets de composants (`self.sprite`, `self.body`), modules `sound`, `camera`, `entities.spawn`, rappels du jeu (`onInteract`), attentes : objectif « Lua : API du moteur » (`current.md`).
- Rechargement à chaud, `tweaks.declare`, commandes en Lua : objectif « rechargement » (`current.md`).
- `onHit` : objectif « Combat » ; `dt` en temps du jeu : objectif « Temps » (`current.md`).
- Dernier message d'erreur par le service : `later.md`, « Scripts Lua : suites du socle ».

## Questions restantes
- `EntityHandles` par moteur (recommandé) ou par monde : à confirmer à l'étape 3 selon ce que demande le code.

## Modèles recommandés
- Discussion A, étapes 1 à 5 : **Opus 5.5, effort high** (modèle durable de la frontière Lua/Java, colle, allocations).
- Discussion A, étapes 6 et 7 : **Sonnet 5.5, effort medium** (démo, manuel, docs).
- Discussion B : **Opus 5.5, effort high** (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/lua-script-entite.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/lua-entity-scripts`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `LuaEntities2D` : leviers des deux sortes, portes, état gardé en revenant, script cassé désactivé sans arrêt du jeu). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/lua-entity-scripts`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étape 1 : `EntityComponent.onAwake()` et `onSignal(...)`, appelés par `EntityWorld` (composants avant l'entité, dans l'ordre d'ajout ; composant ajouté pendant la passe ou à une entité déjà réveillée : réveillé une fois, aussitôt après son `onAdded`).
- Étape 2 : `registry.mapResources()` (`MapResourcesSection`, `MapResourceProperties`, `Resources.setMapResourceProperties`), dépendances déclarées par `TiledObjects` ; `LuaScript` → `ScriptData` inscrit par le moteur.
- Étape 3 : `kernel.glue` du prélude et `LuaScriptService.loadGlue` (plus `lastError`, `setErrorContext`, `ReadEngineFile`) ; colle `assets/mightylib/scripting/entity.lua` ; `EntityHandles` (indice 32 bits + génération dans un `long`), `EntityScripts` (une par moteur), table relâchée au retrait par `EntityWorld`.
- Étape 4 : `ScriptComponent` (`PROPERTY`, `ScriptOf`, `isDisabled`, `failure`, `self`, `function`, `call`), `ScriptSource` (package-private), fabrique du moteur et ajout après une fabrique Java dans `spawnMap`.
- Étape 5 : `entities` (script et raison, `data.script`), `lua info` (`entityScripts`).
- Étape 6 : scène `LuaEntities2D` (carte `luaEntitiesRoom`, batch `luaentities`, `scripts/demo/lever.lua`, `door.lua`, `brokenLever.lua`, états dans `luaEntities.json`).
- Étape 7 : page `guides/entity-scripts.md` (anglais et français, empreinte posée), exemple `LuaLevers` (classes du projet Tiled qui portent `LuaScript`) et `LuaLeversTest` ; `architecture.md`, `debug-tools.md`, `decisions.md`, `current.md` (objectif retiré, « API du moteur » en (U)), `later.md`, `tests.md`, `later.md` d'Historia.

### Écarts au plan et raisons
- `EntityHandles` et `EntityScripts` sont package-private dans `entities`, pas dans `entities/internal` : ils ne servent que ce package (règle des types internes), et une classe d'accès aurait été nécessaire pour le champ de poignée d'`Entity`.
- La colle n'est pas chargée à la création de l'état mais au premier script d'entité du moteur (`EntityScripts.of`) : le service Lua reste générique (`loadGlue`) et ne dépend pas des entités ; l'effet est le même (une fois par état, avant toute table).
- `LuaScript` est inscrit même si aucun script ne tourne : le service est créé après les inscriptions, sa disponibilité n'est pas connue au moment de `register` ; le composant se désactive alors avec la raison.
- Collision de noms : tout champ du script (pas seulement une fonction) qui porte le nom d'une méthode est refusé ; message à la ligne pour une fonction, au fichier sinon.
- Une erreur dans un rappel est une seule ERROR (le message du service préfixé de l'entité et du script, « (disabled) ») ; un appel du jeu (`call`) qui échoue est journalisé sans désactiver le script.
- Ce qui est préparé pour « API du moteur » et « Rechargement » est noté sous ces objectifs dans `current.md` (où ils sont) plutôt que dans `later.md`.
- Démo : pas de test sans GL propre, sa logique est dans ses scripts (couverts par `ScriptComponentTest`) ; test de fumée GL des scènes passé.
- Limites notées dans `later.md` (« Scripts Lua : suites du socle ») : ligne perdue dans un appel terminal (`return self:x()`), table neuve pour une entité remise dans un monde.

### Vérifié et comment
- Tests : suite complète sans GL verte ; `EntityWorldTest`, `MapResourcesSectionTest`, `TiledResourcePropertiesTest`, `EnginePluginMapResourcesTest`, `EntityScriptsTest`, `ScriptComponentTest` (dont aucune allocation par tick), `EntitiesGenComTest`, `LuaGenComTest`, `LuaLeversTest` (moteur sans fenêtre : scripts chargés avec la carte par les classes du projet), `DemoScenesSmokeGLTest` (62 scènes), `python -m unittest discover -s tools/tests`, `python tools/manual.py build`.
- En jeu : `scenario.py "scene EntitiesScene2D" … "entities" "lua info"` (aucun problème) ; `scenario.py "scene LuaEntities2D" … "input key 1/2/3" "?entities list" "?entities info luaEntitiesRoom#5" "?lua info"` (portes déplacées, état retrouvé d'un lancement à l'autre, levier cassé désactivé avec sa ligne, une seule ERROR attendue) ; `leakcheck LuaEntities2D` (aucune fuite).

### À vérifier à la main (scène `LuaEntities2D`)
- 1 : le levier « toggle » passe au jaune, la porte A monte ; 1 encore : elle redescend.
- 2 : le levier « once » ouvre la porte B, 2 encore ne fait rien.
- ESC puis revenir dans la scène (ou relancer le jeu) : leviers et portes comme laissés, portes déjà en place (aucune animation).
- 3 : le levier cassé devient rouge, l'aide en haut montre son erreur (`brokenLever.lua:12`), le reste de la scène continue (1 et 2 marchent encore) ; R remet la salle à neuf (levier cassé compris).
- G : boîtes et liens dessinés ; caméra libre (ZQSD, flèches, molette, clic droit glissé).
