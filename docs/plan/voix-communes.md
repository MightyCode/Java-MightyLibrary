# Voix communes

**Statut : validé** (2026-12-22). Premier objectif du point « Son » de `docs/current.md`.

## Pour démarrer
- Lire : `docs/current.md` (« Voix communes »), `docs/architecture/services.md` (« Son »), `docs/architecture/ressources-gpu.md` (ligne « Son »), `docs/bonnes-pratiques.md` points 7, 14 et 16, `docs/debug-tools.md` (lignes `sounds`), `docs/tests.md` (lignes `sounds/`).
- Branche de sujet : `feature/sound-voices`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Paquet `mightylib/src/main/java/io/github/mightycode/mightylib/sounds/` (`STABLE`) :
- `ISoundService` (contrat, service `mightylib:sound`), `OpenALSoundService` et `SilentSoundService` : deux implémentations complètes, chacune avec sa liste de sources ; `GainTree` et `GameTimeSounds` sont communs.
- `createSoundSource(SoundSourceCreationInfo)` : une source OpenAL par appel, sans plafond, `alGenSources` non vérifié ; `owned` + `release()` gardent la source après son arrêt.
- `playOnce(SoundData, nœud, volume)` : `OneShotPool` (16 voix, `EngineConfig.setOneShotSoundVoices`), sans hauteur, sans pause avec le jeu ; ne fait rien dans le service muet.
- `SilentSoundService` : un son non possédé finit au tick suivant, quelle que soit sa durée.
- `SoundData` ne garde pas sa durée (`SoundLoadInfo` donne canaux, fréquence, échantillons au chargement).
- `SceneManager.changeScene` n'appelle que `clearAwaitedSong()` : un son possédé en boucle continue si la scène ne le rend pas.
- Module Lua `sound.play(nom, nœud, volume)` : `EngineScriptModules.play`, par `playOnce`.
- Utilisateurs : démo (`Sound2D`, `Menu2D`, `LuaPlatformer2D`, `FallbacksZone`, `ServicesZone`), exemple `GameClock` du manuel, commandes `SoundsGenCom` et `ChangeSoundGainCom`, compteur de fuites `sound.ownedSources` (`SceneRunner.leakSnapshot`, `tools/scenario.py`). Aucun code de son dans Historia.
- Tests : `OneShotPoolTest`, `OpenALSoundServiceTest` (sortie `null`), `SilentSoundServiceTest`, `ScriptSoundModuleTest`, `HeadlessEngineTest`, `TwoEnginesHeadlessTest`.
- À réutiliser : `Resources.reference`/`release` (donnée tenue par un propriétaire), `Views` (vue courante), `SoundAccess` (contexte du thread), `OneShotPool.IVoices` (modèle du périphérique injecté).

Mesuré le 2026-12-22 sur la DLL du moteur (OpenAL Soft 1.25.2, Windows, source muette) :
- 256 sources allouables par contexte ; la suivante échoue.
- `alcReopenDeviceSOFT` vers le périphérique par défaut : `true`, environ 26 ms, son toujours en lecture à sa position (3,21 s avant, 3,25 s après). Vers un nom inconnu : `false`, le son continue.
- `ALC_SOFT_system_events` : périphérique par défaut changé, ajouté et retiré annoncés comme pris en charge en sortie. Le rappel peut venir d'un thread du système et ne peut appeler aucune fonction AL ni ALC (spécification).
- `alSourcePlay` sur une source qui joue la relance au début ; `AL_SEC_OFFSET` s'applique à une source qui joue ou en pause ; un décalage égal à la durée est refusé (`AL_INVALID_VALUE`).
- Non testé : un vrai débranchement de casque.

## Décisions
1. **Un son et une voix sont deux choses** : le son est un objet Java (position de lecture, volume, hauteur, priorité, état) ; la voix est un canal du périphérique, prêtée tant que le son s'entend. Un son arrêté ou en pause ne tient aucune voix.
2. **Un service, un périphérique injecté** : toute la logique est dans un service unique ; un petit contrat de périphérique (jouer un buffer sur une voix depuis une position, volume, hauteur, boucle, position dans l'espace, arrêter, fini ou non) a deux implémentations, OpenAL et muet. `ISoundService` reste remplaçable en entier par un jeu. Le muet simule le temps : un son y dure sa vraie durée, donc la logique se teste sans périphérique.
3. **Deux appels sur les mêmes voix** : `play(réglages)` rend un son à suivre, régler et rejouer ; `playOnce(…)` ne rend rien et n'alloue rien. `createSoundSource`, `owned` et `release()` disparaissent (rien à libérer).
4. **Un son sans voix** : en boucle, il devient virtuel (son temps avance) et revient à la bonne position ; court, il ne revient pas, mais son temps va au bout pour qui le suit, donc sa fin ne dépend pas du budget. Un réglage par son inverse ce choix (long dialogue).
5. **Voix cédée** : priorité `LOW`, `NORMAL` (défaut), `HIGH`, `ALWAYS` (jamais cédée) ; à niveau égal, le moins fort entendu, puis le plus ancien. Un son virtuel ne prend une voix que s'il est nettement plus fort (marge en constante), pour que deux sons proches ne s'échangent pas la voix à chaque tick. Noms plutôt qu'un entier : Unity et FMOD mettent la plus petite valeur au plus important, ce qui se lit à l'envers.
6. **Budget** : 32 voix par moteur, `EngineConfig.setSoundVoices` (remplace `setOneShotSoundVoices`). Sons virtuels sans plafond, un WARNING quand leur nombre ressemble à une fuite.
7. **Fin avec la scène** : un son appartient à la scène courante de la vue qui le lance (fenêtre secondaire comprise ; sans scène, au moteur) et s'arrête avec elle, en pause ou en attente compris. `acrossScenes()` le fait continuer : il tient alors ses données lui-même (`Resources.reference`, un propriétaire par son) jusqu'à sa fin ou son arrêt, car la scène suivante décharge les lots de la précédente. Cas à connaître : le clic d'un menu qui change de scène doit porter `acrossScenes()`. Ces sons sont les seuls qu'on puisse oublier : `leakcheck` les compte.
8. **Réglages** : `SoundSettings` remplace `SoundSourceCreationInfo` : enchaînable, réutilisable, copié à chaque lancement (`new SoundSettings("chime").node("music").loop().volume(0.3f).pitch(1.2f).priority(ESoundPriority.HIGH)`), et `play("chime")` pour le cas simple. Délai (`delay`), position, vitesse et `relative` y restent. `setProperty(AL_…)` disparaît (un réglage OpenAL serait perdu au changement de voix) ; la distance de référence devient un réglage du son. Le vocabulaire public est « volume » ; « gain » reste celui de l'arbre.
9. **Son pas encore chargé** : `play` attend en silence puis démarre au début ; `playOnce` l'abandonne (DEBUG) ; le bip de repli reste pour un son inconnu ou en échec. Exception, pour les sons, à la règle des placeholders de `decisions.md` (« aussi pendant le chargement »).
10. **Sortie audio qui change** : la sortie par défaut du système est suivie, par `ALC_SOFT_system_events` (rappel qui ne fait que lever un drapeau) et `ALC_SOFT_reopen_device` (au tick suivant, sur le thread du moteur). Les sons qu'OpenAL aurait arrêtés repartent de leur position, connue du moteur : pas besoin de l'extension expérimentale `AL_SOFTX_hold_on_disconnect`. Sans ces extensions : un WARNING à la perte du périphérique, le jeu continue sans son, rien n'est reconstruit.
11. **Pause du jeu** : tous les sons d'un nœud marqué la suivent, `playOnce` et scripts compris ; un son en pause rend sa voix ; un son lancé pendant la pause part quand même et le gel ne change rien (règles actuelles). La pause demandée par le jeu et celle du temps du jeu sont deux états séparés : la reprise du temps ne relance pas un son que le jeu a mis en pause.
12. **Volume entendu nul** (nœud coupé, fondu depuis 0) : le son suivi devient virtuel, court ou non, et reprend à sa position quand le volume remonte ; l'abandon d'un son court (décision 4) ne vaut que pour le manque de voix. `playOnce` à volume nul est ignoré.

## API visée
Noms à garder sauf conflit découvert ; tout dans `sounds`, concret `final`.
- `ISoundService` : `ISound play(String)`, `ISound play(SoundSettings)`, `void playOnce(SoundData, String nœud, float volume)`, `getListener()`, l'arbre de gains et `setNodeFollowsGameTime`/`nodeFollowsGameTime` inchangés, `getSounds()` (sons suivis non finis, lecture seule), `stopSoundsOf(Object owner)` (remplace `clearAwaitedSong`), `isSilent()`, et les nombres de l'inspection : voix du budget, voix prises, sons virtuels, sons abandonnés depuis le début.
- `ISound` (remplace `ISoundSource`) : réglages valides à tout moment, même en attente ou fini (`setVolume`, `setPitch` > 0, `setLoop`, `setRelative`, `setPosition`, `setSpeed`, `setReferenceDistance`) ; `play()` (reprend un son en pause, relance un son fini au début, sans effet sur un son qui joue), `restart()`, `pause()`, `stop()` ; `state()` = `ESoundState` (`WAITING`, `PLAYING`, `PAUSED`, `ENDED`), `isVirtual()`, `playedSeconds()`, `playsFallback()`, nom, nœud, volume propre et final.
- `SoundService` (`final`, `ISoundService`) : `new SoundService(resources, arbre, périphérique, budget)`.
- `ISoundDevice` (étend `ISoundBuffers`) : voix désignées par un indice ; `OpenALSoundDevice` et `SilentSoundDevice`. `terminate` et le contexte du thread y passent.
- `SoundData.duration()` : secondes, 0 tant que le fichier n'est pas lu.

## Étapes
Un commit chacune. La branche ne se fusionne pas avant l'étape 4 (les étapes 1 à 3 ajoutent des classes non branchées, package-private jusque-là) ; l'étape 5 peut se fusionner à part.

1. **Durée, réglages et périphérique muet.** `SoundData.duration()` (calculée dans `setSoundLoadInfo`, échangée par `swapContent`, repli compris) ; `ESoundPriority`, `ESoundState`, `SoundSettings` ; contrat `ISoundDevice` : nombre de voix obtenues pour un budget demandé, lancer un buffer sur une voix à une position avec boucle, volume, hauteur et réglages d'espace, modifier ces valeurs, arrêter, position lue, encore en lecture ou non, écouteur, avance du temps ; `SilentSoundDevice` : temps simulé à la hauteur du son, boucle, fin à la durée.
   - Tests : `SoundDataEstimateTest` ou un nouveau pour la durée (mono, stéréo, rechargement) ; `SoundSettingsTest` (copie, valeurs refusées : hauteur ≤ 0, volume négatif ou NaN) ; `SilentSoundDeviceTest` (fin à la durée, hauteur 2, boucle, départ au milieu).
2. **Voix et sons virtuels.** Cœur de `SoundService` : liste des sons, attribution des voix dans `lateUpdate`, `playOnce` par des enregistrements recyclés. Ordre d'un tick : pauses, délais, positions et fins lues sur le périphérique, volume entendu (calcul à un seul endroit), attribution, valeurs changées envoyées. La position d'un son avec voix est lue sur le périphérique, sinon avancée du temps réel × hauteur (modulo la durée en boucle). Marge de reprise 1,25, en constante. Tous les sons `ALWAYS` et plus de voix : le nouveau reste sans voix, WARNING une fois. WARNING une fois au-delà de 1 000 sons suivis. Voix refusée par le périphérique : budget réduit, WARNING.
   - Tests (`SoundVoicesTest`, périphérique muet et faux périphérique) : budget tenu ; ordre priorité, volume, âge ; pas d'échange entre deux sons proches ; boucle qui revient à sa position ; son court sans voix qui finit à l'heure ; réglage inverse ; volume nul puis remonté ; `ALWAYS` ; hauteur changée en lecture ; aucune allocation de `playOnce` ni d'un tick avec 500 sons (`Allocations`).
3. **Vie des sons.** Propriétaire pris de la vue courante (`Views.currentOrNull()`, scène courante du contexte), `stopSoundsOf`, `acrossScenes` et ses données tenues, attente du chargement, repli, buffer supprimé (rechargement à chaud : le son suivi attend puis reprend à sa position ; `playOnce` abandonné), pause avec le temps du jeu (remplace `GameTimeSounds`).
   - Tests (`SoundLifeTest`) : reprendre les cas de pause et de délai de `SilentSoundServiceTest` ; son fini puis rejoué ; son de scène arrêté, en pause ou en attente compris ; son `acrossScenes` dont le lot est déchargé, données rendues à sa fin ; pause du jeu et pause demandée indépendantes.
4. **OpenAL et bascule.** `OpenALSoundDevice` (ouverture, contexte du thread, buffers, voix, repris de `OpenALSoundService`), nouvel `ISoundService`, suppression de `OpenALSoundService`, `SilentSoundService`, leurs sources, `OneShotPool`, `GameTimeSounds`, `SoundSourceCreationInfo`, `ISoundSource`. À migrer : `EnginePlugin` (fabrique et repli), `Engine` (champ `openAL`, activation, ligne `sound` de `engines`), `SoundAccess`, `EngineConfig.setSoundVoices`, `SceneManager` (`stopSoundsOf` après `unloadByManager`, et à la fermeture d'un contexte et du moteur), `EngineScriptModules`, `SoundsGenCom` (voix prises / budget, virtuels, abandonnés, état et position de lecture de chaque son), `SceneRunner.leakSnapshot` et `tools/scenario.py` (compteur `sound.acrossScenes`), démo, exemple `GameClock`.
   - Le changement de scène n'arrête que les sons de la scène quittée (`clearAwaitedSong` oubliait les sons en attente de tous les contextes).
   - Démo : `chime.release()` disparaît de `Sound2D` et la musique de `LuaPlatformer2D` s'arrête avec sa scène ; le son de sélection de `Menu2D` reste un son de scène, sauf s'il accompagne un changement de scène.
   - Tests : `OpenALSoundDeviceTest` et `OpenALSoundServiceTest` repris sur la sortie `null` (deux moteurs, contexte rendu en cas d'échec, buffer détaché avant sa suppression, départ à une position, aucun WARNING) ; `ScriptSoundModuleTest`, `HeadlessEngineTest`, `TwoEnginesHeadlessTest`, `SoundOptionTest`, `ApiStatusTest`, `PublicFieldsTest` (cite `SoundSourceCreationInfo`), `PublicJavadocTest`.
   - En jeu : `scenario.py "scene Sound2D" wait-loaded "?sounds" "leakcheck Sound2D" "leakcheck LuaPlatformer2D"`.
5. **Sortie audio qui change.** Classe interne du processus sur le modèle de `GamepadConnections` : rappel `alcEventCallbackSOFT` (un seul par processus) installé par le premier périphérique, retiré après le dernier ; il ne fait que lever un drapeau par périphérique, sans aucun appel AL, ALC ni `Logger`. `OpenALSoundDevice` le lit au tick : plusieurs événements d'un même tick = une réouverture. `ALC_CONNECTED` relu une fois par seconde. Une voix finie bien avant la durée de son son est une voix perdue : le son redevient virtuel à sa dernière position, jamais « fini ». Réouverture refusée : WARNING une fois, nouvel essai au prochain événement.
   - Tests : faux périphérique (voix coupées en cours, sons repris à leur position ; réouverture refusée) ; réouverture réelle sur la sortie `null` si elle l'accepte.
6. **Démo.** Voir ci-dessous.
7. **Documents, vérifications finales, bilan.** Suite complète, `scenario.py`, `manual.py build`, couverture relevée si elle monte.

## Démo
Zone `voices` ajoutée à `Sound2D` (scène du groupe `GUI_SOUND` ; resserrer `formats` pour la place) : une touche ajoute des carillons en boucle au-delà du budget, une autre lance une rafale de sons courts, une autre met le temps du jeu en pause, un curseur règle la hauteur ; un texte donne voix prises, virtuels et abandonnés. Lire `demo/CLAUDE.md` avant (touches réservées) ; mettre à jour l'aide, la description de `DemoScenes` et `DemoScenesTest`. Le reste de la démo et la page du manuel du système viennent avec le dernier objectif du point « Son ».

## Documents à mettre à jour à la fin
- `docs/architecture/son.md` (nouveau, repris de la partie « Son » de `services.md`, qui n'en garde que le renvoi) et sa ligne dans `index.md` ; `ressources-cpu.md`, `ressources-gpu.md`, `scripts.md`, `structure.md`, `journal.md`, `kit-de-test.md` (noms de classes, compteur de fuites, durée réelle d'un son muet).
- `docs/decisions.md` : son et voix séparés, périphérique injecté, priorités nommées, son qui finit avec sa scène ; ligne des placeholders (exception des sons en chargement) ; exemple `SoundSourceCreationInfo` de la ligne des champs publics.
- `docs/debug-tools.md` : `sounds`, `leakcheck`, son muet. `docs/tests.md` : lignes `sounds/`.
- `docs/limites.md`, « Son » : choix de la sortie audio par le jeu (menu Options) ; jeu démarré sans aucun périphérique, muet jusqu'au redémarrage.
- `docs/current.md` : supprimer « Voix communes » ; corriger les constats des objectifs suivants que ce point a changés (`setProperty`, `Sound2D`) et la phrase « État présent » (`architecture/son.md`). `docs/futur-discussion.md` ligne 5 : noms de classes.
- Manuel (anglais, puis empreinte des pages françaises) : passages sur le son de `guides/game-time.md`, `guides/combat.md`, `guides/entity-scripts.md` ; description de `sound.play` (référence Lua générée).
- Historia, `docs/notes-moteur.md`, nouvelle section « Son » : une puce « (moteur, branche `feature/sound-voices`) ». `manques-moteur.md` était vide au 2026-12-22 : rien à retirer.
- À la fusion : supprimer ce plan (`/pr-ml`).

## Hors périmètre
- Portée, atténuation et panoramique : objectif « Son placé en 2D ». Ici, le volume entendu vaut volume × nœud × une atténuation de 1, calculée à un seul endroit, où la portée se branchera.
- Module Lua enrichi (`playAt`, hauteur) : objectif « Sons des entités, de Tiled et de Lua ». `sound.play` garde sa signature.
- Variantes, lecture en flux, musique : leurs objectifs.
- Hauteur qui suit l'échelle du temps : `limites.md`, section Temps.
- Choix de la sortie audio, son retrouvé après un démarrage sans périphérique : `limites.md`, « Son ».

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 5 : Opus 5.6, effort `high` (modèle durable, attribution des voix, contexte OpenAL par thread, bascule cassante).
- Discussion A, étapes 6 et 7 : Sonnet 5.6, effort `medium` (démo et documents).
- Discussion B : Opus 5.6, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/voix-communes.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/sound-voices`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. À vérifier à la main :
  - `Sound2D`, zone `voices` : aucun claquement ni saut audible quand des sons prennent et cèdent des voix, hauteur, pause et reprise ;
  - casque débranché puis rebranché, et sortie par défaut changée dans Windows, pendant que `Sound2D` joue : le son suit et reprend à sa position ;
  - `LuaPlatformer2D` : les bruitages s'arrêtent avec la pause, la musique continue, et rien ne joue plus après le retour au menu.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/sound-voices`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
Les étapes 1 à 7, un commit chacune (l'étape 7 en un commit de documents, avec ce bilan). État présent : `docs/architecture/son.md`.

### Écarts au plan et raison
- `SoundSettings.resumable(oui)` : nom du « réglage inverse » de la décision 4 (un son court qui revient, une boucle qui ne revient pas).
- Fichier attendu que rien ne charge : WARNING une fois par nom. Sans lui, un `play` au mauvais nom de lot attendrait sans fin et sans le dire.
- Voix refusée : le budget se réduit à l'ouverture des voix (WARNING) ; un lancement refusé ensuite par le périphérique finit le son (ERROR), sans réduire le budget.
- Voix coupée : la marge (0,25 s) compte aussi le temps réel écoulé depuis le tick précédent, pour qu'un tick long (chargement) ne passe pas pour une coupure.
- `ISoundDevice.isConnected()` ajouté au contrat : sans sortie, le service ne donne aucune voix et n'abandonne rien, le temps des sons avance.
- Zone `voices` : une quatrième touche (R) arrête les carillons ajoutés, pour entendre les voix rendues.
- Ligne `sound` de la commande `engines` : un service de son fourni par le jeu s'y affiche `silent` (seul le périphérique OpenAL du moteur est reconnu).
- Page française `guides/entity-scripts.md` : phrase corrigée, empreinte non remise. La page était déjà en retard sur l'anglaise (trajets, objets de la carte) ; une empreinte neuve la dirait à jour.
- Historia : note ajoutée à `docs/notes-moteur.md`, non commitée (le fichier avait déjà des changements en attente).

### Vérifié
Sur le commit `9be294c1` (étape 6), seuls des documents ayant changé ensuite :
- suite complète avec couverture (`python tools/coverage.py --check`) : bibliothèque 3 898 tests, kit 417, démo 279, exemples du manuel 51 ; 0 échec, 24 ignorés ; lignes 91,17 %. Plancher laissé à 90 : le CI mesure environ 0,2 point de moins, 91 n'y passerait pas ;
- en jeu (`scenario.py`) : `Sound2D`, 40 carillons demandés = 32 voix sur 32 et 9 virtuels ; rafale de 48 sons = 17 abandonnés ; pause du jeu = les carillons rendent leurs voix, le son placé continue ; `leakcheck Sound2D` et `leakcheck LuaPlatformer2D` sans fuite ; 0 erreur, 0 avertissement ; affichage de la scène vu sur une capture ;
- sortie `null` d'OpenAL Soft : réouverture réelle acceptée, la voix continue ;
- `python tools/manual.py build` (avec les documents finaux) et `python -m unittest discover -s tools/tests` (208 tests) : passent.

### À vérifier à la main
- `Sound2D`, zone `voices` (C ajoute des carillons, B lance une rafale, P met le temps du jeu en pause, R arrête les carillons, curseur de hauteur) : aucun claquement ni saut audible quand des sons prennent et cèdent des voix, ni au changement de hauteur, à la pause et à la reprise.
- Casque débranché puis rebranché, et sortie par défaut changée dans Windows, pendant que `Sound2D` joue : le son suit et reprend à sa position. Aucun vrai changement de sortie n'a été essayé : le rappel du système et la perte ne sont testés que par des faux, la réouverture que sur la sortie `null`.
- `LuaPlatformer2D` : les bruitages s'arrêtent avec la pause, la musique continue, et rien ne joue plus après le retour au menu.
