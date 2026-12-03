# Wallet API

A small wallet service in Java 21 / Spring Boot 3. Accounts hold a balance in **paise** (a whole number, never a float), and money moves between them. Transfers can never take a balance below zero, even when many run at the same time.

## Run it

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

The API listens on `http://localhost:8080`. Data is stored in `./data/` (H2 file database), so it survives a restart. The only requirement is Java 21; the Maven wrapper downloads Maven itself.

## Test it

```bash
./mvnw test                   # Windows: mvnw.cmd test
```

| Test | What it shows |
|---|---|
| `TransferTest.transferSucceeds` | A transfer that works: 10000 → 7000 / 3000 |
| `TransferTest.transferIsRefusedWhenItWouldTakeBalanceBelowZero` | A transfer that's refused (422) and leaves both balances untouched |
| `TransferTest` (other cases) | Exact-balance transfer allowed; same-account, zero/negative, missing fields → 400; unknown account → 404 |
| `IdempotencyTest` | The same request sent twice (or 10× at once) with one `Idempotency-Key` moves money once; reusing a key for a different request → 422; a refused request isn't remembered, so it can be retried |
| `ConcurrentTransferTest` | 16 threads × 200 random transfers across 5 accounts: the total is unchanged, no balance is negative, and every attempt either succeeded or was refused. A second test runs A→B and B→A at the same time with no deadlock |
| `PersistenceTest` | Starts the app on a file DB, moves money, shuts it down, restarts it, and checks the balances |

## API

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/accounts` | `{"name":"alice"}` | `201` `{"id":1,"name":"alice","balancePaise":0}` |
| `GET` | `/accounts/{id}` | — | `200` account |
| `POST` | `/accounts/{id}/deposits` | `{"amountPaise":10000}` | `200` account |
| `POST` | `/transfers` | `{"fromAccountId":1,"toAccountId":2,"amountPaise":2500}` | `200` `{"transferId":..,"amountPaise":..,"from":{..},"to":{..}}` |

Deposits and transfers accept an optional `Idempotency-Key` header.

Errors are `{"code":"...","message":"..."}`:
`400 VALIDATION_ERROR` · `404 ACCOUNT_NOT_FOUND` · `422 INSUFFICIENT_FUNDS` · `422 IDEMPOTENCY_KEY_REUSED`

### Try it

```bash
curl -X POST localhost:8080/accounts -H 'Content-Type: application/json' -d '{"name":"alice"}'
curl -X POST localhost:8080/accounts -H 'Content-Type: application/json' -d '{"name":"bob"}'
curl -X POST localhost:8080/accounts/1/deposits -H 'Content-Type: application/json' -d '{"amountPaise":10000}'

# send this twice: the second call returns the same response and moves no money
curl -X POST localhost:8080/transfers -H 'Content-Type: application/json' -H 'Idempotency-Key: abc-123' \
     -d '{"fromAccountId":1,"toAccountId":2,"amountPaise":2500}'

curl localhost:8080/accounts/1      # 7500
```

## How it stays correct

- **Money is a `long` of paise.** No floating point. `Math.addExact` throws on overflow instead of wrapping around.
- **No overdrafts, even under concurrency.** A transfer is a single DB transaction that locks both account rows (`SELECT … FOR UPDATE`) *before* reading balances, then checks, debits and credits. Locks are taken in ascending account-id order, so opposing transfers (A→B, B→A) can't deadlock. A DB `CHECK (balance_paise >= 0)` backs this up.
- **Idempotency.** The key is the primary key of `idempotency_records`. The stored response is written **in the same transaction** as the money movement, so either both commit or neither does. If two requests with the same key race, the database refuses the second insert, its whole transaction (including the transfer) rolls back, and it returns the winner's stored response. The key is checked against a SHA-256 of the endpoint + body, so the same key with a different request is rejected. Refused requests (like insufficient funds) aren't stored, so the client can retry after topping up.
- **Durability.** H2 runs with `WRITE_DELAY=0`. While testing by hand I killed the process right after a transfer and found that H2's default 500 ms write delay had lost the last commits. With the delay off, every commit is on disk before the response is sent, and `PersistenceTest` covers restarts.
- **Audit trail.** Every deposit and transfer is also written to `ledger_entries`.

## Project layout

```
src/main/java/com/safeai/wallet/
  api/            WalletController + request/response records
  service/        WalletService: all money movement (transactions + locking)
  account/        Account entity (credit/debit rules) + repository with the row lock
  ledger/         LedgerEntry: append-only record of every movement
  idempotency/    IdempotencyService + stored responses
  error/          ApiException types → JSON errors
```

## What I'd change with more time

**Make the ledger the source of truth.** Right now the balance is a mutable column and the ledger is only an audit log. A proper double-entry ledger (every movement is a balanced debit+credit pair, and balances are derived from or regularly reconciled against entries) would make any drift detectable and give a full history.

Other things on the list:
- Postgres + Flyway migrations instead of H2 with `ddl-auto=update`
- Scope idempotency keys per client/API key and expire them after e.g. 24 h
- Add `GET /accounts/{id}/transactions`, plus authentication and authorization (today anyone can move money from any account)
- Add a currency to accounts if more than INR is ever needed

## How I used the coding agent

<!-- TODO: fill in yourself: what you asked the agent for, and what you changed or threw away. -->
