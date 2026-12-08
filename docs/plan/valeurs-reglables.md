# Valeurs réglables en jeu (`tweak`)

**Statut : validé.** À réaliser **avant** `docs/plan/camera-qui-suit.md`, qui s'en sert.

But : régler en jeu, sans recompiler, les valeurs fixes d'un jeu (vitesses, gravité, interrupteurs, compteurs…), en mode debug seulement, puis garder les valeurs trouvées dans un fichier que Claude reporte dans le code. Le système sert **d'abord au jeu** (Historia) ; la démo s'en sert peu. Usage du jeu au niveau de Processing : une ligne pour déclarer, `get()` pour lire.

Décisions prises :
- Noms : commande `tweak`, registre `Tweaks`, poignées typées (`BoolTweak`, `IntTweak`, `FloatTweak`, `EnumTweak<E>`, `Vector2Tweak`, `ColorTweak`, `StringTweak`).
- Types : bool, int, float (bornes min/max et pas optionnels), enum, vecteur 2D, couleur RGBA, chaîne.
- Réglables **globaux** (déclarés en `static` par le jeu) et **d'instance** (un objet vivant inscrit les siens sous son nom, `world#2.gravity`, jusqu'à son `unload`).
- Valeur **par moteur** : la déclaration d'un global est commune au processus, sa valeur changée est gardée par moteur (lue par le moteur du thread ; sans moteur = défaut du code) ; un test du jeu qui change un réglable ne dérange pas les autres, chaque moteur repart du code.
- **Mode debug seulement** : commande `tweak` de niveau `DEV` ; en release, valeurs du code, ni fichier lu ou écrit, ni site de déclaration relevé.
- **Fichier à reporter** : les valeurs changées (identifiant, `Classe.java:ligne` de la déclaration, défaut du code, nouvelle valeur) dans un fichier texte que Claude reporte dans le code ; le défaut vrai reste dans le code.
- **Relance** : en debug, le fichier est relu au démarrage et ses valeurs réappliquées, signalées par une ligne INFO ; une entrée égale au défaut du code (reportée) disparaît du fichier.
- **Fenêtre de GUI** (sliders, cases, champs) aux dernières étapes, fusionnable sans elle.
- Migrations : monde arcade (réglables d'instance), démo `ArcadePhysics2D` (globaux de la démo), caméra pilotée (`FreeCamera2DComponent`/`MovingCameraComponent`).

## Pour démarrer
- Lire : `docs/architecture.md` (« Moteur et vue courante », attaches du moteur, « Commandes », « Données du joueur » (`PlayerData`), « Physique arcade » (noms `world#2`), GUI), `docs/debug-tools.md` (« Commandes », « Écrire une commande »), `docs/decisions.md`, `CLAUDE.md` (règles des commandes, API publique, `package-info`).
- Branche de sujet depuis `dev` : `feature/valeurs-reglables`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
- Commandes : `mightylib/.../utils/enginecommand/` (`BaseCommand`, `Commands`, `ECommandLevel` `USER`/`CHEAT`/`DEV`, syntaxe déclarée `syntax/` : arguments typés, options, complétion, aide, JSON) ; exemples `utils/enginecommand/internal/PhysicsGenCom.java`, `CameraGenCom.java`. Niveau `DEV` = mode debug (`main/EngineConfig`, `EEngineMode` : `DEBUG`/`RELEASE`).
- État par moteur : attaches du moteur (`MainAccess.engine().attachment(engine, Classe.class, Classe::new)`, voir `physics/arcade/internal/ArcadeWorlds.java` : références faibles, nom unique `world`, `world#2`, `unregister`) ; moteur du thread `Engine.current()`, cache `utils/internal/ThreadValue` (rien de coûteux par lecture).
- Fichiers du joueur : `main/PlayerData` (écritures sur worker, dernière version seulement, `awaitPending`, chemins refusés comme `logs/`) ; dossier `data/` du dossier de travail par défaut, temporaire dans le kit.
- `resources/config/ConfigData` : JSON en couches (non retenu pour garder les valeurs : le défaut reste dans le code).
- GUI : `graphics/gui/` (`Slider`, `ValueSelector`, `TextField`, `ScrollList`, `GUIList`) ; sous-fenêtres `Context.openWindow(WindowConfig, WindowView, …)` (`Scene.openWindow`), caméra d'écran `screenCamera2D()`.
- Valeurs à migrer : `physics/arcade/ArcadeWorld2D` (gravité x/y, réglages), `demo/.../scenes/ArcadePhysics2D.java` (`RUN_SPEED`, `JUMP_SPEED`, `CLIMB_SPEED`, `GRAVITY`, `STONE_GROUND_DAMPING`…), `scenes/camera/cameraComponents/MovingCameraComponent` (vitesses).
- Tests de modèles proches : `ArcadeWorldsTest` (noms d'instance), `PlayerDataTest`, `PhysicsGenComTest`, `HeadlessEngineTest`, `EngineLogTest` (état par moteur sur son thread), `TwoEnginesHeadlessTest`.

## Ailleurs (pour mémoire)
- Unreal, console variables : nom, type, aide, drapeau `ECVF_Cheat` retiré des versions livrées, priorités d'origine des valeurs (défaut du code < ini < console), `ConsoleVariables.ini` pour les réglages locaux du développeur.
- MotoGP (Shawn Hargreaves, « MotoGP tweakables ») : plus de 3000 constantes réglables déclarées en tête des fichiers source, inspirées de la console de Quake.
- « Tweakable constants » (gamedev.net) : la valeur reste dans le code ; les outils du commerce qui réécrivent des valeurs écrivent dans les données, jamais dans le source.

## Décisions
- Package `io.github.mightycode.mightylib.tweaks` (`EXPERIMENTAL`, `exports`, ligne dans la Javadoc du module), interne `tweaks.internal` (`INTERNAL`) ; classes concrètes `final`.
- Déclaration globale : `static final FloatTweak SPEED = Tweaks.floatValue("historia:player.speed", 15f).range(0f, 40f).describe("…");` (identifiant `Identifier`, espace de noms du propriétaire ; doublon d'identifiant = `IllegalStateException` à la déclaration). Site de déclaration relevé par `StackWalker` (classe, fichier, ligne) une fois, à la déclaration : toujours relevé (le mode n'est connu qu'avec un moteur, et un global se déclare avant ; coût unique, négligeable), utilisé seulement en debug.
- Déclaration d'instance : un objet crée un groupe sur le thread principal de son moteur (`Tweaks.group("world")` → nom unique `world`, `world#2`, comme `ArcadeWorlds`), y déclare ses poignées, le ferme (`close()`/`unregister()` dans l'`unload`) ; références faibles : un groupe ramassé disparaît.
- Lecture : `get()` sur le thread du moteur ; global = valeur du moteur du thread (tableau indexé par le numéro de la poignée dans l'attache du moteur, rien si non changée), défaut sans moteur ; aucune allocation (`Vector2Tweak.get(out)`, `ColorTweak.get(out)`).
- Écriture : par la commande (thread principal) ou `set` par code ; bornes appliquées (valeur hors bornes refusée par la commande avec son message) ; écouteurs de changement (`onChange`) pour une valeur qui demande une reconstruction, appelés sur le thread principal.
- Commande `tweak` (`DEV`) : `tweak` / `tweak list [filtre] [--changed]` (identifiant, type, valeur, défaut, bornes, site), `tweak get <id>`, `tweak set <id> <valeur>` (complétion des identifiants, des noms d'enum et de `true`/`false`), `tweak reset <id>|--all`, `tweak changes` (contenu du fichier), `tweak window` (fenêtre, dernière étape) ; `message` lisible, détail dans les `data`.
- Fichier : `tweaks.txt` dans le dossier du joueur (`PlayerData`), réécrit à chaque changement (worker, dernière version), une ligne par valeur différente du défaut du code : `historia:player.speed = 13.5   # défaut 15 · Player.java:42 (com.example.Player)` ; lisible par un humain et relu par le moteur. Réglables d'instance écrits avec le nom de leur groupe et le site de leur déclaration (le défaut du code s'y reporte de même).
- Relance : en mode debug, à la fin du setup du moteur, le fichier est relu ; chaque valeur est réappliquée au réglable déclaré (global à sa déclaration si elle vient plus tard ; instance à l'inscription d'un groupe du même nom) ; INFO `tweaks` qui liste les valeurs réappliquées ; entrée inconnue ou illisible = WARNING `tweaks`, gardée dans le fichier ; entrée égale au défaut supprimée.
- Kit : dossier du joueur temporaire → aucun fichier relu ; valeur par moteur → aucune remise à zéro à faire entre les tests.
- Release : la commande n'existe pas (niveau `DEV`), le fichier n'est ni lu ni écrit, `set` par code reste permis (un jeu peut s'en servir comme d'une valeur ordinaire).

## Étapes
1. **Poignées et registre global** : `Tweaks`, poignées des sept types, bornes, pas, description, site de déclaration, valeur par moteur (attache), `set`/`reset`/`onChange`. Tests sans GL `TweaksTest` : défaut sans moteur, valeur changée vue par son seul moteur (deux moteurs sur deux threads), bornes, doublon refusé, enum, vecteur et couleur sans allocation (`Allocations`), site relevé (classe et ligne du test), écouteur appelé.
2. **Réglables d'instance** : groupes nommés (`#2`), références faibles, fermeture, même nom retrouvé après la fermeture. Tests `TweakGroupsTest` (calqués sur `ArcadeWorldsTest`).
3. **Commande `tweak`** : list, get, set, reset, complétion, niveaux. Tests `TweakGenComTest` (syntaxe, complétion des identifiants et des enums, valeur refusée hors bornes, `as user` = commande absente).
4. **Fichier et relance** : écriture par `PlayerData`, format, relecture au démarrage en debug, entrées supprimées quand égales au défaut, release sans fichier, `tweak changes`. Tests `TweakFileTest` (aller-retour de chaque type, entrée inconnue = WARNING gardée, instance réappliquée à l'inscription, `HeadlessEngineTest` : release sans lecture).
5. **Migrations** : `ArcadeWorld2D` (groupe `world`, gravité, réglages ; la commande `physics` reste), `ArcadePhysics2D` (constantes de la démo en globaux `mightylibdemo:arcade.*`), `MovingCameraComponent` (vitesses, groupe par composant). Tests : `ArcadeWorldsTest`/`ArcadeWorld2DTest` complétés (gravité changée par `tweak set` prise au pas suivant), test de fumée.
6. **Démo et manuel** : scène `Tweaks2D` (un objet piloté dont vitesse, couleur, taille, mode sont réglables ; aide à l'écran qui donne les commandes), dans `DemoScenes` ; page du manuel en anglais « Tweaking values in game » (`docs/manuel.md` : exemple dans `manual/examples` avec son test : un `FloatTweak` déclaré, changé par la commande dans un `TestEngine`, lu par la scène).
7. **Fenêtre de GUI** (fusionnable sans elle) : `tweak window` ouvre une sous-fenêtre de debug (`openWindow`, `WindowView`) : liste filtrable par groupe (`ScrollList`), une ligne par réglable avec le widget de son type (`Slider` pour int/float bornés, `TextField` sinon, case pour bool, `ValueSelector` pour enum, deux champs pour un vecteur, quatre pour une couleur), bouton de remise au défaut, valeur changée marquée ; écrit par le même chemin que la commande (fichier compris). Tests GL du kit pour un slider et une case (`SceneRunner`), logique de la liste sans GL.
8. **Docs** (voir ci-dessous).

## Démo
Scène `Tweaks2D` (étape 6) ; `ArcadePhysics2D` montre des globaux d'un jeu et le monde ses réglables d'instance. Vérifications en jeu : `tweak list`, `tweak set mightylibdemo:arcade.runSpeed 20` puis `input key hold RIGHT`, `tweak changes`, relance du jeu (INFO des valeurs réappliquées), `tweak window`.

## Documents à mettre à jour à la fin
- `architecture.md` : section « Valeurs réglables » (au présent : poignées, valeur par moteur, groupes d'instance, fichier, relance, mode debug, fenêtre) ; packages (`tweaks`).
- `debug-tools.md` : commande `tweak`, fichier `tweaks.txt`, fenêtre, et la marche à suivre « reporter les valeurs dans le code » (Claude lit `tweak changes` ou le fichier, change le défaut à la ligne indiquée, l'entrée disparaît à la relance suivante).
- `decisions.md` : le défaut vrai reste dans le code (pas une couche de config), valeur par moteur.
- `later.md` : thème de la fenêtre (avec « Thème, tailles automatiques et langues ») ; réglables exposés aux scripts Lua (avec « Entités et scripts Lua ») ; réglables sauvegardés comme réglages du joueur (non : rôle de `ConfigData`, le noter seulement si la question revient).
- `current.md` : supprimer l'objectif des valeurs réglables (ajouté avant la caméra qui suit au début de l'implémentation, voir Questions restantes).
- `CLAUDE.md` : tests couverts (`TweaksTest`, `TweakGroupsTest`, `TweakGenComTest`, `TweakFileTest`, exemple du manuel, tests GL de la fenêtre) ; ligne de la documentation des valeurs réglables si utile.
- `licence.md` : rien (aucune dépendance).
- Supprimer ce plan.

## Hors périmètre
- Thème de la fenêtre, tailles automatiques : `later.md`, « Thème, tailles automatiques et langues ».
- Réglables dans Lua : `later.md`, « Entités et scripts Lua ».
- Réécriture automatique du code source par le moteur : non (Claude reporte depuis le fichier).
- Caméra qui suit et ses réglables : `docs/plan/camera-qui-suit.md`.

## Questions restantes
- Ajouter l'objectif « Valeurs réglables » en tête de `current.md` (avant la caméra qui suit) dans le premier commit de la branche, avec ce plan : à confirmer au début.

## Modèles recommandés
- Discussion A, étapes 1–4 : Claude Opus 5.5, effort `high` (API durable, valeur par moteur, fichier et relance : modèle et concurrence délicats).
- Discussion A, étapes 5–6 : Claude Sonnet 5.5, effort `medium` (migrations, démo, page du manuel).
- Discussion A, étape 7 : Claude Opus 5.5, effort `medium` (fenêtre de GUI sur les widgets existants).
- Discussion A, étape 8 : Claude Sonnet 5.5, effort `medium` (docs).
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` (gros diff, nouvelle API publique à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/valeurs-reglables.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/valeurs-reglables`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Tweaks2D` et `ArcadePhysics2D` : `tweak set` pris en jeu, `tweaks.txt` écrit, valeurs réappliquées à la relance, fenêtre `tweak window`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/valeurs-reglables`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan » : `Tweaks2D`, `ArcadePhysics2D` (`tweak set` pris en jeu, `tweaks.txt`, relance, `tweak window`).

## Bilan
### Fait
- Étapes 1 à 8, un commit chacune (plus un commit de correction après l'étape 4) : package `tweaks` (`EXPERIMENTAL`, exporté) et `tweaks.internal` ; poignées des sept types, valeur par moteur (`EngineTweaks`), groupes d'instance (`TweakGroup`), commande `tweak` (`list`, `get`, `set`, `reset`, `changes`, `window`), fichier `tweaks.txt` relu au démarrage en debug, migrations (`ArcadeWorld2D`, `ArcadePhysics2D`, `MovingCameraComponent`), scène `Tweaks2D`, page du manuel « Tweak values in game » (exemple `Runner`, test `RunnerTest`), fenêtre `tweak window`, docs.
- Correction trouvée en route : `Engine.attachment` lit d'abord la table (le `computeIfAbsent` allouait sa lambda à chaque lecture, vu par le test d'allocation des poignées).

### Écarts au plan, et pourquoi
- **`setDefault`** sur les poignées de groupe (décidé avec l'utilisateur pendant l'étape 5) : le défaut d'une valeur d'objet vient de son setter (`ArcadeWorld2D.setGravity`, vitesses de la caméra) ; la valeur changée en jeu garde la priorité jusqu'au `reset`.
- **Identifiants en minuscules** : `demo:arcade.run_speed` au lieu de `mightylibdemo:arcade.runSpeed` (espace de noms du plugin de la démo `demo`, chemins d'`Identifier` en minuscules).
- **Gravité d'`ArcadePhysics2D`** : reste une constante du code, réglable par le groupe du monde (`arcadephysics2d.gravity`) plutôt que par un global en double.
- **Exemple du manuel** : un objet `Runner` testé sans fenêtre (`TestEngine`, `tweak set` puis lecture) plutôt qu'une scène : la page montre la déclaration et la commande, le test le vérifie sans GL. Page française pas écrite (traduction à part, `docs/manuel.md`).
- **Fenêtre** : `Slider`, `ValueSelector` et `ScrollList` lisent des actions du projet (`InputAction`), absentes d'une fenêtre du moteur (`setProjectInputs(false)`) ; le panneau (`TweakPanel`) dessine ses propres contrôles (case, curseur au pas, flèches) à la souris brute, comme `TextField` (gardé pour les champs et le filtre) et la console ; molette au lieu de `ScrollList` ; filtre sur l'identifiant ou la description (le nom du groupe est le début de l'identifiant). Le thème de la fenêtre et le passage aux composants GUI : `later.md`. Tests GL du kit dans le package `tweaks` de `mightylib-test` (accès au panneau package-private).
- Le commit de l'étape 4 a été fait avec un test rouge (`tweak changes` lisait la vue au lieu du moteur du thread), corrigé au commit suivant.

### Vérifié, et comment
- `mvn -o -q test` complet vert (dont `TweaksTest`, `TweakGroupsTest`, `TweakFileTest`, `TweakGenComTest`, `TweakPanelModelTest`, `HeadlessEngineTest`, `ArcadeWorldsTest`, `RunnerTest`, test GL du kit `TweakPanelGLTest` sans fuite) ; `python tools/manual.py build` (Javadoc avec doclint) et `python -m unittest discover -s tools/tests`.
- En jeu (`scenario.py`) : `ArcadePhysics2D` : `tweak set demo:arcade.run_speed …` pris en jeu, `tweaks.txt` écrit avec les lieux (`ArcadePhysics2D.java:48`…), relance : INFO des valeurs réappliquées ; `Scene2D` : groupe `camera` ; `Tweaks2D` : rendu, `leakcheck` sans fuite ; `tweak window` : capture de la fenêtre, clics (case, curseur, flèche d'enum, bouton `reset`) visibles dans `tweak list --changed` et `tweak changes`, 0 problème.

### À vérifier à la main
- `Tweaks2D` et `ArcadePhysics2D` : `tweak set` pris en jeu (vitesse, couleur, mouvement ; saut et course du joueur), `tweak changes` puis `data/tweaks.txt` écrit, valeurs réappliquées à la relance (INFO dans la console), `tweak reset --all` qui vide le fichier.
- Fenêtre `tweak window` : glisser un curseur à la main (le carré de `Tweaks2D` change en direct), saisir dans les champs (couleur, texte) et valider par Entrée, une valeur refusée (texte dans un champ de nombre : raison en rouge en bas), filtre, molette avec beaucoup de valeurs (`ArcadePhysics2D` puis `Tweaks2D` : la liste suit la scène), fenêtre gardée au changement de scène, fermée par sa croix puis rouverte, `tweak window` quand elle est ouverte (elle passe devant).
