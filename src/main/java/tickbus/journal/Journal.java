package tickbus.journal;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class Journal implements AutoCloseable {

    private final Writer sortie;

    // ecrit dans un fichier 
    public Journal(Path fichier) throws IOException {
        this.sortie = new BufferedWriter(
            Files.newBufferedWriter(fichier, StandardCharsets.UTF_8));
    }

    // Écrit dans un Writer quelconque (pratique pour les tests)
    public Journal(Writer sortie) {
        this.sortie = sortie;
    }

    // Seule methode decriture : une ligne de 8 champs
    public synchronized void ecrire(String acteur, String type, Long horloge,
                                    String msgId, Long stampMsg, String valeur,
                                    Long prix, String ref) {
        String ligne = texte(acteur) + ";" + texte(type) + ";" + texte(horloge) + ";"
                + texte(msgId) + ";" + texte(stampMsg) + ";" + texte(valeur) + ";"
                + texte(prix) + ";" + texte(ref) + "\n";
        try {
            sortie.write(ligne);
            sortie.flush();
        } catch (IOException e) {
            System.err.println("Erreur d'ecriture du journal : " + e.getMessage());
        }
    }

    private static String texte(Object o) {
        return o == null ? "" : o.toString();
    }

    @Override
    public synchronized void close() {
        try {
            sortie.close();
        } catch (IOException e) {
            // rien faire a la fermeture
        }
    }
}