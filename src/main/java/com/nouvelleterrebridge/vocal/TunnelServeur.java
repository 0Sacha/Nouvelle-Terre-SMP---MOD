package com.nouvelleterrebridge.vocal;

import com.nouvelleterrebridge.network.NtPayload;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Côté serveur du tunnel : relie chaque joueur passé par le tunnel à une adresse
 * réseau fictive.
 *
 * <p>Simple Voice Chat reconnaît un client à l'adresse d'où viennent ses paquets, et
 * lui répond à cette même adresse. Un joueur en tunnel n'en a pas : on lui en attribue
 * une, prise dans la plage 240.0.0.0/4 (réservée, jamais routée sur Internet), donc
 * impossible à confondre avec celle d'un vrai joueur UDP.
 *
 * <p>Aucun type de Simple Voice Chat ici : {@link SocketServeurMixte} s'abonne par
 * {@link #brancher}.
 */
final class TunnelServeur {

    private TunnelServeur() {}

    /** Ce que le socket mixte fait d'un paquet arrivé par le tunnel. */
    interface Recepteur {
        void paquet(byte[] donnees, SocketAddress origine);
    }

    private static volatile Recepteur recepteur;

    /**
     * Débit maximal accepté d'un joueur, en paquets par seconde. Simple Voice Chat en
     * envoie une cinquantaine quand on parle (une trame toutes les 20 ms), plus quelques
     * paquets de contrôle : 150 laisse une large marge. Au-delà, le surplus est jeté —
     * sans cette limite, un client modifié pourrait noyer la file commune et couper le
     * vocal de tout le monde.
     */
    static final int PAQUETS_PAR_SECONDE = 150;

    private static final AtomicInteger COMPTEUR = new AtomicInteger();
    private static final Map<UUID, InetSocketAddress> ADRESSES = new ConcurrentHashMap<>();
    private static final Map<SocketAddress, ServerPlayer> JOUEURS = new ConcurrentHashMap<>();
    private static final Map<UUID, Debit> DEBITS = new ConcurrentHashMap<>();

    /** Compteur sur une fenêtre d'une seconde. Un seul fil réseau par joueur : pas de course. */
    private static final class Debit {
        long debutFenetre;
        int paquets;
    }

    static void brancher(Recepteur r) { recepteur = r; }

    static void debrancher() {
        recepteur = null;
        ADRESSES.clear();
        JOUEURS.clear();
        DEBITS.clear();
    }

    /** Paquet de voix reçu d'un joueur, sur le fil réseau. */
    static void recevoir(ServerPlayer joueur, byte[] donnees) {
        Recepteur r = recepteur;
        if (r == null) return; // tunnel pas (ou plus) actif : le paquet est ignoré
        // Taille : déjà filtrée par le codec du canal (VocalIntegration) ; un paquet trop
        // gros y devient un tableau vide.
        if (donnees.length == 0 || donnees.length > VocalIntegration.TAILLE_MAX) return;
        if (!dansLeDebit(joueur.getUUID())) return;
        InetSocketAddress adresse = ADRESSES.computeIfAbsent(joueur.getUUID(), u -> nouvelleAdresse());
        // Mis à jour à chaque paquet : après une reconnexion, l'objet joueur a changé.
        JOUEURS.put(adresse, joueur);
        r.paquet(donnees, adresse);
    }

    /**
     * Par la plage d'adresses, et non par la table : un paquet adressé à un joueur qui
     * vient de partir ne doit pas repartir en UDP vers une adresse fictive.
     */
    static boolean estAdresseTunnel(SocketAddress adresse) {
        return adresse instanceof InetSocketAddress isa
            && isa.getAddress() != null
            && isa.getAddress().getAddress().length == 4
            && (isa.getAddress().getAddress()[0] & 0xF0) == 0xF0;
    }

    /**
     * Envoie un paquet de Simple Voice Chat au joueur derrière cette adresse fictive.
     * Appelé depuis le fil de Simple Voice Chat : l'envoi par la connexion du joueur
     * est sûr hors du fil principal (il passe par netty).
     */
    static void envoyer(SocketAddress adresse, byte[] donnees) {
        ServerPlayer joueur = JOUEURS.get(adresse);
        if (joueur == null || joueur.hasDisconnected()) return;
        joueur.connection.send(new ClientboundCustomPayloadPacket(new NtPayload(VocalIntegration.VOCAL, donnees)));
    }

    static void oublier(UUID joueur) {
        InetSocketAddress adresse = ADRESSES.remove(joueur);
        if (adresse != null) JOUEURS.remove(adresse);
        DEBITS.remove(joueur);
    }

    private static boolean dansLeDebit(UUID joueur) {
        Debit d = DEBITS.computeIfAbsent(joueur, u -> new Debit());
        long maintenant = System.currentTimeMillis();
        if (maintenant - d.debutFenetre >= 1000) {
            d.debutFenetre = maintenant;
            d.paquets = 0;
        }
        return ++d.paquets <= PAQUETS_PAR_SECONDE;
    }

    private static InetSocketAddress nouvelleAdresse() {
        int n = COMPTEUR.incrementAndGet() & 0x0FFFFFFF;
        byte[] octets = { (byte) (0xF0 | (n >>> 24)), (byte) (n >>> 16), (byte) (n >>> 8), (byte) n };
        try {
            return new InetSocketAddress(InetAddress.getByAddress(octets), 1);
        } catch (UnknownHostException impossible) { // quatre octets : toujours valide
            throw new IllegalStateException(impossible);
        }
    }
}
