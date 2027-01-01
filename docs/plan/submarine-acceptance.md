# Plan — Test d'acceptation du défilement au pixel d'écran : le jeu du sous-marin

**Statut : validé (2027-01-01).** Dernier objectif de `docs/current.md` (« Défilement au pixel d'écran sous `INTEGER` »).

Décisions prises :
- Jeu de la démo `Submarine2D` : tir à défilement horizontal automatique, un sous-marin dans une grotte.
- Une plongée de 90 s environ : eau libre, grotte sombre, gros ennemi avec zoom arrière ; trois vies, score, résultat, recommencer.
- Joué dans la fenêtre principale, passée en 480 × 270 `INTEGER` le temps de la scène.
- Le défilement fin est une option déclarée par la démo, éteinte par défaut ; aucune API nouvelle pour elle.
- Images faites par un script Python de `tools/`.
- Le moteur mesure le temps GPU de la frame entière (`stats`).
- Coût mesuré sur la puce AMD intégrée du PC de l'utilisateur et sur sa RTX 4080 SUPER.

## Pour démarrer
- Lire : `docs/current.md` ; `docs/architecture/contextes-fenetres.md` (« Finesse de la surface »), `camera-2d.md` (unités, arrondi, caméra qui suit), `rendu-formes-2d.md` (image répétée, défilement), `decoupe-2d.md`, `eclairage-2d.md` (pixels sous une surface plus fine, grilles d'occultants), `effets-ecran-2d.md` (pixels virtuels), `options.md`, `demo.md` ; `demo/CLAUDE.md` ; `docs/manuel.md` avant les pages du manuel. Par extraits.
- Branche suggérée : `feature/submarine-acceptance`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py`, en prévenant l'utilisateur (une fenêtre s'ouvre).

## Contexte : ce qui existe
- **Le réglage** : `ESurfaceResolution` (`VIRTUAL` par défaut, `WINDOW`), `EngineConfig.setSurfaceResolution`, `WindowConfig.setSurfaceResolution`, `WindowContext.setSurfaceResolution` (à la frame suivante), commande `window surface <virtual|window>`. `WindowInfo.getSurfaceScale()` = `k`, seule source. Démo : touche H dans `JavaPlatformer2D` et `PhysicsCrates2D`, qui jouent dans une fenêtre à part.
- **Tests par brique**, kit `mightylib-test` : `FineSurfaceGLTest` (vue, scissor, écrans, fondu), `FineSurfaceLightGLTest` (lumière, ombres, lueur, découpe), `FineSurfaceStrokeGLTest` (traits), `FineScreenEffectsGLTest` (flou, tremblement, halo). **Aucun ne dessine tout ensemble** ni plusieurs fonds à des vitesses différentes : c'est ce que ce plan ajoute.
- **Fenêtre principale** : `WindowContext.setScaleMode`, `setSurfaceResolution`, `setBorderColor`, `setDisplay` ; la taille virtuelle se change par `context().getWindow().setVirtualSize(l, h)` (public, rien sur `WindowContext`).
- **Options** : `Option.toggle(…)` et `registry.options().register(option, effet)` (`IOptionEffect.apply(moteur, valeur)`), modèle `DemoOptions`. Les effets sont tous appelés une fois dans `Engine.loadResources`, avant la première scène, puis à chaque changement.
- **Jeu modèle** : `Throw2D` et `scenes/throwing/` (`ThrowLevel` sans GL, `ThrowMenus` sur `TextMenu`, `ThrowHud`, `ThrowField`), tests `Throw2DTest`, `ThrowLevelTest`, `Throw2DReplayTest`. Images : `tools/generate_throw_images.py` (`write_png` de `generate_layers.py`).
- **Autres modèles** : `scenes/lighting/CutoutRoom` (roche creusée : collisions `CutoutArcadeGrid`, ombres `CutoutOccluderGrid`, dessin coupé), `MapLightsZone` (`TileMap` construite en Java), `BloomZone`.
- **Mesure GPU** : `GpuTimer` (`GL_TIME_ELAPSED`, anneau de 4, jamais d'attente) pour la lumière, la lueur et les effets. OpenGL n'admet qu'une mesure `GL_TIME_ELAPSED` à la fois : un `GpuTimer` autour de la frame ferait échouer les trois autres. `stats` n'a donc pas de temps GPU de la frame.
- **Rejeux** : seules les scènes et les entrées de la fenêtre principale sont enregistrées ; `DemoReplaysGLTest` rejoue chaque scène de la démo.
- **Panneau F1** (`DemoHelp`) : taille du texte prise à sa création sur la taille virtuelle (8 au moins). Le créer **après** le passage en 480 × 270.

### Ce que font les autres moteurs
Godot oppose `viewport` (petite image agrandie) et `canvas_items` (positions plus fines que le pixel) ; notre `WINDOW` suit le second. Unity rend exclusifs la petite image agrandie et l'arrondi au pixel, et sa petite image garde les sprites tournés en gros pixels (chez nous : limite `[3]`). Phaser 4 en fait un réglage de rendu. Les tremblements signalés viennent souvent du suivi de caméra, de l'arrondi et de la parallaxe : les trois sont dans le test.

## Décisions
- **Ce que l'acceptation prouve de plus que les tests par brique** : les briques composées dans un même jeu, avec cinq vitesses à l'écran en même temps (vue, trois fonds, sprites). Genre différent d'Historia : la vue avance seule, à vitesse non entière, sans personnage suivi ni salles.
- **Rôle de chaque système** : trois fonds en `RepeatedImageRenderer` ; roche en tuiles ; phare du sous-marin, lampes et méduses en lumières, dont le phare à ombres ; explosions qui creusent la roche (découpe, collisions et ombres) ; bloom des méduses et des tirs ; tremblement aux explosions ; torpilles tournées ; zoom du gros ennemi ; interface par `screenCamera2D()`, hors des effets.
- **Facteurs de parallaxe 1/8, 1/4 et 1/2** : à une distance multiple de 8 pixels virtuels, tous les fonds tombent sur un pixel virtuel entier. L'image « à l'arrêt » y est comparable entre les deux réglages ; ailleurs, elles diffèrent à raison (chacune arrondit à son pas).
- **Vitesse de la vue 2,6 tuiles par seconde** (16 pixels par tuile : 41,6 pixels par seconde, jamais un pas entier par tick).
- **Exceptions admises à « même aspect à l'arrêt »**, déjà dans `limites.md` et le manuel : sprite tourné et zoom non entier (plus fins), halo du bloom (lisse), occultant mobile (un demi-pixel virtuel).
- **Option `demo:submarine.smooth_scrolling`**, portée machine (elle dépend de l'écran et de la carte), page « Display ». Son effet n'agit que si `Submarine2D` est la scène en cours : sinon il changerait le menu de la démo. La scène applique la valeur à son `launch`. Le manuel montre la forme simple, sans cette condition, d'un jeu entier en pixel art.
- **Réglages rendus en sortant** : taille virtuelle, mode, finesse et bandes de la fenêtre principale, lus à l'entrée, rendus dans `unload()`, y compris quand la scène est quittée par une commande.
- **Temps GPU de la frame par deux horodatages** (`GL_TIMESTAMP`, `glQueryCounter`, OpenGL 3.3), qui s'emboîtent avec `GL_TIME_ELAPSED`. Une paire par fenêtre, dans son contexte (les requêtes ne se partagent pas), sommées ; même règle que `GpuTimer` : anneau, jamais d'attente, -1 avant le premier résultat.
- **Le coût est mesuré et écrit, pas optimisé** : un coût gênant devient une ligne de `limites.md` avec sa cible.

## Étapes (une par commit)

### 1. Moteur : temps GPU de la frame dans `stats` (fusionnable seule)
- Nouveau `graphics/internal/GpuFrameTimer` (interne), sur le modèle de `GpuTimer` : `begin()`, `end()`, `poll()`, `lastNanos()`, `release()` ; requêtes derrière une interface pour un test sans GL.
- Posé autour du dessin de chaque fenêtre dans `Context.displayWindows()`. Libéré avec la fenêtre ; les requêtes restent comptées par `GLContext`.
- `EngineStats` : `countFrameGpuNanos` (relais `MainUtilsAccess`), `getFrameGpuMs()` avec sa Javadoc (toutes les fenêtres, moyenne par frame de la dernière seconde, quelques frames en retard, -1 sans résultat ; les SVG dessinés en images avant les vues et l'échange n'y sont pas), champ `frameGpuMs` de `toJson`.
- Tests : `GpuFrameTimerTest` (sans GL : anneau plein sauté, résultats dans l'ordre, rien après `release`) ; kit : `frameGpuMs` ≥ 0 après quelques frames, lumière et effets toujours mesurés en même temps, aucune fuite à la fermeture d'une seconde fenêtre.
- En jeu : `python tools/scenario.py "scene Lighting2D" wait-loaded sleep:1.5 "?stats frameGpuMs lights2D screenEffects2D"`.

### 2. Images et lot de ressources
- `tools/generate_submarine_images.py` : sous-marin, torpille, mine, méduse, gros ennemi, explosion, tuiles de roche (16 × 16), trois fonds dont les bords gauche et droit se rejoignent. Lot `submarine`, `"qualityType": "pixelart"` pour toutes.
- `licence.md` : images faites par le code du dépôt.

### 3. Règles du jeu, sans GL
- `scenes/submarine/` : `SubmarineLevel` (distance, trois tronçons, apparitions, tirs, vies, score, phases `READY`, `DIVE`, `BOSS`, `RESULT`), `SubmarineRock` (roche : `TileMap` faite en Java, `CutoutSet2D` au PPU 16, une zone ronde par explosion, zones sorties de la vue retirées), et les classes des ennemis.
- Hasard : un flux nommé de la démo (`engine.random()`), pour que la partie se rejoue.
- Accès de test (package-private) : poser la plongée à une distance donnée, tous ses éléments à leur place.
- Tests `SubmarineLevelTest` : les 90 s jouées jusqu'au résultat, vie perdue contre la roche, tir qui creuse puis laisse passer, zones retirées, même partie avec la même graine.

### 4. Scène, option et pause
- `Submarine2D` (groupe `GAMES`, sorte `SAMPLE_GAME`, ligne dans `DemoScenes`, raison dans `SEPARATE` de `DemoScenesTest` : vue qui avance seule, seul jeu de tir, acceptation du défilement fin). Pas de `DemoCamera.free` : la vue avance seule.
- `launch` : fenêtre principale en 480 × 270 `INTEGER`, PPU 16, finesse de l'option, puis `DemoHelp`. `unload` : réglages rendus.
- Vue menée par un `FollowCamera2DComponent` sans lissage sur un point qui avance (`ITarget2D`), fonds par leur décalage. Zoom arrière progressif jusqu'à 0,75 pour le gros ennemi.
- Actions `demo:submarine_*` dans `ActionId` (haut, bas, gauche, droite, tirer), clavier et manette.
- `SubmarineMenus` : pause (Échap : reprendre, « Smooth scrolling: on/off », recommencer, menu de la démo) et résultat. Choisir l'entrée change l'option, l'effet agit à la frame suivante, derrière la pause.
- Option dans `DemoOptions`.
- Réglable `demo:submarine.window_factor` (entier, 0 = ne rien faire, 1 à 5) : fenêtre de 480 × 270 fois ce facteur, pour la mesure.
- Tests `Submarine2DTest` : option gardée et appliquée, sans effet hors de la scène ; réglages de la fenêtre rendus en sortant ; rejeu d'une partie (`Submarine2DReplayTest`) ; tests communs de la démo (fumée, rejeux, aide).
- En jeu : `python tools/scenario.py "scene Submarine2D" wait-loaded "?window" "window surface window" "?window" "leakcheck Submarine2D"`.

### 5. Le test d'acceptation
`SubmarineAcceptanceGLTest` (démo), par la seule API publique et le kit, à `k` = 2, 4 et 5 (fenêtre cachée de 480 × 270 fois `k`) :
- **À l'arrêt** : partie posée à trois distances multiples de 8 pixels (une par tronçon, zoom 1), en pause. L'image `WINDOW` est celle de `VIRTUAL`, pixel pour pixel, sans les dessins tournés ni le bloom ; lumière, ombres, découpe et interface comprises. Avec le bloom : moyenne de chaque pixel virtuel à deux niveaux près (à ajuster et à justifier à l'écriture).
- **En mouvement** : chaque élément seul (trois fonds, roche, sous-marin, interface) sur 60 images successives : sa place est celle de sa position exacte à un pixel de fenêtre au plus, et il ne recule jamais. L'interface ne bouge pas.
- **Réglage éteint** : l'image est la même avant, puis après un passage par `WINDOW`.
- Un défaut trouvé dans le moteur : le corriger dans un commit à part avec un test qui le reproduit. Un problème de conception : s'arrêter et demander.

### 6. Mesure du coût
- Petit script `tools/surface_cost.py` : lance la scène (pause aux trois tronçons), vsync coupée, pour `k` = 2, 4 et 5, réglage éteint puis allumé ; après chauffe, médiane de plusieurs `stats` (`frameGpuMs`, `lights2D.imageGpuMs`, `screenEffects2D.gpuMs`) ; une table en texte avec le nom de la carte (`GL RENDERER` du journal). Viser une minute environ par carte.
- RTX 4080 SUPER : lancé par Claude, en prévenant. **Puce AMD** : l'utilisateur branche l'écran sur la carte mère et relance la même commande ; vérifier que le nom de la carte est bien celui de la puce AMD, sinon la mesure ne vaut rien.
- Une carte peu chargée baisse sa fréquence et gonfle les millisecondes : comparer éteint et allumé dans le même lancement, et le dire à côté des chiffres.
- Si la puce AMD n'a pas pu être mesurée : l'écrire dans le bilan, garder la ligne dans `current.md`.

### 7. Manuel et documents
- `manual/en/guides/pixel-perfect-display.md`, section « Scrolling by screen pixels » : **laisser le joueur choisir** (option et effet, exemple testé dans `manual/examples`), ce que cela coûte (chiffres de l'étape 6), renvoi vers `Submarine2D`. `scrolling-backgrounds.md` : une phrase sur les fonds avec une surface fine, avec le lien.
- Documents ci-dessous, puis suite complète, `scenario.py` et `manual.py build`, une fois.

## Démo
Une nouvelle scène, `Submarine2D` : genre trop différent des autres jeux d'exemple. Exemple du manuel : l'option du joueur et son effet.

## Documents à mettre à jour à la fin
- `docs/architecture/demo.md` : le jeu du sous-marin, au présent. `contextes-fenetres.md` : la démo et le test d'acceptation dans « Finesse de la surface », coût mesuré.
- `docs/debug-tools.md` : `frameGpuMs` dans `stats`, `surface_cost.py` dans « Profilage ».
- `docs/decisions.md` : temps GPU par horodatages ; défilement fin laissé à l'option du jeu et non du moteur, avec leurs raisons.
- `docs/limites.md` : ce que la mesure ou le test laisse, avec sa priorité.
- `docs/tests.md` : les tests ajoutés. Plancher de couverture relevé si le total monte.
- `licence.md` : images générées.
- `docs/current.md` : objectif retiré. Le point est alors fini : ne garder que l'en-tête et proposer à l'utilisateur de discuter du suivant (`later.md`, d'abord « Thème, tailles automatiques et langues »).
- **Notes pour les jeux** (marquées « (moteur, branche `feature/submarine-acceptance`) », demandent de réinstaller le moteur) :
  - Historia, `docs/notes-moteur.md`, section « Salles » : remplacer la ligne « Défilement au pixel d'écran (… pas encore fait) ». Allumer le réglage ; faire passer `RoomPlay.toPixel`, `Player.drawPixelX`/`drawPixelY`, `Stone.drawPixelX`/`drawPixelY` et leurs lecteurs (`PlayerBoxes`, `StoneSprite`, la laisse) par `Camera2D.snapToPixel` ; ces méthodes rendent des `int` en pixels, à changer en unités ; option du joueur sur le modèle du guide.
  - Dualz, `docs/notes-moteur.md` : réglage disponible (déjà en `INTEGER`, 640 × 480, donc `k` = 2 en 1080p et 3 en 1440p), option sur le même modèle, rien d'obligatoire.
- Les deux `docs/manques-moteur.md` étaient vides à la planification (2027-01-01) : rien à y retirer.
- Supprimer ce plan (par `/pr-ml`).

## Hors périmètre
- Sprites tournés en gros pixels sur une surface fine, `WINDOW` en `FIT`, occultation fine : `limites.md`, déjà notés.
- Option fournie par le moteur pour la finesse : non retenue (choix de style de chaque jeu).
- `WindowContext.setVirtualSize` : `getWindow().setVirtualSize` suffit ; à noter dans `limites.md` (`[3]`) si son usage gêne à l'étape 4.
- Sons nouveaux, menu de départ, plusieurs niveaux : sans rapport avec le défilement.
- Optimisation du coût GPU.

## Questions restantes
Aucune.

## Modèles recommandés
- **Étapes 1, 3, 4 et 5** : Opus 5.6, effort `high` (mesure GPU dans la boucle, structure du jeu, test d'acceptation délicat).
- **Étapes 2, 6 et 7** : Sonnet 5.6, effort `medium` (images, script de mesure, documents).
- **Discussion B** : Opus 5.6, effort `high` (gros diff à relire au regard du critère de fin).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/submarine-acceptance.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/submarine-acceptance`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur :
  - `Submarine2D` en plein écran, réglage éteint puis allumé dans la pause : fonds, roche et sous-marin glissent sans pas visibles ni tremblement entre eux ; lumière et ombres gardent leurs gros pixels ;
  - zoom du gros ennemi et torpilles tournées : plus fins, sans scintiller ;
  - la même partie à la manette ;
  - retour au menu de la démo : fenêtre comme avant ;
  - mesure sur la puce AMD (étape 6).

  La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/submarine-acceptance`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2027-01-01)
**Fait** : les sept étapes, un commit chacune, sauf la mesure sur la puce AMD (ligne gardée dans `docs/current.md`). Notes écrites dans `docs/notes-moteur.md` d'Historia (« Salles ») et de Dualz (« Affichage »), non commitées : ces dépôts ont d'autres changements en cours.

**Écarts au plan**
- Test d'acceptation, à l'arrêt : un niveau d'écart toléré sans bloom ; avec bloom, la moyenne de chaque pixel virtuel à deux niveaux près, jusqu'à quatre pour au plus un pixel sur mille (cœur d'une méduse, halo coupé au maximum). Panneau d'aide F1 exclu : sa police lisse est voulue plus fine.
- Argument `distance` de la scène et propriété `demo.fps` (70 par défaut), pour la mesure : limitée à 70 images par seconde, la carte baissait sa fréquence et les chiffres ne voulaient rien dire.
- Bug relevé, non corrigé : `LayersTileMapRenderer` déchargé deux fois (`docs/limites.md`) ; la scène fait un renderer par plongée.

**Vérifié**, sur le commit `7b38a9e73` (seul ce bilan le suit)
- `mvn -o -q test` : 6237 tests de la bibliothèque, 905 du kit, 572 de la démo, 137 du manuel, aucun échec, 36 sautés. Le test d'acceptation passe à `k` = 2, 4 et 5.
- `python -m unittest discover -s tools/tests` : 281 tests. `python tools/manual.py build` : les deux langues construites.
- `scenario.py` : `Submarine2D` en `VIRTUAL` puis `WINDOW` (surface 480 × 270 puis 960 × 540), argument `96`, fenêtre rendue à `Sprites2D` (`FIT`, 1280 × 720), aucune fuite, 0 erreur, 0 avertissement.
- `surface_cost.py` sur la RTX 4080 SUPER, avec Dualz ouvert à côté mais peu actif (carte à 2 % avant la mesure) : chiffres réguliers d'un endroit à l'autre, dans `architecture/contextes-fenetres.md`.
- Pas lancé : `tools/coverage.py`, donc plancher de couverture inchangé (92).

**À vérifier à la main**
- `Submarine2D` en plein écran, réglage éteint puis allumé dans la pause : fonds, roche et sous-marin glissent sans pas visibles ni tremblement entre eux ; lumière et ombres gardent leurs gros pixels.
- Zoom du grand ennemi et torpilles tournées : plus fins, sans scintiller.
- La même partie à la manette.
- Retour au menu de la démo : fenêtre comme avant.
- Mesure sur la puce AMD : écran branché sur la carte mère, `python tools/surface_cost.py`, nom de la carte à vérifier en tête.
