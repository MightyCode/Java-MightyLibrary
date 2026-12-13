# Historique de la console gardé entre les sessions

**Statut** : validé.

Décisions prises :
- Seules les lignes tapées dans la console en jeu (overlay ou fenêtre détachée) entrent dans l'historique ; ni l'entrée standard, ni le serveur TCP, ni la page web, ni les scripts (`exec`). Une saisie simulée dans la console (`input type` puis `ENTER`) compte comme tapée : accepté.
- Fichier `console-history.txt` à la racine du dossier du joueur (`PlayerData`), UTF-8, une commande par ligne, la plus ancienne d'abord.
- Gardé en debug **et** en release (la console n'existe en release que si le jeu donne l'accès aux commandes).
- Un seul réglage : `EngineConfig.setConsoleHistorySize(int)`, défaut 1000 (au lieu de 100) ; 0 = aucun historique, ni en mémoire ni dans le fichier.
- Lignes refusées (commande inconnue, mauvais argument) gardées, comme aujourd'hui en mémoire.
- Plusieurs moteurs sur un même dossier du joueur : le dernier qui écrit écrase l'autre (comme bash par défaut).
- Sous-commandes `console history [nombre]` et `console history clear`, niveau `USER` (le joueur peut effacer son historique en release).
- Commande à secret (mot de passe, jeton) non gardée : pas maintenant (aucune commande du moteur n'en prend), noté dans `later.md`.

## Pour démarrer
- Lire : `docs/architecture.md`, sections **Console** et **Données du joueur** (`PlayerData`) ; `docs/debug-tools.md`, section Commandes (accès en release) ; `manual/en/getting-started/debug-console.md`.
- Branche de sujet depuis `dev` : `feature/historique-console`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- `mightylib/.../inputs/text/CommandLineEditor.java` : saisie d'une ligne et historique en mémoire (`ArrayList<String> history`, `DEFAULT_HISTORY_SIZE = 100`, `historySize = Math.max(1, …)`, `submit` ignore les lignes vides et la répétition de la précédente, ↑/↓ avec brouillon, `getHistory()`). Aussi utilisé par `graphics/gui/TextFieldModel` avec `new CommandLineEditor(1)` (champ de texte : historique inutile, ne pas le changer de comportement).
- `mightylib/.../console/Console.java` : crée l'éditeur dans son constructeur (`new CommandLineEditor()`), créé par le service `CONSOLE` de `main/EnginePlugin` (`ConsoleAccess.console().create(engine, …)`) quand `EngineConfig.isConsoleEnabled()` ; le dossier du joueur existe déjà à ce moment (`Engine` le crée dans son setup avant les services). `Console.type` traite les `ConsoleInput.Request` : `SUBMIT` → `commands.submit(ligne, source)` ; c'est la seule voie de la console en jeu, les autres sources n'y passent pas.
- Modèle à recopier : `tweaks/TweakWindowState.java` (fichier du dossier du joueur lu une fois en synchrone, `WARNING` s'il est illisible, réécrit seulement quand son texte change, par `PlayerData.write` : atomique, sur un worker, dernière version seulement, attendue à l'arrêt du moteur).
- Commande `console` : `utils/enginecommand/internal/ConsoleGenCom.java` (`clear` USER, `log`, `copy`, `level`, `logs`, `data`, `follow` DEV).
- Tests : `mightylib/src/test/.../inputs/text/CommandLineEditorTest.java`, `console/internal/ConsoleInputTest` ; kit : `PlayerDataFolderKitTest` (dossier du joueur temporaire par moteur ou donné et gardé), `SceneRunnerTest` (saisie simulée).
- Ailleurs : ioquake3 garde la console dans un fichier à part, `q3history` (son écueil : les mots de passe tapés y restaient) ; Unreal dans `Saved/Config/ConsoleHistory.ini` ; bash dans `HISTFILE`, le dernier shell fermé écrase les autres.

## Décisions (détail)
- Lecture synchrone à la création de la console (fichier ≤ 1000 lignes, comme `TweakWindowState`) : ↑ marche dès la première ouverture.
- Écriture à chaque ligne qui entre dans l'historique (pas seulement à l'arrêt) : rien de perdu si le jeu plante ; `PlayerData` ne garde que la dernière version d'un fichier, l'arrêt attend l'écriture.
- Fichier plus long que la taille : les dernières lignes gardées, sans avertissement. Fichier illisible : `WARNING` (catégorie de la console), historique vide, fichier réécrit à la prochaine ligne. Lignes vides du fichier ignorées, répétitions consécutives fusionnées (mêmes règles que `submit`).
- Taille 0 : rien lu, rien écrit, fichier laissé tel quel ; ↑/↓ ne rappellent rien.
- Taille négative : `IllegalArgumentException` de `setConsoleHistorySize`.

## Étapes
1. **`CommandLineEditor` : taille 0, 1000 par défaut, historique donné et vidé.** `DEFAULT_HISTORY_SIZE = 1000` ; `historySize` accepte 0 (aucun historique ; négatif refusé) ; `setHistory(List<String>)` (lignes vides ignorées, répétitions consécutives fusionnées, les `historySize` dernières, index remis sur le brouillon) ; `clearHistory()`. `TextFieldModel` inchangé. Tests `CommandLineEditorTest` : 0 = ↑ ne rappelle rien, plafond, `setHistory` (filtres, dernières lignes, brouillon gardé), `clearHistory`. Fusionnable seule.
2. **Fichier `console-history.txt`.** `EngineConfig.setConsoleHistorySize(int)`/`getConsoleHistorySize()` (Javadoc : unité = lignes, 0 = aucun historique, fichier dans le dossier du joueur). Classe package-private `console/ConsoleHistory` sur le modèle de `TweakWindowState` : `Of(taille, PlayerData)` (`null` si 0 ou sans dossier du joueur), `load(editor)`, `save(editor)` (texte inchangé = pas d'écriture). `Console` crée l'éditeur à la taille de la configuration, charge le fichier, sauvegarde après chaque `SUBMIT`. Tests sans GL `ConsoleHistoryTest` (`PlayerData` sur un dossier temporaire, sans moteur) : aller-retour, plafond à la lecture, fichier absent, illisible = `WARNING` et historique vide, texte inchangé non réécrit. Test du kit (GL si la saisie de la console l'exige) : ligne tapée dans la console, moteur fermé, nouveau moteur sur le même dossier du joueur gardé, ↑ la rappelle ; une commande soumise par `Commands.submit` (source `api`) n'y est pas ; taille 0 = aucun fichier.
3. **Sous-commandes `console history`.** `console history [nombre]` (USER : les dernières lignes, défaut 20, dans le message ; toutes dans les `data` `lines`), `console history clear` (USER : vide la mémoire et écrit un fichier vide). Refus clair si la taille est 0 (« The console keeps no history »). Tests : par le kit (console du moteur de test), complétion `console hi` → `history`.
4. **Docs** (voir plus bas), dont le manuel (anglais + français) et les lignes de `later.md`.

Vérification en jeu (étape 2 et 3), en prévenant l'utilisateur : `python tools/scenario.py "scene Scene2D" wait-loaded "input key press GRAVE_ACCENT" "input type \"help\"" "input ENTER" "?console history"` puis relancer et `?console history` : la ligne `help` revient ; vérifier `console-history.txt` dans le dossier du joueur de la démo.

## Démo
Rien de nouveau : la console existe dans toute scène. Pas de scène à ajouter.

## Documents à mettre à jour à la fin
- `architecture.md`, section Console : historique (taille, fichier, seule la saisie de la console, écriture à chaque ligne, dernier qui écrit gagne) ; section Données du joueur : `console-history.txt` dans la liste des fichiers du moteur.
- `debug-tools.md` : `console history [nombre]`, `console history clear`, fichier.
- Manuel `manual/en/getting-started/debug-console.md` et sa traduction française : ↑/↓ retrouvent les commandes des sessions précédentes, `console history clear` ; `setConsoleHistorySize` (lien `[[api:…]]`).
- `later.md`, section « Console et GUI en jeu » : commande déclarée « non gardée dans l'historique » (secrets), à faire avec la première commande qui en prend un (réseau, rcon) ; recherche dans l'historique (Ctrl+R) si voulue.
- `later.md` : ranger les trois lignes lues dans `historia-vision-stone/documents/manques-moteur.md` (boîte libre dans une grille arcade → physique ; teinte d'un `Animation2DRenderer` → rendu 2D ; import Aseprite : déjà dans `futur-discussion.md`), puis les supprimer du fichier du jeu.
- `historia-vision-stone/documents/todo-jeu.md` : rien à faire pour le jeu (le réglage par défaut convient) ; ne rien écrire sauf si l'implémentation change ce constat.
- `CLAUDE.md` : tests couverts (`CommandLineEditorTest` taille 0 et `setHistory`, `ConsoleHistoryTest`, test du kit).
- `current.md` : inchangé (ce point n'y est pas).
- Supprimer ce plan (discussion B).

## Hors périmètre
- Commandes à secret non gardées : `later.md` (voir plus haut).
- Fusion des historiques de deux moteurs sur un même dossier : refusée (le dernier écrase).
- Historique de l'entrée standard, du serveur TCP ou de la page web : non (leurs clients ont le leur).
- État de `console logs`/`console data` gardé : déjà dans `later.md`.

## Questions restantes
- La saisie dans la console d'un moteur de test exige-t-elle une fenêtre ? Sinon le test du kit de l'étape 2 est sans GL ; à voir en lisant `SceneRunner`.

## Modèles recommandés
- Discussion A, étapes 1 à 3 : Opus 5.5, effort `medium` (petite logique, modèle existant à recopier, tests du kit à placer).
- Discussion A, étape 4 (docs, manuel en deux langues) : Sonnet 5.5, effort `medium`.
- Discussion B (`/pr-ml`) : Opus 5.5, effort `medium` (diff petit, relecture au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/historique-console.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/historique-console`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (console ouverte par `²` dans une scène de la démo : taper deux commandes, fermer le jeu, le relancer, ↑ les rappelle ; `console history clear` puis relance : plus rien ; en release `-Ddemo.release=true` : même chose au niveau joueur). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/historique-console`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** (branche `feature/historique-console`, un commit par étape) :
1. `CommandLineEditor` : `DEFAULT_HISTORY_SIZE = 1000`, taille 0 acceptée (négative refusée), `setHistory`, `clearHistory`, `getHistorySize` ; `TextFieldModel` inchangé.
2. `EngineConfig.setConsoleHistorySize`/`getConsoleHistorySize` (négatif refusé dès l'appel), `console/ConsoleHistory` (package-private, sur le modèle de `TweakWindowState`), branché dans `Console` (lecture à la création, écriture après chaque `SUBMIT`).
3. `console history [n]` et `console history clear` (`USER`), refus « The console keeps no history » pour une taille 0 ; `IConsoleService.getHistory()`/`clearHistory()`.
4. Docs : `architecture.md` (Console, Données du joueur), `debug-tools.md`, manuel anglais et français (`stamp` fait), `later.md` (secrets et Ctrl+R ; boîte libre arcade et teinte d'un `Animation2DRenderer` rangées), `CLAUDE.md` ; les trois lignes de `historia-vision-stone/documents/manques-moteur.md` supprimées (modification laissée non commitée dans le dépôt du jeu, qui a d'autres changements en cours). `todo-jeu.md` : rien.

**Écarts au plan et raison** :
- WARNING d'un fichier illisible dans la catégorie `playerData` : le moteur n'a pas de catégorie de la console (en ajouter une = nouvelle constante publique pour un seul message).
- `stateJson()` de la console (réponse de la commande `console`) donne aussi `input`, le texte de la ligne de saisie : seul moyen pour un test du kit (hors du package) de voir ce que ↑ rappelle.
- `getHistory`/`clearHistory` ajoutés à `IConsoleService` (public) : la commande ne lit que ce contrat, et un menu d'options du jeu peut effacer l'historique.
- Question restante : la saisie dans la console d'un moteur de test exige une fenêtre (la console n'existe qu'avec une fenêtre principale) ; le test du kit est donc `ConsoleHistoryGLTest`. Le moteur de test n'a pas la console par défaut : le test règle `setCommandAccess(USER)`.
- La commande `console history clear` tapée dans la console n'est pas gardée non plus (elle vide l'historique après y être entrée).
- La commande de vérification du plan était fausse (`input key press`, `input type`) : la bonne est `input key GRAVE_ACCENT`, `input text help`, `input key ENTER`.

**Vérifié** : `mvn -o -q test` complet vert à chaque étape ; `python tools/manual.py build` sans avertissement ; en jeu : `python tools/scenario.py "scene Scene2D" wait-loaded "input key GRAVE_ACCENT" "input text help" "input key ENTER" "?console history"` → `help`, `data/console-history.txt` = `help`, puis relance `"input key GRAVE_ACCENT" "input key UP" "?console"` → `input: "help"`.

**À vérifier à la main** : console ouverte par `²` dans une scène de la démo : taper deux commandes, fermer le jeu, le relancer, ↑ les rappelle dans l'ordre ; `console history clear` puis relance : plus rien ; en release `-Ddemo.release=true` : même chose au niveau joueur (`console history` accessible).
