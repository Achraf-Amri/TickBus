package tickbus.broker;

import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import tickbus.horloge.HorlogeLamport;
import tickbus.journal.Journal;
import tickbus.journal.Statistiques;
import tickbus.protocole.Encodeur;
import tickbus.protocole.Message;

public class Broker {

    public static final String NOM = "BROKER";

       
    private final ConcurrentHashMap<String, String> dernierTick = new ConcurrentHashMap<>();

    // Une seule file pour tout : cotations, abonnements, désabonnements, départs
    private final BlockingQueue<ElementDiffusion> fileDiffusion = new LinkedBlockingQueue<>();

    // valeur -> ensemble des clients abonnés
    private final ConcurrentHashMap<String, Set<Client>> abonnements = new ConcurrentHashMap<>();

    // clients connectés (par nom)
    private final ConcurrentHashMap<String, Client> connectes = new ConcurrentHashMap<>();

    private final HorlogeLamport horloge = new HorlogeLamport();
    private final Journal journal;
    private final Statistiques stats;

    private long compteurBrk = 0;   // numérotation BRK-n (thread de diffusion seulement)

    private Thread threadDiffusion;
    private volatile boolean enMarche = false;

    public Broker(Journal journal, Statistiques stats) {
        this.journal = journal;
        this.stats = stats;
    }

    // Appelée par les threads de lecture : dépose un élément dans la file
    public void deposer(ElementDiffusion element) {
        fileDiffusion.add(element);
    }

    public Statistiques getStats() {
        return stats;
    }

    // Enregistre un client connecté (tests et phase 6)
    public void enregistrer(Client c) {
        connectes.put(c.getNom(), c);
        stats.clientConnecte();
    }

    public void demarrer() {
        enMarche = true;
        threadDiffusion = new Thread(this::boucle, "diffusion");
        threadDiffusion.start();
    }

    public void arreter() throws InterruptedException {
        enMarche = false;
        if (threadDiffusion != null) threadDiffusion.join(5000);
    }

    private void boucle() {
        try {
            while (enMarche || !fileDiffusion.isEmpty()) {
                ElementDiffusion e = fileDiffusion.poll(100, TimeUnit.MILLISECONDS);
                if (e == null) continue;
                try {
                    traiter(e);
                } catch (RuntimeException ex) {
                    journal.ecrire(NOM, "ERREUR", null, null, null, null, null, "erreur interne");
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private void traiter(ElementDiffusion e) {
        switch (e.getGenre()) {
            case COTATION -> traiterCotation(e.getCotation());
            case ABONNEMENT -> traiterAbonnement(e.getClient(), e.getValeur());
            case DESABONNEMENT -> traiterDesabonnement(e.getClient(), e.getValeur());
            case DEPART -> traiterDepart(e.getClient());
        }
    }

    private void traiterCotation(Message pub) {
        // Règle de réception, puis RECEPTION
        long hRecu = horloge.reception(pub.getStamp());
        stats.cotationRecue();
        journal.ecrire(NOM, "RECEPTION", hRecu, pub.getId(), pub.getStamp(),
                pub.getValeur(), pub.getPrix(), null);

        // Règle d'envoi, puis DIFFUSION (une seule ligne, horloge = stamp_msg)
        long hEnvoi = horloge.envoi();
        compteurBrk++;
        String idBrk = "BRK-" + compteurBrk;
        stats.cotationDiffusee();
        journal.ecrire(NOM, "DIFFUSION", hEnvoi, idBrk, hEnvoi,
                pub.getValeur(), pub.getPrix(), pub.getId());

        // Un TICK dans la file de sortie de chaque abonné
        String ligne = Encodeur.tick(idBrk, pub.getValeur(), pub.getPrix(), hEnvoi);
        Set<Client> abonnes = abonnements.get(pub.getValeur());
        dernierTick.put(pub.getValeur(), ligne);
        if (abonnes == null) return;
        for (Client c : abonnes) {
            if (c.envoyer(ligne)) {
                stats.envoiTerminal();
            } else {
                journal.ecrire(NOM, "ERREUR", null, null, null, null, null,
                        "file pleine : " + c.getNom());
                traiterDepart(c);   // sauter des messages casserait l'ordre commun
            }
        }
    }

        private void traiterAbonnement(Client c, String valeur) {
        Set<Client> ensemble = abonnements.computeIfAbsent(valeur, v -> new CopyOnWriteArraySet<>());
        if (!ensemble.add(c)) {
            c.envoyer(Encodeur.err("deja abonne"));
            return;
        }
        long h = horloge.evenementLocal();
        journal.ecrire(NOM, "ABONNEMENT", h, null, null, valeur, null, c.getNom());
        c.envoyer(Encodeur.ok());

        // Option B : renvoyer le dernier prix connu de cette valeur
        String dernier = dernierTick.get(valeur);
        if (dernier != null) {
            c.envoyer(dernier);
            stats.envoiTerminal();
        }
    }

    private void traiterDesabonnement(Client c, String valeur) {
        Set<Client> ensemble = abonnements.get(valeur);
        if (ensemble == null || !ensemble.remove(c)) {
            c.envoyer(Encodeur.err("non abonne"));
            return;
        }
        long h = horloge.evenementLocal();
        journal.ecrire(NOM, "DESABONNEMENT", h, null, null, valeur, null, c.getNom());
        c.envoyer(Encodeur.ok());
        
    }

    private void traiterDepart(Client c) {
        for (Set<Client> ensemble : abonnements.values()) {
            ensemble.remove(c);
        }
        if (connectes.remove(c.getNom(), c)) {
            stats.clientDeconnecte();
            journal.ecrire(NOM, "DECONNEXION", null, null, null, null, null, c.getNom());
        }
    }
     // Enregistre un client si son nom est libre. Retourne false sinon.
    public boolean enregistrerSiLibre(Client c) {
        if (connectes.putIfAbsent(c.getNom(), c) != null) return false;
        stats.clientConnecte();
        return true;

    }
    // Écriture dans le journal depuis les threads de lecture
    public void journaliser (String type, String ref){
        journal.ecrire(NOM, type, null, null, null, null, null, ref);
    }
    //fermer tous les clients connectee 
    public void fermerClients(){
        for(Client c : connectes.values()){
            c.envoyer(ThreadEcriture.FIN);
        }
        connectes.clear();
    }
    

}