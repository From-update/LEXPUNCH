# LexPunch Architecture Guide

**Product:** LexPunch  
**Company:** LexionTech Solution  
**Tagline:** Smart Attendance. Verified Presence.

## 1. High-Level Multi-Tenant SaaS Architecture

```mermaid
flowchart LR
    Mobile["Mobile App (React Native / Expo Dev Client)"] -->|HTTPS + JWT| Nginx["Nginx Reverse Proxy"]
    Admin["Admin Dashboard (React / Vite / Vercel)"] -->|HTTPS + JWT| Nginx
    Nginx -->|/api/v1/*| Backend["Spring Boot 3.4 Backend (Java 21)"]
    Backend -->|Internal X-Service-Token| Face["FastAPI Face Service (OpenCV YuNet/SFace + ONNX)"]
    Backend -->|JDBC + Flyway| Postgres[("PostgreSQL 16 (RDS)")]
    Backend -->|Rate Limit / Cache| Redis[("Redis 7")]
    Backend -->|Private Leave Docs & Backups| S3[("AWS S3 Private Bucket")]
    Backend -->|Push Alerts| FCM["Firebase Cloud Messaging"]
    Backend -->|INR Billing & Webhooks| Razorpay["Razorpay API"]
```

## 2. Strict Tenant Isolation Model

1. Every JWT issued at `/api/v1/auth/login` embeds `sub` (user UUID), `companyId` (tenant UUID), `employeeId`, `platformAdmin`, `roles`, and `permissions`.
2. `JwtAuthenticationFilter` populates `TenantContext` (`ThreadLocal`) per request and guarantees cleanup in a `finally` block.
3. `TenantGuard` enforces `companyId` on every service operation; repositories require `companyId` in all tenant-owned queries (`employees`, `branches`, `departments`, `shifts`, `geofences`, `attendance`, `attendance_punches`, `leave_requests`, `face_templates`, `subscriptions`, `payments`, `audit_logs`).
4. `SUPER_ADMIN` accounts (`is_platform_admin = TRUE`, `company_id = NULL`) manage cross-tenant onboarding, suspension, and system configuration via `@PreAuthorize("hasRole('SUPER_ADMIN')")`.

## 3. Monorepo Structure

```
lexpunch/
  mobile-app/       # React Native + TypeScript (16 screens + encrypted offline queue)
  admin-dashboard/  # React + TypeScript + Vite + Tailwind + Recharts (14 modules)
  backend/          # Java + Spring Boot + Spring Security + Flyway + JPA
  face-service/     # Python + FastAPI + OpenCV YuNet/SFace + ONNX + AWS Rekognition adapter
  database/         # Reference PostgreSQL schema + Mermaid ER diagram
  infrastructure/   # Docker Compose, Nginx TLS, AWS CloudWatch, S3 backup scripts
  docs/             # Architecture, API reference, install, deployment, privacy, SDK docs
```
