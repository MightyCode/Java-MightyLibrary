# Gros point actuel — Entités et scripts Lua

**Ce fichier ne contient que ce qui reste à faire, jamais l'historique.** Quand un objectif est atteint (même en partie) : supprimer sa ligne, ou la réécrire pour ne garder que le reste. Aucun « fait », « déjà », « aujourd'hui fait X » : l'état actuel est décrit dans `architecture.md`, l'historique est dans git. Fichier vide → **discuter** avec l'utilisateur du point en tête de `later.md`, puis l'écrire ici (format et cycle de vie : `later.md`, « Écrire `current.md` »). Propositions **à valider avec l'utilisateur avant d'appliquer** ; changements cassants maintenant, avant toute version publiée. Chaque objectif passe par `/planification-ml` avant son implémentation. (U) = le plus urgent.

Philosophie de `decisions.md` : usage courant facile (niveau Processing), réimplémentation (presque) complète possible par héritage + injection. Prérequis de la bibliothèque réutilisable, du modding, du thème et des langues, de Lua et de la physique injectable : chaque commit écrit sans elle ajoute du code à reprendre.

Historia (`C:\Autres\Projet\historia-vision-stone`, `documents/06-besoins-moteur.md`, « 2. Entités » et « 4. Lua ») ne peut pas écrire ses leviers, portes, ennemis et la Pierre sans un modèle d'entités, ni les itérer sans scripts rechargés à chaud : tout le reste du jeu (salles, éclairage, son) s'appuie sur ces entités. Le moteur et le jeu exposent des fonctions que des scripts Lua utilisent pour faire agir les entités, modifiables sans relancer ; l'utilisateur en est très satisfait dans un projet C++ (avec un ami) : s'en inspirer en corrigeant ses défauts. Critère de fin : la scène `LuaPlatformer2D` (joueur, ennemi scripté, levier et porte, rechargement à chaud) fonctionne et son test d'acceptation sans GL passe.

Forme visée d'un script, commune aux objectifs Lua (comparée à Defold, Garry's Mod, Don't Starve, Roblox et Factorio ; noms à fixer dans les plans) :

```lua
local Lever = {}                                  -- the file returns its table: no global
local T = tweaks.declare { cooldown = 0.3 }       -- once per script, read live as T.cooldown

function Lever:init()                             -- links resolved, no signal sent from here
    self.on = self.props.Saved and self.saved.on or false   -- fields straight on self
    self.sprite:show(self.on and "on" or "off")
end

function Lever:toggle()
    if self.props.Kind == "once" and self.on then return end
    self.on = not self.on
    self.sprite:play(self.on and "switch_on" or "switch_off")
    sound.play("lever_click")
    self:send("Door", self.on and 1 or 0)
    if self.props.Saved then self.saved.on = self.on end
end

function Lever:onInteract(player) self:toggle() end        -- callback added by the game
function Lever:onHit(direction) self:toggle() end

return Lever
```

- **(U) Lua : script d'entité** : une entité de carte pilotée par un script, sur le cœur des entités (`Entity`, `EntityComponent`, `EntitySignals`, `EntityStates`, `spawnMap`) et le socle des scripts (`architecture.md`, « Scripts » : `ScriptData`, `IScriptRef`, `IScriptCall`, `registry.scripting()`).
  - Script = **composant** (`EntityComponent`) ; la propriété Tiled `LuaScript` d'un objet (ou de sa classe dans le projet Tiled) lui donne son script : fabrique fournie par le moteur pour un objet sans fabrique Java, et composant ajoutable par la fabrique Java d'un jeu. Un script par type, une table Lua par entité.
  - **Entité = table Lua** dont la métatable est la table du script : `self.hp = 3` dans `init`, `self.hp` dans `update`, sans passage par Java ni mémoire à part ; écrire sur le nom d'une méthode du moteur = erreur. Le moteur rend toujours **la même table** pour une entité (`stone.holder() == self` vrai), `nil` une fois l'entité retirée.
  - `self.props` : propriétés Tiled de l'objet (complétées par sa classe et son template), en lecture seule, aux noms de Tiled (casse comprise) ; une propriété de type objet = l'entité liée (ou `nil` hors du monde).
  - `self.saved` : table branchée sur `EntityStates` de l'objet (`self.saved.on = true`, absente = `nil`), remise à zéro par `resetMap` ; types refusés avec leur message (table, fonction). À décider : écriture immédiate ou à la fin du tick.
  - Rappels, appelés **seulement s'ils sont définis** (vérifié au chargement) : `init` (à l'`onAwake` : toutes les entités de la carte existent, liens résolus, aucun signal à envoyer), `update(dt)`, `draw`, `onSignal(name, value, sender)` (liens et bus), `onRemoved`. Le jeu ajoute les siens par le point d'injection et les appelle depuis Java (`onInteract(player)` du levier d'Historia).
  - Méthodes du cœur : `self:send`, `self:emit`, `self:publish`, `self:subscribe`, `self:destroy()` (à la place des drapeaux `__needBeDestroy` du projet C++), `self:removeForGood()`, position, taille, nom, `self:attachTo`.
  - Variable en haut du fichier = partagée par toutes les entités du type : à écrire dans la page du manuel (constantes seulement).
  - Erreur dans un rappel : fichier:ligne, nom et identifiant de l'entité, **script désactivé** (l'entité reste, ne reçoit plus de rappel), le jeu continue ; `entities` et `lua info` montrent les scripts désactivés.
  - Tests sans GL : levier et porte d'une carte Tiled écrits en Lua (bascule, activable une fois, état relu sans réactivation ni signal), identité de la table, script désactivé, aucune allocation Java par tick.
- **Lua : API du moteur** : ce que les scripts peuvent faire agir, par l'API explicite.
  - Règle de forme : ce qui agit sur l'entité est une méthode ou un sous-objet de `self`, par composant comme en Java (`self.sprite:play("run")`, `self.sprite:show`, `self.body:moveToward(x, y, d)` qui rend la position corrigée, `self.body:setSolid(false)` pour une porte ouverte) ; ce qui n'est pas l'entité est un module (`sound.play(name)`, `camera.shake`, `input`, `time`, `log`, `debug`, `entities.find`, `entities.spawn`). À décider : sous-objets par composant ou méthodes à plat (`self:playAnimation`).
  - Animations : clips, fin d'un clip et événements d'une frame par un rappel (`onAnimationEvent(name)`), points et boîtes nommés de la frame.
  - Création d'entités depuis un script (`entities.spawn`, position relative) et effet ponctuel : petite entité qui joue un clip une fois puis se retire seule (fumée de la porte, étincelle du levier).
  - Collisions par nom (`"player"`, `"enemy"`, `"environment"`) : dépend des catégories de collision nommées de la physique arcade (`later.md`), à faire ici ou avant.
  - Attentes : `self:after(seconds, "method")` par nom de méthode (retiré avec l'entité, compté en ticks). À décider : coroutines (`wait(1.0)`) pour les événements de salle ; la bibliothèque `coroutine` n'est pas ouverte aux scripts par le bac à sable, à ouvrir ici si elles sont retenues (budget d'instructions par reprise à décider).
  - **Point d'injection du jeu** : les modules du jeu (`stone`, `room`, `player`, `secret` d'Historia) s'enregistrent par `registry.scripting()` ; restent, dans la même section, les méthodes d'entité (`self:takeStone()`) et les rappels du jeu (collision de noms refusée, `replace`, gel), et les types d'arguments qui manquent (poignée d'entité, table).
  - Documentation de l'API **générée** depuis les fonctions enregistrées (nom, arguments typés, retours, description) : commande `lua api` et page du manuel.
  - Lumière déclarée par un script (`drawLight`, `light.add`) : avec l'éclairage 2D (`later.md`), pas ici.
- **Lua : rechargement à chaud, valeurs réglables et commandes** : itérer sur un script sans relancer.
  - Rechargement à la sauvegarde du fichier (surveillance des sources) et par `lua reload [script]` : la table du script est remplacée, les tables des entités **gardent leurs champs**, `init` n'est pas rejoué ; rappel optionnel `onReload` ; `lua reload --restart` rejoue `init` ; un script désactivé par une erreur est réactivé. La ressource `ScriptData` se relit déjà (`reload ScriptData <nom>` : valeur remplacée, scripts qui le requièrent relancés, fichier cassé = ancienne valeur gardée et WARNING avec sa ligne) : restent la surveillance des fichiers de scripts, `lua reload`, et ce que deviennent les tables des entités.
  - Attentes par nom de méthode gardées ; coroutines en cours annulées avec un message.
  - Valeurs réglables : `local T = tweaks.declare { speed = 9 }` en haut du script, lues par `T.speed` ; table Lua mise à jour par le moteur au changement (lecture sans passage par Java) ; même modèle que Java (défaut dans le script, valeur par moteur, `tweaks.txt`, commande, fenêtre et page web `tweak`), bornes et pas, moniteurs et boutons ; lieu de la déclaration = ligne du script ; défaut changé dans le script pris au rechargement. À décider : valeur par script seulement, ou aussi par entité (groupe de l'entité, pour Lua et pour Java).
  - **Commandes écrites en Lua** : syntaxe déclarée par la même API que Java (`later.md`, Commandes), propriétaire = le script, retirées et redéclarées à son rechargement.
  - Tests sans GL : champ gardé, `onReload`, fichier cassé, réglable lu sans appel Java et changé par la commande, commande retirée.
- **Combat générique** : boîtes d'attaque et de dégâts, recul, invincibilité ; rien de propre à Historia (dégâts et règles restent au jeu).
  - Les frames portent déjà des boîtes nommées (`hit`, `hurt` : `Animation2DRenderer.box`, `AnimationComponent.box`, en unités du monde) : le combat les lit ; à décider : boîtes fixes des composants pour ce qui n'est pas animé, lien avec les catégories de collision de la physique arcade.
  - Exposé aux scripts : rappel `onHit(damage, direction)` (attaque qui touche la boîte d'un levier comme d'un ennemi), invincibilité lue par une méthode, pas par un drapeau `__canTakeDamage`.
- **Temps** : pause du jeu sans pause des menus, échelle du temps (arrêt sur image) ; `GameTime` par moteur et tick fixe existent.
  - À décider : temps par monde d'entités ou par moteur ; ce que la pause arrête (physique, entités, animations, sons).
  - Exposé aux scripts : module `time` (pause, échelle), `dt` des rappels = temps du jeu.
- **Test d'acceptation `LuaPlatformer2D`** : joueur, ennemi scripté, levier et porte, rechargement à chaud ; test sans GL qui rejoue un script de commandes.
  - Levier et porte d'Historia comme cas concret (futurs `Lever`/`Door` de sa salle `sanctuary` ; référence : le projet C++ `C:\Autres\Projet\Castle_of_Fate\Content\ScriptLua`, `DOCUMENTATION.MD`, `Common/ZoneActivateOnce.lua`, `Common/LetSignalPassNTimes.lua`, `Common/Effect.lua`) : levier activé par l'interaction du joueur (`onInteract`, rappel du jeu) et par une attaque qui touche sa boîte (`onHit`) ; deux sortes choisies dans Tiled par une propriété, un seul script (bascule : 1 puis 0 ; activable une fois : reste abaissé) ; portes pointées par une propriété de type objet, qui reçoivent l'état, coupent ou remettent leur corps solide, et disent quand leur transition animée est finie ; propriété `Saved` sur les deux : état gardé (`EntityStates`), retrouvé en revenant dans la salle **sans réactivation** (état final posé sans animation, son, effet ni signal), remis à l'état de départ par `resetMap` sans `Saved` ; sons par nom, un parmi plusieurs variantes ; effets ponctuels (fumée de la porte, étincelle du levier) lancés par un événement du clip ; lumière déclarée par le script (lueur du levier abaissé, rai de la porte ouverte : module `light` du jeu en attendant l'éclairage 2D, `later.md`).
  - Un script modifié pendant le test, pris sans perdre l'état.
  - Pages du manuel (script d'entité, API, rechargement) avec leurs exemples testés ; forme des scripts notée dans le `docs/later.md` d'Historia, dont les exemples du GDD (`documents/05-outils-et-pipeline.md`) sont à réécrire par le jeu.
