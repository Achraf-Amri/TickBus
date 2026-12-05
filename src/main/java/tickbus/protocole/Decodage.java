package tickbus.protocole;

public class Decodage {

    private final Message message ;// rempli si la ligne est valide
    private final String raison; // rempli si la ligne est refusee

    public Decodage(Message message , String raison){
        this.message = message;
        this.raison = raison;
    }
    public static Decodage ok(Message message ){
        return new Decodage(message, null);
    }
    public static Decodage refus(String raison){
        return new Decodage(null, raison);
    }

    public boolean estValide(){
        return message !=null;
    }
    public Message getMessage(){
        return message ;
    }
    public String getRaison(){
        return raison;
    }




}


