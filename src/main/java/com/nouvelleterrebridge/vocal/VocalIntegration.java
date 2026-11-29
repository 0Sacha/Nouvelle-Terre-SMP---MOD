package com.nouvelleterrebridge.vocal;

import com.nouvelleterrebridge.NouvelleTerreBridge;
import com.nouvelleterrebridge.network.NtPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.registration.HandlerThread;

/**
 * Tunnel vocal : fait passer la voix de Simple Voice Chat par la connexion du jeu
 * plutôt que par son port UDP, pour les joueurs qui le choisissent ({@code /vocal}).
 *
 * <p>Porte d'entrée du package, sur le modèle de {@code sac.SacIntegration} : cette
 * classe ne cite aucun type de Simple Voice Chat, le reste du mod peut l'appeler sans
 * risque. Simple Voice Chat découvre lui-même {@link PluginVocal} par son annotation.
 *
 * <p>Le canal est déclaré <b>facultatif</b> et à part de {@code NtNet} (dont tous les
 * canaux sont obligatoires) : un client qui ne le connaît pas — mod plus ancien — se
 * connecte quand même, et reste en UDP.
 */
public final class VocalIntegration {

    private VocalIntegration() {}

    /** Les paquets de voix, dans les deux sens. Octets bruts, tels que Simple Voice Chat les produit. */
    public static final CustomPacketPayload.Type<NtPayload> VOCAL = new CustomPacketPayload.Type<>(
        ResourceLocation.fromNamespaceAndPath(NouvelleTerreBridge.MOD_ID, "vocal"));

    public static boolean voicechatPresent() {
        return ModList.get().isLoaded("voicechat");
    }

    /** Option serveur {@code tunnelVocal} de {@code config/nouvelle-terre-bridge.json}. */
    public static boolean tunnelActiveSurCeServeur() {
        return NouvelleTerreBridge.config != null && NouvelleTerreBridge.config.isTunnelVocal();
    }

    /** Appelé depuis le constructeur du mod. */
    public static void init(net.neoforged.bus.api.IEventBus modEventBus) {
        if (!voicechatPresent()) return;
        modEventBus.addListener(VocalIntegration::enregistrerCanal);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer joueur) TunnelServeur.oublier(joueur.getUUID());
        });
    }

    /**
     * Sur un serveur dédié, le canal n'existe que si le tunnel est activé : c'est ainsi
     * que le client sait s'il peut s'en servir ({@code hasChannel}). Côté client il est
     * toujours déclaré — il sert aussi au serveur intégré d'une partie solo.
     *
     * <p>Traité sur le fil réseau ({@link HandlerThread#NETWORK}) : sur le fil
     * principal, chaque paquet de voix attendrait le tick suivant (jusqu'à 50 ms).
     */
    private static void enregistrerCanal(RegisterPayloadHandlersEvent event) {
        if (FMLEnvironment.dist.isDedicatedServer() && !tunnelActiveSurCeServeur()) {
            NouvelleTerreBridge.LOGGER.info("[Vocal] Tunnel vocal désactivé (tunnelVocal=false) : Simple Voice Chat reste en UDP.");
            return;
        }
        event.registrar("1").optional().executesOn(HandlerThread.NETWORK).playBidirectional(
            VOCAL,
            NtPayload.codec(VOCAL),
            new DirectionalPayloadHandler<>(
                (paquet, contexte) -> TunnelClient.recevoir(paquet.data()),
                (paquet, contexte) -> {
                    if (contexte.player() instanceof ServerPlayer joueur)
                        TunnelServeur.recevoir(joueur, paquet.data());
                }
            )
        );
    }
}
