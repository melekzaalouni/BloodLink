# BloodLink - Timeout Budget
## 1. Objective
Define the maximum waiting time for communication between donor-service and external services.
## 2. Timeout Configuration
| Communication | Timeout | Description |
|---|---|---|
| Donor to Stock (gRPC) | 2 seconds | Maximum duration per GetStock attempt |
| gRPC Retry | 2 attempts, 300 ms pause | One initial attempt and one retry |
| Donor to Hospital (SOAP) | 1 second | Connection timeout |
| Donor to Hospital (SOAP) | 3 seconds | Read timeout |
| API Gateway to Donor | 10 seconds | Gateway response timeout |
## 3. Total Timeout Budget
- gRPC: 2 x 2 seconds + 300 ms = approximately 4.3 seconds.
- SOAP: 1 + 3 = 4 seconds.
- Estimated sequential processing budget: approximately 8.3 seconds.
- API Gateway timeout: 10 seconds.
The gateway timeout must exceed the estimated donor-service processing time.
## 4. Failure Handling
### Technical failures
- gRPC UNAVAILABLE: service unavailable.
- gRPC DEADLINE_EXCEEDED: request timeout.
- SOAP connection/read timeout: technical communication failure.
### Business outcomes
- gRPC NOT_FOUND: normal business result (stock not found).
- SOAP business rejection: normal business result.
- Business outcomes must not be treated as infrastructure outages.
