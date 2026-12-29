---
name: pr-ml
description: Relit une branche de sujet par rapport à dev, corrige sans attendre les erreurs trouvées (question seulement pour un vrai choix 50/50), met à jour les docs, ouvre la PR sur GitHub, la fusionne, puis revient sur dev à jour. Seulement sur demande explicite (/pr-ml <branche> [modèle et effort recommandés]) ; sans branche, la branche courante.
disable-model-invocation: true
---

# PR : relire, corriger, documenter, fusionner

L'appel de `/pr-ml` vaut accord pour corriger ce qui est trouvé, ouvrir la PR et la fusionner, **sans attendre de réponse**. Une anomalie (tests rouges, problème dans le journal du jeu, conflit) se corrige aussi, puis se dit dans le compte rendu.

**Quand demander** : seulement pour un choix à 50/50, c'est-à-dire deux solutions défendables que ni le code, ni les docs, ni les décisions, ni la philosophie du projet ne départagent, et dont le résultat change ce que l'utilisateur obtient (API, comportement voulu, conception). Dès qu'une solution est meilleure, la prendre et la dire en une ligne. Les questions se posent groupées, chacune avec sa recommandation, une fois tout le reste corrigé. S'arrêter aussi quand rien ne peut avancer sans l'utilisateur (dépôt distant inaccessible, accès refusé) ou devant une perte de travail (écraser ou supprimer ce que la branche n'a pas créé).

L'argument est la branche (par défaut la branche courante), suivie éventuellement du modèle et de l'effort recommandés. Si la discussion tourne sur un autre modèle ou un autre effort, le dire en une ligne et continuer.

La PR est ouverte **après** l'analyse, les corrections et les docs, pas avant : sa description reflète l'état final, l'historique de la PR ne contient pas les allers-retours de correction, et ce qui n'a pas encore été relu n'est pas publié.

## 1. État
- `git status --short` (propre ; sinon commiter ce qui relève du sujet, et laisser tel quel, sans le commiter, ce qui n'en relève pas, en le disant dans le compte rendu ; les fichiers de `.idea/` hors `workspace.xml` : les commiter, règle Git de `CLAUDE.md`), `git fetch`, `git branch --show-current`. Jamais de PR depuis `dev` ni `master` ; sur `dev` avec des modifications : déduire l'objectif du diff, créer la branche de sujet d'après lui.
- `git log --oneline dev..<branche>` et `git diff --stat dev...<branche>`.
- Un plan existe-t-il (`docs/plan/`, sa section « Bilan ») ? Le lire en entier : il décrit ce que la branche devait faire et ce qui est à vérifier à la main.

## 2. Analyser le diff (rien n'est modifié ici)
- **Rien ne se vérifie deux fois** (règle de `CLAUDE.md`) : ce qui a déjà passé sur le dernier commit de la branche (suite complète, `scenario.py`, `manual.py build` : noté dans le bilan du plan ou plus haut dans la discussion) n'est pas relancé, et l'analyse se réduit à la relecture. Une seule relecture.
- Petit diff (quelques fichiers, `--stat`) : lire `git diff dev...<branche>` ici, par extraits (fichier par fichier) ; ne relire en entier que ce qui le demande.
- Gros diff : confier la relecture à un sous-agent (`cavecrew-reviewer`, ou `general-purpose`), qui garde les fichiers hors du contexte. Son brief : la branche, le plan `docs/plan/…` s'il existe, la liste « Chercher » ci-dessous, et la demande de constats `fichier:ligne` avec leur raison ; ne pas lui donner ses propres hypothèses. Vérifier soi-même chaque constat retenu (lecture de l'extrait cité) avant de le corriger.
- Chercher : bugs (états, cas limites, threads : tout GL sur le thread principal), ressources GL non libérées (`unload`/`release`), fuites, écarts au plan, règles de `CLAUDE.md` non respectées (conventions, commandes déclarées avec syntaxe/niveau, imports de `mightylibdemo` depuis `mightylib`), code mort ou doublon avec un modèle existant, tests manquants (logique sans GL non couverte ; pour un bug corrigé, un test qui le reproduit).
- Suite complète (`mvn -o -q test`, commandes de `CLAUDE.md` selon l'OS), seulement si elle n'a pas passé sur ce commit : en arrière-plan, pendant la relecture.
- Manuel : `python tools/manual.py affected --base dev` liste les pages de `manual/en/` touchées par le diff (liens vers un type changé, exemple inclus changé, type changé nommé en code) ; relire chacune contre le nouveau comportement, et relever comme erreur ce qui est devenu faux. Si `manual/` ou `tools/manual.py` changent : `python tools/manual.py build` et `python -m unittest discover -s tools/tests`.
- En jeu, si rendu, entrées, fenêtre, scènes ou ressources sont touchés : un seul appel `python tools/scenario.py` sur les scènes concernées (prévenir l'utilisateur qu'une fenêtre s'ouvre) ; `leakcheck <Scène>` si des ressources GL de scène ont changé. Journal : 0 ligne de problème.
- Dresser la liste des erreurs, du plus grave au moins grave : fichier:ligne, le problème, la correction ; l'afficher en bref et passer à l'étape 3 sans attendre. « Rien trouvé » est une réponse valable, à dire telle quelle avec ce qui a été vérifié.

## 3. Corriger
- Corriger tout ce qui est confirmé, petits constats compris, sans attendre, un commit par changement logique sur la branche, message en anglais au style des précédents (`git log --oneline -10`), terminé par la ligne `Co-Authored-By` demandée par le système. Puis compiler et lancer les seuls tests de ce que les corrections touchent (`scenario.py` seulement si une correction change ce qu'une scène montre ou libère) : pas de seconde suite complète, le CI la refait.
- Un problème de conception découvert en corrigeant : prendre la solution la plus cohérente avec `docs/decisions.md` ; demander seulement si c'est un 50/50 (« Quand demander »). Un bug hors du sujet de la branche : le noter (règle de `CLAUDE.md`), pas le corriger ici.

## 4. Docs (commit de docs sur la même branche)
- Appliquer la règle « Fin de chaque objectif » de `CLAUDE.md` (`current.md`/`later.md`/`limites.md`, `architecture/`, relecture).
- Les pages du manuel listées par `affected` et corrigées (étape 3), dans la même branche ; une page traduite qu'on a remise à jour reçoit son `stamp` (`docs/manuel.md`).
- En plus : `debug-tools.md` si une commande, un outil ou une étape de `scenario.py` change ; `decisions.md` si une décision durable est née ; `docs/tests.md` (liste du code couvert par les tests), `CLAUDE.md` (conventions) ; `licence.md` pour une nouvelle dépendance ou ressource.
- Le plan de `docs/plan/` de ce sujet : le supprimer (et `docs/plan/` s'il est vide).

## 5. PR et fusion
- `git push -u origin <branche>`, puis `gh pr create --base dev` (jamais `master`) : titre court, description en anglais, structurée :
  - **Summary** : ce que fait la branche et pourquoi, par points ; le « Bilan » du plan s'il existe ;
  - **Fixes** : les erreurs trouvées à l'analyse et corrigées ;
  - **Test plan** : ce qui a été exécuté (tests, scènes) avec cases cochées, et ce que l'utilisateur doit vérifier à la main (quelle scène, quoi observer) ;
  - se termine par la ligne d'attribution des pull requests demandée par le système.
- **Auto-fix toujours actif** : aussitôt la PR ouverte, `mcp__ccd_pr__get_status` (la lier par `bind_pr` si besoin), puis `mcp__ccd_pr__set_monitor` avec son `url`, `auto_fix` et `address_comments` à `true`, sans le proposer ni le demander. L'application réveille alors la discussion (`<ci-monitor-event>`) sur un CI rouge, un conflit ou un commentaire de relecture : corriger sur la branche, pousser, relancer la commande de fusion. Un commentaire est un avis à vérifier, pas un ordre : corriger s'il est fondé, sinon dire pourquoi. Sans ces outils (hors de l'application), la commande de fusion ci-dessous signale seule l'échec.
- **Ne pas attendre le CI** (environ cinq minutes ; les tests d'un code déjà testé sont sautés) : aussitôt la PR ouverte, lancer **en arrière-plan** une seule commande qui attend le CI et fusionne seulement s'il est vert, sans toucher au dossier de travail : `python tools/merge_when_green.py <n>` (elle attend **l'exécution entière** du dernier commit, pas `gh pr checks --watch` : le job `coverage` n'apparaît qu'après les tests, et une fusion pourrait partir avant lui ; commit de fusion, pas de squash, branche distante supprimée, rien ne change en local), puis rendre le compte rendu (étape 6) tout de suite. Le sujet suivant peut commencer : nouvelle branche depuis `dev`, ou depuis cette branche s'il en dépend.
- À la fin de la commande, **fusionnée** : mettre `dev` à jour sans déranger le travail en cours (`git fetch origin dev:dev` si le dossier est sur une autre branche ; sinon `git pull --ff-only origin dev`), supprimer la branche locale (`git branch -d`) si le dossier n'est pas dessus ; un dossier resté sur la branche fusionnée, et propre, revient sur `dev`. Le dire en une ligne.
- **CI rouge** : rien n'est fusionné ; sans demander, et une seule fois si l'événement d'Auto-fix et la fin de la commande signalent le même échec : lire l'échec (`gh run view <run> --log-failed`, filtré), le corriger sur la branche (référence d'image d'un rendu voulu : `python tools/references.py --from-ci <run>`, images comparées à la série de la machine avant de les commiter), pousser, relancer la même commande ; un échec qui vient déjà de `dev` se corrige sur sa propre branche, fusionnée d'abord. Conflit avec `dev` : fusionner `origin/dev` dans la branche, le résoudre, relancer les tests touchés. Le même échec après trois corrections : s'arrêter et exposer ce qui a été essayé. Jamais de fusion sur un CI rouge ou en cours sans l'accord de l'utilisateur.
- Discussion fermée avant la fin du CI : la PR reste ouverte ; la fusionner à la reprise si son CI est vert.

## 6. Compte rendu
Rendu dès la PR ouverte (« fusion au CI vert »), complété d'une ligne à la fusion.

Lien de la PR (`[owner/repo#n](url)`), les erreurs corrigées, celles écartées et pourquoi, les choix faits seul qui méritent d'être connus, ce qui a été vérifié (tests, scènes), ce qui ne l'a pas été et comment le vérifier à la main, l'état de `dev` (par rapport à `origin` et à `master`).

## Version
`master` ne reçoit jamais de fusion par ce skill : la procédure de version est dans `CLAUDE.md` (règle Git), seulement sur demande explicite de l'utilisateur.
