# Bord d'ombre lissé (éclairage 2D)

**Statut : validé (2026-12-28).** Un essai d'abord (étapes 1 à 3), jugé par l'utilisateur ; le reste (étapes 4 et 5) seulement s'il l'accepte.

But : une lumière à ombres peut demander un bord d'ombre portée anticrénelé, large d'un pixel de la vue, au lieu d'un bord net. Pour les jeux en formes lisses ; net par défaut (pixel art, Historia).

Décisions prises avec l'utilisateur :
- marche exacte pour les lumières lissées seulement ;
- réglage à deux valeurs, net ou lissé, par lumière avec un défaut sur l'éclairage ;
- seul le bord de l'ombre portée est lissé, pas le contour des occultants ;
- essai, puis son accord avant l'API complète.

## Pour démarrer
- Lire : `docs/architecture/eclairage-2d.md` (« Ombres et occultants » : Marche, Aspect, `FADE`, Forme du shader, Pénombre, Coût mesuré), `docs/debug-tools.md` (commande `light`), `docs/limites.md` (« Pénombre d'une source étendue », « Bord de l'ombre au texel près »), `demo/CLAUDE.md`, points 7, 14 et 16 de `docs/bonnes-pratiques.md`.
- Branche : `feature/smooth-shadow-edge`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre).
- Scripts locaux réutilisables (`tools/scripts/`, non versionnés, dans le dossier du dépôt principal) : `shadow_edge_model.py` (modèle CPU de ce plan), `light_cost.py` (temps GPU, zones `shadows` et `scale`), `shader_time.sh` avec `TmpCompileGLTest.java.txt` (temps de liaison à froid), `shadow_sim.py` (marche et `FADE` en Python).

## Contexte : ce qui existe
- `mightylib/src/main/resources/assets/mightylib/shaders/utils/shadow2D.glsl` : `mlReaches` (trajet lumière → cible, un texel par pas sur le plus grand axe, réponse oui/non), `mlFirstOpaque` (sauts par les niveaux réduits), `mlSeen` (part de la source vue : 1 point, ou 5 puis trois dichotomies entre deux points voisins aux réponses différentes), `mlFaceLight` (faces en `FADE`, passe par `mlSeen`), `softShadow2D`, et `shadow2D` qui l'appelle avec une source nulle.
- Appelants : `2D/light/light2DF.glsl` (`softShadow2D`), les cônes de la démo (`resources/shaders/2D/lighting/coneLight2DF.glsl`) et du manuel (`manual/examples/.../coneLight2DF.glsl`), par `shadow2D`.
- Java (`mightylib/src/main/java/io/github/mightycode/mightylib/graphics/renderer/_2D/light/`) : `Lighting2D.shadowOf` écrit l'attribut `aShadow` (centre en texels, `z` = profondeur ≥ 0, `w` = échelle, négative pour `LIT`, 0 sans ombre). Modèle du réglage hérité : `EOccluderLight2D`, `Light2D.setOccluderLight` (`null` = celui de l'éclairage), `Lighting2D.setOccluderLight`, `occluderLightOf`.
- **Défaut** : une lumière donnée par un point a un bord en escalier partout ; une source étendue aussi, près du coin de l'occultant, là où sa pénombre fait moins d'un pixel.
- **La marche ne suffit pas telle quelle** : elle ne lit pas un texel dont le trajet ne coupe qu'un coin. Écart moyen (rms) à la couverture exacte des pixels du bord, sur le modèle CPU (lumière donnée par un point, zoom 1) :

| | Mur en tuiles | Barre à 20° | Sol rasant |
|---|---|---|---|
| Net, marche actuelle | 0,38 | 0,48 | 0,31 |
| Lissé, marche actuelle | 0,26 | 0,31 | 0,08 |
| Lissé, tous les texels traversés | 0,04 | 0,05 | 0,05 |

  Le lissage prend 2,0 à 2,1 trajets par pixel (5 au bord). Le modèle ne couvre ni la source étendue, ni `FADE` et `LIT`, ni les sauts : à vérifier sur le vrai shader.
- Ailleurs : Godot et Unity adoucissent l'ombre par lumière ; chez Godot elle est nette par défaut, ce que sa documentation juge adapté au pixel art. La marche exacte est le parcours de grille connu (Amanatides et Woo) ; ne pas recopier de code.
- Tests de la zone : kit `Lighting2DShadowGLTest`, `Lighting2DSourceGLTest` (la classe `Image` relit l'image de lumière), `Lighting2DSkipGLTest`, `Light2DTest` ; références `ReferenceLighting2D`.
- Boîtes `manques-moteur.md` d'Historia et de Dualz : vides, rien à ranger ni à supprimer.

## Décisions
- **Enum `EShadowEdge2D` { `HARD`, `SMOOTH` }**, pas un booléen : `null` sur la lumière = la valeur de l'éclairage, comme `EOccluderLight2D`. `HARD` par défaut. Pas « soft », qui désigne déjà la pénombre (`softShadow2D`, `setSource`).
- **API** : `Light2D.setShadowEdge`/`getShadowEdge`, `Lighting2D.setShadowEdge` (non nul)/`getShadowEdge`/`shadowEdgeOf(lumière)`.
- **Largeur : un pixel de la vue à tout zoom**, pas un pixel du monde : c'est de l'anticrénelage. Une ombre plus floue = `setSource`.
- **Transport dans `aShadow.z`** : `SMOOTH` envoie `-(profondeur + 1)`, `HARD` la profondeur comme avant. Aucun attribut ni uniforme de plus, le lot ne se coupe pas, et une lumière d'un jeu qui appelle `shadow2D` en profite sans changer son shader. `shadow2D.glsl` décode en un seul endroit (`softShadow2D`).
- **`HARD` reste identique au bit près** : mêmes trajets, même coût, références inchangées.
- **Cible étalée** : le trajet va d'un bout de la source au bout **du même côté** de l'empreinte du pixel (± 0,5 texel en travers du trajet), pour que les deux largeurs s'ajoutent. Un point : 2 trajets, puis les trois dichotomies s'ils diffèrent. Une source : ses 5 points, cible étalée avec eux.
- **Un bout de l'empreinte qui tombe dans un texel d'une autre sorte que la cible (clair ou opaque) revient à la cible** : sinon une ligne à demi sombre longe chaque mur parallèle à la lumière.
- **Aspects** : `FADE` lissé aussi (l'ombre portée sur une face passe par `mlSeen`), `DARK` sans changement dans la matière. Matière en `LIT` : cible étalée, mais la fin du trajet dans l'occultant garde la marche actuelle (`mlBeside` est écrit pour elle) ; ce qu'il en reste va dans `limites.md`.
- **Contour des occultants hors du sujet** : côté éclairé (`FADE`, `LIT`), un jeu dessine sa forme avec un renderer vectoriel (`PolygonRenderer`…, anticrénelé par défaut) ; la limite mur noir / sol éclairé de `DARK` reste nette. Écarté : une couverture partielle dans l'image d'occultation (fuites possibles aux jointures des tuiles, règle « le bord de l'ombre est le bord dessiné » perdue).
- **Écarté : lissage automatique** pour toutes les lumières (pixel art, coût, références).

## Étapes

### 1. Shader et réglage Java (`HARD` inchangé)
- `shadow2D.glsl` : décodage de `z` ; parcours exact (tous les texels traversés) avec sauts par les niveaux réduits (cellule vide : aller à sa sortie) ; `mlSeen` avec une cible étalée. Un trajet qui passe exactement par la jointure de deux texels opaques en diagonale est arrêté. La suite de texels opaques qui contient la lumière reste ignorée.
- Contrainte (« Forme du shader ») : peu de points d'appel, boucles de longueur inconnue du pilote. Mesurer la liaison à froid avant et après.
- `EShadowEdge2D`, réglages de `Light2D` et `Lighting2D`, `shadowOf` et sa Javadoc ; commentaires de `BatchFormats.LIGHT`, `light2DV.glsl` et `shadow2D.glsl`. L'encodage dans une méthode statique de package, testable sans GL.
- Tests JUnit : `Light2DTest` (défaut, héritage, `null` ; encodage, profondeur 0 comprise).
- Tests GL (`Lighting2DSourceGLTest` ou une classe `Lighting2DShadowEdgeGLTest`) :
  - derrière un mur, valeurs du bord comparées à la couverture exacte calculée par le test (viser un rms ≤ 0,1), à zoom 1 et 4, mur droit et barre tournée ;
  - `HARD` : 0 ou 1 seulement dans le clair, comme avant ;
  - pas de ligne sombre le long d'un mur parallèle à la lumière ;
  - aucune fuite entre deux tuiles en diagonale, ni à travers un mur d'un texel ;
  - source étendue : bord lissé au coin de l'occultant, pénombre large inchangée loin de lui ;
  - parcours exact avec et sans sauts : mêmes valeurs (modèle de `Lighting2DSkipGLTest`).

### 2. Démo et commande
- `EdgesZone` : touche `GLFW_KEY_4` (libre dans `Lighting2D`), `EDGES_EDGE`, bord net ou lissé, écrit dans `describe()` et dans l'aide ; appliqué au cône (shader de la démo inchangé) et au point.
- Commande `light edge hard|smooth` (défaut de l'éclairage ; `LightGenCom`, niveau `DEV`, syntaxe déclarée) et `shadowEdge` dans les `data` de `light` ; tests `LightCommandsTest`.

### 3. Mesures, puis arrêt pour l'accord de l'utilisateur
- `light_cost.py` en net puis en lissé (`light edge smooth` ajouté aux préparations), zones `shadows` (zooms 1, 2, 4) et `scale` ; liaison à froid du shader.
- Repères : net inchangé au bruit de mesure près ; lissé au plus 2,5 fois le net ; liaison à froid sous 1 s. Un repère dépassé : le dire avec les chiffres et une piste (parcours exact dans les seules dichotomies, par exemple), ne pas optimiser au hasard.
- Pousser la branche, donner les mesures et la façon de regarder : `scene Lighting2D`, zone `edges`, touche `E` (point), `Z` (source), `4` (bord), `3` (caméra qui tourne et zoome). **S'arrêter et attendre l'accord.**
- **Refus** : la branche n'est pas fusionnée ; une petite branche de docs depuis `dev` note la conclusion et les mesures (`decisions.md`, `limites.md`).

### 4. Cartes et Lua (après accord)
- `MapLightFactory` : propriété `ShadowEdge` (`hard` ou `smooth`, casse libre ; invalide : WARNING, défaut gardé). `LightDeclaration` : champ `shadowEdge`, fonctions `setShadowEdge`/`shadowEdge`, comme `occluderLight` ; `.luals/mightylib.lua` régénéré par son outil, pas à la main.
- Tests : `MapLightFactoryTest`, `LightDeclarationTest`, script `lights/scripts/light/lamp.lua`.

### 5. Manuel, docs, vérifications finales (après accord)
- Voir « Démo et manuel » et « Documents à mettre à jour ». Suite complète, `scenario.py`, `manual.py build`, une fois.

Seules les étapes 1 à 5 ensemble se fusionnent (après l'accord) ; 1 à 3 forment l'essai.

## Démo et manuel
- Zone `edges` de `Lighting2D` complétée, aucune scène nouvelle. `ReferenceLighting2D` n'est pas modifiée : `HARD` y est vérifié, `SMOOTH` l'est par les valeurs des tests GL.
- Manuel, `manual/en/guides/lighting-2d.md`, « Shadows » : quand choisir net ou lissé, son coût mesuré, `setSource` pour une ombre plus douce, contour d'un occultant lissé par une forme vectorielle. Une ligne `setShadowEdge` dans l'exemple `TriangleOccluderRoom` si elle y a du sens, sinon le texte seul.

## Documents à mettre à jour à la fin
- `docs/architecture/eclairage-2d.md` : attribut `aShadow`, marche exacte, bord lissé, coût mesuré, commande, cartes, démo, tests.
- `docs/architecture/scripts-entites.md`, `docs/debug-tools.md` (`light edge`, `data`), `docs/tests.md`.
- `docs/decisions.md` : net par défaut, marche exacte réservée au lissé, contour laissé aux formes vectorielles, avec les mesures.
- `docs/limites.md` : « Bord de l'ombre au texel près » réduite aux lumières `HARD` ; coût du lissé ; reste éventuel en `LIT`.
- Rien dans `later.md`, `current.md`, `futur-discussion.md`, `CLAUDE.md`, ni dans les notes des jeux.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Contour des occultants dans l'image d'occultation (`decisions.md`, à l'étape 5).
- Largeur réglable du bord : `limites.md`, si un jeu la demande (l'enum n'empêche pas de l'ajouter).
- Marche exacte pour les ombres nettes : reste dans `limites.md`.
- Suréchantillonnage de toute la vue.

## Questions restantes
Aucune avant l'étape 1. L'accord de l'utilisateur est demandé à la fin de l'étape 3.

## Modèles recommandés
- Étapes 1 à 3 : Opus 5.6, effort `high` (shader délicat : parcours exact, sauts, temps de liaison).
- Étapes 4 et 5 : Sonnet 5.6, effort `medium` (suit le modèle de `occluderLight`, docs).
- Discussion B : Opus 5.6, effort `medium` (relire le shader au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/bord-ombre-lisse.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/smooth-shadow-edge`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. **Arrêt à la fin de l'étape 3** : accord de l'utilisateur. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Lighting2D`, zone `edges` : bord net puis lissé, point et cône, source 0 et 10, caméra qui tourne et zoome ; aucune ligne sombre le long des murs, aucun scintillement du bord). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/smooth-shadow-edge`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (2026-12-28)
Étapes 1 à 5 faites ; essai accepté par l'utilisateur après l'étape 3.

- **Écart à la couverture exacte** (rms sur les pixels du bord, vrai shader, `Lighting2DShadowEdgeGLTest`) : lissé 0,04 (mur et barre à 20°, zooms 1 et 4 ; pire pixel 0,12), net 0,57 à 0,68. Source de rayon 5 près du coin de l'occultant : 0,08 au lieu de 0,15.
- **Temps GPU de l'image** (RTX 4080, 1280 × 720, médianes de 25 relevés, deux tours) :

| Zone | Net (ms) | Lissé (ms) | Rapport |
|---|---|---|---|
| `shadows`, zoom 1 | 1,9 / 1,5 | 2,7 / 2,6 | 1,4 à 1,7 |
| `shadows`, zoom 2 | 2,2 / 2,4 | 3,0 / 3,4 | 1,3 à 1,4 |
| `shadows`, zoom 4 | 2,2 / 2,6 | 3,0 / 3,5 | 1,3 à 1,4 |
| `scale`, zoom 1 | 3,4 / 1,8 | 3,7 / 3,5 | 1,1 à 1,9 |

  Repère tenu (2,5 au plus). Le net reste au niveau des chiffres de `eclairage-2d.md`.
- **Liaison à froid : repère dépassé**, 1,3 s au lieu de 0,7 (repère : 1 s). Le pilote recopie le trajet exact à chacun des deux appels de `mlSeen` (dans la matière, dans le clair) : environ 0,4 s sur les 0,6. Piste : un seul point d'appel, environ 0,96 s (mesuré en retirant l'autre) ; elle touche aussi le chemin du bord net, dont le coût serait à remesurer.
- **Écarts au plan** : la vérification des faces en `FADE` et de `LIT` en lissé passe par les tests existants de `Lighting2DShadowGLTest`, rejoués pour les deux bords ; en `LIT`, la marge est d'un pixel de plus en lissé. Étapes 4 et 5 faites par Opus 5.6. `.luals/mightylib.lua` n'est pas versionné (écrit par `lua api --luals` chez chaque jeu) : rien à régénérer. Note ajoutée dans `docs/notes-moteur.md` d'Historia, que le plan excluait : l'utilisateur veut comparer les modes de rendu dans le jeu 2D (fichier modifié, pas commité). `setShadowEdge` ajouté à l'exemple `TriangleOccluderRoom`.
- **Vérifié sur `60352ef0`** (une fois, à ne pas relancer) : suite complète (6 553 tests, aucun échec, références d'images comprises), tests des outils (249), `scenario.py` sur les zones `edges`, `shadows` et `custom` de `Lighting2D` (bords net et lissé, aucune fuite, aucun problème), `manual.py build`.
- **À vérifier à la main** : scène `Lighting2D`, zone `edges`, bord net puis lissé (4), point et cône (E), source 0 et 10 (Z), caméra qui tourne et zoome (3) : aucune ligne sombre le long des murs, aucun scintillement du bord.
