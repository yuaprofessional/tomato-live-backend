# Tomato Live

Backend for order payment, dispatch, rider locations, and customer tracking. Built with Spring Boot 3, Java 17, MySQL 8, and Redis 7.

## Run locally

1. Install Docker and Docker Compose.
2. Copy `.env.example` to `.env`. Keep the local defaults for development; set unique secrets before deployment.
3. Start the services with `docker compose up --build`.
4. Open [API docs](http://localhost:8080/docs). Health is at `/actuator/health`.

MySQL tables are initialized from `src/main/resources/schema.sql`. Redis GEO stores recent rider coordinates; MySQL stores orders, dispatch jobs, offers, assignments, and events.

## Configuration

| Variable | Purpose |
| --- | --- |
| `MYSQL_HOST`, `MYSQL_PORT`, `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD` | MySQL connection |
| `REDIS_HOST`, `REDIS_PORT` | Redis connection |
| `JWT_SECRET` | HMAC key for bearer tokens; use at least 32 random bytes |
| `PAYMENT_WEBHOOK_SECRET` | HMAC key for payment webhooks; evaluator value is `whsec_aiopen_r2_test` |
| `ENABLE_EVAL_HOOKS` | Enables the evaluator actor fixture route; set `true` on the evaluation deployment |
| `OPENAI_API_KEY` | Optional key for model phrasing in support; order facts are always fetched by the app's `get_order_facts` tool first |
| `OPENAI_MODEL` | Model used by the support adapter (default `gpt-4.1-mini`) |

## Test actors and authentication

With eval hooks enabled, call `POST /api/eval/actors` with `{"riders":2,"restaurants":1,"customers":1,"near":{"lat":12.9716,"lng":77.5946},"rider_capacity":2}`. The response includes actor IDs and signed JWTs. Use `Authorization: Bearer <token>` for protected routes. These fixture tokens are the local test logins; there are no hard-coded user passwords.

## Required API

- `POST /api/orders` — customer JWT and `Idempotency-Key`; creates `PAYMENT_PENDING` order.
- `POST /api/payments/webhook` — signed `payment.succeeded` event; moves paid order to `PLACED`.
- `POST /api/orders/{id}/status` — role-checked status transition. Restaurant uses `ACCEPTED`, then `READY`; assigned rider uses `PICKED_UP`, then `DELIVERED`.
- `POST /api/riders/{id}/location` — rider location ping.
- `GET /api/riders/{id}/offers` — pending offers (`offer_id`, `order_id`).
- `POST /api/riders/{id}/offers/{offerId}/accept` — accepts a live offer.
- `GET /api/orders/{id}` — authorized order read.
- `GET /api/orders/{id}/track` — authorized SSE stream (`status`, `location`, and assignment events).
- `POST /api/support/ask` — grounded order status, location, and delay reason.
- `POST /api/eval/actors` — fixture actors, only when eval hooks are enabled.

Webhook signatures are `t=<unix seconds>,v1=<hex HMAC-SHA256(secret, "<t>.<raw body>")>`. Timestamps older than five minutes are rejected. Event IDs are unique in MySQL, so replay attempts are rejected.

## Current feature status

- Implemented in source: JWT roles, validation, common error format, order idempotency/state transitions, signed payment webhook, Redis GEO rider positions, 60-second offline handling, queued dispatch worker, timed rider offers, SSE tracking, ETA estimate, evaluator hooks, and tool-grounded support/classification. Set `OPENAI_API_KEY` to enable model-written support phrasing; the no-key fallback is deterministic.
- Deployment status: not deployed by this workspace yet. A public repository and a hosted live URL still need to be created and verified before submission.
- Automated test status: `mvn test` passes 8 unit tests covering webhook signature rejection and valid payment flow, illegal order transition rejection, idempotency header validation, location distance calculations, dispatch retry when no rider is nearby, and rejection of an expired offer. MySQL/Redis integration and true concurrent dispatch race tests remain unrun in this workspace.
- Local runtime status: MySQL and Redis are running in Docker; the API is running locally on port 8080. Smoke-tested `/actuator/health`, `/docs`, actor fixtures, order creation, signed payment, restaurant status changes, rider location and dispatch offer, rider acceptance, pickup, delivery, order read, grounded support, and opening the SSE tracking stream. All passed. A true multi-worker dispatch race test and hosted deployment check remain outstanding.

## AI usage log

AI assistance was used to explain the brief and draft the initial project structure and implementation. Review and understand each file before submission; update this log with the actual assistance used during development.

See [ARCHITECTURE.md](ARCHITECTURE.md) for module boundaries, data model, and concurrency trade-offs.
