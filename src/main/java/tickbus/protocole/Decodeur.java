package tickbus.protocole;

public class Decodeur {

    public static final int LONGUEUR_MAX = 200;

    public static Decodage decoder(String ligne) {
        try {
            return decoderInterne(ligne);
        } catch (RuntimeException e) {
            // Filet de sécurité : rien ne doit sortir du décodeur
            return Decodage.refus("ligne illisible");
        }
    }

    private static Decodage decoderInterne(String ligne) {
        if (ligne == null || ligne.isEmpty()) {
            return Decodage.refus("ligne vide");
        }
        if (ligne.length() > LONGUEUR_MAX) {
            return Decodage.refus("ligne trop longue");
        }

        String[] champs = ligne.split(";", -1);

        switch (champs[0]) {
            case "HELLO":
                if (champs.length != 3) return Decodage.refus("HELLO attend 3 champs");
                if (!champs[1].equals("PUB") && !champs[1].equals("SUB")) {
                    return Decodage.refus("role invalide");
                }
                if (champs[2].isEmpty()) return Decodage.refus("nom vide");
                return Decodage.ok(Message.hello(champs[1], champs[2]));

            case "SUB":
            case "UNSUB":
                if (champs.length != 2) return Decodage.refus(champs[0] + " attend 2 champs");
                if (!valeurValide(champs[1])) return Decodage.refus("valeur invalide");
                if (champs[0].equals("SUB")) return Decodage.ok(Message.sub(champs[1]));
                return Decodage.ok(Message.unsub(champs[1]));

            case "PUB":
                if (champs.length != 5) return Decodage.refus("PUB attend 5 champs");
                if (champs[1].isEmpty()) return Decodage.refus("id vide");
                if (!valeurValide(champs[2])) return Decodage.refus("valeur invalide");
                Long prix = entier(champs[3]);
                if (prix == null || prix <= 0) return Decodage.refus("prix invalide");
                Long stamp = entier(champs[4]);
                if (stamp == null || stamp < 1) return Decodage.refus("estampille invalide");
                return Decodage.ok(Message.pub(champs[1], champs[2], prix, stamp));

            default:
                return Decodage.refus("type inconnu");
        }
    }

    // 1 à 10 caractères, uniquement A-Z ou 0-9
    private static boolean valeurValide(String s) {
        if (s.length() < 1 || s.length() > 10) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
            if (!ok) return false;
        }
        return true;
    }

    // Retourne le nombre, ou null si ce n'est pas un entier
    private static Long entier(String s) {
        if (s.isEmpty()) return null;
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}