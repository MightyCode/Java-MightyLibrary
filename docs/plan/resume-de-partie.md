# Résumé d'une partie (`summary`)

**Statut : validé (2026-12-29). À implémenter après la fusion de `feature/replays` dans `dev`.**

Premier objectif de `docs/current.md` (« Sauvegardes de partie », « Résumé libre »). Les deux suivants (cartes modifiées et Lua, test d'acceptation) ont leur propre plan.

But : un menu des parties montre date, temps de jeu, version et valeurs du jeu de chaque emplacement sans charger la partie, et « Continuer » reprend la plus récente, même quand l'arrêt écrit dans un emplacement à part.

## Pour démarrer
- **Prérequis** : `git log dev` contient la fusion de `feature/replays`. Sinon, s'arrêter et le dire à l'utilisateur.
- Lire `docs/architecture/sauvegardes.md`, `docs/architecture/temps.md` (horloges, pauses nommées), `docs/architecture/donnees-joueur.md` (« Fichier sûr »), le fichier d'architecture des replays, `docs/decisions.md` (« Sauvegardes de partie »), les points 7, 14 et 16 de `docs/bonnes-pratiques.md`, `demo/CLAUDE.md`, `docs/manuel.md` (« Exemples et liens »).
- Branche de sujet : `feature/save-summary`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
- Package `mightylib/…/saves` : `GameSaves` (emplacements, partie en cours), `GameSave` (une partie), `SaveSection`, `SavedValues`, `SaveResult`, `SaveReading` (versions, conversions, objets), `SaveFormat` (`CHECK` du `SafeFile`), `internal/SavesAccess`.
- Le fichier a déjà une clé `"summary": {}`, exigée par `GameSave.FromJson`, toujours écrite vide : la remplir ne change pas le numéro de format. Un résumé vide (parties de développement) reste lisible.
- `GameSaves.write(slot, replace, move)` appelle `beforeWrite` (`Engine.completeSave` : `Scene.onSaving` des scènes, puis crochets des plugins), puis écrit `toJson()`. L'écriture à l'arrêt passe par la même méthode.
- `Engine.projectVersion()` (`ProjectVersion`, `isKnown()`, `full()`). `GameTime.realDeltaTime()`, `game().isPaused()` ; un tick = `MainLoop.tickActivated` (`time().tick`, puis `engine.update()`), commun à la boucle et au kit de test.
- `GameSaves.read` (tout thread) analyse le JSON plusieurs fois (`IContentCheck.JSON`, `SaveFormat.CHECK`, `SaveReading`) et lance conversions et objets du jeu. Rien ne lit une partie sans eux.
- Mesure (org.json seul, une analyse, un thread, ordre de grandeur) : 3 à 4 ms pour 10 à 60 Ko, 8 à 20 ms pour 500 Ko (5 000 états), environ 20 ms pour 2 Mo.
- `load("auto")` joue la partie dans l'emplacement `auto` : les `write()` suivants y vont aussi, plus dans l'emplacement d'origine.
- `isKeptAtExit` : modèle de « cet emplacement tient une partie à ne pas écraser » (`TOO_RECENT`, `FAILED`, refus du système).
- Replays : pendant une relecture, une autre partie remplace la partie en cours (`SavesAccess.replace`, puis `restore`), et chaque tick a la durée réelle enregistrée ; rien n'est écrit chez le joueur.
- Tests de la zone : `GameSaveTest`, `GameSavesTest` (`GameSavesTestAccess`), `SaveOnExitTest`, `SavesGenComTest`, `ReadSaveTest`, `SaveSlots2DTest`, `SmokeCases` (`slots`, `versions`), `LeverRoomTest`, et ceux des replays.
- Boîtes `docs/manques-moteur.md` d'Historia et de Dualz : vides au moment du plan, rien à ranger ni à supprimer.

## Décisions
1. **Résumé dans le fichier de la partie**, pas dans un fichier ni un index à côté : rien ne peut se contredire (copie, effacement, synchronisation).
2. **Lu sur les workers, sans conversion ni code du jeu.** Un menu ne peut donc pas annoncer `FAILED` (connu au `load`) ; les valeurs lues sont celles de la version qui a écrit, une clé absente rend le défaut.
3. **Une partie `TOO_RECENT` par une section** montre quand même son résumé ; par le format du fichier, non.
4. **Un résumé mal formé n'abîme jamais une partie** : champ d'un mauvais type = absent, WARNING. Il ne fait qu'informer.
5. **Temps de jeu** : temps réel tant qu'une partie est en cours et que l'horloge du jeu n'est pas en pause ; ralenti et arrêt sur image comptés à vitesse réelle ; un tick compte au plus 1 s (mise en veille), et non `maxGameDelta` (4 ticks), qui ferait retarder le compteur d'un jeu qui rame. Gardé par la partie : une version plus ancienne rechargée rend son temps.
6. **Le jeu peut corriger le temps** (`setPlayTime`) et arrêter le compte (`GameSaves.setPlayTimeCounted(false)` : menu qui garde une partie en cours, jeu qui n'en veut pas).
7. **Le moteur remplit date, version et emplacement avant `onSaving`** ; la scène puis les plugins ajoutent, changent ou retirent la date et la version (`null`).
8. **Valeurs par espace de noms** (`summary().values("historia")`, un `SavedValues`), comme les sections : un mod n'écrase pas le jeu. Celles d'un mod retiré restent.
9. **Date** : `java.time.Instant`, en texte ISO 8601 (UTC) dans le fichier ; pas la date du fichier, qu'une synchronisation change. Mise en forme et langue : au jeu.
10. **« Continuer » depuis un emplacement à part** : le résumé retient l'emplacement où la partie était jouée (`summary().slot()`), et `load("auto", "slot1")` lit `auto` mais joue dans `slot1`. La première écriture est une écriture ordinaire de `slot1` : son ancienne version devient la copie `.bak`.
11. **Identifiant de partie** (`id`, UUID tiré à la création, gardé par les copies), conséquence de 10 : si le joueur a effacé `slot1` et y a commencé une autre partie, reprendre l'ancien `auto` l'écraserait. `load(lu, joué)` refuse donc un emplacement joué qui tient une autre partie. L'UUID ne vient pas des flux du hasard du jeu.
12. **Liste lue par un objet qui se remplit** (`SlotList`), sans future à gérer dans un menu ; un instantané, relu en rappelant `readList()`.
13. **Pas de cache d'office** : seulement si la mesure de l'étape 3 le justifie, après l'avoir montrée à l'utilisateur.
14. **Image de la partie : plus tard**, si un jeu le demande ; l'ajouter ne cassera aucun fichier.

## Étapes (un commit chacune ; à fusionner ensemble)

### 1. Résumé écrit, relu, temps de jeu compté
- `SaveSummary` (`final`, package `saves`) : `slot()` (`null` avant la première écriture), `date()` / `setDate(Instant)`, `gameVersion()` / `setGameVersion(String)`, `playTime()` / `setPlayTime(double)` (secondes, fini et positif ou nul, sinon `IllegalArgumentException`), `values(espace)` (créé au premier appel, espace vérifié comme une section). `id` réservé au package.
- `GameSave.summary()` ; `toJson` et `FromJson` : `{"id": "…", "slot": "slot1", "date": "2026-12-29T15:04:05Z", "playTime": 1234.5, "version": "1.2.0", "values": {"historia": {…}}}`, champs absents omis. `id` absent à la lecture : un nouveau, en mémoire. Lecture tolérante (décision 4) : elle tourne dans `SaveFormat.CHECK`, donc un seul WARNING par lecture, pas un par analyse.
- `GameSaves.write(…)` remplit date, version (si `isKnown()`) et emplacement (celui où la partie sera jouée après l'écriture : `writeAs` le nouveau, `writeCopy` et l'arrêt celui en cours) avant `beforeWrite`. Horloge de la date injectable pour les tests (réservée au package). Version donnée par `Engine` à `SavesAccess.create`.
- `setPlayTimeCounted(boolean)`, `isPlayTimeCounted()` (vrai par défaut) ; `SavesAccess.tick(saves, secondes réelles)` appelé par `MainLoop.tickActivated` après l'avance du temps et avant `engine.update()`, si l'horloge du jeu n'est pas en pause.
- Vérifier avec les replays : le temps avance dans la partie rejouée, pas dans la vraie, et `setPlayTimeCounted` est rendu à la fin comme les autres réglages.
- Tests : aller-retour, résumé vide, champs d'un mauvais type, ordre moteur puis scène puis plugin (`null` retire), `writeAs`/`writeCopy`/arrêt, écriture ratée ; temps : pause nommée, ralenti, arrêt sur image, tick de 10 s compté 1 s, pas de partie, partie rechargée, compte arrêté ; relecture d'un replay.

### 2. Reprendre une partie dans son emplacement
- `GameSaves.load(String slot, String playedSlot)` ; `load(slot)` = les deux égaux.
- Emplacement joué vide ou même `id` : accepté. Autre `id`, `TOO_RECENT` ou `FAILED` : `IllegalStateException`, rien ne change (même règle que `create` : le joueur décide, le jeu efface ou choisit un autre emplacement). `DAMAGED` : accepté, son contenu part dans `.invalid`. Refus du système : `IOException`.
- Original d'avant une conversion : si le fichier de l'emplacement **joué** attend lui-même une conversion, c'est lui qui est gardé à la première écriture ; l'original du fichier lu n'est pas repris (il reste dans son emplacement).
- Javadoc : effacer une partie, c'est aussi effacer l'emplacement d'arrêt qui en vient (`summary().slot()`), sinon « Continuer » la ferait revenir.
- Tests : chaque cas ci-dessus, `write()` qui va dans `slot1` et sa copie `.bak`, `auto` intact, écriture à l'arrêt qui retourne dans `auto`.

### 3. Liste des parties
- `SlotEntry` (`final`, immuable) : `name()`, `isReady()`, `state()`, `hasSummary()` (`VALID`, `BACKUP`, `TOO_RECENT` par une section), `summary()`, `namespace()`, `problem()`, `failure()` (l'`IOException` du système ou `null`) ; `state()` et `summary()` lèvent une `IllegalStateException` quand il n'y en a pas.
- `SlotList` (`final`, lisible de tout thread, instantanés non modifiables) : `entries()` (noms triés ; vide tant que le dossier n'est pas listé), `isDone()`, `failure()` (dossier illisible), `latest()` → `Optional<SlotEntry>` : la plus récente des parties `VALID` ou `BACKUP` prêtes qui ont une date ; à lire une fois `isDone()`.
- `GameSaves.readList()` : rend la main tout de suite, dossier listé puis fichiers lus sur les workers du moteur (donnés par `SavesAccess.create`), au plus deux tâches à la fois pour ne pas retarder les chargements. `readSummary(slot)` : un seul, bloquant, tout thread, `IOException`.
- Lecture dans `SaveReading` : versions des sections comparées, ni étape ni objet. Les écritures et effacements en attente sont vus, comme par `read`.
- **Mesure** (test ou banc, notée dans le « Bilan ») : 300 parties de 100 états et 100 parties de 5 000 états, avec le code réel. Si une partie coûte nettement plus qu'une analyse, réduire d'abord les analyses répétées de `SaveFormat.CHECK`. Liste encore trop lente (plus d'environ 2 s pour ces cas) : s'arrêter et demander.
- Tests (exécuteur manuel) : liste vide, remplie dans le désordre, chaque état, fichier refusé, dossier illisible, `latest` (sans date, trop récente ignorée, copie), aucune étape ni objet appelé, écriture en attente.

### 4. Commande `saves`
- `saves` : résumé de la partie en cours ; `saves list` : date, temps de jeu et version de chaque emplacement ; `data` : `date`, `playTime`, `version`, `slot` d'origine et `values` (`null` sinon). L'état reste celui de `read` (il voit `FAILED`).
- Tests : `SavesGenComTest`.

### 5. Démo
- `SaveSlots2D`, zone `slots` : date, temps de jeu et version des trois emplacements par `readList()`, valeur du jeu dans le résumé (le compteur) ; touche **C** (si elle est libre) : « Continuer », la plus récente. F6 écrit dans l'emplacement `auto` (`setExitSlot`), et « Continuer » le reprend dans son emplacement ; à la sortie de la scène, `setExitSlot(null)`. Aide et commentaire de classe à jour. Pas de nouvelle scène.
- Tests : `SaveSlots2DTest`, `SmokeCases` (`slots`).
- En jeu (prévenir l'utilisateur) : `scenario.py` sur `scene SaveSlots2D`, écrire, `?saves list`, touche C, `?saves`.

### 6. Exemple du manuel et documents
- `manual/examples` : `SaveMenu` (liste des parties, « Continuer », nouvelle partie, effacer avec l'arrêt qui en vient) et `SaveMenuTest`, sans GL si possible. « Continuer » ne redirige que l'emplacement d'arrêt : une copie faite par le joueur (`writeCopy`) se joue chez elle. La page anglaise attend le test d'acceptation (`current.md`).
- Documents ci-dessous, « Bilan », puis vérifications finales.

## Documents à mettre à jour à la fin
- `docs/architecture/sauvegardes.md` : résumé, temps de jeu, `load` à deux emplacements, `SlotList`, fichier, tests, démo ; `temps.md` et `boucle.md` (une ligne : le tick avance le temps de jeu).
- `docs/debug-tools.md` : commande `saves`.
- `docs/decisions.md` (« Sauvegardes de partie ») : décisions 1, 2, 4, 5, 10 et 11 avec leur pourquoi.
- `docs/limites.md` (« Sauvegardes de partie ») : image dans le résumé, si un jeu le demande (capture réduite en mémoire par `ScreenshotRequests`, PNG en base64, texture faite d'octets, instant choisi par le jeu pour ne pas photographier son menu pause) ; ligne « Emplacement de l'arrêt » relue ; coût de la liste mesuré s'il limite.
- `docs/tests.md` ; plancher de couverture relevé si des tests le permettent.
- `docs/current.md` : objectif « Résumé libre » supprimé, phrase d'introduction (« il manque le résumé… ») corrigée ; la page du manuel et l'écran d'exemple restent au test d'acceptation.
- `docs/notes-moteur.md` d'Historia (« Données du joueur », marqué « (moteur, branche `feature/save-summary`) », demande de réinstaller le moteur) : chronomètre du menu pause = `summary().playTime()`, valeurs de la salle dans `summary().values("historia")`, `readList()`, « Continuer » ; ligne « Pas encore dans le moteur » corrigée. Rien pour Dualz (pas de sauvegarde).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Image dans le résumé : `limites.md`.
- `save.get`/`save.set` en Lua, cartes modifiées, écran d'exemple complet et page du manuel : objectifs suivants de `current.md`.
- Liste des mods qui manquent à une partie : non demandé, non noté.

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A, étapes 1 à 3** : `claude-opus-5-6`, effort `high` (API publique durable, threads, cas de perte de partie).
- **Discussion A, étapes 4 à 6** : `claude-sonnet-5-6`, effort `medium` (commande, démo, exemple et documents sur une API fixée).
- **Discussion B** : `claude-opus-5-6`, effort `high` (relire les cas où une partie pourrait être perdue).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/resume-de-partie.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer » (prérequis compris). Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/save-summary`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, mesures, vérifié et comment, à vérifier à la main par l'utilisateur (`SaveSlots2D`, zone `slots` : écrire dans deux emplacements, F6, fermer la fenêtre, relancer, C reprend la partie de l'arrêt dans son emplacement ; le temps de jeu n'avance pas pendant une pause, commande `time`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/save-summary`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan

### Écarts au plan
- **Départ depuis `feature/replays`**, pas de `dev` (choix de l'utilisateur, 2026-12-29 : la branche n'était pas encore fusionnée), dans le worktree `.claude/worktrees/save-summary`. PR des replays d'abord ; fusionner `dev` ici ensuite.
- **Étape 1, replays** : le temps de jeu et `isPlayTimeCounted` entrent dans `Moment` (rendus avant `init`, avant `launch` et au premier tick : un chargement dure un nombre de ticks variable) et le temps dans `StateProbe` (`playTime`), comme `rejeux.md` le demande pour toute nouvelle horloge. Format des rejeux : 2.
- **Étape 1, écriture ratée** : si `onSaving` ou un objet lève, le résumé en mémoire reprend la date, la version et l'emplacement d'avant. Un disque qui refuse ensuite ne les reprend pas (la prochaine écriture les remplit de nouveau).
- **Étape 3, une seule analyse par lecture** : `read`, `readSummary`, `hasOriginal` et `load` gardent ce que la vérification du fichier a analysé (`SaveContent`), au lieu de l'analyser trois fois ; `IContentCheck.JSON` partage son analyse (`main/internal/WholeJson`). Un emplacement effacé pendant la lecture quitte la liste ; à l'arrêt du moteur, la liste reste inachevée, sans erreur.
- **Étape 4, `SaveSummary.values()`** : lecture publique ajoutée (valeurs par espace de noms, lecture seule, comme `GameSave.sections()`), dont la commande a besoin. Les données du résumé sont dans un objet `summary` (`null` sans résumé), car la clé `slot` nomme déjà l'emplacement dans `saves list`.
- **Étape 5, `latest()` pas utilisé par la démo** : ses scènes partagent un dossier de parties ; `SaveSlots2D.Latest` écarte celles des autres. C relit les résumés à l'appui (bloquant, quatre petits fichiers) : la liste affichée ignore ce qu'écrit la commande `saves` (défaut trouvé en jeu, corrigé, test dans `SmokeCases`).
- **Limite trouvée** : la date change à chaque écriture, donc deux écritures de suite sans jouer remplacent aussi `.bak` (`limites.md`).

### Vérifié
- Suite complète sur `682d3a01f` : 7 160 tests, un échec, `SaveMenuTest.aCopyIsPlayedInItsOwnSlot` (deux écritures datées de la même milliseconde ; le test date maintenant ses fichiers). Après la correction (`299e56bd0`), seulement les tests touchés, tous verts : `SaveMenuTest`, `SaveSlots2DTest`, `SmokeCasesTest`, `DemoScenesSmokeGLTest`, `DemoScenesLenientSmokeGLTest`, `DemoReplaysGLTest`.
- En jeu sur `299e56bd0` (`scenario.py`, deux lancements, ni erreur ni avertissement) : écriture dans deux emplacements, C reprend le dernier écrit ; F6 puis arrêt écrit `auto` ; après relance, C reprend `auto` dans `slot2` ; le temps n'avance pas pendant `time pause` ; le texte des emplacements tient dans sa zone.
- `python tools/manual.py build` sur `299e56bd0` : réussi.
- Pas fait : mesure de la couverture, plancher inchangé.

### À vérifier à la main
- `SaveSlots2D`, zone `slots` : écrire (F5) dans deux emplacements, F6, fermer la fenêtre par sa croix, relancer : C reprend la partie de l'arrêt dans son emplacement. Le scénario arrête le jeu par une commande, pas par la croix.
- Le temps de jeu affiché n'avance pas pendant `time pause`, et repart à `time resume`.

### Mesures
`SlotListBenchTest` (`-Dmightylib.bench=true`), deux tâches à la fois ; « à froid » = première liste de la JVM :

| Cas | Fichier | Liste à froid | Liste ensuite | Une partie |
|---|---|---|---|---|
| 300 parties de 100 états, trois analyses | 12 Kio | 699 ms | 85 ms | 0,51 ms |
| 100 parties de 5 000 états, trois analyses | 654 Kio | 1 152 ms | 923 ms | 20 ms |
| 300 parties de 100 états, **une analyse** | 12 Kio | 615 ms | 59 ms | 0,23 ms |
| 100 parties de 5 000 états, **une analyse** | 654 Kio | 522 ms | 335 ms | 6,5 ms |

Sous la limite de 2 s : pas de cache (décision 13).
