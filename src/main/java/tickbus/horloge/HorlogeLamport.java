package tickbus.horloge;


public class HorlogeLamport {

private long compteur = 0;

//evenment locale
public synchronized long evenementLocal(){


compteur ++;
return compteur;

}

//envoi le message portera la valeur retournee
public synchronized long envoi(){


    compteur++;
    return compteur;
}

// reception d'un message estampille valeurMessage
public synchronized long reception (long valeurMessage ){

compteur = Math.max(compteur , valeurMessage ) + 1;
return compteur;


}


// lecture de la valeur actuelle (sasn modifer)
public synchronized long valeur(){

return compteur;


}




}