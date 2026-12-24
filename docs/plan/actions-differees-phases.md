# Actions différées, séquences et phases

**Statut : validé** (2026-12-24).

Premier objectif de `docs/current.md` (« Briques de jeu en Java »), point 7 de `C:\Autres\Projet\Dualz\documents\05-besoins-moteur.md`. Les boîtes `docs/manques-moteur.md` d'Historia et de Dualz étaient vides au 2026-12-24 : aucune ligne à ranger ni à supprimer.

En bref : un `Scheduler` par propriétaire (scène, phase, entité), des `Sequence`, les tweens joués par lui, des `Phases` à clés d'enum, un `Cooldown` ; `Timer` disparaît.

## Pour démarrer
- Lire : `docs/architecture/temps.md`, `scenes.md`, `transitions.md`, `entites.md`, `commandes.md` ; les décisions « État par moteur », « Horloges » et « Attentes des scripts par nom de méthode » de `docs/decisions.md` ; les points 7, 14 et 16 de `docs/bonnes-pratiques.md` ; `docs/manuel.md` pour l'étape 7.
- Branche : `feature/scheduler-phases`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md`, vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Chemins depuis `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- `utils/Timer.java` (`final`, package `STABLE`) : mis à jour à la main, sans rappel de fin. Utilisé seulement par `Tweening` et par `demo/…/scenes/WaveFunctionCollapse2D.java` (répétition toutes les 0,33 s). Ni Historia ni Dualz (hors `ancien/`) ne l'utilisent. Tests : `TimerTest`.
- `physics/tweenings/Tweening.java` (ouverte, `EXPERIMENTAL`, déclarée dans `ExtensibleClasses`) : `update(float)` accroche, `update()` final sur le temps du jeu, `updateBase`, `finished()` ; ni rappel de fin, ni enchaînement. Sous-classes : `type/FloatTweening`, `type/Vector2fTweening`.
- **Bug relevé** : les options en boucle (`Loop`, `LoopReversed`, `LoopMirrored`) calculent le dépassement `getElapsedTime() - getAimedTime()`, mais `Timer` plafonne le temps écoulé par défaut et `setTweeningOption` force ce plafond : le dépassement vaut toujours 0, la boucle perd une fraction de tick à chaque tour. `DirectMirrored` et `DirectReversed` le perdent aussi à la moitié (`resetStart`). Tests : `FloatTweeningTest`, `Vector2fTweeningTest`.
- `main/utils/IClock.java`, `Clock.java`, `GameTime.java` : horloges réelle, du jeu et filles ; `delta()`, `now()` (`double`), `advanced()`.
- `scenes/Scene.java` : `updateByManager()` appelle `update()` à chaque tick une fois la scène chargée, pause comprise ; un `update()` surchargé sans `super.update()` ne met pas à jour les objets ajoutés ; `unloadByManager()` appelle `unload()` (si lancée) puis `release()` ; une scène de chargement est quittée par un appel direct à `loadingScene.unload()`. Une exception d'une scène remonte et arrête son moteur (`docs/architecture/boucle.md`).
- `entities/EntityWorld.java` : `update()` ne fait rien quand l'horloge du monde n'a pas avancé, ni au second appel du même tick (modèle à reprendre pour `Scheduler.update()`) ; `updateEntity` met à jour les composants puis l'entité ; `fail` journalise et retire l'entité dont une accroche lève ; une entité hors de la zone active n'est pas mise à jour ; `remove` diffère le retrait pendant une passe (`PENDING_REMOVE`). `update(float)` avance un monde à la main, sans que son horloge bouge.
- `entities/ScriptComponent.java` : `after(double, String)`, `cancel(String)` ; temps = somme des mises à jour, au moins une mise à jour d'attente, attente retirée avant l'appel. Tests : `ScriptWaitsTest`.
- `resources/animation/AnimationStateMachine.java` : transitions par conditions à priorité, liées à un `Animator` ; ses noms `onEnter`/`onExit` sont repris ici.
- `scenes/transition/ScreenFade2D.java` : fondu autonome qui suit une horloge ; il reste tel quel.
- `utils/enginecommand/internal/TimeGenCom.java` et `TimeGenComTest` : modèle de la nouvelle commande ; `SceneGenCom` montre l'accès à la scène ciblée (`ListGeneralCommand.targetScenes().getCurrentScene()`) ; `EntitiesGenCom` porte `entities info`.

Modèles extérieurs : Phaser (l'horloge appartient à la scène, suit sa pause et son arrêt), Bevy (états à entrée et sortie, entités liées à un état). Écueil commun : l'action qui se déclenche après la mort de son propriétaire.

## Décisions
1. **Un planificateur en logique pure, un par propriétaire** : la scène (horloge du jeu) et l'entité (temps de ses mises à jour), créé au premier usage. Avancé par le moteur même si la scène oublie `super.update()`, vidé au déchargement ou au retrait : jamais d'action après la mort de son propriétaire. Un jeu crée le sien sur une autre `IClock` (menu en temps réel).
2. **Noms** : `Scheduler`, `Sequence`, `ScheduledAction` (la poignée), `Phases`, `Cooldown`, dans un nouveau package `scheduling`, exporté, `EXPERIMENTAL`. Classes `final`.
3. **Phases : objet générique à clés d'enum**, utilisable hors d'une scène. Chaque phase a son planificateur, vidé à sa sortie. `AnimationStateMachine` reste à part.
4. **`go()` prend effet à la fin du rappel en cours, dans le même tick** ; appelé deux fois, le dernier gagne ; hors de tout rappel des phases, il prend effet tout de suite.
5. **Scène quittée au milieu d'une phase : tout est annulé, `onExit` n'est pas appelé** (`unload()` libère déjà ce que la scène a créé).
6. **`Scene.phases(EDuel.class)`** : la scène possède ses phases et le moteur les avance. Hors d'une scène : `new Phases<>(EDuel.class)` et `update(secondes)`.
7. **`Timer` supprimé, sans alias.** `Cooldown` le remplace pour les recharges : prêt au départ, compare une échéance à `IClock.now()`, aucune mise à jour à la main. `Tweening` compte son temps lui-même.
8. **Les tweens se jouent par le planificateur**, seuls ou comme étape d'une séquence, avec un rappel de fin. Dans une séquence, le temps qui dépasse passe à l'étape suivante. `update(secondes)` à la main reste possible. Le bug des boucles est corrigé ici.
9. **`every` rattrape chaque période écoulée** (un appel par période) : rythme exact. Le temps du jeu est plafonné à 4 ticks par défaut ; en temps réel, un long blocage donne plusieurs appels d'affilée, la Javadoc le dit.
10. **Entité hors de la zone active : ses actions gèlent**, comme `self:after`. Un `Cooldown`, lui, suit l'horloge du monde et continue.
11. **Commande `scheduler` (`DEV`, lecture seule)** et section dans `entities info`.
12. **Pas de nouvelle scène ni de zone de démo** : `WaveFunctionCollapse2D` passe à `every` ; la scène à deux joueurs (objectif suivant) fera l'essai complet.
13. **`self:after` (Lua) garde son mécanisme** : un nom de fonction survit au rechargement du script, un `Runnable` non.

Décidé par cohérence avec l'existant :
- **Ordre du tick d'une scène** : planificateur, phases, puis `update()`. D'une entité : planificateur, composants, puis `update()`.
- **Pause** : planificateur et phases d'une scène suivent l'horloge du jeu, donc rien n'est appelé en pause ou en gel, `onUpdate` compris. La touche qui sort de la pause se lit dans `Scene.update()`, pas dans une phase : la Javadoc et le manuel le disent.
- **Erreur dans une action** : l'action est retirée avant son appel, puis l'exception suit la règle du propriétaire (moteur de la scène arrêté, entité retirée du monde). Rien n'est avalé.

## Étapes
Un commit par étape. Aucune n'est fusionnée seule : tout part dans une PR.

### 1. `Tweening` compte son temps, boucles exactes
- Fichiers : `physics/tweenings/Tweening.java`, `FloatTweeningTest`.
- Remplacer le `Timer` par des champs (durée, temps écoulé, fini). Le dépassement d'un tour passe au suivant pour les trois boucles et pour la moitié de `DirectMirrored`/`DirectReversed`, y compris quand un seul `update` traverse plusieurs tours (parité des tours pour l'aller-retour). Durée nulle en boucle : pas de boucle infinie ni de NaN.
- Ajouter `overshoot()` (secondes du dernier `update` passées après la fin, 0 tant qu'il n'est pas fini) et `isEndless()` (option en boucle).
- Le reste du comportement ne change pas (les tests existants passent tels quels).
- Tests : d'abord ceux qui reproduisent le bug (100 tours en pas qui ne divisent pas la durée : même valeur que le temps total modulo la durée, pour les trois boucles), puis moitié d'un aller-retour, pas de plusieurs tours, durée nulle, `overshoot`.

### 2. `Scheduler` et `ScheduledAction`
- Fichiers : package `scheduling` (`package-info.java` `@API(EXPERIMENTAL)`), `module-info.java` (export et liste des packages `EXPERIMENTAL` de sa Javadoc, vérifiés par `ApiStatusTest`).
- `Scheduler()` (avancé par `update(float)` seulement) et `Scheduler(IClock)`. `update()` : delta de l'horloge si elle a avancé, une fois par tick, `IllegalStateException` sans horloge. `update(float)` avance toujours.
- `after(double secondes, Runnable)`, `every(double secondes, Runnable)` : rendent un `ScheduledAction`. Secondes négatives, NaN ou infinies refusées ; période de `every` > 0.
- `cancelAll()`, `size()`, `actions()` (copie en lecture seule, pour le debug et les tests).
- `ScheduledAction` : `cancel()` (faux si déjà finie), `isPending()`, `remaining()` (secondes ; `NaN` pour un tween ou une séquence), `named(String)`, `name()`.
- Règles : une action demandée pendant un `update` attend au moins le suivant ; les actions dues s'exécutent par échéance, puis par ordre de demande ; tweens et séquences ensuite, dans l'ordre de leur départ. Une action peut en demander, en annuler, tout annuler : ce qui est annulé avant son tour n'est pas appelé. `update` appelé depuis une action : `IllegalStateException`. Temps cumulé en `double`. Aucune allocation par tick quand rien n'est dû.
- Tests (`SchedulerTest`) : chaque règle ci-dessus, exception dans une action (retirée, les autres intactes au tick suivant), rattrapage de `every`, horloge en pause, second appel du même tick.

### 3. `Sequence` et tweens
- `scheduler.play(Tweening<T>, Consumer<T> valeur)` et `play(tween, valeur, Runnable fin)` : avance le tween, donne sa valeur à chaque `update`, la dernière étant la valeur finale, puis appelle `fin`. Un tween en boucle se joue jusqu'à `cancel()`.
- `scheduler.sequence()` rend une `Sequence` : `delay(secondes)`, `run(Runnable)`, `play(tween, valeur)`, puis `start()` qui rend un `ScheduledAction`. **Pas de `wait`** : `wait(1)` appellerait `Object.wait(long)`.
- Le dépassement d'une étape passe à la suivante, plusieurs étapes peuvent finir dans un `update`. Un tween en boucle dans une séquence, un ajout d'étape ou un second `start()` après le départ : refusés avec un message clair. `cancel()` arrête la séquence sans finir le tween en cours.
- Tests (`SequenceTest`) : enchaînement exact sur des pas irréguliers, étapes multiples dans un tick, annulation au milieu et depuis une étape, refus, tween seul avec rappel de fin.

### 4. `Cooldown`
- `Cooldown(float secondes)` (horloge du jeu du moteur du thread) et `Cooldown(float secondes, IClock)`.
- `isReady()`, `tryUse()` (vrai et relance si prêt), `start()` (relance toujours), `reset()` (prêt), `remaining()`, `progress()` (0 au départ de la recharge, 1 prêt), `setDuration` (agit à la prochaine recharge).
- Tests (`CooldownTest`, petite `IClock` manuelle) : prêt au départ, usage refusé pendant la recharge, progression, pause, horloge fille au ralenti, changement de durée, durée nulle.

### 5. `Phases`, scène, suppression de `Timer`
- `Phases<E extends Enum<E>>` : `phase(E)` rend la phase à configurer (`onEnter(Runnable)`, `onUpdate(IPhaseUpdate)` avec `update(float secondes)`, `onExit(Runnable)` ; un second appel remplace), `go(E)`, `current()` (`null` avant le premier `go`), `is(E)`, `elapsed()` (secondes dans la phase), `scheduler()` (celui de la phase courante, `IllegalStateException` sans phase), `update(float)`, `cancel()` (décision 5 : plus de phase, sans `onExit`).
- Règles : `go` vers la phase courante la quitte et y rentre ; ordre `onExit`, planificateur vidé, `onEnter` ; un `go` dans `onExit` remplace la cible, dans `onEnter` il enchaîne ; plus de 100 changements d'affilée = `IllegalStateException` qui nomme les deux dernières phases. Dans un `update` : planificateur de la phase, puis `onUpdate` ; si la phase a changé, l'`onUpdate` de la nouvelle attend le tick suivant.
- `Scene.scheduler()` et `Scene.phases(Class<E>)` (`public final`, créés au premier appel, une instance de `Phases` par enum). `updateByManager()` les avance avant `update()`, seulement une fois la scène chargée. `unloadByManager()` les annule avant `unload()` ; ce qui est demandé ensuite n'est jamais exécuté. Une scène de chargement suit le même chemin : annuler aussi avant `loadingScene.unload()`.
- `WaveFunctionCollapse2D` : `scheduler().every(0.33, …)`, qui n'avance la génération que si elle n'est ni finie ni immédiate. Puis supprimer `utils/Timer.java` et `TimerTest`, et mettre à jour les `package-info` et Javadoc qui citent les « timers » (`utils`, `IClock`).
- Tests : `PhasesTest` (toutes les règles, sans GL) ; scène avec le kit (`mightylib-test`, `TestEngine`) : action jouée malgré un `update()` sans `super`, rien en pause, rien pendant le chargement, rien après un changement de scène demandé depuis une phase, `onExit` non appelé.

### 6. Entités et debug
- `Entity.scheduler()` (`public final`, créé au premier appel) : `EntityWorld.updateEntity` l'avance avant les composants par `update(float)` ; une exception suit `fail(entity, "scheduler", e)`. Demandable avant l'entrée dans le monde (attend la première mise à jour). Vidé dès `remove` et de nouveau après les `onRemoved`, retrait avant l'entrée compris ; une action qui retire son entité arrête les suivantes.
- Commande `scheduler` (`SchedulerGenCom`, `DEV`, inscrite dans `ListGeneralCommand`) : actions en attente de la scène ciblée (nom, sorte, temps restant), phase courante de chaque enum, son temps et ses actions ; `data` en JSON ; scène en chargement : message clair. `entities info` : mêmes données pour l'entité, rien si elle n'a pas de planificateur.
- Tests : `EntitySchedulerTest` (ordre, zone active, monde en pause, retraits, retour dans un monde, exception), `SchedulerGenComTest`, `EntitiesGenComTest` complété.

### 7. Manuel, documents, vérifications finales
- Exemple `manual/examples/…/DuelPhases.java` et `DuelPhasesTest` (sans GL) : trois phases, une séquence avec un tween, une recharge, une action d'entité. Page `manual/en/guides/scheduling.md` (gabarit de `docs/manuel.md`), liens depuis `guides/index.md`, `game-time.md`, `entities.md` et `concepts/scene-life-cycle.md`. Pas de traduction : elle se fait en lot.
- Documents listés plus bas, puis suite complète, vérification en jeu, `python tools/manual.py build`, `python tools/coverage.py` (plancher relevé si besoin), `python tools/install.py`.
- En jeu (prévenir l'utilisateur) : `python tools/scenario.py "scene WaveFunctionCollapse2D" wait-loaded "?scheduler" "time pause" "?scheduler" "time resume"`, plus `leakcheck WaveFunctionCollapse2D`. Le temps restant ne bouge pas en pause.

## Démo
Pas de scène ni de zone nouvelle (décision 12). `WaveFunctionCollapse2D` garde son rythme de 0,33 s ; en pause du jeu, la génération s'arrête, comme avant.

## Documents à mettre à jour à la fin
- `docs/architecture/actions-differees.md` (nouveau : planificateur, séquences, phases, recharge) et sa ligne dans `index.md` ; `temps.md` (retirer `Timer`), `scenes.md` (ordre du tick, annulation), `entites.md`, `api-publique.md` si le package y est listé.
- `docs/decisions.md` : un planificateur par propriétaire ; `go()` à la fin du rappel ; `onExit` non appelé au déchargement ; phases séparées d'`AnimationStateMachine`.
- `docs/debug-tools.md` (commande `scheduler`, `entities info`), `docs/tests.md` (ligne `utils/Timer` retirée, tests ajoutés).
- `docs/limites.md` : voir « Hors périmètre ».
- `docs/current.md` : retirer l'objectif « Actions différées, séquences et phases » et adapter l'introduction du point ; l'objectif « Scène de démo à deux joueurs » reste.
- `C:\Autres\Projet\Dualz\docs\notes-moteur.md` (section « Temps et phases » à créer) et `C:\Autres\Projet\historia-vision-stone\docs\notes-moteur.md` (section « Temps du jeu ») : ce que chaque jeu peut utiliser, marqué « (moteur, branche `feature/scheduler-phases`) ».
- Supprimer ce plan (discussion B).

## Hors périmètre
- Sauvegarder les actions en attente, planificateur Java ouvert aux scripts Lua : `docs/limites.md`, « si un jeu le demande ».
- Changer de phase depuis la console : `docs/limites.md`, même condition.
- Coroutines : déjà dans `docs/limites.md`. Pile de scènes, volets, flash minuté par sprite : déjà dans `docs/later.md`.
- Timeline éditable : non prévue.
- Touche tenue et inactivité (point 9 de Dualz) : reste noté dans les besoins de Dualz.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 6 : Opus 5.6, effort `high` (API publique durable, réentrance et annulations délicates).
- Discussion A, étape 7 : Sonnet 5.6, effort `medium` (manuel et documents à partir d'un code fini).
- Discussion B (`/pr-ml`) : Opus 5.6, effort `high` (relire un gros diff au regard des règles d'annulation et d'ordre).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/actions-differees-phases.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/scheduler-phases`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`WaveFunctionCollapse2D` : une tuile toutes les 0,33 s environ, arrêt avec `time pause`, Entrée pour la génération immédiate, Tab pour recommencer ; `GUIWidgets2D` et `Menu2D` : tweens en boucle sans saut visible). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/scheduler-phases`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Étapes 1 à 6 : faites, un commit chacune
Écarts au plan :
- `Phase` (la phase rendue par `Phases.phase`) et `IPhaseUpdate` sont des types publics du package ; `Cooldown.duration()` lit la durée réglée.
- La commande lit la sorte d'une action, l'enum des phases et les phases d'une scène par deux classes d'accès internes (`scheduling.internal.SchedulingAccess`, `scenes.internal.ScenesAccess`), le planificateur d'une entité par `EntitiesAccess.entityState()`.
- Les tests de scène demandent une fenêtre cachée : `SceneSchedulerGLTest` du kit (commande `scheduler` sur une scène et pendant un chargement comprise) ; `SchedulerGenComTest` couvre la réponse de la commande, sans scène.
- Bug trouvé en route et corrigé à la demande de l'utilisateur : un tween aller-retour réinitialisé (`initTwoValue`, `initRangeValue`) ne rejouait que son retour ; l'initialisation remet le sens à zéro (`FloatTweeningTest`).

Vérifié : les tests de chaque système touché après son étape ; `tools/analyse.py` après l'étape 6, ses deux remarques sur le code nouveau corrigées ensuite (analyse à relancer une fois à la fin).

### Étape 7 : faite
Manuel (guide `guides/scheduling.md` ajouté à la navigation de `tools/manual.py`, exemple `DuelPhases` et son test), documents, notes de Dualz et d'Historia (écrites dans leurs dépôts, non commitées).

Écart au plan : l'étape 7 a été faite avec le modèle des étapes 1 à 6, l'utilisateur ayant demandé de continuer.

Vérifié, une fois, sur le commit `b4e4e257` (les commits suivants ne touchent que le guide et ce bilan) :
- suite complète du réacteur, tests GL compris, par `python tools/coverage.py` (`mvn -P coverage test`) : 5 211 tests, 0 échec, 24 ignorés (20 de bancs, 3 qui écrivent les données du manuel, 1 de `PlayerInputsTest`) ; 91 % des lignes, plancher inchangé (il se relève d'après le CI) ;
- `python tools/analyse.py` : rien sur le code nouveau ;
- `python -m unittest discover -s tools/tests` : 216 tests passés ;
- `python tools/manual.py build` : trois liens vers l'API du guide corrigés, puis construction réussie des deux langues ;
- en jeu, `WaveFunctionCollapse2D` : `scheduler` montre `wave-step`, son temps restant est figé en pause (0,299 s avant et après une seconde) et repart à la reprise ; `leakcheck` sans fuite, 0 ERROR, 0 WARNING ;
- `python tools/install.py`.

### À vérifier à la main
- `WaveFunctionCollapse2D` : une tuile toutes les 0,33 s environ, arrêt avec `time pause`, Entrée pour la génération immédiate, Tab pour recommencer.
- `GUIWidgets2D` et `Menu2D` : tweens en boucle sans saut visible.
