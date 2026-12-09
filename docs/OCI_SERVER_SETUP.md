# OCI A1: từ số 0 đến production (bản chi tiết)

Tài liệu này giải thích **toàn bộ** những gì cần làm để dựng Pet Zone trên một VM OCI Ampere A1, kèm lý do của từng bước. Mục tiêu là đọc xong hiểu được mình đang cấu hình cái gì, không chỉ copy-paste.

> Cần lệnh nhanh? Xem [`DEPLOY_GHCR_CLOUDFLARE.md`](DEPLOY_GHCR_CLOUDFLARE.md).
> Tài liệu này là bản giải thích chi tiết + nhật ký cấu hình thực tế.

## 0. Bạn sẽ học được gì

- VM, SSH key, Security List trên OCI hoạt động thế nào.
- Docker / Compose / image / container / volume / network khác nhau ra sao.
- Tại sao cần swap, chọn swap bao nhiêu, `swappiness` là gì.
- `sysctl` nào quan trọng với Kafka/Postgres và vì sao.
- Cách một file `.env` biến thành container có cấu hình.
- Cách debug khi container không lên, healthcheck fail, Cloudflare trả 530.
- Quy trình release: `develop` → PR → `main` → server pull → deploy.
- Cách backup, rollback, xem log, dọn disk, vào DB qua SSH tunnel.

---

## 1. Bức tranh tổng thể

```text
Người dùng
   │ HTTPS
   ▼
Cloudflare (DNS + TLS + WAF)
   │ tunnel (outbound từ VM, không cần mở port 80/443)
   ▼
┌────────────────────────── VM OCI A1 (Ubuntu, arm64) ──────────────────────────┐
│ cloudflared                                                                  │
│   ├── petzone-api.nguyenlh.tech  → http://api-gateway:8090                   │
│   └── petzone-auth.nguyenlh.tech → http://keycloak:8080                      │
│                                                                              │
│ petzone-network (Docker bridge)                                              │
│   api-gateway ── user / pet / order / payment / notification / statistics     │
│        │                    │                                                │
│        ├── redis            ├── kafka ── zookeeper                            │
│        └────────────────────┴── postgres                                     │
└──────────────────────────────────────────────────────────────────────────────┘
```

- **Frontend** (client + admin) chạy trên Vercel, gọi API qua `https://petzone-api...`.
- **Backend** chạy trên OCI, không mở port ra Internet.
- **Cloudflare Tunnel** là entry point duy nhất: `cloudflared` tự mở kết nối ra ngoài, Cloudflare đẩy request vào.
- **Keycloak** là nơi cấp token đăng nhập; frontend và backend đều tin Keycloak.

### Port map

| Thành phần | Port trong container | Publish ra host | Ghi chú |
|---|---|---|---|
| postgres | 5432 | `127.0.0.1:5432` | chỉ SSH tunnel |
| redis | 6379 | không | nội bộ |
| zookeeper | 2181 | không | nội bộ |
| kafka | 9092 / 29092 | không | nội bộ |
| keycloak | 8080 | `127.0.0.1:8088` | admin console qua SSH tunnel |
| user-service | 8081 | không | nội bộ |
| pet-service | 8082 | không | nội bộ |
| order-service | 8084 | không | nội bộ |
| payment-service | 8085 | không | nội bộ |
| notification-service | 8086 | không | nội bộ |
| statistics-service | 8087 | không | nội bộ |
| api-gateway | 8090 | `127.0.0.1:8090` | chỉ tunnel gọi vào |
| cloudflared | – | – | chỉ outbound |

Điểm quan trọng: **không có port 80/443 nào mở trên VM**. Cloudflare Tunnel không cần inbound port.

---

## 2. Chuẩn bị instance trên OCI

Khi tạo instance trong OCI Console:

| Mục | Giá trị dùng cho Pet Zone |
|---|---|
| Image | Ubuntu 24.04 (aarch64) |
| Shape | `VM.Standard.A1.Flex` |
| OCPU / RAM | 2 OCPU / 12 GB (Always Free) |
| Boot volume | 50 GB |
| SSH key | public key của bạn (`~/.ssh/id_ed25519.pub`) |
| Public IP | Ephemeral public IP |
| Subnet | Public subnet, có route `0.0.0.0/0 → Internet Gateway` |

### Security List / NSG

Chỉ mở:

| Port | Nguồn | Mục đích |
|---|---|---|
| 22 | IP của bạn (hoặc `0.0.0.0/0` nếu IP động) | SSH |

Không mở 5432, 8088, 8090. Các cổng đó compose bind vào `127.0.0.1`, tức chỉ truy cập được từ chính VM hoặc qua SSH tunnel.

> Nếu sau này đổi sang dùng Nginx/Caddy làm reverse proxy trực tiếp (không dùng tunnel) thì mới cần mở 80/443. Pet Zone hiện dùng tunnel nên không cần.

### Nếu instance không có public IP

OCI Console → Instance → **Attached VNICs** → VNIC → **IPv4 addresses** → Edit → gán **Ephemeral public IP**. Subnet phải là public subnet.

---

## 3. Kết nối SSH

Username mặc định phụ thuộc image:

| Image | User |
|---|---|
| Ubuntu | `ubuntu` |
| Oracle Linux | `opc` |
| Debian | `admin` |

```bash
chmod 600 ~/.ssh/id_ed25519
ssh -i ~/.ssh/id_ed25519 ubuntu@<OCI_PUBLIC_IP>
```

Kiểm tra nhanh sau khi vào:

```bash
uname -a
cat /etc/os-release
free -h
df -h /
```

### Debug khi không vào được

| Lỗi | Nguyên nhân thường gặp |
|---|---|
| `Connection timed out` | Security List chưa mở 22, không có public IP, hoặc subnet private |
| `Connection refused` | sshd chưa chạy / sai port |
| `Permission denied (publickey)` | Sai user hoặc sai private key |
| `Host key verification failed` | `ssh-keygen -R <IP>` rồi thử lại |

```bash
ssh -vvv -i ~/.ssh/id_ed25519 ubuntu@<OCI_PUBLIC_IP>
```

Nếu mất private key: dùng **Console connection** trong OCI để vào serial console, hoặc xoá tạo lại instance nếu chưa có dữ liệu.

---

## 4. Khái niệm cần nắm trước khi cài

### Docker

- **Image**: gói phần mềm đóng băng (giống file cài đặt).
- **Container**: một tiến trình đang chạy từ image (giống chương trình đã cài và đang chạy).
- **Volume**: vùng lưu dữ liệu nằm ngoài container. Xoá container không mất volume.
- **Network**: mạng nội bộ để container gọi nhau bằng tên service (`postgres`, `redis`...).
- **Compose**: file YAML mô tả nhiều container + network + volume + biến môi trường, chạy chung một lệnh.

### systemd

Docker chạy như một service hệ thống. Bật/tắt bằng `systemctl`:

```bash
systemctl status docker
sudo systemctl restart docker
```

`restart: unless-stopped` trong compose nghĩa là container tự chạy lại khi crash hoặc khi Docker daemon khởi động lại, trừ khi bạn chủ động `docker stop`.

### Swap

Swap là file/partition trên disk dùng làm "RAM dự phòng" khi RAM hết. Nó **chậm hơn RAM rất nhiều**, nên mục tiêu không phải là chạy production bằng swap, mà là:

- tránh OOM killer giết container khi có spike;
- đủ thời gian để bạn vào xử lý;
- giảm rủi ro khi build/pull image hoặc chạy nhiều service Java.

### sysctl

`sysctl` chỉnh tham số kernel tại runtime. Một số giới hạn mặc định của Linux quá thấp cho Kafka/Postgres/nhiều kết nối HTTP.

---

## 5. Setup cơ bản: `scripts/oci/bootstrap.sh` làm gì?

Chạy trên VM mới:

```bash
sudo apt update && sudo apt install -y git
sudo mkdir -p /opt/pet-zone && sudo chown "$USER:$USER" /opt/pet-zone
git clone https://github.com/nguyenlher/pet-zone.git /opt/pet-zone
cd /opt/pet-zone
sudo bash scripts/oci/bootstrap.sh
newgrp docker   # hoặc logout/login
```

Script này **idempotent**: chạy lại không phá cấu hình đã có.

### 5.1. Cài package nền

```bash
apt-get install ca-certificates curl gnupg git jq htop ncdu unzip make
```

- `curl`, `ca-certificates`: tải repo/key HTTPS.
- `jq`: xử lý JSON khi merge `daemon.json`.
- `htop`, `ncdu`: xem RAM/disk khi debug.
- `make`: một số script tiện dụng.

### 5.2. Timezone

Mặc định `Asia/Ho_Chi_Minh`. Đổi bằng:

```bash
sudo TZ=Asia/Ho_Chi_Minh bash scripts/oci/bootstrap.sh
# hoặc
sudo timedatectl set-timezone Asia/Ho_Chi_Minh
```

Vì sao quan trọng: log, cron backup, thời gian trong DB/Keycloak dễ đọc và khớp nhau.

### 5.3. Cài Docker từ repo chính thức

Script thêm key + repo của Docker rồi cài:

```bash
docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
```

Vì sao không dùng `docker.io` của Ubuntu: repo Docker có bản mới hơn, đặc biệt là Compose plugin hỗ trợ `--wait` (cần cho deploy an toàn).

Kiểm tra:

```bash
docker version
docker compose version
```

### 5.4. `/etc/docker/daemon.json`

```json
{
  "log-driver": "json-file",
  "log-opts": { "max-size": "10m", "max-file": "3" },
  "live-restore": true
}
```

- **Log rotation**: mỗi container tối đa 3 file × 10 MB. Không có cái này, log JSON có thể ăn hết disk.
- **live-restore**: khi restart Docker daemon, container vẫn chạy. Lưu ý: không giúp container sống qua **reboot máy**; reboot thì container vẫn dừng và được bật lại nhờ `restart: unless-stopped`.

Nếu file đã tồn tại, script backup rồi merge bằng `jq`, không ghi đè mù.

### 5.5. Docker group

```bash
sudo usermod -aG docker ubuntu
```

Group chỉ có hiệu lực ở **session đăng nhập mới**. Vì vậy cần logout/login hoặc `newgrp docker`. Nếu không, `docker ps` sẽ báo `permission denied`.

Kiểm tra:

```bash
docker ps        # không cần sudo
```

### 5.6. sysctl tuning

Script ghi `/etc/sysctl.d/99-pet-zone.conf`:

| Tham số | Giá trị | Vì sao |
|---|---|---|
| `vm.max_map_count` | 262144 | Kafka dùng nhiều memory-mapped file; mặc định 65530 dễ thiếu |
| `net.core.somaxconn` | 65535 | backlog cho listen socket, tránh drop khi nhiều kết nối |
| `fs.file-max` | 2097152 | số file descriptor tối đa toàn hệ thống |
| `net.ipv4.ip_local_port_range` | 10240 65000 | mở rộng dải port ephemeral cho nhiều kết nối ra ngoài |

Kiểm tra:

```bash
sysctl -n vm.max_map_count net.core.somaxconn fs.file-max
```

### 5.7. Swap: `scripts/oci/setup-swap.sh`

Script chọn **một nửa RAM, kẹp trong khoảng 2–4 GB**:

| RAM | Swap |
|---|---|
| 1 GB | 2 GB |
| 2 GB | 2 GB |
| 4 GB | 2 GB |
| 6 GB | 3 GB |
| 8 GB | 4 GB |
| 12 GB (A1 free) | 4 GB |
| 24 GB | 4 GB |

Lý do kẹp: swap quá nhỏ không cứu được OOM; swap quá lớn trên SSD ảo của VPS có thể làm hệ thống ì và tốn disk.

Các bước script làm:

1. Nếu `/swapfile` đang active và size tương đương → bỏ qua.
2. Nếu khác size và có `--force` → `swapoff`, xoá, tạo lại.
3. `fallocate` (fallback `dd`) tạo file, `chmod 600`, `mkswap`, `swapon`.
4. Thêm dòng vào `/etc/fstab` để tự mount sau reboot.
5. Ghi `/etc/sysctl.d/99-pet-zone-swap.conf`:
   ```
   vm.swappiness = 10
   vm.vfs_cache_pressure = 50
   ```

`vm.swappiness=10` nghĩa là kernel chỉ swap khi thật sự cần, ưu tiên giữ page cache. `vfs_cache_pressure=50` giữ inode/dentry cache lâu hơn.

Chạy riêng / đổi size:

```bash
sudo bash scripts/oci/setup-swap.sh 2G
sudo bash scripts/oci/setup-swap.sh 4G --force
swapon --show
free -h
cat /proc/sys/vm/swappiness
```

Sau reboot kiểm tra lại `swapon --show`; nếu trống nghĩa là `/etc/fstab` chưa đúng.

### 5.8. Thư mục deploy

```bash
mkdir -p /opt/pet-zone
chown ubuntu:ubuntu /opt/pet-zone
```

Tách code (repo) khỏi dữ liệu (Docker volume). Dữ liệu thật nằm trong `/var/lib/docker/volumes/...`, không nằm trong repo.

### Nếu không muốn dùng script

Đọc trực tiếp script là cách tốt nhất để học:

```bash
less scripts/oci/bootstrap.sh
less scripts/oci/setup-swap.sh
```

Mỗi bước đều là lệnh shell thông thường, không có "magic".

---

## 6. Lấy code và cấu hình

### 6.1. Branch nào?

- `develop`: tích hợp, test.
- `main`: release, ổn định.
- Server production **chỉ deploy `main`**.

```bash
cd /opt/pet-zone
git checkout main
git pull --ff-only
git log -1 --oneline
```

### 6.2. Cấu trúc file quan trọng

```text
docker-compose.deploy.yml     # stack production
deploy/.env.example           # mẫu biến môi trường
deploy/.env                   # file thật, KHÔNG commit
postgres-init/                # script tạo DB + restore dữ liệu lần đầu
scripts/oci/bootstrap.sh      # setup VM
scripts/oci/setup-swap.sh     # setup swap
scripts/deploy/backup-postgres.sh
docs/                         # runbook, walkthrough
```

### 6.3. Tạo `.env`

```bash
cd /opt/pet-zone
cp deploy/.env.example deploy/.env
chmod 600 deploy/.env
```

`chmod 600` nghĩa là chỉ user sở hữu đọc/ghi. Không để `644` vì ai vào được máy cũng đọc được mật khẩu DB.

Các biến **bắt buộc** (compose dùng `${VAR:?}` nên thiếu là fail ngay):

| Biến | Ý nghĩa |
|---|---|
| `POSTGRES_PASSWORD` | mật khẩu user `postgres` |
| `KEYCLOAK_ADMIN_PASSWORD` | mật khẩu bootstrap admin Keycloak |
| `KEYCLOAK_CLIENT_SECRET` | secret của client `user-service` |
| `JWT_SECRET` | ký/verify JWT nội bộ, tối thiểu 256-bit |
| `API_KEY` | gọi API nội bộ giữa service |
| `KC_HOSTNAME` | URL public của Keycloak |
| `KEYCLOAK_ISSUER_URI` | issuer URL đầy đủ tới realm |
| `CLOUDFLARE_TUNNEL_TOKEN` | token connector của tunnel |

> `KEYCLOAK_ADMIN_PASSWORD` chỉ có tác dụng khi master realm được tạo mới. Instance restore từ dump đã có sẵn user admin master với mật khẩu trong dump; xem cách reset ở mục 11.7.

Các nhóm **tuỳ chọn** (chỉ cần khi dùng tính năng):

| Nhóm | Biến |
|---|---|
| Cloudinary (upload ảnh/model) | `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` |
| Mail | `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` |
| VNPay | `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_*_URL` |
| SePay | `SEPAY_ACCOUNT_NUMBER`, `SEPAY_BANK_CODE`, `SEPAY_ACCOUNT_NAME`, `SEPAY_WEBHOOK_SECRET` |
| Turnstile | `CAPTCHA_ENABLED`, `CAPTCHA_SECRET_KEY` |

Tạo secret mạnh:

```bash
openssl rand -hex 32   # POSTGRES_PASSWORD, JWT_SECRET, API_KEY
openssl rand -hex 16   # KEYCLOAK_ADMIN_PASSWORD
```

### 6.4. Vì sao `KEYCLOAK_CLIENT_SECRET` không được random bừa?

Realm Keycloak được restore từ `postgres-init/db/keycloak_db.sql`. Trong dump đó, client `user-service` đã có sẵn một secret. Nếu `.env` dùng secret khác, `user-service` sẽ không lấy được token service-account từ Keycloak.

Hai cách đúng:

1. **Lấy đúng secret từ dump** (cách đang dùng):
   ```bash
   # tìm dòng client user-service trong dump, cột secret nằm sau client_id
   grep -n 'user-service' postgres-init/db/keycloak_db.sql | head -3
   ```
   Sau khi stack đã lên, lấy trực tiếp từ DB:
   ```bash
   docker exec postgres psql -U postgres -d keycloak_db -tAc \
     "select secret from client where client_id='user-service'"
   ```
2. **Đổi secret trong Keycloak** cho khớp `.env` (sau khi stack lên), rồi restart `user-service`.

Nếu không rõ, cứ giữ theo dump.

### 6.5. Kiểm tra compose đọc được env

```bash
cd /opt/pet-zone
CLOUDFLARE_TUNNEL_TOKEN=dummy \
  docker compose -f docker-compose.deploy.yml --env-file deploy/.env config -q \
  && echo "compose config OK"
```

`config` chỉ render file, không chạy container. Dùng để bắt lỗi thiếu biến/sai YAML trước khi deploy.

---

## 7. Stack Compose có gì?

| Service | Image | RAM limit | Healthcheck |
|---|---|---|---|
| postgres | `postgres:16-alpine` | 1g | `pg_isready` |
| redis | `redis:7-alpine` | 256m | `redis-cli ping` |
| zookeeper | `confluentinc/cp-zookeeper:7.6.0` | 256m | – |
| kafka | `confluentinc/cp-kafka:7.6.0` | 1536m | `kafka-broker-api-versions` |
| keycloak | `quay.io/keycloak/keycloak:26.8.2` | 1g | – |
| user-service | GHCR | 512m | TCP 8081 |
| pet-service | GHCR | 512m | TCP 8082 |
| order-service | GHCR | 512m | TCP 8084 |
| payment-service | GHCR | 512m | TCP 8085 |
| notification-service | GHCR | 512m | TCP 8086 |
| statistics-service | GHCR | 512m | TCP 8087 |
| api-gateway | GHCR | 640m | TCP 8090 |
| cloudflared | `cloudflare/cloudflared` | 128m | – |

Tổng mem limit ~7.5 GB, còn lại cho OS/page cache. `mem_limit` giúp một service lỗi không ăn hết RAM của cả VM.

### Volume

| Volume | Dùng cho |
|---|---|
| `postgres-data` | toàn bộ database |
| `redis-data` | AOF của Redis |
| `kafka-data` | log của Kafka |

Xoá container **không** mất volume. Muốn reset sạch dữ liệu mới dùng `docker compose down -v` (cẩn thận: mất hết DB).

### `depends_on` + healthcheck

Các service Java chờ Postgres/Redis/Kafka healthy rồi mới start. `--wait` của Compose chờ tất cả healthcheck pass mới trả về thành công.

### `postgres-init/` chỉ chạy khi volume TRỐNG

Thứ tự:

1. `000-init-databases.sh` tạo `keycloak_db`, `user_db`, `pet_db`, `order_db`, `payment_db`, `notification_db`.
2. `001-restore-to-keycloak.sh` restore realm `super-petmark-3d`.
3. `002-restore-to-user-service.sh` restore dữ liệu user mẫu.

Nếu volume `postgres-data` đã tồn tại, các script này **không chạy lại**. Đây là lý do lần deploy đầu phải để volume trống; nếu đã lỡ tạo volume rỗng thì phải restore tay.

---

## 8. Deploy lần đầu

### 8.1. Pull image

```bash
cd /opt/pet-zone
docker compose -f docker-compose.deploy.yml --env-file deploy/.env pull
```

`pull` tải image từ GHCR. Nếu package private, cần `docker login ghcr.io` trước.

### 8.2. Chạy stack

Cách đầy đủ (khi đã có tunnel token):

```bash
docker compose -f docker-compose.deploy.yml --env-file deploy/.env \
  up -d --wait --wait-timeout 600
```

Cách test backend trước khi có tunnel (bỏ cloudflared):

```bash
CLOUDFLARE_TUNNEL_TOKEN=dummy \
docker compose -f docker-compose.deploy.yml --env-file deploy/.env \
  up -d --wait --wait-timeout 600 \
  postgres redis zookeeper kafka keycloak \
  user-service pet-service order-service payment-service \
  notification-service statistics-service api-gateway
```

`-d` = chạy nền. `--wait` = chờ healthcheck. `--wait-timeout 600` = tối đa 10 phút (lần đầu restore DB lâu hơn bình thường).

### 8.3. Xem trạng thái

```bash
docker compose -f docker-compose.deploy.yml --env-file deploy/.env ps
```

Kỳ vọng: tất cả `healthy` (keycloak không có healthcheck nên chỉ `Up`).

Xem chi tiết healthcheck:

```bash
docker inspect user-service --format '{{.State.Health.Status}}'
```

### 8.4. Smoke test

Gateway:

```bash
curl -fsS http://127.0.0.1:8090/actuator/health
```

Kỳ vọng có `"status":"UP"` và Redis `UP`.

API public qua gateway:

```bash
curl -s -o /dev/null -w '%{http_code}\n' \
  'http://127.0.0.1:8090/api/public/pets?size=1'
```

Keycloak realm:

```bash
curl -s -o /dev/null -w '%{http_code}\n' \
  'http://127.0.0.1:8088/realms/super-petmark-3d/.well-known/openid-configuration'
```

Database:

```bash
docker exec postgres psql -U postgres -tAc \
  "select datname from pg_database where datname like '%db'"
docker exec postgres psql -U postgres -d user_db -tAc "select count(*) from users"
```

Lưu ý: các service Java **không publish port ra host**, nên đừng `curl 127.0.0.1:8081`. Muốn kiểm tra dùng `docker inspect` hoặc `docker exec <container> nc -z 127.0.0.1 <port>`.

### 8.5. Log

```bash
docker compose -f docker-compose.deploy.yml --env-file deploy/.env \
  logs -f --tail=100 api-gateway
```

Các log hay xem: `postgres`, `keycloak`, `user-service`, `api-gateway`.

---

## 9. Cloudflare Tunnel

### Vì sao dùng tunnel?

- Không mở inbound port trên VM → giảm attack surface.
- TLS + WAF + DDoS do Cloudflare lo.
- IP origin không lộ.
- Phù hợp với VM sau NAT / IP động.

### Tạo tunnel

1. Cloudflare Zero Trust → **Networks → Tunnels → Create a tunnel**.
2. Chọn **Cloudflared**, đặt tên.
3. Copy **connector token**.
4. Thêm **Public Hostname**:

   | Hostname | Service |
   |---|---|
   | `petzone-api.nguyenlh.tech` | `http://api-gateway:8090` |
   | `petzone-auth.nguyenlh.tech` | `http://keycloak:8080` |

5. Xoá A/AAAA record cũ của các hostname nếu có; tunnel sẽ tạo CNAME.

### Gắn token và chạy

```bash
cd /opt/pet-zone
nano deploy/.env      # CLOUDFLARE_TUNNEL_TOKEN=...
docker compose -f docker-compose.deploy.yml --env-file deploy/.env up -d cloudflared
docker logs -f cloudflared
```

Log tốt sẽ có dòng kết nối thành công tới Cloudflare edge. Sau đó test từ ngoài:

```bash
curl -fsS https://petzone-api.nguyenlh.tech/actuator/health
curl -fsS -o /dev/null -w '%{http_code}\n' \
  'https://petzone-api.nguyenlh.tech/api/public/pets?size=1'
```

### 530 là gì?

`530` là lỗi Cloudflare, không phải lỗi app:

| Nguyên nhân | Cách kiểm tra |
|---|---|
| `cloudflared` chưa chạy / crash | `docker ps`, `docker logs cloudflared` |
| Token sai / tunnel bị xoá | tạo token mới, cập nhật `.env` |
| Ingress trỏ sai service | hostname phải trỏ `http://api-gateway:8090` |
| Container đích chưa lên | `docker compose ps` |

### Bảo vệ thêm

- Chặn `/actuator/*` trên `petzone-api` bằng WAF (trừ `/actuator/health` nếu cần uptime).
- Không public Keycloak admin: dùng SSH tunnel, hoặc bọc `/admin` bằng Cloudflare Access.
- Webhook VNPay/SePay: tạo bypass rule cho `/public/payments/callback/*` để WAF/Bot Fight không chặn.

---

## 10. Nối frontend (Vercel) với backend OCI

### Admin

| Biến | Giá trị |
|---|---|
| `API_GATEWAY_URL` | `https://petzone-api.nguyenlh.tech` |
| `NEXT_PUBLIC_API_GATEWAY_URL` | `https://petzone-api.nguyenlh.tech` |
| `TRIPO_API_KEY` | key Tripo, **server-side**, không prefix `NEXT_PUBLIC_` |
| `NEXT_PUBLIC_CAPTCHA_SITE_KEY` | site key Turnstile |

`TRIPO_API_KEY` chỉ dùng trong route handler `/api/tripo/*`. Nếu thiếu, gọi tạo model 3D sẽ trả 500.

### Client

| Biến | Giá trị |
|---|---|
| `AUTH_SECRET` | chuỗi random ≥ 32 ký tự |
| `AUTH_URL` / `NEXTAUTH_URL` | domain frontend client |
| `KEYCLOAK_CLIENT_ID` | `user-service` |
| `KEYCLOAK_CLIENT_SECRET` | khớp secret trong Keycloak |
| `KEYCLOAK_ISSUER` | `https://petzone-auth.nguyenlh.tech/realms/super-petmark-3d` |
| `NEXT_PUBLIC_API_GATEWAY_URL` | `https://petzone-api.nguyenlh.tech` |
| `CAPTCHA_SECRET_KEY` | secret Turnstile (nếu bật) |

### CORS + redirect

- Backend có `FRONTEND_CLIENT_URL` / `FRONTEND_ADMIN_URL` trong `deploy/.env`. Nếu frontend chạy domain khác (kể cả preview Vercel), phải thêm domain đó vào cấu hình CORS của gateway.
- Keycloak **Valid redirect URIs** phải chứa callback của frontend (`https://<domain>/api/auth/callback/keycloak`...).
- Nếu đổi domain, sửa cả 3 nơi: Vercel env, `deploy/.env`, Keycloak client.

---

## 11. Vận hành hàng ngày

Đặt biến cho gọn trong shell:

```bash
cd /opt/pet-zone
COMPOSE="docker compose -f docker-compose.deploy.yml --env-file deploy/.env"
```

### 11.1. Release bản mới

```bash
cd /opt/pet-zone
git fetch origin main
git checkout main
git pull --ff-only
$COMPOSE pull
$COMPOSE up -d --wait --wait-timeout 300
```

Quy trình chuẩn:

1. Làm việc trên branch → PR vào `develop`.
2. Test trên `develop`.
3. PR `develop` → `main`, CI xanh, merge.
4. Server pull `main`, pull image, `up -d`.

### 11.2. Pin version / rollback

`TAG` trong `.env` quyết định image nào được dùng.

```bash
# xem tag đang chạy
grep '^TAG=' deploy/.env

# rollback về tag cũ (override env file)
TAG=sha-1b666e3 $COMPOSE up -d --wait --wait-timeout 300
```

Nên dùng tag `sha-<short>` thay vì `latest` nếu cần rollback chính xác. `latest` chỉ được push khi build từ `main`.

### 11.3. Xem log / restart 1 service

```bash
$COMPOSE logs -f --tail=100 order-service
$COMPOSE restart order-service
```

Không cần restart cả stack khi chỉ sửa env của một service, nhưng nhớ `up -d` lại để Compose áp cấu hình mới.

### 11.4. Backup

```bash
cd /opt/pet-zone
POSTGRES_USER=postgres BACKUP_DIR=/var/backups/pet-zone \
  scripts/deploy/backup-postgres.sh
```

Script dump 6 database ra file `.dump` và xoá file cũ hơn 7 ngày (`RETENTION_DAYS`).

Cron gợi ý:

```cron
15 3 * * * cd /opt/pet-zone && POSTGRES_USER=postgres /opt/pet-zone/scripts/deploy/backup-postgres.sh >> /var/log/pet-zone-backup.log 2>&1
```

Quan trọng: **backup phải nằm ngoài VM** (OCI Object Storage, rclone, S3...) và **phải test restore** ít nhất một lần. Backup chưa test = chưa có backup.

### 11.5. Dọn disk

```bash
df -h
docker system df
docker image prune -f                 # chỉ xoá image dangling
docker builder prune -f               # cache build (nếu có build trên VM)
```

Cẩn thận với `docker image prune -a`: nó xoá cả image không còn container dùng, bao gồm tag rollback.

### 11.6. Vào database / Keycloak admin

Từ máy cá nhân:

```bash
ssh -i ~/.ssh/id_ed25519 \
  -L 5432:127.0.0.1:5432 \
  -L 8088:127.0.0.1:8088 \
  -L 8090:127.0.0.1:8090 \
  ubuntu@<OCI_PUBLIC_IP>
```

Sau đó mở:

- `http://localhost:8088/admin` — Keycloak admin.
- `psql -h 127.0.0.1 -p 5432 -U postgres` — Postgres.
- `http://localhost:8090/actuator/health` — gateway.

### 11.7. Reset mật khẩu admin Keycloak

Realm dump có user `admin` (`admin@petstore.com`). Nếu không biết mật khẩu:

```bash
docker exec -it keycloak /opt/keycloak/bin/kcadm.sh \
  config credentials --server http://localhost:8080 --realm master \
  --user admin --password '<master-admin-password>'

docker exec -it keycloak /opt/keycloak/bin/kcadm.sh \
  set-password -r super-petmark-3d --username admin --new-password '<new-password>'
```

Nếu mật khẩu master admin cũng không biết, cần reset qua console/DB hoặc tạo lại volume Keycloak (mất realm hiện tại). Đây là lý do phải lưu mật khẩu admin ở nơi an toàn.

### 11.8. Reboot

```bash
sudo reboot
```

Sau reboot: `swapon --show` phải có `/swapfile`, `docker ps` phải tự lên lại container (nhờ `restart: unless-stopped`). Nếu không, kiểm tra `systemctl status docker` và `docker compose ps`.

---

## 12. Troubleshooting

| Triệu chứng | Nguyên nhân thường gặp | Lệnh kiểm tra |
|---|---|---|
| `exec format error` | Image amd64 chạy trên VM arm64 | `docker image inspect <img> --format '{{.Architecture}}'` |
| Cloudflare `530` | Tunnel chưa connect / sai token / ingress sai | `docker logs cloudflared` |
| `502` từ Cloudflare | `cloudflared` OK nhưng service đích chưa lên | `$COMPOSE ps`, `$COMPOSE logs api-gateway` |
| `--wait` timeout | Một service unhealthy, thường Postgres/Keycloak | `$COMPOSE ps`, log service đó |
| Container exit `137` | OOMKilled, thiếu RAM/swap | `dmesg -T \| grep -i oom`, `docker inspect <c> --format '{{.State.OOMKilled}}'` |
| `permission denied` khi `docker ps` | Chưa nhận group docker | logout/login hoặc `newgrp docker` |
| `port is already allocated` | Container cũ còn chạy / service khác chiếm port | `ss -ltnp \| grep <port>` |
| Hết disk | Log/image/volume tăng | `df -h`, `docker system df` |
| Swap không active sau reboot | Thiếu dòng `/etc/fstab` | `grep swap /etc/fstab` |
| DB trống dù đã deploy | Volume đã tồn tại trước khi có script init | `docker volume ls`, restore tay |
| Login 401/403 | `KEYCLOAK_CLIENT_SECRET` lệch, sai issuer, sai redirect URI | log `user-service`, Keycloak event |
| Frontend CORS error | Domain frontend chưa có trong CORS gateway | log `api-gateway`, sửa `FRONTEND_*` trong `.env` |

Debug nhanh một container:

```bash
$COMPOSE ps
docker inspect <container> --format '{{json .State}}' | jq
$COMPOSE logs --tail=200 <service>
```

---

## 13. Checklist bảo mật

- [ ] Security List/NSG chỉ mở 22; không mở 5432/8088/8090.
- [ ] SSH chỉ dùng key, `PasswordAuthentication no`, `PermitRootLogin no`.
- [ ] `deploy/.env` quyền `600`, không commit, không dán vào chat.
- [ ] Cloudflare Tunnel là entry point duy nhất.
- [ ] WAF chặn `/actuator/*` (trừ health), bảo vệ Keycloak admin.
- [ ] Backup ra ngoài VM + test restore.
- [ ] Cập nhật bảo mật định kỳ: `sudo apt update && sudo apt full-upgrade -y`.
- [ ] Theo dõi disk/RAM, container restart.
- [ ] Không dùng mật khẩu mặc định (`admin/admin123`) cho production.
- [ ] Cân nhắc Cloudflare Access cho admin/keycloak.

Lệnh hardening SSH (làm sau khi đã xác nhận key login OK, mở sẵn session thứ hai):

```bash
sudo sed -i 's/^#\?PasswordAuthentication.*/PasswordAuthentication no/' /etc/ssh/sshd_config
sudo sed -i 's/^#\?PermitRootLogin.*/PermitRootLogin no/' /etc/ssh/sshd_config
sudo sshd -t && sudo systemctl reload ssh
```

---

## 14. Phụ lục A: trạng thái server đã setup

Thông tin dưới đây là của instance đã dựng, **không kèm IP và secret**.

| Hạng mục | Giá trị |
|---|---|
| OS | Ubuntu 24.04.5 LTS |
| Kernel | 7.0.0-1020-oracle |
| Arch | aarch64 |
| CPU / RAM | 2 OCPU / 11 GiB khả dụng |
| Disk | 48 GB, dùng ~12 GB sau khi pull image |
| Timezone | Asia/Ho_Chi_Minh |
| Swap | 4 GB `/swapfile`, `swappiness=10`, có trong `/etc/fstab` |
| Docker | 29.10.1 |
| Compose | v5.8.1 |
| Log driver | `json-file`, 10 MB × 3, `live-restore=true` |
| sysctl | `max_map_count=262144`, `somaxconn=65535`, `file-max=2097152` |
| Repo | `/opt/pet-zone`, branch `main`, commit `a559b2c` |
| `.env` | `600 ubuntu:ubuntu`, secret random; còn trống tunnel token + creds dịch vụ ngoài |
| Image đã pull | 7 app GHCR + postgres/redis/kafka/zookeeper/keycloak/cloudflared (~7 GB) |
| Stack | 12 service backend đang chạy, tất cả healthy (keycloak không có healthcheck) |
| DB | `keycloak_db`, `user_db`, `pet_db`, `order_db`, `payment_db`, `notification_db` |
| Smoke test | gateway `UP`; `/api/public/pets` 200; realm Keycloak 200; `user_db.users` = 4 |
| cloudflared | **chưa chạy** (chờ `CLOUDFLARE_TUNNEL_TOKEN`) |
| Gói cập nhật | còn ~17 gói chờ `apt full-upgrade` |

Các bước còn lại để ra Internet:

1. Điền `CLOUDFLARE_TUNNEL_TOKEN` vào `deploy/.env`.
2. `docker compose ... up -d cloudflared`.
3. Test `https://petzone-api.nguyenlh.tech/actuator/health`.

---

## 15. Phụ lục B: cheat sheet

```bash
cd /opt/pet-zone
COMPOSE="docker compose -f docker-compose.deploy.yml --env-file deploy/.env"

# trạng thái
$COMPOSE ps
docker inspect <container> --format '{{.State.Health.Status}}'
free -h; df -h; swapon --show

# deploy / update
git pull --ff-only
$COMPOSE pull
$COMPOSE up -d --wait --wait-timeout 300

# log
$COMPOSE logs -f --tail=100 api-gateway
docker logs -f cloudflared

# restart
$COMPOSE restart <service>

# backup
POSTGRES_USER=postgres BACKUP_DIR=/var/backups/pet-zone \
  scripts/deploy/backup-postgres.sh

# dọn disk
docker system df
docker image prune -f
```

---

## 16. Phụ lục C: thuật ngữ

| Thuật ngữ | Nghĩa ngắn |
|---|---|
| Image | Gói phần mềm đóng băng |
| Container | Tiến trình chạy từ image |
| Volume | Dữ liệu bền, nằm ngoài container |
| Compose | Công cụ chạy nhiều container từ file YAML |
| Healthcheck | Lệnh kiểm tra container còn "khỏe" không |
| OOM | Hết RAM, kernel kill tiến trình |
| Swap | RAM dự phòng trên disk |
| sysctl | Tham số kernel chỉnh lúc chạy |
| Tunnel | Kết nối outbound từ VM tới Cloudflare |
| GHCR | GitHub Container Registry, nơi chứa image |
| WAF | Web Application Firewall của Cloudflare |

---

## 17. Phụ lục D: nhật ký thao tác trên instance

Thứ tự thực tế đã làm (không kèm IP/secret):

1. SSH bằng key, xác nhận Ubuntu 24.04.5 `aarch64`, ~12 GB RAM, 48 GB disk, chưa có swap.
2. Tạo `/opt/pet-zone`, clone repo. Lúc đó clone `develop` vì script OCI chỉ có trên `develop`.
3. Chạy `sudo bash scripts/oci/bootstrap.sh`:
   - Docker 29.10.1 + Compose v5.8.1
   - swap 4 GB, `swappiness=10`
   - sysctl Kafka/Postgres
   - user `ubuntu` vào group `docker`
   - timezone `Asia/Ho_Chi_Minh`
4. Verify + reboot:
   - `swapon --show` → `/swapfile 4G`
   - `docker run --rm alpine:3.20 uname -m` → `aarch64`
   - sau reboot: swap tự mount, Docker active, không unit nào failed.
5. Promote `develop` → `main` (PR #13, merge `a559b2c`) và chuyển repo trên server sang `main`.
6. Tạo `deploy/.env`:
   - random `POSTGRES_PASSWORD`, `JWT_SECRET`, `API_KEY`, `KEYCLOAK_ADMIN_PASSWORD`
   - `KEYCLOAK_CLIENT_SECRET` lấy theo realm dump
   - `TAG=latest`
   - `chmod 600`
7. `docker compose ... config -q` → OK.
8. `docker compose ... pull` → 7 image GHCR + 6 image hạ tầng, ~7 GB.
9. `up -d --wait` (bỏ `cloudflared` vì chưa có token) → 12/12 service healthy.
10. Smoke test → gateway `UP`, pets 200, realm 200, 6 database, `users=4`.
11. Dừng ở bước điền `CLOUDFLARE_TUNNEL_TOKEN`.

### Tự kiểm tra lại toàn bộ

```bash
cd /opt/pet-zone
COMPOSE="docker compose -f docker-compose.deploy.yml --env-file deploy/.env"

echo "== OS =="; . /etc/os-release; echo "$PRETTY_NAME $(uname -m)"
echo "== swap =="; swapon --show; cat /proc/sys/vm/swappiness
echo "== sysctl =="; sysctl -n vm.max_map_count net.core.somaxconn fs.file-max
echo "== docker =="; docker version --format 'server={{.Server.Version}}'; docker compose version
echo "== services =="; CLOUDFLARE_TUNNEL_TOKEN=dummy $COMPOSE ps
echo "== gateway =="; curl -fsS http://127.0.0.1:8090/actuator/health | head -c 200; echo
echo "== pets =="; curl -s -o /dev/null -w '%{http_code}\n' 'http://127.0.0.1:8090/api/public/pets?size=1'
echo "== keycloak =="; curl -s -o /dev/null -w '%{http_code}\n' 'http://127.0.0.1:8088/realms/super-petmark-3d/.well-known/openid-configuration'
echo "== disk =="; df -h / | tail -1
echo "== ram =="; free -h
```
