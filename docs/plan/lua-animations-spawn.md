# Lua : animations, création d'entités, effets et attentes

**Statut : validé** (discussion de planification du 2026-12-14).

Objectif « (U) Lua : API du moteur, animations, création d'entités et attentes » de `docs/current.md` (la lumière déclarée par un script reste avec l'éclairage 2D, `later.md`).

Décisions prises :
1. Une entité écrite seulement en Lua reçoit son image animée par un **déclarable `animation`** (`components = { animation = { set = "lever", clip = "off", … } }`), lu avant `init` comme `body`.
2. Sous-objet **`self.animation`** : `play(clip[, restart])`, `show(clip[, frame])` (frame posée sans événement, défaut : la dernière), `clip()`, `isFinished()`, `setSpeed(s)`, `setFlipX(b)`, `point(name)` → `x, y`, `box(name)` → `x, y, l, h` (unités du monde).
3. Rappels **`onAnimationEvent(name, frame)`** et **`onAnimationEnd(clip)`**.
4. Création **par script seulement** : `entities.spawn(script, x, y[, props])` (absolu) et `self:spawn(script, dx, dy[, props])` (relatif au coin de l'appelant) ; `props` = table plate (nombre, texte, booléen, entité ; table imbriquée refusée à la ligne) lue par `self.props` comme les propriétés Tiled. Création par classe Tiled (fabriques Java) : `later.md`.
5. `spawn` **rend la table de l'entité tout de suite** : poignée réservée à la création, champs écrivables avant son `init`, méthodes qui demandent le monde refusées jusqu'à son entrée (« not in its world yet »).
6. Entité créée (et effet) : **groupe, couche et profondeur de l'appelant** (retirée avec sa salle), `layer`/`depth` changeables par `props` ; sans identifiant de carte (`self.saved` refusé, rien de persistant). Hors d'un appel d'entité : monde requis, sans groupe.
7. **Effet ponctuel** : `entities.effect(set, clip, x, y)` et `self:effect(set, clip, dx, dy)` : une `Entity` du moteur avec un `AnimationComponent` qui retire l'entité à la fin du clip, **sans script** ; placé par l'origine de ses frames.
8. **Chargement** : les noms écrits en dur dans `spawn(`, `effect(` et le champ `set =` du déclarable `animation` sont lus par le lexeur des `require` et deviennent des dépendances du script (chargés avant, rechargés en chaîne). Ces dépendances **tolèrent les cycles** (un script qui se crée lui-même, A crée B qui crée A). Nom calculé non chargé = erreur à la ligne qui dit de l'écrire en dur ou de le mettre dans un batch.
9. Attentes : **`self:after(seconds, "method")`** et **`self:cancel("method")`** seulement ; une par méthode (un nouvel `after` remplace l'ancien), sans arguments, échéance en temps du monde (somme des `dt`, au moins un tick), déclenchée avant l'`update` de l'entité, perdue quand l'entité quitte son monde, non sauvegardée ; méthode non définie = erreur à la ligne de `after`. Coroutines : `later.md`.
10. Démo : nouvelle scène avec de **petits sets faits par nous** (PNG 16 × 16 dessinés par un script Python local non versionné, JSON Aseprite écrit à la main avec événements, points, boîtes), aucune licence tierce.

## Pour démarrer
- Lire : `docs/architecture.md`, sections « Entités » et « Scripts » (tables d'entité, sous-objets, déclarables, entités dans les signatures, colles) ; `docs/current.md` (forme visée d'un script) ; `docs/tests.md` par Grep sur « Scripts », « Entités », « Animation ».
- Branche de sujet depuis `dev` : `feature/lua-animations-spawn`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` (une fenêtre s'ouvre : prévenir l'utilisateur).

## Contexte : ce qui existe
- **Animations Java** : `entities/AnimationComponent` (renderer `Animation2DRenderer`, relais `Relay` → `Entity.onAnimationEvent(event, frame, component)` / `Entity.onAnimationEnd(component)` puis écouteur du jeu ; `setSignalEvents` ; `point`/`box` en unités du monde ; `setStateMachine`). `resources/animation/Animator` (`play(name[, restart])`, `playFor`, `getCurrentName`, `isCurrentAnimationFinished`, `setCurrentAnimationSpeed`, set chargé à la demande : `usableSet()`), `Animation.setProgress(p, events)` et `setFrame(frame, events)` (pose sans événement). Rien de `show` dans `Animator`. Tests : `AnimatorTest`, `AnimationPlaybackTest`, `AnimationPointsTest` (sans GL), kit `AnimationPointsGLTest`, `Animation2DBatchGLTest`. Démo `AnimationEvents2D` ; seul set à événements : `resources/animations/knight.aseprite.json`.
- **Scripts d'entité** : `entities/ScriptComponent` (`props` depuis `MapProperties`, `tableOf`, `callingEntity`, `entity(call, i)`, `result(call, entité)`), `EntityScripts` (types, rappels par masque), `ScriptHandles` (poignées : aujourd'hui seulement pour une entité dans un monde), colle `assets/mightylib/scripting/entity.lua`, plugin du moteur `entities/internal/EngineEntityScripting` (méthodes `x`, `setPosition`, `destroy`…, rappels `init`…`onRemoved`, sous-objets `sprite` et `body`, déclarable `body`). Les composants n'ont pas de hook d'animation : seul `Entity` reçoit `onAnimationEvent`/`onAnimationEnd`.
- **Modules** : `main/internal/EngineScriptModules` (`entities.find/byScript/findIn`, `sound`, `camera`, `log`, `input`). `EScriptType.VALUE` refusé aux fonctions Java : aucun argument table aujourd'hui.
- **Chargement des scripts** : `resources/script/ScriptRequires` (lexeur : `require` à nom littéral, ligne de `components`) et `ScriptDataLoader.initWithFile` (`script.addDependency(...)`, cycle de `require` = échec de chaque script du cycle).
- **Monde** : `EntityWorld` (ajouts/retraits différés pendant la passe, `applyChanges`, groupes `EntityGroup`), `Entity.setLayer/setDepth`.
- Tests de la zone : `ScriptComponentTest`, `ScriptComponentsTest`, `ScriptDeclarationsTest`, `ScriptBodyTest`, `ScriptModulesTest`, `EntityScriptsTest`, `ScriptRequiresTest`, `ScriptDataTest`, `EntityWorldTest`, kit `SpriteScriptGLTest`, manuel `LuaLeversTest`.
- Référence : le projet C++ `C:\Autres\Projet\Castle_of_Fate\Content\ScriptLua` (`Common/Effect.lua` : effet qui se retire à la fin ; `Common/Grid.lua` : `_CreateEntity` d'un effet par script + table).

## Étapes (un commit chacune)
1. **Animations Java : `show` et retrait à la fin.** `Animator.show(name, frame)` (frame `-1` = dernière ; devient l'animation courante, frame posée sans événement ni fin ; set pas encore chargé : appliqué quand il l'est) ; `AnimationComponent.show(clip, frame)` ; `AnimationComponent.setRemoveEntityWhenFinished(boolean)` (fin du clip → `entity.destroy()` différé). Hooks de composant `EntityComponent.onAnimationEvent(event, frame, AnimationComponent)` / `onAnimationEnd(AnimationComponent)`, appelés par le relais **avant** ceux de l'entité, dans l'ordre d'ajout (même règle que les signaux). Tests : `AnimatorTest` (show : pas d'événement, dernière frame par défaut, frame hors bornes refusée, set chargé plus tard) ; ordre composants puis entité (test sans GL si `AnimationComponent` se construit sans contexte, sinon kit). Fusionnable seul.
2. **`self.animation` et rappels.** Dans `EngineEntityScripting` : sous-objet `animation` (`AnimationComponent`) avec les fonctions de la décision 2 (noms de clip en `SYMBOL` ; `point`/`box` rendent `nil` pour un nom absent de la frame) ; rappels `onAnimationEvent(name, frame)` et `onAnimationEnd(clip)` déclarés, livrés par le hook de composant de `ScriptComponent` (étape 1 ; erreur de rappel = règles habituelles). Tests : kit `AnimationScriptGLTest` (à la manière de `SpriteScriptGLTest`) : play/show/clip/isFinished, événement et fin reçus, show n'en envoie pas ; `lua api --luals` à jour (`ManualLuaApiTest`).
3. **Déclarable `animation`.** Champs : `set` (texte, obligatoire), `clip` (départ, défaut : premier clip), `offset` (`{x, y}`), `flipX`, `speed`, `signalEvents` ; lecteur injectable (`IDeclarationReader`) qui fait renderer + `AnimationComponent` sur le thread principal ; set inconnu = erreur à la ligne de `components`. Tests : `ScriptDeclarationsTest` avec un lecteur factice (champs, types, refus), kit pour le vrai lecteur.
4. **Type d'argument `TABLE` des fonctions Java.** `EScriptType.TABLE` (table plate : nombre, texte, booléen, entité ; imbriquée ou fonction refusée à la ligne) ; lu par `IHostCall` en `MapProperties` (valeurs simples) + entités à part, que le mandataire `self.props` d'une entité créée lit comme un lien. Vérifié en Lua par l'enveloppe générée ; JSON/LuaLS de l'API à jour. Tests : `ScriptModulesTest` (types acceptés et refusés, messages), `ScriptAllocationsTest` inchangé pour les fonctions sans table.
5. **Poignée réservée avant l'entrée dans le monde.** `ScriptHandles`/colle : une entité créée par un script reçoit sa poignée et sa table à la création ; champs écrivables ; méthodes de la colle et du registre refusées (« not in its world yet ») jusqu'à son entrée ; retirée avant d'entrer (même passe) = poignée rendue, table morte. Tests : `EntityScriptsTest`/`ScriptComponentTest` (champ écrit avant `init` lu dans `init`, méthode refusée avant, entité retirée avant d'entrer).
6. **`spawn`.** `entities.spawn(script, x, y[, props])` et méthode `spawn(script, dx, dy[, props])` (`Entity` + `ScriptComponent` du script, `props`, groupe/couche/profondeur de l'appelant, `layer`/`depth` de `props`, sans identifiant), rend la table (étape 5). Script non chargé = erreur à la ligne (texte de la décision 8). Tests : `ScriptModulesTest` ou nouveau `ScriptSpawnTest` (placement relatif/absolu, groupe retiré avec la salle, props lues, `self.saved` refusé, script absent, hors d'un appel d'entité).
7. **`effect`.** `entities.effect(set, clip, x, y)` et méthode `effect(set, clip, dx, dy)` : `Entity` + `AnimationComponent` (`setRemoveEntityWhenFinished`), groupe/couche/profondeur de l'appelant, placé par l'origine des frames ; rend rien. Tests : kit (effet retiré après son clip, aucun script), sans GL pour les refus (set inconnu, clip inconnu).
8. **Dépendances lues par le lexeur.** `ScriptRequires` relève aussi le premier argument littéral de `spawn(`/`effect(` (script ou set) et `set = "…"` à l'intérieur de la table `components` ; `ScriptDataLoader` les ajoute comme dépendances de chargement **sans ordre d'exécution** (cycles permis, à la différence de `require`). Tests : `ScriptRequiresTest` (formes reconnues, chaînes ignorées en commentaire, nom calculé ignoré), `ScriptDataTest` (cycle de `spawn` chargé, rechargement en chaîne).
9. **`after` et `cancel`.** Méthodes de la colle ou du registre (`after(seconds, method)`, `cancel(method)`) ; table des attentes par `ScriptComponent` (nom interné → échéance en temps du monde), sans allocation par tick une fois remplie ; déclenchées avant l'`update` de l'entité ; vidées au retrait. Tests : `ScriptComponentTest` (échéance au tick, remplacement, cancel, méthode absente refusée à la ligne, entité retirée = rien, au moins un tick, aucune allocation par tick).
10. **Démo `LuaAnimations2D`** (voir « Démo »).
11. **Docs et manuel** (voir « Documents »).

## Démo
- Nouvelle scène `LuaAnimations2D` inscrite dans `DemoScenes` (description), `DemoCamera.free(this)` au début du `launch`, textes fixes en `screenCamera2D()`.
- Sets faits par nous dans `resources/animations/` : levier (`off`, `switch_on` avec un événement `spark` et un point `spark`, `on`, `switch_off`), porte (`closed`, `opening` avec événement `smoke`, `open`, `closing`), étincelle et fumée (un clip, joués une fois). PNG dessinés par un script de `tools/scripts/` (non versionné), `licence.md` : images du projet.
- Scripts `scripts/demo/anim*.lua` : levier entièrement Lua (`components.animation`, `onInteract`, `show` à l'état gardé, étincelle par `onAnimationEvent`), porte qui se referme seule par `after`, objet qui crée un projectile par `self:spawn` et lui écrit `owner` avant son `init`.
- Test sans GL de la scène si sa logique le permet (comme `LuaScripts2DTest`), sinon cas de fumée dans `SmokeCases` avec sa raison.

## Documents à mettre à jour à la fin
- `architecture.md` : « Entités » (hooks d'animation des composants, `show`, retrait à la fin, effet, entités créées) et « Scripts » (sous-objet `animation`, rappels, déclarable `animation`, type `TABLE`, poignée réservée avant l'entrée, `spawn`/`effect`, dépendances sans ordre, `after`/`cancel`), au présent.
- `docs/tests.md` : nouveaux tests et lignes des systèmes ; `tools/coverage_floor.json` relevé.
- `docs/current.md` : retirer l'objectif (U) ; dans l'objectif « rechargement à chaud », garder « attentes par nom de méthode gardées », retirer « coroutines annulées ».
- `docs/later.md` (« Scripts Lua : suites du socle ») : coroutines (`wait`) pour les cinématiques de salle, avec la raison du refus (rechargement, sauvegarde, budget par reprise) ; création par classe Tiled / fabrique Java (fabrique sans `MapObject`) ; machine à états d'animation déclarée en Lua (avec « Graphe d'états dans un fichier ») ; `after` avec arguments ou répété si un jeu le demande ; réserve d'effets (pool) si leur nombre coûte.
- `docs/decisions.md` : attentes par nom de méthode plutôt que coroutines (rechargement et sauvegarde) ; dépendances de chargement sans ordre lues dans le texte.
- Manuel anglais et français (`docs/manuel.md`) : `guides/entity-scripts.md` (animation, spawn, effect, after) avec exemples testés dans `manual/examples` ; `reference/lua-api.md` régénérée.
- Historia (`C:\Autres\Projet\historia-vision-stone\docs\later.md`, section « Entités, Lua… ») : ligne « (moteur, branche `feature/lua-animations-spawn`) » : leviers et portes peuvent déclarer leur animation, `show` à l'état gardé, effets par `self:effect`, `python tools/install.py` après la fusion. `manques-moteur.md` était vide : rien à supprimer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Lumière déclarée par un script (`light`, `drawLight`) : éclairage 2D, `later.md`.
- Rechargement à chaud, réglables Lua, commandes Lua : objectif suivant de `current.md`.
- Coroutines, création par classe, machine à états Lua, pool d'effets : `later.md` (voir ci-dessus).

## Questions restantes
- Au début de l'étape 8 : `Resources` permet-il une dépendance de chargement sans ordre (cycle permis) ? **Réponse (2026-12-14)** : non (`DependencyGraph.findCycle` fait échouer tout cycle). On ajoute un **lien lâche** à `DataType` (`addLooseDependency`) : référencé et rendu urgent comme une dépendance, jamais attendu par la donnée elle-même, ignoré par `findCycle` ; ce qui attend la donnée (carte, `require`) attend aussi sa fermeture lâche chargée. Un rechargement de la cible ne relance pas le script (`spawn` cherche le nom à l'appel). Une référence lâche seule ne garde rien : une donnée n'est voulue par ces liens que si une chaîne remonte à une donnée voulue autrement (`DependencyGraph.isRooted`), sinon un cycle ne serait jamais déchargé.

## Modèles recommandés
- Discussion A, étapes 1 à 9 : Opus 5.5, effort `high` (poignée réservée, colle, lexeur et dépendances : modèle durable et logique délicate).
- Discussion A, étapes 10 et 11 : Sonnet 5.5, effort `medium` (démo, images, docs).
- Discussion B : Opus 5.5, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/lua-animations-spawn.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/lua-animations-spawn`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `LuaAnimations2D` : levier animé et son étincelle, porte qui s'ouvre avec fumée puis se referme seule, projectile créé, état du levier retrouvé sans animation en revenant dans la scène ; `lua api --luals`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/lua-animations-spawn`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».
