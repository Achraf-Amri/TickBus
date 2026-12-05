package tickbus.broker;

import java.nio.file.Path;

import tickbus.journal.Journal;
import tickbus.journal.Statistiques;
public class MainBroker {
    public static void main(String[] args) throws Exception{
        int port = 5050;
        if (args.length >0){
            port = Integer.parseInt(args[0]);

        }
        Statistiques stats = new Statistiques();
        Journal journal = new Journal(Path.of("journale-BROKER.txt"));
        new Serveur(port, journal, stats).lancer();
    }
}