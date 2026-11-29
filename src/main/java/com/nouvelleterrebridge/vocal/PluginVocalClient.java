package com.nouvelleterrebridge.vocal;

import com.nouvelleterrebridge.NouvelleTerreBridge;
import de.maxhenkel.voicechat.api.events.ClientVoicechatInitializationEvent;

/**
 * Choix du transport à chaque connexion du client vocal : celui du serveur. À part de
 * {@link PluginVocal} pour qu'un serveur dédié ne charge jamais de classe cliente.
 */
final class PluginVocalClient {

    private PluginVocalClient() {}

    static void initialiser(ClientVoicechatInitializationEvent event) {
        if (!TunnelClient.serveurEnTcp()) return;          // serveur en udp : rien à changer
        if (event.getSocketImplementation() != null) {     // un autre addon l'a déjà remplacé
            NouvelleTerreBridge.LOGGER.warn("[Vocal] Serveur en tcp, mais un autre addon remplace déjà le transport du vocal.");
            return;
        }
        event.setSocketImplementation(new SocketClientTunnel());
        NouvelleTerreBridge.LOGGER.info("[Vocal] Serveur en mode tcp : la voix passe par la connexion du jeu.");
    }
}
