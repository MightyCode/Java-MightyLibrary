---
translation_of: c909bb0cfc1f
---

# Scripts d'entité

Un levier, une porte, un piège : la plupart des choses d'un niveau tiennent en quelques lignes de comportement qu'un
level designer veut changer sans reconstruire le jeu. Un [[api:ScriptComponent]] pilote une [[api:Entity]] par un
script Lua. Le script est un fichier de vos ressources, la carte le nomme, et l'entité n'a besoin ni de classe Java ni
de fabrique. Java et Lua se mêlent librement : un script peut piloter une entité faite par une fabrique Java, et une
entité Java peut parler à une entité scriptée.

!!! note "Expérimental"
    Le package `entities` est expérimental : son API peut encore changer.

## Un levier et une porte en Lua

Un script est un fichier sous `scripts/` qui rend une table : `scripts/lever.lua` est le script `lever`. La table est
le *type* des entités du script. Le moteur appelle les fonctions qu'elle définit, et chaque entité a sa propre table
`self` : deux leviers ne partagent jamais leur état.

[[example:lever.lua]]

[[example:door.lua]]

Le levier ne voit jamais la porte : il envoie un signal le long du lien `target` de son objet de carte, et la porte le
reçoit dans `onSignal`, après l'update, comme le ferait une entité Java ([Entités](entities.md#signals)).

## La carte nomme le script

Un objet dont la propriété texte `LuaScript` nomme un script devient une entité avec ce script. Donnez la propriété à
une classe de votre projet Tiled, et chaque objet de cette classe a son script. Ici la classe `ScriptedLever` donne
`LuaScript = lever` et `Kind = toggle`, et un objet remplace `Kind` par `once`.

[[example:LuaLevers#plugin]]

[[example:LuaLevers#world]]

Les scripts nommés par une carte sont des *dépendances* de la carte : ils sont chargés avant elle, sans être listés
dans un batch. Le même mécanisme sert vos propres propriétés :
[[api:EngineRegistry#mapResources|registry.mapResources()]] associe le nom d'une propriété à un type de ressource, et
le lecteur de la carte charge la ressource que nomme chaque objet.

Quand la classe de l'objet a aussi une fabrique Java, `spawnMap` ajoute le script après la fabrique, sauf si la
fabrique a ajouté elle-même un [[api:ScriptComponent]].

## Ce que voit un script

| Rappel | Quand |
|---|---|
| `init(self)` | une fois, quand toutes les entités de la carte sont dans le monde et leurs liens résolus |
| `update(self, dt)` | à chaque tick tant que l'entité est active ; `dt` en secondes |
| `draw(self)` | à chaque dessin du monde |
| `onSignal(self, name, value, sender)` | un signal envoyé à l'entité, par un lien ou par le bus |
| `onRemoved(self)` | l'entité quitte son monde |
| `onReload(self)` | une nouvelle version du script a été chargée, avant l'`update` suivant ([Changer un script pendant le jeu](#changer-un-script-pendant-le-jeu)) |

Le moteur n'appelle que les rappels que le script définit. Un script sans `update` ne coûte rien à chaque tick.
Envoyer un signal depuis `init` est une erreur : les autres entités de la carte n'ont peut-être pas encore exécuté leur
propre `init`.

Sur `self` :

- **ses propres champs**, libres : `self.on = true` ;
- **les méthodes des entités**, appelées avec `:` : `self:x()`, `self:y()`, `self:width()`, `self:height()`,
  `self:setPosition(x, y)`, `self:moveBy(dx, dy)`, `self:name()`, `self:id()`, `self:send(property, signal, value)`,
  `self:emit(signal, value)`, `self:publish(topic, value)`, `self:subscribe(topic)`, `self:unsubscribe(topic)`,
  `self:attachTo(carrier, offsetX, offsetY)`, `self:detach()`, `self:destroy()`, `self:removeForGood()`,
  `self:isAlive()`, et celles que votre jeu donne à ses classes d'entités (plus bas). Un script ne peut pas définir
  de champ portant l'un de ces noms, ni `props`, `saved` ou le nom d'un composant : il est refusé au chargement du
  script (à sa ligne pour une fonction), et une entité ne peut pas non plus les écrire, `rawset` compris ;
- **ses composants**, en sous-objets : `self.sprite` (`setVisible`, `isVisible`, `setFlipX`, `flipX`, `setColor`,
  `setOffset`) et `self.body` (`velocity`, `setVelocity`, `impulse`, `carrierVelocity`, `isOnGround`, `isOnWall`, `isOnCeiling`,
  `hasGroundAhead`, `isEmbedded`, `isInWorld`, `fits`, `setSolid`, `move`, `setCategory`, `setMask`, `inCategory`, `collidesWith`) quand l'entité a un [[api:SpriteComponent]] ou un
  [[api:ArcadeBodyComponent]], `nil` sinon : `self.body:setVelocity(4, 0)` ;
- **`self.props`** : les propriétés de l'objet de la carte, en lecture seule (une couleur est un entier `0xAARRGGBB`,
  une classe imbriquée une table). Une propriété de type objet donne l'entité qu'elle lie, relue à chaque accès : elle
  vaut `nil` dès que cette entité a quitté le monde ;
- **`self.saved`** : l'état persistant de l'entité ([Entités](entities.md#what-the-world-remembers)). Une lecture rend
  la valeur ou `nil`, une écriture l'enregistre aussitôt (booléens, entiers, nombres et chaînes ; `nil` la retire).
  Seule une entité de carte en a un.

Tout script lit aussi les modules du moteur : `log.info(message)` (et `debug`, `warn`, `error` : une ligne avec le
fichier, la ligne et l'entité), `input.held("game:jump")` (et `pressed`, `released` : une action du projet par son
identifiant complet), `entities.find(name)`, `entities.byScript(script)` et `entities.findIn(x, y, width, height)`
dans le monde de l'entité qui appelle, `physics.bodiesIn(x, y, width, height[, category...])` (les entités dont le
corps chevauche la zone, l'appelante exclue ; jusqu'à quatre noms de catégories, toutes sans eux) et
`physics.fits(x, y, width, height)` (aucune tuile solide dans la zone) dans son monde physique, `sound.play(name)` (un son chargé avec la scène, joué une fois et oublié, arrêté avec sa scène),
`camera.shake(seconds, amplitudeX[, amplitudeY])` et `camera.position()`, et en tête du fichier `tweaks` et
`commands` (plus bas). La page [Lua API](../reference/lua-api.md) (en anglais)
les liste tous avec leurs arguments ; `lua api` liste aussi ceux de votre jeu.

Les valeurs des signaux sont simples : `nil`, booléens, entiers, nombres, chaînes et entités. Une entité arrive dans
un script comme sa table, toujours la même, même pour une entité Java sans script : la comparaison
`sender == self.props.target` fonctionne. Une table qui n'est pas une entité est refusée là où elle est envoyée. Une
valeur Java d'un autre type arrive au script comme `nil`, avec un avertissement par nom de signal.

Une entité retirée de son monde garde sa table, mais la table est morte : `self:isAlive()` vaut `false`, et toute autre
méthode échoue avec `entity removed`. Un script qui a gardé une autre entité dans un champ la voit ainsi, et ne peut
pas l'envoyer comme valeur. Un signal envoyé par une entité retirée avant sa livraison a un émetteur `nil`.

## Déclarer un corps

Un script peut donner lui-même à ses entités un corps de la [physique arcade](arcade-physics.md), sans une ligne de
Java : `components` liste les composants à faire, chacun avec ses champs.

[[example:thief.lua]]

Les composants sont faits à chaque entrée de l'entité dans son monde (et retirés à sa sortie) ; le corps, avant
`init`, à la boîte de l'entité (la taille de l'objet de la carte), dans le monde de physique que votre scène donne au monde des entités :

[[example:ThiefScripts#room]]

Ses champs, tous facultatifs :

| Champ | Ce qu'il règle |
|---|---|
| `role` | `"actor"` (déplacé par la physique, par défaut) ou `"kinematic"` (déplacé par le code, bloque les acteurs) |
| `box` | `{x, y, largeur, hauteur}` : le décalage depuis le coin haut gauche de l'entité et la taille ; l'entité garde sa propre taille |
| `gravity` | l'échelle de la gravité d'un acteur, 1 par défaut |
| `maxFallSpeed` | la plus grande vitesse d'un acteur vers le bas (unités par seconde) ; sans limite par défaut |
| `categories` | les catégories de collision du corps, par nom |
| `collidesWith` | les catégories qui le bloquent, le portent et le poussent, par nom : `{"solid"}` par défaut |
| `pushable` | les acteurs le poussent (une caisse) |
| `oneWay` | il ne bloque que par le dessus |
| `dropThrough` | il traverse toujours les tuiles traversables |
| `stepHeight` | un acteur monte et descend des marches de cette hauteur (unités) sans quitter le sol ; 0 par défaut |
| `cornerCorrection` | de combien un acteur glisse (unités) autour d'un coin qui arrête son saut ; 0 par défaut |
| `keepsCarrierVelocity` | un acteur qui saute ou tombe d'une plateforme mobile continue à sa vitesse ; `false` par défaut |

Les noms des catégories sont ceux de votre jeu, déclarés par son plugin (`registry.physics().category("enemy")`, voir
la page de la physique arcade). `components` peut aussi être une fonction de `self.props` qui rend la table, pour lire
les propriétés de l'objet de la carte : `Thief.components = function(props) return { body = { gravity = props.Gravity
} } end`.

`self.body:move(dx, dy)` déplace un acteur tout de suite, arrêté par ce avec quoi il entre en collision, et rend la
place de l'entité et si quelque chose l'a arrêté : le voleur fait demi-tour contre un mur. Un corps cinématique se
déplace au pas suivant. `setMask(nom, actif)` et `setCategory(nom, actif)` changent ce que le corps voit et ce qu'il est
pendant le jeu.

Un ennemi déplacé par sa vitesse fait demi-tour contre un mur, une porte fermée ou au bord du vide en interrogeant son
corps, `side` valant `"left"` ou `"right"` :
`if body:isOnGround() and (body:isOnWall(side) or not body:hasGroundAhead(side)) then`. Sans côté, `isOnWall()`
répond pour les deux. Une marche dans la limite de son `stepHeight` ne lui fait pas faire demi-tour.

Une erreur dans `components` (un champ ou une catégorie inconnus, une valeur du mauvais type, pas de monde de physique,
un corps que votre code Java a déjà donné à l'entité) désactive le script, avec une erreur à la ligne de `components`.
Votre jeu peut déclarer ses propres composants de la même façon, avec `registry.scripting().declarable(...)`.

## Animer, créer et attendre

Une entité peut être écrite seulement en Lua, son image comprise. Le script de cette torche déclare son animation,
s'allume sur un signal, fait un éclair à un événement d'une frame, puis crache une braise chaque seconde :

[[example:torch.lua]]

Java ne fait que la placer, avec ce qu'elle doit savoir en propriétés :

[[example:TorchScripts#torch]]

**L'animation.** `components.animation` fait un [[api:AnimationComponent]] à partir d'un
[jeu d'animations](animations.md), vu comme `self.animation` :

| Champ | Ce qu'il règle |
|---|---|
| `set` | le nom du jeu d'animations (obligatoire) |
| `clip` | le clip joué au départ : le premier du jeu par défaut |
| `offset` | `{x, y}` : dessinée au coin haut gauche de l'entité plus ce décalage, en unités |
| `flipX` | retournée de gauche à droite |
| `speed` | multiplie le temps de chaque clip, 1 par défaut |
| `signalEvents` | chaque événement d'une frame est aussi un signal envoyé à l'entité elle-même |

| Fonction | Effet |
|---|---|
| `self.animation:play(clip[, restart])` | joue un clip depuis son début, sauf si c'est le clip courant |
| `self.animation:show(clip[, frame])` | pose un clip sur une frame (à partir de 0, la dernière par défaut) sans ses événements ni sa fin : un état tel qu'on l'a laissé |
| `self.animation:clip()`, `isFinished()` | le clip joué, et si un clip qui ne boucle pas est fini |
| `self.animation:has(clip)`, `frames(clip)` | s'il a ce clip, et son nombre d'images : `false` et 0 tant que le jeu d'animations se charge |
| `self.animation:setSpeed(s)`, `setFlipX(b)` | la vitesse du clip joué, le miroir |
| `self.animation:setVisible(b)`, `isVisible()` | dessine l'animation ou non, le clip toujours joué : un clignotement pendant l'invincibilité |
| `self.animation:point(name)` | `x, y` d'un point de la frame courante, en unités du monde ; `nil` quand la frame n'a pas ce point |
| `self.animation:box(name)` | `x, y, largeur, hauteur` d'une boîte de la frame courante |

`onAnimationEvent(name, frame)` est appelé pour chaque événement d'une frame où entre l'animation,
`onAnimationEnd(clip)` quand un clip qui ne boucle pas est fini.

**Un effet.** `entities.effect(set, clip, x, y)` joue un clip une fois à un point du monde, l'origine de ses frames à
ce point, puis se retire : pas de script, rien à nettoyer. `self:effect(set, clip, dx, dy)` le place à partir du coin
haut gauche de l'entité. Le clip doit finir : un clip qui boucle est refusé. Les deux prennent une dernière table
d'options : `scale` (`scaleX` et `scaleY` la remplacent sur leur axe), `flipX`, `flipY`, `layer`, `depth`, `speed`
(du clip), `velocityX` et `velocityY` (unités par seconde), ou `attachTo` (une entité que l'effet suit à partir de ce
point). Une option que le moteur ne connaît pas est refusée à la ligne.

```lua
self:effect("sparks", "burst", 0.5, 0, { scale = 2, flipX = true, speed = 1.5 })
entities.effect("smoke", "puff", x, y, { attachTo = self })
```

**Une entité d'un script.** `self:spawn(script, dx, dy[, props])` crée une entité d'un autre script, placée à partir
du coin haut gauche de celle-ci ; `entities.spawn(script, x, y[, props])` la place dans le monde. La braise :

[[example:ember.lua]]

- `props` est une table plate (nombres, textes, booléens, entités) que la nouvelle entité lit par `self.props`.
  `layer`, `depth`, `width` et `height` y règlent ceux de l'entité ; sans eux, elle prend la couche et la profondeur
  de l'entité qui la crée, et sa salle : elle part avec elle.
- `spawn` rend tout de suite la table de la nouvelle entité : écrivez-y les champs dont son `init` a besoin. L'entité
  entre dans le monde à la fin de la mise à jour (de la suivante quand elle est créée dans un `init` ou un
  `onRemoved`) ; d'ici là ses méthodes (`x()`, `send`...) sont refusées.
- Pendant le retrait de la salle de l'appelant ou le vidage du monde, `spawn` rend `nil` et `effect` ne joue rien : le
  butin qu'un ennemi lâche dans son `onRemoved` reste quand il meurt, pas quand le joueur quitte la salle.
- Elle n'a pas d'identifiant de carte : rien d'elle n'est sauvegardé (`self.saved` est refusé).

**Ce qu'un script nomme est chargé avec lui.** Le script de la braise, le jeu `torch` et sa planche ne sont dans
aucun batch : un nom écrit tel quel dans `spawn(...)`, dans `effect(...)` ou dans `set = ...` de `components` est lu
dans le texte du script et chargé avec lui. Un script peut se créer lui-même, ou créer celui qui l'a créé. Un nom
calculé (`self:spawn("mobs/" .. kind, 0, 0)`) n'est pas lu : listez ces scripts dans un batch, sinon l'appel échoue
avec un message qui le dit.

**Une attente.** `self:after(seconds, "method")` appelle une méthode du script une fois le temps écoulé, avant la
mise à jour de l'entité ; `self:cancel("method")` l'arrête. Une attente par méthode : un nouvel `after` remplace
l'ancien, donc relancer un minuteur ne demande aucun `cancel`. Le temps est celui des mises à jour de l'entité (il
s'arrête avec le monde), et une attente est perdue quand l'entité quitte son monde.

## Valeurs partagées par les entités d'un script

Un fichier s'exécute une fois, quel que soit le nombre de ses entités : ses variables locales
(`local POWER = "power"`) sont partagées par toutes. Gardez-les pour des constantes. L'état d'une entité va dans
`self`, posé dans `init`, pour que deux leviers restent distincts.

## Appeler le script depuis le jeu

Le jeu appelle toute fonction d'un script avec [[api:ScriptComponent#function|function(name)]], `self` en premier :

[[example:LuaLevers#call]]

`function(name)` vaut `null` quand le script ne définit pas la fonction : votre jeu peut donc interroger n'importe
quelle entité. Une erreur dans une fonction appelée ainsi est journalisée et laisse le script tourner.

## Donner votre jeu aux scripts

Un jeu donne à ses scripts ce que le moteur leur donne, dans le registre de son plugin : ses composants en
sous-objets, des méthodes sur ses classes d'entités, et les rappels qu'il appelle. Ses classes :

[[example:StoneScripts#classes]]

Ce que les scripts en voient :

[[example:StoneScripts#plugin]]

- `component(HealthComponent.class, "health")` fait `self.health` de toute entité qui a un `HealthComponent` (ou une
  sous-classe) ; `nil` sur les autres. Un second composant de la même classe sur une entité est vu par un nom à lui,
  donné par [[api:EntityComponent#setScriptName|setScriptName]] avant de l'ajouter.
- `entityMethod(Player.class, ...)` met la méthode sur les tables des joueurs seulement (et des sous-classes de
  `Player`) : un nom est une méthode, quelle que soit la classe.
- `callback("onInteract", ...)` déclare une fonction que les scripts peuvent définir. Une fonction nommée `on` et une
  majuscule qui n'est pas un rappel est signalée à sa ligne : une faute de frappe, le plus souvent.

Le script d'un socle se sert des trois :

[[example:pedestal.lua]]

Le jeu appelle le rappel par [[api:ScriptComponent#call|call(name)]], qui donne `self` lui-même ; une autre entité
passe comme sa table, [[api:ScriptComponent#tableOf|tableOf(entity)]] :

[[example:StoneScripts#call]]

`call(name)` vaut `null` quand le script ne définit pas le rappel : aucun appel de Lua. Un nom qui n'est pas un rappel
déclaré est refusé (passer par `function(name)`).

Un module de votre jeu peut aussi avoir des fonctions écrites en Lua, celles qui prennent une table ou une fonction du
script (`tweaks.declare` et `commands.declare` sont faites ainsi) :
[[api:ScriptingSection.Module#scriptFunction|scriptFunction(name, signature)]] en déclare une (sa signature peut
prendre un `EScriptType.FUNCTION` et rendre une `TABLE`), et [[api:ScriptingSection.Module#glue|glue]] donne le
fichier Lua qui les écrit, un [[api:ModuleGlue]]. La colle s'exécute une fois dans chaque état des scripts, avant
tout script : elle reçoit `host`, les fonctions Java que vous lui donnez, écrit chaque fonction par
`implement(name, fn)`, et ce qu'elle rend va à votre écouteur.

## Complétion dans l'éditeur

`lua api --luals` dans la console écrit les définitions de tout ce qui précède, votre jeu compris, dans
`.luals/mightylib.lua` du dossier de travail du jeu. Avec l'extension Lua de Visual Studio Code, ajoutez le dossier à
la bibliothèque de l'espace de travail (`.luarc.json` : `{"workspace.library": [".luals"]}`) : `self.sprite:`
complète alors les fonctions du sprite, avec leurs arguments et leur description. Annotez un script avec
`---@type mightylib.EntityScript` et le type de `self` avec `---@param self mightylib.Entity`.

## Quand un script échoue

Un script absent, qui ne compile pas ou qui nomme une fonction comme une méthode des entités laisse son entité dans le
monde, script désactivé. Il en va de même d'un rappel qui échoue : l'erreur est journalisée une fois, avec le fichier
et la ligne du script, l'entité et son identifiant, et le jeu continue sans plus appeler ce script. Une fonction qui
finit par `return self:x()` fait un appel terminal, dont Lua ne garde aucune ligne : une erreur levée sous lui nomme
l'appelant le plus proche qui a encore une ligne, ou aucune, et le dit. Écrivez `local r = self:x() return r` là où
vous voulez la ligne.

[[example:LuaLevers#failure]]

[[api:ScriptComponent#isDisabled|isDisabled()]] et [[api:ScriptComponent#failure|failure()]] donnent l'état et le
message, que montrent aussi les commandes.

## Changer un script pendant le jeu

Modifiez un script et enregistrez-le : le jeu exécute la nouvelle version sans redémarrer, et ses entités restent où
elles sont. Vous réglez un saut ou corrigez une porte dans l'état où vous avez trouvé le problème, au lieu de rejouer
jusqu'à lui.

[[example:sprinkler.lua]]

En mode debug, le moteur surveille les fichiers des ressources : un script dont le fichier change s'exécute à
nouveau. L'option `mightylib.resources.watch` (`off`, `poll` ou `service`) et la commande `watch` choisissent
comment ; un jeu publié ne surveille rien. La commande `lua reload` le fait à la main :

| Commande | Ce qui s'exécute à nouveau |
|---|---|
| `lua reload` | les scripts dont le fichier a changé depuis sa lecture |
| `lua reload garden/sprinkler` | ce script, même inchangé |
| `lua reload --all` | tous les scripts chargés |
| `--restart` | avec l'une des précédentes : `init` s'exécute à nouveau pour chaque entité, à la place de `onReload` |

Chaque entité du script garde sa table, donc ses champs (`self.dir`, `self.start`) restent, et `init` ne s'exécute
pas à nouveau. Avant son `update` suivant, sur le thread principal, l'entité prend la nouvelle version (ses autres
rappels, et les appels du jeu, exécutent déjà le nouveau code) :

- une entité désactivée s'exécute à nouveau, et celle dont l'`init` a échoué exécute `init` à nouveau ;
- les `components` qu'elle déclare ne sont refaits que si leur déclaration a changé, et continuent comme ils étaient :
  un corps garde sa vitesse, une lumière éteinte reste éteinte, un clip continue, même quand une déclaration fautive a
  été refusée entre-temps. Une valeur dont vous avez changé le champ vient de la nouvelle version ;
- puis `onReload(self)` est appelée, si le script la définit. Une erreur y désactive l'entité, comme dans tout rappel.

Un composant que votre jeu déclare (`registry.scripting().declarable(...)`) repart de sa seule déclaration quand il est
refait, sauf si son [[api:IDeclarationReader]] dit ce qu'il faut garder ([[api:IDeclarationReader#keep|keep]]).

Le nouveau fichier remplace l'ancien : une fonction qui en a disparu n'existe plus, rien n'est fusionné. Une attente
(`self:after(seconds, "method")`) garde son nom et appelle le nouveau code. Une version refusée (elle ne compile pas,
ou elle nomme un champ comme une méthode des entités) laisse la précédente tourner, avec un avertissement à sa ligne :
corrigez le fichier et enregistrez-le à nouveau.

## Réglages d'un script

Un script déclare ses propres [réglages](tweak-values.md), les valeurs que vous changez pendant que le jeu tourne, en
tête de son fichier, une fois :

```lua
local T = tweaks.declare {
    speed = 9,                                  -- a number
    lives = { 3, int = true, min = 1, max = 5, description = "Lives at the start" },
    jump = { 2.5, min = 0, max = 10, step = 0.5 },
    fly = false,                                -- a boolean
    title = "hi",                               -- a string
    mode = { "once", choices = { "once", "toggle" } },
}
```

Une valeur est son défaut, ou une table avec le défaut d'abord puis ses options : `int`, `min`, `max`, `step`,
`description`, et `choices` pour une chaîne. `T` est en lecture seule et le moteur le tient à jour : `T.speed` est une
simple lecture de table, sans appel à Java, alors lisez-la là où vous vous en servez, à chaque mise à jour. Écrire
dans `T` est une erreur.

Le groupe de réglages porte le nom du fichier : `scripts/garden/sprinkler.lua` donne `script.garden.sprinkler`,
montré par `tweak list`, la fenêtre des réglages et la page web, et sa place est la ligne de `tweaks.declare`. Ainsi
`tweak set script.garden.sprinkler.speed 4` change la vitesse de tous les arroseurs d'un coup. `tweaks.watch(name,
function)` ajoute un moniteur que les outils de debug montrent, `tweaks.button(name, function)` une action qu'ils
exécutent sur le thread principal.

Une valeur changée à la main (commande, fenêtre, page, `tweaks.txt`) survit à une nouvelle version du script, tant
que son nom et son type restent ; le défaut suit le fichier. Un nom retiré disparaît, un type changé repart de son
nouveau défaut. Le groupe se ferme quand le script est déchargé, ou quand une nouvelle version ne déclare rien. Un jeu
publié lit les défauts. Une erreur (un second `declare`, un `declare` dans une fonction, une option inconnue, un type
ou une borne faux) est une erreur à sa ligne du script.

## Commandes d'un script

Un script déclare des [commandes de la console](../getting-started/debug-console.md) en tête de son fichier, avec
l'aide, la complétion et les erreurs des commandes écrites en Java. Ici la commande `garden:plant` demande des
arroseurs au jardinier :

[[example:gardener.lua]]

| Champ | Ce qu'il donne |
|---|---|
| `name` | le nom de la commande ; son espace de noms est le premier dossier du script (`scripts/garden/gardener.lua` donne `garden:plant` ; `scripts:` pour un script à la racine, ou un dossier qui n'est pas un espace de noms) |
| `level` | `"user"`, `"cheat"` ou `"dev"` (par défaut) |
| `description` | la ligne de l'aide |
| `args` | les arguments dans l'ordre : `{ name, type, optional = true, description = ..., choices = {...} }` ; types `int`, `number`, `bool`, `word`, `text` (le reste de la ligne), `choice` |
| `sub` | les sous-commandes par nom, chacune avec sa `description`, ses `args` et son `run` |
| `run` | `function(args, out)` : `args` par nom (`nil` quand un argument optionnel manque), `out.message` la réponse, `out.data` ses données ; une chaîne rendue est le message |

Le script possède ses commandes : elles sont retirées et déclarées à nouveau à chaque version du fichier, et retirées
quand le script est déchargé. Une commande dont l'identifiant appartient à un autre propriétaire est refusée, avec une
erreur à la ligne du script. Une erreur dans `run` fait échouer la commande avec le fichier et la ligne, et laisse le
script tourner.

Une commande s'exécute hors de toute entité, donc sans `self` : elle change l'état du fichier (un compteur, ici
`asked`), et une entité le lit dans son `update`, comme le jardinier plante par `self:spawn`.

## Le regarder tourner

| Commande | Effet |
|---|---|
| `entities list --map room` | chaque entité avec son script, les désactivés avec leur raison |
| `entities info <entité>` | la même chose pour une entité, avec ses liens et son état |
| `lua info` | les entités scriptées et les désactivées, par script |
| `lua eval <code>` | exécute un morceau de Lua dans l'état des scripts |
| `lua api` | ce que les scripts peuvent appeler, votre jeu compris (`--luals` : les définitions pour un éditeur) |
| `lua reload [script] [--all] [--restart]` | exécute des scripts à nouveau ([plus haut](#changer-un-script-pendant-le-jeu)) |

## Voir aussi

- [Entités](entities.md) : le monde, les signaux, ce dont une salle se souvient.
- [Régler des valeurs en jeu](tweak-values.md) : la fenêtre, la page web, `tweaks.txt`.
- [Animations](animations.md) : les jeux, leurs clips, événements, points et boîtes.
- [Cartes Tiled](tiled-maps.md) : les classes du projet qui donnent leurs scripts aux objets.
