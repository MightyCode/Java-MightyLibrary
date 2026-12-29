# Sauvegardes de partie (`saves`)

- **`Engine.saves()`** (`GameSaves`, `final`, créé par `setupCore` après `playerData`, avec ou sans fenêtre) : les emplacements du joueur et **une seule partie en cours**, gardée d'une scène à l'autre, aucune dans un menu. Une partie = un fichier `saves/<nom>.json` du dossier du joueur, tenu par un `SafeFile` (`donnees-joueur.md`, « Fichier sûr »).
- **Noms d'emplacement** : `[a-z0-9_-]`, 1 à 32 caractères, noms réservés de Windows refusés (`PlayerFolders.isReserved`), sans sous-dossier ; sinon `IllegalArgumentException`.
- **Contenu** (`GameSave`, `final`, constructeur public : partie vide, pour un test ou un outil) : `states()` (les `EntityStates` de toutes les cartes, donnés au monde par `EntityWorld.setStates`), `section(espace)` (une `SaveSection` par espace de noms, créée au premier appel : `version()`, 1, et `values()`), `sections()`, `toJson()`, `FromJson`. Une section inconnue est gardée et réécrite.
- **`SavedValues`** (`final`) : valeurs typées par clé (booléen, entier de 32 ou 64 bits, flottant fini, texte), aussi rendues par `Entity.state()`. Un entier qui tient en 32 bits est un `Integer`, sinon un `Long` ; un flottant entier s'écrit sans décimale et se relit par `getFloat`. En Lua, `self.saved` garde sa limite de 32 bits à l'écriture.
- **Fichier** : `{"format": 1, "summary": {}, "states": {"maps": {}, "entities": {}}, "sections": {"demo": {"version": 1, "values": {"gems": 3}}}}`.
  - `SaveFormat` (réservé au package) le lit et le vérifie pour le `SafeFile` : objet JSON, entier `format` d'au moins 1 ; au format connu, `states` (avec `maps` et `entities`), `summary` et `sections` sont exigés et tout se relit, sans quoi le contenu est abîmé et la copie est lue. Un `format` plus grand est un contenu valide, que cette version ne lit pas.
- **Lire** : `list()` (noms triés, un emplacement dont seule la copie existe compris, ceux en cours d'effacement exclus), `exists(nom)`, `read(nom)` → `SaveResult` (`state()`, `hasSave()`, `save()`), de tout thread.

  | `ESaveState` | Partie | Quand |
  |---|---|---|
  | `VALID` | oui | le fichier se lit |
  | `BACKUP` | oui | fichier abîmé ou absent, copie lue (WARNING) |
  | `ABSENT` | non | emplacement vide |
  | `DAMAGED` | non | ni le fichier ni sa copie ne se lit |
  | `TOO_RECENT` | non | format d'une version suivante ; une copie plus ancienne n'est jamais rendue à la place |

  Un fichier refusé par le système lève l'`IOException`.
- **Partie en cours** (thread principal) : `create(nom)` (emplacement vide seulement, abîmé et trop récent compris : `IllegalStateException` ; rien sur le disque avant la première écriture), `load(nom)` (la prend si l'état en porte une, sinon la partie en cours ne change pas), `hasCurrent()`, `current()`, `currentSlot()`, `close()` (n'écrit rien).
- **Écrire** (futures complétées une fois le fichier écrit, échec déjà au journal) : `write()` ; `writeAs(nom, remplacer)` (l'emplacement devient celui de la partie) ; `writeCopy(nom, remplacer)` (elle garde le sien). `remplacer` (`SafeFile.replace`) écrit à la place de l'occupant, là jusqu'à ce que la nouvelle partie soit écrite ; il ne devient jamais la copie d'une autre partie, même si l'écriture échoue et que la suivante réussit ; vers son propre emplacement, les deux valent `write()`. `delete(nom)` ferme la partie en cours si c'est la sienne. Mauvais usage (pas de partie, nom refusé, emplacement occupé, appel depuis `onSaving`) : exception à l'appel, jamais une future en échec.
- **Avant chaque écriture** (`Engine.completeSave`) : `Scene.onSaving(GameSave)` des scènes chargées (de la fin de `launch()` à la fin de `unload()`, une écriture de `unload()` comprise ; pas d'une fenêtre secondaire en cours de fermeture), puis `registry.lifecycle().onSaving(…)` des plugins. Une exception : ERROR, rien n'est écrit, la future échoue, l'ancienne partie reste ; à l'arrêt, une `Error` non plus n'interrompt pas la libération du moteur.
- **À l'arrêt** : `setWriteOnExit(true)` (éteint par défaut, modifiable en cours de jeu) écrit la partie en cours au tout début de `Engine.release`, la scène encore entière, avant les crochets des plugins et les `unload` ; `setExitSlot(nom)` vise un autre emplacement (`auto`), écrit sans question sauf s'il tient une partie trop récente ou refusée par le système (WARNING). Jamais après un échec du moteur (`Engine.setFailed`, posé par `MainLoop`). Une écriture faite ensuite dans un `unload` du même emplacement la remplace. L'attente des écritures : `donnees-joueur.md`, « Arrêt » ; fin de la JVM : `boucle.md`.
- **Commande `saves`** : `debug-tools.md`.
- **Démo** : `SaveSlots2D`, zone `slots` (trois emplacements, fichier abîmé ou d'une version suivante, écriture à l'arrêt) ; `JavaPlatformer2D` et `LuaPlatformer2D` (emplacements `java-platformer` et `lua-platformer`, par `DemoSaves` : un emplacement illisible est gardé, la partie jouée n'est pas écrite). Manuel : `guides/entities.md`, exemple `LeverRoom`.
- Accès internes : `saves/internal/SavesAccess` (création, écriture de l'arrêt), `SavedJson` (lecture stricte du JSON, partagée avec `EntityStates`).
- Tests : `SavedValuesTest`, `GameSaveTest`, `GameSavesTest`, `SaveOnExitTest`, `SavesGenComTest`, `LifecycleHooksTest`, `JvmExitHookTest` ; kit : `SaveOnExitGLTest` ; démo : `DemoSavesTest`, `SaveSlots2DTest`, `SmokeCases` (variante `slots`) ; manuel : `LeverRoomTest`.
