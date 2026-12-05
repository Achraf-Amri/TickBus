package tickbus.protocole;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EncodeurTest {

    @Test
    void tickAvecChamps() {
        assertEquals("TICK;BRK-42;SFBT;10200;10",
                Encodeur.tick("BRK-42", "SFBT", 10200, 10));
    }

    @Test
    void tickAvecMessage() {
        Message m = Message.tick("BRK-42", "SFBT", 10200, 10);
        assertEquals("TICK;BRK-42;SFBT;10200;10", Encodeur.tick(m));
    }

    @Test
    void okEtErr() {
        assertEquals("OK", Encodeur.ok());
        assertEquals("ERR;prix invalide", Encodeur.err("prix invalide"));
    }

    @Test
    void aller_retour_pub() {
        // Ce que l'encodeur écrit pour un TICK a la même forme qu'un PUB : on le vérifie
        // en décodant un PUB fabriqué à la main avec les mêmes champs.
        Decodage d = Decodeur.decoder("PUB;PUB1-17;SFBT;10200;5");
        Message m = d.getMessage();
        assertEquals("TICK;PUB1-17;SFBT;10200;5", Encodeur.tick(m));
    }
}