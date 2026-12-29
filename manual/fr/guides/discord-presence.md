---
translation_of: b0a9f988699e
---

# Montrer le jeu sur Discord

Discord montre ce que fait un joueur sur son profil : le nom du jeu, une ou deux lignes de détails, le temps écoulé,
des images, la taille d'un groupe. Ajoutez le plugin Discord avec l'identifiant de votre application Discord, puis
posez une *activité* depuis vos scènes : le moteur parle au client Discord qui tourne sur l'ordinateur du joueur, en
arrière-plan. Quand Discord ne tourne pas, rien n'échoue et rien n'est montré ; le moteur réessaie sans bruit.

## Ajouter le plugin

[[example:DiscordPresence#config]]

[[api:DiscordPlugin]] prend l'identifiant de votre application. Créez l'application sur le portail des développeurs
de Discord (`https://discord.com/developers/applications`) : son nom est celui affiché sur les profils (« Joue à
*nom* »), et son *Application ID* est le nombre à donner. Cet identifiant est public, ce n'est pas un secret ; les
autres clés du portail ne servent pas. Téléversez les images de vos activités dans *Rich Presence*, *Art Assets* : vous
y nommez une image par sa clé.

Sans le plugin, rien de Discord ne tourne : ni thread, ni connexion.

## Poser l'activité d'une scène

[[example:DiscordPresence#scene]]

[[api:DiscordPlugin#service|DiscordPlugin.service]] donne le service du moteur, ou `null` quand le jeu tourne sans le
plugin : la scène marche dans les deux cas. Une [[api:DiscordActivity]] est immuable, construite par son builder :

| Builder | Montré par Discord |
|---|---|
| `details(texte)`, `state(texte)` | la première et la deuxième ligne, de 2 à 128 caractères |
| `type(EActivityType)` | le verbe : *Joue à* (par défaut), *Écoute*, *Regarde*, *Participe à* |
| `startedAt(instant)`, `startNow()` | le temps écoulé depuis ; `endsAt(instant)` : le temps restant |
| `largeImage(clé, texte)`, `smallImage(clé, texte)` | une image de l'application (ou une URL), son texte au survol ; la petite se pose sur un coin de la grande |
| `party(id, taille, max)` | « 2 sur 4 » |
| `button(libellé, url)` | jusqu'à deux boutons qui ouvrent une page |

`build()` vérifie les limites de Discord et lève une `IllegalArgumentException` qui nomme le champ : une erreur se
voit quand vous l'écrivez, pas sur le profil d'un joueur. Les temps sont des heures réelles (`Instant`), pas le temps
du jeu : Discord compte des secondes réelles, même pendant une pause.

Appelez [[api:IDiscordService#setActivity|setActivity]] depuis n'importe quel thread, aussi souvent que vous voulez :
elle ne bloque jamais. Discord accepte environ cinq mises à jour par 20 secondes, donc le moteur envoie au plus une
activité toutes les 4 secondes ([[api:DiscordPlugin#withMinInterval|withMinInterval]]) et fusionne les changements
entre deux : la dernière gagne. Posez une heure de départ une fois (au début du niveau) et gardez-la dans les activités
qui suivent, sinon le temps écoulé repart de zéro à chaque changement.
[[api:IDiscordService#clearActivity|clearActivity]] ne montre plus rien pour le jeu ;
[[api:DiscordPlugin#withStartActivity|withStartActivity]] donne l'activité montrée avant qu'une scène en pose une.

## Laisser le joueur la couper

Certains joueurs ne veulent pas montrer à quoi ils jouent. Lisez leur choix dans vos options et donnez-le à
[[api:IDiscordService#setEnabled|setEnabled]] : `false` efface l'activité et se déconnecte de Discord, `true` se
reconnecte et envoie l'activité en cours. Gardez ce choix dans les données du joueur : le moteur ne l'enregistre pas.

Le jeu se connecte à Discord à son premier tick, une fois les effets des options appliqués : quand l'effet de votre
option donne `false` au démarrage, rien n'est jamais envoyé, pas même l'activité de départ.

## Où elle en est

[[api:IDiscordService#state|state]] donne un [[api:EDiscordState]] :

- `CONNECTED` : l'activité est sur le profil ;
- `CONNECTING` : le moteur cherche Discord ou attend sa réponse ;
- `UNAVAILABLE` : Discord ne tourne pas ; une ligne dans le journal, puis un nouvel essai toutes les 2 secondes, doublé
  jusqu'à une minute : la présence revient seule quand le joueur lance Discord ;
- `DISABLED` : coupée par `setEnabled(false)`, par le kit de test, par `-Dmightylib.discord=off`, ou parce qu'un autre
  moteur du même programme a la présence (Discord garde une activité par processus).

Un refus de Discord (un texte qu'il n'accepte pas, un mauvais identifiant) est un avertissement dans le journal, une
fois par message. Le compte du joueur n'est jamais écrit dans le journal : en mode debug, la commande `discord` montre
l'état, l'activité voulue et celle affichée, compte compris, et `discord set --details "Level 3" --state Boss` essaie
une activité.

## Limites

- **Présence seulement** : rejoindre une partie, la regarder et les invitations par Discord ne sont pas disponibles.
- **Java 16 ou plus sous Linux et macOS** : Discord y écoute sur une socket Unix, que Java n'a que depuis la version 16.
  De Java 11 à 15, la présence y est `UNAVAILABLE` ; sous Windows, elle marche dès Java 11.
- **Le client de bureau de Discord** : la version navigateur et les applications mobiles n'ont pas de connexion locale.

## Voir aussi

- [[api:DiscordActivity.Builder]], les champs et leurs limites.
- [Régler des valeurs en jeu](tweak-values.md), un autre service du moteur piloté par une commande.
