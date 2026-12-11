# Pour Historia : unité du monde (pixels par unité des images, textes, SVG et cartes)

**À lire par une session qui a accès au projet Historia** (`C:\Autres\Projet\historia-vision-stone`). Ce document
vient du moteur (branche `feature/unite-du-monde`, fusionnée dans `dev`) : il dit ce que ce changement demande au jeu.

## Ce que la session doit faire
1. Lire ce document en entier, puis chercher dans le code et les ressources d'Historia chaque point de « À vérifier dans
   le jeu » (les commandes `grep` sont données).
2. Ajouter à `documents/todo-jeu.md` d'Historia une ligne par action réelle trouvée (fichier, ce qu'il faut changer,
   comment le vérifier), au format de ce fichier. Un point sans effet sur le jeu n'y va pas ; le dire en une ligne à
   l'utilisateur.
3. Ne rien corriger dans le jeu à cette occasion, sauf demande de l'utilisateur : le travail passe par `todo-jeu.md`.
4. Une fois reporté, supprimer ce fichier dans le dépôt du moteur (commit `Docs: report of the world unit to Historia
   done` sur `dev` ou la branche en cours), et le dossier `docs/pour-historia/` s'il est vide.

## Ce qui a changé dans le moteur
- **Images** : une texture peut déclarer ses pixels par unité (`"pixelsPerUnit"` dans `textures.json`). Sans
  déclaration, rien ne change : les tailles en pixels d'image (`setSizePix`, `setSizeToTexture`, frames et point chaud
  des animations, tuiles) restent divisées par le PPU de la caméra du renderer. Une image HD déclarée à deux fois le
  PPU garde la taille de l'originale.
- **Textes (changement cassant)** : `Text.setFontSize` est désormais en **pixels de police**, divisés par le PPU de la
  caméra du texte. Avant, la taille était en unités de la caméra (une taille de 0,5 sous PPU 16 = 8 px à l'écran) ;
  maintenant 8 = 8 px. Les textes sur `screenCamera2D()` (PPU 1 : GUI, aides, HUD) ne changent pas. La boîte, le
  padding et la largeur maximale (`setMaxWidth`) restent en unités.
- **SVG (changement cassant)** : la taille naturelle d'un `SVGRenderer` (sans `setSize`) est la taille du document
  divisée par le PPU de sa caméra. Avant, un document de 64 px faisait 64 unités ; sous PPU 16, il fait maintenant
  4 unités. `setSize` reste en unités.
- **Cartes** : `TileMap.pixelsPerUnit()` = propriété personnalisée `pixelsPerUnit` de la carte (Tiled), sinon le PPU
  du projet (`EngineConfig.setPixelsPerUnit`). Nouveaux : `MapObject.boxInUnits(map, out)` (par le PPU de la carte),
  `TileMapArcadeGrid.CellSizeOf(map, world)` (taille d'une case qui garde les tuiles à leur taille en unités). Format
  texte `.tilemap` : ligne `pixelsPerUnit <nombre>`.
- **Nouveaux WARNING au chargement d'une carte** : propriété `pixelsPerUnit` qui n'est pas un nombre > 0 ; PPU de la
  grille (carte, sinon projet) différent de celui des tuiles (texture du premier tileset, sinon projet) ; tilesets d'une
  même carte à des PPU différents. `CellSizeOf` signale une taille qui n'est pas un nombre entier de pixels.
- **Commandes** : `map info <carte>` donne le PPU de la carte et de chaque tileset ; `resources TextureData <nom>`
  donne `details.pixelsPerUnit` d'une texture qui le déclare.
- **Outils** : `scenario.py leakcheck` attend les géométries SVG en construction (plus de faux écart d'une référence
  sur les shaders SVG).
- Référence : manuel du moteur, `manual/en/guides/world-units.md` ; `docs/architecture.md`, « Unités de la caméra 2D ».

## À vérifier dans le jeu
1. **Moteur à jour** : `python tools/install.py` depuis le dépôt du moteur (sur `dev` à jour), puis recompiler le jeu.
2. **PPU du projet** : chercher `setPixelsPerUnit` (config du jeu et caméras). Le noter : il sert à tout le reste.
   Cas attendu pour Historia (tuiles de 16 px) : 16.
3. **Textes de monde** (`grep -rn "setFontSize" src/`) : pour chaque `Text` dessiné sous une caméra à PPU ≠ 1 (pas
   sur `screenCamera2D()`), la taille doit passer en pixels de police : ancienne valeur × PPU de sa caméra. Ceux sur
   la caméra d'écran ne bougent pas. Les tailles déduites de `charAdvance`, `measureWidth` ou `lineHeight` restent en
   unités (rien à changer).
4. **SVG de monde** (`grep -rn "SVGRenderer" src/`) : un `SVGRenderer` sous une caméra à PPU ≠ 1, sans `setSize`,
   devient PPU fois plus petit ; soit c'est voulu (taille en pixels du document), soit lui donner `setSize` en unités.
5. **Cartes Tiled** (`tiled/`) : si le PPU du projet est déjà celui de la grille des cartes (16), rien à déclarer.
   Sinon, ajouter la propriété personnalisée `pixelsPerUnit` aux cartes (ou à une classe de carte du projet Tiled).
   Lancer le jeu et lire les problèmes : aucun des nouveaux WARNING ne doit apparaître (`?map info <carte>`).
6. **Objets de carte** (`grep -rn "boxInUnits\|\.x() /\|\.y() /" src/`) : une conversion à la main des positions
   d'objets (division par 16 ou par un PPU passé en argument) peut devenir `boxInUnits(map, out)`.
7. **Grille arcade** (`grep -rn "ofTileRule\|ArrayArcadeGrid" src/`) : une taille de case écrite en dur peut devenir
   `TileMapArcadeGrid.CellSizeOf(map, world)` ; à faire si le PPU du monde physique diffère de celui de la carte.
8. **Images HD** (optionnel, pour plus tard) : une image du jeu dessinée à une autre résolution déclare
   `"pixelsPerUnit"` dans son `textures.json` au lieu d'un `setScale` de correction. Chercher `setScale(` sur des
   sprites ou animations qui compensent une résolution.
9. **Docs du jeu** : si `docs/` ou le GDD d'Historia décrivent les tailles de texte en unités, les mettre à jour
   (taille de police en pixels).

## Vérification après les changements du jeu
- Ses tests (kit `mightylib-test`) : verts, références d'images régénérées si un texte ou un SVG de monde a changé de
  taille voulue.
- `python tools/scenario.py --project C:/Autres/Projet/historia-vision-stone wait-loaded "?map info <carte>"
  "?camera"` : 0 erreur, 0 avertissement ; textes et SVG du monde à la taille attendue (une capture ciblée si le doute
  reste).
