# Gros point actuel — Kit de test : suites

**Ce fichier ne contient que ce qui reste à faire, jamais l'historique.** Quand un objectif est atteint (même en partie) : supprimer sa ligne, ou la réécrire pour ne garder que le reste. Aucun « fait », « déjà », « aujourd'hui fait X » : l'état actuel est décrit dans `architecture.md`, l'historique est dans git. Fichier vide → **discuter** avec l'utilisateur du point en tête de `later.md`, puis l'écrire ici (format et cycle de vie : `later.md`, « Écrire `current.md` »). Propositions **à valider avec l'utilisateur avant d'appliquer** ; changements cassants maintenant, avant toute version publiée. Chaque objectif passe par `/planification-ml` avant son implémentation. (U) = le plus urgent.

Philosophie de `decisions.md` : usage courant facile (niveau Processing), réimplémentation (presque) complète possible par héritage + injection. Prérequis de la bibliothèque réutilisable, du modding, du thème et des langues, de Lua et de la physique injectable : chaque commit écrit sans elle ajoute du code à reprendre.

Pourquoi maintenant : les jeux vont utiliser le kit comme dépendance de test, et un usage en parallèle (JUnit) ou sur macOS casserait loin de la cause (contexte GL repris sur un autre thread, « Another test engine runs », premier thread absent). Les tests GL du kit n'ont aucune image de référence propre. Critère de fin : un test GL du kit comparé à ses deux séries (machine de l'utilisateur et `linux-mesa-llvmpipe`) dans la CI, l'exécution parallèle effective refusée par un test, le profil macOS présent dans `base-parent`.

- **Références du kit, garde du parallèle, macOS** : plan dans `docs/plan/kit-de-test-suites.md`.
