package com.nouvelleterrebridge.vocal;

import com.nouvelleterrebridge.NouvelleTerreBridge;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientVoicechatInitializationEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartingEvent;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * Plugin Simple Voice Chat du mod. Découvert par Simple Voice Chat grâce à son
 * annotation, et seulement s'il est installé : sans lui, cette classe n'est jamais chargée.
 */
@ForgeVoicechatPlugin
public class PluginVocal implements VoicechatPlugin {

    @Override
    public String getPluginId() {
        return NouvelleTerreBridge.MOD_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartingEvent.class, this::serveurDemarre);
        if (FMLEnvironment.dist.isClient())
            registration.registerEvent(ClientVoicechatInitializationEvent.class, PluginVocalClient::initialiser);
    }

    /** Sans l'option {@code tunnelVocal}, on ne touche à rien : Simple Voice Chat garde son propre socket. */
    private void serveurDemarre(VoicechatServerStartingEvent event) {
        if (!VocalIntegration.tunnelActiveSurCeServeur()) return;
        if (event.getSocketImplementation() != null) {
            NouvelleTerreBridge.LOGGER.warn("[Vocal] Un autre addon remplace déjà le transport de Simple Voice Chat : tunnel vocal non activé.");
            return;
        }
        event.setSocketImplementation(new SocketServeurMixte(SocketServeurMixte.udpOrigine()));
    }
}
