\# BloodLink - Communication Flow



\## 1. Architecture and Communication



```mermaid

flowchart TD

&#x20;   Client\[Client]

&#x20;   Gateway\[API Gateway]

&#x20;   Donor\[Donor Service]

&#x20;   Stock\[Stock Service]

&#x20;   Hospital\[Hospital Service]

&#x20;   DonorDB\[(Donor PostgreSQL)]

&#x20;   StockDB\[(Stock PostgreSQL)]

&#x20;   HospitalDB\[(Hospital PostgreSQL)]



&#x20;   Client -->|HTTP REST| Gateway

&#x20;   Gateway -->|HTTP REST - response timeout 10s| Donor

&#x20;   Donor -->|gRPC GetStock - deadline 2s per attempt, 2 attempts, 300ms pause| Stock

&#x20;   Donor -->|SOAP RequestBloodUnits - connect 1s, read 3s| Hospital

&#x20;   Donor -->|JPA / JDBC| DonorDB

&#x20;   Stock -->|JPA / JDBC| StockDB

&#x20;   Hospital -->|JPA / JDBC| HospitalDB

