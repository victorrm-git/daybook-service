# daybook-service

Backend of **Daybook**: daily close, habits, tasks, goals and a "done & learned" work log.

Spring Boot 3.5 · Java 21 · Spring Modulith · DynamoDB (single table) · OAuth2 resource server (JWT).

## Requirements

- JDK 21
- Maven 3.9+ (or the one bundled with your IDE)
- Docker (for DynamoDB Local)

## Run locally

```bash
# 1. DynamoDB Local on http://localhost:8000
docker compose up -d

# 2. Service on http://localhost:8080 (profile "local" is the default)
mvn spring-boot:run
```

The `local` profile:

- creates the `daybook-local` table in DynamoDB Local on start-up;
- replaces Amazon Cognito with a local identity provider (`/api/v1/local-auth/*`) that issues HS256 tokens with the same claims Cognito provides.

## Tests

```bash
mvn test
```

`ModularityTests` verifies with Spring Modulith that modules only use each other's public API.

## API (this iteration)

| Method | Path | Description |
|---|---|---|
| POST | `/api/v1/local-auth/sign-up` | Create a local account (local profile only) |
| POST | `/api/v1/local-auth/sign-in` | Get an access token (local profile only) |
| GET | `/api/v1/me` | Profile and settings; creates the profile on first call (`X-Timezone` header) |
| GET | `/api/v1/days/today` | View of the current logical day |
| GET | `/api/v1/days/pending` | Automatically closed days still inside the correction window |
| GET | `/actuator/health` | Health check |

Errors follow RFC 9457 (`ProblemDetail`) with an extra `code` field.

## Modules

| Package | Responsibility |
|---|---|
| `shared` | Time (logical day), errors, DynamoDB helpers, security (open module) |
| `identity` | Profile, settings and lazy provisioning |
| `localauth` | Local identity provider (profile `local`) |
| `habits` | Habits, logs and streaks |
| `tasks` | Daily tasks behind the `TaskProvider` port |
| `worklog` | Done & learned |
| `days` | Day status (derived, no scheduled jobs) and the day view |

Each module exposes its public API in its base package; sub-packages (`persistence`, `web`) are internal.

## Logical day

`LogicalDayCalculator` turns "now" into the user's logical day using their time zone and cut-off time:

- cut-off before 12:00 (e.g. 00:00, 01:00): the day closes the next morning;
- cut-off from 12:00 (e.g. 23:00): the day closes that same evening.

A day's status is never written by a job: `DayStatusResolver` derives `OPEN` / `CLOSED_AUTO` from the closing instant and stores only manual closes and corrections.
