#!/usr/bin/env bash
set -euo pipefail

# Automated encrypted PostgreSQL RDS backup to private S3 bucket
# Requires: POSTGRES_HOST, POSTGRES_DB, POSTGRES_USER, PGPASSWORD, AWS_S3_BACKUP_BUCKET

TIMESTAMP=$(date -u +"%Y%m%dT%H%M%SZ")
BACKUP_FILE="/tmp/lexpunch_${TIMESTAMP}.sql.gz"
S3_URI="s3://${AWS_S3_BACKUP_BUCKET}/backups/postgres/lexpunch_${TIMESTAMP}.sql.gz"

echo "[LexPunch Backup] Dumping PostgreSQL database ${POSTGRES_DB}..."
pg_dump -h "${POSTGRES_HOST}" -p "${POSTGRES_PORT:-5432}" -U "${POSTGRES_USER}" -d "${POSTGRES_DB}" --no-owner --no-privileges | gzip > "${BACKUP_FILE}"

echo "[LexPunch Backup] Uploading encrypted snapshot to ${S3_URI}..."
aws s3 cp "${BACKUP_FILE}" "${S3_URI}" --sse AES256

rm -f "${BACKUP_FILE}"
echo "[LexPunch Backup] Completed successfully at ${TIMESTAMP}."
