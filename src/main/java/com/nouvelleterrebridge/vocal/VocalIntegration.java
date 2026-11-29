package com.nouvelleterrebridge.vocal;

import com.nouvelleterrebridge.NouvelleTerreBridge;
import com.nouvelleterrebridge.network.NtPayload;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.registration.HandlerThread;

/**
 * Tunnel vocal : fait passer la voix de Simple Voice Chat par la connexion du jeu au
 * lieu de son port UDP. Un admin choisit le mode pour tout le serveur
 * ({@code /vocal udp|tcp}, {@link ModeVocal}) ; le jeu des joueurs suit tout seul.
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

    /**
     * Taille maximale d'un paquet de voix : celle du tampon de lecture UDP de Simple Voice
     * Chat. Un paquet légitime ne la dépasse jamais.
     */
    static final int TAILLE_MAX = 4096;

    /**
     * Comme {@code NtPayload.codec}, mais un paquet plus gros que {@link #TAILLE_MAX} est
     * sauté sans être copié, et devient un tableau vide (ignoré à la réception). Sans ça,
     * un client modifié pourrait faire allouer au serveur des paquets de plusieurs Mo.
     */
    private static StreamCodec<FriendlyByteBuf, NtPayload> codec() {
        return StreamCodec.of(
            (tampon, paquet) -> tampon.writeBytes(paquet.data()),
            tampon -> {
                int n = tampon.readableBytes();
                if (n > TAILLE_MAX) {
                    tampon.skipBytes(n);
                    return new NtPayload(VOCAL, new byte[0]);
                }
                byte[] octets = new byte[n];
                tampon.readBytes(octets);
                return new NtPayload(VOCAL, octets);
            }
        );
    }

    public static boolean voicechatPresent() {
        return ModList.get().isLoaded("voicechat");
    }

    private static boolean actif = false;

    /**
     * L'addon est-il en service ? Simple Voice Chat présent et option {@code tunnelVocal}
     * (activée par défaut). Faux : ni commande, ni canal, ni socket — Simple Voice Chat
     * fonctionne exactement comme sans le mod.
     */
    public static boolean estActif() { return actif; }

    /** Appelé depuis le constructeur du mod, après le chargement de la config. */
    public static void init(net.neoforged.bus.api.IEventBus modEventBus) {
        if (!voicechatPresent()) return;
        if (NouvelleTerreBridge.config != null && !NouvelleTerreBridge.config.isTunnelVocal()) {
            NouvelleTerreBridge.LOGGER.info("[Vocal] Tunnel vocal désactivé (tunnelVocal=false) : /vocal indisponible.");
            return;
        }
        actif = true;
        ModeVocal.charger();
        modEventBus.addListener(VocalIntegration::enregistrerCanal);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> CommandeVocal.enregistrer(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer joueur) TunnelServeur.oublier(joueur.getUUID());
        });
    }

    /**
     * Sur un serveur dédié, le canal n'existe qu'en mode tcp : c'est ainsi que le client
     * sait qu'il doit s'en servir ({@code hasChannel}). Côté client il est toujours
     * déclaré, pour pouvoir rejoindre un serveur en tcp ; en solo, c'est le mode du
     * monde local qui fait foi (voir {@link TunnelClient#serveurEnTcp}).
     *
     * <p>Traité sur le fil réseau ({@link HandlerThread#NETWORK}) : sur le fil
     * principal, chaque paquet de voix attendrait le tick suivant (jusqu'à 50 ms).
     */
    private static void enregistrerCanal(RegisterPayloadHandlersEvent event) {
        if (FMLEnvironment.dist.isDedicatedServer()) {
            if (!ModeVocal.tunnelActif()) {
                NouvelleTerreBridge.LOGGER.info("[Vocal] Mode udp : Simple Voice Chat garde son port UDP.");
                return;
            }
            NouvelleTerreBridge.LOGGER.info("[Vocal] Mode tcp : la voix passe par la connexion du jeu.");
        }
        event.registrar("1").optional().executesOn(HandlerThread.NETWORK).playBidirectional(
            VOCAL,
            codec(),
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
