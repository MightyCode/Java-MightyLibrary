# Hasard à graine

**Statut : validé** (décisions 1 à 13 ; les choix de détail des étapes sont proposés par le plan).

## Pour démarrer
- Lire : `docs/current.md` (objectif « Hasard à graine »), `docs/architecture/api-publique.md`, points 7, 14 et 16 de `docs/bonnes-pratiques.md`, puis, à leur étape, `docs/architecture/particules-2d.md`, `camera-2d.md`, `son.md`, `scripts.md`, `kit-de-test.md`, `commandes.md` et la section « Commandes » de `docs/debug-tools.md`.
- Branche : `feature/seeded-random`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
- **Tirages sans graine** : `new Random()` dans `sounds/SoundService` (constructeur public ; le constructeur des tests reçoit un `Random`), `graphics/particles/Particles2D` (champ, `setRandom`), `graphics/utils/Shaking2D`, `scenes/camera/cameraComponents/FollowCamera2DComponent` et `ShakeCamera2DComponent` (constructeurs sans `Random`), `algorithms/wavefunctioncollapse/WaveFunctionCollapseGrid` (rien d'injectable) ; trois `Math.random()` dans `physics/tweenings/Tweening.initRandomTweening()` (appelé seulement par `FloatTweeningTest`).
- **Créations internes** : `EntityWorld.particles()` (`new Particles2D(name)`) et `EngineScriptModules` (`new ShakeCamera2DComponent(camera)`, module `camera`).
- **Lua** : `prelude.lua` expose `math` en lecture seule, `math.random` et `math.randomseed` compris ; Lua 5.4 graine son générateur au hasard à l'ouverture de l'état : un script qui tire n'est pas rejouable.
- **`java.util.Random` est déjà le type de l'API** : `IEmissionShape.emit(Random, …)`, `FloatRange.pick(Random)`, `Shaking2D`, caméras.
- **Défaut de `java.util.Random`** : des graines proches donnent presque le même premier tirage (graines 0 à 5 : premier `nextFloat()` entre 0,7305 et 0,7311).
- **Temps** : `EntityWorld.update()` avance du delta de son horloge, qui varie en jeu réel ; le kit de test avance d'un tick fixe.
- **`Duel2D`** (`demo/…/scenes/duel/DuelLevel`) ne tire rien au hasard : ses explosions sont sur un cercle.
- Tests existants : `Particles2DTest`, `ParticleGridTest`, `Shaking2DTest`, `ShakeCamera2DComponentTest`, `FollowCamera2DComponentTest`, `SoundVariantsTest`, `FloatTweeningTest`, `WaveFunctionCollapseGridTest`, `ScriptSandboxTest`, `ScriptAllocationsTest`, `DuelLevelTest`, `Duel2DTest`.
- Modèles ailleurs : Minecraft (suites nommées par identifiant, dérivées de la graine du monde et du nom, sauvegardées), Godot (`seed` et `state` distincts), Unity (état sauvegardable).

## Décisions
1. **`SeededRandom` hérite de `java.util.Random`** : entre partout sans migration. Algorithme SplitMix64, écrit chez nous et figé : graines proches décorrélées, mêmes tirages quelle que soit la version de Java. Ajoute `range(min, max)`, `chance(p)`, `pick(liste)`, `seed()`, `state()`/`setState(long)`.
2. **`engine.random()` rend les flux (`RandomStreams`)** : `game()`, `effects()`, `sounds()` et `stream(Identifier)`. La graine d'un flux = mélange de la graine maîtresse et du texte de son identifiant : ajouter un flux n'en décale aucun autre.
3. **`RandomStreams.setSeed(long)` remet tous les flux à leur début**, en gardant les mêmes objets ; un flux créé plus tard dérive de la graine courante. Un flux seul se regraine par son `setSeed`.
4. **Origine de la graine** : tirée au démarrage et écrite au journal (INFO) ; `EngineConfig.setRandomSeed(long)` la fixe ; commande `random` (`DEV`) la lit et la change.
5. **Kit de test** : graine fixe, sauf si la configuration du test en donne une ; remise avant chaque test (le moteur des tests de scène est partagé).
6. **Lua** : `math.random` tire dans `game()`, même syntaxe ; `math.randomseed` lève une erreur qui dit quoi faire. Petit module `random` pour les autres flux, pour qu'un script visuel ne décale pas le jeu.

7. **Garantie de « rejouable »** : même graine et mêmes appels = mêmes tirages, sur toute machine et toute version de Java. Une partie entière est identique si, en plus, ses ticks ont la même durée et ses entrées arrivent aux mêmes ticks : vrai dans le kit, pas dans une partie réelle, dont le delta varie. L'enregistrement d'une partie réelle reste hors du point.
8. **Particules et tremblements tirent dans `effects()`** du moteur courant à leur création, un flux partagé ; `setRandom` et les constructeurs à `Random` restent. Sans moteur (test, outil) : un `SeededRandom` à graine tirée au hasard. Le son tire dans `sounds()`.
9. **`Tweening.initRandomTweening(Random)` et `WaveFunctionCollapseGrid(…, Random)` exigent leur générateur** : le moteur ne peut pas savoir si ce tirage compte pour le jeu. Les formes sans argument disparaissent.
10. **Threads** : un flux ne se lit que sur le thread principal (un tirage depuis un worker rendrait l'ordre imprévisible). `SeededRandom.fork()` rend un générateur indépendant à donner à une tâche.
11. **Propriété système `-Dmightylib.random.seed=<n>`**, prioritaire sur `EngineConfig`, pour rejouer un bug sans recompiler.
12. **Démo : `Duel2D`** : hauteur de départ des tanks tirée à chaque manche (`game()`), la même pour les deux : ils restent face à face, la manche est équitable et `DuelLevelTest` (hauteurs égales, tirs qui touchent sans bouger) garde son sens. Place des explosions tirée dans `effects()`. Pas de nouvelle scène. Les `new Random(graine)` des autres scènes restent : ils fixent leurs images de référence.
13. **Manuel** : guide `random.md`, et la leçon (`CoinScene`) passe à `engine().random().game()`.

## Étapes
Un commit par étape. Les étapes 1 à 3 peuvent être fusionnées seules ; 4, 5 et 6 dépendent de 2.

### 1. `SeededRandom`
- Nouveau package `io.github.mightycode.mightylib.random` (`package-info.java` en `EXPERIMENTAL`, `exports` dans `mightylib/src/main/java/module-info.java`). `public final class SeededRandom extends java.util.Random`, constructeur `(long seed)`.
- État = un seul `long` (SplitMix64 : pas constant ajouté, sortie mélangée). Écrire l'algorithme depuis sa description, sans recopier de code.
- **Piège** : le constructeur de `Random` appelle `setSeed` avant l'initialisation des champs de la sous-classe : ne donner aucune valeur initiale aux champs.
- Redéfinir toutes les méthodes scalaires de Java 11 (`next`, `nextInt()`, `nextInt(int)`, `nextLong`, `nextBoolean`, `nextFloat`, `nextDouble`, `nextGaussian`, `nextBytes`) : le résultat ne dépend plus du JDK, et `nextGaussian` ne garde pas de seconde valeur cachée hors de `state()`. `nextInt(int)` et `range` sans biais (rejet). Ni atomique ni synchronisé : la Javadoc dit « un seul thread », contrairement à `java.util.Random`.
- Ajouts : `range(int min, int max)` et `range(long, long)` (bornes comprises), `range(float min, float max)`, `chance(float p)`, `pick(List<T>)` (liste vide refusée), `seed()` (celle du dernier `setSeed`), `state()`/`setState(long)` (sauvegarde ; ne change pas `seed()`), `fork()` (générateur indépendant, consomme un tirage).
- La garantie de stabilité couvre ces méthodes, pas `ints()` ni les méthodes ajoutées par Java 17 (`nextInt(a, b)`). La sérialisation Java n'est pas prise en charge (`NotSerializableException`) : sauvegarder `state()`.
- Tests `SeededRandomTest` : valeurs exactes figées pour deux graines ; graines 0 à 5 sans premier tirage voisin ; bornes atteintes et jamais dépassées, intervalle vide refusé, intervalles extrêmes de `long` ; état rendu = suite identique, `nextGaussian` compris ; `fork` ; `Collections.shuffle` rejoué ; aucune allocation (`Allocations`).

### 2. Flux, moteur, configuration et kit
- `random/RandomStreams` (`final`) : `game()`, `effects()`, `sounds()`, `stream(Identifier)` (créé au premier appel, puis toujours le même objet), `seed()`, `setSeed(long)`, liste des flux pour la commande. Identifiants `mightylib:game`, `mightylib:effects`, `mightylib:sounds`.
- Graine d'un flux : hachage 64 bits stable écrit chez nous (FNV-1a sur l'UTF-8 de l'identifiant complet) combiné à la graine maîtresse, puis mélangé. Jamais `hashCode()`.
- `Engine.random()`, créé avant l'enregistrement des plugins et les services, avec ou sans fenêtre ; un par moteur, partagé par ses fenêtres.
- `EngineConfig.setRandomSeed(long)`, absente par défaut ; `RANDOM_SEED_PROPERTY = "mightylib.random.seed"` prioritaire, valeur illisible = `Warn` et ignorée. Graine tirée au démarrage : entier positif de 31 bits, facile à recopier. Journal INFO (`CATEGORY_ENGINE`) : graine et origine, aussi en release.
- Repli sans moteur : classe interne `random/internal` qui rend `effects()` de `Engine.currentOrNull()`, sinon un `SeededRandom` à graine tirée.
- Kit : `TestEngine.RANDOM_SEED`, posée avant `start` si la configuration n'en a pas ; `TestEngine.resetRandom()` et `SceneRunner.resetRandom()` remettent la graine de départ ; `MightySceneExtension.beforeEach` l'appelle avec `resetGameTime()`.
- Tests : `RandomStreamsTest` (valeurs figées par nom, flux indépendants de l'ordre de création et des tirages des autres, `setSeed` garde les objets, flux créé après `setSeed`), configuration et propriété, kit (deux moteurs = mêmes tirages, test de scène qui suit un test ayant tiré).

### 3. Utilisateurs du moteur
- `Particles2D`, `Shaking2D`, `ShakeCamera2DComponent`, `FollowCamera2DComponent` : `new Random()` remplacé par le repli de l'étape 2, pris à la création. `EntityWorld.particles()` et le module `camera` en profitent sans changement. Javadoc : dire le flux utilisé.
- `SoundService` : `EnginePlugin` lui donne `engine.random().sounds()` (sortie OpenAL et sortie muette).
- `Tweening.initRandomTweening(Random)` et `WaveFunctionCollapseGrid(rule, map, size, Random)` : anciennes formes supprimées, appels adaptés (`FloatTweeningTest`, `WaveFunctionCollapseGridTest`, démo `WaveFunctionCollapse2D` avec `game()`).
- Démo `CommandsZone` : `new Random()` remplacé par un flux du moteur. Les `new Random(graine)` de la démo ne changent pas (images de référence).
- Tests : dans un moteur, deux jeux de particules rejoués après `setSeed` ; particules et sons tirés sans changer la suite de `game()` ; grille rejouée à graine égale. Vérifier par Grep qu'il ne reste ni `new Random()` ni `Math.random()` dans `mightylib/src/main`.

### 4. Commande `random`
- `utils/enginecommand/internal/RandomGenCom`, enregistrée dans `ListGeneralCommand`, identifiant `mightylib:random`, niveau `DEV` : `random` (graine maîtresse, flux avec graine et état), `random seed <n>` (remet tous les flux). Graines et états 64 bits en **chaînes** dans les `data` (un nombre JSON perd des chiffres au-delà de 2^53 dans la page web).
- Modèle : `TimeGenCom` et son test. Régénérer la référence des commandes du manuel si elle est versionnée.

### 5. Lua
- `prelude.lua` : `math.random` et `math.randomseed` remplacés dans la vraie table `math` avant son passage en lecture seule. `math.random()`, `(m)`, `(m, n)` et `(0)` gardent les règles de Lua 5.4 (types entier/flottant, messages d'erreur d'intervalle vide compris). `math.randomseed` : erreur « the seed belongs to the game: Engine.random().setSeed, or the command random seed ».
- Tirages par deux fonctions d'hôte (flottant, entier entre deux bornes), pour rendre un vrai entier Lua. `LuaScriptService` reçoit son `SeededRandom` à la création : `game()` du moteur, ou celui du test.
- Module `random` (`EngineScriptModules`, par la colle `ModuleGlue` si la signature ne permet pas de rendre entier ou flottant) : `random.effects([m [, n]])` et `random.stream(nom, [m [, n]])`, mêmes règles que `math.random`. **Limite de taille** : si ce module demande de changer le modèle des signatures, s'arrêter et demander.
- Tests : `ScriptRandomModuleTest`, `ScriptSandboxTest` (`randomseed` refusé, `math` toujours en lecture seule), `ScriptAllocationsTest` (aucune allocation).

### 6. Démo, leçon et manuel
- `DuelLevel` reçoit deux `Random` (jeu, effets) ; `Duel2D` lui passe ceux du moteur. Hauteur commune tirée dans `countDown()`, dans les bornes du terrain ; avant la première manche, les tanks restent au milieu. `explode` tire ses places autour du tank, délais inchangés.
- `DuelLevelTest` : même graine et mêmes entrées = mêmes positions, vies et score sur deux manches ; une autre graine change la hauteur ; tirer dans `effects()` ne change pas la manche. Adapter les durées des tests qui vont jusqu'au bord. Le test de bout en bout par la scène reste à l'objectif « Test d'acceptation ».
- Leçon : `CoinScene` tire dans `game()` du moteur ; relire la page qui inclut cette région, `CoinSceneTest`, puis `python tools/manual.py getting-started`.
- `manual/examples` : un exemple testé (butin tiré dans un flux du jeu, graine d'une partie, état sauvegardé). Guide `manual/en/guides/random.md` (et navigation) : flux, graine, sauvegarde, tests, threads, Lua, ce qui est garanti. Mentions corrigées dans `follow-camera.md`, `particles.md`, `sounds.md`, `entity-scripts.md`.

### 7. Documents et vérification finale
- Documents ci-dessous, suite complète, `manual.py build`, puis en jeu : `python tools/scenario.py "scene Duel2D" wait-loaded "random" "random seed 42" "random"`.

## Documents à mettre à jour à la fin
- `docs/architecture/hasard.md` (nouveau) et sa ligne dans `index.md` ; `particules-2d.md`, `camera-2d.md`, `son.md`, `scripts.md`, `kit-de-test.md`, `commandes.md`, `demo.md`.
- `docs/debug-tools.md` : commande `random`, propriété `mightylib.random.seed`.
- `docs/decisions.md`, « Général » : flux nommés, sous-classe de `Random`, algorithme figé, `Random` obligatoire quand le moteur ne connaît pas l'usage.
- `docs/limites.md` : retirer la ligne « Hasard » des particules ; ajouter à « Temps » le rejeu d'une vraie partie (delta variable ; cible : ticks fixes et entrées enregistrées), à « Son » la dernière variante jouée, non oubliée par `setSeed`.
- `docs/tests.md` (nouveaux tests), `tools/coverage_floor.json` si la couverture monte.
- `docs/current.md` : retirer l'objectif « Hasard à graine », garder « Test d'acceptation ».
- Dualz, `docs/notes-moteur.md`, nouvelle section « Hasard », marquée « (moteur, branche `feature/seeded-random`) » : `engine.random().game()` à la place de son `Random` injecté dans les règles (le constructeur ne change pas), `effects()` pour les débris, `setSeed` au début d'une manche, moteur à réinstaller par le jeu. Rien pour Historia. Les deux `manques-moteur.md` sont vides : rien à y retirer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Enregistrer et rejouer une vraie partie : `limites.md`, « Temps ».
- Ordre `sequence` ou `shuffle` des variantes de son : déjà dans `limites.md`, « Son ».
- Bruit et génération de terrain (`TerrainGeneration` ne tire rien au hasard).
- Sécurité : ces tirages sont prévisibles ; le jeton du serveur de debug garde `SecureRandom`.

## Questions restantes
Aucune.

## Modèles recommandés
- **Étapes 1, 2 et 5** : Opus 5.6, effort `high` (algorithme figé, API durable, pont Lua).
- **Étapes 3, 4, 6 et 7** : Sonnet 5.6, effort `medium` (branchements, commande sur modèle existant, démo, docs).
- **Discussion B** : Opus 5.6, effort `high` (API publique et garantie de stabilité à relire).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/hasard-a-graine.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/seeded-random`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Duel2D` : hauteur de départ différente à chaque manche, explosions dispersées, même suite de hauteurs après `random seed 42`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/seeded-random`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2026-12-25)
**Fait** : étapes 1 à 7, un commit par étape (deux pour l'étape 6 : démo, manuel), plus un commit pour l'exclusion SpotBugs de `TestEngine.randomSeed` (même raison que ses autres champs : un seul thread).

**Écarts au plan**
- `resetRandom` du kit s'appelle après la scène vide, pas avec `resetGameTime` : la scène quittée peut encore tirer jusqu'à son remplacement.
- `SoundService` prend `sounds()` du moteur courant dans son constructeur public (par `EngineRandom.Sounds()`), sans nouveau constructeur : vaut aussi pour un jeu qui remplace le service.
- Module Lua `random` dans sa propre classe `random/internal/ScriptRandom`, pas dans `EngineScriptModules` (qui le déclare).
- Le test d'allocation de `math.random` et du module est dans `ScriptRandomModuleTest`, pas dans `ScriptAllocationsTest`.
- Constructeur `RandomStreams(long)` public : utilisable sans moteur (test, outil).

**Vérifié**
- Suite complète (`mvn -o -q test`, tests GL compris) sur `465c90c2` : 5 619 tests, 0 échec, 24 ignorés. Le seul commit de code suivant ne touche que `tools/spotbugs-exclude.xml`.
- `manual.py getting-started`, `manual.py build` (aucun avertissement) et `python -m unittest discover -s tools/tests` (223 tests) sur `329f6166` ; rien n'a changé depuis dans `manual/`, la Javadoc ni `tools/manual.py`.
- `analyse.py` : aucune alerte restante due à ce sujet.
- En jeu (`scenario.py`, `Duel2D`) : graine tirée au départ, `random seed 42` redonne deux fois les mêmes graines et états de flux, 0 erreur, 0 avertissement.
- Non mesuré : la couverture (`coverage.py`) ; plancher laissé à 91.

**À vérifier à la main** (`Duel2D`)
- La hauteur de départ change à chaque manche, la même pour les deux tanks.
- Les explosions sont dispersées autour du tank touché.
- `random seed 42` dans la console juste avant une manche, deux fois : même suite de hauteurs.

**Hors du dépôt** : section « Hasard » ajoutée au `docs/notes-moteur.md` de Dualz (non commitée ; ce fichier avait déjà d'autres modifications en attente).
