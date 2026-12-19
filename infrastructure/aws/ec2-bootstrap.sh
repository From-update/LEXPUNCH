#!/usr/bin/env bash
set -euo pipefail

# Bootstrap AWS EC2 (Amazon Linux 2023 / Ubuntu) for LexPunch Backend + Face Service
sudo dnf update -y || sudo apt-get update -y
sudo dnf install -y docker git || sudo apt-get install -y docker.io docker-compose-plugin git
sudo systemctl enable --now docker
sudo usermod -aG docker "$USER" || true

echo "Install Docker Compose plugin & AWS CloudWatch agent, clone repo, configure .env, and run:"
echo "docker compose -f infrastructure/docker-compose.prod.yml up -d --build"
