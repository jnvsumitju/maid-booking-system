# Maid Booking System — Low-Level Design

## 1. Scope

A customer finds a maid, books her, pays per visit and may cancel. A maid declares what she
does, where, when and for how much. The interesting parts of the problem — and what this design
is organised around — are:

- **three booking types** (instant, scheduled, recurring) that must not fork the codebase
- **one slot, one booking**: inventory must never be sold twice
- **money**: per-visit payments, retryable without double charging, refundable by notice given
- **rules that change often**: pricing, refunds, search criteria

Non-functional targets: every rule testable without a database or a clock dependency, and
adding a booking type / payment method / search filter / pricing rule must mean *adding* a
class, not editing existing ones.

## 2. Layers

```
api/          HTTP. Map → delegate → map back. One advice turns domain failures into status codes.
 ↓ bo/        plain inputs/results, so the service layer never sees a DTO or an HTTP concern
service/      orchestration + policies. Decides order of operations; owns no invariants.
 ↓
domain/       aggregates, value objects, state machines. Refuses illegal states, knows no Spring.
 ↓
repository/   interfaces here, in-memory implementations behind them.
```

The rule that keeps this honest: **an object's invariants live with the object**. A booking
cannot be moved to a status it does not allow, a maid cannot be created without a service or a
working window, `Money` cannot be negative. Services arrange calls; they never patch state.

## 3. Domain model

```mermaid
classDiagram
    class Maid {
        id, name, gender, locality
        Set~ServiceType~ services
        Money hourlyRate
        double rating
        offers(serviceType)
        canServe(slot)
        reserve(slot)
        release(slot)
    }
    class MaidAvailability {
        Set~AvailabilityWindow~ windows
        Set~TimeSlot~ bookedSlots
        isWithinWorkingHours(slot)
        isFree(slot)
    }
    class Booking {
        id, customerId, maidId, serviceType, type
        BookingStatus status
        recordPayment(seq, paymentId)
        cancelOccurrence(seq, refund)
        completeOccurrence(seq)
    }
    class BookingOccurrence {
        int sequence
        TimeSlot slot
        Money price
        OccurrenceStatus status
        paymentId, refundedAmount
    }
    class Payment {
        id, bookingId, occurrenceSequence
        Money amount, PaymentMethod method
        PaymentStatus status
        idempotencyKey, gatewayReference
        recordRefund(amount)
    }
    Maid *-- MaidAvailability
    MaidAvailability *-- AvailabilityWindow
    Booking *-- BookingOccurrence
    Booking ..> RecurrenceRule
    Payment ..> BookingOccurrence : settles
```

### Value objects

- **`Money`** — `BigDecimal` at scale 2, `HALF_UP`, never negative; equality by value, so
  `200` equals `200.00`. Arithmetic returns new instances (`plus`, `minus`, `percentage`).
- **`TimeSlot`** — a **half-open** interval `[start, end)`, so 10:00–12:00 and 12:00–14:00 do
  not overlap. Slots may not cross midnight, which keeps "is this inside a working window"
  a same-day comparison.

### The central decision: occurrences

A booking owns a list of `BookingOccurrence`. A single visit is a booking with one occurrence;
a recurring booking is one with many. Everything downstream — pricing, payment, cancellation,
refunds, completion — is written **once, against an occurrence**, and recurrence stops being a
special case anywhere but in slot resolution. A recurring booking is therefore naturally paid
per visit and cancellable per visit.

A booking's own status is derived from its occurrences: once none are active it settles to
`COMPLETED` if any visit was served, otherwise `CANCELLED`.

## 4. State machines

**Occurrence** — `PENDING_PAYMENT` (slot held, money not taken)

| from | allowed to |
|---|---|
| `PENDING_PAYMENT` | `PAID`, `CANCELLED` |
| `PAID` | `COMPLETED`, `CANCELLED` |
| `COMPLETED`, `CANCELLED` | — (terminal) |

**Booking**

| from | allowed to |
|---|---|
| `PENDING_PAYMENT` | `CONFIRMED`, `CANCELLED` |
| `CONFIRMED` | `COMPLETED`, `CANCELLED` |
| `COMPLETED`, `CANCELLED` | — (terminal) |

The first successful payment confirms the booking; later visits of a series are paid as they
come up. Any attempt to change a terminal booking raises `InvalidStateTransitionException`,
which the API reports as `409`.

## 5. How the patterns earn their place

| Concern | Pattern | Where | Adding a case means |
|---|---|---|---|
| Booking types | Strategy + Registry | `BookingTypeHandler`, `BookingTypeHandlerRegistry` | one `@Component` implementing `supports()` + `resolveSlots()` |
| Search criteria | Specification | `MaidFilter` + one filter per criterion | one `@Component`; absent criterion ⇒ `true` |
| Pricing | Strategy + Decorator | `PricingStrategy`, `PeakHourSurchargePricing` wrapping `HourlyRatePricing` | a new strategy, or another decorator |
| Refunds | Strategy | `RefundPolicy`, `TieredNoticeRefundPolicy` | a new policy bean |
| Payment providers | Adapter + Registry | `PaymentGateway`, `PaymentGatewayRegistry` | one gateway + a `PaymentMethod` constant |
| Inventory | Aggregate + explicit lock | `Maid`/`MaidAvailability`, `AvailabilityService` | — |
| Persistence | Repository | `*Repository` interfaces, in-memory impls | swap the implementation |
| Time & ids | Dependency injection | `Clock`, `IdGenerator` | — (makes time- and id-dependent rules testable) |

`MaidSearchService` knows no criterion by name: it narrows by locality, then asks every
registered filter. Filters declare an `order()` so cheap, selective checks run before the
expensive availability scan (service type 10 → skills 20 → rating 30 → price 40 → gender 50 →
availability 90), and duplicate registrations fail at startup rather than shadowing silently.

`BookingService` likewise knows nothing about booking types:

```mermaid
sequenceDiagram
    participant C as Client
    participant BC as BookingController
    participant BS as BookingService
    participant H as BookingTypeHandler
    participant AS as AvailabilityService
    participant P as PricingStrategy
    C->>BC: POST /bookings
    BC->>BS: book(request)
    BS->>BS: maid exists? offers the service?
    BS->>H: resolveSlots(request)
    H-->>BS: slots (1 for single, N for recurring)
    BS->>AS: reserveAll(maidId, slots)
    Note over AS: all slots or none
    BS->>P: priceFor(maid, slot) per slot
    BS->>BS: new Booking(occurrences) → save
    BS-->>BC: Booking (PENDING_PAYMENT)
```

If anything after the hold throws, `BookingService` releases the slots before rethrowing — a
failed booking must not leave inventory blocked.

## 6. Inventory and concurrency

Slots are the only contended resource, so they get the only explicit locking:

- `AvailabilityService` keeps a **`ReentrantLock` per maid id**. Two customers racing for the
  same maid serialise; two customers booking different maids do not.
- `reserveAll` is **all-or-nothing**: it rejects a self-overlapping request up front, then takes
  slots one by one and releases what it already took if any slot fails.
- Search is deliberately **advisory** — `AvailabilityFilter` reads availability without the
  lock, because results are a suggestion. The authoritative check is `reserveAll` at booking
  time, so a slot shown as free can still be lost to a faster customer, who then gets a `409`.

`AvailabilityServiceConcurrencyTest` replays contended scenarios 60× each: eight threads on one
slot yield exactly one winner, and a loser's multi-slot request leaves no partial hold.

## 7. Money

**Pricing.** `HourlyRatePricing` pro-rates the maid's hourly rate over the slot (4-dp hours,
then rounded to paise). `PeakHourSurchargePricing` is `@Primary` and decorates it, adding 25%
(configurable) when a visit *starts* inside 07:00–10:00 or 18:00–21:00. Stacking another rule
means wrapping, not editing.

**Paying.** One payment per occurrence. The caller supplies an `idempotencyKey`, stored with
the payment: a replay returns the original payment without re-charging, and a replay of a
*declined* key re-raises the same failure. A decline is recorded as a `FAILED` payment (for
support and for retry history) and leaves the booking untouched.

**Cancelling.** `CancellationService` resolves the targets (one occurrence, or every active one
for `SERIES`), refuses visits already in the past, asks the `RefundPolicy` how much comes back
given the notice, moves the money through the gateway, records the refund on the occurrence, and
**releases the slots** so they can be resold. Default tiers: ≥24h full, ≥4h half, otherwise
nothing (both thresholds configurable).

**Gateways.** `PaymentGateway` normalises providers to `charge`/`refund` + a `GatewayResponse`,
so no caller branches on provider. The mocks are deliberately opinionated: the card gateway
declines above ₹50,000, and the wallet holds a real balance so the decline path is reachable —
it remembers whose wallet each charge came from so a refund can credit it back.

## 8. Error mapping

`ApiExceptionHandler` is the only place HTTP status codes are chosen:

| Exception | Status | Code |
|---|---|---|
| `ResourceNotFoundException` | 404 | `NOT_FOUND` |
| `SlotUnavailableException` | 409 | `SLOT_UNAVAILABLE` |
| `InvalidStateTransitionException` | 409 | `INVALID_STATE` |
| `PaymentFailedException` | 402 | `PAYMENT_FAILED` |
| `InvalidRequestException`, `IllegalArgumentException` | 400 | `INVALID_REQUEST` |
| `MethodArgumentNotValidException` | 400 | `VALIDATION_FAILED` (names the fields) |

Mapping `IllegalArgumentException` matters: value-object guards (`Money` negative, window end
before start) then surface as client errors rather than 500s.

## 9. Extension points

| To add… | Do this | Nothing else changes |
|---|---|---|
| "next available this week" booking | a `BookingTypeHandler` + a `BookingType` constant | `BookingService`, controllers |
| net-banking / BNPL | a `PaymentGateway` + a `PaymentMethod` constant | `PaymentService`, controllers |
| "verified maids only" filter | a `MaidFilter` | `MaidSearchService`, `SearchCriteria` only gains a field |
| festive surge pricing | a `PricingStrategy` (optionally decorating) | `BookingService` |
| subscription refund rules | a `RefundPolicy` bean | `CancellationService` |
| a real database | implement the three repository interfaces | services, domain |

## 10. Known limitations

Honest list, roughly in the order I would fix them:

1. **No persistence.** Everything is `ConcurrentHashMap`; a restart loses all state. The
   repository interfaces are the seam for JPA.
2. **Locks are in-process.** Per-maid `ReentrantLock` protects one JVM. Horizontally scaled,
   inventory needs the database: `SELECT … FOR UPDATE` on the maid row, or a unique constraint
   on `(maid_id, slot_start)` and letting the insert fail.
3. **Writes are not atomic.** `PaymentService` saves the payment then the booking; a crash
   between the two leaves money taken and the booking still unpaid. Same shape in
   `CancellationService`, where the gateway refund precedes the local state change. Real fix:
   one transaction around the local writes plus an outbox/reconciliation for the gateway call.
4. **Recurring bookings are never auto-charged.** Visit 2+ must be paid by an explicit call;
   there is no mandate or scheduler yet. The per-occurrence payment model is the hook for one.
5. **Search is a full scan** of a locality with no pagination.
6. **No identity.** `customerId` is an unvalidated string; there is no customer aggregate, no
   authentication and no authorization anywhere.
7. **Gateways are mocks**, including the wallet, which is in-memory and single-node.
8. **A failed onboarding burns an id** — `newId` is called before the `Maid` constructor
   validates. Harmless with UUID-based ids; move the call if ids ever become meaningful.
9. **Completion is manual**, with no check that the visit has actually ended.

## 11. Testing strategy

| Level | What | Why there |
|---|---|---|
| Domain | state machines, settlement, recurrence expansion, `Money`/`TimeSlot` edges | fast, exhaustive, no framework |
| Policies | pricing, refund tiers, every filter, handlers, registries | one class per rule, boundaries pinned (inclusive caps, half-open windows) |
| Services | booking/payment/cancellation over real repositories, mocking only the gateway | proves the order of operations: hold → price → persist, rollback on failure |
| API | all four controllers via standalone MockMvc + the real advice | binding, validation and status codes without a Spring context |
| Concurrency | contended reservations replayed 60× | the one invariant a single-threaded test cannot show |

345 tests run in a couple of seconds, so they stay in the normal `./mvnw test` path. Key
behaviours were checked by mutation: breaking the refund boundary, the reservation rollback,
the per-maid lock, idempotency replay, the card limit or the wallet credit-back each makes
tests fail — the one mutation that initially survived (hardcoding the idempotency key) exposed
a missing test, which was then added.
