---
translation_of: a546f7a43f4f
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
([[api:TileLayer]]), les calques d'objets ([[api:ObjectLayer]]) et les calques d'image ([[api:ImageLayer]]) du fond
vers l'avant ; les groupes de Tiled sont aplatis, leur visibilité, leur opacité, leur teinte, leur décalage et leur
parallaxe appliqués à leurs calques. Les tuiles gardent leurs retournements et leurs rotations.

Vos sprites vont entre les calques : le joueur marche devant le décor et derrière l'herbe. Le moteur coupe la carte en
*tranches* : les calques de tuiles consécutifs entre deux calques d'objets. Dessinez chaque tranche, et vos sprites
après la tranche de leur calque d'objets :

[[example:TiledRoom#display]]

Ici le calque `Ground` est la tranche 0, le calque d'objets `Objects` la suit, et le calque `Front` est la tranche 1 :
le joueur est dessiné sous `Front`. [[api:TileMap#slices()|slices()]] donne chaque [[api:TileMapSlice]] avec son
premier et son dernier calque : le code trouve la place d'un calque d'objets sans connaître la carte. Un calque caché
n'est pas dessiné.

Une tranche est dessinée d'un coup, ses calques ont donc le même aspect : un calque dont l'opacité, la teinte, le
décalage, la parallaxe ou la réception de la lumière diffère de celui d'en dessous commence une nouvelle tranche, et un
calque d'image est une tranche à lui seul. Les numéros des tranches changent alors quand vous réglez un tel attribut
dans Tiled : cherchez une tranche par le nom de son calque plutôt que par un numéro écrit dans le code.

[[example:ParallaxRoom#slice]]

Les animations de tuiles faites dans Tiled jouent sur la carte, retournées ou tournées comme la tuile.

## Fonds et premiers plans

[[api:SlicedTileMapRenderer]] dessine chaque calque comme l'éditeur le montre : son opacité, sa teinte, son décalage et
sa parallaxe. Une salle avec un ciel, des collines et un mur au premier plan ne demande pas plus de code qu'une salle
sans eux :

[[example:ParallaxRoom#display]]

Le *facteur de parallaxe* d'un calque dit à quelle vitesse il défile quand la caméra bouge : 1 aussi vite que la salle,
0,5 deux fois moins vite, 0 reste fixe à l'écran, plus de 1 passe plus vite que la salle, pour un premier plan. Le
calque est là où Tiled le montre quand le centre de la vue est sur l'*origine de la parallaxe* de la carte (ses
propriétés ; le coin haut gauche par défaut) : placez l'origine là où la caméra commence, et le fond que vous voyez dans
l'éditeur est celui que le joueur voit en premier. L'origine suit la position de la carte : des salles placées côte à
côte gardent chacune leur fond. Avec une caméra qui arrondit sa vue au pixel
([Affichage au pixel près](pixel-perfect-display.md)), un calque en parallaxe est lui aussi placé sur des pixels entiers
de l'écran, et ne tremble pas pendant que la caméra bouge.

Un calque d'image dessine une texture du jeu : déclarez son image dans `textures.json`, comme celle d'un tileset (une
image non déclarée est laissée de côté, avec un avertissement). *Répéter X* et *Répéter Y* remplissent la vue de copies,
où que la caméra aille. Ses pixels sont ceux de la carte : une image aussi haute que la salle la couvre.

### Estomper un calque en jeu

[[api:SlicedTileMapRenderer#setOpacity|setOpacity]] et [[api:SlicedTileMapRenderer#setTint|setTint]] changent une
tranche en jeu, multipliées par l'opacité et la teinte de Tiled. Ici, le mur du premier plan s'estompe tant que le
joueur est derrière lui :

[[example:ParallaxRoom#fade]]

L'opacité s'applique à chaque calque de la tranche, pas à la tranche entière : là où deux calques se recouvrent, celui
du dessous se voit à travers. Pour ouvrir plutôt un trou autour du joueur, voir [Zones de découpe](cutout-zones.md).

### La lumière sur un calque

Dans une scène avec un [éclairage 2D](lighting-2d.md#what-receives-the-light), la propriété `LightReception` d'un calque,
une chaîne, dit ce qu'il reçoit : `FULL`, `AMBIENT`, `NONE` ou `INHERIT`, les noms de [[api:ELightReception2D]]. Donnez
`AMBIENT` à un fond en parallaxe : la lumière d'une torche glisserait sur lui, puisqu'il ne bouge pas avec la salle.
[[api:SlicedTileMapRenderer#setLightReception(int,ELightReception2D)|setLightReception(tranche, réception)]] l'emporte
sur la propriété.

### Ce que ces attributs ne changent pas

- **Les collisions** : la grille de la physique lit les tuiles là où elles sont dans la carte, et avertit quand son
  calque a un décalage ou une parallaxe. Gardez les tuiles solides dans un calque qui n'en a pas.
- **Les objets** : les attributs d'un calque d'objets sont gardés ([[api:MapLayer#opacity()|opacity()]],
  [[api:MapLayer#parallaxX()|parallaxX()]]…) avec un avertissement, mais c'est votre jeu qui dessine les objets :
  appliquez-les là si vous en avez besoin.
- **Les renderers par catégorie** : [[api:LayersTileMapRenderer]] et [[api:TileMapRenderer]] dessinent plusieurs calques
  à la fois, sans ces attributs, et le disent une fois.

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

Une propriété de type liste (Tiled 1.12) est une [[api:MapPropertyList]] ([[api:MapProperties#getList|getList]]) : des
valeurs sans nom, de tout type, lues par indice avec les mêmes accesseurs et une valeur par défaut pour un indice hors
de la liste. Ses éléments peuvent être des classes du projet, complétées par leurs valeurs par défaut, ou des listes.
Une liste de seuls objets relie les entités de ses objets ([Entités](entities.md#signals)).

Le jeu d'animations du tileset de chaque objet tuile est chargé avec la carte, pour que son entité puisse être dessinée
par sa tuile ([Animations](animations.md)).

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
est ignorée. Avec plusieurs calques, le premier calque dont la case contient une tuile donne le genre. La taille d'une
case est en pixels du monde de physique : quand la carte et le monde n'ont pas les mêmes pixels par unité,
[[api:TileMapArcadeGrid#CellSizeOf|CellSizeOf]] la donne (voir [Unités du monde](world-units.md)). Voir
[Physique arcade](arcade-physics.md) pour les corps qui se déplacent sur cette grille.

## Vérifier une carte en jeu

En mode debug, la commande `map` montre ce que le moteur a lu :

| Commande | Effet |
|---|---|
| `map info room` | taille, calques dans leur ordre et leur genre, tranches et leurs attributs, tilesets, objets |
| `map objects room --layer 2` | chaque objet d'un calque : id, nom, classe, forme, position |
| `map tile room 4 6` | la tuile de chaque calque à une case, ses propriétés et ses zones |

## Pas encore lu

Les objets texte sont ignorés avec un avertissement, comme la *couleur transparente* d'une image (utilisez l'alpha de
l'image). Le mode de fusion d'un calque n'est pas lu. Les cartes infinies et les orientations isométrique ou hexagonale
ne sont pas lues non plus. Les mondes (`.world`) sont lus : voir [Mondes de cartes](map-world.md).

## Voir aussi

- [Physique arcade](arcade-physics.md) : les corps qui se déplacent sur la grille des tuiles.
- [Affichage au pixel près](pixel-perfect-display.md) : la résolution virtuelle et les pixels par unité d'un jeu en
  tuiles.
- [Caméra qui suit](follow-camera.md) : une caméra bornée à la salle.
- [Mondes de cartes](map-world.md) : les salles placées côte à côte, la suivante chargée à l'avance.
