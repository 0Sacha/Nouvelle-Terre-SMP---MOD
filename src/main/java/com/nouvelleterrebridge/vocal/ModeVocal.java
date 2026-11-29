package com.nouvelleterrebridge.vocal;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.nouvelleterrebridge.NouvelleTerreBridge;
import com.nouvelleterrebridge.util.FichierSur;
import net.neoforged.fml.loading.FMLPaths;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Mode vocal du serveur, choisi par un admin ({@code /vocal udp|tcp}) et valable pour
 * tous les joueurs : {@code nouvelle-terre-vocal.json} à la racine du serveur.
 *
 * <p>Lu une seule fois au lancement : le canal du tunnel se déclare au chargement du
 * mod, impossible à ajouter en cours de partie. Un changement est donc enregistré pour
 * le <b>prochain démarrage</b> — {@link #actif()} reste celui du lancement en cours.
 *
 * <p><b>tcp par défaut</b> (décision de Sacha, 29/11) : installer le tunnel, c'est pour
 * s'en servir. Sans fichier, ou avec un fichier illisible, le serveur est en tcp.
 */
public final class ModeVocal {

    private ModeVocal() {}

    public static final String UDP = "udp";
    public static final String TCP = "tcp";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String NOM_FICHIER = "nouvelle-terre-vocal.json";

    /** Forme sérialisée : un objet, pour pouvoir l'enrichir sans casser le fichier. */
    private static class Etat {
        String mode = TCP;
    }

    private static String actif = TCP;
    private static String prochain = TCP;

    private static Path chemin() {
        return FMLPaths.GAMEDIR.get().resolve(NOM_FICHIER);
    }

    static void charger() {
        Path p = chemin();
        if (Files.exists(p)) {
            try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                Etat lu = GSON.fromJson(r, Etat.class);
                if (lu != null) prochain = normaliser(lu.mode);
            } catch (Exception e) {
                NouvelleTerreBridge.LOGGER.error("[Vocal] Lecture de {} impossible, mode tcp par défaut : {}", NOM_FICHIER, e.getMessage());
            }
        }
        actif = prochain;
    }

    /** @return vrai si l'écriture a réussi */
    static boolean choisir(String mode) {
        Etat e = new Etat();
        e.mode = normaliser(mode);
        try {
            FichierSur.ecrire(chemin(), GSON.toJson(e));
        } catch (Exception ex) {
            NouvelleTerreBridge.LOGGER.error("[Vocal] Écriture de {} impossible : {}", NOM_FICHIER, ex.getMessage());
            return false;
        }
        prochain = e.mode;
        return true;
    }

    /** Mode du lancement en cours. */
    public static String actif() { return actif; }

    /** Mode enregistré pour le prochain démarrage. */
    public static String prochain() { return prochain; }

    public static boolean tunnelActif() { return TCP.equals(actif); }

    private static String normaliser(String mode) {
        return UDP.equals(mode) ? UDP : TCP;
    }
}
