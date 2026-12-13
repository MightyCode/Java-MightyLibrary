# Indicateur hors de la vue (`OffscreenIndicator2D`)

Statut : **validé** (2026-12-13, demande du jeu Historia : flèche semi-transparente au bord de l'écran vers le joueur sorti du cadre).

Décisions prises :
- un objet réutilisable `OffscreenIndicator2D` (package `scenes.camera`), sans allocation ;
- conversions sans allocation `Camera2D.worldToScreen` / `screenToWorld` ;
- caméra tournée : boîte à l'écran des 4 coins transformés (exacte sans rotation, prudente avec) ;
- point suivi : le centre de la boîte à l'écran, ramené dans le rectangle de la vue rentré des marges, arrondi au pixel ;
- marges : `setMargin(px)` et `setMargins(gauche, haut, droite, bas)` ;
- repère de l'écran : pixels virtuels, origine en haut à gauche, y vers le bas ; `Up` = haut de l'écran, même avec `invertView` ;
- pas de scène de démo, pas de page du manuel : Javadoc et tests seulement.

## Pour démarrer
- Lire `docs/architecture.md`, section caméra 2D (unités, PPU, arrondi `EPixelSnap`), et `Camera2D`.
- Branche : celle du worktree, partie de `dev` (`claude/indicateur-hors-vue-6c8472`).
- Compiler et tester avec les commandes de `CLAUDE.md`. Aucune vérification en jeu n'est demandée (pas de scène).
- Ne pas lancer `python tools/install.py` avant la fusion de `feature/animations` dans `dev` (un seul dépôt Maven local).

## Contexte : ce qui existe
- `mightylib/.../scenes/camera/Camera2D.java` : `writeView` écrit `view = S(zoom) · T(-pos arrondie) · R(rotation)`. `writeProjection` est une ortho de la taille virtuelle / PPU : y vers le bas sans `invertView`, y vers le haut avec. `getViewMatrix()` rafraîchit d'abord la vue `AUTO`. Un point du monde `w` est donc au pixel virtuel `(view · w).xy × ppu` (y retourné `H − …` avec `invertView`). `transformPosition` (écran → monde) alloue trois objets et ne retourne pas y avec `invertView` (seule `Game3D2D` s'en sert, qui dessine dans un FBO) : laissé tel quel.
- La boîte de vue du culling (`BatchStateTable.ViewBox`) est interne au lot : elle n'est pas réutilisée.
- `utils/math/geometry/EDirection` : 8 directions, plus `None` et `Undef`.
- Tests : `Camera2DTest`, `Camera2DPixelSnapTest` (fenêtre jamais créée faite par réflexion, taille virtuelle posée à la main), `Allocations` (kit de test de la bibliothèque) pour l'absence d'allocation.
- Ailleurs : libGDX `Camera.project`, raylib `GetWorldToScreen2D`, Unity `WorldToScreenPoint` donnent la conversion. L'indicateur lui-même est du code de jeu (rectangle rentré, point ramené, image par côté). Godot n'a que le test de visibilité (`VisibleOnScreenNotifier2D`).
- `manques-moteur.md` du jeu : sa seule ligne (`leakcheck` sans arguments de scène) n'a pas de lien avec ce sujet. Elle reste dans le fichier du jeu pour une prochaine planification, pour ne pas toucher `later.md` en parallèle de la branche des animations.

## Décisions
- `Camera2D.worldToScreen(float x, float y, Vector2f out)` : rend `out`, en pixels virtuels de l'écran (origine en haut à gauche, y vers le bas), par la vue écrite (arrondi, zoom, rotation compris), sans allocation (calcul à la main sur les coefficients de la matrice).
- `Camera2D.screenToWorld(float x, float y, Vector2f out)` : son inverse exacte, sans allocation. `transformPosition` reste tel quel (le cas `invertView` est noté hors périmètre).
- `OffscreenIndicator2D` : classe `final`. `setMargin(float px)`, `setMargins(left, top, right, bottom)` (valeurs < 0 ramenées à 0). `boolean locate(Camera2D camera, float minX, float minY, float maxX, float maxY)` : boîte du monde en unités, min et max dans n'importe quel ordre. Puis `x()`, `y()` (`int`) et `direction()` (`EDirection`).
- « Entièrement hors de la vue » : la boîte à l'écran des 4 coins ne touche pas le rectangle `[0, W] × [0, H]` de la taille virtuelle. Une boîte qui touche le bord compte comme visible. Visible : `locate` rend `false`, `direction()` vaut `None`, et le point est celui du centre ramené (toujours défini).
- Direction : gauche si `maxX < 0`, droite si `minX > W` ; haut si `maxY < 0`, bas si `minY > H` (repère de l'écran). Deux côtés dépassés : le coin (`LeftUp`…).
- Point : centre de la boîte à l'écran, ramené dans `[gauche, W − droite] × [haut, H − bas]`, arrondi par `Math.round`. Un rectangle vide (marges plus grandes que l'écran) se réduit à son milieu sur cet axe.
- Pas de NaN : une boîte aux coordonnées non finies rend `false` et `None`.

## Étapes
1. **Conversions de `Camera2D`** : `worldToScreen` et `screenToWorld`, Javadoc (unité, repère, `out` rendu, sans allocation). Tests dans `Camera2DTest` : aller-retour, accord avec `transformPosition` sans `invertView`, sous translation, zoom, rotation et PPU 16 ; `invertView` = y retourné ; arrondi `ON` suivi ; aucune allocation (`Allocations`).
2. **`OffscreenIndicator2D`** et `OffscreenIndicator2DTest` : visible et à cheval sur un bord = `false`/`None` ; chacune des 8 directions ; glissement le long d'un bord à la hauteur ou à l'abscisse du centre ; coin ; marges des quatre côtés ; marge trop grande = milieu ; arrondi au pixel entier ; PPU 16 et zoom 2 ; rotation de 90° ; `invertView` (`Up` = haut de l'écran) ; boîte non finie ; min et max inversés ; aucune allocation par `locate`.
3. **Docs** : `architecture.md` (section caméra 2D : conversions et indicateur, au présent), ligne des tests couverts de `CLAUDE.md` (`Camera2DTest`, `OffscreenIndicator2DTest`), `PublicFieldsTest`/`KitApiTest` si un test liste les types publics, `todo-jeu.md` du jeu (ligne à ajouter après `install.py`). Ne pas supprimer ce plan.

Les étapes 1 et 2 peuvent être fusionnées dans un seul commit si elles restent petites.

## Démo
Aucune (décision de l'utilisateur) : les tests sans GL suffisent.

## Documents à mettre à jour à la fin
- `docs/architecture.md` : caméra 2D (conversions, indicateur).
- `CLAUDE.md` : tests couverts.
- `docs/current.md` / `docs/later.md` : rien à retirer (le sujet n'y était pas). La seule ligne éventuelle est celle du hors périmètre `transformPosition`/`invertView`, dans `later.md`, section des bugs relevés.
- Supprimer ce plan (fait par `/pr-ml`).

## Hors périmètre
- `transformPosition` ne retourne pas y avec `invertView` : à noter dans `later.md` (bugs relevés), sans le corriger ici.
- Indicateur pour une boîte tournée exacte (test des 4 coins contre la vue tournée) : la boîte englobante à l'écran suffit au jeu.
- Exposition à Lua : avec `LuaPlatformer2D` (`current.md`).
- Page du manuel : avec les pages des systèmes existants (`later.md`).

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A : Opus 5.5, effort `medium` (petite API, maths simples).
- Discussion B (`/pr-ml`) : Opus 5.5, effort `medium` (petit diff).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/indicateur-hors-vue.md »)
- Faite dans la même session que la planification, sur la branche du worktree. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler et tester à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » et la commiter.
- **Pas de PR** : l'utilisateur lance `/pr-ml` lui-même, après celle des animations.

### Discussion B — relecture, PR, fusion (`/pr-ml claude/indicateur-hors-vue-6c8472`)
- Le skill `/pr-ml` décrit tout le processus. Aucune vérification manuelle en jeu (pas de scène).

## Bilan
- Fait : `Camera2D.worldToScreen`/`screenToWorld` (sans allocation, matrice de vue lue sans copie), `OffscreenIndicator2D`, tests `Camera2DTest` (5 nouveaux) et `OffscreenIndicator2DTest` (12), docs (`architecture.md`, `CLAUDE.md`, bug `transformPosition`/`invertView` dans `later.md`).
- Écarts au plan : étapes 1 et 2 dans un seul commit (petites) ; marges trop grandes = milieu des deux bords rentrés (et non le milieu de l'écran quand elles sont inégales).
- Vérifié : `mvn -o -q test` (toute la suite).
- À vérifier à la main : rien en jeu (pas de scène). Après la fusion de `feature/animations` puis de cette branche : `python tools/install.py`, et la ligne dans `todo-jeu.md` d'Historia.
