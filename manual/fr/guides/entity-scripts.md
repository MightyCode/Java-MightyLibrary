---
translation_of: 9272ac1aca43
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

Le moteur n'appelle que les rappels que le script définit. Un script sans `update` ne coûte rien à chaque tick.
Envoyer un signal depuis `init` est une erreur : les autres entités de la carte n'ont peut-être pas encore exécuté leur
propre `init`.

Sur `self` :

- **ses propres champs**, libres : `self.on = true` ;
- **les méthodes du moteur** : `self:x()`, `self:y()`, `self:width()`, `self:height()`, `self:setPosition(x, y)`,
  `self:moveBy(dx, dy)`, `self:name()`, `self:id()`, `self:send(property, signal, value)`,
  `self:emit(signal, value)`, `self:publish(topic, value)`, `self:subscribe(topic)`, `self:unsubscribe(topic)`,
  `self:attachTo(carrier, offsetX, offsetY)`, `self:detach()`, `self:destroy()`, `self:removeForGood()`,
  `self:isAlive()`. Un script ne peut pas définir de champ portant l'un de ces noms, ni `props` ou `saved` : il est
  refusé au chargement du script (à sa ligne pour une fonction), et une entité ne peut pas non plus les écrire,
  `rawset` compris ;
- **`self.props`** : les propriétés de l'objet de la carte, en lecture seule (une couleur est un entier `0xAARRGGBB`,
  une classe imbriquée une table). Une propriété de type objet donne l'entité qu'elle lie, relue à chaque accès : elle
  vaut `nil` dès que cette entité a quitté le monde ;
- **`self.saved`** : l'état persistant de l'entité ([Entités](entities.md#what-the-world-remembers)). Une lecture rend
  la valeur ou `nil`, une écriture l'enregistre aussitôt (booléens, entiers, nombres et chaînes ; `nil` la retire).
  Seule une entité de carte en a un.

Les valeurs des signaux sont simples : `nil`, booléens, entiers, nombres, chaînes et entités. Une entité arrive dans
un script comme sa table, toujours la même, même pour une entité Java sans script : la comparaison
`sender == self.props.target` fonctionne. Une table qui n'est pas une entité est refusée là où elle est envoyée. Une
valeur Java d'un autre type arrive au script comme `nil`, avec un avertissement par nom de signal.

Une entité retirée de son monde garde sa table, mais la table est morte : `self:isAlive()` vaut `false`, et toute autre
méthode échoue avec `entity removed`. Un script qui a gardé une autre entité dans un champ la voit ainsi, et ne peut
pas l'envoyer comme valeur. Un signal envoyé par une entité retirée avant sa livraison a un émetteur `nil`.

## Valeurs partagées par les entités d'un script

Un fichier s'exécute une fois, quel que soit le nombre de ses entités : ses variables locales
(`local POWER = "power"`) sont partagées par toutes. Gardez-les pour des constantes. L'état d'une entité va dans
`self`, posé dans `init`, pour que deux leviers restent distincts.

## Appeler le script depuis le jeu

Le jeu appelle ses propres fonctions d'un script, comme une interaction du joueur, avec `self` en premier :

[[example:LuaLevers#call]]

[[api:ScriptComponent#function|function(name)]] vaut `null` quand le script ne définit pas la fonction : votre jeu
peut donc interroger n'importe quelle entité. Une erreur dans une fonction appelée ainsi est journalisée et laisse le
script tourner. Un rappel que le jeu déclare dans le registre (`registry.scripting().callback("onInteract", ...)`)
s'appelle par [[api:ScriptComponent#call|call(name)]], qui donne `self` lui-même et ne fait aucun appel de Lua quand
le script ne le définit pas.

## Quand un script échoue

Un script absent, qui ne compile pas ou qui nomme une fonction comme une méthode du moteur laisse son entité dans le
monde, script désactivé. Il en va de même d'un rappel qui échoue : l'erreur est journalisée une fois, avec le fichier
et la ligne du script, l'entité et son identifiant, et le jeu continue sans plus appeler ce script.

[[example:LuaLevers#failure]]

[[api:ScriptComponent#isDisabled|isDisabled()]] et [[api:ScriptComponent#failure|failure()]] donnent l'état et le
message, que montrent aussi les commandes.

## Le regarder tourner

| Commande | Effet |
|---|---|
| `entities list --map room` | chaque entité avec son script, les désactivés avec leur raison |
| `entities info <entité>` | la même chose pour une entité, avec ses liens et son état |
| `lua info` | les entités scriptées et les désactivées, par script |
| `lua eval <code>` | exécute un morceau de Lua dans l'état des scripts |

## Voir aussi

- [Entités](entities.md) : le monde, les signaux, ce dont une salle se souvient.
- [Cartes Tiled](tiled-maps.md) : les classes du projet qui donnent leurs scripts aux objets.
