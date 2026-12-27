# Architecture

## Runtime shape

```mermaid
flowchart LR
  Client[Customer, restaurant, rider] --> API[Spring Boot API]
  API --> Security[JWT and role checks]
  API --> MySQL[(MySQL: durable state)]
  API --> Redis[(Redis GEO: latest rider locations)]
  MySQL --> Worker[Scheduled dispatch worker]
  Worker --> Redis
  Worker --> MySQL
  API --> SSE[SSE tracking subscribers]
```

One deployable contains the API and worker. Dispatch is asynchronous: marking an order ready writes a MySQL queue row, and a scheduled worker claims it with `FOR UPDATE SKIP LOCKED`. This keeps dispatch work out of the request path and allows multiple app instances to claim different jobs.

## Folder map

- `auth/`: JWT parsing, security filter, current actor, and role checks.
- `api/`: request DTOs and the shared error response.
- `eval/`: opt-in actor fixture endpoint used by automated tests.
- `orders/`: order creation, visibility, state machine, and dispatch enqueue.
- `payments/`: raw-body HMAC verification and idempotent payment event handling.
- `locations/`: rider pings, Redis GEO writes/queries, and offline detection.
- `dispatch/`: queue worker, rider offers, expiration, and acceptance.
- `tracking/`: SSE subscribers and live event fan-out.
- `support/`: grounded support responses and delay classification.
- `src/main/resources/schema.sql`: MySQL schema and indexes.

## Data model

`actors` stores identities and roles. `riders` stores capacity and the latest database copy of location metadata. `orders` stores customer, restaurant, total, destination, idempotency key, and status. `dispatch_jobs` is the durable work queue. `offers` records 30-second rider invitations. `assignments` has one row per order and remains active until delivery or cancellation. `payment_events` deduplicates webhooks. `order_events` records status and assignment facts for support and future audit views.

Redis stores rider coordinates in one GEO index and last-ping times in a sorted set. A rider is eligible only if the last ping is under 60 seconds old. The in-memory SSE hub is an ephemeral connection registry; durable business facts remain in MySQL.

## Dispatch concurrency

1. A READY transition inserts a unique dispatch queue row.
2. A worker locks one due row using `FOR UPDATE SKIP LOCKED`, then locks the order row.
3. Redis returns nearby, recently active riders. The worker locks each MySQL rider row and checks active assignments plus unexpired offers against capacity.
4. It creates one pending offer and removes the queue job. If no rider qualifies, it delays the job and retries.
5. Expiration marks an offer expired and requeues its order. Acceptance locks the offer, order, and rider, rechecks the deadline and capacity, then inserts the unique order assignment in the same transaction.

The MySQL order lock serializes competing dispatch for one order. The rider row lock serializes capacity decisions for one rider. `assignments.order_id` is a primary key, giving a final database-level guard against duplicate assignments. An expired offer cannot be accepted because the acceptance path checks its database deadline while holding the offer lock.

## Order and payment rules

Creation starts at `PAYMENT_PENDING`. A valid, amount-matching, signed payment event advances it to `PLACED`. Restaurant actions advance `PLACED → ACCEPTED → READY`; rider actions advance `READY → PICKED_UP → DELIVERED`. Cancellation is allowed before pickup. Every state update is performed in a transaction and checked against the current state and caller role. Idempotency is unique per `(customer_id, idempotency_key)`.

## Trade-offs and next improvements

- MySQL is deliberately used as the durable dispatch queue so a Redis restart cannot lose pending work. The worker polls every 300 ms; for larger scale, replace polling with a dedicated broker while retaining MySQL assignment transactions.
- Redis GEO supports fast candidate lookup, while MySQL rider rows serialize capacity. Location coordinates are also copied to MySQL to support inspection and recovery; Redis is the freshness source for dispatch eligibility.
- ETA uses straight-line distance and a configurable average speed assumption. A production ETA should use road-network routing.
- SSE fan-out is local to one application instance. A multi-instance deployment should publish tracking events through Redis Pub/Sub or Streams so subscribers on every instance receive updates.
- Support calls the internal `get_order_facts` tool before composing a response. With `OPENAI_API_KEY`, a model is forced to call that tool and receives only its result; without a key, deterministic response rules are used. The status in the API response always comes from MySQL. Responses are checked for an incorrect order status and fall back to the grounded template if one is detected.
