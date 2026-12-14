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
    self.animation:show(self.on and "on" or "off")
end

function Lever:toggle()
    if self.props.Kind == "once" and self.on then return end
    self.on = not self.on
    self.animation:play(self.on and "switch_on" or "switch_off")
    sound.play("lever_click")
    self:send("Door", self.on and 1 or 0)
    if self.props.Saved then self.saved.on = self.on end
end

function Lever:onInteract(player) self:toggle() end        -- callback added by the game
function Lever:onHit(direction) self:toggle() end

return Lever
```

- **(U) Lua : API du moteur, corps et collisions** : une entité écrite entièrement en Lua, sans fabrique Java, avec son corps, ses catégories de collision et son déplacement (toutes les entités d'Historia en dépendent).
  - Base en place (`architecture.md`, « Scripts ») : sous-objets des composants déclarés (`self.sprite`, `self.body`), méthodes d'entité par classe, rappels déclarés, types `ENTITY`/`ENTITIES`, modules `log`, `input`, `entities`, `sound`, `camera`, API générée (`lua api`, page du manuel, LuaLS). Ce qui reste suit la même forme : un sous-objet par composant, un module pour ce qui n'est pas l'entité.
  - Collisions par nom (`"player"`, `"enemy"`, `"environment"`) et `self.body:moveToward(x, y, d)` qui rend la position corrigée : dépend des catégories de collision nommées de la physique arcade (`later.md`), à faire ici ou avant.
  - **Entité déclarée de zéro** (demande d'Historia, `docs/manques-moteur.md` du jeu, 2026-12-14) : une entité née d'un objet `LuaScript`, sans fabrique Java, déclare elle-même sa **boîte de collision** (rôle `ACTOR`/`KINEMATIC`/zone sans corps, taille et décalage, l'objet Tiled par défaut ; catégories et masque par nom) et son **déplacement** (gravité et échelle, `pushable`, `blocksActors`, `oneWay`, pousse ou non, traversée des cases `ONE_WAY`), par exemple une table `Thief.components = { body = { role = "actor", gravity = 1, categories = {"enemy"}, collidesWith = {"player", "environment"} } }` lue à la création (pas `Thief.body` : `body` est le nom gardé du sous-objet de l'`ArcadeBodyComponent`, un champ du script qui le porte est refusé ; une clé `components` à part garde les noms des sous-objets et accueille les autres composants déclarables) ; le moteur ajoute alors l'`ArcadeBodyComponent` à la création et `self.body` apparaît sans rien poser en Java. Il faut pour cela donner au monde d'entités son monde de physique (injection). Repris au rechargement à chaud (corps refait, position et vitesse gardées). Référence : « Collision » de `C:\Autres\Projet\Castle_of_Fate\Content\ScriptLua\DOCUMENTATION.MD` (`_SetPhysicsHitbox`, `_AddCollisionCategory`/`_AddCollisionMask`, `_PhysicsReplace`).
- **Lua : API du moteur, animations, création d'entités et attentes** : ce qui reste de l'API explicite, après les corps et collisions.
  - Animations : `self.animation` (`AnimationComponent` : `play`, `show`), fin d'un clip et événements d'une frame par un rappel (`onAnimationEvent(name)`), points et boîtes nommés de la frame.
  - Création d'entités depuis un script (`entities.spawn`, position relative, avec le type d'argument `TABLE`/`VALUE` des fonctions Java) et effet ponctuel : petite entité qui joue un clip une fois puis se retire seule (fumée de la porte, étincelle du levier).
  - Attentes : `self:after(seconds, "method")` par nom de méthode (retiré avec l'entité, compté en ticks). À décider : coroutines (`wait(1.0)`) pour les événements de salle ; la bibliothèque `coroutine` n'est pas ouverte aux scripts par le bac à sable, à ouvrir ici si elles sont retenues (budget d'instructions par reprise à décider).
  - Lumière déclarée par un script (`drawLight`, `light.add`) : avec l'éclairage 2D (`later.md`), pas ici.
- **Lua : rechargement à chaud, valeurs réglables et commandes** : itérer sur un script sans relancer.
  - Unité à remplacer : le type d'un script (`EntityScripts.ScriptType`, métatable et rappels, déjà refait quand la version de `ScriptData` change, mais seulement pour les entités créées après) ; reste à rebrancher la métatable des tables vivantes. Aujourd'hui, `reload ScriptData` d'un script d'entité libère les fonctions de l'ancien type : les entités vivantes se désactivent à leur rappel suivant (« A released script function is called »), et les compteurs de `lua info` restent sur l'ancien type.
  - Rechargement à la sauvegarde du fichier (surveillance des sources) et par `lua reload [script]` : la table du script est remplacée, les tables des entités **gardent leurs champs**, `init` n'est pas rejoué ; rappel optionnel `onReload` ; `lua reload --restart` rejoue `init` ; un script désactivé par une erreur est réactivé. La ressource `ScriptData` se relit déjà (`reload ScriptData <nom>` : valeur remplacée, scripts qui le requièrent relancés, fichier cassé = ancienne valeur gardée et WARNING avec sa ligne) : restent la surveillance des fichiers de scripts, `lua reload`, et ce que deviennent les tables des entités.
  - Attentes par nom de méthode gardées ; coroutines en cours annulées avec un message.
  - Valeurs réglables : `local T = tweaks.declare { speed = 9 }` en haut du script, lues par `T.speed` ; table Lua mise à jour par le moteur au changement (lecture sans passage par Java) ; même modèle que Java (défaut dans le script, valeur par moteur, `tweaks.txt`, commande, fenêtre et page web `tweak`), bornes et pas, moniteurs et boutons ; lieu de la déclaration = ligne du script ; défaut changé dans le script pris au rechargement. À décider : valeur par script seulement, ou aussi par entité (groupe de l'entité, pour Lua et pour Java).
  - **Commandes écrites en Lua** : syntaxe déclarée par la même API que Java (`later.md`, Commandes), propriétaire = le script, retirées et redéclarées à son rechargement.
  - Tests sans GL : champ gardé, `onReload`, fichier cassé, réglable lu sans appel Java et changé par la commande, commande retirée.
- **Combat générique** : boîtes d'attaque et de dégâts, recul, invincibilité ; rien de propre à Historia (dégâts et règles restent au jeu).
  - Les frames portent déjà des boîtes nommées (`hit`, `hurt` : `Animation2DRenderer.box`, `AnimationComponent.box`, en unités du monde) : le combat les lit ; à décider : boîtes fixes des composants pour ce qui n'est pas animé, lien avec les catégories de collision de la physique arcade.
  - Exposé aux scripts : rappel `onHit(damage, direction)` (attaque qui touche la boîte d'un levier comme d'un ennemi), invincibilité lue par une méthode, pas par un drapeau `__canTakeDamage`.
  - **Boîte de dégâts déclarée par l'entité** (demande d'Historia, 2026-12-14) : une entité, Lua ou Java, déclare des boîtes de dégâts et d'attaque fixes (taille, décalage, active ou non, catégories), à côté des boîtes `hit`/`hurt` des frames ; en Lua par la même clé (`Thief.components = { hurtbox = {…} }`, jamais un champ au nom d'un sous-objet), reprise au rechargement à chaud.
- **Temps** : pause du jeu sans pause des menus, échelle du temps (arrêt sur image) ; `GameTime` par moteur et tick fixe existent.
  - À décider : temps par monde d'entités ou par moteur ; ce que la pause arrête (physique, entités, animations, sons).
  - Exposé aux scripts : module `time` (pause, échelle), `dt` des rappels = temps du jeu.
- **Test d'acceptation `LuaPlatformer2D`** : joueur, ennemi scripté, levier et porte, rechargement à chaud ; test sans GL qui rejoue un script de commandes.
  - Levier et porte d'Historia comme cas concret (futurs `Lever`/`Door` de sa salle `sanctuary` ; référence : le projet C++ `C:\Autres\Projet\Castle_of_Fate\Content\ScriptLua`, `DOCUMENTATION.MD`, `Common/ZoneActivateOnce.lua`, `Common/LetSignalPassNTimes.lua`, `Common/Effect.lua`) : levier activé par l'interaction du joueur (`onInteract`, rappel du jeu) et par une attaque qui touche sa boîte (`onHit`) ; deux sortes choisies dans Tiled par une propriété, un seul script (bascule : 1 puis 0 ; activable une fois : reste abaissé) ; portes pointées par une propriété de type objet, qui reçoivent l'état, coupent ou remettent leur corps solide, et disent quand leur transition animée est finie ; propriété `Saved` sur les deux : état gardé (`EntityStates`), retrouvé en revenant dans la salle **sans réactivation** (état final posé sans animation, son, effet ni signal), remis à l'état de départ par `resetMap` sans `Saved` ; sons par nom, un parmi plusieurs variantes ; effets ponctuels (fumée de la porte, étincelle du levier) lancés par un événement du clip ; lumière déclarée par le script (lueur du levier abaissé, rai de la porte ouverte : module `light` du jeu en attendant l'éclairage 2D, `later.md`).
  - Un script modifié pendant le test, pris sans perdre l'état.
  - Pages du manuel (API, rechargement ; la page `guides/entity-scripts.md` à compléter) avec leurs exemples testés ; forme des scripts notée dans le `docs/later.md` d'Historia, dont les exemples du GDD (`documents/05-outils-et-pipeline.md`) sont à réécrire par le jeu.
