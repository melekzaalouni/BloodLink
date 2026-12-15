# Raccordement, étape 1 : réplication vérifiable

Donor Service conserve la propriété des écritures pour cette étape. Chaque modification validée du stock ou d'une demande crée un événement dans la même transaction que la modification. Un travailleur peut envoyer ces événements à Stock Service (gRPC) et Hospital Service (SOAP) pour remplir leurs projections séparées. Le site continue de lire la base d'origine. Cette étape ne remplace pas la migration et n'active pas les nouveaux échanges par défaut.

Les identifiants d'établissement et de demande, groupes sanguins, quantités et statuts traversent les services. Aucune fiche, coordonnée, identité ou information de rendez-vous d'un donneur n'est envoyée. Un numéro de révision protège contre les doublons et les messages reçus hors ordre.

La bascule finale doit définir la source de vérité des données existantes et tester les opérations qui touchent plusieurs services : réservation à l'acceptation, mise à jour de la demande et fermeture du besoin à la livraison, validation d'un don et mise à jour du stock. Les services indépendants de démonstration conservent leur API actuelle.

## Vérifier localement

Avec Java 17, Maven et Python 3 :

```sh
python3 scripts/projection-smoke.py
```

Le script crée trois bases H2 temporaires et des comptes synthétiques. Il démarre d'abord Donor Service seul, fait évoluer une demande jusqu'à la livraison, vérifie qu'une deuxième acceptation ne réserve pas deux fois, puis démarre les destinations. Il vérifie le stock de la bonne banque, le statut `DELIVERED` dans Hospital Service et la vidange de la boîte d'envoi. Il ne contacte aucun serveur BloodLink déployé et n'envoie aucun e-mail.

## Configuration de cette étape (pas de bascule)

- `BLOODLINK_PROJECTION_ENABLED` : `false` par défaut, à activer sur Donor Service seulement pour le test.
- `BLOODLINK_PROJECTION_KEY` : même secret interne distinct sur les trois services, 32 à 128 caractères ASCII alphanumériques, tiret ou underscore. Ne pas l'inscrire dans Git. Les destinations refusent la projection sans secret correct.
- `BLOODLINK_PROJECTION_STOCK_TARGET` et `BLOODLINK_PROJECTION_HOSPITAL_URL` : adresses des deux services sur le réseau réservé. L'URL SOAP se termine par `/ws`. TLS par défaut. `BLOODLINK_PROJECTION_PRIVATE_NETWORK_PLAINTEXT=true` n'est prévu que pour un test isolé, comme la boucle locale du script.

Il n'y a ni reprise automatique des anciennes lignes, ni purge automatique des événements qui n'ont pas été livrés. Les échecs de livraison sont réessayés avec délai croissant. Avant toute activation durable, prévoir la surveillance de l'arriéré, une reprise initiale vérifiée et une seule source de révisions par jeu de données. Le frontend, le REST et les contrats publics gRPC/SOAP de démonstration ne dépendent pas de l'état de cette projection.
