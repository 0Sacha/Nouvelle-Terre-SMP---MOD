package com.nouvelleterrebridge.vocal;

import com.nouvelleterrebridge.NouvelleTerreBridge;
import de.maxhenkel.voicechat.api.RawUdpPacket;
import de.maxhenkel.voicechat.api.VoicechatSocket;

import java.net.SocketAddress;
import java.net.SocketException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Transport du serveur vocal quand le tunnel est activé : le socket UDP d'origine de
 * Simple Voice Chat, plus les paquets arrivés par la connexion du jeu.
 *
 * <p>⚠ Une fois branché, ce socket sert à <b>tous</b> les joueurs, UDP compris. La
 * partie UDP est donc confiée telle quelle à l'implémentation de Simple Voice Chat
 * ({@link #udpOrigine}) : on ne fait que fusionner deux files de lecture et aiguiller
 * les envois selon l'adresse.
 */
final class SocketServeurMixte implements VoicechatSocket {

    /** Au-delà, les paquets les plus récents sont jetés : de la voix en retard ne sert à rien. */
    private static final int FILE_MAX = 1024;

    private final VoicechatSocket udp;
    private final BlockingQueue<RawUdpPacket> file = new LinkedBlockingQueue<>(FILE_MAX);
    private volatile boolean ferme = true;

    SocketServeurMixte(VoicechatSocket udp) {
        this.udp = udp;
    }

    /**
     * Le socket UDP que Simple Voice Chat aurait créé sans nous. Sa classe ne fait pas
     * partie de l'API publique : si elle a changé de nom, on retombe sur {@link SocketUdp}.
     */
    static VoicechatSocket udpOrigine() {
        try {
            return (VoicechatSocket) Class.forName("de.maxhenkel.voicechat.plugins.impl.VoicechatSocketImpl")
                .getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | ClassCastException e) {
            NouvelleTerreBridge.LOGGER.warn("[Vocal] Socket UDP de Simple Voice Chat introuvable ({}), socket UDP du mod utilisé.", e.toString());
            return new SocketUdp();
        }
    }

    @Override
    public void open(int port, String adresseEcoute) throws Exception {
        udp.open(port, adresseEcoute);
        file.clear();
        ferme = false;
        TunnelServeur.brancher((donnees, origine) -> file.offer(new Paquet(donnees, System.currentTimeMillis(), origine)));

        Thread pompe = new Thread(() -> {
            while (!ferme && !udp.isClosed()) {
                try {
                    RawUdpPacket p = udp.read();
                    if (p != null) file.offer(p);
                } catch (Exception e) {
                    if (ferme || udp.isClosed()) break;
                    NouvelleTerreBridge.LOGGER.debug("[Vocal] Lecture UDP : {}", e.toString());
                }
            }
        }, "NouvelleTerre-Vocal-UDP");
        pompe.setDaemon(true);
        pompe.start();
        NouvelleTerreBridge.LOGGER.info("[Vocal] Tunnel vocal actif : UDP sur le port {} + connexion du jeu.", udp.getLocalPort());
    }

    /**
     * Attente par tranches : le fil de Simple Voice Chat doit pouvoir sortir de sa
     * boucle quand le serveur s'arrête, une attente infinie le bloquerait.
     */
    @Override
    public RawUdpPacket read() throws Exception {
        while (!ferme) {
            RawUdpPacket p = file.poll(250, TimeUnit.MILLISECONDS);
            if (p != null) return p;
        }
        throw new SocketException("Socket vocal fermé");
    }

    @Override
    public void send(byte[] donnees, SocketAddress adresse) throws Exception {
        if (TunnelServeur.estAdresseTunnel(adresse)) TunnelServeur.envoyer(adresse, donnees);
        else udp.send(donnees, adresse);
    }

    @Override
    public int getLocalPort() {
        return udp.getLocalPort();
    }

    @Override
    public void close() {
        ferme = true;
        TunnelServeur.debrancher();
        udp.close();
    }

    @Override
    public boolean isClosed() {
        return ferme;
    }

    record Paquet(byte[] donnees, long horodatage, SocketAddress origine) implements RawUdpPacket {
        @Override public byte[] getData() { return donnees; }
        @Override public long getTimestamp() { return horodatage; }
        @Override public SocketAddress getSocketAddress() { return origine; }
    }
}
