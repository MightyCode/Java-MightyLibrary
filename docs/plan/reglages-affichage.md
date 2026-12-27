# Réglages d'affichage du joueur

**Statut : validé** (2026-12-27).

Objectif de `docs/current.md` (« Options et menus du jeu ») : des options de la machine pour le mode, la résolution, l'écran, la vsync et la position fenêtrée de la fenêtre principale, appliquées par `DisplaySettings` ; un réglage non confirmé s'annule seul ; écran absent ou débranché = écran principal.

## Pour démarrer
- Lire : `docs/architecture/options.md`, `docs/architecture/contextes-fenetres.md` (« Affichage », « Plateforme GLFW »), `docs/architecture/donnees-joueur.md`, `docs/architecture/ecrans.md`, `docs/debug-tools.md` (`option`, `monitors`, `window`).
- Branche suggérée : `feature/player-display`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (un plein écran exclusif change le mode de son écran).

## Contexte : ce qui existe
- `DisplaySettings` (`main`) : mode (`EWindowMode` : `WINDOWED`, `FULLSCREEN` exclusif, `BORDERLESS`), écran (`MonitorInfo`), taille fenêtrée, bordure, redimensionnable, résolution, fréquence, réduction à la perte du focus, vsync. Chaque réglage ne compte que dans son mode. Appliqué à chaud par `WindowContext.setDisplay`, sans recréer la fenêtre.
- `Window` garde la dernière position fenêtrée en mémoire seulement (`windowedPosition`), perdue à la fermeture et quand l'écran change.
- `EngineOptions` (`options`) : valeurs lues par `Engine.setupCore`, donc avant la fenêtre ; effets appelés au début d'`Engine.loadResources`, donc après. `ChoiceType` accepte une liste dynamique de textes (`Option.choice` avec un `Supplier`) ; sa valeur n'est cherchée dans la liste que juste avant les premiers effets (`checkChoice`) ; absente, elle reste dans le fichier et le défaut sert.
- `Engine.setupWindow` : `loadLibraries` (GLFW), puis `EngineConfig.getDisplay()` et `chooseMonitor()` (propriété `mightylib.window.monitor`, sinon `EngineConfig.setMonitorSelector`), puis création de la fenêtre.
- `ContextManager.allowedDisplay` : un seul plein écran exclusif par écran, le second devient sans bordure.
- `ContextManager.createMainContext` reçoit le `WindowConfig` complet : c'est là que l'affichage composé entre.
- Modèle du rappel GLFW unique par processus, avec son accroche remplaçable par un test : `GamepadConnections` (`IHook`, un écouteur par moteur, prévenu sur son thread).
- `EnginePlugin` a la configuration du moteur (`config`) : il peut donner aux options les défauts du projet, ou ne pas les enregistrer. Actions du moteur hors menus : `EngineActions` ; `MenuActions.VALIDATE` est liée à Entrée, donc Alt+Entrée validerait aussi l'entrée choisie d'un menu. Cacher un bouton jusqu'à son relâchement : `InputManager.hideHeld`.
- `MenuScreen` est `final` et son message ne suit pas une valeur : l'écran de confirmation hérite de `Screen` (`launch`, `update`, `back`, `display`, `unload`).
- `tools/scenario.py` lance toujours le jeu avec `-Dmightylib.window.monitor` (secondaire par défaut).
- Ni Historia ni Dualz n'appellent `setDisplay`, `setWindowMode` ou `setMonitor`.
- Tests existants : `DisplaySettingsTest`, `EngineOptionsTest`, `OptionEffectsTest`, `EngineOptionKeysTest`, `HeadlessEngineTest`, kit `EngineOptionsGLTest`.

### Défauts précis
1. **Ordre** : les effets passent après la création de la fenêtre ; elle s'ouvrirait dans le mode du projet, puis changerait à l'écran.
2. **Écriture immédiate** : `EngineOptions.set` écrit tout de suite ; un mode illisible survivrait à la fermeture forcée du jeu.
3. **Écrans non suivis** : aucun `glfwSetMonitorCallback` ; après un débranchement, `DisplaySettings`, `WindowInfo` et les listes gardent un `MonitorInfo` dont le handle est invalide, passé ensuite à GLFW.
4. **Pas d'identité d'écran durable** : `MonitorInfo` a un indice et un handle, tous deux propres au lancement, et un nom qui n'est pas unique.

## Ailleurs
- **Unreal** (`UGameUserSettings`) : les réglages voulus et les derniers confirmés sont deux jeux de valeurs ; `ConfirmVideoMode` valide, `RevertVideoMode` revient. Écueil rapporté sur ses forums : après le retour, le mode est juste mais la résolution ne l'est pas. À en retenir : annuler l'ensemble d'un coup, à partir de valeurs que l'on garde nous-mêmes.
- **Godot** : mode et taille sont lus au démarrage dans les réglages du projet, qu'un fichier de remplacement peut changer ; à l'exécution, on passe par `DisplayServer`. Rien trouvé de tout fait pour la confirmation.
- **GLFW** : à la déconnexion, les fenêtres en plein écran sur cet écran repassent en fenêtré, le handle n'est plus valable (sauf son nom, pendant le rappel) et les indices des autres écrans peuvent changer.
- Sources : [Unreal, UGameUserSettings](https://dev.epicgames.com/documentation/unreal-engine/API/Runtime/Engine/UGameUserSettings), [Unreal, RevertVideoMode](https://dev.epicgames.com/documentation/unreal-engine/BlueprintAPI/Settings/RevertVideoMode), [retour incomplet](https://forums.unrealengine.com/t/revert-video-mode-doesnt-actually-revert-resolution-in-standalone-packaged-mode/151115), [Godot, ProjectSettings](https://docs.godotengine.org/en/4.1/classes/class_projectsettings.html), [GLFW, Monitor guide](https://www.glfw.org/docs/3.4/monitor.html).

## Décisions
Prises avec l'utilisateur :
1. **Confirmation dans les options** : une option se déclare « à confirmer » ; elle s'applique, mais ne s'écrit qu'une fois confirmée. Un jeu ou un mod s'en sert pour ses propres options.
2. **Application à chaque changement**, pas de bouton « Appliquer » ; le délai repart à chaque changement d'une option à confirmer.
3. **Trois modes** proposés (fenêtré, sans bordure, plein écran exclusif) ; la résolution et la fréquence ne comptent qu'en exclusif, et restent gardées dans les autres modes.
4. **Position et taille fenêtrées retenues** sans être montrées comme des options ; la taille seulement si la fenêtre est redimensionnable ; hors des écrans = recentrée.
5. **Le moteur compte le délai (15 s) et annule seul**, même si rien ne s'affiche ; il fournit un écran de confirmation que le jeu ouvre en une ligne, ou remplace.
6. **Tous les jeux reçoivent ces options**, avec l'affichage du projet pour défaut ; `EngineConfig` permet de les retirer (borne d'arcade, outil).
7. **Fréquence proposée** : une option de plus, à confirmer aussi, en exclusif seulement.
8. **Alt+Entrée** : action du moteur, entre fenêtré et le dernier mode plein écran choisi, gardée sans confirmation.

Déjà dans `docs/current.md` :
- Portée `EOptionScope.MACHINE` ; écrans et résolutions en choix dynamiques.
- Écran absent au lancement ou débranché : écran principal. Le choix reste gardé et ne revient qu'à un lancement où l'écran est là : un écran rebranché en cours de jeu ne déplace pas la fenêtre.

Découlent des précédentes (validées avec le plan) :
- **Annuler l'ensemble d'un coup** : toutes les valeurs reviennent d'abord, puis les effets sont appelés. C'est ce qui manque à Unreal, où la résolution ne suit pas toujours.
- **Un seul affichage composé** : l'effet de chaque option d'affichage compose l'affichage entier (celui de la fenêtre, puis les options) et ne l'applique que s'il diffère. Un lancement, une annulation ou `resetPage` ne changent donc l'écran qu'une fois.
- **Fenêtre créée dans le bon mode** : l'affichage est composé entre `glfwInit` et la création de la fenêtre ; le premier appel des effets ne change rien.
- **Seule la fenêtre principale du contexte principal** suit ces options.
- **Un jeu qui appelle `setDisplay` lui-même** n'écrit rien, comme `setMasterVolume` ; son changement tient jusqu'au prochain changement d'une de ces options. Pour changer durablement : `engine.options().set`.
- **Écran** : `auto` (défaut : le sélecteur du projet) ou le nom de l'écran, avec un numéro quand deux écrans ont le même (`DELL U2720Q`, `DELL U2720Q (2)`). `-Dmightylib.window.monitor` l'emporte au lancement, sans être écrit.
- **Résolution et fréquence** : `screen` (défaut : celles de l'écran), ou `1920x1080`, `144`. Une valeur que l'écran choisi n'a pas est gardée, et celle de l'écran sert.
- **Vérifications reproductibles** : `-Dmightylib.window.player_display=off` ignore les valeurs du joueur et la place retenue ; `scenario.py` le passe toujours, sinon un plein écran choisi dans la démo changerait chaque vérification. Le kit de test fait de même.

## Étapes
Une par commit. Les étapes 1 et 2 peuvent être fusionnées seules.

1. **Options à confirmer** (`options`)
   - `Option.toConfirm()` et sa lecture ; `EngineOptions` : `unconfirmed()` (liste), `confirm()`, `revert()`, `confirmationTimeLeft()` (secondes réelles, 0 sans rien en attente), `setConfirmationSeconds` (15 par défaut).
   - `set`, `reset`, `resetPage` et `resetAll` sur une telle option : valeur et effet tout de suite, rien dans le fichier, délai relancé. Garder la valeur confirmée de chaque option en attente ; revenue à elle, l'option n'est plus en attente.
   - `confirm` écrit tout. `revert` rend toutes les valeurs, puis appelle les effets. Délai compté en temps réel par la boucle (pause et ralenti compris) ; à zéro : `revert` et une ligne INFO. Moteur fermé avant : rien d'écrit. Un `set` d'avant les premiers effets ne demande pas de confirmation.
   - Commande `option` : état « à confirmer » dans `get` et `list`, `option confirm`, `option revert`.
   - Tests sans GL : `EngineOptionsTest`, `OptionEffectsTest` (lot annulé d'un coup, délai relancé, valeur revenue, fermeture, option ordinaire inchangée, effet qui échoue pendant l'annulation), `OptionGenComTest`.
2. **Écrans suivis** (`main/monitors`, `main`)
   - `MonitorConnections` sur le modèle de `GamepadConnections` : un rappel GLFW par processus, un écouteur par moteur, prévenu sur son thread.
   - Écran débranché : les fenêtres dont c'est l'écran passent sur l'écran principal dans leur mode (GLFW a déjà remis en fenêtré un plein écran exclusif) ; aucun handle invalide gardé (`DisplaySettings`, `WindowInfo`) ; `allowedDisplay` respecté ; une ligne INFO. Écran branché : listes relues, aucune fenêtre déplacée.
   - Tests : accroche fausse pour les écouteurs et leur retrait ; choix du nouvel écran en logique pure ; kit GL : débranchement simulé sur une fenêtre cachée.
3. **Options d'affichage** (`EngineOptionKeys`, page « Display », portée machine)
   - `mightylib:display.mode`, `.monitor`, `.resolution`, `.refresh_rate` (à confirmer), `.vsync` (sans confirmation). Défauts tirés d'`EngineConfig.getDisplay()` par `EnginePlugin`.
   - `EngineConfig.setPlayerDisplay(boolean)` (vrai par défaut) : faux = options non enregistrées, place non retenue, pas d'Alt+Entrée.
   - Classe interne `PlayerDisplay` (`main`) : compose l'affichage à partir d'une base, des valeurs et de la liste des écrans (logique pure), l'applique s'il diffère. Appelée avant la création de la fenêtre, puis par les effets.
   - Choix dynamiques lus dans une copie des écrans tenue à jour par l'étape 2, car GLFW ne se lit que sur le thread principal. Résolutions sans doublon, de la plus grande à la plus petite ; fréquences de la résolution choisie. Moteur sans fenêtre : `auto` et `screen` seulement.
   - Propriété `mightylib.window.player_display`, passée par `scenario.py` et le kit.
   - Tests : composition (chaque mode, écran absent, noms en double, résolution et fréquence absentes, propriété de l'écran), défauts du projet, retrait par la configuration ; kit GL : fenêtre créée une fois avec l'affichage voulu, aucun second changement au premier appel des effets.
4. **Place de la fenêtre** (`main`)
   - Position, taille (si redimensionnable) et nom de l'écran, dans un fichier du dossier du joueur propre à la machine (`PlayerData`), écrits quand la fenêtre quitte le mode fenêtré et à l'arrêt, jamais à chaque déplacement. Une fenêtre réduite n'écrit pas sa position.
   - Reprise si une partie saisissable de la barre de titre tombe dans la zone de travail d'un écran branché, sinon centrée. Ignorée avec `mightylib.window.monitor` ; choisir un écran dans les options recentre la fenêtre sur lui. Wayland : taille seulement.
   - Tests : visibilité (écran retiré, plus petit, à gauche du principal en coordonnées négatives), fichier absent ou invalide.
5. **Écran de confirmation et Alt+Entrée**
   - `ConfirmOptionsScreen` (`scenes/screen`, `final`) : question, secondes restantes, « Keep » et « Revert », textes remplaçables ; « Revert » choisi à l'ouverture ; `MenuActions.BACK` annule ; se ferme seul quand plus rien n'attend. Clavier, manette et souris.
   - `EngineActions.TOGGLE_FULLSCREEN` (Alt gauche ou droit + Entrée) : retient le dernier mode plein écran (sans bordure au départ), change et écrit le mode seul ; sans effet pendant une confirmation. Entrée est cachée aux menus et à la scène jusqu'à son relâchement.
   - Tests du kit : garder, annuler, laisser passer le délai, au clavier seul puis à la manette seule ; Alt+Entrée sur un `MenuScreen` ouvert ne valide rien.
6. **Démo, manuel, docs** : sections suivantes, puis suite complète, `scenario.py`, `manual.py build`, « Bilan ».

## Démo
- Zone `modes` de `Windows2D` : elle change et rétablit l'affichage par `setDisplay` ; y ajouter les cinq options et l'ouverture de `ConfirmOptionsScreen`, sans nouvelle scène. Lire `demo/CLAUDE.md` avant.
- Manuel, en anglais : guide `player-options.md` complété (options d'affichage, option à confirmer, écran de confirmation, retrait), exemple testé à côté de `PlayerOptions`.

## Documents à mettre à jour à la fin
- `docs/architecture/options.md`, `contextes-fenetres.md`, `ecrans.md`, `entrees.md` (action), `donnees-joueur.md` (fichier de la place).
- `docs/debug-tools.md` (`option confirm`, `option revert`, propriété, `scenario.py`), `docs/tests.md`, `docs/decisions.md` (confirmation dans les options, affichage composé).
- `docs/limites.md` : résolution du bureau changée par le système en cours de jeu (GLFW ne prévient pas) ; écran rebranché non repris avant le lancement suivant.
- `docs/current.md` : retirer « Réglages d'affichage du joueur ».
- `docs/notes-moteur.md` d'Historia et de Dualz, section « Options », marquées « (moteur, branche `feature/player-display`) » : options à montrer, écran de confirmation, Alt+Entrée, moteur à réinstaller ; pour Dualz, `setPlayerDisplay(false)` en mode borne.
- Supprimer ce plan (par `/pr-ml`).

## Hors périmètre
- L'écran d'options tout fait (objectif suivant de `docs/current.md`) : ici, la zone de la démo suffit.
- « Agrandissement net non entier » (`docs/limites.md`, « Contextes, fenêtres et boucle »).
- Affichage par fenêtre ou par contexte : seule la fenêtre principale.
- Les boîtes `manques-moteur.md` d'Historia et de Dualz étaient vides le 2026-12-27.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A : Opus 5.6, effort `high` pour les étapes 1 à 4 (API publique, ordre du démarrage, états en attente) ; Opus 5.6, effort `medium` pour l'étape 5 ; Sonnet 5.6, effort `medium` pour l'étape 6.
- Discussion B : Opus 5.6, effort `high` (relire un gros diff au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/reglages-affichage.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/player-display`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur : débrancher un écran pendant un plein écran exclusif, puis sans bordure ; laisser passer les 15 s ; fermer le jeu de force pendant l'attente, puis le relancer ; déplacer la fenêtre sur le second écran et relancer ; Alt+Entrée dans un menu. La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/player-display`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Les six étapes sont faites, dans l'ordre, sur `feature/player-display`.

### Écarts au plan et raison
- **Délai** : le tick qui suit un changement ne compte pas ; un changement d'écran peut durer plusieurs secondes, le joueur les perdrait.
- **`-Dmightylib.window.player_display=off`** (et le kit) : les options d'affichage restent utilisables pendant l'exécution, seules la lecture et l'écriture sont coupées ; sinon `scenario.py` et les tests ne pourraient pas les vérifier.
- **Taille virtuelle** : sans `setVirtualSize`, c'est la taille fenêtrée du projet. Elle suivait sinon la taille retenue ou le mode du joueur.
- **Écran débranché** : l'option de l'écran n'agit plus jusqu'à ce que sa valeur change ; sans aucun écran, les fenêtres en attendent un.
- **Place** : ni lue ni écrite avec `-Dmightylib.window.monitor` (lancement à part) ; une fenêtre agrandie ou réduite n'écrit pas la sienne.
- **Alt+Entrée** : le « dernier mode plein écran » est le dernier gardé, jamais un mode essayé puis annulé. L'action est toujours déclarée, mais ne fait rien avec `setPlayerDisplay(false)`. Les frappes répétées d'une touche cachée ne vont plus ni aux champs ni à la console : Entrée tenue y aurait validé.
- **Bug corrigé en route** (`Window.place`) : passer de sans bordure à fenêtré gardait la taille de l'écran.
- **Bug trouvé en jeu, corrigé** : la zone de la démo ouvrait un `ConfirmOptionsScreen` par tick, car une scène reste mise à jour sous ses écrans. Une page `Screen` n'a pas ce défaut ; Javadoc, manuel et notes des jeux le disent, test `Windows2DGLTest`.
- Les commits des étapes 1 à 4 étaient d'abord partis sur `dev` local (une autre discussion avait changé la branche du dossier) ; replacés avant tout push, contenu identique.

### Vérifié
- Suite complète (`mvn -o -q test`) verte sur le commit « Docs: display of the player… ». Depuis : la zone de la démo, la Javadoc et un texte de `ConfirmOptionsScreen`, `Windows2DGLTest`. Relancés après ces changements : `DemoScenesTest`, `Windows2DGLTest`, `PublicJavadocTest`, `ConfirmOptionsScreenGLTest`.
- `python -m unittest discover -s tools/tests` et `python tools/manual.py build` (relancé après la dernière page changée) : verts.
- En jeu, `scenario.py` sur `Windows2D` : vsync, sans bordure, un seul écran de confirmation, « Revert » à l'Entrée, Alt gauche puis Alt droit + Entrée, `leakcheck` sans fuite, 0 erreur ; deux captures relues.
- Le plein écran exclusif n'a jamais été lancé, ni par les tests ni en jeu (il change l'écran de l'utilisateur).

### À vérifier à la main (sans `scenario.py`, qui ignore les valeurs du joueur)
Démo, scène `Windows2D`, zone `modes` : 4 mode, 5 écran, 6 résolution, 7 fréquence, 8 vsync.
- Débrancher un écran pendant un plein écran exclusif, puis sans bordure : la fenêtre passe sur l'écran principal ; rebranché, elle n'y revient qu'au lancement suivant.
- Laisser passer les 15 s : l'affichage revient seul.
- Fermer le jeu de force pendant l'attente, puis le relancer : il s'ouvre dans l'affichage d'avant.
- Déplacer la fenêtre sur le second écran, quitter, relancer : elle s'y ouvre à la même place.
- Alt+Entrée dans un menu : l'affichage change, rien n'est validé.
- Une résolution et une fréquence autres que celles de l'écran en plein écran exclusif.

### Notes des jeux
Section « Options » (Dualz) et ligne du menu Options (Historia) de leur `docs/notes-moteur.md` : écrites, **non commitées** dans ces deux dépôts.
