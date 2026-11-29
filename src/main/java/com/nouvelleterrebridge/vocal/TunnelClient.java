package com.nouvelleterrebridge.vocal;

import com.nouvelleterrebridge.network.NtPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;

import java.util.function.Consumer;

/**
 * Côté client du tunnel. Classe cliente : n'est chargée que sur le client (le serveur
 * dédié n'exécute jamais le récepteur client du canal). Le joueur ne choisit rien :
 * son jeu suit le mode du serveur.
 */
final class TunnelClient {

    private TunnelClient() {}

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

    /**
     * Le serveur rejoint est-il en mode tcp ? Un serveur dédié ne déclare le canal
     * qu'en tcp. En solo, le serveur intégré le déclare toujours : c'est donc le mode
     * enregistré dans le dossier du jeu qui fait foi.
     */
    static boolean serveurEnTcp() {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connexion = mc.getConnection();
        if (connexion == null || !connexion.hasChannel(VocalIntegration.VOCAL)) return false;
        return !mc.hasSingleplayerServer() || ModeVocal.tunnelActif();
    }
}
