# Plan — Arguments des scènes enregistrées (commande `scene`)

**Statut : validé** (liste linéaire d'arguments confirmée, § 9).

Décisions prises :
- La scène lit toujours `String[]` (`init(args)`, `launch(args)`, `args()`) ; la fabrique enregistrée reste sans paramètre.
- Une scène enregistrée peut déclarer une **syntaxe d'arguments** (facultative) : complétion, aide et refus d'un argument invalide avant le changement de scène. Sans déclaration, texte libre comme aujourd'hui.
- La validation ne s'applique qu'à la commande `scene` ; `setNewScene` / `requestSceneChange` restent sans contrôle (le code a ses types).
- Sans argument, la scène reçoit un **tableau vide** (`new String[0]`), plus `{""}` (changement cassant accepté, aucune version publiée).
- Déclaration par une surcharge de `registry.scenes().register(…)` ; les types d'arguments sont ceux des commandes (`Arguments.*`).
- La commande `room <nom> [arrivée]` de debug est écrite **dans Historia** (le moteur ne fournit que `scene historia:room sanctuary 1` avec complétion).

## 1. Pour démarrer
- Lire : `docs/architecture.md` (« Scènes », l. ~102), `docs/debug-tools.md` (commande `scene`, syntaxe des commandes), `docs/decisions.md` (pas de réflexion dans la bibliothèque).
- Branche de sujet depuis `dev` : `feature/arguments-de-scene`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (fenêtre).

## 2. Contexte : ce qui existe
- `utils/enginecommand/internal/SceneGenCom.java` : `scene` = scène courante ; `scene <nom>` (argument `suggest(scenes().completions())`) ; `scene <nom> <args…>` (`word()` variadique). Les mots sont passés tels quels à `requestSceneChange(scene, args)` → `Scene.initByManager/launchByManager` → `init(args)`, `launch(args)`. Sans argument la commande passe `new String[]{""}` (ligne 36) : défaut à corriger.
- `scenes/SceneRegistry.java` (`Entry` : identifiant, classe, fabrique `Supplier`, description ; `declare`, `match`, `completions`), `registry/ScenesSection.java` (`register`/`replace`, `SceneEntry`), `registry/Registrations` (stockage par plugin).
- Syntaxe des commandes : `utils/enginecommand/syntax` (`CommandNode`, `Arguments` : `word`, `suggest`, …, `ArgumentType.parse(word, context)` et `complete(start, context)`).
- Historia (`C:\Autres\Projet\historia-vision-stone`) : `HistoriaPlugin.java:127-132` enregistre `menu`, `prototype`, `game` (une scène par salle d'entrée) ; `RoomScene(String room, int spawn)` prend ses valeurs au constructeur ; `RoomScene.launch(args)` ne lit pas les arguments.
- Ligne du jeu à ranger puis supprimer : `documents/manques-moteur.md`, « Commande `scene` sans arguments » (2026-12-11). Rangée ici ; la supprimer en fin d'implémentation (seule écriture du moteur dans le dépôt du jeu, avec `todo-jeu.md`).
- Comparaison : Godot (`change_scene` sans paramètre, contournement par autoload ou réglage avant installation), Unity (`LoadScene(nom)` sans données), libGDX (constructeur de l'écran), Unreal (`open Map?Option=val`, options lues par le jeu). Aucun ne déclare les arguments d'une scène ; notre texte libre + syntaxe déclarée facultative est cohérent avec les commandes du moteur.

## 3. Décisions (détail)
- **Déclaration** : liste linéaire d'arguments (nom, type, obligatoire ou non, description) écrite avec les types de `Arguments.*`, donnée à `register(id, type, factory, description, syntaxe)` et à `replace`. Retenue plutôt qu'un `CommandNode` complet : la commande n'a qu'un arbre statique, la syntaxe d'une scène dépend du nom choisi ; un type d'argument unique (`args`, variadique) qui délègue au `ArgumentType` de la position courante de la scène choisie (`CommandContext` donne le nom déjà lu) suffit pour la complétion, l'aide et la validation.
- **Validation** : chaque mot est analysé par son type ; échec = `CommandResult.error` qui nomme l'argument et rien ne change. Les mots sont ensuite passés **tels que tapés** (le jeu relit du texte).
- **Aide** : `scene <nom>` sans argument obligatoire manquant = erreur qui montre la syntaxe de la scène ; la syntaxe d'une scène est aussi dans le JSON de la commande (`data`).
- Pas de réflexion : tout est déclaré à l'enregistrement.

## 4. Étapes (un commit chacune)
1. **Tableau vide par défaut.** `SceneGenCom` : `new String[0]` au lieu de `{""}` ; vérifier les scènes de la démo et du kit qui lisent `args` (Grep `args` dans `demo/…/scenes`) ; test `CommandsTest`/`SceneGenComTest` : la scène reçoit `args().length == 0`. Peut être fusionnée seule.
2. **Syntaxe déclarée.** `SceneRegistry.Entry.arguments()`, surcharges de `ScenesSection.register/replace`, type d'argument délégant dans `SceneGenCom` (complétion, validation, aide). Tests sans GL : arguments obligatoires et facultatifs, mot refusé par son type (aucun changement de scène), complétion par position, scène sans déclaration = texte libre, arguments passés tels que tapés, `replace` qui remplace la syntaxe, API publique (`ApiStatusTest`, `PublicJavadocTest`, `ExtensionFieldsTest` : classes `final`).
3. **Démo.** Une nouvelle scène de démo (ex. `SceneArguments2D`) qui affiche ses arguments (`scene scenearguments2d …`), inscrite dans `DemoScenes` avec sa description et sa syntaxe (nom d'une scène de la démo + entier), `DemoCamera.free` ; test de fumée via `DemoScenes`/`SmokeCases` si besoin.
4. **Docs, jeu.** Voir § 6 ; côté Historia : `documents/todo-jeu.md` (une seule scène `historia:room` avec la syntaxe `room` + `arrivée`, commande de debug `room`, fin de `RoomScene` qui lit `args()` ; le moteur n'écrit que dans ce fichier et supprime la ligne de `manques-moteur.md`).

Chaque étape : `mvn -o -q compile` puis `test` ; vérification en jeu : `python tools/scenario.py "scene SceneArguments2D 3" wait-loaded "?scene"` (prévenir l'utilisateur).

## 5. Démo
Nouvelle scène `SceneArguments2D` (ne modifie aucune scène existante), ajoutée à `DemoScenes`.

## 6. Documents à mettre à jour à la fin
- `architecture.md` : « Scènes » (arguments en texte, syntaxe déclarée, tableau vide sans argument).
- `debug-tools.md` : commande `scene` (arguments, complétion, refus).
- `current.md` : supprimer la ligne « Arguments de la commande `scene` ».
- `CLAUDE.md` : tests couverts (liste) si une classe de test est ajoutée.
- Manuel : page des scènes si elle existe (`manual/`), sinon noter dans `later.md` (pages du manuel des systèmes existants).
- `todo-jeu.md` d'Historia et suppression de la ligne de `manques-moteur.md`.
- **Supprimer ce plan.**

## 7. Hors périmètre
- Arguments typés passés à la fabrique : écarté (deux chemins à maintenir).
- Validation dans `setNewScene` : écarté (le code a ses types).
- Alias générique de commande (`room` → `scene`) : écarté ; la commande est au jeu.
- Autres lignes de `manques-moteur.md` (boîte libre dans une grille arcade, teinte d'`Animation2DRenderer`, import Aseprite) : hors de ce sujet, à ranger au prochain `/planification-ml` qui les touche.

## 8. Modèles recommandés
- Discussion A : étape 1 et 4 (mécaniques, docs) : Sonnet 5.5, effort `medium` ; étapes 2 et 3 (API publique, délégation de syntaxe) : Opus 5.5, effort `high`.
- Discussion B (`/pr-ml`) : Opus 5.5, effort `high` (relire le diff au regard du plan).

## 9. Questions restantes
- Aucune : la déclaration en **liste linéaire** (§ 3) est validée, à la place d'un `CommandNode` rempli par le jeu (la liste suffit pour `room <nom> [arrivée]`).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/arguments-de-scene.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (§ 8). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/arguments-de-scene`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`scene SceneArguments2D 3` et un argument refusé dans la console ; scène sans argument : `scene Scene2D`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/arguments-de-scene`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
- Étape 1 : `scene <nom>` sans mot donne `new String[0]` (`SceneGenCom`).
- Étape 2 : `scenes/SceneArguments` (public, `final`, immuable : `create()`, `required`, `optional`, `list()`, `size()`, `requiredCount()`, `usage()` ; classe imbriquée `Argument`), `SceneRegistry.Entry.arguments()` (`null` = texte libre) et `declare(…, arguments)`, surcharges `ScenesSection.register/replace(…, arguments)`, type délégant `utils/enginecommand/internal/SceneArgumentsType` (argument variadique `args` de `scene` : chaque mot lu par le type de sa place, gardé tel que tapé ; complétion par place), argument obligatoire manquant refusé par `SceneGenCom` avec l'usage de la scène, `arguments` dans le JSON (`scene`, changement, refus) et `args` dans celui du changement.
- Étape 3 : scène de démo `SceneArguments2D` (`[lines] [scene]` : entier 1..9, nom d'une scène de la démo), inscrite dans `DemoScenes` avec sa syntaxe (`DemoScenes.Names`, `Description`).
- Étape 4 : `architecture.md` (« Scènes »), `debug-tools.md` (commande `scene`), `current.md` (ligne supprimée), `later.md` (pages du manuel des scènes : arguments), `CLAUDE.md` (tests couverts, résumé de `current.md`) ; Historia : `documents/todo-jeu.md` (section « Arguments des scènes »), ligne « Commande `scene` sans arguments » supprimée de `documents/manques-moteur.md` (deux fichiers modifiés dans le dépôt du jeu, non commités).

### Écarts au plan
- Règles de déclaration ajoutées : obligatoires avant facultatifs, noms d'un mot et uniques, type d'un mot (`Arguments.text`/`commandLine` refusés), description exigée ; `SceneArguments.create()` seul = la scène n'accepte aucun mot (différent de `null` = texte libre).
- Syntaxe de la scène de démo : `[lines] [scene]` (entier puis nom), et non « nom puis entier », pour que la vérification du plan `scene SceneArguments2D 3` soit valable.
- Pas de page du manuel : aucune page des scènes n'existe ; la ligne « Pages du manuel des systèmes existants » de `later.md` cite les arguments.
- Tests de la commande complète dans le kit (`SceneRunnerTest`, GL : la commande `scene` exige une fenêtre) ; la délégation est testée sans GL sur un arbre de syntaxe identique (`SceneArgumentsTypeTest`).

### Vérifié
- `mvn -o -q test` et `package` verts ; `python tools/manual.py build` vert (Javadoc avec doclint).
- Tests ajoutés : `SceneArgumentsTest`, `SceneArgumentsTypeTest`, `EngineRegistryTest.replaceOfASceneReplacesItsArguments`, kit `SceneRunnerTest` (tableau vide, mots tels que tapés, refus sans changement, obligatoire manquant, JSON) ; test de fumée de `SceneArguments2D`.
- En jeu : `python tools/scenario.py "scene SceneArguments2D 12" "scene SceneArguments2D 3 nothing" "scene SceneArguments2D 3 menuscene" wait-loaded "?scene" "input key hold D" "input scroll 3" "?camera"` : les deux premiers refusés (`<lines>`, `<scene>` nommés, usage de la scène), le troisième chargé, `arguments` dans le JSON, caméra déplacée, 0 erreur, 0 avertissement.

### À vérifier à la main
- Console (touche à gauche de 1) : `scene SceneArguments2D 3 menuscene` (trois lignes et la description du menu affichées), Tab après `scene SceneArguments2D 3 ` (noms des scènes proposés), `scene SceneArguments2D 12` (refus, la scène ne change pas).
- Scène sans argument : `scene Scene2D` se lance comme avant.
