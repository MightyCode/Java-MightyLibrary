---
title: Accueil
translation_of: 287fdb1cbc10
---

# MightyLibrary

MightyLibrary est une bibliothèque Java 11 pour faire des jeux et des logiciels interactifs. Elle ouvre des fenêtres,
fait tourner des scènes, charge les ressources en arrière-plan, dessine en 2D (sprites, cartes de tuiles, texte,
formes vectorielles, interface), lit le clavier, la souris et les manettes, joue des sons, et fournit une console de
debug. Elle repose sur LWJGL (OpenGL 3.3, GLFW, OpenAL).

La 2D passe d'abord. Le rendu 3D existe (meshes, modèles, lumières) mais avance plus lentement.

!!! note "En cours d'écriture"
    Ce manuel est en cours d'écriture. Chaque section ci-dessous dit ce qu'elle contiendra.

## Comment le moteur est construit

Le moteur propose trois choses ensemble :

- **Des classes de base simples**, sans hypothèse sur un jeu précis. Vous en héritez pour faire ce que vous voulez.
- **Des implémentations prêtes à l'emploi** de ces classes pour les cas courants. Vous les utilisez telles quelles,
  ou vous en réutilisez une partie.
- **L'injection** : vous donnez au moteur votre propre implémentation à la place de celle par défaut.

Vous avez donc deux façons de travailler. Utiliser les classes déjà implémentées : quelques lignes ouvrent une
fenêtre, dessinent et lisent une entrée, et les valeurs par défaut suffisent. Ou, pour aller plus loin, hériter des
classes de base et injecter vos propres implémentations. La porte reste ouverte au remplacement de presque tout.

## Une première scène

Une scène est ce que le moteur fait tourner et dessine. Vous héritez de [[api:Scene]] : `launch` crée ce que la scène
montre une fois ses ressources chargées, `update` le fait bouger à chaque tick, `display` le dessine à chaque image.
Celle-ci fait tourner un carré :

[[example:HelloScene2D#scene]]

Votre jeu la lance avec [[api:EngineConfig#setStartScene]] ; [Premiers pas](getting-started/index.md) vous guide à
travers un jeu complet.

## Où aller

| Vous voulez…                                                  | Lisez                                            |
|---------------------------------------------------------------|--------------------------------------------------|
| faire votre premier jeu avec la bibliothèque                  | [Premiers pas](getting-started/index.md)         |
| comprendre comment le moteur fonctionne, et pourquoi          | [Concepts](concepts/index.md)                    |
| faire une tâche précise                                       | [Guides](guides/index.md)                        |
| remplacer ou étendre une partie du moteur                     | [Extension](extending/index.md)                  |
| copier une solution courte à un problème courant              | [Recettes](recipes/index.md)                     |
| chercher une classe, une commande ou une scène de la démo     | [Référence](reference/index.md)                  |
