package tickbus.protocole;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MessageTest {

    @Test
    void fabriquePub() {
        Message m = Message.pub("PUB1-17", "SFBT", 10200, 5);
        assertEquals(Message.Type.PUB, m.getType());
        assertEquals("PUB1-17", m.getId());
        assertEquals("SFBT", m.getValeur());
        assertEquals(10200, m.getPrix());
        assertEquals(5, m.getStamp());
    }
}