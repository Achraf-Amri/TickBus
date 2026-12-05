package tickbus.broker;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import tickbus.protocole.Decodage;
import tickbus.protocole.Decodeur;
import tickbus.protocole.Encodeur;
import tickbus.protocole.Message;

public class ThreadLecture extends Thread {

    private static final int DELAI_HELLO_MS = 5000;
    private static final int MAX_ERREURS_DE_SUITE = 10;

    private final Socket socket;
    private final Broker broker;

    public ThreadLecture(Socket socket, Broker broker) {
        super("lecture");
        this.socket = socket;
        this.broker = broker;
    }

    @Override
    public void run() {
        Client client = null;
        ThreadEcriture ecriture = null;
        try {
            BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

            // 1. HELLO dans les 5 secondes
            socket.setSoTimeout(DELAI_HELLO_MS);
            String premiere;
            try {
                premiere = in.readLine();
            } catch (SocketTimeoutException e) {
                broker.journaliser("ERREUR", "HELLO non recu a temps");
                return;
            }
            socket.setSoTimeout(0);   // plus de délai ensuite

            Decodage d = Decodeur.decoder(premiere);
            if (!d.estValide() || d.getMessage().getType() != Message.Type.HELLO) {
                broker.journaliser("ERREUR", "HELLO attendu");
                return;
            }

            // 2. Enregistrement du client (le nom doit être libre)
            client = new Client(d.getMessage().getNom(), d.getMessage().getRole());
            ecriture = new ThreadEcriture(client, socket);
            ecriture.start();

            if (!broker.enregistrerSiLibre(client)) {
                client.envoyer(Encodeur.err("nom deja utilise"));
                broker.journaliser("ERREUR", "nom deja utilise : " + client.getNom());
                client.envoyer(ThreadEcriture.FIN);
                client = null;            // pas de DEPART : il n'a jamais été enregistré
                return;
            }
            broker.journaliser("CONNEXION", client.getNom());
            client.envoyer(Encodeur.ok());

            // 3. Boucle de lecture
            int erreursDeSuite = 0;
            String ligne;
            while ((ligne = in.readLine()) != null) {
                String refus = null;
                Decodage dl = Decodeur.decoder(ligne);

                if (!dl.estValide()) {
                    refus = dl.getRaison();
                } else {
                    Message m = dl.getMessage();
                    boolean source = client.getRole().equals("PUB");
                    switch (m.getType()) {
                        case PUB -> {
                            if (source) broker.deposer(ElementDiffusion.cotation(m));
                            else refus = "PUB reserve aux sources";
                        }
                        case SUB -> {
                            if (!source) broker.deposer(ElementDiffusion.abonnement(client, m.getValeur()));
                            else refus = "SUB reserve aux terminaux";
                        }
                        case UNSUB -> {
                            if (!source) broker.deposer(ElementDiffusion.desabonnement(client, m.getValeur()));
                            else refus = "UNSUB reserve aux terminaux";
                        }
                        default -> refus = "message non attendu";
                    }
                }

                if (refus == null) {
                    erreursDeSuite = 0;
                } else {
                    erreursDeSuite++;
                    broker.getStats().ligneRefusee();
                    broker.journaliser("ERREUR", refus);
                    client.envoyer(Encodeur.err(refus));
                    if (erreursDeSuite >= MAX_ERREURS_DE_SUITE) {
                        broker.journaliser("ERREUR", "trop de lignes mal formees : " + client.getNom());
                        break;
                    }
                }
            }
        } catch (IOException e) {
            // connexion coupée : on passe à la fin
        } catch (RuntimeException e) {
            // filet de sécurité : rien ne doit sortir du thread
        } finally {
            if (client != null) {
                broker.deposer(ElementDiffusion.depart(client));
                client.envoyer(ThreadEcriture.FIN);
            } else {
                try { socket.close(); } catch (IOException ignore) { }
            }
        }
    }
}