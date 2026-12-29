# Sauvegardes : objets, versions et mods

**Statut : validé** (2026-12-29).

Premier objectif restant de `docs/current.md` (« Objets, versions et mods »). Le résumé, les cartes modifiées, `save.get`/`save.set` en Lua et le test d'acceptation sont les objectifs suivants.

## Pour démarrer
- Lire `docs/architecture/sauvegardes.md`, « Fichier sûr » de `docs/architecture/donnees-joueur.md`, « Sauvegardes de partie » de `docs/decisions.md`, points 7, 14 et 16 de `docs/bonnes-pratiques.md`, `demo/CLAUDE.md` avant l'étape 6.
- Branche : `feature/save-objects`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
Chemins relatifs à `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- `saves/GameSave` : `states()`, `section(espace)`, `toJson`, `FromJson`, constructeur public (partie vide, pour un test ou un outil). `saves/SaveSection` : `version()` (toujours 1 pour une section neuve, jamais comparée) et `values()` (`SavedValues` : booléen, entier, flottant, texte).
- `saves/GameSaves` : `read` (tout thread) rend un `SaveResult` ; `load` et `create` prennent la partie ; l'écriture privée `write(slot, replace, move)` appelle `beforeWrite` puis `toJson`, dans un `try` dont l'échec n'écrit rien.
- `saves/SaveFormat.CHECK` relit toute la partie (`GameSave.FromJson`) à chaque lecture **et à chaque écriture** du `SafeFile` : aucune conversion ni lecture d'objet du jeu ne doit y passer.
- `main/Engine.setupCore` crée `saves` avant `EngineRegistry.Collect` : les déclarations n'existent pas encore à ce moment.
- **Défaut** : un fichier au `format` connu est `VALID` même si une section vient d'une version suivante du jeu ou d'un mod ; elle serait relue de travers, puis écrasée.
- Modèles à réutiliser : `options/Option` et `registry/OptionsSection` (constante typée, déclarée, espace de noms imposé par `registry.checkNamespace`), `registry/Registrations.freeze` (vérifications au gel), `SavesAccess` (accès internes).
- Tests : `GameSaveTest`, `GameSavesTest`, `SaveOnExitTest`, `EntityStatesTest`, `SavesGenComTest`, `EngineRegistryTest` ; kit `SaveOnExitGLTest` ; démo `DemoSavesTest`, `SaveSlots2DTest`, `SmokeCases` (variante `slots`).

## Décisions
### Objets
- **`SavedObject<T>`**, constante typée comme une option : `SavedObject.of("jeu:inventory", Inventory::new, Inventory::FromJson, Inventory::toJson)` (création, lecture d'un `JSONObject`, écriture en `JSONObject`). Toujours un objet JSON, jamais un tableau nu : une propriété s'y ajoute sans casser le format.
- **Objet vivant tenu par la partie** : `save.get(INVENTORY)` rend toujours le même objet, créé au premier appel ; `save.set(INVENTORY, valeur)` le remplace. Écrit à chaque écriture, sans `setDirty` (oublié, il perd des données ; modèle de NeoForge) ni `onSaving`.
- **Lecture et écriture sans GL, lecture de tout thread** : `GameSaves.read` s'appelle depuis un worker.
- **Déclarés dans le registre**, donc tous lus au chargement : un objet illisible se voit au menu, pas en pleine partie. `get` d'un objet non déclaré dans une partie du moteur : `IllegalStateException` qui nomme `registry.saves()`. Une partie faite par `new GameSave()` (test, outil) accepte tout objet : elle ne connaît aucun registre.
- **Un jeu qui n'a que des valeurs simples ne déclare rien** : sa section est en version 1.

### Versions et conversions
- `registry.saves().version(3).object(INVENTORY).upgrade(1, étape).upgrade(2, étape)` : une étape par numéro, de `n` vers `n + 1`, appliquées dans l'ordre, sur la partie lue et avant toute lecture d'objet.
- **Une étape reçoit les données, jamais les classes du jeu** (l'ancienne classe n'existe plus) : `SaveUpgrade`, avec `values()` (les `SavedValues` de la section), `object(nom)`, `setObject(nom, json)`, `removeObject(nom)` (JSON brut) et `states()` (les `EntityStates` de la partie). Les seules données d'un autre espace de noms qu'elle voit sont ces états.
- **`EntityStates.move(de, vers)` et `renameMap(de, vers)`** : objet Tiled supprimé puis recréé (limite notée par Historia), carte renommée. Source absente : rien ; cible déjà occupée : `IllegalStateException` (la conversion échoue, rien n'est écrasé).
- **Étape manquante, en trop ou en double : erreur au gel du registre**, donc au démarrage chez le développeur, jamais chez le joueur.
- **Tous les numéros de version sont comparés avant la première étape** ; plusieurs plugins à convertir : dans l'ordre d'`addPlugin`.
- **Section absente (mod ajouté)** : elle naît à la version déclarée, sans conversion.
- **Section sans plugin (mod retiré)** : gardée en JSON brut, objets et version compris, et réécrite telle quelle ; convertie quand le mod revient.
- Un plugin présent qui ne déclare rien vaut version 1. Un objet que son plugin ne déclare plus reste en JSON brut (une étape l'enlève).

### Refus
- **Échec d'une étape ou de la lecture d'un objet : état `FAILED`**, partie refusée, fichier intact, ERROR au journal. Ni `DAMAGED` (le fichier est sain, une version corrigée du jeu le relira) ni la copie lue à la place. `FAILED` plutôt que `NOT_CONVERTED` : l'état couvre aussi un objet illisible sans conversion.
- **Section plus récente que son plugin : `TOO_RECENT`**, partie refusée, mod compris ; retirer le mod la rend jouable, sa section étant alors gardée telle quelle.
- **Cause donnée au menu** : `SaveResult.namespace()` (espace de noms en cause, `null` si c'est le fichier) et `problem()` (texte anglais pour le journal ou un rapport, `null` sans problème).
- L'écriture à l'arrêt vers un emplacement à part ne remplace pas une partie `FAILED`, comme une partie `TOO_RECENT`.

### Original gardé avant une conversion
- **Un seul par emplacement**, `saves/<nom>.before-update.json` (un point dans le nom : jamais pris pour un emplacement), octets du fichier tel qu'il a été lu. Le `.bak` ne suffit pas : la deuxième écriture le remplace.
- Demandé avec la **première écriture** de la partie convertie dans l'emplacement d'où elle vient ; rien sur le disque avant. Écriture de l'original ratée : ERROR, redemandée à l'écriture suivante (le `.bak` tient encore l'original entre-temps). Une conversion suivante le remplace.
- `writeAs` et `writeCopy` vers un autre emplacement n'en font pas : le fichier d'origine reste où il était. `delete` et un remplacement effacent celui de l'emplacement visé ; l'écriture à l'arrêt n'y touche pas.
- **Reprise** : `hasOriginal(nom)` et `restoreOriginal(nom)` (l'original redevient la partie, celle d'avant devient la copie `.bak`, la partie en cours est fermée si c'est la sienne), et `saves restore <nom>`.

### Fichier
- Une section gagne `"objects": {"inventory": {…}}`, toujours écrit et exigé, comme les autres parties. `format` reste 1 : aucun jeu n'a encore publié. Conséquence : les parties de la démo déjà dans `data/saves/` deviennent `DAMAGED`, à effacer.

## Étapes (une par commit)
1. **Objets d'une partie** : `saves/SavedObject`, `GameSave.get` et `set`, `SaveSection` (JSON brut des objets, objets vivants), `GameSave.toJson`/`FromJson`, format `objects`. Écriture qui lève ou rend `null` : l'écriture de la partie échoue, l'ancien fichier reste. Tests `GameSaveTest` : aller-retour, même instance, `set`, objet inconnu gardé, `objects` absent refusé, écriture qui lève (`GameSavesTest`).
2. **Déclaration et refus** : `registry/GameSavesSection` (pas `SavesSection`, trop proche de `SaveSection`), `EngineRegistry.saves()`, `Registrations` (déclarations gelées, une par plugin, version 1 par défaut), création de `saves` après la collecte dans `Engine.setupCore` ; `GameSaves.read` compare les versions puis lit les objets déclarés, hors de `SaveFormat.CHECK` ; `ESaveState.FAILED`, `SaveResult.namespace()` et `problem()`, `isKeptAtExit`. Tests : `EngineRegistryTest` (espace de noms, double, registre gelé), `GameSavesTest` (section plus récente du jeu puis d'un mod, plugin retiré, objet illisible, cause), `SaveOnExitTest`.
3. **Conversions** : `ISaveUpgrade`, `SaveUpgrade`, `upgrade(from, étape)`, chaîne vérifiée au gel, `EntityStates.move` et `renameMap`. Tests : 1 → 3 en deux étapes, étape manquante, en trop ou en double, étape qui lève (fichier intact, `FAILED`), aucune étape lancée si une section est trop récente, ordre des plugins, mod ajouté, mod retiré puis remis deux versions plus tard, `EntityStatesTest`.
4. **Original et reprise** : `GameSaves` (octets gardés par le `SaveResult` jusqu'à la première écriture), `hasOriginal`, `restoreOriginal`, commande `saves restore <emplacement>`, `saves list` (`namespace`, `problem`, `original`). Tests : `GameSavesTest` (rien avant la première écriture, deuxième écriture, `delete`, remplacement, `writeAs`, original raté puis redemandé, absent de `list()`), `SavesGenComTest`.
5. **Kit** : `TestEngine.readSave(texte JSON)` → `SaveResult`, lu avec les plugins du jeu : un jeu garde dans ses ressources de test une partie de chaque version publiée et vérifie qu'elle se relit. Test du kit avec un plugin à deux versions.
6. **Démo**, puis suite complète et vérification en jeu.
7. **Documents**.

Les étapes 1 à 4 se fusionnent ensemble (le format et les états changent) ; 5 et 6 pourraient suivre seules.

## Démo
Zone `slots` de `SaveSlots2D` (pas de nouvelle scène) : un petit inventaire en objet Java dans la section `demo`, déclarée en version 2 par `DemoPlugin` avec une étape 1 → 2 ; une touche écrit le fichier au format de la version 1, une autre lui donne une section d'une version suivante ; le texte montre l'état, la cause et l'original. `DemoSaves`, `JavaPlatformer2D` et `LuaPlatformer2D` suivent sans changement. `Greenhouse2D` reste au test d'acceptation. Manuel : pas d'exemple ici, les pages viennent avec le test d'acceptation (`current.md`) ; une phrase dans `manual/en/guides/entities.md` (objets et versions).

## Documents à mettre à jour à la fin
- `docs/architecture/sauvegardes.md` (contenu, états, conversions, original), `plugins-registre.md` (section `saves`), `entites.md` (`move`, `renameMap`), `kit-de-test.md`.
- `docs/debug-tools.md` (`saves restore`, `data` de `saves list`), `docs/decisions.md` (section des sauvegardes), `docs/tests.md`.
- `docs/current.md` : objectif retiré ; le modèle décrit en tête suit. `docs/limites.md` : lecture d'un `EntityStates` d'un mod retiré gardée sans tri, si elle reste vraie.
- Boîte d'Historia (`docs/manques-moteur.md`, trois lignes du 2026-12-29), rangée ici puis supprimée de son fichier :
  - gravité des particules tirée au hasard (`[min, max]` par axe, comme `speed`) : `later.md`, « Petites demandes d'Historia » ;
  - `setSolid(false)` au tick de l'arrivée laisse l'entité un tick en arrière : `limites.md`, « Physique arcade », *(bug relevé)* ;
  - exemple `gate.lua` du manuel, arrivée testée par `left == 0` : `limites.md`, « Manuel », *(bug relevé)*, à corriger dans une petite branche à part.
- Notes pour les jeux, `docs/notes-moteur.md` d'Historia et de Dualz, « Parties et emplacements », marquées « (moteur, branche `feature/save-objects`) » : objets, versions, `move`, état `FAILED`, réinstallation du moteur nécessaire ; retirer d'« Pas encore dans le moteur » ce qui y est.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Objets d'une section vus par les scripts : « Cartes modifiées et Lua » ne prévoit que les valeurs simples ; à reprendre si un jeu le demande (`docs/limites.md`, « Scripts », à la fin de ce point).
- Résumé, cartes modifiées, Lua, pages du manuel, coût mesuré d'une grosse partie : `docs/current.md`.
- Abandonner les parties trop anciennes (plus vieille version acceptée) : pas de besoin, chaque étape reste.
- Découverte et dépendances des mods : `docs/later.md`, « Modding ».

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.6, effort `high` (API publique durable, fichiers du joueur, ordre des écritures). Étapes 5 à 7 : Sonnet 5.6, effort `medium` (kit, démo, documents).
- Discussion B (`/pr-ml`) : Opus 5.6, effort `high` (relire la perte de données possible au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/sauvegardes-objets-versions.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/save-objects`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`SaveSlots2D`, zone `slots` : partie de version 1 convertie puis écrite, original repris, section trop récente refusée avec sa cause). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/save-objects`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2026-12-29)
### Fait
Les sept étapes, un commit chacune, plus un petit commit de code (`adfb58b15`) après la relecture. Notes commitées sur `dev` d'Historia et de Dualz (pas poussées), les trois manques d'Historia rangés dans `later.md` et `limites.md`.

### Écarts au plan et précisions
- **La section de chaque plugin est toujours écrite** dans une partie du moteur (création et chargement), même vide, `mightylib` compris. Le plan ne le disait pas : un jeu qui ne garde que des états d'entités n'aurait eu aucune section, donc aucun numéro de version, et sa conversion aurait été sautée comme celle d'un mod ajouté.
- `SaveUpgrade.object(nom)` rend un `Optional<JSONObject>`, modifiable sur place, plutôt que `null` pour un objet absent.
- Deux `SavedObject` ne sont égaux que si c'est la même constante : une seule par identifiant.
- L'original reste après `restoreOriginal` (jusqu'à `delete`, un remplacement ou une autre conversion) : reprendre deux fois est possible.
- Touches de la démo : I ajoute un objet, O écrit la version 1, V la version suivante, R reprend l'original.

### Restes acceptés
- Un original dont l'effacement a échoué reste seul dans le dossier (échec au journal).
- `restoreOriginal` passe devant une écriture encore en attente du même emplacement.

### Vérifié
- Suite complète et tests Python des outils (258) sur `6701f8d04` : aucun échec.
- En jeu sur `6701f8d04` (`scenario.py`, `SaveSlots2D`, emplacement 3) : partie écrite, mise en version 1, convertie (objets retrouvés, rien sur le disque avant l'écriture), original gardé à la première écriture, repris, section en version 3 refusée (`TOO_RECENT`, `demo`, cause), emplacement effacé avec sa copie et son original. Aucune erreur ; cinq avertissements, tous sur `data/saves/slot1.json`.
- `manual.py build` sur `6701f8d04` : construit dans les deux langues.
- `tools/analyse.py` : rien dans les fichiers nouveaux ; les deux constats d'`Engine` (`failed`, `screenRate`) sont d'avant la branche.
- Pas lancé : `tools/coverage.py` (plancher non relevé).

### À vérifier à la main (`SaveSlots2D`, zone `slots`)
Le texte et l'affichage n'ont été lus que par les commandes, pas vus à l'écran.
1. Touche 3, I deux fois, F5, puis O et F9 : l'inventaire est le même ; F5 : « Original before a conversion : kept ».
2. R puis F9 : la partie d'avant la conversion revient, l'original reste.
3. V puis F9 : état « too recent », la cause nomme `demo`, le texte tient dans la zone ; Delete vide l'emplacement.
4. `data/saves/slot1.json` (26 décembre, ancien format de la démo) est `DAMAGED` : Delete sur l'emplacement 1 l'efface.
