package tickbus.protocole;

public class Encodeur {

    public static String tick(String id, String valeur, long prix, long stamp) {
        return "TICK;" + id + ";" + valeur + ";" + prix + ";" + stamp;
    }

    public static String tick(Message m) {
        return tick(m.getId(), m.getValeur(), m.getPrix(), m.getStamp());
    }

    public static String ok() {
        return "OK";
    }

    public static String err(String raison) {
        return "ERR;" + raison;
    }
}