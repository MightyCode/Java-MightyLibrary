# Plan — Lecture en flux des sons longs

**Statut : validé** (2026-12-22).

Objectif « Lecture en flux » de `docs/current.md` : un son long se décode par morceaux pendant qu'il joue, boucle sans coupure entre un début et une fin, et sa position se lit et se change.

Décidé :
- un thread dédié au son par moteur remplit les files ;
- le moteur choisit le flux selon la durée du fichier (10 s, réglable) ;
- les points de boucle viennent des étiquettes du fichier OGG ;
- OGG seul, gardé compressé en mémoire ;
- déplacement par `seek` et `startAt`, pour tous les sons, en Java et en Lua ;
- contrat du flux public (un jeu ajoute un format), sans jouer de flux fabriqué par le code ;
- musique de la démo générée par un script du dépôt, encodée par ffmpeg.

## Pour démarrer
- Lire : `docs/architecture/son.md`, `docs/architecture/threads.md`, la section « Son » de `docs/limites.md`, les décisions sur le son de `docs/decisions.md` (`grep -n -i 'son\b\|sound'`), points 7, 14 et 16 de `docs/bonnes-pratiques.md`.
- Branche : `feature/sound-streaming`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre, avec du son).

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- `resources/sound/SoundLoader.initWithFile` appelle `SoundDecoder.decode`, qui rend tout le fichier en 16 bits (`sounds/SoundLoadInfo`) ; `SoundData.internLoad` en fait un buffer (`ISoundBuffers.createBuffer`), désigné par un entier (`getBufferId`).
- `sounds/SoundService` porte la logique (budget de voix, sons virtuels, pauses, fondus, rechargement) et ne connaît d'un son que `buffer` et `duration` (`PlayedSound`). Il lance une voix par `ISoundDevice.play(voix, buffer, secondes, boucle, volume, hauteur)`, et lit `isPlaying` et `playedSeconds`.
- Un son qui perd sa voix, ou en pause, garde sa position et reprend plus tard par `play` à cette position. `deleteBuffer` fait lâcher les voix avant la suppression : un son suivi attend la nouvelle version du fichier et reprend.
- Position d'une boucle sans voix : `played %= duration` (`SoundService.stayInside`), pareil dans `SilentSoundDevice.update` ; aucun point de boucle.
- Aucun moyen de changer la position d'un son (`ISound.playedSeconds()` se lit seulement).
- `OpenALSoundDevice` : contexte par thread (`ALC_EXT_thread_local_context`), déjà pris par les workers dans `createBuffer` (`ACCESS.enter`/`restore`).
- Threads dédiés : `EngineThreads.daemon(tâche, nom)`, qui lie le moteur au thread.
- `OggDecoder` utilise STB Vorbis sur le fichier en mémoire native (`ResourceSources.readNative`).
- Tests : `mightylib/src/test/.../sounds/` (`SoundBench` et `RecordingSoundDevice` sans OpenAL, `OpenALSoundDeviceTest` sur la sortie `null`, `OpenALSoundPanTest` qui mesure les échantillons rendus par un périphérique `ALC_SOFT_loopback`), `resources/sound/decoder/SoundDecodingTest`.

Mesures (2026-12-22, STB Vorbis de LWJGL 3.4.3 et 3.3.6, OGG stéréo 44,1 kHz) :
- 2 min 57 : 3 Mo compressé, 31 Mo décodé, 173 ms pour tout décoder ;
- ouvrir un décodeur : 0,2 ms (8 ms la première fois du processus) ; se déplacer : 0,1 à 0,2 ms ; décoder 0,2 s : 0,2 ms ; mémoire d'un décodeur : environ 190 Ko ;
- `stb_vorbis_seek` exact à l'échantillon (2 000 déplacements au hasard par fichier, quatre fichiers, aucun faux).

Ailleurs : Unity choisit le flux par fichier (environ 200 Ko par son en flux) ; FMOD a un tampon de 400 ms par défaut, et une boucle changée après coup ne touche pas ce qui est déjà en tampon ; SDL_mixer lit `LOOPSTART`/`LOOPLENGTH` dans les commentaires de l'OGG ; OpenAL arrête une source sans données et ne la relance pas seul.

## Décisions
1. **Le flux est caché derrière le périphérique.** Un son en flux a un numéro, comme un buffer : `ISoundDevice.play` ne change pas, et `SoundService` ne distingue pas les deux. Budget, sons virtuels, pauses, fondus, rechargement et déchargement marchent sans cas particulier.
2. **Thread dédié** (`MightyLibrary-Sound`, un par périphérique, créé au premier flux). Écartés : les workers (un gros chargement peut tous les occuper) et le remplissage au tick (la musique se couperait quand le jeu se fige, par exemple fenêtre déplacée sous Windows).
3. **Le moteur choisit** : flux si la durée atteint `EngineConfig.setSoundStreamSeconds` (10 s par défaut, `Float.POSITIVE_INFINITY` : jamais pour sa durée), **ou si le fichier a des points de boucle**. Ainsi une seule implémentation de la boucle avec points, sans l'extension `AL_SOFT_loop_points`.
4. **Points de boucle** : étiquettes `LOOPSTART` avec `LOOPLENGTH` ou `LOOPEND`, en échantillons. Le son part du début, joue jusqu'à la fin de boucle, puis revient au début de boucle. Sans étiquette, tout le fichier boucle. Un son qui ne boucle pas (ou plus) va jusqu'à la fin du fichier. Points invalides (fin avant le début, hors du fichier, pas un nombre) : WARNING, tout le fichier boucle.
5. **OGG seul**, gardé compressé en mémoire native tant que la ressource est chargée : pareil depuis un dossier, un jar ou un mod, aucun fichier ouvert pendant la lecture. WAV, MP3 et FLAC restent décodés en entier (ligne DEBUG au-delà du seuil).
6. **Contrat facultatif d'un décodeur** : `SoundDecoder.stream(sources, chemin, checkCancelled)`, `null` par défaut (« ce format se décode en entier »).
7. **File de 4 morceaux de 0,2 s** (environ 140 Ko en stéréo) : 0,8 s d'avance, assez pour une pause du ramasse-miettes. Volume et hauteur s'appliquent à la source : aucun retard.
8. **Départ sur le thread du son** : `play` rend la main tout de suite, même si trente voix partent au même tick.
9. **File vidée faute de données** : le flux reprend là où il s'est arrêté (rien n'est sauté), WARNING une fois par moteur, et compteur lisible.
10. **`setLoop(false)` alors que le retour au début est déjà dans la file** : la file est refaite à la position entendue (l'écueil de FMOD).

11. **`ISound.seek(secondes)`**, position dans le fichier, pour tout son, court ou en flux. Au-delà de la fin : une boucle continue dans sa boucle, un autre son se termine. En pause : reprend de là. En attente (délai, fichier, tirage) : part de là. Pendant un fondu d'arrêt : le fondu continue. Fini : sans effet. Négatif ou non fini : `IllegalArgumentException`.
12. **`SoundSettings.startAt(secondes)`** : première écoute seulement, comme `delay` ; `restart` et un son fini rejoué repartent de 0.
13. **Lua** : `self.sound:seek(s)` et `self.sound:position()`. Un son déclaré refait au rechargement à chaud garde sa position s'il joue le même nom.
14. **Contrat public** : `ISoundStreamSource`, `ISoundStream` et `SoundDecoder.stream`. Jouer une source faite par le code attend l'objectif « Musique », qui fixera la forme de l'appel.
15. **Musique de la démo** : composée par `tools/generate_sounds.py` (intro, puis boucle), encodée par ffmpeg (libvorbis) ; le `.ogg` est versionné, ffmpeg ne sert qu'à le régénérer. Aucune licence de tiers.

## Étapes
Un commit par étape, dans l'ordre. Rien ne s'entend en flux avant l'étape 3 ; la branche se fusionne entière. Les noms des classes internes sont indicatifs, pas ceux de l'API publique.

### 1. Contrat du flux et décodeur OGG par morceaux
- `sounds/ISoundStreamSource` (public) : un son décodable par morceaux. `channels()`, `sampleRate()`, `frames()` (échantillons par canal), `loopStart()` et `loopEnd()` en échantillons (0 et `frames()` sans points), `hasLoopPoints()`, `bytes()` (mémoire gardée), `open()` (un nouveau lecteur, sur n'importe quel thread, plusieurs à la fois), `release()` (appelé une fois, après la fermeture du dernier lecteur).
- `sounds/ISoundStream` (public, `AutoCloseable`) : `read(ShortBuffer)` rend les échantillons par canal lus, 0 à la fin ; `seek(long)` exact à l'échantillon ; `close()`. Un seul thread à la fois. Le lecteur ne connaît pas la boucle : c'est l'appelant qui la fait.
- `SoundDecoder.stream(...)` : méthode par défaut qui rend `null`.
- `OggDecoder` : source sur le fichier en mémoire native (`readNative`), lecteur = un décodeur STB. Étiquettes lues par `stb_vorbis_get_comment` (nom sans tenir compte des majuscules) ; règles de la décision 4.
- `OggDecoder.decode` passe par la même source, lue jusqu'au bout (un seul code de décodage). `checkCancelled` toujours appelé entre deux morceaux, mémoire rendue sur arrêt et sur échec.
- Tests (`resources/sound/decoder/`) : flux lu par morceaux de tailles variées = décodage entier ; `seek` au hasard = même suite ; deux lecteurs à la fois ; étiquettes valides, absentes, invalides (WARNING) ; fichier tronqué. Fichier de test : un OGG court avec étiquettes, fait à l'étape 7 ; le générer dès maintenant (question restante).

### 2. Périphériques : jouer un flux
- `ISoundBuffers.createStream(ISoundStreamSource)` : rend un numéro du même espace que `createBuffer` (−1 en échec) ; la source appartient alors au périphérique. `deleteBuffer` supprime les deux sortes. `SoundService` délègue. Une source dont `deleteBuffer` est appelé n'est rendue (`release`) qu'à la fermeture de son dernier lecteur : le thread principal n'attend jamais un décodage.
- `SilentSoundDevice` : aucun décodage, aucun thread ; durée et points de boucle seulement.
- `OpenALSoundDevice` : numéro d'un flux = un nom de buffer OpenAL vide, réservé (pas de collision). `play` reconnaît le flux et le confie à une classe interne (`SoundStreamer`) :
  - thread `EngineThreads.daemon` créé au premier flux, avec le contexte du périphérique (`ACCESS.enter`), endormi sans flux ;
  - par voix : lecteur, file de 4 × 0,2 s, buffers réutilisés, aucune allocation par morceau ;
  - boucle faite ici : arrivé à la fin de boucle, `seek` au début de boucle et suite du **même** morceau (une boucle plus courte qu'un morceau marche) ;
  - position = échantillon de départ + morceaux retirés + `AL_SAMPLE_OFFSET`, repliée dans la boucle par calcul ;
  - verrou par voix pour la file et la position, jamais tenu pendant un décodage ; un morceau décodé pour une voix arrêtée ou relancée entre-temps est jeté (numéro de lancement) ;
  - `isPlaying` d'un flux : vrai dès `play`, faux quand son dernier échantillon est entendu, quand la sortie est perdue ou quand son décodage a échoué ;
  - file vidée faute de données : `alSourcePlay` après remplissage, compteur, WARNING une fois (décision 9) ;
  - `setLoop` : décision 10 ;
  - échec de décodage en cours de lecture : ERROR avec le nom, et `play` de ce numéro rend ensuite `false` (sinon `SoundService` prendrait la voix pour coupée et la relancerait à chaque tick) ;
  - `terminate` arrête le thread et l'attend (1 s au plus) **avant** de détruire le contexte. `closeVoices` ferme les lecteurs.
- `SoundService` : aucune règle nouvelle, sauf la position d'une boucle (étape 3).
- Tests : `SoundStreamer` pas à pas, sans thread (un pas = une passe de remplissage), avec une source de test écrite en Java ; sur `ALC_SOFT_loopback`, **un flux rend les mêmes échantillons que le même son dans un buffer**, départ au milieu et couture de la boucle compris ; vraie sortie `null` avec le thread : file vidée puis reprise, voix arrêtée pendant un décodage, `deleteBuffer` pendant la lecture, sortie rouverte, moteur arrêté en pleine lecture (aucune ERROR, mémoire rendue), deux moteurs à la fois. `SilentSoundDeviceTest` complété.

### 3. Chargement : le moteur choisit le flux
- `EngineConfig.setSoundStreamSeconds(float)` et son accesseur : au-dessus de 0, `NaN` refusé, 10 par défaut.
- `SoundLoader.initWithFile` : `decoder.stream` ; flux si la durée atteint le seuil ou s'il y a des points de boucle, sinon la source est lue en entier puis rendue (le fichier n'est lu qu'une fois). `null` : `decode`, et ligne DEBUG si la durée atteint le seuil.
- `SoundData` : source gardée jusqu'à `internLoad`, qui appelle `createStream` ; `isStreamed()`, `loopStart()` et `loopEnd()` en secondes ; ces champs dans `swapContent` ; rendue par `internCancelPreload` ; `estimatedCpuBytes` = taille compressée pour un flux (estimation avant lecture : ne pas compter × 10 un OGG qui dépasse sûrement le seuil, si la taille du fichier le permet, sinon le dire dans le commentaire) ; `streamed` dans `describeDetails`.
- Position d'une boucle sans voix : une seule fonction (`début + (position − début) % (fin − début)` à partir de la fin de boucle) pour `SoundService.stayInside`, `SilentSoundDevice` et le calcul de position du flux. `move` : un son dont on a coupé la boucle va jusqu'à la fin du fichier.
- Tests : `SoundData` et `SoundLoader` (seuil, points de boucle sous le seuil, décodeur du jeu avec et sans flux, préchargement abandonné, rechargement pendant la lecture, passage d'un buffer à un flux au rechargement) ; `SoundVoicesTest` et `SoundLifeTest` : boucle avec points sans voix, boucle coupée ; toujours aucune allocation par tick.

### 4. Se déplacer dans un son
- `ISound.seek`, `SoundSettings.startAt` (décisions 11 et 12). Le service relance `device.play` à la nouvelle position si le son a une voix ; sinon il change `played`. Attention : `findSource` remet `played` à 0 quand la source change (premier départ, variante tirée) : garder la position demandée à part jusqu'au départ.
- `playedSeconds()` rend la nouvelle position dès l'appel.
- Tests (`SoundLifeTest`) : chaque état, au-delà de la fin avec et sans boucle, points de boucle, délai, son décrit, son virtuel, valeurs refusées ; sur la sortie `null`, un son en flux et un son en buffer.

### 5. Scripts et rechargement à chaud
- `SoundComponent.seek` et `playedSeconds` ; `SoundDeclaration.Register` : `seek`, `position` (mêmes refus que les autres méthodes).
- Rechargement d'un script : la nouvelle déclaration de même nom reprend à la position de l'ancienne ; autre nom : du début.
- Tests : `SoundComponentTest`, `SoundDeclarationTest` (`aSoundThatPlayedPlaysItsNewDeclaration` attend 0 aujourd'hui : la position gardée la remplace, et un cas avec un autre nom).

### 6. Inspection
- `ISoundService.getStreamUnderruns()` et la méthode du périphérique qui le donne (0 pour le muet).
- Commande `sounds` : par son `streamed` et points de boucle ; au total, flux ouverts et files vidées. Compteur de fuites des lecteurs ouverts et des sources gardées, à côté de `sound.acrossScenes`.
- Tests : `SoundsGenComTest`.

### 7. Démo
Voir « Démo ». Puis vérification en jeu, suite complète et `leakcheck Sound2D`.

### 8. Documents
Voir « Documents à mettre à jour à la fin ».

## Démo
- `tools/generate_sounds.py` : une musique mono ou stéréo d'environ 30 s (intro de 4 à 8 s, puis boucle calée à l'échantillon), écrite en WAV temporaire puis encodée par ffmpeg avec `LOOPSTART` et `LOOPLENGTH` ; et un OGG de test d'une seconde environ avec étiquettes, dans `mightylib/src/test/resources/sounds`. ffmpeg absent : message clair, les autres sons sont faits. Tests de l'outil dans `tools/tests` si une logique s'y prête.
- `Sound2D`, nouvelle zone `stream` (classe `StreamZone`, à côté de `VoicesZone`) : musique en flux avec sa barre de position et ses points de boucle ; une touche la lance et l'arrête, une la met en pause, une saute juste avant la fin de boucle pour entendre la couture, une coupe la boucle ; clic sur la barre = `seek`. Les cinq zones remplissent déjà l'écran de 1280 × 720 : resserrer `voices` et `variants` pour la loger en haut. Lire `demo/CLAUDE.md` avant (touches, `DemoHelp`, `DemoZones`), ajouter la musique au batch `soundformats` et compléter la ligne « Check » de la scène.
- Exemple du manuel : aucun ici (objectif « Démo et manuel » de `current.md`).

## Documents à mettre à jour à la fin
- `docs/architecture/son.md` : flux (thread, file, position, boucle, échec, file vidée), choix du flux, points de boucle, `seek` et `startAt`, inspection ; corriger « modulo la durée en boucle ». `threads.md` : le thread du son. `ressources-cpu.md` : son en flux gardé compressé. `scripts-entites.md` : `seek`, `position`, position gardée au rechargement. `demo.md` : zone `stream`.
- `docs/debug-tools.md` : nouveaux champs de `sounds`.
- `docs/decisions.md` (son) : thread dédié plutôt que workers ou tick ; choix par durée ; flux caché derrière le périphérique ; points de boucle toujours en flux ; compressé en mémoire. Compléter la ligne sur les décodeurs (`SoundDecoder.stream`).
- `docs/limites.md` (« Son ») : retirer « Son déclaré refait au rechargement à chaud » ; ajouter les lignes de « Hors périmètre ».
- `docs/tests.md` : tests ajoutés ; plancher de couverture s'il monte.
- `licence.md` : la musique générée, à côté de `footstep*.wav`.
- `docs/current.md` : supprimer l'objectif « Lecture en flux ». Dans « Musique », garder ce qui reste à décider et y ajouter : jouer un flux fait par le code (le mélange des couches en est un), points de boucle donnés par la description d'une musique.
- `historia-vision-stone/docs/notes-moteur.md`, section « Son » à créer : musiques longues en OGG (lues en flux seules), étiquettes `LOOPSTART` et `LOOPLENGTH`, `seek`, « (moteur, branche `feature/sound-streaming`) ». `manques-moteur.md` était vide à la planification : rien à en supprimer.
- `CLAUDE.md` : rien.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Couches de musique, fondus entre morceaux, points de boucle donnés par une description : objectif « Musique » de `current.md`.
- Pages du manuel : objectif « Démo et manuel » de `current.md`.
- À noter dans `limites.md` (« Son ») à la fin : flux des WAV, MP3 et FLAC ; choix du flux par son ; points de boucle hors des étiquettes OGG ; fichier compressé lu depuis le disque plutôt que gardé en mémoire.

## Questions restantes
Une seule, matérielle : ffmpeg est-il installé (`ffmpeg -version`) ? Sans lui, le demander à l'utilisateur (`winget install Gyan.FFmpeg`) avant l'étape 1, qui a besoin de l'OGG de test avec étiquettes. Ne pas l'installer soi-même.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.6, effort `high` (contrat public durable, threads et OpenAL, positions exactes).
- Discussion A, étapes 5 à 8 : Sonnet 5.6, effort `medium` (extensions de modèles existants, démo, docs).
- Discussion B : Opus 5.6, effort `high` (relire un diff avec des threads et de la mémoire native).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/lecture-en-flux.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/sound-streaming`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur). `manual.py build` seulement si `manual/` ou un exemple a changé.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. Vérifications à la main prévues, dans `Sound2D`, zone `stream` :
  - la couture de la boucle ne s'entend pas (touche qui saute juste avant) ;
  - la musique continue pendant qu'on déplace la fenêtre sous Windows ;
  - elle continue pendant un changement de sortie audio (casque débranché) ;
  - pause, reprise et clic sur la barre tombent au bon endroit, sans claquement gênant.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/sound-streaming`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** : les huit étapes, un commit chacune (plus un commit `IDE:` pour le dictionnaire), sur `feature/sound-streaming`.

**Écarts au plan**
- ffmpeg n'est pas dans le `PATH`, et rien n'a été installé : `tools/generate_sounds.py` prend `--ffmpeg <chemin>`, donné avec celui de RomStation (2016, libvorbis). Les fichiers OGG se refont à l'identique avec lui.
- `SoundLoadInfo.Read(source, checkCancelled)` est public : un décodeur de jeu qui lit en flux obtient ainsi son décodage entier sans l'écrire deux fois.
- Inspection : `keptStreams`, `openStreams` et `streamUnderruns` ont une implémentation par défaut dans `ISoundDevice` (0) ; un périphérique écrit par un jeu n'a rien à ajouter.
- `SoundAccess.draw` (interne) s'appelle `played` : il rend aussi la donnée jouée.
- Démo : `voices` et `variants` passent à un texte de 16 px pour tenir à trois à côté de `formats`. Un clic sur la barre lance aussi la musique arrêtée, depuis cette position (`startAt`).
- Toutes les étapes ont été faites avec Opus 5.6.

**Vérifié**
- Suite complète (`mvn -o -q test`) : 4868 tests des quatre modules, aucun échec, 24 ignorés, sur le code de `c080eade` (seul ce plan a changé depuis). Compté dans les rapports de Surefire : le filtre de la console avait coupé la ligne finale de Maven.
- `python -m unittest discover -s tools/tests` : 211 tests passés.
- En jeu (`scenario.py`, `Sound2D`) : départ, saut avant la fin de boucle et retour au début de boucle (7,5 s lu à l'écran), clic, pause, boucle coupée puis musique finie et flux fermé ; aucun silence faute de données, aucune erreur ni WARNING ; `leakcheck Sound2D` : `no leak`.
- Couture : les échantillons d'un flux sont ceux d'un buffer, retour de boucle compris (`SoundStreamerTest`).

**Pas fait** : `manual.py build` (ni `manual/` ni exemple changé), `tools/analyse.py` et `tools/coverage.py` (plancher inchangé), rien d'écouté par une oreille.

**À vérifier à la main**, `Sound2D`, zone `stream` (M lance et arrête, U met en pause, T saute 2 s avant la fin de boucle, O coupe la boucle, clic sur la barre) :
- la couture de la boucle ne s'entend pas (M, puis T) ;
- la musique continue pendant qu'on déplace la fenêtre sous Windows ;
- elle continue pendant un changement de sortie audio (casque débranché) ;
- pause, reprise et clic sur la barre tombent au bon endroit, sans claquement gênant.
