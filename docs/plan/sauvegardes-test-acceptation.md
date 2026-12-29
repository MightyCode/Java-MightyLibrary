# Sauvegardes de partie : test d'acceptation par la serre

**Statut : validé.** Aucune question restante.

Dernier objectif de `docs/current.md` : prouver par un jeu d'un autre genre qu'Historia que `engine.saves()` suffit, par la seule API publique. La serre (`Greenhouse2D`, jeu de gestion joué dans ses menus) n'a ni carte ni entité : elle prouve ce que les plateformers ne montrent pas, soit un état en objets Java (600 cases, temps qui court, hasard), une liste de parties sans limite, une partie qui passe d'une scène à l'autre, une vraie conversion et le contenu d'un mod retiré puis remis.

## Pour démarrer
- Lire : `docs/architecture/sauvegardes.md`, `docs/architecture/demo.md` (ligne « Serre »), `demo/CLAUDE.md`, points 7 et 16 de `docs/bonnes-pratiques.md` (API publique), `docs/manuel.md` (étape 6 seulement).
- Branche de sujet depuis `dev` : `feature/saves-acceptance`. Vérifier d'abord avec `git status` et `git branch` qu'aucune autre discussion ne travaille dans ce dossier (le 2026-12-29, `fix/discord-after-options` y était en cours, non commitée) : sinon, attendre ou prendre un worktree.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Chemins abrégés : `lib` = `mightylib/src/main/java/io/github/mightycode/mightylib`, `demo` = `demo/src/main/java/io/github/mightycode/mightylibdemo`.

- **Moteur** (`lib/saves`) : `GameSaves` (emplacements, partie en cours, `readList`, `load`, `create`, `write`, `delete`, `setWriteOnExit`), `SlotList` (remplie par les workers ; source `ISource.names()` et `read(nom)`, `latest()` sur toutes les entrées), `SlotEntry`, `SaveResult`, `SaveReading` (`Read`, `ReadSummary`, comparaison des versions avec `SaveDeclarations.all()`), `SavedObject`, `registry.saves()` (`version`, `object`, `upgrade`).
- **Serre** : scène `demo/scenes/Greenhouse2D` ; règles sans GL dans `demo/scenes/greenhouse/GreenhouseLevel` (tableaux `planted`, `plantedAt`, `stock`, liste `orders`, `time`, `nextOrder`, `coins`, `hand`, `trace()` en une ligne) ; `ESeed` (enum, 4 graines) lu par `BedDrawings` (colonnes de l'image), `BedGrid`, `CatalogScreen`, `GreenhouseHud`, `Order`, la commande `greenhouse` et trois classes de test. Plugin `demo/main/GreenhousePlugin` (espace `greenhouse`), déjà second à côté de `DemoPlugin`. Une saison commence dès le `launch`, rien n'est gardé.
- **Modèles à réutiliser** : `manual/examples/.../SaveMenu` (liste, résumé, « Continuer », effacer, sans GL), `demo/main/DemoInventory` (objet déclaré, étape de conversion), `demo/main/DemoSaves` (emplacement illisible jamais écrasé), `OrdersScreen` et `GreenhousePanel` (panneaux), `MenuScreen` (confirmation), `ScrollList` (seules les lignes visibles existent), `TextField`, `SeededRandom.state()`/`setState`, `registry.services().wrap` (un plugin entoure ou complète le service d'un autre).
- **Défauts précis** :
  - `readList()` lit tout le dossier et `latest()` choisit parmi tous les emplacements : un jeu qui range plusieurs sortes de parties (la démo : `slot1`, `java-platformer`…) refait `latest` à la main (`SaveSlots2D.Latest`).
  - La section d'un plugin retiré est gardée, mais ni `SlotEntry` ni `SaveResult` ne le disent : un menu ne peut pas prévenir. Un jeu ne peut pas le déduire seul : chaque plugin a sa section, même vide (celle de Discord comprise).
  - Le coût d'écriture d'une grosse partie n'est pas mesuré par un banc (`limites.md`, « Coût d'une écriture de partie »). Mesure jetable du 2026-12-29 sur la machine de l'utilisateur, JVM chaude, thread principal : 5 000 états (654 Kio) 0,7 ms d'arbre JSON, 3,6 ms de texte, 6,7 ms de relecture, soit 11 ms (environ 30 ms à la première écriture) ; 20 000 états (2,6 Mio) 3 + 15 + 26 = 44 ms.
- **Tests existants** : `GameSavesTest`, `SlotListTest`, `SlotListBenchTest` (300 parties ou 100 grosses en environ 0,6 s : la liste est déjà mesurée) ; serre : `GreenhouseLevelTest`, `Greenhouse2DTest`, `Greenhouse2DGameTest`, `GreenhouseControlsTest`, `GreenhouseOptionsTest`, `GreenhouseOptionsScreenTest`, `BedGridCostGLTest`, `DemoReplaysGLTest`, `SmokeCases`.

## Décisions
1. **Le menu des parties est une scène à part** (`GreenhouseMenu2D`), qui ouvre `Greenhouse2D` : la partie en cours passe d'une scène à l'autre, comme dans un vrai jeu. Et une liste remplie par les workers ne se rejoue pas à l'identique (`limites.md`, Rejeux) : à part, elle ne gêne pas les rejeux de la serre.
2. **`Greenhouse2D` lancée sans partie en cours joue une partie non enregistrée** : ses tests, ses rejeux et `scene Greenhouse2D` gardent leur comportement.
3. **Une partie = une serre nommée par le joueur**, qui enchaîne les saisons sans changer leurs règles. Elle garde la saison en cours telle quelle, son numéro, et **son propre hasard** (`SeededRandom` à elle, son état dans la partie) : recharger redonne les mêmes commandes. Elle reprend en pause.
4. **Un seul fichier par partie**, écrit en fin de saison, en quittant la scène et à la fermeture (`setWriteOnExit(true)`, sans `setExitSlot`). L'autre modèle, un emplacement d'arrêt à part, est celui de `SaveMenu` et de `SaveSlots2D`.
5. **Le second plugin apporte une graine et un objet à lui** : retiré, il laisse dans l'objet de la serre des références inconnues, le cas difficile des mods. Les graines passent donc d'une enum à des identifiants.
6. **La conversion est vraie** : la version 1 écrit les noms de l'enum ; un fichier écrit par ce code est gardé dans les tests avant que la version 2 (identifiants) n'existe.
7. **Deux ajouts au moteur** : `GameSaves.readList(Predicate<String>)` et les plugins absents dans `SlotEntry` et `SaveResult`, seulement s'ils ont laissé des valeurs ou des objets.
8. **Coût d'écriture** : un banc et ses chiffres, sans changer le modèle. La sérialisation reste sur le thread principal ; cible si un jeu le montre : la relecture de vérification sur un worker (60 % du temps).
9. **Mod absent, vu par le joueur** : la ligne de la liste le nomme, jouer demande une confirmation. Un plant inconnu occupe sa case, ne se récolte pas, peut être arraché ; un stock inconnu n'est ni vendu ni perdu. La fin de saison vide toutes les cases, plants inconnus compris : c'est la règle du jeu.
10. **Manuel** : nouveau guide `guides/saves.md`, qui prend à `entities.md` ce qui vaut pour toute la partie et inclut `SaveMenu`.
11. **Ligne de Dualz sur Discord : rien à faire ici**, corrigée à part par la branche `fix/discord-after-options`.
12. **Après un plantage, la partie reprend à la dernière écriture** : pas d'écriture périodique. À la manette, le nom proposé se valide, sans clavier à l'écran.

## Étapes
Un commit par étape. Les étapes 1 et 5 peuvent être fusionnées seules.

### 1. Moteur : liste filtrée et plugins absents
- `GameSaves.readList(Predicate<String> slots)` : seuls les emplacements dont le nom est accepté sont lus et listés, `latest()` compris ; `readList()` = tous. Le filtre est appelé sur un worker, avant toute lecture (Javadoc) ; s'il lève : liste finie avec `failure()`, comme une erreur inattendue du dossier.
- `SaveResult.missingPlugins()` et `SlotEntry.missingPlugins()` : `List<String>` non modifiable, triée, jamais `null` : espaces de noms des sections qui tiennent au moins une valeur ou un objet et dont aucun plugin n'est là. Vide sans partie lue, et avec `SaveDeclarations.UNKNOWN`. Pour `SlotEntry` : présent dès que `hasSummary()`, `TOO_RECENT` par une section compris. Calcul commun dans `SaveReading`, avant les étapes. Javadoc : une section qu'un jeu nomme autrement que son plugin y figure.
- Commande `saves list` et `saves show` : les plugins absents dans le message et les `data` (`missingPlugins`).
- `SaveSlots2D.Latest` reste (elle suit aussi `auto`).
- Tests : `SlotListTest` (filtre, `latest` filtré, filtre qui lève, emplacement refusé jamais lu), `GameSavesTest` (section vide non comptée, valeurs seules, objet seul, plugin remis, trop récent), `SavesGenComTest`.

### 2. Serre : une partie en version 1
- `GreenhouseLevel` prend un `SeededRandom` à elle ; le numéro de saison ; `GreenhouseState` (sans GL, immuable) : saison, durée, temps, prochaine commande, pièces, compteurs, graine en main, cases plantées (`case`, graine, heure), commandes, état du hasard. `level.state()` et `level.restore(state)`.
- Objets déclarés par `GreenhousePlugin` (`registry.saves()`, version 1) : `greenhouse:season` (`GreenhouseState`, posé par `save.set` dans `Greenhouse2D.onSaving`) et `greenhouse:stock` (inventaire vivant, lu une fois par `save.get` et tenu par la règle : écrit tel qu'il est, sans rien signaler). Les deux façons de garder un objet sont ainsi éprouvées. Version 1 : graines par leur nom d'enum (`LETTUCE`).
- JSON relu strictement : une case hors de la grille ou en double, un nombre non fini, une graine inconnue lèvent (`FAILED`, fichier intact).
- `Greenhouse2D` : au `launch`, si la partie en cours est une serre, elle est reprise, écran de pause ouvert ; sinon partie non enregistrée (décision 2). Écriture en fin de saison et à l'`unload`, puis `close()`. `setWriteOnExit(true)` pendant la scène, valeur d'avant remise à l'`unload`. « Leave » ramène au menu des parties si une partie est jouée, sinon au menu de la démo.
- Résumé (`onSaving`) : `values("greenhouse")` : `title`, `season`, `coins`.
- **Fichier de version 1** écrit par ce code (saison en cours, commandes, plusieurs graines, stock), rangé dans `demo/src/test/resources/saves/greenhouse-v1.json` : jamais modifié ensuite.
- Tests sans GL (`GreenhouseSaveTest`) : une saison jouée d'un trait et la même coupée par une écriture et une relecture donnent le même `trace()` jusqu'à la fin ; chaque refus ; partie d'un autre jeu en cours (sans objet de la serre) non reprise. Test GL : reprise en pause, écriture en quittant.

### 3. Menu des parties : `GreenhouseMenu2D`
- Logique sans GL, `GreenhouseGames` (sur le modèle de `SaveMenu`) : liste `readList(nom -> nom.startsWith("greenhouse-"))`, lignes, « Continuer » (`latest()`), nouvelle partie, effacer. Emplacements `greenhouse-<n>`, `n` = plus grand numéro présent + 1 (jamais celui d'une partie effacée pendant que le menu est ouvert) ; le nom donné par le joueur n'est que dans le résumé.
- Scène : « Continuer » (désactivé tant que la liste se lit ou sans partie), « Nouvelle partie » (écran avec un `TextField`, nom proposé « Greenhouse n », 24 caractères au plus ; une manette valide le nom proposé), `ScrollList` des parties triée par date (la plus récente d'abord ; une partie abîmée ou trop récente a sa ligne et sa raison), « Jouer », « Effacer » loin de « Jouer ». Effacer : `MenuScreen` qui nomme la partie, « Garder » choisi à l'ouverture.
- Clavier, manette et souris. La sélection reste sur la même partie quand la liste se remplit.
- `DemoScenes` : groupe `GAMES`, sorte `SAMPLE_GAME`, ligne dans `SEPARATE` de `DemoScenesTest` (raison : décision 1). `SmokeCases` au besoin.
- Tests : `GreenhouseGamesTest` (sans GL : tri, numéros, « Continuer » ignore les parties des autres scènes, effacer, abîmée, trop récente), `GreenhouseMenu2DTest` (GL : nouvelle partie, quitter, continuer, effacer avec confirmation, aux touches puis à la souris ; 300 parties : liste montrée tout de suite, aucune fuite).

### 4. Graines par identifiant, version 2 et plugin des herbes
- `ESeed` devient `Seed` (`final` : `Identifier`, libellé, prix, pousse, maturité, vente, dessin) ; les quatre du jeu en constantes. `SeedCatalog` (`IEngineService`, clé publique, enregistré par `GreenhousePlugin`) : liste dans l'ordre d'ajout, `add`, `find(identifiant)`, écouteur de récolte. Un moteur = un catalogue, aucune liste statique.
- `GreenhousePlugin` passe en version 2 ; étape 1 vers 2 : `LETTUCE` devient `greenhouse:lettuce`… dans `season` et `stock`, sur les données seules (table de noms écrite dans l'étape, sans lire `Seed`).
- Graine inconnue : gardée par son identifiant dans les cases, la main (remplacée par la première du catalogue), les commandes et le stock ; état `EBedState.UNKNOWN` (dessin à part, « Plante inconnue » dans la fiche ; valider l'arrache, après une question). La vente de fin de saison laisse le stock inconnu. Une commande inconnue reste jusqu'à son échéance, impossible à livrer.
- `HerbsPlugin` (espace `greenhouse_herbs`, `demo/main`) : ajoute le basilic (`greenhouse_herbs:basil`) par `registry.services().wrap(SeedCatalog.KEY, …)`, et son objet `greenhouse_herbs:almanac` (récoltes par graine), tenu à jour par l'écouteur de récolte dans la partie en cours et montré dans la fiche d'une case. Ajouté par `Main` après `GreenhousePlugin` ; `-Ddemo.herbs=off` le retire.
- Image : colonnes du basilic et du plant inconnu ajoutées par `tools/generate_greenhouse_images.py` ; `licence.md` si nécessaire. `CatalogScreen` : hauteur selon le nombre de graines.
- Menu des parties : plugins absents nommés sur la ligne (`missingPlugins()`), confirmation avant de jouer.
- Tests : `greenhouse-v1.json` relu en version 2 (contenu attendu écrit dans le test, original gardé à la première écriture) ; partie avec herbes relue sans le plugin, jouée, écrite, puis relue avec lui : almanach, basilic du stock et des cases retrouvés ; arrachage ; fin de saison ; `GreenhouseLevelTest` sur un catalogue des quatre graines.

### 5. Coût mesuré
- `SaveWriteBenchTest` (`mightylib/src/test/.../saves`, `-Dmightylib.bench=true`, modèle : `SlotListBenchTest`) : première écriture et médiane de `GameSaves.write()` vue du thread principal, pour 1 000, 5 000 et 20 000 états, et pour un objet de 600 cases ; détail arbre, texte, relecture. Borne indicative : 5 000 états sous 16 ms.
- Chiffres dans `limites.md` (ligne « Coût d'une écriture de partie » réécrite).

### 6. Manuel et documents
- `manual/en/guides/saves.md` (gabarit de `docs/manuel.md`) : partie et sections, objet déclaré, quand écrire, menu des parties (régions de `SaveMenu`), « Continuer », effacer, changer de version (garder un vrai fichier de chaque version publiée dans ses tests), mod retiré (références par identifiant, garder l'inconnu, `missingPlugins()`). `entities.md` garde les états des entités et renvoie vers lui. Navigation dans `manual/mkdocs.yml` si les guides y sont listés. `SaveMenu` : la ligne d'une partie nomme les plugins absents ; test complété.
- Documents ci-dessous, notes pour les jeux, section « Bilan ».

## Démo
Groupe `GAMES` : `Greenhouse2D` complétée, `GreenhouseMenu2D` nouvelle (décision 1). Aide F1 des deux scènes : touches, `saves list`, `saves show greenhouse-1`, `-Ddemo.herbs=off`.

## Documents à mettre à jour à la fin
- `docs/architecture/sauvegardes.md` : liste filtrée, plugins absents, démo et tests. `docs/architecture/demo.md` : serre, menu, catalogue, herbes. `docs/architecture/structure.md` : plugins de la démo.
- `docs/debug-tools.md` : `saves` (`missingPlugins`). `docs/tests.md` : tests et banc nouveaux.
- `docs/decisions.md`, « Sauvegardes de partie » : plugins absents nommés seulement s'ils ont laissé des données ; contenu d'un mod désigné par identifiant et gardé inconnu.
- `docs/limites.md` : coût d'écriture (étape 5).
- `docs/current.md` : objectif supprimé ; le fichier est vide, le point suivant de `later.md` (« Thème, tailles automatiques et langues ») se discute avec l'utilisateur.
- Jeux : la ligne Discord de `C:\Autres\Projet\Dualz\docs\manques-moteur.md` revient à la branche `fix/discord-after-options` (décision 11) ; la retirer seulement si cette branche est fusionnée et que la ligne y est encore. Compléter « Parties et emplacements » du `docs/notes-moteur.md` d'Historia et de Dualz (`readList(filtre)`, `missingPlugins()`, guide `saves.md`, demande de réinstaller le moteur), marqué « (moteur, branche `feature/saves-acceptance`) ». Ces deux fichiers ont déjà des changements non commités : ajouter sans y toucher.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Image dans le résumé, copie de secours et écritures rapprochées : `limites.md`, « Sauvegardes de partie ».
- États des cartes d'un mod retiré : `limites.md`, « Entités ». La serre n'a pas de carte.
- Progression entre les saisons (améliorations, terrain à acheter) : la serre reste un test, pas un jeu complet.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 4 : Opus 5.6, effort `high` (API publique, format durable, règles et conversion délicates). Étapes 5 et 6 : Sonnet 5.6, effort `medium` (banc sur un modèle existant, documents).
- Discussion B : Opus 5.6, effort `high` (gros diff à relire au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/sauvegardes-test-acceptation.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Aucune question restante.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/saves-acceptance`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur. La commiter. À vérifier à la main :
  - `GreenhouseMenu2D` : nouvelle partie, planter, fermer la fenêtre par sa croix, relancer, « Continuer » ;
  - la même partie avec du basilic, relancée avec `-Ddemo.herbs=off`, puis sans ;
  - le menu à la manette seule, nom proposé compris ; effacer, avec sa confirmation.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/saves-acceptance`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », correction des erreurs trouvées (question seulement pour un choix 50/50), docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan (discussion A, 2026-12-29)

Branche `feature/saves-acceptance`, un commit par étape (1 à 6), plus un pour le test de l'image de la serre.

### Fait
- **Moteur** : `GameSaves.readList(filtre)`, `SlotEntry.missingPlugins()` et `SaveResult.missingPlugins()`, repris par `saves list` et `saves show <emplacement>`.
- **Serre** : partie en version 1 figée dans `greenhouse-v1.json`, puis version 2 (graines par identifiant, catalogue, mod du basilic) ; `GreenhouseMenu2D` ; plantes, stock, main et commandes d'un mod retiré.
- **Banc** `SaveWriteBenchTest` : 5 000 états en 11,2 ms une fois la JVM chaude (borne : 16 ms), 20 000 en 44 ms ; première écriture d'une JVM froide, 5 000 états : 85 ms.
- **Manuel** `guides/saves.md` (exemples `PotionShop`, nouveau, et `SaveMenu`), docs, notes d'Historia et de Dualz (non commitées, dans leurs dossiers).

### Écarts au plan et raison
- **Menu** : valider une ligne choisit la partie, puis « Play » ou « Delete » sur sa fiche. Survoler une ligne change déjà la sélection de la `ScrollList` : la souris n'aurait pas pu atteindre un bouton sans changer de partie.
- **Nouvelle partie** : le nom proposé est une indication, le champ part vide (vide = ce nom). Le remplacer demandait de tout sélectionner par une touche qui dépend de la disposition.
- **`SeedCatalog.addNote`** (non prévu) : la fiche d'une case montre l'almanach sans connaître le mod.
- **Almanach dans toute partie de la serre**, même sans récolte : sinon un basilic seulement planté ne ferait pas nommer le mod.
- **`PotionShop`** : exemple ajouté, `SaveMenu` ne montrant ni objet, ni conversion, ni contenu inconnu.
- **`saves show` de la partie en cours** ne donne pas `missingPlugins` : elle est lue de la mémoire, pas d'un fichier.
- **Reprise en pause** : la pause s'ouvre en fin de tick, le premier tick après une reprise est donc sauté pour rendre l'état exact.
- **Étapes 5 et 6** faites sur Opus 5.6 `high`, dans la même discussion.

### Manques notés dans `limites.md` (non corrigés)
- Une `GameSave` ne dit pas si elle tient un objet sans le créer ; `TextField` n'a pas de longueur maximale.

### Vérifié
- **Suite complète** (`mvn -o -q test`) sur `d33fa0f46` : 7 255 tests, aucun échec, 36 ignorés. Le commit suivant, `1a1d5d42d`, ne touche que `tools/` ; les 258 tests de `tools/tests` passaient sauf celui de l'image de la serre, corrigé par ce commit et relancé seul.
- **Manuel** : `manual.py build` sur `d33fa0f46`, les deux langues.
- **En jeu** (`scenario.py`, aucun ERROR ni WARNING) : nouvelle partie, basilic planté, jeu fermé ; relancé avec `-Ddemo.herbs=off` (mod nommé par `saves list`, question du menu, case « ? » lisible à l'image) ; relancé avec le mod (basilic retrouvé). Reprise par « Continue » : en pause, à l'état exact. `leakcheck Greenhouse2D` : aucune fuite.
- **Non mesuré** : la couverture (`tools/coverage.py`) ; le plancher n'a pas été relevé, le CI le contrôle.

### À vérifier à la main
- `GreenhouseMenu2D` : nouvelle partie, planter, fermer la fenêtre par sa croix, relancer, « Continue » : le jeu reprend en pause, la plante est là.
- La même partie avec du basilic (catalogue : C), relancée avec `-Ddemo.herbs=off` : la ligne de la partie nomme le mod, une question vient avant de jouer, la case montre « ? » et ne s'arrache qu'après une question ; puis relancée sans l'option : basilic et almanach (fiche de la case : E) retrouvés.
- Le menu à la manette seule : nom proposé accepté sans clavier, choisir une partie, la jouer, l'effacer avec sa confirmation.
