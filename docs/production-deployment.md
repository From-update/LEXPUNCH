# LexPunch Production Deployment Guide (AWS + Vercel)

## 1. AWS RDS PostgreSQL
1. Provision a Multi-AZ **Amazon RDS PostgreSQL 16** instance in a private VPC subnet.
2. Enable **Encryption at Rest (KMS)** and **Automated Backups** (7–35 days retention).
3. Configure Security Group to accept port `5432` **only** from the EC2 application security group.
4. Set `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_USER`, and `POSTGRES_PASSWORD` in AWS Secrets Manager / EC2 `.env`.

## 2. AWS S3 Private Storage
1. Create a private S3 bucket (`lexpunch-private-storage`) with **Block All Public Access** enabled and default **SSE-S3 (AES256)** or **SSE-KMS** encryption.
2. Attach an IAM Instance Profile to the EC2 host allowing `s3:PutObject`, `s3:GetObject`, `s3:DeleteObject` scoped to `arn:aws:s3:::lexpunch-private-storage/*`.
3. Set `STORAGE_PROVIDER=s3` and `AWS_S3_BUCKET=lexpunch-private-storage`.

## 3. AWS EC2 Application Host (Backend + Face Service + Redis + Nginx)
1. Provision an EC2 instance (e.g., `t3.medium` or `t3.large` with Amazon Linux 2023).
2. Run `infrastructure/aws/ec2-bootstrap.sh` to install Docker & Docker Compose.
3. Point DNS `api.lexpunch.in` to the EC2 Elastic IP and obtain TLS certificates via Certbot (`certbot certonly --standalone -d api.lexpunch.in`).
4. Place production secrets in `/opt/lexpunch/.env` (never committed to Git).
5. Launch production stack:
   ```bash
   docker compose -f infrastructure/docker-compose.prod.yml up -d --build
   ```

## 4. AWS CloudWatch Monitoring & Backups
1. Install the Amazon CloudWatch Agent and apply `infrastructure/aws/cloudwatch-agent-config.json`.
2. Schedule `infrastructure/aws/backup-postgres-to-s3.sh` via cron (e.g., daily at `02:30 UTC`) for encrypted off-RDS S3 snapshots.

## 5. Admin Dashboard on Vercel
1. Import `admin-dashboard/` as a Vercel project (`Framework Preset: Vite`).
2. Set Vercel Environment Variable `VITE_API_BASE_URL=https://api.lexpunch.in/api/v1`.
3. `admin-dashboard/vercel.json` configures SPA rewrites and security headers.

## 6. Mobile Builds (Android & iOS)
1. Configure `EXPO_PUBLIC_API_BASE_URL=https://api.lexpunch.in/api/v1`.
2. Place `google-services.json` (Android) and `GoogleService-Info.plist` (iOS) in `mobile-app/` (gitignored).
3. Build release binaries via `eas build --platform android --profile production` and `eas build --platform ios --profile production`.
