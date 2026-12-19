---
translation_of: 3eb1778b80c8
---

# Tester votre jeu

Sur cette page, vous écrivez un test qui lance la scène du jeu, appuie sur une touche et vérifie ce qui s'est passé,
puis vous le lancez avec Maven. Un tel test attrape une scène qui ne démarre plus, ou une commande du joueur qui ne
marche plus, sans jouer au jeu à la main.

## Le test

Créez `src/test/java/com/example/coins/CoinSceneTest.java` :

[[example:CoinSceneTest]]

L'annotation [[api:MightySceneTest]] vient du kit de test du moteur, que le pom parent ajoute à vos tests. Elle
démarre le moteur avec les réglages que donne `config` (ici ceux de votre jeu, par `Main.createConfig`), dans une
fenêtre cachée : aucune fenêtre n'apparaît pendant les tests. Chaque méthode de test reçoit un [[api:SceneRunner]],
qui pilote le jeu :

- `start(CoinScene::new)` passe à votre scène, et `untilLoaded()` attend qu'elle soit lancée ;
- `key(GLFW_KEY_RIGHT, 10)` maintient la flèche droite pendant les 10 ticks suivants, et `frames(10)` fait tourner
  10 ticks et images du jeu ;
- `scene()` est la scène courante, ici votre `CoinScene`.

Le temps du jeu est piloté par le test, pas par l'horloge de la machine : chaque tick dure autant, et le test donne le
même résultat sur une machine rapide et sur une lente. Chaque test commence sur une scène vide, sans touche maintenue
et avec le temps du jeu à sa vitesse normale, quoi qu'ait laissé le test précédent (une pause, un ralenti). Le test
lit la position du joueur par `playerPosition()`, une méthode sans `public` : le test est dans le même package que la
scène, il peut donc l'appeler, et le reste de votre jeu non.

Le kit vérifie aussi le moteur pour vous : le test échoue quand le moteur écrit une erreur dans son journal, ou quand
la scène laisse un objet OpenGL derrière elle une fois terminée (une fuite).

## Lancer les tests

```bash
mvn test
```

Maven compile le jeu et son test, puis le lance : `Tests run: 1, Failures: 0`. Sur une machine sans écran ou sans
OpenGL 3.3 (certains serveurs de construction), le test est ignoré à la place, avec la raison.

Suite : [utiliser la console de debug](debug-console.md).
