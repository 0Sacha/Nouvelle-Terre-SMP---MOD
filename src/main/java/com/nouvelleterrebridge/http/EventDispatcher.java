package com.nouvelleterrebridge.http;

import com.google.gson.Gson;
import com.nouvelleterrebridge.ModConfig;
import com.nouvelleterrebridge.NouvelleTerreBridge;
import com.nouvelleterrebridge.market.MarketListing;
import com.nouvelleterrebridge.market.MarketManager;

import com.google.gson.JsonParser;
import net.minecraft.server.MinecraftServer;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.nouvelleterrebridge.util.FilsDaemon;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Envoie les événements du mod vers le bot Discord via HTTP.
 * Utilise java.net.http.HttpClient (Java 17 intégré) — aucune dépendance externe.
 */
public class EventDispatcher {

    private static final Gson GSON = new Gson();
    private static ModConfig config;
    // volatile : écrit depuis les threads du client HTTP, lu depuis le thread serveur
    private static volatile boolean botEnLigne = false;

    // ⚠ Fils daemon et nommés, arrêtés à l'arrêt du serveur (arreter) puis recréés au
    // démarrage suivant (demarrer). Avec la fabrique par défaut, ces fils non-daemon
    // empêchaient la JVM de se fermer : le serveur dédié restait bloqué après
    // « All dimensions are saved » (corrigé en 2.4.2).
    private static volatile ScheduledExecutorService scheduler;
    private static volatile HttpClient httpClient;
    /** Executor du client HTTP : HttpClient.shutdown() n'arrête pas un executor fourni. */
    private static volatile ExecutorService httpExecutor;

    /** Délai maximal accordé aux envois en cours quand le serveur s'arrête. */
    private static final long DELAI_ARRET_MS = 3_000;

    public static void init(ModConfig cfg) {
        config = cfg;
        demarrer();
        NouvelleTerreBridge.LOGGER.info("[EventDispatcher] Initialisé, cible : {}", config.getBotUrl());
    }

    /**
     * Crée le client HTTP et la tâche qui vide la file d'attente, s'ils n'existent pas ou ont
     * été arrêtés. Appelé au chargement du mod puis à chaque démarrage de serveur : en solo,
     * plusieurs serveurs se succèdent dans la même JVM, et un executor arrêté ne repart pas.
     */
    public static synchronized void demarrer() {
        if (config == null) return;
        if (httpClient == null) {
            httpExecutor = Executors.newCachedThreadPool(FilsDaemon.fabrique("NT-Bridge-HttpClient"));
            httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .executor(httpExecutor)
                    .build();
        }
        if (scheduler == null || scheduler.isShutdown()) {
            scheduler = Executors.newSingleThreadScheduledExecutor(FilsDaemon.fabrique("NT-Bridge-EventDispatcher"));
            // Vérifie périodiquement si le bot est revenu en ligne pour vider la file
            scheduler.scheduleAtFixedRate(
                    EventDispatcher::tenterVideFileAttente,
                    config.getDelaiVideFileAttente(),
                    config.getDelaiVideFileAttente(),
                    TimeUnit.SECONDS
            );
        }
    }

    /**
     * Arrête proprement les fils du répartiteur (appelé à l'arrêt du serveur) : les envois
     * en cours ont jusqu'à 3 secondes pour aboutir, puis sont interrompus.
     *
     * Rien n'est perdu : un envoi qui échoue ou qui est interrompu passe par
     * {@link EventQueue}, qui écrit la file sur le disque à chaque ajout et la recharge au
     * démarrage suivant. Un événement émis après l'arrêt y va directement.
     */
    public static synchronized void arreter() {
        long echeance = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(DELAI_ARRET_MS);

        ScheduledExecutorService s = scheduler;
        HttpClient c = httpClient;
        ExecutorService e = httpExecutor;
        scheduler = null;
        httpClient = null;
        httpExecutor = null;

        if (s != null) s.shutdown();
        if (c != null) {
            c.shutdown();   // n'accepte plus de requête, laisse finir celles en cours
            try {
                if (!c.awaitTermination(FilsDaemon.restant(echeance))) {
                    c.shutdownNow();
                    NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] Envois vers le bot encore en cours à l'arrêt : interrompus, mis en file.");
                }
            } catch (InterruptedException ex) {
                c.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        FilsDaemon.arreter(s, echeance, "EventDispatcher");
        FilsDaemon.arreter(e, echeance, "EventDispatcher");

        int enAttente = EventQueue.getInstance().taille();
        if (enAttente > 0) {
            NouvelleTerreBridge.LOGGER.info("[EventDispatcher] {} événement(s) non envoyé(s) gardé(s) sur le disque, renvoyé(s) au prochain démarrage.", enAttente);
        }
    }

    /**
     * Exécute une tâche après un délai, sur le fil du répartiteur. Sans fil disponible
     * (serveur en cours d'arrêt), la tâche est ignorée.
     */
    public static void planifier(Runnable tache, long delai, TimeUnit unite) {
        ScheduledExecutorService s = scheduler;
        if (s == null || s.isShutdown()) return;
        try {
            s.schedule(tache, delai, unite);
        } catch (java.util.concurrent.RejectedExecutionException ignore) {
            // arrêté entre-temps
        }
    }

    /**
     * Envoie un événement au bot Discord.
     * Si le bot est offline, l'événement est mis en file d'attente.
     */
    public static void envoyer(String type, Map<String, Object> data) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("type", type);
        payload.put("data", data);
        payload.put("timestamp", System.currentTimeMillis());
        payload.put("secret", config.getSharedSecret());

        String json = GSON.toJson(payload);
        envoyerJson(type, json);
    }

    private static void envoyerJson(String type, String json) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(config.getBotUrl() + "/event"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        HttpClient client = httpClient;
        if (client == null) {
            // Répartiteur arrêté (serveur en cours d'arrêt) : gardé pour le prochain démarrage
            EventQueue.getInstance().ajouter(type, json);
            return;
        }
        // Requête asynchrone pour ne pas bloquer le thread du serveur
        client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    if (response.statusCode() >= 200 && response.statusCode() < 300) {
                        if (!botEnLigne) {
                            NouvelleTerreBridge.LOGGER.info("[EventDispatcher] Bot de nouveau en ligne !");
                            botEnLigne = true;
                        }
                    } else if (response.statusCode() >= 400 && response.statusCode() < 500
                            && response.statusCode() != 408 && response.statusCode() != 429) {
                        // Refus définitif (requête invalide, secret refusé…) : renvoyer
                        // le même événement donnerait la même réponse, indéfiniment.
                        NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] Événement {} refusé par le bot (HTTP {}) — abandonné.",
                            type, response.statusCode());
                    } else {
                        NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] Réponse HTTP {} pour {}", response.statusCode(), type);
                        EventQueue.getInstance().ajouter(type, json);
                    }
                })
                .exceptionally(e -> {
                    NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] Bot hors ligne, mise en file : {} ({})", type, e.getMessage());
                    botEnLigne = false;
                    EventQueue.getInstance().ajouter(type, json);
                    return null;
                });
    }

    /**
     * Tente de vider la file d'attente si le bot est accessible.
     */
    private static void tenterVideFileAttente() {
        EventQueue queue = EventQueue.getInstance();
        if (queue.estVide()) return;
        HttpClient client = httpClient;
        if (client == null) return;

        HttpRequest healthCheck = HttpRequest.newBuilder()
                .uri(URI.create(config.getBotUrl() + "/health"))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        try {
            HttpResponse<Void> response = client.send(healthCheck, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() < 200 || response.statusCode() >= 300) return;
            botEnLigne = true;
        } catch (Exception e) {
            botEnLigne = false;
            return;
        }

        NouvelleTerreBridge.LOGGER.info("[EventDispatcher] Vidage de la file d'attente ({} événements)...", queue.taille());
        for (EventQueue.EvenementEnAttente evt : queue.vider()) {
            envoyerJson(evt.type, evt.json);
        }
        // Resync le marché après reconnexion au bot
        envoyerSyncMarche();
    }

    /** Envoie l'état complet du marché au bot pour resynchronisation. */
    public static void envoyerSyncMarche() {
        List<MarketListing> listings = MarketManager.getInstance().getAll();
        List<Map<String, Object>> liste = new ArrayList<>();
        for (MarketListing l : listings) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", l.id);
            item.put("seller", l.seller);
            item.put("item", l.item);
            item.put("quantity", l.quantity);
            item.put("price", l.pricePerUnit);
            liste.add(item);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("listings", liste);
        envoyer("MARKET_SYNC", data);
        NouvelleTerreBridge.LOGGER.info("[EventDispatcher] MARKET_SYNC envoyé ({} annonce(s)).", listings.size());
    }

    public static boolean isBotEnLigne() {
        return botEnLigne;
    }

    /** Expose le client HTTP partagé pour les autres modules. */
    public static HttpClient getHttpClient() {
        return httpClient;
    }

    /**
     * Interroge le bot pour récupérer le nom RP d'un joueur (prenom + nom de personnage).
     * Endpoint attendu : GET {botBase}/joueur/{uuid}  →  { "nom_rp": "Jean Dupont" }
     * Si le joueur n'a pas encore de personnage confirmé, le bot répond 404 ou sans champ nom_rp.
     * Le callback est toujours exécuté sur le thread principal du serveur Minecraft.
     */
    public static void fetchNomRP(String uuid, MinecraftServer server, Consumer<String> onSuccess) {
        String url = getBotBase() + "/joueur/" + uuid + "?secret=" + URLEncoder.encode(config.getSharedSecret(), StandardCharsets.UTF_8);
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(5))
                .header("X-Secret", config.getSharedSecret())
                .GET()
                .build();
        HttpClient client = httpClient;
        if (client == null) return;   // serveur en cours d'arrêt
        client.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenAccept(resp -> {
                    if (resp.statusCode() != 200) {
                        NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] /joueur/{} → HTTP {} : {}",
                            uuid, resp.statusCode(), resp.body().length() > 300 ? resp.body().substring(0, 300) : resp.body());
                        return;
                    }
                    try {
                        var obj = JsonParser.parseString(resp.body()).getAsJsonObject();
                        if (!obj.has("nom_rp") || obj.get("nom_rp").isJsonNull()) return;
                        String nomRP = obj.get("nom_rp").getAsString().trim();
                        if (nomRP.isEmpty()) return;
                        server.execute(() -> onSuccess.accept(nomRP));
                    } catch (Exception e) {
                        NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] Erreur parsing nom_rp pour {} : {}", uuid, e.getMessage());
                    }
                })
                .exceptionally(e -> {
                    NouvelleTerreBridge.LOGGER.debug("[EventDispatcher] Nom RP indisponible pour {} : {}", uuid, e.getMessage());
                    return null;
                });
    }

    /**
     * Récupère la liste de tous les personnages confirmés depuis le bot.
     * Endpoint attendu : GET {botBase}/personnages
     * → [ { "nom_rp": "Jean Dupont", "pseudo_mc": "Steve", "en_ligne": true }, ... ]
     */
    public static void fetchPersonnages(MinecraftServer server, Consumer<List<Map<String, Object>>> onSuccess) {
        String encodedSecret = URLEncoder.encode(config.getSharedSecret(), StandardCharsets.UTF_8);
        String base = getBotBase();
        NouvelleTerreBridge.LOGGER.info("[EventDispatcher] GET {}/personnages", base);
        String url = base + "/personnages?secret=" + encodedSecret;
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(5))
                .header("X-Secret", config.getSharedSecret())
                .GET()
                .build();
        HttpClient client = httpClient;
        if (client == null) { server.execute(() -> onSuccess.accept(new ArrayList<>())); return; }
        client.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenAccept(resp -> {
                    if (resp.statusCode() != 200) {
                        NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] /personnages → HTTP {} : {}",
                            resp.statusCode(), resp.body().length() > 300 ? resp.body().substring(0, 300) : resp.body());
                        server.execute(() -> onSuccess.accept(new ArrayList<>()));
                        return;
                    }
                    NouvelleTerreBridge.LOGGER.info("[EventDispatcher] /personnages → {} octets reçus", resp.body().length());
                    try {
                        var arr = JsonParser.parseString(resp.body()).getAsJsonArray();
                        List<Map<String, Object>> list = new ArrayList<>();
                        for (var el : arr) {
                            var obj = el.getAsJsonObject();
                            Map<String, Object> entry = new HashMap<>();
                            entry.put("nom_rp",    obj.has("nom_rp")    && !obj.get("nom_rp").isJsonNull()    ? obj.get("nom_rp").getAsString()    : "Inconnu");
                            entry.put("pseudo_mc", obj.has("pseudo_mc") && !obj.get("pseudo_mc").isJsonNull() ? obj.get("pseudo_mc").getAsString() : "");
                            boolean enLigne = false;
                            if (obj.has("en_ligne") && !obj.get("en_ligne").isJsonNull()) {
                                var el2 = obj.get("en_ligne");
                                enLigne = el2.isJsonPrimitive() && (
                                    (el2.getAsJsonPrimitive().isBoolean() && el2.getAsBoolean()) ||
                                    (el2.getAsJsonPrimitive().isNumber()  && el2.getAsInt() != 0) ||
                                    (el2.getAsJsonPrimitive().isString()  && el2.getAsString().equalsIgnoreCase("true")));
                            }
                            entry.put("en_ligne", enLigne);
                            list.add(entry);
                        }
                        server.execute(() -> onSuccess.accept(list));
                    } catch (Exception e) {
                        NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] Erreur parsing /personnages : {}", e.getMessage());
                        server.execute(() -> onSuccess.accept(new ArrayList<>()));
                    }
                })
                .exceptionally(e -> {
                    NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] Registre indisponible : {}", e.getMessage());
                    server.execute(() -> onSuccess.accept(new ArrayList<>()));
                    return null;
                });
    }

    /**
     * Récupère la fiche complète d'un personnage.
     * Endpoint attendu : GET {botBase}/personnages/{pseudo}
     * → { nom_rp, pseudo_mc, en_ligne, metier, age, origine, specialite,
     *     traits, passe, description_physique, description_personnage, objectifs, citation }
     * Callback appelé sur le thread principal du serveur avec null en cas d'erreur.
     */
    public static void fetchPersonnageDetail(String pseudo, MinecraftServer server, Consumer<Map<String, Object>> onResult) {
        String encodedPseudo = URLEncoder.encode(pseudo, StandardCharsets.UTF_8);
        String encodedSecret = URLEncoder.encode(config.getSharedSecret(), StandardCharsets.UTF_8);
        String url = getBotBase() + "/personnages/" + encodedPseudo + "?secret=" + encodedSecret;
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(5))
                .header("X-Secret", config.getSharedSecret())
                .GET()
                .build();
        HttpClient client = httpClient;
        if (client == null) { server.execute(() -> onResult.accept(null)); return; }
        client.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenAccept(resp -> {
                    if (resp.statusCode() != 200) {
                        NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] /personnages/{} → HTTP {}", pseudo, resp.statusCode());
                        server.execute(() -> onResult.accept(null));
                        return;
                    }
                    try {
                        var obj = JsonParser.parseString(resp.body()).getAsJsonObject();
                        Map<String, Object> d = new HashMap<>();
                        d.put("nom_rp",                  jsStr(obj, "nom_rp", ""));
                        d.put("pseudo_mc",               jsStr(obj, "pseudo_mc", pseudo));
                        d.put("en_ligne",                jsBool(obj, "en_ligne"));
                        d.put("metier",                  jsStr(obj, "metier", ""));
                        d.put("age",                     jsInt(obj,  "age",   0));
                        d.put("origine",                 jsStr(obj, "origine", ""));
                        d.put("specialite",              jsStr(obj, "specialite", ""));
                        d.put("traits",                  jsStr(obj, "traits", ""));
                        d.put("passe",                   jsStr(obj, "passe", ""));
                        d.put("description_physique",    jsStr(obj, "description_physique", ""));
                        d.put("description_personnage",  jsStr(obj, "description_personnage", ""));
                        d.put("objectifs",               jsStr(obj, "objectifs", ""));
                        d.put("citation",                jsStr(obj, "citation", ""));
                        server.execute(() -> onResult.accept(d));
                    } catch (Exception e) {
                        NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] Erreur parsing /personnages/{} : {}", pseudo, e.getMessage());
                        server.execute(() -> onResult.accept(null));
                    }
                })
                .exceptionally(e -> {
                    NouvelleTerreBridge.LOGGER.warn("[EventDispatcher] Detail indisponible pour {} : {}", pseudo, e.getMessage());
                    server.execute(() -> onResult.accept(null));
                    return null;
                });
    }

    private static String jsStr(com.google.gson.JsonObject o, String k, String def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : def;
    }
    private static int jsInt(com.google.gson.JsonObject o, String k, int def) {
        try { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsInt() : def; }
        catch (Exception e) { return def; }
    }
    private static boolean jsBool(com.google.gson.JsonObject o, String k) {
        if (!o.has(k) || o.get(k).isJsonNull()) return false;
        var el = o.get(k).getAsJsonPrimitive();
        return (el.isBoolean() && el.getAsBoolean())
            || (el.isNumber()  && el.getAsInt() != 0)
            || (el.isString()  && el.getAsString().equalsIgnoreCase("true"));
    }

    /** Retourne la base de l'URL du bot (sans /event). */
    public static String getBotBase() {
        String url = config.getBotUrl();
        if (url.endsWith("/event")) url = url.substring(0, url.length() - 6);
        if (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        return url;
    }

    public static String getSecret() {
        return config.getSharedSecret();
    }
}
