-- =============================================================================
-- LexPunch Initial Reference Data Seed (V2)
-- Roles, Granular Permissions, Role-Permission Mapping, and Subscription Plans
-- =============================================================================

-- Seed Roles
INSERT INTO roles (id, name, description, is_system) VALUES
    ('10000000-0000-0000-0000-000000000001', 'SUPER_ADMIN', 'Platform administrator managing all companies, subscriptions, and global settings', TRUE),
    ('10000000-0000-0000-0000-000000000002', 'COMPANY_ADMIN', 'Company administrator managing branches, departments, employees, shifts, geofences, and billing', TRUE),
    ('10000000-0000-0000-0000-000000000003', 'HR_MANAGER', 'HR manager managing employees, attendance corrections, leave requests, and report exports', TRUE),
    ('10000000-0000-0000-0000-000000000004', 'DEPARTMENT_MANAGER', 'Department manager monitoring department attendance and approving department leave/exceptions', TRUE),
    ('10000000-0000-0000-0000-000000000005', 'EMPLOYEE', 'Mobile employee marking verified attendance, applying for leave, and viewing personal logs', TRUE);

-- Seed Permissions
INSERT INTO permissions (id, code, module, description) VALUES
    ('20000000-0000-0000-0000-000000000001', 'PLATFORM_COMPANIES_MANAGE', 'COMPANIES', 'Create, update, suspend, and inspect all companies'),
    ('20000000-0000-0000-0000-000000000002', 'PLATFORM_ANALYTICS_READ', 'PLATFORM', 'View system-wide platform analytics'),
    ('20000000-0000-0000-0000-000000000003', 'COMPANY_SETTINGS_MANAGE', 'COMPANY', 'Manage own company settings and profile'),
    ('20000000-0000-0000-0000-000000000004', 'BRANCH_READ', 'BRANCHES', 'View company branches'),
    ('20000000-0000-0000-0000-000000000005', 'BRANCH_WRITE', 'BRANCHES', 'Create, update, and deactivate branches'),
    ('20000000-0000-0000-0000-000000000006', 'DEPARTMENT_READ', 'DEPARTMENTS', 'View departments'),
    ('20000000-0000-0000-0000-000000000007', 'DEPARTMENT_WRITE', 'DEPARTMENTS', 'Create, update, and deactivate departments'),
    ('20000000-0000-0000-0000-000000000008', 'EMPLOYEE_READ', 'EMPLOYEES', 'View employees in permitted scope'),
    ('20000000-0000-0000-0000-000000000009', 'EMPLOYEE_WRITE', 'EMPLOYEES', 'Create, edit, and deactivate employees'),
    ('20000000-0000-0000-0000-000000000010', 'SHIFT_READ', 'SHIFTS', 'View shifts'),
    ('20000000-0000-0000-0000-000000000011', 'SHIFT_WRITE', 'SHIFTS', 'Create, update, and assign shifts'),
    ('20000000-0000-0000-0000-000000000012', 'GEOFENCE_READ', 'GEOFENCES', 'View geofences'),
    ('20000000-0000-0000-0000-000000000013', 'GEOFENCE_WRITE', 'GEOFENCES', 'Configure office geofences'),
    ('20000000-0000-0000-0000-000000000014', 'ATTENDANCE_PUNCH', 'ATTENDANCE', 'Mark own attendance and register face'),
    ('20000000-0000-0000-0000-000000000015', 'ATTENDANCE_READ', 'ATTENDANCE', 'View attendance records in permitted scope'),
    ('20000000-0000-0000-0000-000000000016', 'ATTENDANCE_CORRECT', 'ATTENDANCE', 'Correct attendance and review exceptions with audit log'),
    ('20000000-0000-0000-0000-000000000017', 'LEAVE_APPLY', 'LEAVES', 'Apply for and cancel own leaves'),
    ('20000000-0000-0000-0000-000000000018', 'LEAVE_READ', 'LEAVES', 'View leave requests in permitted scope'),
    ('20000000-0000-0000-0000-000000000019', 'LEAVE_APPROVE', 'LEAVES', 'Approve or reject leave requests'),
    ('20000000-0000-0000-0000-000000000020', 'LEAVE_TYPE_WRITE', 'LEAVES', 'Configure company leave types'),
    ('20000000-0000-0000-0000-000000000021', 'REPORTS_READ', 'REPORTS', 'View attendance reports and analytics'),
    ('20000000-0000-0000-0000-000000000022', 'REPORTS_EXPORT', 'REPORTS', 'Export attendance reports to Excel and PDF'),
    ('20000000-0000-0000-0000-000000000023', 'SUBSCRIPTION_MANAGE', 'BILLING', 'Manage subscriptions and view billing history'),
    ('20000000-0000-0000-0000-000000000024', 'AUDIT_LOG_READ', 'AUDIT', 'View company or platform audit logs'),
    ('20000000-0000-0000-0000-000000000025', 'FACE_ADMIN_REVOKE', 'BIOMETRIC', 'Revoke employee face templates');

-- Map SUPER_ADMIN (all platform + company admin read/manage permissions)
INSERT INTO role_permissions (role_id, permission_id)
SELECT '10000000-0000-0000-0000-000000000001', id FROM permissions;

-- Map COMPANY_ADMIN
INSERT INTO role_permissions (role_id, permission_id)
SELECT '10000000-0000-0000-0000-000000000002', id FROM permissions
WHERE code NOT IN ('PLATFORM_COMPANIES_MANAGE', 'PLATFORM_ANALYTICS_READ');

-- Map HR_MANAGER
INSERT INTO role_permissions (role_id, permission_id)
SELECT '10000000-0000-0000-0000-000000000003', id FROM permissions
WHERE code IN (
    'BRANCH_READ', 'DEPARTMENT_READ', 'EMPLOYEE_READ', 'EMPLOYEE_WRITE',
    'SHIFT_READ', 'SHIFT_WRITE', 'GEOFENCE_READ',
    'ATTENDANCE_PUNCH', 'ATTENDANCE_READ', 'ATTENDANCE_CORRECT',
    'LEAVE_APPLY', 'LEAVE_READ', 'LEAVE_APPROVE', 'LEAVE_TYPE_WRITE',
    'REPORTS_READ', 'REPORTS_EXPORT', 'AUDIT_LOG_READ', 'FACE_ADMIN_REVOKE'
);

-- Map DEPARTMENT_MANAGER
INSERT INTO role_permissions (role_id, permission_id)
SELECT '10000000-0000-0000-0000-000000000004', id FROM permissions
WHERE code IN (
    'BRANCH_READ', 'DEPARTMENT_READ', 'EMPLOYEE_READ', 'SHIFT_READ', 'GEOFENCE_READ',
    'ATTENDANCE_PUNCH', 'ATTENDANCE_READ', 'ATTENDANCE_CORRECT',
    'LEAVE_APPLY', 'LEAVE_READ', 'LEAVE_APPROVE', 'REPORTS_READ'
);

-- Map EMPLOYEE
INSERT INTO role_permissions (role_id, permission_id)
SELECT '10000000-0000-0000-0000-000000000005', id FROM permissions
WHERE code IN (
    'BRANCH_READ', 'SHIFT_READ', 'GEOFENCE_READ',
    'ATTENDANCE_PUNCH', 'LEAVE_APPLY'
);

-- Seed Launch Subscription Plans (INR)
INSERT INTO subscription_plans (id, code, name, description, monthly_price_inr, per_active_employee_inr, max_employees, features, is_custom, is_active) VALUES
    (
        '30000000-0000-0000-0000-000000000001',
        'STARTER',
        'Starter',
        'Essential face recognition & geofenced attendance for growing teams up to 25 active employees.',
        999.00,
        40.00,
        25,
        '["Face Verification & Liveness","GPS Geofencing","Mobile App (iOS & Android)","Shift & Leave Management","Excel/PDF Reports","Offline Punch Queue"]'::jsonb,
        FALSE,
        TRUE
    ),
    (
        '30000000-0000-0000-0000-000000000002',
        'BUSINESS',
        'Business',
        'Multi-branch workforce attendance, advanced analytics, and audit controls for up to 75 active employees.',
        1999.00,
        30.00,
        75,
        '["Everything in Starter","Multi-Branch Geofences","Overnight & Rotating Shifts","Department Analytics","Priority Audit Logs","Custom Leave Policies"]'::jsonb,
        FALSE,
        TRUE
    ),
    (
        '30000000-0000-0000-0000-000000000003',
        'ENTERPRISE',
        'Enterprise',
        'Custom pricing for large organizations with unlimited employees, dedicated SLA, and AWS Rekognition option.',
        NULL,
        NULL,
        NULL,
        '["Everything in Business","Unlimited Active Employees","Custom Commercial Face SDK","Dedicated S3 & Compliance SLA","Custom Integrations"]'::jsonb,
        TRUE,
        TRUE
    );
