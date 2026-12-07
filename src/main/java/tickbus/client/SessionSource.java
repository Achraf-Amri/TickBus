package tickbus.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Random;

import tickbus.horloge.HorlogeLamport;
import tickbus.journal.Journal;

public class SessionSource {
    private final String nom;
    private final Socket socket;
    private final OutputStream out;
    private final Journal journal;
    private final HorlogeLamport horloge = new HorlogeLamport();
    private long numero = 0;
    private volatile boolean auto = false;
    private volatile long dernierAcces = System.currentTimeMillis();

    private SessionSource(String nom, Socket s, Journal j) throws IOException {
        this.nom = nom;
        this.socket = s;
        this.out = s.getOutputStream();
        this.journal = j;
    }

    public static SessionSource ouvrir(String nom, String adresse, int port) throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(adresse, port), 3000);
            s.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(
                new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            s.getOutputStream().write(("HELLO;PUB;" + nom + "\n").getBytes(StandardCharsets.UTF_8));
            s.getOutputStream().flush();
            String rep = in.readLine();
            if (!"OK".equals(rep)) throw new IOException(rep == null ? "Broker injoignable" : rep);
            s.setSoTimeout(0);
            SessionSource ss = new SessionSource(nom, s, new Journal(Path.of("journal-" + nom + ".txt")));
            Thread vide = new Thread(() -> {
                try { while (in.readLine() != null) { } } catch (IOException e) { }
            });
            vide.setDaemon(true);
            vide.start();
            return ss;
        } catch (IOException e) {
            try { s.close(); } catch (IOException ignore) { }
            throw e;
        }
    }

    public synchronized void publier(String valeur, long prix) throws IOException {
        numero++;
        String id = nom + "-" + numero;
        long h = horloge.envoi();
        journal.ecrire(nom, "ENVOI", h, id, h, valeur, prix, null);
        out.write(("PUB;" + id + ";" + valeur + ";" + prix + ";" + h + "\n")
            .getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    public void demarrerAuto(String[] valeurs, long cadenceMs, long graine) {
        if (auto) return;
        auto = true;
        Thread t = new Thread(() -> {
            Random r = new Random(graine);
            long[] prix = new long[valeurs.length];
            for (int i = 0; i < prix.length; i++) prix[i] = 5000 + r.nextInt(20000);
            try {
                while (auto) {
                    int i = r.nextInt(valeurs.length);
                    prix[i] = Math.max(1, prix[i] + r.nextInt(101) - 50);
                    publier(valeurs[i], prix[i]);
                    Thread.sleep(cadenceMs);
                }
            } catch (Exception e) {
                auto = false;
            }
        }, "auto-" + nom);
        t.setDaemon(true);
        t.start();
    }

    public void arreterAuto() { auto = false; }
    public boolean estAuto() { return auto; }
    public void toucher() { dernierAcces = System.currentTimeMillis(); }
    public long getDernierAcces() { return dernierAcces; }
    public boolean estConnecte() { return !socket.isClosed(); }
    public synchronized long getNumero() { return numero; }

    public synchronized void fermer() {
        auto = false;
        try { socket.close(); } catch (IOException ignore) { }
        journal.close();
    }
}