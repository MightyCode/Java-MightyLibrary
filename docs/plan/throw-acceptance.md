# Plan — Test d'acceptation : `Throw2D`, un concours de lancer du menu au résultat

**Statut : validé.** Dernier objectif du gros point « Briques de jeu demandées par Dualz » (`docs/current.md`). **Remplace `docs/plan/duel-acceptance.md`** (plan abandonné, commité seul sur la branche `feature/duel-acceptance`, qui n'est pas à reprendre).

But : une nouvelle scène de la démo, `Throw2D`, un concours de lancer au tour par tour, enchaîne menu, partie et résultat par la seule API publique avec les sept briques du point, chacune dans **un autre rôle que dans Dualz**, et une partie s'y rejoue à l'identique à graine fixe.

Ce que ce test prouve de plus que les tests par brique (sa seule raison d'être) :
- **la composition** : les défauts entre briques (touche tenue après un menu ou une pause, inactivité pendant une pause, son et défilement sans effet sur la partie) ;
- **un autre usage** que celui pour lequel chaque brique a été écrite, donc qu'elle est générale ;
- **un filet permanent** dans le CI du moteur, où Dualz n'est pas.

Le produit du point est aussi la liste des frottements de l'API publique trouvés en l'écrivant, tous corrigés dans la branche.

## Pour démarrer
- Lire : `docs/current.md`, `demo/CLAUDE.md`, `docs/architecture/demo.md` (lignes des jeux échantillons, dont `Duel2D` comme modèle de scène à phases), puis, au moment de chaque étape, le seul fichier d'architecture de sa brique : `gui.md` (`TextMenu`), `rendu-formes-2d.md` (images répétées et défilement), `entrees.md` (`heldTime`, `idleTime`, joueurs), `son.md` (panoramique direct, son suivi), `rendu-texte.md` (police pixel art et ses styles), `hasard.md` (flux nommés), `temps.md` (pauses nommées), `actions-differees.md` (phases), `kit-de-test.md`. Pour le manuel : `docs/manuel.md`.
- Branche de sujet depuis `dev` : `feature/throw-acceptance`. Elle a besoin de `feature/seeded-random` : si cette branche n'est pas encore fusionnée dans `dev`, partir d'elle.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- Jeux échantillons de la démo (groupe `GAMES`, sorte `SAMPLE_GAME`, `scenes/DemoScenes.java:103-111`) : `JavaPlatformer2D`, `LuaPlatformer2D`, `Duel2D`. Chacun a sa raison dans la table `SEPARATE` de `DemoScenesTest` (`:39`).
- `Duel2D` (`scenes/Duel2D.java`, `scenes/duel/`) : modèle à deux joueurs proche de Dualz, **laissé tel quel**. À réutiliser comme modèle d'écriture seulement : niveau sans GL (`DuelLevel`) qui reçoit ses `IInputs` et ses `Random`, phases par `phases(Enum.class)`, pause nommée (`Duel2D.pauseWhile`), entrées rendues dans `unload`.
- Briques de `mightylib` (toutes présentes, testées seules, guides du manuel écrits) :
  - menu : `graphics/gui/TextMenu` (+ `TextMenuEntry` : `setEnabled`, `setVisible`), `setInputs(IInputs)`, `setupActions`, `setFont`, sons de déplacement et de validation ; modèle `scenes/GUIWidgets2D.java:250` ; colonne verticale seule, pas d'entrée à valeur (`docs/limites.md:338`) ;
  - défilement : `graphics/renderer/_2D/shape/RepeatedImageRenderer` + `Scroll2D` (`setSpeed`, `setClock`, `drive(repère)`), modèle `scenes/sprites/ScrollingZone.java:62` ;
  - touche tenue : `IInputs.heldTime(action)` (`inputs/IInputs.java:49`) : secondes réelles, tourne en pause, 0 au tick de l'appui et une fois relâché, garde son temps à travers un changement de scène ;
  - inactivité : `IInputManager.idleTime()` et `resetIdleTime()` (toute la fenêtre, tous périphériques), exemple `scenes/Inputs2D.java:315` ;
  - son à gauche ou à droite : `sound().playOnce(son, null, volume, hauteur, pan)`, `SoundSettings.pan`, `ISound.setPan` pour un son suivi ;
  - police : `EngineResources.PIXEL_FONT` (chargée par le moteur), `PIXEL_FONT_BOLD` et italiques à déclarer dans un lot du jeu (`TextureData` et `FontFace` du même nom) ; nette aux tailles 16, 32, 48, à position et zoom entiers ;
  - hasard : `engine().random().game()`, `effects()`, `sounds()`, `stream(id)`, `setSeed`.
- Kit de test : `SceneRunner` (`start`, `untilLoaded`, `frames`, `key`, `keyHold`, `resetRandom`, `resetGameTime`), `TestEngine` (`RANDOM_SEED`, `player(n).press/hold/release`, pas fixe).
- Boîtes `docs/manques-moteur.md` d'Historia et de Dualz : vides à la date du plan, rien à ranger.

## Décisions
1. **Le test d'acceptation est un jeu d'un autre genre que Dualz** : concours de lancer au tour par tour, nouvelle scène `Throw2D` (`scenes/Throw2D.java`, `scenes/throw/`), groupe `GAMES`, sorte `SAMPLE_GAME`. `Duel2D` n'est pas modifié. Règle durable, à écrire dans les docs (étape 1) : le test final d'acceptation d'un point n'est jamais l'usage qu'en fera le jeu demandeur ; seuls les tests simples par brique peuvent y ressembler ; un plan dit ce que son acceptation prouve de plus qu'eux.
2. **Règles du jeu** (petites exprès : ni combat, ni collision entre objets) : 1 à 4 joueurs, trois lancers chacun à tour de rôle, le meilleur compte ; à chaque tour un vent est tiré ; le joueur choisit son projectile, tient l'action pour doser la force, relâche ; le projectile vole (gravité, vent), touche un sol à bosses, la distance s'affiche ; classement à la fin.
3. **Rôle de chaque brique** (colonne de droite = ce que fait Dualz, à ne pas refaire) :

   | Brique | Dans `Throw2D` | Dans Dualz |
   |---|---|---|
   | `TextMenu` | menu de départ (« 1 player » à « 4 players », « Back ») ; **menu du tour** lu par le seul joueur dont c'est le tour (`setInputs`), avec une entrée grisée quand le projectile lourd, utilisable une fois par partie, est épuisé ; **menu de pause** par-dessus le jeu arrêté ; menu du résultat | menu avant le duel et au résultat |
   | défilement | deux ou trois couches de nuages à la vitesse du vent du tour (signée, changeante, parallaxe) ; sol qui défile à la vitesse du projectile une fois celui-ci arrivé aux deux tiers de l'écran ; poussière de l'impact dans le repère du sol (`drive`) | sol vertical à vitesse constante |
   | `heldTime` | une **quantité** : la force du lancer, jauge qui monte puis redescend | seuil « prêt » |
   | `idleTime` | pendant la visée : un indice après 5 s sans entrée, le tour passé (distance nulle) après 15 s | retour au menu |
   | panoramique | boucle de vent **suivie**, panoramique du côté vers lequel il souffle et volume selon sa force (`ISound.setPan`) ; impact joué à la position du projectile à l'écran | tir ponctuel du côté du tank |
   | police pixel art | chiffres de distance en 48, interface en 16, **style gras** pour le record, déclaré dans un lot de la démo | textes du jeu |
   | hasard à graine | vent de chaque tour par `game()` ; bosses du sol par un **flux nommé** (`stream(id)`) ; graine affichée ; « même vent » rejoue la partie par `setSeed` | hauteur de départ, débris |

4. **Menus du résultat** : classement, puis « Same wind again » (même graine, mêmes vents et même sol), « New wind » (autre graine), « Menu ». Menu de pause (Échap) : « Resume », « Menu », sous une pause nommée propre à la scène ; Échap depuis le menu de départ revient au menu de la démo.
5. **Le niveau est sans GL** (`throw/ThrowLevel`) : il reçoit l'`IInputs` du joueur du tour et ses `Random`, ne connaît ni les périphériques ni le son ni le défilement, et donne une trace d'état en texte.
6. **Sons synthétisés par un script Python versionné** (`tools/make_throw_sounds.py`, bibliothèque standard seule : boucle de vent, impact en trois variantes), création du projet, inscrits dans `licence.md` ; variante tirée du flux `sounds()`.
7. **Rejeu prouvé par une trace d'état** comparée tick par tick (phase, joueur du tour, vent, force, position du projectile, distances). Ni image de référence, ni son, ni effet visuel dans la trace.
8. **Guide court du manuel** « du menu au résultat » sur ce jeu, anglais et français, extraits pris d'un exemple testé, liens vers les guides des briques (qui gardent leurs exemples proches de l'usage courant).
9. **Tout frottement de l'API publique est corrigé dans la branche**, un commit par frottement avec son test ; un frottement qui ouvre un choix d'API (nom, modèle, nouveau type public) arrête l'implémentation pour une question, il n'est pas reporté.

## Étapes (un commit chacune, dans l'ordre)
Les étapes 2 à 9 ne se fusionnent pas seules ; l'étape 1 le peut.

1. **Docs : le critère et la règle** — `docs/current.md` : la ligne « Test d'acceptation » et le critère de fin décrivent `Throw2D` et non plus `Duel2D`. `docs/decisions.md` (section de la démo ou des tests) et `.claude/skills/planification-ml/current-md.md` : la règle de la décision 1.
2. **Niveau sans GL** — `throw/ThrowLevel.java`, `throw/EThrowPhase.java` (`MENU`, `CHOICE`, `AIM`, `FLIGHT`, `LANDED`, `RESULT`), `ThrowLevelTest`. Tours et manches, vent tiré à l'entrée de chaque tour, sol à bosses tiré du flux nommé une fois par partie, vol à pas fixe, distance, projectile lourd (moins sensible au vent, une fois par partie et par joueur), classement, trace. La force est donnée au niveau par la scène (étape 5), le niveau ne lit pas `heldTime`. Tests : ordre des tours, meilleur lancer retenu, vent qui pousse dans son sens, projectile lourd épuisé, égalité au classement, même graine = mêmes vents et même sol, autre graine = autres, rien ne bouge en pause.
3. **Scène, menus de départ et de résultat, police** — `scenes/Throw2D.java`, classes d'écran dans `scenes/throw/`, `DemoScenes` (description : deux phrases, 250 caractères, ni touche ni commande), ligne `SEPARATE` de `DemoScenesTest` (tour par tour sur un terrain qui défile, quand les autres jeux échantillons se jouent en même temps dans des salles ou des moitiés), `DemoHelp`, `SmokeCases` si besoin, lot de la démo pour `PIXEL_FONT_BOLD`. Caméra fixe (exception « jeu » de `demo/CLAUDE.md`). Tous les textes en police pixel art, tailles 16, 32 ou 48, positions entières ; graine affichée. Un joueur lit sa manette s'il en a une, sinon le clavier partagé. Tests (`Throw2DTest`, fenêtre) : parcours du menu au résultat à un et à deux joueurs, « Same wind again » redonne les mêmes vents, « New wind » en donne d'autres, menus et entrées rendus dans `unload` (`leakcheck`).
4. **Menu du tour et menu de pause** — phase `CHOICE` : `TextMenu` lu par le seul joueur du tour, entrée du projectile lourd grisée et sautée une fois épuisée. Pause : pause nommée de la scène, `TextMenu` par-dessus le jeu. Tests : l'autre joueur ne déplace pas le menu du tour ; l'entrée grisée ne se valide pas ; la pause de la console n'est pas levée par « Resume » ; « Menu » depuis la pause rend tout.
5. **Force par la durée tenue** — phase `AIM` : jauge qui monte jusqu'à 1,5 s puis redescend, force lue au dernier tick tenu (`heldTime` vaut 0 une fois relâché). Cas de composition, chacun avec son test : la touche qui a validé le menu du tour ne commence pas une charge (un appui lu dans `AIM` est exigé) ; une pause pendant la charge l'annule au lieu de la gonfler (`heldTime` tourne en pause). **Risque connu** : `heldTime` compte en secondes réelles ; si le kit ne le rend pas exact au tick près, le rejeu de l'étape 9 ne peut pas être identique : c'est alors un frottement (étape 10).
6. **Indice et tour passé sans entrée** — `resetIdleTime()` à l'entrée de `AIM` et de `CHOICE` ; indice affiché à 5 s, tour passé à 15 s. Tests : une entrée repousse les deux ; l'inactivité ne fait pas passer le tour pendant une pause (menu de pause ouvert, périphérique immobile) ; rien de tel pendant `FLIGHT`.
7. **Défilement** — couches de nuages (`RepeatedImageRenderer` + un `Scroll2D` par couche, vitesse = vent × facteur de la couche), sol (`Scroll2D` à la vitesse horizontale du projectile en vol, nulle sinon), poussière de l'impact dans un repère conduit par le sol ; tout suit le temps du jeu et se met à jour avant le niveau. Images : celles de `ScrollingZone` si elles conviennent, sinon de nouvelles images (création du projet, `licence.md`). Tests : les nuages changent de sens avec le vent, s'arrêtent en pause ; le sol n'avance qu'en vol ; ressources libérées.
8. **Sons** — `tools/make_throw_sounds.py`, fichiers de son et `.sound` dans `resources/sounds/`, `licence.md`. Boucle de vent suivie pendant `AIM` et `FLIGHT` (panoramique du côté vers lequel il souffle, volume selon sa force, arrêtée hors de ces phases et dans `unload`) ; impact par `playOnce` au panoramique de la position du projectile à l'écran. Le niveau reste sans son : la scène lit son état ou un rappel. Tests : signe du panoramique selon le vent et selon la position ; boucle arrêtée à la sortie.
9. **Test de rejeu et de composition de la scène** — `demo/src/test/.../scenes/Throw2DReplayTest.java` (test à fenêtre du kit). Parcours par `SceneRunner` : deux joueurs, choix, tenues de durées fixes, jusqu'au résultat, puis « Same wind again » et une seconde partie. Joué deux fois après `resetRandom()` et `resetGameTime()` : traces égales ; une autre graine donne une autre trace ; la trace est la même son coupé (les tirages du son ne touchent pas au flux du jeu).
10. **Frottements** — un commit par frottement trouvé aux étapes 2 à 9 (placé juste après l'étape qui l'a trouvé), avec son test et sa ligne de `docs/tests.md` ; règles de l'API publique (`docs/bonnes-pratiques.md`, points 7 et 16). Choix d'API ouvert : s'arrêter et demander. Candidats déjà visibles : force à lire au tick du relâchement, `heldTime` à travers une pause ou un menu, graine neuve pour « New wind », entrées d'un joueur sans manette sur un clavier partagé.
11. **Manuel** — exemple testé dans `manual/examples/` (un petit jeu à phases : menu, quantité dosée par une touche tenue, indice sans entrée, résultat), page de guide en anglais et en français, entrée de navigation, liens depuis et vers les guides des briques. `python tools/manual.py build`.
12. **Documents** (liste ci-dessous).

## Démo
- Nouvelle scène `Throw2D`, inscrite dans `DemoScenes` (groupe `GAMES`, sorte `SAMPLE_GAME`) avec sa ligne `SEPARATE` ; panneau d'aide `DemoHelp` (tenir pour doser, Échap pour la pause) ; F1, Page Up et Page Down ne sont pas prises.
- `Duel2D` et ses tests ne changent pas.

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : `Throw2D` au présent (phases, menus, force, inactivité, défilement, sons, police, trace de rejeu).
- Fichier d'architecture de chaque brique corrigée par un frottement ; `docs/architecture/kit-de-test.md` si le kit change.
- `docs/tests.md` : lignes de `ThrowLevelTest`, `Throw2DTest`, `Throw2DReplayTest`, tests des frottements, exemple du manuel.
- `docs/limites.md` : lignes prises par un frottement corrigé retirées ; rien d'ajouté par ce point sauf une limite que l'utilisateur a choisi de garder.
- `docs/decisions.md` : la règle de la décision 1 (étape 1), et toute règle durable fixée par un frottement.
- `licence.md` : sons et images créés.
- `docs/current.md` : l'objectif retiré ; le fichier est alors vide de points → il renvoie à la discussion du point en tête de `later.md` (« Options et menus du jeu »).
- `C:\Autres\Projet\Dualz\docs\notes-moteur.md`, marqué « (moteur, branche `feature/throw-acceptance`) » : seulement ce qui change ce que Dualz doit écrire (corrections d'API, pièges de `heldTime` après un menu ou une pause) ; réinstaller le moteur (par le jeu). `Throw2D` n'y est pas donné comme modèle de Dualz.
- Supprimer ce plan (par `/pr-ml`).

## Hors périmètre
- Toute modification de `Duel2D` (menu, sol, sons) : il reste le modèle simple à deux joueurs.
- Entrée de menu à valeur, sous-menus, défilement de `TextMenu` : `docs/limites.md`, « GUI ».
- Rejeu en jeu réel (delta variable) : `docs/limites.md`, « Hasard ».
- Branchement de Dualz sur ces briques : fait par le jeu, hors du critère.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 6, 9 et 10 : Claude Fable 5.2, effort `high` (règles et phases d'un jeu neuf, cas de composition, déterminisme, corrections d'API publique).
- Discussion A, étapes 7, 8, 11 et 12 : Claude Sonnet 5.6, effort `medium` (branchements, script de sons, manuel, docs).
- Discussion B (`/pr-ml`) : Claude Fable 5.2, effort `high` (scène neuve et corrections d'API à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/throw-acceptance.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/throw-acceptance`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, liste des frottements trouvés et de leur correction, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Throw2D` : menu de départ au clavier et à la manette ; menu du tour qui ne répond qu'au joueur du tour, entrée grisée après le projectile lourd ; jauge de force, charge annulée par une pause ; indice à 5 s et tour passé à 15 s ; nuages dans le sens du vent, sol qui défile en vol ; vent entendu du côté vers lequel il souffle, impact du côté du projectile ; chiffres nets, record en gras ; « Same wind again » redonne la même partie). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/throw-acceptance`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A)
**Fait** : les douze étapes. Scène `Throw2D` (menu, partie de un à quatre joueurs, résultat), ses images, ses sons, ses tests, le rejeu à graine fixe, un guide du manuel en anglais et en français (« From the menu to the result ») avec son exemple testé `StoneThrow`, les documents, la note à Dualz. `Duel2D` et ses tests sont intacts.

**Écarts au plan**
- Package `scenes/throwing/` au lieu de `scenes/throw/` : `throw` est un mot réservé de Java.
- Vol du projectile à pas fixe au rythme de l'horloge du jeu (`fixedDeltaTime × ticksMoved`), pas au temps donné par `onUpdate` : le sol (`Scroll2D`) avance ainsi, et le projectile tremblait devant lui.
- Images créées (`tools/generate_throw_images.py`) : nuages et terre.
- Toute la discussion sur Opus 5.6 (choix de l'utilisateur).

**Frottements**

| Trouvé | Suite |
|---|---|
| `Text.setText` ne disait pas qu'un texte identique ne coûte rien : la scène comparait d'abord | Javadoc, test sans allocation (`TextLayoutGLTest`), comparaison retirée de `ThrowHud` |
| `heldTime` : la touche qui a validé un menu garde sa durée, et la durée est revenue à 0 au tick du relâchement | Javadoc d'`IInputs`, guide « Hold a button, nobody playing » |
| `heldTime` et `idleTime` continuent en pause | guides : oublier la charge, `resetIdleTime()` pendant la pause ; aucune API |
| `onUpdate(seconds)` d'une phase et `Scroll2D` n'avancent pas du même pas | déjà dit par la Javadoc de `Scroll2D` ; rien de changé |
| Un objet hors `EntityWorld` s'interpole à la main | une entité le fait ; choix de la scène, rien de changé |

Aucun frottement n'a ouvert de choix d'API : aucune signature ne change.

**Vérifié**
- Suite complète sur `b74b5b4f` (`mvn -T 2 -o -q test`, 6 min) : 5 664 tests, aucun échec, 24 ignorés (21 bancs, 3 générateurs de pages que `manual.py` lance). Dont `Throw2DTest` 21, `Throw2DReplayTest` 3, `ThrowLevelTest` 12, `ThrowSoundsTest` 2, et la fumée des scènes.
- Tests Python sur `b74b5b4f` : 225, aucun échec.
- `manual.py build` sur `ccd79baa` : réussi ; les commits suivants ne touchent ni le manuel, ni un exemple, ni `tools/manual.py`.
- En jeu sur `b74b5b4f` (`scenario.py`) : menu, choix, lancer par une touche tenue simulée, capture en vol lisible ; `leakcheck Throw2D` : no leak ; 0 erreur, 0 avertissement.
- Pas fait : manette réelle, écoute des sons, `tools/coverage.py` (plancher non relevé), Error Prone et SpotBugs (`tools/analyse.py`).

**À vérifier à la main** (scène `Throw2D`)
- Menu de départ au clavier et à la manette ; menu du tour qui ne répond qu'au joueur du tour ; entrée du projectile lourd grisée après son lancer.
- Jauge de force, qui monte puis redescend ; charge annulée par une pause (Échap).
- Sans rien toucher : indice à 5 s, tour passé à 15 s.
- Nuages dans le sens du vent ; sol qui défile en vol, sans tremblement du projectile.
- Vent entendu du côté vers lequel il souffle, impact du côté du projectile.
- Chiffres nets, record en gras, textes lisibles sur les nuages.
- « Same wind again » redonne les mêmes vents et le même sol.
