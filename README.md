# Vebrank API

A multi-user REST API for domain SEO and performance ranking, 24-hour snapshot caching, and user-scoped domain tracking over time.

---

## Architecture & Engineering Highlights

- **Pluggable Hybrid Metrics Provider (`DomainMetricsProvider`):** `HybridDomainMetricsProvider` (`@Primary`) delegates directly to `MockDomainMetricsProvider` when `vebrank.provider.mode=mock`, or in `hybrid` mode executes `OpenPageRankClient` and `PageSpeedClient` concurrently via `CompletableFuture` on virtual threads bounded by `vebrank.provider.timeout-ms`. Client errors and timeouts sanitize exception logs (never logging request URIs or query-string API keys) and fall back gracefully to deterministic `MockDomainMetricsProvider` baselines when API keys are omitted or upstream calls fail.
- **Immutable Snapshot Caching & Historical Backfill:** Normalized domains (`DomainNormalizer`) map to append-only `DomainSnapshot` and `KeywordRanking` records with a 24-hour cache window (`RankingService`), force-refresh delta tracking, and deterministic 90/60/30-day historical backfill (`ReportService`) for immediate trend visualization.
- **Security & Transaction Discipline:** Stateless JWT authentication (`JwtAuthenticationFilter`, `BCrypt` password hashing, and delegated `401` entry point via `HandlerExceptionResolver`), strict user-scoped report isolation (`user_id` ownership checks returning `404` on cross-user access), and `spring.jpa.open-in-view=false` paired with explicit `TransactionTemplate` boundaries and `JOIN FETCH` repository queries.

---

## Tech Stack

- **Language & Framework:** Java 21, Spring Boot `4.2.0` (WebMVC, Validation)
- **Security:** Spring Security (stateless JWT), JJWT `0.12.6`, BCrypt
- **Persistence:** Spring Data JPA / Hibernate (`open-in-view=false`), MySQL `8.4` (`mysql-connector-j`), H2 (tests)
- **API Docs:** Springdoc OpenAPI 3 / Swagger UI (`3.2.1`)
- **Build & Runtime:** Gradle `9.9.2`, Docker (multi-stage `eclipse-temurin:21` Alpine), Docker Compose

---

## Quick Start

### 1. Docker Compose (Recommended)

Copy `.env.example` to `.env`, set a Base64-encoded 256-bit `JWT_SECRET` (for example, `openssl rand -base64 32`), and start MySQL + the API container:

```bash
cp .env.example .env
# Edit .env and set JWT_SECRET
docker compose up --build
```

The API waits for the MySQL `8.4` healthcheck and listens on `http://localhost:8080`.

### 2. Local Gradle

Ensure a MySQL instance is running with the configured database (`DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, and `JWT_EXPIRATION=86400000` loaded from your environment):

```bash
# macOS / Linux
./gradlew bootRun
```

```powershell
# Windows (PowerShell)
.\gradlew.bat bootRun
```

### 3. Web UI & Interactive API Docs

- **Web Dashboard:** `http://localhost:8080/` (zero-build Light/Dark UI for Auth, Domain Analyzer, Watchlist, and Compare)

When `SPRINGDOC_ENABLED=true` (default):
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **OpenAPI 3 Spec (JSON):** `http://localhost:8080/v3/api-docs`

Use the **Authorize** button (`bearerAuth`) in Swagger UI with a JWT obtained from `/api/v1/auth/register` or `/api/v1/auth/login`.

---

## Configuration Reference

All defaults are configured in [`src/main/resources/application.properties`](src/main/resources/application.properties) and [`.env.example`](.env.example).

| Variable | Default | Description |
| :--- | :--- | :--- |
| `MYSQL_DATABASE` / `DB_NAME` | `vebrank` | MySQL schema name |
| `MYSQL_USER` / `DB_USERNAME` | `vebrank` / `root` | MySQL username |
| `MYSQL_PASSWORD` / `DB_PASSWORD` | — | MySQL user password |
| `MYSQL_ROOT_PASSWORD` | — | MySQL root password (Docker Compose `db` service) |
| `JWT_SECRET` | — | Base64-encoded 256-bit+ HMAC signing secret |
| `JWT_EXPIRATION` | `86400000` | JWT token lifetime in milliseconds |
| `VEBRANK_PROVIDER_MODE` | `mock` | Metrics provider mode (`mock` or `hybrid`) |
| `OPEN_PAGERANK_API_KEY` | `""` | Optional Open PageRank API key (`hybrid` mode) |
| `PAGESPEED_API_KEY` | `""` | Optional Google PageSpeed Insights API key (`hybrid` mode) |
| `SPRINGDOC_ENABLED` | `true` | Toggle `/v3/api-docs` and `/swagger-ui.html` |

---

## API Reference

### Authentication (`/api/v1/auth`)

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Public | Register a user account and return a JWT (`201 Created`) |
| `POST` | `/api/v1/auth/login` | Public | Authenticate credentials and return a JWT (`200 OK`) |

### Domain Ranking (`/api/v1/ranking`)

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/ranking/analyze` | Bearer JWT | Normalize domain and return cached (< 24h) or fresh overview metrics |
| `GET` | `/api/v1/ranking/{domain}/keywords` | Bearer JWT | Paginated keyword rankings (`minPos`, `maxPos`, `page`, `size`, `sort`) |
| `GET` | `/api/v1/ranking/{domain}/sources` | Bearer JWT | Traffic channel and country share breakdown for latest snapshot |

### Tracked Reports (`/api/v1/reports`)

| Method | Path | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/reports` | Bearer JWT | Create a tracked domain report with 90/60/30-day backfill (`201 Created`) |
| `GET` | `/api/v1/reports` | Bearer JWT | List tracked domain reports for the authenticated user with metric deltas |
| `DELETE` | `/api/v1/reports/{id}` | Bearer JWT | Delete an owned tracked domain report (`204 No Content`) |
| `POST` | `/api/v1/reports/{id}/refresh` | Bearer JWT | Force-refresh domain snapshot bypassing the 24h cache |
| `GET` | `/api/v1/reports/{id}/history` | Bearer JWT | Fetch historical snapshot series (`days` 7–365, default `90`) |
| `POST` | `/api/v1/reports/compare` | Bearer JWT | Compare 2–3 domains across overview metrics, shared keywords, and gaps |

---

## Running Tests

Run the 82-test JUnit 5 & MockMvc suite (including `WebUiIntegrationTest`, `OpenApiIntegrationTest`, `AuthIntegrationTest`, `RankingIntegrationTest`, `ReportIntegrationTest`, and unit tests; uses in-memory H2 and `vebrank.provider.mode=mock`, requiring no MySQL or external network access):

```bash
./gradlew test
```

```powershell
.\gradlew.bat test
```
