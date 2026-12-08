package com.nouvelleterrebridge.util;

import com.nouvelleterrebridge.NouvelleTerreBridge;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Fils d'arrière-plan du mod.
 *
 * ⚠ Tout executor du mod doit être créé avec {@link #fabrique} : un fil non-daemon
 * empêche la JVM de se fermer. Avant la 2.4.2, deux executors créés avec la fabrique
 * par défaut (« pool-N-thread-1 ») bloquaient l'arrêt du serveur dédié après
 * « All dimensions are saved », et il fallait tuer le processus.
 */
public final class FilsDaemon {

    private FilsDaemon() {}

    /** Fils daemon nommés « {nom} » (ou « {nom}-2 », « -3 »… s'il y en a plusieurs). */
    public static ThreadFactory fabrique(String nom) {
        AtomicInteger compteur = new AtomicInteger();
        return r -> {
            int n = compteur.incrementAndGet();
            Thread t = new Thread(r, n == 1 ? nom : nom + "-" + n);
            t.setDaemon(true);
            return t;
        };
    }

    /**
     * Arrête un executor sans dépasser l'échéance : shutdown(), attente, puis
     * shutdownNow() si des tâches tournent encore. Sans effet sur null.
     *
     * @param echeance instant limite, en {@link System#nanoTime()}
     */
    public static void arreter(ExecutorService executor, long echeance, String nom) {
        if (executor == null) return;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(restant(echeance).toNanos(), TimeUnit.NANOSECONDS)) {
                executor.shutdownNow();
                NouvelleTerreBridge.LOGGER.warn("[{}] Tâches encore en cours à l'arrêt : interrompues.", nom);
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /** Temps restant avant l'échéance, jamais négatif. */
    public static Duration restant(long echeance) {
        return Duration.ofNanos(Math.max(0, echeance - System.nanoTime()));
    }
}
