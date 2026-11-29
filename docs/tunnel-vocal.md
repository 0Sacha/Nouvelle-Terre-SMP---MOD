# Tunnel vocal — ce que c'est, ce que ça touche, comment le vérifier

*Document destiné aux administrateurs du serveur qui l'hébergent. État au 29/11/2026.*

## En deux phrases

Le tunnel vocal est un **addon de Simple Voice Chat** : il permet de faire passer la voix
par la connexion du jeu (port 25565, TCP) au lieu du port propre au vocal (24454, UDP), pour
ne pas avoir à ouvrir ce second port. Il ne remplace ni ne modifie Simple Voice Chat : il
utilise une possibilité prévue par son API officielle pour remplacer le « tuyau » réseau,
et rien d'autre.

> **Il deviendra un addon séparé.** Pour l'instant, son code est rangé dans le mod
> Nouvelle Terre Bridge (dossier `vocal/`) pour pouvoir le tester sur le serveur. À terme,
> ce sera un addon à part entière, à installer à côté de Simple Voice Chat, **indépendant
> de Nouvelle Terre Bridge** : il n'y sera pas fusionné. Le code a été écrit en ce sens
> (voir « Indépendance du code » plus bas).

## Le but : tout en TCP, aucun port UDP à ouvrir

Sans cet addon, Simple Voice Chat a besoin de son propre port, **24454 en UDP**, ouvert sur la
box en plus du port du jeu. Avec l'addon en mode `tcp`, **tout passe par le port du jeu
(25565, TCP)** : le jeu comme la voix. **Le port UDP n'a pas à être ouvert.**

C'est le fonctionnement prévu pour le serveur Nouvelle Terre :

- **À terme, le serveur sera uniquement en `tcp`.** Le port UDP 24454 ne sera pas ouvert.
- **Pendant les tests**, le serveur est encore hébergé chez MineStrator, où le port UDP est
  ouvert : c'est ce qui permet de comparer les deux modes et de revenir en arrière.
- **Le choix `udp` / `tcp` existe pour l'addon public.** Le but est de le publier pour tous
  les serveurs Simple Voice Chat, et chaque serveur doit pouvoir choisir. Le mode par
  défaut y est `udp`, pour qu'installer l'addon ne change rien tant que l'admin ne l'a pas
  décidé.
- **Sur notre serveur, il n'y aura pas à choisir.** La commande restera disponible, mais
  `/vocal udp` y couperait le vocal : le port UDP n'étant pas ouvert, plus aucun joueur ne
  pourrait se connecter au vocal après le redémarrage (le jeu, lui, continuerait).

## Ce qu'il fait, ce qu'il ne fait pas

| Il fait | Il ne fait pas |
|---|---|
| Transporter les paquets de Simple Voice Chat, tels quels, par la connexion du jeu | Lire, décoder ou enregistrer la voix |
| Garder un fichier d'une ligne : `nouvelle-terre-vocal.json` (`{"mode": "udp"}`) | Contacter un site, un serveur ou un service extérieur |
| Ajouter une commande `/vocal`, réservée aux op de niveau 4 | Changer les réglages de Simple Voice Chat ou d'un autre mod |
| | Ouvrir un port, ou écouter sur un port en plus |

## Les deux réglages

1. **L'addon** : `"tunnelVocal": true` dans `config/nouvelle-terre-bridge.json`, **activé par
   défaut**. À `false`, il n'y a ni commande ni tunnel : Simple Voice Chat fonctionne
   exactement comme s'il n'était pas là.
2. **Le mode**, choisi par un admin pour **tout le serveur**, appliqué au **prochain
   redémarrage** :
   - `/vocal tcp` — la voix passe par la connexion du jeu. Le port 24454 n'a plus besoin
     d'être ouvert. **C'est le mode du serveur Nouvelle Terre.**
   - `/vocal udp` — le fonctionnement de Simple Voice Chat sans addon (le tunnel ne se
     branche pas du tout). **Mode par défaut à l'installation**, et nécessite le port 24454
     ouvert.
   - `/vocal` seul affiche le mode en cours.

Le mode ne passe **jamais tout seul** en `tcp` : c'est un admin qui le choisit, une fois. Les
joueurs n'ont rien à régler : leur jeu suit le mode du serveur.

## Comment ça marche

```
Mode udp (défaut, inchangé)      joueur ──UDP 24454──► Simple Voice Chat

Mode tcp                         joueur ──connexion du jeu (TCP 25565)──► serveur Minecraft
                                                                         │
                                       tunnel (addon) ◄──────────────────┘
                                         │  remet le paquet tel quel
                                         ▼
                                    Simple Voice Chat (traitement habituel)
```

Simple Voice Chat expose dans son API deux points prévus pour ça :
`VoicechatServerStartingEvent.setSocketImplementation` (côté serveur) et
`ClientVoicechatInitializationEvent.setSocketImplementation` (côté joueur). L'addon fournit
son propre socket qui sait lire et envoyer par la connexion du jeu. Tout le reste
(authentification, chiffrement, proximité, groupes) reste celui de Simple Voice Chat.

## Sécurité

### Ce qui ne change pas
- **Authentification et chiffrement** : ceux de Simple Voice Chat, intacts. Chaque joueur
  reçoit du serveur une clé secrète par la connexion du jeu ; ses paquets vocaux sont
  chiffrés avec. Le tunnel transporte ces octets **chiffrés** sans les ouvrir : il n'a pas
  la clé et ne la cherche pas.
- **Usurpation** : un paquet arrivé par la connexion d'un joueur est attribué à **ce joueur
  et à aucun autre**. Pour se faire passer pour quelqu'un d'autre, il faudrait sa clé
  secrète — exactement comme en UDP.
- **Aucune donnée personnelle** n'est lue, stockée ni envoyée ailleurs.

### Protections ajoutées par l'addon
Le tunnel reçoit des données de chaque joueur connecté ; un client modifié pourrait en
abuser. D'où :
- **Taille maximale par paquet : 4 096 octets** (la taille du tampon de lecture UDP de
  Simple Voice Chat, donc aucun paquet légitime ne la dépasse). Un paquet plus gros est
  sauté **sans être copié en mémoire**.
- **Débit maximal : 150 paquets par seconde et par joueur.** Simple Voice Chat en envoie
  une cinquantaine quand on parle. Le surplus est jeté.
- **File d'attente bornée** (1 024 paquets) : la mémoire utilisée par le tunnel reste
  limitée (quelques Mo au pire).
- **Commande `/vocal` réservée aux op de niveau 4**, et sans effet avant un redémarrage.
- **Canal réseau facultatif** : un joueur dont le mod est plus ancien se connecte
  normalement (il reste en UDP).
- **Adresses fictives** : pour Simple Voice Chat, chaque joueur en tunnel a une adresse de la
  plage réservée 240.0.0.0/4, qui n'existe pas sur Internet. Rien n'est jamais envoyé
  vers ces adresses par le réseau : elles ne servent qu'à reconnaître le joueur.

Ces protections sont arrivées en **2.4.1**, après une relecture de sécurité. La 2.4.0 ne les
a pas : **ne pas passer un serveur en `/vocal tcp` avec la 2.4.0.** En mode `udp`, la 2.4.0
ne déclare même pas le canal du tunnel, ces paquets ne peuvent donc pas l'atteindre.

### Limites et risques connus — à lire
- **Pas encore testé en jeu** à la date de ce document : le code compile, mais il doit être
  essayé (instance de test, puis avec plusieurs joueurs) avant de passer un serveur en `tcp`.
- **En mode `tcp`, toute la voix passe par le code de l'addon**, UDP compris pour les
  joueurs restés sur une ancienne version. Un bug dans l'addon couperait donc le vocal de
  tout le monde (pas le jeu). Pour limiter ce risque, la partie UDP est confiée au socket
  d'origine de Simple Voice Chat, que l'addon se contente d'appeler.
  **Retour arrière** : `/vocal udp` puis redémarrer, ou `"tunnelVocal": false`.
- **Une classe interne** de Simple Voice Chat est utilisée par son nom
  (`VoicechatSocketImpl`, le socket UDP d'origine), parce que l'API ne la rend pas
  publique. Si une future version de Simple Voice Chat la renomme, l'addon utilise son
  propre socket UDP de secours et l'écrit dans les logs. Ce n'est pas une faille, c'est un
  point de fragilité.
- **Qualité en TCP** : un paquet perdu retarde la voix (et le jeu) du joueur concerné le
  temps de le renvoyer. Sur une connexion correcte, ça ne se remarque pas ; sur une
  connexion mauvaise, la voix peut hacher. C'est le prix à payer pour ne pas ouvrir de port
  UDP ; les tests diront si c'est sensible en pratique.
- **Ce code a été écrit avec une IA** (Claude) et relu pour la sécurité, mais pas encore par
  une autre personne. Toute relecture est la bienvenue : voir ci-dessous.

## Vérifier le code

Tout le tunnel tient dans **un seul dossier, environ 650 lignes** commentées :
[`src/main/java/com/nouvelleterrebridge/vocal/`](https://github.com/0Sacha/Nouvelle-Terre-SMP---MOD/tree/neoforge-natif-1.21.1/src/main/java/com/nouvelleterrebridge/vocal)

| Fichier | Rôle | À regarder pour |
|---|---|---|
| `VocalIntegration.java` | Démarrage, canal réseau, **taille maximale** | ce qui est accepté du réseau |
| `TunnelServeur.java` | Joueur ↔ adresse fictive, **limite de débit** | l'attribution des paquets aux joueurs |
| `SocketServeurMixte.java` | Socket donné à Simple Voice Chat côté serveur | l'aiguillage UDP / tunnel |
| `PluginVocal.java` | Point d'entrée pour Simple Voice Chat | quand l'addon se branche |
| `CommandeVocal.java` | `/vocal`, niveau op 4 | les permissions |
| `ModeVocal.java` | Lecture/écriture du fichier de mode | ce qui est écrit sur le disque |
| `SocketUdp.java` | Socket UDP de secours | — |
| `TunnelClient.java`, `SocketClientTunnel.java`, `PluginVocalClient.java` | Côté joueur | — |

Les modifications ailleurs dans le mod se limitent à **une ligne** dans le démarrage du mod
(`NouvelleTerreBridge.java`), à l'option `tunnelVocal` (`ModConfig.java`) et à la
dépendance vers l'API de Simple Voice Chat (`build.gradle`, en `compileOnly` : rien n'est
embarqué).

Les modifications sont visibles dans deux pull requests (onglet « Files changed ») :
[#8 — 2.4.0, le tunnel](https://github.com/0Sacha/Nouvelle-Terre-SMP---MOD/pull/8/files) et
[#9 — 2.4.1, les garde-fous](https://github.com/0Sacha/Nouvelle-Terre-SMP---MOD/pull/9/files).

## Indépendance du code (futur addon séparé)

Le dossier `vocal/` ne dépend du reste de Nouvelle Terre Bridge que par quatre points, à
remplacer lors de l'extraction : le transport d'octets bruts (`NtPayload`), l'identifiant et
les logs du mod, l'option `tunnelVocal`, et l'utilitaire d'écriture de fichier. Aucune
fonctionnalité de Nouvelle Terre (économie, marché, etc.) n'y est liée.

À l'extraction, le nom du canal réseau changera : serveur et joueurs devront alors avoir
l'addon (et non plus seulement le mod) pour utiliser le mode `tcp`.
