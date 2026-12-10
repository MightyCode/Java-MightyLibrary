# Inspecteur des valeurs réglables (hiérarchie | inspecteur, fenêtre du moteur et page web)

**Statut : validé.**

Décisions prises :
- Fenêtre en deux zones à la Unity : **hiérarchie** (nœuds seulement) | **inspecteur** (valeurs du nœud choisi), avec un **champ de recherche**.
- Arbre **déduit des identifiants**, sans API de catégorie : `game:entities.player.gravity` → `game` › `entities` › `player` › `gravity` ; un groupe d'objet est un nœud (`world#2` › `gravity` ; nom de groupe pointé `entities.player` → `entities` › `player#2`).
- Deux sections à la racine : **Réglages** (valeurs globales, une racine par espace de noms : `demo`, `game`, un mod…) et **Objets** (groupes vivants, qui apparaissent et disparaissent avec leurs objets).
- Enfants d'un nœud dans l'**ordre de déclaration** (groupes dans leur ordre de création) ; plus de tri alphabétique.
- Inspecteur : valeurs directes du nœud en haut, puis **une section repliable par sous-nœud** (comme les composants d'un GameObject).
- Ajouts : **valeur changée marquée**, nombre de changements par nœud dans la hiérarchie, **`reset` d'un nœud** ; **description et lieu de déclaration** visibles ; **moniteurs** (valeurs observées en lecture seule, typés + texte) ; **boutons** (actions du jeu).
- Moniteurs et boutons **dans les groupes seulement** (ils tiennent du code du jeu : vivants avec leur objet, fermés à son `unload`, aucune scène capturée par un global).
- Deux vues du même modèle : la **fenêtre du moteur** (`tweak window`, évolution de `TweakPanel`) et une **page web**.
- Page web servie par un **serveur HTTP de debug générique** du moteur (pages enregistrables, commande au niveau `DEV`), démarré **à la demande** par une commande qui rend l'URL avec son jeton ; changements **poussés** par Server-Sent Events.
- État de la fenêtre (nœud choisi, sections repliées, recherche) gardé dans le **dossier du joueur** (debug seulement) ; celui de la page dans le `localStorage` du navigateur.
- Un seul plan, une seule branche ; la partie web dans les dernières étapes.

## Pour démarrer
- Lire : `docs/architecture.md`, « Valeurs réglables » et « Commandes » ; `docs/debug-tools.md`, commande `tweak` et « Serveur de debug » ; `docs/decisions.md`, « Valeurs réglables » ; `docs/later.md`, « Fenêtre des valeurs réglables » (section Thème) et « Valeurs réglables exposées aux scripts » ; `manual/en/guides/tweak-values.md`.
- Lire `C:\Autres\Projet\historia-vision-stone\documents\manques-moteur.md` (pas lu pendant la planification : dépôt absent de la machine Linux) ; ranger chaque ligne qui touche le sujet dans ce plan, `current.md` ou `later.md`, et la supprimer du fichier du jeu à la fin.
- Branche de sujet depuis `dev` : `feature/inspecteur-tweaks`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` (cible `window Tweaks`, `input click x y`), en prévenant l'utilisateur. La page web se vérifie dans le navigateur intégré (`mcp__Claude_Browser__*`).

## Contexte : ce qui existe
- `mightylib/src/main/java/io/github/mightycode/mightylib/tweaks/` (package `EXPERIMENTAL`) :
  - `Tweaks` : globaux `namespace:path` (`Identifier`), `globals()` (ordre de déclaration du processus, `TweakRegistry`), `group(nom)`, `groups()` (groupes du moteur du thread, ordre de création), `all()`, `find(id)`.
  - `TweakGroup` : valeurs d'un objet, identifiant `groupe.nom`, nom unique par moteur (`world`, `world#2` ; aucun contrôle des points dans le nom), `tweaks()` dans l'ordre de déclaration, `close()`. Utilisateurs : `ArcadeWorld2D`, `MovingCameraComponent` (`camera`), `FollowCamera2DComponent` (`follow_camera`).
  - `Tweak<S>` et ses types (`BoolTweak`, `IntTweak`, `FloatTweak`, `EnumTweak`, `Vector2Tweak`, `ColorTweak`, `StringTweak`) : `id`, `type()` (`ETweakType`), `text`/`setText` (chemin unique d'écriture, refus = `IllegalArgumentException`), `description`/`describe`, lieu de déclaration, `onChange`.
  - `EngineTweaks` : valeurs par moteur, groupes du moteur, fenêtre du moteur ; `TweakFile` : `tweaks.txt` (debug).
  - Fenêtre : `TweakWindowView` (560 × 680, persistante, une par moteur, `setProjectInputs(false)`) → `TweakPanel` (393 lignes : liste **plate**, lignes de 58 px, filtre, case, curseur, flèches d'enum, champs validés par Entrée, `reset`, ligne d'état, souris et clavier bruts, rafraîchi tous les 10 ticks en relisant `Tweaks.all()`) → `TweakPanelModel` (sans GL : filtre, **tri par identifiant**, défilement, `ControlOf`, `FieldTexts`/`JoinFields`, `SliderFraction`/`SliderText`, `NextChoice`).
- Commande `tweak` (`utils/enginecommand/internal/TweakGenCom`) : `list [filtre] [--changed]` (data : `id`, `type`, `value`, `default`, `constraints`, `changed`, `site`, `description`), `get`, `set`, `reset <id>|--all`, `changes`, `window`.
- Serveur de debug (`utils/enginecommand/internal/DebugServer`) : TCP brut, une commande par ligne → une ligne JSON ; client `ICommandSource` ; suivi du journal (`console follow`). Un navigateur ne peut pas lui parler.
- Ressources du moteur : source `mightylib/src/main/resources/assets/mightylib/` (shaders, textures, configs…), lue par la pile des sources (une source plus haute, jeu ou mod, peut ajouter des fichiers).
- `module-info.java` : pas de `jdk.httpserver`.
- Tests : `TweaksTest`, `TweakGroupsTest`, `TweakFileTest`, `TweakGenComTest`, `TweakPanelModelTest`, `TweakPanelGLTest` (kit), `HeadlessEngineTest` (debug/release), manuel `RunnerTest`. Démo : `Tweaks2D`, `PhysicsCratesScene`. Manuel : `manual/en/guides/tweak-values.md`.

## Décisions
- **Chemin d'un nœud = préfixe d'identifiant** : `demo:crates` (Réglages), `entities.player#2` (Objets). Les segments sont séparés par `.` ; l'espace de noms est le premier nœud des Réglages ; le nom d'une valeur de groupe peut aussi contenir des points (sous-nœuds). Une valeur et un nœud de même chemin (`a.b` valeur et `a.b.c`) : la valeur reste une feuille, le nœud existe à côté (cas permis, montré tel quel).
- **Valeurs globales = réglage du type** (une valeur pour tous les joueurs, comme un prefab), **valeurs de groupe = réglage de l'instance**. Documenté dans le manuel.
- **Entrées d'un nœud** : valeurs (`Tweak`), moniteurs, boutons, dans leur ordre de déclaration commun. Une interface commune publique (nom suggéré : `ITweakEntry` : `id()`, `name()`, `description()`, lieu) ; `TweakGroup.entries()` rend tout dans l'ordre ; `tweaks()` inchangé.
- **Moniteurs** (`TweakMonitor`, `final`) : `group.watchFloat(nom, DoubleSupplier)`, `watchInt(IntSupplier)`, `watchBool(BooleanSupplier)`, `watchVector2(nom, Vector2fc)` (objet lu), `watchColor(nom, Color4f)` (objet lu), `watchText(nom, Supplier<String>)` ; `type()` (`ETweakType`), `text()` au format de `TweakFormat`. Lus **sur le thread principal du moteur du groupe, seulement quand ils sont montrés** (fenêtre au rythme de son rafraîchissement, page web à sa demande) : aucun coût dans le jeu sinon. Jamais écrits, jamais dans `tweaks.txt`. Graphes d'un nombre : plus tard.
- **Boutons** (`TweakButton`, `final`) : `group.button(nom, Runnable)` ; `press()` exécute l'action sur le thread principal du moteur du groupe ; une exception = `Logger.Error` (catégorie des tweaks), montrée dans la ligne d'état / la page, le jeu continue.
- **Aucun global pour les moniteurs et les boutons** : une scène qui veut un bouton « recharger » ouvre son groupe (`Tweaks.group("level")`, fermé à l'`unload`).
- **Version de l'ensemble** : un compteur par moteur (et un pour le registre des globaux) augmente à chaque déclaration, ouverture ou fermeture de groupe ; l'arbre n'est reconstruit que quand il change (plus de `Tweaks.all()` relu tous les 10 ticks). Des milliers de valeurs : la hiérarchie et l'inspecteur n'aplatissent que les nœuds dépliés et ne dessinent que les lignes visibles.
- **Recherche** : sur l'identifiant et la description, sans casse ; la hiérarchie ne garde que les chemins qui mènent à un résultat (dépliés), l'inspecteur que les entrées trouvées ; vider la recherche rend les plis d'avant.
- **Nœud choisi qui disparaît** (groupe fermé au changement de scène) : la sélection passe au plus proche parent encore là ; quand un groupe du même nom revient (`world` à la visite suivante de la scène), la sélection mémorisée par chemin le retrouve.
- **Changements comptés** : une valeur différente de son défaut est marquée (couleur `CHANGED` actuelle) ; un nœud montre le nombre de valeurs changées sous lui ; `reset` d'un nœud remet toutes ses valeurs (sous-nœuds compris) au défaut, par `tweak reset <nœud>`.
- **Commande `tweak`** (chemin unique de la fenêtre, de la page et de la console) : `tweak tree [nœud] [--search texte] [--depth n]` (data : sections, nœuds avec `path`, `name`, `changed`, `children`, entrées avec `kind` = `value`|`monitor`|`button`, plus les champs de `list`) ; `tweak reset <id|nœud>|--all` ; `tweak press <id>` ; `tweak get` lit aussi un moniteur ; `tweak set` d'un moniteur ou d'un bouton refusé avec sa raison ; `tweak list` donne `kind`. Complétion des nœuds et des boutons.
- **État de la fenêtre** : `tweaks-window.json` dans le dossier du joueur (par `PlayerData`, debug seulement, jamais en release) : nœud choisi (chemin), plis de la hiérarchie et des sections, recherche, place du séparateur ; lu à l'ouverture, écrit à chaque changement de ces états (rares).
- **Fenêtre** : 900 × 680 par défaut, hiérarchie ≈ 35 % ; toujours dessinée par le panneau du moteur (pas encore de thème ni de composants GUI : `later.md`).
- **Serveur HTTP de debug générique** (`utils/enginecommand/internal/DebugHttpServer`, `com.sun.net.httpserver`, `requires jdk.httpserver;` dans `module-info.java`) :
  - Démarré à la demande par la commande `web` (`DEV`) : `web` = démarre si besoin et rend l'URL `http://127.0.0.1:<port>/?token=<jeton>` (data : `url`, `port`, `pages`) ; `web stop` ; `web pages`. Port `EngineConfig.setDebugHttpPort(int)` (défaut 7780, libre suivant, `-1` = désactivé), un port par moteur comme le serveur TCP ; arrêté avec le moteur. **Jamais en release** (refus explicite en plus du niveau `DEV`).
  - Sécurité : écoute sur `127.0.0.1` seulement ; **jeton** aléatoire de 128 bits (`SecureRandom`) par démarrage, exigé à chaque requête (paramètre `token` de la page, puis cookie `HttpOnly; SameSite=Strict` ou en-tête `X-Mighty-Token` pour l'API) ; en-tête **`Host`** = `127.0.0.1:<port>` ou `localhost:<port>` (contre le DNS rebinding) ; **`Origin`** d'un `POST` = la sienne ; aucun en-tête CORS ; refus = 403 sans détail.
  - Routes : `GET /` (liste des pages), `GET /<page>/…` (fichiers statiques de `web/<page>/` lus dans la **pile des sources** : la source du moteur fournit `web/tweaks/`, un jeu ou un mod ajoute une page en posant `web/<nom>/index.html` dans ses ressources, sans API Java) ; `POST /api/command` (une ligne → la même réponse JSON que le serveur TCP, source `web`, niveau `DEV`, exécutée sur le thread principal comme celles du `DebugServer`) ; `GET /api/events` (SSE : événements génériques par sujet, dont `log` comme `console follow` et ceux des tweaks).
  - Threads : l'exécuteur du serveur et les connexions SSE (longues) sur des threads dédiés liés au moteur (`EngineThreads`), pas sur les workers ; une file bornée par client (un client lent perd l'excédent, ne bloque jamais le jeu), comme le suivi du journal.
- **Page des tweaks** (`assets/mightylib/web/tweaks/` : `index.html`, `tweaks.js`, `tweaks.css`, écrits à la main, sans dépendance ni CDN) : même disposition hiérarchie | inspecteur et mêmes contrôles (case, curseur, choix, champs, couleur par `<input type=color>` + alpha) ; lit `tweak tree`, écrit par `tweak set`/`reset`/`press` ; événements SSE `tweaks.changed` (`id`, `value`, `changed`) et `tweaks.tree` (version : relire l'arbre) ; moniteurs du nœud montré relus ~5 fois par seconde par `tweak tree <nœud> --depth 1` (seule interrogation périodique, seulement tant que la page est visible) ; état dans `localStorage`.

## Étapes
Chaque étape compile, passe `mvn -o -q test` et est un commit. Les étapes 1 à 6 peuvent être fusionnées sans la partie web.

1. **Entrées d'un groupe : moniteurs et boutons** — `ITweakEntry` (ou nom retenu), `TweakMonitor`, `TweakButton`, méthodes `watch*`/`button` de `TweakGroup`, `entries()`, version de l'ensemble (`EngineTweaks`, `TweakRegistry`). Javadoc publique (rôle, thread de lecture et d'action, aucune allocation tant qu'un moniteur n'est pas montré). Mises à jour de `PublicFieldsTest`/`KitApiTest` si elles listent ces types. Tests `TweakMonitorsTest` (lecture typée et format, objet lu pour vecteur et couleur, jamais écrit, absent de `tweaks.txt`, nom en collision avec une valeur refusé), `TweakButtonsTest` (action sur le thread principal du moteur du groupe, exception = ERROR et suite, groupe fermé = bouton inerte), `TweakGroupsTest` (ordre commun de `entries()`, version augmentée par déclaration, ouverture et fermeture).
2. **Arbre sans GL** — `TweakTree` (package-private) : construit depuis les globaux et les groupes du moteur, sections Réglages et Objets, segments, ordre de déclaration, chemin = préfixe, `find(chemin)`, nombre de changements par nœud, recherche, reconstruction seulement au changement de version. Tests `TweakTreeTest` : identifiants de la démo (`demo:crates.*`, `world#2.gravity`, `entities.player#2`…), valeur et nœud de même chemin, deux espaces de noms, groupe pointé, ordre, comptes, recherche (ancêtres gardés), aucune reconstruction ni allocation sans changement (`Allocations`), 5 000 valeurs construites en un temps borné.
3. **Commande** — `tweak tree`, `tweak reset <nœud>`, `tweak press`, `get` d'un moniteur, refus de `set` d'un moniteur ou d'un bouton, `kind` dans `list`, complétion des nœuds. Tests dans `TweakGenComTest`. Ligne de `debug-tools.md` mise à jour dans ce commit.
4. **Modèle de l'inspecteur sans GL** — `TweakInspectorModel` (remplace la partie liste de `TweakPanelModel` ; ses fonctions de contrôles restent, avec leurs tests) : sélection par chemin, plis de la hiérarchie et des sections, lignes aplaties de chaque zone, défilement par zone, sélection reportée au parent puis retrouvée, recherche qui garde et rend les plis ; état en JSON (org.json) lu et écrit dans `tweaks-window.json` par `PlayerData` (debug seulement). Tests `TweakInspectorModelTest` (dont l'aller-retour JSON et un état illisible = WARNING et état neuf) ; `HeadlessEngineTest` : fichier ni lu ni écrit en release.
5. **Panneau GL** — `TweakPanel` en deux zones (fichiers séparés au besoin : hiérarchie, inspecteur, contrôles), `TweakWindowView` 900 × 680 ; hiérarchie : flèche de pli, nom, nombre de changements ; inspecteur : en-têtes de section repliables avec leur `reset`, ligne d'une valeur (nom marqué si changé, description, lieu en petit, contrôle, `reset`), moniteur (texte en lecture seule, rafraîchi), bouton ; recherche en haut ; ligne d'état (refus, erreur d'un bouton). `TweakPanelGLTest` mis à jour : clic sur un nœud, pli, section repliée, `reset` d'un nœud, bouton pressé, moniteur qui change, recherche, état retrouvé à la réouverture. Vérification : `python tools/scenario.py "scene Tweaks2D" wait-loaded "tweak window" "window Tweaks" …`.
6. **Démo** — nouvelle scène `TweakInspector2D` (dans `DemoScenes` avec sa description, `DemoCamera.free(this)`) : réglages globaux sur plusieurs niveaux (`demo:inspector.physics.gravity`, `demo:inspector.look.color`…), plusieurs objets mobiles dans des groupes `entities.mover` (`#2`, `#3`) avec valeurs, moniteurs (position, vitesse, nombre de rebonds) et boutons (`respawn`, `freeze`), un groupe `level` avec un bouton « recharger » ; ses groupes fermés à l'`unload`. Passe le test de fumée.
7. **Serveur HTTP de debug** — `DebugHttpServer`, `EngineConfig.setDebugHttpPort`, commande `web`, `requires jdk.httpserver`, routes, sécurité, SSE générique (dont `log`), pages de la pile des sources. Tests `DebugHttpServerTest` (client `java.net.http` dans les tests) : sans jeton, mauvais `Host`, mauvaise `Origin` = 403 ; commande exécutée et même JSON que le TCP ; événement SSE reçu ; page d'une source plus haute servie ; chemin `..` refusé ; port tenu = suivant ; deux moteurs, deux ports ; arrêté avec le moteur ; refusé en release ; client SSE lent qui ne bloque pas. `ModuleDescriptorTest` à jour si besoin.
8. **Page des tweaks** — fichiers de `assets/mightylib/web/tweaks/` ; événements `tweaks.changed` et `tweaks.tree` publiés par `EngineTweaks` (écouteurs existants) ; test Java : la page est servie, un `tweak set` produit son événement, une fermeture de groupe produit `tweaks.tree`. Vérification dans le navigateur intégré : choix d'un nœud, curseur, champ, couleur, bouton, moniteur qui bouge, valeur changée depuis la console du jeu vue aussitôt dans la page.
9. **Docs et manuel** — voir plus bas ; page `manual/en/guides/tweak-values.md` complétée (arbre et chemins, réglage du type contre de l'instance, moniteurs, boutons, fenêtre, page web) avec un exemple de `manual/examples` et son test (moniteur et bouton d'un groupe) ; `python tools/manual.py build`. **Ne pas supprimer ce plan.**

## Démo
- Nouvelle scène `TweakInspector2D` (étape 6) ; `Tweaks2D` et `PhysicsCratesScene` restent telles quelles et apparaissent dans l'arbre.

## Documents à mettre à jour à la fin
- `architecture.md` : « Valeurs réglables » (arbre, entrées, moniteurs, boutons, version, fenêtre en deux zones, état, page web) ; nouvelle section « Serveur HTTP de debug » (au présent) ; arborescence des packages si besoin.
- `debug-tools.md` : commande `tweak` (`tree`, `reset <nœud>`, `press`), commande `web`, section « Serveur HTTP de debug » (jeton, port, pages d'un jeu ou d'un mod, SSE).
- `decisions.md` : arbre déduit des identifiants (pas de catégorie) ; moniteurs et boutons dans les groupes seulement ; serveur HTTP de debug générique sur `jdk.httpserver`, local, à jeton, jamais en release.
- `later.md` : « Fenêtre des valeurs réglables » réduite au thème et aux composants GUI (les deux vues) ; « Valeurs réglables exposées aux scripts » : moniteurs et boutons d'un script dans le groupe de son entité ; nouveaux points : graphes des moniteurs, édition de plusieurs instances à la fois, annuler/refaire, choix d'un objet dans la scène qui choisit son nœud (avec les entités), autres pages web (console, profilage, scènes).
- `licence.md` : rien de nouveau (module du JDK) ; le vérifier.
- `CLAUDE.md` : tests couverts (nouvelles classes de test), commande `web`.
- `current.md` : rien (vide).
- `manques-moteur.md` d'Historia : lignes rangées supprimées.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Thème et composants GUI de la fenêtre : `later.md` (« Fenêtre des valeurs réglables »).
- Valeurs, moniteurs et boutons déclarés par les scripts Lua : `later.md` (« Valeurs réglables exposées aux scripts »).
- Graphes des moniteurs, édition de plusieurs instances, annuler/refaire, choix dans la scène : `later.md` (étape 9).
- Accès distant (autre machine, téléphone) et serveur HTTP en release : non prévu ; à noter dans `futur-discussion.md` si l'utilisateur le demande.
- Séparateur redimensionnable à la souris : sa place est gardée dans l'état ; le glisser peut attendre (à faire seulement s'il ne coûte rien à l'étape 5).

## Questions restantes
- Aucune, sauf les lignes de `manques-moteur.md` d'Historia à ranger au début.

## Modèles recommandés
- Discussion A :
  - Étapes 1 à 4 (API publique des entrées, arbre, commande, modèle) : **Claude Opus 5.5, effort `high`** — API durable et modèle sans GL délicat.
  - Étape 5 (panneau GL, gros fichier) : **Claude Opus 5.5, effort `high`**.
  - Étape 6 (scène de démo) : **Claude Sonnet 5.5, effort `medium`**.
  - Étape 7 (serveur HTTP, sécurité, threads) : **Claude Opus 5.5, effort `high`**.
  - Étapes 8 et 9 (page web, docs, manuel) : **Claude Sonnet 5.5, effort `medium`**.
- Discussion B (`/pr-ml`) : **Claude Opus 5.5, effort `high`** — gros diff avec API publique et sécurité HTTP à relire au regard du plan.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/inspecteur-tweaks.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/inspecteur-tweaks`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `TweakInspector2D` : `tweak window`, choix d'un nœud, plis, recherche, curseurs, `reset` d'un nœud, bouton `respawn`, moniteurs qui bougent, fenêtre retrouvée au lancement suivant ; `web` puis l'URL dans un navigateur : mêmes gestes, valeur changée dans la console vue dans la page ; build release (`-Ddemo.release=true`) : ni `tweak window` ni `web`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/inspecteur-tweaks`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan ».

## Bilan (discussion A)

### Fait
- Étapes 1 à 9, un commit chacune (plus un correctif entre 5 et 6, voir les écarts) : moniteurs et boutons (`TweakMonitor`, `TweakButton`, `ITweakEntry`, `ETweakEntryKind`), versions des ensembles ; `TweakTree` sans GL ; commande `tweak` (`tree`, `reset <nœud>`, `press`, `get` d'un moniteur, `list` avec `kind`) ; `TweakInspectorModel` et `TweakWindowState` sans GL ; `TweakPanel` en deux zones (900 × 680) ; scène `TweakInspector2D` ; `DebugHttpServer`, `EngineConfig.setDebugHttpPort`, commande `web` ; page `web/tweaks/` et événements `tweaks.changed`/`tweaks.tree` ; docs (`architecture.md`, `debug-tools.md`, `decisions.md`, `later.md`, `licence.md`, `CLAUDE.md`) et manuel (`guides/tweak-values.md`, exemple `MovingPlatform` et `MovingPlatformTest`).

### Écarts au plan, et pourquoi
- `watchColor(nom, Vector4fc)` au lieu de `Color4f` : `Color4f` l'implémente, et une couleur JOML du jeu passe aussi.
- `TweakButton.lastFailure()` en plus : la page et la commande montrent l'échec du dernier appui sans relire le journal.
- **Correctif ajouté** (commit `Tweaks: a button runs its action in the view of its declaration`) : pressé par la commande ou la fenêtre des tweaks, le bouton `level.reload` de la scène n'avait pas sa vue (« The engine has no camera ») ; l'action entre désormais dans la vue courante à la déclaration (sa scène). Testé (`TweakButtonsTest.actionRunInTheViewOfItsDeclaration`).
- Chemins des sections : `@settings` et `@objects` (le `@` ne peut pas être un identifiant : aucune collision avec un groupe).
- Noms de groupe à points (`entities.player`) : un identifiant va au groupe dont le nom est le plus long préfixe (`a.b` avant `a` pour `a.b.c`).
- `tweak list` inclut aussi les moniteurs et les boutons (avec `kind`), comme `tree`.
- Release de l'état de la fenêtre : vérifié dans `TweakInspectorModelTest` (`TweakWindowState.Of` rend `null` hors debug), pas dans `HeadlessEngineTest`.
- Pas de réservation du port HTTP dans `EngineProcess` : chaque serveur lie lui-même son port (le suivant s'il est tenu), deux moteurs ont donc deux ports (testé), sans état du processus à libérer.
- Page web : les moniteurs sont relus par `tweak tree <nœud montré>` (sous-arbre entier, pas `--depth 1`), seulement si ce sous-arbre a des moniteurs et que la page est visible ; l'arbre est aussi relu quand `builds` change, ce qui couvre les groupes oubliés par le ramasse-miettes (aucun événement pour eux) et les globaux déclarés plus tard.
- `manques-moteur.md` d'Historia : non lu, le dépôt du jeu n'est pas sur cette machine (Linux) ; ses lignes rangées sont à supprimer à la discussion B ou depuis Windows.
- Limite connue, documentée dans `architecture.md` : tant qu'un arbre (commande, fenêtre) tient des entrées, un groupe jamais fermé reste vivant.

### Vérifié, et comment
- Suite complète `mvn -o -q test` (GL compris) verte ; nouveaux tests : `TweakMonitorsTest`, `TweakButtonsTest`, `TweakTreeTest`, `TweakInspectorModelTest`, `TweakPanelGLTest` (réécrit), `DebugHttpServerTest` (10), `WebGenComTest` (4), `TweaksWebPageTest`, `MovingPlatformTest` ; compléments de `TweakGroupsTest`, `TweakGenComTest`, `TweakPanelModelTest`.
- En jeu (`scenario.py`) : `TweakInspector2D` (arbre, `tweak press entities.mover#2.freeze` puis moniteur `frozen` = `true`, `level.reload`, `leakcheck` sans fuite, 0 erreur et 0 warning), fenêtre `Tweaks` capturée en deux zones (réglages sur plusieurs niveaux).
- Page web dans le navigateur intégré (`--keep-open`, `web`) : chargement par l'adresse à jeton, choix d'un nœud, moniteur `position` qui bouge, bouton `freeze` (moniteur `frozen` à `true`), curseur `bounce`, couleur par le sélecteur, `reset` d'une section (compteurs à 0), recherche, `tweak set` envoyé au jeu (`--attach`) vu aussitôt dans la page, flux d'événements connecté.
- Manuel : `python tools/manual.py build` complet (Javadoc et doclint compris, Maven en ligne une fois pour le plugin Javadoc absent du dépôt local) et `python -m unittest discover -s tools/tests` verts.
- Plancher de couverture (`tools/coverage_floor.json`, 86 %) non relevé : à relire sur le chiffre du CI de la branche.

### À vérifier à la main
- Scène `TweakInspector2D` : `tweak window` ; choisir un nœud dans la hiérarchie, plier et déplier (hiérarchie et sections de l'inspecteur), rechercher (`bounce`), glisser un curseur, `reset` d'un nœud, bouton `respawn`, moniteurs `position`/`velocity` qui bougent ; déplacer le séparateur, fermer le jeu, relancer : nœud, plis, recherche et séparation retrouvés.
- `web` dans la console, puis l'adresse de `tweaks` dans un navigateur : mêmes gestes ; une valeur changée dans la console du jeu se voit aussitôt dans la page ; fermer l'onglet ne laisse aucun problème au jeu.
- Build release (`-Ddemo.release=true`) : ni `tweak window` ni `web`.
- Sous Windows : la page dans le navigateur par défaut (sélecteur de couleur, curseurs), le port 7780 libre ou le suivant pris.
