package tickbus.horloge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HorlogeLamportTest {

    @Test
    void exempleDuContrat() {
        HorlogeLamport h = new HorlogeLamport();
        assertEquals(1, h.evenementLocal());
        assertEquals(2, h.envoi());
        assertEquals(8, h.reception(7));
        assertEquals(9, h.reception(2));
    }
    @Test 
    void concurrence() throws InterruptedException {
    HorlogeLamport h = new HorlogeLamport();
    int nbThreads = 8;
    int evenementsParThread = 10000;
    Thread[] threads = new Thread [nbThreads];
    for (int i =0; i< nbThreads ; i++){
        threads[i] = new Thread(()->{
            for(int j = 0; j< evenementsParThread;j++){
                h.evenementLocal();
            }
        });
        threads[i].start();
    }
    for (Thread t: threads){
        t.join();
    }
    assertEquals(80000, h.valeur());
}}