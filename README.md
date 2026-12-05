<div align="center">

# 📊 Vebrank

Domain SEO and performance tracking REST API with a built-in web dashboard.

![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot 4.2](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![MySQL 8.4](https://img.shields.io/badge/MySQL-8.4-4479A1?style=for-the-badge&logo=mysql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![OpenAPI 3](https://img.shields.io/badge/OpenAPI-3.0-6BA539?style=for-the-badge&logo=openapiinitiative&logoColor=white)

</div>

---

## ✨ Features

- **Authentication:** User registration and login with stateless JWT bearer tokens.
- **Domain Analysis:** Normalized domain lookup with 24-hour snapshot caching, paginated keyword rankings, and traffic source breakdowns.
- **Live & Fallback Metrics:** Configurable `mock` and `hybrid` provider modes supporting Open PageRank and Google PageSpeed Insights with deterministic fallback.
- **Domain Comparison:** Side-by-side comparison for 2–3 domains across overview metrics, shared keywords, and keyword gap opportunities.
- **Web Dashboard & Swagger UI:** Built-in Light/Dark web UI at `/` and interactive OpenAPI documentation at `/swagger-ui.html`.

---

## 🛠️ Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Backend** | Java 21, Spring Boot 4.2, Spring Security (JWT), Spring Data JPA |
| **Database** | MySQL 8.4 (H2 for tests) |
| **Frontend** | HTML, CSS, JavaScript, Chart.js |
| **API Docs** | Springdoc OpenAPI 3 / Swagger UI |
| **Deployment** | Docker, Docker Compose |

---

## 🚀 Quick Start

### 1. Configure Environment

Copy the example environment file and set your database credentials and JWT secret:

```bash
cp .env.example .env
```

### 2. Run with Docker Compose

Start MySQL and the application container:

```bash
docker compose up --build
```

Or run locally with Gradle against a running MySQL instance:

```bash
# macOS / Linux
./gradlew bootRun
```

```powershell
# Windows (PowerShell)
.\gradlew.bat bootRun
```

### 3. Open the App

- **Web Dashboard:** `http://localhost:8080/`
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`

---

## ⚙️ Environment Variables

See [`.env.example`](.env.example) for the full template, including Docker Compose MySQL container variables (`MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `JWT_EXPIRATION`, `SPRINGDOC_ENABLED`).

| Variable | Description | Default |
| :--- | :--- | :--- |
| `DB_URL` | MySQL JDBC connection URL (configured via `DB_NAME` locally or `SPRING_DATASOURCE_URL` in Docker) | `jdbc:mysql://localhost:3306/${DB_NAME}` |
| `DB_USERNAME` | MySQL username | `root` |
| `DB_PASSWORD` | MySQL password | — |
| `JWT_SECRET` | Base64-encoded 256-bit+ HMAC signing secret | — |
| `VEBRANK_PROVIDER_MODE` | Domain metrics provider mode (`mock` or `hybrid`) | `mock` |
| `OPENPAGERANK_API_KEY` | Optional Open PageRank API key for `hybrid` mode (`OPEN_PAGERANK_API_KEY` in `.env.example`) | `""` |
| `PAGESPEED_API_KEY` | Optional Google PageSpeed Insights API key for `hybrid` mode | `""` |
| `SHOW_SQL` | Log formatted Hibernate SQL statements (`true` or `false`) | `false` |

---

## 📡 API Overview

| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Public | Register a user account and receive a JWT |
| `POST` | `/api/v1/auth/login` | Public | Authenticate credentials and receive a JWT |
| `POST` | `/api/v1/ranking/analyze` | Bearer | Analyze a domain (uses 24-hour snapshot cache) |
| `GET` | `/api/v1/ranking/{domain}/keywords` | Bearer | Paginated keyword rankings (`minPos`, `maxPos`, `page`, `size`, `sort`) |
| `GET` | `/api/v1/ranking/{domain}/sources` | Bearer | Traffic channel and country share breakdown |
| `POST` | `/api/v1/reports` | Bearer | Add a domain to the user's watchlist |
| `GET` | `/api/v1/reports` | Bearer | List tracked domains with latest metric deltas |
| `DELETE` | `/api/v1/reports/{id}` | Bearer | Remove a tracked domain from the watchlist |
| `POST` | `/api/v1/reports/{id}/refresh` | Bearer | Force-refresh metrics for a tracked domain |
| `GET` | `/api/v1/reports/{id}/history` | Bearer | Fetch historical snapshots (`days` 7–365, default `90`) |
| `POST` | `/api/v1/reports/compare` | Bearer | Compare 2–3 domains and identify keyword gaps |

---

## 🧪 Running Tests

```bash
./gradlew test
```

```powershell
.\gradlew.bat test
```

---

<div align="center">

✨ Built by **[Om](https://github.com/atomic-om)**

</div>
