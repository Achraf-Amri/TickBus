package tickbus.broker;

import tickbus.protocole.Message;

public class ElementDiffusion {

    public enum Genre { COTATION, ABONNEMENT, DESABONNEMENT, DEPART }

    private final Genre genre;
    private final Message cotation;   // pour COTATION
    private final String valeur;      // pour ABONNEMENT, DESABONNEMENT
    private final Client client;      // pour tous sauf COTATION

    private ElementDiffusion(Genre genre, Message cotation, String valeur, Client client) {
        this.genre = genre;
        this.cotation = cotation;
        this.valeur = valeur;
        this.client = client;
    }

    public static ElementDiffusion cotation(Message pub) {
        return new ElementDiffusion(Genre.COTATION, pub, null, null);
    }

    public static ElementDiffusion abonnement(Client c, String valeur) {
        return new ElementDiffusion(Genre.ABONNEMENT, null, valeur, c);
    }

    public static ElementDiffusion desabonnement(Client c, String valeur) {
        return new ElementDiffusion(Genre.DESABONNEMENT, null, valeur, c);
    }

    public static ElementDiffusion depart(Client c) {
        return new ElementDiffusion(Genre.DEPART, null, null, c);
    }

    public Genre getGenre() { return genre; }
    public Message getCotation() { return cotation; }
    public String getValeur() { return valeur; }
    public Client getClient() { return client; }
}