# Plan — Fichiers sûrs du joueur

**Statut** : validé (choix de conception tranchés par l'utilisateur ; lancer la discussion A vaut accord sur le reste). Premier objectif du gros point « Sauvegardes de partie » (`docs/current.md`).

En bref : `PlayerData` sait lister un dossier ; un nouvel objet `SafeFile` garde à côté d'un fichier sa dernière version **valide**, jamais remplacée par un contenu abîmé ; une écriture ne se perd plus sous Windows quand un autre programme tient le fichier ; les options du joueur passent sur `SafeFile`.

## 1. Pour démarrer
- Branche : `feature/safe-player-files`, depuis `dev`.
- Lire : `docs/current.md` (premier objectif et ligne « Fichier abîmé » du deuxième), `docs/architecture/donnees-joueur.md`, `docs/architecture/options.md` (« Fichiers »), points 7, 14 et 16 de `docs/bonnes-pratiques.md`, `demo/CLAUDE.md` avant l'étape 5.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).
- `docs/current.md`, `docs/later.md` et `docs/limites.md` sont modifiés et non commités sur `dev` (écriture du point « Sauvegardes de partie ») : ils suivent sur la branche, à commiter à part juste après ce plan.

## 2. Contexte : ce qui existe
- `mightylib/src/main/java/io/github/mightycode/mightylib/main/PlayerData.java` (460 lignes, `final`, package `STABLE`) : `write`, `delete` (futures, sur les workers), `read`, `readString`, `exists` (synchrones), `resolve` (bac à sable). Une `FileQueue` par `Path` : `next` (dernière opération demandée, qui remplace la précédente et reprend ses futures) et `running`. `WriteAtomically` : `createTempFile(parent, nom, ".tmp")`, `force(true)`, `ATOMIC_MOVE`, repli `REPLACE_EXISTING` seulement sur `AtomicMoveNotSupportedException`.
- `options/OptionFile.java` : lit par `playerData.read`, copie un JSON invalide en `<fichier>.invalid` dès la lecture et repart des défauts ; une `IOException` de lecture interdit toute écriture de l'exécution (`refused`).
- `utils/enginecommand/internal/PlayerDataGenCom.java` : commande `playerdata`, sans sous-commande.
- `demo/.../scenes/SaveSlots2D.java` : trois emplacements par `write`/`readString`/`delete`.
- Tests : `PlayerDataTest` (exécuteur manuel `ManualExecutor`, `PlayerDataTestAccess`), `PlayerDataGenComTest`, `EngineOptionsTest` (`aFileOfInvalidJsonIsCopiedThenWrittenAgain`, `aFileThatCanNotBeReadIsNeverWritten`), `SaveSlots2DTest`, `HeadlessEngineTest` (arrêt).

**Défauts constatés**
- **Écriture perdue sous Windows** (bug). Mesuré sur NTFS, Java 21 : `Files.move(…, ATOMIC_MOVE, REPLACE_EXISTING)` lève `AccessDeniedException` dès que la cible est ouverte ailleurs, même par `Files.newInputStream` ; `REPLACE_EXISTING` seul lève une `FileSystemException` si le fichier est ouvert sans partage de suppression. Un antivirus, une synchronisation ou une lecture du moteur commencée juste avant suffit. L'ancienne version reste, la nouvelle est perdue après un seul essai.
- **Temporaires abandonnés** : un arrêt brutal entre la création et le renommage laisse un `.tmp`, jamais supprimé.
- **Effacer puis recréer** : l'effacement est fondu dans l'écriture qui le suit. Sans effet aujourd'hui, mais avec une copie de secours l'ancienne partie deviendrait celle de la nouvelle.

**Mesures** (machine de développement) : écrire, forcer et renommer 1 Mio : 18 ms ; lire 1 Mio : 0,5 ms ; vérifier un JSON : 1 ms pour 28 Kio, 5 ms pour 292 Kio, 11 ms pour 1,2 Mio (la première fois environ 10 ms quelle que soit la taille) ; lister 500 fichiers avec leurs attributs : 16 ms.

**Ailleurs** : fichier temporaire, renommage et version précédente en `.bak`, relue quand le principal est abîmé, est le modèle commun. Écueil de deux exemples publiés ([Unity](https://uhiyama-lab.com/en/notes/unity/unity-save-data-versioning-migration/), [Python](https://dev.to/constanta/crash-safe-json-at-scale-atomic-writes-recovery-without-a-db-3aic)) : le `.bak` est remplacé sans vérifier le principal. Réessayer un renommage refusé par Windows : [Go](https://golang.org/issue/37802), [Git](https://timplab.syktsu.ru/admin/git/commit/6ac6f878), [Moby](https://github.com/moby/sys/issues/219). Lister un dossier : [SDL 3](https://wiki.libsdl.org/SDL3/SDL_EnumerateStorageDirectory).

## 3. Décisions
1. **L'appelant dit ce qui est valide**, par `IContentCheck`, avec `IContentCheck.JSON` toute prête. Un fichier tronqué ou rempli de zéros est vu, et un fichier reste modifiable à la main ; une somme de contrôle refuserait toute retouche pour un cas rare (un caractère changé). « Valide » veut dire bien formé, pas compris : une partie d'une version plus récente du jeu est valide.
2. **API générale** : `playerData.safeFile(chemin, vérification)` rend un `SafeFile`. `PlayerData.write` reste sans copie (captures, historique de la console, place de la fenêtre).
3. **Principal absent, copie présente : la copie est lue**, et le résultat le dit. Un joueur qui supprime le fichier à la main voit donc sa partie revenir ; `SafeFile.delete` efface les deux.
4. **Les deux défauts sont corrigés dans cette branche**, avant le reste.
5. **Noms** : `slot1.json.bak` (dernière version valide), `slot1.json.invalid` (dernier contenu abîmé, gardé pour un rapport de bug). Une seule copie : un jeu qui veut un historique utilise plusieurs emplacements.
6. **Le principal n'est jamais absent pendant une écriture** : la copie est écrite à part (atomique, forcée), puis le principal est remplacé. Un renommage du principal en `.bak` coûterait moins, mais laisserait un instant sans principal.
7. **Le contenu à écrire est vérifié à l'appel, sur le thread de l'appelant.** Vérifié sur le worker, un contenu invalide aurait déjà remplacé dans la file une écriture valide en attente. Le coût est documenté ; un gros contenu s'écrit depuis un worker.
8. **Une lecture ne change rien sur le disque** : ni réparation, ni mise de côté. C'est l'écriture suivante qui le fait.
9. **`list` rend ce qui peut être lu** : `.bak` et `.invalid` y sont, les temporaires non. Les parties (objectif suivant) filtreront par extension.
10. **Casse des chemins sous macOS** : hors du sujet, reste à l'objectif « Parties et emplacements ».

## 4. API publique visée
Package `main` (`STABLE`), types `final`, Javadoc d'une ou deux phrases ; noms à garder sauf conflit trouvé en écrivant.

```java
public interface IContentCheck {
    // JSON object in UTF-8
    IContentCheck JSON = …;
    // Any RuntimeException: the content is damaged, its message says why
    void check(byte[] content);
}

public final class PlayerData {
    // Paths of the files directly in this folder ("" : the folder of the player), sorted; empty if it does not exist
    public List<String> list(String folder) throws IOException;
    public SafeFile safeFile(String path, IContentCheck check);
}

public final class SafeFile {
    public String path();
    public CompletableFuture<Void> write(String content);   // and byte[]
    public CompletableFuture<Void> delete();
    public SafeContent read() throws IOException;
    public boolean exists();
}

public final class SafeContent {
    public ESafeState state();          // ABSENT, VALID, BACKUP, DAMAGED
    public Optional<byte[]> bytes();    // present for VALID and BACKUP
    public Optional<String> text();
}
```

**Lecture** (`SafeFile.read`), dans l'ordre :

| Principal | Copie | Résultat |
|---|---|---|
| écriture en attente | – | `VALID`, son contenu |
| effacement en attente | – | `ABSENT` |
| valide | – | `VALID` |
| abîmé ou absent | valide | `BACKUP`, WARNING |
| abîmé | absente ou abîmée | `DAMAGED`, WARNING |
| absent | abîmée | `DAMAGED`, WARNING |
| absent | absente | `ABSENT` |
| refusé par le système | – | `IOException` : ni absent, ni remplacé en silence par une version plus ancienne |

Copie refusée par le système alors que le principal est abîmé ou absent : `IOException` aussi.

**Écriture**, sur un worker :
1. lire le principal ; refusé par le système après les essais : la future échoue, rien n'est touché ;
2. principal identique au contenu à écrire : rien n'est écrit (deux écritures égales n'effacent pas la version d'avant) ;
3. principal valide : ses octets sont écrits dans `.bak` ; abîmé : dans `.invalid`, avec un WARNING, et `.bak` ne bouge pas ; absent : rien ;
4. le principal est remplacé.

L'échec d'une étape arrête la suite : la future échoue et le principal reste.

**Effacement** : `.bak`, puis `.invalid`, puis le principal ; un arrêt au milieu laisse la partie entière, jamais une ancienne version.

**File** : ces opérations passent par la `FileQueue` du principal, à côté de `write` et `delete`. Quand une opération remplace un effacement `SafeFile` pas encore commencé, cet effacement est fait juste avant elle (drapeau porté d'un remplacement à l'autre).

**Refus** : `safeFile` refuse un chemin qui finit par `.bak` ou `.invalid`, et `write` refuse un nom de temporaire (`IllegalArgumentException`). Contenu invalide donné à `SafeFile.write` : future en échec et ERROR (mauvais usage), rien n'est mis en file.

## 5. Étapes (un commit chacune)
1. **Une écriture ne se perd plus quand le fichier est tenu ouvert.** Peut être fusionnée seule.
   - Sortir `WriteAtomically` de `PlayerData` vers une classe package-private du même package (`PlayerFiles`), avec le remplacement, la suppression et la lecture du worker réessayés : attentes croissantes (10, 20, 40… ms), 1 s au plus en tout, puis échec comme aujourd'hui.
   - Réessayer seulement `AccessDeniedException` et la `FileSystemException` exacte (violation de partage) ; jamais un disque plein, un dossier absent ou `AtomicMoveNotSupportedException`, qui garde son repli.
   - Attente non annulable : noter l'interruption, aller au bout, remettre le drapeau (`CLAUDE.md`, Journal).
   - Tests (`PlayerFilesTest`) : déplacement et attente injectés (échec deux fois puis réussite, échec sans fin borné, exception non réessayée, interruption gardée), valables sur tous les systèmes ; sous Windows seulement (`@EnabledOnOs`), fichier vraiment tenu ouvert puis relâché pendant les essais.
2. **Temporaires reconnus et nettoyés.** Peut être fusionnée seule.
   - Nom `<fichier>.<chiffres>.tmp` (préfixe `nom + "."`), reconnu par un seul motif ; le nom reste tiré au hasard, car deux moteurs peuvent partager le dossier.
   - À la première écriture dans un dossier pendant l'exécution, sur le worker : supprimer les temporaires de plus d'un jour. Un échec se tait au niveau `Debug` et ne fait pas échouer l'écriture.
   - Tests : vieux supprimé, récent gardé, `x.tmp` du jeu gardé, une fois par dossier.
3. **`PlayerData.list` et `playerdata list [dossier]`.** Peut être fusionnée seule.
   - Prendre d'abord les opérations en attente (sous le verrou), puis lire le dossier : dans l'ordre inverse, une écriture finie entre les deux manquerait. Écriture en attente ajoutée, effacement en attente retiré. Comparer des `Path` (Windows ignore la casse). Fichiers seulement, pas de sous-dossiers ; un fichier à la place du dossier : `IOException`.
   - Commande `DEV` : nom et taille ; `data` : `folder`, `files` (`path`, `size`).
   - Tests : dossier absent, racine, sous-dossiers ignorés, temporaires cachés, opérations en attente dans les deux sens, tri, chemins refusés ; commande.
4. **`SafeFile`, `SafeContent`, `ESafeState`, `IContentCheck`** (dépend de 1 à 3).
   - Comportement de la section 4 ; `list` retire aussi `.bak` et `.invalid` d'un effacement `SafeFile` en attente. `playerdata` montre ces opérations comme `write` et `delete`.
   - Tests (`SafeFileTest`) : chaque ligne du tableau de lecture ; principal abîmé qui ne remplace jamais `.bak` ; deux écritures puis abîmer : l'avant-dernière est rendue ; contenu identique ; contenu invalide refusé sans perdre l'écriture en attente ; effacer puis écrire aussitôt (fondus ou non) : pas de `.bak` ; ordre d'effacement ; **arrêt après chaque étape d'une écriture et d'un effacement** (échec injecté) : une lecture rend toujours l'ancienne ou la nouvelle version ; fichier vide, tronqué, rempli de zéros ; arrêt du moteur qui attend l'opération entière.
5. **Options et `SaveSlots2D` sur `SafeFile`.**
   - `OptionFile` : lecture par `safeFile(path, IContentCheck.JSON)`. `BACKUP` : valeurs de la copie ; `DAMAGED` : défauts ; WARNING `config` dans les deux cas ; `IOException` : `refused`, comme aujourd'hui. Sa propre copie `.invalid` disparaît.
   - `EngineOptionsTest` : le test du JSON invalide change (`.invalid` écrit au prochain changement, plus à la lecture) ; ajouter la reprise de la copie. `aFileThatCanNotBeReadIsNeverWritten` reste tel quel.
   - `SaveSlots2D` : voir « Démo ».
6. **Docs, vérifications finales, bilan** (section 7 et « Déroulé »).

## 6. Démo
`SaveSlots2D` (groupe déjà existant, pas de nouvelle scène) : les emplacements passent par `SafeFile` ; une touche libre abîme l'emplacement (la moitié de son contenu, par `PlayerData.write`) ; le texte montre l'état lu (`valid`, `backup`, `damaged`, `absent`) et les fichiers de `list("saves")`, relus à la fin d'une opération, jamais à chaque image. Mettre à jour l'aide (`DemoHelp`), la Javadoc de la scène et `SaveSlots2DTest`.

Pas de nouvelle page ni de nouvel exemple du manuel : ils viennent à la fin du gros point. Une seule phrase existante devient fausse (étape 6).

## 7. Documents à mettre à jour à la fin
- `docs/architecture/donnees-joueur.md` : essais, temporaires, `list`, `SafeFile` (tableau de lecture, ordre d'écriture et d'effacement), tests.
- `docs/architecture/options.md`, « Fichiers » : copie de secours, fichier abîmé ; `docs/architecture/demo.md` si la ligne de la scène le demande.
- `docs/debug-tools.md` : `playerdata list`.
- `docs/decisions.md`, « Ressources » : décisions 1, 2, 3, 6 et 7, avec leur pourquoi.
- `docs/tests.md` : `PlayerFilesTest`, `SafeFileTest`, lignes de `PlayerDataTest`, de la commande et des options ; plancher de couverture s'il monte.
- `manual/en/guides/player-options.md` (vers la ligne 265) : la phrase sur `.invalid` ; puis `python tools/manual.py build`.
- `docs/current.md` : retirer l'objectif « Fichiers sûrs du joueur » ; dans « Parties et emplacements », nommer `SafeFile` et `list` là où ils servent ; dans l'introduction, `PlayerData` garde maintenant une copie de secours.
- `docs/limites.md`, « Ressources et chargement » : la couche du joueur de `ConfigData` n'a pas de copie de secours (un JSON abîmé y est ignoré avec un WARNING) ; un worker peut attendre jusqu'à 1 s un fichier tenu ouvert.
- **Boîte de Dualz** (`C:\Autres\Projet\Dualz\docs\manques-moteur.md`), à ranger puis supprimer du fichier du jeu :
  - « Sortie mono » → `limites.md`, « Son » (demandé par Dualz avant sa sortie, urgence moyenne) ;
  - « Ouvrir un lien » → `limites.md`, « Contextes, fenêtres et boucle » (urgence faible) ;
  - « Un `Screen` ne sait pas qui le conduit » → `limites.md`, « GUI » (`inputs()` public, urgence faible) ;
  - « Permission pour le SDK Steamworks » → `later.md`, point « Steam », qui parle déjà de la GPL : ajouter la permission de l'article 7 et l'échéance (avant les succès) ;
  - « `licence.md` du moteur incomplet » → `later.md`, « Licences des bibliothèques livrées » : Draco dans `lwjgl-assimp`, libffi dans `lwjgl.dll` sans jemalloc, bibliothèques contenues dans Assimp et OpenAL Soft, fichier de Dualz comme base.
  - Relire la boîte à ce moment : ne supprimer que les lignes rangées. Celle d'Historia était vide.
- **Notes aux jeux** (`docs/notes-moteur.md` d'Historia et de Dualz, marquées « (moteur, branche `feature/safe-player-files`) ») : un fichier d'options abîmé rend les réglages précédents ; `SafeFile` existe, mais attendre les parties de l'objectif suivant plutôt que d'écrire ses sauvegardes dessus ; l'ajout demande de réinstaller le moteur.
- Supprimer ce plan (discussion B).

## 8. Hors périmètre
- Parties, emplacements, résumé, versions, retrait d'`EntityStates.save` et `Load` : objectifs suivants de `current.md`.
- Casse des chemins sous macOS et ordre des écritures entre deux moteurs : `later.md`, « Distribution et versions ».
- Copie de secours de `ConfigData`, de `tweaks.txt`, de la place de la fenêtre et de l'historique de la console : la première est notée dans `limites.md`, les autres se refont sans perte pour le joueur.

## 9. Questions restantes
Aucune.

## 10. Modèles recommandés
- **Discussion A, étapes 1 à 4** : Opus 5.6, effort `high` (file concurrente, ordre des écritures, arrêts au milieu, API durable).
- **Discussion A, étapes 5 et 6** : Sonnet 5.6, effort `medium` (migration de deux utilisateurs, docs).
- **Discussion B** : Opus 5.6, effort `high` (relire des cas d'arrêt et de concurrence au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/fichiers-surs-du-joueur.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier (avec les trois docs modifiés non commités).
- Branche de sujet depuis `dev` : `feature/safe-player-files`. Premier commit : ce plan tel quel ; deuxième : `docs/current.md`, `docs/later.md` et `docs/limites.md` tels que trouvés.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Vérification en jeu : `SaveSlots2D` par `scenario.py` (écrire deux fois, abîmer, relire, effacer), l'état lu par `playerdata list saves` et `?zone`, sans capture.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. Vérifications manuelles prévues :
  - `SaveSlots2D` : F5 deux fois avec des compteurs différents, la touche qui abîme, F9 : l'avant-dernier compteur revient et le texte dit `backup` ;
  - jeu fermé, tronquer `data/options/player/demo.json` dans un éditeur, relancer : les réglages d'avant le dernier changement reviennent, un WARNING `config` est au journal.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/safe-player-files`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** : les six étapes, un commit chacune, sur `feature/safe-player-files`. Boîte de Dualz vidée de ses cinq lignes, notes écrites aux deux jeux (section « Données du joueur ») ; ces fichiers ne sont pas commités dans les dépôts des jeux.

**Écarts et précisions**
- **1 s au plus pour une opération entière**, pas pour chaque appel : `SafeFile.write` peut toucher trois fichiers, le worker n'attend pas trois secondes. Un effacement fondu dans l'écriture suivante compte à part.
- **Pas d'essai quand un dossier est à la place du fichier, ou un fichier à la place de son dossier** : Windows ou Linux y répondent la même exception, qu'aucune attente ne change.
- **Refus d'un nom de temporaire** : fait à l'étape 2 (avec le nettoyage qui le rend nécessaire), pas à l'étape 4.
- **Opération de `PlayerData` (sans vérification) en attente sur le même fichier** : le tableau de lecture ne la prévoyait pas. `SafeFile.read` rend ce que l'opération laissera : contenu vérifié, et copie lue après un simple `PlayerData.delete`. C'est le cas de la démo, qui abîme par `PlayerData.write`.
- **`IContentCheck.JSON`** refuse aussi un octet nul et du texte après l'objet, sans compter sur la sévérité d'org.json. Une vérification qui déborde la pile vaut « abîmé » : elle arrêterait le worker.
- **Étapes 5 et 6** faites avec Opus 5.6, sans changer de modèle.
- **Couverture** non mesurée : le plancher (92 %) n'est pas relevé, le CI le vérifie.

**Vérifié**
- Suite complète (`mvn -o -q test`) passée sur le code de l'étape 5 (`32f2ad095`) : 6 872 tests, 0 échec, 27 ignorés ; après lui, des docs, une phrase du manuel et une retouche de `PlayerFiles` (`431058253`), suivie des seuls tests des fichiers du joueur, des options et de l'API publique : verts.
- En jeu (`scenario.py`, `SaveSlots2D`, emplacement 3, effacé à la fin) : deux F5, F8 → `backup`, F9 → compteur précédent, F5 → `.invalid` et `valid`, Suppr → plus aucun fichier ; `playerdata list saves` suit à chaque étape. Journal : 3 WARNING voulus, aucune erreur.
- `python tools/manual.py build` : construit sans erreur (anglais et français).
- `python tools/analyse.py` : trois `null` théoriques relevés dans le code ajouté, corrigés ; plus rien dans les fichiers de la branche.

**À vérifier à la main**
- `SaveSlots2D` : F5 deux fois avec des compteurs différents, F8, F9 : l'avant-dernier compteur revient et le texte dit `backup`.
- Jeu fermé, tronquer `data/options/player/demo.json` dans un éditeur, relancer : les réglages d'avant le dernier changement reviennent, un WARNING `config` est au journal.
