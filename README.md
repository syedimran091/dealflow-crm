# Dealflow CRM

A sales pipeline backend for a small B2B team: a kanban of deals that the whole team sees update live, strict rules about how deals move, and a reporting service for the Monday numbers.

Two services, one Postgres:

| Service | Stack | Does |
|---|---|---|
| `crm-api/` | **Java 21, Spring Boot 4**, Spring GraphQL, JPA/Hibernate, Flyway, STOMP over **WebSockets**, **Redis** cache, **Firebase** Auth + FCM | The only writer. Creates and moves deals, enforces stage rules, pushes changes live. |
| `reports/` | **Django 6**, Django REST Framework, Django admin | Read-only analytics (funnel, win rate, days in stage, leaderboard) and a read-only admin. |

```mermaid
flowchart LR
    W[Web / mobile app<br/>Firebase login] -->|GraphQL + ID token| A[crm-api<br/>Spring Boot]
    W <-->|STOMP /topic/deals| A
    A -->|Flyway-owned tables| P[(Postgres)]
    A -->|pipeline cache| R[(Redis)]
    A -->|deal won| F[FCM topic<br/>deals-won]
    W -->|ID token| D[reports<br/>Django + DRF]
    D -->|read-only| P
```

## Rules the API enforces

- **Stages:** `LEAD → QUALIFIED → PROPOSAL → WON`. You can step back one stage, and mark LOST from any open stage. **WON is only reachable from PROPOSAL**, so nobody closes a deal that never had a proposal. WON and LOST are final.
- **Optimistic locking:** every move sends the `version` the client last saw. If a teammate moved the card in between, the API returns `STALE_VERSION` instead of silently overwriting their change.
- **Ownership:** only the deal owner can move it (`NOT_OWNER`).
- **Side effects after commit:** the WebSocket broadcast and the FCM push run only once the DB transaction commits, so nobody is notified about a move that rolled back.
- **Auth before execution:** a servlet filter rejects missing or invalid Firebase tokens with 401 *before* GraphQL runs. An earlier version checked the token inside a GraphQL interceptor, which would still have executed a mutation and only hidden its result. Easy to miss, and the test `rejectsRequestsWithoutAValidToken` now guards it.

Errors come back as GraphQL errors with a stable `extensions.code` (`ILLEGAL_MOVE`, `STALE_VERSION`, `NOT_OWNER`, `DEAL_NOT_FOUND`, `INVALID_INPUT`) so the UI can show the right message.

## Try it

```bash
docker compose up --build            # dev auth: send "Bearer dev:<uid>"
```

```graphql
# http://localhost:8080/graphiql  (header: Authorization: Bearer dev:priya)
mutation { createDeal(input: {title: "Annual Growth plan", company: "Kirana AI", amountInr: 59988}) { id version allowedMoves } }
mutation { moveDeal(id: 1, to: QUALIFIED, expectedVersion: 0) { stage version } }
query    { pipeline { stage count totalInr } }
```

Live board: connect a STOMP client to `ws://localhost:8080/ws` and subscribe to `/topic/deals`.

Reports:

```bash
curl -H "Authorization: Bearer dev:priya" localhost:8001/api/reports/summary?days=90
```

For real auth set `CRM_AUTH_MODE=firebase` and mount a Firebase service-account JSON. Both services then verify the same Firebase ID tokens (with revocation checks).

## Tests

```bash
cd crm-api && ./mvnw verify     # 9 tests: stage rules, full GraphQL flow over HTTP, 401 guard,
                                # optimistic locking, cache eviction, live STOMP events, FCM on win
cd reports && pip install -e ".[dev]" && pytest -q   # 6 tests: funnel, win rate, days-in-stage, auth, read-only admin
```

The Django models are `managed = False` in production: the Spring app's Flyway migration owns the schema, and `migrate` won't touch those tables. In tests the same models are managed, so the suite runs on SQLite with nothing else running. I also ran the reports against a real Postgres built from `V1__init.sql`, to make sure both sides agree on column names and types.

## What I'd do next

- Move the WebSocket broker to a relay (RabbitMQ) or Redis pub/sub so live updates work across several API instances.
- GraphQL subscriptions as an alternative to STOMP for web clients.
- Testcontainers so the Java suite runs against real Postgres and Redis in CI, not H2.
