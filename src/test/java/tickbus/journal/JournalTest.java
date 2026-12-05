package tickbus.journal;

import org.junit.jupiter.api.Test;
import java.io.StringWriter;
import static org.junit.jupiter.api.Assertions.assertEquals;

class JournalTest {

    @Test
    void lesQuatreLignesDuContrat() {
        StringWriter sw = new StringWriter();
        Journal j = new Journal(sw);

        j.ecrire("PUB1", "ENVOI", 5L, "PUB1-17", 5L, "SFBT", 10200L, null);
        j.ecrire("BROKER", "RECEPTION", 9L, "PUB1-17", 5L, "SFBT", 10200L, null);
        j.ecrire("BROKER", "DIFFUSION", 10L, "BRK-42", 10L, "SFBT", 10200L, "PUB1-17");
        j.ecrire("SUB3", "RECEPTION", 11L, "BRK-42", 10L, "SFBT", 10200L, null);

        String attendu =
            "PUB1;ENVOI;5;PUB1-17;5;SFBT;10200;\n" +
            "BROKER;RECEPTION;9;PUB1-17;5;SFBT;10200;\n" +
            "BROKER;DIFFUSION;10;BRK-42;10;SFBT;10200;PUB1-17\n" +
            "SUB3;RECEPTION;11;BRK-42;10;SFBT;10200;\n";

        assertEquals(attendu, sw.toString());
    }

    @Test
    void ligneDInformationSansHorloge() {
        StringWriter sw = new StringWriter();
        Journal j = new Journal(sw);

        j.ecrire("BROKER", "CONNEXION", null, null, null, null, null, "t1");

        assertEquals("BROKER;CONNEXION;;;;;;t1\n", sw.toString());
    }
}