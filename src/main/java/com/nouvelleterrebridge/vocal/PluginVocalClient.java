package com.nouvelleterrebridge.vocal;

import de.maxhenkel.voicechat.api.events.ClientVoicechatInitializationEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Choix du transport à chaque connexion du client vocal. À part de {@link PluginVocal}
 * pour qu'un serveur dédié ne charge jamais de classe cliente.
 */
final class PluginVocalClient {

    private PluginVocalClient() {}

    static void initialiser(ClientVoicechatInitializationEvent event) {
        if (!TunnelClient.MODE_TCP.equals(TunnelClient.mode())) return;
        if (!TunnelClient.disponible()) {
            prevenir("§e[Vocal] §7Ce serveur ne propose pas le mode §ftcp§7 : ton vocal passe par le port du vocal (§fudp§7).");
            return;
        }
        if (event.getSocketImplementation() != null) return; // un autre addon l'a déjà remplacé
        event.setSocketImplementation(new SocketClientTunnel());
        prevenir("§a[Vocal] §7Mode §ftcp§7 : ta voix passe par la connexion du jeu. §f/vocal udp §7pour revenir au port du vocal.");
    }

    private static void prevenir(String texte) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.displayClientMessage(Component.literal(texte), false);
        });
    }
}
