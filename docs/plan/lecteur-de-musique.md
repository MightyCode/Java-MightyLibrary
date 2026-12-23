# Lecteur de musique : couches synchronisées, mélanges nommés, fondus

**Statut : décisions validées, étapes à relire par l'utilisateur.** Objectif « Musique » de `docs/current.md`.

## Pour démarrer
- Lire : `docs/architecture/son.md` (« Son en flux », « Budget », « Pauses », « Arbre de gains »), `docs/decisions.md` (« Général », « Son »), `docs/limites.md` (« Son »), `docs/bonnes-pratiques.md` points 7, 14 et 16 (API publique, Javadoc, code propre), `docs/architecture/scripts.md` (« Modules du moteur ») à l'étape 7, `demo/CLAUDE.md` à l'étape 8.
- Branche de sujet depuis `dev` : `feature/music-player`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre chez lui).

## Contexte : ce qui existe
- Lecture en flux (`docs/architecture/son.md`, « Son en flux ») : `SoundStreamer`, une file de 4 morceaux de 0,2 s par voix, remplie par le thread `MightyLibrary-Sound` ; volume et hauteur appliqués à la source, sans retard. Chaque voix est indépendante : rien ne lance ni ne garde plusieurs voix ensemble (`ISoundDevice.play` : une voix, un buffer ; `alSourcePlay` dans `SoundStreamer.queue`).
- `SoundService` : partage des voix, `volumeOf` (seul calcul du volume), fondu d'arrêt linéaire en temps réel (`ISound.stop(secondes)`), `acrossScenes`, pause d'un nœud avec le temps du jeu (`setNodeFollowsGameTime`). `GainTree.change` : immédiat, sans fondu.
- `SoundLoader` : un audio de moins de 10 s sans points de boucle est décodé en entier, un WAV, MP3 ou FLAC toujours. Une couche ne peut donc pas compter sur un `SoundData` déjà en flux.
- Fichiers `.sound` (`SoundDescription`, `SoundDescriptionReader`, `SoundLoader.findVariants`) : modèle à suivre pour `.music` (nom, dépendances, rechargement, erreurs avec le fichier et l'endroit).
- Données faites par le code : `Resources.addPreLoadedResource` les range sous leur nom ; `SoundData.setSoundLoadInfo` et `setStreamSource` (publics) acceptent des échantillons ou un `ISoundStreamSource` du jeu. `SoundDescription.builder()` est public, mais une description faite en code ne joue rien : ses variantes ne sont cherchées que par `SoundLoader.findVariants`, à la lecture d'un fichier (`limites.md`, « Description d'un son » ; `decisions.md` écarte « la déclaration en code »).
- Tests : `SoundStreamerTest`, `SoundStreamerThreadTest`, `SoundLifeTest`, `OpenALSoundServiceTest` (sortie `ALC_SOFT_loopback` : échantillons comparables), `ToneSource`.
- OpenAL Soft : les sources d'un même `alSourcePlayv` sont publiées en une seule liste, que le mixeur applique en entier au début d'un mixage (`al/source.cpp` `SendVoiceChanges`, `alc/alu.cpp` `ProcessVoiceChanges`).

## Décisions
1. **Une source par couche**, lancées par un même appel et remplies par morceaux de même longueur. Écarté : les couches mélangées dans un seul flux, dont un fondu s'entendrait jusqu'à 0,8 s trop tard (file déjà décodée).
   - Une couche muette garde sa voix : sans elle, elle ne reviendrait pas à l'échantillon près.
   - Une couche qui manque de données arrête tout le groupe, qui repart ensemble de la même position.
   - Les voix d'une musique viennent du budget commun, toutes ou aucune, jamais cédées à un autre son.
2. **Fichier `<nom>.music`** (JSON) : couches et mélanges nommés (volume de chaque couche). Le jeu demande un mélange par son nom, avec une durée. Un fichier audio simple se joue comme une musique à une couche.
3. **Un lecteur unique**, une musique courante : en demander une autre fait un fondu entre les deux, redemander la même la laisse continuer.
4. **La musique continue d'une scène à l'autre** jusqu'à une autre demande ou un arrêt (exception voulue à « un son finit avec sa scène »).
   - Le lecteur tient lui-même les données de la musique. La suivante n'est pas chargée : l'ancienne continue, le fondu commence quand elle est prête.
5. **Couches lues en flux quel que soit leur format et leur durée**. La première fixe la durée, la fréquence et les points de boucle ; plus courte : complétée par du silence ; plus longue : coupée (WARNING dans les deux cas) ; autre fréquence : erreur. Pourquoi : des boucles propres à chaque couche dérivent d'un export trop long de quelques millisecondes.
6. **Fondus** : 0,5 s entre mélanges, 1 s entre morceaux par défaut, réglables dans la description et à l'appel. Linéaire entre les couches d'un morceau, à puissance constante entre deux morceaux ; courbe choisie par le moteur.
   - En temps réel ; la musique continue pendant la pause du temps du jeu, sauf si son nœud le suit : elle et ses fondus s'arrêtent alors ensemble.
   - Un nœud de l'arbre de gains change aussi de gain en fondu.
   - Un morceau quitté reprend au début ; redemandé pendant son fondu de sortie, il remonte d'où il en est.
7. **Rythme** : position en secondes, et `bpm` facultatif (avec le décalage du premier temps), d'où le temps courant (12,25). Pas de transition à la mesure (`limites.md`).
8. **Directive du moteur : un fichier remplit un objet utilisé par les classes du moteur, et le code peut construire le même objet.** La musique est donc un modèle construit par un builder, que le lecteur de `.music` remplit comme le ferait le jeu ; une couche nomme un son, ou donne un flux écrit par le jeu (musique générée). À écrire dans `decisions.md` (« Général ») et `CLAUDE.md`.
9. **Module Lua `music`** : `play(nom, fondu)`, `mix(nom, fondu)`, `stop(fondu)`, `position()`, `beat()`. L'ambiance de départ d'une salle reste une propriété lue par le jeu.
10. **Une description `.sound` faite en code joue aussi** (application de la décision 8), dans une étape à part.
11. **Une musique faite en code est enregistrée sous un nom dans les ressources**, puis jouée par ce nom : Lua, les commandes et « la même musique continue » n'ont aucun cas particulier.
12. **Musique générée sans fin acceptée** : le flux se déclare sans fin, toutes les couches du morceau doivent alors l'être. Le code du jeu tourne sur le thread du son ; ce qu'il change s'entend jusqu'à 0,8 s plus tard (réaction immédiate : volume des couches).
13. **Lecteur dans un service à part**, `engine.music()`, remplaçable, écrit au-dessus de la seule API publique du service de son, qui gagne le départ de plusieurs sons synchronisés : un jeu peut écrire son propre lecteur.
14. **Sans avis contraire, retenus** : commande `music` ; rechargement à chaud (position gardée si les couches n'ont pas changé, sinon retour au début) ; périphérique muet avec les mêmes durées, fondus et positions ; un lecteur par moteur.

## Modèle
Noms à garder, sauf s'ils heurtent un type existant.

- **`Music`** (`resources/sound`, `final`, immuable, `Music.builder()`) :
  - `layer(nom, son)` ou `layer(nom, Supplier<ISoundStreamSource>)` : la première couche mène. Un `Supplier`, pas une source : le périphérique libère la source au déchargement, un rechargement en redemande une.
  - `mix(nom, couche, volume)` (couche non citée : 0), `startMix(nom)` ; sans mélange, toutes les couches à 1.
  - `volume`, `node`, `loop` (vrai par défaut), `fade` (1 s), `mixFade` (0,5 s), `bpm`, `firstBeat` (secondes).
  - Valeur invalide : `IllegalArgumentException` à l'appel ; couche ou mélange inconnu : à `build()`.
- **`MusicData`** (`DataType`) : tient sa `Music` et un `SoundData` par couche, à elle seule, **toujours en flux**. Le `SoundData` du même fichier joué comme un son n'est pas touché.
- **Fichier `<nom>.music`** :
  ```json
  {
    "layers": [{"name": "base", "sound": "cave_base"}, {"name": "drums", "sound": "cave_drums"}],
    "mixes": {"exploration": {"base": 1}, "combat": {"base": 1, "drums": 1}},
    "mix": "exploration",
    "node": "music", "volume": 0.8, "fade": 1, "mixFade": 0.5, "bpm": 96, "firstBeat": 0
  }
  ```
  `layers` est un tableau, car l'ordre compte (un objet JSON n'en a pas) ; `mix` est exigé dès qu'il y a des `mixes`. Erreurs et champs inconnus : comme `.sound`.
- **Groupe** (`sounds`) : `ISoundGroup ISoundService.playTogether(SoundGroupSettings)`. Des `SoundData` en flux de même fréquence, un volume par son, un nœud commun, `loop`, `startAt`, `acrossScenes`. `ISoundGroup` : `state`, `playedSeconds`, `setVolume(indice, volume)`, `pause`, `play`, `seek`, `stop`, `isVirtual`. Ni hauteur ni changement de boucle en cours de lecture : ils ne s'appliqueraient pas au même échantillon sur toutes les sources.
- **`IMusicService`** (`mightylib:music`, `EngineServices.MUSIC`, `engine.music()`) : `play(nom)`, `play(nom, fondu)`, `play(nom, mélange, fondu)`, `mix(nom)`, `mix(nom, fondu)`, `setLayerVolume(couche, volume, fondu)`, `pause`, `resume`, `stop()`, `stop(fondu)`, `current()`, `currentMix()`, `position()` (`double`, secondes du fichier), `beat()` (`double`, `NaN` sans `bpm`).

## Étapes
Une étape = un commit. Les étapes 1 et 2 peuvent être fusionnées seules ; 3 et 4 ensemble ; à partir de 5, tout le reste.

### 1. Une description de son faite en code
- `SoundLoader.initWithFile` : un `SoundData` sans fichier qui a déjà sa description cherche ses variantes (`findVariants`) sans passer par un lecteur. Le jeu l'ajoute par `Resources.addResourceAndSetUp` (`addPreLoadedResource` saute le loader : le dire dans la Javadoc de `SoundData.setDescription`).
- `SoundData.internUnload` et `swapContent` : une description donnée par le code survit au déchargement et au rechargement (aucun fichier pour la relire).
- Messages de `findVariants` : sans chemin, le nom de la donnée.
- Tests (`SoundDescriptionTest`, `SoundVariantsTest`) : jouée, déchargée puis rechargée, variante inconnue, même tirage qu'un fichier équivalent.

### 2. Fondu d'un nœud de l'arbre de gains
- `ISoundService.changeGain(nom, valeur, secondes)` : linéaire, en temps réel, depuis la valeur entendue ; un nouvel appel, avec ou sans durée, remplace le fondu en cours. Suspendu tant que le nœud suit le temps du jeu et que celui-ci est en pause. `GainTree` tient les fondus en cours, avancés au début de `SoundService.tick`, sans allocation par tick.
- Commande `changegain <nœud> <valeur> [secondes]`.
- Tests : valeur au milieu et à la fin, remplacement, pause, enfants du nœud, nœud inconnu, `NaN` et durée négative refusés.

### 3. Flux synchronisés dans le périphérique
- `ISoundDevice.playTogether(voix[], flux[], secondes, boucle, volumes[])` ; `stop`, `setVolume`, `isPlaying` et `playedSeconds` restent par voix.
- `SoundStreamer` : une `Voice` garde **un seul état de file** (morceaux, position, boucle, lancement) et passe d'une source à un tableau de pistes (source, buffers, lecture, position de lecture). Un son ordinaire = une piste : même code, mêmes tests, aucun second chemin.
  - Décodage : tous les morceaux d'un rang, puis mise en file sur toutes les sources, puis `alSourcePlayv` si la file ne joue pas. Un tampon d'échantillons par piste.
  - La première piste donne longueur et points de boucle ; une autre, plus courte, est complétée par du silence (ne jamais appeler `seek` au-delà de sa fin), plus longue, elle est coupée.
  - Morceaux finis : le plus petit nombre rendu par les sources. Une seule source arrêtée faute de données : toutes s'arrêtent et repartent ensemble au début du morceau qui manquait ; un silence compté, un WARNING.
  - Décodage d'une piste en échec : ERROR, silence sur elle, les autres continuent ; pour un son seul, il finit, comme aujourd'hui.
- `ISoundStreamSource.ENDLESS` (`Long.MAX_VALUE`) pour `frames()` : pas de boucle, durée infinie. Vérifier tout calcul sur `frames()` et `duration()` : débordement dans `SoundLoop`, `SoundLoadInfo.Read` (refusé), `Infinity` interdit en JSON (`describeDetails`, commande `sounds`).
- `SilentSoundDevice` : une voix meneuse, les autres sur sa position.
- Tests :
  - `SoundStreamerTest` et `OpenALSoundServiceTest` sur la sortie `ALC_SOFT_loopback` : deux `ToneSource` opposées en phase s'annulent à l'échantillon près, au départ, après plusieurs boucles, après `seek` et après une file vidée ;
  - mixage demandé entre la mise en file de deux sources (crochet de test) : toujours synchronisées ;
  - longueurs différentes, piste en échec, flux sans fin, arrêt pendant un décodage (`SoundStreamerThreadTest`).

### 4. Groupe de sons dans le service
- `SoundGroupSettings`, `ISoundGroup`, `PlayedGroup` (interne) ; `SoundService.playTogether`. Refus (`IllegalArgumentException`) : aucun son, un son qui n'est pas en flux, fréquences différentes, flux avec et sans fin mêlés.
- Voix : servis avant les sons, dans `shareVoices` ; toutes ou aucune, prises aux voix libres puis aux sons les plus faibles, jamais à un son `ALWAYS`. Les voix d'un groupe sont réservées (`freeVoice` et `weakestHolder` les ignorent). Pas assez de voix : le temps avance en silence, WARNING une fois, nouvel essai à chaque tick. Un volume nul ne rend pas la voix.
- Volume : `volumeOf` reste le seul calcul (volume du son × gain du nœud).
- Mêmes règles qu'un son pour : pause du jeu et du nœud, sortie perdue ou rouverte, fin de scène et `acrossScenes`, buffer supprimé (`deleteBuffer` d'une couche rend toutes les voix du groupe, qui reprend à sa position une fois les données revenues).
- Commande `sounds` : les groupes, leurs sons et leurs voix ; `getUsedVoices` les compte.
- Tests sur `RecordingSoundDevice` et le périphérique muet : budget, voix prises puis rendues, volumes, pauses, scène, sortie perdue, rechargement, aucune allocation par tick.

### 5. `Music`, `MusicData` et le fichier `.music`
- `Music` et son builder, `MusicData`, `MusicLoader` (inscrit dans `LibraryLoaders` et, pour la démo, `DemoPlugin`), lecteur `.music` inscrit dans `ResourceReaders` comme `SoundDescriptionReader`. Le lecteur n'utilise que le builder public.
- Couches : un `SoundData` par couche, possédé par la musique (modèle : les textures de `ModelLoader`, `addOwnedResource` et `releaseOwnedResource`), sur le même fichier que le son nommé. `SoundLoader` le lit toujours en flux ; un format sans `stream` est décodé puis servi par une source sur ses échantillons (interne).
- Chargée : WARNING pour une couche de longueur différente, échec pour une fréquence différente, avec le nom de la couche.
- Musique faite en code : `new MusicData(nom, music)` ajoutée par `addResourceAndSetUp`, même chemin que l'étape 1.
- **À vérifier d'abord** : le rechargement d'un fichier partagé par deux données (le son et la couche) recharge bien les deux.
- Déclarer les types dans `ExtensibleClasses` si besoin, statut `@API` du package.
- Tests : chaque champ, refus avec leur endroit, builder et fichier équivalents, couches courtes, WAV en couche, couche donnée par le code, déchargement (aucun flux gardé : `getKeptStreams`), rechargement du `.music` et d'une couche.

### 6. Service de musique
- `IMusicService`, `MusicService` (`final`, au-dessus de `ISoundService` et `Resources` seulement), clé `EngineServices.MUSIC`, inscrit par `EnginePlugin` avec `requires(SOUND)`, `Engine.music()`. Son tick passe avant celui du son si l'ordre des services le permet ; sinon un tick de retard, accepté et noté dans la Javadoc interne.
- **Demande** : référence la `MusicData` sous le nom du service (donc gardée d'une scène à l'autre). Pas de `MusicData` de ce nom mais un son : une musique d'une couche est enregistrée sous ce nom. Nom inconnu ou échec : ERROR une fois, la musique en cours sort en fondu, silence (pas de bip en boucle).
- **Fondu entre morceaux** : chaque morceau a un niveau de 0 à 1 qui avance vers sa cible, gain `sin(niveau × π / 2)`. Redemandé pendant sa sortie, il remonte de son niveau. Rien ne jouait et aucun fondu donné : départ net. Un troisième morceau demandé pendant un fondu : le plus ancien sortant finit en 0,1 s au plus.
- **Mélange** : chaque couche va linéairement de son volume entendu à celui du mélange. Même musique redemandée avec un autre mélange : seulement ce changement. Mélange inconnu : ERROR, rien ne change.
- Fondus suspendus tant que le groupe est en pause.
- `position()` : celle du groupe, lissée par le temps réel entre deux mixages d'OpenAL (elle avance par pas d'environ 20 ms), recalée au-delà de 50 ms d'écart. `beat()` : `(position − firstBeat) × bpm / 60`, revient en arrière avec la boucle.
- Nœud par défaut : `music` si le projet l'a, sinon la racine.
- Arrêt du moteur : le service s'arrête avant celui du son et lâche ses références.
- Tests (`MusicServiceTest`, son muet) : même musique qui continue, scène quittée, données pas encore chargées, somme des carrés des gains constante, retour pendant une sortie, trois morceaux, mélanges, pause, position et temps, musique d'un simple audio, rechargement, service remplacé par le jeu ; `SceneSoundsGLTest` du kit : musique gardée dans un vrai changement de scène.

### 7. Module Lua `music` et commande `music`
- `EngineScriptModules` : `music.play(nom[, fondu[, mélange]])`, `music.mix(nom[, fondu])`, `music.stop([fondu])`, `music.position()`, `music.beat()` (`nil` sans `bpm`). Refus à la ligne du script : nom ou mélange inconnu, durée invalide.
- `ScriptRequires` : le premier argument de `music.play("…")` charge la musique avec le script, comme `sound.play`.
- Commande `music` (`DEV`) : état, morceaux et niveaux, mélange, volume de chaque couche, position, temps, voix ; `music play <nom> [fondu]`, `music mix <nom> [fondu]`, `music stop [fondu]`.
- Tests : `ScriptMusicModuleTest`, `ScriptRequires`, `MusicGenComTest`.

### 8. Démo
- `tools/generate_sounds.py` : trois couches de la musique existante (nappe, basse, arpège), un seul facteur de volume pour les trois, mêmes points de boucle ; `cave.music` avec les mélanges `exploration` et `combat`. Test du générateur ; provenance dans `licence.md`.
- `Sound2D` : zone `music` (`MusicZone`) : mélange, second morceau (une musique **générée en code**, sans fin), pause, volume de chaque couche, position, et un cercle qui bat sur `beat()`. Zone déclarée dans `DemoScenes`.
- `LuaPlatformer2D` : le carillon en boucle (`chime`) passe au lecteur ; la musique continue pendant la pause. La scène l'arrête en fondu dans `unload`, sinon elle suivrait dans le menu.
- `manual/examples` : `GeneratedMusic` (une `Music` construite en code, une couche générée) et son test ; la page du manuel vient avec l'objectif suivant.
- En jeu : `python tools/scenario.py "scene Sound2D" wait-loaded "music play cave" sleep:1 "music mix combat 0.5" sleep:1 "?music" "?sounds"` puis l'étape `leakcheck Sound2D`.

### 9. Documents, suite complète, bilan
Voir « Documents à mettre à jour ». Suite complète, vérification en jeu et `manual.py build` une fois, sur ce commit.

## Documents à mettre à jour à la fin
- `docs/architecture/son.md` : flux synchronisés, groupe, fondu d'un nœud, musique (un fichier `musique.md` et sa ligne dans `index.md` si la partie dépasse une page). `ressources-cpu.md` : `.music`, descriptions faites en code. `services.md`, `scripts.md` : le service et le module.
- `docs/debug-tools.md` : commande `music`, groupes dans `sounds`, `changegain` avec durée.
- `docs/decisions.md` :
  - « Général » : un fichier remplit un objet du moteur, le code construit le même par la même API publique ; un lecteur de fichier n'a aucun accès que le jeu n'a pas.
  - « Son » : décisions 1, 3, 4, 5, 13 ; retirer « la déclaration en code » des choix écartés de `.sound`.
- `CLAUDE.md` : la même directive en une ligne dans « Philosophie du moteur » ; `docs/bonnes-pratiques.md` : un point pour la vérifier à chaque revue ; `CLAUDE.md` d'Historia aligné.
- `docs/limites.md`, « Son » : retirer « pas de description faite en code » ; ajouter : pas de hauteur ni de changement de boucle sur un groupe, couches à longueur commune, points de boucle par la seule première couche, aucune reprise d'un morceau quitté à sa position, latence de 0,8 s d'une musique générée. « Transitions à la mesure » reste.
- `docs/tests.md` : les nouveaux tests, couverture. `licence.md` : les couches générées.
- `docs/current.md` : retirer « Musique » ; dans « Démo et manuel », retirer ce que la zone `music` et `LuaPlatformer2D` couvrent.
- `docs/notes-moteur.md` d'Historia, « Son », marqué « (moteur, branche `feature/music-player`) » : écrire un `.music` à deux mélanges, `music.mix` au changement d'ambiance, `beat()` pour la vignette. Sa boîte `manques-moteur.md` était vide au 2026-12-23.
- Supprimer ce plan : par `/pr-ml`.

## Hors périmètre
- Transitions calées sur la mesure, baisse automatique de la musique, choix de la sortie audio : déjà dans `limites.md`.
- Page du manuel et test d'acceptation (carte de plusieurs écrans, centaines d'émetteurs) : objectif « Démo et manuel » de `current.md`.
- Autres systèmes à vérifier au regard de la directive (décision 8) : prochaine `/revue-pratiques`, par le nouveau point.

## Questions restantes
- `ffmpeg` (avec libvorbis) est nécessaire pour fabriquer les couches de l'étape 8 : demander son chemin à l'utilisateur s'il n'est pas dans le `PATH`.

## Modèles recommandés
- **Discussion A, étapes 1 à 6** : Opus 5.6 (`claude-opus-5-6`), effort `high` : synchronisation entre threads, API publique durable.
- **Discussion A, étapes 7 à 9** : Sonnet 5.6 (`claude-sonnet-5-6`), effort `medium` : modules, démo et docs sur des modèles existants.
- **Discussion B** : Opus 5.6 (`claude-opus-5-6`), effort `high` : relire un gros diff avec du code concurrent.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/lecteur-de-musique.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/music-player`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. Vérifications à la main, au casque :
  - `Sound2D`, zone `music` : passer d'`exploration` à `combat` et retour (fondu immédiat, sans claquement ni décalage des couches), laisser boucler deux fois, passer à la musique générée et revenir pendant le fondu ; le cercle bat en rythme ;
  - déplacer la fenêtre pendant quelques secondes : la musique ne se coupe pas ;
  - débrancher puis rebrancher le casque : les couches reprennent ensemble ;
  - `LuaPlatformer2D` : la musique continue pendant la pause et s'arrête au retour au menu.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/music-player`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
Les neuf étapes, un commit chacune ; l'étape 8 en trois (kit de test, démo, exemple du manuel), plus un commit pour un test qui comptait les modules des scripts.

### Écarts au plan
- **Description faite en code** : accroche `ResourceLoader.initWithoutFile` plutôt qu'un cas dans `SoundLoader.initWithFile` ; la musique s'en sert aussi.
- **`SoundStreamer`** : un seul verrou pour toutes les files, au lieu d'un par voix, pour que les flux d'un groupe changent ensemble.
- **API ajoutée** : `SoundData.sampleRate()` (fréquences d'un groupe comparées) ; `IMusicService.play(nom, mélange)` (le module Lua donne un mélange sans fondu), `layerVolume(couche)` et `isPaused()` (zone `music`, commande).
- **`getNodeGain`** pendant un fondu rend la valeur visée.
- **Groupes** non comptés dans `sound.acrossScenes` : une musique qui continue n'est pas une fuite.
- **`play`** de la musique en cours, en pause : elle repart. Une musique en échec part si son fichier est corrigé et relu.
- **Position** : aussi ramenée vers celle du son de 10 % de l'écart par tick, en plus du saut au-delà de 50 ms.
- **Noms des couches** dans les ressources : `<musique>/<son>` ou `<musique>/<couche>`.
- **Kit de test** : `SceneRunner.toEmptyScene()` attend la fin des musiques en fondu de sortie (10 s du moteur au plus) ; sinon le fondu de `LuaPlatformer2D` passait pour une fuite de ressources.
- **`LuaPlatformer2D`** joue `platformer.music` (une couche, `chime`, volume 0,3) et non `chime` directement, pour garder son volume.
- **`Sound2D`** : zone `positional` rétrécie (860 au lieu de 1 240) pour la zone `music`.
- **Documents** : `musique.md` à part, `son.md` ne garde que les flux joués ensemble et le groupe. Dans Historia, `docs/notes-moteur.md` et `CLAUDE.md` sont modifiés mais **pas commités** (son dossier avait déjà d'autres modifications en cours).

### Vérifié (commit `fec46651`)
- Suite complète et couverture (`python tools/coverage.py --check`) : 4 969 tests, 0 échec, 24 ignorés ; lignes 91,56 % (plancher 90 %, inchangé).
- `python -m unittest discover -s tools/tests` : 212 tests, 0 échec (sur le commit des documents ; `tools/` inchangé depuis).
- En jeu (`scenario.py`) : `Sound2D` (cave, mélange `combat` en 0,5 s, musique générée, retour pendant son fondu, aucun silence faute de données), `LuaPlatformer2D` (musique en cours) ; `leakcheck` des deux scènes sans fuite, 0 erreur, 0 avertissement ; mise en page de la zone `music` vue sur une capture.
- `python tools/manual.py build` : les deux langues, sans erreur.

### À vérifier à la main, au casque
- `Sound2D`, zone `music` (Y : musique suivante, X : mélange, I : pause, clic sur une barre : volume de la couche) : passer d'`exploration` à `combat` et retour (fondu immédiat, sans claquement ni décalage des couches), laisser boucler deux fois, passer à la musique générée et revenir pendant le fondu ; le cercle bat en rythme.
- Déplacer la fenêtre pendant quelques secondes : la musique ne se coupe pas.
- Débrancher puis rebrancher le casque : les couches reprennent ensemble.
- `LuaPlatformer2D` : la musique continue pendant la pause et s'arrête, en fondu d'une seconde, au retour au menu.
