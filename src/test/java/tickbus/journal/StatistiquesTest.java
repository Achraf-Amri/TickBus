package tickbus.journal;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class StatistiquesTest {

    @Test
    void envoisCompteParAbonne() {
        Statistiques s = new Statistiques();
        s.cotationRecue();
        s.cotationDiffusee();
        s.envoiTerminal();
        s.envoiTerminal();
        s.envoiTerminal(); // 3 abonnés
        assertEquals(1, s.getCotationsDiffusees());
        assertEquals(3, s.getEnvoisTerminaux());
    }

    @Test
    void clientsMonteEtDescend() {
        Statistiques s = new Statistiques();
        s.clientConnecte();
        s.clientConnecte();
        s.clientDeconnecte();
        assertEquals(1, s.getClientsConnectes());
    }

    @Test
    void concurrence() throws InterruptedException {
        Statistiques s = new Statistiques();
        Thread[] threads = new Thread[8];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> {
                for (int j = 0; j < 10_000; j++) s.cotationRecue();
            });
            threads[i].start();
        }
        for (Thread t : threads) t.join();
        assertEquals(80_000, s.getCotationsRecues());
    }
}