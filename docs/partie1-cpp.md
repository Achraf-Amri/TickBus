# Partie 1 : simulateur en C++

Cette partie est la tienne. Tu construis un seul programme où chaque thread joue le rôle d'une machine, puis un vérificateur qui relit le journal des événements. Tu peux travailler sans attendre ton binôme. Vous vous échangez seulement des fichiers (voir plus bas).

Livrables :

- `simulateur` : lance les sources, le broker et les terminaux, puis écrit un journal.
- `verificateur` : lit un ou plusieurs journaux et contrôle les estampilles.
- `vecteurs-horloge.txt` : scénarios de test de l'horloge, pour la partie Java.
- `exemples/journal-correct.txt` et `exemples/journal-faux.txt`.
- un README d'une page.

## Choix de conception

- Un thread par acteur : chaque source, le broker, chaque terminal.
- Aucune mémoire partagée entre acteurs. Chacun a son propre compteur et son propre journal en mémoire. Ils communiquent uniquement par des files de messages, une file d'entrée par acteur.
- Le programme principal écrit le fichier journal après l'arrêt de tous les threads. Il n'y a donc aucun verrou sur le journal.
- Le vérificateur est un exécutable séparé qui lit seulement des fichiers texte. Il peut ainsi lire aussi les journaux de l'application Java.
- C++17, CMake, options `-Wall -Wextra -pthread`.

## Ce que tu échanges avec la partie 2

Aucune communication à l'exécution. Le simulateur n'ouvre pas de socket et l'application Java n'appelle pas ton code. Les deux parties sont compatibles parce qu'elles suivent le même contrat (annexe en bas de page). Les fichiers circulent ainsi :

1. Toi vers ton binôme : `vecteurs-horloge.txt`, à la fin de la phase 2.
2. Toi vers ton binôme : les deux journaux d'exemple, à la fin de la phase 4.
3. Toi vers ton binôme : le vérificateur, à la fin de la phase 6.
4. Ton binôme vers toi : les journaux de sa démo, que tu passes au vérificateur en phase 9.

## Phase 1 : Préparer le projet

1. Crée les dossiers `src/`, `verif/`, `tests/` et `exemples/`.
2. Écris un CMake avec deux exécutables (`simulateur`, `verificateur`) et une cible de tests.
3. Lis le contrat en annexe et la fiche du projet. Note les paramètres du simulateur : nombre de sources, de terminaux, de valeurs, cotations par source, graine aléatoire, délai maximum en millisecondes.

Terminé quand : le projet compile et les deux exécutables se lancent, même vides.

## Phase 2 : Horloge de Lamport

1. Écris une petite unité qui garde un compteur et applique les trois règles du contrat : événement local, envoi, réception.
2. Teste-la avec l'exemple du contrat (4, puis 8, puis 9), avec une réception d'une valeur plus petite que le compteur, et avec une valeur égale au compteur (compteur 5, message 5, résultat 6). Teste aussi 1000 événements locaux de suite : le compteur doit valoir 1000.
3. Écris `vecteurs-horloge.txt` au format du contrat. Prévois au moins 5 scénarios : que des événements locaux, une réception très en avance (message à 1000), une réception en retard, une égalité, un mélange de 20 opérations.
4. Envoie le fichier à ton binôme.

Terminé quand : les tests passent et le fichier est envoyé.

## Phase 3 : Messages et files

1. Définis la structure d'un message avec les champs du contrat : type, id, valeur, prix, stamp. Ajoute le nom de l'expéditeur.
2. Écris une file de messages utilisable par plusieurs threads. Elle doit permettre d'ajouter un message, d'en retirer un en attendant s'il n'y en a pas, et de se fermer proprement. À la fermeture, les threads qui attendent se réveillent et reçoivent un signal de fin.
3. Teste avec 4 threads qui envoient chacun 2500 messages et 1 thread qui lit : 10 000 messages reçus, aucun perdu, aucun en double, et pour chaque expéditeur l'ordre d'envoi est respecté.

Terminé quand : le test passe 100 fois de suite, et sans alerte avec ThreadSanitizer.

## Phase 4 : Journal

1. Définis la structure d'une ligne de journal avec les 8 champs du contrat.
2. Chaque acteur remplit sa propre liste en mémoire, dans l'ordre de ses événements.
3. Écris la fonction qui transforme ces listes en fichier texte, au format exact du contrat. Vérifie-la avec l'exemple de quatre lignes du contrat.
4. Écris à la main deux petits journaux : `exemples/journal-correct.txt` (une dizaine de lignes valides) et `exemples/journal-faux.txt` (le même, avec une réception dont le compteur est trop petit et une réception sans envoi correspondant).
5. Envoie ces deux fichiers à ton binôme.

Terminé quand : les journaux d'exemple respectent le format et sont envoyés.

## Phase 5 : Les acteurs

1. Source. Pour chaque cotation : tire une valeur et un prix au hasard (par exemple entre 10000 et 11000 millimes), applique la règle d'envoi, écris ENVOI, attends un délai aléatoire de 0 à 20 ms, puis dépose le message dans la file du broker. Donne à chaque source son id de message `nom-numéro`.
2. Broker. Une seule boucle, un seul thread, une seule file d'entrée. Pour chaque cotation retirée de la file : applique la règle de réception et écris RECEPTION, applique la règle d'envoi et écris DIFFUSION avec un nouvel id `BRK-numéro` et la `ref` de la cotation source, puis dépose une copie dans la file de chaque terminal abonné à cette valeur. C'est cette boucle unique qui donne le même ordre à tous les terminaux.
3. Terminal. Chaque terminal déclare ses valeurs avant le démarrage des sources (la table des abonnements est fixe dans le simulateur). Il boucle sur sa file : attend un délai aléatoire de 0 à 20 ms, applique la règle de réception, écris RECEPTION, retient le dernier prix de la valeur. L'ordre de sa file ne change jamais, comme sur une connexion TCP.
4. Arrêt propre, dans cet ordre : les sources finissent, le programme principal ferme la file du broker, le broker vide sa file puis ferme la file de chaque terminal, les terminaux vident la leur, le programme principal joint tous les threads puis écrit le journal.
5. La graine rend les prix et les délais reproductibles. Elle ne rend pas l'ordonnancement des threads reproductible, donc deux exécutions avec la même graine peuvent donner des journaux différents.

Terminé quand : un run avec 2 sources, 3 terminaux et 10 cotations par source se termine sans blocage et produit un journal lisible.

## Phase 6 : Vérificateur

Le vérificateur reçoit un ou plusieurs fichiers journal en arguments. Il fait les contrôles dans cet ordre et donne à chaque erreur le numéro de ligne :

1. Format : 8 champs, type connu, entiers valides.
2. Pour chaque acteur, les compteurs des lignes qui en ont un augmentent strictement.
3. Pour chaque RECEPTION, le compteur vaut exactement max(compteur précédent de l'acteur, `stamp_msg`) + 1.
4. Pour chaque RECEPTION, un ENVOI ou une DIFFUSION existe avec le même `msg_id` et le même `stamp_msg`, et le compteur de réception est plus grand que cette estampille.
5. Pour chaque DIFFUSION, l'estampille est plus grande que celle de l'ENVOI désigné par `ref`.
6. Ordre commun : pour chaque valeur et chaque paire de terminaux, les cotations que les deux ont reçues apparaissent dans le même ordre chez les deux.
7. Résumé : lignes lues, erreurs par contrôle. Code de sortie 0 si tout est bon, 1 sinon.

Un acteur qui s'est déconnecté en cours de route ne reçoit pas toutes les cotations. Le vérificateur ne doit pas le signaler : il contrôle seulement les réceptions qui existent.

Teste-le sur `journal-correct.txt` (code 0) et `journal-faux.txt` (code 1, avec les deux erreurs attendues). Envoie le vérificateur à ton binôme.

Terminé quand : les deux journaux d'exemple donnent le résultat attendu.

## Phase 7 : Scénarios et démonstration du problème

1. Scénario A, via le broker : 3 sources, 5 terminaux, 3 valeurs (SFBT, BIAT et une troisième au choix), 200 cotations par source, soit 600 cotations. Lance-le 100 fois avec les graines 1 à 100, avec un petit script shell. Le vérificateur doit renvoyer 0 à chaque fois.
2. Scénario B, mode direct : ajoute une option qui supprime le broker. Les sources envoient chaque cotation directement à tous les terminaux, avec un délai aléatoire avant chaque envoi, et chaque terminal applique la règle de réception. Mêmes paramètres, mêmes 100 graines. Compte combien de runs font échouer le contrôle 6. Note les chiffres dans ton rapport.
3. Pour le rapport, retiens ceci : l'horloge de Lamport donne des estampilles cohérentes avec la causalité. Pour que tous les terminaux voient la même suite, il faut en plus un point unique qui traite les cotations une par une, et c'est le rôle du broker. Le scénario B le montre avec des chiffres.

Terminé quand : le scénario A donne 100 succès sur 100 et le scénario B donne des divergences mesurées.

## Phase 8 : Qualité et livraison

1. Lance le simulateur sous ThreadSanitizer, puis sous AddressSanitizer : zéro alerte.
2. Ajoute aux tests automatiques les deux journaux d'exemple et les cas du vérificateur.
3. Écris le README : compilation, paramètres du simulateur, lecture du rapport du vérificateur, une session d'exemple.

Terminé quand : les tests passent et un camarade arrive à compiler et lancer le projet avec le seul README.

## Phase 9 : Contrôle des journaux Java

1. Récupère les journaux de la démo Java : celui du broker et ceux des clients.
2. Lance le vérificateur sur l'ensemble des fichiers.
3. En cas d'erreur, ouvre la ligne indiquée et décide avec ton binôme si le défaut vient du journal Java ou du vérificateur. Corrige du bon côté et relance.
4. Garde le rapport final pour le dossier du projet.

Terminé quand : le vérificateur renvoie 0 sur la démo Java complète.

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
