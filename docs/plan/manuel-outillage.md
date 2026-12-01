# Manuel : outillage et squelette

**Statut** : validé.

Premier objectif de `docs/current.md` (« Manuel et documentation de l'API », point « Outillage et squelette »). Les trois autres objectifs (Javadoc de l'API publique, contre la péremption, démarrage rapide) auront chacun leur propre plan ; celui-ci pose ce sur quoi ils s'appuient : sources, prétraitement, construction, tests Python, CI, publication.

Décisions prises :
- Générateur : MkDocs 1.6 + Material for MkDocs 9.7, **sans aucun plugin ni hook MkDocs** (seuls le plugin `search` intégré à Material, des extensions Markdown et une surcharge de gabarit) ; toute logique propre au projet est un prétraitement Python (`tools/manual.py`).
- Une construction par langue (`en`, `fr`), reliées par le sélecteur de langue natif de Material (`extra.alternate`) ; pas de `mkdocs-static-i18n`.
- Publication sur GitHub Pages par la CI, déployée seulement depuis `dev` ; construite et vérifiée à chaque push de toute branche.
- Une seule version `dev` avant la première version publiée, adresses déjà de la forme `/<version>/<langue>/`.
- Plan du manuel : Diátaxis adapté (Getting started, Concepts, Guides, Extending, Recipes, Reference).
- Squelette : accueil + une page d'index par section, en anglais et en français.
- Page sans traduction : la page anglaise dans le site français, avec un bandeau.
- Outils Python dans un venv `.venv-manual/` créé par le script ; dépendances à version exacte avec empreintes sha256.
- Tests `unittest` du prétraitement dès maintenant, lancés par la CI.
- Règles d'écriture dans `docs/manuel.md` ; licence du texte décidée avec « Distribution et versions ».

## Pour démarrer
- Lire : `docs/current.md` (le point entier, pour savoir ce que les objectifs suivants ajouteront au prétraitement), `docs/later.md` (« Écrire `current.md` », « Distribution et versions »), `.github/workflows/ci.yml`, `licence.md` (structure, pour y ajouter les outils de build), `docs/debug-tools.md` (pour y placer `tools/manual.py`).
- Branche de sujet depuis `dev` : `feature/manual-tooling`.
- Le Java ne change pas : pas de `mvn` nécessaire, sauf si une étape touche autre chose. Construire le manuel avec `python tools/manual.py build`, tester avec `python -m unittest discover -s tools/tests`, vérifier le rendu avec `python tools/manual.py serve` **en prévenant l'utilisateur** (serveur local, page à ouvrir dans un navigateur ; le panneau navigateur de l'application peut l'afficher).
- Le premier `build` télécharge les paquets depuis PyPI (réseau requis une fois).

## Contexte : ce qui existe
- Aucun manuel : `docs/` contient des notes internes en français (pas pour l'utilisateur du jar) ; `README.md` donne un court « Créer un jeu avec la bibliothèque » (poms, kit de test), à relier au manuel plus tard (objectif « Démarrage rapide »).
- Outils Python dans `tools/` (`scenario.py`, `coverage.py`, `references.py`…), sans dépendance externe ni test Python ; Python 3.12 sur la machine de l'utilisateur (Windows), `python3` sur le runner (ubuntu-24.04).
- CI : un seul job `test` (`.github/workflows/ci.yml`, `on: push`), Maven `verify` sous Xvfb, artefacts `references` et `coverage`.
- Dépôt GitHub public `MightyCode/Java-MightyLibrary`, branche par défaut `master`, GitHub Pages non activé.
- `.gitignore` ignore déjà `target/` (le site construit y va) ; `mvn clean` à la racine est proscrit (`CLAUDE.md`), mais `target/manual/` doit pouvoir disparaître sans dommage (tout s'y reconstruit).
- État des outils (recherche du 2026-12-01) : Material for MkDocs est en maintenance depuis la 9.7 (correctifs critiques seulement, jusqu'à fin 2026 ou mai 2027 selon la source) ; MkDocs 2.0 supprime les plugins et Material ne le suivra pas (`mkdocs<2` fixé par Material) ; le successeur Zensical (même équipe) lit `mkdocs.yml`, le Markdown et les surcharges de Material, mais n'a encore ni i18n, ni API publique de modules, ni versions natives. D'où : rien qui dépende de MkDocs au-delà de sa configuration et d'un gabarit, pour passer à Zensical (ou un autre) en changeant la commande de construction.
  Sources : https://squidfunk.github.io/mkdocs-material/changelog/, https://squidfunk.github.io/mkdocs-material/blog/2026/02/18/mkdocs-2.0/, https://zensical.org/roadmap/.

## Décisions
- **Sources** : `manual/en/…` (référence, écrite au fil de l'eau), `manual/fr/…` (traduction, même arborescence, mêmes noms de fichiers ; une page peut manquer) ; `manual/mkdocs.yml` commun (thème, navigation, extensions Markdown) ; `manual/overrides/` (surcharges de gabarits de Material). Navigation écrite une fois dans `mkdocs.yml` (chemins relatifs, valables pour les deux langues) ; titres de navigation tirés du premier titre de chaque page, donc traduits avec la page.
- **Prétraitement** (`tools/manual.py`) : pour chaque langue, copie les sources dans `target/manual/build/<langue>/docs/`, complète le français par les pages anglaises manquantes (avec le bandeau), écrit le `mkdocs.yml` de la langue (`docs_dir`, `site_dir`, `site_url`, `theme.language`, langue de `search`, `extra.alternate`), puis lance `mkdocs build --strict` sur lui. Les transformations sont une liste de fonctions pures (texte → texte, page par page) où les objectifs suivants ajoutent les leurs (liens `[[api:…]]`, exemples inclus, pages générées, empreintes). Pourquoi : la logique du projet ne dépend d'aucune API de MkDocs, et elle se teste sans MkDocs.
- **Construction stricte** : `--strict` (lien interne cassé, page hors navigation, ancre absente = échec), en local comme en CI.
- **Site construit** : `target/manual/site/` (hors git), arborescence `dev/en/`, `dev/fr/`, et `index.html` racine qui redirige vers `dev/en/` (balise `meta refresh` + lien). Le nom de version `dev` est une constante du script, seul endroit à changer avec « Distribution et versions ».
- **Adresse** : `https://mightycode.github.io/Java-MightyLibrary/dev/<langue>/` (`site_url` par langue) ; pas de domaine propre.
- **Langues** : sélecteur `extra.alternate` de Material ; il garde la page courante grâce à une surcharge de `partials/alternate.html` dans `manual/overrides/` (lien `{{ base_url }}/../<langue>/{{ page.url }}`, relatif, valable en local comme sur Pages ; toute page anglaise existe en français grâce au repli). Recherche par langue.
- **Bandeau des pages non traduites** : admonition en tête de la page copiée, en français (« Cette page n'est pas encore traduite ; voici la version anglaise. »), extension Markdown `admonition`.
- **Thème** : Material par défaut, palette claire/sombre qui suit le système avec bouton de bascule, recherche, bouton de copie du code, onglets de navigation par section ; pas de logo ni de couleurs propres (point « Thème » plus tard). Pied de page « © MightyCode » seul.
- **Environnement Python** : `tools/manual.py` crée `.venv-manual/` à la racine (ignoré par git, hors de `target/`) avec le Python qui le lance, y installe `tools/manual-requirements.txt` avec `--require-hashes`, et garde l'empreinte de ce fichier dans le venv pour réinstaller quand il change. Chemins de l'interpréteur selon l'OS (`Scripts/python.exe` sous Windows, `bin/python` ailleurs). Rien dans le Python de l'utilisateur.
- **Dépendances** : `tools/manual-requirements.in` (dépendances directes : `mkdocs`, `mkdocs-material`, versions exactes) et `tools/manual-requirements.txt` (toutes, transitives comprises, à version exacte avec sha256), régénéré par `python tools/manual.py lock` qui installe `uv` dans le venv et lance `uv pip compile --universal --generate-hashes` (un seul fichier valable sous Windows et Linux, marqueurs de plateforme compris ; `pip-compile` ne résout que pour la plateforme qui le lance). Outils de build seulement, rien dans le jar.
- **Commandes** : `python tools/manual.py build [--lang en|fr]` (les deux par défaut, plus la redirection racine), `serve [--port 8000]` (construit, sert `target/manual/site/` par `http.server`, reconstruit quand un fichier de `manual/` change (scrutation toutes les secondes), sans rechargement automatique du navigateur ; affiche l'adresse `http://localhost:<port>/dev/en/`), `lock`, `clean` (supprime `target/manual/`).
- **Tests Python** : `tools/tests/test_manual.py`, `unittest` de la bibliothèque standard, sans MkDocs (le prétraitement est testé sur des dossiers temporaires) ; lancés par `python -m unittest discover -s tools/tests` en local et par la CI.
- **CI** : job `manual` à part, parallèle à `test`, sans Java (Python 3.12 par `actions/setup-python`, cache pip sur `tools/manual-requirements.txt`) : installe avec `--require-hashes` (sans venv sur le runner : `manual.py` accepte `--no-venv`), lance les tests Python, construit. Puis, seulement si `github.ref == 'refs/heads/dev'` : `actions/upload-pages-artifact` (dossier `target/manual/site/`) et job `deploy` (`actions/deploy-pages`, `environment: github-pages`, `permissions: pages: write, id-token: write`, rien d'autre). Pas de branche `gh-pages`.
- **Publication, côté GitHub (à faire par l'utilisateur, réglages du dépôt)** : Settings → Pages → Source « GitHub Actions » ; Settings → Environments → `github-pages` → règles de déploiement : ajouter la branche `dev` (par défaut, seule la branche par défaut `master` peut déployer). Sans cela, le job `deploy` échoue.
- **Règles d'écriture** : `docs/manuel.md` (français, notes internes) : langue (anglais d'abord, français en lot avant chaque version publiée), ton (deuxième personne, phrases courtes, le pourquoi avec le comment), gabarit d'une page (titre, à quoi sert, exemple minimal, détails, voir aussi), sections Diátaxis et ce qui va dans chacune, nommage des fichiers (kebab-case anglais, identiques en français), commandes. Les règles vérifiables vont dans `bonnes-pratiques.md` avec l'objectif « Contre la péremption ».

## Étapes
Chaque étape est un commit ; seule la 3 a besoin des réglages GitHub pour son déploiement (le reste se fusionnerait seul).

1. **Outillage** : `tools/manual.py` (venv, `lock`, `build`, `serve`, `clean`, `--no-venv`), `tools/manual-requirements.in` et `.txt` (généré par `lock`, dernière 9.7.x de Material et MkDocs 1.6.x au moment de l'implémentation), `manual/mkdocs.yml` (thème, extensions `admonition`, `toc` avec ancres, `pymdownx.superfences`, `pymdownx.highlight` ; navigation minimale), `manual/overrides/partials/alternate.html`, `manual/en/index.md` et `manual/fr/index.md` provisoires, `.gitignore` (`.venv-manual/`). Vérifier : `build` réussit, `target/manual/site/index.html` redirige, `dev/en/` et `dev/fr/` existent ; `serve` : le sélecteur de langue passe d'une page à la même page dans l'autre langue ; un lien cassé fait échouer `build`.
2. **Prétraitement et tests** : liste de transformations (vide hormis le repli), repli des pages françaises manquantes avec bandeau, `tools/tests/test_manual.py` : arborescence produite pour chaque langue, page présente en anglais seulement → copiée en français avec le bandeau en tête, page traduite → non touchée, `mkdocs.yml` de chaque langue (`site_url`, langue, `alternate`), redirection racine vers `dev/en/`, ordre des transformations appliqué page par page. Vérifier : tests verts, page de test sans traduction visible avec bandeau dans `serve`.
3. **CI et publication** : job `manual` et job `deploy` dans `.github/workflows/ci.yml` (commentés comme le reste du fichier). Vérifier : le job `manual` passe sur la branche ; le déploiement ne se lance pas hors de `dev`. Le premier déploiement réel se fait à la fusion dans `dev` (discussion B) : vérifier alors l'adresse publique et la redirection racine. Avant la fusion, l'utilisateur a fait les deux réglages GitHub (à rappeler dans le « Bilan »).
4. **Squelette** : navigation Diátaxis complète dans `mkdocs.yml` ; accueil anglais (ce qu'est le moteur : bibliothèque Java 11 pour jeux 2D d'abord, 3D secondaire ; philosophie en quelques lignes, tirée de `decisions.md` : classes de base simples + implémentations fournies + injection, usage courant facile, réimplémentation possible ; où aller selon ce qu'on cherche) et sa traduction ; une page d'index par section (`getting-started/`, `concepts/`, `guides/`, `extending/`, `recipes/`, `reference/`) qui dit ce que la section contiendra, en anglais et en français ; `reference/index.md` annonce l'API (objectif « Javadoc ») et les pages générées (objectif « Contre la péremption ») ; `getting-started/index.md` annonce le démarrage rapide (son objectif). Retirer les pages provisoires de l'étape 1. Vérifier : `build` strict, `serve` : navigation, recherche dans chaque langue, bascule clair/sombre, sélecteur de langue.
5. **Docs** : `docs/manuel.md` (règles d'écriture), puis les documents ci-dessous ; section « Bilan » de ce plan.

## Démo
Aucune scène : ce point ne touche pas au moteur.

## Documents à mettre à jour à la fin
- `docs/manuel.md` : nouveau (règles d'écriture, ci-dessus).
- `docs/architecture.md` : section « Manuel » au présent (sources `manual/`, prétraitement et ses transformations, construction par langue, repli, site construit, publication depuis `dev`, une version `dev`).
- `docs/debug-tools.md` : `tools/manual.py` (commandes, venv, `lock`) et les tests Python.
- `docs/decisions.md` : générateur figé sans plugin ni hook, logique du projet en prétraitement Python, une construction par langue (pourquoi : fin de vie de Material, MkDocs 2.0 sans plugins, Zensical sans i18n au 2026-12-01).
- `licence.md` : MkDocs, Material, uv et leurs dépendances (outils de build, rien dans le jar ; licences relevées depuis le fichier verrouillé) ; licence du texte du manuel et de ses exemples à décider (« Distribution et versions »).
- `docs/later.md`, « Distribution et versions » : outil des versions du manuel (mike ou celui de Zensical), déploiement depuis `master` à la première version publiée, licence du texte du manuel ; ailleurs (outillage) : passage à Zensical quand il a l'i18n (une construction par langue reste possible), avant la fin des correctifs de Material.
- `docs/current.md` : supprimer « Outillage et squelette » ; dans « Contre la péremption », les liens `[[api:…]]` sont résolus par le prétraitement (plus de « hook MkDocs ») ; l'empreinte de traduction s'ajoute au repli existant.
- `docs/bonnes-pratiques.md` : rien dans cet objectif (règles vérifiables avec « Contre la péremption »), sauf si la revue le demande.
- `CLAUDE.md` : `manual/` dans la description du dépôt ; `docs/manuel.md` dans la liste de la documentation ; commandes `python tools/manual.py build` et `python -m unittest discover -s tools/tests` dans « Build et vérification » (à lancer quand `manual/` ou `tools/manual.py` changent).
- Supprimer ce plan (fait par `/pr-ml`).

## Hors périmètre
- Javadoc sous `api/`, liens `[[api:…]]`, exemples compilés, pages générées, empreintes de traduction, page Getting started : objectifs suivants de `current.md`.
- Pages des systèmes existants : après « État par moteur » (`later.md`).
- Versions multiples, déploiement depuis `master`, licence du texte : « Distribution et versions » (`later.md`).
- Logo, couleurs du site : point « Thème » (`later.md`).
- Passage à Zensical : noté dans `later.md` à la fin de cet objectif.

## Questions restantes
Aucune.

## Modèles recommandés
- Discussion A, étapes 1 à 3 (script, venv multiplateforme, verrou universel, gabarit, CI et déploiement Pages) : Claude Opus 5.5, effort `high` — plusieurs pièges (chemins Windows/Linux, `--require-hashes`, permissions et environnement de Pages) et une structure que les trois objectifs suivants étendront.
- Discussion A, étapes 4 et 5 (pages du squelette, docs) : Claude Opus 5.5, effort `medium` — rédaction anglaise et française soignée, sans conception.
- Discussion B (`/pr-ml`) : Claude Opus 5.5, effort `high` — relire script, CI et pages au regard de ce plan, et vérifier le premier déploiement.

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/manuel-outillage.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/manual-tooling`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Construire, tester (`python -m unittest discover -s tools/tests`) et vérifier le rendu (`python tools/manual.py serve`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (site local : navigation, sélecteur de langue sur la même page, bandeau d'une page non traduite, recherche dans chaque langue, bascule clair/sombre ; réglages GitHub faits : Pages en « GitHub Actions », branche `dev` autorisée dans l'environnement `github-pages`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/manual-tooling`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Vérifications manuelles : celles du « Bilan », puis, après la fusion, le job `deploy` de `dev` réussi et le site en ligne à `https://mightycode.github.io/Java-MightyLibrary/` (redirection vers `dev/en/`, sélecteur vers `dev/fr/`).

## Bilan
### Fait
- Étape 1 (`72fcb72b`) : `tools/manual.py` (`build`, `serve`, `lock`, `clean`, `--no-venv` avant ou après la commande), `tools/manual-requirements.in`/`.txt` (verrou universel `uv`, sha256), `manual/mkdocs.yml`, surcharge `manual/overrides/partials/alternate.html`, `.gitignore` (`.venv-manual/`).
- Étape 2 (`c698c4b6`) : `tools/tests/test_manual.py`, 19 tests `unittest` sans MkDocs.
- Étape 3 (`46d45170`) : jobs `manual` et `deploy` de `ci.yml`.
- Étape 4 (`fd483fac`) : accueil et six index de section, en anglais et en français ; pages provisoires retirées.
- Étape 5 (`bfaf824e`) : `docs/manuel.md`, `architecture.md` (« Manuel »), `debug-tools.md` (« Manuel »), `decisions.md`, `licence.md`, `later.md`, `current.md`, `CLAUDE.md`.

### Écarts au plan
- **Material for MkDocs 9.8.2 au lieu de la dernière 9.7.x** : la 9.8 (2026-10-24) est la suite de la ligne de maintenance (« primarily a security release », Python 3.11 au moins, aucun changement du sélecteur de langue, de la recherche ni des gabarits) ; 9.8.2 corrige une faille (dans le plugin `privacy`, non utilisé). Fin de vie annoncée : 5 mai 2027.
- **Le prétraitement est arrivé dès l'étape 1** (repli et `TRANSFORMS` compris) : `build` en a besoin pour construire le français ; l'étape 2 n'a ajouté que les tests (et une retouche des lignes vides du bandeau).
- **Configuration par langue en JSON qui hérite du fichier commun par `INHERIT`** (option de configuration de MkDocs, pas un plugin) : pas d'analyseur YAML hors de la bibliothèque standard, et les tests lisent le fichier généré par `json`. Les chemins relatifs (dont `theme.custom_dir`) sont tous dans le fichier généré : MkDocs les résout depuis lui.
- **Extension `tables` ajoutée** (tableau « Where to go » de l'accueil).
- **Navigation** : une liste de pages (un onglet par index de section, titre tiré de la page), pas de sections à libellé : un libellé de `nav` serait commun aux langues. Traduction des libellés quand une section aura des sous-pages : `later.md`, « Manuel : générateur ». L'accueil s'appelle Home/Accueil dans la navigation par `title:` de son en-tête YAML.
- **Bandeau sous le premier titre** (pas au-dessus) : le titre reste le premier élément de la page ; admonition `note` sans titre.
- **Test en plus** : aucune page n'existe en français seulement (`RealManualTest`), en plus de l'accueil de chaque langue.
- **Actions** : `actions/setup-python@v7`, `actions/upload-pages-artifact@v5`, `actions/deploy-pages@v5` (dernières versions majeures) ; `actions/checkout@v5` comme le job `test`. Le job `deploy` a `concurrency: pages` (un déploiement à la fois).
- **Polices du système** (`theme.font: false`, décision de l'utilisateur pendant la discussion A) : Material chargeait Roboto depuis Google Fonts (adresse IP des visiteurs envoyée à Google) ; le site construit ne cite plus aucun domaine externe (vérifié par `grep` sur `target/manual/site/`).
- Bandeaux d'avertissement de Material (fin de vie, MkDocs 2.0) coupés à la construction (`NO_MKDOCS_2_WARNING=1`) : connus, notés dans `decisions.md`.

### Vérifié
- `build` : réussit, `target/manual/site/index.html` redirige vers `dev/en/`, `dev/en/` et `dev/fr/` existent ; un lien vers une page absente et une ancre absente font échouer (code 1, deux avertissements en mode strict).
- `--no-venv` : construction avec le Python du venv lancé directement, option avant et après la commande.
- `serve` (panneau navigateur) : la racine redirige vers `dev/en/` ; le sélecteur passe de `dev/en/details/` à `dev/fr/details/` (page de test de l'étape 1, anglaise seulement, affichée en français avec son bandeau et l'interface en français) ; reconstruction après modification d'un fichier de `manual/` ; squelette : onglets traduits (Accueil, Premiers pas, Concepts, Guides, Extension, Recettes, Référence), liens du sélecteur relatifs vers la même page, recherche en français (« moteur ») et en anglais (« injection »), bascule clair/sombre (palette du système au départ).
- Tests : `python -m unittest discover -s tools/tests` (19 OK).
- CI de la branche : job `manual` réussi, job `deploy` sauté (hors de `dev`).

### À vérifier par l'utilisateur
- **Réglages GitHub, avant la fusion** : Settings → Pages → Source « GitHub Actions » ; Settings → Environments → `github-pages` → Deployment branches and tags : ajouter `dev`.
- Site local (`python tools/manual.py serve`, puis `http://localhost:8000/`) : navigation par onglets (fenêtre assez large), sélecteur de langue sur la même page, recherche dans chaque langue, bascule clair/sombre. Bandeau d'une page non traduite : supprimer localement une page française (par exemple `manual/fr/recipes/index.md`), la page « Recipes » du site français montre la page anglaise avec le bandeau, puis la restaurer (`git checkout manual/fr`).
- Après la fusion (discussion B) : job `deploy` de `dev` réussi, `https://mightycode.github.io/Java-MightyLibrary/` redirige vers `dev/en/`, sélecteur vers `dev/fr/`.
