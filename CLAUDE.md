# Nouvelle Terre — Mod NeoForge natif 1.21.1

Mod de bridge entre un serveur Minecraft SMP RP et un bot Discord (Railway).
Lit ce fichier automatiquement pour avoir le contexte complet avant de coder.

**État courant** : NeoForge natif (Mojang mappings, event bus NeoForge, réseau via
`RegisterPayloadHandlersEvent`), Minecraft 1.21.1, NeoForge `21.1.250`, Java 21.
**Le serveur de production tourne dessus depuis le 01/11** — la migration depuis
Fabric 1.20.1 est terminée et close.

⚠ **Noms de classes dans ce document** : les sections d'architecture ont été écrites à
l'époque Fabric et citent encore des noms Yarn (`ServerPlayNetworking`, `PacketByteBuf`,
`ServerPlayerEntity`, `TextFieldWidget`, `ScreenHandler`…). Le code, lui, est en Mojang
mappings (`FriendlyByteBuf`, `ServerPlayer`, `EditBox`…). La logique décrite reste exacte,
seuls les noms ont changé. Table de correspondance complète : `docs/NEOFORGE_PORT_SPEC.md`.

Branches : `neoforge-natif-1.21.1` est la **branche de travail** — tout s'y commite.
`main` est la production, on n'y arrive que par pull request (voir « Build »).
`fabric-1.21.1` reste sur GitHub comme archive du dernier état Fabric — à ne pas supprimer.

## Ce qu'il faut retenir du portage 1.20.1 → 1.21.1

- **Réseau** : `network/NtPayload.java` transporte un tampon brut et `network/NtNet.java`
  expose `NtNet.surServeur/surClient/versServeur/versClient`. Les canaux ne sont pas des
  records typés : ils ne sérialisent que des primitives. Les handlers s'exécutent sur le
  thread principal (défaut NeoForge 21.1).
- **NBT d'item → composants de données** : `MarketListing.itemNBT` reste une chaîne SNBT,
  mais elle encode un `DataComponentPatch`. `market/ItemComponentCodec.java` est le seul
  point du mod qui touche à ça ; `appliquer()` ne lève jamais (pile vierge en cas d'échec).
  Encoder/décoder exige un `HolderLookup.Provider` (`registryAccess()`).
- **`modId="nouvelle_terre_bridge"`** (underscore imposé par NeoForge) mais le namespace de
  ressources reste `nouvelle-terre-bridge` (items, réseau) : le changer ferait disparaître
  les Shards et Parchemins en circulation.
- **Mixins restants** : 3 seulement (`PlayerManagerMixin`, `ServerPlayerEntityMixin`,
  `AbstractClientPlayerEntityMixin`). Tout le reste (pose/casse de blocs, craft, morts,
  HUD, lâcher du Parchemin) passe par des events NeoForge dans `NouvelleTerreBridge` et
  `NouvelleTerreBridgeClient`.
- **Enregistrement explicite, pas `@EventBusSubscriber`** : la découverte par annotation
  ne s'est pas montrée fiable avec un seul sourceSet client+serveur. La classe cliente
  n'est chargée que si `FMLEnvironment.dist.isClient()`.
- **Cadmus n'a pas de build 1.21.1** — l'intégration par réflexion est suspendue.
- **Mod médical** : `cottonmod` remplacé par `medicalmod` (namespace `medicalmod:`),
  référencé dans `FrenchItemNames`, `ShopThresholds.PRIX_REFERENCE` et `HdvScreen`.

## Repos
- Mod : `https://github.com/0Sacha/Nouvelle-Terre-SMP---MOD.git`
- Bot : `https://github.com/0Sacha/Nouvelle-Terre-SMP---Discord-BOT.git`

## Infrastructure
- Serveur Minecraft : MineStrator — IP `91.197.6.86`, port `24314`
- RCON port : `40539` (pas le 25575 par défaut)
- Bot Discord : Railway (Node.js), user `Nouvelle Terre#9576` — détail dans le `CLAUDE.md` du bot
- Guild ID : `1508123190797406432`

⚠ **Passage en hébergement local prévu** (annoncé par Sacha le 29/11) : le serveur quittera
MineStrator, et le bot tournera sur la même machine (Railway abandonné). Ce qui en dépend ici :
- le déploiement automatique (`.github/workflows/build.yml`) envoie le JAR par SFTP chez
  MineStrator : il sera à remplacer (copie manuelle ou autre cible) ;
- « Mettre en ligne », étape 5 (redémarrage depuis le panel MineStrator) ;
- `config/nouvelle-terre-bridge.json` du serveur : `botUrl` passe à `http://localhost:3001`
  si le bot tourne sur la même machine ;
- le rappel d'expiration MineStrator du bot (`/renouvellement`) a déjà été retiré.

### Ce que le mod attend du bot
Routes appelées par `http/EventDispatcher` : `POST /event`, `GET /joueur/{uuid}`,
`GET /personnages`, `GET /personnages/{pseudo}` (secret en paramètre). Les événements envoyés
sont listés dans « Événements bot Discord ». Le bot ignore tout autre type : un nouvel
événement demande une modification des deux dépôts.

## Instance de test locale (portage NeoForge)

⚠ **Noms trompeurs** (état au 21/11) : dans l'app Modrinth, l'instance **« NeoForge 1.21.1 »**
(dossier `%APPDATA%\ModrinthApp\profiles\NeoForge 1.20.1\`) est l'**instance de jeu de Sacha
sur la production** ; l'instance **« TEST - NeoForge 1.21.1 »** (dossier `profiles\NeoForge 1.21.1\`)
sert aux tests. Les deux tournent en NeoForge 1.21.1. Le portage natif avait été validé dans le
dossier `NeoForge 1.20.1`, avant qu'il ne devienne l'instance de jeu.
⚠ L'app Modrinth tient sa propre base des fichiers de chaque instance : ne pas ajouter, retirer
ni remplacer de mods à la main dans ces dossiers (enregistrements fantômes, « Update all »
bloqué le 21/11). Seule exception : le jar de Nouvelle Terre Bridge, à la demande de Sacha.
- Le profil **`nouvelle-terre-mod (1)`** est l'ancien client 1.20.1 Fabric d'avant la
  migration — archive, plus utilisé.
- Le mod (`shards.json`, `seuils-shop.json`, `production.json`,
  `server-shop-prices.json`) et les autres JSON serveur vivent à la racine du
  profil (`FMLPaths.GAMEDIR`), pas dans `saves/<monde>/`.
  ⚠ **Ne sont lus qu'au lancement du jeu** (constructeur du mod / mod bus),
  pas à l'ouverture du monde — éditer ces fichiers exige de **fermer
  complètement Minecraft**, pas juste quitter le monde, pour qu'ils soient
  repris en compte.
- **Monde de test sans triche** (`allowCommands: false` dans `level.dat`,
  pas d'`ops.json`) : les commandes op (`/nt-maintenance`, `/server-admin`,
  `/nt-sauvegarde`) sont enregistrées mais invisibles côté client — Brigadier
  masque les nœuds dont `.requires()` échoue, ça ressemble à une commande
  manquante plutôt qu'à un problème de permission. Un `ops.json` (niveau 4)
  a été ajouté pour débloquer les tests admin.
- `InventoryProfilesNext` est **désactivé** (`.jar.disabled`) dans ce profil —
  bug interne au mod (`NullPointerException` sur son propre
  `Features.ENABLE_PROFILES$delegate`, planté pendant `WorldOpenFlows`, avant
  même qu'un écran du mod s'ouvre) sans rapport avec Nouvelle Terre Bridge.

## Build
```powershell
.\gradlew.bat build          # Windows
./gradlew build              # Linux/Mac
# JAR → build/libs/nouvelle-terre-bridge-{mod_version}.jar
# Nécessite Java 21 (Minecraft 1.21.1) — récupéré automatiquement par Gradle
# (toolchain + foojay-resolver) si absent du poste.
```
GitHub Action crée une Release automatique à chaque push sur `main`.
Le mod tourne sur le **client ET le serveur** — les joueurs doivent installer
le JAR NeoForge côté client pour le GUI HDV/Bank/Registre.
Le mod lui-même n'a besoin ni de Sinytra Connector ni de Forgified Fabric API.
**Le pack n'a plus aucun mod Fabric** (29/11) : Lock & Block (remplacé par SecurityCraft, déjà
présent), Lavender (n'était utilisé que par Lock & Block) et Continuity (remplacé par **Fusion**,
textures connectées en natif NeoForge) sont retirés, et avec eux Sinytra Connector et Forgified
Fabric API. ⚠ Continuity se présentait comme « neoforge » mais exigeait Connector : sous NeoForge,
une dépendance sans `type` dans `neoforge.mods.toml` est **obligatoire par défaut**.
Ne pas réintroduire de mod Fabric : Forgified Fabric API 2.3.6 exigeait NeoForge ≥ 21.1.262 et
bloquait le lancement sur la 21.1.250 du serveur.
MCEF est repassé en version NeoForge le 21/11 (`mcef-neoforge`) : les joueurs doivent supprimer
l'ancien `mcef-fabric`.

⚠ **Tout ce qui arrive sur `main` part en production** : `.github/workflows/build.yml`
compile, crée la Release, puis remplace le JAR dans `/mods` du serveur par SFTP (le
redémarrage reste manuel). Ne jamais y envoyer un build non testé en local.

### Mettre en ligne
1. **Écrire le changelog** de la version : `changelogs/<version>.md`, au format décrit dans
   `changelogs/README.md`. Obligatoire avant tout push qui change la version — c'est ce
   fichier que le bot publie sur Discord, et il devient la description de la release.
   Il s'adresse aux joueurs : ce qui change pour eux, sans nom de classe ni détail de faille.
   Vérifier le rendu : `node scripts/apercu-changelog.js <fichier>` dans le dépôt du bot.
2. Commits sur `neoforge-natif-1.21.1`, puis `git push origin neoforge-natif-1.21.1`
   (ne déploie rien) — **seulement quand Sacha le demande**.
3. Pull request vers `main` (`gh pr create --base main`).
4. **C'est Sacha qui fusionne la PR** : la fusion déclenche le déploiement, et le mode de
   permission de Claude Code la refuse. Ne pas chercher à la contourner.
5. Redémarrer le serveur depuis le panel MineStrator (tant que le serveur y est hébergé).
6. Sur Discord, Sacha lance les deux commandes du bot (propriétaire uniquement) :
   - `/changelog publier` → les nouveautés, dans le salon changelog ;
   - `/changelog installation` → uniquement la marche à suivre (remplacer le JAR, mods à
     ajouter), avec le bouton de téléchargement. Message **séparé** exprès : c'est le seul
     que tout le monde doit suivre.
   `/changelog apercu` montre le tout sans rien publier. Le bot lit la dernière release sur
   GitHub : rien à copier-coller. Les annonces manuelles (ajout de mods hors version, etc.)
   restent dans le salon d'annonces, à la main.

⚠ Un mod que les joueurs doivent ajouter eux-mêmes se déclare dans le changelog par une
ligne `<!-- mod: Nom | lien | à quoi il sert -->` : le bot en fait la liste du message
d'installation.

### Temps de lancement du pack (mesuré le 15/11)
Sur la machine de Sacha (i5-14600KF, 32 Go, SSD), le pack de test (151 mods) se lance en
**1 min 30** : 6 s de recherche des mods, 14 s de démarrage, 38 s de chargement des mods,
26 s de textures et modèles. Les 5 à 10 minutes rapportées viennent donc des machines des
joueurs — en premier lieu la mémoire laissée par défaut dans le lanceur.
- **Sacha ne veut retirer aucun mod** pour gagner du temps : ne pas le reproposer.
- Le mod prévient à la connexion, une fois par lancement, si le jeu a moins de 5,5 Go
  (`NouvelleTerreBridgeClient.signalerMemoireFaible`) : un modpack ne peut pas imposer ce réglage.
- **ModernFix + FerriteCore** (ajoutés au profil de test le 15/11) : lancement mesuré à
  **47,5 s au lieu de 1 min 30** sur la même machine — chargement des mods 14 s au lieu de
  38 s, textures et modèles 16 s au lieu de 26 s. À ajouter au modpack publié et au serveur.
  Une partie du gain peut venir du disque déjà en cache (second lancement de la journée).

## Convention de version
- Format : `x.y.z` semver (dans `gradle.properties` → `mod_version`) — le suffixe `-beta` a été abandonné en 1.0.0
- **Incrémenter la version avant chaque rebuild/push.**
- Version actuelle : `2.4.2` (arrêt propre du serveur — voir « Fils d'arrière-plan »)
  - 2.4.2 : le serveur dédié ne restait plus bloqué à l'arrêt (fils daemon, arrêtés sur `ServerStoppedEvent`)
  - 2.4.1 : garde-fous du tunnel (taille des paquets, débit par joueur). ⚠ Ne pas passer un
    serveur en `/vocal tcp` avec la 2.4.0 : elle n'a pas ces garde-fous.
  - 2.4.0 : tunnel vocal, `/vocal udp|tcp` réservé aux admins (udp par défaut). Fusionnée et
    déployée le 29/11 avant tout test en jeu.
  - 2.3.1 : plus aucun texte gras ni ombré dans les écrans (`client/Texte`), infobulles du « Tout vendre »
  - 2.3.0 : « Tout vendre » au Shop Serveur, module de vente pour sacs à dos
  - 2.2.3 : Parchemin refait sur le modèle du Guide (liste + volet de détail, icônes d'objets)
  - 2.2.2 : menu du HUD refait (barre latérale, profils, filtres, cartes Activé/Désactivé)
  - 2.2.1 : Parchemin aligné sur le design des autres écrans
  - 2.2.0 : éditeur HUD refait (placement sur le jeu, guides, taille, grille MODS), widgets Armure et Direction
  - 2.1.4 : section Location dans le guide en jeu
  - 2.1.3 : écritures disque regroupées, virements récurrents qui survivent au redémarrage
  - 2.1.2 : barre et pourcentage de réparation sur l'objet loué
  - 2.1.1 : un objet loué à Raccommodage doit être rendu réparé
  - 2.1.0 : location d'objets entre joueurs, avec verrou et caution
  - 2.0.1 : failles d'argent fermées, écriture atomique, sauvegardes quotidiennes
  - 2.0.0 : portage Minecraft 1.21.1 puis NeoForge natif (en prod sous `2.0.0+neoforge.7`)
  - 1.6.3 : correctif de la boucle d'inflation des recettes réversibles
  - 1.6.2 : la dérivation des prix était perdue à la migration
  - 1.6.1 : mode maintenance + sauvegardes restaurables
  - 1.6.0 : refonte des prix de base — dérivation par les recettes
  - 1.5.1 : correctif d'exploit achat/revente au Shop, archives LeBonCube
  - 1.5.0 : LeBonCube — annonces de services entre joueurs, /server-admin
  - 1.4.2 : prix vivants, taxe de fortune, répartition des richesses, quêtes en liste,
    correctifs de saisie
  - 1.4.1 : nettoyage — code mort retiré, aucun changement de gameplay
  - 1.4.0 : refonte UI (listes, saisie numérique, gestion du shop), coupures de monnaie,
    anti-exploit de production, fix enchantements perdus à l'achat
  - 1.3.3 : scroll de l'onglet Vendre du HDV
  - 1.3.2 : migration des prix sans perte de progression
  - 1.3.1 : flèche retour hub, /shop, Parchemin offert au shop
  - 1.3.0 : Parchemin + Shop Serveur autonome + prix de référence
  - 1.2.2 : Admin Shop avec prix dynamique + rééquilibrage économie
  - 1.2.1 : quêtes complétées disparaissent et ne peuvent être refaites
  - 1.2.0 : item Shard ◆ monnaie physique + objectifs de quêtes explicites
- À chaque rebuild : mettre à jour `mod_version` dans `gradle.properties`, puis `git commit`.
  Le push ne se fait que sur demande (voir « Mettre en ligne »).

## Pack de mods en production

Le serveur tourne en NeoForge 1.21.1 depuis le 01/11 (~188 mods). Le modpack est publié
sur Modrinth comme projet à part ; il n'y a plus de repo packwiz (l'ancien
`Nouvelle-Terre-SMP---Pack` est abandonné).

Pièges à connaître avant de toucher au pack :
- **watermedia a deux lignées en NeoForge 1.21.1** : `waterframes` et `watervision`
  exigent la `2.1.x` (`>=2.1.34 <2.2`). La `3.0.0.x`, pourtant plus récente, fait planter
  le lancement. Toujours vérifier la plage de version attendue par chaque dépendant.
- **Un jar Fabric-only mal identifié dans `mods/`** peut faire échouer tout le lot traité
  par Sinytra Connector, y compris des mods sans rapport.
- **medicalmod** : pas de release 3.x sur GitHub (la `v2.4.1` est une build Fabric). Le jar
  vient d'un clone + `./gradlew build` de `main`.
- **LittleTiles faisait planter le serveur** (21/11) : remplacé par **Chisels & Bits** (CurseForge
  uniquement, Scena est inclus dans son jar). CreativeCore n'était là que pour LittleTiles.
- **Lot Create / Aeronautics du 29/11** (testé au démarrage dans l'instance de test) : Let It Walk
  (CurseForge), Survival Physics Staff, Drive-by-Wire, Create Ballast, Create Connected, Dreams &
  Desires, Copycats+, Propulsion Simulated, Aeroworks, Aeronautics Toolgun, Transmission Linkage,
  Create Deep Seas + Lava Fix, Coasters Simulated, Coaster Seats, Stickywheels, Automated Logistics,
  Aeronautics Structures ; Sable passé en 2.0.6 (exigé par Propulsion), Vista en 5.6.12.
  ⚠ **Vista 5.6.12 refuse Vista Aeronautics Fix** (`vistafix`), désormais intégré : ne pas l'ajouter.
  Vista affiche au lancement des avertissements Iris et Veil : **Iris Bonk** et **Veil Bonk**
  (côté joueurs) les corrigent.
- **WaterFrames 3.0.0-alpha.1 + watermedia 3.0.3 + watermedia-binaries 3.0.3** (29/11, choix de
  Sacha) remplacent WaterFrames 2.1.x / watermedia 2.1.x. WaterFrames 3 fournit lui-même le module
  `waterui` qu'il exige. WATERViSiON (watermedia 2.1) ne peut plus cohabiter.
  ⚠ WaterFrames **2.1.x exige watermedia 2.1.x** : ne jamais mélanger les deux lignées.
- L'instance de test est en **NeoForge 21.1.268** depuis le 29/11 (Curios 9.6.0 exige 21.1.265) ;
  le serveur et l'instance de jeu restent en 21.1.250. Les mods du lot ci-dessus demandent au
  plus 21.1.228.
- **Simple Nicknames** remplace `FakenameFabric` sans reprendre ses données.
- **Sculk Horde** : pas de build NeoForge 1.21.1. La branche `1.21.1` du dépôt officiel
  (`TeamPeril/Sculk-Horde`) est en développement — attendre leur release, ne pas forker.
- **Apocalyptic Meteors** : rien ne tombe tant que `/meteors` n'est pas lancée. Le mod
  n'impose aucune permission ; c'est Nouvelle Terre Bridge qui la réserve aux op
  (voir « Durcissement 2.0.1 »).

## Durcissement 2.0.1

Audit complet du code serveur : tout ce que le client envoie est désormais revalidé.
**Règle à garder pour tout nouveau paquet : le client borne la saisie, mais il ne fait
jamais autorité** — montants, quantités, prix, cibles et longueurs se vérifient côté
serveur.

### Failles d'argent fermées
- **Virement `/bank`** (`ACTION_TRANSFER`) : le montant n'était pas vérifié. Négatif, il
  inversait le virement — un client modifié vidait n'importe quel compte, `$Serveur` et
  `$Sequestre` compris. `/pay` faisait déjà les contrôles, le GUI non.
  `LocalEconomy.transfer()` refuse maintenant tout montant `<= 0` **au plus bas niveau**,
  et `addShards`/`removeShards`/`forceDeduct`/`depositShards` refusent les négatifs :
  aucun appelant ne peut l'oublier.
- **Crédits** : la hausse quotidienne de la pénalité venait du paquet sans validation et
  n'était jamais montrée à l'emprunteur. Elle est imposée par le serveur
  (`Loan.HAUSSE_PENALITE` = 5 ◆), la valeur du paquet est ignorée, et
  `Loan.nextPenalty()` ne peut plus être négative. Durée plafonnée à 365 j.
- **Shop Serveur** : quantité plafonnée à `ServerShopActions.QTE_MAX` (un inventaire,
  36 × 64) et total calculé en `long`. Sans plafond, `prix × quantité` débordait en
  négatif et la boucle de livraison gelait le serveur en un paquet.
- **HDV** : quantité et prix d'une annonce validés (`MarketActions.QTE_MAX`, `PRIX_MAX`),
  coût d'achat calculé en `long`, item inconnu refusé.
- **Retrait en Shards physiques** plafonné à 200 000 ◆ par opération.

### Fichiers de données
- **Écriture atomique** (`util/FichierSur.ecrire`) : tous les `save()` passent par un
  fichier temporaire renommé d'un seul geste. Avant, le fichier vivant était tronqué puis
  réécrit — un crash au mauvais moment laissait un `shards.json` vide, et le chargement
  suivant repartait de zéro puis l'écrasait.
  ⚠ Le contenu doit être **entièrement sérialisé en chaîne avant l'appel** : ne pas
  revenir à un `Writer` ouvert sur le fichier.
- **Copie quotidienne** (`SauvegardeFichier.sauvegardeQuotidienne`) : les 11 fichiers
  d'état (`locations.json` compris) sont copiés une fois par jour dans `backups-economie/` (motif `auto`), 14 jours
  gardés. Vérifiée au démarrage puis toutes les heures.
- **Fichier illisible au démarrage** (`verifierAuDemarrage`, appelé **avant tout
  chargement**) : mis de côté (motif `corrompu`) puis remplacé par sa dernière copie
  quotidienne, avec une erreur dans les logs.
- `/nt-sauvegarde restaurer` recharge maintenant `shards.json` en mémoire
  (`LocalEconomy.recharger()`), sans redémarrage.

### Anti-abus
- `/conflit` : un par minute et par joueur, raison ≤ 300 caractères, cible connectée.
- Fiche du registre : une demande par 500 ms (chaque demande appelle le bot).
- 10 virements récurrents maximum par joueur.
- `/economie admin reset-economy` passe au niveau op 4.
- File d'attente vers le bot bornée à 2 000 événements ; un refus définitif (4xx)
  n'est plus renvoyé en boucle.
- Avertissement dans les logs si `sharedSecret` est resté à sa valeur d'exemple, ou si
  `botUrl` est en `http://` hors localhost.
- **Commandes d'autres mods** : `NouvelleTerreBridge.COMMANDES_RESERVEES_OP` liste les
  commandes tierces sans permission à réserver aux op (niveau 2), filtrées par
  `CommandEvent`. Contient `meteors`. Ajouter ici toute commande dangereuse d'un mod
  qu'on ne peut pas corriger à la source.

### Performance (2.1.3)
- **Écritures regroupées** (`util/SauvegardeDifferee`) : `production.json` et `quetes.json`
  étaient réécrits en entier, sur le thread serveur, à **chaque bloc cassé et chaque mob
  tué**. Ils sont maintenant écrits au plus toutes les 5 secondes, et à l'arrêt du serveur.
  ⚠ Réservé aux compteurs et à la progression : **l'argent (`shards.json`) reste écrit
  immédiatement**. Tout nouveau fichier modifié à haute fréquence doit passer par là.
- **Médiane en cache** (`LocalEconomy.soldeMedian`) : ouvrir le Shop la demandait trois
  fois par article, avec un tri de tous les soldes à chaque fois. Le cache est vidé dans
  `save()`, par où passe toute modification de solde.
- **Virements récurrents** : le décompte n'était écrit qu'à la création du virement, donc
  il repartait de zéro à chaque redémarrage — un virement quotidien sur un serveur
  redémarré tous les jours ne partait jamais. Il est enregistré chaque minute.
- Code mort retiré : widgets HUD Santé / Nourriture / Armure / XP (jamais enregistrés dans
  l'éditeur) et `NouvelleSettingsScreen` (n'était ouvert que par ModMenu, mod Fabric).

### Limite connue, non traitée
Les comptes sont indexés par **pseudo en minuscules**, pas par UUID : un joueur qui change
de pseudo Mojang repart d'un compte vide (l'ancien solde reste sous l'ancien pseudo, à
transférer à la main par `/economie admin`). Migrer vers l'UUID touche tous les fichiers
de données et le bot — à ne faire que sur décision explicite.

---

## Architecture économie
- Source de vérité : `shards.json` sur le serveur (`LocalEconomy.java`)
- Toutes les opérations sont instantanées (pas d'HTTP pour le gameplay)
- Après chaque op, événement async vers le bot pour sync DB Discord
- `PLAYER_JOIN` inclut `balance` → le bot réécrit le solde du joueur (recherche par UUID,
  avec ou sans tirets) pour resync au login
- **Coupures (1.4.0, `ShardDenominations`)** : 6 items de monnaie — 1, 5, 10, 20, 50, 100 ◆.
  Uniquement du rangement : retirer 5 000 ◆ en pièces de 1 remplissait 78 piles d'inventaire.
  Une coupure de 100 vaut exactement cent pièces de 1, il n'y a **aucune** logique de change
  au-delà de ça (pas d'ATM, pas de caisse — voir le stash pour cette refonte-là, abandonnée).
  ⚠ `shard` **garde son identifiant d'origine** (valeur 1) : le renommer aurait fait disparaître
  tous les Shards déjà en circulation chez les joueurs.
  - `ShardItem` porte sa `valeur` ; le clic droit dépose `count × valeur`.
  - `decomposer()` / `donner()` : rendu en grosses coupures d'abord.
  - `retirer()` : prélève les **petites** coupures d'abord, pour ne pas casser un billet de 100
    quand le joueur a l'appoint. Une coupure étant insécable, le prélèvement peut dépasser le
    montant voulu — l'excédent est rendu en monnaie par l'appelant.
  - `totalEnPoche()` : valeur réelle portée, toutes coupures confondues (le dépôt s'en sert).
- **Monnaie physique (`ShardItem`)** : item custom `nouvelle-terre-bridge:shard` ("Shard ◆", 1 item = 1 ◆).
  Retrait : `/bank` → Compte → bouton "Retirer en Shards ◆" → modal montant (`ACTION_WITHDRAW_SHARDS`,
  `removeShards` + items donnés/drop). Dépôt : clic droit avec le stack en main → `depositShards`
  (tout le stack, log TRANSFER_IN, event ECONOMY_REWARD au bot, actionbar + NT_BALANCE).
  **Dépôt groupé (1.4.0)** : `/bank` → Compte → "Déposer des Shards ◆" ouvre un modal avec le
  montant (`ACTION_DEPOSIT_SHARDS`, pré-rempli au total en poche mais **ajustable** — on ne
  dépose pas forcément tout). Le clic droit pile par pile devenait interminable dès qu'un joueur
  avait un peu d'argent. Le serveur re-plafonne au contenu réel de l'inventaire : le client
  borne la saisie mais ne fait pas autorité. `amount = 0` signifie « tout ».
  Déposer un montant que les coupures en poche ne font pas exactement (7 ◆ avec un billet de 100)
  prélève la coupure et **rend l'appoint** en petite monnaie.
  Le retrait rend le montant en coupures optimales (`ShardDenominations.donner`).
  Texture custom or (assets/…/textures/item/shard.png), enregistré dans ItemGroups.INGREDIENTS.
- **Robinets (argent créé par le serveur via `addShards`)** : récompenses de quêtes SHARDS,
  quête communautaire (◆ par contributeur), bonus quotidien de connexion (+25 ◆/jour réel),
  kills de mobs (`KillRewards`), temps de jeu (+5 ◆/30 min), conversion des récompenses items
  non récupérées à minuit, 500 ◆ de départ
- **Puits (argent détruit/absorbé)** : achats au shop auto `$Serveur`, coûts d'acceptation de quêtes

## Architecture marché
- Annonces : `marche.json` sur le serveur (`MarketManager.java`)
- `MARKET_SYNC` envoyé au bot 3s après `SERVER_START` et à chaque reconnexion
- Achat au meilleur prix automatique, peut fractionner sur plusieurs vendeurs
- `FrenchItemNames.toDisplay()` strip n'importe quel namespace (pas seulement `minecraft:`)
- **HDV Onglets** : Marché (joueurs), Vendre, Mon Shop, Boutiques
  Le HDV ne contient **que** les annonces entre joueurs — le Shop Serveur est un écran séparé.
- Catégories HDV : Tout, Blocs, Matériaux, Outils, Nourriture, Potions, **Médical**, Divers
- **Enchantements** : `MarketListing.itemNBT` (SNBT) stocke les données NBT.
  `sellByItemId`/`buy`/`withdraw` le capturent et le restaurent, sinon les annonces
  livraient des items vierges. Les variantes (enchantée / vierge) d'un même item sont
  **distinctes** partout : inventaire de vente, correspondance serveur et agrégation d'achat.
  Le client reçoit le NBT dans HDV_OPEN/HDV_RESULT → tooltip vanilla au survol.

## Architecture Shop Serveur (écran autonome, 1.3.0)
- Écran `ServerShopScreen` — 2 onglets **Acheter / Vendre**, ouvert depuis le Parchemin.
  Ce n'est plus un onglet du HDV et il ne passe plus par `marche.json`.
- Catalogue = items de `ShopThresholds` **dont la production a atteint le seuil**
  (`ServerShopActions.estDebloque()`, revalidé serveur — le client ne fait pas autorité).
- `ProductionShopManager` ne crée plus d'annonces `$Serveur` ; `purgerAnnoncesLegacy()` nettoie
  celles héritées d'avant la 1.3.0 (appelée au démarrage et par Rafraîchir/Recharger/Reset).
- **Notification de déblocage (1.4.0)** : `ProductionShopManager.onProduction(itemId, avant, apres)`,
  appelé par `ProductionTracker.add()`, crée l'entrée de seuil au premier contact avec l'item
  (`ShopThresholds.getOrCreate`) puis envoie un toast vert (`NT_TOAST`) à tous les joueurs
  connectés quand un item franchit son seuil. Couleurs des toasts côté serveur :
  `NouvelleTerreBridge.TOAST_VERT/OR/ROUGE` — dupliquées de `NotificationHud` exprès, le code
  serveur ne doit pas référencer une classe cliente même pour des constantes.
  Le franchissement se teste sur l'intervalle `]avant, apres]`, **pas** par égalité avec le
  seuil : une récolte Fortune ou un craft de pile peut sauter la valeur exacte
  (l'ancien `count == entry.seuil` de `checkItem` ratait ces cas).
  Utilise `NouvelleTerreBridge.serveur` (référence statique posée sur SERVER_STARTED, en dehors
  de `ServerEvents` qui se désactive entièrement si les événements bot sont coupés en config).

### Anti-exploit de production (1.4.0)
La production n'est censée compter que la matière qui **entre** réellement dans le monde.
Deux boucles la contournaient, toutes deux fermées :
- **Poser/casser** (`PlacedBlockTracker`, marqué par `BlockEvent.EntityPlaceEvent` dans `NouvelleTerreBridge`) : poser puis recasser le même bloc
  512 fois débloquait l'item aussi sûrement que d'en produire 512. Tout bloc posé par un joueur
  est marqué ; le casser consomme la marque et **ne compte pas**.
  Table bornée à 200 000 positions en éviction LRU, non persistée : la marque est posée à la pose,
  donc toujours plus récente que la casse qu'elle annule. Un redémarrage entre les deux fait
  repasser le bloc pour naturel — marginal, et non exploitable sans redémarrer le serveur.
- **Compacter/décompacter** (`PlayerEvent.ItemCraftedEvent` dans `NouvelleTerreBridge`) : 9 diamants → 1 bloc → 9 diamants
  créditait les deux compteurs à chaque tour. Le décompactage retire maintenant 1 du compteur
  du bloc et ne crédite rien → cycle neutre. Le compactage reste compté.
⚠ Ne pas « corriger » le compactage en le décomptant : fabriquer réellement des blocs est la
façon prévue de les débloquer au Shop.
### Mode maintenance (`MaintenanceMode`, 1.6.0)
`/nt-maintenance on [message]` ferme le serveur à tout le monde sauf aux op ;
`off` rouvre. Le refus est posé par `PlayerManagerMixin` sur **`checkCanJoin`**, le
point de contrôle que le jeu utilise déjà pour la whitelist et les bannissements :
le joueur est écarté **avant** d'entrer dans le monde (pas de chunk chargé, pas de
message « a rejoint la partie », aucune donnée touchée) — un kick après connexion
l'aurait fait charger le monde pour rien.
⚠ **La whitelist ne peut pas servir à ça ici** : elle contient déjà tous les joueurs,
donc l'activer n'isole personne, et la vider ferait courir le risque de perdre la
liste. `whitelist.json` n'est jamais touché ; les deux filtres sont indépendants.
⚠ **L'état est persisté** (`nouvelle-terre-maintenance.json`) : un drapeau en mémoire
seule rouvrirait le serveur au redémarrage — or redémarrer est exactement ce qu'on
fait pendant une maintenance (déploiement, migration des prix).
`checkCanJoin` ne concernant que l'entrée, la commande **expulse aussi** les non-op
déjà connectés.
⚠ Ne protège pas d'un mod qui ne démarre pas : le mixin n'est alors jamais chargé et
le serveur ouvre normalement. Le panel de l'hébergeur reste le filet indépendant.

### Sauvegardes et retour arrière (`SauvegardeFichier`, 1.6.0)
Toute opération irréversible copie d'abord son fichier dans `backups-economie/`, horodaté :
migration des prix, purge du marché, et la restauration elle-même. `/nt-sauvegarde` liste
les copies (cliquables) et `restaurer <fichier>` les remet en place puis **recharge en
mémoire** — copier le fichier ne suffit pas, les gestionnaires travaillent sur leur copie
chargée au démarrage. Le rechargement à chaud existe pour `seuils-shop.json`,
`server-shop-prices.json` et `shards.json` ; les autres fichiers demandent un redémarrage.
Depuis la 2.0.1 s'y ajoute une copie quotidienne de tous les fichiers d'état (voir
« Durcissement 2.0.1 »).
⚠ Restaurer `seuils-shop.json` passe par `ShopThresholds.rechargerRestaure()` et **non**
par `load()` : ce dernier enchaîne sur `migrerPrix()`, qui réappliquerait aussitôt la table
courante et annulerait la restauration dans la seconde. Les entrées restaurées sont
estampillées à `VERSION_PRIX` pour être laissées telles quelles.

### ⚠ Prix de base : la faille des « contenants » (corrigée en 1.6.0)

`PRIX_REFERENCE` ne listait que ~60 matériaux **raffinés**. Les 1 337 autres entrées
retombaient sur la rareté vanilla — `COMMON` pour presque tout — soit **1 à 2 ◆**.
Conséquence : tout *contenant* était vendu au prix d'un caillou alors qu'il renferme
des centaines de shards.

`deepslate_diamond_ore` valait **2 ◆** et contient jusqu'à 4 diamants (480 ◆). Acheter
du minerai, le miner, en faire des blocs et les revendre a créé **51,2 M de shards**
(mesurés par le déficit de `$Serveur`). Rentable **même sans Fortune** : 9 minerais à
28 ◆ = 252 ◆ contre 508 ◆ le bloc revendu. Même défaut sur `lapis_block`,
`redstone_block`, `amethyst_cluster`, `glowstone`, `hay_block`…

⚠ **Les multiplicateurs dynamiques plafonnent à ×10.** Ils ne peuvent pas rattraper un
prix de base faux d'un facteur 250 — le prix de base doit être juste, le dynamique ne
sert qu'à l'ajuster.

**Correctif (`PrixDeriveur`)** : les prix se dérivent des **recettes du jeu**.
`PRIX_REFERENCE` ne garde que les matières premières ; tout le reste vaut la somme de
ses ingrédients × `MARGE` (1,10), en plusieurs passes puisqu'une recette peut dépendre
d'une autre. Mods inclus, sans liste à maintenir.

⚠ **Les prix de `PRIX_REFERENCE` et des minerais sont figés** (`Set figes`, 1.6.3) :
aucune recette ne les recalcule. Sans ce verrou, les recettes **réversibles**
s'auto-alimentent — `diamond_block` = 9 diamants × 1,10, et la recette inverse redonne
un diamant à `bloc × 1,10 / 9`, soit **+21 % par passe**, six fois de suite. Observé en
jeu : diamant à 1 296 ◆ (au lieu de 120), bloc à 14 678 ◆ (au lieu de 1 080), et un sac
à dos en bout de chaîne d'améliorations à **2 537 431 ◆**. Le rachat du bloc dépassait
alors largement le coût du minerai : acheter du minerai et revendre des blocs
redevenait rentable.
⚠ **`Math::max` était le piège** : le commentaire annonçait « une valeur écrite à la
main reste prioritaire », mais `max` laisse justement une recette la dépasser.
⚠ On retient désormais le **chemin de fabrication le moins cher** (`min`, pas `max`) :
c'est celui que le joueur empruntera, et le rachat à 55 % le rend perdant
(0,55 × 1,10 = 0,605 fois le coût). Aligner sur le chemin le plus coûteux ouvrait
l'écart inverse. `min` est aussi **stable en cycle** : une boucle ne peut que faire
remonter un prix, donc elle n'est jamais retenue.
Miner n'étant pas un craft, les minerais passent par `CONTENU_MINERAIS` avec le
rendement **maximal sous Fortune III** — un prix calculé sur le rendement moyen
resterait exploitable les jours de chance. Tout `*_ore` inconnu reçoit un plancher de
150 ◆, ce qui protège d'avance les minerais des mods.
Calculé sur `SERVER_STARTED` (`deriverEtMigrer`) : les recettes ne sont pas chargées
avant. `VERSION_PRIX = 4` réapplique la table aux entrées existantes, **sans toucher
`production.json`**, après sauvegarde automatique du fichier.

⚠ **`load()` ne doit migrer que si `prixEffectifs` est rempli** (corrigé en 1.6.2).
`load()` tourne à l'init du mod, bien avant `SERVER_STARTED` : les recettes n'existent
pas encore, la dérivation non plus. Migrer là estampillait **toutes** les entrées à
`VERSION_PRIX` avec les seuls prix de `PRIX_REFERENCE` — les minerais retombant sur le
plancher de 150 ◆ — et le `migrerPrix()` de `deriverEtMigrer()` les sautait ensuite
toutes (`versionPrix >= VERSION_PRIX`). La dérivation calculait juste, puis son résultat
était **jeté** : `deepslate_diamond_ore` restait à 150 ◆ de base au lieu de 528 ◆.
Symptôme observé en jeu : 167 ◆ à l'achat au lieu des ~600 attendus, alors que
`diamond_block` (présent dans `PRIX_REFERENCE`) affichait bien 1282 ◆.
⚠ Corollaire : **incrémenter `VERSION_PRIX` en même temps** que ce genre de correctif,
sinon les entrées déjà estampillées restent figées sur leurs mauvais prix.

- **Prix de référence (`ShopThresholds.PRIX_REFERENCE`)** : table explicite ◆/unité.
  Indispensable — la rareté vanilla ne reflète pas la valeur : diamant et lingot de
  netherite sont `Rarity.COMMON`, d'où le diamant à 1-2 ◆. La rareté n'est plus qu'un repli.
  Exemples : netherite 900, diamant 120, émeraude 45, or 25, fer 12, charbon 3.
- **Prix dynamiques (`ServerShopPriceManager`)** — `server-shop-prices.json`. Quatre facteurs
  multiplicatifs, tous bornés (1.4.2) :
  1. **Flux net cumulé** (`unitsSold - unitsBought`), **rapporté au seuil de l'item**
     (`echelle()` = max(16, seuil)) et non plus en volumes absolus. Courbe continue
     `1 + 0,25 × net/échelle`, bornée [0,60 ; 2,50].
     ⚠ Avant la 1.4.2 les paliers étaient absolus (+10 % seulement à partir de 64 unités
     nettes, ×2 à 2048) : un item cher ne bougeait quasiment jamais, d'où « le diamant
     reste pas cher alors que tout le monde en achète ».
  2. **Demande récente** (`demandeRecente`, demi-vie 3 j, amortie paresseusement dans
     `amortir()`) : c'est ce facteur qui fait réagir le prix *tout de suite*. Le cumul seul
     mettait des milliers d'unités à bouger. Bornée [0,75 ; 2,00].
     `getPrice()` amortit aussi **à la lecture**, sinon un pic ne redescendrait jamais sans
     nouvelle transaction.
  3. **Inflation générale** (`multiplicateurInflation()`) : **solde médian** rapporté à
     `SOLDE_MEDIAN_REFERENCE` (20 000 ◆), en racine carrée, bornée [0,80 ; 2,00].
     ⚠ Médiane et **non moyenne** (corrigé en 1.6.0) : avec la moyenne, quatre comptes
     gonflés par un exploit clouaient le multiplicateur au plafond, si bien que *tous* les
     autres joueurs payaient le double sans y être pour rien. Même raisonnement que pour
     la taxe de fortune.
     Ne mesure que l'argent **bancarisé** — les Shards physiques gardés en coffre y
     échappent. Acceptable : ils sont inertes, aucun achat ne les accepte.
  4. **Abondance produite** (`ProductionTracker`, 1.3.2) : décote logarithmique
     `0.10 × log10(production / max(seuil, 64))`, **plafonnée à −30 %** (`DECOTE_MAX`).
     - Rapportée au seuil de l'item, sinon minerai rare et bloc courant seraient incomparables.
     - Plancher de 64 au dénominateur : les items chers ont un seuil de 1 à 4 et
       toucheraient le prix plancher bien trop vite.
     - Plafond nécessaire : le compteur de production ne fait que **monter** (il ignore
       ce qui est consommé, posé ou perdu), donc sans lui tout finirait au prix plancher.
  `getPrice()` recalcule **à la lecture** : la production évolue en continu, un cache
  mis à jour à la dernière transaction serait périmé.
- **Taxe de fortune (1.4.2, `taxeRichesse`)** : surcoût à l'achat au Shop Serveur, indexé sur
  le **solde médian** du serveur. Exonéré jusqu'à 2× la médiane, puis croît jusqu'à +40 %.
  ⚠ Médiane et **non moyenne** : quelques millionnaires suffisent à tirer une moyenne vers le
  haut et taxeraient alors tout le monde — or c'est exactement la situation qu'on veut corriger
  (« des millionnaires mais le reste pauvre »).
  Appliquée dans `ServerShopActions.buy()`, et **incluse dans le prix envoyé au client**
  (`getPricePour(itemId, pseudo)` dans `writeShopEntries`) : l'écran doit afficher ce que ce
  joueur-là paiera, pas un tarif théorique. Le message d'achat détaille la part de taxe.
- **Marge de rachat** : `RATIO_RACHAT = 0.55` — le serveur rachète à 55% de son prix de vente.
  **Surcharge admin (1.5.0)** : `ShopThresholds.Entry.prixRachat` (0 = automatique), réglable
  par item depuis `/production` (`ACTION_SET_RACHAT`).
  ⚠ `getBuybackPrice()` **plafonne toujours le rachat au prix de vente courant**. Le prix de
  vente bougeant en permanence (4 facteurs), un rachat fixe finirait tôt ou tard au-dessus :
  acheter puis revendre deviendrait rentable en boucle. Le message de confirmation prévient
  l'admin quand sa valeur a été ramenée au plafond.
  Sans cette marge, acheter puis revendre serait neutre et toute variation de prix
  transformerait le shop en machine à shards.
- ⚠ **`ServerShopActions.sell()` enregistre le rachat AVANT de calculer le prix.**
  L'ordre inverse rendait l'aller-retour achat/revente rentable : l'achat faisait monter
  le prix, et la revente était payée à ce prix gonflé par l'achat du joueur lui-même.
  Au-delà de +82 % — les facteurs peuvent doubler — la marge de 55 % ne suffisait plus et
  la boucle imprimait des shards (50 000 → millions en quelques minutes).
  En enregistrant d'abord, le vendeur encaisse son propre impact : un aller-retour revient
  toujours à payer `P` puis récupérer `0,55 × P`, quels que soient les multiplicateurs.
  **Ne jamais remettre le calcul du prix avant `recordPurchase`.**
- Le serveur ne rachète **que les piles vierges** (ni NBT, ni dégâts) : impossible d'évaluer
  équitablement un objet enchanté ou abîmé.
- L'argent d'achat va sur `$Serveur` ; le rachat le déduit via `forceDeduct` (compte système
  exclu des totaux, il peut passer négatif — c'est un puits comptable, pas une trésorerie).

## Vente rapide (2.3.0)

Demande de Sacha : écouler de grandes quantités sans passer par la fenêtre de quantité
article par article. Deux moyens, qui passent tous deux par `ServerShopActions.encaisser()`
— le seul endroit qui fait bouger le prix puis paie (rachat enregistré **avant** le calcul
du prix, voir plus haut : ne pas dupliquer cette séquence ailleurs).

### « Tout vendre » dans le Shop (onglet Vendre)
- **Par ligne** : un bouton vend tout le stock de l'article en un clic, sans fenêtre
  (`ACTION_SELL` avec la quantité en stock). Le bouton « Vendre » garde la fenêtre de quantité.
- **Général** : à droite de la recherche, avec confirmation qui liste les plus gros montants
  (`ACTION_SELL_ALL` → `vendreTout()`). Masqué pendant une recherche : il vend **tout
  l'inventaire**, pas ce que le filtre laisse voir.
- Les montants affichés sont des **estimations** (« ≈ ») : le vendeur encaisse son propre
  impact sur le prix, donc le total réel est plus bas sur un gros volume.
- L'écran relit l'inventaire à chaque tick tant que l'onglet Vendre est affiché.

### Module de vente pour sacs à dos (`sac/ModuleVenteItem`)
Amélioration de **Sophisticated Backpacks** (`nouvelle-terre-bridge:module_vente`), fabriquée
à l'établi comme les autres (base de module + bloc d'émeraude, or, entonnoir, redstone). Le
sac qui la porte revend seul, toutes les 5 s, tout ce qu'il contient de rachetable
(`idVendable` : pile vierge **et** article au catalogue), au profit du joueur qui le porte.
- **Commission de 10 %** (`ServerShopActions.COMMISSION_SAC`) sur le prix de rachat.
- ⚠ **Seul un sac porté par un joueur vend** : `tick()` reçoit un porteur nul pour un sac
  posé, et ne fait rien. À conserver — un sac posé sous une ferme, alimenté par des
  entonnoirs, imprimerait des shards sans personne.
- Pas de filtre : tout ce qui est rachetable part. Un filtre demanderait un onglet de
  réglages (conteneur + écran côté Sophisticated Core) — non fait. L'interrupteur du module
  permet de l'éteindre.
- Un seul module par sac (conflit déclaré dans l'item).
- **Où le trouver** (demande de Sacha, 16/11 : « galère de trouver les items de Nouvelle
  Terre ») : le module est rangé dans l'onglet créatif **du mod de sacs**, avec les autres
  modules, et tous les objets du mod ont leur propre onglet « Nouvelle Terre »
  (`NouvelleTerreBridge.ONGLETS`). Tout nouvel objet du mod doit y être ajouté.
- ⚠ **L'étiquette `sophisticatedbackpacks:upgrade` est obligatoire** : le sac refuse dans
  ses emplacements de module tout objet qui ne la porte pas, même s'il implémente bien
  l'interface des modules (`BackpackWrapper$1.isItemValid`). Notre module y est ajouté par
  `data/sophisticatedbackpacks/tags/item/upgrade.json` (`required: false`, pour ne rien
  casser sans le mod de sacs). Sans elle, le module se fabrique mais ne se pose pas —
  constaté en jeu le 16/11.
- Historique `/bank` : une seule ligne cumulée (`TransactionLog.cumuler`), sinon les ventes
  répétées chasseraient tout le reste.
- **Dépendance facultative** : `compileOnly` sur Sophisticated Core, pris sur le Maven de
  Modrinth (version du pack). `sac/SacIntegration` est la seule classe que le reste du mod
  référence, et `enregistrer()` n'est appelé que si `sophisticatedcore` est chargé — le mod
  démarre sans. Si le pack change de version majeure de Sophisticated Core, mettre à jour
  la version dans `build.gradle`.
- Le modèle superpose le fond de module **du mod de sacs** (référencé, pas copié) et notre
  losange or. Sans Sophisticated Backpacks, ni l'objet ni la recette n'existent.

## Tunnel vocal (2.4.0, package `vocal`)

Demande de Sacha (29/11), en vue de l'hébergement local : pouvoir faire parler les joueurs
sur **Simple Voice Chat** sans ouvrir son port (24454 UDP), en faisant passer la voix par la
connexion du jeu (port 25565, TCP).

- **Deux réglages distincts** (Sacha, 29/11 — ne pas les confondre) :
  - l'**addon** lui-même : option `tunnelVocal` de `config/nouvelle-terre-bridge.json`,
    **activée par défaut** (« quelqu'un qui met l'addon dans son serveur, c'est pas pour qu'il
    soit désactivé »). À `false` : pas de `/vocal`, pas de canal, pas de socket. Absente d'un
    fichier existant = activée. Lue au lancement (`VocalIntegration.init`, **après** `ModConfig.charger()`).
    Quand le tunnel deviendra un addon séparé, l'option ira dans sa propre config.
  - le **mode** : `udp` par défaut, comme Simple Voice Chat sans addon. Il ne passe **jamais
    tout seul** en tcp : c'est un admin qui tape `/vocal tcp`.
- **Le but, pour Nouvelle Terre : tout en TCP** (Sacha, 29/11). À terme le serveur sera
  **uniquement en `/vocal tcp`** et le port UDP 24454 ne sera pas ouvert ; `/vocal udp` y
  couperait alors le vocal de tous. Le choix udp/tcp (et le défaut udp) n'existe que pour
  l'**addon public**, que Sacha veut publier pour tous les serveurs Simple Voice Chat. Les
  tests actuels se font chez MineStrator, où le port UDP est encore ouvert.
- **C'est le serveur qui choisit le mode, pour tout le monde** (décision de Sacha) : sans port du
  vocal ouvert, personne ne peut parler en UDP, un choix par joueur n'a donc pas de sens.
  - `/vocal` (op 4, comme `/nt-maintenance`) : mode en cours, et celui du prochain démarrage.
  - `/vocal udp` : port du vocal, à ouvrir sur la box. **Mode par défaut.**
  - `/vocal tcp` : par la connexion du jeu, aucun port en plus.
  - Gardé dans `nouvelle-terre-vocal.json` à la racine du serveur (`ModeVocal`, écriture
    atomique), appliqué au **prochain redémarrage** : le canal du tunnel se déclare au
    chargement du mod, et chaque client doit de toute façon reconnecter son vocal.
  - Les joueurs ne tapent rien : leur jeu suit le mode du serveur.
  ⚠ Les messages décrivent le mode tcp comme « parler sans ouvrir de port », **pas** comme un
  secours « si le vocal ne marche pas chez toi » — Sacha a refusé cette formulation.
- **En udp, le mod ne se branche pas du tout** sur Simple Voice Chat (comportement d'origine strict).
  ⚠ En tcp, le transport de **toute** la voix passe par `SocketServeurMixte`, UDP compris (pour les
  clients plus anciens) : un bug y couperait le vocal de tous. La partie UDP est le socket d'origine
  de Simple Voice Chat (`VoicechatSocketImpl`, instancié par réflexion — classe hors API), le mixte
  ne fait que fusionner deux files de lecture et aiguiller l'envoi. Repli sur `SocketUdp` si la
  classe change. Retour arrière : `/vocal udp` puis redémarrer.
- **API utilisée** : `VoicechatServerStartingEvent.setSocketImplementation` et
  `ClientVoicechatInitializationEvent.setSocketImplementation` (API `voicechat-api` 2.6.20,
  `compileOnly`, dépôt `maven.maxhenkel.de`). `PluginVocal` est découvert par Simple Voice Chat
  via `@ForgeVoicechatPlugin`. Si un autre addon a déjà remplacé le transport, on n'y touche pas.
- **Garde-fous contre un client modifié** (ajoutés après relecture sécurité, 29/11) :
  paquet ≤ **4 096 octets** (`VocalIntegration.TAILLE_MAX`, = tampon UDP de Simple Voice Chat ;
  le codec du canal saute un paquet trop gros sans le copier), **150 paquets/s par joueur**
  (`TunnelServeur.PAQUETS_PAR_SECONDE`, surplus jeté), files bornées à 1 024 paquets. Sans eux,
  un client pouvait faire allouer plusieurs Mo par paquet ou noyer la file commune (UDP compris).
  ⚠ Ne pas les retirer, ne pas remonter la taille sans vérifier celle du tampon de Simple Voice Chat.
- **Document pour les admins d'un serveur hôte** : `docs/tunnel-vocal.md` (ce que ça touche,
  sécurité, limites, où lire le code). Rédigé pour un ami de Sacha qui héberge le serveur et
  ne fait pas confiance au code écrit par IA : le tenir à jour à chaque changement du tunnel,
  en restant honnête sur les limites.
- **Adresses fictives** (`TunnelServeur`) : Simple Voice Chat reconnaît un client à l'adresse de
  ses paquets et lui répond là. Un joueur en tunnel reçoit une adresse de la plage réservée
  240.0.0.0/4 ; l'aiguillage se fait **par la plage** et non par la table, pour qu'un paquet
  destiné à un joueur parti ne reparte pas en UDP. Table vidée à la déconnexion.
- **Canal `nouvelle-terre-bridge:vocal`** déclaré **à part de `NtNet`** et **facultatif**
  (`optional()`) : tous les canaux de `NtNet` sont obligatoires, et un canal obligatoire de plus
  aurait pu faire refuser les clients 2.3.1 par un serveur 2.4.0. Traité sur le **fil réseau**
  (`HandlerThread.NETWORK`) : sur le fil principal, chaque paquet attendrait le tick suivant.
- **Comment le client sait** : un serveur dédié ne déclare le canal qu'en mode tcp, le client le
  voit par `hasChannel`. Le client, lui, le déclare toujours. En solo, le serveur intégré le
  déclare donc toujours : c'est le `nouvelle-terre-vocal.json` du dossier du jeu qui fait foi.
- Un client 2.3.1 sur un serveur en tcp reste en UDP : il n'aura de vocal que si le port est ouvert.
- **Addon séparé, prévu à terme** (Sacha, 29/11) : le tunnel doit pouvoir sortir du mod pour
  servir dans un autre modpack. D'où les règles du package, à garder :
  - `vocal/` ne dépend du reste du mod que par `NtPayload` (codec d'octets bruts),
    `NouvelleTerreBridge.MOD_ID`/`LOGGER`/`config.isTunnelVocal()` et `util/FichierSur` — à remplacer par l'équivalent de
    l'addon, rien d'autre ;
  - aucune autre classe du mod ne cite `vocal/` hormis `VocalIntegration.init` (une ligne dans
    le constructeur du mod).
  ⚠ À l'extraction, l'**identifiant du canal changera** (`<addon>:vocal`) : client et serveur
  devront avoir le même composant (mod ou addon), sinon le client reste en UDP.

## Parchemin (1.3.0, écran refait en 2.2.3)
- Item `nouvelle-terre-bridge:parchemin` — terminal portatif, clic droit → `HubScreen`.
  Nom identique en fr_fr et en_us : « Parchemin » (traduire par « Scroll » cassait la DA RP).
- `HubScreen` : construit comme le Guide depuis la 2.2.3 — cadre, liste des 10 entrées à
  gauche, volet de détail à droite. **Survoler** une entrée la présente dans le volet (grande
  icône, commande, à quoi elle sert) ; **un clic l'ouvre**, sans étape intermédiaire.
  Les entrées portent une vraie icône d'objet : les symboles de la police ne faisaient que
  quelques pixels à l'écran, ce que Sacha a jugé « moche ».
  ⚠ Historique : DA « carte électronique » verte (retirée), puis grille de cartes à symboles
  (2.2.1, rejetée). Ne revenir ni à l'une ni à l'autre.
- Donné à la connexion et après un respawn (`donnerParcheminSiAbsent`), et récupérable
  gratuitement via le bandeau épinglé du Shop (`ACTION_CLAIM_PARCHEMIN`). **Non vendable.**
- Le jet du Parchemin est bloqué par un `ItemTossEvent` dans `NouvelleTerreBridge`
  (ancien `ParcheminDropMixin`) : touche « lâcher » **et** glisser hors de l'inventaire.
- Occupe un slot normal — un vrai slot supplémentaire exigerait de mixiner `PlayerInventory`
  et `PlayerScreenHandler` (sérialisation NBT comprise), risque de perte d'items jugé trop élevé.
- **`HubBackButton`** : flèche « ← » partagée, en tête de chaque écran, qui rouvre le hub
  côté client (aucune donnée serveur requise). Présente dans Hdv, Shop, Bank, Quetes,
  Production, Registre, Conflit, Wiki, LeBonCube et Location.
  Les écrans à onglets mémorisent `tabsStartX` au rendu au lieu de recalculer l'offset dans
  `mouseClicked` — le HDV avait déjà 4 px de dérive avant l'ajout de la flèche.

## Architecture LeBonCube (services entre joueurs, 1.5.0)

Petites annonces de **services** RP — ce qui ne se vend ni au HDV ni au Shop parce que
ça ne se livre pas en items : un stand pour un événement équestre, une prestation de
minage, un transport. Le HDV échange des objets, LeBonCube des engagements.

- Données : `leboncube.json` (`ServiceManager`) — annonces, commandes, notes.
- `ServiceAnnonce` : titre, description, image, prix, contact (Chat/Oral/Courrier),
  catégorie, date. `ServiceCommande` : le contrat, avec son fil de discussion.
- **Catégories créées par les joueurs** : pas de liste figée dans le code.
  `ServiceManager.categories()` les déduit des annonces **actives** — le premier qui
  propose du minage crée « Mineur », les suivants la retrouvent dans la liste, et une
  catégorie disparaît d'elle-même avec la dernière annonce qui l'utilisait.
  Le formulaire affiche les existantes en pastilles **plus** un champ libre ; la saisie
  libre prime sur la pastille sélectionnée. Côté client, `couleurCategorie()` dérive la
  teinte d'un **hachage du nom** : impossible d'associer des couleurs à l'avance à des
  catégories inconnues, et le hachage garantit la même teinte sur tous les clients.
- Le **titre et le prix sont recopiés** dans la commande : l'annonce peut être retirée
  ou modifiée ensuite, un contrat déjà conclu ne doit pas bouger sous les deux parties.

### Circuit de l'argent
À la commande, le client règle **le prix complet** :
- la moitié part immédiatement au prestataire (l'acompte — il commence à travailler) ;
- l'autre moitié est retenue par le compte système **`$Sequestre`**.

Le solde n'est libéré qu'à la **double validation** (le prestataire déclare terminé,
puis le client valide). ⚠ Retenir le solde dès la commande est indispensable : sinon un
client fauché au moment de valider bloquerait une prestation déjà réalisée.

- **Annulation** : chacun peut la demander ; quand les deux l'ont fait, le client est
  remboursé **intégralement, acompte compris** — le prestataire y consent en acceptant.
  Le remboursement de l'acompte passe par `forceDeduct` : le prestataire a pu le dépenser
  entre-temps, ça ne doit pas bloquer le remboursement.
- **Arbitrage op** (`/server-admin`) : rembourser le client, ou payer le prestataire.
- **Taxe de publication** : `max(5, prix/50)` versée à `$Serveur`, prélevée à la
  publication pour décourager les annonces jetables.

### Images (`ServiceImages` + `RemoteImage`)
**Aucune restriction** : n'importe quelle URL http(s) est acceptée, quel que soit l'hébergeur
et le format. Deux versions précédentes filtraient les hôtes puis les extensions et bloquaient
trop de liens légitimes. Les formats que le décodeur du jeu ne lit pas (vidéo, WebP) sont
publiés mais n'affichent rien — l'écran retombe sur sa vignette de repli.
⚠ Contrepartie connue : une annonce est vue par tous, et chaque client télécharge l'URL
qu'elle contient — une annonce pointant vers un serveur maison permet donc de relever l'IP
des curieux. **Ne pas resserrer sans que ce soit demandé.**

⚠ `ServiceImages.verifier()` fait un **découpage manuel** de l'URL, surtout pas
`java.net.URI` : celui-ci lève une exception au moindre caractère non encodé, et un lien
Discord vers « Capture d'écran.png » en contient (apostrophe, accents, espaces). Le refus
était alors incompréhensible — seules les URL 100 % ASCII passaient.
La méthode renvoie le **motif** du refus, pas un booléen : le joueur doit savoir ce qui coince.

⚠ `RemoteImage` **réduit** les images trop grandes au lieu de les refuser. Une photo de
téléphone fait couramment 2160×2880 : l'ancien garde-fou (rejet au-delà de 2048 px) écartait
donc le cas d'usage le plus courant, sans rien dire. `resizeSubRectTo` la ramène à 512 px sur
le plus grand côté — une texture 2160×2880 en RGBA pèserait ~25 Mo par annonce.
L'affichage conserve les proportions : une photo portrait étirée dans un cadre paysage
devient méconnaissable.

⚠ `RemoteImage` envoie un **User-Agent de navigateur**. Le CDN de Discord répond `403` à un
agent inconnu : avec l'ancien `User-Agent: NouvelleTerreBridge`, *toutes* les images
échouaient silencieusement, y compris celles dont l'URL était parfaitement valide. Le code
HTTP est désormais journalisé en cas de refus.
Côté client, `RemoteImage` télécharge sur un pool de threads démon (jamais dans la boucle
de rendu), plafonne à 2 Mo, et enregistre la texture via `client.execute` — le gestionnaire
de textures n'accepte que le fil client. L'URL est **revalidée côté client** avant l'appel
réseau : la vérification serveur ne fait pas autorité pour ce que le client télécharge.

### Notes
Le client note le prestataire de 1 à 5 étoiles à la validation (facultatif). Stockées par
prestataire dans `leboncube.json`, la moyenne s'affiche sur ses annonces.

### Archives
Cliquer une prestation close ouvre son **dossier complet** : les deux parties, le prix et
l'acompte, les dates de commande et de clôture (avec l'année), l'avis et ses étoiles daté,
et **toute la conversation** en lecture seule.
⚠ Le bouton de chat disparaît quand la commande se clôt : sans cette vue, l'historique
existait toujours dans `leboncube.json` mais n'était plus consultable par les joueurs.
`termineeLe` est transmis au client uniquement pour cet écran.

## Architecture Location (objets loués entre joueurs, 2.1.0)

Un joueur fait louer un objet à un autre, contre un loyer par jour réel. Tout se fait
dans l'écran `LocationScreen` (Parchemin → Location, ou `/location`) : proposer, louer,
rendre, récupérer. Données : `locations.json` (`location/LocationManager`).

### Parcours
- **Proposer** : le propriétaire choisit un objet de son inventaire, un loyer par jour et
  une caution (au moins un jour de loyer). L'objet quitte son inventaire et vit dans
  l'offre, comme une annonce du HDV.
- **Louer** : le locataire paie le premier jour (versé au propriétaire) et la caution
  (retenue sur `$Sequestre`, le même compte que LeBonCube). Il reçoit l'objet **étiqueté**.
- **Chaque jour** : le loyer est prélevé tout seul (`tick`, une fois par minute).
- **Rendre** : depuis l'écran, l'objet étant dans l'inventaire. La caution est rendue,
  l'objet part dans les « retours » du propriétaire, qui le **récupère depuis l'écran**.
- **Résilier** (propriétaire) : plus de loyer dû, l'objet se verrouille à la fin du jour
  déjà payé et doit être rendu.
- **Perdu** (locataire) : objet cassé ou introuvable, la caution part au propriétaire.

### Le verrou
L'étiquette est une clé `nt_location` (numéro du contrat) dans le composant `custom_data`
de la pile : elle suit l'objet partout, inventaire, coffre ou sol.
`LocationManager.estVerrouille()` est vrai dès que le contrat n'est plus à jour (loyer
impayé, résilié arrivé à terme, perdu, ou contrat inconnu). `LocationVerrou` annule alors
toute action faite avec l'objet : clic droit (objet, bloc, entité), clic gauche sur bloc,
attaque, casse de bloc. Une armure ou un objet en main secondaire verrouillé est retiré
de son emplacement toutes les deux secondes — il protégerait sinon sans qu'aucun clic ne
passe par les events.

Impayé : l'objet se verrouille aussitôt. Le prélèvement est retenté chaque minute, et le
verrou saute dès qu'il passe. Après **24 h** (`GRACE_MS`), l'objet est repris dans
l'inventaire du locataire s'il est connecté et l'a sur lui ; un jour de loyer est retenu
sur la caution. Après **7 jours** (`ABANDON_MS`) sans avoir pu le reprendre, la caution
part au propriétaire et le contrat passe « perdu » — il est **conservé**, pour que l'objet
retourne à son propriétaire s'il réapparaît dans l'inventaire de n'importe quel joueur.

⚠ **La caution existe parce que le verrou ne peut pas tout couvrir** : un objet d'un autre
mod peut avoir ses propres actions hors de ces events, et un objet caché dans un coffre
ne peut pas être repris. Ne pas rendre la caution facultative.

### Pourquoi l'objet rendu est l'objet réel
`cloreAvecRetour()` rend la pile **telle qu'elle est**, nettoyée de son étiquette et des
deux lignes de description ajoutées à la location — et non une copie de l'original.
⚠ Reconstituer l'original ouvrait une duplication : louer un contenant, le vider, le
« rendre » plein. D'où trois règles qui vont ensemble :
- seuls les objets **non empilables** se louent, et un contenant ou un sac garni est refusé ;
- **enclume et meule refusent tout objet loué**, même à jour (sinon désenchantement contre
  de l'XP, ou fusion dans un autre objet avant de rendre) ;
- un objet loué ne peut pas être mis en vente au HDV (le Shop Serveur le refusait déjà :
  il ne rachète que les piles vierges).
L'usure reste normale : un outil loué revient abîmé — **sauf s'il a Raccommodage** (Mending). Il se répare alors en jouant, donc `rendre()` le refuse tant qu'il est plus usé qu'au départ (`Contrat.degatsDepart`, relevé à la location). Une reprise forcée après impayé le prend tel quel : exiger une réparation bloquerait le retour au propriétaire.
L'usure de départ est aussi recopiée sur la pile (`nt_location_usure`) : le client affiche ainsi l'objectif sans aller-retour réseau — deux lignes dans l'infobulle de l'objet partout en jeu (`ItemTooltipEvent` → `LocationScreen.infobulle`) et une barre avec repère dans « Mes locations ». `LocationManager.reparation()` fait le calcul pour les deux, et n'affiche jamais 100 % tant qu'il manque un point.

### Réseau
`LocationNetworking` : `LOC_OPEN` / `LOC_ACTION` / `LOC_RESULT`, format détaillé dans le
fichier. `LOC_ACTION` porte toujours `(action, id, prix, caution)`. Les durées sont
envoyées en **temps restant**, pas en date : les horloges client et serveur ne concordent
pas forcément.

## Architecture /server-admin (1.5.0)
Écran de monitoring réservé au **niveau op 4** (`ServiceNetworkHandler.NIVEAU_ADMIN`) :
trésorerie `$Serveur`, argent retenu en `$Sequestre`, masse monétaire, solde médian,
inflation appliquée aux prix du shop, volumes d'annonces, et **litiges à arbitrer**.
Le niveau maximum est volontaire : l'écran expose toute l'économie et déplace de l'argent
entre joueurs.

## Architecture crédits
- Crédits + propositions : `nouvelle-terre-credits.json` sur le serveur (`LoanManager.java`, clés `loans` + `requests`)
- **Flux sur proposition** : le **prêteur** propose un crédit (emprunteur, montant, durée, pénalité ◆/j)
  via `/bank` → Crédits → "Proposer un credit". Aucun fonds transféré à ce stade.
- L'emprunteur est notifié en chat (s'il est en ligne) et voit la proposition dans `/bank` → Crédits
  ("ON VOUS PROPOSE UN CREDIT") avec boutons Accepter / Refuser
- **Accepter** (`ACTION_LOAN_ACCEPT`, côté emprunteur) : crédit créé + montant transféré prêteur → emprunteur
- **Refuser/Annuler** (`ACTION_LOAN_DECLINE`) : l'emprunteur refuse OU le prêteur annule sa proposition
- Une seule proposition en attente par paire emprunteur/prêteur
- Pénalités automatiques : vérifiées toutes les minutes (1200 ticks), appliquées chaque jour de retard
- Pénalité jour N = `penaltyBase + (N-1) * 5` ◆ — la hausse de 5 ◆/j est imposée par le serveur
  (`Loan.HAUSSE_PENALITE`), elle ne vient plus du paquet
- `LocalEconomy.forceDeduct()` permet de passer en solde négatif pour les pénalités
- Remboursement : l'emprunteur renvoie le principal au prêteur via `/bank`
- Pardon ("Effacer la dette") : le prêteur peut annuler un crédit sans remboursement

## Architecture noms RP (personnages)
- Cache serveur : `NouvelleTerreBridge.nomsRP` — `ConcurrentHashMap<String, String>` uuid→nom_rp
- Peuplé à la connexion via `EventDispatcher.fetchNomRP(uuid, server, callback)`
- Endpoint bot : `GET {base}/joueur/{uuid}?secret=...` → `{ "nom_rp": "Jean Dupont" }`
- Si 404 ou pas de personnage confirmé : le cache reste vide, pseudo MC utilisé partout
- À la déconnexion : entrée supprimée du cache
- **Tab list** : **scoreboard team** côté serveur — `"nt_" + uuid[0..8]`, prefix=`"§fNomRP §8(§7"`, suffix=`"§8)"`.
  Minecraft affiche nativement `NomRP (pseudo)`. Créée après `fetchNomRP`, supprimée à la déconnexion.
  `PlayerListEntry.displayName` reste null → Minecraft utilise le team prefix/suffix. ✓
- **Chat** : `ServerChatEvent` (NeoForge) — annule le message signé, rebroadcast
  `§8<§fNomRP§8> §fcontenu` comme message système
- **Registre** : `EventDispatcher.fetchPersonnages()` → `GET {base}/personnages?secret=...`
  → `[{ "nom_rp": "...", "pseudo_mc": "...", "en_ligne": bool/int/string }]`
  Tri : en ligne en premier (point vert), puis alphabétique

---

## Commandes in-game
| Commande | Description |
|---|---|
| `/economie bourse` | Solde du joueur (redondant avec le HUD, conservé pour admin/debug) |
| `/economie admin give/take/check <joueur>` | Admin (op 2) |
| `/hdv` | Ouvre le GUI Marché |
| `/bank` | Ouvre le GUI Banque |
| `/pay <joueur> <montant>` | Virement rapide en chat (autocomplete joueurs connus, retour par toast) |
| `/discord` | Lier compte Minecraft ↔ Discord |
| `/conflit` | Ouvre le GUI Conflit RP (liste joueurs en ligne + raison → alerte Discord) |
| `/evenement <message>` | Narration (op only) |
| `/quetes` | Ouvre le GUI Quêtes |
| `/quetes refresh` | Recharge quetes-templates.json (op 2) |
| `/quetes reset` | Réinitialise toute la progression (op 2) |
| `/registre` | Ouvre le GUI Registre des personnages |
| `/production` | Ouvre le GUI Production naturelle (tous les joueurs ; boutons admin si op 2, pas de sous-commandes) |
| `/shop` | Ouvre le GUI Shop Serveur (achat / revente) |
| `/wiki` | Ouvre le Guide du serveur |
| `/leboncube` | Ouvre LeBonCube — annonces de services entre joueurs |
| `/location` | Ouvre la location d'objets entre joueurs |
| `/server-admin` | Monitoring économique + arbitrage des litiges (op 4 uniquement) |
| `/nt-sauvegarde` | Liste les copies de l'économie ; `restaurer <fichier>` revient en arrière (op 4) |
| `/nt-maintenance [on [msg] \| off]` | Ferme le serveur aux non-op, état persistant (op 4) |
| `/vocal [udp \| tcp]` | Transport du vocal pour tout le serveur, au prochain redémarrage (op 4) |

> Toutes les opérations marché (vendre, acheter, retirer) se font **uniquement via `/hdv`**.
> Virements, crédits et historique se gèrent via `/bank`.
> `/meteors` (mod Apocalyptic Meteors) est réservée aux op par ce mod — voir « Durcissement 2.0.1 ».

---

## Structure des fichiers Java
```
NouvelleTerreBridge.java       → Point d'entrée serveur : init config, events, commands, networking
                                 + nomsRP : ConcurrentHashMap<String,String> (cache uuid→nom_rp partagé)
NouvelleTerreBridgeClient.java → Point d'entrée client : récepteurs packets, init HUD
                                 + récepteur REGISTRE_OPEN → ouvre RegistreScreen
MaintenanceMode.java           → État du mode maintenance (nouvelle-terre-maintenance.json)
                                 estActif() / activer(msg) / desactiver(), persisté
ModConfig.java                 → Config serveur (config/nouvelle-terre-bridge.json)
                                 Champs : botUrl, sharedSecret, activerEvenementServeur/Joueur, delaiVideFileAttente

commands/
  EconomieCommand.java     → /economie bourse + admin give/take/check + constantes SEP_* + fmt()
  HdvCommand.java          → /hdv : envoie HDV_OPEN au client (`NtNet.versClient`)
  BankCommand.java         → /bank : envoie BANK_OPEN au client
  LierCommand.java         → /discord — liaison compte Minecraft ↔ Discord
  ConflitCommand.java      → /conflit : envoie CONFLIT_OPEN (liste joueurs en ligne) → GUI client
  EventNarratifCommand.java → /evenement — narration (op only)
  QuetesCommand.java       → /quetes (ouvre GUI via QUEST_OPEN), /quetes refresh, /quetes reset
  RegistreCommand.java     → /registre : appelle fetchPersonnages, envoie REGISTRE_OPEN au client
                             en_ligne recalculé depuis server.getPlayerManager() (la DB bot peut être désync)
  ProductionCommand.java   → /production (ouvre GUI via PROD_OPEN, tous joueurs — GUI only, pas de sous-commandes)
  ShopCommand.java         → /shop : envoie SHOP_OPEN au client (Shop Serveur)
  SauvegardeCommand.java   → /nt-sauvegarde : liste et restaure les copies de l'économie (op 4)
  MaintenanceCommand.java  → /nt-maintenance on|off : bascule l'état + expulse les non-op (op 4)

economy/
  LocalEconomy.java        → Singleton shards.json
                             API : getBalance/addShards/removeShards/forceDeduct/transfer/estConnu/getSoldesKeys
                             + masseMonetaire() / nombreJoueursConnus() / soldeMedian()
                             (comptes système `$…` exclus) — servent aux prix dynamiques et à
                             la répartition des richesses.
                             ⚠ **`addShards(pseudo, montant, raison)` exige une raison** depuis
                             la 1.4.2. Avant, la méthode journalisait un « Récompense » générique
                             *en plus* du log de l'appelant : chaque gain apparaissait **en
                             double** dans /bank, dont une ligne sans provenance.
                             `depositShards` ne journalise plus du tout — l'appelant le fait.
  TransactionLog.java      → In-memory 50 dernières transactions/joueur (non persisté, reset au restart)
                             Types : BUY/SELL/TRANSFER_IN/TRANSFER_OUT/REWARD/LOAN_OUT/LOAN_IN/LOAN_REPAY_OUT/LOAN_REPAY_IN/LOAN_PENALTY
  KillRewards.java         → Récompenses ◆ par kill mob (map Class → shards)
  PlaytimeTracker.java     → Récompense +5 ◆ / 30 min de jeu + getTicksUntilReward
  RecurringTransfer.java   → POJO virement récurrent (id, from, to, amount, intervalTicks, ticksSince)
  RecurringTransferManager.java → Singleton nouvelle-terre-virements.json, tick-based
  Loan.java                → POJO crédit (id, lender, borrower, principal, dueTimestamp, penaltyBase,
                             penaltyIncrease, daysOverdue, totalPenalty, repaid, lastPenaltyMs)
  LoanManager.java         → Singleton nouvelle-terre-credits.json, check pénalités toutes les 1200 ticks
  Quest.java               → POJO quête (id, type, target, quantity, rewardType/Shards/Item/Xp, tags, label, expiresAt)
  QuestGenerator.java      → Pool de ~70 templates (KILL/HARVEST/DELIVERY × FACILE/MOYEN/DIFFICILE/LÉGENDAIRE)
                             **Cibles 100 % vanilla (1.4.0)** : les 2 templates cottonmod
                             (`cottonmod:cotton`, `cottonmod:bandage`) ont été remplacés par
                             `minecraft:clay_ball` et `minecraft:golden_carrot`. Une quête ne doit
                             jamais dépendre d'un mod : un joueur sans le mod ne peut pas la finir.
                             ⚠ N'introduire aucun identifiant hors `minecraft:` dans ce pool.
                             + generateDailies() (3 journalières : 1 par difficulté, expirent à minuit)
                             + generateCommunity() (pool dédié de 10 objectifs serveur)
                             + nextMidnightMs() (epoch du prochain minuit, heure locale serveur)
  QuestManager.java        → Singleton quetes.json (players + globalGroup + dailySolo + community + dailyDate)
                             API : load/reset, accept/claim/cancel, collectReward/cancelPending,
                             onMobKilled/onItemHarvested (avec MinecraftServer), tick(server)
                             - **Auto-claim** : quête KILL/HARVEST à 100 % → récompense immédiate
                               (SHARDS versés direct + msg chat ; ITEM → pendingRewards "À Réclamer")
                             - **Rollover journalier** : tick vérifie chaque minute si la date a changé (00h réel)
                               → deliverAllPending (items donnés si place, sinon convertis en shards créés,
                               valeur = prix shop auto × qté), retire les journalières expirées, régénère
                               dailySolo + community, broadcast serveur
                             - **Quête communautaire** : progression globale sans acceptation, contributors
                               map name→contribution, à l'objectif : +reward ◆ créés pour CHAQUE contributeur
  DailyBonusTracker.java   → Bonus quotidien +25 ◆ créés à la première connexion de chaque jour réel
                             Persistance nouvelle-terre-bonus.json (pseudo → date), hook dans PlayerEvents.JOIN
  ShopThresholds.java      → Singleton seuils-shop.json — seuils de déblocage + prix de base
                             Entry : seuil (production avant mise en vente), prix (◆/unité), quantité (lot)
                             PRIX_REFERENCE : table explicite ◆/unité, fait autorité (la rareté
                             vanilla ne reflète pas la valeur — diamant/netherite sont COMMON).
                             Rareté = repli seulement. Admins peuvent surcharger via le JSON.
                             **Migration (1.3.2)** : Entry.versionPrix + constante VERSION_PRIX.
                             load() → migrerPrix() réapplique PRIX_REFERENCE aux entrées d'une
                             révision antérieure, **sans toucher production.json**. Incrémenter
                             VERSION_PRIX à chaque révision de la table. Une entrée déjà à jour
                             est laissée intacte → les surcharges admin survivent.
                             ⚠ Ne jamais conseiller /production → Reset pour changer les prix :
                             il efface aussi les compteurs de production des joueurs.
                             **Gestion par item (1.4.0)** : `setPrix()` (marque l'entrée à
                             VERSION_PRIX, sinon migrerPrix() écraserait la correction admin
                             au prochain démarrage), `toggleDesactive()`, `supprimer()`.
                             `Entry.desactive` = retiré du catalogue **sans** perdre le compteur
                             de production ni le prix — distinct d'une suppression, l'item peut
                             être remis en vente sans que les joueurs perdent leur progression.
  ServerShopPriceManager.java → Singleton server-shop-prices.json — prix dynamiques du shop
                             Flux net = unitsSold − unitsBought ; vendre fait monter, racheter baisser
                             API : getPrice(), getBuybackPrice(), recordSale(), recordPurchase(), reset()
                             load() → resyncBasePrices() : basePrice est une copie figée de
                             ShopThresholds, à réaligner sinon une révision des prix resterait
                             sans effet sur tout item déjà échangé. Le flux net est préservé.
                             ⚠ Doit être chargé APRÈS ShopThresholds (ordre dans onInitialize).
  ServerShopActions.java   → Achat/revente auprès de $Serveur, marge de rachat 55 %
                             estDebloque() : seuil de production atteint ET entrée non désactivée
                             (`Entry.desactive`), revalidé serveur. Fait aussi autorité pour le
                             statut « en vente » affiché par /production.
                             Ne rachète que les piles vierges (ni NBT, ni dégâts)

item/
  ShardItem.java           → Item monnaie physique "Shard ◆" (1 = 1 ◆). use() côté serveur :
                             depositShards(tout le stack) + actionbar + sendBalanceToPlayer.
  ParcheminItem.java       → Terminal portatif. use() → HUB_OPEN (ouvre HubScreen).
                             maxCount(1), fireproof, non jetable, redonné à la connexion/respawn.
                             Enregistré dans NouvelleTerreBridge (SHARD, id "shard", Rarity.UNCOMMON)

events/
  PlayerEvents.java        → JOIN / LEAVE — dispatch bot, nom RP, chat RP, balance sync
                             - PLAYER_JOIN inclut balance (resync shards bot)
                             - fetchNomRP → nomsRP cache + équipe de scoreboard `nt_…` (préfixe = nom RP)
                             - ServerChatEvent → annule le message signé + rebroadcast <NomRP> msg
                             - PLAYER_LEAVE → retire du cache + message départ RP
  ServerEvents.java        → SERVER_START / SERVER_STOP / MARKET_SYNC 3s après démarrage

http/
  EventDispatcher.java     → HTTP async vers bot Railway, file d'attente offline
                             + fetchNomRP() : GET /joueur/{uuid}?secret=... → nom_rp
                             + fetchPersonnages() : GET /personnages?secret=... → liste personnages
                             Secret URL-encodé (URLEncoder.encode) pour éviter les chars spéciaux dans l'URI
  EventQueue.java          → Persistance JSON de la file d'attente

mixin/                           ← 3 mixins seulement, le reste passe par des events NeoForge
  PlayerManagerMixin.java          → @Inject PlayerList.canPlayerLogin HEAD → refuse les non-op
                                     quand le mode maintenance est actif (même porte que la whitelist)
  ServerPlayerEntityMixin.java     → @Inject getTabListDisplayName HEAD → "§fNomRP §8(§7pseudo§8)"
                                     depuis NouvelleTerreBridge.nomsRP (tab list côté serveur)
  AbstractClientPlayerEntityMixin.java → (CLIENT) nom RP au-dessus de la tête
  Convertis en events : pose de bloc (PlacedBlockTracker), craft et décompactage,
  morts de joueurs, détection F3, lâcher du Parchemin.

util/
  FichierSur.java          → Écriture atomique des JSON (fichier temporaire + renommage)
  FilsDaemon.java          → Fabrique de fils daemon nommés et arrêt borné d'un executor (2.4.2)
  SauvegardeDifferee.java  → Regroupe les écritures des fichiers modifiés à haute fréquence
                             (production, quêtes, virements) : au plus une toutes les 5 s

sac/                             ← Module de vente pour sacs à dos — voir « Vente rapide »
  SacIntegration.java      → Enregistre le module si Sophisticated Core est présent ;
                             seule classe du package que le reste du mod peut citer
  ModuleVenteItem.java     → L'amélioration et son `Wrapper` (vente toutes les 5 s, sac porté)

vocal/                           ← Tunnel vocal Simple Voice Chat — voir « Tunnel vocal »
  VocalIntegration.java    → Canal facultatif `vocal`, commande, listeners ; seule classe que le reste
                             du mod cite (aucun type de Simple Voice Chat)
  ModeVocal.java           → Mode du serveur (nouvelle-terre-vocal.json), lu au lancement
  PluginVocal.java         → @ForgeVoicechatPlugin : branche le socket serveur en mode tcp
  PluginVocalClient.java   → (CLIENT) socket tunnel si le serveur est en tcp
  SocketServeurMixte.java  → UDP d'origine + paquets du tunnel, aiguillage par adresse
  SocketUdp.java           → Socket UDP de secours si celui de Simple Voice Chat est introuvable
  TunnelServeur.java       → Adresses fictives 240.0.0.0/4 ↔ joueurs, envoi par la connexion
  TunnelClient.java        → (CLIENT) envoi/réception, serveur en tcp ou non
  SocketClientTunnel.java  → (CLIENT) socket donné à Simple Voice Chat en mode « tcp »
  CommandeVocal.java       → /vocal, /vocal udp, /vocal tcp (op 4, tout le serveur)

location/                        ← Location d'objets — voir « Architecture Location »
  LocationManager.java     → Singleton locations.json : offres, contrats, retours, étiquette
                             `nt_location`, loyers et reprises (`tick`, une fois par minute)
  LocationVerrou.java      → Events qui rendent inutilisable un objet dont le contrat n'est
                             plus à jour ; enclume et meule refusées à tout objet loué
  LocationReseau.java      → Récepteur LOC_ACTION, ouverture de l'écran, commande /location

service/                         ← LeBonCube — voir « Architecture LeBonCube »
  ServiceManager.java      → Singleton leboncube.json ; porte le compte `$Sequestre`
  ServiceNetworkHandler.java → Récepteurs LeBonCube et /server-admin ; `NIVEAU_ADMIN` = op 4

network/
  HdvNetworking.java       → Canaux : HDV_OPEN / HDV_ACTION / HDV_RESULT / NT_VERSION / NT_BALANCE
                             Actions : ACTION_BUY(0) / ACTION_SELL(1) / ACTION_WITHDRAW(2)
  BankNetworking.java      → Canaux : BANK_OPEN / BANK_ACTION / BANK_RESULT / BANK_REQUEST
                             Actions : LOAN_REQUEST(0) / LOAN_REPAY(1) / LOAN_FORGIVE(2) /
                                       TRANSFER(3) / RECURRING_CREATE(4) / RECURRING_CANCEL(5) /
                                       LOAN_ACCEPT(6) / LOAN_DECLINE(7) / WITHDRAW_SHARDS(8) /
                                       DEPOSIT_SHARDS(9)
                             DEPOSIT_SHARDS (1.4.0) : `int amount` (0 = tout). Comptage et retrait
                             dans `server.execute` — l'inventaire n'est pas thread-safe, et le
                             montant réellement déposable en dépend.
  QuestNetworking.java     → Canaux : QUEST_OPEN (S→C, ouvre GUI) / QUEST_ACTION (C→S) / QUEST_RESULT (S→C)
                             Actions : ACTION_ACCEPT(0) / ACTION_CLAIM(1)
  RegistreNetworking.java  → Canal : REGISTRE_OPEN (S→C, ouvre RegistreScreen)
  ProductionNetworking.java → Canaux : PROD_OPEN (S→C, ouvre GUI) / PROD_ACTION (C→S) / PROD_RESULT (S→C)
                             Actions (op only, revalidées serveur) : RESET(0) / RECHECK(1) / RELOAD(2)
                                       / SET_PRICE(3) / TOGGLE(4) / DELETE(5) / SET_RACHAT(6)
                                       / PURGE_MARCHE(7)
                             PURGE_MARCHE efface flux cumulés et demande récente. Nécessaire
                             après un exploit : le flux cumulé n'a **aucun amortissement** et
                             resterait au plafond pour toujours. Ne touche ni les soldes, ni
                             la production, ni les seuils. Sauvegarde avant effacement.
                             PROD_ACTION porte toujours (int action, string itemId, int valeur),
                             même quand l'action n'en a pas besoin : un format unique évite de
                             faire dépendre la lecture du buffer de la valeur de l'action.
  ConflitNetworking.java   → Canaux : CONFLIT_OPEN (S→C, liste joueurs) / CONFLIT_ACTION (C→S, cible+raison)
                             / CONFLIT_RESULT (S→C, ok+msg → toast NotificationHud, ferme le screen si ok)
  HubNetworking.java       → Canaux : HUB_OPEN (S→C, ouvre HubScreen) / HUB_ACTION (C→S)
                             Actions : HDV(0) BANK(1) QUETES(2) PRODUCTION(3) REGISTRE(4)
                                       CONFLIT(5) WIKI(6) SHOP(7) MARCHE(8) LOCATION(9)
  LocationNetworking.java  → Canaux : LOC_OPEN / LOC_ACTION / LOC_RESULT
                             Actions : PROPOSER(0) RETIRER(1) LOUER(2) RENDRE(3) PERDU(4)
                                       RESILIER(5) RECUPERER(6)
  NtNet.java / NtPayload.java → Routeur réseau commun. ⚠ Toute nouvelle classe `*Networking`
                             doit être ajoutée à `NtNet.precharger()`, sinon ses canaux ne
                             sont pas enregistrés auprès de NeoForge.
  ShopNetworking.java      → Canaux : SHOP_OPEN (S→C) / SHOP_ACTION (C→S) / SHOP_RESULT (S→C)
                             Actions : ACTION_BUY(0) / ACTION_SELL(1) / ACTION_CLAIM_PARCHEMIN(2)
                                       / ACTION_SELL_ALL(3)

client/                    ← côté client uniquement (chargé si `FMLEnvironment.dist.isClient()`)
  NumberInput.java         → **Champ numérique partagé** — prix, quantités, montants.
                             Saisie clavier (pavé numérique compris) + boutons **Min / Max**.
                             **1.4.2** : les paliers ±1/±32/±64 ont été retirés (inutiles dès
                             qu'on peut taper le nombre), et deux bugs corrigés :
                             - **Double chiffre** : le pavé numérique était traité dans
                               `keyPressed` (GLFW 320-329) **et** dans `charTyped`, donc taper
                               « 1 » écrivait « 11 » — champ inutilisable. Les chiffres passent
                               désormais uniquement par `charTyped` ; `keyPressed` ne garde que
                               retour arrière / suppr / entrée.
                             - **Valeur pré-remplie** : l'état interne est une `String` et non
                               un `int`, seul moyen de représenter un champ *vide* (0 étant une
                               valeur légitime). `clear()` vide, le placeholder s'affiche.
                             Bornes via `setBounds(min,max)`, position mémorisée au rendu
                             (`lastX/Y/W`) et relue par `mouseClicked`. Hauteur = `NumberInput.H`.
                             ⚠ L'écran hôte doit relayer `keyPressed`/`charTyped`, sinon la
                             frappe clavier ne marche pas.
  HdvScreen.java           → Screen marché : 4 onglets (Marché / Vendre / Mon Shop / Boutiques)
                             - **Marché** : annonces des joueurs uniquement
                             - **Vendre** : créer une annonce (variantes NBT distinctes)
                               Grille d'inventaire scrollable (1.3.3) — elle avait son propre
                               rendu, hors de la grille partagée, et était restée sans décalage :
                               le scissor masquait tout ce qui dépassait, donc inatteignable.
                               handleSellClick lit `hoveredSellItem` (positionné au rendu) au
                               lieu de recalculer les positions, qui se désynchronisaient.
                             - **Mon Shop** : gérer ses annonces (bouton Retirer)
                             - **Boutiques** : tri par vendeur. `shopSellers()` exclut `$Serveur`
                               et soi-même — la liste était gonflée par des entrées non cliquables.
                             **Affichage en liste (1.4.0)** : `renderListRows()` remplace la grille
                             de cards — icône à gauche, prix et bouton d'action à droite. Une ligne
                             par article, donc le scroll se compte en articles et non en rangées.
                             **Scrollbar (1.4.0)** : `renderScrollbar()` + `applyScrollFromMouse()`,
                             pouce **or opaque** et **draggable** (mouseDragged/mouseReleased).
                             L'ancienne barre était en `0x60FFFFFF` et non saisissable : la molette
                             marchait, mais rien ne signalait qu'il restait du contenu — d'où le
                             « scroll cassé » remonté par les joueurs.
                             Les boucles d'onglets itèrent sur `Tab.values()` : un tableau codé en
                             dur avait rendu un onglet ni dessiné ni cliquable.
                             Tooltip vanilla au survol (nom + enchantements) + ligne vendeur/prix
                             Chip solde haut-droit → BANK_REQUEST → ouvre BankScreen
                             Catégorie "Médical" : items medicalmod (coton, bandage, medkit, plantes...)
  ServerShopScreen.java    → Shop Serveur autonome : onglets Acheter / Vendre, **liste** (1.4.0,
                             même forme que le HDV), scrollbar or draggable, modal quantité avec
                             `NumberInput`, tendance de prix en clair sur la ligne
                             Bandeau Parchemin épinglé en tête de l'onglet Acheter (offert) —
                             la liste est décalée de BANNER_H pour ne pas passer dessous
  HubScreen.java           → Hub du Parchemin : liste des 10 entrées + volet de détail (voir « Parchemin »)
  LocationScreen.java      → Location : onglets Louer / Mes locations / Proposer, barre de
                             réparation, infobulle des objets loués (`infobulle()`)
  MarcheScreen.java        → LeBonCube
  WikiScreen.java          → Guide en jeu — à compléter à chaque nouvelle fonctionnalité joueur
  BankScreen.java          → Screen banque : 5 onglets (Compte / Economie / Classement / Credits / Virements)
                             **Compte (1.4.2)** : transactions en **deux colonnes** —
                             `estAvecJoueur(type)` sépare les échanges entre joueurs
                             (virements, crédits) des flux serveur (récompenses, shop, dépôts).
                             Mélangées, les récompenses automatiques noyaient les virements.
                             **Economie** : 4 cartes de statistiques (circulation, joueurs,
                             solde médian, solde moyen). L'histogramme des tranches de richesse
                             a été **retiré sur demande** en 1.5.0 — il n'apportait rien de
                             lisible à l'échelle du serveur. `WealthData.median()` reste utilisé.
                             **Classement (1.4.2)** : le scroll **n'existait pas** — toutes les
                             lignes étaient dessinées sans offset ni scissor, débordant hors du
                             panneau. Ajout scroll molette + scissor + scrollbar + barre de
                             recherche. Le rang affiché reste celui du classement complet même
                             en filtrant, sinon un joueur filtré se croirait premier.
  QuetesScreen.java        → Screen quêtes : PW_MAX=620 PH_MAX=440.
                             **Liste (1.4.2)** : une quête par ligne (ROW_H=46) au lieu d'une
                             grille de 3 cards — icône à gauche, objectif et progression au
                             centre, boutons à droite. Le scroll se compte donc en quêtes.
                             Helpers partagés `rowFrame()` / `rowButton()` ; `rowButton` renvoie
                             son bord gauche pour chaîner les boutons de droite à gauche.
                             Objectifs affichés avec le nom localisé de la cible (targetName(type,target) :
                             ENTITY_TYPE pour KILL, ITEM sinon) — plus de labels poétiques côté UI
  ProductionScreen.java    → Screen production : liste scrollable (icône + nom FR + compteur + barre + statut),
                             tri : en vente d'abord puis progression desc. Boutons admin (Rafraîchir/Recharger/Reset)
                             rendus uniquement si isOp (revalidé serveur). Reset = double-clic ("Confirmer ?" 3 s)
                             → remise à zéro complète : compteurs + seuils dynamiques + annonces auto.
                             PW_MAX=620 PH_MAX=460 ROW_H=40
                             **Recherche (1.4.0)** : champ en tête, filtre sur le nom FR ou l'identifiant.
                             Toutes les bornes de scroll lisent `filtered()`, pas `entries` — sinon
                             le scroll resterait calé sur la liste complète pendant un filtrage.
                             **Gestion du shop (1.4.0, op only)** : clic sur une ligne → modal avec
                             prix (`NumberInput`), Retirer/Remettre en vente, Supprimer (double-clic).
                             Les lignes mémorisent leur index dans `rowBtnBounds` au rendu ; le
                             recalculer au clic se désynchroniserait du scroll et du filtre.
                             ⚠ Le statut « en vente » vient désormais de `ServerShopActions.estDebloque()`.
                             Il lisait `MarketManager.hasAutoListing()`, mécanisme abandonné en 1.3.0
                             (les annonces `$Serveur` sont purgées et jamais recréées) : tous les items
                             s'affichaient donc comme non mis en vente.
  ConflitScreen.java       → Screen conflit RP : liste joueurs en ligne (clic = sélection) + champ raison
                             + bouton rouge "Déclarer le conflit". PW_MAX=340 PH_MAX=320
  RegistreScreen.java      → Screen registre personnages : liste scrollable, PW_MAX=400 PH_MAX=300
                             record PersonnageData(String nomRp, String pseudoMc, boolean enLigne)
                             Tri : en ligne en premier (point vert), puis alphabétique
                             Row : point coloré + nomRp (blanc) + "— pseudoMc" (gris) + "● en ligne" si online
  BalanceHudOverlay.java   → Contient uniquement `cachedBalance` statique (int, init -1)
                             Mis à jour par NT_BALANCE / HDV_OPEN / HDV_RESULT. Plus de rendering ici.
  HudEditorScreen.java     → Menu du HUD (touche H) — voir « Système HUD ». Quatre modes :
                             MODS (grille, à l'ouverture), REGLAGES, OPTIONS (un widget),
                             PLACEMENT (disposition sur le jeu). Gère aussi les profils.
                             WIDGETS (List<HudWidget>) statique, rempli par NouvelleTerreBridgeClient.
  ClientConfig.java        → Config client-only (config/nouvelle-terre-client.json)
                             `widgets` : Map id → WidgetState (enabled, x, y, taille, fond, ombre,
                             options). `profils` + `profilActif` : dispositions enregistrées.
                             Les anciens champs par widget restent pour la reprise
                             (`ancienEtat`), ils ne sont plus écrits.

client/hud/                ← Un widget ne décrit que son contenu, HudWidget fait le reste
  HudWidget.java           → Base : position, taille, fond, ombre, options oui/non, persistance.
                             À fournir : contentWidth / contentHeight / renderContent.
  BalanceWidget.java       → Solde ◆
  CoordsWidget.java        → Coordonnées (option : décimales)
  TimeWidget.java          → Heure du monde (option : icône ☀ / ☽)
  FpsWidget.java           → FPS coloré selon la fluidité (option : ping)
  BiomeWidget.java         → Biome courant
  DimensionWidget.java     → Dimension courante, colorée
  DirectionWidget.java     → Direction regardée, N / NE / E… (option : degrés)
  EffetsWidget.java        → Effets de potion et durée restante ; masqué s'il n'y en a aucun
  ArmureWidget.java        → Pièces d'armure et objet en main avec leur durabilité en %
  QuestWidget.java         → Quêtes actives et progression ; masqué s'il n'y en a aucune
  NotificationWidget.java  → Emplacement des notifications (isDragOnly : ne dessine rien en jeu)

market/
  MarketManager.java       → Singleton marche.json — CRUD annonces
  MarketListing.java       → POJO annonce (id, seller, item, quantity, pricePerUnit)
  MarketActions.java       → Logique métier : buy / sellByItemId / withdraw
  FrenchItemNames.java     → Dictionnaire FR↔MC + toDisplay() (strip namespace)
                             Inclut items medicalmod (remplace cottonmod, 1.21.1) : coton, fil, tissu,
                             aloé, camomille, calendula, bandage, attelle, médicament, antidouleur,
                             kit médical, parachute, etc. (namespace medicalmod:*)
```

---

## Format des paquets réseau

### HDV (marché)
```
HDV_OPEN  : int balance | listings[]
HDV_RESULT: bool ok | string msg | int balance | listings[]
NT_BALANCE: int balance   — sync solde hors HDV (join, kill, playtime, virement récurrent)
listings[]: int count → (int id, string seller, string itemId, int qty, int price, string nbt) × count
            nbt = SNBT ou "" — sans lui le client ne peut ni afficher les enchantements
            ni distinguer une variante enchantée d'une variante vierge

### Shop Serveur
SHOP_OPEN  : int balance | entries[]
SHOP_ACTION: int action | string itemId | int qty   (SELL_ALL : itemId = "", qty = 0)
SHOP_RESULT: bool ok | string msg | int balance | entries[]
entries[]  : int count → (string itemId, int buyPrice, int sellPrice, long netFlow) × count

### Hub (Parchemin)
HUB_OPEN   : (vide)
HUB_ACTION : int action

### Location
LOC_OPEN   : int balance | offres[] | contrats[] | retours[]
LOC_ACTION : int action | int id | int prix | int caution
             id = emplacement d'inventaire pour PROPOSER, sinon numéro d'offre, de contrat
             ou de retour ; prix et caution = 0 hors PROPOSER
LOC_RESULT : bool ok | string msg | [même contenu que LOC_OPEN]
offres[]   : int n → (int id, string proprietaire, string item, string nbt, int prixJour,
                      int caution, bool mienne) × n
contrats[] : int n → (int id, string proprietaire, string locataire, string item, int prixJour,
                      int caution, long resteMs, int etat, bool resilie, bool jeSuisLocataire) × n
             etat : 0 à jour / 1 verrouillé / 2 perdu
retours[]  : int n → (int id, string item, string nbt, string origine) × n
```

### Bank
```
BANK_OPEN  : int balance | int ticksReward | txs[] | int totalShards | int playerCount
             | wealth | leaderboard[] | loansAsLender[] | loansAsBorrower[]
             | requestsAsLender[] | requestsAsBorrower[] | known[] | recurring[]
wealth        : (int × 5 tranches) | int partBasse | int partMoyenne | int partHaute | int median
                Répartition calculée **serveur** : le classement envoyé est limité au top 10,
                le client ne pourrait pas reconstituer une distribution.
BANK_RESULT: bool ok | string msg | [même contenu que BANK_OPEN]
txs[]         : int count → (int type, string label, int amount, long timestamp) × count
leaderboard[] : int count → (string name, int balance) × count
commandes[]   : … | long creeLe | long termineeLe | int note | string avis | messages[]
                termineeLe = 0 tant que la commande est en cours
loansAs*[]    : int count → (int id, string other, int principal, long dueMs,
                             int daysOverdue, int totalPenalty, int nextPenalty, bool repaid) × count
requestsAs*[] : int count → (int id, string other, int principal, int durationDays, int penaltyBase) × count
known[]       : int count → string × count
recurring[]   : int count → (int id, string to, int amount, int intervalTicks, int ticksUntilNext) × count
```

### Quêtes
```
QUEST_OPEN  : bool ouvrir | int level | int xp | int xpToNext | available[] | active[] | pending[]
              | groupPending[] | lbCompleted[] | lbLevel[] | community
              ouvrir=true  → sendQuestOpen()   : /quetes, hub → le client ouvre l'écran
              ouvrir=false → sendQuestUpdate() : rafraîchissement de fond (connexion, quête
              de groupe activée, rollover). Sans ce drapeau, l'écran des quêtes s'ouvrait
              tout seul au lancement du jeu.
QUEST_ACTION: int action | int param (questId ou index selon l'action)
QUEST_RESULT: bool ok | string msg | [même contenu que QUEST_OPEN]
community   : bool has → (string label, string type, string target, int quantity,
                          int progress, int rewardShards, bool completed, int myContribution)
Actions : ACCEPT(0) / CLAIM(1) / CANCEL(2) / COLLECT(3) / CANCEL_PENDING(4)
```

### Registre
```
REGISTRE_OPEN : int count → (string nomRp, string pseudoMc, bool enLigne) × count
```

### Production
```
PROD_OPEN  : bool isOp | entries[]
PROD_ACTION: int action | string itemId | int valeur
             (RESET 0 / RECHECK 1 / RELOAD 2 / SET_PRICE 3 / TOGGLE 4 / DELETE 5 — op only)
             itemId = "" et valeur = 0 pour les actions globales
PROD_RESULT: bool ok | string msg | bool isOp | entries[]
entries[]  : int count → (string itemId, long count, long seuil, int prix, int quantite,
                          bool enVente, bool desactive, int prixRachat, bool rachatImpose) × count
             prixRachat = valeur effective (déjà plafonnée) ; rachatImpose distingue une
             valeur choisie par un admin d'un calcul automatique
             enVente = ServerShopActions.estDebloque() (seuil atteint ET non désactivé)
```

### Conflit
```
CONFLIT_OPEN  : int count → string joueur × count (en ligne, sauf soi-même)
CONFLIT_ACTION: string cible | string raison
CONFLIT_RESULT: bool ok | string msg
```

---

## Événements bot Discord

| Type | Champs data | Description |
|---|---|---|
| `PLAYER_JOIN` | player, uuid, premiere_mc, **balance** | Connexion — bot UPDATE shards + en_ligne |
| `PLAYER_LEAVE` | player, uuid, nom_rp? | Déconnexion — bot UPDATE en_ligne=false |
| `PLAYER_DEATH` | player, uuid, cause | Mort joueur |
| `ECONOMY_REWARD` | player, amount, reason | Gain ◆ (kill, playtime) |
| `ECONOMY_TRANSFER` | from, to, amount | Virement |
| `ECONOMY_ADMIN` | admin, target, action, amount | Admin give/take |
| `MARKET_SYNC` | listings[] | Resync marché complet |
| `SERVER_START` / `SERVER_STOP` | — | Démarrage/arrêt |

---

## GUI HDV — décisions techniques

- **Thread des actions HDV (corrigé en 1.4.0)** — le récepteur `HDV_ACTION` doit lire le
  `PacketByteBuf` sur le thread réseau (il est libéré au retour du callback) puis exécuter
  **toute la logique dans `server.execute(...)`**.
  Il exécutait `MarketActions.buy/sellByItemId/withdraw` directement sur le thread netty, donc
  `insertStack()` / `decrement()` touchaient l'inventaire hors du thread serveur, en concurrence
  avec la synchronisation faite au tick : le serveur avait bien l'item enchanté, le client
  recevait une pile vierge — d'où « les items enchantés perdent leur enchantement à l'achat ».
  Le NBT lui-même n'était pas en cause (SNBT → JSON → SNBT vérifié intact).
  Les récepteurs Shop et Production suivaient déjà ce schéma ; HDV était le seul écart.
- Screen vanilla pur — pas de `ScreenHandler`/`AbstractContainerMenu`, pas de slots vanilla
- Items rendus en 2× (32×32 px) via `drawItemScaled()` — transform matricielle sur `ctx.getMatrices()`
- La vente lit l'inventaire côté client (`client.player.getInventory().main`) — le serveur revalide
- Sidebar catégories : icône item Minecraft + compteur d'annonces par catégorie (`CAT_ICONS` map)
- Tri : enum `SortMode` (PRICE_ASC / PRICE_DESC / NAME) cyclé par le bouton "⇅"
- **Scrollbar (1.4.0)** : 6 px, piste `C_BORDER` + pouce **or opaque**, saisissable à la souris.
  Elle était en `0x60FFFFFF` et non draggable : la molette fonctionnait, mais rien n'indiquait
  qu'il restait du contenu — les joueurs l'ont signalé comme un « scroll cassé ».
  La piste est mémorisée au rendu (`scrollTrackX/Y/H`, `scrollThumbH`) et relue par
  `mouseClicked`/`mouseDragged`, comme partout ailleurs dans le mod.
- **Liste plutôt que grille (1.4.0)** : `renderListRows()` — une ligne par article, icône à
  gauche, prix et bouton d'action à droite. Le scroll se compte donc en articles, pas en rangées.
- Toast bottom-right avec accent coloré sur la bordure gauche (vert succès, rouge erreur)
- **Chip solde** haut-droit : cliquable → envoie `BANK_REQUEST` → ouvre `BankScreen`
- **Modal achat z-order** : `renderBuyModal()` dans `ctx.getMatrices().push() / translate(0,0,300) / pop()` — sinon le texte des lignes passe devant (batching Minecraft)
- **Prix dynamiques du Shop Serveur** : `ServerShopPriceManager.recordSale()` appelé dans
  `MarketActions.buy()` quand isAuto = true. `filteredListings()` exclut `$Serveur` — le Shop
  Serveur est un écran séparé depuis la 1.3.0.
- **Saisie numérique** : tous les champs prix/quantité passent par `NumberInput` (voir plus haut).
  L'écran hôte doit relayer `keyPressed`/`charTyped` au champ concerné, sinon seuls les paliers
  souris répondent.
- **Flou par-dessus l'UI (portage NeoForge)** : tous les écrans dessinent leur propre fond puis
  appellent `super.render()` en dernier, pour que les widgets vanilla (EditBox, Button) passent
  par-dessus les panneaux custom. Or `Screen.render()` par défaut commence par
  `renderBackground()` (flou + texture menu) **avant** de dessiner les widgets — `super.render()`
  réappliquait donc flou + texture par-dessus notre UI déjà dessinée. Chaque écran du mod
  override désormais `renderBackground(ctx, mx, my, delta)` en no-op (12 écrans concernés,
  tous sauf `RegistreScreen` qui n'appelle jamais `super.render()`). Confirmé par lecture directe
  du `Screen.java` décompilé — le bug n'est pas spécifique à un écran, c'est le comportement
  vanilla par défaut qui ne collait pas avec l'ordre de rendu déjà en place.

## GUI Bank — décisions techniques

- **Onglet Virements** : 2 cards (`cardW = (pw - GAP) / 2`), `renderInfoCard()` partagé
- **Dropdowns** : rendu dans `render()` après le tab content, overlay `0xAA000000` + scissor + scroll. Champs montant cachés via `setY(-200)` quand dropdown ouvert
- ⚠ **Champs EditBox affichés hors de leur onglet (portage NeoForge)** : un `EditBox` ajouté via
  `addRenderableWidget` reste dans la liste de rendu de `Screen` en permanence — `super.render()`
  le dessine à sa dernière position **quel que soit l'onglet actif**, pas seulement dans celui où
  il est censé apparaître. `lbSearchField` (Classement) et `trfAmountField`/`recurAmountField`/
  `recurIntervalMinsField` (Virements) restaient donc visibles en changeant d'onglet — jamais
  masqués comme le sont déjà les champs modaux ci-dessus. Corrigé en forçant `setY(-200)` sur les
  champs de l'onglet inactif à chaque frame de `render()`. Même bug et même correctif sur
  `HdvScreen.searchField` (onglet Marché). `MarcheScreen` avait déjà résolu ça proprement avec un
  helper générique `parquerChamps(EditBox... gardes)` — à réutiliser si un nouvel écran à onglets
  est ajouté, plutôt que de refaire le correctif à la main.
- **Focus des champs texte** : dans `mouseClicked` onglet TRANSFERS, appeler `super.mouseClicked()` AVANT `handleTransfersClick()` — sinon les TextFieldWidget ne prennent jamais le focus clavier
- **Positions UI dans render()** : `trfDropX/Y/W`, `recurDropX/Y/W`, `trfSendBtnY`, `recurCreateBtnY`, `recurCancelBtnY[]` — relus dans `mouseClicked()`
- Pénalité check : `while` dans `LoanManager.tick()` rattrape plusieurs jours si serveur éteint
- `lastPenaltyMs` initialisé à `dueTimestamp` → premier jour de retard = J+1 après échéance
- Solde peut passer négatif via `forceDeduct()` uniquement pour les pénalités crédit
- `buildCasingMap` inclut les vendeurs HDV pour la liste joueurs connus dans dropdowns

## Système HUD — décisions techniques (refonte 2.2.0, menu en 2.2.2)

Dans l'esprit des clients PvP modernes : un menu en grille pour choisir et régler ses
widgets, et une disposition qui se fait **directement sur le jeu**. Touche H par défaut,
rebindable dans Contrôles. Design propre au mod — même organisation que la capture
fournie par Sacha, mais notre nom et notre accent or, pas l'habillage d'un autre client.

### Les widgets
- **Un widget ne dessine que son contenu**, à partir de l'origine (`renderContent`).
  `HudWidget.renderAt()` applique position, échelle, fond translucide et marges. Avant la
  refonte chaque widget dessinait sa propre boîte : neuf copies du même cadre, et aucun
  réglage commun possible.
- Réglages communs à tous : `taille` (50 à 200 %), `fond`, `ombre` du texte. Réglages
  propres : `option(cle, label, defaut)` dans le constructeur, lus par `opt(cle)` —
  l'éditeur les affiche tout seul, sans code d'interface dans le widget.
- `HudWidget.enEdition` est vrai pendant le rendu de l'éditeur : un widget qui n'a rien
  à montrer en jeu (effets, quêtes, armure) affiche alors un **exemple**. On ne peut ni
  placer ni régler un widget invisible. En jeu, `aAfficher()` le masque.
- Position stockée en fraction `0.0–1.0` du coin haut-gauche, ramenée dans les bords à
  la lecture. À l'écriture on ajoute un demi-pixel : la relecture tronque, et sans ça un
  widget dérivait d'un pixel à chaque déplacement.

### Le menu (`HudEditorScreen`, refait en 2.2.2 sur le modèle demandé par Sacha)
La touche H ouvre le **menu**, pas la disposition :
- **En-tête** : nom du serveur, onglets MODS / RÉGLAGES, bouton fermer.
- **Barre latérale** : profils (une disposition complète par profil, 6 au plus) et le
  bouton « Disposition du HUD ».
- **Onglet MODS** : filtres par catégorie (TOUS / INFOS / JOUEUR / SERVEUR), recherche au
  clavier, grille de cartes. Une carte = aperçu réel du widget, son nom, une rangée
  Options + placement, et une barre pleine largeur **verte « Activé » / rouge « Désactivé »**.
- **Onglet RÉGLAGES** : présence Discord, tout activer / désactiver, réinitialiser.
- **Options d'un widget** : interrupteurs, curseur de taille, réinitialisation.
- **Disposition** (sur le jeu) : glisser un widget, **guides dorés** quand il s'aligne sur
  un bord, le centre ou un autre widget (`aimanter()`, 5 px d'accroche, Maj pour le
  désactiver). Molette ou poignée en bas à droite pour la taille, clic droit pour les
  options, Échap pour revenir au menu.

- **Profils** : `ClientConfig.profils` (nom → réglages de tous les widgets).
  `ClientConfig.widgets` reste la disposition courante, recopiée dans le profil actif à
  chaque `saveAll()`. Changer de profil range donc d'abord la disposition courante.
- La catégorie d'un widget vient de la table `CATEGORIE` de l'écran (par identifiant),
  pas du widget : un widget absent de la table tombe dans INFOS.
- ⚠ Les zones cliquables des panneaux sont **enregistrées au rendu** (`zones`) et relues
  au clic, rognées à la partie visible de la grille. Recalculer les positions côté clic
  les désynchronise du défilement, des filtres et de la recherche.
- Le panneau est dessiné à `z = 300` : les icônes d'objets (widget Armure) ont une
  profondeur propre et passaient sinon par-dessus le voile sombre.
- Sauvegarde à la fermeture uniquement (`removed()`).

### Affichage en jeu
- Une seule couche (`RegisterGuiLayersEvent`) dans `NouvelleTerreBridgeClient` parcourt
  `HudEditorScreen.WIDGETS`. Masqué sous F3 et quand un écran est ouvert, sauf le chat ;
  chat ouvert, les widgets qui chevauchent la barre de saisie sont masqués un par un.
- `BalanceHudOverlay.cachedBalance` (statique, `-1` = « ? ◆ ») est mis à jour par le
  réseau ; `NouvelleTerreBridge.sendBalanceToPlayer()` l'envoie à chaque changement de solde.
- `NotificationHud` dessine les notifications à la position du widget `notif`, et partage
  `dessiner()` avec l'aperçu de l'éditeur pour que les deux soient identiques.

### Reprise des anciens réglages
Avant la 2.2.0 chaque widget avait ses champs dans `ClientConfig` (`coordsX`,
`fpsShowPing`…). Tout vit maintenant dans `widgets`. Au premier lancement,
`ClientConfig.ancienEtat(id)` relit les anciens champs : personne ne perd sa disposition.
⚠ Ne pas supprimer ces champs tant que des joueurs peuvent venir d'une version antérieure.

## Système noms RP — décisions techniques

- **Chat signé** : `GameProfile.getName()` ne peut pas être changé → seule solution = annuler le `ServerChatEvent` + rebroadcast en message système
- **Tab list** : équipe de scoreboard créée après `fetchNomRP` (préfixe/suffixe), plus
  `ServerPlayerEntityMixin` sur `getTabListDisplayName` qui lit le cache `nomsRP` côté serveur
- `URLEncoder.encode(secret, UTF_8)` dans les query params GET — les chars spéciaux (`=`, `+`, etc.) cassent `URI.create()` sinon

## ⚠ Textes : jamais de gras ni d'ombre (demandé plusieurs fois par Sacha)
- Texte centré : **`Texte.centre(ctx, font, …)`**, jamais `GuiGraphics.drawCenteredString`, qui
  ajoute toujours une ombre portée — les petits libellés paraissent alors gras et brouillés,
  surtout sur un bouton coloré. Texte aligné à gauche : `drawString(…, false)`.
- Aucun code `§l` dans les écrans. Les 67 appels ombrés et 68 `§l` ont été retirés en 2.3.1 ;
  signalé une première fois en 1.5.0 (LeBonCube), puis à nouveau sur le « Tout vendre ».
- Les messages de chat des commandes (`EconomieCommand`…) gardent leur gras : hors écrans.

## Fils d'arrière-plan et arrêt du serveur (2.4.2)

Avant la 2.4.2, le serveur dédié restait bloqué après « All dimensions are saved » : deux
executors créés avec la fabrique par défaut (fils **non-daemon** `pool-N-thread-1`) n'étaient
jamais arrêtés, et la JVM ne se ferme pas tant qu'il en reste un. Ce n'était pas `QuestManager`
(il n'a aucun fil) mais :
- `EventDispatcher.scheduler`, qui réessaie toutes les N secondes de vider la file vers le bot ;
- un executor créé dans `ServerEvents` **à chaque démarrage**, juste pour envoyer `MARKET_SYNC`
  3 s plus tard.

Règles, à garder pour tout nouveau fil :
- ⚠ **Tout executor du mod se crée avec `util/FilsDaemon.fabrique("NT-Bridge-…")`** (daemon et
  nommé). Jamais `Executors.newXxx()` sans fabrique, jamais `new Thread` sans `setDaemon(true)`.
- `EventDispatcher` possède les seuls fils serveur : planificateur `NT-Bridge-EventDispatcher`,
  client HTTP sur l'executor `NT-Bridge-HttpClient`. Une tâche différée passe par
  `EventDispatcher.planifier()`, pas par un executor de plus.
- **Cycle de vie** : `demarrer()` au chargement du mod et sur `ServerAboutToStartEvent` (en solo,
  plusieurs serveurs se succèdent dans la même JVM, et un executor arrêté ne repart pas) ;
  `arreter()` sur **`ServerStoppedEvent`** — pas `ServerStoppingEvent` : pendant l'arrêt, le mod
  envoie encore `SERVER_STOP` puis un `PLAYER_LEAVE` par joueur expulsé.
- `arreter()` laisse **3 secondes au total** aux envois en cours (`HttpClient.shutdown` +
  `awaitTermination`), puis `shutdownNow()`. `HttpClient.shutdown()` n'arrête pas un executor
  fourni : il est arrêté à part.
- **Aucun événement perdu** : un envoi qui échoue ou est interrompu passe par `EventQueue`, qui
  écrit `config/nouvelle-terre-queue.json` à chaque ajout et le recharge au démarrage. Après
  l'arrêt, `envoyerJson` met directement en file.
- Fils côté client, déjà daemon : `LeBonCube-images` (`RemoteImage`), Discord RPC ; côté vocal :
  `NouvelleTerre-Vocal-UDP`, qui s'arrête avec le socket de Simple Voice Chat.
- Vérifié hors jeu le 08/12 avec un programme Java reproduisant les deux executors : l'ancien
  code bloque la JVM avec exactement deux fils `pool-N-thread-1`, le nouveau la laisse se fermer.

## Couleurs communes (HdvScreen / BankScreen)
```java
C_BG      = 0xFF14161A   // fond principal
C_PANEL   = 0xFF1B1D22   // cartes / panneaux
C_SURFACE = 0xFF21242C   // formulaires / modals
C_HOVER   = 0xFF282B34   // hover
C_STRIP   = 0xFF1E2128   // bandes prix bas de carte
C_BORDER  = 0xFF2A2D38   // bordures
C_GOLD    = 0xFFE8A838   // accent or (prix, onglet actif, bordure hover)
C_RED     = 0xFFBF2040   // erreur / retrait
C_GREEN   = 0xFF2EAD6B   // succès
C_WHITE   = 0xFFFFFFFF
C_MID     = 0xFF9096A3   // texte secondaire
C_DIM     = 0xFF565C6A   // labels, placeholders
```

## UI — Constantes EconomieCommand.java
```java
EconomieCommand.SEP_GOLD    // séparateur or
EconomieCommand.SEP_GREEN   // séparateur vert (succès)
EconomieCommand.SEP_RED     // séparateur rouge (erreur)
EconomieCommand.SEP_DARK    // séparateur gris (admin)
EconomieCommand.fmt(int)    // formatte un nombre avec espaces (1 250)
```
Style général : blocs visuels avec `▬` en couleur, `§8»` comme séparateur label/valeur,
éléments cliquables via `MutableText` + `ClickEvent` + `HoverEvent`.

