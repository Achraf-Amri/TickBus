

package tickbus.broker;
import java.io.IOException;

import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class ThreadEcriture extends Thread {
    public static final String FIN ="\u0000FIN";

    private final Client client;
    private final Socket socket;

    public ThreadEcriture(Client client , Socket socket){
        super ("ecriture-" + client.getNom());
        this.client = client;
        this.socket = socket;
    }
    @Override
    public void run(){
        try {
            OutputStream out = socket.getOutputStream();
            while(true){
                String ligne = client.getSortie().take();
                if(ligne.equals(FIN)) break;
               out.write((ligne + "\n").getBytes(StandardCharsets.UTF_8));
               out.flush();
            }
        } catch (IOException e) {
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

        }finally {
           try { socket.close(); } catch (IOException ignore) { }
        }

        




    }
}