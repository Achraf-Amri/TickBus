package tickbus.broker;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import tickbus.journal.Journal;
import tickbus.journal.Statistiques;

public class Serveur {

    private final int port;
    private final Broker broker;
    private final Journal journal;
    private final Statistiques stats;
    private ServerSocket serveurSocket;
    private volatile boolean actif = true;

    public Serveur(int port, Journal journal, Statistiques stats) {
        this.port = port;
        this.journal = journal;
        this.stats = stats;
        this.broker = new Broker(journal, stats);
    }

    public void lancer() throws IOException {
        serveurSocket = new ServerSocket(port);
        broker.demarrer();
        System.out.println("TickBus demarre sur le port " + port + " (tapez stats ou stop)");

        // Statistiques toutes les 10 secondes
        ScheduledExecutorService planif = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "stats");
            t.setDaemon(true);
            return t;
        });
        planif.scheduleAtFixedRate(() -> System.out.println("[stats] " + stats),
                10, 10, TimeUnit.SECONDS);

        // Commandes console dans un thread à part
        Thread console = new Thread(this::lireConsole, "console");
        console.setDaemon(true);
        console.start();

        // Boucle d'acceptation
        while (actif) {
            try {
                Socket s = serveurSocket.accept();
                new ThreadLecture(s, broker).start();
            } catch (IOException e) {
                if (actif) System.err.println("Erreur accept : " + e.getMessage());
            }
        }
       planif.shutdownNow();
        try {
            broker.arreter();
            broker.fermerClients();
            Thread.sleep(500);   // laisse les threads d'écriture finir
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        journal.close();
        System.out.println("TickBus arrete.");



        /*
        planif.shutdownNow();
        try {
            broker.arreter();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        journal.close();
        System.out.println("TickBus arrete.");*/
    }

    private void lireConsole() {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in))) {
            String cmd;
            while ((cmd = in.readLine()) != null) {
                cmd = cmd.trim();
                if (cmd.equals("stats")) {
                    System.out.println("[stats] " + stats);
                } else if (cmd.equals("stop")) {
                    arreter();
                    return;
                }
            }
        } catch (IOException e) {
            // console fermée
        }
    }

    public void arreter() {
        actif = false;
        try {
            if (serveurSocket != null) serveurSocket.close();   // débloque accept()
        } catch (IOException ignore) { }
    }
}