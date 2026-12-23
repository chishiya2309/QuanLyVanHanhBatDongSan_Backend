# RentOps Backend — Rental Property Operations Management API

[![Java](https://img.shields.io/badge/Java-22-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/22/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.1-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16+-4169E1?logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Ready-2496ED?logo=docker&logoColor=white)](./Dockerfile)

RESTful backend service for **RentOps** — a web-based operational management platform for boarding houses, rental rooms, serviced apartments, and mini-apartments in Vietnam.

- **Staging API:** `https://api.rentops.cloud`
- **Web Application:** `https://rentops.cloud`
- **Frontend Repository:** `quan_ly_van_hanh_bat_dong_san_frontend`

---

## Table of Contents

- [Overview](#overview)
- [Core Modules](#core-modules)
- [Tech Stack](#tech-stack)
- [Repository Structure](#repository-structure)
- [Prerequisites](#prerequisites)
- [Quick Start](#quick-start)
- [Configuration](#configuration)
- [API Documentation & Standards](#api-documentation--standards)
- [Testing & Code Quality](#testing--code-quality)
- [CI/CD & Cloud Deployment](#cicd--cloud-deployment)
- [Documentation Index](#documentation-index)
- [Team](#team)

---

## Overview

RentOps digitizes the end-to-end daily operations of small- and medium-scale rental properties, replacing manual spreadsheets and paper ledgers with a centralized, multi-tenant system isolated per `Host`.

The platform serves **three user roles** with Role-Based Access Control (RBAC):

| Role | Responsibility |
| :--- | :--- |
| **Admin** | Manages `Host` accounts, approval/locking states, and platform-level operational settings. |
| **Host** | Manages properties, rooms, assets, tenants, contracts, meter readings, invoices, payments, cash ledger, notifications, document templates, and reports. |
| **Customer** | Views assigned room & contract details, provisional service charges, issued invoices with **VietQR** payment details, and uploads transfer receipts. |

---

## Core Modules

The backend implements **14 committed functional modules** (`FC-01` → `FC-13` and `FC-15`):

1. **Authentication & User Management (`FC-01`)** — Email/password login, Google OAuth2, RSA JWT (`HttpOnly` cookie), password recovery via Brevo, RBAC, and `host_id` data isolation.
2. **Operations Dashboard (`FC-02`)** — Real-time room occupancy, outstanding debt, cashflow, and profit summary with date/area/building filters.
3. **Property & Asset Management (`FC-03`)** — Hierarchical `Area → Building → Floor → Room` management, automated room status transitions, and room asset assignment history.
4. **Service Catalog (`FC-04`)** — Service definitions, pricing policies, inheritance (`ServiceDefinition → Building → Room`), and price history.
5. **Customer & Vehicle Profiles (`FC-05`)** — Tenant records, ID/contact metadata, vehicle registration, and stay history.
6. **Contract Lifecycle (`FC-06`)** — Deposit agreements, lease conversion, extensions, room transfers, check-in/check-out handovers, and termination settlements.
7. **Meter Readings & Provisional Charges (`FC-07`)** — Batch/single electricity & water readings, anomaly validation, and real-time provisional charge preview with `ETag`.
8. **Payment & VietQR (`FC-08`)** — Funding sources, room payment policies, automatic transfer reference & **VietQR** generation (`ZXing`), receipt upload, and manual payment confirmation. *(Bank balance webhook / auto-reconciliation is out of scope.)*
9. **Billing & Invoices (`FC-09`)** — Single, batch, and scheduled draft invoice generation with automatic consolidation of rent, services, adjustments, and discounts.
10. **Cash Ledger / Finance (`FC-10`)** — Simplified Income & Expense tracking, internal fund transfers, profit-impact classification, and atomic synchronization with invoice payments.
11. **Notifications (`FC-11`)** — In-app and email notifications (Brevo) for invoices, payment reminders, and expiring contracts.
12. **Property Reports (`FC-12`)** — Vacant rooms, upcoming vacancies, and occupancy rate analytics with `XLSX`/`PDF` export.
13. **Financial Reports (`FC-13`)** — Revenue, expense breakdown, cashflow, and P&L reporting with `XLSX`/`PDF` export.
14. **Document Templates & System Configuration (`FC-15`)** — `DOCX`/`PDF` template management (contracts, handovers, receipts) and host billing/notification settings.

> **Out of Scope:** SaaS subscription billing (`FC-14`), live bank balance webhooks, e-invoice tax authority integration, and IoT hardware integration.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language & Framework** | Java 22, Spring Boot 4.1.1 (Web, Data JPA, Security, Validation, Actuator) |
| **Database & Migration** | PostgreSQL 16+, Flyway (`src/main/resources/db/migration`) |
| **Authentication** | Spring Security, Asymmetric RSA JWT, Google OAuth2 |
| **API Documentation** | Springdoc OpenAPI 3 / Swagger UI |
| **Documents & QR** | Apache POI, Apache PDFBox, XDocReport, ZXing (VietQR) |
| **External Integrations** | AWS S3 (media & payment proofs), Brevo (transactional email), Gemini Vision (optional OCR) |
| **Testing** | JUnit 5, Spring Boot Test, Embedded PostgreSQL / Testcontainers, JaCoCo |
| **CI/CD & Cloud** | Jenkins, Gitleaks, SonarQube, Docker, Trivy, Amazon ECR, AWS ECS Fargate, Amazon RDS |

---

## Repository Structure

```text
quan_ly_van_hanh_bat_dong_san_backend/
├── src/
│   ├── main/
│   │   ├── java/vn/edu/hcmute/.../   # Controllers, services, repositories, JPA entities, DTOs, security
│   │   └── resources/
│   │       ├── application*.yaml     # Base and profile-specific configs (dev, local, prod, test)
│   │       └── db/migration/         # Versioned Flyway SQL migrations (V1__... to V48+__...)
│   └── test/                         # Unit, slice, and integration tests
├── docs/                             # Detailed per-Use-Case technical notes & migration runbooks
├── document/                         # Backend engineering standards (Tiêu chuẩn backend.md)
├── Dockerfile                        # Multi-stage production container build
├── docker-compose.yml                # Local containerized run configuration
├── Jenkinsfile                       # 7-stage DevSecOps CI/CD pipeline
└── pom.xml                           # Maven dependencies, plugins, and JaCoCo coverage rules
```

---

## Prerequisites

- **JDK 22** (or Docker Desktop if running via container)
- **PostgreSQL 16+** (running locally or accessible via JDBC URL)
- **Maven** (optional — Maven Wrapper `./mvnw` / `mvnw.cmd` is included)

---

## Quick Start

### 1. Clone and configure environment variables

Create a local `.env` file in the repository root (already git-ignored; **never commit real credentials**):

```bash
cp .env.example .env   # or create .env manually using the variables in Configuration below
```

### 2. Run locally with Maven Wrapper

```bash
# macOS / Linux
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# Windows (PowerShell)
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

### 3. Or run with Docker Compose

```bash
docker compose up --build
```

The API starts on **`http://localhost:8080`**.

- Health check: `GET http://localhost:8080/actuator/health`
- Swagger UI (`dev` profile): `http://localhost:8080/swagger-ui/index.html`

---

## Configuration

The application loads environment variables from the OS environment or an optional local `.env` file (`spring.config.import`).

| Variable | Required | Default | Description |
| :--- | :---: | :--- | :--- |
| `DB_URL` | Yes | — | PostgreSQL JDBC URL (e.g., `jdbc:postgresql://localhost:5432/rentops`) |
| `DB_USERNAME` | Yes | — | Database username |
| `DB_PASSWORD` | Yes | — | Database password |
| `AUTH_JWT_PRIVATE_KEY_LOCATION` | No | `classpath:keys/crm-private.pem` | RSA private key path for signing JWTs |
| `AUTH_JWT_PUBLIC_KEY_LOCATION` | No | `classpath:keys/crm-public.pem` | RSA public key path for verifying JWTs |
| `AUTH_FRONTEND_ORIGIN` | No | `http://localhost:3000` | Allowed frontend origin for CORS |
| `AUTH_FRONTEND_CALLBACK_URL` | No | `http://localhost:3000/auth/callback` | OAuth2 redirect callback URL |
| `AUTH_COOKIE_SECURE` | No | `true` | Set `false` for local HTTP development |
| `AUTH_GOOGLE_ENABLED` | No | `false` | Enable Google OAuth2 login |
| `BREVO_API_KEY` | Yes (email) | — | Brevo transactional email API key |
| `BREVO_SENDER_EMAIL` | Yes (email) | — | Verified sender email address |
| `PASSWORD_RESET_FRONTEND_URL` | No | — | Frontend base URL for password reset links |
| `PROFILE_S3_ENABLED` | No | `false` | Enable AWS S3 storage for profile avatars |
| `PROFILE_S3_BUCKET` | If S3 on | — | S3 bucket name for profile images |
| `PROFILE_S3_REGION` | If S3 on | — | AWS region for S3 bucket |
| `PAYMENT_PROOFS_S3_ENABLED` | No | `false` | Enable AWS S3 storage for payment receipts |
| `OCR_VISION_ENABLED` | No | `false` | Enable optional Gemini Vision OCR for ID/meter scans |
| `OCR_GEMINI_API_KEY` | If OCR on | — | API key for Gemini Vision OCR |

> **Security Note:** Production secrets (DB credentials, Brevo API key, RSA JWT keys) are managed via **AWS Secrets Manager** and **AWS Systems Manager Parameter Store**, never committed to Git.

---

## API Documentation & Standards

- **Interactive Swagger UI (`dev` profile):** `http://localhost:8080/swagger-ui/index.html`
- **OpenAPI JSON Spec:** `http://localhost:8080/v3/api-docs`
- **Backend Engineering Standard:** [`document/Tiêu chuẩn backend.md`](document/Ti%C3%AAu%20chu%E1%BA%A9n%20backend.md) — defines REST naming conventions, response envelopes, validation rules, exception handling, and transaction boundaries.

---

## Testing & Code Quality

```bash
# Run full test suite (Unit + Integration with Embedded PostgreSQL)
./mvnw test

# Run tests and generate JaCoCo coverage report (target/site/jacoco/index.html)
./mvnw verify
```

Quality gates enforced in CI:
- **Static Analysis (SonarQube):** `0` Blocker/High issues, Maintainability Rating **A**, Duplication **< 3%**.
- **Secret Scanning (Gitleaks):** `0` exposed secrets in commit history.
- **Container Vulnerability Scan (Trivy):** Blocks image promotion on critical OS/library vulnerabilities.

---

## CI/CD & Cloud Deployment

Every merge to `main` triggers the **7-stage Jenkins DevSecOps pipeline** (`Jenkinsfile`):

1. **Gitleaks** secret scan
2. **Maven** build, unit/integration tests, and JaCoCo coverage
3. **SonarQube** static analysis & quality metrics
4. **Docker** image build
5. **Trivy** container vulnerability scan
6. **Amazon ECR** image push
7. **AWS ECS Fargate** rolling deployment (Multi-AZ `1a`/`1b`, 2 tasks behind ALB + Route 53 + ACM, backed by Amazon RDS PostgreSQL Primary/Standby, monitored by CloudWatch, Prometheus & Grafana).

---

## Documentation Index

Detailed Use Case specifications, verification notes, and database recovery runbooks live in [`docs/`](docs/):

### Authentication & Accounts
- [UC02 – Google OAuth2 login, account completion & deployment](docs/UC02.md)
- [UC06 – Password recovery: Brevo config, API contract & testing](docs/UC06.md)
- [UC07 – Host account management: API, Admin RBAC & testing](docs/UC07.md)

### Property, Assets & Customers
- [UC17 – Asset catalog: pagination, search, status & testing](docs/UC17.md)
- [UC18 – Asset placement, room transfers & dual history tracking](docs/UC18.md)
- [UC21 – Customer profile, vehicles, pagination & optimistic locking](docs/UC21.md)
- [UC22 – Customer lookup, active room & stay history](docs/UC22.md)

### Services, Meters & Payment Policies
- [UC19 – Service catalog, Electricity/Water pricing & price history](docs/service-catalog-api.md)
- [UC20 – Billing policy inheritance & auto-apply for new rooms](docs/UC20.md)
- [UC36 – Room-level service overrides & pricing history](docs/UC36.md)
- [UC37 – Periodic meter readings, batch entry & completion progress](docs/UC37.md)
- [UC39 – Provisional service charges: Host/Customer view, historical pricing & ETag](docs/UC39.md)
- [UC42 – Room payment configuration, bulk apply & snapshot](docs/UC42.md)

### Database & Flyway Runbooks
- [Database connection pooling & configuration](docs/database-connections.md)
- [Flyway version collision fix (V11 after UC24 merge)](docs/flyway-version-collision.md)
- [Flyway history recovery (UC21 when V13 exists)](docs/flyway-history-recovery.md)
- [Flyway collision fix (UC36 vs UC29 on V14)](docs/uc36-migration-collision.md)

---

## Team

Developed as part of the Specialized Project (*Tiểu luận chuyên ngành — Công nghệ Thông tin*), **Ho Chi Minh City University of Technology and Education (HCMUTE)**, Semester I, 2026–2027.

- **Lê Quang Hưng** (`23110110`) — Backend, Frontend, SRS/SDD
- **Nguyễn Thái Bảo** (`23110078`) — Backend, Frontend, DevSecOps CI/CD & AWS Infrastructure
- **Advisor:** TS. Mai Anh Thơ
