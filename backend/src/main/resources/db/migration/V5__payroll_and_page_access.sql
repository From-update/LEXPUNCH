ALTER TABLE companies
    ADD COLUMN IF NOT EXISTS enabled_pages JSONB NOT NULL DEFAULT '["overview","branches","departments","employees","attendance","shifts","leaves","payroll","geofences","reports","subscriptions","notifications","settings","audit_logs"]'::jsonb,
    ADD COLUMN IF NOT EXISTS pf_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS esi_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS pf_employee_rate NUMERIC(5,2) NOT NULL DEFAULT 12.00,
    ADD COLUMN IF NOT EXISTS pf_employer_rate NUMERIC(5,2) NOT NULL DEFAULT 12.00,
    ADD COLUMN IF NOT EXISTS esi_employee_rate NUMERIC(5,2) NOT NULL DEFAULT 0.75,
    ADD COLUMN IF NOT EXISTS esi_employer_rate NUMERIC(5,2) NOT NULL DEFAULT 3.25,
    ADD COLUMN IF NOT EXISTS basic_salary_pct NUMERIC(5,2) NOT NULL DEFAULT 50.00;

ALTER TABLE employees
    ADD COLUMN IF NOT EXISTS annual_ctc_inr NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS pf_applicable BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS esi_applicable BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE IF NOT EXISTS payroll_records (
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

CREATE INDEX IF NOT EXISTS idx_payroll_company_month ON payroll_records(company_id, pay_month);
