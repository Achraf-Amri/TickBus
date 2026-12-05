package tickbus.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import tickbus.horloge.HorlogeLamport;
import tickbus.journal.Journal;

public class MainTerminal {

    public static void main(String[] args) throws Exception {
        if (args.length < 4) {
            System.err.println("Usage : MainTerminal <nom> <adresse> <port> <valeurs,separees,par,virgule>");
            return;
        }
        String nom = args[0];
        String adresse = args[1];
        int port = Integer.parseInt(args[2]);
        String[] valeurs = args[3].split(",");

        HorlogeLamport horloge = new HorlogeLamport();

        try (Journal journal = new Journal(Path.of("journal-" + nom + ".txt"));
             Socket socket = new Socket(adresse, port)) {

            OutputStream out = socket.getOutputStream();
            BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

            envoyer(out, "HELLO;SUB;" + nom);
            String reponse = in.readLine();
            if (!"OK".equals(reponse)) {
                System.err.println("Refuse par le broker : " + reponse);
                return;
            }
            for (String v : valeurs) {
                envoyer(out, "SUB;" + v);
            }

            long dernierStamp = 0;
            String ligne;
            while ((ligne = in.readLine()) != null) {
                if (!ligne.startsWith("TICK;")) {
                    continue;   // OK / ERR : on ignore
                }
                String[] c = ligne.split(";", -1);
                if (c.length != 5) {
                    journal.ecrire(nom, "ERREUR", null, null, null, null, null, "TICK mal forme");
                    continue;
                }
                String id = c[1];
                String valeur = c[2];
                long prix = Long.parseLong(c[3]);
                long stamp = Long.parseLong(c[4]);

                long h = horloge.reception(stamp);
                journal.ecrire(nom, "RECEPTION", h, id, stamp, valeur, prix, null);

                if (stamp <= dernierStamp) {
                    System.out.println("ALERTE : estampille " + stamp
                            + " non superieure a la precedente " + dernierStamp);
                    journal.ecrire(nom, "ERREUR", null, null, null, null, null,
                            "estampille non croissante : " + stamp);
                }
                dernierStamp = stamp;

                System.out.printf("%-6s %d,%03d DT  stamp=%d%n",
                        valeur, prix / 1000, prix % 1000, stamp);
            }
            System.out.println("Connexion fermee par le broker.");
        } catch (IOException e) {
            System.err.println("Connexion perdue : " + e.getMessage());
        }
    }

    private static void envoyer(OutputStream out, String ligne) throws IOException {
        out.write((ligne + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}