package tickbus.protocole;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DecodeurTest {

    @Test
    void pubValide() {
        Decodage d = Decodeur.decoder("PUB;PUB1-17;SFBT;10200;5");
        assertTrue(d.estValide());
        assertEquals(Message.Type.PUB, d.getMessage().getType());
        assertEquals("SFBT", d.getMessage().getValeur());
        assertEquals(10200, d.getMessage().getPrix());
        assertEquals(5, d.getMessage().getStamp());
    }

    @Test
    void subValide() {
        Decodage d = Decodeur.decoder("SUB;SFBT");
        assertTrue(d.estValide());
        assertEquals("SFBT", d.getMessage().getValeur());
    }

    @Test
    void prixNegatifRefuse() {
        Decodage d = Decodeur.decoder("PUB;PUB1-17;SFBT;-5;5");
        assertFalse(d.estValide());
        assertEquals("prix invalide", d.getRaison());
    }

    @Test
    void ligneVideRefusee() {
        assertFalse(Decodeur.decoder("").estValide());
    }

    @Test
    void ligneAbsurdeNeLancePasDException() {
        assertDoesNotThrow(() -> Decodeur.decoder("???;;;;;;"));
    }
}