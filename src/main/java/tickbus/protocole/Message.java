package tickbus.protocole;
public class Message {
    public enum Type {HELLO , SUB, UNSUB , PUB , TICK , OK , ERR}
    
    private final Type type;
    private final String role; //HELLO
    private final String nom ; // HELLO
    private final String id; // PUB TICK
    private final String valeur; // SUB, UNSUB, PUB, TICK
    private final long prix;//PUB, TICK
    private final long stamp;//PUB, TICK

    public Message( Type type ,String role , String nom,String id , String valeur,long prix,long stamp){
        this.type = type;
        this.role = role;
        this.nom = nom;
        this.id = id;
        this.valeur = valeur;
        this.prix = prix;
        this.stamp = stamp;
    }
    // Fabriques : une par sorte de message, pour que le code qui les utilise soit lisible
    public static Message hello(String role , String nom){
        return new Message (Type.HELLO, role, nom , null,null,0,0);
    }
    public static Message sub(String valeur){
        return new Message(Type.SUB, null, null, null, valeur,0,0);
    }
    public static Message unsub(String valeur){
        return new Message(Type.UNSUB, null, null, null, valeur,0,0);
    }
    public static Message pub(String id , String valeur , long prix , long stamp){
        return new Message(Type.PUB, null, null, id, valeur, prix, stamp);
    }
    public static Message tick(String id , String valeur , long prix , long stamp){
        return new Message(Type.TICK, null, null, id, valeur, prix, stamp);
    }

    public Type getType() {
        return type;
    }
    public String getRole() {
        return role;
    }
    public String getNom() {
        return nom;
    }
    public String getId() {
        return id;
    }
    public String getValeur() {
        return valeur;
    }
    public long getPrix() {
        return prix;
    }
    public long getStamp() {
        return stamp;
    }










}