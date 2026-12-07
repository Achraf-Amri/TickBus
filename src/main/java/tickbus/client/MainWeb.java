package tickbus.client;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Passerelle web : pages trader (/) et source (/source), une connexion TCP par session. */
public class MainWeb {

    private static final Pattern NOM = Pattern.compile("[A-Za-z0-9_-]{1,20}");
    private static final Pattern VALEUR = Pattern.compile("[A-Z0-9]{1,10}");
    private static final long INACTIVITE_MS = 30_000;

    private static final Map<String, SessionWeb> sessions = new ConcurrentHashMap<>();
    private static final Map<String, SessionSource> sources = new ConcurrentHashMap<>();
    private static String adresseBroker = "localhost";
    private static int portBroker = 5050;

    private interface Action {
        String executer(Map<String, String> p) throws Exception;
    }

    private static byte[] charger(String chemin) throws IOException {
        try (InputStream is = MainWeb.class.getResourceAsStream(chemin)) {
            if (is == null) throw new IOException("Ressource introuvable : " + chemin);
            return is.readAllBytes();
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0) adresseBroker = args[0];
        if (args.length > 1) portBroker = Integer.parseInt(args[1]);
        int portHttp = args.length > 2 ? Integer.parseInt(args[2]) : 8080;

        byte[] pageTrader;
        byte[] pageSource;
        try {
            pageTrader = charger("/web/index.html");
            pageSource = charger("/web/source.html");
        } catch (IOException e) {
            System.err.println(e.getMessage() + " (mvn clean compile ?)");
            return;
        }

        HttpServer http = HttpServer.create(
            new InetSocketAddress(InetAddress.getLoopbackAddress(), portHttp), 0);

        http.createContext("/", ex -> {
            String chemin = ex.getRequestURI().getPath();
            if (chemin.equals("/") || chemin.equals("/trader")) {
                repondre(ex, 200, "text/html; charset=utf-8", pageTrader);
            } else if (chemin.equals("/source")) {
                repondre(ex, 200, "text/html; charset=utf-8", pageSource);
            } else {
                repondre(ex, 404, "text/plain; charset=utf-8",
                    "Introuvable".getBytes(StandardCharsets.UTF_8));
            }
        });

        // ---------- Traders (role SUB) ----------
        http.createContext("/api/connect", ex -> action(ex, "POST", p -> {
            String nom = p.getOrDefault("nom", "");
            if (!NOM.matcher(nom).matches()) {
                return erreur("Nom invalide : lettres, chiffres, - et _ (20 max)");
            }
            List<String> valeurs = lireValeurs(p.getOrDefault("valeurs", ""));
            synchronized (sessions) {
                SessionWeb ancienne = sessions.get(nom);
                if (ancienne != null && ancienne.estConnecte()) {
                    return erreur("Nom deja utilise");
                }
                sessions.remove(nom);
                sessions.put(nom, SessionWeb.ouvrir(nom, adresseBroker, portBroker, valeurs));
            }
            return "{\"ok\":true}";
        }));

        http.createContext("/api/sub", ex -> action(ex, "POST", p -> {
            SessionWeb s = session(p);
            if (s == null) return erreur("Session inconnue");
            String v = p.getOrDefault("valeur", "");
            if (!VALEUR.matcher(v).matches()) return erreur("Valeur invalide : A-Z et 0-9, 10 max");
            s.suivre(v);
            return "{\"ok\":true}";
        }));

        http.createContext("/api/unsub", ex -> action(ex, "POST", p -> {
            SessionWeb s = session(p);
            if (s == null) return erreur("Session inconnue");
            String v = p.getOrDefault("valeur", "");
            if (!VALEUR.matcher(v).matches()) return erreur("Valeur invalide");
            s.nePlusSuivre(v);
            return "{\"ok\":true}";
        }));

        http.createContext("/api/clear", ex -> action(ex, "POST", p -> {
            SessionWeb s = session(p);
            if (s != null) s.effacerAlerte();
            return "{\"ok\":true}";
        }));

        http.createContext("/api/disconnect", ex -> action(ex, "POST", p -> {
            SessionWeb s = sessions.remove(p.getOrDefault("nom", ""));
            if (s != null) s.fermer();
            return "{\"ok\":true}";
        }));

        http.createContext("/api/state", ex -> action(ex, "GET", p -> {
            SessionWeb s = session(p);
            if (s == null) return "{\"connecte\":false,\"message\":\"Session terminee\"}";
            s.toucher();
            return s.json();
        }));

        // ---------- Sources (role PUB) ----------
        http.createContext("/api/pub/connect", ex -> action(ex, "POST", p -> {
            String nom = p.getOrDefault("nom", "");
            if (!NOM.matcher(nom).matches()) return erreur("Nom invalide");
            synchronized (sources) {
                SessionSource old = sources.get(nom);
                if (old != null && old.estConnecte()) return erreur("Nom deja utilise");
                sources.put(nom, SessionSource.ouvrir(nom, adresseBroker, portBroker));
            }
            return "{\"ok\":true}";
        }));

        http.createContext("/api/pub/send", ex -> action(ex, "POST", p -> {
            SessionSource s = source(p);
            if (s == null) return erreur("Source inconnue");
            String v = p.getOrDefault("valeur", "").trim().toUpperCase();
            if (!VALEUR.matcher(v).matches()) return erreur("Valeur invalide");
            long prix;
            try {
                prix = Math.round(Double.parseDouble(p.getOrDefault("prix", "0").replace(',', '.')) * 1000);
            } catch (NumberFormatException e) {
                return erreur("Prix invalide");
            }
            if (prix <= 0) return erreur("Prix invalide");
            s.toucher();
            s.publier(v, prix);
            return "{\"ok\":true,\"envoyes\":" + s.getNumero() + "}";
        }));

        http.createContext("/api/pub/auto", ex -> action(ex, "POST", p -> {
            SessionSource s = source(p);
            if (s == null) return erreur("Source inconnue");
            s.toucher();
            if ("0".equals(p.get("actif"))) {
                s.arreterAuto();
            } else {
                String[] vals = lireValeurs(p.getOrDefault("valeurs", "SFBT")).toArray(new String[0]);
                if (vals.length == 0) return erreur("Aucune valeur");
                s.demarrerAuto(vals, Long.parseLong(p.getOrDefault("cadence", "500")),
                    Long.parseLong(p.getOrDefault("graine", "42")));
            }
            return "{\"ok\":true,\"envoyes\":" + s.getNumero() + "}";
        }));

        http.createContext("/api/pub/state", ex -> action(ex, "GET", p -> {
            SessionSource s = source(p);
            if (s == null) return erreur("Source inconnue");
            s.toucher();
            return "{\"ok\":true,\"envoyes\":" + s.getNumero() + ",\"auto\":" + s.estAuto() + "}";
        }));

        http.createContext("/api/pub/disconnect", ex -> action(ex, "POST", p -> {
            SessionSource s = sources.remove(p.getOrDefault("nom", ""));
            if (s != null) s.fermer();
            return "{\"ok\":true}";
        }));

        http.start();

        // Gardien : ferme les sessions dont la page n'interroge plus la passerelle
        ScheduledExecutorService gardien = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "gardien-web");
            t.setDaemon(true);
            return t;
        });
        gardien.scheduleAtFixedRate(() -> {
            long maintenant = System.currentTimeMillis();
            for (Map.Entry<String, SessionWeb> e : sessions.entrySet()) {
                SessionWeb s = e.getValue();
                if (!s.estConnecte() || maintenant - s.getDernierAcces() > INACTIVITE_MS) {
                    s.fermer();
                    sessions.remove(e.getKey(), s);
                }
            }
            for (Map.Entry<String, SessionSource> e : sources.entrySet()) {
                SessionSource s = e.getValue();
                if (!s.estConnecte() || maintenant - s.getDernierAcces() > INACTIVITE_MS) {
                    s.fermer();
                    sources.remove(e.getKey(), s);
                }
            }
        }, 5, 5, TimeUnit.SECONDS);

        System.out.println("Trader : http://localhost:" + portHttp + "/   Source : http://localhost:"
            + portHttp + "/source   (broker " + adresseBroker + ":" + portBroker + ")");
    }

    private static SessionWeb session(Map<String, String> p) {
        SessionWeb s = sessions.get(p.getOrDefault("nom", ""));
        return (s != null && s.estConnecte()) ? s : null;
    }

    private static SessionSource source(Map<String, String> p) {
        SessionSource s = sources.get(p.getOrDefault("nom", ""));
        return (s != null && s.estConnecte()) ? s : null;
    }

    private static List<String> lireValeurs(String texte) {
        List<String> res = new ArrayList<>();
        for (String v : texte.split(",")) {
            v = v.trim().toUpperCase();
            if (v.isEmpty() || res.contains(v)) continue;
            if (!VALEUR.matcher(v).matches()) {
                throw new IllegalArgumentException("Valeur invalide : " + v);
            }
            res.add(v);
        }
        return res;
    }

    private static void action(HttpExchange ex, String methode, Action a) throws IOException {
        String json;
        try {
            if (!ex.getRequestMethod().equals(methode)) {
                json = erreur("Methode " + methode + " attendue");
            } else {
                json = a.executer(params(ex.getRequestURI()));
            }
        } catch (Exception e) {
            json = erreur(e.getMessage() == null ? "Erreur interne" : e.getMessage());
        }
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        repondre(ex, 200, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    private static String erreur(String msg) {
        return "{\"ok\":false,\"erreur\":\"" + SessionWeb.esc(msg) + "\"}";
    }

    private static Map<String, String> params(URI uri) {
        Map<String, String> m = new HashMap<>();
        String q = uri.getRawQuery();
        if (q == null) return m;
        for (String kv : q.split("&")) {
            int i = kv.indexOf('=');
            String k = URLDecoder.decode(i < 0 ? kv : kv.substring(0, i), StandardCharsets.UTF_8);
            String v = i < 0 ? "" : URLDecoder.decode(kv.substring(i + 1), StandardCharsets.UTF_8);
            m.put(k, v);
        }
        return m;
    }

    private static void repondre(HttpExchange ex, int code, String type, byte[] corps) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(code, corps.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(corps);
        }
    }
}