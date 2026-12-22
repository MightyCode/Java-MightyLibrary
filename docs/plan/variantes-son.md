# Variantes d'un son

**Statut : validé** (2026-12-22).

Objectif « Variantes d'un son » de `docs/current.md` : un nom de son qui tire parmi plusieurs fichiers, avec hauteur et volume variés, et des limites de répétition (pas, coups). Un son simple et un son à variantes se jouent par les mêmes appels, en Java, dans Tiled et en Lua.

## Pour démarrer
- Lire : `docs/architecture/son.md`, `docs/decisions.md` (« Son »), `docs/limites.md` (« Son »), et dans `docs/architecture/ressources-cpu.md` les points « Dépendances », « Placeholders », « Rechargement à chaud », « Lecteurs par extension ». Avant tout type public : points 7 et 16 de `docs/bonnes-pratiques.md`. Avant la démo : `demo/CLAUDE.md`.
- Branche : `feature/sound-variants`, depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur.

## Contexte : ce qui existe
Chemins sous `mightylib/src/main/java/io/github/mightycode/mightylib/`.
- `resources/sound/SoundData` : un fichier, un buffer (`getBufferId`), une durée. `SoundLoader` cherche les fichiers par l'extension de ses décodeurs ; le nom est celui du fichier sans extension.
- `sounds/SoundService` : `play(SoundSettings)` (son suivi) et `playOnce(SoundData, nœud, volume, hauteur[, x, y])` (oublié, sans allocation). `findSource` choisit ce qui est joué (la donnée, ou le bip de repli) ; `volumeOf` est le seul calcul du volume ; `shareVoices` partage le budget (`IsBefore`, `Beats`, `weakestHolder`). État d'un son : `PlayedSound`.
- Tous les appels passent par un nom de `SoundData` : Tiled (`MapSoundFactory`, propriété `Sound`, chargée avec la carte), Lua (`EngineScriptModules.playOnce`, déclarable `SoundDeclaration` ; `ScriptDataLoader` charge avec le script les sons nommés dans son texte), Java. **Une description qui est elle-même un `SoundData` marche donc partout sans changer ces appels.**
- Modèle à reprendre pour un fichier JSON : `.anim` (`AnimationSetReader` : `IResourceReader`, erreurs qui nomment le fichier et l'endroit ; `AnimationSetLoader` ajoute la dépendance après la lecture ; lecteur inscrit dans `LibraryLoaders.readers()`).
- **Manques** : rien ne varie ni ne limite un son répété, à part le budget global de 32 voix ; la portée d'un son court est toujours celle par défaut (`docs/limites.md`).
- **Défaut lié** : le nœud de gain d'un son qui n'en nomme pas dépend de l'appel : `global` pour `SoundSettings` (`DEFAULT_NODE`), `sfx` sinon la racine pour Tiled et Lua (`entities/internal/SoundNodes.Default`), aucun pour `playOnce(…, null, …)`.
- Tests : `mightylib/src/test/java/…/sounds/` (banc `SoundBench` : service sur `RecordingSoundDevice`, temps donné par le test ; `SoundVoicesTest`, `SoundLifeTest`, `SoundListenerTest`, `SoundSettingsTest`, `ScriptSoundModuleTest`, `OpenALSoundServiceTest`), `entities/` (`SoundBenchEngine`, `SoundDeclarationTest`, `MapSoundFactoryTest`, `SoundComponentTest`), `SoundsGenComTest`, `resources/sound/`.
- Ailleurs : Godot (`AudioStreamRandomizer`), Unity (`Audio Random Container`), FMOD (*multi instrument*, *max instances*, *cooldown*), Unreal (*Sound Concurrency*), Minecraft (`sounds.json`) ont le même modèle : le jeu demande un nom, la donnée décide du fichier, de la variation et des limites.

## Format
```json
{
  "variants": ["step1", "step2", { "name": "step3", "weight": 0.5, "volume": 0.8, "pitch": 1.1 }],
  "volume": [0.9, 1],
  "pitch": [0.95, 1.05],
  "node": "sfx",
  "priority": "low",
  "range": 200,
  "fullVolumeRadius": 16,
  "maxVoices": 4,
  "minInterval": 0.05
}
```
- `variants` (exigé, une au moins) : noms de sons des ressources ; objet pour régler une variante (`weight` 1 par défaut et > 0, `volume` et `pitch` fixes, 1 par défaut).
- `volume` et `pitch` : un nombre, ou `[min, max]` tiré à chaque lancement, uniforme. Mêmes unités et mêmes bornes que `SoundSettings`.
- `maxVoices` ≥ 1 et `minInterval` ≥ 0 (secondes réelles) ; absents : aucune limite.
- Valeur invalide, variante inconnue, variante qui est elle-même une description : `ResourceException` qui nomme le fichier et l'endroit (`variants[2].weight`). Champ inconnu : WARNING.

## Décisions
1. **Un fichier `<nom>.sound` par son** (JSON), trouvé comme les fichiers audio : il se recharge seul et un mod le remplace en entier. Écartés : une liste unique `sounds.json` (énorme avec des centaines de sons), la déclaration en code (quand un jeu la demande).
2. **La description porte aussi portée, rayon de plein volume, priorité et nœud**, comme valeurs par défaut : ce que l'appel précise l'emporte, puis la description, puis le défaut du moteur. Volume et hauteur se multiplient avec ceux de l'appel.
3. **`maxVoices` = la règle du budget global, limitée à ce son** : priorité, plus fort entendu, plus récent (marge `RETURN_MARGIN` comprise). Au-delà, un son en boucle est virtuel, un son court est abandonné. Pas de règle au choix par son.
4. **`minInterval`** : un son relancé trop tôt est ignoré ; dans un même tick, le plus fort entendu gagne (un coup lointain ne fait pas taire celui d'à côté).
   - Jugé au tick où le son commence vraiment (délai écoulé, fichier chargé) : le `ISound` rendu par `play` finit (`ENDED`) à ce tick, jamais `null`.
   - Un son inaudible (hors de portée, volume nul) n'est pas refusé et ne compte pas.
   - Ne vise que les nouveaux lancements : `play()` et `restart()` d'un son que le jeu tient déjà passent toujours, et comptent pour les suivants.
5. **Tirage** : au hasard selon les poids, jamais deux fois de suite la même variante (s'il y en a deux au moins). La mémoire du dernier tiré est commune à tous ceux qui jouent ce son.
6. **Un tirage par lancement** : une boucle garde sa variante, un son virtuel aussi ; `restart` et `play` d'un son fini tirent à nouveau.
7. **Nœud non donné : une seule règle partout** : celui de la description, sinon `sfx` si le projet l'a, sinon la racine. `null` veut dire « non donné » dans `SoundSettings` et `playOnce` ; `SoundSettings.DEFAULT_NODE` disparaît.
8. **Description et fichier audio de même nom** : `jump.sound` prend le nom `jump`, l'audio reste joignable sous `jump.wav` (`"variants": ["jump.wav"]`). Limiter un son existant ne renomme donc rien dans le jeu.
9. **Hasard propre au son** : générateur du service, jamais celui du jeu (le son ne change pas une partie rejouée) ; graine donnée par les tests seulement, pas d'API publique.
10. **Un fichier audio sans description ne change pas** : aucune variation ni limite implicite.
11. **Les variantes sont des sons ordinaires**, dépendances de la description : chargées et rendues avec elle, partageables ; l'une échoue, elle seule fait le bip.

## Étapes
Une par commit. Seule l'étape 1 peut être fusionnée seule.

1. **Nœud non donné : une seule règle.** `SoundSettings` (nœud `null` par défaut, `DEFAULT_NODE` retiré), `SoundService` (résout au lancement), `SoundNodes.Default` déplacé vers `sounds/` (appelé par le service), `MapSoundFactory`, `SoundDeclaration` et `EngineScriptModules` ne fixent plus de nœud par défaut. `ISound.node()` rend le nœud effectif (`null` seulement sans arbre). Javadoc de `ISoundService.playOnce` et de `SoundSettings.node`. Attention : `setNodeFollowsGameTime` lit le nœud effectif.
   Tests : `SoundSettingsTest`, `SoundLifeTest`, `MapSoundFactoryTest`, `SoundDeclarationTest`, `ScriptSoundModuleTest` ; `SoundBench` emploie `node(null)` pour un gain de 1 : son arbre (`global` 0,7) donnerait 0,7, adapter le banc (nœud à gain 1), pas les attentes une à une.
2. **Description et chargement.** `resources/sound/SoundDescription` (immuable, constructeur par étapes, valeurs vérifiées), `SoundDescriptionReader` (`.sound`, inscrit dans `LibraryLoaders.readers()`), `SoundData` (`description()`, `null` pour un fichier audio ; variantes résolues ; pas de buffer : `internLoad` réussit sans échantillons ; `duration()` = la plus longue variante ; `createReloadCopy` et `swapContent` complétés), `SoundLoader` (lecteur d'abord, décodeur sinon ; variantes ajoutées par `addDependency`).
   Même nom : `filterFile` rend `jump.sound` pour une description et `jump` pour un audio, puis `create` renomme (`jump` pour la description, `jump.wav` pour l'audio). Sans état : `discover` appelle `create` depuis l'observateur de fichiers, sur un autre thread.
   Tests (nouveau `SoundDescriptionTest`) : chaque champ, chaque refus avec son endroit, même nom dans une source et dans deux, variantes chargées et rendues avec la description, variante en échec, rechargement à chaud, chargement par une carte et par un script.
3. **Tirage et valeurs par défaut.** `sounds/SoundDraw` (package-private, sans GL : poids, dernier exclu, plages, générateur injecté) ; état par nom de son dans le service (dernier tiré), gardé au rechargement. `PlayedSound` : variante, volume et hauteur tirés, séparés de ceux de l'appel (`setVolume` et `setPitch` n'effacent pas la variation). Tirage dans `findSource`, une fois la description chargée. `volumeOf` et tout usage de la hauteur (`move`, `giveVoice`, `sendChanges`) prennent le produit ; `playsFallback` compare à la variante. Portée, rayon et priorité lus par « appel, description, défaut » (priorité de `SoundSettings` `null` = non donnée ; rayon non donné distinct de 0) ; `playOnce` placé juge la portée avec celle de la description. Ajouter `playOnce(SoundData)` et `playOnce(SoundData, x, y)`, et `ISound.variant()` (nom du fichier joué, `null` avant le tirage). Aucune allocation par `playOnce`.
   Tests (nouveau `SoundVariantsTest`, graine fixée) : jamais deux fois de suite, poids sur un grand nombre de tirages, une seule variante, plages, boucle et retour d'un son virtuel sur la même variante, `restart`, priorité des valeurs, portée d'un son court, variante retirée par un rechargement (nouveau tirage), aucune allocation (comme `SoundVoicesTest`).
4. **`maxVoices`.** Dans `shareVoices` : un candidat dont le son est à sa limite ne peut prendre que la voix du plus faible de ses pareils (`Beats`) ; sinon il est laissé sans voix pour ce tick et le partage continue avec les autres. Limite baissée par un rechargement : les plus faibles rendent leur voix. `ALWAYS` ne dépasse pas la limite et ne donne pas de WARNING pour elle. Compteur à part `getLimitedSounds()` (refusés par `maxVoices` ou `minInterval`) : `getDroppedSounds` reste le signe d'un budget trop petit.
   Tests : limite tenue, les plus proches entendus parmi 100 boucles, échange quand l'écouteur bouge sans va-et-vient, sons d'autres noms non touchés, budget global plein, priorités, son court abandonné, limite rechargée.
5. **`minInterval`.** Après le calcul des volumes du tick, avant le partage des voix : parmi les nouveaux lancements du même nom, finir ceux qui sont trop tôt, puis garder le plus fort (à égalité, le premier lancé). Horloge du service en secondes réelles.
   Tests : trop tôt, à la limite, même tick avec le proche lancé après le lointain, son inaudible, délai de lancement, son attendu, `restart`, `ENDED` rendu, pause du jeu.
6. **Outils.** Commande `sounds` : variante, volume et hauteur tirés, nombre de sons limités ; `resources SoundData <nom>` montre les variantes si le modèle de `ResourceDescriber` le permet simplement ; nom de la variante dans le dessin de debug ; textes d'aide Lua (`name`, `range`, `node`, `priority`, `pitch`). Tests : `SoundsGenComTest`.
7. **Démo et exemple** (section suivante).
8. **Documents**, suite complète, vérification en jeu, `manual.py build` si le manuel change.

## Démo
- Scène `Sound2D`, nouvelle zone `variants` : un marcheur dont les pas tirent parmi 4 fichiers, une touche qui passe du son à variantes au son simple (comparaison à l'oreille), une touche qui lance 20 coups dans le même tick (`minInterval`) et une rangée de boucles bornée par `maxVoices`. Texte : dernière variante, hauteur, sons limités. Trouver la place en resserrant `formats`.
- Petits sons de pas et de coup générés par un programme du dépôt (`tools/generate_sounds.py`), mono, sans licence tierce (`licence.md`).
- `resources/scripts/demo/sound/walker.lua` joue ses pas par `self:playSound("footstep")` : preuve que l'appel Lua ne change pas.
- Manuel : pas de page ici (la page du son est l'objectif « Démo et manuel » de `current.md`) ; une phrase dans le guide des scripts d'entité, en anglais et en français, là où `playSound` est présenté.

## Documents à mettre à jour à la fin
- `docs/architecture/son.md` : description, tirage, limites, ordre des valeurs, nœud par défaut ; `ressources-cpu.md` (lecteur `.sound`, même nom) ; `scripts-entites.md`, `scripts.md`, `cartes.md`, `demo.md` (zone).
- `docs/debug-tools.md` (commande `sounds`), `docs/tests.md` (tests et couverture), `docs/decisions.md` (« Son » : décisions 1 à 11 en bref).
- `docs/limites.md` : retirer « Portée d'un son court » ; ajouter les suites de « Hors périmètre ».
- `docs/current.md` : supprimer l'objectif « Variantes d'un son ». `licence.md` : sons générés.
- Historia, `docs/notes-moteur.md` (section du son) : format `.sound`, `self:playSound` inchangé, marqué « (moteur, branche `feature/sound-variants`) ». `docs/manques-moteur.md` : rien à y supprimer (vide au 2026-12-22).
- Supprimer ce plan (discussion B).

## Hors périmètre (à noter dans `docs/limites.md`, « Son »)
- Ordre fixe ou mélange complet des variantes (`sequence`, `shuffle`) ; description faite en code ; ajout d'une variante par un mod sans remplacer la description.
- Limite commune à plusieurs sons (tous les coups ensemble) : cible, `maxVoices` sur un nœud de l'arbre de gains.
- Courbe de volume et largeur du panoramique dans la description.
- Description ajoutée pendant le jeu à côté d'un audio de même nom déjà connu : prise au redémarrage.
- Variante choisie selon une surface ou un paramètre : le jeu choisit le nom.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 5 : Opus 5.6, effort `high` (API publique, partage des voix délicat). Étapes 6 à 8 : Sonnet 5.6, effort `medium` (commande, démo, docs).
- Discussion B : Opus 5.6, effort `high` (relire un gros diff au regard du plan).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/variantes-son.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/sound-variants`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (scène `Sound2D`, zone `variants`, au casque : pas variés et jamais répétés de suite, 20 coups sans pic de volume, boucles les plus proches entendues ; `LuaPlatformer2D` et `Menu2D` : volume des sons inchangé après l'étape 1). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/sound-variants`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
Étapes 1 à 8 faites, un commit par étape, sur `feature/sound-variants`.

### Écarts et ajouts
- **Hauteur tirée absente du texte de la zone `variants`** : `ISound` ne la rend pas (seul `variant()` était prévu dans l'API) ; elle se lit par la commande `sounds` (`drawnPitch`).
- **Pas de phrase en français dans le guide des scripts d'entité** : la page française est en retard et n'a pas la section des sons ; elle se traduit en lot avant une version (`docs/manuel.md`). Phrase anglaise faite.
- Avec `minInterval`, la dernière variante retenue est celle du son accepté : les variantes entendues ne se suivent jamais.
- Rechargement d'une description : le tirage est gardé, dans les nouvelles plages.
- `ISound.variant()` vaut `null` pour un son d'un seul fichier.
- Nœud inconnu dans une description : WARNING une fois.
- Les pas de la zone passent par trois états (tirés, même fichier, aucun), les balises s'allument par une touche : la scène reste écoutable.
- Limite trouvée, notée dans `docs/limites.md` : variante nommée avec son extension et mod qui change le format de l'audio.

### Vérifié
- Suite complète (`mvn -o -q test`) sur `6d89f5a4` : 4 807 tests, aucun échec, 24 ignorés. Après ce commit, seulement des documents.
- En jeu (`scenario.py`, `Sound2D`, même code) : 20 coups lancés, 19 limités ; 3 balises entendues sur 6, qui changent avec l'écouteur ; pas de fuite, aucune erreur ni WARNING ; une capture de la zone.
- `manual.py build` et tests de `tools/tests` : réussis.
- Non lancé : `tools/coverage.py` (plancher non relevé).

### À vérifier à la main
- `Sound2D`, zone `variants`, au casque : pas variés et jamais répétés de suite (V compare avec un seul fichier, puis coupe les pas) ; H, 20 coups sans pic de volume ; G puis les flèches vers la droite, les balises les plus proches entendues. Une balise un peu plus proche peut attendre : une voix ne s'échange qu'à partir d'un volume 1,25 fois plus fort (`RETURN_MARGIN`).
- `Sound2D`, zone `entities` : les pas du marcheur en Lua, l'écouteur sur le visiteur (L).
- `LuaPlatformer2D` et `Menu2D` : volume des sons inchangé.
