# Lua : rechargement à chaud, valeurs réglables et commandes

**Statut : validé (2026-12-14).** Objectif de tête de `docs/current.md` (« Lua : rechargement à chaud, valeurs réglables et commandes »).

## Décisions prises
- Un `ScriptType` **stable par script** (pas par version), rebranché à chaque version ; les métatables des entités ne sont jamais refaites.
- Surveillance des fichiers **allumée par défaut en mode `DEBUG`**, éteinte en release ; propriété et commande `watch` inchangées.
- Réglables Lua : **une valeur par script** (pas par entité).
- Valeur réglée à la main (commande, fenêtre, page web, `tweaks.txt`) **gardée** au rechargement ; seul le défaut suit le script.
- Commandes Lua : **arguments typés + sous-commandes**, niveaux **`USER`, `CHEAT` et `DEV`**.
- Script désactivé par une erreur : réactivé au rechargement ; **`init` rejoué s'il n'était pas fini**.
- `tweaks.declare` : **forme courte + table détaillée**, avec `tweaks.watch` et `tweaks.button`.
- `lua reload` sans argument : **les scripts changés sur disque**.
- Démo : **nouvelle scène `LuaReload2D`**.
- Un plan, une branche : rechargement, puis réglables, puis commandes.

## Pour démarrer
- Lire : `docs/architecture.md` (sections scripts Lua, entités, ressources et rechargement, réglables, commandes) ; `docs/debug-tools.md` (Commandes, `tweak`, `watch`, `reload`, `lua`) ; `docs/decisions.md` (scripts, attentes par nom) ; `docs/tests.md` (lignes Lua, Tweaks, Commands, FileWatch, par Grep).
- Branche de sujet depuis `dev` : `feature/lua-hot-reload`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Chemins relatifs à `mightylib/src/main/java/io/github/mightycode/mightylib/` sauf indication.

**Scripts d'entité.**
- La colle Lua est dans `mightylib/src/main/resources/assets/mightylib/scripting/entity.lua` :
  - `glue.type` (~l. 442) refuse les clés réservées et calcule le masque des rappels, et `declares` = présence de `components` ;
  - `meta_of` (~l. 469) fait un `prototype` des méthodes du moteur avec `setmetatable(prototype, {__index = script})`, et la métatable d'entité `{__index, __newindex, __metatable=false}` ;
  - `glue.instance` (~l. 521) crée la table d'une entité.
- `entities/EntityScripts.java` :
  - `typeOf(data)` (~l. 573) **refait le type quand la version de `ScriptData` change** et libère l'ancien `meta` ;
  - `ScriptType` (~l. 518) garde en cache des `IScriptFunction` finales (`init`, `update`, `draw`, `onSignal`, `onRemoved`, `onAnimationEvent`, `onAnimationEnd`) et les compteurs `entities`/`disabled` ;
  - `declare` (~l. 656) lit `components`.
- `entities/ScriptComponent.java` :
  - `resolve` (~l. 309) n'est appelé qu'une fois, à l'entrée dans le monde (`reserve`, `onAdded`) ;
  - `disable`/`failed` (~l. 749) désactivent le script ;
  - `after`/`runWaits` (~l. 491, 548) ne gardent que des noms, relus au déclenchement ;
  - `call`/`function` relisent `type.data.function(name)` ;
  - `components` est lu dans `onAdded` (~l. 361).
- `resources/script/ScriptData.java` : `createReloadCopy` + `swapContent` (~l. 194) échangent `value`, `functions`, `requires` et `componentsLine`. L'ancienne copie est libérée et la version change. `ReloadManager.contentChanged` relance les scripts qui `require` le script rechargé.
- **Défaut** : après `reload ScriptData`, les entités vivantes gardent l'ancien type. Ses fonctions sont libérées, donc l'entité est désactivée au rappel suivant (« A released script function is called », `scripting/internal/LuaScriptService.java` ~l. 1278). Leur `__index` sert encore l'ancien code, et `lua info` compte sur l'ancien type. Aucun test ne couvre les entités au rechargement.

**Surveillance des fichiers.**
- `resources/ResourceWatcher.java` est éteint par défaut. On l'allume par la propriété `mightylib.resources.watch` (`main/EngineConfig.java` ~l. 344) ou la commande `watch` (`utils/enginecommand/internal/WatchGenCom.java`).
- `resources/FileChangeDetector.java` propose l'interrogation (date, taille) ou `WatchService`, avec anti-rebond.
- Le mode `DEBUG` est lu dans `EngineConfig` (~l. 673).

**Réglables (Java).**
- `tweaks/Tweaks.java` déclare des globaux uniques (`TweakRegistry.Declare` refuse un id déjà pris ; aucun retrait).
- `tweaks/TweakGroup.java` (`Tweaks.group`) fournit les valeurs, moniteurs `watch*`, boutons `button`. On le ferme par `close()` ; ses valeurs sont par moteur et par objet dans `tweaks.txt` (`TweakFile`).
- Le lieu de déclaration est capturé par `TweakKey.CaptureSite()` (StackWalker).
- La commande `tweak` est `utils/enginecommand/internal/TweakGenCom.java` ; la fenêtre est `TweakPanel`/`TweakWindowView`, la page web `web/tweaks/`.
- `LuaScriptService` utilise déjà un `IntTweak` et un `TweakGroup` internes.

**Commandes.**
- `BaseCommand(Identifier, ECommandLevel, description)` + `syntax(CommandNode root)` (`utils/enginecommand/BaseCommand.java`).
- `Commands.register(cmd, CommandOwner)` (~l. 584), gel après `freezePluginCommands` (~l. 606) sauf pour les vues, retrait par `removeOwnedBy(owner)` (~l. 620).
- `CommandOwner` : `ENGINE`, `Plugin`, `Of(view, kind)`.
- La commande `lua` est `utils/enginecommand/internal/LuaGenCom.java` (`eval`, `info`, `api`, `gc`). L'API documentée passe par `scripting/ScriptSignature.java` + `registry/ScriptingSection.java` (`module`, `entityMethod`, `callback`), avec la sortie LuaLS de `ScriptApi`.

**Tests existants.**
- `scripting/internal/Script*Test` et `entities/Script*Test`, `EntityScriptsTest`.
- `resources/script/ScriptDataTest` (rechargement d'un fichier, ~l. 549-627), `ScriptRequiresTest`.
- `tweaks/*Test`, `utils/enginecommand/CommandsTest`, `resources/FileWatchTest`.

**Démos.** `LuaScripts2D`, `LuaEntities2D`, `LuaAnimations2D` et `LuaApi2D` (`demo/.../scenes/`, `DemoScenes`).

**Comparaison.**
- Defold garde `self`, ne rejoue pas `init` et appelle `on_reload(self)` ([hot-reload](https://defold.com/manuals/hot-reload)).
- Garry's Mod rejoue le fichier et appelle `ENT:OnReloaded`. Écueil : les hooks et commandes enregistrés s'empilent ([Auto Refresh](https://wiki.facepunch.com/gmod/Auto_Refresh)). D'où ici : tout ce qu'un script déclare a ce script pour propriétaire, et est retiré puis redéclaré à chaque version.

## Décisions
1. **Identité d'un type = le script**, pas sa version. `ScriptType` est créé une fois par `ScriptData` et rebranché par `rebind` à chaque nouvelle version :
   - le `__index` du prototype de chaque métatable (`metas`) pointe vers la nouvelle table du script ;
   - le masque et les clés réservées sont revérifiés ;
   - les `IScriptFunction` en cache sont remplacées avant que les anciennes soient libérées ;
   - les compteurs sont gardés.
   Une nouvelle version refusée (clé réservée, fichier cassé) laisse l'ancienne en place, avec un WARNING et sa ligne.
2. **Tables d'entités gardées.** Les champs restent et `init` n'est pas rejoué. Une méthode retirée du fichier n'existe plus (le prototype pointe vers la nouvelle table, rien n'est fusionné).
3. **Ordre au rechargement, sur le thread principal.** Après le rebranchement, chaque entité vivante du script passe par l'étape suivante, avant son `update` :
   - désactivée → réactivée ; `init` rejoué s'il n'avait pas fini ;
   - `components` changé → composants déclarés refaits, position et vitesse gardées ;
   - puis `onReload(self)` (rappel optionnel déclaré comme les autres, dans le masque et l'API).
   Une erreur dans `onReload` désactive comme ailleurs. `--restart` rejoue `init` pour toutes, à la place de `onReload`.
4. **Attentes `self:after`** : rien à changer (noms relus au déclenchement). Un nom disparu est signalé par l'erreur habituelle.
5. **Surveillance** : `ResourceWatcher` est allumé par défaut quand le moteur est en mode `DEBUG`. La propriété `mightylib.resources.watch` (y compris `off`) et la commande `watch` gardent la main. En release, rien.
6. **`lua reload [script] [--restart] [--all]`** (niveau `DEV`) :
   - sans argument : les scripts dont le fichier a changé depuis leur lecture (même détecteur que la surveillance) ;
   - avec un nom : ce script, même inchangé ;
   - `--all` : tous les scripts chargés.
   Le message dit le nombre de scripts et d'entités rebranchés ; le détail va dans les `data`. `reload ScriptData` reste et passe par le même chemin.
7. **Réglables d'un script** : un `TweakGroup` par script et par moteur, nommé d'après l'identifiant du script, propriétaire = le script.
   - À chaque version, le groupe est refait : le défaut suit le script, une valeur posée à la main est gardée (même nom, même type), un nom retiré disparaît, un type changé repart du défaut.
   - Lieu = `chemin/du/script.lua:ligne` (ligne de `tweaks.declare`), pas la pile Java.
   - Le groupe est fermé au déchargement du script.
8. **Forme Lua des réglables** : `local T = tweaks.declare { … }` en haut du fichier (une fois par script, sinon erreur à la ligne). Les valeurs possibles :
   - `nom = 9` : nombre → `float` ;
   - booléen → `bool`, chaîne → `string` ;
   - `nom = { 9, min = 0, max = 20, step = 0.5, description = "…" }` ;
   - `{ 3, int = true }` → `int` ;
   - `{ "once", choices = { "once", "toggle" } }` → choix parmi des chaînes.
   `T` est une table Lua tenue à jour par le moteur au changement (écrite sur le thread principal), donc `T.speed` se lit sans passer par Java. Écrire dans `T` est refusé. À côté : `tweaks.watch(nom, fn)` (moniteur lu par les outils) et `tweaks.button(nom, fn)` (appelée sur le thread principal). En release, `T` porte les défauts, comme les réglables Java.
9. **Commandes Lua** :
   ```lua
   commands.declare { name = …, level = "user"|"cheat"|"dev", description = …,
                      args = { {"count","int",optional=true}, … }, sub = { nom = { … } },
                      run = function(args, out) end }
   ```
   - La déclaration est traduite vers l'arbre `CommandNode`, avec la même aide, la même complétion et les mêmes erreurs que Java.
   - L'identifiant prend l'espace de noms du script.
   - `out` permet d'écrire le `message` et les `data` du résultat.
   - Une erreur Lua dans `run` fait échouer la commande avec `fichier:ligne`, sans désactiver le script.
   - Nouveau propriétaire `CommandOwner.Script(id)`, autorisé après le gel (comme les vues). Les commandes sont retirées par `removeOwnedBy` à chaque version et au déchargement, puis redéclarées par le fichier rejoué.
   - Un id déjà pris par un autre propriétaire est refusé avec l'erreur à la ligne du script.
10. Les modules `tweaks` et `commands` sont déclarés par `ScriptSignature` (pages `lua api`, LuaLS, `reference/lua-api.md`). `onReload` est déclaré comme rappel.

## Étapes (un commit chacune)
0. **Plan** : ce fichier tel quel.
1. **Type stable rebranché** :
   - Fichiers : `EntityScripts` (`ScriptType.rebind`, `typeOf` sans refabrication), `entity.lua` (`glue.rebind` : prototypes des `metas` pointés vers la nouvelle table, masque refait), `ScriptComponent` si l'accès au type change, `LuaGenCom.info` (compteurs sur le type stable).
   - Tests sans GL (`entities/ScriptReloadTest`) : champ gardé après rechargement ; nouvelle méthode utilisée par `update`, `call` et `after` ; méthode retirée absente ; aucun « released script function » ; `init` non rejoué ; compteurs de `lua info` justes ; version refusée (clé réservée, syntaxe cassée) = ancienne gardée + WARNING avec la ligne.
   - Peut être fusionnée seule.
2. **`onReload`, réactivation, `--restart`, composants refaits** :
   - Fichiers : `ScriptComponent`, `EntityScripts`, la colle (`onReload` dans le masque), déclaration du rappel dans `ScriptingSection`/modules du moteur.
   - Tests : `onReload` appelé une fois par entité avant `update` ; erreur dans `onReload` → désactivée ; entité désactivée réactivée, `init` rejoué seulement s'il avait échoué ; `--restart` rejoue `init` ; `components` changé → corps refait, position et vitesse gardées ; attente armée gardée et appelée sous le nouveau code.
3. **Surveillance par défaut en `DEBUG` et `lua reload`** :
   - Fichiers : `EngineConfig`, `ResourceWatcher` (défaut), `LuaGenCom` (`reload` : syntaxe, niveau `DEV`, message, `data`).
   - Tests : défaut selon le mode et la propriété (y compris `off`) ; `lua reload` sans argument ne relit que les fichiers changés ; avec un nom et avec `--all` ; script inconnu = erreur lisible.
   - Vérification en jeu : `scenario.py "scene LuaEntities2D" wait-loaded "lua reload --all" "?lua info"`.
4. **Groupe de réglables redéclarable (Java)** :
   - Fichiers : `TweakGroup`/`TweakRegistry`/`TweakFile` selon ce que demande la reprise des valeurs posées à la main, et un lieu fourni par l'appelant (pas seulement `CaptureSite`).
   - Tests sans Lua : groupe refait → valeur à la main gardée, défaut mis à jour, `reset` donne le nouveau défaut, nom retiré absent, type changé → défaut ; `tweaks.txt` réappliqué ; lieu donné affiché par `tweak list`.
5. **Module Lua `tweaks`** :
   - Fichiers : nouveau module du moteur (à côté des modules de `EngineScriptModules`), le service, `ScriptSignature`.
   - Tests : `T.speed` lu sans appel Java (compteur d'appels hôtes inchangé) ; `tweak set` change `T` ; défaut changé dans le fichier pris au rechargement, valeur à la main gardée ; formes `int`, `choices`, bornes et pas ; écriture dans `T` refusée ; second `declare` refusé ; `watch` et `button` ; lieu `fichier:ligne` ; groupe fermé au déchargement.
6. **Commandes Lua** :
   - Fichiers : `CommandOwner.Script`, `Commands` (autorisation après le gel), module `commands`, traduction vers `CommandNode`.
   - Tests : commande déclarée, appelée avec arguments typés et sous-commande ; niveau respecté ; erreur dans `run` → échec avec `fichier:ligne`, script non désactivé ; retirée et redéclarée au rechargement, retirée au déchargement ; id déjà pris refusé ; aide et complétion.
7. **Démo `LuaReload2D`** :
   - Quelques entités scriptées (mouvement réglable par `tweaks.declare`, un bouton, un moniteur, une commande Lua `…:spawn`).
   - Texte d'aide à l'écran (`setReferenceCamera(screenCamera2D())`), `DemoCamera.free(this)`, ajout à `DemoScenes` avec sa description, cas de `SmokeCases` si besoin.
   - Vérification par `scenario.py` : `tweak set`, la commande Lua, `lua reload --all`, `?lua info`, `leakcheck LuaReload2D`.
8. **Manuel et docs** (liste ci-dessous) : page anglaise et française du rechargement, des réglables et des commandes Lua (`guides/entity-scripts.md` complétée ou page à part, exemples testés dans `manual/examples/`).

## Démo
Nouvelle scène `LuaReload2D` (étape 7), inscrite dans `DemoScenes`. À la main : lancer la scène, modifier son `.lua` et sauvegarder (rechargement à la sauvegarde, champs gardés), changer un réglable dans la fenêtre `tweak`, lancer la commande Lua dans la console, casser le fichier (WARNING, ancienne version gardée).

## Documents à mettre à jour à la fin
- `architecture.md` : type stable rebranché, ordre au rechargement, propriétaire = script (réglables, commandes), surveillance en `DEBUG`.
- `debug-tools.md` : `lua reload`, commandes Lua, réglables Lua, surveillance par défaut.
- `decisions.md` : identité d'un type = le script ; tout ce qu'un script déclare lui appartient et est redéclaré à chaque version ; valeur à la main gardée.
- `current.md` : retirer l'objectif.
- `later.md` : réglables par entité (Lua et Java) si un jeu le demande ; ce que la discussion laisse (hors périmètre).
- `tests.md` : lignes des nouveaux tests.
- Manuel (anglais et français), `reference/lua-api.md` régénérée.
- `docs/later.md` d'Historia : la forme des réglables et des commandes Lua, marquée « (moteur, branche `feature/lua-hot-reload`) ».
- Supprimer ce plan (fait par `/pr-ml`).

## Hors périmètre
- Réglables par entité : `later.md`, « Scripts Lua : suites du socle ».
- Coroutines : déjà dans `later.md`.
- Table d'une entité remise dans un autre monde : déjà dans `later.md`.
- Rechargement des modules requis qui gardent des références à d'anciennes tables hors entités : relancés comme aujourd'hui par `ReloadManager`. Rien de plus.

## Questions restantes
- Étape 4 (répondue) : `TweakFile` réapplique une valeur à un groupe recréé sous le même nom, mais il n'existe qu'avec un dossier de joueur en mode `DEBUG`. Donc **reprise explicite** : le nouveau groupe reprend de l'ancien chaque valeur changée (même nom, même type) avant que l'ancien soit fermé ; le fichier suit ensuite comme d'habitude.

- Étapes 5-6 (répondue) : les fonctions de module Java ne prennent ni table imbriquée ni fonction, ni ne rendent de table. Donc **fonctions de module écrites en Lua** : le registre les déclare pour la doc (`scriptFunction`, type `FUNCTION`, résultat `TABLE` permis pour elles seules), une colle du moteur en donne le corps et parle à Java par appels plats ; même mécanisme pour `tweaks` et `commands`.

## Modèles recommandés
- Discussion A, étapes 1-3 : Claude Opus 5.5, effort `high` (modèle de type durable, colle Lua délicate, ordre des rappels).
- Discussion A, étapes 4-6 : Claude Opus 5.5, effort `high` (API publique des réglables et des commandes, cycle de vie par propriétaire).
- Discussion A, étapes 7-8 : Claude Sonnet 5.5, effort `medium` (démo et docs).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/lua-rechargement.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/lua-hot-reload`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`LuaReload2D` : modifier et sauvegarder son `.lua`, réglable dans la fenêtre `tweak`, commande Lua dans la console, fichier cassé ; `LuaEntities2D` : `lua reload --all` sans désactivation). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/lua-hot-reload`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan » (`LuaReload2D`, `LuaEntities2D`).

## Bilan
**Fait** (un commit par étape) : type stable rebranché (`EntityScripts.current`, `glue.rebind`) ; étape de rechargement par entité (`onReload`, réactivation, `init` rejoué s'il n'avait pas fini, `restart`, composants refaits s'ils changent avec la vitesse du corps gardée) ; surveillance par défaut en `DEBUG` et `lua reload [script] [--restart] [--all]` ; `TweakGroup.replace`/`declaringAt`, `StringTweak.oneOf` ; fonctions de module écrites en Lua (`scriptFunction`, `ModuleGlue`, `EScriptType.FUNCTION`) et modules `tweaks` et `commands` (`CommandOwner.Script`) ; démo `LuaReload2D` ; docs et manuel (en, fr, exemple testé `GardenScripts`).

**Écarts au plan et raisons**
- Rebranchement **paresseux** : le type compare sa version à celle du `ScriptData` avant chaque rappel (le moteur n'a pas d'écouteur de rechargement) ; le type garde ses propres poignées (table, fonctions) pour qu'une version refusée laisse vivre l'ancienne. Les fonctions données au jeu (`ScriptComponent.function`) relisent leur nom à chaque appel.
- `lua reload` sans argument compare une **somme du texte** du fichier à celle de sa lecture (`ScriptData.sourceChanged`) plutôt que le détecteur de la surveillance (qui ne retient pas l'état à la lecture) : marche aussi hors disque.
- Étapes 5-6 : fonctions de module écrites en Lua par une colle (réponse de l'utilisateur), plus `LuaScriptService.addFileListener` (`running`/`ran`/`unloaded`) et `IScriptService.unloaded` pour suivre les fichiers.
- Identifiant d'une commande Lua : espace de noms = premier dossier du script (`scripts/demo/x.lua` → `demo:`), `scripts:` sinon. Types d'arguments : `int`, `number`, `bool`, `word`, `text`, `choice` ; pas d'options `--x` (noté dans `later.md`).
- « `T.speed` lu sans appel Java » : garanti par construction (l'`__index` de `T` est une table), pas mesuré par un compteur (les appels de la colle ne sont pas comptés par `EngineStats`).
- Vitesse du corps gardée en dur pour `ArcadeBodyComponent` (`later.md` : accroche des déclarables) ; déclarations d'une version qui échoue après elles non annulées (`later.md`).
- Plancher de couverture inchangé : 89,45 % des lignes, plancher entier 89.

**Vérifié** : `mvn test` sans GL de tout le réacteur à chaque étape ; tests de la démo (fumée des 66 scènes) ; `GardenScriptsTest` ; `python tools/manual.py build`, `python -m unittest discover -s tools/tests` ; en jeu par `scenario.py` : `LuaEntities2D` (`lua reload --all` : 0 désactivée, références vivantes inchangées, surveillance `POLLING` active), `LuaReload2D` (`tweak list` avec lieux `reloadmover.lua:4`, `tweak set`, `addmover 3`, `lua reload --all` sur 7 entités, valeur à la main gardée, `leakcheck` sans fuite, 0 erreur, 0 avertissement).

**À vérifier à la main**
- `LuaReload2D` : modifier `resources/scripts/demo/reloadmover.lua` (ex. `self:moveBy(dir * T.speed * 2 * dt, 0)`) et sauvegarder : les carrés gardent leur place et accélèrent, une ligne « mover reloaded » par entité ; `tweak window` : changer `speed`, presser `reverse`, lire `updates` ; console : `addmover 3` ; casser le fichier (`end` en trop) : WARNING avec la ligne, les carrés continuent.
- `LuaEntities2D` : `lua reload --all`, rien ne se désactive.
