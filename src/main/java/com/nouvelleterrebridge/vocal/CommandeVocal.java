package com.nouvelleterrebridge.vocal;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * {@code /vocal} — réservé aux admins (op 4, comme {@code /nt-maintenance}) : choisit
 * pour <b>tout le serveur</b> par où passe la voix de Simple Voice Chat.
 * <ul>
 *   <li>{@code /vocal} : mode en cours et mode du prochain démarrage ;</li>
 *   <li>{@code /vocal tcp} : par la connexion du jeu, aucun port en plus à ouvrir (défaut) ;</li>
 *   <li>{@code /vocal udp} : port du vocal (24454 UDP), à ouvrir sur la box.</li>
 * </ul>
 * S'applique au prochain redémarrage du serveur (voir {@link ModeVocal}).
 */
final class CommandeVocal {

    private CommandeVocal() {}

    static final int NIVEAU = 4;

    private static final String DESC_UDP = "la voix passe par le port du vocal (24454 en UDP), qui doit être ouvert sur la box.";
    private static final String DESC_TCP = "la voix passe par la connexion du jeu : le vocal marche sans ouvrir de port en plus.";

    static void enregistrer(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("vocal")
            .requires(src -> src.hasPermission(NIVEAU))
            .executes(ctx -> { etat(ctx.getSource()); return 1; })
            .then(Commands.literal(ModeVocal.UDP)
                .executes(ctx -> { choisir(ctx.getSource(), ModeVocal.UDP); return 1; }))
            .then(Commands.literal(ModeVocal.TCP)
                .executes(ctx -> { choisir(ctx.getSource(), ModeVocal.TCP); return 1; })));
    }

    private static String description(String mode) {
        return ModeVocal.TCP.equals(mode) ? DESC_TCP : DESC_UDP;
    }

    private static void etat(CommandSourceStack source) {
        String actif = ModeVocal.actif();
        String prochain = ModeVocal.prochain();
        StringBuilder msg = new StringBuilder("§e[Vocal] §7Mode actuel : §f").append(actif)
            .append("§7 — ").append(description(actif));
        if (!prochain.equals(actif))
            msg.append("\n§7Au prochain redémarrage : §f").append(prochain).append("§7.");
        msg.append("\n§7Changer pour tout le serveur : §f/vocal udp §7ou §f/vocal tcp");
        source.sendSuccess(() -> Component.literal(msg.toString()), false);
    }

    private static void choisir(CommandSourceStack source, String mode) {
        if (!ModeVocal.choisir(mode)) {
            source.sendFailure(Component.literal("[Vocal] Impossible d'enregistrer le mode : voir les logs du serveur."));
            return;
        }
        StringBuilder msg = new StringBuilder("§e[Vocal] §7Mode §f").append(mode).append("§7 enregistré pour tout le serveur : ")
            .append(description(mode));
        if (mode.equals(ModeVocal.actif())) {
            msg.append("\n§7C'est déjà le mode en cours.");
        } else {
            msg.append("\n§7Il s'appliquera au §fprochain redémarrage§7 du serveur.");
            if (ModeVocal.TCP.equals(mode))
                msg.append("\n§7Les joueurs devront avoir la version 2.4.0 du mod ou plus ; les autres resteront en udp.");
        }
        source.sendSuccess(() -> Component.literal(msg.toString()), true);
    }
}
