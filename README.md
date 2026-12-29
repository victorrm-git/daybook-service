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

## Docker image

```bash
docker build -t daybook-service .
# For AWS (ECS Fargate on ARM / Graviton)
docker buildx build --platform linux/arm64 -t daybook-service .
```

In AWS the image is built and pushed by `cdk deploy` from the `daybook-infra` repository, and the
service runs with `SPRING_PROFILES_ACTIVE=dev` (Cognito issues the tokens).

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
| PATCH | `/api/v1/me` | Edit first name, last name and alias |
| PATCH | `/api/v1/me/settings` | Edit time zone, cut-off time, correction window, recommended tasks and "done & learned" |
| GET | `/api/v1/days/today` | View of the current logical day |
| GET | `/api/v1/days/pending` | Automatically closed days still inside the correction window |
| GET | `/api/v1/days/{date}` | View of a past day |
| PUT | `/api/v1/days/{date}/habits` | Mark habits as done / not done (current day or within the correction window) |
| PUT | `/api/v1/days/{date}/worklog` | Save "done & learned" |
| GET | `/api/v1/worklog?from&to` | "Done & learned" history (max. 366 days), newest first, with `editable` per entry |
| GET | `/api/v1/days/{date}/tasks` | Tasks of a day |
| PUT | `/api/v1/days/{date}/tasks` | Set 1–3 tasks for today or tomorrow |
| PATCH | `/api/v1/days/{date}/tasks/{position}` | Mark a task as completed |
| POST | `/api/v1/days/{date}/close` | Manual close of the current day (`CLOSE_INCOMPLETE` lists what is missing) |
| GET | `/api/v1/habits?status=ACTIVE\|ARCHIVED\|ALL` | List habits |
| POST | `/api/v1/habits` | Create a habit |
| GET | `/api/v1/habits/{id}` | Get a habit |
| PUT | `/api/v1/habits/{id}` | Edit a habit (send `version` for optimistic locking) |
| POST | `/api/v1/habits/{id}/archive` | Archive (keeps history and streaks) |
| POST | `/api/v1/habits/{id}/unarchive` | Reactivate |
| GET / POST | `/api/v1/horizons` | List (creates the 3 default horizons on first call) / create horizons |
| PUT / DELETE | `/api/v1/horizons/{id}` | Edit / delete a horizon (`HORIZON_IN_USE`, `LAST_HORIZON`) |
| PUT | `/api/v1/horizons/order` | Reorder horizons |
| GET / POST | `/api/v1/goals` | List (`horizonId`, `status`) / create goals |
| GET / PUT / DELETE | `/api/v1/goals/{id}` | Get / edit / delete a goal and its reviews |
| PATCH | `/api/v1/goals/{id}/status` | `ACTIVE`, `COMPLETED` or `ABANDONED` |
| GET / POST | `/api/v1/goals/{id}/reviews` | Review history / review a goal today |
| GET | `/api/v1/reviews/pending` | Due horizons with the goals that still need review |
| GET / POST | `/api/v1/projects` | Board of projects, by column and position / create a project |
| GET / PUT / DELETE | `/api/v1/projects/{id}` | Get / edit title, description and due date / delete with its comments |
| PUT | `/api/v1/projects/{id}/position` | Move to a column (`TODO`, `IN_PROGRESS`, `DONE`) and `index`; returns the board |
| POST | `/api/v1/projects/{id}/tasks` | Add a task (max. 100) |
| PATCH / DELETE | `/api/v1/projects/{id}/tasks/{taskId}` | Rename or complete / delete a task |
| GET / POST | `/api/v1/projects/{id}/comments` | Comments, newest first / add a comment |
| DELETE | `/api/v1/projects/{id}/comments/{commentId}` | Delete a comment |
| GET | `/actuator/health` | Health check |

Errors follow RFC 9457 (`ProblemDetail`) with an extra `code` field, e.g. `VALIDATION_ERROR`, `NOT_FOUND`,
`HABIT_NAME_TAKEN`, `CONCURRENT_MODIFICATION`, `HABIT_NOT_APPLICABLE`, `DAY_IN_FUTURE`, `DAY_LOCKED`,
`DAY_NOT_OPEN`, `CLOSE_INCOMPLETE`, `TASK_LIMIT_EXCEEDED`, `TASKS_NOT_EDITABLE`, `WORKLOG_DISABLED`.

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
| `goals` | Horizons, goals and periodic reviews |
| `projects` | Board of projects with tasks, comments and due dates |

Each module exposes its public API in its base package; sub-packages (`persistence`, `web`) are internal.

## Logical day

`LogicalDayCalculator` turns "now" into the user's logical day using their time zone and cut-off time:

- cut-off before 12:00 (e.g. 00:00, 01:00): the day closes the next morning;
- cut-off from 12:00 (e.g. 23:00): the day closes that same evening.

A day's status is never written by a job: `DayStatusResolver` derives `OPEN` / `CLOSED_AUTO` from the closing instant and stores only manual closes and corrections.
