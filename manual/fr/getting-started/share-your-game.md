---
translation_of: 07ec5b3c553f
---

# Partager votre jeu

Sur cette page, vous construisez un seul jar qui contient votre jeu, le moteur et leurs bibliothèques, et vous le
lancez avec Java seul, comme le ferait un joueur.

## Passer en `RELEASE`

Avant de partager le jeu, retirez la console : dans `Main.createConfig`, remplacez `EEngineMode.DEBUG` par
`EEngineMode.RELEASE`, ou retirez l'appel à `setMode` (`RELEASE` est la valeur par défaut). Voir
[la page de la console](debug-console.md#lactiver).

## Construire le jar

```bash
mvn package
```

Maven lance les tests, puis écrit deux jars dans `target/` :

- `coin-collector-1.0-SNAPSHOT.jar` : vos classes seulement ;
- `coin-collector-1.0-SNAPSHOT-jar-with-dependencies.jar` : vos classes, le moteur et toutes les bibliothèques, avec
  la classe à lancer (`mightylib.mainClass`) écrite dedans. C'est celui que vous partagez.

Lancez-le depuis n'importe quel dossier :

```bash
java -jar target/coin-collector-1.0-SNAPSHOT-jar-with-dependencies.jar
```

Le joueur n'a besoin que de Java 11 ou plus récent. Le jeu écrit ses données (son journal, ses captures d'écran) dans
un dossier `data/` du dossier d'où il est lancé.

## Autres systèmes

Par défaut, le jar ne contient que les bibliothèques natives de votre système : un jar construit sous Windows tourne
sous Windows. Le profil `all-natives` y met celles de tous les systèmes que le moteur prend en charge (Windows, Linux
et macOS, x64 et ARM) : le même jar tourne partout, au prix d'un fichier plus gros :

```bash
mvn package -P all-natives
```

Sous macOS, GLFW a besoin du premier thread du programme : lancez le jar avec `java -XstartOnFirstThread -jar …`.
macOS n'est pas encore testé.

## Pour aller plus loin

Votre jeu marche, il est testé et il peut être partagé. Pour aller plus loin :

- [Concepts](../concepts/index.md) : comment le moteur fonctionne, et pourquoi.
- [Guides](../guides/index.md) : des tâches précises avec ce que le moteur fournit déjà.
- [Reference](../reference/index.md) : l'API, les commandes de la console.
