---
translation_of: 180f602311c6
---

# Effets plein écran

Une salle qui rougit quand le danger approche, des bords sombres qui battent avec la musique, un éclair blanc, un flou
sous le menu. Un *effet plein écran* lit l'image que votre scène a dessinée et la réécrit, changée. Les effets d'une
scène forment une *chaîne* : chacun travaille sur le résultat du précédent.

!!! note "Expérimental"
    Le package `graphics.renderer._2D.screeneffect` est expérimental : son API peut encore changer.

## Une chaîne

[[example:AmbianceRoom#launch]]

[[api:Scene#enableScreenEffects2D|enableScreenEffects2D()]] donne à la scène sa [[api:ScreenEffects2D]], à partir de
`launch()` ; elle est supprimée avec la scène. Les effets s'appliquent dans l'ordre où vous les ajoutez, car l'ordre
change l'image : une vignette ajoutée avant un étalonnage est étalonnée aussi.

Une chaîne vide ne coûte rien, et un effet qui n'a rien à faire non plus : il est sauté tant qu'il est éteint
([[api:ScreenEffect2D#setEnabled|setEnabled]]), tant que son intensité est à 0 et tant que son shader se charge.

## Avant l'interface

[[example:AmbianceRoom#display]]

[[api:ScreenEffects2D#apply|apply()]] applique la chaîne à ce qui est déjà dessiné : ce que vous dessinez ensuite reste
net et garde ses couleurs. Appelez-la une fois par image, entre `setVirtualScene()` et `setAndDisplayRealScene()`. Sans
cet appel, la chaîne s'applique à la fin de la surface, interface comprise.

## Les effets du moteur

| Effet | Ce qu'il fait | Ses paramètres |
|---|---|---|
| [[api:ColorGradingEffect2D]] | remplace chaque couleur par celle d'une table | `lut` |
| [[api:VignetteEffect2D]] | assombrit les bords, ou les colore | `radius`, `softness`, `color` |
| [[api:ColorVeilEffect2D]] | mélange l'image vers une couleur ; un flash qui retombe seul | `color`, `amount` |
| [[api:BlurEffect2D]] | rend flou sur un rayon en pixels | `radius` |
| [[api:ShakeEffect2D]] | déplace toute l'image par un [[api:Shaking2D]] | `offset` |
| [[api:InvertEffect2D]] | montre le négatif | |

Chaque effet a aussi une `intensity`, de 0 à 1. Pour une option d'accessibilité, multipliez-la par le choix du joueur.

Les effets travaillent en pixels de la vue, à sa taille virtuelle : un flou de 4 pixels a le même aspect dans toutes les
fenêtres.

## Ambiances

[[example:AmbianceRoom#presets]]

Un [[api:ScreenEffectPreset]] donne des valeurs à des paramètres, trouvés par leur nom et celui de leur effet.
[[api:ScreenEffects2D#transitionTo|transitionTo]] passe en fondu des valeurs actuelles à celles du réglage ; 0 seconde
les applique aussitôt. Un paramètre que le réglage ne nomme pas garde sa valeur, et un nouveau réglage reprend un fondu
là où il en est. [[api:ScreenEffects2D#setCurve|setCurve]] choisit la courbe.

Une valeur peut aussi changer à chaque tick, à côté des réglages :

[[example:AmbianceRoom#update]]

Ne donnez pas le même paramètre à un réglage et à un tel code : le dernier qui écrit l'emporte. Ici les réglages ont le
rayon de la vignette, et le code son intensité.

Les fondus et les flashs suivent l'horloge du jeu : ils attendent pendant la pause.
[[api:ScreenEffects2D#setClock|setClock]] leur en donne une autre.

## Étalonner avec une table

Une table de couleurs est une image : une bande de tranches qui contient la couleur à montrer pour chaque couleur. Vous
la faites sans aucune formule :

1. Écrivez la bande neutre, qui ne change rien, avec la commande `effects neutral`.
2. Collez-la dans un coin d'une capture de votre jeu, dans un logiciel d'image.
3. Changez les couleurs de toute l'image jusqu'à ce qu'elle vous plaise (courbes, teinte, contraste : ni flou ni filtre
   local).
4. Découpez la bande, à sa place, et enregistrez-la en PNG.

Déclarez-la dans `textures.json` comme une donnée, avec un filtre linéaire, et chargez-la par un lot comme toute
texture :

[[example:assets/ambiance/textures/textures.json]]

Le moteur lit la taille dans la hauteur : 256 × 16, 1024 × 32. Une image d'autres proportions est refusée avec un
avertissement. Deux tables de même taille sont mélangées pendant un fondu ; de tailles différentes, la seconde remplace
aussitôt la première.

## Écrire votre propre effet

Un effet est une sous-classe de [[api:ScreenEffect2D]] et un shader de fragments :

[[example:AmbianceRoom#effect]]

Déclarez les paramètres dans le constructeur ou dans des champs, avec [[api:ScreenEffect2D#number|number]],
[[api:ScreenEffect2D#vector|vector]], [[api:ScreenEffect2D#color|color]] ou [[api:ScreenEffect2D#lut|lut]] : chacun a un
nom pour les réglages et l'uniform auquel il est envoyé. Ils passent alors en fondu, et les outils de debug les listent
et les changent comme ceux du moteur. Quatre accroches font le reste :

- [[api:ScreenEffect2D#passes|passes]] : combien de fois le shader tourne à cette image, chaque fois sur le résultat de
  la précédente (`mlPass` dit laquelle). 0 saute l'effet.
- [[api:ScreenEffect2D#update|update]] : à chaque tick. Ce qui bouge dans le temps bouge ici, jamais en dessinant.
- [[api:ScreenEffect2D#prepare|prepare]] : avant chaque passe.
- [[api:ScreenEffect2D#linear|linear]] : `true` pour travailler sur la lumière linéaire, comme un flou ; par défaut le
  shader voit les couleurs comme un logiciel d'image les montre.

Le shader inclut `utils/screenEffect.glsl` : `screenIn` lit l'image, `screenOut` écrit le résultat, et tous deux
convertissent les couleurs pour vous.

[[example:assets/ambiance/shaders/ambiance/heatHazeF.glsl]]

Il est lié au shader de sommets du moteur :

[[example:assets/ambiance/shaders/shaders.json]]

## Regarder pendant que le jeu tourne

La commande `effects` montre la chaîne, ses valeurs et son coût ; `effects effect blur off` éteint un effet,
`effects intensity grading 0.5` change la part que vous en voyez, `effects preset danger 2` applique à nouveau un réglage
que la scène a déjà utilisé. Chaque paramètre est aussi une [valeur réglable](tweak-values.md) du groupe
`screen_effects` : une fois changée, elle tient, quoi que donne le jeu, jusqu'à ce que vous la remettiez à son défaut. La
page [Commandes](../reference/commands.md) les a toutes.

## Voir aussi

- [Valeurs réglables](tweak-values.md) : trouver les bons nombres pendant que le jeu tourne.
- [Éclairage 2D et ombres](lighting-2d.md) : éclairer le monde avant que les effets changent son image.
- [Affichage au pixel près](pixel-perfect-display.md) : la taille virtuelle à laquelle les effets travaillent.
