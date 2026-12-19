# LexPunch Local Installation & Development Guide

## Prerequisites
- **Java JDK 21 or 22** (`java -version`)
- **Python 3.11 / 3.12**
- **Node.js 20+** and **npm 10+**
- **PostgreSQL 16+** (or Docker Desktop)
- **Redis 7+** (optional locally; rate-limiter falls back cleanly to in-memory buckets when Redis is absent)

## 1. Database Setup (PostgreSQL)
Create database `lexpunch` (or start via Docker Compose):
```sql
CREATE DATABASE lexpunch;
```
Flyway automatically runs `V1__init_schema.sql` and `V2__seed_roles_permissions_plans.sql` on Spring Boot startup.

## 2. Face Verification Service (`face-service/`)
```bash
cd face-service
python -m venv .venv
# Windows: .venv\Scripts\activate
# Linux/macOS: source .venv/bin/activate
pip install -r requirements.txt
python scripts/download_models.py
uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```
Verify: `GET http://localhost:8000/health` reports `detector_loaded: true` and `recognizer_loaded: true`.

## 3. Spring Boot Backend (`backend/`)
Copy `.env.example` to `.env` and set `POSTGRES_PASSWORD`, `JWT_SECRET`, `BIOMETRIC_ENCRYPTION_KEY`, `FACE_SERVICE_TOKEN`, and optionally `BOOTSTRAP_SUPER_ADMIN_EMAIL` / `BOOTSTRAP_SUPER_ADMIN_PASSWORD` for initial Super Admin creation.
```bash
cd backend
# Windows:
.\mvnw.cmd spring-boot:run
# Linux/macOS:
./mvnw spring-boot:run
```
API docs available at `http://localhost:8081/swagger-ui.html`.

## 4. Admin Web Dashboard (`admin-dashboard/`)
```bash
cd admin-dashboard
npm install
npm run dev
```
Open `http://localhost:5173`.

## 5. Employee Mobile Application (`mobile-app/`)
Because LexPunch uses native camera, location, secure storage, and push modules, create an Expo Development Build (`expo-dev-client`) rather than relying on Expo Go:
```bash
cd mobile-app
npm install
npx expo prebuild
npx expo run:android   # or npx expo run:ios
```
Set `EXPO_PUBLIC_API_BASE_URL` to your machine's LAN IP or backend HTTPS URL (default Android emulator maps `http://10.0.2.2:8081/api/v1`).

## 6. Full-Stack Docker Compose
```bash
cp .env.example .env
docker compose up -d --build
```
Access Nginx proxy at `http://localhost` (routes `/` to Admin Dashboard and `/api/v1/` to Spring Boot).
