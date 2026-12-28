# Acceptation des touches du joueur : la serre

**Statut : validé.** Dernier objectif de `docs/current.md` (« Entrées : remappage et manettes »). Demande de l'utilisateur : une démo très simple. Donc pas de nouveau jeu : `Greenhouse2D`, le jeu de gestion de la démo, ouvre ses actions au joueur.

## Pour démarrer
- Lire : `docs/architecture/entrees.md` (« Actions modifiables », « Choix du joueur », « Étiquette d'une action »), `docs/architecture/demo.md` (« Serre », « Ensembles d'actions »), `demo/CLAUDE.md`.
- Branche : `feature/greenhouse-controls`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Dans `demo/src/main/java/io/github/mightycode/mightylibdemo/` :
- `main/GreenhousePlugin.java` : second plugin (espace `greenhouse`), trois actions fixes `DETAILS` (E, WEST, clic droit), `CATALOG` (C, NORTH), `ORDERS` (O, BACK), rangées dans `SetId.SCENES`. `main/GreenhouseOptions.java` : pages « Greenhouse » et « Greenhouse view ».
- `scenes/Greenhouse2D.java` : `readActions` lit ces actions, et `MenuActions.NEXT_PAGE` / `PREVIOUS_PAGE` pour changer de vue ; l'aide F1 nomme E, C et O par leur touche en dur. `scenes/greenhouse/GreenhouseHud.java` : textes de droite (« said » à y = 660, derniers boutons finis à y = 556).
- `scenes/greenhouse/GreenhouseOptionsScreen.java` : écran d'options écrit par la démo, qui montre déjà les blocs de touches de toutes les pages.
- `main/DemoPlugin.java` : actions modifiables du plateformer et du duel, page « Controls ».

Déjà couvert, à ne pas refaire : règles des choix (`ControlsTest`), page du moteur au clavier, à la manette et à la souris (`ControlsBlockGLTest`), type et composant écrits par un jeu (`MarkerType`, `MarkerWidget`), coût d'une page de 500 actions (`ControlsPageCostBenchTest`).

**Ce que l'acceptation prouve de plus** : toute la chaîne dans un jeu joué dans ses menus (touches du jeu et des menus utilisées en même temps, ce que ni le plateformer ni le duel ne font) : un second plugin ouvre ses actions et une action de menu du moteur, sur une page à lui ; le jeu, son aide et ses menus suivent le choix ; un second lancement le retrouve.

## Décisions
- **Pas de nouvelle scène ni de nouvelle règle de jeu** : la serre est déjà du genre voulu, ni plateformer ni duel.
- **Cinq actions ouvertes** : les trois de la serre, plus `MenuActions.PREVIOUS_PAGE` et `NEXT_PAGE` (l'« action de menu ouverte »). Les directions, valider et revenir restent fixes : aucun choix ne rend les menus inutilisables.
- **Une page à elle, « Greenhouse keys »**, à côté de « Controls » : c'est le cas « plusieurs pages de touches ».
- **Actions de la serre dans `ActionSet.MENUS`** au lieu de `SetId.SCENES` : elles servent en même temps que les menus, donc une touche de menu ne peut pas leur être donnée en double ; la serre n'utilise aucune autre action de `SCENES`.
- **Clic droit imposé à `DETAILS`** (`impose`) : `openSheet` a une règle propre au clic droit (la case sous la souris).
- **Pas de centaines d'actions déclarées dans la démo** : elles rempliraient l'écran d'options sans rien montrer ; le coût est mesuré par `ControlsPageCostBenchTest`.
- **Aucun changement de la bibliothèque.** Si l'un paraît nécessaire, s'arrêter et demander.

## Étapes
### 1. Les touches de la serre se changent
- `GreenhousePlugin` : constante `KEYS_PAGE = "Greenhouse keys"` ; `.set(ActionSet.MENUS, DETAILS, CATALOG, ORDERS)` à la place de `SetId.SCENES` ; `.remappable(…, KEYS_PAGE)` pour « Sheet of the bed », « Catalog », « Orders », « Previous view », « Next view » ; `.impose(DETAILS, mouse(GLFW_MOUSE_BUTTON_RIGHT))`.
- `GreenhouseHud` : sous les boutons (vers y = 572, quatre lignes en `SMALL`, au-dessus de « said »), « <touche>: catalog », « <touche>: orders », « <touche>: bed », « <touche> <touche>: view », par `inputs.text(action)`, refaits seulement quand `textsVersion()` change (modèle : `Duel2D`). Les libellés des boutons ne changent pas (`Greenhouse2DGameTest` clique dessus par leur nom). Vérifier qu'un nom long (« Left Shift ») tient dans `SIDE_WIDTH` (272 pixels).
- `Greenhouse2D` : l'aide F1, écrite une fois au lancement (`DemoHelp.keys` ajoute, ne remplace pas), ne nomme plus les entrées de ces cinq actions : elle dit qu'elles sont écrites à droite et se changent dans « Greenhouse keys ». Le texte à l'écran est la seule source, toujours à jour.
- Tests à relancer : `GreenhouseOptionsScreenTest`, `Greenhouse2DTest`, `Greenhouse2DGameTest`, `GreenhouseOptionsTest`, `DemoScenesTest`. Adapter les tests qui comptent des lignes ou des pages.

### 2. Test d'acceptation
Nouvelle classe `GreenhouseControlsTest` (`demo/src/test/…/scenes/`), trois tests courts :
1. **Clavier seul** : pause, options, page « Greenhouse keys », « Catalog » mis sur une touche libre (F8) ; de retour au jeu, F8 ouvre le catalogue, C ne fait plus rien, et le texte à l'écran dit F8.
2. **Manette seule** (manette virtuelle, comme `Greenhouse2DGameTest.aGamepadAlone`) : « Catalog » prend le bouton d'« Orders », les deux s'échangent ; les deux panneaux s'ouvrent par leur nouveau bouton et le texte les nomme.
3. **Second lancement** (deux moteurs sur le même dossier du joueur, comme `GreenhouseOptionsTest`) : un choix de `CATALOG` et un de `NEXT_PAGE` sont retrouvés, `controls().conflicts()` est vide ; une touche fixe des menus (Entrée) est refusée pour `CATALOG`.

À savoir : `NEXT_PAGE` et `PREVIOUS_PAGE` partagent Page Down et Page Up avec les actions fixes des zones (`ZONE_NEXT`, `ZONE_PREVIOUS`). Leur donner la touche d'une autre action peut donc être refusé (`NO_SWAP`) : c'est la règle voulue, prendre une touche libre dans le test.

### 3. Documents et vérifications finales
Documents ci-dessous, suite complète, `manual.py build`, puis en jeu : un seul appel à `python tools/scenario.py` : `"scene Greenhouse2D"`, `wait-loaded`, `input bind` de `greenhouse:catalog` sur `key:F8` (syntaxe : `docs/debug-tools.md`), F8, la commande `screen` (le catalogue est ouvert), `input reset`, puis `leakcheck Greenhouse2D`.

Les étapes 1 et 2 vont ensemble dans une même PR.

## Démo
`Greenhouse2D`, sans nouvelle zone. Pas d'exemple de manuel : `PlayerControls` couvre l'usage.

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : « Serre » (actions modifiables, page, texte à l'écran) et « Ensembles d'actions » (la serre n'est plus dans `SCENES`).
- `docs/tests.md` : ligne de `GreenhouseControlsTest`.
- `manual/en/guides/player-controls.md`, « See also » : la serre change ses propres touches.
- `docs/current.md` : retirer l'objectif ; le point est alors fini et le fichier vide. Le suivant se discute : « Sauvegardes de partie », en tête de `later.md`.
- Supprimer ce plan (fait par `/pr-ml`).

## Hors périmètre
Combinaisons saisies par le joueur, choix par joueur, préréglages : déjà dans `docs/limites.md`, « Entrées et manettes ». Les boîtes `docs/manques-moteur.md` d'Historia et de Dualz sont vides : rien à y ranger, et ce point ne change rien pour les jeux.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A : Sonnet 5.6, effort `medium` pour toutes les étapes (peu de fichiers, aucun choix de conception).
- Discussion B : Sonnet 5.6, effort `medium` (petit diff, dans la démo seulement).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/acceptation-touches.md »)
- La commande donne le modèle et l'effort recommandés. Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme.
- Lire ce plan en entier, puis « Pour démarrer ».
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/greenhouse-controls`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl demo -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=…`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`Greenhouse2D` : changer « Catalog » au clavier puis avec une vraie manette, regarder le texte à droite, relancer la démo et retrouver le choix). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/greenhouse-controls`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** : les trois étapes, sans changement de la bibliothèque.

**Écarts au plan**
- Discussion menée avec Opus 5.6, confirmé par l'utilisateur.
- `GreenhouseHud` relit `textsVersion()` dans `display`, pas dans `update` : la scène reste dessinée sous la pause, où le joueur change ses touches, et `update` n'y est pas appelé.
- Aucun test existant à adapter : aucun ne comptait ces lignes ou ces pages.
- Vérification en jeu : `input reset greenhouse:catalog` au lieu d'`input reset`, qui aurait effacé tous les choix gardés dans le dossier du joueur.

**Vérifié**, sur le commit `117c593a3` (celui de ce bilan n'ajoute que ce texte)
- Suite complète (`mvn -o test`) : 6 837 tests, aucun échec, 27 ignorés.
- `python tools/manual.py build` : réussi (dans un worktree du même commit).
- `scenario.py` : après `input bind`, F8 ouvre `CatalogScreen` et le texte à droite dit « F8: catalog » ; ni fuite, ni erreur, ni avertissement.
- Place à l'écran (`GreenhouseControlsTest`) : la ligne des vues avec Maj gauche et Ctrl droit tient dans la fenêtre, et les quatre lignes au-dessus de « said ».

**À vérifier à la main** (`Greenhouse2D`)
- Échap, « Options », page « Greenhouse keys » : changer « Catalog » au clavier, puis avec une vraie manette ; de retour au jeu, la nouvelle entrée ouvre le catalogue et le texte à droite la nomme.
- Relancer la démo : le choix est retrouvé.
- F1 : l'aide renvoie au texte de droite et à la page.
