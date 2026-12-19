# LexPunch REST API v1 Reference

Base URL: `/api/v1`  
Interactive OpenAPI / Swagger UI (when backend is running): `/swagger-ui.html`  
Authentication: `Authorization: Bearer <accessToken>`

All endpoints wrap payloads in:
```json
{
  "success": true,
  "code": "OK",
  "message": "Success",
  "data": { ... },
  "timestamp": "2026-12-18T06:55:00Z"
}
```

## Authentication
| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/v1/auth/login` | Public | Authenticate with email + password; returns access JWT, refresh token & profile |
| POST | `/api/v1/auth/refresh` | Public | Rotate refresh token and issue new access JWT |
| POST | `/api/v1/auth/logout` | Authenticated | Revoke refresh session |
| POST | `/api/v1/auth/forgot-password` | Public | Issue password reset token |
| POST | `/api/v1/auth/reset-password` | Public | Consume reset token and update BCrypt password |
| GET | `/api/v1/auth/me` | Authenticated | Return current user profile, company timezone, roles & permissions |

## Companies & Organization
| Method | Path | Permission / Role | Description |
|---|---|---|---|
| GET | `/api/v1/companies` | `SUPER_ADMIN` | List registered companies |
| POST | `/api/v1/companies` | `SUPER_ADMIN` | Onboard new company + HQ branch + General shift + Trial + Company Admin |
| GET | `/api/v1/companies/{id}` | `SUPER_ADMIN`, `COMPANY_ADMIN`, `HR_MANAGER` | Get company details (tenant-checked) |
| PUT | `/api/v1/companies/{id}` | `COMPANY_SETTINGS_MANAGE` / `SUPER_ADMIN` | Update company configuration |
| PATCH | `/api/v1/companies/{id}/status` | `SUPER_ADMIN` | Activate or suspend company |
| GET/POST/PUT/DELETE | `/api/v1/branches` | `BRANCH_READ` / `BRANCH_WRITE` | Manage company branches |
| GET/POST/PUT/DELETE | `/api/v1/departments` | `DEPARTMENT_READ` / `DEPARTMENT_WRITE` | Manage company departments |
| GET/PUT | `/api/v1/settings` | `COMPANY_ADMIN` / `HR_MANAGER` | View/update tenant settings |
| GET | `/api/v1/audit-logs` | `AUDIT_LOG_READ` | View immutable audit log |

## Employees & Devices
| Method | Path | Permission | Description |
|---|---|---|---|
| GET | `/api/v1/employees` | `EMPLOYEE_READ` | Search & filter employees by branch, department, status |
| POST | `/api/v1/employees` | `EMPLOYEE_WRITE` | Create employee (enforces active subscription capacity) |
| GET / PUT / DELETE | `/api/v1/employees/{id}` | `EMPLOYEE_READ` / `EMPLOYEE_WRITE` | View, update, or soft-delete employee & revoke biometrics |
| PATCH | `/api/v1/employees/me` | Authenticated | Permitted self-service profile update (phone) |
| POST | `/api/v1/devices/register` | `ATTENDANCE_PUNCH` | Register mobile device & FCM token |

## Face Biometrics
| Method | Path | Permission | Description |
|---|---|---|---|
| GET | `/api/v1/face/notice` | Authenticated | Fetch current biometric processing notice & consent version |
| POST | `/api/v1/face/consent` | `ATTENDANCE_PUNCH` | Record or withdraw explicit biometric consent |
| POST | `/api/v1/face/liveness/session` | `ATTENDANCE_PUNCH` | Create liveness challenge / vendor session |
| POST | `/api/v1/face/enrollment` | `ATTENDANCE_PUNCH` | Validate consent, extract template via `face-service`, encrypt AES-256-GCM |
| POST | `/api/v1/face/verify` | `ATTENDANCE_PUNCH` | Verify probe frames against stored encrypted template |
| DELETE | `/api/v1/face/templates/{id}` | `ATTENDANCE_PUNCH` or `FACE_ADMIN_REVOKE` | Revoke active biometric template |

## Attendance, Shifts, Geofences & Holidays
| Method | Path | Permission | Description |
|---|---|---|---|
| POST | `/api/v1/attendance/check-in` | `ATTENDANCE_PUNCH` | Biometric + GPS verified check-in with idempotency key |
| POST | `/api/v1/attendance/check-out` | `ATTENDANCE_PUNCH` | Biometric + GPS verified check-out (supports overnight shifts) |
| POST | `/api/v1/attendance/break` | `ATTENDANCE_PUNCH` | Record `BREAK_START` or `BREAK_END` |
| POST | `/api/v1/attendance/offline-sync` | `ATTENDANCE_PUNCH` | Reconcile encrypted offline queued punches (`UNDER_REVIEW` if delayed/unverified) |
| POST | `/api/v1/attendance/manual-request` | `ATTENDANCE_PUNCH` | Submit non-biometric / manual attendance exception request |
| GET | `/api/v1/attendance/me` | `ATTENDANCE_PUNCH` | Employee dashboard summary, shift, hours, monthly counters |
| GET | `/api/v1/attendance/history` | `ATTENDANCE_PUNCH` / `ATTENDANCE_READ` | Paginated attendance summary search |
| GET | `/api/v1/attendance/punches` | `ATTENDANCE_READ` | Raw immutable punch events |
| GET | `/api/v1/attendance/exceptions` | `ATTENDANCE_PUNCH` / `ATTENDANCE_READ` | List geofence/face/offline exceptions |
| PATCH | `/api/v1/attendance/exceptions/{id}/review` | `ATTENDANCE_CORRECT` | Approve or reject exception |
| POST | `/api/v1/attendance/{id}/correct` | `ATTENDANCE_CORRECT` | Audited manual attendance correction |
| GET/POST/PUT | `/api/v1/shifts` & `/assign` | `SHIFT_READ` / `SHIFT_WRITE` | Manage shifts (General/Morning/Evening/Night/Custom) & assign employees |
| GET/POST/PUT/DELETE | `/api/v1/geofences` | `GEOFENCE_READ` / `GEOFENCE_WRITE` | Configure office radius geofences |
| GET/POST/DELETE | `/api/v1/holidays` | Authenticated / `SHIFT_WRITE` | Manage company/branch holidays |

## Leaves, Reports, Billing & Notifications
| Method | Path | Permission | Description |
|---|---|---|---|
| GET/POST/PUT | `/api/v1/leave-types` | Auth / `LEAVE_TYPE_WRITE` | Manage company leave types |
| POST | `/api/v1/leaves` | `LEAVE_APPLY` | Apply for leave (JSON or `multipart/form-data` with supporting file) |
| GET | `/api/v1/leaves` | `LEAVE_APPLY` / `LEAVE_READ` | List own or company/department leave requests |
| PATCH | `/api/v1/leaves/{id}/approve` or `/reject` | `LEAVE_APPROVE` | Approve or reject leave with remarks |
| PATCH | `/api/v1/leaves/{id}/cancel` | `LEAVE_APPLY` | Cancel own pending leave |
| GET | `/api/v1/reports/overview` | `REPORTS_READ` | KPI totals, 7-day trend, department & branch breakdown |
| GET | `/api/v1/reports/daily`, `/monthly`, `/department`, `/branch` | `REPORTS_READ` | Structured attendance reports |
| GET | `/api/v1/reports/export?format=xlsx\|pdf` | `REPORTS_EXPORT` | Download Excel (`.xlsx`) or PDF (`.pdf`) report |
| GET | `/api/v1/subscriptions/plans` | Public | List Starter, Business, and Enterprise plans |
| POST | `/api/v1/subscriptions` | `SUBSCRIPTION_MANAGE` | Initiate plan checkout order via `PaymentProvider` |
| GET | `/api/v1/subscriptions/current` & `/payments` | `SUBSCRIPTION_MANAGE` | View current plan & invoice history |
| POST | `/api/v1/subscriptions/verify-payment` | `SUBSCRIPTION_MANAGE` | Verify Razorpay checkout signature |
| POST | `/api/v1/payments/webhook/razorpay` | Signed Webhook | Verify `X-Razorpay-Signature` HMAC-SHA256 & activate subscription |
| GET / PATCH | `/api/v1/notifications` | Authenticated | View notifications & mark read |
