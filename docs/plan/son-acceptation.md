# Plan — Son : démo et manuel (test d'acceptation)

**Statut : validé.** Dernier objectif du gros point « Son : positionnel 2D, musique et streaming » (`docs/current.md`). Il prouve le système pour plusieurs jeux : une carte de plusieurs écrans et des centaines d'émetteurs, un coût mesuré, chaque accroche publique exercée par la démo ou un exemple du manuel, deux pages du manuel.

Décisions prises :
- Carte : nouvelle scène `SoundMap2D` ; `Sound2D` garde ses sept zones. La musique continue de l'une à l'autre.
- Service enveloppé : `registry.services().wrap(clé, …)` pour tout service, classe de base `ForwardingSoundService`, contexte OpenAL gardé sous une enveloppe.
- Mesure : temps CPU du tick du son dans `sounds` et `stats`, relevé par une ligne `scenario.py`.
- Émetteurs : quelques dizaines depuis Tiled et Lua, le reste par Java (graine fixe), 500 au total, réglable.
- Sons : boucles d'eau, de feu et de vent générées par `tools/generate_sounds.py`.
- Accroches : démo = sous-titres (service enveloppé), courbe du jeu, groupe ; manuel = sous-titres, décodeur, périphérique, musique remplacée.
- Manuel : deux guides anglais, « Sounds » et « Music » ; pas de français.

## Pour démarrer
- Lire : `docs/current.md`, `docs/architecture/son.md`, `musique.md`, `services.md`, `demo.md`, `demo/CLAUDE.md`, `docs/manuel.md`, section « Son » de `docs/limites.md`, points 7, 14 et 16 de `docs/bonnes-pratiques.md`, lignes du son et des services dans `docs/tests.md` (Grep `sounds/`, `ServiceSet`).
- Branche de sujet depuis `dev` : `feature/sound-acceptance`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre, du son sort).

## Contexte : ce qui existe
Chemins abrégés : `ML` = `mightylib/src/main/java/io/github/mightycode/mightylib`, `DEMO` = `demo/src/main/java/io/github/mightycode/mightylibdemo`.

- **`Sound2D`** (`DEMO/scenes/Sound2D.java`, zones dans `DEMO/scenes/sound/`) : interface fixe de 1280 × 720 pleine, zones `formats`, `voices`, `variants`, `stream`, `positional` (5 carillons), `music`, `entities` (`SoundRoom` : carte `soundRoom.tmj`, 6 objets). `MusicZone.unload` arrête la musique (`music().stop(0)`). Cas de fumée `music` dans `SmokeCases`.
- **Modèle à suivre pour l'échelle** : `DEMO/scenes/lighting/ScaleZone.java` et `ScaleRoom.java` (tirage à graine fixe sans GL, testé, nombre réglé par un tweak).
- **Coût** : `SoundService.tick` (appelé par `lateUpdate`) parcourt tous les sons à chaque tick, hors de portée compris ; rien ne le mesure. Voie des mesures de l'éclairage : `EngineStats` (`lights2D`) par `ML/main/utils/internal/MainUtilsAccess.java`. WARNING au-delà de 1 000 sons suivis (`MANY_SOUNDS`).
- **Services** : `ML/registry/ServicesSection.java` (`register`, `replace`), `ML/services/ServiceSet.java` (création, repli, `override`).
  - `replace` ne garde pas le repli du service remplacé : envelopper le son demande de recopier la fabrique d'`EnginePlugin` (arbre de gains, `OpenALSoundDevice.Open()`, budget) et son repli muet.
  - `override` (kit de test, `-Dmightylib.sound=silent`) écarte la fabrique du jeu : l'enveloppe disparaît dans les tests.
- **Défaut lu dans le code, pas encore reproduit** : `Engine.setupCore` ne retient le périphérique OpenAL (champ `openAL`, lu par `Engine.Activation`) que si le service est un `SoundService` dont le périphérique est un `OpenALSoundDevice`. Avec un service ou un périphérique enveloppé, `openAL` reste `null` : la fin de l'activation du démarrage efface le contexte du thread (`SoundAccess.openAL().restore`), et les suivantes ne le remettent pas. L'état du moteur annonce aussi `"silent"` à tort (`Engine`, `json.put("sound", …)`).
- **`SoundService` est `final`** et `ISoundService` a une trentaine de méthodes. Ses méthodes `default` (`play(String)`, `playOnce` courts, `changeGain` sans durée) passent par les complètes.
- **Accroches utilisées ni par la démo ni par le manuel** : `SoundDecoder`, `ISoundDevice`, `ISoundService` et `IMusicService` remplacés, `ISoundFalloff` du jeu (seule `QUADRATIC` sert), `SoundDescription` faite en code, `playTogether`, `changeGain`. Déjà exercée : `ISoundStreamSource` (`GeneratedTune`, `GeneratedMusic`).
- **Ressources** : couches `cavepad`, `cavebass`, `cavearpeggio` (34 s, 44,1 kHz, donc lues en flux), musique `cave` (mélanges `exploration`, `combat`), `footstep.sound`, `hit.sound`, scripts `resources/scripts/demo/sound/`, nœuds `music`, `noise`, `sfx` (`sounds.gaintree`).
- **Manuel** : aucune page sur le son ; sections dans `tiled-maps.md` (« Sounds in the map »), `entity-scripts.md` (« The sounds of an entity »), `game-time.md` (« Sounds that pause with the game »). Exemples testés : `MillSounds`, `GeneratedMusic` (cité par aucune page).
- **Tests** : `mightylib/src/test/java/…/sounds/` (`SoundBench` : service sur un périphérique muet enregistreur ; `ToneDecoder` : décodeur de test), `ServiceSetTest`, `ServicesSectionTest`, `MusicEngineTest`, `SceneSoundsGLTest` (kit), `SoundRoomTest`, `DemoScenesTest`.
- **Ailleurs** : Unity et FMOD rendent virtuels les sons en trop, par priorité puis par volume, comme nous ; Godot écoute depuis le centre de l'écran par défaut, comme nous. Le modèle ne change pas.

## Décisions
- **`wrap(ServiceKey<T>, enveloppe)`**, l'enveloppe recevant le moteur et le service, rendant un `T` : appliquée au service réellement créé (fabrique, repli ou `override`), dans l'ordre des plugins, chacune autour de la précédente. C'est ce qui la fait marcher dans les tests et s'empiler avec des mods. Service absent ou contrat différent : mêmes erreurs que `replace`.
- **Enveloppe qui échoue** (exception, `LinkageError`, `null`) : ERROR, le service non enveloppé reste ; le jeu continue.
- **Phases** : le moteur n'appelle que l'enveloppe la plus extérieure ; elle transmet `update`, `lateUpdate`, `displayOverlay`, `overlayLayer`, `unload`, `terminate`. `ForwardingSoundService` le fait déjà.
- **`ForwardingSoundService`** (`ML/sounds`, `abstract`, dans `ExtensibleClasses`) : transmet toutes les méthodes non `default`, ne redéfinit pas les `default` d'`ISoundService`. Redéfinir `play(SoundSettings)` et les deux `playOnce` complets suffit donc à voir passer tous les sons. Accès au service enveloppé par une méthode `protected final`, pas un champ.
- **Contexte OpenAL** : `OpenALSoundDevice` s'annonce au moteur du thread à son ouverture (le moteur est actif pendant la création des services) et se retire à `terminate`, au lieu d'être cherché par `instanceof`. Marche pour un service et pour un périphérique enveloppés. Sans moteur courant (tests) : rien. L'état `sound` vient de `isSilent()`.
- **Pas de `ForwardingMusicService`** : `IMusicService` est petit et `wrap` marche aussi pour lui ; suite « si un jeu le demande » dans `limites.md`.
- **Mesure** : seul le tick de `SoundService` (thread principal), pas le décodage des flux (thread `MightyLibrary-Sound`). Un service du jeu qui n'est pas bâti sur `SoundService` n'a pas de mesure.
- **Cible de la mesure** : 500 sons placés sur la carte, plus de sons à portée que de voix à l'endroit dense. Seuil : 0,2 ms par tick (machine de l'utilisateur). Au-delà : correction dans cet objectif si elle reste dans le paquet `sounds` sans changer l'API ; sinon ligne dans `limites.md` avec les chiffres.
- **Accroche pénible ou impossible** découverte en route : même règle, et signalée dans le bilan.
- **Musique d'une scène à l'autre** : une touche de chaque scène mène à l'autre et garde la musique ; tout autre départ (menu) l'arrête.
- **Sous-titres écrits par la démo et par le manuel**, pas ajoutés au moteur : ils prouvent l'accroche ; leur forme dépend du jeu et de ses langues.

## Étapes (un commit chacune)

### 1. Contexte OpenAL gardé sous une enveloppe
- D'abord le test qui reproduit le défaut, sur la sortie `null` d'OpenAL Soft (modèle : `OpenALSoundServiceTest`) : un moteur dont le service de son, puis dont le périphérique, est enveloppé garde son contexte après l'activation du démarrage et joue un son sans erreur OpenAL. S'il ne se reproduit pas, le dire dans le bilan et garder le test.
- Correction dans `OpenALSoundDevice`, `SoundAccess`, `Engine` (Décisions). Deux moteurs à la fois : chacun garde son périphérique ; repli muet après un échec du constructeur de `SoundService` : rien ne reste annoncé.
- Fusionnable seule.

### 2. `registry.services().wrap`
- `ServicesSection.wrap`, interface de l'enveloppe dans `ML/services`, enveloppes gardées par `Registrations`, appliquées par `ServiceSet.create` ; ligne au journal ; commande `services` : enveloppes et leurs plugins, en texte et dans les `data`.
- Tests sans GL : `ServicesSectionTest` (clé inconnue, contrat différent, registre gelé, ordre), `ServiceSetTest` (autour de la fabrique, du repli et de l'`override` ; deux enveloppes empilées ; échec ; `requires` d'un autre service qui reçoit l'enveloppe ; phases appelées une fois).
- Fusionnable seule.

### 3. `ForwardingSoundService`
- La classe, sa Javadoc (quoi redéfinir, phases à garder), sa ligne dans `ExtensibleClasses`.
- Tests : par réflexion, toute méthode non `default` d'`ISoundService`, `ISoundBuffers` et `IEngineService` et toute phase est transmise (une méthode ajoutée plus tard sans transmission échoue) ; chaque raccourci `default` passe par la méthode complète redéfinie ; musique, `SoundComponent` et module Lua `sound` passent par l'enveloppe (`SoundBenchEngine`).

### 4. Mesure du tick
- `SoundService.tick` mesuré, envoyé à `EngineStats` ; `stats` → objet `sound` (`tickCpuMs` par frame, sons suivis, virtuels, voix) ; `sounds` → `cpuMs` en texte et dans les `data`. Aucune allocation (les tests d'allocation du tick restent verts).
- Tests : champs de `SoundsGenComTest` et du JSON de `stats`.

### 5. Sons générés
- `tools/generate_sounds.py` : boucles mono sans couture `stream` (eau), `fire`, `wind` (noms à vérifier contre les noms de sons existants), 2 à 4 s, déterministes ; test dans `tools/tests/test_generate_sounds.py` (raccord de la boucle, déterminisme). Descriptions `.sound` si utile (portée, nœud `sfx`, `maxVoices`).
- Lignes de `licence.md`.

### 6. Scène `SoundMap2D` : carte, écouteurs, échelle
- `DEMO/scenes/SoundMap2D.java` (assemblage) et ses classes dans `DEMO/scenes/sound/` ; groupe `GUI_SOUND`, sorte `TESTBED`, inscrite dans `DemoScenes` et dans `SEPARATE` de `DemoScenesTest` (« une carte de plusieurs écrans à caméra libre, à côté de l'interface fixe de `Sound2D` »).
- **Carte** `resources/tiled/soundMap.tmj`, environ 6 écrans : quelques dizaines de sources (rivière = source étendue, feux, vent) par `MapSoundFactory`, et d'entités Lua (marcheurs, machine et levier, sur les scripts existants ou de nouveaux dans `resources/scripts/demo/sound/`).
- **Java** : le complément jusqu'au tweak `demo:sound.map_sounds` (défaut 500, borné sous 1 000), places tirées d'une graine, sans GL ; un endroit dense où plus de 32 sons sont à portée.
- **Écouteur** : personnage aux touches de déplacement, centre de la caméra, marcheur Lua ; une touche passe de l'un à l'autre. Caméra libre (`DemoCamera.free`). Dessin de debug des sons à la touche.
- **Zones** (`DemoZones.of`) : `map` (la carte entière), `crowd` (l'endroit dense) ; texte d'état : sons, à portée, voix, virtuels, `cpuMs`.
- **Musique** : `cave` en couches et en flux, une touche change d'ambiance en fondu ; une touche mène à `Sound2D` et retour sans coupure (`MusicZone` reprend l'état de `engine.music()` au lancement et ne l'arrête pas sur ce départ).
- Tests sans GL (modèle `SoundRoomTest`) : objets de la carte, places déterministes, nombre suivi par le tweak, budget jamais dépassé, sons hors de portée virtuels, écouteur changé. Cas de fumée : aller-retour `SoundMap2D` ↔ `Sound2D`, la musique garde son nom et sa position avance ; retour au menu : plus de musique.

### 7. Accroches dans la démo
- **Sous-titres** : service enveloppé par `DemoPlugin` (`wrap`), qui note les sons lancés ; affichés par `SoundMap2D` seulement (nom, côté d'après le panoramique, sons entendus seulement). La liste est un service de la démo (`demo:captions`) lu à l'usage par l'enveloppe, pas par un cast de `engine.sound()` (une autre enveloppe peut l'entourer).
- **Courbe du jeu** : un `ISoundFalloff` écrit par la démo (plateau puis chute) sur une source, à côté de la même en `LINEAR`.
- **Groupe** : `playTogether` des trois couches comme une machine à trois étages dont les volumes suivent la place du personnage (zone `group`).
- **Gain** : une touche étouffe le nœud `sfx` par `changeGain` avec durée.
- `leakcheck SoundMap2D` et `leakcheck Sound2D`.

### 8. Mesure à l'échelle
- Une ligne `scenario.py` relançable, écrite dans `docs/debug-tools.md` : `?sounds` et `?stats` pour 0, 500 puis 900 sons, et 500 tous hors de portée (caméra hors de la carte). Chiffres au présent dans `son.md` (« Coût mesuré », machine, OpenAL).
- Seuil dépassé : règle des Décisions.

### 9. Manuel : exemples et pages
- Exemples testés de `manual/examples` (`TestEngine` sans GL si possible) : `CaptionedSounds` (`wrap` + `ForwardingSoundService`), un décodeur d'un petit format texte de notes (`SoundLoader.addDecoder`), un périphérique qui en enveloppe un autre et mesure le niveau, un service de musique remplacé, une description faite en code, une courbe du jeu. Un exemple minimal par page.
- `manual/en/guides/sounds.md` « Sounds » : jouer, réglages, sons courts ; nœuds et volumes ; placer, portée, courbe, écouteur ; voix, priorités, sons virtuels ; descriptions et variantes ; pause et changement de scène ; longs sons en flux ; « Listen to every sound » (sous-titres), « Add a file format », « Write your own output » ; regarder en jeu (`sounds`).
- `manual/en/guides/music.md` « Music » : fichier `.music`, couches et mélanges, fondus, d'une scène à l'autre, points de boucle d'un OGG, rythme (`beat`), musique en code (`GeneratedMusic`), « Replace the music service », commande `music`.
- `NAV` de `tools/manual.py`, `guides/index.md`, `extending/index.md` (liens vers les sections d'extension, et `wrap` pour tout service), liens croisés avec `tiled-maps.md`, `entity-scripts.md`, `game-time.md`.
- Vérification : `python tools/manual.py build`, `python -m unittest discover -s tools/tests`.

### 10. Docs, suite complète, bilan
- Documents ci-dessous ; `mvn -o -q test`, `package` (nouvelle API), `scenario.py` (les deux scènes, `leakcheck`), `manual.py build`, `python tools/coverage.py` (plancher relevé avec les tests ajoutés).

## Démo
Nouvelle scène `SoundMap2D` (étapes 6 et 7), `Sound2D` modifiée seulement pour la musique et la touche vers la carte. Touches déjà prises dans `Sound2D` : B C E G H I J K L M N O P R T U V X Y, plus celles de la caméra libre et des zones (F1, Page Up, Page Down) dans `SoundMap2D`.

## Documents à mettre à jour à la fin
- `docs/architecture/son.md` (enveloppe, annonce du périphérique, mesure, coût, démo), `musique.md` (démo), `services.md` (`wrap`), `demo.md` (scène et zones), `api-publique.md` si la liste des classes extensibles y est.
- `docs/debug-tools.md` (`sounds`, `stats`, `services`, ligne de mesure), `docs/tests.md`, `licence.md` (étape 5).
- `docs/decisions.md` : envelopper un service plutôt que rendre ses classes extensibles, et pourquoi `wrap` s'applique aussi au repli et aux tests.
- `docs/limites.md`, « Son » : pas de `ForwardingMusicService` ; mesure absente d'un service écrit en entier ; ce que la mesure et les accroches laissent.
- `docs/current.md` : l'objectif est le dernier. Le vider et proposer à l'utilisateur de discuter du premier point de `later.md` (« Effets 2D : particules et post-traitement »), sans l'écrire.
- Historia : note dans la section « Son » de son `docs/notes-moteur.md`, marquée « (moteur, branche `feature/sound-acceptance`) » : guides « Sounds » et « Music » à suivre, `wrap` et `ForwardingSoundService` pour des sous-titres. Son `docs/manques-moteur.md` était vide à la planification : le relire, ranger une ligne nouvelle.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Limites déjà notées dans `limites.md`, « Son » : choix de la sortie audio, réverbération et filtres, murs, baisse automatique de la musique, transitions à la mesure, plusieurs écouteurs, distance et panoramique depuis deux points.
- Sous-titres dans la bibliothèque ; traduction française des deux pages (lot avant une version).
- Jar installé dans Historia : vérification à part, après la fusion (`python tools/install.py`, puis compiler et lancer le jeu).

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.6, effort `high` (API durable du registre, contexte OpenAL par thread).
- Étapes 5 à 8 : Opus 5.6, effort `medium` (scène longue sur des modèles existants) ; repasser en `high` si le seuil de coût est dépassé.
- Étapes 9 et 10 : Sonnet 5.6, effort `medium` (exemples courts, pages et docs).
- Discussion B : Opus 5.6, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/son-acceptation.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/sound-acceptance`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (au casque : `SoundMap2D`, place des sons en marchant, changement d'écouteur, endroit dense sans hachure, sous-titres du bon côté, courbe du jeu contre `LINEAR`, groupe calé, fondu d'ambiance ; aller-retour avec `Sound2D` sans coupure de la musique ; boucles d'eau, de feu et de vent sans raccord audible). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/sound-acceptance`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
Les dix étapes, un commit chacune (la dernière : docs, puis ce bilan). L'objectif était le dernier du gros point : `docs/current.md` est vide.

### Écarts au plan
- État `sound` de la commande `engines` : une troisième valeur, `other`, pour un service ou une sortie du jeu, ni `openal` ni `silent`.
- `stats` → `sound.tickCpuMs` : par tick, pas par frame (le son avance au tick). `EngineStats.countSoundTick` est public, comme `countLightImage` : un service écrit par un jeu peut donner son coût.
- Étape 3 : le test de bout en bout passe par un moteur du kit plutôt que `SoundBenchEngine`, qui pose son propre service.
- Tweak `demo:sound.map_sounds` : 960 au plus, pour rester sous 1 000 avec les sons de la carte.
- Sous-titres : seulement les sons lancés (une boucle dont on s'approche plus tard n'en a pas) ; un `playOnce` refusé par les limites de sa description en a un quand même. Les deux sont dans `docs/limites.md`.
- La musique du jeu se tait près de la machine en groupe, qui joue les mêmes couches.
- Un exemple du manuel en plus, `HarborMusic` : le fichier `.music` minimal du guide « Music ».

### Vérifié
Sur le commit `e4b8f168` (après lui, seulement ce bilan et le plancher de couverture) :
- `mvn -o -q package` : 209 s, aucun échec, jars faits (5 016 tests : bibliothèque 4 234, kit 420, démo 301, exemples du manuel 61 ; 24 ignorés).
- `scenario.py` : `SoundMap2D` avec 499 sons, 23 voix sur 32, 480 virtuels ; aller-retour avec `Sound2D` : même musique, même mélange, position qui avance (6,1 s puis 9,2 s) ; `leakcheck` des deux scènes sans fuite ; 0 erreur, 0 avertissement.
- `python tools/manual.py build` (français et anglais) et les 215 tests des outils : passés sur le contenu de `a4e146fb` (depuis, seulement `docs/`).
- Couverture : 91,58 % des lignes ; plancher passé de 90 à 91 (91,44 % déjà au CI de `dev`).
- Coût : 0,03 à 0,04 ms par tick pour 500 à 900 sons (seuil du plan : 0,2 ms), chiffres dans `docs/architecture/son.md`.

Pas vérifié : ce qui s'entend (liste suivante), et le jar installé dans Historia.

### À vérifier à la main, au casque
- `SoundMap2D` : place des sons en marchant (I J K L, Maj pour courir), changement d'écouteur (N), endroit dense sans hachure (zone `crowd`, Page Down), sous-titres du bon côté, courbe du jeu contre `LINEAR` (zone `curve`), groupe calé (zone `group`), fondu d'ambiance (M), étouffement (G).
- Aller-retour avec `Sound2D` (F) sans coupure de la musique.
- Boucles d'eau, de feu et de vent : aucun raccord audible.
- Après la fusion : `python tools/install.py`, puis compiler et lancer Historia.
