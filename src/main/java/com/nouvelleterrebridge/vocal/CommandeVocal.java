package com.nouvelleterrebridge.vocal;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

/**
 * {@code /vocal} — commande cliente : c'est le jeu du joueur qui choisit son transport.
 * <ul>
 *   <li>{@code /vocal} : mode actuel, et si ce serveur propose le tunnel ;</li>
 *   <li>{@code /vocal udp} : port UDP de Simple Voice Chat (défaut, meilleure qualité) ;</li>
 *   <li>{@code /vocal tcp} : par la connexion du jeu, sans port à ouvrir.</li>
 * </ul>
 * Le choix est gardé dans {@code nouvelle-terre-client.json} et s'applique à la
 * connexion suivante : Simple Voice Chat choisit son transport en se connectant.
 */
public final class CommandeVocal {

    private CommandeVocal() {}

    public static void enregistrer(RegisterClientCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("vocal")
            .executes(ctx -> { etat(ctx.getSource()); return 1; })
            .then(Commands.literal(TunnelClient.MODE_UDP)
                .executes(ctx -> { choisir(ctx.getSource(), TunnelClient.MODE_UDP); return 1; }))
            .then(Commands.literal(TunnelClient.MODE_TCP)
                .executes(ctx -> { choisir(ctx.getSource(), TunnelClient.MODE_TCP); return 1; })));
    }

    private static final String AIDE_UDP = "§f/vocal udp §7— port du vocal : meilleure qualité (par défaut).";
    private static final String AIDE_TCP = "§f/vocal tcp §7— par la connexion du jeu : si le vocal ne marche "
        + "pas chez toi (wifi d'école ou d'entreprise, partage 4G…). Un peu moins fluide.";

    private static void etat(CommandSourceStack source) {
        String mode = TunnelClient.mode();
        String dispo = TunnelClient.disponible()
            ? "§7Ce serveur propose les deux modes."
            : "§7Ce serveur ne propose que l'§fudp§7.";
        source.sendSuccess(() -> Component.literal("§e[Vocal] §7Mode choisi : §f" + mode + "§7. " + dispo
            + "\n" + AIDE_UDP + "\n" + AIDE_TCP), false);
    }

    private static void choisir(CommandSourceStack source, String mode) {
        boolean change = !mode.equals(TunnelClient.mode());
        TunnelClient.choisir(mode);
        StringBuilder msg = new StringBuilder("§e[Vocal] §7Mode §f").append(mode).append("§7 enregistré : ")
            .append(TunnelClient.MODE_TCP.equals(mode)
                ? "ta voix passera par la connexion du jeu."
                : "ta voix passera par le port du vocal.");
        if (change) msg.append("\n§7Il s'applique à ta prochaine connexion au serveur.");
        if (TunnelClient.MODE_TCP.equals(mode) && !TunnelClient.disponible())
            msg.append("\n§7Ce serveur ne le propose pas : ici, le vocal restera en §fudp§7.");
        source.sendSuccess(() -> Component.literal(msg.toString()), false);
    }
}
