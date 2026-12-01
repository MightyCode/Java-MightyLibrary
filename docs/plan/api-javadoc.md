# Plan — Javadoc de l'API publique sur le site du manuel

**Statut : validé.**

Objectif « Javadoc de l'API publique » de `docs/current.md` (gros point « Manuel et documentation de l'API »).

Décisions prises :
- Javadoc copiée dans `reference/api/` du `docs_dir` de chaque langue (anglais dans les deux), entrée de navigation : liens vérifiés par `mkdocs build --strict`.
- Générée par `tools/manual.py build`, qui lance Maven (chemins de `scenario.py`) ; `--no-api` = page d'attente à la place ; le job `manual` de la CI installe Java.
- Exigée par un test qui lit les sources : Javadoc courte sur chaque type public (imbriqués compris) des packages `STABLE`, et sur le `package-info` de chaque package exporté (`STABLE` et `EXPERIMENTAL`) ; aucune Javadoc publiée ne cite `docs/`.
- doclint `all,-missing`, avertissement = échec.
- Javadoc du kit `mightylib-test` publiée dans `reference/test-api/`, liée à `reference/api/`.
- Membres non évidents : règle dans `bonnes-pratiques.md`, sans test ni rattrapage.
- Style : `--add-stylesheet` léger, lien « Manual » en en-tête.
- Statuts visibles : groupes « Stable » / « Experimental » (liste tirée des `package-info`), Javadoc du module qui explique les statuts.

## Pour démarrer
- Lire : `docs/current.md` ; `docs/architecture.md`, « API publique » et « Manuel » ; `docs/debug-tools.md`, « Manuel » ; `docs/manuel.md` ; `docs/decisions.md` (Javadoc des accroches, MkDocs sans plugin ni hook, modules et packages `internal`) ; `docs/bonnes-pratiques.md`, points 7 et 14.
- Branche de sujet : `feature/api-javadoc` (depuis `dev`).
- Compiler et tester avec les commandes de `CLAUDE.md` ; `python tools/manual.py build` et `python -m unittest discover -s tools/tests` à chaque étape qui touche le manuel ; relecture `python tools/manual.py serve` (prévenir l'utilisateur). Le plugin Javadoc n'est pas dans le dépôt Maven local : un premier appel sans `-o`.

## Contexte : ce qui existe
- **Aucun plugin Javadoc** dans les poms (`base-parent/pom.xml` : `pluginManagement` des versions ; `pom.xml` : options du compilateur, `-Xlint:exports` déjà actif ; Error Prone `MissingSummary`, `EmptyBlockTag`, `InvalidLink` coupés, commentaire « the project writes little Javadoc »).
- **Module** `mightylib/src/main/java/module-info.java` : exporte tout sauf les `internal` (`ModuleDescriptorTest`). Sa Javadoc est écrite pour nous (cite `docs/decisions.md`, et `Engine.consoleLog`/`Window.getGLContext`, qui n'exposent plus de type interne) : à réécrire pour l'utilisateur.
- **Kit** `mightylib-test` : pas de `module-info` (classpath seul), un package `io.github.mightycode.mightylib.test` (`EXPERIMENTAL`, `package-info` documenté).
- **Statuts** : `@API` d'apiguardian dans chaque `package-info` (annotation `@Documented` : affichée par la Javadoc sur la page du package). Au 2026-12-01 : 63 packages exportés, aucun `package-info` avec Javadoc. Types publics des packages `STABLE` : 178 de premier niveau documentés sur 291, 5 imbriqués sur 18 (compte approximatif par lecture des sources).
- **Manuel** : `tools/manual.py` (copie par langue dans `target/manual/build/<langue>/docs/`, `TRANSFORMS`, `mkdocs.yml` par langue qui hérite de `manual/mkdocs.yml`, `build`, `serve`, `--no-venv`) ; tests `tools/tests/test_manual.py` (et `RealManualTest`) ; `manual/en/reference/index.md` et `manual/fr/reference/index.md` annoncent l'API « Coming soon ». MkDocs accepte dans `nav` un fichier non Markdown du `docs_dir` (chemin relatif, sans `/` en tête) et vérifie les liens vers lui.
- **Maven depuis Python** : `tools/scenario.py` (`MVN`, `MAVEN_JDK`, surchargeables par `MIGHTY_MVN`, `MIGHTY_MAVEN_JDK`) ; `coverage.py` et `references.py` font `import scenario` et lancent Maven avec ces chemins : même modèle ici.
- **CI** `.github/workflows/ci.yml` : job `manual` (Python seul : tests, construction, artefact de Pages) puis `deploy` depuis `dev`.
- **Tests qui lisent les sources** (modèle du nouveau test) : `NoDirectStderrTest`, `NoDirectStdoutTest`, `LoggerPrefixTest` (`mightylib/src/test/java/io/github/mightycode/mightylib/`) ; statuts lus comme `ApiStatusTest`.

## Décisions
- **Plugin** `maven-javadoc-plugin` (dernière 3.x, version dans `pluginManagement` de `base-parent`), configuré dans `mightylib` et `mightylib-test` : `javadoc:javadoc`, sortie `target/reports/apidocs` (défaut du plugin 3.x). Rien n'est lié à une phase : `mvn test`/`package` ne génèrent pas de Javadoc ; le jar `-javadoc` pour un dépôt Maven est laissé à « Distribution et versions » (`later.md`).
- **Mode module** pour `mightylib` : la Javadoc ne montre que les packages exportés (`--show-module-contents api`, `--show-packages exported`) ; aucun type `INTERNAL` dans une signature exportée (déjà garanti par `ApiStatusTest` et `-Xlint:exports`).
- **doclint** `-Xdoclint:all,-missing` + `failOnWarnings` sur les deux modules : `{@link}` cassé, HTML invalide, `@param` inconnu = échec. `InvalidLink` d'Error Prone reste coupé (doclint couvre les packages publiés).
- **Liens externes** : Java SE 11 seulement (`detectJavaApiLink`, listes d'éléments fournies par le plugin : rien à télécharger) ; JOML, org.json, JBox2D non liés (noms affichés sans lien). Le kit lie la bibliothèque par `-linkoffline ../api/ <apidocs de mightylib>` (liens relatifs, valables en local et sur Pages).
- **Place dans le site** : `manual.py` copie `mightylib/target/reports/apidocs` dans `<docs de la langue>/reference/api/` et celle du kit dans `reference/test-api/`, pour chaque langue ; entrées de `nav` (sous `reference/`) : `reference/api/index.html` (« API ») et `reference/test-api/index.html` (« Test kit API »). Javadoc en anglais seulement, aussi sur le site français (l'entrée le dit : `reference/index.md` traduit).
- **Génération par `manual.py`** : `build` lance Maven (`compile javadoc:javadoc` sur `-pl mightylib,mightylib-test -am`, le kit résolvant la bibliothèque depuis le réacteur), `-o` sauf si la variable `CI` est définie ; `--no-api` écrit à la place une page `index.html` d'attente (« API not built: run without --no-api ») pour que `--strict` passe ; `serve` génère la Javadoc une fois au démarrage (pas à chaque changement de `.java`). Échec de Maven = échec de la construction, avec la fin de sa sortie.
- **Statuts** : groupes `-group "Stable" …` et `-group "Experimental" …` dont la liste des packages est calculée par `manual.py` depuis les `package-info` (statut lu comme le fait `tools/`, jamais recopié dans un pom), passée à Maven par une propriété (`additionalOptions`) ; `mvn javadoc:javadoc` lancé seul marche sans groupes. Javadoc du module : ce qu'est le moteur en deux phrases, `STABLE` (promis pour la 1.0) et `EXPERIMENTAL` (contrat susceptible de changer), packages `internal` absents, lien vers le manuel.
- **Style** : `addStylesheets` d'une feuille courte du projet (polices du système comme le manuel, couleur d'accent de Material), ajoutée au style du JDK, jamais à sa place ; en-tête (`-header` ou `-top`) avec un lien « Manual » vers la page Reference du manuel, relatif par `{@docRoot}/../` (même en-tête sur chaque page, quelle que soit sa profondeur) ; titre `MightyLibrary <version> API`.
- **Exigence** : `PublicJavadocTest` (sans GL, lit `mightylib/src/main/java`) : chaque type public de premier niveau et chaque type imbriqué public (ou membre d'interface) d'un package `STABLE` a un commentaire `/** … */` juste avant sa déclaration (annotations permises entre les deux) ; chaque `package-info.java` d'un package exporté en a un ; aucun commentaire `/**` des packages exportés ni de `module-info.java` ne contient `docs/` ; message d'échec = liste des fichiers et types fautifs. Kit non couvert (`EXPERIMENTAL`).
- **Contenu d'une Javadoc de type ou de package** : une ou deux phrases en anglais, le rôle (ce que c'est, à quoi ça sert), pour l'utilisateur du jar : aucun type `INTERNAL`, rien de propre à la démo, pas de chemin `docs/`, pas d'historique. Les accroches des classes extensibles gardent leur Javadoc actuelle.
- **Membres** : règle de `bonnes-pratiques.md` (sans test) : documenter un membre public quand sa signature ne dit pas l'unité, le repère, le thread exigé, qui libère, `null` permis ou rendu, ou un effet de bord. Appliquée au code écrit ensuite, sans rattrapage.

## Étapes
1. **Plugin Javadoc et doclint** (fusionnable seule) : `base-parent/pom.xml` (version), `mightylib/pom.xml` et `mightylib-test/pom.xml` (mode module, doclint, `failOnWarnings`, Java SE, `-linkoffline` du kit vers la bibliothèque) ; corriger toutes les erreurs doclint des packages exportés et du kit ; réécrire la Javadoc de `module-info.java` pour l'utilisateur (garder la note des ressources sans `opens` en commentaire `//` si elle sert encore aux développeurs). Vérification : `mvn -q -pl mightylib,mightylib-test -am compile javadoc:javadoc` sans erreur, aucun package `internal` dans `mightylib/target/reports/apidocs`, liens du kit vers la bibliothèque relatifs.
2. **Javadoc dans le site** : `tools/manual.py` (génération par Maven via `scenario`, copie dans chaque langue, `--no-api` et sa page d'attente, `serve`), `manual/mkdocs.yml` (entrées de `nav`), `manual/en/reference/index.md` et `manual/fr/reference/index.md` (l'API est là, en anglais ; pages générées toujours à venir), `.github/workflows/ci.yml` (job `manual` : `actions/setup-java` 21 avec cache Maven, avant la construction). Tests `tools/tests/test_manual.py` : copie dans les deux langues, page d'attente avec `--no-api`, commande Maven construite (`-o` selon `CI`), sans lancer Maven. Vérification : `python tools/manual.py build` puis relecture (`serve`, prévenir l'utilisateur) : l'onglet Reference mène à l'API et à celle du kit dans les deux langues, liens « Manual » de retour.
3. **Statuts et style** : calcul des groupes dans `manual.py` (lecture des `package-info`, test Python sur un dossier d'essai), propriété passée à Maven ; feuille de style (`mightylib/src/main/javadoc/` ou `tools/javadoc/`, à choisir selon ce que le plugin attend), en-tête. Vérification : page d'accueil de l'API avec deux groupes, page d'un package `EXPERIMENTAL` qui montre `@API(status = EXPERIMENTAL)`, thème clair lisible. Si `-group` est sans effet en mode module : voir « Questions restantes ».
4. **Javadoc des packages** : `package-info.java` des 63 packages exportés (une ou deux phrases chacun). Vérification : `javadoc:javadoc` sans erreur, table des packages remplie.
5. **Javadoc des types `STABLE` et test** : Javadoc des types publics des packages `STABLE` qui n'en ont pas (≈ 113 de premier niveau, ≈ 13 imbriqués), puis `PublicJavadocTest` (rouge avant, vert après ; vérifier qu'il échoue sur un type privé de Javadoc). Peut être coupé en plusieurs commits par package (le test arrive avec le dernier).
6. **Docs** : voir « Documents à mettre à jour à la fin ».

## Démo
Aucune scène : rien ne change au moteur à l'exécution.

## Documents à mettre à jour à la fin
- `CLAUDE.md` : convention « peu de Javadoc » remplacée (Javadoc courte du rôle sur chaque type public des packages `STABLE` et sur chaque `package-info` exporté, accroches des classes extensibles, membres non évidents ; aucune mention de `docs/`) ; `PublicJavadocTest` dans la liste des tests ; commande du manuel (`--no-api`, Maven lancé par `build`).
- `docs/decisions.md` : la décision « Javadoc courte sur chaque accroche… seule exception à peu de Javadoc » réécrite selon la nouvelle règle, avec son pourquoi (site de l'API).
- `docs/bonnes-pratiques.md` : point sur la Javadoc publique (types, packages, membres non évidents, doclint), avec sa vérification (`PublicJavadocTest`, `python tools/manual.py build`).
- `docs/architecture.md` : « Manuel » (génération de la Javadoc, `reference/api/` et `reference/test-api/`, `--no-api`, groupes, style, CI qui installe Java) ; « API publique » (Javadoc publiée, mode module, doclint).
- `docs/debug-tools.md`, « Manuel » : `--no-api`, premier appel en ligne pour le plugin, `mvn … javadoc:javadoc` seul.
- `docs/manuel.md` : section Reference (API générée, en anglais seulement).
- `pom.xml` : commentaire des options Error Prone (« writes little Javadoc ») mis à jour.
- `docs/current.md` : supprimer la ligne « Javadoc de l'API publique » ; `docs/later.md` : jar `-javadoc` à la distribution, liens vers la Javadoc de JOML et org.json si voulu.
- Supprimer ce plan (discussion B).

## Hors périmètre
- Liens `[[api:Classe#membre]]` depuis le manuel : objectif « Contre la péremption » (`current.md`).
- Javadoc des membres existants (rattrapage) : non prévu, la règle s'applique au code écrit ensuite.
- Jar `-javadoc` publié sur un dépôt Maven : « Distribution et versions » (`later.md`).
- Versions multiples de l'API sur le site (une seule, `dev`, comme le manuel).
- Thème sombre de la Javadoc (le JDK 21 n'en a pas ; possible avec un JDK plus récent).

## Questions restantes
- Si `-group` ne range pas les packages en mode module (une seule page de module) : se contenter de la Javadoc du module qui liste les packages `EXPERIMENTAL` (liste écrite par `manual.py` ? ou vérifiée par un test) — à trancher avec l'utilisateur à l'étape 3.

## Modèles recommandés
- Discussion A, étapes 1 à 3 (poms, doclint, `manual.py`, CI, groupes) : **Opus 5.5, effort `high`** (plomberie de build et d'outillage à faire juste, plusieurs systèmes).
- Étapes 4 et 5 (≈ 190 Javadoc, test) : **Sonnet 5.5, effort `high`** (texte destiné à l'utilisateur, demande de lire chaque classe ; volume mécanique).
- Étape 6 (docs) : **Sonnet 5.5, effort `medium`**.
- Discussion B (`/pr-ml`) : **Opus 5.5, effort `high`** (gros diff, à relire au regard du plan et de la qualité des Javadoc).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/api-javadoc.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/api-javadoc`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier (`python tools/manual.py build`, `serve` en prévenant l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (site local par `python tools/manual.py serve` : onglet Reference → API et Test kit API dans les deux langues, groupes Stable/Experimental, statut affiché sur un package, lien « Manual » de retour, lisibilité du style ; site publié après la fusion sur `dev`). La commiter.
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/api-javadoc`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait (un commit par étape)
1. Plugin Javadoc 3.12.0 (version dans `base-parent`), doclint `all,-missing` + `failOnWarnings` ; bibliothèque en mode module (packages exportés seuls), kit limité à son package, lié à la bibliothèque par `-linkoffline ../api/` ; 8 erreurs doclint corrigées ; Javadoc de `module-info.java` réécrite pour l'utilisateur (note des ressources sans `opens` gardée en `//`).
2. `tools/manual.py` : Maven lancé par `build` (`-o` sauf `CI`), copie dans `reference/api/` et `reference/test-api/` des deux langues, `--no-api` et sa page d'attente, `serve` qui génère une fois ; `reference/index.md` en/fr ; job `manual` de la CI avec Java 21 ; tests Python (nav, copie, page d'attente, commande Maven, pages de `NAV`).
3. Liste des packages `EXPERIMENTAL` dans la Javadoc du module, vérifiée par `ApiStatusTest` ; feuille de style ajoutée à celle du JDK, en-tête « Manual », pied « © MightyCode ».
4. Javadoc des 63 `package-info` exportés.
5. Javadoc des 126 types publics des packages `STABLE` qui n'en avaient pas (113 de premier niveau, 13 imbriqués ; les `//` qui décrivaient déjà le type devenus sa Javadoc) ; `PublicJavadocTest` (rouge avant : les 126 types listés ; tests du scanner sur de petites sources, dont un type public sans Javadoc).
6. Docs : `CLAUDE.md`, `decisions.md`, `bonnes-pratiques.md` (point 16), `architecture.md`, `debug-tools.md`, `manuel.md`, `current.md`, `later.md`, `licence.md`, commentaire Error Prone du `pom.xml`.

### Écarts au plan
- **Pas de groupes Stable / Experimental** : avec un seul module, `index.html` redirige vers la page du module et `-group` est sans effet (essayé, option bien passée). Décidé avec l'utilisateur : liste des packages `EXPERIMENTAL` écrite dans la Javadoc de `module-info.java`, vérifiée par `ApiStatusTest` ; `manual.py` ne calcule aucun groupe, pas de propriété Maven.
- **Navigation écrite par langue** (décidé avec l'utilisateur) : une section exige un titre écrit dans `nav` ; `manual/mkdocs.yml` n'a plus de `nav`, `NAV` de `manual.py` l'écrit dans le `mkdocs.yml` de chaque langue, le titre d'une section tiré de sa page (« Référence » en français). La ligne « Libellés de section traduits » de `later.md` est donc supprimée.
- **Options communes du plugin dans le `pluginManagement` du pom racine** (et non répétées dans les deux modules) ; la feuille de style dans `mightylib/src/main/javadoc/`, lue aussi par le kit (`javadocDirectory`).
- **`--link-modularity-mismatch info`** pour le kit : javadoc avertit qu'un code du classpath lie une Javadoc en module ; les liens sont justes (vérifiés), l'avertissement aurait fait échouer `failOnWarnings`.
- **Fichiers Markdown de la Javadoc** (`legal/jquery.md`, `legal/jqueryUI.md`) copiés en `.md.txt` : sinon MkDocs en fait des pages (hors navigation : échec en `--strict`). Avis gardés et publiés (`licence.md`).
- **Pied de page** « © MightyCode » : celui du plugin disait « All rights reserved », contraire à la GPL v3 du projet.
- **`show` = `protected`** (le plan ne le disait pas) : les accroches des classes extensibles sont publiées.

### Vérifié
- `mvn -o -q -pl mightylib,mightylib-test -am compile javadoc:javadoc` sans erreur ni avertissement ; aucun package `internal` dans `mightylib/target/reports/apidocs` (64 lignes d'`element-list` : le module et 63 packages) ; liens du kit vers la bibliothèque relatifs (`../../…/api/io.github.mightycode.mightylib/…`), un lien suivi sur le serveur local (200).
- `mvn -o -q test` vert (tous modules, GL compris) ; `PublicJavadocTest` rouge avant l'étape 5, vert après ; `ApiStatusTest` rouge sur une liste privée d'un package.
- `python -m unittest discover -s tools/tests` (33 tests) ; `python tools/manual.py build` et `build --no-api` sans erreur.
- Navigateur intégré (`serve`) : page du module en français avec le style (barre indigo, lien « MANUAL »), lien « Manual » qui ramène à `dev/fr/reference/` ; nav : section « Référence » avec « API » et « Test kit API ».

### À vérifier à la main (utilisateur)
- `python tools/manual.py serve`, puis `http://localhost:8000/dev/en/` et `/dev/fr/` : onglet Reference → API et Test kit API dans les deux langues ; page du module (statuts expliqués, liste des packages expérimentaux, descriptions des packages) ; `@API(status=EXPERIMENTAL)` affiché sur la page d'un package expérimental (`network`) ; lien « Manual » de retour depuis une page profonde des deux Javadoc ; lisibilité du style (polices, couleurs, tableaux, recherche).
- Relecture des Javadoc écrites (texte pour l'utilisateur du jar) : `git diff dev -- mightylib/src/main/java`.
- Après la fusion sur `dev` : le job `manual` de la CI (Maven en ligne, Java 21) et le site publié.
