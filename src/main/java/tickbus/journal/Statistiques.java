package tickbus.journal;

import java.util.concurrent.atomic.AtomicLong;

public class Statistiques {

    private final AtomicLong cotationsRecues = new AtomicLong();
    private final AtomicLong cotationsDiffusees = new AtomicLong();
    private final AtomicLong envoisTerminaux = new AtomicLong();
    private final AtomicLong lignesRefusees = new AtomicLong();
    private final AtomicLong clientsConnectes = new AtomicLong();

    public void cotationRecue() { cotationsRecues.incrementAndGet(); }
    public void cotationDiffusee() { cotationsDiffusees.incrementAndGet(); }
    public void envoiTerminal() { envoisTerminaux.incrementAndGet(); }
    public void ligneRefusee() { lignesRefusees.incrementAndGet(); }
    public void clientConnecte() { clientsConnectes.incrementAndGet(); }
    public void clientDeconnecte() { clientsConnectes.decrementAndGet(); }

    public long getCotationsRecues() { return cotationsRecues.get(); }
    public long getCotationsDiffusees() { return cotationsDiffusees.get(); }
    public long getEnvoisTerminaux() { return envoisTerminaux.get(); }
    public long getLignesRefusees() { return lignesRefusees.get(); }
    public long getClientsConnectes() { return clientsConnectes.get(); }

    @Override
    public String toString() {
        return "recues=" + getCotationsRecues()
            + " diffusees=" + getCotationsDiffusees()
            + " envois=" + getEnvoisTerminaux()
            + " refusees=" + getLignesRefusees()
            + " clients=" + getClientsConnectes();
    }
}