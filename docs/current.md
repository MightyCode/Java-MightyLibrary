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

- **Combat générique** : boîtes d'attaque et de dégâts, recul, invincibilité ; rien de propre à Historia (dégâts et règles restent au jeu). La boîte de dégâts d'un script se déclare par un lecteur `declarable` (`components = { hurtbox = {…} }`), comme le corps.
  - Les frames portent déjà des boîtes nommées (`hit`, `hurt` : `Animation2DRenderer.box`, `AnimationComponent.box`, en unités du monde) : le combat les lit ; à décider : boîtes fixes des composants pour ce qui n'est pas animé, lien avec les catégories de collision de la physique arcade.
  - Exposé aux scripts : rappel `onHit(damage, direction)` (attaque qui touche la boîte d'un levier comme d'un ennemi), invincibilité lue par une méthode, pas par un drapeau `__canTakeDamage`.
  - **Boîte de dégâts déclarée par l'entité** (demande d'Historia, 2026-12-14) : une entité, Lua ou Java, déclare des boîtes de dégâts et d'attaque fixes (taille, décalage, active ou non, catégories), à côté des boîtes `hit`/`hurt` des frames ; en Lua par la même clé (`Thief.components = { hurtbox = {…} }`, jamais un champ au nom d'un sous-objet), reprise au rechargement à chaud.
- **Temps** : pause du jeu sans pause des menus, échelle du temps (arrêt sur image) ; `GameTime` par moteur et tick fixe existent.
  - À décider : temps par monde d'entités ou par moteur ; ce que la pause arrête (physique, entités, animations, sons).
  - Exposé aux scripts : module `time` (pause, échelle), `dt` des rappels = temps du jeu.
- **Test d'acceptation `LuaPlatformer2D`** : joueur, ennemi scripté, levier et porte, rechargement à chaud ; test sans GL qui rejoue un script de commandes.
  - Levier et porte d'Historia comme cas concret (futurs `Lever`/`Door` de sa salle `sanctuary` ; référence : le projet C++ `C:\Autres\Projet\Castle_of_Fate\Content\ScriptLua`, `DOCUMENTATION.MD`, `Common/ZoneActivateOnce.lua`, `Common/LetSignalPassNTimes.lua`, `Common/Effect.lua`) : levier activé par l'interaction du joueur (`onInteract`, rappel du jeu) et par une attaque qui touche sa boîte (`onHit`) ; deux sortes choisies dans Tiled par une propriété, un seul script (bascule : 1 puis 0 ; activable une fois : reste abaissé) ; portes pointées par une propriété de type objet, qui reçoivent l'état, coupent ou remettent leur corps solide, et disent quand leur transition animée est finie ; propriété `Saved` sur les deux : état gardé (`EntityStates`), retrouvé en revenant dans la salle **sans réactivation** (état final posé sans animation, son, effet ni signal), remis à l'état de départ par `resetMap` sans `Saved` ; sons par nom, un parmi plusieurs variantes ; effets ponctuels (fumée de la porte, étincelle du levier) lancés par un événement du clip ; lumière déclarée par le script (lueur du levier abaissé, rai de la porte ouverte : module `light` du jeu en attendant l'éclairage 2D, `later.md`).
  - Un script modifié pendant le test, pris sans perdre l'état.
  - Pages du manuel (API ; la page `guides/entity-scripts.md` à compléter) avec leurs exemples testés ; forme des scripts notée dans le `docs/later.md` d'Historia, dont les exemples du GDD (`documents/05-outils-et-pipeline.md`) sont à réécrire par le jeu.
