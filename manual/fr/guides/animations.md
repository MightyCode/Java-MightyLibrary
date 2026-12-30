---
translation_of: 5bfa0a219491
---

# Animations

Un personnage marche, donne un coup d'épée, prend un coup : chacun de ces mouvements est un *clip*, une suite de frames
découpées dans une même planche. Le moteur lit les clips d'un personnage dans un fichier (l'export d'Aseprite, ou son
propre format JSON), les joue dans tous les sens, prévient votre code quand une frame annonce qu'il se passe quelque
chose (« step », « hit »), et donne les points et les boîtes dessinés sur les frames (la main, la lame de l'épée) là où
le personnage se tient dans le monde. Une petite machine à états choisit le clip joué.

## Un exemple minimal

Le chevalier de cette page est dessiné dans Aseprite et exporté avec sa planche. Ses clips sont joués par un
[[api:Animator]] ; un écouteur reçoit les événements de leurs frames :

[[example:KnightAnimations#listener]]

Une machine à états choisit le clip d'après l'état de votre jeu : marcher tant qu'une flèche est tenue, attaquer sur
une touche, revenir au repos à la fin de l'attaque.

[[example:KnightAnimations#machine]]

À chaque tick, la machine choisit d'abord, puis l'animateur avance : un clip entré pendant ce tick envoie les
événements de sa première frame dans le même tick.

[[example:KnightAnimations#tick]]

## Le jeu d'animations d'un personnage

Un [[api:AnimationSetData]] est une ressource : une texture et ses clips nommés ([[api:AnimationClip]]). Chaque frame a
un rectangle dans la planche, une durée en secondes et une *origine*, le pixel de la frame placé à la position du
renderer (en général les pieds du personnage). Une frame porte aussi des *points* et des *boîtes* nommés, en pixels
depuis son origine, et des *événements*. Le fichier est lu par le lecteur de son extension : un jeu peut ajouter son
propre format.

Chargez un jeu d'animations comme toute ressource, par son nom (le nom du fichier sans son extension) :
`resources().getResource(AnimationSetData.class, "knight")`. Pendant son chargement, l'animateur joue un clip de repli :
une scène ne l'attend jamais. Un jeu modifié sur le disque est rechargé sur place : un clip qui garde son nom garde sa
frame.

### Exporter depuis Aseprite

!!! note "Expérimental"
    Le lecteur d'Aseprite (package `resources.animation.aseprite`) est expérimental : son API peut encore changer.

Dessinez dans Aseprite, puis exportez la planche et ses données en ligne de commande, dans le dossier `animations/` de
vos ressources :

```
aseprite -b knight.aseprite --sheet ../textures/knight.png --data knight.aseprite.json --format json-array --list-tags --list-slices --list-layers
```

Aseprite écrit dans `meta.image` le nom de la planche seul, sans son dossier. Le moteur cherche cette image à côté du
fichier JSON, puis la texture de vos ressources (déclarée dans `textures.json`) qui porte ce nom sans son extension :
ici `knight`. Un `meta.image` écrit à la main avec un dossier mène du fichier JSON à l'image. Dans Aseprite :

- chaque **tag** est un clip, avec son sens (avant, arrière, aller-retour) et son nombre de répétitions (sans
  répétition : il boucle). Comme dans Aseprite, la répétition d'un tag aller-retour compte chaque trajet : 2 joue
  l'aller et le retour, 1 l'aller seul ;
- la slice nommée **`origin`** donne l'origine des frames : son pivot, sinon le milieu du bas de sa boîte ;
- toute autre **slice** est un point (elle a un pivot, ou aucune taille) ou une boîte, par son nom : `hand`, `hurt`,
  `hit`. Une clé de slice vaut de sa frame jusqu'à la clé suivante, comme dans Aseprite ;
- les **données utilisateur des cels** du calque nommé **`events`** sont les événements de leur frame, séparés par des
  virgules.

C'est l'export JSON qui est lu, pas le fichier `.aseprite` : le format de l'export est documenté et stable, et le jeu
n'a pas besoin d'Aseprite pour tourner.

### Le format du moteur

Sans Aseprite, écrivez un fichier `.anim` à la main :

```json
{
  "texture": "knight",
  "origin": [8, 16],
  "clips": {
    "idle": {
      "frames": [
        { "rect": [0, 0, 16, 16], "duration": 0.4 },
        { "rect": [16, 0, 16, 16], "duration": 0.4 }
      ]
    },
    "attack": {
      "direction": "forward",
      "repeat": 1,
      "frames": [
        { "rect": [96, 0, 16, 16], "duration": 0.12, "points": { "hand": [-4, -10] } },
        { "rect": [112, 0, 16, 16], "duration": 0.06, "events": ["swing"] },
        { "rect": [128, 0, 16, 16], "duration": 0.14, "boxes": { "hit": [3, -10, 5, 6] }, "events": ["hit"] }
      ]
    }
  }
}
```


`texture` est un nom de texture, ou le chemin d'une image relatif au fichier. Les points `[x, y]` et les boîtes
`[x, y, largeur, hauteur]` sont en pixels depuis l'origine, y vers le bas. `direction` vaut `forward`, `reverse`,
`pingpong` ou `pingpong_reverse` ; `repeat` à 0 ou absent boucle. Une erreur nomme le fichier et l'endroit
(`clips.attack.frames[2].duration`).

## Jouer

[[api:Animator#play(String)|play]] lance un clip par son nom ; le clip déjà joué continue, sauf si vous demandez de le
recommencer. [[api:Animator#playFor|playFor]] joue un clip en un temps donné (une attaque qui dure ce que le jeu
décide). [[api:Animator#show|show]] pose un clip à une frame (sa dernière par défaut) sans ses événements ni sa fin :
une porte trouvée ouverte quand le joueur revient est montrée ouverte, elle ne rejoue pas son ouverture.
Sur l'[[api:Animation]] en cours : [[api:Animation#setAnimationSpeed|setAnimationSpeed]] (négative : à l'envers depuis
la frame courante, un levier qu'on ramène ; un clip qui ne boucle pas finit au début de sa première frame),
[[api:Animation#setProgress(float)|setProgress]] (de 0 à 1, une jauge de charge qui pilote la frame) et
[[api:Animation#progress|progress]], [[api:Animation#isAnimationFinished|isAnimationFinished]] pour un clip qui ne
boucle pas.

Les événements de chaque frame franchie sont envoyés, même quand un long tick franchit plusieurs frames, puis
`onAnimationEnd` quand un clip qui ne boucle pas se termine. Ils sont envoyés pendant `update`, sur le thread du jeu :
l'écouteur peut changer de clip aussitôt.

## Teinte

[[api:Animation2DRenderer#setTint|setTint]] multiplie les frames par une couleur : vert quand le personnage est
empoisonné, sombre quand il est gelé. Le blanc les dessine inchangées. La teinte est la couleur des sommets du dessin
en lot : des personnages de teintes différentes sont toujours dessinés ensemble. Un produit ne fait qu'assombrir : pour
un éclair blanc, utilisez un flash.

## Flash

[[api:Animation2DRenderer#setFlash|setFlash]] mélange les frames vers une couleur, de 0 (inchangées) à 1 (la couleur
seule) : les parties sombres deviennent blanches aussi, et les parties transparentes le restent. Le flash vient après la
teinte et avant la lumière : un personnage touché dans le noir reste dans le noir. Comme la teinte, il ne coupe pas le
lot. Un [[api:RectangleRenderer]] texturé l'a aussi, et votre propre renderer peut implémenter [[api:IFlashable]].

Un flash dure. Dans un monde d'entités, un [[api:FlashComponent]] le tient dans le temps et le donne à chaque sprite et
à chaque animation de son entité :

[[example:KnightAnimations#flash]]

[[api:FlashComponent#play|play]] montre la couleur pendant une durée,
[[api:FlashComponent#blink(Color4f,float,float)|blink]] pendant la première moitié de chaque période, pour une durée ou
jusqu'à [[api:FlashComponent#stop|stop]]. Un nouveau flash remplace celui en cours. En Lua, une entité déclare
`flash = {}` dans ses composants, puis appelle `self.flash:play("#ffffff", 0.1)`.

Sans entités, gardez un [[api:SpriteFlash]] : mettez-le à jour à chaque tick, puis donnez-le à votre renderer avec
[[api:SpriteFlash#applyTo|applyTo]]. Son [[api:SpriteFlash#setCurve|setCurve]] estompe le flash au lieu de l'arrêter
d'un coup, et [[api:SpriteFlash#amount|amount]] permet de piloter autre chose avec lui, comme la couleur d'un texte.

## La machine à états

[[api:AnimationStateMachine]] sort les règles de votre update : chaque état joue un clip (par défaut le clip de son
nom), ses transitions sont des conditions vérifiées dans leur ordre, et [[api:AnimationStateMachine#any|any]] ajoute
une transition depuis tous les états, par priorité, vérifiée en premier. Un changement au plus par `update`. Un état
peut fixer une vitesse, un temps pour jouer son clip ([[api:AnimationStateMachine.State#playFor|playFor]]), et lancer
du code à l'entrée et à la sortie. [[api:AnimationStateMachine#force|force]] entre aussitôt dans un état (un coup reçu).

Les règles s'écrivent en Java, par des prédicats : les conditions sont vos propres champs, il n'y a donc aucune table
de paramètres à tenir à jour avec le jeu.

## Points et boîtes dans le monde

[[api:Animation2DRenderer#point(String,Vector2f)|point]] et [[api:Animation2DRenderer#box(String,Vector4f)|box]]
donnent un point ou une boîte de la frame en cours en unités du monde, là où le renderer la dessine : mise à l'échelle,
retournée, aux pixels par unité de sa texture. Ils rendent false quand la frame n'en a pas : la boîte `hit` n'existe
que dans les frames où l'épée frappe.

## Avec les entités

!!! note "Expérimental"
    Le package `entities` est expérimental : son API peut encore changer.

Un [[api:AnimationComponent]] dessine une animation à la place de son [[api:Entity]], met à jour sa machine à états
([[api:AnimationComponent#setStateMachine|setStateMachine]]) et son animateur au temps du monde, et donne les événements
aux composants de l'entité puis à l'entité : les accroches `onAnimationEvent` et `onAnimationEnd` (une qui lève une
exception retire l'entité), et un signal à l'entité elle-même quand
[[api:AnimationComponent#setSignalEvents|setSignalEvents]] est activé. Ses `point` et `box` placent d'abord le renderer
sur l'entité. [[api:AnimationComponent#setRemoveEntityWhenFinished|setRemoveEntityWhenFinished]] retire l'entité à la
fin de son clip : une fumée ou une étincelle jouée une fois.

[[example:KnightAnimations#entity]]

Pour un clip joué une fois, le monde fabrique l'entité à votre place :
[[api:EntityWorld#effect(AnimationSetData,String,float,float)|effect]]
joue un clip qui finit à un point du monde, l'origine de ses frames à ce point, puis retire l'entité et libère son
dessin. Il rend l'entité, et un [[api:EffectOptions]] change l'aspect de l'effet et où il va :

[[example:OneShotEffects#effect]]

`createdBy(entity)` met l'effet dans le groupe d'une entité, à sa couche et à sa profondeur : il part avec la salle. Un
effet va au bout de son clip même hors de la [zone active](entities.md). Un clip qui boucle, un clip absent du set ou un
set non chargé est refusé par une `IllegalArgumentException`.

## Débogage

La commande `anim` liste les jeux d'animations et leurs clips (`anim sets`), dit ce que joue une entité
(`anim entity knight` : clip, frame, progression, état, ses points et boîtes dans le monde), et dessine les points
(croix) et les boîtes des entités (`anim draw on`, une couleur par nom ; la scène appelle `EntityWorld.debugDraw`). Les
événements envoyés sont écrits dans le journal au niveau DEBUG.

## Voir aussi

- [Entités](entities.md) : le monde, les accroches et les signaux des entités.
- [Unités du monde](world-units.md) : les pixels par unité d'une texture, utilisés par les points et les boîtes.
- [Cartes Tiled](tiled-maps.md) : dessiner un personnage entre les calques d'une salle.
