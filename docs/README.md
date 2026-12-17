# PayLink — Digital Wallet & Bill-Payment Backend

PayLink is a Java 21 / Spring Boot 4 modular monolith with event-driven RabbitMQ integration for paying utility bills (`ElectroCo` v2 REST/HMAC, `AquaCo` SOAP XML, `TopUpNet` async REST + callback) from an immutable, ledger-backed EGP wallet.

## Quick Start (2 Commands)

Prerequisites: Docker & Docker Compose (Java 21 optional if using `./mvnw`).

```bash
docker compose up -d --build
curl -s http://localhost:8080/actuator/health
```

The first command starts PostgreSQL 16 (with Flyway migrations + seed catalog), RabbitMQ 4, the three mock billers, and the PayLink application on port `8080`.

## Running Tests & Coverage

```bash
# Unit & slice tests + JaCoCo coverage report (target/site/jacoco/index.html)
./mvnw test

# Live adapter & RabbitMQ integration tests (while docker compose stack is up)
RABBITMQ_PASSWORD=paylink ./mvnw test -Dtest="ElectroCoAdapterIT,AquaCoAdapterIT,TopUpNetAdapterIT,RabbitMqIntegrationTest"
```

## Services & Ports

| Service | Port | Purpose |
|---|---|---|
| `app` (PayLink API) | `8080` | REST API, Actuator `/actuator/health`, OpenAPI `/v3/api-docs`, Swagger UI `/swagger-ui.html` |
| `db` (PostgreSQL 16) | `5432` | Relational store (`paylink` / `paylink`, 17 Flyway-migrated tables) |
| `rabbitmq` | `5672` / `15672` | Event bus (`paylink.events` topic exchange -> `paylink.notifications`, `paylink.reconciliation`) |
| `electroco-mock` | `8081` | ElectroCo v2 REST/JSON mock (amounts in piasters, HMAC-SHA256 signed) |
| `aquaco-mock` | `8082` | AquaCo SOAP-style XML mock (~2s delay, rejects `> 100.00` EGP as `OVERPAYMENT`) |
| `topupnet-mock` | `8083` | TopUpNet async REST mock (`202 accepted`, calls back `POST /callbacks/topupnet`) |

## API Documentation (OpenAPI)

- Interactive Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI 3 JSON / YAML: `http://localhost:8080/v3/api-docs` and `http://localhost:8080/v3/api-docs.yaml`
- Account/Wallet/Support contract spec: [`docs/openapi-account-wallet.yaml`](docs/openapi-account-wallet.yaml)

## Default Demo Credentials & Headers

- **Support staff login** (`POST /api/support/login`): username `support`, password `support123` (override via `PAYLINK_STAFF_USERNAME` and `PAYLINK_STAFF_PASSWORD_HASH`).
- **Admin catalog/limits/reports** (`/api/admin/billers/**`): header `X-Admin-Role: ADMIN`.
- **CSRF protection** on `/api/accounts/**`, `/api/wallet/**`, `/api/support/**`: fetch token via `GET /api/accounts/csrf` and pass `X-CSRF-Token` with session cookie on write requests.

## Local Deployment & Rollback

On push to `main`, [`.github/workflows/ci.yml`](.github/workflows/ci.yml) compiles with warnings enabled, lints Python mock servers and Compose configuration, runs all tests, enforces `>= 70%` domain line coverage via JaCoCo, builds Docker images, deploys with `docker compose up -d --build`, verifies `/actuator/health`, `/api/billers`, and `/v3/api-docs`, and runs live adapter/broker integration tests.

To roll back a bad local deployment to the previous working tag or commit:

```bash
git checkout <previous-good-commit-or-tag>
docker compose up -d --build --force-recreate
curl -sf http://localhost:8080/actuator/health
```
