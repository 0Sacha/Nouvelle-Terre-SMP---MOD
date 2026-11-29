package com.nouvelleterrebridge.vocal;

import com.nouvelleterrebridge.client.ClientConfig;
import com.nouvelleterrebridge.network.NtPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;

import java.util.function.Consumer;

/**
 * Côté client du tunnel. Classe cliente : n'est chargée que sur le client (le serveur
 * dédié n'exécute jamais le récepteur client du canal).
 *
 * <p>Aucun type de Simple Voice Chat ici, pour que {@code /vocal} fonctionne même si
 * l'API change : seul {@link SocketClientTunnel} la cite.
 */
public final class TunnelClient {

    private TunnelClient() {}

    public static final String MODE_UDP = "udp";
    public static final String MODE_MINECRAFT = "minecraft";

    private static volatile Consumer<byte[]> recepteur;

    static void brancher(Consumer<byte[]> r) { recepteur = r; }

    static void debrancher(Consumer<byte[]> r) {
        if (recepteur == r) recepteur = null;
    }

    /** Paquet de voix reçu du serveur, sur le fil réseau. */
    static void recevoir(byte[] donnees) {
        Consumer<byte[]> r = recepteur;
        if (r != null) r.accept(donnees);
    }

    /** Depuis le fil de Simple Voice Chat : l'envoi par la connexion passe par netty, sans risque. */
    static void envoyer(byte[] donnees) {
        ClientPacketListener connexion = Minecraft.getInstance().getConnection();
        if (connexion == null) return;
        connexion.send(new ServerboundCustomPayloadPacket(new NtPayload(VocalIntegration.VOCAL, donnees)));
    }

    public static String mode() {
        return MODE_MINECRAFT.equals(ClientConfig.get().modeVocal) ? MODE_MINECRAFT : MODE_UDP;
    }

    public static void choisir(String mode) {
        ClientConfig config = ClientConfig.get();
        config.modeVocal = MODE_MINECRAFT.equals(mode) ? MODE_MINECRAFT : MODE_UDP;
        config.save();
    }

    /**
     * Le serveur actuel propose-t-il le tunnel ? Un serveur dédié ne déclare le canal
     * que si son option {@code tunnelVocal} est activée. En solo, le serveur intégré
     * déclare toujours le canal : c'est donc l'option elle-même qui fait foi.
     */
    public static boolean disponible() {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connexion = mc.getConnection();
        if (connexion == null || !connexion.hasChannel(VocalIntegration.VOCAL)) return false;
        return !mc.hasSingleplayerServer() || VocalIntegration.tunnelActiveSurCeServeur();
    }
}
