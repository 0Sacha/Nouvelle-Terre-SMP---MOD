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

    private static final AtomicInteger COMPTEUR = new AtomicInteger();
    private static final Map<UUID, InetSocketAddress> ADRESSES = new ConcurrentHashMap<>();
    private static final Map<SocketAddress, ServerPlayer> JOUEURS = new ConcurrentHashMap<>();

    static void brancher(Recepteur r) { recepteur = r; }

    static void debrancher() {
        recepteur = null;
        ADRESSES.clear();
        JOUEURS.clear();
    }

    /** Paquet de voix reçu d'un joueur, sur le fil réseau. */
    static void recevoir(ServerPlayer joueur, byte[] donnees) {
        Recepteur r = recepteur;
        if (r == null) return; // tunnel pas (ou plus) actif : le paquet est ignoré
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
