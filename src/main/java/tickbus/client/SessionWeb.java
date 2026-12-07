package tickbus.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import tickbus.horloge.HorlogeLamport;
import tickbus.journal.Journal;

/** Un trader web = un terminal TCP comme MainTerminal, avec son horloge et son journal. */
public class SessionWeb {

    private static final int HISTORIQUE_MAX = 40;
    private static final int FLUX_MAX = 30;

    private final String nom;
    private final Socket socket;
    private final OutputStream out;
    private final BufferedReader in;
    private final Journal journal;
    private final HorlogeLamport horloge = new HorlogeLamport();

    // valeur -> {prix, precedent, stamp}
    private final Map<String, long[]> etat = new TreeMap<>();
    private final Map<String, Deque<Long>> historique = new HashMap<>();
    private final Set<String> suivies = new TreeSet<>();
    private final Deque<String> flux = new ArrayDeque<>();
    private String alerte = "";
    private String message = "";
    private long recus = 0;
    private boolean ferme = false;

    private volatile boolean connecte = true;
    private volatile long dernierAcces = System.currentTimeMillis();

    private SessionWeb(String nom, Socket socket, BufferedReader in, Journal journal) throws IOException {
        this.nom = nom;
        this.socket = socket;
        this.out = socket.getOutputStream();
        this.in = in;
        this.journal = journal;
    }

    /** Ouvre la connexion au broker, envoie HELLO puis un SUB par valeur. */
    public static SessionWeb ouvrir(String nom, String adresse, int port, List<String> valeurs)
            throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(adresse, port), 3000);
            s.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(
                new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            OutputStream o = s.getOutputStream();
            o.write(("HELLO;SUB;" + nom + "\n").getBytes(StandardCharsets.UTF_8));
            o.flush();
            String rep = in.readLine();
            if (!"OK".equals(rep)) {
                throw new IOException(rep == null ? "Broker injoignable" : rep);
            }
            s.setSoTimeout(0);

            Journal j = new Journal(Path.of("journal-" + nom + ".txt"));
            SessionWeb session = new SessionWeb(nom, s, in, j);
            Thread lecteur = new Thread(session::lire, "web-" + nom);
            lecteur.setDaemon(true);
            lecteur.start();
            for (String v : valeurs) {
                session.suivre(v);
            }
            return session;
        } catch (IOException e) {
            try { s.close(); } catch (IOException ignore) { }
            throw e;
        }
    }

    private void lire() {
        try {
            String ligne;
            while ((ligne = in.readLine()) != null) {
                if (ligne.startsWith("TICK;")) {
                    recevoir(ligne);
                } else if (ligne.startsWith("ERR;")) {
                    synchronized (this) { message = ligne.substring(4); }
                }
            }
        } catch (IOException e) {
            // connexion coupee
        } finally {
            synchronized (this) {
                if (!ferme) message = "Connexion fermee par le broker";
            }
            fermer();
        }
    }

    private synchronized void recevoir(String ligne) {
        String[] c = ligne.split(";", -1);
        if (c.length != 5) return;
        long prix, stamp;
        try {
            prix = Long.parseLong(c[3]);
            stamp = Long.parseLong(c[4]);
        } catch (NumberFormatException e) {
            return;
        }
        String valeur = c[2];

        // Regle de reception de Lamport + journal (meme format que MainTerminal)
        long h = horloge.reception(stamp);
        journal.ecrire(nom, "RECEPTION", h, c[1], stamp, valeur, prix, null);

        if (!suivies.contains(valeur)) return;   // TICK en vol apres un UNSUB

        // Controle local : estampilles strictement croissantes pour une meme valeur.
        // (Le dernier prix renvoye a l'abonnement est le premier TICK de sa valeur.)
        long[] ancien = etat.get(valeur);
        if (ancien != null && stamp <= ancien[2]) {
            alerte = "Estampille non croissante sur " + valeur + " : " + stamp + " apres " + ancien[2];
            journal.ecrire(nom, "ERREUR", null, null, null, null, null,
                "estampille non croissante : " + stamp);
        }
        long precedent = ancien == null ? prix : ancien[0];
        etat.put(valeur, new long[] { prix, precedent, stamp });

        Deque<Long> hist = historique.computeIfAbsent(valeur, k -> new ArrayDeque<>());
        hist.addLast(prix);
        if (hist.size() > HISTORIQUE_MAX) hist.removeFirst();

        recus++;
        flux.addFirst(String.format("%s|%d|%d|%s", valeur, prix, stamp, c[1]));
        if (flux.size() > FLUX_MAX) flux.removeLast();
    }

    public void suivre(String valeur) throws IOException {
        synchronized (this) { suivies.add(valeur); }
        envoyer("SUB;" + valeur);
    }

    public void nePlusSuivre(String valeur) throws IOException {
        synchronized (this) {
            suivies.remove(valeur);
            etat.remove(valeur);
            historique.remove(valeur);
        }
        envoyer("UNSUB;" + valeur);
    }

    private void envoyer(String ligne) throws IOException {
        synchronized (out) {
            out.write((ligne + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    public synchronized void effacerAlerte() { alerte = ""; }

    public void toucher() { dernierAcces = System.currentTimeMillis(); }
    public long getDernierAcces() { return dernierAcces; }
    public boolean estConnecte() { return connecte; }

    public synchronized void fermer() {
        if (ferme) return;
        ferme = true;
        connecte = false;
        try { socket.close(); } catch (IOException ignore) { }
        journal.close();
    }

    /** Etat complet de la session, au format JSON. */
    public synchronized String json() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"connecte\":").append(connecte)
          .append(",\"nom\":\"").append(esc(nom)).append('"')
          .append(",\"alerte\":\"").append(esc(alerte)).append('"')
          .append(",\"message\":\"").append(esc(message)).append('"')
          .append(",\"recus\":").append(recus)
          .append(",\"suivies\":[");
        boolean p = true;
        for (String v : suivies) {
            if (!p) sb.append(',');
            p = false;
            sb.append('"').append(esc(v)).append('"');
        }
        sb.append("],\"valeurs\":[");
        p = true;
        for (Map.Entry<String, long[]> e : etat.entrySet()) {
            if (!p) sb.append(',');
            p = false;
            long[] d = e.getValue();
            sb.append("{\"valeur\":\"").append(esc(e.getKey())).append('"')
              .append(",\"prix\":").append(d[0])
              .append(",\"precedent\":").append(d[1])
              .append(",\"stamp\":").append(d[2])
              .append(",\"hist\":[");
            boolean q = true;
            for (long x : historique.getOrDefault(e.getKey(), new ArrayDeque<>())) {
                if (!q) sb.append(',');
                q = false;
                sb.append(x);
            }
            sb.append("]}");
        }
        sb.append("],\"flux\":[");
        p = true;
        for (String f : flux) {
            String[] x = f.split("\\|");
            if (!p) sb.append(',');
            p = false;
            sb.append("{\"valeur\":\"").append(esc(x[0])).append('"')
              .append(",\"prix\":").append(x[1])
              .append(",\"stamp\":").append(x[2])
              .append(",\"id\":\"").append(esc(x[3])).append("\"}");
        }
        return sb.append("]}").toString();
    }

    static String esc(String s) {
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch == '"' || ch == '\\') sb.append('\\').append(ch);
            else if (ch < 0x20) sb.append(' ');
            else sb.append(ch);
        }
        return sb.toString();
    }
}