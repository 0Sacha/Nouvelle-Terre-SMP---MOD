package com.nouvelleterrebridge.vocal;

import de.maxhenkel.voicechat.api.RawUdpPacket;
import de.maxhenkel.voicechat.api.VoicechatSocket;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Arrays;

/**
 * Socket UDP minimal, de secours : ne sert que si celui de Simple Voice Chat n'a pas
 * pu être repris (voir {@link SocketServeurMixte#udpOrigine}).
 */
final class SocketUdp implements VoicechatSocket {

    private DatagramSocket socket;
    private final byte[] tampon = new byte[4096];

    @Override
    public void open(int port, String adresseEcoute) throws Exception {
        if (socket != null && !socket.isClosed()) throw new IllegalStateException("Socket déjà ouvert");
        InetAddress ecoute = adresseEcoute == null || adresseEcoute.isBlank() ? null : InetAddress.getByName(adresseEcoute);
        socket = new DatagramSocket(new InetSocketAddress(ecoute, port));
    }

    @Override
    public RawUdpPacket read() throws Exception {
        DatagramPacket p = new DatagramPacket(tampon, tampon.length);
        socket.receive(p);
        long horodatage = System.currentTimeMillis();
        byte[] donnees = Arrays.copyOfRange(p.getData(), p.getOffset(), p.getOffset() + p.getLength());
        return new SocketServeurMixte.Paquet(donnees, horodatage, p.getSocketAddress());
    }

    @Override
    public void send(byte[] donnees, SocketAddress adresse) throws Exception {
        socket.send(new DatagramPacket(donnees, donnees.length, adresse));
    }

    @Override
    public int getLocalPort() {
        return socket == null ? -1 : socket.getLocalPort();
    }

    @Override
    public void close() {
        if (socket != null) socket.close();
    }

    @Override
    public boolean isClosed() {
        return socket == null || socket.isClosed();
    }
}
