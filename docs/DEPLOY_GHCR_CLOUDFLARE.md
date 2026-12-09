# Deploy Pet Zone lên OCI A1 + GHCR + Cloudflare Tunnel

Runbook cho 1 VPS OCI Ampere A1 (2 OCPU / 12 GB, `linux/arm64`).
Mục tiêu: deploy được, rollback được, không mở port backend ra Internet.

## Kiến trúc

```text
GitHub Actions (release.yml)
        │ build linux/arm64, push
        ▼
GHCR: ghcr.io/<owner>/pet-zone/<service>:sha-<short>
        │ pull
        ▼
OCI A1 (Docker Compose)
  cloudflared ── petzone-network
     ├─ petzone-api  → http://api-gateway:8090
     └─ petzone-auth → http://keycloak:8080

  internal: postgres, redis, kafka, zookeeper,
            user, pet, order, payment, notification, statistics
  host ports: chỉ 22 (SSH) + các cổng bind 127.0.0.1 để SSH tunnel
```

- Gateway/Keycloak **không** publish ra `0.0.0.0`.
- Postgres `127.0.0.1:5432`, Keycloak admin `127.0.0.1:8088`, gateway `127.0.0.1:8090` — chỉ dùng qua SSH tunnel.
- Cloudflare Tunnel là entry point duy nhất.

## 1. Chuẩn bị VPS

```bash
# Ubuntu 24.04, user có sudo
sudo apt update && sudo apt upgrade -y
sudo apt install -y docker.io docker-compose-v2
sudo usermod -aG docker "$USER"   # logout/login lại

docker version
docker compose version
```

Khuyến nghị:
- SSH key only, tắt password login.
- OCI Security List chỉ mở port 22.
- Thêm swap 2 GB nếu RAM còn trống:
  ```bash
  sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
  sudo mkswap /swapfile && sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
  ```
- Log rotation toàn cục (compose đã set, nhưng set thêm cho chắc):
  ```bash
  sudo tee /etc/docker/daemon.json >/dev/null <<'EOF'
  {"log-driver":"json-file","log-opts":{"max-size":"10m","max-file":"3"}}
  EOF
  sudo systemctl restart docker
  ```

## 2. Cloudflare Tunnel

1. Cloudflare Zero Trust → **Networks → Tunnels → Create a tunnel** → chọn **Cloudflared**.
2. Copy **connector token**.
3. Thêm public hostnames:

   | Public hostname | Service |
   |---|---|
   | `petzone-api.nguyenlh.tech` | `http://api-gateway:8090` |
   | `petzone-auth.nguyenlh.tech` | `http://keycloak:8080` |

4. Xoá A/AAAA record cũ của 2 hostname nếu có; tunnel sẽ tạo CNAME.
5. Bảo vệ:
   - WAF rule chặn `/actuator/*` trên `petzone-api` (trừ `/actuator/health` nếu cần uptime check).
   - Không public Keycloak admin: dùng SSH tunnel `ssh -L 8088:127.0.0.1:8088 user@vps` rồi mở `http://localhost:8088/admin`, hoặc bọc `/admin` bằng Cloudflare Access.
   - Nếu dùng VNPay/SePay webhook: tạo bypass rule cho `/public/payments/callback/*` để WAF/Bot Fight không chặn.

`KC_HOSTNAME` phải là `https://petzone-auth.nguyenlh.tech`; `KC_PROXY_HEADERS=xforwarded` đã set trong compose.

## 3. GHCR

Workflow `.github/workflows/release.yml` push package vào:

```text
ghcr.io/<owner>/pet-zone/<service>:sha-<short>
ghcr.io/<owner>/pet-zone/<service>:latest   # chỉ khi push main
```

Chọn 1 trong 2 cách:

**Cách A — package public (khuyến nghị cho CV):**
- GitHub → Packages → chọn từng package → **Package settings → Change visibility → Public**.
- VPS không cần `docker login`.

**Cách B — private:**
- Tạo PAT có `read:packages`.
- Trên VPS:
  ```bash
  echo "$GHCR_TOKEN" | docker login ghcr.io -u <github-user> --password-stdin
  ```

> GitHub Packages free tier cho private package có giới hạn storage/transfer; 7 image Spring Boot dễ vượt. Public package miễn phí.

## 4. Cấu hình env

```bash
cd /opt/pet-zone   # thư mục clone repo trên VPS
cp deploy/.env.example deploy/.env
chmod 600 deploy/.env
```

Điền tối thiểu:
- `CLOUDFLARE_TUNNEL_TOKEN`
- `POSTGRES_PASSWORD`
- `KEYCLOAK_ADMIN_PASSWORD`, `KEYCLOAK_CLIENT_SECRET`
- `JWT_SECRET`, `API_KEY`
- `KC_HOSTNAME`, `KEYCLOAK_ISSUER_URI`
- `IMAGE_PREFIX`, `TAG`

Gợi ý tạo secret:

```bash
openssl rand -base64 48   # JWT_SECRET
openssl rand -hex 32      # API_KEY, webhook secret
```

`JWT_SECRET` phải đủ dài cho HS256 (tối thiểu 256-bit).

## 5. Build image

- Merge vào `main` → workflow tự chạy.
- Hoặc chạy tay: Actions → **Release Images** → **Run workflow** → chọn branch.
  - Build từ `develop` chỉ có tag `sha-<short>`, không có `latest`. Deploy bằng `TAG=sha-<short>`.

Lần build đầu chậm hơn vì tải Maven dependencies; các lần sau dùng GHA layer cache.
Build stage chạy native trên runner, chỉ runtime stage là `linux/arm64`, nên không phải Maven dưới QEMU.

## 6. Deploy

```bash
cd /opt/pet-zone
docker compose -f docker-compose.deploy.yml --env-file deploy/.env pull
docker compose -f docker-compose.deploy.yml --env-file deploy/.env up -d --wait --wait-timeout 300
```

Kiểm tra:

```bash
docker compose -f docker-compose.deploy.yml --env-file deploy/.env ps
docker compose -f docker-compose.deploy.yml --env-file deploy/.env logs -f api-gateway
```

`--wait` cần Docker Compose v2.20+. Nếu VPS dùng bản cũ, chạy `up -d` rồi kiểm tra health thủ công.

## 7. Smoke test

```bash
# health nội bộ trên VPS
curl -fsS http://127.0.0.1:8090/actuator/health
curl -fsS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8081/actuator/health

# qua domain
curl -fsS https://petzone-api.nguyenlh.tech/actuator/health
curl -fsS -o /dev/null -w '%{http_code}\n' https://petzone-api.nguyenlh.tech/api/public/pets?size=1
```

Checklist:
- [ ] Register/login qua frontend Vercel (browser, không chỉ curl).
- [ ] List pets + pet detail.
- [ ] Tạo order COD.
- [ ] Admin login + statistics dashboard.
- [ ] Upload ảnh nếu dùng Cloudinary.
- [ ] Payment callback nếu cấu hình VNPay/SePay.
- [ ] Response có `X-Correlation-Id` (gateway/order/pet).

## 8. Database lần đầu

- `postgres-init/000-init-databases.sh` tạo các DB khi volume còn trống.
- `001-restore-to-keycloak.sh` restore realm `super-petmark-3d` từ `postgres-init/db/keycloak_db.sql`.
- Các init script **chỉ chạy khi `postgres-data` volume mới**. Nếu volume đã tồn tại, phải restore tay.

Sau khi có DB, kiểm tra realm/client `user-service`/secret khớp `deploy/.env`. Tạo admin user nếu cần bằng script trong `user-service/scripts/`.

## 9. Backup

```bash
chmod +x scripts/deploy/backup-postgres.sh
POSTGRES_USER=postgres BACKUP_DIR=/var/backups/pet-zone scripts/deploy/backup-postgres.sh
```

Cron gợi ý:

```cron
15 3 * * * cd /opt/pet-zone && POSTGRES_USER=postgres /opt/pet-zone/scripts/deploy/backup-postgres.sh >> /var/log/pet-zone-backup.log 2>&1
```

Nên đẩy backup ra ngoài VPS (OCI Object Storage, rclone, S3...) và **test restore** ít nhất 1 lần.

## 10. Rollback

```bash
TAG=sha-<old-short> docker compose -f docker-compose.deploy.yml --env-file deploy/.env up -d --wait
```

Giữ lại vài tag gần nhất; dọn image cũ định kỳ:

```bash
docker image prune -af --filter "until=168h"
```

## 11. Monitoring (optional)

Repo `develop` hiện **chưa có** `monitoring/` (nằm ở nhánh observability). Khi đã merge nhánh đó, thêm Prometheus/Grafana vào compose deploy hoặc dùng file override. Đừng public Prometheus/Grafana; chỉ SSH tunnel hoặc Cloudflare Access.

Tối thiểu nên có:
- Uptime check bên ngoài cho `https://petzone-api.nguyenlh.tech/actuator/health`.
- Alert disk > 80%, RAM > 85%, container restart.
- `docker compose ps` định kỳ.

## 12. Troubleshooting

| Triệu chứng | Nguyên nhân thường gặp |
|---|---|
| `exec format error` | Image build amd64, VPS arm64. Kiểm tra workflow `platforms: linux/arm64`. |
| Cloudflare 530 | Tunnel chưa connect / sai token / service name trong ingress sai. Xem `docker logs cloudflared`. |
| Keycloak redirect sai domain | `KC_HOSTNAME` sai hoặc thiếu `KC_PROXY_HEADERS=xforwarded`. |
| Frontend gọi API lỗi CORS | Kiểm tra `NEXT_PUBLIC_API_GATEWAY_URL` trên Vercel và CORS gateway. |
| `--wait` timeout | Một service unhealthy; xem `docker compose ps` + log service đó. |
| Hết disk | `docker system df`, prune image/log, tăng block volume. |
| Keycloak 502/503 | Keycloak chưa lên sau Postgres; chờ 30–60s rồi kiểm tra log. |

## 13. Những thứ cố tình bỏ qua

- Kubernetes/Terraform/ArgoCD — không cần cho 1 VPS.
- HA, multi-replica, zero-downtime — compose recreate có vài giây downtime.
- Keycloak production mode (`start` + optimized build) — demo dùng `start-dev`.
- Centralized logging (Loki) — log rotation là đủ.
- Auto-deploy SSH — pull + `up -d` thủ công an toàn hơn cho project cá nhân.

Nếu sau này cần "chuẩn prod" hơn: managed Postgres + backup tự động, 2 tunnel, Prometheus/Grafana + alert, pin image digest, non-root container, secrets manager.
