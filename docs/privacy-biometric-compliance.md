# LexPunch Biometric Privacy & Indian DPDP Compliance

LexPunch is designed around data minimization, explicit consent, encryption, and human-centered fallbacks in alignment with Indian privacy and data protection principles (Digital Personal Data Protection Act, 2023).

## Key Safeguards Implemented

1. **Transparent Biometric Notice & Explicit Consent (`face_consents`)**:
   - Before face enrollment, the mobile app fetches and displays `BIOMETRIC_NOTICE_V1` from `GET /api/v1/face/notice`.
   - Enrollment fails with `CONSENT_REQUIRED` unless an active `consent_given = TRUE` record exists.
2. **Non-Reversible Template Storage Only (`face_templates`)**:
   - `face-service` extracts a 128-D mathematical vector (`SFace`) and immediately discards raw camera frames from memory without disk persistence.
   - `backend` encrypts the serialized template using **AES-256-GCM** with a unique 12-byte random IV per template (`AesGcmCryptoService`) before persisting in PostgreSQL.
   - Templates are never returned in any public API response DTO.
3. **Consent Withdrawal & Biometric Revocation**:
   - Employees can withdraw consent at any time (`POST /api/v1/face/consent` with `consentGiven: false`), or HR/Admin can revoke templates (`DELETE /api/v1/face/templates/{id}`).
   - Deleting/deactivating an employee automatically marks biometric templates `DELETED`.
4. **Non-Biometric Alternative**:
   - Employees who decline biometric processing or experience repeated verification/lighting failures can submit a manager-reviewed manual attendance request (`POST /api/v1/attendance/manual-request`).
5. **No False Liveness Claims**:
   - `face-service` explicitly rejects single-frame liveness attempts when a neural passive anti-spoof model is not loaded, requiring genuine multi-frame active motion or AWS Rekognition Face Liveness.
