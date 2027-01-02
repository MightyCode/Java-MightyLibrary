# Succès (`achievements`)

**Statut : validé** (2027-01-02).

Un jeu déclare ses succès, les débloque de trois façons (directement, par un comptage, sur un fait du jeu dans un contexte précis), les retrouve au lancement suivant, les annonce à l'écran et les liste. Une plateforme (Steam) pourra s'y brancher sans rien changer.

**Critère de fin** : par la seule API publique, un jeu déclare un succès en une ligne et le débloque en une ligne ; il est gardé hors des parties, annoncé par-dessus toute scène et visible dans un écran prêt ; un mod ajoute un succès sur un fait du jeu sans toucher au code du jeu ; un plugin de test qui joue le rôle d'une plateforme reçoit tous les succès, y compris ceux d'avant son installation.

## Pour démarrer
- Lire : `docs/architecture/options.md` (modèle suivi : constante typée, section du registre, fichiers par espace de noms), `services.md` (overlays, `replace`), `donnees-joueur.md` (« Fichier sûr »), `rejeux.md`, `ecrans.md` (`OptionsScreen`, `RollingScreen`), `scripts.md` (modules du moteur), `docs/decisions.md` (« Options du joueur », « Plugins, registre, services et scènes », « Réseau et intégrations »), points 7, 14 et 16 de `docs/bonnes-pratiques.md`.
- Branche de sujet, depuis `dev` : `feature/achievements`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- **Aucun succès dans le moteur ni dans les jeux.** `docs/later.md`, « Succès », prévoit : déclaration, progression, déblocage, enregistrement local, notification, accroche pour une plateforme. L'écran de liste et la suspension sont ajoutés par ce plan.
- **Demandes** : Historia (`documents/03-monde-et-salles.md`, « Succès » : 100 % découverts et 0 récupéré, finir sous un temps, sans mourir, défi propre à une salle) ; Dualz (`documents/04-questions-ouvertes.md`, 13 : première victoire, victoire sans perdre de vie, dix parties). Boîtes `manques-moteur.md` des deux jeux vides : rien à ranger ni à supprimer.
- **Modèles à suivre** :
  - constante typée immuable : `options/Option.java`, `saves/SavedObject.java` ; section : `registry/OptionsSection.java`, `registry/GameSavesSection.java` ; état du moteur : `options/EngineOptions.java`, créé dans `Engine.setupCore` ; fichiers : `options/OptionFile.java` sur `main/SafeFile.java` ; accès interne : `options/internal/OptionsAccess.java` (`AccessSlot`) ;
  - boucle : `Engine.update` appelle `OptionsAccess.options().tick(options, time.realDeltaTime())` ; `Engine.loadResources` finit par `lifecycle().started()` ; `Engine.shutdown` appelle `lifecycle().shutdown()` puis attend les écritures ;
  - overlay d'un service : `IEngineService.displayOverlay`/`overlayLayer` (console : 1000), exemple complet `demo/…/main/TickCounterService.java` (vue `OverlayView`, taille virtuelle, `GAMMA`) ;
  - écran prêt : `scenes/screen/OptionsScreen.java` (police, style, sons, `ScrollArea`), barre : `graphics/renderer/_2D/shape/GaugeRenderer.java` ;
  - module Lua : `options/internal/ScriptOptions.java`, colle `assets/mightylib/scripting/options.lua`, enregistré par `main/internal/EngineScriptModules.java` ; commande : `utils/enginecommand/internal/OptionGenCom.java`, enregistrée par `ListGeneralCommand` ;
  - rejeux : `replay/Replays.java` (`Real`, `startPlayback`, `restoreReal`), `ReplayHeader`.
- **Pas de bus d'événements général** : `EntitySignals` vit dans un monde d'entités et disparaît avec lui. Un bus est noté dans `later.md`, « Modding ».
- **Ailleurs** : Steam débloque sur appel du jeu et garde un cache local hors ligne ([guide](https://partner.steamgames.com/doc/features/achievements)) ; Unreal peut lier un succès à des seuils de statistiques ([doc](https://dev.epicgames.com/documentation/unreal-engine/achievements-interface-in-unreal-engine)) ; Minecraft déclare des critères sur des faits du jeu ([doc](https://docs.neoforged.net/docs/resources/server/advancements)) ; Xbox note que laisser la plateforme décider à partir d'événements rend les succès plus durs à vérifier ([doc](https://learn.microsoft.com/en-us/gaming/gdk/docs/services/player-data/achievements/live-achievements-eb-vs-tm)).

## Décisions
1. **La condition s'écrit dans le succès, le jeu signale des faits.** Un fait (`GameFact<T>`) porte son contexte, un objet du jeu. Le jeu le signale une fois, à l'endroit où il arrive ; chaque succès déclare le cas qui l'intéresse. Pourquoi : aucune condition dispersée dans le jeu, et un mod s'y branche.
2. **Trois déclenchements** : direct (`unlock`), comptage (un seuil sur un `PlayerCounter`), contexte (un fait et une condition).
3. **Les compteurs sont une notion à part, au joueur, toutes parties confondues.** Un seul appel fait avancer les paliers 10, 100 et 1000, et un succès ajouté dans une mise à jour tient compte du passé. Un compteur peut se nourrir lui-même d'un fait (`counts`) : « trois morts en backflip » est un compteur et un seuil, pas une quatrième forme de succès.
4. **Ce qui ne vaut que pour une partie reste au jeu** (temps, morts de cette partie, salle traversée sans poser la Pierre), dans sa sauvegarde, et arrive par le contexte d'un fait (« partie finie » porte le nombre de morts).
5. **Les faits ne servent qu'aux succès.** Pas de bus général ; le jour où il existe, il pourra les alimenter.
6. **Le jeu décide quand suspendre** (`setSuspended`) : triches, entraînement, démo. Le moteur ne suspend rien de lui-même.
7. **Notification fournie, remplaçable**, et **écran de liste fourni**, remplaçable.
8. **Lua débloque et compte**, et lit l'état ; les faits restent en Java.
9. **La vérité est le fichier du joueur**, hors des parties : effacer ou recharger une partie ne retire pas un succès. Un succès débloqué le reste ; seule la commande de développement le remet à zéro.
10. **Pas d'interface de plateforme** : une plateforme est un plugin qui lit `list()` au démarrage, envoie ce qui est débloqué, puis écoute `onUnlocked`. Cohérent avec `decisions.md` (« API propre à Discord, pas d'interface commune ») : une interface commune se déduira d'implémentations réelles. Un faux plugin de test prouve que c'est suffisant.
11. **Un rejeu ne débloque rien pour de vrai** : il part de l'état d'alors, sans annonce, écouteur ni fichier ; l'état réel revient à la scène suivante.
12. **Déclaration en code seulement**, comme les options : une condition est du code. Pas de fichier de succès.
13. **Package au statut `EXPERIMENTAL`**, comme `options` et `saves`.

## API visée
```java
// Constantes du jeu
static final GameFact<Death> PLAYER_DIED = GameFact.of("game:player_died", Death.class);
static final PlayerCounter WINS = PlayerCounter.of("game:wins");
static final PlayerCounter FLIP_DEATHS = PlayerCounter.of("game:flip_deaths")
        .counts(PLAYER_DIED, Death::inBackflip);

static final Achievement SECRET_ROOM = Achievement.of("game:secret_room")
        .label("Behind the wall").description("Find the hidden room").icon("achievements/secret").hidden();
static final Achievement TEN_WINS = Achievement.counted("game:ten_wins", WINS, 10);
static final Achievement BACKFLIP = Achievement.when("game:backflip", PLAYER_DIED, Death::inBackflip);

// Plugin
registry.achievements().register(SECRET_ROOM, TEN_WINS, BACKFLIP);

// Dans le jeu
engine.achievements().unlock(SECRET_ROOM);
engine.achievements().add(WINS, 1);
engine.achievements().tell(PLAYER_DIED, new Death(...));
```

## Étapes
Un commit par étape. Aucune n'est à fusionner seule, sauf 1 à 3 ensemble (succès gardés, sans rien à l'écran).

### 1. Constantes et section du registre
- Nouveau package `achievements` (`package-info` `@API(EXPERIMENTAL)`, `module-info.java` : export et liste de la Javadoc ; `achievements/internal` en `INTERNAL`).
- `GameFact<T>` (`final`) : `of(identifiant, classe)`. `PlayerCounter` (`final`, immuable) : `of(identifiant)`, `counts(fait[, condition])`, `formerly(identifiants…)`. `Achievement` (`final`, immuable, chaque méthode rend une copie) : `of`, `counted(identifiant, compteur, but)`, `when(identifiant, fait[, condition])`, `label`, `description`, `icon` (nom de texture), `hidden`, `formerly`. Égalité par identifiant. But inférieur à 1 : `IllegalArgumentException`.
- `registry.achievements()` (`AchievementsSection`) : `register(succès…)`, `replace(succès)`, `counter(compteur)` (pour un compteur qu'aucun succès n'emploie ; celui d'un succès est déclaré avec lui), `onUnlocked(écouteur)`. Identifiant hors de l'espace du plugin, déjà pris, ou deux compteurs différents au même identifiant : erreurs habituelles du registre. Un succès peut nommer le compteur ou le fait d'un **autre** espace (mod).
- Tests : `AchievementTest`, `AchievementsSectionTest`.

### 2. État, déblocage et fichier
- `EngineAchievements` (`final`, `engine.achievements()`, créé par `Engine.setupCore` à côté des options, avec ou sans fenêtre, thread principal) : `unlock`, `add(compteur, n)` (n négatif refusé, plafonné à `Long.MAX_VALUE`), `raise(compteur, valeur)` (garde le plus grand : record, nombre de salles vues), `tell(fait, contexte)`, `isUnlocked`, `unlockedAt` (`Optional<Instant>`), `value(compteur)`, `progress(succès)` (0 à 1), `list()` (ordre d'enregistrement), `setSuspended`/`isSuspended`.
- Règles : débloquer deux fois ne fait rien ; succès, compteur non déclaré : `IllegalStateException` ; un fait que rien n'écoute ne coûte qu'une recherche ; compteurs nourris par un fait d'abord, puis succès. Suspendu : aucun de ces appels n'a d'effet et aucune condition n'est appelée. Condition qui lève : rapportée (`Logger.LogException`), les autres succès sont évalués, relancée en mode strict. `unlock` ou `add` appelé depuis un écouteur : traité après, dans l'ordre (pas de récursion).
- Succès à compteur déjà atteint au démarrage (ajouté par une mise à jour) : débloqué juste avant `lifecycle().started()`, annoncé comme un autre.
- Écouteurs `onUnlocked(succès)` : thread principal, ordre des plugins, échec rapporté.
- Fichier `achievements/<espace>.json` par `SafeFile`, un par espace de noms : `{"format": 1, "unlocked": {"ten_wins": "2027-01-02T15:04:05Z"}, "counters": {"wins": 7}}`. Entrées d'un mod retiré gardées ; valeur d'un mauvais type laissée de côté (WARNING) ; fichier et copie abîmés : départ à vide, WARNING, contenu gardé en `.invalid` ; `format` plus grand ou fichier illisible : jamais réécrit. `formerly` : comme les options, une fois, avant toute lecture.
- Écriture : aussitôt à un déblocage ; pour les compteurs seuls, au plus toutes les 10 s de temps réel, à chaque changement de scène et à l'arrêt (après les scènes et les crochets `onShutdown`, avant l'attente des écritures). Un arrêt brutal perd au plus 10 s de comptage, jamais un déblocage demandé au disque.
- Tests : `EngineAchievementsTest` (trois déclenchements, suspension, condition qui lève, appel depuis un écouteur, succès ajouté après coup), `AchievementFileTest` (relecture, abîmé, mod retiré, renommé, format plus grand), `HeadlessEngineTest` (ordre au démarrage et à l'arrêt), et une **fausse plateforme** : plugin ajouté au second lancement, qui reçoit l'ancien succès par `list()` puis le nouveau par `onUnlocked`.

### 3. Rejeux, Lua et commande
- **Rejeux** : l'état des succès et des compteurs, et la suspension, entrent dans `ReplayHeader` ; `AchievementsAccess.replace`/`restore` appelés par `startPlayback` et `restoreReal`, comme la partie. En lecture : ni écouteur, ni annonce, ni fichier. Un rejeu d'avant ce champ se lit (état vide, WARNING).
- **Lua** : module `achievements` : `unlock(id)`, `add(compteur[, n])`, `isUnlocked(id)`, `value(compteur)` ; identifiant inconnu : `ScriptException` qui nomme la commande de liste.
- **Commande** `achievement` (`DEV`) : `list` (état, progression, plugin, en `data`), `unlock <id>`, `add <compteur> <n>`, `reset <id>|--all` (succès et compteurs), `suspend on|off`. `reset` n'est pas dans l'API publique.
- Tests : `AchievementsReplayGLTest` (kit), `ScriptAchievementsModuleTest`, `AchievementGenComTest`.

### 4. Notification
- Service `EngineServices.ACHIEVEMENT_NOTICES` (`mightylib:achievement_notices`), contrat `IAchievementNotices` : `show(succès)`, `setShown(boolean)`, `isShown()`. Le moteur l'appelle à chaque déblocage réel.
- `AchievementNotices` (`final`, celle du moteur) : icône, « Achievement unlocked », libellé ; une à la fois, les suivantes en file ; 4 s de temps réel, pause et ralenti compris ; en haut à droite par défaut ; couche 500 (sous la console), en taille virtuelle de la fenêtre principale. Réglages : `setTitle`, `setCorner`, `setSeconds`, `setFont`, `setFontSize`, `setTextColor`, `setBackground(IGUIDrawable)`, `setSound`. Un jeu la règle par `registry.services().replace(EngineServices.ACHIEVEMENT_NOTICES, engine -> new AchievementNotices(engine).set…)`.
- Icône : référence par propriétaire le temps de l'annonce, montrée quand elle est prête ; introuvable : annonce sans icône, WARNING une fois. Sans fenêtre : le service ne fait rien. Coupée par `setShown(false)` quand une plateforme montre la sienne.
- Objets GL créés à la première annonce, libérés dans `unload`.
- Tests : `AchievementNoticesTest` (file et durées, sans GL), `AchievementNoticesGLTest` (kit : par-dessus une scène et un écran, rien après la fin, aucune fuite).

### 5. Écran de liste
- `AchievementsScreen` (`scenes/screen`, `final`, `mightylib:achievements`, enregistré par `EnginePlugin`, remplaçable) : titre, « 7 / 12 », une ligne par succès dans une `ScrollArea` (icône, libellé, description, date, ou barre et « 7 / 10 » pour un comptage), « Back ». Succès caché non obtenu : « Hidden achievement », sans icône ni description. Non obtenu : atténué. Aucun succès : une ligne le dit. Clavier, souris, manette.
- Aspect et sons réglés comme `OptionsScreen` (`setTitle`, `setHiddenLabel`, `setBackLabel`, `setFont`, `setFontSize`, `setTextColor`, `setStyle`, sons). Un déblocage pendant qu'il est ouvert met la ligne à jour.
- Reprendre le code commun avec `OptionsScreen` au lieu de le recopier ; si cela demande de refactorer `OptionsScreen`, s'arrêter et le demander.
- Tests : `AchievementsScreenGLTest` (kit : lignes, caché, défilement à la manette, mise à jour ouverte).

### 6. Démo, manuel, documents
Voir les deux sections suivantes. Suite complète, `scenario.py` et `manual.py build` sur ce dernier commit.

## Démo
- `SaveSlots2D` (« What the player keeps, in its folder »), nouvelle zone `achievements` : un succès de chaque forme, un caché, un compteur à trois paliers, suspension, touche qui ouvre l'écran de liste. Touches à l'écart de celles réservées (F1, Page Up, Page Down).
- **Acceptation, dans un autre genre que les jeux demandeurs** : `Greenhouse2D` (gestion) reçoit trois ou quatre succès par la seule API publique : première commande livrée (direct), commandes livrées en tout (compteur à paliers), saison finie au but sans plante fanée (fait « saison finie » et son contexte), plus l'écran de liste dans son menu. Ce que cela prouve de plus que la zone : des conditions prises dans des règles existantes sans les réécrire, et l'aspect accordé à un vrai jeu.
- Exemple du manuel : `PlayerAchievements` et `PlayerAchievementsTest` (retrouvés par un second moteur sur le même dossier).

## Documents à mettre à jour à la fin
- `docs/architecture/achievements.md` (nouveau) et sa ligne dans `index.md` ; `services.md` (clé), `ecrans.md` (écran), `scripts.md` (module), `rejeux.md` (état rejoué), `donnees-joueur.md` (dossier `achievements/`), `demo.md` si la liste des zones y est.
- `docs/debug-tools.md` (commande `achievement`), `docs/tests.md` (tests couverts), `docs/decisions.md` (nouvelle section « Succès » : décisions 1, 3, 4, 6, 9, 10, 11).
- `docs/limites.md`, nouvelle section « Succès » : les lignes de « Hors périmètre » qui y renvoient.
- `docs/later.md` : supprimer « Succès » et sa mention dans la feuille de route ; « Steam » pointe vers `architecture/achievements.md`. `docs/current.md` : inchangé.
- Manuel anglais : guide `achievements.md` (dont le cas des triches : `setSuspended` et la marque gardée par le jeu dans sa partie), lien depuis `saves.md` et `player-options.md`.
- Notes pour les jeux, section « Succès », marquées « (moteur, branche `feature/achievements`) », en disant que l'ajout demande de réinstaller le moteur : `docs/notes-moteur.md` d'Historia (succès de fin de partie par un fait, défis de salle en Lua) et de Dualz (première victoire, dix parties, victoire sans perdre de vie).
- Supprimer ce plan (discussion B).

## Hors périmètre
- **Steam** et toute plateforme : `later.md`, « Intégrations plateformes ». L'envoi des compteurs comme statistiques s'y décidera.
- **Textes traduits** des succès : `later.md`, « Thème, tailles automatiques et langues ».
- **Bus d'événements général** : `later.md`, « Modding ».
- **Comptage propre à une partie**, **faits signalés depuis Lua**, **compter des choses distinctes** (« dix salles différentes » : le jeu tient l'ensemble et appelle `raise`), **plusieurs profils de joueur** dans un même dossier : `limites.md`, « Succès », si un jeu le demande.
- **Protection contre un fichier modifié à la main** : aucune, le joueur possède ses fichiers (même choix que les niveaux de commandes).

## Questions restantes
Aucune.

## Modèles recommandés
- **Discussion A**, étapes 1 à 3 : Opus 5.6, effort `high` (API durable, ordre des déblocages, fichiers, rejeux). Étapes 4 et 5 : Opus 5.6, effort `medium` (modèles existants à suivre). Étape 6 : Sonnet 5.6, effort `medium` (démo, manuel, docs).
- **Discussion B** (`/pr-ml`) : Opus 5.6, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/succes.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/achievements`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`SaveSlots2D` zone `achievements` : annonces à la suite, son, par-dessus la pause ; écran de liste au clavier, à la souris et à la manette ; `Greenhouse2D` : une saison jouée ; relance du jeu : succès et compteurs retrouvés). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/achievements`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** (2027-01-02) : les six étapes, sur `feature/achievements`, un commit par étape, puis les corrections des dernières vérifications.

**Écarts au plan et raison**
- Fichier sur `JsonFile` (qui s'appuie sur `SafeFile`) : format, copie et verrou y sont déjà.
- Appel depuis un écouteur ou une condition : l'état change tout de suite, seule son **annonce** attend la fin de celles en cours. Un `isUnlocked` juste après un `unlock` dit toujours vrai.
- Succès qui nomme un compteur non déclaré : erreur du registre au gel, plutôt qu'au premier appel. Écouteur ou condition qui lève : les autres sont appelés, l'exception est relancée à la fin en mode strict.
- Commandes `unlock` et `add` pendant une suspension : une erreur, au lieu d'un « ok » sans effet. Rejeu d'avant ce champ : WARNING seulement si le jeu déclare des succès ou des compteurs.
- Module Lua sans colle écrite en Lua : ses fonctions sont de simples fonctions Java.
- Objets GL de l'annonce libérés après la dernière d'une suite, pas seulement dans `unload` : sinon ils comptent comme une fuite de la scène quittée. Le kit abandonne les annonces en attente dans `toEmptyScene`.
- Une image longue compte 0,25 s au plus pour une annonce : un chargement ne l'avale pas.
- Code commun avec `OptionsScreen` extrait dans `ScreenParts` (package-private), **accepté par l'utilisateur** ; ni l'API ni l'aspect d'`OptionsScreen` ne changent.
- Écran de liste : `setNoneLabel` et `setDayFormat` en plus ; icônes chargées après l'ouverture, pour ne pas la retarder.
- Serre : « sans plante fanée » regarde les bacs à la fin de la saison (une plante fanée débarrassée avant ne compte pas), parce que les règles du jeu ne sont pas réécrites. Le fait est signalé de nouveau quand une saison finie est rouverte : sans effet, le succès est déjà obtenu.
- L'écran montre tous les succès déclarés (dans la démo, ceux de la serre avec ceux des autres scènes) : `limites.md`, « Succès ».

**Vérifié**
- Suite complète sur `cfece9618` : un échec, `LuaGenComTest` (la liste des modules Lua attendue par le test n'avait pas `achievements`), qui a arrêté Maven au module `mightylib` (6 284 tests). Test corrigé et relancé avec tous ceux du kit (926), de la démo (581) et des exemples (140) : aucun échec. Après le changement d'une icône de la démo : `SaveSlots2DTest`, `DemoScenesSmokeGLTest`, `DemoHeadlessTest`.
- Tests des outils (281) et `manual.py build` (après un lien du guide corrigé) : sans erreur.
- En jeu, `scenario.py` : cinq sauts dans `SaveSlots2D` débloquent deux succès, annonce et liste vues sur capture, fichier écrit, aucune fuite (`leakcheck`), aucune erreur ; `Greenhouse2D` se charge.
- Critère de fin : mod sur un fait du jeu (`AchievementsSectionTest`), fausse plateforme ajoutée au second lancement (`HeadlessEngineTest`).

**À vérifier à la main**
- `SaveSlots2D`, zone `achievements` : J cinq fois, deux annonces à la suite, leur son ; les mêmes par-dessus la pause ; G (dé) jusqu'au six et au un (succès caché) ; U suspend.
- L ouvre la liste : clavier, souris et molette, manette.
- `Greenhouse2D` : une saison jouée jusqu'au but ; la liste depuis le menu et depuis la pause.
- Jeu relancé : succès et compteurs retrouvés.
