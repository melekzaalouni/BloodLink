
# BloodLink

BloodLink est une plateforme de gestion du don de sang construite en microservices (Spring Boot 3, Java 17).

Elle met en relation trois acteurs : les **donneurs**, qui s'inscrivent et réservent un rendez-vous de don ; les **hôpitaux**, qui expriment des besoins en sang ; et les **banques de sang**, qui gèrent leur stock.

Chaque service utilise le protocole adapté à son rôle : REST pour les donneurs, gRPC pour le stock et SOAP pour les échanges avec les hôpitaux. L'API Gateway constitue le point d'entrée des services.

## Architecture

![BloodLink Architecture](docs/architecture.svg)

Consulter la [fiche d'architecture](docs/architecture.md).

| Service | Technologie | Port |
|---|---|---:|
| API Gateway | Spring Cloud Gateway | 8080 |
| Donor Service | REST / Spring Boot | 8081 |
| Stock Service | gRPC / Spring Boot | 9090 |
| Hospital Service | SOAP / Spring WS | 8083 |

### Bases de données

Chaque service possède sa propre base de données :

- `donor_db` : Donor Service
- `stock_db` : Stock Service
- `hospital_db` : Hospital Service

## Lancer le projet

### Prérequis

Docker et Docker Compose.

### Démarrage

```bash
cp .env.example .env
docker compose up --build -d
docker compose ps
```

Attendre que les services soient prêts.

### Arrêt

```bash
docker compose down
```

Pour arrêter et supprimer également les données :

```bash
docker compose down -v
```

## URLs utiles

| Service | URL |
|---|---|
| API Gateway | http://localhost:8080 |
| Donor Service | http://localhost:8081 |
| Stock Service gRPC | localhost:9090 |
| Hospital Service SOAP | http://localhost:8083/ws |
| WSDL Hospital | http://localhost:8083/ws/hospital.wsdl |

## Donor Service (REST)

Les principales opérations REST :

| Méthode | URI |
|---|---|
| POST | `/api/v1/donors` |
| GET | `/api/v1/donors` |
| GET | `/api/v1/donors/{id}` |
| PUT | `/api/v1/donors/{id}` |
| DELETE | `/api/v1/donors/{id}` |
| POST | `/api/v1/donors/{id}/appointments` |
| GET | `/api/v1/donors/{id}/appointments` |

### Règles métier

- R1 : groupe sanguin valide.
- R2 : adresse e-mail unique par donneur.
- R3 : au moins 56 jours entre deux dons.

## Tests

Les tests unitaires et d'intégration peuvent être lancés dans chaque service avec :

```bash
cd donor-service
mvn test
```

Répéter pour `stock-service`, `hospital-service` et `api-gateway`.

Les scénarios de test manuels REST, gRPC et SOAP sont disponibles dans :

`postman/scenarios.sh`

Pour les exécuter :

```bash
bash postman/scenarios.sh
```

## Contrats

- `contracts/openapi.yaml` : contrat REST.
- `contracts/stock.proto` : contrat gRPC.
- `contracts/hospital.wsdl` et `contracts/hospital.xsd` : contrat SOAP.

## Équipe

Les contributions de chaque membre sont présentées dans le projet et sa documentation.
