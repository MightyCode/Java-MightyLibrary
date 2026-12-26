# Plan — Options déclarées et sauvegardées

**Statut : validé.**
Objectif de `docs/current.md` (« Options et menus du jeu ») : premier de la liste, base des trois suivants (affichage, écran d'options, test d'acceptation).

## Pour démarrer
- Lire : `docs/architecture/plugins-registre.md`, `donnees-joueur.md`, `demarrage.md`, la ligne « Arbre de gains » de `son.md`, la ligne « Vibrations » d'`entrees.md`, `rendu-couleur.md` (réglages de l'image), « Fonctions de module » et « Modules du moteur » de `scripts.md` ; points 7, 14 et 16 de `docs/bonnes-pratiques.md`.
- Branche : `feature/declared-options`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
- `main/PlayerData` (`engine.playerData()`) : lecture synchrone, écriture atomique sur un worker, dernière version seule, attendue à l'arrêt. Créée au début d'`Engine.setupCore`, donc avant les plugins, la fenêtre et les services.
- `resources/config/ConfigData` : configurations en couches, chargées par `resources.load()`, **après** l'ouverture de la fenêtre : trop tard pour l'affichage.
- `graphics/color/ColorService` : seul réglage du joueur gardé (gamma, luminosité, contraste) ; enregistrement écrit à la main sur `ConfigData` `mightylib/display`, commande `picture` (`PictureGenCom`).
- `sounds/GainTree` : une seule valeur par nœud, partagée par le joueur et le jeu. L'exemple `HarborSounds.dive` met `sfx` à 0,2 puis à 1 : le réglage du joueur sur ce nœud est perdu. `SoundMap2D` (étouffement) relit et remet le gain à la main pour l'éviter.
- `inputs/GamepadManager.setRumbleScale` : facteur global, non gardé, doublé par le réglable `mightylib:gamepads.rumble_scale` (lu dans `updateRumble`).
- `ISoundService.setPanStrength` : non gardé. Son sans focus : rien ne le coupe (`limites.md`, son).
- Modèles à suivre : `InputAction` (clé constante à identifiant), `ScreensSection` et `Entries` (section du registre, remplacement signalé), `LifecycleHooks` (exception d'un crochet rapportée, relancée en mode strict).
- Tests de la zone : `ColorServiceConfigTest`, `ColorServiceEngineTest`, `ColorCommandsTest`, `GainFadeTest`, `SoundVoicesTest`, `GamepadRumbleTest`, `GamepadGenComTest`, `HarborSoundsTest`, `ForwardingSoundServiceTest`, `PlayerDataTest`, `EngineRegistryTest`, `HeadlessEngineTest`.
- Hors du moteur : Minecraft (`OptionInstance` : objet typé, valeurs permises, défaut, fonction au changement), Lyra (registre à nom unique, séparé de l'affichage, réglages locaux et partagés), Factorio (réglages déclarés par les mods), Steam Cloud (ne pas synchroniser les réglages propres à une machine).

## Décisions
### Modèle
- **`Option<T>`** (package `options`) : objet typé, constant, immuable et sans valeur (identifiant, type, défaut, libellé, description, page, portée). La valeur appartient au moteur : `engine.options().get(OPTION)`. Deux moteurs ne se mélangent pas.
- **Séparé des `tweaks`** : un réglable sert au développeur en debug, une option appartient au joueur, aussi en release.
- **Effet facultatif**, donné à l'enregistrement : `registry.options().register(OPTION, (engine, value) -> …)`. Appelé une fois au démarrage puis à chaque changement, sur le thread principal. Une option lue à chaque tick n'en a pas besoin.
- **Valeurs lues avant la fenêtre et les services**, pour que « Réglages d'affichage du joueur » s'en serve.
- **Volumes : deux valeurs par nœud, multipliées** : le gain du jeu (`changeGain`, fondus) et le volume du joueur, que seule l'option change. Le jeu choisit les nœuds qu'il montre.
- **Deux fichiers par espace de noms**, joueur et machine ; chaque option donne sa portée. La valeur d'un plugin retiré reste dans le fichier.

### Contenu
- **Défauts changés en code, pas en JSON** : `registry.options().defaultValue(OPTION, valeur)`, le dernier plugin gagne. Pas de couche `configs/` : le magasin ne lit que `PlayerData`, donc avant la fenêtre et sans pile de sources. Un pack de ressources sans code ne change pas un défaut.
- **Options du moteur livrées** : image (gamma, luminosité, contraste ; machine), volume général, force du panoramique, vibrations, son coupé sans focus (éteint par défaut). La commande `picture`, la configuration `mightylib/display` et le réglable `mightylib:gamepads.rumble_scale` disparaissent.
- **Vibrations par joueur** : pas de dimension « par joueur » dans les options ; `GamepadManager.setRumbleScale(joueur, facteur)` multiplié par le facteur global, un jeu à deux déclare deux options.
- **Liste qui dépend de la machine** : choix donnés par une fonction ; une valeur gardée mais absente donne le défaut sans être effacée.
- **Lua en lecture seule** : `options.get("jeu:option")` ; un identifiant inconnu est une erreur du script à sa ligne.

### Détails
- **Quatre types livrés** : interrupteur, nombre (bornes, pas), entier, choix (enum ou liste à identifiants texte). `OptionType<T>` est une interface publique (lire et écrire la valeur, la ramener dans ses bornes) : un jeu peut donner le sien.
- **Fichiers** : `options/player/<espace>.json` et `options/machine/<espace>.json` du dossier du joueur : un dossier par portée se synchronise ou s'exclut d'un seul motif. Seules les valeurs différentes du défaut sont écrites.
- **Valeur invalide** (type, hors bornes) : WARNING, défaut utilisé, fichier inchangé jusqu'au prochain réglage de cette option.
- **Fichier au JSON invalide** : recopié dans `<espace>.json.invalid`, WARNING, départ sur les défauts, réécrit au prochain réglage. Un fichier présent que le système refuse de lire (`IOException` de `PlayerData.read`) n'est ni recopié ni réécrit pendant la session. `ConfigData` ne réécrit jamais une couche illisible ; pour un joueur, plus aucun réglage ne serait gardé.
- **`set` applique et enregistre tout de suite** (un curseur tiré ne donne que la dernière version, `PlayerData`). `reset(option)`, `resetPage(page)`, `resetAll()` retirent la valeur du fichier : un défaut changé par une mise à jour est alors suivi.
- **Pas d'écouteur** : un écran relit la valeur, ou `engine.options().version()` qui change à chaque `set`. Rien à désinscrire.
- **Volume général** : un facteur du service (`setMasterVolume`), pas un nœud : un arbre de gains peut avoir plusieurs racines, et un son sans nœud doit aussi le suivre.
- **Courbe des volumes** : le curseur va de 0 à 1, le volume appliqué est son carré (un gain linéaire paraît encore fort à la moitié). Dans la fabrique `SoundOptions.volume`, jamais dans `ISoundService`.
- **Affichage non confirmé** : rien ici ; essai sans enregistrer puis confirmation s'ajoutent à `EngineOptions` dans « Réglages d'affichage du joueur ».
- **Fichier modifié à la main pendant le jeu** : pas relu (la commande `option` sert à cela).

## Étapes (un commit chacune)
L'étape 4 peut être fusionnée seule ; 2 et 3 suivent 1 ; 5 et 7 demandent 3 ; 6 demande 3, 4 et 5 (la commande `option` remplace `picture`).

1. **Options et registre.** `options/` : `Option<T>`, `OptionType<T>`, `EOptionScope` (`PLAYER`, `MACHINE`), fabriques `Option.toggle`, `range`, `integer`, `choice`. `registry/OptionsSection` : `register(option)`, `register(option, effet)`, `replace`, `defaultValue` ; règles d'espace de noms et de gel des autres sections ; `Registrations.options()`. Export dans `module-info`, statut `@API EXPERIMENTAL`.
   Tests : `OptionTest` (bornes, pas, choix, textes), `EngineRegistryTest` (deux déclarations, espace étranger, gel, défaut changé par deux plugins).
2. **Valeurs et fichiers.** `options/EngineOptions` (`engine.options()`), sans GL : `get`, `set`, `reset…`, `isDefault`, `list`, `page`, `version`. Lecture par `PlayerData` dans `setupCore`, juste après le gel du registre. `get` sans allocation ni verrou.
   Tests : `EngineOptionsTest` (aller-retour, valeurs seules différentes du défaut, deux portées, clé inconnue gardée après une écriture, valeur invalide, JSON invalide recopié puis réécrit, fichier refusé jamais réécrit, retour au défaut), `HeadlessEngineTest` (relance du moteur : valeurs revenues ; deux moteurs indépendants).
3. **Effets.** Appelés dans l'ordre d'enregistrement par `setupWindow` après la création du gestionnaire de scènes et avant `loadResources()`, par `setupHeadless` avant `loadResources()`, puis par `set` et `reset` si la valeur change. Une exception est rapportée, les suivants sont appelés ; relancée en mode strict. Un `set` fait dans un effet sur sa propre option est refusé.
   Tests : `OptionEffectsTest`, `HeadlessEngineTest` (ordre par rapport à `onStarted`).
4. **Volume du joueur dans l'arbre de gains.** `ISoundService.setNodeVolume(nom, volume)` et `getNodeVolume` ; `GainTree` multiplie les deux valeurs dans `gain`, et `isSilent` tient compte d'un volume à 0 ; `getNodeGain` rend le gain entendu, `getGainNodes` la valeur du jeu. `setMasterVolume`/`getMasterVolume` et `setMutedWithoutFocus` (fenêtre lue par `MainAccess.engine().hasFocusedWindow`, moteur sans fenêtre = au focus) : un facteur du service, pris dans les deux `volumeOf` et dans `canPlayOnce`. `ForwardingSoundService` transmet. `SoundOptions.volume(identifiant, nœud)` et son effet. `sounds` montre les deux valeurs.
   Tests : `GainFadeTest` (fondu du jeu sous un volume réglé, volume changé pendant un fondu), `SoundVoicesTest` (volume 0 = virtuel, puis retour ; volume général sur un son sans nœud et sur un groupe ; focus perdu puis rendu).
5. **Commande `option`** (`USER`) : `list [espace]`, `get`, `set <id> <valeur>`, `reset <id|--all>` ; complétion des identifiants et des valeurs, détail dans les `data`. Tests : `OptionGenComTest`.
6. **Options du moteur.** `EngineOptionKeys` (constantes publiques) enregistrées par `EnginePlugin`. `ColorService` ne lit plus de configuration : `setPicture` règle sans enregistrer, l'option enregistre ; `DISPLAY_CONFIG`, ses clés, `configs/mightylib/display.json`, `PictureGenCom` et le réglable des vibrations supprimés ; facteur des vibrations par joueur. Les deux jeux n'utilisent aucune API retirée. Usages à migrer : `Gamepads2D`, `GamepadGenCom`, `ReferenceImagesGLTest` et les tests listés au contexte.
   Vérifier que chaque effet marche sans fenêtre (`players().gamepads()` y est `null`).
7. **Lua.** Module `options`, fonction `get`, dans `EngineScriptModules`. Test : `ScriptOptionsModuleTest`.
8. **Démo, manuel, docs** (sections suivantes), puis vérifications finales.

## Démo et manuel
- `SaveSlots2D` (données du joueur, sans zone jusqu'ici : la découper en `slots` et `options` par `DemoZones.place`) : zone `options` : une option de chaque type, déclarée par `DemoPlugin`, montrée et changée avec les composants existants (`CheckBox`, `Slider`, `ValueSelector`), retour aux défauts. `SoundMap2D` et `Gamepads2D` : lire les options au lieu de garder leur propre valeur.
- Manuel : guide anglais « Options of the player » et son exemple testé (`PlayerOptions`) ; `HarborSounds` (volumes et plongée corrigés), `GamepadFeedback`, guides « Sounds » et « Gamepads » mis à jour.

## Documents à mettre à jour à la fin
- `docs/architecture/` : nouveau `options.md` et sa ligne dans `index.md` ; `plugins-registre.md`, `demarrage.md`, `son.md`, `entrees.md`, `rendu-couleur.md`, `ressources-cpu.md` (configuration `display` retirée), `donnees-joueur.md`, `scripts.md`, `demo.md`.
- `docs/debug-tools.md` (`option`, `picture` retirée), `docs/tests.md`, `docs/decisions.md` (option et réglable, deux volumes, défauts en code, deux portées), `docs/bonnes-pratiques.md` si une règle change.
- `docs/limites.md` : « Son sans focus » retirée ; « Réglage global de densité » réécrite sans renvoi à `current.md`.
- `docs/later.md`, « Entrées : remappage et manettes » : ajouter la demande de Dualz (ajouter une liaison à une action d'un plugin précédent sans recopier les siennes, `extend(MenuActions.UP, …)`), puis supprimer la ligne de `C:\Autres\Projet\Dualz\docs\manques-moteur.md`.
- `docs/futur-discussion.md` : « Sauvegardes et réglages » sans les réglages persistants.
- `docs/current.md` : ligne de l'objectif supprimée ; « Réglages d'affichage » et « Écran d'options » relus au regard de l'API.
- `docs/notes-moteur.md` d'Historia et de Dualz : déclarer ses volumes et options, réinstaller le moteur.
- Supprimer ce plan (`/pr-ml`).

## Hors périmètre
- Affichage du joueur, écran d'options, page des touches : `current.md` et `later.md`.
- Densité des particules, échelle du tremblement de caméra : un jeu les déclare et les applique lui-même ; densité dans `limites.md`.
- Filtres de la console (`console logs`, `console data`) : état de développeur, pas une option du joueur ; à inscrire dans `limites.md`.
- Options déclarées par un script Lua : le registre est gelé avant le chargement des scripts.
- Identifiant d'option renommé d'une version du jeu à l'autre : `limites.md`.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.6, effort `high` (API publique durable, ordre de démarrage, calcul des gains).
- Discussion A, étapes 5 à 8 : Sonnet 5.6, effort `medium` (migration, commande, docs sur un modèle fixé).
- Discussion B : Opus 5.6, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/options-declarees.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant l'étape 5, où la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/declared-options`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (`SaveSlots2D` zone `options` : changer chaque option, relancer, les retrouver, puis revenir aux défauts ; volume réglé puis étouffement dans `SoundMap2D` ; son coupé par Alt+Tab ; vibrations d'une vraie manette dans `Gamepads2D`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/declared-options`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2026-12-26)
**Fait** : les huit étapes, un commit chacune (démo, manuel et docs à part), plus un commit de corrections de montages de test.

**Écarts au plan**
- `SoundOptions.volume(identifiant)` et `SoundOptions.nodeVolume(nœud)` (l'effet) au lieu d'un seul `volume(identifiant, nœud)` : une option et son effet s'enregistrent séparément, et l'effet sert aussi à une option écrite autrement.
- Effets appelés à un seul endroit, le début d'`Engine.loadResources`, commun aux moteurs avec et sans fenêtre.
- `replace(option)` garde l'effet du plugin précédent et exige la même classe de valeurs ; `replace(option, effet)` le change.
- `version()` ne bouge que si une valeur change. Choix absent de la machine : INFO, défaut, valeur gardée ; le défaut d'une liste dynamique n'est pas vérifié.
- Un volume sur un nœud absent de l'arbre de gains est une erreur rapportée (relancée en mode strict) : un test qui démarre le plugin d'un jeu doit lui donner son arbre (`LayeredTextureLoaderTest` corrigé).
- Les effets s'appliquent après la création des services : un réglage fait dans la fabrique d'un service (panoramique, volume général) est remplacé par l'option du moteur ; changer son défaut par `defaultValue` (`SoundBenchEngine` corrigé).
- Un groupe de sons à volume 0 garde ses voix (règle des groupes : toutes ou aucune).
- `IColorService.resetPicture` retiré : `resetPage(EngineOptionKeys.PICTURE_PAGE)` le remplace.
- Module Lua écrit en Lua (colle `options.lua`), comme `random` : une signature Java ne peut pas rendre un type qui dépend de l'option.
- `Sound2D` (zone `positional`) lit aussi l'option du panoramique. `SaveSlots2D` passe en interface fixe (`DemoZones.screen`) : ses composants sont à l'écran.

**Vérifié**
- Suite complète en trois parties lancées ensemble : bibliothèque 4886 tests, kit 535, démo 392, exemples du manuel 92 ; cinq échecs, tous dus aux deux montages ci-dessus, corrigés dans ffe54afa et relancés avec les tests qui s'en servent (`MapSoundFactoryTest`, `SoundComponentTest`, `SoundDeclarationTest`, `ScriptDataTest`, `DescribedSoundsGenComTest`, `MusicGenComTest`, `LayeredTextureLoaderTest`) : tout passe. La suite complète n'a pas été relancée ensuite (le CI la refait).
- `python tools/manual.py build` et `python -m unittest discover -s tools/tests` (229 tests) : passent.
- En jeu (`scenario.py`, sur ffe54afa) : options de `SaveSlots2D` changées au clavier et par la commande, rendues à leur défaut ; dans `SoundMap2D`, volume à 0,5 puis assourdissement et retour : le volume du joueur reste (0,2 × 0,25, puis 1 × 0,25) ; `leakcheck SaveSlots2D` sans fuite, 0 erreur, 0 avertissement. Zone `options` vue sur une capture.

**À vérifier à la main**
- `SaveSlots2D`, zone `options` : changer chaque option à la souris, relancer la démo, les retrouver, puis « Back to the defaults ».
- `SoundMap2D` : `option set demo:sound.sfx 0.5`, puis G deux fois : le son revient au volume réglé, pas au maximum.
- `option set mightylib:sound.muted_without_focus on`, puis Alt+Tab : silence, et le son reprend au retour.
- `Gamepads2D`, vraie manette : croix haut et bas, puis une vibration : sa force suit l'option, et elle est retrouvée au lancement suivant.

**Hors du dépôt** : notes ajoutées aux `docs/notes-moteur.md` d'Historia et de Dualz, ligne « Ajouter une touche à une action du moteur » retirée de `docs/manques-moteur.md` de Dualz (rangée dans `later.md`) ; non commitées dans ces dépôts.
