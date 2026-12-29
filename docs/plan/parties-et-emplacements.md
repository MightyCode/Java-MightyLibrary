# Parties et emplacements

**Statut : décisions 1 à 14 validées (2026-12-29) ; 15 à 20 proposées, valables sauf remarque de l'utilisateur.**

Premier objectif de `docs/current.md` (« Sauvegardes de partie »). Les objectifs suivants (objets, versions et mods ; résumé libre ; cartes modifiées et Lua ; test d'acceptation) s'appuient sur l'objet et le format posés ici.

## Pour démarrer
- Lire : `docs/current.md` ; `docs/architecture/donnees-joueur.md` (surtout « Fichier sûr » et « Arrêt ») ; `docs/architecture/entites.md`, « État persistant » ; `docs/architecture/boucle.md`, « Fin de la JVM » et « Échec signalé au joueur » ; `docs/decisions.md`, « Fichiers sûrs du joueur » ; points 7, 14 et 16 de `docs/bonnes-pratiques.md` ; `demo/CLAUDE.md` avant de toucher une scène ; `docs/manuel.md` avant de toucher le manuel.
- Branche : `feature/game-saves`, depuis `dev` à jour.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- `main/PlayerData` et `main/SafeFile` : écriture atomique, dernière version demandée par fichier, copie `.bak` de la dernière version valide, `.invalid`. `SafeFile.read()` rend `VALID`, `BACKUP`, `DAMAGED` ou `ABSENT`, `IOException` pour un fichier refusé par le système ; `exists()` voit la copie et les opérations en attente sans lire le contenu. Le contenu est vérifié à l'appel de `write`, sur le thread de l'appelant. `IContentCheck.JSON` accepte tout objet JSON bien formé. `PlayerData.list` rend aussi les `.bak` et `.invalid`.
- Un `delete` suivi d'un `write` sur le même `SafeFile` : l'ancien contenu ne devient jamais la copie du nouveau.
- `entities/EntityStates` : `global()`, `map(nom)`, `of(EntityId)`, `isRemovedForGood(id)`, `resetMap`, `clear`, `toJson`, `FromJson`, `save`, `Load`. `entities/EntityState` : valeurs typées et drapeau `removedForGood`, posé par `Entity.removeForGood()` et lu par `EntityWorld.spawnMap`. Le monde prend un magasin par `EntityWorld.setStates`.
- **Défaut** : `EntityStates.Load` rend un magasin vide avec un WARNING pour un fichier abîmé, et l'écriture suivante perd la partie.
- Arrêt : `EngineLoop.finish` appelle `Engine.shutdown(statut)`, dont `release` commence par `lifecycle().shutdown()` (crochets des plugins), puis `contexts.unloadViews()` (scènes) ; les écritures du joueur sont attendues plus loin (30 s au plus). Un échec passe par `ILoopEntry.failed` (implémenté dans `MainLoop`), avant `shutdown` ; le code de sortie seul ne suffit pas à le reconnaître, une scène le choisit librement.
- Crochets : `registry/LifecycleSection` et `LifecycleHooks` (`onStarted`, `onSceneChanged`, `onShutdown`…), modèle des crochets de plugin.
- Noms refusés par Windows : `main/internal/PlayerFolders` (`isReserved`, privé).
- Commande modèle : `utils/enginecommand/internal/PlayerDataGenCom` (inscrite dans `ListGeneralCommand`, `PlayerData` injectée pour les tests).
- Usages à reprendre : `EntitiesGenCom`, `EntityScripts` (`self.saved`) ; démo `EntitiesLevel` (`entities.json`, gemmes dans `global()`), `JavaPlatformer2D`, `LuaPlatformer2D` (`luaPlatformer.json` ; écrit dans son `unload`, après `level.close()`, pour garder ce qu'un script met dans `self.saved` à son `onRemoved`), `PlatformerLevel`, `SaveSlots2D` ; exemple `LeverRoom` (région `save`, montrée par `manual/en/guides/entity-scripts.md`).
- Tests de la zone : `EntityStatesTest`, `EntitiesGenComTest`, `ScriptComponentTest`, `EntityMethodsTest`, `SafeFileTest`, `PlayerDataTest`, `PlayerDataGenComTest`, `HeadlessEngineTest` (arrêt), `JvmExitHookTest`, `EntitiesLevelTest`, `LuaPlatformerTest`, `SaveSlots2DTest`, `DemoScenesTest`, `LeverRoomTest`.

## Décisions
### Validées
1. **`engine.saves()`** (`GameSaves`) tient les emplacements et **une seule partie en cours**, gardée d'une scène à l'autre, aucune dans un menu : l'écriture à l'arrêt, la commande et plus tard `save.get` en Lua visent celle-là. D'autres parties se lisent sans devenir courantes, et une `GameSave` se construit seule (test, outil).
2. **Une partie = un fichier** `saves/<nom>.json` : résumé, `EntityStates`, une section par espace de noms. Le numéro de format du fichier et la version de chaque section sont écrits dès cet objectif (les ajouter après la sortie d'un jeu obligerait à deviner l'âge des vieux fichiers).
3. **`EntityStates.global()` supprimé** : ces valeurs vont dans la section du jeu, un seul endroit par information.
4. **Lire un emplacement rend un résultat avec un état**, jamais une partie vide à la place d'un échec : `VALID` et `BACKUP` portent la partie ; `ABSENT`, `DAMAGED` et `TOO_RECENT` n'en portent pas ; un fichier refusé par le système reste une `IOException`. Une partie trop récente n'est jamais remplacée en silence par sa copie plus ancienne.
5. **Écriture à l'arrêt** : éteinte par défaut, réglée sur `engine.saves()` et modifiable en cours de jeu (boss, cinématique). Faite au tout début de l'arrêt, avant les crochets des plugins et le `unload` des scènes, le monde encore entier ; jamais après un échec du moteur (état peut-être à moitié modifié).
6. **Rappel « avant écriture »** : la scène y met ce qui ne vit pas dans la partie (position du joueur) ; appelé avant toute écriture de la partie en cours, à l'arrêt ou demandée.
7. `EntityStates.save` et `Load` retirés ; `toJson` et `FromJson` restent. Pas de conversion des anciens fichiers de la démo.
8. **Un seul type `SavedValues`** à la place d'`EntityState` : le retrait définitif passe dans `EntityStates` (`setRemovedForGood(id, …)` à côté d'`isRemovedForGood(id)`). `Entity.state()` rend des `SavedValues`.
9. **Emplacement occupé jamais écrasé sans le dire** : `create(nom)` refuse un emplacement non vide (abîmé et trop récent compris) ; le jeu efface d'abord, après confirmation du joueur.
10. **Écrire ailleurs** : `writeAs(nom, remplacer)` déplace la partie en cours vers cet emplacement (la suite s'écrit là, sinon l'écriture à l'arrêt écraserait celui que le joueur voulait garder), `writeCopy(nom, remplacer)` écrit une copie sans déplacer. L'écriture à l'arrêt vise l'emplacement en cours, ou un emplacement donné par le jeu (`auto`).
11. **Noms** : `[a-z0-9_-]`, 1 à 32 caractères, noms réservés de Windows refusés, sans sous-dossier. Règle pour les parties la limite de casse de macOS. Le titre écrit par le joueur ira dans le résumé.
12. **Entiers de 64 bits** (`getLong`, `setLong`) dans `SavedValues` : graine du jeu, date.
13. **Commande `saves`** (`DEV`) : lister avec l'état de chacun, montrer le contenu, écrire la partie en cours, effacer. Pas de chargement : la scène doit être refaite, seul le jeu sait comment.
14. **`SaveSlots2D` passe à la nouvelle API dès cet objectif** et reste la scène du groupe. Les deux plateformers de la démo ont chacun leur emplacement.

### Proposées, valables sauf remarque
15. **Forme du rappel** : une méthode de `Scene` à redéfinir (`onSaving(GameSave)`, vide par défaut), appelée pour les scènes chargées, et `registry.lifecycle().onSaving(…)` pour un plugin. Pas d'abonnement à retirer : un rappel oublié d'une scène quittée écrirait de vieilles valeurs. Une exception du rappel : ERROR, rien n'est écrit, la future échoue ; l'ancienne partie reste.
16. **Écriture demandée dans un `unload` pendant l'arrêt** : acceptée, elle remplace celle du début de l'arrêt si elle vise le même emplacement. C'est le moyen de garder ce qu'un script écrit à son `onRemoved`. Le moteur ne la bloque pas après un échec : le jeu l'a demandée, et la version précédente reste dans `.bak`.
17. **Effacer l'emplacement en cours** ferme la partie : sinon l'écriture à l'arrêt la ferait revenir.
18. **Remplacer** (`writeAs`, `writeCopy` avec `remplacer`) efface d'abord l'occupant : sa version ne devient jamais la copie de secours d'une autre partie. L'emplacement d'arrêt donné par le jeu est écrit normalement (sa copie est l'écriture précédente), sauf s'il tient une partie trop récente : rien n'est écrit, WARNING.
19. **Threads** : `read` et `list` de tout thread (un menu peut lire sur un worker) ; la partie en cours et ses écritures sur le thread principal.
20. **Pas de protection contre la triche** : le fichier reste lisible et modifiable à la main, comme pour `SafeFile`.

### API visée (package `saves`, `EXPERIMENTAL`)
| Type | Contenu |
|---|---|
| `SavedValues` | les accès d'`EntityState` sans `removedForGood`, plus `getLong` et `setLong` ; constructeur public |
| `SaveSection` | `version()` (1), `values()` |
| `GameSave` | constructeur public (partie vide), `states()`, `section(espace)` (créée au premier appel, nom vérifié comme un espace d'`Identifier`), `sections()`, `toJson()`, `FromJson(JSONObject)` |
| `ESaveState` | `VALID`, `BACKUP`, `ABSENT`, `DAMAGED`, `TOO_RECENT` |
| `SaveResult` | `state()`, `hasSave()`, `save()` (`IllegalStateException` sans partie) |
| `GameSaves` | ci-dessous |

`GameSaves` :
- `list()` : noms triés, emplacements dont seule la copie existe compris, ceux en cours d'effacement exclus (`SafeFile.exists`) ; `exists(nom)` ; `read(nom)` sans rendre courante.
- `create(nom)` : partie neuve, courante, rien sur le disque avant la première écriture ; `load(nom)` : lit, et rend courante si l'état porte une partie (sinon la partie en cours ne change pas).
- `hasCurrent()`, `current()` (`IllegalStateException` sans partie), `currentSlot()`, `close()` (retour au menu, n'écrit rien).
- `write()`, `writeAs(nom, remplacer)`, `writeCopy(nom, remplacer)`, `delete(nom)` → `CompletableFuture<Void>`. Mauvais usage (pas de partie, nom interdit, emplacement occupé sans `remplacer`, appel depuis `onSaving`) : exception à l'appel, pas une future en échec.
- `setWriteOnExit(boolean)`, `isWriteOnExit()`, `setExitSlot(nom)` (`null` : l'emplacement en cours).

### Format du fichier
```json
{
  "format": 1,
  "summary": {},
  "states": {"maps": {}, "entities": {}},
  "sections": {"historia": {"version": 1, "values": {"coins": 12}}}
}
```
- Vérification donnée à `SafeFile` : un objet JSON (`IContentCheck.JSON`) avec un entier `format` d'au moins 1 ; au format connu, la partie entière doit se relire, donc un JSON bien formé qui n'est pas une partie fait lire la copie.
- `format` plus grand que celui du moteur : valide pour `SafeFile`, rendu `TOO_RECENT`.
- Un entier qui dépasse 32 bits se relit en `long`. Un flottant entier s'écrit sans décimale et se relit en entier : `getFloat` l'accepte déjà, à garder.

## Étapes
Un commit chacune. Les étapes 1 à 5 laissent `dev` utilisable ; la branche se fusionne entière.

1. **`SavedValues`** : `saves/SavedValues` (et `package-info`, `module-info` : `exports` et liste des packages `EXPERIMENTAL`), `EntityState` supprimé, retrait définitif dans `EntityStates`, `global()` retiré. Suivre `Entity`, `EntityWorld`, `EntityScripts` (`self.saved` garde sa limite de 32 bits, son message aussi), `EntitiesGenCom` (`entities state` sans valeurs globales). Les gemmes d'`EntitiesLevel` vont provisoirement dans des `SavedValues` du niveau (étape 6 les met dans la partie).
   Tests : `SavedValuesTest` (types, défauts, long, clé vide, flottant non fini), `EntityStatesTest` et `EntitiesGenComTest` adaptés (retrait définitif sans valeur, `resetMap` qui l'oublie, aller-retour JSON).
2. **`GameSave`** : contenu, sections, JSON, vérification du contenu (interne).
   Tests : `GameSaveTest` (aller-retour, partie vide, section inconnue gardée, espace refusé, `format` absent, nul ou plus grand, JSON d'autre chose, types refusés).
3. **`GameSaves`** : tout sauf l'arrêt, `Engine.saves()` créé dans `setupCore` après `playerData`, `Scene.onSaving` et `LifecycleSection.onSaving`. Règle des noms : rendre partageable `isReserved` de `PlayerFolders`.
   Tests, avec l'exécuteur manuel de `PlayerDataTest` : `GameSavesTest` (noms ; liste avec `.bak` seul, `.invalid`, écriture et effacement en attente ; chaque état de lecture ; copie plus ancienne d'une partie trop récente jamais rendue ; `create` sur emplacement occupé, abîmé, trop récent ; `load` en échec qui garde la partie en cours ; `writeAs` et `writeCopy`, occupant jamais devenu copie ; effacer l'emplacement en cours ; rappel appelé, qui lève, qui réécrit).
4. **Écriture à l'arrêt** : drapeau d'échec du moteur posé par l'entrée de `MainLoop.failed`, écriture en tête de `Engine.release`, sous `activate()`.
   Tests : `HeadlessEngineTest` ou un `SaveOnExitTest` (éteinte, allumée, sans partie, après une exception d'un tick, emplacement `auto` neuf, occupé, trop récent, rappel qui voit la scène encore chargée, `write` dans `unload` qui gagne) ; `JvmExitHookTest` : partie écrite par une JVM fille arrêtée.
5. **Commande `saves`** : `SavesGenCom` (`DEV`), sans argument la partie en cours et les réglages d'arrêt, `list`, `show [nom]`, `write`, `delete <nom>` ; complétion des noms ; `data` complètes. Un emplacement illisible est listé avec son état, jamais une erreur de la commande.
   Tests : `SavesGenComTest`.
6. **Démo et manuel** (section « Démo ») ; `EntityStates.save` et `Load` retirés.
   Tests : `EntitiesLevelTest`, `LuaPlatformerTest`, `SaveSlots2DTest`, `LeverRoomTest` adaptés.
7. **Documents**, puis une seule fois : suite complète, `manual.py build`, vérification en jeu :
   `python tools/scenario.py "scene SaveSlots2D" wait-loaded "?saves" "?saves list" "leakcheck SaveSlots2D"`, et une partie écrite à la fermeture du jeu.

## Démo
- **`SaveSlots2D`** (même scène, zone des emplacements) : 1 2 3 choisissent et chargent un emplacement, `+` `-` et clic gauche changent la partie, F5 écrit, F8 abîme le fichier, F9 relit, Suppr efface. À ajouter : une touche qui écrit une partie « trop récente » (`format` augmenté, par `PlayerData`), une qui allume l'écriture à l'arrêt ; le texte montre l'état rendu. Une partie abîmée ou trop récente demande d'effacer avant d'en créer une. Position du carré mise dans la partie par `onSaving`.
- **`JavaPlatformer2D`** (`EntitiesLevel`) et **`LuaPlatformer2D`** : emplacements `java-platformer` et `lua-platformer`, partie fermée en quittant la scène ; le niveau reçoit une `GameSave` (les tests en donnent une neuve), les gemmes vont dans la section de la démo. `LuaPlatformer2D` garde son écriture dans `unload`.
- **Manuel** : région `save` de `LeverRoom` avec `GameSaves` ; `entity-scripts.md` relu. Le guide complet des sauvegardes vient avec le test d'acceptation (`current.md`).

## Documents à mettre à jour à la fin
- `docs/architecture/` : nouveau `sauvegardes.md` et sa ligne dans `index.md` ; `entites.md` (« État persistant »), `donnees-joueur.md` (utilisateurs de `SafeFile`, `SaveSlots2D`, arrêt), `boucle.md` (ordre de l'arrêt), `structure.md` (package `saves`), `demo.md`.
- `docs/debug-tools.md` (commande `saves`, `entities state`), `docs/decisions.md` (nouvelle section : décisions 1 à 20 utiles à long terme), `docs/tests.md`.
- `docs/limites.md` : boucle bloquée à la fin de la JVM (l'écriture à l'arrêt n'a pas lieu, seules les écritures déjà demandées aboutissent) ; coût de l'écriture sur le thread principal, tant qu'il n'est pas mesuré.
- `docs/later.md` : « Casse des chemins de `PlayerData` », réglée pour les parties seulement.
- `docs/current.md` : ligne de l'objectif supprimée, introduction et choix restants des suivants mis à jour (« Continuer » avec un emplacement `auto` demande la date du résumé ; `SaveSlots2D` n'est plus à décider).
- `docs/notes-moteur.md` d'Historia et de Dualz, marqué « (moteur, branche `feature/game-saves`) » : remplacer la note `SafeFile` qui demande d'attendre les parties ; chez Historia, remplacer aussi celle qui cite `states().save` et `EntityStates.Load` ; dire que l'ajout demande de réinstaller le moteur.
- Boîtes `docs/manques-moteur.md` des deux jeux : vides à la planification, rien à supprimer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Objets Java dans une section, conversions entre versions, section plus récente que le jeu, déclaration des sections : objectif « Objets, versions et mods » de `current.md`.
- Date, temps de jeu, capture : « Résumé libre ». Le champ `summary` est écrit vide ici.
- Cartes modifiées, `save.get` et `save.set` en Lua : « Cartes modifiées et Lua ».
- Coût mesuré (milliers d'états, centaines de parties) : « Test d'acceptation ». À surveiller : l'écriture forme le JSON puis le relit pour le vérifier.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.6, effort `high` (API durable, ordre de l'arrêt, pertes de données possibles).
- Discussion A, étapes 5 à 7 : Sonnet 5.6, effort `medium` (commande sur un modèle existant, migration, documents).
- Discussion B : Opus 5.6, effort `high` (relire un gros diff au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/parties-et-emplacements.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/game-saves`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`SaveSlots2D` : écrire, abîmer, relire, partie trop récente ; fermer la fenêtre avec l'écriture à l'arrêt allumée puis relancer ; les deux plateformers : gemmes et leviers retrouvés). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/game-saves`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** : les sept étapes, un commit chacune, sur `feature/game-saves`. État décrit dans `docs/architecture/sauvegardes.md`.

**Ajouts et précisions au-delà du plan**
- `EntityStates.removedForGood()` et `GameSaves.exitSlot()` : nécessaires à `entities state` et à `saves`.
- Lecture stricte : `states`, `summary` et `sections` sont exigés et une partie d'un autre type est refusée ; sinon un fichier amputé se lirait comme une partie vide.
- `writeAs` et `writeCopy` vers l'emplacement en cours valent `write()` ; `create`, `load` et `close` sont refusés aussi depuis `onSaving`.
- Emplacement d'arrêt donné par le jeu mais refusé par le système (`IOException`) : gardé, WARNING, comme une partie trop récente.
- `onSaving` : de la fin de `launch()` à la fin de `unload()`, les scènes puis les plugins. Une fenêtre secondaire en cours de fermeture n'est plus parmi les contextes : son `onSaving` n'est pas appelé si son propre `unload` écrit.
- Démo : `DemoSaves` (emplacement unique des deux plateformers) ; un emplacement illisible est gardé, la partie se joue sans être écrite (WARNING qui donne la commande d'effacement).
- `SaveSlots2D` : F4 (version suivante) et F6 (écriture à l'arrêt), F7 étant prise par l'espace de couleur de la démo. Les deux réglages du moteur sont remis en quittant la scène.
- Les anciens fichiers de la démo (`data/entities.json`, `data/luaPlatformer.json`) ne sont plus lus ; un ancien `data/saves/slot1.json` se montre abîmé, Suppr le vide.
- Page du manuel touchée : `guides/entities.md` (anglais, sans traduction) ; `entity-scripts.md` relue, rien à y changer.
- Couverture non relancée, plancher inchangé (la CI le vérifie).

**Vérifié**, sur `c0285bce5` (seul ce bilan vient après)
- Suite complète (`mvn -o -q test`) : 6983 tests, 0 échec, 27 ignorés, sous Windows.
- `python tools/manual.py build` : les deux langues construites.
- En jeu (`scenario.py`) : `saves` et `saves list` dans `SaveSlots2D`, `leakcheck SaveSlots2D` sans fuite, 0 ERROR ; écriture à l'arrêt allumée par F6 puis jeu quitté par la commande `exit` : `saves/slot3.json` écrit avec le compteur et la position du carré.
- `manual.py affected` liste les pages qui citent `Scene`, `Engine` ou `Entity` : seules `entities.md` et `entity-scripts.md` ont été relues, à voir en discussion B pour `concepts/scene-life-cycle.md` (`onSaving` n'y est pas cité).
- Non testé : arrêt par signal sous Linux (test ignoré sous Windows, la CI le lance).

**À vérifier à la main**
- `SaveSlots2D` : F5 deux fois avec un compteur différent, F8 puis F9 (état `backup`, version d'avant) ; F5, F4 puis F9 (`too recent`, plus de partie en cours), Suppr puis F5.
- `SaveSlots2D` : F6, changer le compteur, fermer la fenêtre par sa croix, relancer : le compteur et le carré sont retrouvés.
- `JavaPlatformer2D` : prendre une gemme, tirer le levier, quitter la scène, revenir : tous deux retrouvés. `LuaPlatformer2D` : pareil avec le levier de la grille.
