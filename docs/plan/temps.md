# Plan — Temps du jeu (pause, échelle, arrêt sur image)

**Statut : validé.**

Décisions prises :
- Le temps du moteur porte deux horloges : réelle (jamais touchée) et du jeu (pause, échelle, gel).
- Les mondes (entités, physique arcade) reçoivent une horloge, celle du jeu par défaut, injectable ; une horloge donnée est **fille** d'une autre (suit sa pause, son gel et son échelle, multipliés par les siens).
- `GameTime.DeltaTime()` et `CurrentTime()` = temps du jeu ; `RealDeltaTime()` / `RealTime()` ajoutés ; l'interface du moteur lit le temps réel explicitement.
- Horloge en pause ou gelée : le monde n'est pas appelé (ni `update`, ni rappel Lua, ni pas physique), jamais d'appel avec `dt = 0`.
- Arrêt sur image : `freeze(secondes réelles)`, le plus long des gels qui se chevauchent l'emporte.
- Échelle : entités = un `update` par tick avec le delta du jeu (réel × échelle) ; physique = temps du jeu accumulé, pas fixes (trajectoires identiques à toute échelle, ralenti saccadé sans interpolation).
- Delta du jeu plafonné (réglage d'`EngineConfig`, 4 ticks par défaut) ; le temps réel reste exact.
- Son : le jeu marque des nœuds du `GainTree` qui suivent le temps du jeu ; leurs sources sont mises en pause et reprises avec la pause (pas avec le gel).
- Vibrations des manettes : pause et reprise automatiques avec la pause de l'horloge du jeu (pas avec le gel).
- Module Lua `time` complet (lire, pause, échelle, gel).
- Nouvelle commande `time` ; `physics pause|resume|step` retirées : la pause d'un monde est celle de son horloge, un seul mécanisme.

## Pour démarrer
- Lire : `docs/architecture.md`, sections « Boucle », « Temps », « Entités », « Physique arcade » (Monde), « Sons », « Scripts Lua » (modules) ; `docs/debug-tools.md`, commandes `physics` et `anim` ; `docs/tests.md` (Grep `GameTime`, `EntityWorld`, `ArcadeWorld2D`, `ScriptComponent`, `PhysicsGenCom`) ; `docs/decisions.md` (« delta explicite » s'il y figure).
- Branche de sujet depuis `dev` : `feature/game-time`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- `main/utils/GameTime.java` : un par moteur (`engine.time()`) ; `deltaTime()` (durée réelle du dernier tick, `tick()` l. 126), `fixedDeltaTime()` (1/TPS, posé par `Engine.java:771`), `currentTime()` (aucun usage dans le moteur ni la démo), `sinceLastTick()` ; statiques `DeltaTime()`… sur `Engine.current()` ; source de temps (`LongSupplier` de nanosecondes) remplacée par le kit (`KitTimeAccess.setClock`). Aucune pause ni échelle.
- `main/MainLoop.java:96` : `time().tick()` avant chaque tick ; `Engine.update()` (l. 1067) : entrées, services, contextes, `lateUpdate` des services, `postUpdate`. Ticks en retard abandonnés.
- `entities/EntityWorld.java:809` `update(float seconds)` → composants puis entités ; `entities/ScriptComponent.java:434-447` passe `dt` à Lua et cumule son horloge `clock` (attentes `runWaits`, `waitDeadlines`). La démo appelle `world.update(GameTime.DeltaTime())` (`LuaApi2D`, `LuaEntities2D`, `LuaReload2D`, `AnimationEvents2D`, `LuaAnimations2D`) ; `EntitiesLevel` (l. 89, 186, 222) gèle à la main par `world.update(0)`.
- `physics/arcade/ArcadeWorld2D.java` : `step()` = `step(FixedDeltaTime())` ; pause interne (`paused`, `stepsAllowed`, `willStep()`, `stepCount()`, l. 77, 338-376, 560-566) pilotée par `physics/arcade/internal/PhysicsAccess.java` et la commande `physics pause|resume|step` (`utils/enginecommand/internal/PhysicsGenCom.java:58-68, 133-144`). `CratesLevel` (démo, l. 195-202) s'appuie sur `willStep()`.
- `resources/animation/Animation.java` : `timeScale` propre (l. 30, 211), indépendant ; `Animator`, `Animation2DRenderer` : `update()` = `DeltaTime()`.
- Suivent `DeltaTime()` : `Timer`, `Tweening`, `Shaking2D`, `ScrollList`, `TileMapRenderer`, `FreeCamera2DComponent`, `MovingCameraComponent`, `AxisBinding.getAxis(perSecond)` ; `FixedDeltaTime()` : `ShakeCamera2DComponent`, `FollowCamera2DComponent`.
- Son : `ISoundSource.pause()` par source ; chaque source connaît son nœud de gain (`OpenALSoundSource.gainNodeName`) ; `GainTree` ; `OpenALSoundService.lateUpdate(float)` ; pas de pause globale.
- Manettes : `GamepadManager.pauseRumble()` / `resumeRumble()` / `isRumblePaused()`.
- Lua : modules `log`, `input`, `entities`, `camera`, `sound` (`main/internal/EngineScriptModules.java`) ; pas de module `time`.
- `Scene.update()` sans delta, aucune notion de pause (`scenes/Scene.java:423`, `SceneManager.update`) : inchangé, la scène (et son menu) tourne toujours.

Ailleurs : Bevy (`Time<Real>`, `Time<Virtual>` avec pause et vitesse relative, `Time<Fixed>` qui suit le virtuel ; un changement ne touche pas le delta du tick en cours), Godot (pause de l'arbre, `process_mode` : les nœuds en pause ne sont plus appelés ; pas de pause par `time_scale`), Unity (`timeScale` + `unscaledDeltaTime`, `maximumDeltaTime` ; écueils : `Update` appelé en pause, son et animations à arrêter à la main, interface à passer en temps réel), Unreal (dilatation par acteur multipliée par la globale).

## Décisions
- **Types** : `IClock` (lecture : `delta()`, `now()`, `scale()`, `isPaused()`, `isFrozen()`, `isRunning()` = ni pause ni gel, `advanced()` = a avancé à ce tick) dans `main/utils`, `STABLE` ; `Clock` `final` (réglages : `pause()`, `resume()`, `setScale(float ≥ 0)`, `freeze(secondes réelles)`, `child()` → horloge fille). Les mondes prennent un `IClock` : un jeu peut fournir la sienne (replay, réseau).
- **`GameTime`** : `real()` (horloge réelle, lecture seule) et `game()` (horloge du jeu, `Clock`) ; `deltaTime()` / `currentTime()` = jeu, `realDeltaTime()` / `realTime()` ajoutés, `fixedDeltaTime()` = taille d'un pas physique (inchangé), `sinceLastTick()` réel. Statiques en PascalCase aux mêmes noms. La source de nanosecondes du kit garde son rôle (renommée « source » dans la doc pour ne pas la confondre avec une horloge).
- **Avance des horloges** : au début du tick (`MainLoop.tick`, à la place de `tick()`), la réelle avance, puis le jeu : `delta = min(réel, plafond) × échelle`, 0 en pause ou gel ; le gel décompte en temps réel. Une fille avance au même moment (delta de la mère × son échelle). Un réglage changé pendant un tick agit au tick suivant (le delta du tick en cours ne change pas, comme Bevy) : la touche qui met en pause ne fait pas avancer le monde au tick d'après.
- **Plafond** : `EngineConfig.setMaxGameDelta(secondes)`, défaut 4 / TPS.
- **Mondes** : `EntityWorld.setClock(IClock)` et `ArcadeWorld2D.setClock(IClock)`, horloge du jeu du moteur du thread par défaut (à la création). `EntityWorld.update()` sans argument : rien si l'horloge n'a pas avancé, sinon `update(clock.delta())`. `ArcadeWorld2D.step()` : accumule le delta de l'horloge et fait 0 à N pas fixes (borne de pas par tick = plafond / pas fixe). Les `update(float)` / `step(float)` explicites restent (tests, usage manuel) et s'exécutent toujours. Les messages envoyés à un monde en pause attendent son prochain `update`.
- **Pause d'un monde seul** : on lui donne une horloge fille et on la met en pause ; plus de pause interne à `ArcadeWorld2D`. `willStep()` = l'horloge fera au moins un pas à ce tick ; `stepCount()` inchangé.
- **Temps réel explicite dans le moteur** : `ScrollList`, `FreeCamera2DComponent` (caméra de debug), `AxisBinding.getAxis(perSecond)`, console et services de son (`lateUpdate`) lisent l'horloge réelle. Restent sur le jeu : `Timer`, `Tweening`, `Shaking2D`, `TileMapRenderer`, `Animator`, `Animation2DRenderer`, `MovingCameraComponent`, caméras en `FixedDeltaTime` (suivi, secousse : elles s'arrêtent en pause, ce qui est voulu pour le suivi ; à vérifier dans la démo). Un menu du jeu qui anime avec `update()` sans argument gèle en pause : documenté (passer `realDeltaTime()`).
- **Son** : `ISoundService.setGameTimeNode(String noeud, boolean)` (nom à confirmer à l'étape) ; à la pause de l'horloge du jeu (transition vue dans `lateUpdate`), les sources qui jouent sous un nœud marqué (descendants compris) sont mises en pause, et reprises à la reprise (seulement celles que la pause a arrêtées) ; un son lancé pendant la pause sous un nœud marqué part quand même (choix du jeu) ; gel sans effet.
- **Vibrations** : `GamepadManager` suit la pause de l'horloge du jeu (transition) par `pauseRumble` / `resumeRumble` ; un `pauseRumble` manuel du jeu reste respecté (la reprise automatique ne lève que la pause qu'elle a posée).
- **Lua** : module `time` du moteur : `time.now()`, `time.delta()`, `time.real()`, `time.scale()`, `time.setScale(x)`, `time.freeze(s)`, `time.pause()`, `time.resume()`, `time.isPaused()`, `time.isFrozen()` sur l'horloge du jeu du moteur du script. Le `dt` des rappels est le delta de l'horloge du monde de l'entité.
- **Commande `time`** (`DEV`, espace `mightylib`) : `time` (état : réel, jeu, échelle, pause, gel restant, plafond ; `data`), `time pause`, `time resume`, `time step [n]` (en pause : n ticks au pas fixe, défaut 1), `time scale <x>`, `time freeze <secondes>`. `physics` garde la liste et le dessin des mondes, et dit l'horloge de chacun (`jeu` ou fille, en pause ou non).

## Étapes
Une étape = un commit, dans l'ordre. Tests à lancer après chaque étape : ceux du système touché (`-pl mightylib -Dtest=…`).

1. **Horloges** : `main/utils/IClock.java`, `Clock.java`, `GameTime` (réel + jeu, plafond, statiques), `EngineConfig.setMaxGameDelta`, `MainLoop.tick` ; `ScrollList`, `FreeCamera2DComponent`, `AxisBinding`, console et son passent au temps réel. Javadoc (unités, thread, effet au tick suivant). Tests sans GL (`ClockTest`, `GameTimeTest` complété) sur une source manuelle : pause, reprise, échelle, gel (chevauchement = le plus long, décompte réel), plafond, fille (pause et échelle de la mère), changement qui agit au tick suivant. Vérifier `ApiStatusTest`, `PublicJavadocTest`. Fusionnable seul (rien ne casse : sans réglage, jeu = réel).
2. **Monde d'entités** : `EntityWorld.setClock`, `update()` ; scènes de la démo passées à `world.update()` ; `EntitiesLevel` remplace son `update(0)` par la pause d'une horloge fille. Tests : monde en pause non appelé (aucun rappel Java ni Lua, horloge du script inchangée, attentes Lua figées), échelle sur le `dt` des scripts, messages livrés à la reprise.
3. **Physique** : `ArcadeWorld2D.setClock`, accumulateur, borne de pas ; retrait de la pause interne (`PhysicsAccess.setPaused`, `stepsAllowed`) et de `physics pause|resume|step` ; `physics` dit l'horloge ; `CratesLevel` sur `willStep()`. Tests : nombre de pas à échelle 1, 0,5, 2 ; aucun pas en pause et en gel ; même trajectoire (positions après N pas) à toute échelle ; `willStep`.
4. **Son et vibrations** : nœuds marqués (`ISoundService`, `OpenALSoundService`, `SilentSoundService`), suivi de la pause dans `lateUpdate` ; `GamepadManager`. Tests avec `SilentSoundService` et les manettes virtuelles : pause/reprise des seules sources marquées, gel sans effet, `pauseRumble` manuel respecté.
5. **Commande `time`** : `utils/enginecommand/internal/TimeGenCom.java` (syntaxe déclarée, messages, `data`). Tests par le kit sans fenêtre : chaque sous-commande, `step` refusé hors pause (message), échelle négative refusée.
6. **Module Lua `time`** (`EngineScriptModules`). Tests Lua sans GL : lecture, pause depuis un script, gel depuis `onHit`.
7. **Démo, manuel, docs** : scène `GameTime2D`, pages du manuel, documents ci-dessous ; suite complète, `scenario.py`, `manual.py build`.

## Démo
Nouvelle scène `GameTime2D` dans `DemoScenes` (`DemoCamera.free(this)`) : quelques entités scriptées et des caisses physiques ; Échap = menu pause dont un élément s'anime en temps réel ; clic sur une caisse = arrêt sur image de 0,1 s avec vibration ; molette ou touches = échelle (0,25 à 2) ; un monde à horloge fille (rangée de caisses qu'on met en pause seule) ; un son en boucle sous un nœud marqué, une musique non marquée. Aide affichée avec `setReferenceCamera(screenCamera2D())`. Cas de `SmokeCases` si la scène l'exige.

Vérification : `python tools/scenario.py "scene GameTime2D" wait-loaded "?time" "time pause" "?physics" "time step 3" "?time" "time resume" "time freeze 0.5" "?time" "time scale 0.5" "?time"`.

## Documents à mettre à jour à la fin
- `architecture.md` : « Temps » (horloges, plafond, ordre dans le tick), « Boucle », « Entités » (horloge du monde), « Physique arcade » (accumulateur, plus de pause interne), « Sons » (nœuds marqués), « Scripts Lua » (module `time`), manettes.
- `debug-tools.md` : commande `time`, `physics` sans pause.
- `decisions.md` : modèle des horloges (réelle / jeu / filles, monde non appelé en pause, pas fixes accumulés, plafond).
- `later.md` : ce qui reste (hors périmètre ci-dessous). `current.md` : objectif « Temps » retiré.
- `docs/tests.md` : nouvelles lignes (horloges, monde en pause, accumulateur, son, commande, Lua).
- Manuel (anglais et français) : page `guides/game-time.md` (pause, menu en temps réel, arrêt sur image, ralenti, horloge d'un monde), exemples testés dans `manual/examples` ; liens depuis `entities.md`, `arcade-physics.md`, `entity-scripts.md`.
- Historia : dans son `docs/later.md` (section du temps / combat), « (moteur, branche `feature/game-time`) » : nœuds de gain à marquer, menu pause à animer en temps réel, `time.freeze` dans `onHit`. Sa boîte `docs/manques-moteur.md` n'a aucune ligne sur le sujet.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Interpolation du rendu entre deux pas physiques (ralenti fluide) : `later.md`, physique.
- Hauteur du son suivant l'échelle (ralenti grave) : `later.md`, son.
- Horloge par entité ou par composant (dilatation d'un seul acteur) : `later.md`, entités ; contournement : un monde à horloge fille.
- `Scene` sans notion de pause : volontaire, la scène porte le menu.

## Questions restantes
- Nom de la méthode du son qui marque un nœud (`setGameTimeNode` ou autre), à fixer en lisant `ISoundService` et `GainTree`.

## Modèles recommandés
- Discussion A, étapes 1 à 3 : Opus 5.5, effort `high` (API durable des horloges, accumulateur et retrait de la pause interne).
- Étapes 4 à 6 : Opus 5.5, effort `medium` (son, commande et module sur des modèles existants).
- Étape 7 : Sonnet 5.5, effort `medium` (démo, manuel, docs).
- Discussion B : Opus 5.5, effort `high` (diff large qui touche boucle, entités, physique et son).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/temps.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/game-time`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `GameTime2D` : Échap met en pause entités, caisses, son marqué et vibrations, le menu s'anime toujours et la musique continue ; clic = arrêt sur image bref sans couper le son ; échelle 0,5 : caisses saccadées mais sauts identiques ; caméra libre active en pause). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/game-time`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan ».

## Bilan
Fait, un commit par étape : horloges (`IClock`, `Clock`, `GameTime` réel + jeu, plafond `EngineConfig.setMaxGameDelta`), monde d'entités (`setClock`, `update()`), physique (accumulateur de pas fixes, `stepsDue()`, pause interne et `physics pause|resume|step` retirées), son et vibrations (`setNodeFollowsGameTime`, `nodeFollowsGameTime`, `GamepadManager.isRumblePausedByGame`), commande `time`, module Lua `time`, scène `GameTime2D`, page `guides/game-time.md` et son exemple testé `GameClock`, docs.

Écarts au plan, et pourquoi :
- `ArcadeWorld2D.stepsDue()` ajouté (décidé avec l'utilisateur) : `CratesLevel` garde ses pas explicites et ses règles par pas, la scène l'appelle une fois par pas dû ; ses tests sans moteur ne changent pas. `CratesLevelPauseTest` met le monde en pause par une horloge fille.
- `EntitiesLevel` garde ses `world.update(0)` : ce ne sont pas des gels mais des vidages (ajouts appliqués sans avancer le temps), et son `tick` est un pas fixe explicite.
- `Clock.step(n)` (pour `time step`) et `Clock.unfreeze()` ajoutés à l'API ; `Clock.freezeLeft()`, `stepsLeft()` pour la commande.
- Gel : durée arrondie à la microseconde ; un gel qui finit au milieu d'un tick laisse avancer le reste du tick.
- Pas pris avec un quart d'avance dans `stepsDue()` (la gigue des ticks réels ne donne pas 0 puis 2 pas).
- Tests du kit : `TestEngine.advance` fait un long tick que le jeu plafonne ; `HeadlessTestEngineTest`, `TestEngineThreadTest`, `TwoEnginesTest` lisent le temps réel, `TileMapLayersGLTest` avance tick par tick.
- Caméras en `FixedDeltaTime` (suivi, secousse) : elles avancent en pause (appelées à chaque tick) ; noté dans `later.md` (Temps du jeu : suites).
- Sons `playOnce` : ne suivent pas la pause (noté dans `later.md`).
- Manuel en anglais seulement (`docs/manuel.md` : le français se traduit en lot avant une version ; `manual/fr/guides` est vide).

Vérifié : tests du système à chaque étape ; suite complète (`mvn -o -q test`), tests des outils Python, `manual.py build` (strict, deux langues) ; en jeu `python tools/scenario.py "scene GameTime2D" wait-loaded "?time" "time pause" … "leakcheck GameTime2D"` : pause, `time step 3`, gel de 0,5 s, échelle 0,5, horloges des deux mondes (`game`, `child`) dans `physics`, aucun problème, aucune fuite.

À vérifier à la main (scène `GameTime2D`) :
- Échap : les caisses et les blocs bleus s'arrêtent, le tic-tac (nœud `noise`) se tait, une vibration en cours s'arrête ; le texte du menu pulse toujours, la musique (carillon) continue, la caméra libre (ZQSD, glisser, molette) bouge ; Échap reprend, M revient au menu.
- Clic sur une caisse : arrêt bref (0,1 s) avec vibration, le son continue.
- 2 (échelle 0,5) : caisses saccadées mais qui sautent aussi haut ; 4 (échelle 2) : deux fois plus vite.
- P : la rangée verte seule s'arrête.
