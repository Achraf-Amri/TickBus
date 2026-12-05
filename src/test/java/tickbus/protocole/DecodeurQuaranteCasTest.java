package tickbus.protocole;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class DecodeurQuaranteCasTest {

    // 20 lignes valides
    @ParameterizedTest
    @ValueSource(strings = {
        "HELLO;PUB;PUB1",
        "HELLO;SUB;t1",
        "HELLO;SUB;terminal-2",
        "HELLO;PUB;source_A",
        "SUB;SFBT",
        "SUB;BIAT",
        "SUB;ABCDEFGHIJ",
        "SUB;A",
        "SUB;X1Y2Z3",
        "UNSUB;SFBT",
        "UNSUB;BIAT",
        "UNSUB;A1",
        "PUB;PUB1-1;SFBT;10200;1",
        "PUB;PUB1-17;SFBT;10200;5",
        "PUB;PUB2-3;BIAT;98500;12",
        "PUB;S-1;SFBT;1;1",
        "PUB;PUB3-200;ATB;2147483648;99999",
        "PUB;PUB1-2;TUNTEL;5000;7",
        "PUB;x;A;1;1",
        "PUB;PUB1-9;ABCDEFGHIJ;10;3"
    })
    void lignesValides(String ligne) {
        Decodage d = Decodeur.decoder(ligne);
        assertTrue(d.estValide(), "devrait etre valide : " + ligne);
        assertNotNull(d.getMessage());
    }

    // 20 lignes mal formées
    @ParameterizedTest
    @ValueSource(strings = {
        "",                              // ligne vide
        "HELLO",                         // champs manquants
        "HELLO;SUB",                     // nom manquant
        "HELLO;ADMIN;t1",                // role invalide
        "HELLO;SUB;",                    // nom vide
        "SUB",                           // champ manquant
        "SUB;",                          // valeur vide
        "SUB;sfbt",                      // minuscules
        "SUB;SF-BT",                     // caractere interdit
        "SUB;ABCDEFGHIJK",               // 11 caracteres
        "SUB;SFBT;EXTRA",                // trop de champs
        "UNSUB;",                        // valeur vide
        "PUB;PUB1-1;SFBT;10200",         // champ manquant
        "PUB;PUB1-1;SFBT;-5;5",          // prix negatif
        "PUB;PUB1-1;SFBT;0;5",           // prix nul
        "PUB;PUB1-1;SFBT;abc;5",         // prix texte
        "PUB;PUB1-1;SFBT;10200;abc",     // texte a la place de l'estampille
        "PUB;PUB1-1;SFBT;10200;0",       // estampille < 1
        "TICK;BRK-1;SFBT;10200;5",       // type reserve au broker
        "FOO;bar"                        // type inconnu
    })
    void lignesMalFormees(String ligne) {
        Decodage d = assertDoesNotThrow(() -> Decodeur.decoder(ligne));
        assertFalse(d.estValide(), "devrait etre refusee : " + ligne);
        assertNotNull(d.getRaison());
    }

    // Cas particuliers qui ne tiennent pas dans @ValueSource
    @Test
    void ligneDeDixMilleCaracteres() {
        String ligne = "PUB;" + "A".repeat(10_000);
        Decodage d = assertDoesNotThrow(() -> Decodeur.decoder(ligne));
        assertFalse(d.estValide());
        assertEquals("ligne trop longue", d.getRaison());
    }

    @Test
    void ligneNull() {
        Decodage d = assertDoesNotThrow(() -> Decodeur.decoder(null));
        assertFalse(d.estValide());
    }
}