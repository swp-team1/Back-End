# Sports Center Management System — Backend

Backend REST API for the **Sports Center Management System** built with Java, Spring Boot, Maven, Spring Data JPA, Hibernate ORM, PostgreSQL, and Spring Security.

---

## 1. Project Overview

This repository contains the Spring Boot backend, authentication and booking APIs, subscription purchases, payment processing, invoicing, support tickets, in-app notifications, and revenue reporting.

## 2. Technology Stack

| Technology | Version / Provider | Purpose |
|---|---|---|
| Java | Target `17` (tested on JDK `25.0.2`) | Backend language |
| Spring Boot | `4.2.0` | Application framework |
| Maven | `3.9+` / Wrapper `3.9.12` | Build & dependency management |
| Spring Web | Managed by Spring Boot `4.2.0` | RESTful API infrastructure |
| Spring Data JPA & Hibernate | Hibernate `7.4.15.Final` | ORM & persistence layer |
| PostgreSQL & HikariCP | JDBC `42.7.14` / HikariCP `7.1.0` | Relational database & pooling |
| Spring Security | `7.2.0` | Stateless security foundation & CORS |
| Jakarta Validation | Hibernate Validator `9.1.6.Final` | Request DTO validation |
| Lombok | `1.18.48` | Boilerplate reduction |
| SpringDoc OpenAPI | `3.2.1` | Swagger UI & OpenAPI 3 docs |
| Spring Boot Actuator | Managed by Spring Boot `4.2.0` | Health & info monitoring |
| JUnit 5 / Mockito | JUnit `6.1.3` / Mockito `5.24.0` | Unit & Spring slice/context testing |
| Docker & Docker Compose | PostgreSQL `17` | Containerized database & app runtime |

## 3. Prerequisites

- JDK 17 or newer (JDK 25 tested)
- Apache Maven 3.9+ (or use included `./mvnw` / `mvnw.cmd`)
- PostgreSQL 17 (local installation or Docker Desktop)
- Docker & Docker Compose (for containerized database/app)

## 4. Java Installation

1. Install a JDK 17+ distribution (Eclipse Temurin or Oracle JDK).
2. Set `JAVA_HOME` and verify:
   ```bash
   java -version
   ```

## 5. Maven Setup

Verify Maven or use the included wrapper:
```bash
./mvnw -v
```
Or with system Maven:
```bash
mvn -v
```

## 6. PostgreSQL Installation

- **Option A (Docker):** Run PostgreSQL 17 using the included `docker-compose.yml` (see Section 10).
- **Option B (Local):** Install PostgreSQL 17, start the PostgreSQL service on port `5432`, and ensure `psql` or pgAdmin is available.

## 7. Database Creation

If running PostgreSQL locally without Docker, create the database:
```sql
CREATE DATABASE sports_center;
```
*(When using `docker-compose.yml`, PostgreSQL automatically initializes the `sports_center` database via `POSTGRES_DB`.)*

## 8. Environment Configuration

1. Copy `.env.example` to `.env`:
   ```bash
   cp .env.example .env
   ```
   Spring Boot loads the root `.env` for local runs, and Docker Compose reads it automatically. Never commit `.env`.
2. Update `.env` with your local credentials:
   ```properties
   SERVER_PORT=8080
   SPRING_PROFILES_ACTIVE=dev
   DB_URL=jdbc:postgresql://localhost:5432/sports_center
   DB_NAME=sports_center
   DB_USERNAME=postgres
   DB_PASSWORD=your_password
   CORS_ALLOWED_ORIGINS=http://localhost:3000,http://localhost:5173
   JWT_SECRET=<random secret of at least 32 bytes>
   JWT_ACCESS_EXPIRATION_MS=900000
   JWT_REFRESH_EXPIRATION_MS=2592000000
   ```
   Use a generated secret rather than the placeholder. JWT expiration values are in milliseconds. For online payments configure SePay bank code, account number, code prefix, and webhook API key in `.env` or a secret store; never commit live credentials.

## 9. Run Locally

1. Ensure PostgreSQL is running and environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`) are exported in your shell.
2. Start the application:
   ```bash
   ./mvnw spring-boot:run
   ```
3. Verify Actuator health:
   ```text
   http://localhost:8080/actuator/health
   ```

## 10. Run with Docker

1. Ensure Docker Desktop / Docker Engine is running and `.env` is configured.
2. Start PostgreSQL only (for local backend development):
   ```bash
   docker compose up -d postgres
   ```
3. Or build and start both PostgreSQL and the backend service:
   ```bash
   docker compose --profile full up -d --build
   ```

## 11. Access Swagger

When running with the `dev` profile:
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`

*(Swagger UI and `/v3/api-docs` are disabled and blocked in the `prod` profile.)*

## 12. Run Tests

Run unit and service tests:
```powershell
.\scripts\test-harness.ps1 -Suite Unit
```

Run PostgreSQL integration and API smoke tests. The harness starts the dedicated `sports_center_test` database on port `5433`:
```powershell
.\scripts\test-harness.ps1 -Suite Postgres
```

Run all test layers:
```powershell
.\scripts\test-harness.ps1 -Suite All
```

The harness writes JUnit XML under `target/surefire-reports` and a JSON summary to `target/test-harness-report.json`. API tests clear only the dedicated local `sports_center_test` database. GitHub Actions runs the harness against PostgreSQL and uploads both reports.

## 13. Payment, support, and reporting APIs

- Anyone can list active packages at `GET /api/v1/membership-packages`. Center Managers can list all non-deleted packages at `GET /api/v1/membership-packages/manage`, create and update packages with `POST` / `PUT /api/v1/membership-packages[/{id}]`, and soft-delete with `DELETE /api/v1/membership-packages/{id}`.
- Members create a pending subscription with `POST /api/v1/subscriptions`, then start SePay QR checkout with `POST /api/v1/payments/online/checkout` using an `idempotencyKey`. To renew an active or expired subscription, use `POST /api/v1/subscriptions/{subscriptionId}/renew`; the new period starts after the latest unexpired active/scheduled period. Only one unpaid subscription per member is allowed at a time.
- Center Managers and Receptionists record cash or bank-transfer payments at `POST /api/v1/payments/offline`. Both successful online and offline payments activate the subscription and issue one invoice in the same database transaction.
- Payment responses expose `canRetryOnline` and `canPayOffline`; clients must not offer offline collection while an online attempt is pending or `RECONCILIATION_REQUIRED`. SePay webhooks are accepted at `POST /api/v1/payments/sepay/webhook` and `POST /api/sepay/webhook` (returning `{"success": true}` for SePay CLI and production compatibility). Unknown or legacy online payments require Manager reconciliation before they can be closed.

For databases with previous gateway transactions, apply `src/main/resources/db/manual/V5__remove_vnpay.sql` after V3 and both V4 manual scripts before deploying this version. It moves unresolved legacy online payments to manual reconciliation and removes the retired provider value from the database constraint.
- A paid renewal for a future period is marked `SCHEDULED` until its start date. The daily job controlled by `SUBSCRIPTION_EXPIRY_CRON` activates scheduled periods and marks subscriptions `EXPIRED` after their end date, notifying members for both transitions.
- Members read payments and invoices under `/api/v1/payments/me` and `/api/v1/invoices/me`.
- Members create support tickets at `/api/v1/support-requests`; staff list and transition them through `OPEN`, `IN_PROGRESS`, `RESOLVED`, and `CLOSED`. Resolving a ticket requires a resolution note.
- In-app notifications are available at `/api/v1/notifications/me`; users can mark one or all as read.
- Center Managers can query `GET /api/v1/reports/revenue?startDate=YYYY-MM-DD&endDate=YYYY-MM-DD`. Paid revenue and transactions use payment timestamps; confirmed bookings use booking timestamps. Dates use `APP_CENTER_TIME_ZONE` and the range is limited to 366 days.

The payment entity adds `checkout_url`. Development Hibernate updates this column automatically; before deploying with the `prod` profile, apply [`V1__add_payment_checkout_url.sql`](./src/main/resources/db/manual/V1__add_payment_checkout_url.sql) to the existing database.
Payment reconciliation notifications add a value to the notification-type constraint; apply [`V4__payment_reconciliation_notifications.sql`](./src/main/resources/db/manual/V4__payment_reconciliation_notifications.sql) before deploying this version with the `prod` profile.

## 14. Attendance, training, and AI APIs

- Staff can check a member into a scheduled class on its session date with `POST /api/v1/attendance/check-in` (`classSessionId`, `memberId`). The member must have a confirmed booking; duplicate attendance is rejected. Coaches can manage attendance only for sessions they coach or substitute. Members read their attendance at `/api/v1/attendance/me`.
- Coaches create and manage individual- or class-targeted training plans under `/api/v1/training/plans`. Plans start as `DRAFT` and transition to `ACTIVE`, `COMPLETED`, or `ARCHIVED`. Class-plan assignments require a confirmed class member. Members read plans, assignments, and training records through `/api/v1/training/plans/me`, `/api/v1/training/assignments/me`, and `/api/v1/training/records/me`; members can progress assignments from `ASSIGNED` to `IN_PROGRESS` to `COMPLETED`.
- Members can request a workout recommendation at `POST /api/v1/ai/recommendations/workout` and chat at `POST /api/v1/ai/chat`. Conversations and messages are stored and are accessible only to their owner. The recommendation prompt may include the member fitness goal, experience level, and up to five recent progress/result notes; this context is sent to the configured AI provider. Responses are general exercise guidance, not medical advice.
- Configure the OpenAI-compatible chat completions endpoint with `AI_API_BASE_URL`, `AI_API_KEY`, and `AI_MODEL`. Keep the API key in local `.env` or a secret store; without it, AI requests return `503 Service Unavailable`. The default endpoint is `https://api.openai.com/v1`.
- Before deploying with the `prod` profile, apply [`V2__training_assignment_progress.sql`](./src/main/resources/db/manual/V2__training_assignment_progress.sql) to add assignment status and completion timestamps.
