package tickbus.broker;

import  java.util.concurrent.BlockingQueue;
import java.util.concurrent.ArrayBlockingQueue;

public class Client {
    public static final int CAPACITE_SORTIE = 1000;
    
    private final String nom;
    private final String role;
    private final BlockingQueue<String> sortie = new ArrayBlockingQueue<>(CAPACITE_SORTIE);

    public Client (String nom , String role){
        this.nom = nom;
        this.role = role;
    }
    // depose une ligne a envoyer . retourne false si la file est pleine
    public boolean envoyer(String ligne ){
        return sortie.offer(ligne);
    }
    public String getNom(){
        return nom;
    }
    public String getRole(){
        return role;
    }
    public BlockingQueue<String> getSortie(){
        return sortie;
    }
}