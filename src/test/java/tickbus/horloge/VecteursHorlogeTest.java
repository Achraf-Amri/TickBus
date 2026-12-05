package tickbus.horloge;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

class VecteursHorlogeTest{
    @Test
    void rejoueLesScenarios()throws Exception { {
        List<String> lines = Files.readAllLines(Paths.get("exemples","vecteurs-horloge.txt"));

        HorlogeLamport h = null;
        String scenario = "";
        int numeroLigne = 0;
        for (String ligne : lines) {
            numeroLigne ++;
            if (ligne.isBlank()){
                continue;

            }
            String[] champs = ligne.split(";", -1);
            if (champs[0].equals("SCENARIO")){
                scenario = champs[1];
                h =new HorlogeLamport();
                continue;
            }
            String operation = champs[0];
            long attendu = Long.parseLong(champs[2]);
            long obtenu;


            switch(operation){
                case "LOCAL" -> obtenu = h.evenementLocal();
                case "ENVOI" -> obtenu = h.envoi();
                case "RECEPTION" -> obtenu = h.reception(Long.parseLong(champs[1]));
                default ->{
                    fail("Operation inconnue ligne "  + numeroLigne + " : " + operation);
                    return;
                    
                }

            }
            assertEquals(attendu,obtenu, "Scenarion " + scenario + " , ligne " + numeroLigne + " (" + ligne +")");
        }
    }
}}