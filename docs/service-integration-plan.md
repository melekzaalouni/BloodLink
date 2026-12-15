# Raccordement du stock et des demandes hospitalières

## Situation actuelle

Le gateway route le REST vers Donor Service. Le site utilise `bank_stock` et `bank_requests` dans sa base. Stock Service et Hospital Service ont chacun leur propre base et répondent respectivement en gRPC et SOAP. La [projection optionnelle](remote-integration-staging.md) réplique les nouveaux changements vers ces services sans changer la source de vérité. Les ports de démonstration de ces deux services sont liés à la boucle locale par défaut ; ne pas les exposer au public sans contrôle d'accès.

## Étapes proposées avant bascule

1. **Stock.** Étendre le contrat gRPC avec un identifiant de banque et une opération de réservation atomique et idempotente par identifiant de demande. Le contrat actuel ne distingue que le groupe sanguin. Faire de Stock Service l'autorité des quantités par banque. Définir aussi la libération d'une réservation et son usage au moment de l'enregistrement d'un don.
2. **Demandes.** Faire porter à Hospital Service les identifiants de l'hôpital et de la banque et les transitions `SENT`, `ACCEPTED`, `REFUSED`, `DELIVERED`. Le SOAP actuel reçoit un nom d'hôpital et n'offre pas ces transitions. L'autorisation par rôle et établissement demeure côté entrée REST ; authentifier ensuite les appels internes.
3. **Raccordement.** Ajouter des clients gRPC et SOAP avec délais explicites derrière des services métier. Conserver le contrat REST du front. Orchestrer acceptation et réservation sans double décrément (idempotence et reprise). Une panne d'un service ne doit ni confirmer une demande ni déclencher une seconde réservation.
4. **Données et vérification.** Préparer une migration des lignes existantes et comparer les totaux et statuts avant la bascule, avec un retour arrière testé. Tester localement avec trois bases et des fixtures : réception, refus, acceptation, livraison, concurrence et indisponibilité. Retirer les écritures et tables en double seulement après la migration validée.

Ce plan n'est pas un raccordement et ne modifie pas les données existantes.
