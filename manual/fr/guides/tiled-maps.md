---
translation_of: 32189b5317b3
---

# Cartes Tiled

[Tiled](https://www.mapeditor.org/) dessine les salles de votre jeu : des calques de tuiles, des objets posés dessus,
des propriétés écrites dans l'éditeur. Le moteur lit ses fichiers JSON tels qu'ils sont enregistrés, cartes (`.tmj`),
tilesets (`.tsj`), modèles d'objets (`.tj`) et projet (`.tiled-project`), dans son propre modèle de cartes : la même
[[api:TileMap]] quel que soit l'éditeur, pour que le dessin, la physique et votre code ne dépendent jamais de Tiled.

!!! note "Expérimental"
    Les packages `resources.map` et `resources.map.tiled` sont expérimentaux : leur API peut encore changer.

## Lire les fichiers de Tiled

Le plugin de votre jeu enregistre les loaders des cartes et des tilesets, puis les lecteurs de Tiled :

[[example:TiledRoom#plugin]]

[[api:Tiled#register|Tiled.register]] ajoute un lecteur pour chaque extension de Tiled : une carte enregistrée sous
`room.tmj` est alors une [[api:TileMap]] nommée `room`, chargée comme toute ressource, dessinée par un
[[api:SlicedTileMapRenderer]] :

[[example:TiledRoom#load]]

Un fichier de Tiled nomme les autres par un chemin relatif à lui-même (`"image": "../textures/tiles/room.png"`,
`"source": "room.tsj"`). Le moteur les trouve par ce chemin dans les sources de ressources : les dossiers que vous
utilisez dans Tiled restent valables dans le jeu, et dans un mod qui remplace l'un d'eux. L'image d'un tileset est une
texture du jeu : déclarez-la dans `textures.json`, avec `"qualityType": "pixelart"` pour du pixel art. Une carte, un
tileset et une texture sont nommés par leur nom de fichier sans extension : deux fichiers de même nom dans des dossiers
différents entrent en collision, donnez-leur des noms distincts.

Le lecteur refuse ce que le moteur ne sait pas dessiner : une carte qui n'est pas orthogonale, une carte infinie, des
données compressées par zstd, un numéro de tuile qu'aucun tileset ne contient. Une carte refusée échoue au chargement
avec un message qui nomme le fichier et la cause. Enregistrez vos cartes au format JSON, en encodage CSV ou base64
(zlib et gzip sont lus).

## Calques et tranches

Les calques de la carte gardent leur ordre : [[api:TileMap#layers()|layers()]] liste les calques de tuiles
([[api:TileLayer]]) et les calques d'objets ([[api:ObjectLayer]]) du fond vers l'avant ; les groupes de Tiled sont
aplatis, leur visibilité appliquée à leurs calques. Les tuiles gardent leurs retournements et leurs rotations.

Vos sprites vont entre les calques : le joueur marche devant le décor et derrière l'herbe. Le moteur coupe les calques
de tuiles en *tranches* : les calques de tuiles consécutifs entre deux calques d'objets. Dessinez chaque tranche, et vos
sprites après la tranche de leur calque d'objets :

[[example:TiledRoom#display]]

Ici le calque `Ground` est la tranche 0, le calque d'objets `Objects` la suit, et le calque `Front` est la tranche 1 :
le joueur est dessiné sous `Front`. [[api:TileMap#slices()|slices()]] donne chaque [[api:TileMapSlice]] avec son
premier et son dernier calque : le code trouve la place d'un calque d'objets sans connaître la carte. Un calque de
tuiles caché n'est pas dessiné.

Les animations de tuiles faites dans Tiled jouent sur la carte, retournées ou tournées comme la tuile.

## Objets et propriétés

Un calque d'objets contient des [[api:MapObject]] : un nom, une classe (la *Class* de Tiled), une forme (rectangle,
ellipse, point, polygone, polyligne, tuile), une position en pixels et ses propriétés. Trouvez-les par leur nom ou leur
classe :

[[example:TiledRoom#objects]]

Un objet tuile (une caisse posée comme tuile) a pour position son coin haut gauche, comme les autres formes, quel que
soit l'*alignement des objets* de son tileset, et garde sa tuile ([[api:MapObject#tileSet()|tileSet()]],
[[api:MapObject#tileId()|tileId()]]) pour la dessiner.

[[api:MapProperties]] contient les propriétés de la carte, d'un calque, d'un objet ou d'une tuile, lues par
[[api:MapProperties#getBool|getBool]], [[api:MapProperties#getInt|getInt]],
[[api:MapProperties#getFloat|getFloat]] et [[api:MapProperties#getString|getString]] avec une valeur par défaut.

## Projet, classes et modèles

Tiled n'écrit dans un fichier que les valeurs qui diffèrent de leur classe : une propriété laissée à sa valeur par
défaut est absente. Donnez les projets de votre jeu à [[api:Tiled#register|Tiled.register]], et le lecteur complète
chaque élément par les valeurs de sa classe :

[[example:room.tiled-project]]

Avec ce projet, toute tuile de classe `Block` a `Solid` à vrai, même si le tileset ne l'écrit pas. Plusieurs projets
sont fusionnés dans leur ordre, le dernier l'emporte : un mod ajoute ses propres classes. Les énumérations sont lues
comme leurs valeurs, écrites en chaînes ou en nombres. Un objet fait d'un modèle (`.tj`) prend les valeurs du modèle,
puis les siennes.

## Collisions depuis les tuiles

La physique arcade lit sa grille dans les calques de tuiles : [[api:TileMapArcadeGrid#ofTileRule|ofTileRule]] donne à
chaque case le genre que votre règle choisit d'après les propriétés de sa tuile :

[[example:TiledRoom#rule]]

[[example:TiledRoom#grid]]

Les zones dessinées sur une tuile dans l'éditeur de collisions de Tiled sont ses boîtes : une demi-tuile ne bloque que
sa moitié basse, une planche de quelques pixels d'épaisseur est une plateforme traversable fine. Une tuile sans zone
bloque toute sa case. Une ellipse ou un polygone bloque par sa boîte englobante, avec un avertissement ; une zone tournée
est ignorée. Avec plusieurs calques, le premier calque dont la case contient une tuile donne le genre. Voir
[Physique arcade](arcade-physics.md) pour les corps qui se déplacent sur cette grille.

## Vérifier une carte en jeu

En mode debug, la commande `map` montre ce que le moteur a lu :

| Commande | Effet |
|---|---|
| `map info room` | taille, calques dans leur ordre et leur genre, tranches, tilesets, objets |
| `map objects room --layer 2` | chaque objet d'un calque : id, nom, classe, forme, position |
| `map tile room 4 6` | la tuile de chaque calque à une case, ses propriétés et ses zones |

## Pas encore lu

Les calques d'image et les objets texte sont ignorés avec un avertissement. L'opacité, le décalage, la teinte et la
parallaxe d'un calque sont gardés dans le modèle mais pas dessinés. Les mondes (`.world`), les cartes infinies et les
orientations isométrique ou hexagonale ne sont pas lus.

## Voir aussi

- [Physique arcade](arcade-physics.md) : les corps qui se déplacent sur la grille des tuiles.
- [Affichage au pixel près](pixel-perfect-display.md) : la résolution virtuelle et les pixels par unité d'un jeu en
  tuiles.
- [Caméra qui suit](follow-camera.md) : une caméra bornée à la salle.
