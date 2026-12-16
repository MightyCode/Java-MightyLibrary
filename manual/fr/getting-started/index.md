---
translation_of: 5d5c3b001b47
---

# Premiers pas

Dans cette leçon, vous faites un petit jeu avec la bibliothèque, d'un dossier vide jusqu'à un jar que vous pouvez
partager. Vous suivez les pages dans l'ordre ; chacune finit par un lien vers la suivante.

Le jeu s'appelle **Coin Collector** : vous déplacez un carré avec les flèches et ramassez des pièces ; chaque pièce
ajoute un point au score affiché en haut à gauche. Il n'utilise que des formes et la police du moteur : aucun fichier
d'image ni de son.

La leçon a quatre étapes :

1. [Créer un jeu](create-a-game.md) : le projet, une scène, le clavier et le score.
2. [Tester votre jeu](test-your-game.md) : un test qui lance la scène dans une fenêtre cachée.
3. [Utiliser la console de debug](debug-console.md) : ouvrir la console dans le jeu et taper des commandes.
4. [Partager votre jeu](share-your-game.md) : un seul jar qui lance le jeu.

Le code que vous voyez est celui d'un vrai projet, `manual/getting-started/` dans le dépôt du moteur. La construction
du moteur le compile et lance son test : la leçon reste juste quand le moteur change.

## Ce qu'il vous faut

- Un **JDK 21** pour construire le moteur. Votre jeu, lui, se compile pour Java 11 et tourne sur Java 11 ou plus
  récent.
- **Maven** 3 (`mvn` dans votre chemin).
- **Git**, pour récupérer le moteur.
- Une carte graphique ou un pilote avec **OpenGL 3.3**.

## Récupérer le moteur

Votre jeu dépend du moteur par Maven. Clonez le dépôt du moteur et installez-le dans votre dépôt Maven local
(`~/.m2/repository`), où votre projet le trouve :

```bash
git clone https://github.com/MightyCode/Java-MightyLibrary.git
cd Java-MightyLibrary
mvn install -DskipTests
```

`-DskipTests` saute les tests du moteur : ils prennent quelques minutes et ouvrent des fenêtres cachées. Relancez la
même commande après avoir mis à jour le moteur (`git pull`), pour que votre jeu utilise la nouvelle version.

!!! note "En attendant la publication du moteur"
    Le moteur n'est pas encore sur un dépôt Maven public : vous le construisez donc vous-même. Une fois publié, votre
    projet le téléchargera comme toute autre dépendance et cette étape disparaîtra.

Suite : [créer un jeu](create-a-game.md).
