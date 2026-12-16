# Gros point actuel — Démo : scènes regroupées par thème

**Ce fichier ne contient que ce qui reste à faire, jamais l'historique.** Quand un objectif est atteint (même en partie) : supprimer sa ligne, ou la réécrire pour ne garder que le reste. Aucun « fait », « déjà », « aujourd'hui fait X » : l'état actuel est décrit dans `architecture/`, l'historique est dans git. Fichier vide → **discuter** avec l'utilisateur du point en tête de `later.md`, puis l'écrire ici (format et cycle de vie : skill `/planification-ml`, « Écrire `docs/current.md` »). Propositions **à valider avec l'utilisateur avant d'appliquer** ; changements cassants maintenant, avant toute version publiée. Chaque objectif passe par `/planification-ml` avant son implémentation. (U) = le plus urgent.

Philosophie de `decisions.md` : usage courant facile (niveau Processing), réimplémentation (presque) complète possible par héritage + injection. Prérequis de la bibliothèque réutilisable, du modding, du thème et des langues, de Lua et de la physique injectable : chaque commit écrit sans elle ajoute du code à reprendre.

La démo mêle bancs visuels, jeux échantillons, mesures et références d'images dans une liste plate de 36 scènes (au 2026-12-16) : les mêmes objets s'y répètent (leviers, portes, caisses, joueurs), peu montrent un vrai cas. Règle (`decisions.md`, « Kit de test et tests », démo) : une scène par groupe de fonctionnalités, plusieurs seulement si le groupe est trop gros ou trop différent ; ce qui ne sert qu'à vérifier va dans les tests, le rôle pédagogique dans `manual/examples`. Cible : environ 36 scènes (27 de 2D, 6 références, 3 de 3D). Une scène fusionnée est un seul monde parcouru à la caméra libre, une zone par fonctionnalité (pas de pages) ; une scène à interface fixe a des zones d'écran (`DemoZones.screen`).

**Critère de fin** : `DemoScenesTest` passe avec une table `PENDING` vide (chaque scène a un groupe et une sorte, un seul banc par groupe sauf raison écrite, toute description sous le plafond, tout nom en `<Groupe>2D`/`<Groupe>3D`), aucune scène ne double un exemple du manuel, et le test de fumée, les références d'images et `manual.py build` passent.

Objectifs, dans l'ordre (du moins risqué au plus risqué). Chacun retire ses scènes de `PENDING`, renomme la scène qui reste, suit les noms dans les tests, `SmokeCases`, les outils, les docs et le manuel, et déplace vers un test ce qui ne servait qu'à vérifier.

- **3D** : `Scene3D` ← `Scene3DBis`, `ColorSpaceSplit3D` ; `CLAUDE.md` (« Priorités ») ne nomme plus `Scene3DBis`.
- **Acceptation** : `PENDING` vide ; relire `SEPARATE` (chaque raison tient encore) ; `docs/architecture/demo.md`, `decisions.md`, `tests.md` et la page du manuel décrivent la démo telle qu'elle est.
