# Intégrations : liens (`integrations/links`, `EXPERIMENTAL`)

- **Contrat** : service `EngineServices.LINKS` (`mightylib:links`, toujours, sans repli), `engine.links().open(adresse)` : ouvre une page hors du jeu, dit si le système a pris l'adresse (pas si la page s'est chargée). Thread principal (`IllegalStateException` ailleurs) ; l'appel dure le temps que met le système à lancer le navigateur. Refus et échec : un WARNING et `false`, jamais une exception.
- **`LinkService`** (`final`, par défaut) : vérifie, puis donne l'adresse telle quelle à un `ILinkOpener` injecté (`open(adresse) throws IOException`). Seule une adresse `http` ou `https` entière et bien écrite passe : le système ouvrirait aussi un programme ou un fichier, et l'adresse peut venir d'un fichier ou d'un mod. Le journal garde l'adresse sans ce qui suit `?` ou `#`.
- **`internal/SystemBrowser`** (l'`ILinkOpener` du moteur) : `SDL_OpenURL`, sans `SDL_Init` (`ShellExecute`, `xdg-open`, `NSWorkspace`) ; SDL absent = échec ordinaire.
- **Ailleurs** (overlay d'une boutique) : `registry.services().replace(EngineServices.LINKS, engine -> new LinkService(engine, ouvreur))`, qui garde les vérifications.
- **Rejeu** : rien n'est ouvert, la réponse est `true`. **Kit** : `underTest` impose un `LinkService` qui n'ouvre rien, même si le jeu a remplacé le service.
- **Démo** : `Services2D`, zone `services` (O).
