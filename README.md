# LexPunch — Smart Attendance. Verified Presence.

**By LexionTech Solution**

LexPunch is a multi-tenant SaaS Face Recognition Attendance, Payroll, and Workforce Management platform. Employees mark attendance from Android or iOS smartphones using front-camera facial verification, active multi-frame liveness checks, and GPS geofence validation, while companies and platform administrators manage operations through a centralized React web dashboard and Spring Boot REST API.

---

## Key Capabilities

- **Multi-Tenant SaaS Isolation:** Strict backend tenant scoping via JWT claims (`companyId`), [TenantGuard.java](./backend/src/main/java/com/lexiontech/lexpunch/security/TenantGuard.java), and 5 role tiers (`SUPER_ADMIN`, `COMPANY_ADMIN`, `HR_MANAGER`, `DEPARTMENT_MANAGER`, `EMPLOYEE`).
- **Super Admin Page Access Control:** Enable or restrict individual admin modules per company (`overview`, `branches`, `departments`, `employees`, `attendance`, `shifts`, `leaves`, `payroll`, `geofences`, `reports`, `subscriptions`, `notifications`, `settings`, `audit_logs`), enforced both in the Admin Dashboard and on backend endpoints via [PageAccessInterceptor.java](./backend/src/main/java/com/lexiontech/lexpunch/security/PageAccessInterceptor.java) (`HTTP 403 PAGE_ACCESS_DISABLED`).
- **Face Verification & Foreground Focus:** Dedicated Python FastAPI biometric microservice (`face-service/`) with OpenCV Zoo YuNet detection + SFace 128-D embeddings, multi-frame active liveness checks, foreground face ranking (`bbox_x`, `bbox_y`, `bbox_w`, `bbox_h`), live bounding reticles, and a pluggable `FaceVerificationProvider` interface (supporting future swap to AWS Rekognition).
- **Admin Live Face Scanner & Efficient Media Archival:** Company admins can enroll employee faces via live webcam scan (`LiveFaceScanner`) or photo upload, tune per-company face detection and match accuracy thresholds, reset forgotten employee passwords, and archive deduplicated WebP keyframes (`320px`, quality `58`) locally under `media/<Company>_<id8>/<Employee>_<empId>/`.
- **Attendance, Shifts & Geofencing:** Immutable punch event ledger (`CHECK_IN`, `CHECK_OUT`, `BREAK_START`, `BREAK_END`), overnight and branch-specific shifts, grace/late/early/overtime calculation, configurable GPS geofence zones, outside-radius exception workflows, and audited manual corrections.
- **Payroll Module (CTC, PF & ESI):** Employee Annual CTC (₹) and PF/ESI eligibility flags, company-wide statutory rates (default EPF `12%` EE / `12%` ER on Basic, ESIC `0.75%` EE / `3.25%` ER up to ₹21,000 gross ceiling, configurable Basic % of gross), optional attendance & paid-leave proration, `DRAFT -> PROCESSED -> PAID` status flow, and Excel (`.xlsx`) salary register export.
- **Leave Management & SaaS Billing:** Configurable paid/unpaid leave types, supporting document uploads, manager approvals, attendance/payroll reports (Excel via Apache POI & PDF via OpenPDF), and Razorpay-ready subscription plans (`STARTER`, `BUSINESS`, `ENTERPRISE`) with HMAC webhook verification.
- **Offline Mobile Sync:** Encrypted and MAC-authenticated local punch queue ([offlineQueue.ts](./mobile-app/src/services/offlineQueue.ts)) that stores punches offline with original timestamps and syncs as `PENDING` / `UNDER_REVIEW` once connectivity returns.

---

## Technology Stack & Monorepo Structure

| Module | Stack | Purpose |
| :--- | :--- | :--- |
| **[`backend/`](./backend)** | Java 21, Spring Boot 3.4.1, Spring Security, JPA/Hibernate, Flyway, PostgreSQL, Redis, Apache POI 5.3, OpenPDF 2.0 | Multi-tenant REST API (`/api/v1`), JWT & RBAC security, attendance/payroll engine, AES-256-GCM biometric crypto, Excel/PDF exports |
| **[`face-service/`](./face-service)** | Python 3.12, FastAPI, OpenCV ONNX (YuNet + SFace), Pydantic | Internal biometric quality, foreground face bbox detection, active liveness, template extraction & cosine matching |
| **[`admin-dashboard/`](./admin-dashboard)** | React 18, TypeScript, Vite 6, Tailwind CSS, Recharts, Vitest | Multi-tenant SaaS admin web UI (dark/light mode, webcam face enrollment, payroll & page access controls) |
| **[`mobile-app/`](./mobile-app)** | React Native 0.88, TypeScript, Expo SDK 58 (`expo-camera`, `expo-location`, `expo-secure-store`, `expo-notifications`) | Employee Android/iOS app (16 screens, foreground portrait focus, face enrollment, GPS punching, offline sync) |
| **[`database/`](./database)** | PostgreSQL 16 SQL, Mermaid ER diagram | Full normalized schema ([`schema.sql`](./database/schema.sql)) and [`er-diagram.md`](./database/er-diagram.md) matching Flyway `V1`–`V5` |
| **[`infrastructure/`](./infrastructure)** | Docker Compose, Nginx 1.27, AWS EC2/RDS/S3/CloudWatch scripts | Reverse proxy, TLS production config, automated DB S3 backups, EC2 bootstrap |
| **[`.github/workflows/`](./.github/workflows)** | GitHub Actions (`ci.yml`, `deploy.yml`) | Automated test/build pipelines and EC2/Vercel deployment |
| **[`docs/`](./docs)** | Markdown documentation | Architecture, API specs, installation, production deployment, compliance, SDK credentials |

---

## Quick Start (Local Docker Development)

### Prerequisites
- **Docker Desktop** (for `postgres`, `redis`, `face-service`, `backend`, `admin-dashboard`, and `nginx`)
- **Node.js 22+** & **Expo Go (SDK 58)** app on Android/iOS (if running `mobile-app`)
- **Java 21/22** and **Python 3.12** (only if running tests or services directly outside Docker)

### 1. Configure Environment
Copy the template and customize secrets (never commit `.env` or real credentials):
```bash
cp .env.example .env
```
Key settings in [`.env.example`](./.env.example):
- `BOOTSTRAP_SUPER_ADMIN_EMAIL` / `BOOTSTRAP_SUPER_ADMIN_PASSWORD`: Optional initial `SUPER_ADMIN` login created on first startup.
- `JWT_SECRET`, `BIOMETRIC_ENCRYPTION_KEY`, `FACE_SERVICE_TOKEN`: Signing & AES-256-GCM encryption secrets.
- `STORAGE_PROVIDER=local` (or `s3` with `AWS_S3_BUCKET` / AWS IAM credentials in production).

### 2. Launch Full Stack
On **Windows**, run the included one-click launcher:
```bat
start.bat            :: Auto-starts Docker Desktop if needed, creates .env, rebuilds & launches all 6 containers
start.bat rebuild    :: Clean --no-cache image rebuild of all Docker services
start.bat mobile     :: Launches Expo Go Metro bundler on LAN port 8082 with clean cache
start.bat status     :: Shows container status and health checks
start.bat logs       :: Streams live container logs
stop.bat             :: Stops all containers cleanly (preserves DB/storage volumes)
start.bat reset      :: Stops containers AND deletes volumes (full clean slate)
```

On **Linux / macOS**:
```bash
docker compose up -d --build
```

### 3. Local Service Endpoints

| Service | Host URL | Notes |
| :--- | :--- | :--- |
| **Admin Dashboard** | `http://localhost:5173/lexpunch` (or `http://localhost/lexpunch` via Nginx) | React SPA (`/lexpunch/*`) + Nginx reverse proxy for `/api/` |
| **Backend REST API** | `http://localhost:8081/api/v1` | Spring Boot 3.4 API |
| **Swagger / OpenAPI Docs** | `http://localhost:8081/swagger-ui.html` | Interactive API documentation |
| **Face Verification Service** | `http://localhost:8000/health` | FastAPI + OpenCV Zoo models |
| **PostgreSQL** | `localhost:5434` | Database `lexpunch` (Docker internal `5432`) |
| **Redis** | `localhost:6379` | Rate limiting & ephemeral cache |
| **Expo Go Mobile Metro** | `exp://<YOUR_LAN_IP>:8082` | Run `start.bat mobile` or `npm start` inside `mobile-app/` |

---

## Running the Employee Mobile App (Expo Go)

1. Start Docker containers first (`start.bat`).
2. Launch Metro on port `8082` (avoids colliding with Backend port `8081`):
   ```bat
   start.bat mobile
   ```
   *(Equivalent to `npx expo start --go --host lan --port 8082 --clear` inside [`mobile-app/`](./mobile-app).)*
3. Connect your phone and PC to the **same Wi-Fi / hotspot** (note: campus/public Wi-Fi networks with client isolation may block phone-to-PC traffic on ports `8081`/`8082`).
4. Scan the terminal QR code in **Expo Go** (Android) or **Camera** (iOS).
   - [`resolveApiBaseUrl()`](./mobile-app/src/services/api.ts) automatically derives `http://<LAN_IP>:8081/api/v1` from Metro's `hostUri` when `EXPO_PUBLIC_API_BASE_URL` is not overridden.
   - Sign in with an **active employee** account created in the Admin Dashboard (`/employees`).

> **Note:** Remote FCM/APNs push token registration is automatically skipped when running inside Expo Go (`ExecutionEnvironment.StoreClient`); create an EAS development build ([`eas.json`](./mobile-app/eas.json)) with Firebase credentials to test remote push notifications on device.

---

## Database Migrations & Data Storage

Flyway manages schema migrations automatically at backend startup ([`backend/src/main/resources/db/migration/`](./backend/src/main/resources/db/migration)):
- `V1__init_schema.sql` — Multi-tenant core schema (`companies`, `branches`, `departments`, `users`, `employees`, `roles`, `permissions`, `face_templates`, `face_consents`, `attendance`, `attendance_punches`, `shifts`, `geofences`, `leave_requests`, `subscriptions`, `payments`, `audit_logs`, etc.)
- `V2__seed_roles_permissions_plans.sql` — Default roles, permissions, and Starter/Business/Enterprise plans
- `V3__face_detection_threshold.sql` — Per-company face detection accuracy setting
- `V4__media_paths.sql` — Employee archived WebP media tracking (`photo_media_path`)
- `V5__payroll_and_page_access.sql` — Company `enabled_pages` JSONB, PF/ESI rates, employee `annual_ctc_inr`/PF/ESI flags, and `payroll_records`

**Persistent Data Volumes & Paths ([`docker-compose.yml`](./docker-compose.yml)):**
- **`lexpunch_pgdata`:** PostgreSQL database files (`/var/lib/postgresql/data`)
- **`lexpunch_redisdata`:** Redis persistence (`/data`)
- **`lexpunch_backend_storage`:** Uploaded leave/supporting documents (`/app/storage`, or private S3 when `STORAGE_PROVIDER=s3`)
- **`./media`:** Host-mounted archived WebP employee facial keyframes (`media/<CompanyName>_<id8>/<EmployeeName>_<empId>/`)

---

## Security & Privacy Summary

- **Passwords & Tokens:** BCrypt cost `12`, 5-attempt account lockout (`900s`), 15-minute signed JWT access tokens, and SHA-256 hashed revocable refresh tokens stored in `expo-secure-store` on mobile.
- **Biometrics:** Facial embeddings in `face_templates` are encrypted at rest with **AES-256-GCM** (`12`-byte random IV, `128`-bit tag); raw capture endpoints are gated behind authenticated tenant APIs and purged immediately upon consent withdrawal or employee deletion.
- **Rate Limiting & Audit Trail:** Redis-backed IP rate limiting (`180` req/min default), strict server-side `companyId` tenant scoping, and immutable `audit_logs` records.
- **Production Hardening:** Enable TLS using [`nginx-api-tls.conf`](./infrastructure/nginx/nginx-api-tls.conf), close internal Postgres/Redis/Face Service ports via [`docker-compose.prod.yml`](./infrastructure/docker-compose.prod.yml) and AWS Security Groups, switch storage to encrypted AWS S3, and rotate all dev secrets.

---

## Verification & Test Commands

```powershell
# 1. Face Verification Service (Python pytest)
cd face-service
.\.venv\Scripts\python.exe -m pytest -v

# 2. Backend Unit & EmbeddedPostgreSQL Integration Tests (Java 21+)
cd backend
.\mvnw.cmd clean test   # Linux/macOS: ./mvnw clean test

# 3. Admin Web Dashboard (TypeScript, Vitest, Vite Build)
cd admin-dashboard
npx tsc --noEmit
npm test
npm run build

# 4. Employee Mobile App (TypeScript & Jest)
cd mobile-app
npm run typecheck
npm test
```

---

## Documentation

- [System Architecture](./docs/architecture.md)
- [REST API Reference](./docs/api-reference.md)
- [Database ER Diagram](./database/er-diagram.md)
- [Installation Guide](./docs/installation.md)
- [Production Deployment Guide (AWS EC2 / RDS / S3 / Vercel)](./docs/production-deployment.md)
- [Biometric Privacy & Indian Compliance Notes](./docs/privacy-biometric-compliance.md)
- [Third-Party SDK & Credential Checklist](./docs/sdk-and-credentials.md)
