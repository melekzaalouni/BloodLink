# BloodLink — Fiche d'architecture

## 1. Présentation
BloodLink est une plateforme orientée services (SOA) destinée à faciliter la gestion des donneurs de sang, des stocks sanguins et des demandes des hôpitaux.

## 2. Les composants

| Composant | Rôle | Protocole | Port |
|---|---|---|---:|
| API Gateway | Point d'entrée et routage | HTTP | 8080 |
| Donor Service | Gestion des donneurs et rendez-vous | REST | 8081 |
| Stock Service | Gestion et consultation des stocks | gRPC | 9090 |
| Stock Actuator | Supervision du Stock Service | HTTP | 8082 |
| Hospital Service | Gestion des demandes de sang | SOAP | 8083 |

## 3. Communication
- Client → API Gateway → Donor Service : HTTP/REST.
- Client → Stock Service : gRPC.
- Client → Hospital Service : SOAP/XML.
- Chaque service métier communique avec sa propre base PostgreSQL.
- Aucun appel direct entre les trois services métier n'est actuellement configuré dans le code vérifié.

## 4. Bases de données

| Service | Base |
|---|---|
| Donor Service | donor_db |
| Stock Service | stock_db |
| Hospital Service | hospital_db |

## 5. Déploiement
Docker Compose configure les six composants :
- Donor Service et sa base PostgreSQL.
- Stock Service et sa base PostgreSQL.
- Hospital Service et sa base PostgreSQL.
- API Gateway.

Les seuls ports publiés sur la machine hôte sont :
- 8080 : API Gateway.
- 8083 : Hospital Service SOAP, sur la boucle locale seulement.
- 9090 : Stock Service gRPC, sur la boucle locale seulement.

Les bases de données et Donor Service restent accessibles uniquement sur le réseau Docker.
