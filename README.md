# BloodLink

BloodLink est une plateforme orientée services (SOA) dédiée à la gestion des donneurs de sang, des stocks sanguins et des demandes des hôpitaux.

## Architecture

![BloodLink Architecture](docs/architecture.svg)

Consulter la [fiche d'architecture](docs/architecture.md).

## Services

| Service | Technologie | Port |
|---|---|---:|
| API Gateway | Spring Cloud Gateway | 8080 |
| Donor Service | REST / Spring Boot | 8081 |
| Stock Service | gRPC / Spring Boot | 9090 |
| Hospital Service | SOAP / Spring WS | 8083 |

## Bases de données

- donor_db : Donor Service
- stock_db : Stock Service
- hospital_db : Hospital Service

## Tests

Les scénarios de test manuels sont disponibles dans `postman/scenarios.sh`.

Pour les exécuter :

```bash
bash postman/scenarios.sh