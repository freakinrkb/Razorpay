# Bug fixes — Dec 2026

Verified live end-to-end (JDK 25 + Postgres/Redis/Kafka):
signup→activate→api-key→order→UPI/CARD payment→auto-capture→
settlement→refund→webhook DELIVERED. Previously broken items:

## Payment never completed (critical)
- `BankCallbackSimulator`: uncommented `@Scheduled` (was disabled, payments
  stuck in `AUTHORIZING` forever).
- `PaymentServiceImpl.capture()` and `resolveAuthorization()`: added missing
  `@Transactional` — pessimistic-lock queries threw
  `TransactionRequiredException` (this is also why the simulator had been
  commented out: it crashed every 5s).

## Webhooks never delivered (critical)
- `WebhookEvent.attempts`: added `@Builder.Default` (Lombok builder ignored
  the `= 0` initializer → NOT-NULL constraint failure in the Kafka consumer).
- Same `@Builder.Default` fix: `Merchant.status`, `MerchantWebhookConfig.enabled`,
  `OrderRecord.orderStatus`, `Refund.status`.
  (`ApiKey.enabled`, `OutboxEvent.*`, `OrderRecord.attempts` already had it — untouched.)

## Vault/webhook-config always failed
- `application.yaml`: `vault.master-key` decoded to 49 bytes (AES rejects it:
  "invalid secret key"). Replaced with a valid 32-byte Base64 default,
  overridable via `VAULT_MASTER_KEY`. JWT secret now `${JWT_SECRET:...}`.
- DB defaults aligned with `services.docker-compose.yaml`
  (`5432/razorpay-db`, `anuj`/`password`; previously `9090/razorpayDB`/`rkb`,
  so compose users crashed on boot). Kafka `trusted.packages` fixed to
  `com.example.razorpay.*`; simulator method key `NET_BANKING`→`NETBANKING`.

## Errors masked as HTTP 200 empty body
- `JwtAuthenticationFilter` / `ApiKeyAuthenticationFilter`: no longer swallow
  exceptions — if no resolver handles it, rethrow as `ServletException`
  (proper 500 JSON via Boot error handling) instead of an empty 200.
- `GlobalExceptionHandler`: added handlers — `AuthenticationException`→401,
  `JwtException`→401, Coyote `BadRequestException`→401,
  `InvalidStateTransitionException`→409, `BusinessRuleViolationException`→409
  (was falling through to masked 200), `IdempotencyConflictException`→409,
  `IllegalArgumentException`→400, `DataIntegrityViolationException`→409.

## Broken / missing endpoints
- `ApiKeyController`: `@DeleteMapping("/keyId")` → `"/{keyId}"` (revoke was 404/500).
- `ApiKeyService.listByMerchant`: return type was `ApiKeyService` with a cast
  of the list to it (`ClassCastException` on every call) → `List<ApiKeyResponse>`.
- `OrderServiceImpl.create`: `customerId` was computed but never set on the
  order builder → orders had `customerId=null`.
- `MerchantMapper`: map `status`→`merchantStatus` (response was always null).
- Added `GET /v1/orders/{id}`, `GET /v1/payments/{id}`.
- Added `POST /v1/payments/{id}/refund` (+ `RefundRequest/Response/Repository`):
  full/partial refunds via state machine `CAPTURED→PARTIALLY_REFUNDED→REFUNDED`,
  amount validation, `REFUND_CREATED` outbox event.
- Added merchant KYC activation `POST /v1/merchants/{id}/activate`
  (`PENDING_KYC→ACTIVE` + settlement bank details). Settlement only processes
  ACTIVE merchants, so settlements were unreachable before.
- Added manual settlement trigger `POST /v1/admin/settlements/run`.

## Settlement correctness
- `Settlement.bankReference` and `refundAmount` columns were `NOT NULL` but
  unset at `INITIATED` insert → first settlement always failed. Now nullable
  (bank ref is assigned when the transfer is initiated). Existing DBs need:
  `ALTER TABLE settlement ALTER COLUMN bank_reference DROP NOT NULL;` and
  the same for `refund_amount_units/currency`.
- `resolveTransfer` success branch put the `Settlement` *entity* into the
  outbox JSON payload (`"settlementId", settlement`) → Jackson/Hibernate
  serialization failure rolled back every completion. Now sends the ID string.
- `resolveTransfer` never marked payments settled → same payments would be
  re-settled (double payout) next run. Now transitions
  `CAPTURED→SETTLED` + `settledAt`, and `processForMerchant` skips payments
  already linked to a non-FAILED settlement.

## Validation
- `TokenizeRequest`: `customerId` now `@NotNull`, `cardHolderName` `@NotBlank`
  (both are NOT-NULL columns; omitting them used to surface as masked 200/500).

## Tests / docs
- Deleted the 0-byte `RazorpayApplicationTests.java` (on GitHub it made
  `mvn test` pass with 0 tests). Added `PaymentStateMachineTest` (4 tests).
- Added `README.md` (JDK 25 requirement — JDK 27 breaks Lombok — infra,
  env vars, smoke flow). Requires JDK 25.
