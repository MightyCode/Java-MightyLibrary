# Plan — Lua : socle des scripts

**Statut : validé** (2026-12-13).

Premier objectif du gros point « Entités et scripts Lua » de `docs/current.md` : un état Lua par moteur, des fichiers `.lua` chargés comme des ressources, des fonctions Java enregistrées une à une et appelées dans les deux sens, **sans aucune entité encore**. Les objectifs suivants (script d'entité, API du moteur, rechargement à chaud) se posent dessus.

Décisions prises (détail dans « Décisions ») :

1. Lua 5.4 par LuaJava 4.2.0, une seule version, aucun secours LuaJ.
2. Implémentation dans le module `mightylib` ; contrat exporté sans un mot de Lua.
3. Un état Lua par moteur, tenu par un service toujours créé (repli sans script si le natif manque).
4. Nom d'un script = chemin sous `scripts/` sans extension, avec des barres, partout.
5. Garde-fou contre les boucles infinies toujours actif, budget d'instructions réglable.
6. Un script est une ressource (`ScriptData`) ; ses `require` écrits en dur sont ses dépendances.
7. Fonctions Java déclarées avec leur signature typée ; vérification des types et noms internés du côté Lua.
8. Petite scène de démo `LuaScripts2D` ; la page du manuel attend l'objectif d'acceptation.

## Pour démarrer

- Lire : `docs/current.md` (tout le point, pour voir ce que les objectifs suivants attendent du socle), `docs/architecture.md` sections « Plugins et registre », « Services », « Ressources CPU » (sources, chemins logiques, échec, placeholders, rechargement à chaud), « Valeurs réglables », « Commandes », « API publique » ; `docs/debug-tools.md` section Commandes ; `docs/decisions.md` (philosophie, dépendances légères).
- Documentation de LuaJava : <https://luajava.iroiro.party/> (pages Java API, C API, Thread Safety, JPMS, Performance). Ne pas recopier son code d'exemple (répertoire `example/` sous GPL 3).
- Branche de sujet depuis `dev` : `feature/lua-socle`.
- `docs/current.md` et `docs/later.md` ont des modifications non commitées sur `dev` (réécriture du point Lua) : les commiter en premier (`Docs: …`), sur `dev` si l'utilisateur le veut, sinon sur la branche.
- Compiler et tester avec les commandes de `CLAUDE.md`, vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe

- **Rien sur les scripts** dans le moteur. Le mot « script » désigne aujourd'hui les fichiers de commandes de `exec` (`utils/enginecommand/CommandScript`) : ne pas réutiliser ce nom de classe ni la catégorie.
- **Services** (`mightylib/.../services`, `registry/ServicesSection`, `main/EnginePlugin`) : `EngineServices.SOUND` est le modèle à suivre (clé typée, fabrique, `fallback`, repli pris sur une `LinkageError` d'un natif absent, `ServiceSet.override` pour `-Dmightylib.sound=silent`, `EngineConfig.SOUND_PROPERTY`). Phases `update`, `unload`, `terminate` ; les services sont créés après `Resources` et avant les scènes.
- **Ressources** (`resources/`) : `DataType` + `ResourceLoader` ; un loader qui a besoin d'un service en reçoit un fournisseur (`LibraryLoaders.mandatory(fournisseur des shaders, playerData)`). `ConfigDataLoader` est le modèle d'un type nommé par son chemin sous un dossier (`configs/` → `mightylib/display`). Étapes `THREAD_CONTEXT` (worker) et `MAIN_CONTEXT` (thread principal) ; dépendances `dependency:<Type>:<nom>` relues en chaîne ; échec attendu = `ResourceException` (WARNING, exception en mode strict) ; placeholder `error` par type (`createFallback`) ; rechargement par `createReloadCopy`/`swapContent`, échec = version précédente gardée ; `getVersion()` comparée par les utilisateurs.
- **Sources** (`resources/source`) : pile immuable (moteur < jeu < plugins < joueur), `readBytes`, chemins logiques normalisés (`..` refusé).
- **Registre** (`registry/EngineRegistry`, `Registrations`) : sections par sujet (`EntitiesSection` est le modèle le plus récent : collisions refusées en nommant les deux plugins, `replace`, gel). Le moteur enregistre le sien dans `EnginePlugin` (espace `mightylib`).
- **Valeurs réglables** (`tweaks`) : `Tweaks.group(nom)` pour les valeurs d'un objet vivant du moteur (`ArcadeWorld2D` : groupe du monde, `gravity`), écouteur `onChange`.
- **Compteurs** (`main/utils/EngineStats`) : compteurs par moteur, `toJson` (clés vérifiées par `EngineStatsTest`).
- **Journal** : catégories `Logger.CATEGORY_*` ; une ERROR non annoncée fait échouer un test du kit.
- **Tests** : `Allocations` existe dans les tests de la bibliothèque (`mightylib/src/test/java/.../Allocations.java`) et dans le kit ; `BareEngineExtension` lie un moteur non démarré aux tests sans GL ; `ResourcesTestBase` pour les tests de `Resources` ; `HeadlessEngineTest`, `HeadlessTestEngineTest` (kit) pour un moteur entier sans fenêtre.
- **Modules** (`mightylib/src/main/java/module-info.java`) : deux modules automatiques déjà requis (`jlayer`, `opensimplex`), notés dans `later.md` (« Modules automatiques »).
- **Natifs** : `game-parent/pom.xml` apporte ceux de LWJGL par classifier de plateforme ; `mightylib/pom.xml` et `mightylib-test/pom.xml` les déclarent en portée `test`.
- **LuaJava** (faits vérifiés le 2026-12-13, à revérifier par l'étape 1) :
  - 4.2.0 du 2026-12-06 sur Maven Central, MIT, dépôt actif ; artefacts `party.iroiro.luajava:luajava`, `:lua54` (Lua 5.4.9) et `:lua54-platform` avec le classifier `natives-desktop` (un seul jar pour Windows, Linux et macOS, x64 et ARM).
  - Modules automatiques `party.iroiro.luajava` et `party.iroiro.luajava.lua54` ; le jar des natifs va dans le module sans nom.
  - Un état neuf ne contient que le module `java` (accès à toute classe Java par réflexion) ; les bibliothèques de Lua s'ouvrent une à une (`openLibrary`).
  - `push(JFunction)` pousse une fermeture C dont l'objet Java est une valeur cachée : le script ne peut pas l'atteindre sans `debug`.
  - Coût : appel Java → Lua nu ≈ 85 ns ; chaque argument lu ou poussé est un appel JNI ; `toString` alloue une `String`.
  - Pas sûr entre threads : un état par thread convient, un état partagé demande une synchronisation.
  - Le chargement d'un tampon accepte aussi le code compilé (pas de mode « texte seulement » exposé).
  - Les natifs Linux demandent une glibc minimale (page `glibc` de sa documentation).
- **Boîte d'arrivée d'Historia** (`C:\Autres\Projet\historia-vision-stone\docs\manques-moteur.md`) : une ligne, « Levier et porte écrits en Lua ». Elle ne demande rien au socle ; son contenu est déjà réparti dans `docs/current.md` (script d'entité, API, combat, test d'acceptation) et `docs/later.md` (lumières déclarées par les scripts). La supprimer du fichier du jeu à la dernière étape.

## Décisions

### Langage et bibliothèque
- **Lua 5.4** (`lua54` de LuaJava), une seule version, celle que les scripts écrivent et que les tests lancent ; **aucun secours LuaJ** (autre niveau du langage). Pourquoi pas LuaJIT : il n'appelle pas les crochets de comptage dans le code compilé (pas de coupure fiable d'une boucle infinie), il n'a pas de version publiée, et le JIT gagne peu quand les appels JNI dominent ; Lua 5.4 est la version du projet C++ de référence, et ses entiers distincts des flottants correspondent aux types Java.
- **Dans `mightylib`**, comme Assimp et OpenAL ; `requires` non transitifs : aucun type de LuaJava dans une signature exportée.
- Natifs : `lua54-platform:natives-desktop` apporté par `game-parent` (portée `runtime`), en portée `test` pour `mightylib` et le kit.

### Contrat (package `io.github.mightycode.mightylib.scripting`, `EXPERIMENTAL`)
Noms proposés, à ajuster à l'écriture sans changer le modèle :
- `IScriptService extends IEngineService`, clé `EngineServices.SCRIPTING` (`mightylib:scripting`). `available()`, `language()` (« Lua 5.4 »), `eval`, accès aux noms internés, informations (`mémoire`, références vivantes). **Thread principal du moteur seulement** (vérifié), comme tout ce qui touche l'état.
- `ScriptRef` : poignée d'une valeur du script gardée vivante (table, fonction), rendue par `release()` ; `ScriptFunction` : poignée d'une fonction appelable. Les objectifs suivants y rangent la table d'une entité.
- **Appel Java → Lua** sans allocation : cadre d'appel réutilisé (un par profondeur d'imbrication), arguments poussés par type (`double`, `long`, `boolean`, `String`, nom interné, `ScriptRef`), retours multiples lus par type. Rend `false` après une erreur (déjà journalisée) ; ne lève jamais.
- **Appel Lua → Java** : `IScriptFunction.call(IScriptCall)` ; le cadre lit les arguments par indice et type, et rend plusieurs valeurs (`local x, y = …`) ; aucune table allouée par appel.
- **Types** (`EScriptType`) : `NUMBER` (double, un entier accepté), `INTEGER` (long ; un flottant à valeur entière accepté, `2.5` refusé ; lecture en `int` avec contrôle des bornes), `BOOLEAN` (strict, pas de vérité de Lua), `STRING` (texte libre, alloue une `String`), `SYMBOL` (nom interné : clip, son, signal ; passé en `int`, aucune allocation), chacun marquable facultatif (`nil` permis). Les poignées d'entité arrivent avec l'objectif « script d'entité ».
- **Signature déclarée** par fonction : nom, arguments nommés et typés, retours typés, description. Elle sert à la vérification des types, au message d'erreur, et plus tard à la documentation générée (`lua api`, objectif « API du moteur ») et aux définitions pour les éditeurs.
- **Message d'un type refusé** : nomme la fonction, l'argument, le type attendu et le type reçu, avec le fichier:ligne du script appelant.
- **Fonction Java qui refuse une valeur** (nom de son inconnu) : elle lève `ScriptException(message)` → erreur Lua au fichier:ligne de l'appelant. Toute autre exception = bug : `Logger.Error` avec la pile Java, et erreur Lua pour que le script s'arrête proprement.
- Service de repli `NoScriptService` (`available()` faux) : natif absent ou `-Dmightylib.scripting=off` (`EngineConfig.SCRIPTING_PROPERTY`). Une ligne INFO au démarrage ; un script demandé échoue comme une ressource (`ResourceException`), un appel donne une ERROR une fois.

### Registre (`registry.scripting()` → `ScriptingSection`)
- `module(nom)` puis `function(nom, signature, corps)` : une fonction s'écrit `nom_du_module.nom` dans les scripts. Le nom d'un module est global dans les scripts, donc unique : collision refusée en nommant les deux plugins, `replace` d'un module ou d'une fonction, gel avec le registre. Noms `[a-z][a-zA-Z0-9_]*`, noms réservés refusés (bibliothèques et fonctions de base de Lua).
- Seule cette partie du « point d'injection du jeu » de `current.md` entre dans le socle (sans elle, rien à appeler) ; méthodes d'entité, rappels et documentation générée restent à l'objectif « API du moteur ».
- Aucun enregistrement après le gel : une fonction qui agit sur la scène courante la trouve par le moteur (service du jeu, vue courante).

### État Lua et bac à sable
- **Un état par moteur**, créé par le service au démarrage, fermé dans `terminate` (après le déchargement des ressources, qui rendent leurs références).
- **But du bac à sable** : l'hygiène (portabilité, pas d'accès aux fichiers ni au système hors des sources, fautes attrapées tôt) et des mods faits seulement de scripts sans accès à Java. Un mod en jar a de toute façon tous les droits de Java. Ce n'est pas une défense contre un script hostile : mémoire non plafonnée, fonctions C longues (`string.rep`, motifs) hors du budget ; noté dans `later.md`.
- Visibles : fonctions de base sans danger (`assert`, `error`, `ipairs`, `pairs`, `next`, `select`, `tonumber`, `tostring`, `type`, `rawequal`, `rawget`, `rawset`, `rawlen`, `setmetatable`, `getmetatable`, `pcall`, `xpcall`, `print`), `math`, `string` (sans `dump`), `table`, `utf8`, `require` du moteur, modules enregistrés.
- Jamais visibles : `java`, `io`, `os`, `package`, `debug`, `load`, `loadstring`, `loadfile`, `dofile`, `collectgarbage`. `coroutine` n'est pas ouvert par le socle (décision de l'objectif « API du moteur », attentes).
- Le moteur garde pour lui `debug.traceback` et `debug.sethook` avant de retirer `debug`.
- **Code compilé refusé** : un fichier qui commence par l'octet ESC (0x1B) est refusé avant d'être donné à Lua.
- **Globales interdites** : chaque fichier est chargé avec un `_ENV` commun en lecture seule ; lire ou écrire une globale non déclarée = erreur fichier:ligne qui nomme la variable (`sped = 3`). Un script rend sa valeur (`return Lever`). Les tables des modules et des bibliothèques sont en lecture seule (mandataires : `sound.play = nil` = erreur) ; la métatable des chaînes est protégée.
- `print(...)` → `Logger.Info` de la catégorie des scripts.
- Prélude du bac à sable écrit en Lua dans la source du moteur (`assets/mightylib/scripting/`, hors de `scripts/` : pas atteignable par `require`).

### Erreurs
- Catégorie `Logger.CATEGORY_SCRIPTS` (`scripts`).
- Tout appel Java → Lua est protégé, avec la pile Lua : une erreur = une `Logger.Error` (`scripts/mechanisms/lever.lua:12: …` puis la pile Lua), l'appel rend `false`, **jamais une exception qui arrête le jeu**. Qui désactive un script fautif est l'affaire de l'appelant (composant d'entité, objectif suivant).
- Nom de fichier donné à Lua : `@scripts/<nom>.lua`, pour que tous les messages portent le chemin logique.

### Garde-fou contre les boucles infinies
- **Toujours actif**, debug comme release : budget d'**instructions** par appel venu de Java (identique sur toute machine, donc testable), crochet de comptage toutes les 100 000 instructions.
- Budget = valeur réglable du groupe `scripting` du service (`scripting.budget`, entier, défaut 100 000 000, soit de l'ordre d'une seconde ; `0` = coupé), prise à l'appel suivant.
- Dépassement : erreur `script ran too long (budget …)` au fichier:ligne en cours ; **un `pcall` du script ne peut pas l'avaler** (`pcall` et `xpcall` du bac à sable relancent l'erreur du budget).
- Compteur remis à zéro à l'entrée d'un appel de premier niveau seulement (un appel imbriqué Java → Lua → Java → Lua garde le budget de son appel de départ). S'applique aussi au chargement d'un fichier et à `lua eval`.

### Passage de la frontière
- Une fermeture par fonction enregistrée. **Enveloppe Lua générée depuis la signature** : elle vérifie les types et remplace chaque `SYMBOL` par son entier (table de noms internés remplie à la première rencontre) avant d'appeler la fonction Java, qui lit alors ses arguments sans contrôle. Pourquoi : vérifier du côté Lua évite un appel JNI par argument, l'erreur porte le fichier:ligne de l'appelant, et un nom répété à chaque tick n'alloue rien. Le banc de l'étape 3 confirme le gain ; à défaut, vérification du côté Java, même contrat.
- Appels Java → Lua par un tremplin écrit en Lua (remise à zéro du budget, protection, pile) : aucun appel JNI de plus.
- `EngineStats` : appels Java → Lua, appels Lua → Java et temps passé en Lua par tick.

### Scripts comme ressources
- `ScriptData` (loader obligatoire, package `resources/script`) : nom = chemin logique sous `scripts/` sans `.lua` ; lu sur un worker, compilé et exécuté sur le thread principal (`MAIN_CONTEXT`) ; sa valeur (ce que le fichier rend) est tenue par la donnée et rendue à son déchargement.
- `ScriptData.function(nom)` : poignée d'une fonction de la table rendue, **possédée par la donnée** (rendue au déchargement, refaite au rechargement) ; `null` si la fonction n'est pas définie (les objectifs suivants n'appellent un rappel que s'il existe).
- **`require("common/effect")`** : rend la valeur du script chargé. Les `require` à nom écrit en dur sont lus à l'avance sur le worker (petit lexer qui saute commentaires et chaînes, sans Lua) et déclarés comme dépendances, donc chargés avant et relus en chaîne. Nom avec un point, un `..`, une barre en tête ou `.lua` : refusé avec un message qui donne la bonne écriture. `require` d'un script non chargé (nom calculé) : erreur qui dit d'écrire le nom en dur ou de le mettre dans un batch. Cycle de `require` : échec des scripts du cycle, message qui le liste.
- Personne ne liste les scripts à la main : ils arrivent par leurs dépendances (à l'objectif suivant, une carte déclare les scripts de ses objets) ; un batch peut en nommer (`ScriptData`, noms ou regex).
- Échec (fichier absent, erreur de syntaxe, erreur à l'exécution du fichier, code compilé) : `ResourceException` avec fichier:ligne → WARNING (exception en mode strict) ; repli `error` = script qui rend une table vide.
- Rechargement (`reload`, `createReloadCopy`/`swapContent`) : le fichier est relu et réexécuté, sa valeur remplacée, sa version augmente, ses dépendants suivent ; fichier cassé = ancienne valeur gardée. Ce que deviennent les tables des entités, `onReload`, la surveillance et `lua reload` sont l'objectif « rechargement à chaud ».
- Une source plus haute (mod) remplace un script au même chemin, comme toute ressource.

### Commandes (`lua`, niveau `DEV`)
- `lua eval <code>` : le reste de la ligne ; essaie d'abord `return <code>` pour afficher la valeur d'une expression ; s'exécute dans un environnement de console où une globale écrite reste pour la session (`x = 3` puis `x + 1`), les lectures retombant sur l'environnement des scripts.
- `lua info` : langage, service disponible ou repli, mémoire de l'état, références vivantes, scripts chargés et en échec, modules et nombre de fonctions, budget.
- `lua gc` : ramassage complet, mémoire avant et après.

### Démo et manuel
- Scène `LuaScripts2D` et son test ; Javadoc du package écrite ; **pas de page du manuel** dans cet objectif (API `EXPERIMENTAL` qui bouge encore sur trois objectifs : pages prévues par le test d'acceptation `LuaPlatformer2D`).

## Étapes

Une étape = un commit. Aucune n'est fusionnable seule dans `dev` avant l'étape 6 (service sans commande ni compteur), mais chacune compile et passe les tests.

### 1. Dépendance et sonde
- `bom/pom.xml` : version `luajava.version` 4.2.0, artefacts `luajava`, `lua54`, `lua54-platform`. `mightylib/pom.xml` : `luajava` et `lua54` en compilation, natifs `natives-desktop` en `test`. `game-parent/pom.xml` : natifs en `runtime` (profil `all-natives` inchangé : un seul jar de bureau). `mightylib-test/pom.xml`, `demo/pom.xml`, `manual/examples/pom.xml` : ce qu'il faut pour que leurs tests trouvent le natif.
- `module-info.java` : `requires party.iroiro.luajava;` et `requires party.iroiro.luajava.lua54;` avec le commentaire des modules automatiques.
- `licence.md` : LuaJava (MIT) et Lua 5.4 (MIT, PUC-Rio) dans les dépendances et dans les natifs ; taille du jar des natifs, glibc minimale des natifs Linux.
- Test `LuaJavaProbeTest` (package du futur `scripting.internal`, gardé ensuite comme garde de la dépendance) : état ouvert et fermé ; `java` présent dans un état neuf puis retiré ; fonction Java appelée depuis Lua et l'inverse ; message d'erreur avec sa ligne ; pile par `debug.traceback` ; crochet de comptage appelé dans un `while true` ; erreur levée depuis une fonction Java vue par Lua ; deux états sur deux threads en même temps ; tampon qui commence par ESC accepté par LuaJava (d'où notre refus) ; aucune allocation Java pour un aller-retour de nombres (`Allocations`).
- Vérifier : `mvn -o -q test` (après un `mvn -q compile` en ligne pour télécharger), `package` (démo contre les jars), `python tools/scenario.py --modulepath "scene MenuScene" "?engines"` (natif trouvé quand le jeu est un module), `python tools/manual.py getting-started` (jeu tiers sur `game-parent`).
- **Un fait de « Contexte » démenti par la sonde = s'arrêter et demander** (question restante 1).

### 2. Contrat, service et bac à sable
- Package `scripting` (`package-info` `EXPERIMENTAL`, `exports`, ligne dans la liste des packages expérimentaux du module), `IScriptService`, `ScriptRef`, `ScriptFunction`, `ScriptException`, `EngineServices.SCRIPTING` ; package `scripting.internal` : service Lua, prélude ; `NoScriptService` ; enregistrement dans `EnginePlugin` avec repli ; `EngineConfig.SCRIPTING_PROPERTY` et `ServiceSet.override` ; `Logger.CATEGORY_SCRIPTS`.
- Prélude Lua dans `mightylib/src/main/resources/assets/mightylib/scripting/`.
- Comportement : état créé au démarrage, fermé dans `terminate` ; bac à sable, `_ENV`, globales interdites, tables en lecture seule, `print` ; `eval` ; appel protégé d'une fonction sans argument, erreur journalisée avec fichier:ligne et pile.
- Tests sans GL : `ScriptSandboxTest` (chaque nom interdit absent, `java` absent, `string.dump` absent, globale lue ou écrite refusée avec son nom et sa ligne, champ de table libre, module en lecture seule, métatable des chaînes protégée, code compilé refusé, `print` dans le journal), `ScriptErrorsTest` (erreur de syntaxe et d'exécution avec ligne et pile, appel qui rend `false`, le moteur continue, service utilisé hors du thread principal refusé), `ScriptingOptionTest` (`-Dmightylib.scripting=off`, repli, INFO), `HeadlessEngineTest` (service créé, fermé à l'arrêt), `ApiStatusTest`/`PublicJavadocTest`/`ModuleDescriptorTest` verts.

### 3. Fonctions Java ↔ Lua
- `registry/ScriptingSection` (+ `Registrations`), `EScriptType`, signature, `IScriptFunction`, `IScriptCall`, cadre d'appel Java → Lua, noms internés, enveloppes Lua générées, `ExtensibleClasses` inchangé (tout est `final` ou interface).
- Tests sans GL : `ScriptingSectionTest` et complément d'`EngineRegistryTest` (collision qui nomme les deux plugins, `replace`, gel, noms refusés et réservés), `ScriptFunctionsTest` (chaque type dans les deux sens ; type refusé : message avec fonction, argument, attendu, reçu, ligne du script ; `2.5` refusé pour un `INTEGER`, `3.0` accepté ; borne d'un `int` ; facultatif et `nil` ; retours multiples ; `SYMBOL` : même entier pour le même nom, nom retrouvé du côté Java ; `ScriptException` = erreur à la ligne de l'appelant ; autre exception = ERROR avec pile Java et script arrêté ; appel imbriqué Java → Lua → Java → Lua), `ScriptAllocationsTest` (aucune allocation par appel dans les deux sens avec nombres, booléens et noms internés, après chauffe).
- Banc (hors `mvn test`, `-Dmightylib.bench=true`, à la manière de `tools/bench.py`) : coût d'un appel dans chaque sens, enveloppe Lua contre vérification Java ; chiffres notés dans `architecture.md`.

### 4. Garde-fou
- Crochet, budget, groupe de valeurs réglables `scripting`, `pcall`/`xpcall` du bac à sable.
- Tests sans GL : `ScriptBudgetTest` (budget petit posé par le test : `while true do end` coupé avec fichier:ligne ; boucle sous `pcall` coupée quand même ; mille appels courts ne s'additionnent pas ; appel imbriqué qui garde le budget de son appel de départ ; budget changé par le réglable pris à l'appel suivant ; fichier qui boucle à son chargement = ressource en échec ; `lua eval` coupé), complément de `TweakGenComTest` ou test propre pour `scripting.budget`.

### 5. Ressource `ScriptData`
- `resources/script/ScriptData`, `ScriptDataLoader`, `ScriptRequires` (lexer des `require`), `LibraryLoaders.mandatory` (fournisseur du service), `require` du bac à sable, repli `error`, `createReloadCopy`/`swapContent`, `describeDetails` (dépendances, fonctions, état) pour la commande `resources`.
- Tests sans GL : `ScriptRequiresTest` (nom entre guillemets simples ou doubles, avec ou sans parenthèses, ignoré dans un commentaire court ou long et dans une chaîne, nom calculé ignoré, noms refusés), `ScriptDataTest` (nom par chemin, deux `lever.lua` de deux dossiers, valeur rendue, `function` absente = `null`, `require` et ordre de chargement, même valeur pour deux `require`, `require` d'un script non chargé, cycle listé, fichier absent ou cassé = repli et WARNING, exception en strict, source plus haute qui remplace, script dans un jar, déchargement qui rend ses références (compteur revenu), rechargement : valeur remplacée, dépendant réexécuté, fichier cassé = ancienne valeur), `ResourcesByPathTest` inchangé.

### 6. Compteurs, commandes et kit
- `EngineStats` (appels dans chaque sens, millisecondes en Lua par tick ; `EngineStatsTest`), `utils/enginecommand/internal/LuaGenCom` (syntaxe déclarée, descriptions, niveaux), `ListGeneralCommand`.
- Tests : `LuaGenComTest` (expression affichée, instruction, globale de console gardée, erreur avec sa ligne dans le message, `info` : clés et valeurs, `gc`, refusée sous `DEV`, repli : message clair), kit `ScriptingKitTest` (deux `TestEngine` : une valeur posée par `lua eval` dans l'un absente de l'autre, chacun appelé sur son thread ; moteur fermé = état fermé ; erreur de script non annoncée = test en échec, annoncée = accepté), `KitApiTest` inchangé.

### 7. Démo `LuaScripts2D`
- Voir « Démo ».

### 8. Documents
- Voir « Documents à mettre à jour à la fin ». Relever `tools/coverage_floor.json` dans le commit qui a ajouté les tests si la couverture monte.

## Démo

Scène `LuaScripts2D` (`demo/.../scenes`, inscrite dans `DemoScenes` avec sa description ; `DemoCamera.free(this)` au début du `launch` ; textes fixes sur `screenCamera2D()`) :
- un script `scripts/demo/orbits.lua` de la source de la démo rend une table avec `position(i, t)` → `x, y` (retours multiples), appelée à chaque tick pour quelques sprites, et appelle `demo.bounce(i)` (fonction enregistrée par `DemoPlugin`, qui compte dans un service de la démo que la scène affiche) avec un `require` d'un second script ;
- une touche lance un script fautif (erreur affichée à l'écran et dans le journal, la scène continue), une autre une boucle sans fin (coupée par le budget) ;
- texte d'état : appels et millisecondes en Lua (`EngineStats`), mémoire de l'état.
- Test sans GL `LuaScripts2DTest` (positions rendues par le script, compteur de la fonction Java, script fautif sans arrêt de la scène, aucune allocation par tick) ; test de fumée par `DemoScenes` ; les deux touches d'erreur vont dans `SmokeCases` seulement si le test de fumée les presse.
- Vérification en jeu (prévenir l'utilisateur) : `python tools/scenario.py "scene LuaScripts2D" wait-loaded "?lua info" "?lua eval 1 + 1" "input key hold D" "?camera" "leakcheck LuaScripts2D"`.

## Documents à mettre à jour à la fin

- `docs/architecture.md` : nouvelle section « Scripts (`scripting`, `EXPERIMENTAL`) » au présent (contrat, service et repli, état par moteur, bac à sable et son but, globales interdites, erreurs, budget, frontière et coûts mesurés, `ScriptData` et `require`, commandes, tests) ; lignes « Structure », « Services » (clé `SCRIPTING`), « Plugins et registre » (section `scripting()`), « Ressources CPU » (loader obligatoire, source du moteur : prélude).
- `docs/debug-tools.md` : commande `lua`, option `-Dmightylib.scripting=off`, valeur réglable `scripting.budget`.
- `docs/decisions.md` : Lua 5.4 plutôt que LuaJIT ; implémentation dans le cœur ; un état par moteur ; scripts nommés par leur chemin ; but du bac à sable ; vérification des types du côté Lua.
- `docs/later.md` : ligne « Modules automatiques » (deux de plus) ; limites notées (mémoire de l'état non plafonnée, fonctions C hors du budget, mods en scripts seuls non hostiles seulement) ; définitions pour les éditeurs (LuaLS) générées depuis les signatures, avec la documentation de l'API ; module à part `mightylib-lua` si un jour un jeu veut le moteur sans Lua ; glibc minimale des natifs Linux (section distribution).
- `docs/current.md` : supprimer l'objectif « Lua : socle des scripts » ; dans « API du moteur », réduire le point d'injection à ce qui reste (méthodes d'entité, rappels, documentation générée) ; retirer toute mention de LuaJIT et de LuaJ ; marquer (U) l'objectif suivant ; noter que `coroutine` n'est pas ouvert.
- `licence.md` : fait à l'étape 1, à relire.
- `CLAUDE.md` : tests couverts (liste de « Tests automatisés »), dépendances de la première ligne (LuaJava, Lua 5.4), catégorie `scripts`.
- Historia : supprimer la ligne « Levier et porte écrits en Lua » de son `docs/manques-moteur.md` ; note dans son `docs/current.md` ou `docs/later.md` (section Lua), marquée « (moteur, branche `feature/lua-socle`) » : scripts en Lua 5.4 sous `scripts/`, nommés par leur chemin, globales interdites, natifs apportés par `game-parent`, `python tools/install.py` à relancer après la fusion.
- Supprimer ce plan (par `/pr-ml`, pas par la discussion d'implémentation).

## Hors périmètre

- Script d'entité, `self`, `props`, `saved`, rappels, script désactivé : objectif « Lua : script d'entité » (`current.md`).
- Modules du moteur (`sound`, `camera`, `input`, `time`, `log`…), méthodes d'entité et rappels du jeu, `lua api`, coroutines et attentes : objectif « Lua : API du moteur ».
- Surveillance des fichiers, `lua reload`, `onReload`, `tweaks.declare` en Lua, commandes écrites en Lua : objectif « Lua : rechargement à chaud ».
- Page du manuel : test d'acceptation `LuaPlatformer2D`.
- Plafond de mémoire, défense contre un script hostile, module Maven à part, définitions LuaLS : `later.md`.

## Questions restantes

1. Si la sonde de l'étape 1 dément un fait dont le plan dépend (natif introuvable en module, crochet non appelé, allocation à chaque appel, erreur Java non transmise) : présenter le fait et les issues avant d'aller plus loin.

## Modèles recommandés

- Discussion A, étapes 1 à 5 (sonde d'une bibliothèque native, contrat durable, bac à sable, frontière sans allocation, budget, dépendances des ressources) : **Fable 5.2, effort `high`** — conception d'une API que les jeux écriront par centaines de liaisons, logique délicate.
- Discussion A, étapes 6 à 8 (compteurs, commandes, démo, documents) : **Sonnet 5.5, effort `medium`** — application de modèles existants du moteur, rédaction.
- Discussion B (`/pr-ml`) : **Fable 5.2, effort `high`** — gros diff à relire au regard du plan, bac à sable et threads à vérifier.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/lua-socle-des-scripts.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/lua-socle`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `LuaScripts2D` : sprites déplacés par le script, touche du script fautif, touche de la boucle sans fin, `lua eval` et `lua info` dans la console du jeu ; démo lancée avec `--modulepath` ; jeu de la leçon). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/lua-socle`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan

Branche `feature/lua-socle`, huit étapes, un commit par étape (`df56474d`, `b3311fac`, `6ad0d474`, `c2212c40`, `a7e8ef71`, `b66c8257`, `6ada8a7d`, puis les documents).

### Fait
- Étape 1 : LuaJava 4.2.0 (Lua 5.4.9) dans les poms, `module-info`, `licence.md`, sonde `LuaJavaProbeTest`.
- Étape 2 : contrat `scripting` (`IScriptService`, `IScriptRef`, `IScriptFunction`, `ScriptException`, `NoScriptService`), `LuaScriptService` et son prélude (bac à sable, globales interdites, erreurs avec pile), option `-Dmightylib.scripting=off`.
- Étape 3 : `registry.scripting()`, `ScriptSignature`, `EScriptType`, appels typés dans les deux sens sans allocation, noms internés, banc `ScriptCallBenchTest`.
- Étape 4 : budget d'instructions `scripting.budget`.
- Étape 5 : `ScriptData`, `ScriptDataLoader`, `ScriptRequires`, `require`, repli, rechargement.
- Étape 6 : compteurs de `EngineStats`, commande `lua`, `ScriptingKitTest`.
- Étape 7 : scène `LuaScripts2D`, scripts `scripts/demo/`, `demo.bounce`, `LuaScripts2DTest`.
- Étape 8 : `architecture.md` (section « Scripts »), `debug-tools.md`, `decisions.md`, `later.md`, `current.md`, `CLAUDE.md`, documents d'Historia.

### Écarts au plan, et leur raison
- **Noms du contrat** : « Host » pour Lua → Java (`IHostFunction`, `IHostCall`, `HostFunction`, `HostModule`), « Script » pour Java → Lua (`IScriptRef`, `IScriptFunction`, `IScriptCall`) ; les poignées sont des interfaces. Le plan nommait `IScriptFunction`/`IScriptCall` pour le sens Lua → Java et des classes `ScriptRef`/`ScriptFunction` : deux sens sous le même mot se confondaient, et un service remplaçable ne rend pas des classes du moteur.
- **Pas de tremplin écrit en Lua pour les appels Java → Lua** : `lua_pcall` avec un gestionnaire de message posé une fois sur la pile fait la protection et la pile de l'erreur sans appel de plus ; le budget est remis à zéro du côté Java.
- **Types vérifiés du côté Java** (repli prévu par le plan, décidé par le banc) : la vérification en Lua coûtait 45 ns de plus pour deux nombres. Seule la conversion des `SYMBOL` reste en Lua, dans une enveloppe générée pour les seules fonctions qui en prennent.
- **Crochet du budget** : `lua_sethook` n'est pas dans l'API de LuaJava ; le prélude garde `debug.sethook` et y pose une fonction Java. Un script qui a épuisé le budget dans un appel imbriqué est aussi arrêté au retour de la fonction Java qui l'a lancé (sinon il continuait jusqu'à son prochain comptage).
- **État neuf ouvert avec la bibliothèque de base**, puis vidé par le prélude (le plan partait d'un état vide) : le prélude a besoin de `load`, `debug.traceback`, `debug.sethook` et `collectgarbage` pour lui.
- **Dépendances de plus** : jnigen-loader et jnigen-commons (Apache 2.0) et JSpecify, apportées par LuaJava (`licence.md`). Lancé en module Java, le jeu garde les jars des natifs sur le classpath (décision prise pendant l'étape 1, `scenario.py --modulepath` adapté).
- **Noms refusés** : les mots de Lua sont refusés pour les fonctions comme pour les modules ; les noms des globales et des bibliothèques ne le sont que pour les modules (`sound.type` est permis).
- **Nouveau contexte de chargement `THREAD_THEN_MAIN_CONTEXT`** (`DataType`, `ResourceScheduler`) : le plan demandait la lecture sur un worker et `MAIN_CONTEXT`, or `MAIN_CONTEXT` lit aussi le fichier sur le thread principal.
- **Échec d'un script sur une ligne** : le WARNING de la ressource porte `fichier:ligne: raison` ; la pile Lua part au niveau DEBUG de `scripts` (une `ResourceException` tient sur une ligne).
- **Cycle de `require`** : le premier script du cycle échoue par le message générique des ressources (« dependency cycle (ScriptData a -> ScriptData b -> … ) »), les autres par celui de `ScriptData` (« cycle of require (b -> c -> a -> b) ») ; tous échouent et listent le cycle.
- **`lua eval` : nouveau type d'argument `Arguments.code`** (`CommandContext.line()`, `CommandLine.WordStart`), hors du plan : le découpage des commandes retire les guillemets doubles, `lua eval print("a b")` serait devenu `print(a b)`. Reste : un guillemet double isolé est refusé (`later.md`).
- **`lua info`** compte les scripts (connus, chargés, en échec avec leurs noms) sans lister les scripts chargés : la liste est celle de `resources ScriptData`.
- **`NoScriptService.reason()`** ajouté pour le message de la commande.
- **Erreur à l'écran dans la démo** : `invoke()` ne rend pas le message ; `LuaOrbits` l'écoute dans le journal du moteur (`engine.log()`). Noté dans `later.md`.
- **`manques-moteur.md` d'Historia** : la ligne supprimée était encore citée par `current.md` (test d'acceptation) ; son détail est rangé dans cet objectif avant la suppression.

### Mesures à connaître
- Frontière (`ScriptCallBenchTest`, machine de développement) : Java → Lua 34 ns sans argument, 74 à 85 ns avec 3 arguments et 2 résultats ; Lua → Java 147 ns sans argument, 190 ns avec 2 nombres et un résultat, 255 ns avec un nom.
- **Le comptage du budget double le coût du code Lua qui n'appelle rien** (10,8 ns par tour de boucle contre 5,4 ns) ; le plan l'a voulu toujours actif, `scripting.budget = 0` le coupe.
- **Le chronométrage de `EngineStats` ajoute 50 ns à un appel parti de Java** (83 ns contre 33 ns). Négligeable pour Historia ; options notées dans `later.md`.

### Vérifié, et comment
- `mvn -o -q test` sur tout le réacteur après chaque étape, vert (dernier passage après l'étape 7) ; `mvn -o -q package` (démo et kit contre les jars) vert après l'étape 7.
- `python tools/manual.py build` : Javadoc (doclint) et site des deux langues sans avertissement ; `python -m unittest discover -s tools/tests` : 151 tests verts.
- `python tools/coverage.py` : 88,98 % des lignes en local (`scripting` 95 %, `scripting/internal` 95 %, `resources/script` 96 %) ; plancher relevé de 87 à 88 dans `tools/coverage_floor.json`. **À confirmer par la CI** (sa valeur fait foi : si elle est sous 88, remettre 87).
- En jeu (`tools/scenario.py`, démo sur le classpath) : `scene LuaScripts2D`, `lua info` (3 scripts chargés dont `demo/shapes` arrivé par `require`, module `demo`), `lua eval` (guillemets gardés, globale de console gardée), `lua gc`, `stats` (6 appels Java → Lua par tick, 0,007 ms en Lua par tick), touche F (une ERROR `scripts/demo/faulty.lua:7`, la scène continue, erreur affichée), caméra (`input key hold D`, `input scroll 3`), `leakcheck LuaScripts2D` sans fuite ; une capture relue (carrés, aide, état).
- Banc `ScriptCallBenchTest` relancé à l'étape 6 (chiffres ci-dessus).

### Non vérifié
- Touche L de la démo en jeu (boucle sans fin coupée après environ une seconde avec le budget par défaut) : couverte par `LuaScripts2DTest` avec un petit budget, pas regardée à l'écran.
- `scenario.py --modulepath` et `python tools/manual.py getting-started` : passés à l'étape 1, pas relancés depuis (les étapes suivantes n'ont pas touché aux poms ni au lancement).
- `python tools/analyse.py` (Error Prone, SpotBugs) et l'export des inspections d'IntelliJ : non lancés ; le diff a été relu avec la liste du point 14 de `bonnes-pratiques.md`.
- Linux et macOS : natifs de Lua jamais lancés hors de Windows sur cette branche (la CI Linux le dira).
- Documents d'Historia (`docs/manques-moteur.md` vidé, note dans `docs/later.md`) : modifiés, **non commités** dans son dépôt (il a d'autres changements en cours).

### À vérifier à la main
- `python tools/scenario.py --keep-open "scene LuaScripts2D"` (ou le menu de la démo) : six carrés tournent sur des ellipses, le compteur « Turns counted by demo.bounce » monte, F affiche l'erreur du script fautif sans arrêter les carrés, L gèle environ une seconde puis affiche « script ran too long », les carrés repartent.
- Dans la console (touche à gauche de 1) : `lua eval 1 + 1`, `lua eval x = "a b"` puis `lua eval x`, `lua info`, `lua gc`.
- Modifier `resources/scripts/demo/shapes.lua` (un rayon), puis `reload ScriptData demo/shapes` : `demo/orbits` est relancé et les carrés changent d'orbite sans quitter la scène ; y écrire une faute de syntaxe puis recharger : WARNING avec la ligne, les carrés gardent leur orbite.
