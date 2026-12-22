# Plan — Sons des entités, de Tiled et de Lua

**Statut : validé** (2026-12-22). Premier objectif de `docs/current.md` (gros point « Son »).

En bref : un composant porte un son qui dure et finit avec son entité ; une fonction joue un son court à l'endroit de l'entité ; une fabrique fait des sources fixes des objets de Tiled ; les scripts Lua ont les deux, l'écouteur et le chargement automatique des sons qu'ils nomment. Le service gagne un fondu d'arrêt, une source étendue et la hauteur de `playOnce`.

## Pour démarrer
- Lire : `docs/architecture/son.md` ; `docs/architecture/entites.md` (modèle, passe, attache, groupes) ; `docs/architecture/scripts-entites.md` (« Lumière d'un script », « Ce qu'un script nomme pour créer est chargé avec lui », « Rechargement d'un script d'entité ») ; `docs/architecture/cartes.md` (« Objets lumière », « Propriétés de ressource ») ; `docs/bonnes-pratiques.md` points 7, 14 et 16 ; `demo/CLAUDE.md` avant la démo ; `docs/manuel.md` avant le manuel.
- Branche : `feature/entity-sounds`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Racine : `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- **Service** (`sounds/SoundService`, `ISoundService`, `ISound`, `SoundSettings`, `PlayedSound`) : `play(SoundSettings)` rend un son à suivre, placé par `position` ou `follow(ITarget2D)` ; `playOnce(donnée, nœud, volume[, x, y])` sans suivi ni allocation, **sans hauteur**. `SoundPlacement` (statique, pur) calcule volume de distance et panoramique ; `SoundListener.distanceTo`/`gapTo` donnent les écarts, lus par `hearPlace` et par le test de portée de `playOnce`. `volumeOf` est le seul endroit où se calcule le volume entendu. `end` arrête net : aucun fondu. `begin` place le son dès son lancement.
- **`ITarget2D`** : un son lit `position` (état du tick), jamais `drawPosition`.
- **Entités** (`entities/`) : `EntityComponent` (`onAdded`, `onAwake`, `update`, `onRemoved`). Un porté suit son porteur dans `x()`/`y()`. `EntityWorld.takesCreatedBy(entité)` (package-private) est faux pendant `removeGroup` et `clear` : c'est ce qui distingue le départ d'une salle de la mort d'une entité.
- **Modèle à suivre, la lumière** : `Light2DComponent`, `MapLightFactory` (propriétés connues, WARNING et défaut gardé), `entities/internal/LightDeclaration` (`FIELDS`, `Make`, `Register`), inscrits par `entities/internal/EngineEntityScripting`.
- **Lua** : module `sound` dans `main/internal/EngineScriptModules` (`registerSound`, `play`, `HasNode`, `DefaultNode` : `sfx`, sinon la racine ; sources injectables par `ISounds`), une seule fonction `sound.play(name, node?, volume?)`, jamais placée ; un son non chargé est une erreur à la ligne.
- **Chargement** : `resources/script/ScriptRequires` relève les noms écrits en dur (`spawn(`, `effect(`, `set = "…"` dans `components`), `ScriptDataLoader` en fait des dépendances lâches ; rien pour les sons. `registry.mapResources().resource(propriété, type)` charge ce que nomme une propriété d'objet Tiled ; le moteur n'inscrit que `LuaScript` (`main/EnginePlugin`).
- **Rechargement d'un script** : `ScriptComponent.redeclare` refait les composants déclarés seulement s'ils changent, et garde la vitesse d'un corps.
- **Appels existants** : `sound.play("chime")` dans `resources/scripts/demo/platformer/lever.lua` et `tileLever.lua` ; `playOnce` placé dans `demo/…/scenes/sound/PlacedZone.java` et `SoundListenerTest`. Aucun script (démo, manuel, Historia) n'a de champ `sound` ou `playSound`.
- **Tests** : `mightylib/src/test/…/sounds/` (`SoundBench` et `RecordingSoundDevice` : service sans carte son ; `SoundLifeTest`, `SoundListenerTest`, `SoundPlacementTest`, `SoundVoicesTest`, `SoundSettingsTest`, `ScriptSoundModuleTest`), `entities/` (`Light2DComponentTest`, `LightDeclarationTest`, `MapLightFactoryTest`), `resources/script/ScriptRequiresTest`, démo `LuaPlatformerTest`.
- **Ailleurs** : Godot coupe le son avec son nœud (son de mort inaudible, piège fréquent) ; Defold le laisse continuer (boucle orpheline) ; Unity a une fonction à part pour un son à un point (`PlayClipAtPoint`) ; pour une rivière, Wwise conseille une seule source au point le plus proche de l'écouteur. OpenAL Soft adoucit lui-même le clic d'un arrêt : le fondu est un choix d'écoute.

## Décisions
1. **Deux voies** : `SoundComponent` porte un son qui dure, réglable, lié à l'entité ; `self:playSound(nom)` joue un son court au milieu de l'entité, à l'endroit du lancement, sans la suivre, et il finit même si elle disparaît.
2. **Fin du composant** : son arrêté quand l'entité quitte son monde ou que le composant lui est retiré. Option « finit seul » : le son va à sa fin, une boucle au bout de son passage (`setLoop(false)`), à sa dernière place. Au départ de la salle (`takesCreatedBy` faux), tout s'arrête, option comprise : les salles d'un jeu peuvent partager les mêmes coordonnées.
3. **Fondu d'arrêt** : `ISound.stop(float secondes)` ; 0,2 s par défaut pour le composant, réglable, 0 = net. **Un son en fondu garde le volume de distance et le côté de son dernier tick** (règle du service, pour tous) : l'écouteur peut sauter dans une autre salle, et le composant n'a besoin que de l'API publique (service remplaçable par un jeu).
4. **Départ** : une boucle déclarée part seule au réveil de l'entité, un son court attend `play()` ; `autoPlay` change ce choix. Un `stop()` dans `init` ne laisse rien entendre (un son part au tick suivant) : même règle que la lumière pour un état restauré.
5. **Source étendue** : le service connaît la taille d'une source, centrée sur sa position ; distance et côté se mesurent au point de la boîte le plus proche de l'écouteur (0 dedans : plein volume, au centre). Une seule voix. `size` en Java et en Lua, boîte du rectangle en Tiled.
6. **Place** : `x()`/`y()` de l'entité au tick, au milieu par défaut ou à `offset` du coin haut gauche. Une entité hors de la zone active s'entend toujours : la portée la fait taire.
7. **Lua** : `sound.play(name, volume?, pitch?, node?)` (ordre changé, sans alias), `sound.playAt(name, x, y, volume?, pitch?, node?)`, `self:playSound(name, volume?, pitch?, node?)`. Arguments simples : une table d'options allouerait à chaque pas ou coup.
8. **Chargement automatique** : noms écrits en dur dans `sound.play(`, `sound.playAt(`, `:playSound(` et `sound = { name = "…" }` de `components`, en dépendances lâches ; propriété Tiled `Sound` → `SoundData`, inscrite par le moteur. Un nom calculé reste à mettre dans un lot.
9. **Propriétés Tiled** : `Sound` (obligatoire), `Volume` (1), `Pitch` (1), `Loop` (vrai : une source de carte est presque toujours une ambiance), `AutoPlay` (comme `Loop`), `Range`, `FullVolumeRadius`, `Node`, `Priority`. Classe choisie par le jeu.
10. **Écouteur depuis Lua** : `sound.listen(entity)` (milieu de l'entité), `sound.listen()` = retour à la caméra. Entité partie : l'écouteur reste à son dernier point.
11. **Rechargement à chaud** : déclaration changée = composant refait ; s'il jouait, il rejoue depuis le début avec les nouvelles valeurs, sinon il reste muet, quel que soit `autoPlay`.
12. **Nœud par défaut** en Tiled et en Lua : `sfx` s'il existe, sinon la racine (règle de `sound.play`, à partager). En Java, celui de `SoundSettings`.
13. **Java, `playOnce`** : `(son, nœud, volume)`, `(son, nœud, volume, hauteur)`, `(son, nœud, volume, hauteur, x, y)` ; la forme placée sans hauteur disparaît.
14. **Un seul son déclaré par entité** en Lua ; en Java, plusieurs composants (`setScriptName` pour les scripts).

## Étapes
Un commit chacune. Aucune ne se fusionne seule, sauf la 1 si besoin.

### 1. Service : fondu d'arrêt, source étendue, hauteur de `playOnce`
- Fichiers : `ISound`, `SoundSettings`, `PlayedSound`, `SoundPlacement`, `SoundService`, `SoundListener`, `ISoundService` ; appels à reprendre dans `PlacedZone` et les tests.
- **`stop(secondes)`** : volume linéaire jusqu'à 0 en temps réel du tick, puis `ENDED` ; facteur de plus dans `volumeOf`. État `PLAYING` pendant le fondu. Arrêt immédiat : durée 0, son qui n'a pas démarré, en pause ou tenu par la pause du jeu. Un second `stop` plus court raccourcit, jamais ne rallonge. `play()` et `restart()` pendant le fondu l'annulent (`play` garde la position). Un son virtuel finit aussi à l'heure. La fin de la scène coupe net. Durée négative ou non finie : `IllegalArgumentException`.
- **Taille** : `SoundSettings.size(l, h)`, `ISound.setSize(l, h)`, lecture `width()`/`height()` ; ≥ 0 et finies, 0 = un point. Écart par axe : `signe × max(0, |écart| − moitié)`, calcul pur dans `SoundPlacement`. `fullVolumeRadius` et `range` partent du bord. Dessin de debug : la boîte en plus. Commande `sounds` : taille dans les `data`.
- **Hauteur** : `CheckPitch`, enregistrement recyclé remis à 1.
- Aucune allocation par tick en plus.
- Tests : `SoundPlacementTest` (boîte : dedans, bord, coin, continuité, taille nulle = point), `SoundLifeTest` (fondu : durée, relance, pause, pas démarré, virtuel, scène finie, place gardée quand l'écouteur saute), `SoundSettingsTest` (copie, refus), `SoundListenerTest` (`playOnce` avec hauteur), `SoundsGenComTest`.

### 2. `SoundComponent` et `MapSoundFactory`
- **`entities/SoundComponent`** (`final`) : `new SoundComponent(SoundSettings)`, réglages copiés ; réglages déjà placés ou `acrossScenes` refusés (`IllegalArgumentException` : le composant place le son, qui finit avec l'entité). `setOffset`/`centerOnEntity`, `setAutoPlay` (par défaut : la boucle), `setFadeOut(secondes)`, `setFinishesAlone(oui)`, `play()`, `restart()`, `stop()` (avec le fondu du composant), `stop(secondes)`, `isPlaying()`, `setVolume`/`volume`, `setPitch`/`pitch` (valables avant le premier lancement), `sound()` (`ISound`, `null` avant).
  - `play()` d'un son qui joue ne fait rien. `play()` avant l'entrée dans le monde : part au réveil. Entité retirée puis rajoutée : le départ automatique joue de nouveau.
  - Service : `engine.sound()` au lancement ; sans moteur ou sans service, rien ne joue, sans erreur.
  - Cible : une seule lambda par composant, qui lit l'entité ; rien n'est fait dans `update`.
  - « Finit seul » à la mort : `setLoop(false)`, puis `setPosition` au dernier point.
- **`entities/MapSoundFactory`** (`final`) : entité à la boîte de l'objet. Rectangle ou ellipse : taille de la source = la boîte (ellipse prise pour sa boîte). Point ou boîte nulle : source ponctuelle. Objet tourné, polygone ou polyligne : WARNING, boîte non tournée. `Sound` absent ou vide : WARNING, entité sans son. Propriété inconnue ou invalide (nœud inconnu et priorité hors de `low`, `normal`, `high`, `always` compris) : WARNING, défaut gardé. `Sound` de type texte ou fichier, comme `Texture` de la lumière.
- `EnginePlugin` : `registry.mapResources().resource("Sound", SoundData.class)` (constante publique de `MapSoundFactory`).
- La règle du nœud par défaut sort de `EngineScriptModules` vers un endroit interne partagé.
- Tests (sans GL) : `SoundComponentTest` (départ, porteur, entité inactive, mort, « finit seul », départ de salle, `clear`, composant retiré, arrêt au réveil jamais entendu, remise dans un monde, aucune allocation par tick), `MapSoundFactoryTest` (défauts, chaque refus, formes, son chargé avec la carte). `ApiStatusTest`, `PublicJavadocTest`, `ExtensionFieldsTest`.

### 3. Lua : fonctions, déclarable, écouteur
- **Module `sound`** (`EngineScriptModules`) : `play`, `playAt`, `listen` ; mêmes refus à la ligne que `play` (nom ou nœud inconnu, volume, hauteur, position non finie, son non chargé). La description de `play` dit que la plus basse priorité cède d'abord sa voix (`ESoundPriority`).
- **`self:playSound`** : `entityMethod` sur `Entity`, au milieu de l'entité ; permis dans `onRemoved`, sauf au départ de la salle (ne fait rien, comme `effect`).
- **Déclarable `sound`** (`entities/internal/SoundDeclaration`, modèle `LightDeclaration`) : `name` (obligatoire), `volume`, `pitch`, `loop` (faux), `autoPlay`, `range`, `fullVolumeRadius`, `size = {l, h}`, `offset = {x, y}`, `node`, `priority`, `fadeOut`, `finishesAlone` ; refus à la ligne de `components`.
- **Sous-objet `self.sound`** : `play()`, `restart()`, `stop(seconds?)`, `isPlaying()`, `setVolume`/`volume`, `setPitch`/`pitch`. Atteint aussi depuis une autre entité, sans script comprise (`self.props.Machine.sound:play()`, objet de `MapSoundFactory`).
- **Rechargement** : `ScriptComponent.redeclare` retient si le son déclaré jouait et l'applique au nouveau (décision 11) ; l'ancien s'arrête net.
- Tests : `ScriptSoundModuleTest` (ordre des arguments, `nil` au milieu, `playAt`, `listen`), `SoundDeclarationTest` (champs, refus, sous-objet, lien vers une entité de carte, `init` qui arrête, rechargement qui jouait ou non), aucune allocation Java par `playSound` une fois les enregistrements grandis.

### 4. Chargement des sons nommés par un script
- `ScriptRequires` : liste `sounds` de `Parsed`. `play` et `playAt` seulement derrière `sound.` (pas `self.animation:play("clip")`) ; `playSound(` partout ; `name = "…"` seulement au premier niveau de la table affectée à `sound` dans `components`. `ScriptDataLoader` : dépendances lâches vers `SoundData` ; nom inconnu laissé à l'appel.
- Le message « not loaded » dit : écrire le nom en dur, ou le mettre dans un lot.
- Tests : `ScriptRequiresTest` (chaque forme, commentaire, nom calculé, `name` d'un autre déclarable, `animation:play`), chargement d'un script avec ses sons.

### 5. Démo
- `Sound2D` : zone `entities` (`scenes/sound/EntitiesZone`), petite carte Tiled `resources/tiled/soundRoom.tmj` et scripts `resources/scripts/demo/sound/` : une source ponctuelle, un grand rectangle (rivière), un levier Lua qui allume et éteint une machine de la carte par un lien, une entité mobile portant une boucle, qu'une touche tue (son court entendu jusqu'au bout) et une qui vide la salle (fondu). Écouteur sur un personnage déplacé. Dessin de debug des sons visible. Pas de nouveau fichier de son : ceux de `resources/sounds` à d'autres hauteurs. Interface fixe déjà remplie par trois zones : resserrer, sinon demander.
- `LuaPlatformer2D` : leviers en `self:playSound`, `sound.listen(self)` dans le script du joueur ; ligne d'aide et test `LuaPlatformerTest`.
- Vérification en jeu (`scenario.py`) : `Sound2D` (`sounds`, touches de la zone, `leakcheck Sound2D`), `LuaPlatformer2D` (`sounds` : écouteur en `target`).

### 6. Documents, manuel, vérifications finales
- Documents de la section suivante, puis suite complète, `scenario.py` et `manual.py build` une seule fois, sur le dernier commit.

## Documents à mettre à jour à la fin
- `docs/architecture/son.md` (fondu, source étendue, hauteur), `entites.md` (`SoundComponent`), `cartes.md` (objets son, `Sound` inscrite), `scripts.md` (module `sound`), `scripts-entites.md` (déclarable, `playSound`, chargement, rechargement), `demo.md`.
- `docs/decisions.md`, « Son » : deux voies (son qui dure, son court), fin avec l'entité et départ de salle, source étendue à une voix, arguments simples en Lua.
- `docs/debug-tools.md` (`sounds` : taille), `docs/tests.md`, `tools/coverage_floor.json` si la couverture monte.
- `docs/limites.md`, « Son » : portée d'un son court non réglable (celle par défaut) ; source d'ellipse, de polygone ou d'objet tourné prise pour sa boîte ; un seul son déclaré par entité, dont le nom ne change pas ; position perdue au rechargement d'une déclaration (cible : position de lecture réglable, objectif « Lecture en flux »).
- `docs/current.md` : retirer l'objectif ; dans « Musique », le fondu d'un son existe (`ISound.stop(secondes)`).
- Manuel anglais : `guides/entity-scripts.md` (`sound.play`, `playAt`, `self:playSound`, `self.sound`, `sound.listen`) et `guides/tiled-maps.md` (objets son), avec un exemple testé dans `manual/examples`. La page du système vient à la fin du gros point (`current.md`, « Démo et manuel »).
- Historia, `docs/notes-moteur.md`, section « Son », marqué « (moteur, branche `feature/entity-sounds`) » : inscrire `MapSoundFactory` sous une classe pour le calque `Sounds`, bourdonnement de la Pierre en `SoundComponent`, sons des leviers et portes en `self:playSound`, rien au retour d'un état gardé. `docs/manques-moteur.md` : vide à la planification, rien à supprimer.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Tirage parmi plusieurs fichiers, hauteur variée, nombre d'exemplaires : objectif « Variantes d'un son » (`current.md`).
- Position de lecture réglable : objectif « Lecture en flux ». Fondu d'un nœud et fondu enchaîné : objectif « Musique ».
- Centaines d'émetteurs dans une carte de plusieurs écrans, coût mesuré : objectif « Démo et manuel ».
- Murs, réverbération, second point d'écoute : `docs/limites.md`, « Son ».

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.6, effort `high` (API publique durable, vie des sons, rechargement, lecture du texte Lua).
- Discussion A, étapes 5 et 6 : Sonnet 5.6, effort `medium` (démo, docs, manuel sur des modèles existants).
- Discussion B : Opus 5.6, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/sons-entites-tiled-lua.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/entity-sounds`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (à l'oreille, au casque : `Sound2D`, zone `entities` : rivière au centre dedans et sur le côté dehors, machine allumée et éteinte, son de mort entendu jusqu'au bout, fondu au départ de la salle ; `LuaPlatformer2D` : leviers entendus du côté où ils sont). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/entity-sounds`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
**Fait** : les six étapes, un commit chacune, dans l'ordre, puis une correction (`aa71de5d`).

**Écarts et précisions** (rien de contraire aux décisions du plan) :
- Un son en fondu que la pause du jeu vient tenir finit tout de suite (le plan ne disait rien) : comme un `stop` demandé pendant une pause.
- `play()` ou `stop()` demandé avant le réveil de l'entité remplace son départ automatique : l'`init` d'un levier peut agir sur une machine réveillée après lui.
- `SoundComponent.isPlaying()` : vrai pendant une pause, faux dès le début du fondu.
- `MapSoundFactory` : toute forme autre qu'un point donne la boîte de l'objet (polygone ou objet tourné : WARNING) ; un côté nul fait une ligne ou un point.
- `self:playSound` est inscrit dans `EngineScriptModules`, avec le module `sound` dont il partage le code et les sources injectées par les tests, pas dans `EngineEntityScripting`.
- `KeyTree` : `nodes()` rend une vue gardée et `getNode` ne crée plus d'itérateur. Chaque `playOnce` allouait 64 octets tant que le code n'était pas compilé, avant cette branche déjà ; vu par le test d'allocation de `playSound` dans la suite complète.
- Démo : zones `formats` et `voices` côte à côte pour faire la place de `entities` ; portée des carillons de `positional` réduite de 190 à 150 pour qu'ils ne s'entendent pas dans la salle. L fait passer l'écouteur par une place de plus, le visiteur de la salle, et les touches de déplacement le mènent alors. Logique sans GL dans `SoundRoom` (testée), dessin dans `EntitiesZone`.
- Exemple du manuel : `MillSounds`, avec trois petits sons faits par programme (`licence.md`).
- Étapes 5 et 6 faites avec Opus 5.6, pas avec Sonnet 5.6 comme recommandé.
- `tools/coverage_floor.json` inchangé : la couverture n'a pas été mesurée (rapport du CI : `python tools/coverage.py --from-ci`).

**Vérifié** :
- Suite complète sur `4941c872`, bibliothèque et autres modules lancés en parallèle : un seul échec, le test d'allocation ci-dessus. Après la correction (`aa71de5d`), seulement les tests du son et de `KeyTree` : passés, les deux tests d'allocation aussi sans compilation à la volée (`-Xint`). La suite complète n'a pas été relancée sur `aa71de5d`.
- `manual.py build` sur le contenu de `4941c872` : passé. Pages françaises des deux guides en retard, à traduire en lot.
- `scenario.py` sur `ea1ad777` : `Sound2D` (écouteur sur le visiteur ; dans la rivière, distance 0, plein volume, au centre ; machine allumée puis en fondu ; marcheur tué ; salle vidée puis retrouvée ; `leakcheck` sans fuite), `LuaPlatformer2D` (écouteur en `target`, sur le joueur) : ni ERROR ni WARNING.

**À vérifier à la main** (à l'oreille, au casque) :
- `Sound2D`, zone `entities` : L jusqu'à « the visitor of the room », puis les touches de déplacement. Rivière (rectangle bleu) au centre dedans, sur le côté dehors ; E allume et éteint la machine (fondu de 0,6 s, déclic du levier) ; K tue le marcheur (visiteur à côté de lui) : son court entendu jusqu'au bout ; J vide la salle : fondu court, pas de son de mort.
- `LuaPlatformer2D` : leviers entendus du côté où ils sont. Le joueur les tire de près : le côté est léger, plus net avec un levier frappé au bout de l'épée.

**Hors de ce dépôt** : note ajoutée à `docs/notes-moteur.md` d'Historia (section « Son »), pas commitée ; ce fichier portait déjà des notes non commitées.
