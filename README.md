# Maid Booking System

A low-level-design exercise: the backend for a home-services marketplace where customers
discover maids, book them instantly / for a future slot / on a recurring schedule, pay per
visit, and cancel with notice-based refunds.

Everything runs in memory — the point is the design, not the infrastructure.

## Stack

| | |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 4.2.0 (Spring Framework 7) |
| Build | Maven (wrapper included) |
| Docs | springdoc-openapi 3.2.1 → Swagger UI |
| Tests | JUnit 6, AssertJ, Mockito — 345 tests |

## Run it

```bash
./mvnw spring-boot:run
```

- API base: `http://localhost:8080/api/v1`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI spec: `http://localhost:8080/v3/api-docs`

On startup the app seeds four maids and funds one wallet so the API is usable immediately:

| id | locality | services | rate | rating | works |
|---|---|---|---|---|---|
| `maid-anita` | indiranagar | cleaning, dishwashing | ₹250 | 4.7 | every day 07:00–19:00 |
| `maid-bhavya` | indiranagar | cooking, cleaning | ₹400 | 4.2 | weekdays 08:00–14:00 |
| `maid-chetan` | koramangala | cleaning, laundry | ₹200 | 3.9 | every day 06:00–22:00 |
| `maid-deepa` | koramangala | babysitting, elder care, cooking | ₹500 | 4.9 | every day 09:00–18:00 |

Customer `cust-1` starts with ₹5,000 in their wallet. Turn the seeding off with
`--maid-booking.demo-data=false`.

## API

| Method | Path | What it does |
|---|---|---|
| `POST` | `/api/v1/maids` | Onboard a maid |
| `GET` | `/api/v1/maids/{maidId}` | Read one maid |
| `GET` | `/api/v1/maids/search` | Discovery — see query params below |
| `POST` | `/api/v1/bookings` | Book (instant, scheduled or recurring) |
| `GET` | `/api/v1/bookings/{bookingId}` | Read a booking with its occurrences |
| `GET` | `/api/v1/bookings?customerId=` | A customer's bookings |
| `POST` | `/api/v1/bookings/{bookingId}/payments` | Pay for one occurrence |
| `GET` | `/api/v1/bookings/{bookingId}/payments` | Payments of a booking |
| `POST` | `/api/v1/bookings/{bookingId}/cancellations` | Cancel one occurrence or the series |
| `POST` | `/api/v1/bookings/{bookingId}/occurrences/{sequence}/completion` | Mark a visit as served |
| `POST` | `/api/v1/wallet/{customerId}/credits?amount=` | Top up a wallet (test helper) |
| `GET` | `/api/v1/wallet/{customerId}` | Wallet balance |

Search parameters, all optional and all independent: `locality`, `serviceType`, `skills`
(repeatable), `startAt` + `durationMinutes` (availability for that slot), `minRating`,
`maxHourlyRate`, `gender`, `sort` (`RATING_DESC` default, `PRICE_ASC`, `PRICE_DESC`).

### A complete flow

Find a cleaner in Koramangala under ₹250/hour:

```bash
curl -s "http://localhost:8080/api/v1/maids/search?locality=koramangala&serviceType=CLEANING&maxHourlyRate=250&sort=PRICE_ASC"
```

Book a two-hour visit for tomorrow morning — **use a real future date**, the API refuses the
past (`?` below is the booking id from the response, e.g. `bkg-5b94a5fb`):

```bash
curl -s -X POST http://localhost:8080/api/v1/bookings -H 'Content-Type: application/json' -d '{"customerId":"cust-1","maidId":"maid-anita","serviceType":"CLEANING","type":"SCHEDULED","startAt":"2026-12-02T10:00:00","durationMinutes":120}'
```

→ `{"id":"bkg-…","status":"PENDING_PAYMENT","totalPrice":500.00,…}` — ₹250/hour × 2 hours.

Pay for the visit from the wallet. The `idempotencyKey` is yours to choose; replaying it
returns the same payment instead of charging again:

```bash
curl -s -X POST http://localhost:8080/api/v1/bookings/{bookingId}/payments -H 'Content-Type: application/json' -d '{"method":"WALLET","idempotencyKey":"demo-key-1"}'
```

→ payment `SUCCESS`, booking becomes `CONFIRMED`, wallet drops ₹5,000 → ₹4,500.

Cancel it — the refund follows the notice tiers and the slot goes back on the market:

```bash
curl -s -X POST http://localhost:8080/api/v1/bookings/{bookingId}/cancellations -H 'Content-Type: application/json' -d '{"scope":"OCCURRENCE","occurrenceSequence":1}'
```

→ with 12 hours' notice that is a half refund: `{"bookingStatus":"CANCELLED","totalRefund":250.00}`,
and the wallet is back up to ₹4,750.

An instant booking needs no date at all — it takes the slot starting at the current minute, so
it only succeeds while the maid is inside her working window (a 1-hour instant booking at 21:20
for a maid who finishes at 22:00 is a `409 SLOT_UNAVAILABLE`):

```bash
curl -s -X POST http://localhost:8080/api/v1/bookings -H 'Content-Type: application/json' -d '{"customerId":"cust-1","maidId":"maid-chetan","serviceType":"CLEANING","type":"INSTANT","durationMinutes":60}'
```

A recurring booking expands the rule into one occurrence per matching date (capped at 60), each
priced and held separately — the example below yields 8 visits totalling ₹4,000:

```bash
curl -s -X POST http://localhost:8080/api/v1/bookings -H 'Content-Type: application/json' -d '{"customerId":"cust-1","maidId":"maid-anita","serviceType":"CLEANING","type":"RECURRING","recurrence":{"days":["MONDAY","THURSDAY"],"startTime":"10:00:00","durationMinutes":120,"from":"2027-01-04","until":"2027-01-31"}}'
```

### Errors

Every failure comes back as `{"error": "...", "message": "..."}`:

| Status | `error` | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Bean-validation failure; the message names the fields |
| 400 | `INVALID_REQUEST` | A rule the domain refuses (past start time, service not offered, …) |
| 402 | `PAYMENT_FAILED` | The gateway declined |
| 404 | `NOT_FOUND` | No such maid / booking / occurrence / payment |
| 409 | `SLOT_UNAVAILABLE` | The slot is taken or outside the maid's working hours |
| 409 | `INVALID_STATE` | Illegal transition (paying a cancelled booking, cancelling a past visit, …) |

## Layout

```
api/          controllers + the exception advice
dto/          request/response records (bean validation lives here)
bo/           inputs and results passed between api and service
service/      orchestration: booking, payment, cancellation, availability, discovery
  discovery/  search service + one filter per criterion
  handlers/   one handler per booking type, behind a registry
  payment/    gateway abstraction, registry and the mock providers
  strategy/   pricing and refund policies
domain/       aggregates, value objects, state machines, domain exceptions
repository/   repository interfaces + in-memory implementations
config/       clock, OpenAPI, demo seed data
utils/        id generation
```

## Tests

```bash
./mvnw test
```

345 tests, a couple of seconds, no Spring context except one that checks the app wires up.
Unit tests for the domain and every strategy/filter/handler, service-level tests over real
repositories, MockMvc tests for all four controllers, and a concurrency test that replays
contended reservations to prove a slot is never sold twice.

## Design

[designs.md](designs.md) covers the domain model, the state machines, each pattern and why it
is there, the concurrency story, and the known limitations.
