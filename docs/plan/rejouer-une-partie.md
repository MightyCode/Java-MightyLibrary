# Rejouer une vraie partie (`replay`)

**Statut** : décidé et implémenté en autonomie (l'utilisateur a donné carte blanche le 2026-12-29) ; les décisions ci-dessous sont à valider à la relecture. Branche `feature/replays`, depuis `dev`.

## Pourquoi
Un bug vu en jouant ne se reproduit pas : la graine ne suffit pas (`limites.md`, « Rejouer une vraie partie »), le delta d'un tick varie et les entrées sont perdues. Le moteur a déjà tout ce qu'il faut dessous : hasard par flux à algorithmes figés, physique arcade déterministe, entrées lues une fois au début du tick. Il manque l'enregistrement, la relecture, et la preuve que les deux parties sont les mêmes.

## Ce que ça donne
- La scène en cours est **toujours enregistrée** (mode debug), depuis son lancement : `replay save bug` après avoir vu le bug, pas avant.
- **Boîte noire** : une exception qui arrête le moteur écrit la prise ; la rejouer refait l'exception, sous débogueur si besoin.
- `replay play bug` rejoue à l'identique, à toute vitesse, jusqu'à un tick donné, et dit le **premier tick qui diverge** et ce qui diverge.
- Dans un test (`SceneRunner.replay`), un fichier `.replay` devient un test de non-régression.

## Décisions
1. **Unité = une prise** : une scène, de son lancement à sa fin (ou à maintenant). Un chargement dure un nombre de ticks variable ; une prise n'en contient aucun, et se rejoue sans ce qui l'a précédée.
2. **Entrées enregistrées au niveau des périphériques** (touches, texte, souris, manettes, actions simulées), pas des actions : liaisons, focus, écrans, GUI et console sont rejoués par leur vrai code. Une prise reste juste quand la logique au-dessus change.
3. **Durée réelle de chaque tick enregistrée** (nanosecondes), plutôt que des ticks fixes imposés au jeu : rien ne change pour un jeu qui n'enregistre pas.
4. **État d'avant la prise rendu** : flux du hasard et horloge du jeu (avant `init`, avant `launch`, au premier tick), partie en cours, options du joueur, joueurs des schémas.
5. **Une partie rejouée n'écrit rien chez le joueur** : ni sauvegarde, ni option, ni configuration, jusqu'à la scène suivante, même si la main est reprise.
6. **Contrôles** : à la fin de chaque tick, une empreinte par chose vérifiée (mondes d'entités, mondes arcade, flux du hasard hors effets et sons, horloge, caméra, et ce que le jeu ajoute). Une différence nomme la chose et le tick.
7. **Format à nous, binaire, compressé et versionné** : un tick sans changement coûte quelques octets.

## Étapes
1. Trame des périphériques (`inputs/DeviceFrame`), lecture et relecture dans clavier, souris, manettes, simulation.
2. Fichier (`replay/Replay`, `TapeTick`), empreintes (`StateHash`, `IReplayCheck`).
3. `Replays` dans le moteur : prise toujours en cours, relecture, moments d'une scène, données du joueur détachées, boîte noire.
4. Commande `replay`, réglage `EngineConfig.setReplayRecording`.
5. Kit de test (`SceneRunner`), audit de déterminisme des scènes de la démo.
6. Manuel, exemple, documents.

## Hors périmètre
Voir « Rejeux » dans `limites.md` à la fin : plusieurs scènes de suite, fenêtres secondaires, commandes du serveur de debug, retour en arrière.

## Bilan
Tout est fait, plus ce que les essais ont montré :
- **Dossier du joueur** : une scène qui lit sa partie sur le disque ne retrouvait pas la même au rejeu. Ce qu'elle lit est noté et rendu (`SeenFiles`).
- **Fenêtres d'une scène** (changement pour tous les jeux) : elles avançaient avant la scène qui les ouvre, d'un nombre de ticks variable ; elles commencent maintenant avec elle. Vu seulement dans le vrai jeu (`JavaPlatformer2D`), pas dans le kit.
- **Relecture par un sous-agent** : douze défauts, tous corrigés ou inscrits dans `limites.md` (écritures d'un worker, `ConfigData`).

Prouvé par les tests : chaque scène de la démo jouée au hasard puis rejouée sans différence ; un tirage par `Math.random` signalé au bon tick ; un crash rejoué au même tick dans une autre exécution ; la partie, les options et les fichiers du joueur intacts, même si le jeu est fermé pendant un rejeu.

À vérifier à la main (les vraies touches ne sont pas entendues par les tests) : `replay play` puis **Échap** : le rejeu s'arrête, le jeu ne reçoit pas cet Échap (pas de menu, pas de retour), et répond à nouveau ensuite.

Fusion avec les objets des sauvegardes (`feature/save-objects`) faite dans la branche : la partie d'un rejeu est lue comme celle d'un emplacement, conversions comprises.
