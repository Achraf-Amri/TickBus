package tickbus.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Random;

import tickbus.horloge.HorlogeLamport;
import tickbus.journal.Journal;

public class MainSource {

    public static void main(String[] args) throws Exception {
        if (args.length < 4) {
            System.err.println("Usage : MainSource <nom> <adresse> <port> <valeurs,separees,par,virgule> [cadence_ms] [graine]");
            return;
        }
        String nom = args[0];
        String adresse = args[1];
        int port = Integer.parseInt(args[2]);
        String[] valeurs = args[3].split(",");
        long cadence = args.length > 4 ? Long.parseLong(args[4]) : 50;
        long graine = args.length > 5 ? Long.parseLong(args[5]) : System.nanoTime();
        int nbCotations = args.length > 6 ? Integer.parseInt(args[6]) : Integer.MAX_VALUE;

        HorlogeLamport horloge = new HorlogeLamport();
        Random hasard = new Random(graine);
        long[] prix = new long[valeurs.length];
        for (int i = 0; i < prix.length; i++) {
            prix[i] = 5000 + hasard.nextInt(20000);   // prix de départ en millimes
        }

        try (Journal journal = new Journal(Path.of("journal-" + nom + ".txt"));
             Socket socket = new Socket(adresse, port)) {

            OutputStream out = socket.getOutputStream();
            BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

            envoyer(out, "HELLO;PUB;" + nom);
            String reponse = in.readLine();
            if (!"OK".equals(reponse)) {
                System.err.println("Refuse par le broker : " + reponse);
                return;
            }

            // On lit (et ignore) les réponses du broker dans un thread à part
            Thread lecteur = new Thread(() -> {
                try {
                    while (in.readLine() != null) { }
                } catch (IOException e) { }
            });
            lecteur.setDaemon(true);
            lecteur.start();

            for (int n = 1; n <= nbCotations; n++) {
                int i = hasard.nextInt(valeurs.length);
                // variation de +/- 50 millimes, jamais sous 1
                prix[i] = Math.max(1, prix[i] + hasard.nextInt(101) - 50);

                String id = nom + "-" + n;
                long h = horloge.envoi();
                journal.ecrire(nom, "ENVOI", h, id, h, valeurs[i], prix[i], null);
                envoyer(out, "PUB;" + id + ";" + valeurs[i] + ";" + prix[i] + ";" + h);

                Thread.sleep(cadence);
            }
        } catch (IOException e) {
            System.err.println("Connexion perdue : " + e.getMessage());
        }
    }

    private static void envoyer(OutputStream out, String ligne) throws IOException {
        out.write((ligne + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}