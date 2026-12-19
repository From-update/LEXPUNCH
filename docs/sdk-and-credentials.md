# LexPunch SDK & External Credential Configuration Status

This document accurately records which capabilities are fully operational locally and which third-party integrations are built behind clean provider interfaces pending runtime vendor credentials.

## 1. Face Verification & Liveness (`face-service`)
- **Primary V1 Adapter (`OPENCV_ONNX_SFACE`) — Active & Verified**:
  - Uses OpenCV Zoo **YuNet** (`face_detection_yunet_2023mar.onnx`, Apache 2.0) and **SFace** (`face_recognition_sface_2021dec.onnx`, Apache 2.0).
  - Performs single-face detection, blur/brightness/contrast/pose quality gates, 128-D cosine similarity matching, and multi-frame active liveness + static replay detection.
  - Optional passive ONNX anti-spoof model (`minifasnet_v2.onnx`): if placed in `face-service/models/`, it activates automatically; if absent, `anti_spoof_model_loaded` reports `false` and single-frame liveness is rejected rather than spoofed.
- **Commercial Adapter (`AWS_REKOGNITION`) — Interface Complete, Pending AWS Credentials**:
  - Implemented in `face-service/app/providers/aws_rekognition.py` (`CreateFaceLivenessSession`, `GetFaceLivenessSessionResults`, `DetectFaces`, `IndexFaces`, `SearchFacesByImage`).
  - Required env vars to activate: `FACE_PROVIDER=aws_rekognition`, `AWS_REGION`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`.

## 2. Subscription Billing (`RazorpayPaymentProvider`)
- **Interface & HMAC Verification — Implemented & Unit-Tested**:
  - Real Razorpay Orders API (`https://api.razorpay.com/v1/orders`) and HMAC-SHA256 verification for checkout & `/api/v1/payments/webhook/razorpay`.
  - **Status**: Pending runtime credentials (`RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`). Invoices remain `PENDING` until Razorpay confirms payment.

## 3. Push Notifications (`Firebase Cloud Messaging`)
- **FCM Integration — Implemented, Pending Service Account**:
  - `NotificationService` initializes `FirebaseApp` when `FIREBASE_ENABLED=true` and `FIREBASE_CREDENTIALS_PATH` points to your Firebase Admin JSON key.
  - Mobile app requires `google-services.json` (Android) and `GoogleService-Info.plist` (iOS) in `mobile-app/` for native builds.

## 4. Private Document Storage (`S3StorageService`)
- **Local Dev**: Uses `LocalStorageService` (`STORAGE_PROVIDER=local`).
- **AWS Production**: Uses `S3StorageService` with `SSE-AES256` (`STORAGE_PROVIDER=s3`, `AWS_S3_BUCKET`, IAM credentials/role).
