# Écrire `docs/current.md`
Quand un point passe de `later.md` à `current.md` (seul cas où une discussion de planification écrit ces deux fichiers, après accord de l'utilisateur).

## But
`current.md` est le **seul gros point en cours**, découpé en objectifs qu'on peut terminer. Il dit ce qui reste à faire, rien d'autre : l'état présent est dans `architecture/`, les raisons durables dans `decisions.md`, l'historique dans git, le détail d'un objectif en cours d'implémentation dans `docs/plan/`. Il sert de point d'entrée aux skills : `/planification-ml` part d'un de ses objectifs, `/implement-next-objective` prend sa première puce (ou celle marquée (U)), `/pr-ml` et `/revue-pratiques` vérifient qu'il ne garde aucune trace de ce qui est fini.

## Cycle de vie
1. `current.md` vide → discuter avec l'utilisateur du point en tête de `later.md` (et des autres documents : un point plus urgent peut exister ailleurs, un prérequis peut manquer).
2. Écrire le point dans `current.md` (format ci-dessous) et retirer sa section de `later.md` ; les lignes de `limites.md` que le point prend en sortent ; ce qui n'entre pas dans le point reste dans `later.md` (autre gros point) ou dans `limites.md` (limite, suite conditionnelle). Mettre à jour les renvois (`CLAUDE.md`, `bonnes-pratiques.md`, autres sections de `later.md`).
3. Chaque objectif passe par `/planification-ml <objectif>` → `docs/plan/<sujet>.md`, puis implémentation et `/pr-ml`. Un objectif simple (peu de fichiers, aucun choix de conception ni d'API ouvert) peut aller directement à `/implement-next-objective`.
4. Objectif atteint → supprimer sa puce dans la même branche (ou la réduire à son reste), décrire le nouvel état dans le fichier du système de `architecture/`, noter ce qu'il laisse dans `limites.md` (section du système), supprimer le plan.
5. Dernière puce supprimée → le fichier ne garde que son en-tête : retour en 1.

## Format
- **Titre** : `# Gros point actuel — <nom du point>` (le nom de la section de `later.md`).
- **Paragraphe de règles** (fixe, recopié d'un point à l'autre) : ce qui reste seulement, pas d'historique, propositions à valider avant d'appliquer, changements cassants maintenant, un `/planification-ml` par objectif sauf un objectif simple (`/implement-next-objective`), signification de (U).
- **Paragraphe de philosophie** (fixe, recopié d'un point à l'autre) : la philosophie de `decisions.md`, qui s'applique à tout point ; elle n'a pas de fin.
- **Paragraphe de cadrage** (trois ou quatre phrases) : pourquoi ce point passe avant les autres (ce qui en dépend), et le **critère de fin** du point entier, vérifiable (ex. « la démo compile contre la seule API publique »). Le critère se formule **sans rien de propre à un jeu** : le besoin d'Historia justifie l'ordre du point (phrase de cadrage), jamais sa fin ; le branchement d'un jeu tiers est une vérification du jar par un projet externe, écrite hors du critère.
- **Objectifs** : une puce de premier niveau par objectif, `- **Nom court** : …`, dans l'ordre d'exécution (du moins risqué au plus cassant, prérequis d'abord). Une puce = un objectif planifiable et fusionnable seul (une branche, une PR), ni une tâche de dix minutes ni un point entier. `(U)` sur le plus urgent seulement.
- **Sous-puces** d'un objectif : les constats précis (classe, méthode, champ, chiffre daté « au AAAA-MM-JJ »), la cible, et ce qui reste **à décider** (marqué « à décider » ou « à discuter avant toute décision ») : la planification part de là. Assez de détail pour que `/planification-ml` n'ait pas à relire `later.md`, pas de solution détaillée (elle va dans le plan).
- **Dernier objectif = test d'acceptation** du point quand c'est possible (une démo, un module, une scène qui doit fonctionner). Il prouve le système pour plusieurs jeux, **jamais par l'usage qu'en fera le jeu qui l'a demandé** : un jeu d'un autre genre, où chaque brique a un autre rôle (seuls les tests simples par brique peuvent ressembler à l'usage demandé), et le plan dit ce que l'acceptation prouve de plus qu'eux. De plus : chaque accroche publique du système (classe extensible, interface à implémenter, source GLSL remplaçable) est exercée par la démo ou un exemple du manuel, pas seulement par un test ; le coût est mesuré à l'échelle d'un vrai jeu, y compris ce qui est hors de la vue ou inactif ; ce qui se révèle impossible ou pénible par les accroches est corrigé ou inscrit dans `limites.md`.

## Ce qui n'y va pas
- Rien de conditionnel (« si les mesures l'exigent », « si un vrai jeu le demande ») : ces lignes vont dans `limites.md` (`bonnes-pratiques.md`, point 6).
- Aucun « fait », « déjà », « aujourd'hui fait X », aucune date de fin.
- Pas de bug découvert hors du point : il va dans `limites.md` (section de son système, marqué *(bug relevé)*) ou dans `futur-discussion.md`.
- Pas de second gros point : un objectif qui grossit au point d'en devenir un retourne dans `later.md`.
