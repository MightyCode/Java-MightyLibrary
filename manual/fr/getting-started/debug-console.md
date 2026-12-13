---
translation_of: dea2ddfeb612
---

# Utiliser la console de debug

Sur cette page, vous ouvrez la console du moteur dans votre jeu et tapez quelques commandes. La console vous laisse
regarder à l'intérieur du jeu qui tourne (scènes, ressources, temps) et agir dessus, sans ajouter de code.

## L'activer

Votre jeu l'a déjà : `Main.createConfig` règle le mode `DEBUG`.

[[example:Main#console]]

En mode `DEBUG`, la console et toutes les commandes du moteur sont disponibles. En mode `RELEASE`, celui par défaut,
il n'y a pas de console : les joueurs de votre jeu n'ont pas les commandes de debug. Réglez `RELEASE`, ou retirez la
ligne, avant de partager votre jeu.

## L'ouvrir

Lancez le jeu (`mvn exec:java`) et appuyez sur la touche sous Échap, à gauche de 1 : `²` sur un clavier français,
`` ` `` sur un clavier américain. Un panneau s'ouvre en bas de la fenêtre, par-dessus le jeu. Appuyez de nouveau sur
la même touche, ou sur Échap, pour la fermer.

Tant que la console est ouverte, c'est elle qui reçoit le clavier : les flèches ne déplacent plus le carré.

## Taper des commandes

Tapez une commande et appuyez sur Entrée. Sa réponse s'écrit dans le panneau.

- `help` liste les commandes. `help stats` dit comment utiliser la commande `stats`.
- `stats` montre les temps de la dernière seconde (images et ticks par seconde, durée d'une image), les objets
  OpenGL vivants et la mémoire.
- `screenshot` enregistre l'image suivante en PNG, dans le dossier `data/screenshots/` du dossier d'où le jeu a été
  lancé.
- `problems` liste les erreurs et les avertissements du moteur depuis le démarrage : aucun, si votre jeu est juste.

Tab complète le nom d'une commande ou d'un argument ; appuyez deux fois pour voir les choix. Les flèches haut et bas
parcourent les commandes que vous avez tapées, y compris celles de vos sessions précédentes : la console les garde
dans le fichier `console-history.txt` du dossier du joueur (`data/` par défaut). `console history` liste les dernières,
`console history clear` les oublie. [[api:EngineConfig#setConsoleHistorySize]] règle combien sont gardées (1000 par
défaut, 0 pour aucune).

La page [Commands](../reference/commands.md) liste toutes les commandes du moteur, avec leurs arguments.

Suite : [partager votre jeu](share-your-game.md).
