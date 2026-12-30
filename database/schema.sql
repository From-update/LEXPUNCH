-- =============================================================================
-- LexPunch Multi-Tenant SaaS Database Schema (V1)
-- Product: LexPunch by LexionTech Solution
-- Database: PostgreSQL 16+
-- Timestamps: Stored in UTC (TIMESTAMPTZ)
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. companies
CREATE TABLE companies (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(160) NOT NULL,
    slug VARCHAR(100) NOT NULL UNIQUE,
    legal_name VARCHAR(200),
    industry VARCHAR(100),
    email VARCHAR(160) NOT NULL,
    phone VARCHAR(32),
    website VARCHAR(255),
    address TEXT,
    timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata',
    currency VARCHAR(10) NOT NULL DEFAULT 'INR',
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED', 'TRIAL', 'CANCELLED')),
    geofence_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    allow_geofence_exception BOOLEAN NOT NULL DEFAULT TRUE,
    require_face_liveness BOOLEAN NOT NULL DEFAULT TRUE,
    face_match_threshold NUMERIC(4,3) NOT NULL DEFAULT 0.650,
    face_detection_threshold NUMERIC(4,3) NOT NULL DEFAULT 0.850,
    biometric_retention_days INTEGER NOT NULL DEFAULT 90,
    enabled_pages JSONB NOT NULL DEFAULT '["overview","branches","departments","employees","attendance","shifts","leaves","payroll","geofences","reports","subscriptions","notifications","settings","audit_logs"]'::jsonb,
    pf_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    esi_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    pf_employee_rate NUMERIC(5,2) NOT NULL DEFAULT 12.00,
    pf_employer_rate NUMERIC(5,2) NOT NULL DEFAULT 12.00,
    esi_employee_rate NUMERIC(5,2) NOT NULL DEFAULT 0.75,
    esi_employer_rate NUMERIC(5,2) NOT NULL DEFAULT 3.25,
    basic_salary_pct NUMERIC(5,2) NOT NULL DEFAULT 50.00,
    max_employees_override INTEGER,
    logo_url VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

-- 2. branches
CREATE TABLE branches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    name VARCHAR(140) NOT NULL,
    code VARCHAR(40) NOT NULL,
    address TEXT,
    city VARCHAR(100),
    state VARCHAR(100),
    country VARCHAR(100) NOT NULL DEFAULT 'India',
    postal_code VARCHAR(20),
    timezone VARCHAR(64),
    latitude NUMERIC(10,7),
    longitude NUMERIC(10,7),
    is_headquarters BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_branches_company_code UNIQUE (company_id, code)
);

-- 3. departments
CREATE TABLE departments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    branch_id UUID REFERENCES branches(id),
    name VARCHAR(140) NOT NULL,
    code VARCHAR(40) NOT NULL,
    description TEXT,
    manager_employee_id UUID,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_departments_company_code UNIQUE (company_id, code)
);

-- 4. users
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID REFERENCES companies(id),
    email VARCHAR(160) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(160) NOT NULL,
    phone VARCHAR(32),
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED', 'LOCKED', 'INVITED')),
    failed_login_attempts INTEGER NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    last_login_at TIMESTAMPTZ,
    password_changed_at TIMESTAMPTZ,
    is_platform_admin BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT chk_user_tenant_scope CHECK (is_platform_admin = TRUE OR company_id IS NOT NULL)
);

-- 5. employees
CREATE TABLE employees (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    user_id UUID NOT NULL UNIQUE REFERENCES users(id),
    branch_id UUID REFERENCES branches(id),
    department_id UUID REFERENCES departments(id),
    employee_code VARCHAR(50) NOT NULL,
    first_name VARCHAR(80) NOT NULL,
    last_name VARCHAR(80) NOT NULL,
    work_email VARCHAR(160) NOT NULL,
    phone VARCHAR(32),
    designation VARCHAR(120),
    employment_type VARCHAR(40) NOT NULL DEFAULT 'FULL_TIME',
    joining_date DATE NOT NULL,
    reporting_manager_id UUID REFERENCES employees(id),
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE', 'ON_LEAVE', 'TERMINATED')),
    face_enrollment_status VARCHAR(32) NOT NULL DEFAULT 'NOT_ENROLLED' CHECK (face_enrollment_status IN ('NOT_ENROLLED', 'INVITED', 'ENROLLED', 'REVOKED')),
    face_enrolled_at TIMESTAMPTZ,
    failed_face_attempts INTEGER NOT NULL DEFAULT 0,
    face_locked_until TIMESTAMPTZ,
    manual_attendance_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    photo_media_path VARCHAR(500),
    annual_ctc_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    pf_applicable BOOLEAN NOT NULL DEFAULT TRUE,
    esi_applicable BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_employees_company_code UNIQUE (company_id, employee_code),
    CONSTRAINT uq_employees_company_email UNIQUE (company_id, work_email)
);

ALTER TABLE departments
    ADD CONSTRAINT fk_departments_manager
    FOREIGN KEY (manager_employee_id) REFERENCES employees(id);

-- 6. roles
CREATE TABLE roles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(64) NOT NULL UNIQUE,
    description VARCHAR(255),
    is_system BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 7. permissions
CREATE TABLE permissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(100) NOT NULL UNIQUE,
    module VARCHAR(64) NOT NULL,
    description VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 8. user_roles
CREATE TABLE user_roles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    company_id UUID REFERENCES companies(id),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_roles_user_role UNIQUE (user_id, role_id)
);

-- 9. role_permissions
CREATE TABLE role_permissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    role_id UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    CONSTRAINT uq_role_permissions_pair UNIQUE (role_id, permission_id)
);

-- 12. devices (declared before face_consents so consent can reference device_id)
CREATE TABLE devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    device_identifier VARCHAR(160) NOT NULL,
    platform VARCHAR(32) NOT NULL CHECK (platform IN ('ANDROID', 'IOS', 'WEB')),
    device_model VARCHAR(120),
    os_version VARCHAR(64),
    app_version VARCHAR(32),
    fcm_token VARCHAR(512),
    is_trusted BOOLEAN NOT NULL DEFAULT TRUE,
    is_revoked BOOLEAN NOT NULL DEFAULT FALSE,
    revoked_at TIMESTAMPTZ,
    last_seen_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_devices_company_emp_ident UNIQUE (company_id, employee_id, device_identifier)
);

-- 11. face_consents
CREATE TABLE face_consents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    consent_version VARCHAR(32) NOT NULL,
    notice_text_hash VARCHAR(64) NOT NULL,
    consent_given BOOLEAN NOT NULL,
    consented_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    withdrawn_at TIMESTAMPTZ,
    withdrawal_reason TEXT,
    ip_address VARCHAR(64),
    device_id UUID REFERENCES devices(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 10. face_templates
CREATE TABLE face_templates (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    consent_id UUID NOT NULL REFERENCES face_consents(id),
    provider VARCHAR(64) NOT NULL,
    provider_reference_id VARCHAR(160),
    model_version VARCHAR(80) NOT NULL,
    encrypted_template BYTEA NOT NULL,
    template_iv BYTEA NOT NULL,
    key_version VARCHAR(32) NOT NULL DEFAULT 'v1',
    quality_score NUMERIC(5,4),
    liveness_verified BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUPERSEDED', 'REVOKED', 'DELETED')),
    revoked_at TIMESTAMPTZ,
    revoked_by UUID REFERENCES users(id),
    revocation_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 18. geofences (declared before attendance_punches)
CREATE TABLE geofences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    name VARCHAR(140) NOT NULL,
    latitude NUMERIC(10,7) NOT NULL,
    longitude NUMERIC(10,7) NOT NULL,
    radius_meters INTEGER NOT NULL CHECK (radius_meters > 0),
    max_accuracy_meters INTEGER NOT NULL DEFAULT 100,
    strict_enforcement BOOLEAN NOT NULL DEFAULT TRUE,
    allow_exception_request BOOLEAN NOT NULL DEFAULT TRUE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

-- 13. shifts
CREATE TABLE shifts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    branch_id UUID REFERENCES branches(id),
    name VARCHAR(120) NOT NULL,
    shift_type VARCHAR(32) NOT NULL CHECK (shift_type IN ('GENERAL', 'MORNING', 'EVENING', 'NIGHT', 'CUSTOM')),
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    is_overnight BOOLEAN NOT NULL DEFAULT FALSE,
    grace_period_minutes INTEGER NOT NULL DEFAULT 15,
    half_day_threshold_minutes INTEGER NOT NULL DEFAULT 240,
    full_day_threshold_minutes INTEGER NOT NULL DEFAULT 480,
    break_duration_minutes INTEGER NOT NULL DEFAULT 60,
    overtime_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    overtime_threshold_minutes INTEGER NOT NULL DEFAULT 30,
    weekly_off_days VARCHAR(64) NOT NULL DEFAULT 'SUNDAY',
    effective_from DATE,
    effective_to DATE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

-- 14. employee_shifts
CREATE TABLE employee_shifts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    shift_id UUID NOT NULL REFERENCES shifts(id),
    effective_from DATE NOT NULL,
    effective_to DATE,
    is_primary BOOLEAN NOT NULL DEFAULT TRUE,
    assigned_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 15. attendance
CREATE TABLE attendance (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    branch_id UUID REFERENCES branches(id),
    shift_id UUID REFERENCES shifts(id),
    attendance_date DATE NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('PRESENT', 'LATE', 'HALF_DAY', 'ABSENT', 'ON_LEAVE', 'HOLIDAY', 'WEEKLY_OFF', 'UNDER_REVIEW', 'PENDING_SYNC', 'REJECTED')),
    first_check_in_at TIMESTAMPTZ,
    last_check_out_at TIMESTAMPTZ,
    total_work_minutes INTEGER NOT NULL DEFAULT 0,
    total_break_minutes INTEGER NOT NULL DEFAULT 0,
    late_minutes INTEGER NOT NULL DEFAULT 0,
    early_departure_minutes INTEGER NOT NULL DEFAULT 0,
    overtime_minutes INTEGER NOT NULL DEFAULT 0,
    current_punch_state VARCHAR(32) NOT NULL DEFAULT 'NOT_CHECKED_IN' CHECK (current_punch_state IN ('NOT_CHECKED_IN', 'CHECKED_IN', 'ON_BREAK', 'CHECKED_OUT')),
    is_manual_corrected BOOLEAN NOT NULL DEFAULT FALSE,
    last_corrected_by UUID REFERENCES users(id),
    last_corrected_at TIMESTAMPTZ,
    correction_reason TEXT,
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_attendance_company_emp_date UNIQUE (company_id, employee_id, attendance_date)
);

-- 16. attendance_punches (immutable punch log)
CREATE TABLE attendance_punches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    attendance_id UUID REFERENCES attendance(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    branch_id UUID REFERENCES branches(id),
    device_id UUID REFERENCES devices(id),
    geofence_id UUID REFERENCES geofences(id),
    punch_type VARCHAR(32) NOT NULL CHECK (punch_type IN ('CHECK_IN', 'CHECK_OUT', 'BREAK_START', 'BREAK_END')),
    idempotency_key VARCHAR(120) NOT NULL,
    server_timestamp TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    client_captured_at TIMESTAMPTZ,
    is_offline_sync BOOLEAN NOT NULL DEFAULT FALSE,
    offline_delay_seconds INTEGER,
    verification_method VARCHAR(32) NOT NULL CHECK (verification_method IN ('FACE_AND_GPS', 'MANUAL_EXCEPTION', 'OFFLINE_QUEUED')),
    face_verified BOOLEAN NOT NULL DEFAULT FALSE,
    face_confidence NUMERIC(5,4),
    liveness_passed BOOLEAN NOT NULL DEFAULT FALSE,
    liveness_score NUMERIC(5,4),
    face_provider VARCHAR(64),
    latitude NUMERIC(10,7),
    longitude NUMERIC(10,7),
    gps_accuracy_meters NUMERIC(8,2),
    distance_from_geofence_meters NUMERIC(10,2),
    geofence_passed BOOLEAN NOT NULL DEFAULT FALSE,
    mock_location_detected BOOLEAN NOT NULL DEFAULT FALSE,
    suspicious_flags JSONB,
    approval_status VARCHAR(32) NOT NULL DEFAULT 'APPROVED' CHECK (approval_status IN ('APPROVED', 'UNDER_REVIEW', 'REJECTED', 'SYNCED')),
    rejection_reason TEXT,
    snapshot_media_path VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_punches_company_idempotency UNIQUE (company_id, idempotency_key)
);

-- 17. attendance_exceptions
CREATE TABLE attendance_exceptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    attendance_id UUID REFERENCES attendance(id),
    punch_id UUID REFERENCES attendance_punches(id),
    exception_type VARCHAR(48) NOT NULL CHECK (exception_type IN ('OUTSIDE_GEOFENCE', 'FACE_VERIFICATION_FAILED', 'OFFLINE_DELAYED_SYNC', 'SUSPICIOUS_GPS', 'MANUAL_ATTENDANCE_REQUEST', 'CORRECTION_REQUEST')),
    requested_punch_type VARCHAR(32),
    requested_timestamp TIMESTAMPTZ,
    reason TEXT NOT NULL,
    evidence_metadata JSONB,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    reviewed_by UUID REFERENCES users(id),
    reviewed_at TIMESTAMPTZ,
    reviewer_remarks TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Supporting table: immutable manual correction record
CREATE TABLE attendance_corrections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    attendance_id UUID NOT NULL REFERENCES attendance(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    field_name VARCHAR(80) NOT NULL,
    original_value TEXT,
    updated_value TEXT NOT NULL,
    reason TEXT NOT NULL,
    corrected_by UUID NOT NULL REFERENCES users(id),
    corrected_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 19. leave_types
CREATE TABLE leave_types (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    name VARCHAR(100) NOT NULL,
    code VARCHAR(40) NOT NULL,
    is_paid BOOLEAN NOT NULL DEFAULT TRUE,
    annual_allowance_days INTEGER NOT NULL DEFAULT 12,
    requires_document BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_leave_types_company_code UNIQUE (company_id, code)
);

-- 20. leave_requests
CREATE TABLE leave_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    leave_type_id UUID NOT NULL REFERENCES leave_types(id),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    total_days NUMERIC(5,2) NOT NULL,
    is_half_day BOOLEAN NOT NULL DEFAULT FALSE,
    reason TEXT NOT NULL,
    document_storage_key VARCHAR(500),
    document_original_name VARCHAR(255),
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    reviewed_by UUID REFERENCES users(id),
    reviewed_at TIMESTAMPTZ,
    reviewer_remarks TEXT,
    cancelled_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_leave_dates CHECK (end_date >= start_date)
);

-- 21. holidays
CREATE TABLE holidays (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    branch_id UUID REFERENCES branches(id),
    name VARCHAR(140) NOT NULL,
    holiday_date DATE NOT NULL,
    is_optional BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 22. notifications
CREATE TABLE notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID REFERENCES companies(id),
    user_id UUID NOT NULL REFERENCES users(id),
    title VARCHAR(200) NOT NULL,
    body TEXT NOT NULL,
    category VARCHAR(48) NOT NULL,
    reference_type VARCHAR(64),
    reference_id UUID,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    read_at TIMESTAMPTZ,
    push_dispatched BOOLEAN NOT NULL DEFAULT FALSE,
    push_dispatched_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 24. subscription_plans
CREATE TABLE subscription_plans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    monthly_price_inr NUMERIC(12,2),
    per_active_employee_inr NUMERIC(10,2),
    max_employees INTEGER,
    features JSONB NOT NULL,
    is_custom BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 23. subscriptions
CREATE TABLE subscriptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    plan_id UUID NOT NULL REFERENCES subscription_plans(id),
    status VARCHAR(32) NOT NULL CHECK (status IN ('PENDING_PAYMENT', 'ACTIVE', 'PAST_DUE', 'EXPIRED', 'CANCELLED', 'TRIAL')),
    billing_cycle VARCHAR(20) NOT NULL DEFAULT 'MONTHLY',
    active_employee_count INTEGER NOT NULL DEFAULT 0,
    quoted_amount_inr NUMERIC(12,2),
    current_period_start TIMESTAMPTZ,
    current_period_end TIMESTAMPTZ,
    grace_until TIMESTAMPTZ,
    provider VARCHAR(40) NOT NULL DEFAULT 'RAZORPAY',
    provider_subscription_id VARCHAR(160),
    auto_renew BOOLEAN NOT NULL DEFAULT TRUE,
    renewal_reminder_sent_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 25. payments
CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    subscription_id UUID NOT NULL REFERENCES subscriptions(id),
    provider VARCHAR(40) NOT NULL DEFAULT 'RAZORPAY',
    provider_order_id VARCHAR(160),
    provider_payment_id VARCHAR(160),
    provider_signature VARCHAR(255),
    invoice_number VARCHAR(80) NOT NULL UNIQUE,
    amount_inr NUMERIC(12,2) NOT NULL,
    currency VARCHAR(10) NOT NULL DEFAULT 'INR',
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'REFUNDED')),
    failure_reason TEXT,
    paid_at TIMESTAMPTZ,
    raw_webhook_payload JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 26. audit_logs
CREATE TABLE audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID REFERENCES companies(id),
    actor_user_id UUID REFERENCES users(id),
    actor_role VARCHAR(64),
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(80) NOT NULL,
    entity_id UUID,
    old_values JSONB,
    new_values JSONB,
    reason TEXT,
    ip_address VARCHAR(64),
    user_agent VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 27. payroll_records
CREATE TABLE payroll_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id UUID NOT NULL REFERENCES companies(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    pay_month VARCHAR(7) NOT NULL,
    working_days INTEGER NOT NULL,
    present_days NUMERIC(5,2) NOT NULL DEFAULT 0.00,
    paid_leave_days NUMERIC(5,2) NOT NULL DEFAULT 0.00,
    annual_ctc_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    monthly_ctc_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    basic_pay_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    hra_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    special_allowance_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    gross_earnings_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    pf_employee_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    pf_employer_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    esi_employee_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    esi_employer_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    total_deductions_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    net_take_home_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    status VARCHAR(24) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'PROCESSED', 'PAID')),
    generated_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_payroll_company_emp_month UNIQUE (company_id, employee_id, pay_month)
);

-- Supporting authentication token tables
CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    device_id UUID REFERENCES devices(id),
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE password_reset_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Indexes for multi-tenant performance & lookups
CREATE INDEX idx_branches_company ON branches(company_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_departments_company ON departments(company_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_users_company ON users(company_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_employees_company_status ON employees(company_id, status) WHERE deleted_at IS NULL;
CREATE INDEX idx_employees_branch ON employees(company_id, branch_id);
CREATE INDEX idx_employees_department ON employees(company_id, department_id);
CREATE INDEX idx_face_templates_emp_active ON face_templates(company_id, employee_id, status);
CREATE INDEX idx_face_consents_emp ON face_consents(company_id, employee_id);
CREATE INDEX idx_devices_emp ON devices(company_id, employee_id);
CREATE INDEX idx_geofences_company_branch ON geofences(company_id, branch_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_shifts_company ON shifts(company_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_emp_shifts_emp_dates ON employee_shifts(company_id, employee_id, effective_from, effective_to);
CREATE INDEX idx_attendance_company_date ON attendance(company_id, attendance_date);
CREATE INDEX idx_attendance_emp_date ON attendance(company_id, employee_id, attendance_date DESC);
CREATE INDEX idx_punches_emp_ts ON attendance_punches(company_id, employee_id, server_timestamp DESC);
CREATE INDEX idx_punches_attendance ON attendance_punches(attendance_id);
CREATE INDEX idx_exceptions_company_status ON attendance_exceptions(company_id, status);
CREATE INDEX idx_leave_requests_company_status ON leave_requests(company_id, status);
CREATE INDEX idx_leave_requests_emp ON leave_requests(company_id, employee_id);
CREATE INDEX idx_holidays_company_date ON holidays(company_id, holiday_date);
CREATE INDEX idx_notifications_user_unread ON notifications(user_id, is_read, created_at DESC);
CREATE INDEX idx_subscriptions_company_status ON subscriptions(company_id, status);
CREATE INDEX idx_payments_company_sub ON payments(company_id, subscription_id);
CREATE INDEX idx_audit_logs_company_created ON audit_logs(company_id, created_at DESC);
CREATE INDEX idx_payroll_company_month ON payroll_records(company_id, pay_month);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens(user_id) WHERE revoked_at IS NULL;
