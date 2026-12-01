# Payment Processing and Transaction Management System

A backend-focused payment application built with **Java 17, Spring Boot 3, PostgreSQL and React**. It exposes REST APIs for accounts, payments, refunds and transaction history, with a small React dashboard on top.

## Highlights

- **Idempotent payments**: every `POST /api/payments` requires an `Idempotency-Key` header. Replaying the same key returns the original result and never moves money twice (enforced in the service and by a unique database constraint).
- **Safe concurrent transfers**: account rows are locked with `PESSIMISTIC_WRITE` in a deterministic order, so simultaneous payments cannot overdraw an account or deadlock.
- **Server-side validation and error handling**: Bean Validation on every request, plus a global exception handler that returns consistent JSON errors (400, 404, 409, 422).
- **Refunds and status tracking**: payments move through `COMPLETED`, `FAILED` and `REFUNDED`. Failed attempts (such as insufficient funds) are recorded for auditing.
- **Schema migrations with Flyway**, DB-level `CHECK` constraints (positive amounts, non-negative balances, different accounts), and indexes for common queries.
- **Filterable, paginated transaction history** and OpenAPI/Swagger documentation.
- **Tests**: Mockito unit tests for payment rules and a MockMvc integration test covering idempotency, refunds and error codes.

## Architecture

```
React (Vite) ──HTTP──> Spring Boot REST API ──JPA/Hibernate──> PostgreSQL
                         controller -> service -> repository
```

| Layer | Package | Responsibility |
|---|---|---|
| Controller | `controller` | HTTP mapping, validation, status codes |
| Service | `service` | Business rules, transactions, locking |
| Repository | `repository` | Spring Data JPA access |
| Entity / DTO | `entity`, `dto` | Persistence model and API contracts |
| Exception | `exception` | Centralized error responses |

## Run with Docker (easiest)

```bash
docker compose up --build
```

- Frontend: http://localhost:3000
- API: http://localhost:8080
- Swagger UI: http://localhost:8080/swagger-ui.html

## Run locally

**Prerequisites:** JDK 17, Maven 3.9+, Node 20+, PostgreSQL 16 (or just the DB from Docker).

```bash
# 1. Database
docker compose up -d db

# 2. Backend
cd backend
mvn spring-boot:run

# 3. Frontend (new terminal)
cd frontend
npm install
npm run dev        # http://localhost:5173
```

Backend settings can be overridden with `DB_URL`, `DB_USER`, `DB_PASSWORD` and `CORS_ORIGINS`.

## API overview

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/accounts` | Create an account |
| GET | `/api/accounts` | List accounts |
| GET | `/api/accounts/{id}` | Get one account |
| POST | `/api/accounts/{id}/deposit` | Add funds |
| POST | `/api/payments` | Create a payment (requires `Idempotency-Key` header) |
| GET | `/api/payments?status=&accountId=&page=&size=` | Search transactions |
| GET | `/api/payments/{id}` | Get one payment |
| POST | `/api/payments/{id}/refund` | Refund a completed payment |

`POST /api/payments` returns `201` when completed and `422` when recorded as `FAILED`.

### Example

```bash
# Create two accounts
curl -X POST localhost:8080/api/accounts -H 'Content-Type: application/json' \
  -d '{"holderName":"Asha","email":"asha@example.com","currency":"USD","openingBalance":100.00}'
curl -X POST localhost:8080/api/accounts -H 'Content-Type: application/json' \
  -d '{"holderName":"Ben","email":"ben@example.com","currency":"USD","openingBalance":0}'

# Send a payment (safe to retry with the same key)
curl -X POST localhost:8080/api/payments \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: order-1001' \
  -d '{"sourceAccountId":"<asha-id>","destinationAccountId":"<ben-id>","amount":25.00,"currency":"USD","description":"Lunch"}'
```

## Tests

```bash
cd backend
mvn test
```

## Project structure

```
payment-processing-system/
├── backend/            Spring Boot API, Flyway migrations, tests, Dockerfile
├── frontend/           React + Vite dashboard, Dockerfile, nginx.conf
├── docker-compose.yml  PostgreSQL + backend + frontend
└── README.md
```

## Possible next steps

- Authentication and authorization (Spring Security with JWT)
- Publish payment events to Kafka for downstream consumers
- Multi-currency support with exchange rates
- GitHub Actions CI to run tests on every push

## License

MIT
