# Partie 2 : application TickBus en Java

Cette partie est celle de ton binôme. Il construit le système réel : un broker qui écoute sur des sockets TCP, des sources qui publient des cotations et des terminaux qui s'abonnent à des valeurs. Le broker réutilise l'horloge de Lamport de la partie 1, réécrite en Java. Ton binôme peut commencer dès le premier jour et reçoit des fichiers de la partie 1 au fil du travail (voir plus bas).

Livrables :

- un broker, un client source et un client terminal, lançables en ligne de commande.
- les journaux produits par le broker et par chaque client.
- des tests JUnit.
- un README avec une session de démonstration.

## Choix de conception

- Java 17, Maven, JUnit 5. Aucune bibliothèque externe en dehors des tests.
- Packages : `horloge`, `protocole`, `broker`, `client`, `journal`.
- Un thread de lecture par client connecté, comme dans la fiche. Chaque client a aussi une file de sortie et un thread d'écriture. Tout ce que le broker envoie (TICK, OK, ERR) passe par cette file, ce qui évite de mélanger deux lignes sur la même socket et empêche un terminal lent de ralentir les autres.
- Une seule file de diffusion et un seul thread de diffusion. Ce thread est le seul à toucher l'horloge du broker, à numéroter les `BRK-n` et à décider de l'ordre. Les threads de lecture ne font que déposer des éléments dans la file.
- Les abonnements, les désabonnements et les départs de clients passent aussi par cette file. Un terminal reçoit alors exactement les cotations traitées après son abonnement, sans cas ambigu.
- Si la file de sortie d'un terminal est pleine, le broker le déconnecte. Sauter des messages casserait la règle de la même suite pour tous.

## Ce que tu échanges avec la partie 1

Aucune communication à l'exécution. L'application Java n'appelle pas le code C++ et le simulateur n'ouvre pas de socket. Les deux parties sont compatibles parce qu'elles suivent le même contrat (annexe en bas de page). Les fichiers circulent ainsi :

1. Tu reçois `vecteurs-horloge.txt` de la partie 1 (utilisé en phase 2).
2. Tu reçois les deux journaux d'exemple (utilisés en phase 4).
3. Tu reçois le vérificateur (utilisé en phase 8).
4. Tu envoies à la partie 1 les journaux du broker et des clients, à la fin de la phase 8.

## Phase 1 : Préparer le projet

1. Crée le projet Maven avec les cinq packages.
2. Rends le port configurable par argument, avec 5050 par défaut.
3. Crée un dossier `exemples/` pour les fichiers reçus de la partie 1.
4. Lis le contrat en annexe et la fiche du projet.

Terminé quand : `mvn test` passe avec un test vide.

## Phase 2 : Horloge de Lamport

1. Réécris les trois règles du contrat dans une classe dédiée. Rends-la sûre avec plusieurs threads (méthodes synchronisées ou compteur atomique). Les clients et le broker l'utilisent depuis plusieurs threads, et le coût est faible.
2. Écris un test JUnit qui lit `vecteurs-horloge.txt` et rejoue chaque scénario ligne par ligne.
3. Ajoute un test de concurrence : 8 threads, 10 000 événements locaux chacun, compteur final égal à 80 000.

Terminé quand : tous les vecteurs reçus passent et le test de concurrence aussi.

## Phase 3 : Protocole

1. Écris un décodeur qui transforme une ligne en message (type et champs) ou la refuse avec une raison courte.
2. Règles de validation : type connu, nombre de champs exact, valeur de 1 à 10 caractères en majuscules ou chiffres, prix entier positif, estampille entière supérieure ou égale à 1, ligne de 200 caractères au maximum.
3. Écris un encodeur pour ce que le broker envoie : TICK, OK, ERR.
4. Teste avec 20 lignes valides et 20 lignes mal formées : champ manquant, prix négatif, texte à la place de l'estampille, ligne vide, type inconnu, ligne de 10 000 caractères. Aucun de ces cas ne doit lancer une exception hors du décodeur.

Terminé quand : les 40 cas donnent le résultat attendu.

## Phase 4 : Journal et statistiques

1. Écris le journal : une seule méthode d'écriture protégée par un verrou, un `flush` après chaque ligne (utile si le programme est coupé en pleine démonstration), format exact du contrat.
2. Compare ta sortie avec `journal-correct.txt` reçu de la partie 1. Le format doit être identique caractère pour caractère, champs vides compris.
3. Ajoute les compteurs, protégés pour plusieurs threads : cotations reçues, cotations diffusées, envois vers les terminaux (une cotation envoyée à 3 abonnés compte 3), lignes refusées, clients connectés.
4. Affiche les statistiques toutes les 10 secondes et quand tu tapes `stats` dans la console du broker.

Terminé quand : un test écrit les lignes d'exemple du contrat et le fichier obtenu est identique à l'attendu.

## Phase 5 : Cœur du broker

1. Table des abonnements : valeur vers ensemble de terminaux. Seul le thread de diffusion la modifie, mais la commande `stats` la lit depuis un autre thread, donc utilise une structure prévue pour plusieurs threads.
2. File de diffusion : une file bloquante unique. Elle contient quatre sortes d'éléments : cotation reçue, abonnement, désabonnement, départ d'un client.
3. File de sortie par client, avec une capacité de 1000 lignes, et le thread d'écriture qui la vide vers la socket.
4. Thread de diffusion, boucle sur la file de diffusion :
   - Cotation : applique la règle de réception et écris RECEPTION. Applique la règle d'envoi, écris DIFFUSION avec l'id `BRK-n` et la `ref` de la cotation source, puis dépose un TICK dans la file de sortie de chaque terminal abonné à la valeur.
   - Abonnement ou désabonnement : modifie la table, écris ABONNEMENT ou DESABONNEMENT (compteur + 1), mets `OK` dans la file de sortie du terminal. Un abonnement déjà existant, ou un désabonnement à une valeur non suivie, donne `ERR`.
   - Départ d'un client : retire le client de la table et de la liste des connectés, écris DECONNEXION.
5. Si la file de sortie d'un terminal est pleine, déconnecte ce terminal et écris ERREUR.

Terminé quand : un test sans réseau, avec 3 terminaux factices (des files de sortie simples), pousse 100 cotations dans la file et chaque terminal factice reçoit exactement les mêmes 100 TICK dans le même ordre.

## Phase 6 : Serveur TCP et clients connectés

1. Serveur : accepte les connexions en boucle sur le port. Pour chaque connexion, démarre un thread de lecture et un thread d'écriture.
2. Thread de lecture : attend `HELLO` pendant 5 secondes au plus, enregistre le rôle et le nom, refuse un nom déjà utilisé avec `ERR`, écris CONNEXION. Ensuite il lit les lignes en boucle :
   - `PUB` accepté seulement pour le rôle `PUB`, `SUB` et `UNSUB` seulement pour le rôle `SUB`.
   - Une ligne valide va dans la file de diffusion.
   - Une ligne mal formée donne `ERR;raison` dans la file de sortie, une ligne ERREUR dans le journal et +1 sur le compteur de lignes refusées. Le broker continue.
   - Après 10 lignes mal formées de suite, ferme cette connexion.
3. Fin d'une connexion (fin de flux, erreur réseau, fermeture par le broker) : ferme la socket, dépose un départ dans la file de diffusion. Aucune exception ne doit sortir du thread de lecture ni arrêter le serveur.
4. Arrêt propre avec la commande `stop` : ferme le socket serveur, laisse la file de diffusion se vider, ferme les clients, attends les threads pendant 5 secondes au plus, ferme le journal.

Terminé quand : avec `nc` ou `telnet`, tu peux envoyer `HELLO;SUB;t1`, puis `SUB;SFBT`, et recevoir `OK`. Une ligne absurde donne `ERR`. Couper le client n'arrête pas le broker et `stats` montre un client connecté de moins.

## Phase 7 : Clients Java

1. Source : arguments nom, adresse, port, liste de valeurs. Elle a son propre compteur de Lamport. À chaque cotation : règle d'envoi, écris ENVOI, envoie `PUB`. Les prix viennent soit d'un fichier `valeur;prix`, soit d'un tirage au hasard avec une graine. La cadence est réglable (par défaut une cotation toutes les 50 ms).
2. Terminal : arguments nom, adresse, port, valeurs à suivre. Il envoie `HELLO` puis un `SUB` par valeur. Pour chaque TICK reçu : règle de réception, écris RECEPTION, affiche valeur, dernier prix et estampille.
3. Contrôle local dans le terminal : l'estampille d'un TICK doit être strictement plus grande que celle du TICK précédent. Sinon il affiche une alerte et écris ERREUR dans son journal.
4. Chaque client écrit son propre fichier `journal-<nom>.txt` au même format que le broker.

Terminé quand : une source et un terminal lancés dans deux consoles montrent les cotations qui passent, et les deux journaux sont lisibles.

## Phase 8 : Tests d'intégration et passage au vérificateur

1. Démonstration standard : 1 broker, 3 sources, 5 terminaux, 3 valeurs (SFBT, BIAT et une troisième au choix), 200 cotations par source. Résultats attendus : le broker reçoit 600 cotations et en diffuse 600. Chaque terminal reçoit autant de cotations qu'il y en a pour les valeurs qu'il suit.
2. Test de panne : pendant la démonstration, coupe un terminal brutalement, envoie une cinquantaine de lignes aléatoires avec `nc`, puis relance un terminal. Les autres continuent normalement et les statistiques restent cohérentes.
3. Passe le journal du broker et ceux des clients au vérificateur de la partie 1, tous en arguments. Code de sortie attendu : 0.
4. Si le vérificateur signale une erreur, ouvre la ligne indiquée et décide avec ton binôme si le défaut vient du journal Java ou du vérificateur.
5. Envoie les journaux à la partie 1 (échange 4).

Terminé quand : le vérificateur renvoie 0 sur la démonstration standard et sur celle avec panne.

## Phase 9 : Livraison

1. Écris le README : compilation, arguments du broker et des clients, commandes `stats` et `stop`, une session de démonstration pas à pas.
2. Liste les limites connues : pas de reconnexion automatique, pas de chiffrement, pas de sauvegarde des cotations.
3. Ajoute les résultats de la démonstration : nombre de cotations reçues et diffusées, durée, nombre d'erreurs du vérificateur.

Terminé quand : un camarade lance la démonstration en suivant le README seul.

---

## Annexe : contrat commun (version 1)

Ce bloc est identique dans `partie1-cpp.md` et `partie2-java.md`. Pour le modifier, changez les deux fichiers le même jour.

### Horloge de Lamport

Chaque acteur (source, broker, terminal) a un compteur entier qui démarre à 0. Trois règles :

1. Événement local : compteur + 1.
2. Envoi d'un message : compteur + 1, puis le message porte cette nouvelle valeur.
3. Réception : compteur = max(compteur, valeur portée par le message) + 1.

Exemple : un terminal est à 4. Il reçoit un message estampillé 7, son compteur passe à 8. Il reçoit ensuite un message estampillé 2, son compteur passe à 9.

### Qui fixe l'ordre commun

Le broker traite les cotations une par une dans une seule boucle et leur donne ses propres estampilles. L'ordre de ces estampilles est la suite que tous les abonnés reçoivent. L'horloge de Lamport garantit que cet ordre respecte la causalité.

### Champs d'une cotation

- `id` : texte unique. Une source utilise son nom et un numéro (`PUB1-17`). Le broker utilise `BRK-` et un numéro (`BRK-42`).
- `valeur` : code en majuscules (`SFBT`, `BIAT`).
- `prix` : entier en millimes. 10,20 DT s'écrit 10200.
- `stamp` : estampille de l'émetteur.

### Messages

Texte UTF-8, une ligne par message, champs séparés par `;`, fin de ligne `\n`. Sur le réseau (Java), ces lignes passent par les sockets. Dans le simulateur (C++), les mêmes champs circulent dans des structures, sans texte.

| Message | Sens | Format |
|---|---|---|
| HELLO | client vers broker | `HELLO;role;nom` (role vaut `PUB` ou `SUB`) |
| SUB, UNSUB | terminal vers broker | `SUB;valeur` |
| PUB | source vers broker | `PUB;id;valeur;prix;stamp` |
| TICK | broker vers terminal | `TICK;id;valeur;prix;stamp` |
| OK, ERR | broker vers client | `OK` ou `ERR;raison` |

### Journal

Fichier texte UTF-8, une ligne par événement, 8 champs séparés par `;`. Les champs inutilisés restent vides.

`acteur;type;horloge;msg_id;stamp_msg;valeur;prix;ref`

- `ENVOI` : une source envoie une cotation. `horloge` et `stamp_msg` ont la même valeur.
- `RECEPTION` : un acteur reçoit une cotation. `horloge` est le compteur après réception, `stamp_msg` est l'estampille portée par le message.
- `DIFFUSION` : le broker diffuse une cotation. Une seule ligne par cotation, même si elle part vers plusieurs terminaux. `horloge` et `stamp_msg` ont la même valeur, `ref` contient l'id de la cotation de la source.
- `ABONNEMENT`, `DESABONNEMENT` : événements locaux du broker (compteur + 1). `valeur` est renseignée, `ref` contient le nom du terminal. Le simulateur C++ n'en écrit pas.
- `CONNEXION`, `DECONNEXION`, `ERREUR` : information seulement. `horloge` est vide, `ref` contient le nom du client ou la raison.

Règle : tout événement qui change un compteur est écrit dans le journal. Le vérificateur s'appuie dessus.

Exemple de quatre lignes cohérentes :

```
PUB1;ENVOI;5;PUB1-17;5;SFBT;10200;
BROKER;RECEPTION;9;PUB1-17;5;SFBT;10200;
BROKER;DIFFUSION;10;BRK-42;10;SFBT;10200;PUB1-17
SUB3;RECEPTION;11;BRK-42;10;SFBT;10200;
```

Ici le broker était à 8 avant de recevoir la cotation (max(8, 5) + 1 = 9), et le terminal SUB3 était à 7 (max(7, 10) + 1 = 11).

### Fichier `vecteurs-horloge.txt`

Un scénario commence par une ligne `SCENARIO;nom`. Chaque ligne suivante a trois champs : `operation;valeur_du_message;compteur_attendu`. Le compteur part de 0. `valeur_du_message` reste vide sauf pour `RECEPTION`.

```
SCENARIO;exemple
LOCAL;;1
ENVOI;;2
RECEPTION;7;8
RECEPTION;2;9
```

### Échanges de fichiers

| N° | De | Vers | Fichier | Moment |
|---|---|---|---|---|
| 1 | Partie 1 | Partie 2 | `vecteurs-horloge.txt` | fin de la phase 2 (C++) |
| 2 | Partie 1 | Partie 2 | `journal-correct.txt` et `journal-faux.txt` | fin de la phase 4 (C++) |
| 3 | Partie 1 | Partie 2 | `verificateur` | fin de la phase 6 (C++) |
| 4 | Partie 2 | Partie 1 | journaux du broker et des clients | phase 8 (Java) |
