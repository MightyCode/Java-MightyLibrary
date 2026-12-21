---
name: planification-ml
description: Prépare un gros point (passage de later.md à current.md, changement d'API, nouveau système) par une discussion en questions-réponses, écrit un plan autonome dans docs/plan/<sujet>.md, puis donne les deux commandes à copier pour les discussions suivantes (implémentation, puis `/pr-ml`), chacune avec le modèle et l'effort recommandés. Ne code rien. À utiliser quand l'utilisateur dit /planification-ml <sujet>, ou demande un plan avant de commencer.
disable-model-invocation: true
---

# Planification

Un plan n'est pas un cahier des charges rédigé seul : il naît d'une discussion. Le travail se fait ici en trois temps, et le code est écrit dans **une autre discussion** à partir du fichier produit. Rien n'est commité par ce skill : le plan reste un fichier non suivi dans le dossier du dépôt principal jusqu'à la discussion d'implémentation, qui le commite en premier sur sa branche.

## 1. Comprendre l'existant (sans rien modifier)
- Lire les extraits utiles : `docs/current.md`, la section de `docs/later.md` qui concerne le sujet (liste des points : `grep -n '^## ' docs/later.md`), les sections de `docs/limites.md` des systèmes touchés (limites connues, bugs relevés), les fichiers de `docs/architecture/` des systèmes touchés (choisis dans `docs/architecture/index.md`) et les sections de `docs/debug-tools.md` touchées, `docs/decisions.md` s'il y a une décision proche. Puis le code concerné, par extraits (Grep, Read avec offset/limit).
- Relever : ce qui existe déjà et peut être réutilisé (modèles du moteur : `Identifier`, propriétaire des fenêtres, vue courante, `Workers`…), le défaut ou le manque précis, les tests qui couvrent la zone.
- Vérifier si `later.md`, `limites.md` ou `futur-discussion.md` prévoit déjà le sujet, et à quelle étape : le dire à l'utilisateur, avec ce qui est prévu et ce qui ne l'est pas.
- Lire la boîte d'arrivée du jeu, `C:\Autres\Projet\historia-vision-stone\docs\manques-moteur.md` (manques du moteur trouvés par Historia) : une ligne qui touche le sujet entre dans la discussion ; le plan range chaque ligne lue dans `current.md`, `later.md` (gros point ou « Petites demandes d'Historia »), `limites.md` ou ses étapes, et prévoit de la supprimer du fichier du jeu à la fin de l'implémentation (seules écritures du moteur dans le dépôt du jeu, avec ses notes pour le jeu dans le `docs/notes-moteur.md` du jeu (section du sujet), marquées « (moteur, branche `…`) »). Le dire à l'utilisateur.
- **Comparer à l'existant hors du moteur**, avant de donner un avis : comment les moteurs et bibliothèques connus traitent le sujet (selon le sujet : libGDX, LWJGL/jMonkeyEngine, raylib, LÖVE, MonoGame, Godot, Bevy, three.js, Unity, Unreal…), et ce qu'en disent la documentation, les articles et les discussions en ligne (recherche web). Relever : le modèle qu'ils ont en commun, ce qui les distingue et pourquoi, les écueils qu'ils documentent, les noms usuels (éviter un nom qui veut dire autre chose ailleurs). Le dire à l'utilisateur en quelques lignes, avec les sources, et en tirer des questions quand notre modèle s'en écarte. Ne pas recopier de code (licences).

## 2. Discuter (questions-réponses, une passe à la fois)
- Donner d'abord un avis court : le modèle proposé, ce qui serait durable à l'échelle d'un vrai jeu (milliers de ressources, mods, projets tiers), ce qui changerait plus tard et à quel coût. Préférer corriger le modèle plutôt qu'un pansement.
- Poser les questions **par petits lots** (3 à 5), avec pour chacune une recommandation et son pourquoi. Attendre les réponses avant le lot suivant. `AskUserQuestion` convient pour des choix fermés ; une question ouverte se pose en texte.
- Après chaque lot, reformuler les décisions prises en une ligne chacune, et signaler les conséquences sur le reste (une décision en entraîne souvent une autre : touches, docs, démo, tests).
- Quand une décision de l'utilisateur ouvre un cas nouveau, le dire tout de suite plutôt que de le découvrir pendant l'implémentation.
- Terminer par « Des dernières remarques ? » : lister ce que l'utilisateur n'a pas mentionné (sécurité, mode release, autre contexte/fenêtre, scripts, docs, place dans `current.md`).

## 3. Écrire le plan : `docs/plan/<sujet-en-kebab>.md`
Le plan **se lit seul** : une discussion neuve, sans cet historique, doit pouvoir l'exécuter. Il est mis à jour à chaque lot de réponses, pas seulement à la fin. Structure :

1. **Titre, statut** (à valider / validé), et la liste des décisions prises.
2. **Pour démarrer** : sections de doc à lire, nom suggéré de la branche de sujet, rappel « compiler et tester avec les commandes de `CLAUDE.md`, vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur ».
3. **Contexte : ce qui existe**, avec les classes et fichiers concernés (chemins), le défaut précis, les sources et modèles à réutiliser, les tests existants.
4. **Décisions** : une ligne par décision, avec son pourquoi quand il n'est pas évident.
5. **Étapes** numérotées, une par commit : fichiers touchés, comportement attendu, tests JUnit à écrire (logique sans GL), vérification en jeu. Dire si une étape peut être fusionnée seule.
6. **Démo** : la scène du groupe de fonctionnalités à compléter (une par groupe, `docs/decisions.md`), une nouvelle scène (inscrite dans `DemoScenes`) seulement pour un groupe nouveau, trop gros ou trop différent ; exemple du manuel à ajouter.
7. **Documents à mettre à jour à la fin** : le fichier du système dans `architecture/` (nouvel état, au présent ; un nouveau système = un nouveau fichier et sa ligne dans `architecture/index.md`), `debug-tools.md`, `decisions.md`, `limites.md` (ce que le point laisse : limites, suites conditionnelles ; lignes prises par le point retirées), `later.md` (seulement un gros point nouveau ou modifié), `futur-discussion.md`, `docs/tests.md` (tests couverts), `CLAUDE.md` (nouvelle règle), `current.md`. Et : « supprimer ce plan ».
8. **Hors périmètre** : ce qui est volontairement laissé à plus tard, avec l'endroit où c'est noté.
9. **Questions restantes** à trancher au début de l'implémentation (idéalement une ou zéro).
10. **Modèles recommandés** : pour la discussion A, le modèle et l'effort (`low`/`medium`/`high`/`xhigh`/`max`) par groupe d'étapes, avec la raison en quelques mots (conception d'une API ou d'un modèle durable, logique délicate, gros fichier → modèle le plus capable et effort élevé ; migration mécanique, docs → modèle plus économique, effort moyen) ; pour la discussion B (`/pr-ml`), un modèle et un effort (relire un gros diff au regard du plan demande un modèle capable). Ils sont recopiés dans les deux commandes de l'étape 4. Utiliser les modèles les plus récents disponibles au moment du plan.
11. **Déroulé** : recopier le bloc ci-dessous en adaptant `<branche>` et la liste des vérifications manuelles. C'est lui qui pilote les deux discussions suivantes, dont les commandes tiennent en une ligne.

```markdown
## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/<sujet>.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `<branche>`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. À chaque étape : compiler, puis lancer en arrière-plan les seuls tests du système touché (`-pl <module> -Dtest=…`, règle de `CLAUDE.md`) pendant l'écriture de l'étape suivante. À la dernière étape seulement : suite complète (`mvn -o -q test`), vérification en jeu (`scenario.py`, prévenir l'utilisateur) et `manual.py build`.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (<scènes, touches, configs>). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml <branche>`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».
```

Pas d'historique de la discussion dans le plan, seulement l'état des décisions. Réponses courtes dans la discussion : le détail va dans le fichier.

## 4. Donner les commandes des discussions suivantes
Quand l'utilisateur est satisfait du plan, lui donner les deux commandes, chacune dans son bloc de code, **à copier telles quelles en une seule fois** : le modèle et l'effort recommandés (« Modèles recommandés ») sont dans la commande, pas dans un message à part. Le déroulé de A est dans la section « Déroulé » du plan, celui de B dans le skill `/pr-ml`.

Discussion A (implémentation) :
```text
Implémente le fichier docs/plan/<sujet>.md — modèle recommandé : <modèle>, effort <effort> pour les premières étapes (<raison courte>).
```

Discussion B (relecture, PR, fusion) :
```text
/pr-ml <branche> — modèle recommandé : <modèle>, effort <effort> (<raison courte>).
```

Rappeler en une ligne que la discussion B se lance une fois la branche poussée par la discussion A.

## Règles
- Ce skill ne modifie que `docs/plan/<sujet>.md`. Pas de code, pas de commit, pas de changement des autres docs : ils sont listés dans le plan pour la fin de l'implémentation.
- Un plan existant dans `docs/plan/` sur le même sujet : le reprendre et le mettre à jour, pas en créer un second.
- Le plan ne doit pas décrire ce qui est déjà vrai comme à faire : relire l'existant avant chaque étape écrite.

## Annexe : écrire `docs/current.md`
Quand un point passe de `later.md` à `current.md` (seul cas où une discussion de planification écrit ces deux fichiers, après accord de l'utilisateur).

### But
`current.md` est le **seul gros point en cours**, découpé en objectifs qu'on peut terminer. Il dit ce qui reste à faire, rien d'autre : l'état présent est dans `architecture/`, les raisons durables dans `decisions.md`, l'historique dans git, le détail d'un objectif en cours d'implémentation dans `docs/plan/`. Il sert de point d'entrée aux skills : `/planification-ml` part d'un de ses objectifs, `/implement-next-objective` prend sa première puce (ou celle marquée (U)), `/pr-ml` et `/revue-pratiques` vérifient qu'il ne garde aucune trace de ce qui est fini.

### Cycle de vie
1. `current.md` vide → discuter avec l'utilisateur du point en tête de `later.md` (et des autres documents : un point plus urgent peut exister ailleurs, un prérequis peut manquer).
2. Écrire le point dans `current.md` (format ci-dessous) et retirer sa section de `later.md` ; les lignes de `limites.md` que le point prend en sortent ; ce qui n'entre pas dans le point reste dans `later.md` (autre gros point) ou dans `limites.md` (limite, suite conditionnelle). Mettre à jour les renvois (`CLAUDE.md`, `bonnes-pratiques.md`, autres sections de `later.md`).
3. Chaque objectif passe par `/planification-ml <objectif>` → `docs/plan/<sujet>.md`, puis implémentation et `/pr-ml`. Un objectif simple (peu de fichiers, aucun choix de conception ni d'API ouvert) peut aller directement à `/implement-next-objective`.
4. Objectif atteint → supprimer sa puce dans la même branche (ou la réduire à son reste), décrire le nouvel état dans le fichier du système de `architecture/`, noter ce qu'il laisse dans `limites.md` (section du système), supprimer le plan.
5. Dernière puce supprimée → le fichier ne garde que son en-tête : retour en 1.

### Format
- **Titre** : `# Gros point actuel — <nom du point>` (le nom de la section de `later.md`).
- **Paragraphe de règles** (fixe, recopié d'un point à l'autre) : ce qui reste seulement, pas d'historique, propositions à valider avant d'appliquer, changements cassants maintenant, un `/planification-ml` par objectif, signification de (U).
- **Paragraphe de philosophie** (fixe, recopié d'un point à l'autre) : la philosophie de `decisions.md`, qui s'applique à tout point ; elle n'a pas de fin.
- **Paragraphe de cadrage** (trois ou quatre phrases) : pourquoi ce point passe avant les autres (ce qui en dépend), et le **critère de fin** du point entier, vérifiable (ex. « la démo compile contre la seule API publique »). Le critère se formule **sans rien de propre à un jeu** : le besoin d'Historia justifie l'ordre du point (phrase de cadrage), jamais sa fin ; le branchement d'un jeu tiers est une vérification du jar par un projet externe, écrite hors du critère.
- **Objectifs** : une puce de premier niveau par objectif, `- **Nom court** : …`, dans l'ordre d'exécution (du moins risqué au plus cassant, prérequis d'abord). Une puce = un objectif planifiable et fusionnable seul (une branche, une PR), ni une tâche de dix minutes ni un point entier. `(U)` sur le plus urgent seulement.
- **Sous-puces** d'un objectif : les constats précis (classe, méthode, champ, chiffre daté « au AAAA-MM-JJ »), la cible, et ce qui reste **à décider** (marqué « à décider » ou « à discuter avant toute décision ») : la planification part de là. Assez de détail pour que `/planification-ml` n'ait pas à relire `later.md`, pas de solution détaillée (elle va dans le plan).
- **Dernier objectif = test d'acceptation** du point quand c'est possible (une démo, un module, une scène qui doit fonctionner). Il prouve le système pour plusieurs jeux, pas le cas du jeu qui l'a demandé : chaque accroche publique du système (classe extensible, interface à implémenter, source GLSL remplaçable) est exercée par la démo ou un exemple du manuel, pas seulement par un test ; le coût est mesuré à l'échelle d'un vrai jeu, y compris ce qui est hors de la vue ou inactif ; ce qui se révèle impossible ou pénible par les accroches est corrigé ou inscrit dans `limites.md`.

### Ce qui n'y va pas
- Rien de conditionnel (« si les mesures l'exigent », « si un vrai jeu le demande ») : ces lignes vont dans `limites.md` (`bonnes-pratiques.md`, point 6).
- Aucun « fait », « déjà », « aujourd'hui fait X », aucune date de fin.
- Pas de bug découvert hors du point : il va dans `limites.md` (section de son système, marqué *(bug relevé)*) ou dans `futur-discussion.md`.
- Pas de second gros point : un objectif qui grossit au point d'en devenir un retourne dans `later.md`.
