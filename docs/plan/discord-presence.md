# Discord : présence enrichie

**Statut : validé.**

Décisions prises :
- Client **IPC local en Java pur** (tube nommé, socket Unix, trames JSON), sans dépendance ni natif ; ni Social SDK ni bibliothèque tierce.
- **Jar multi-release** : transport par socket Unix compilé en Java 16 (`META-INF/versions/16`) ; sur un JDK 11, Windows seul, repli muet ailleurs.
- **Package `EXPERIMENTAL` de la bibliothèque**, activé par un plugin ajouté par le jeu (`EngineConfig.addPlugin(new DiscordPlugin(…))`) ; rien ne tourne sans lui.
- **API propre à Discord** (pas de contrat de présence commun avec Steam).
- **Discord absent** : une ligne INFO, nouvel essai avec backoff, jamais de WARNING ; jamais de connexion sous le kit de test ; `-Dmightylib.discord=off` ; `setEnabled(false)` pour l'option du joueur.
- **Présence seule** : rejoindre, regarder et invitations plus tard.
- **Application de démo** créée par l'utilisateur sur le Developer Portal (identifiant public dans la démo, images téléversées) ; sans identifiant, la scène montre son état sans se connecter.
- **Point à part**, sur sa propre branche, indépendant du point Lua de `current.md` (aucun fichier commun) ; `current.md` inchangé.

## Pour démarrer
- Lire : `docs/architecture.md`, sections « Plugins et registre », « Services », « Threads », « Commandes », « API publique » ; `docs/debug-tools.md`, « Commandes » ; `docs/manuel.md` (pages et exemples) ; `docs/later.md`, « Intégrations plateformes » et « Distribution et versions ».
- Lire le code : `services/ServiceSet.java`, `services/EngineServices.java`, `registry/ServicesSection` (déclaration, repli), `utils/internal/EngineThreads.java` (thread dédié lié au moteur), `main/EngineProcess.java` (réservations par moteur, `claim…`/`releaseResources`), `main/Engine.java` (`underTest`, `setUnderTest`), `network/MessageFrames.java` (lecture de trames entières, bornes de longueur : même esprit), la commande `services` comme modèle de commande `DEV`.
- Branche : `feature/discord-presence` depuis `dev`.
- Compiler et tester avec les commandes de `CLAUDE.md` ; `package` à l'étape du jar multi-release (poms) ; vérifier en jeu avec `tools/scenario.py` en prévenant l'utilisateur (une fenêtre s'ouvre ; Discord doit tourner chez lui pour voir la présence).
- Protocole à revérifier contre la documentation de Discord au moment de l'implémentation (RPC, `SET_ACTIVITY`, limites des champs, débit) ; ne recopier le code d'aucune bibliothèque (licences), seulement le protocole.

## Contexte : ce qui existe
- Rien de Discord dans le code. `docs/later.md`, « Intégrations plateformes » : une ligne « Discord : présence enrichie (SDK Discord, bindings Java à évaluer) », à côté de Steam. Historia ne le demande pas (ni GDD ni `manques-moteur.md`).
- **Discord aujourd'hui** : le Game SDK est « Legacy » (plus maintenu) ; Discord pousse le **Social SDK** (binaire C++20 fermé, comptes liés par OAuth2, salons, voix) : trop lourd pour une présence, JNI à écrire et livrer par plateforme. Les intégrations légères (addons Godot en GDScript pur, `jagrosh/DiscordIPC` en Java) parlent directement au client Discord par **IPC local** :
  - Windows : tube nommé `\\.\pipe\discord-ipc-N` (N = 0 à 9), ouvrable en Java 11 (`RandomAccessFile` ou `FileChannel`).
  - Linux, macOS : socket Unix `discord-ipc-N` dans le premier dossier existant parmi `$XDG_RUNTIME_DIR`, `$TMPDIR`, `$TMP`, `$TEMP`, `/tmp`, et leurs sous-dossiers Flatpak (`app/com.discordapp.Discord/`) et Snap (`snap.discord/`). Java 11 n'a pas de socket Unix (`UnixDomainSocketAddress`, `SocketChannel.open(StandardProtocolFamily.UNIX)` : Java 16).
  - Trame : opcode (int32 petit-boutiste), longueur (int32 petit-boutiste), JSON UTF-8. Opcodes : 0 `HANDSHAKE`, 1 `FRAME`, 2 `CLOSE`, 3 `PING`, 4 `PONG`.
  - Poignée de main `{"v":1,"client_id":"<id>"}` → `FRAME` `{"cmd":"DISPATCH","evt":"READY","data":{…,"user":{…}}}`.
  - `{"cmd":"SET_ACTIVITY","args":{"pid":<pid>,"activity":{…} | null},"nonce":"<unique>"}` → réponse de même `nonce`, `"evt":"ERROR"` si refusée (message dans `data`).
  - Activité : `type` (0 joue, 2 écoute, 3 regarde, 5 participe), `details`, `state` (2 à 128 caractères), `timestamps` (`start`/`end`, millisecondes depuis l'époque), `assets` (`large_image`, `large_text`, `small_image`, `small_text` ; clé d'une image du portail ou URL), `party` (`id`, `size: [courant, max]`), `buttons` (2 au plus, `label` ≤ 32, `url` ≤ 512), `instance`.
  - Débit : environ 5 mises à jour par 20 s (Game SDK ; à vérifier) : fusionner les changements, n'envoyer que la dernière.
- **À réutiliser** : services avec repli et ordre (`registry.services()`, `ServiceSet`), plugin et son espace (`IPlugin`, un espace par plugin, `mightylib` réservé ; espace : `[a-z0-9_.-]`), thread dédié lié au moteur (`EngineThreads.daemon`, nommé `MightyLibrary-…`), réservations du processus (`EngineProcess` : port de debug, entrée standard… une par moteur à la fois, libérées à son arrêt ; atteintes depuis un autre package par la classe d'accès de `main`), moteur du kit (`underTest` : son muet, ni entrée standard ni serveur de debug), `org.json`, commandes déclarées (`syntax`), `Logger` (catégorie à ajouter).
- **Tests voisins** : `TcpExchangeTest`/`MessageFramesTest` (trames), `ServiceSetTest`, `EngineProcessResourcesTest` (réservations), `HeadlessEngineTest`, `ModuleDescriptorTest`, `ApiStatusTest`, `PublicJavadocTest`, `ExtensionFieldsTest`.

## Décisions
1. **Package** `io.github.mightycode.mightylib.integrations.discord` (`EXPERIMENTAL`, exporté, ligne dans la liste des packages expérimentaux de `module-info.java`) ; transports, codec et client dans `integrations.discord.internal` (`INTERNAL`). `integrations` accueillera Steam plus tard (son propre sous-package).
2. **Activation** : `DiscordPlugin` (`final`, `IPlugin`, espace `mightylib_discord`) construit avec l'identifiant de l'application (chaîne de chiffres, public) et des réglages facultatifs (activité de départ, intervalle minimal). Il enregistre le service `mightylib_discord:presence` (repli : service inerte, état `UNAVAILABLE`), sa commande et sa catégorie du journal.
3. **Contrat** `IDiscordService extends IEngineService` : `setActivity(DiscordActivity)`, `clearActivity()`, `activity()` (la dernière voulue, `null` permis), `setEnabled(boolean)`/`isEnabled()`, `state()` (`EDiscordState` : `DISABLED`, `CONNECTING`, `CONNECTED`, `UNAVAILABLE`). Clé `DiscordServices.PRESENCE` ; commodité `DiscordPlugin.service(engine)` qui rend `null` sans plugin (ou une méthode du même genre, nom à choisir à l'implémentation). Tout appel depuis n'importe quel thread, jamais bloquant : la valeur est posée, le thread du client l'envoie.
4. **Valeur** `DiscordActivity` : `final`, immuable, construite par un `DiscordActivity.Builder` (`type`, `details`, `state`, `startedAt(Instant)`/`startNow()`, `endsAt(Instant)`, `largeImage(clé, texte)`, `smallImage(clé, texte)`, `party(id, courant, max)`, `button(libellé, url)` ×2, `instance`). `build()` vérifie les limites de Discord (longueurs, 2 boutons, `courant ≤ max`) et lève `IllegalArgumentException` (mauvais usage de l'API) ; `toJson()` n'écrit que les champs posés. Temps en heure murale (`Instant`), pas `GameTime` : Discord affiche le temps écoulé réel.
5. **Thread du client** : un thread dédié par moteur (`EngineThreads.daemon`, `MightyLibrary-Discord`), seul à toucher la connexion. Boucle : connexion (chemins candidats dans l'ordre) → poignée de main → envoi de la dernière activité voulue si elle a changé et que l'intervalle minimal (défaut 4 s, réglable) est passé → lecture des trames disponibles (`PING` → `PONG`, réponses par `nonce`, `CLOSE`) → attente jusqu'à la prochaine échéance ou un réveil par `setActivity`. Lecture sans blocage indéfini (tube Windows : octets disponibles ; socket : canal non bloquant ou délai), pour que l'arrêt ne reste jamais pendu.
6. **Absence et pertes** : Discord absent ou fermé → état `UNAVAILABLE`, une ligne INFO à la première absence et au retour (jamais à chaque essai), nouvel essai avec backoff (2 s, doublé, plafond 60 s). Connexion perdue → même chemin ; l'activité voulue est renvoyée à la reconnexion. Réponse `ERROR` de Discord à un `SET_ACTIVITY` → un WARNING par message différent (donnée refusée), l'activité suivante est envoyée normalement. Trame illisible ou longueur hors bornes → connexion fermée, WARNING, nouvel essai.
7. **Arrêt** (phase `unload` ou `terminate` du service, à choisir par l'ordre des services) : activité effacée (`activity: null`) puis `CLOSE`, avec une échéance courte (≈ 500 ms) ; au-delà, la connexion est fermée quand même ; le thread est arrêté et attendu brièvement. `setEnabled(false)` efface l'activité et ferme la connexion ; `true` la rouvre.
8. **Kit et options** : moteur `underTest` → service en `DISABLED`, aucune connexion, aucun thread (comme le son muet) ; un test du moteur peut donner un faux transport (accès interne). `-Dmightylib.discord=off` → pareil hors du kit. Un seul moteur du processus a la présence (Discord la range par `pid`) : réservation dans `EngineProcess` (`claimDiscord`), le second moteur → `DISABLED` avec une ligne INFO.
9. **Vie privée** : la réponse `READY` donne le compte Discord du joueur ; son nom n'est jamais écrit dans le journal (le fichier du journal peut partir dans un rapport de plantage) ; seule la commande `discord` le montre, dans ses `data`, en `DEV`. L'activité n'envoie que ce que le jeu pose.
10. **Jar multi-release** : `mightylib/src/main/java16/…/internal/UnixSocketTransport.java` compilée par une seconde exécution de `maven-compiler-plugin` (`release` 16, sortie `target/classes/META-INF/versions/16`), version de base Java 11 dans `src/main/java` qui se dit indisponible ; `Multi-Release: true` dans le manifeste du jar de la bibliothèque. `module-info.java` reste à la racine (une seule version). Le choix du transport ne lit aucune version : la JVM choisit la classe.
11. **Commande** `discord` (identifiant `mightylib_discord:discord`, `DEV`) : sans argument, l'état (état, identifiant de l'application, chemin connecté, activité voulue et dernière envoyée en JSON, prochaine échéance, nombre d'envois et d'erreurs, transport Unix disponible ou non ; le compte dans les `data`) ; `discord set --details <texte> --state <texte> [--large <clé>]` et `discord clear` pour essayer ; `discord enable|disable`.

## Étapes
Chaque étape = un commit ; 2 et 3 peuvent être fusionnées seules (rien de visible), les suivantes dépendent des précédentes.

1. **Plan** : ce fichier tel quel.
2. **Valeurs et trames, sans transport.** `integrations/discord/package-info.java` (+ `module-info.java` : `exports`, liste des expérimentaux), `integrations/discord/internal/package-info.java`, `DiscordActivity` (+ `Builder`, `EActivityType` ou entier documenté), codec des trames (`DiscordFrames` : écriture, lecture d'une trame entière depuis des octets arrivés en morceaux, longueur bornée, opcodes). Tests : `DiscordActivityTest` (JSON exact, champs absents omis, limites refusées avec un message qui nomme le champ, immuabilité, temps en millisecondes), `DiscordFramesTest` (petit-boutiste, morceaux, longueur hors bornes, opcode inconnu). `ApiStatusTest`, `ModuleDescriptorTest`, `PublicJavadocTest` verts.
3. **Client et machine à états, sur un transport injecté.** `IDiscordTransport` interne (ouvrir un chemin, écrire une trame, lire les octets disponibles avec délai, fermer), `DiscordClient` (boucle de la décision 5 pilotée par une horloge injectable, découpée en un pas testable `step(maintenant)` + la boucle du thread autour), `nonce` unique, backoff, fusion des activités. Tests `DiscordClientTest` sur un faux Discord en mémoire (horloge manuelle) : poignée de main puis `READY`, activité envoyée seulement après `READY`, dix `setActivity` en 1 s = un envoi de la dernière, intervalle respecté, `PING` → `PONG`, `ERROR` → un WARNING par message, Discord absent → une INFO puis backoff 2/4/8… plafonné, perte puis reconnexion qui renvoie l'activité, `setEnabled(false)` → effacement puis fermeture, arrêt → effacement et `CLOSE` dans l'échéance, faux Discord muet → arrêt quand même dans l'échéance.
4. **Transports réels et jar multi-release.** `NamedPipeTransport` (Windows, Java 11), `UnixSocketTransport` (base Java 11 indisponible ; version Java 16 dans `src/main/java16`), `DiscordPaths` (chemins candidats selon l'OS et un environnement injecté : Windows 0–9, dossiers Unix, Flatpak, Snap). Poms : seconde exécution du compilateur dans `mightylib/pom.xml` (pas dans `base-parent` : les jeux n'en ont pas besoin), manifeste `Multi-Release`, vérifier que `-Xlint`, Error Prone, SpotBugs et JaCoCo acceptent le dossier `versions/16` (exclusion déclarée sinon), et `.idea` si IntelliJ doit voir `src/main/java16`. Tests : `DiscordPathsTest` (ordre et chemins par OS et environnement, variables absentes) ; socket Unix réelle : voir « Questions restantes ». `mvn -o -q package` vert (démo testée contre le jar).
5. **Service, plugin, moteur, commande.** `IDiscordService`, `EDiscordState`, `DiscordServices`, `DiscordPlugin`, service réel (thread du client via `EngineThreads.daemon`, réservation `EngineProcess.claimDiscord` par la classe d'accès de `main`, `underTest` et `-Dmightylib.discord=off` → `DISABLED`), service inerte de repli, catégorie `Logger.CATEGORY_…` ou celle du plugin, commande `discord` (décision 11). Tests : `DiscordServiceTest` (moteur sans GL : sous le kit aucun thread ni connexion, propriété `off`, second moteur `DISABLED` + INFO, réservation libérée à l'arrêt, faux transport injecté : `setActivity` depuis un autre thread envoyé par le client, arrêt du moteur = effacement), `DiscordGenComTest` (état, `set`, `clear`, `enable`/`disable`, refus des textes trop longs avec l'usage), ajout à `EngineProcessResourcesTest`. `services` liste le service.
6. **Démo.** Identifiant de l'application de démo (donné par l'utilisateur, voir « Questions restantes ») passé à `new DiscordPlugin(…)` dans le `Main`/`DemoPlugin` de la démo ; scène `DiscordPresence2D` inscrite dans `DemoScenes` (description) : état du service à l'écran (caméra d'écran), touches 1 à 3 = trois activités (menu, niveau avec temps écoulé et groupe 1/4, boss avec petite image), +/- = taille du groupe, C = effacer, E = activer/désactiver ; `DemoCamera.free(this)`. Passe le test de fumée (Discord coupé sous le kit). Vérification en jeu chez l'utilisateur avec Discord lancé : `python tools/scenario.py "scene DiscordPresence2D" wait-loaded "input key 2" "?discord"` puis regarder son profil Discord ; sans Discord : `state` = `UNAVAILABLE`, une seule INFO.
7. **Manuel.** Page `manual/en/…/discord.md` et sa traduction française (`docs/manuel.md` : gabarit, liens `[[api:…]]`) : créer l'application sur le portail, ajouter le plugin, poser l'activité par scène, option du joueur (`setEnabled`), limites (débit, Java 16 hors Windows, un moteur par processus). Exemple dans `manual/examples` (plugin + activité posée au `launch`) et son test (`DiscordPresenceExampleTest` : scène lancée sous le kit sans ERROR, service `DISABLED`, activité voulue lue par `activity()`). `python tools/manual.py build` et `python -m unittest discover -s tools/tests`.
8. **Docs** (liste ci-dessous) et « Bilan ».

## Démo
`DiscordPresence2D` (étape 6), nouvelle scène, aucune scène existante modifiée.

## Documents à mettre à jour à la fin
- `architecture.md` : section « Intégrations : Discord » (plugin, service, thread, transports, multi-release, kit, réservation du processus, vie privée), au présent ; « Structure » si le jar multi-release y est décrit.
- `debug-tools.md` : commande `discord`, propriété `-Dmightylib.discord=off`.
- `decisions.md` : IPC en Java pur plutôt que Social SDK ou bibliothèque tierce (pourquoi), jar multi-release plutôt que relever Java, API propre à Discord.
- `later.md`, « Intégrations plateformes » : ligne Discord réduite à son reste (rejoindre, regarder, invitations avec le réseau ; Social SDK si un jeu veut comptes liés, salons ou voix ; console et mobile hors IPC) ; « Distribution et versions » : garder le manifeste `Multi-Release` dans le jar publié et l'image `jlink` (JDK ≥ 16 pour Linux et macOS).
- `licence.md` : aucune dépendance ; conditions du portail développeur de Discord pour l'application d'un jeu, nom et logo de Discord.
- `CLAUDE.md` : tests couverts (`DiscordActivityTest`, `DiscordFramesTest`, `DiscordClientTest`, `DiscordPathsTest`, `DiscordServiceTest`, `DiscordGenComTest`, test de l'exemple du manuel) ; mention du dossier `src/main/java16` si une règle de build en découle.
- `current.md` : inchangé.
- Supprimer ce plan (fait par `/pr-ml`).

## Hors périmètre
- Rejoindre, regarder, invitations, événements de Discord (`SUBSCRIBE`) : `later.md`, « Intégrations plateformes », avec le réseau.
- Social SDK (comptes liés, salons, voix, console, mobile) : `later.md`, même section.
- Steam et un éventuel contrat de présence commun : `later.md`, même section.
- Option du joueur dans un menu d'options : le jeu appelle `setEnabled` ; l'écran d'options générique reste à « Options et menus » de `later.md`.

## Questions restantes
- **Tester la socket Unix réelle** : la classe Java 16 n'est pas vue des tests sur `target/classes` (le multi-release ne vaut que pour un jar). Choisir au début de l'étape 4 entre un dossier de tests `src/test/java16` compilé en 16 qui ouvre un faux serveur par `ServerSocketChannel` Unix (lancé seulement sur JDK ≥ 16 et hors Windows, donc par la CI Linux), et un test qui charge le jar en phase `package`. Le tube nommé Windows ne se teste qu'à la main (Java ne crée pas de serveur de tube).
- Identifiant de l'application de démo et clés de ses images : à demander à l'utilisateur au début de l'étape 6.

## Modèles recommandés
- Discussion A, étapes 2 à 5 (API publique, machine à états du client, threads et arrêt, poms multi-release) : **Opus 5.5, effort high**.
- Discussion A, étapes 6 à 8 (démo, manuel, docs) : **Sonnet 5.5, effort medium**.
- Discussion B (`/pr-ml`) : **Opus 5.5, effort high** (diff étendu sur l'API, les threads et les poms).

## Déroulé
### Discussion A — implémentation (« Implémente le fichier docs/plan/discord-presence.md »)
- La commande donne le modèle et l'effort recommandés pour les premières étapes (« Modèles recommandés »). Si la discussion tourne sur un autre, le dire en une ligne et attendre que l'utilisateur change ou confirme. Le rappeler en une ligne avant chaque groupe d'étapes dont la recommandation change.
- Lire ce plan en entier, puis « Pour démarrer ». Poser les questions restantes et attendre les réponses.
- Ce plan n'est pas commité : il n'existe que dans le dossier du dépôt principal. Dans un worktree, le copier depuis ce dossier.
- Branche de sujet depuis `dev` : `feature/discord-presence`. Premier commit : ce plan tel quel.
- Un commit par étape, dans l'ordre. Compiler, tester et vérifier en jeu (`scenario.py`, prévenir l'utilisateur) à chaque étape.
- Un problème de conception : s'arrêter et demander, ne pas dévier du plan.
- La dernière étape met à jour les documents listés plus haut mais **ne supprime pas ce plan**.
- Ajouter ici une section « Bilan » : fait, écarts au plan et raison, vérifié et comment, à vérifier à la main par l'utilisateur (Discord lancé : `DiscordPresence2D`, touches 1 à 3, +/-, C, E, profil Discord qui suit ; Discord fermé puis relancé pendant la scène : présence revenue seule ; jeu quitté : présence effacée ; sous Linux avec un JDK ≥ 16 si possible).
- Pousser la branche. **Pas de PR** : c'est la discussion B. Donner le nom de la branche.

### Discussion B — relecture, PR, fusion (`/pr-ml feature/discord-presence`)
- Le skill `/pr-ml` décrit tout le processus : relecture du diff par rapport à `dev` au regard de ce plan et de son « Bilan », discussion des erreurs, corrections, docs (dont la suppression de ce plan), PR vers `dev`, fusion, retour sur `dev` à jour. Rien à ajouter ici, sauf la liste des vérifications manuelles du « Bilan ».

## Bilan
### Fait
Les huit étapes, un commit chacune, sur `feature/discord-presence` : plan ; `DiscordActivity` et trames ; `DiscordClient` sur un transport injecté ; tube nommé Windows, socket Unix Java 16 et jar multi-release ; `IDiscordService`, `DiscordPlugin`, service réel et repli inerte, réservation `EngineProcess.claimDiscord`, commande `discord` ; scène `DiscordPresence2D` et application de la démo ; guide du manuel (anglais, français) avec son exemple et son test ; docs (`architecture.md`, `debug-tools.md`, `decisions.md`, `later.md`, `licence.md`, `CLAUDE.md`).

### Écarts au plan et raison
- **Page du manuel** : `manual/*/guides/discord-presence.md` (section Guides, comme les cartes Tiled et les animations) plutôt qu'un `discord.md` ailleurs ; test de l'exemple nommé `DiscordPresenceTest` (règle du module : `<Exemple>Test`), pas `DiscordPresenceExampleTest`.
- **Socket Unix testée** par `mightylib/src/test/java16` (réponse à la question restante) : `UnixSocketTransportTest` charge la classe de `target/classes/META-INF/versions/16` par son propre chargeur, sur une vraie socket Unix (Windows 10+ en a aussi).
- **Arrêt** dans la phase `unload` du service (la décision 7 laissait le choix) : le thread est attendu 1 s au plus (`CLOSE_TIMEOUT` 500 ms + 500 ms).
- **Accès de test** : `DiscordPlugin.withTransport` (package-private) donne un faux transport et ses chemins ; `HeadlessEngineTestAccess` (tests de `main`) démarre un moteur sans GL `underTest` pour `DiscordServiceTest`.
- **SpotBugs** : `AT_STALE_THREAD_WRITE_OF_PRIMITIVE` et `AT_NONATOMIC_64BIT_PRIMITIVE` sur `DiscordClient` exclus avec leur raison (`tools/spotbugs-exclude.xml` : champs lus et écrits par le seul thread du client).
- **Images de la démo** : clés `logo` (grande) et `boss` (petite), choisies faute de réponse ; à téléverser sous ces clés.
- **Horodatages** en millisecondes : la documentation de Discord est ambiguë ; Discord les a acceptés sans erreur au vrai essai.

### Vérifié et comment
- `mvn -o -q test` complet (tous les modules, GL compris) et `mvn -o -q package` (démo contre les jars) : verts. Jar : manifeste `Multi-Release: true`, `META-INF/versions/16/…/UnixSocketTransport.class` ; `java -cp` du jar sur un JDK 21 : socket Unix disponible, et indisponible avec `-Djdk.util.jar.enableMultiRelease=false`.
- Tests de l'API (`ApiStatusTest`, `ModuleDescriptorTest`, `PublicJavadocTest`, `PublicFieldsTest`, `ExtensionFieldsTest`) verts ; `python tools/analyse.py` : aucun avertissement Discord après l'exclusion déclarée.
- `python tools/manual.py build` (Javadoc avec doclint, deux langues, strict) et `python -m unittest discover -s tools/tests` (150 tests) : verts.
- En jeu sous Windows, Discord ouvert : `python tools/scenario.py "scene DiscordPresence2D" wait-loaded "?discord" "input key 2" …` → `connected` par `\\.\pipe\discord-ipc-0`, activité envoyée, 0 erreur ; arrêt sans ERROR ni WARNING.

### À vérifier à la main
- Téléverser les images de l'application de la démo (portail des développeurs, Rich Presence → Art Assets) sous les clés `logo` et `boss`, puis attendre leur mise en cache par Discord.
- Discord lancé : scène `DiscordPresence2D`, touches 1 à 3 (niveau), + et − (groupe), C (effacer), E (activer ou couper) : le profil Discord suit, avec les deux images et le temps écoulé (affiché juste : vérifie l'unité des horodatages).
- Discord fermé puis relancé pendant la scène : présence revenue seule (au plus une minute de backoff).
- Jeu quitté (Échap puis fermer, ou `exit`) : présence effacée sur le profil.
- Sous Linux avec un JDK ≥ 16 si possible (socket `$XDG_RUNTIME_DIR/discord-ipc-0`, Flatpak et Snap) ; macOS non essayé.
- IntelliJ : vérifier qu'il importe `src/main/java16` et `src/test/java16` depuis le pom (sinon marquer ces dossiers comme sources, niveau de langage 16).
