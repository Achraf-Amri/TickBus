package tickbus.broker;

import org.junit.jupiter.api.Test;
import tickbus.journal.Journal;
import tickbus.journal.Statistiques;
import tickbus.protocole.Message;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BrokerTest {

    @Test
    void troisTerminauxRecoiventLaMemeSuite() throws Exception {
        Statistiques stats = new Statistiques();
        Broker broker = new Broker(new Journal(new StringWriter()), stats);

        Client t1 = new Client("t1", "SUB");
        Client t2 = new Client("t2", "SUB");
        Client t3 = new Client("t3", "SUB");
        broker.enregistrer(t1);
        broker.enregistrer(t2);
        broker.enregistrer(t3);

        broker.demarrer();

        // Les 3 terminaux s'abonnent à SFBT
        broker.deposer(ElementDiffusion.abonnement(t1, "SFBT"));
        broker.deposer(ElementDiffusion.abonnement(t2, "SFBT"));
        broker.deposer(ElementDiffusion.abonnement(t3, "SFBT"));

        // 100 cotations
        for (int i = 1; i <= 100; i++) {
            broker.deposer(ElementDiffusion.cotation(
                Message.pub("PUB1-" + i, "SFBT", 10000 + i, i)));
        }

        broker.arreter();   // laisse la file se vider, puis s'arrête

        List<String> r1 = ticks(t1);
        List<String> r2 = ticks(t2);
        List<String> r3 = ticks(t3);

        assertEquals(100, r1.size());
        assertEquals(r1, r2);
        assertEquals(r1, r3);
        assertEquals(100, stats.getCotationsRecues());
        assertEquals(100, stats.getCotationsDiffusees());
        assertEquals(300, stats.getEnvoisTerminaux());
    }

    // Récupère les lignes TICK d'un client (en ignorant les OK)
    private static List<String> ticks(Client c) {
        List<String> res = new ArrayList<>();
        for (String ligne : c.getSortie()) {
            if (ligne.startsWith("TICK;")) res.add(ligne);
        }
        return res;
    }
}