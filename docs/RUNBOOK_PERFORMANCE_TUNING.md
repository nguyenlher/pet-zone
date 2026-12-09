# RUNBOOK TỐI ƯU HIỆU NĂNG PETZONE — COPY & PASTE

> Cách dùng: làm đúng thứ tự từ Bước 1 → Bước 9. Mỗi block lệnh đều copy nguyên vào terminal/DBeaver.
> Các bước 4, 8, 9 có thể bỏ qua nếu mới chỉ muốn xem plan. Bước 5–7 là bắt buộc để tìm query chậm.

---

## 0. Thông tin môi trường (không cần chạy, chỉ để nhớ)

| Thành phần | Giá trị |
|---|---|
| Thư mục dự án | `/home/nguyen/Documents/Code/pet-zone` |
| PostgreSQL (từ máy host / DBeaver) | `localhost:5433` |
| PostgreSQL user/pass | `postgres` / `postgres` |
| Các database | `pet_db`, `order_db`, `payment_db`, `user_db`, `notification_db`, `keycloak_db` |
| Redis | `localhost:6379` (không password) |
| pet-service | `http://localhost:8082` |
| order-service | `http://localhost:8084` |
| payment-service | `http://localhost:8085` |
| user-service | `http://localhost:8081` |
| statistics-service | `http://localhost:8087` |
| api-gateway | `http://localhost:8090` |

> Trong Docker, các service nối DB qua `postgres:5432`. Từ máy host (DBeaver/psql) phải dùng **5433** vì compose map `5433:5432`.

---

## Bước 1 — Khởi động hạ tầng và kiểm tra

```bash
cd /home/nguyen/Documents/Code/pet-zone

# Chỉ cần postgres + redis cho việc phân tích SQL
docker compose up -d postgres redis

# Xem trạng thái
docker compose ps
```

**Kết quả mong đợi:** thấy `postgres` và `redis` ở trạng thái `running` / `Up`.

Kiểm tra Postgres sống và liệt kê database:

```bash
docker exec postgres pg_isready -U postgres
docker exec postgres psql -U postgres -c "\l"
```

**Kết quả mong đợi:** dòng `accepting connections`, và danh sách có `pet_db`, `order_db`, `payment_db`, `user_db`.

Kiểm tra Redis:

```bash
redis-cli ping
```

**Kết quả mong đợi:** `PONG`.

Nếu Redis báo lỗi command not found, dùng qua Docker:

```bash
docker exec redis redis-cli ping
```

---

## Bước 2 — Kết nối DBeaver (làm 1 lần cho mỗi DB)

### 2.1. Tạo connection

1. Mở DBeaver → menu **Database** → **New Database Connection**.
2. Chọn **PostgreSQL** → **Next**.
3. Điền tab **Main**:

   | Trường | Giá trị |
   |---|---|
   | Host | `localhost` |
   | Port | `5433` |
   | Database | `pet_db` |
   | Authentication | `Database Native` |
   | Username | `postgres` |
   | Password | `postgres` |
   | Save password | tick |

4. Bấm **Test Connection**.
   - Nếu hỏi tải driver PostgreSQL → bấm **Download** → đợi → **OK**.
   - Kết quả phải là `Connected`.
5. Bấm **Finish**.
6. Lặp lại 3 lần nữa với Database lần lượt là: `order_db`, `payment_db`, `user_db`.

**Kết quả mong đợi:** cột trái (Database Navigator) có 4 connection PostgreSQL.

### 2.2. Các phím tắt cần nhớ trong DBeaver

| Thao tác | Phím |
|---|---|
| Chạy 1 câu SQL | `Ctrl + Enter` |
| Chạy toàn bộ script | `Alt + X` |
| Explain execution plan | `Ctrl + Shift + E` |
| Commit transaction | `Ctrl + Shift + C` (hoặc nút Commit) |
| Bật/tắt auto-commit | Nút **Auto-commit** trên toolbar |

> `CREATE INDEX CONCURRENTLY` **không chạy được** nếu auto-commit đang tắt. Trước khi chạy Bước 8, bật **Auto-commit** (toolbar DBeaver) hoặc dùng lệnh `docker exec` ở Bước 8 (khuyến nghị).

### 2.3. Kiểm tra nhanh kết nối bằng SQL

Mở SQL Editor trên `pet_db`, dán và chạy (`Ctrl + Enter`):

```sql
SELECT current_database(), current_user, version();
```

**Kết quả mong đợi:** `pet_db`, `postgres`, `PostgreSQL 16...`.

---

## Bước 3 — Bật `pg_stat_statements` để tìm query chậm

### 3.1. Sửa `docker-compose.yml`

Mở file `docker-compose.yml`, tìm service `postgres` (khoảng dòng 2–16), thêm block `command` như sau:

```yaml
  postgres:
    image: postgres:16-alpine
    container_name: postgres
    command:
      - "postgres"
      - "-c"
      - "shared_preload_libraries=pg_stat_statements"
      - "-c"
      - "pg_stat_statements.track=all"
      - "-c"
      - "log_min_duration_statement=200ms"
    environment:
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: postgres
      POSTGRES_DB: postgres
    ports:
      - "5433:5432"
```

### 3.2. Khởi động lại Postgres (dữ liệu vẫn còn)

```bash
cd /home/nguyen/Documents/Code/pet-zone
docker compose up -d --force-recreate postgres
```

### 3.3. Kiểm tra đã bật chưa

```bash
docker exec postgres psql -U postgres -c "SHOW shared_preload_libraries;"
```

**Kết quả mong đợi:** `pg_stat_statements`.

### 3.4. Tạo extension trong từng database

```bash
for db in pet_db order_db payment_db user_db notification_db; do
  echo "=== $db ==="
  docker exec postgres psql -U postgres -d "$db" -c "CREATE EXTENSION IF NOT EXISTS pg_stat_statements;"
done
```

**Kết quả mong đợi:** mỗi DB in ra `CREATE EXTENSION`.

Kiểm tra:

```bash
docker exec postgres psql -U postgres -d pet_db -c "SELECT count(*) FROM pg_stat_statements;"
```

**Kết quả mong đợi:** một con số (có thể 0).

---

## Bước 4 — (Khuyến nghị) Tạo dữ liệu test đủ lớn

Dữ liệu mẫu hiện tại rất ít (vài chục dòng), planner sẽ luôn chọn `Seq Scan` và **EXPLAIN không phản ánh production**. Làm bước này trên **dev/staging**, không làm trên production.

### 4.1. pet_db

```bash
docker exec -i postgres psql -U postgres -d pet_db <<'SQL'
-- 100.000 pets
INSERT INTO pets (id, type_id, breed_id, name, gender, birth_date, weight, colors,
                  fur_type, health_status, vaccinated, price, description, status,
                  view_count, created_at, updated_at)
SELECT gen_random_uuid(),
       t.id,
       NULL,
       'Perf Pet ' || g,
       CASE WHEN g % 2 = 0 THEN 'MALE' ELSE 'FEMALE' END,
       CURRENT_DATE - (g % 1000),
       5 + (g % 30),
       ARRAY['Đỏ', 'Trắng'],
       'SHORT',
       'GOOD',
       true,
       1000000 + (g % 500) * 50000,
       'perf data',
       'AVAILABLE',
       g % 5000,
       now() - (g || ' minutes')::interval,
       now()
FROM generate_series(1, 100000) g
CROSS JOIN LATERAL (SELECT id FROM pet_types ORDER BY name LIMIT 1) t;

-- 100.000 products
INSERT INTO products (id, name, brand, category, pet_type_id, price, stock_quantity,
                      sold_count, description, status, avg_rating, total_reviews,
                      view_count, created_at, updated_at)
SELECT gen_random_uuid(),
       'Perf Product ' || g,
       CASE g % 5 WHEN 0 THEN 'Royal Canin' WHEN 1 THEN 'Pedigree'
                  WHEN 2 THEN 'Whiskas' WHEN 3 THEN 'Catit' ELSE 'Petkit' END,
       CASE g % 5 WHEN 0 THEN 'FOOD' WHEN 1 THEN 'ACCESSORY'
                  WHEN 2 THEN 'CLOTHING' WHEN 3 THEN 'HOUSING' ELSE 'OTHER' END,
       (SELECT id FROM pet_types ORDER BY name LIMIT 1),
       50000 + (g % 1000) * 1000,
       100,
       g % 10000,
       'perf data',
       'AVAILABLE',
       round((3 + (g % 20) / 10.0)::numeric, 2),
       g % 500,
       g % 20000,
       now() - (g || ' minutes')::interval,
       now()
FROM generate_series(1, 100000) g;

ANALYZE pets;
ANALYZE products;
SQL
```

### 4.2. order_db

```bash
docker exec -i postgres psql -U postgres -d order_db <<'SQL'
-- 100.000 orders, user_id đánh dấu để dễ xoá sau này
INSERT INTO orders (id, user_id, subtotal_amount, discount_amount, shipping_fee,
                    total_amount, status, created_at, updated_at)
SELECT gen_random_uuid(),
       '00000000-0000-0000-0000-000000000000',
       100000, 0, 0, 100000,
       CASE g % 5 WHEN 0 THEN 'PENDING'
                  WHEN 1 THEN 'COMPLETED'
                  WHEN 2 THEN 'COMPLETED'
                  WHEN 3 THEN 'CANCELLED'
                  ELSE 'DELIVERED' END,
       now() - (g || ' minutes')::interval,
       now()
FROM generate_series(1, 100000) g;

-- 200.000 order_items
INSERT INTO order_items (id, order_id, item_type, item_id, item_name, unit_price,
                         quantity, subtotal_amount, created_at, updated_at)
SELECT gen_random_uuid(),
       o.id,
       CASE WHEN g % 2 = 0 THEN 'PET' ELSE 'PRODUCT' END,
       gen_random_uuid(),
       'Perf Item ' || g,
       100000, 1, 100000,
       o.created_at,
       o.created_at
FROM orders o
CROSS JOIN generate_series(1, 2) g
WHERE o.user_id = '00000000-0000-0000-0000-000000000000';

ANALYZE orders;
ANALYZE order_items;
SQL
```

### 4.3. payment_db

```bash
docker exec -i postgres psql -U postgres -d payment_db <<'SQL'
INSERT INTO payments (id, order_id, user_id, transaction_id, amount, payment_method,
                      status, created_at, updated_at)
SELECT gen_random_uuid(),
       gen_random_uuid(),
       '00000000-0000-0000-0000-000000000000',
       'PERF-' || g,
       100000 + (g % 1000) * 1000,
       CASE g % 3 WHEN 0 THEN 'VNPAY' WHEN 1 THEN 'COD' ELSE 'SEPAY' END,
       CASE g % 4 WHEN 0 THEN 'SUCCESS'
                  WHEN 1 THEN 'SUCCESS'
                  WHEN 2 THEN 'PENDING'
                  ELSE 'FAILED' END,
       now() - (g || ' minutes')::interval,
       now()
FROM generate_series(1, 100000) g;

ANALYZE payments;
SQL
```

### 4.4. user_db

```bash
docker exec -i postgres psql -U postgres -d user_db <<'SQL'
INSERT INTO users (id, keycloak_id, email, first_name, last_name, is_active, created_at, updated_at)
VALUES ('00000000-0000-0000-0000-000000000000',
        'perf-keycloak-id',
        'perf@example.com',
        'Perf', 'User', true, now(), now())
ON CONFLICT DO NOTHING;

INSERT INTO user_favorites (id, user_id, pet_id, created_at)
SELECT gen_random_uuid(),
       '00000000-0000-0000-0000-000000000000',
       gen_random_uuid(),
       now() - (g || ' minutes')::interval
FROM generate_series(1, 50000) g;

ANALYZE users;
ANALYZE user_favorites;
SQL
```

### 4.5. Dọn dữ liệu test (khi xong)

```bash
docker exec -i postgres psql -U postgres -d pet_db <<'SQL'
DELETE FROM reviews WHERE user_id = '00000000-0000-0000-0000-000000000000';
DELETE FROM pets WHERE name LIKE 'Perf Pet %';
DELETE FROM products WHERE name LIKE 'Perf Product %';
ANALYZE pets;
ANALYZE products;
SQL
```

```bash
docker exec -i postgres psql -U postgres -d order_db <<'SQL'
DELETE FROM order_items
WHERE order_id IN (SELECT id FROM orders WHERE user_id = '00000000-0000-0000-0000-000000000000');
DELETE FROM orders WHERE user_id = '00000000-0000-0000-0000-000000000000';
ANALYZE orders;
ANALYZE order_items;
SQL
```

```bash
docker exec -i postgres psql -U postgres -d payment_db <<'SQL'
DELETE FROM payments WHERE user_id = '00000000-0000-0000-0000-000000000000';
ANALYZE payments;
SQL
```

```bash
docker exec -i postgres psql -U postgres -d user_db <<'SQL'
DELETE FROM user_favorites WHERE user_id = '00000000-0000-0000-0000-000000000000';
DELETE FROM users WHERE id = '00000000-0000-0000-0000-000000000000';
ANALYZE users;
ANALYZE user_favorites;
SQL
```

---

## Bước 5 — Chạy service và tạo tải

### 5.1. Khởi động pet-service (để test API đọc)

```bash
cd /home/nguyen/Documents/Code/pet-zone
docker compose up -d pet-service
```

Đợi khoảng 30–60 giây rồi kiểm tra:

```bash
curl -s -o /dev/null -w "HTTP %{http_code}\n" "http://localhost:8082/public/pets?page=0&size=8"
```

**Kết quả mong đợi:** `HTTP 200`.

Nếu muốn chạy bằng Maven thay Docker, phải truyền đúng port `5433` (vì `application.yml` mặc định dùng 5432):

```bash
cd /home/nguyen/Documents/Code/pet-zone/pet-service
DB_URL='jdbc:postgresql://localhost:5433/pet_db?TimeZone=Asia/Ho_Chi_Minh' \
REDIS_HOST=localhost \
DB_USERNAME=postgres \
DB_PASSWORD=postgres \
./mvnw spring-boot:run
```

> Tương tự với service khác: order-service thêm `DB_URL=jdbc:postgresql://localhost:5433/order_db?...`, payment-service dùng `payment_db`, user-service dùng `user_db`.

### 5.2. Xoá thống kê cũ

```bash
docker exec postgres psql -U postgres -d pet_db -c "SELECT pg_stat_statements_reset();"
```

### 5.3. Tạo tải cho pet API

```bash
# Gọi tuần tự 300 request
for i in $(seq 1 300); do
  curl -s -o /dev/null "http://localhost:8082/public/pets/filter?minPrice=1000000&maxPrice=30000000&status=AVAILABLE&keyword=cho&page=$((i % 10))&size=8"
done

# Gọi song song 300 request (20 luồng)
seq 1 300 | xargs -P 20 -I{} curl -s -o /dev/null "http://localhost:8082/public/pets/filter?minPrice=1000000&maxPrice=30000000&status=AVAILABLE&keyword=cho&page={}&size=8"

# Top selling / top rated
for i in $(seq 1 100); do
  curl -s -o /dev/null "http://localhost:8082/public/products/top-selling?limit=10"
  curl -s -o /dev/null "http://localhost:8082/public/products/top-rated?limit=10"
done
```

### 5.4. Tạo tải cho API thống kê (cần API key)

```bash
cd /home/nguyen/Documents/Code/pet-zone
API_KEY=$(grep '^API_KEY=' .env | cut -d= -f2-)

for i in $(seq 1 50); do
  curl -s -o /dev/null -H "X-API-KEY: $API_KEY" \
    "http://localhost:8084/private/orders/statistics?startDate=2025-01-01&endDate=2026-12-31&topPetsLimit=10"
  curl -s -o /dev/null -H "X-API-KEY: $API_KEY" \
    "http://localhost:8085/private/payments/statistics?startDate=2025-01-01&endDate=2026-12-31"
done
```

> Nếu order-service/payment-service chưa chạy, bỏ qua 5.4; phần lớn query chậm nằm ở pet-service và SQL thống kê vẫn phân tích được trực tiếp trong DBeaver.

---

## Bước 6 — Tìm query chậm bằng `pg_stat_statements`

Mở DBeaver → connection `pet_db` → SQL Editor → chạy:

```sql
SELECT
  calls,
  round(mean_exec_time::numeric, 2) AS mean_ms,
  round(total_exec_time::numeric, 1) AS total_ms,
  rows,
  left(query, 300) AS query
FROM pg_stat_statements
WHERE dbid = (SELECT oid FROM pg_database WHERE datname = current_database())
  AND query NOT ILIKE '%pg_stat_statements%'
ORDER BY mean_exec_time DESC
LIMIT 20;
```

Lặp lại với `order_db`, `payment_db`, `user_db`.

**Cách đọc:**

- `mean_ms` cao → từng lần gọi chậm → ưu tiên index/query.
- `calls` cao + `total_ms` cao → gọi quá nhiều → ưu tiên cache/N+1.
- Cột `query` chứa `$1`, `$2`… Đó là prepared statement; khi đem EXPLAIN, thay `$1`, `$2` bằng giá trị thật.

### 6.1. Lấy query thật kèm giá trị tham số

Trong DBeaver, chạy trên `pet_db`:

```sql
SELECT query, calls, mean_exec_time
FROM pg_stat_statements
WHERE query ILIKE '%pets%'
ORDER BY mean_exec_time DESC
LIMIT 5;
```

Copy câu SQL, thay `$1` bằng `'AVAILABLE'`, `$2` bằng `1000000`, v.v. rồi làm Bước 7.

---

## Bước 7 — EXPLAIN từng API (copy SQL vào DBeaver)

> Luôn chạy `EXPLAIN (ANALYZE, BUFFERS)` **2 lần**. Lần 1 còn đọc disk, lần 2 đã cache. So sánh `shared hit` / `shared read`.
> Nếu gặp `Seq Scan` trên bảng nhỏ (dưới vài nghìn dòng) thì bình thường — planner chọn seq scan cho rẻ.

### 7.1. Pet filter — `GET /public/pets/filter`

Mở `pet_db`, chạy:

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT DISTINCT p.*
FROM pets p
LEFT JOIN pet_product_images i
       ON i.entity_id = p.id
      AND i.entity_type = 'PET'
WHERE p.price >= 1000000
  AND p.price <= 30000000
  AND p.status = 'AVAILABLE'
  AND lower(p.name) LIKE lower('%cho%')
ORDER BY p.created_at DESC
LIMIT 8 OFFSET 0;
```

**Trước khi thêm index**, dự kiến thấy:

```text
Seq Scan on pets  (cost=... rows=... width=...)
  Filter: ((price >= ...) AND (status = 'AVAILABLE'::text) AND (lower(name) ~~ ...))
  Rows Removed by Filter: ...
```

**Sau khi thêm index**, mong đợi một trong hai:

```text
Bitmap Index Scan on idx_pets_name_lower_trgm
Bitmap Heap Scan on pets
```
hoặc
```text
Index Scan using idx_pets_status_created on pets
```

### 7.2. Pet detail — `GET /public/pets/{id}`

Lấy 1 id thật:

```sql
SELECT id FROM pets WHERE status = 'AVAILABLE' LIMIT 1;
```

Thay `<PET_ID>` bằng id vừa lấy:

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT p.*, i.*, m.*
FROM pets p
LEFT JOIN pet_product_images i
       ON i.entity_id = p.id
      AND i.entity_type = 'PET'
LEFT JOIN pet_3d_models m
       ON m.pet_id = p.id
WHERE p.id = '<PET_ID>';
```

**Dấu hiệu tốt:** `Index Scan using pets_pkey`. Nếu chậm vì join ảnh/model, kiểm tra `idx_pet_product_images_entity` và `idx_pet_3d_models_pet_id` đã có (đã có trong migration).

### 7.3. Product filter — `GET /public/products/filter`

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT p.*
FROM products p
WHERE p.category = 'FOOD'
  AND p.price >= 50000
  AND p.price <= 500000
  AND p.status = 'AVAILABLE'
  AND (lower(p.name) LIKE lower('%royal%') OR lower(p.brand) LIKE lower('%royal%'))
ORDER BY p.created_at DESC
LIMIT 8 OFFSET 0;
```

**Dấu hiệu cần sửa:** `Seq Scan` + `Rows Removed by Filter` lớn. Index cần: `idx_products_name_lower_trgm`, `idx_products_brand_lower_trgm`, `idx_products_category_status_created`.

### 7.4. Product search — `GET /public/products/search`

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT p.*
FROM products p
WHERE p.name LIKE '%royal%' OR p.brand LIKE '%royal%'
ORDER BY p.created_at DESC
LIMIT 20 OFFSET 0;
```

**Dấu hiệu tốt:** `BitmapOr` + 2 `Bitmap Index Scan` trên `idx_products_name_trgm` và `idx_products_brand_trgm`.

### 7.5. Top selling — `GET /public/products/top-selling`

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT *
FROM products
WHERE status = 'AVAILABLE'
ORDER BY sold_count DESC
LIMIT 10;
```

**Trước:** `Seq Scan` + `Sort`. **Sau:** `Index Scan using idx_products_top_selling` (không còn Sort).

### 7.6. Top rated — `GET /public/products/top-rated`

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT *
FROM products
WHERE status = 'AVAILABLE'
ORDER BY avg_rating DESC, total_reviews DESC
LIMIT 10;
```

**Sau:** `Index Scan using idx_products_top_rated`.

### 7.7. Order theo user — `GET /public/order/user`

Mở `order_db`:

```sql
SELECT user_id, count(*)
FROM orders
GROUP BY user_id
ORDER BY count(*) DESC
LIMIT 1;
```

Thay `<USER_ID>`:

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT *
FROM orders
WHERE user_id = '<USER_ID>'
ORDER BY created_at DESC
LIMIT 20 OFFSET 0;
```

**Trước:** `Seq Scan` hoặc `Bitmap Index Scan` + `Sort`. **Sau:** `Index Scan using idx_orders_user_created`.

### 7.8. Order statistics — `GET /private/orders/statistics`

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT status, count(*) AS count
FROM orders
WHERE created_at >= '2025-01-01'
  AND created_at <= '2026-12-31'
GROUP BY status
ORDER BY count DESC;
```

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT oi.item_id AS pet_id,
       oi.item_name AS pet_name,
       SUM(oi.quantity) AS quantity_sold,
       SUM(oi.subtotal_amount) AS total_revenue
FROM order_items oi
JOIN orders o ON oi.order_id = o.id
WHERE o.status = 'COMPLETED'
  AND oi.item_type = 'PET'
  AND o.created_at >= '2025-01-01'
  AND o.created_at <= '2026-12-31'
GROUP BY oi.item_id, oi.item_name
ORDER BY quantity_sold DESC
LIMIT 10;
```

**Trước:** `Seq Scan` + `HashAggregate` + `Sort`. **Sau:** index scan trên `idx_orders_status_created_id` và `idx_order_items_type_item_order`.

### 7.9. Payment statistics — `GET /private/payments/statistics`

Mở `payment_db`:

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT COALESCE(SUM(amount), 0.0)
FROM payments
WHERE status = 'SUCCESS'
  AND created_at >= '2025-01-01'
  AND created_at <= '2026-12-31';
```

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT payment_method, count(*) AS count
FROM payments
WHERE created_at >= '2025-01-01'
  AND created_at <= '2026-12-31'
GROUP BY payment_method
ORDER BY count DESC;
```

**Sau:** `Index Only Scan using idx_payments_status_created_amount` cho query đầu.

### 7.10. User search — `GET /public/users` (search)

Mở `user_db`:

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT *
FROM users
WHERE lower(email) LIKE '%nguyen%'
   OR lower(first_name) LIKE '%nguyen%'
   OR lower(last_name) LIKE '%nguyen%'
ORDER BY created_at DESC
LIMIT 20 OFFSET 0;
```

**Trước:** `Seq Scan`. **Sau:** `BitmapOr` với 3 GIN index `*_lower_trgm`.

### 7.11. User favorites — `GET /public/users/{id}/favorites`

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT *
FROM user_favorites
WHERE user_id = '00000000-0000-0000-0000-000000000000'
ORDER BY created_at DESC;
```

**Sau:** `Index Scan using idx_user_favorites_user_created`.

---

## Bước 8 — Thêm index (copy nguyên block)

> `CREATE INDEX CONCURRENTLY` không chạy trong transaction. Dùng `docker exec` bên dưới để tránh lỗi của DBeaver.
> Trên dev có thể bỏ chữ `CONCURRENTLY` cho nhanh.
>
> **Cách nhanh (khuyến nghị):** đã có script gộp tất cả index + `ANALYZE` + in thống kê:
> ```bash
> cd /home/nguyen/Documents/Code/pet-zone
> CONFIRM=yes bash scripts/perf/apply-indexes.sh
> ```
> Nếu muốn chạy tay từng DB thì dùng các block dưới đây.

### 8.1. pet_db

```bash
docker exec -i postgres psql -U postgres -d pet_db <<'SQL'
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_pets_name_lower_trgm
  ON pets USING gin (lower(name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_name_lower_trgm
  ON products USING gin (lower(name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_brand_lower_trgm
  ON products USING gin (lower(brand) gin_trgm_ops);

-- Dùng composite (status, sort...) thay vì partial index:
-- query JPA truyền status dạng tham số, partial index WHERE status='AVAILABLE'
-- có thể không được dùng khi planner chọn generic plan.
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_top_selling
  ON products (status, sold_count DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_top_rated
  ON products (status, avg_rating DESC, total_reviews DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_status_created
  ON products (status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_category_status_created
  ON products (category, status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_pet_type_status_created
  ON products (pet_type_id, status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_pets_status_created
  ON pets (status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_reservations_status_expired
  ON reservations (status, expired_at);
SQL
```

### 8.2. order_db

```bash
docker exec -i postgres psql -U postgres -d order_db <<'SQL'
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_user_created
  ON orders (user_id, created_at DESC);

-- Một index đủ dùng cho cả thống kê và join (id ở cuối để index-only scan)
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_status_created_id
  ON orders (status, created_at, id);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_order_items_type_item_order
  ON order_items (item_type, item_id, order_id)
  INCLUDE (quantity, subtotal_amount);
SQL
```

### 8.3. payment_db

```bash
docker exec -i postgres psql -U postgres -d payment_db <<'SQL'
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_payments_status_created_amount
  ON payments (status, created_at)
  INCLUDE (amount);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_payments_method_created
  ON payments (payment_method, created_at);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_webhook_events_status_received
  ON webhook_events (processing_status, received_at);
SQL
```

### 8.4. user_db

```bash
docker exec -i postgres psql -U postgres -d user_db <<'SQL'
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_users_email_lower_trgm
  ON users USING gin (lower(email) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_users_first_name_lower_trgm
  ON users USING gin (lower(first_name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_users_last_name_lower_trgm
  ON users USING gin (lower(last_name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_user_favorites_user_created
  ON user_favorites (user_id, created_at DESC);
SQL
```

### 8.5. Cập nhật thống kê ngay sau khi tạo index

```bash
for db in pet_db order_db payment_db user_db; do
  echo "=== ANALYZE $db ==="
  docker exec postgres psql -U postgres -d "$db" -c "ANALYZE;"
done
```

### 8.6. Nếu muốn đưa index vào Liquibase (để deploy)

Tạo file mới, ví dụ `pet-service/src/main/resources/db/changelog/changes/011_add_performance_indexes.sql` (SQL thuần, **không** dùng header `--liquibase formatted sql`):

```sql
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_pets_name_lower_trgm
  ON pets USING gin (lower(name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_top_selling
  ON products (status, sold_count DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_top_rated
  ON products (status, avg_rating DESC, total_reviews DESC);
```

Thêm vào `db.changelog-master.yaml` (nhớ `runInTransaction: false`):

```yaml
  - changeSet:
      id: 011_add_performance_indexes
      author: petzone
      runInTransaction: false
      changes:
        - sqlFile:
            path: changes/011_add_performance_indexes.sql
            relativeToChangelogFile: true
```

> Vì dùng `sqlFile`, Liquibase không đọc `--rollback`. Khi cần rollback, chạy các lệnh `DROP INDEX` ở Bước 12.
> Làm tương tự cho `order-service`, `payment-service`, `user-service` với file `011_...` riêng của từng service.

---

## Bước 9 — Kiểm tra index có được dùng không

### 9.1. Xem index nào đã được quét

Chạy trên từng DB trong DBeaver:

```sql
SELECT
  relname AS table_name,
  indexrelname AS index_name,
  idx_scan,
  idx_tup_read,
  idx_tup_fetch,
  pg_size_pretty(pg_relation_size(indexrelid)) AS index_size
FROM pg_stat_user_indexes
WHERE schemaname = 'public'
ORDER BY idx_scan ASC, index_size DESC;
```

**Cách đọc:**

- Index mới phải có `idx_scan > 0` sau khi chạy tải lại.
- `idx_scan = 0` có thể do: query chưa đúng dạng, bảng nhỏ, hoặc chưa chạy tải. Chưa vội xoá.
- Index có `index_size` lớn mà `idx_scan = 0` → ứng viên xoá (sau 1–2 tuần quan sát).

### 9.2. Chạy lại EXPLAIN để so sánh

Quay lại các câu ở Bước 7, chạy lại. Ghi kết quả vào bảng:

| API | Trước (ms) | Sau index (ms) | Plan trước | Plan sau |
|---|---:|---:|---|---|
| `/public/pets/filter` | | | Seq Scan | Bitmap Index Scan |
| `/public/products/top-selling` | | | Seq Scan + Sort | Index Scan |
| `/public/order/user` | | | Seq Scan + Sort | Index Scan |
| `/private/orders/statistics` | | | Seq Scan | Index Scan |
| `/private/payments/statistics` | | | Seq Scan | Index Only Scan |

### 9.3. Đo p50/p95 bằng curl

Cách nhanh bằng script có sẵn:

```bash
cd /home/nguyen/Documents/Code/pet-zone
bash scripts/perf/measure-api.sh \
  'http://localhost:8082/public/pets/filter?minPrice=1000000&maxPrice=30000000&status=AVAILABLE&keyword=cho&page=0&size=8' \
  100
```

Hoặc chạy tay:

```bash
URL='http://localhost:8082/public/pets/filter?minPrice=1000000&maxPrice=30000000&status=AVAILABLE&keyword=cho&page=0&size=8'

for i in $(seq 1 100); do
  curl -s -o /dev/null -w '%{time_total}\n' "$URL"
done > /tmp/pet_times.txt

awk '{s+=$1} END {printf "avg = %.3f s\n", s/NR}' /tmp/pet_times.txt
sort -n /tmp/pet_times.txt | awk '{a[NR]=$1} END {printf "p50 = %.3f s, p95 = %.3f s, max = %.3f s\n", a[int(NR*0.5)], a[int(NR*0.95)], a[NR]}'
```

Làm tương tự trước và sau khi thêm index/cache, lưu 2 file để so sánh.

---

## Bước 10 — Redis cache cho pet-service (copy code)

> pet-service **đã có** `spring-boot-starter-data-redis` và `RedisConfig`, nhưng chưa cache gì. Làm theo thứ tự sau.

### 10.1. Sửa `RedisConfig` để serialize được `LocalDate/LocalDateTime`

Mở `pet-service/src/main/java/com/petstore/petservice/infra/config/RedisConfig.java`, thay toàn bộ file bằng:

```java
package com.petstore.petservice.infra.config;

import java.time.Duration;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

@Configuration
@EnableCaching
public class RedisConfig {

    private ObjectMapper cacheObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.activateDefaultTyping(
                mapper.getPolymorphicTypeValidator(),
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY);
        return mapper;
    }

    private RedisCacheConfiguration baseConfig(Duration ttl) {
        GenericJackson2JsonRedisSerializer serializer =
                new GenericJackson2JsonRedisSerializer(cacheObjectMapper());
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .serializeKeysWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(serializer))
                .disableCachingNullValues();
    }

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        GenericJackson2JsonRedisSerializer serializer =
                new GenericJackson2JsonRedisSerializer(cacheObjectMapper());
        template.setValueSerializer(serializer);
        template.setHashValueSerializer(serializer);
        template.afterPropertiesSet();
        return template;
    }

    @Bean
    public CacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(baseConfig(Duration.ofHours(1)))
                .withCacheConfiguration("pet:detail", baseConfig(Duration.ofMinutes(15)))
                .withCacheConfiguration("pet:list", baseConfig(Duration.ofMinutes(2)))
                .withCacheConfiguration("product:detail", baseConfig(Duration.ofMinutes(15)))
                .withCacheConfiguration("product:top-selling", baseConfig(Duration.ofMinutes(10)))
                .withCacheConfiguration("product:top-rated", baseConfig(Duration.ofMinutes(15)))
                .withCacheConfiguration("pet-types", baseConfig(Duration.ofHours(24)))
                .withCacheConfiguration("breeds", baseConfig(Duration.ofHours(24)))
                .build();
    }
}
```

### 10.2. Cache pet detail

Mở `PetServiceImpl.java`, thêm import:

```java
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
```

Sửa method `getById`:

```java
    @Override
    @Cacheable(value = "pet:detail", key = "#id")
    @Transactional(readOnly = true)
    public Pet getById(UUID id) {
        Pet pet = petRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pet not found with id: " + id));
        enrichPetWithBreedAndType(pet);
        return pet;
    }
```

Thêm evict cho các method ghi:

```java
    @Override
    @CacheEvict(value = {"pet:detail", "pet:list"}, allEntries = true)
    @Transactional
    public Pet create(Pet pet) { ... }

    @Override
    @CacheEvict(value = {"pet:detail", "pet:list"}, allEntries = true)
    @Transactional
    public Pet update(UUID id, Pet pet) { ... }

    @Override
    @CacheEvict(value = {"pet:detail", "pet:list"}, allEntries = true)
    @Transactional
    public void updateStatus(UUID id, PetStatus status) { ... }

    @Override
    @CacheEvict(value = {"pet:detail", "pet:list"}, allEntries = true)
    @Transactional
    public void delete(UUID id) { ... }
```

> **Không** thêm `@CacheEvict` cho `incrementViewCount`: mỗi lượt xem sẽ xoá cache, làm cache vô dụng. Chấp nhận `viewCount` trễ tối đa 15 phút.

### 10.3. Cache product detail + top lists

Mở `ProductServiceImpl.java`, thêm import:

```java
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
```

Sửa các method:

```java
    @Override
    @Cacheable(value = "product:detail", key = "#id")
    @Transactional(readOnly = true)
    public Product getProductById(UUID id) { ... }

    @Override
    @Cacheable(value = "product:top-selling", key = "#limit")
    @Transactional(readOnly = true)
    public List<Product> getTopSellingProducts(int limit) { ... }

    @Override
    @Cacheable(value = "product:top-rated", key = "#limit")
    @Transactional(readOnly = true)
    public List<Product> getTopRatedProducts(int limit) { ... }
```

Thêm evict cho các method ghi:

```java
    @CacheEvict(value = {"product:detail", "product:top-selling"}, allEntries = true)
    public Product createProduct(Product p) { ... }

    @CacheEvict(value = {"product:detail", "product:top-selling", "product:top-rated"}, allEntries = true)
    public Product updateProduct(UUID id, Product p) { ... }

    @CacheEvict(value = {"product:detail", "product:top-selling", "product:top-rated"}, allEntries = true)
    public void deleteProduct(UUID id) { ... }

    @CacheEvict(value = {"product:detail", "product:top-selling"}, allEntries = true)
    public Product updateStock(UUID id, Integer quantity) { ... }

    @CacheEvict(value = {"product:top-selling"}, allEntries = true)
    public Product incrementSoldCount(UUID id, Integer quantity) { ... }
```

> Đặt `@CacheEvict` **cùng** với `@Transactional` trên method (Spring sẽ evict sau khi method trả về). Nếu cần chắc chắn sau commit, xem mục 10.5.

### 10.4. Build lại và chạy pet-service

```bash
cd /home/nguyen/Documents/Code/pet-zone
docker compose up -d --build pet-service
```

Kiểm tra log không có lỗi Redis:

```bash
docker logs -f pet-service
```

### 10.5. (Tuỳ chọn) Evict sau khi transaction commit

Nếu thấy dữ liệu cache bị cũ do evict trước commit, thêm listener:

```java
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

@Component
public class CacheEvictionListener {

    private final CacheManager cacheManager;

    public CacheEvictionListener(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPetChanged(PetChangedEvent event) {
        var cache = cacheManager.getCache("pet:detail");
        if (cache != null) {
            cache.evict(event.petId());
        }
    }
}
```

### 10.6. Kiểm tra cache hoạt động

Gọi API 2 lần:

```bash
curl -s -o /dev/null "http://localhost:8082/public/pets?page=0&size=8"
curl -s -o /dev/null "http://localhost:8082/public/pets?page=0&size=8"
```

Xem key trong Redis:

```bash
redis-cli --scan --pattern 'pet:*'
redis-cli --scan --pattern 'product:*'
```

Xem TTL:

```bash
redis-cli TTL 'pet:detail:<PET_ID>'
```

**Kết quả mong đợi:** TTL dương (khoảng 900 giây với `pet:detail`).

Xem hit/miss:

```bash
redis-cli INFO stats | grep keyspace
```

**Kết quả mong đợi:** `keyspace_hits` tăng sau các lần gọi lặp.

> Không dùng `redis-cli FLUSHDB` vì Redis đang dùng chung cho rate-limit gateway và Redisson lock. Muốn xoá cache cụ thể:
> ```bash
> redis-cli --scan --pattern 'pet:*' | xargs -r redis-cli DEL
> redis-cli --scan --pattern 'product:*' | xargs -r redis-cli DEL
> ```

### 10.7. Đo lại API sau khi bật cache

```bash
URL='http://localhost:8082/public/pets/filter?minPrice=1000000&maxPrice=30000000&status=AVAILABLE&keyword=cho&page=0&size=8'

for i in $(seq 1 100); do
  curl -s -o /dev/null -w '%{time_total}\n' "$URL"
done > /tmp/pet_times_cached.txt

awk '{s+=$1} END {printf "avg = %.3f s\n", s/NR}' /tmp/pet_times_cached.txt
sort -n /tmp/pet_times_cached.txt | awk '{a[NR]=$1} END {printf "p50 = %.3f s, p95 = %.3f s, max = %.3f s\n", a[int(NR*0.5)], a[int(NR*0.95)], a[NR]}'
```

So sánh `/tmp/pet_times.txt` (trước) và `/tmp/pet_times_cached.txt` (sau).

---

## Bước 11 — Sửa 3 lỗi query nghiêm trọng (code)

### 11.1. Bỏ phân trang trong bộ nhớ ở `JpaPetRepository`

**Vấn đề:** `findByStatusWithImages` dùng `LEFT JOIN FETCH` collection + `Page` → Hibernate kéo toàn bộ kết quả rồi phân trang trong RAM.

Sửa `JpaPetRepository.java`, thêm 2 method:

```java
@Query("SELECT p.id FROM PetEntity p WHERE p.status = :status")
Page<UUID> findIdsByStatus(@Param("status") PetStatus status, Pageable pageable);

@Query("SELECT DISTINCT p FROM PetEntity p " +
       "LEFT JOIN FETCH p.images " +
       "LEFT JOIN FETCH p.model3d " +
       "WHERE p.id IN :ids")
List<PetEntity> findAllWithImagesByIdIn(@Param("ids") Collection<UUID> ids);
```

Sửa `PetServiceImpl.getByStatus`:

```java
@Override
@Transactional(readOnly = true)
public Page<Pet> getByStatus(PetStatus status, Pageable pageable) {
    Page<UUID> idPage = petRepository.findIdsByStatus(status, pageable);
    if (idPage.isEmpty()) {
        return Page.empty(pageable);
    }
    List<Pet> pets = petRepository.findAllWithImagesByIdIn(idPage.getContent());
    enrichPetsWithBreeds(pets);
    return new PageImpl<>(pets, pageable, idPage.getTotalElements());
}
```

> Ở tầng domain, khai báo `PetRepository` trả về `List<Pet>` (không phải `PetEntity`); `PetRepositoryImpl` gọi 2 method JPA ở trên rồi map entity → domain bằng `PetMapper`. Cần import `org.springframework.data.domain.PageImpl`.
>
> Nếu `getByStatus` hiện tại đang dùng `petRepository.findByStatus(...)` trả về domain, chỉ cần thay đúng 2 method mới; phần `enrichPetsWithBreeds` giữ nguyên.

### 11.2. Bỏ `(:param IS NULL OR ...)` trong statistics repositories

**Vấn đề:** prepared statement với `OR (:start IS NULL ...)` thường chọn generic plan → không dùng index `created_at`.

Sửa `OrderStatisticsRepositoryImpl.getOrderStatusDistribution`:

```java
@Override
public Map<String, Long> getOrderStatusDistribution(LocalDate startDate, LocalDate endDate) {
    StringBuilder sql = new StringBuilder("""
            SELECT status, COUNT(*) AS count
            FROM orders
            WHERE 1 = 1
            """);
    MapSqlParameterSource params = new MapSqlParameterSource();
    if (startDate != null) {
        sql.append(" AND created_at >= :startDate");
        params.addValue("startDate", startDate, java.sql.Types.DATE);
    }
    if (endDate != null) {
        sql.append(" AND created_at <= :endDate");
        params.addValue("endDate", endDate, java.sql.Types.DATE);
    }
    sql.append(" GROUP BY status ORDER BY count DESC");

    List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(sql.toString(), params);
    Map<String, Long> distribution = new HashMap<>();
    for (Map<String, Object> row : rows) {
        distribution.put((String) row.get("status"),
                ((Number) row.get("count")).longValue());
    }
    return distribution;
}
```

Làm tương tự cho `countOrdersByStatusAndDateRange`, `getTopSellingPets`, `PaymentStatisticsRepositoryImpl`, `UserStatisticsRepositoryImpl`.

### 11.3. Bỏ N+1 HTTP ở `StatisticsServiceImpl.getTopSellingPets`

**Vấn đề:** gọi `petClient.getPetStatistics(1)` bên trong vòng lặp từng pet.

Cách sửa nhanh: gọi 1 lần trước vòng lặp, tạo map:

```java
Map<String, PetClient.TopPetDTO> petMap = new HashMap<>();
try {
    PetClient.PetStatisticDTO allPets = petClient.getPetStatistics(1000);
    if (allPets != null && allPets.topViewedPets() != null) {
        for (PetClient.TopPetDTO p : allPets.topViewedPets()) {
            petMap.put(p.id(), p);
        }
    }
} catch (Exception e) {
    log.warn("Failed to fetch pet details", e);
}

// Trong vòng lặp:
PetClient.TopPetDTO p = petMap.get(pet.petId());
String imageUrl = p != null && p.imageUrl() != null ? p.imageUrl() : "";
Double price = p != null && p.price() != null ? p.price() : 0.0;
```

Cách đúng lâu dài: thêm endpoint batch `POST /private/pets/batch` nhận `List<UUID>`.

---

## Bước 12 — Rollback khi cần

### 12.1. Xoá index vừa tạo

```bash
docker exec -i postgres psql -U postgres -d pet_db <<'SQL'
DROP INDEX CONCURRENTLY IF EXISTS idx_pets_name_lower_trgm;
DROP INDEX CONCURRENTLY IF EXISTS idx_products_name_lower_trgm;
DROP INDEX CONCURRENTLY IF EXISTS idx_products_brand_lower_trgm;
DROP INDEX CONCURRENTLY IF EXISTS idx_products_top_selling;
DROP INDEX CONCURRENTLY IF EXISTS idx_products_top_rated;
DROP INDEX CONCURRENTLY IF EXISTS idx_products_status_created;
DROP INDEX CONCURRENTLY IF EXISTS idx_products_category_status_created;
DROP INDEX CONCURRENTLY IF EXISTS idx_products_pet_type_status_created;
DROP INDEX CONCURRENTLY IF EXISTS idx_pets_status_created;
SQL
```

```bash
docker exec -i postgres psql -U postgres -d order_db <<'SQL'
DROP INDEX CONCURRENTLY IF EXISTS idx_orders_user_created;
DROP INDEX CONCURRENTLY IF EXISTS idx_orders_status_created_id;
DROP INDEX CONCURRENTLY IF EXISTS idx_order_items_type_item_order;
SQL
```

```bash
docker exec -i postgres psql -U postgres -d payment_db <<'SQL'
DROP INDEX CONCURRENTLY IF EXISTS idx_payments_status_created_amount;
DROP INDEX CONCURRENTLY IF EXISTS idx_payments_method_created;
DROP INDEX CONCURRENTLY IF EXISTS idx_webhook_events_status_received;
SQL
```

```bash
docker exec -i postgres psql -U postgres -d user_db <<'SQL'
DROP INDEX CONCURRENTLY IF EXISTS idx_users_email_lower_trgm;
DROP INDEX CONCURRENTLY IF EXISTS idx_users_first_name_lower_trgm;
DROP INDEX CONCURRENTLY IF EXISTS idx_users_last_name_lower_trgm;
DROP INDEX CONCURRENTLY IF EXISTS idx_user_favorites_user_created;
SQL
```

### 12.2. Xoá cache

```bash
redis-cli --scan --pattern 'pet:*' | xargs -r redis-cli DEL
redis-cli --scan --pattern 'product:*' | xargs -r redis-cli DEL
redis-cli --scan --pattern 'breeds*' | xargs -r redis-cli DEL
```

### 12.3. Tắt pg_stat_statements (nếu cần)

Xoá block `command` trong service `postgres` của `docker-compose.yml`, rồi:

```bash
docker compose up -d --force-recreate postgres
```

---

## Checklist cuối cùng

- [ ] Bước 1: postgres + redis chạy, `pg_isready` OK.
- [ ] Bước 2: DBeaver kết nối được 4 DB qua port `5433`.
- [ ] Bước 3: `SHOW shared_preload_libraries` ra `pg_stat_statements`.
- [ ] Bước 4: có dữ liệu test (nếu cần EXPLAIN thực tế).
- [ ] Bước 5: pet-service trả `HTTP 200`.
- [ ] Bước 6: `pg_stat_statements` có query, biết query nào `mean_ms` cao nhất.
- [ ] Bước 7: đã chạy EXPLAIN trước khi sửa, lưu plan.
- [ ] Bước 8: đã tạo index, `ANALYZE` xong.
- [ ] Bước 9: `idx_scan > 0`, p95 giảm.
- [ ] Bước 10: cache pet/product hoạt động, `keyspace_hits` tăng.
- [ ] Bước 11: đã sửa 3 lỗi query (nếu muốn tối ưu sâu).
- [ ] Bước 12: biết cách rollback.
