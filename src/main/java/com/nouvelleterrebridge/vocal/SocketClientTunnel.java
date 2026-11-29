package com.nouvelleterrebridge.vocal;

import de.maxhenkel.voicechat.api.ClientVoicechatSocket;
import de.maxhenkel.voicechat.api.RawUdpPacket;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.SocketException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Transport du client vocal en mode « minecraft » : tout passe par la connexion du jeu.
 * L'adresse de destination donnée par Simple Voice Chat est ignorée à l'envoi, et
 * rendue telle quelle comme origine des paquets reçus.
 */
final class SocketClientTunnel implements ClientVoicechatSocket {

    private static final int FILE_MAX = 4096;

    private final BlockingQueue<RawUdpPacket> file = new LinkedBlockingQueue<>(FILE_MAX);
    private volatile SocketAddress adresse = new InetSocketAddress(InetAddress.getLoopbackAddress(), 0);
    private final Consumer<byte[]> recepteur =
        donnees -> file.offer(new SocketServeurMixte.Paquet(donnees, System.currentTimeMillis(), this.adresse));
    private volatile boolean ferme = true;

    @Override
    public void open() {
        file.clear();
        ferme = false;
        TunnelClient.brancher(recepteur);
    }

    @Override
    public RawUdpPacket read() throws Exception {
        while (!ferme) {
            RawUdpPacket p = file.poll(250, TimeUnit.MILLISECONDS);
            if (p != null) return p;
        }
        throw new SocketException("Socket vocal fermé");
    }

    @Override
    public void send(byte[] donnees, SocketAddress destination) {
        if (ferme) return;
        adresse = destination;
        TunnelClient.envoyer(donnees);
    }

    @Override
    public void close() {
        ferme = true;
        TunnelClient.debrancher(recepteur);
    }

    @Override
    public boolean isClosed() {
        return ferme;
    }
}
