# Interruption du thread de la boucle et attentes non annulables

**Statut** : validé.

Décisions prises :
- Une interruption du thread de la boucle (`EngineLoop`, lancée par `MainLoop.run`) arrête **toute la boucle** : chaque moteur s'arrête proprement, comme à une fermeture ; `run` remet le drapeau d'interruption en rendant la main.
- Les moteurs arrêtés par l'interruption rendent un nouveau code **`ListError.INTERRUPTED`** (8), qui n'est pas une erreur (pas d'ERROR « Exit with error »).
- La boucle écrit une ligne **INFO** quand elle voit l'interruption (pas un problème : rien pour le canal des problèmes ni pour le kit).
- Les attentes du thread principal qu'on ne doit pas annuler (`Engine.shutdown` : écritures du joueur, workers ; `Resources.load`, chargement synchrone) sont **non annulables** : drapeau noté et effacé au début, remis à la fin (modèle de Goetz).

## Pour démarrer
- Lire : `docs/architecture.md`, sections « Boucle (`MainLoop.run`) » et « Threads » (arrêt des workers, pool) ; `docs/bonnes-pratiques.md`, point 9 ; `docs/later.md`, section Fenêtres, ligne « Sommeil interrompu de la boucle ».
- Branche de sujet : `fix/drapeaux-threads` (créée depuis `dev`).
- Compiler et tester avec les commandes de `CLAUDE.md` (`compile`, puis `test`, `-pl mightylib -am` pour aller vite, puis tout) ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
- `mightylib/.../main/EngineLoop.java` (package-private) : boucle d'un thread. `run()` fait des `turn()` tant qu'il reste un moteur ajouté ou en cours ; `turn()` = `setUpAdded()`, puis `step` de chaque `Running`, puis sommeil (`ISleeper`, remplacé dans les tests) de 0,7 du pas le plus proche. `finish(engine, status)` appelle `entry.shutdown(status)` puis complète le futur. **Défaut** : l'`InterruptedException` du sommeil est attrapée par un WARNING « Main loop sleep interrupted » et la boucle continue, sans remettre le drapeau (contraire au point 9 de `bonnes-pratiques.md`). Une interruption reçue pendant un pas (hors sommeil) n'est vue qu'au prochain sommeil, qu'une boucle chargée peut ne jamais faire (`milliseconds > 1`).
- `MainLoop.java` : `run(config|engine)` crée la boucle (`System::nanoTime`, `Thread::sleep`), y lance le moteur, rend `exit.join()` ; `launch` ajoute un moteur à la boucle du thread ; `EngineEntry` (`isStopped`, `exitStatus`, `shutdown` → `Engine.shutdown`).
- `Engine.shutdown(int status)` → `release(status)` : attentes bornées qui réagissent à l'interruption : `PlayerData.shutdown` (`awaitPending` : `timedWait`, sort en remettant le drapeau), `workers.stop()` (`Workers.stop` : `lock.wait`, sur interruption interrompt et abandonne tout de suite), `FileChangeDetector` (`join`), `EngineProcess.awaitPool`. Avec un drapeau déjà levé, chacune sort aussitôt : écritures du joueur perdues (ERROR « still not written »), tâches interrompues. Même risque hors boucle : le kit ferme un moteur sur le thread du test, que JUnit peut avoir interrompu (`@Timeout`). Fin de `release` : `status != NO_ERROR` → ERROR « Exit with error <code> ».
- `Resources.load()` (public, appelé par `Engine` au setup, l. ~843, et par des tests) : boucle `process(-1)` + `Thread.sleep(1)` jusqu'à `finishedCurrentLoading()` ; sur interruption, remet le drapeau et **sort** (`break`) puis `finishLoading()` : chargement initial incomplet.
- `ListError` : codes `NO_ERROR` (0) à `UNCAUGHT_EXCEPTION` (7).
- Les 14 autres `catch (InterruptedException)` de la bibliothèque, du kit et de la démo remettent déjà le drapeau (threads dédiés : console, serveur de debug, surveillance des fichiers, réseau, `SceneHistory`) : rien à changer.
- Tests existants : `EngineLoopTest` (fausses entrées, horloge et `ISleeper` factices), `HeadlessEngineTest` (boucle avec une `ILoopEntry` ; arrêt qui attend les écritures du joueur : écriture lente, bloquée au-delà du délai), `HeadlessTestEngineTest` (kit, fermeture), `PlayerDataTest` (`awaitPending`), `WorkersTest` (arrêt).
- Ailleurs : les boucles de jeu en Java avalent souvent l'interruption (`catch` vide autour de `Thread.sleep`) ; la règle reconnue (Goetz, « Dealing with InterruptedException » ; règle `InterruptedInCatchBlock` d'Error Prone) : le code qui ne possède pas le thread remet le drapeau ; une opération non annulable note l'interruption, va au bout, puis remet le drapeau. `MainLoop.run` tourne sur le thread de l'application : il ne le possède pas.

## Décisions
1. Interruption vue par la boucle = arrêt de toute la boucle. Vue à trois endroits : début de `turn()` (`Thread.interrupted()`), après le pas de chaque moteur (`thread.isInterrupted()`, sans effacer : les moteurs suivants ne font pas leur pas de ce tour), et dans le `catch` du sommeil.
2. Arrêt par interruption (`stopAll`) : une ligne INFO `engine` « Main loop interrupted: stopping its N engine(s) » (une seule fois), drapeau effacé (`Thread.interrupted()`) pendant les arrêts, `finish(engine, ListError.INTERRUPTED)` pour chaque moteur en cours, dans l'ordre ; les moteurs ajoutés pas encore préparés ont leur futur complété par `INTERRUPTED` **sans setup**.
3. Une fois interrompue, la boucle ne prépare plus aucun moteur : un moteur ajouté pendant les arrêts (crochet `onShutdown` qui appelle `launch`) est complété par `INTERRUPTED` sans setup. La boucle finit dès qu'elle est vide.
4. `run()` remet le drapeau dans son `finally` si une interruption a été vue (même si une exception sort). Un drapeau levé avant `run` : le premier tour voit l'interruption avant tout setup, `run` rend `INTERRUPTED` sans avoir préparé le moteur.
5. Un moteur déjà arrêté avant l'interruption garde son code (fenêtre fermée, `exit(status)`, exception).
6. `ListError.INTERRUPTED = 8` (commentaire : arrêt demandé par l'interruption du thread de la boucle, pas une erreur). `Engine.release` : ERROR « Exit with error » seulement pour un code autre que `NO_ERROR` et `INTERRUPTED` ; pour `INTERRUPTED`, INFO « Exit after an interruption of the thread ». Le mode strict (`LIFECYCLE_HOOK_FAIL`) ne change que `NO_ERROR`, comme aujourd'hui.
7. `Engine.shutdown` non annulable : `boolean interrupted = Thread.interrupted()` au tout début, remis dans le `finally` le plus extérieur. Une interruption reçue **pendant** l'arrêt garde son effet actuel (ses attentes bornées s'arrêtent, chacune remet le drapeau) : on ne la diffère pas.
8. `Resources.load` non annulable : sur `InterruptedException` du `sleep(1)`, noter et continuer jusqu'au chargement fini, puis remettre le drapeau ; un drapeau levé à l'entrée est effacé et remis à la fin de la même façon (sinon chaque `sleep` lèverait tout de suite).
9. Le WARNING « Main loop sleep interrupted » disparaît.

## Étapes
1. **Plan** : commit de ce fichier tel quel.
2. **Attentes non annulables** (`Engine.shutdown`, `Resources.load`) — peut être fusionnée seule.
   - `Engine.shutdown` (décision 7), `Resources.load` (décision 8), commentaires `//` en anglais qui disent pourquoi.
   - Tests :
     - `HeadlessEngineTest` : drapeau levé sur le thread avant l'arrêt d'un moteur sans fenêtre dont une écriture du joueur est lente (modèle du test « écriture lente terminée ») → écriture faite, aucune ERROR, drapeau levé après `shutdown` (l'effacer à la fin du test : `Thread.interrupted()` dans un `finally`, sinon il fuit vers le test suivant du thread).
     - `Resources.load` : dans la classe qui charge déjà sans GL (`AnimationTest`/`AnimationResources`, ou `ResourcesEngineBatchTest`), drapeau levé avant `load()` → tout est chargé, drapeau levé après.
     - Kit, `HeadlessTestEngineTest` : thread du test interrompu, écriture lente du joueur, fermeture du moteur → fichier écrit, aucun problème, drapeau gardé (effacé dans un `finally`).
3. **Interruption de la boucle** (`EngineLoop`, `ListError`, `Engine.release`, Javadoc de `MainLoop.run`/`launch`).
   - Décisions 1 à 6 et 9. Javadoc publique : `ListError.INTERRUPTED` (Javadoc courte, type exporté), `MainLoop.run` : « an interruption of the thread stops every engine of the loop (ListError.INTERRUPTED); the interrupted status is set again when run returns », et `@return` complété ; `launch` : le futur d'un moteur arrêté ou jamais préparé à cause d'une interruption est complété par `INTERRUPTED`.
   - Tests `EngineLoopTest` (fausses entrées ; la `FakeEntry` note `Thread.currentThread().isInterrupted()` dans son `shutdown`) :
     - le `ISleeper` lève `InterruptedException` → toutes les entrées arrêtées avec `INTERRUPTED`, drapeau effacé pendant chaque `shutdown`, drapeau levé après `run`, une seule ligne INFO, aucun WARNING (écouteur du journal) ;
     - le `tick` d'une entrée A interrompt le thread → B ne fait pas son pas de ce tour, A et B arrêtées avec `INTERRUPTED` ;
     - entrée ajoutée pas encore préparée → futur `INTERRUPTED`, `setup` jamais appelé ; entrée ajoutée par le `shutdown` d'une autre → idem ;
     - drapeau levé avant `run` → aucun setup, `INTERRUPTED`, drapeau levé après ;
     - entrée arrêtée avant l'interruption → garde son code ;
     - chaque test efface le drapeau dans un `finally`.
   - `HeadlessEngineTest` (boucle avec un vrai `Engine` sans fenêtre, s'il en a un cas) ou test du code de sortie : `Engine.shutdown(INTERRUPTED)` → INFO, aucune ERROR « Exit with error ».
   - Vérification en jeu (régression seulement, une interruption ne se provoque pas par commande) : `python tools/scenario.py "scene TwoEnginesScene" wait-loaded "input L" "sleep:2" "?engines"` puis fermeture normale : aucune ERROR, deux moteurs arrêtés sans erreur.
4. **Documents** (voir plus bas), sans supprimer ce plan.

## Démo
Aucune scène : rien de visible, l'interruption ne se provoque pas depuis le jeu. Les tests sans GL couvrent le comportement.

## Documents à mettre à jour à la fin
- `architecture.md`, « Boucle (`MainLoop.run`) » : interruption du thread = arrêt de toute la boucle (`INTERRUPTED`, moteurs pas encore préparés jamais préparés, drapeau remis par `run`) ; « Threads » ou « Données du joueur » : arrêt d'un moteur et `Resources.load` non annulables (drapeau noté, remis à la fin).
- `decisions.md` : une ligne « Interruption : demande d'arrêt de la boucle ; attentes de l'arrêt non annulables » avec le pourquoi (le thread appartient à l'application ; sauvegardes du joueur jamais perdues à cause d'un drapeau déjà levé).
- `bonnes-pratiques.md`, point 9, et `CLAUDE.md` (Conventions, ligne `InterruptedException`) : « remettre le drapeau et s'arrêter ; une attente qu'on ne doit pas abandonner (arrêt d'un moteur, chargement synchrone) note l'interruption, va au bout, puis remet le drapeau ».
- `CLAUDE.md`, liste des tests : `EngineLoopTest` (interruption : arrêt de tous, moteurs pas préparés, drapeau remis), `HeadlessEngineTest` (arrêt après une interruption : écritures faites, drapeau remis), `HeadlessTestEngineTest` (fermeture d'un moteur du kit sur un thread interrompu), test de `Resources.load` interrompu.
- `later.md` : supprimer la ligne « Sommeil interrompu de la boucle », et ajouter à sa place (section Fenêtres) : « **Arrêt par signal** : Ctrl+C ou SIGTERM lancent les crochets d'arrêt de la JVM sans interrompre la boucle, et la JVM s'arrête à leur fin : les moteurs ne s'arrêtent pas proprement (écritures du joueur, journal, ressources). Cible : un crochet d'arrêt du moteur qui interrompt le thread de chaque boucle (arrêt de toute la boucle, `ListError.INTERRUPTED`) et attend sa fin, borné ; à décider : crochet installé par le moteur ou par l'application, délai, Windows (fermeture de la console, `CTRL_CLOSE_EVENT` limité à ~5 s), comportement du kit. »
- `current.md` : rien (le sujet n'y était pas).
- Supprimer ce plan (discussion B).

## Hors périmètre
- `network` non sûr entre threads (`later.md`, Réseau) : à reprendre avec le réseau.
- Arrêt par signal (Ctrl+C, SIGTERM) : noté dans `later.md` à la dernière étape (voir « Documents à mettre à jour »). Il reposera sur l'arrêt par interruption de ce plan.
- Serveur sans fenêtre et sa demande d'arrêt commune (`later.md`, Réseau et serveur dédié).

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 3 : Claude Opus 5.5, effort `high` (sémantique de concurrence délicate, peu de code mais des cas limites : drapeau entre les pas, moteurs ajoutés pendant l'arrêt, tests qui ne doivent pas faire fuir le drapeau).
- Discussion A, étape 4 (documents) : Claude Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `medium` (diff court, relecture des cas limites au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/interruption-boucle.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `fix/drapeaux-threads`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (aucune interruption provocable en jeu : relancer la démo, `TwoEnginesScene` puis L, fermer les deux fenêtres, aucune ERROR). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

## Bilan
- **Fait** : étape 1 (plan commité), étape 2 (`Engine.shutdown` et `Resources.load` non annulables, décisions 7 et 8), étape 3 (`EngineLoop` arrête toute la boucle sur interruption, `ListError.INTERRUPTED` = 8, INFO « Exit after an interruption of the thread » au lieu de l'ERROR, Javadoc de `ListError.INTERRUPTED`, `MainLoop.run` et `launch`, Javadoc de `Resources.load` ; décisions 1 à 6 et 9), étape 4 (documents ; ce plan gardé).
- **Écarts au plan** :
  - L'interruption est aussi vue **avant chaque pas** (et non seulement après) : couvre une interruption levée par un setup du même tour (ex. `Resources.load` qui remet le drapeau), avant que le premier moteur ne fasse son pas ; après le pas du dernier moteur, une vérification avant le sommeil garde le cas d'une boucle chargée qui ne dort jamais.
  - Ordre de `stopAll` : moteurs en cours d'abord, puis moteurs ajoutés non préparés (y compris ceux ajoutés par un arrêt) ; drapeau effacé avant chaque arrêt (une interruption reçue pendant un arrêt ne change rien : la boucle s'arrête déjà).
  - Commande de vérification en jeu : `input key L` (et non `input L`, refusée : « Unknown action »).
- **Vérifié** :
  - `mvn -o -q test` complet : 2270 tests, aucun échec.
  - Les nouveaux tests de l'étape 2 (`HeadlessEngineTest`, `ResourcesEngineBatchTest`) échouent sans le correctif (vérifié en retirant temporairement les sources principales).
  - Tests ajoutés : `EngineLoopTest` (5 cas d'interruption, drapeau effacé à la fin de chaque test), `HeadlessEngineTest` (arrêt sur un thread interrompu, moteur réel arrêté par l'interruption de sa boucle : INFO, aucune ERROR), `HeadlessTestEngineTest` (fermeture du kit sur un thread interrompu), `ResourcesEngineBatchTest` (`load` interrompu).
  - En jeu : `python tools/scenario.py "scene TwoEnginesScene" wait-loaded "input key L" "sleep:2" "?engines"` : deux moteurs, aucun problème, arrêt sans ERROR ni WARNING.
- **À vérifier à la main** (aucune interruption provocable en jeu) : lancer la démo, `TwoEnginesScene`, L, fermer les deux fenêtres : aucune ERROR dans le journal.

### Discussion B — relecture, PR, fusion (`/pr-ml fix/drapeaux-threads`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan » : démo, `TwoEnginesScene`, L, fermeture des deux fenêtres sans ERROR.
