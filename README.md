# 🚀 Vebrank API

A multi-user website rank and domain analytics REST API built with **Java 21**, **Spring Boot**, **Spring Security (JWT)**, **Spring Data JPA**, and **MySQL**.

Vebrank normalizes and validates domains, caches domain snapshots for 24 hours via a pluggable metrics provider layer, exposes paginated keyword rankings and traffic breakdowns, and lets authenticated users track domains over time with metric deltas, historical trends, and multi-domain comparisons.

---

## 🛠️ Tech Stack

- ☕ **Language & Framework:** Java 21, Spring Boot `4.2.0`
- 🔐 **Security:** Spring Security (stateless JWT), JJWT `0.12.6`, BCrypt
- 🗄️ **Persistence:** Spring Data JPA / Hibernate (`open-in-view=false`), MySQL (`mysql-connector-j`), H2 (offline tests)
- ⚙️ **Validation & Tooling:** Jakarta Validation, Jackson 3, Lombok, Gradle `9.9.2`

---

## 📁 Project Structure

```text
src/main/java/com/vebrank
├── config          # ApplicationConfig & SecurityConfig (JWT filter chain, CORS)
├── controller      # AuthController, RankingController, ReportController
├── dto             # Request/response records (auth, ranking, report, error)
├── entity          # User, Domain, DomainSnapshot, KeywordRanking, Report
├── exception       # Custom domain/HTTP exceptions & GlobalExceptionHandler
├── provider        # DomainMetricsProvider interface & MockDomainMetricsProvider
├── repository      # Spring Data JPA repositories
├── security        # JwtAuthenticationFilter, JwtService, JwtProperties
├── service         # AuthService, RankingService, ReportService
└── util            # DomainNormalizer (normalization & TLD/host validation)
```

---

## ⚙️ Configuration & Environment Variables

Configuration is loaded from [src/main/resources/application.properties](src/main/resources/application.properties). See [.env.example](.env.example) for a starter template.

| Variable | Required | Default | Description |
| :--- | :--- | :--- | :--- |
| `DB_NAME` | Yes | — | MySQL database name (connected at `jdbc:mysql://localhost:3306/${DB_NAME}`) |
| `DB_USERNAME` | No | `root` | MySQL username |
| `DB_PASSWORD` | Yes | — | MySQL password |
| `SHOW_SQL` | No | `false` | Log Hibernate SQL statements (`true` / `false`) |
| `JWT_SECRET` | Yes | — | Base64-encoded secret key (`>= 256` bits / 32 bytes; validated on startup) |
| `JWT_EXPIRATION` | Yes | — | JWT expiration in milliseconds (`> 0`, e.g. `86400000` for 24 hours) |

> 🌐 **CORS:** [SecurityConfig.java](src/main/java/com/vebrank/config/SecurityConfig.java) allows `http://localhost:5173` and `http://localhost:3000` for `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, and `OPTIONS` with `Authorization` and `Content-Type` headers.

---

## 🏁 Getting Started

### 🐳 Option 1: Start MySQL with Docker

> ℹ️ Note: A `docker-compose.yml` file is not yet included in this repository. You can run MySQL 8 in Docker and launch the Spring Boot app with Gradle:

```bash
docker run -d \
  --name vebrank-mysql \
  -e MYSQL_DATABASE=vebrankdb \
  -e MYSQL_ROOT_PASSWORD=change_me \
  -p 3306:3306 \
  mysql:8
```

### 🗄️ Option 2: Use a Local MySQL Instance

```sql
CREATE DATABASE vebrankdb;
```

### ▶️ Configure Environment Variables & Run with Gradle

Generate a Base64 256-bit JWT secret (e.g., `openssl rand -base64 32`) and export the variables from `.env.example`:

```bash
# macOS / Linux
export DB_NAME=vebrankdb
export DB_USERNAME=root
export DB_PASSWORD=change_me
export JWT_SECRET=$(openssl rand -base64 32)
export JWT_EXPIRATION=86400000

./gradlew bootRun
```

```powershell
# Windows (PowerShell)
$env:DB_NAME="vebrankdb"
$env:DB_USERNAME="root"
$env:DB_PASSWORD="change_me"
$env:JWT_SECRET="<base64-256-bit-secret>"
$env:JWT_EXPIRATION="86400000"

.\gradlew.bat bootRun
```

The server starts on `http://localhost:8080`.

---

## 📡 API Reference

> 🔒 All `/api/v1/ranking/**` and `/api/v1/reports/**` endpoints require `Authorization: Bearer <token>`. Unauthenticated requests return `401 Unauthorized`.

### 🔑 1. Auth (`/api/v1/auth`)

| Method | Endpoint | Auth | Status | Description |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Public | `201` | Register user (email normalized lowercase; password 8–72 chars with upper, lower, digit, special char) |
| `POST` | `/api/v1/auth/login` | Public | `200` | Authenticate with email & password and receive JWT |

```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"analyst@vebrank.com","password":"Password1!"}'
```

Response (`201 Created` / `200 OK`):

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "email": "analyst@vebrank.com"
}
```

---

### 📈 2. Ranking (`/api/v1/ranking`)

| Method | Endpoint | Auth | Status | Description |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/ranking/analyze` | Bearer | `200` | Normalize domain, return cached snapshot (< 24h) or fetch & persist new metrics |
| `GET` | `/api/v1/ranking/{domain}/keywords` | Bearer | `200` | Paginated keyword rankings for latest snapshot |
| `GET` | `/api/v1/ranking/{domain}/sources` | Bearer | `200` | Traffic channel and country share breakdown for latest snapshot |

#### Analyze Domain (`POST /api/v1/ranking/analyze`)

```bash
curl -X POST http://localhost:8080/api/v1/ranking/analyze \
  -H "Authorization: Bearer <token>" \
  -H "Content-Type: application/json" \
  -d '{"domain":"https://www.Stripe.com/pricing/"}'
```

Response (`200 OK`):

```json
{
  "domain": "stripe.com",
  "domainTrust": 7.4,
  "globalRank": 489210,
  "estOrganicTraffic": 142800,
  "totalKeywords": 38,
  "seoScore": 88,
  "performanceScore": 81,
  "capturedAt": "2026-11-30T14:20:00Z",
  "cached": false
}
```

#### Keyword Rankings (`GET /api/v1/ranking/{domain}/keywords`)

Query parameters:
- `minPos` (default `1`, must be `>= 1` and `<= maxPos`)
- `maxPos` (default `100`)
- `page` (default `0`)
- `size` (default `20`, capped at `100`)
- `sort` (default `estTraffic,desc`; allowed fields: `id`, `keyword`, `position`, `searchVolume`, `estTraffic`, `rankingUrl`)

```bash
curl "http://localhost:8080/api/v1/ranking/stripe.com/keywords?minPos=1&maxPos=20&page=0&size=2&sort=estTraffic,desc" \
  -H "Authorization: Bearer <token>"
```

Response (`200 OK`, serialized with `VIA_DTO`):

```json
{
  "content": [
    {
      "id": 12,
      "keyword": "stripe",
      "position": 1,
      "searchVolume": 28400,
      "estTraffic": 8520,
      "rankingUrl": "https://stripe.com/"
    }
  ],
  "page": {
    "size": 2,
    "number": 0,
    "totalElements": 14,
    "totalPages": 7
  }
}
```

#### Traffic Sources (`GET /api/v1/ranking/{domain}/sources`)

```bash
curl http://localhost:8080/api/v1/ranking/stripe.com/sources \
  -H "Authorization: Bearer <token>"
```

Response (`200 OK`):

```json
{
  "domain": "stripe.com",
  "capturedAt": "2026-11-30T14:20:00Z",
  "channels": [
    { "channel": "Organic Search", "percentage": 52.3 },
    { "channel": "Direct", "percentage": 24.1 },
    { "channel": "Referral", "percentage": 11.4 },
    { "channel": "Social", "percentage": 7.6 },
    { "channel": "Paid Search", "percentage": 4.6 }
  ],
  "countries": [
    { "country": "US", "percentage": 46.2 },
    { "country": "GB", "percentage": 14.8 },
    { "country": "DE", "percentage": 10.5 },
    { "country": "CA", "percentage": 8.9 },
    { "country": "IN", "percentage": 9.1 },
    { "country": "Other", "percentage": 10.5 }
  ]
}
```

---

### 📊 3. Reports (`/api/v1/reports`)

All report records are isolated per authenticated user. Accessing another user's report ID returns `404 Not Found`.

| Method | Endpoint | Auth | Status | Description |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/reports` | Bearer | `201` | Track a domain (`label` optional, max 100 chars); backfills 30/60/90d demo history if `< 2` snapshots exist |
| `GET` | `/api/v1/reports` | Bearer | `200` | List tracked domains with latest metrics and deltas vs. previous snapshot |
| `POST` | `/api/v1/reports/{id}/refresh` | Bearer | `200` | Force a fresh snapshot (bypassing 24h cache) and return updated deltas |
| `GET` | `/api/v1/reports/{id}/history` | Bearer | `200` | Chronological snapshot history (`days` query param, default `90`, valid `7–365`) |
| `POST` | `/api/v1/reports/compare` | Bearer | `200` | Side-by-side comparison of `2–3` unique domains (`sharedKeywords` & top-20 `keywordGaps`) |
| `DELETE` | `/api/v1/reports/{id}` | Bearer | `204` | Untrack a report (preserves shared `Domain` and `DomainSnapshot` records) |

#### Create Report (`POST /api/v1/reports`)

```bash
curl -X POST http://localhost:8080/api/v1/reports \
  -H "Authorization: Bearer <token>" \
  -H "Content-Type: application/json" \
  -d '{"domain":"stripe.com","label":"Primary Site"}'
```

Response (`201 Created`):

```json
{
  "id": 1,
  "domain": "stripe.com",
  "label": "Primary Site",
  "createdAt": "2026-11-30T14:25:00Z",
  "domainTrust": 7.4,
  "globalRank": 489210,
  "estOrganicTraffic": 142800,
  "totalKeywords": 38,
  "seoScore": 88,
  "performanceScore": 81,
  "capturedAt": "2026-11-30T14:20:00Z",
  "domainTrustDelta": 0.1,
  "estOrganicTrafficDelta": 8520,
  "trafficChangePct": 6.34,
  "totalKeywordsDelta": 3,
  "seoScoreDelta": 1
}
```

#### Report History (`GET /api/v1/reports/{id}/history?days=90`)

```bash
curl "http://localhost:8080/api/v1/reports/1/history?days=90" \
  -H "Authorization: Bearer <token>"
```

Response (`200 OK`):

```json
{
  "reportId": 1,
  "domain": "stripe.com",
  "label": "Primary Site",
  "history": [
    {
      "capturedAt": "2026-09-01T14:25:00Z",
      "domainTrust": 7.1,
      "globalRank": 533239,
      "estOrganicTraffic": 119952,
      "totalKeywords": 32,
      "seoScore": 86,
      "performanceScore": 80
    }
  ]
}
```

#### Compare Domains (`POST /api/v1/reports/compare`)

```bash
curl -X POST http://localhost:8080/api/v1/reports/compare \
  -H "Authorization: Bearer <token>" \
  -H "Content-Type: application/json" \
  -d '{"domains":["stripe.com","paypal.com"]}'
```

Response (`200 OK`):

```json
{
  "domains": [
    {
      "domain": "stripe.com",
      "domainTrust": 7.4,
      "globalRank": 489210,
      "estOrganicTraffic": 142800,
      "totalKeywords": 38,
      "seoScore": 88,
      "performanceScore": 81,
      "capturedAt": "2026-11-30T14:20:00Z",
      "cached": true
    },
    {
      "domain": "paypal.com",
      "domainTrust": 8.1,
      "globalRank": 362100,
      "estOrganicTraffic": 215400,
      "totalKeywords": 42,
      "seoScore": 91,
      "performanceScore": 77,
      "capturedAt": "2026-11-30T14:26:00Z",
      "cached": false
    }
  ],
  "sharedKeywords": [
    {
      "keyword": "payment processing api",
      "positionsByDomain": {
        "stripe.com": 3,
        "paypal.com": 5
      },
      "searchVolumesByDomain": {
        "stripe.com": 14200,
        "paypal.com": 15800
      }
    }
  ],
  "keywordGaps": [
    {
      "keyword": "paypal checkout",
      "competitorDomain": "paypal.com",
      "competitorPosition": 1,
      "searchVolume": 41200,
      "estTraffic": 12360
    }
  ]
}
```

### ⚠️ Error Payload Format

All errors are handled centrally by [GlobalExceptionHandler.java](file:///D:/Builds/Vebrank/src/main/java/com/vebrank/exception/GlobalExceptionHandler.java):

```json
{
  "timestamp": "2026-11-30T19:55:10.123",
  "status": 400,
  "error": "Bad Request",
  "message": "Invalid domain label",
  "validationErrors": null
}
```

| Status | Trigger |
| :--- | :--- |
| `400` | Invalid domain, invalid `minPos`/`maxPos`, invalid `days`, unsupported `sort`, malformed JSON, or `@Valid` failure (`validationErrors` populated) |
| `401` | Missing, expired, or invalid JWT token, or bad login credentials |
| `403` | Authenticated user lacks permission (`AccessDeniedException`) |
| `404` | Unanalyzed domain or non-existent/unowned report ID |
| `409` | Duplicate email on registration or duplicate tracked domain for the same user |
| `500` | Unexpected internal error (stack traces logged server-side only) |

---

## 🧪 Running Tests

Tests run 100% offline using an in-memory H2 database configured in [src/test/resources/application.properties](src/test/resources/application.properties) (no local MySQL or environment variables required):

```bash
# macOS / Linux
./gradlew test

# Windows
.\gradlew.bat test
```

Test suites include:
- `AuthIntegrationTest` — registration, password/email validation, login normalization, JWT error handling, and `403` access-denied responses
- `RankingIntegrationTest` — domain analysis, 24-hour snapshot caching & expiry refresh, keyword filtering/sorting/pagination, and traffic sources
- `ReportIntegrationTest` — report creation & history backfill, user isolation (`404`), `409` duplicates, refresh deltas, history day bounds, multi-domain comparison, and delete behavior
- `DomainNormalizerTest` & `MockDomainMetricsProviderTest` — unit tests for host/port/TLD validation and deterministic provider output

---

<div align="center">

### ⭐ Support the Project
If you found **Vebrank** helpful or learned something from the codebase, consider giving the repository a **Star**!

Built with ☕ & **Spring Boot**

</div>
