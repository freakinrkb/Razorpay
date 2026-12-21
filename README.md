# Razorpay (Backend) — Monolith

Spring Boot 4.1 / Java 25 payment-gateway clone: merchant signup/login (JWT),
API-key management (Basic `keyId:keySecret`, BCrypt-hashed secrets, rotation),
orders, payments (UPI/CARD/NETBANKING via simulated bank callbacks),
card vault tokenization (AES-GCM PAN encryption), outbox→Kafka events,
webhook delivery with retries/DLQ, refunds, and nightly/manual settlements.

## Requirements

- **JDK 25** (Temurin 25 recommended). Do *not* use JDK 27 — the Lombok
  version managed by Spring Boot 4.1 fails there
  (`ExceptionInInitializerError: EndPosTable`).
- Postgres, Redis, Kafka — see `services.docker-compose.yaml`
  (postgres `5432`, redis `6379`, kafka `29092` on the host).

## Run

```bash
docker compose -f services.docker-compose.yaml up -d   # or podman equivalent
./mvnw -B package -DskipTests
java -jar target/razorpay-0.0.1-SNAPSHOT.jar            # http://localhost:8080
```

`application.yaml` defaults already match the compose file
(`DB_URL=jdbc:postgresql://localhost:5432/razorpay-db`, `DB_USER=anuj`,
`DB_PASS=password`, Redis `localhost:6379`, Kafka `localhost:29092`).
Override with env vars, e.g. for a local Postgres on 9090:

```bash
DB_URL=jdbc:postgresql://localhost:9090/razorpayDB DB_USER=rkb DB_PASS=rkb21 \
VAULT_MASTER_KEY=<32-byte-base64> JWT_SECRET=<secret> java -jar target/*.jar
```

> `VAULT_MASTER_KEY` must decode to 16/24/32 bytes (AES key) — the bundled
> default is a valid 32-byte demo key; always override outside local dev.
> Existing databases created before the settlement fix need:
> `ALTER TABLE settlement ALTER COLUMN bank_reference DROP NOT NULL;`
> `ALTER TABLE settlement ALTER COLUMN refund_amount_units DROP NOT NULL;`
> `ALTER TABLE settlement ALTER COLUMN refund_amount_currency DROP NOT NULL;`

## Smoke flow

```bash
# 1. merchant + login (JWT), then activate for settlements:
curl -X POST localhost:8080/v1/auth/signup -d '{"name":"Shop","email":"a@b.com","password":"password123","businessType":"PRIVATE_LIMITED"}' -H 'Content-Type: application/json'
curl -X POST localhost:8080/v1/auth/login  -d '{"email":"a@b.com","password":"password123"}' -H 'Content-Type: application/json'   # -> accessToken
curl -X POST localhost:8080/v1/merchants/<merchantId>/activate -H "Authorization: Bearer <jwt>" \
  -d '{"settlementBankAccount":"1234567890","settlementBankIfsc":"SBIN0001234","settlementBankAccountHolderName":"Shop"}' -H 'Content-Type: application/json'

# 2. API key (JWT) -> order + payment (Basic keyId:keySecret)
curl -X POST localhost:8080/v1/merchants/api-keys -H "Authorization: Bearer <jwt>" -d '{"environment":"TEST"}' -H 'Content-Type: application/json'
curl -X POST localhost:8080/v1/orders -u '<keyId>:<keySecret>' -d '{"amount":{"amountUnits":100000,"currency":"INR"},"receipt":"r1"}' -H 'Content-Type: application/json'
curl -X POST localhost:8080/v1/payments -u '<keyId>:<keySecret>' -d '{"orderId":"<orderId>","method":"UPI","methodDetails":{"vpa":"x@upi"}}' -H 'Content-Type: application/json'
# The bank-callback simulator resolves AUTHORIZING payments automatically
# (UPI 1-3s, CARD 2-6s) and auto-captures; poll:
curl localhost:8080/v1/payments/<paymentId> -u '<keyId>:<keySecret>'        # -> CAPTURED, order -> PAID
curl -X POST localhost:8080/v1/payments/<paymentId>/refund -u '<keyId>:<keySecret>' -d '{}' -H 'Content-Type: application/json'
curl -X POST localhost:8080/v1/admin/settlements/run -H "Authorization: Bearer <jwt>"   # manual settlement batch
```

Key endpoints: `POST /v1/auth/{signup,login}`, `/v1/merchants/api-keys`
(+ `/{keyId}/rotate`, `DELETE /{keyId}`), `POST /v1/merchants/{id}/activate`,
`/v1/merchants/webhooks`, `POST|GET /v1/orders`, `POST|GET /v1/payments`,
`POST /v1/payments/{id}/capture|refund`, `POST /v1/vault/tokenize`
(requires `customerId` + `cardHolderName`), `POST /v1/admin/settlements/run`.

Tests: `./mvnw test` (state-machine unit tests; no infra needed).

See `FIXES.md` for the bug-fix changelog of Dec 2026.
The interactive project journey is in `docs/` (GitHub Pages).
