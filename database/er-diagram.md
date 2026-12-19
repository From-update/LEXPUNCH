# LexPunch Database Schema & Entity-Relationship Diagram

**Product:** LexPunch (Smart Attendance. Verified Presence.)  
**Company:** LexionTech Solution  
**Database Engine:** PostgreSQL 16+  
**Migration Tool:** Flyway (`backend/src/main/resources/db/migration/`)  
**Time Storage Standard:** All `TIMESTAMPTZ` columns store UTC; API responses and dashboards localize using `companies.timezone` (or branch override).

## Entity-Relationship Diagram

```mermaid
erDiagram
    companies ||--o{ branches : owns
    companies ||--o{ departments : owns
    companies ||--o{ users : contains
    companies ||--o{ employees : employs
    companies ||--o{ shifts : configures
    companies ||--o{ geofences : defines
    companies ||--o{ leave_types : defines
    companies ||--o{ holidays : schedules
    companies ||--o{ subscriptions : subscribes
    companies ||--o{ audit_logs : logs

    branches ||--o{ departments : houses
    branches ||--o{ employees : assigns
    branches ||--o{ geofences : bounds
    branches ||--o{ shifts : scopes
    branches ||--o{ holidays : observes

    departments ||--o{ employees : contains
    employees ||--o| users : authenticates_as
    departments }o--o| employees : managed_by

    users ||--o{ user_roles : has
    roles ||--o{ user_roles : assigned_to
    roles ||--o{ role_permissions : grants
    permissions ||--o{ role_permissions : included_in
    users ||--o{ refresh_tokens : issues
    users ||--o{ notifications : receives

    employees ||--o{ face_consents : records
    face_consents ||--o{ face_templates : authorizes
    employees ||--o{ face_templates : stores_encrypted
    employees ||--o{ devices : registers
    employees ||--o{ employee_shifts : assigned
    shifts ||--o{ employee_shifts : schedule_for

    employees ||--o{ attendance : summarizes
    shifts ||--o{ attendance : governs
    attendance ||--o{ attendance_punches : aggregates
    devices ||--o{ attendance_punches : originates
    geofences ||--o{ attendance_punches : validates
    attendance ||--o{ attendance_exceptions : flags
    attendance_punches ||--o{ attendance_exceptions : triggers
    attendance ||--o{ attendance_corrections : tracks_changes

    employees ||--o{ leave_requests : submits
    leave_types ||--o{ leave_requests : categorizes

    subscription_plans ||--o{ subscriptions : defines
    subscriptions ||--o{ payments : billed_by
```

## Core Design Guarantees

1. **Strict Multi-Tenant Isolation**: Every company-owned table carries `company_id UUID NOT NULL REFERENCES companies(id)`. Queries and service guards enforce tenant membership from the verified JWT context.
2. **UUID Primary Keys & Soft Deletes**: All primary keys use `UUID` (`gen_random_uuid()`). Organizational entities (`companies`, `branches`, `departments`, `employees`, `users`, `shifts`, `geofences`) support soft deletion via `deleted_at`.
3. **Immutable Punch Events**: `attendance_punches` is append-only with a unique `(company_id, idempotency_key)` constraint to prevent duplicate punching or offline resync duplication.
4. **Encrypted Biometric Templates**: `face_templates` stores AES-256-GCM ciphertext (`encrypted_template` + `template_iv`) linked to an explicit `face_consents` record (`consent_given = TRUE`). Raw camera frames are never stored in the database.
5. **Auditability**: Every attendance correction (`attendance_corrections`), exception approval, role change, template revocation, and subscription mutation writes an immutable entry to `audit_logs`.
