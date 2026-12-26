---
translation_of: b77315aae769
---

# Du menu au résultat

Un petit jeu, c'est un menu, un tour à jouer, un résultat, puis de nouveau le menu. Le moteur a une pièce pour chacun ;
ce guide les assemble dans une seule scène, une pierre lancée dans le vent, et montre à quoi veiller là où elles se
rencontrent.

[[example:StoneThrow#phases]]

Les [phases](scheduling.md) disent où en est le jeu, une valeur d'un `enum` à la fois. Chaque menu est un
[[api:TextMenu]] mis à jour et dessiné dans sa seule phase : l'autre n'entend aucune touche. Le menu du résultat est remis
sur sa première entrée quand il s'ouvre, sinon il garderait le dernier choix.

## Une force dosée par la durée d'appui

[[example:StoneThrow#strength]]

- **Attendez un appui de cette phase.** La touche qui a validé *Play* est encore enfoncée quand le joueur commence à
  viser, et [[api:IInputs#heldTime|heldTime]] continue de compter depuis là. `charging` commence par un `inputPressed`.
- **Gardez la force tant que la touche est tenue.** Au tick du relâchement, la durée est déjà revenue à 0.
- **Oubliez la charge pendant une pause.** Cette durée est réelle : elle grandirait sous un menu de pause dessiné par la
  scène, et la force sauterait à la reprise. Sous un [écran](screens.md) elle repart de 0, mais une touche
  relâchée entre-temps n'est jamais vue relâchée. Si votre jeu a une pause, remettez `charging` à `false`.

La jauge à dessiner est `strength`, de 0 à 1 : une [[api:GaugeRenderer]] la prend telle quelle (voir
[Jauges](gauges.md)).

## Un indice pour le joueur qui ne fait rien

[[example:StoneThrow#hint]]

[[api:IInputManager#idleTime|idleTime()]] compte depuis la dernière entrée de la fenêtre, quoi que montre la scène.
Appelez [[api:IInputManager#resetIdleTime|resetIdleTime()]] quand l'attente commence, comme le fait `startToAim`. Un jeu
qui passe le tour après un temps plus long l'appelle aussi pendant une pause : un joueur parti au menu de pause ne doit pas
perdre son tour.

[[api:Text#setText|setText]] ne fait rien pour des mots déjà affichés : la scène les donne donc à chaque tick.

## La même partie, encore

[[example:StoneThrow#seed]]

Ce qui compte pour le jeu est tiré de [`random().game()`](random.md). Remettre la graine remet ces tirages à leur début :
*Same wind again* redonne le même vent. La graine suivante est elle-même tirée, donc toute une soirée se rejoue à partir de
la première.

Affiché à l'écran, ce numéro permet à deux joueurs de comparer la même partie.

## Voir aussi

- [Menus de textes](text-menus.md) : entrées désactivées ou cachées, sons, menu lu par un seul joueur.
- [Tenir un bouton, personne ne joue](hold-and-idle.md) : tenir pour confirmer, revenir au titre.
- [Tirages au hasard](random.md) : un flux par usage, sauvegardes, tests qui rejouent une partie.
- [Fonds qui défilent](scrolling-backgrounds.md) : des nuages à la vitesse du vent.
- [Plusieurs joueurs sur un écran](local-multiplayer.md) : un tour par joueur, chacun avec son périphérique.
