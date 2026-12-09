# Kế hoạch phân tích & tối ưu hiệu năng PostgreSQL cho PetZone

Tài liệu này gồm 2 phần:

1. Cách dùng **EXPLAIN / EXPLAIN ANALYZE** trong **DBeaver** để tìm đúng nguyên nhân chậm cho từng API.
2. Kế hoạch cụ thể **thêm index** và **Redis cache** cho các truy vấn high-latency của dự án (pet-service, order-service, payment-service, user-service, statistics-service).

---

## 1. Dùng EXPLAIN trong DBeaver

### 1.1. Ba chế độ cần phân biệt

| Lệnh | Có chạy query thật? | Dùng khi nào |
|---|---|---|
| `EXPLAIN <query>` | Không | Xem **kế hoạch ước lượng**. Nhanh, an toàn cho query ghi. |
| `EXPLAIN ANALYZE <query>` | Có | Xem **thời gian + số rows thật**. Chỉ dùng cho SELECT trên môi trường dev/staging. |
| `EXPLAIN (ANALYZE, BUFFERS, VERBOSE, SETTINGS) <query>` | Có | Chế độ đầy đủ nhất: thời gian, I/O buffer, thông tin cột, cấu hình ảnh hưởng plan. |

Trong DBeaver:

- Mở SQL Editor → viết query → bấm nút **Explain execution plan** trên toolbar (hoặc `Ctrl+Shift+E`).
- Kết quả mở ở tab **Execution Plan** (xem dạng cây hoặc visual). Bấm từng node để xem chi tiết.
- Nút Explain mặc định chỉ là **ước lượng**. Muốn có số liệu thật, hãy chạy tay:

```sql
EXPLAIN (ANALYZE, BUFFERS, VERBOSE)
SELECT ...
```

- Với query ghi (`UPDATE`, `DELETE`, `INSERT`), luôn bọc transaction và rollback:

```sql
BEGIN;
EXPLAIN (ANALYZE, BUFFERS)
UPDATE pets SET view_count = view_count + 1 WHERE id = '...';
ROLLBACK;
```

> Lưu ý: DBeaver có thể giữ transaction mở. Sau khi xem plan, kiểm tra connection không bị treo ở trạng thái `idle in transaction`.

### 1.2. Với query có tham số (JPQL/JPA)

Các repository dùng `:param` nên PostgreSQL nhận **prepared statement**. Plan có thể là **generic plan** (khác với custom plan lúc chạy thật). Cách lấy đúng:

**Cách A — lấy SQL thật từ app:**

```yaml
# application-dev.yml tạm thời
spring:
  jpa:
    show-sql: true
logging:
  level:
    org.hibernate.SQL: DEBUG
    org.hibernate.orm.jdbc.bind: TRACE   # in giá trị tham số
```

Copy câu SQL + thay `?` bằng giá trị thật rồi EXPLAIN trong DBeaver.

**Cách B — dùng pg_stat_statements** (khuyến nghị, xem mục 2): lấy `query` và `mean_exec_time` thật từ production/staging.

**Cách C — ép custom plan khi test:**

```sql
SET plan_cache_mode = force_custom_plan;
EXPLAIN (ANALYZE, BUFFERS) SELECT ...;
RESET plan_cache_mode;
```

### 1.3. Cách đọc Execution Plan

Đọc từ **node sâu nhất (thực thi trước) đi lên**. Các dấu hiệu cần soi:

| Dấu hiệu trong plan | Ý nghĩa | Hành động |
|---|---|---|
| `Seq Scan` + `Rows Removed by Filter` lớn | Quét toàn bảng rồi lọc | Thiếu index đúng cột / index không dùng được (hàm, kiểu dữ liệu) |
| `Index Scan` nhưng `Heap Fetches` cao | Index cũ, bảng chưa vacuum | `VACUUM (ANALYZE)` bảng |
| `actual rows` lệch rất xa `rows` ước lượng | Thống kê cũ | `ANALYZE <table>`; cân nhắc `ALTER TABLE ... ALTER COLUMN ... SET STATISTICS` |
| `Sort Method: external merge Disk` | Sort tràn disk | Tăng `work_mem` cho session/role, hoặc thêm index đúng thứ tự sort |
| `Nested Loop` với outer rows lớn | Join thiếu index phía trong | Thêm index cho cột join của bảng inner |
| `Buffers: shared read` cao | Đọc disk | Index/covering index, tăng cache, giảm rows |
| `Rows Removed by Join Filter` cao | Join sai thứ tự/thiếu điều kiện | Viết lại query hoặc thêm index |

Mẹo: chạy lại 2 lần. Lần 1 còn đọc disk, lần 2 đã nằm trong `shared buffers`. So sánh `shared hit` và `shared read` để biết vấn đề I/O hay CPU.

### 1.4. Workflow 6 bước cho mỗi API

1. **Đo**: gọi API, ghi lại p50/p95/p99 (Postman/k6/Gatling hoặc log).
2. **Lấy SQL thật** của API đó (mục 1.2).
3. **EXPLAIN (ANALYZE, BUFFERS)** trên staging với dữ liệu tương đương production.
4. **Xác định node chậm** (theo `actual time`, không chỉ theo %).
5. **Sửa**: index / viết lại query / bỏ N+1 / cache.
6. **Đo lại** cùng điều kiện, ghi before/after.

---

## 2. Tìm query chậm toàn hệ thống

### 2.1. Bật pg_stat_statements (PostgreSQL trong Docker)

Sửa service `postgres` trong `docker-compose.yml`:

```yaml
postgres:
  image: postgres:16-alpine
  command:
    - "postgres"
    - "-c"
    - "shared_preload_libraries=pg_stat_statements"
    - "-c"
    - "pg_stat_statements.track=all"
    - "-c"
    - "log_min_duration_statement=200ms"
```

Khởi động lại postgres, rồi mỗi database chạy:

```sql
CREATE EXTENSION IF NOT EXISTS pg_stat_statements;
```

Truy vấn “top query chậm” (chạy trên từng DB: `pet_db`, `order_db`, `payment_db`, `user_db`):

```sql
SELECT
  round(total_exec_time::numeric, 1)   AS total_ms,
  round(mean_exec_time::numeric, 2)    AS mean_ms,
  calls,
  rows,
  round((shared_blks_read * 8 / 1024.0)::numeric, 1) AS read_mb,
  query
FROM pg_stat_statements
WHERE query NOT ILIKE '%pg_stat_statements%'
ORDER BY total_exec_time DESC
LIMIT 20;
```

Sắp theo `mean_exec_time DESC` để tìm query “một lần đã chậm”, sắp theo `total_exec_time DESC` để tìm query “chậm vì gọi nhiều”.

### 2.2. Log query chậm

`log_min_duration_statement=200ms` ở trên sẽ ghi mọi query > 200ms vào log container:

```bash
docker logs -f postgres
```

### 2.3. Phía ứng dụng

- Bật Micrometer + `spring-boot-starter-actuator` để có `http.server.requests` p95/p99 theo URI.
- Có thể dùng `datasource-proxy` hoặc `p6spy` ở dev để log SQL kèm thời gian và bind params.

---

## 3. Bản đồ API → database → rủi ro hiện tại

| API | Service / DB | Query chính | Rủi ro |
|---|---|---|---|
| `GET /public/pets/filter` | pet-service / `pet_db` | `findWithFilters` lọc price/status/keyword `LOWER(name) LIKE '%..%'` | Index trigram hiện tại là `gin(name)` nên **không dùng được cho `LOWER(name)`**; filter động dễ ra generic plan |
| `GET /public/pets/{id}` | pet-service | `findByIdWithImagesAndModel` | Nhiều bảng join; nên cache |
| `GET /public/pets/status/{status}` | pet-service | `findByStatusWithImages` + `Pageable` | `JOIN FETCH` collection + phân trang → **Hibernate phân trang trong bộ nhớ** |
| `GET /public/products/filter` | pet-service | `findWithFilters` `LOWER(name/brand) LIKE` | Như pets; thiếu expression trigram index |
| `GET /public/products/search` | pet-service | `name LIKE %..% OR brand LIKE %..%` | Có thể dùng BitmapOr 2 GIN index, nhưng cần kiểm tra |
| `GET /public/products/top-selling` | pet-service | `status = ? ORDER BY sold_count DESC` | Index rời `status` + `sold_count` không tối ưu sort |
| `GET /public/products/top-rated` | pet-service | `status = ? ORDER BY avg_rating DESC, total_reviews DESC` | Thiếu composite index |
| `GET /public/order/user` | order-service / `order_db` | `findByUserId` + sort `created_at DESC` | Thiếu `(user_id, created_at DESC)` |
| `GET /private/orders/statistics` | order-service | `COUNT`/`GROUP BY status` theo `created_at` | `OR (:start IS NULL ...)` làm mất index; COUNT toàn bảng |
| `GET /private/payments/statistics` | payment-service / `payment_db` | `SUM(amount) WHERE status='SUCCESS'` theo ngày | Thiếu composite/covering `(status, created_at) INCLUDE (amount)` |
| `GET /private/users` (search) | user-service / `user_db` | `LOWER(email/first/last) LIKE '%..%'` | Chưa bật `pg_trgm`, không có index |
| `GET /public/users/{id}/favorites` | user-service | `findByUserIdOrderByCreatedAtDesc` | Thiếu `(user_id, created_at DESC)` |
| `GET /statistics/dashboard` | statistics-service | Gọi HTTP song song tới 4 service | Không chậm do SQL mà do **N+1 HTTP** ở top pets; đã có cache 10 phút |

---

## 4. Kế hoạch index (ưu tiên theo mức tác động)

> Quy tắc: mỗi index phải chứng minh được bằng EXPLAIN trước/sau. Không thêm index “cho chắc”.
> Với bảng lớn, dùng `CREATE INDEX CONCURRENTLY`. Liquibase mặc định chạy trong transaction nên cần `runInTransaction="false"` (file changeset riêng).

### P0 — pet_db (ảnh hưởng trang chủ/client nhiều nhất)

```sql
-- 1) Sửa đúng loại index cho tìm kiếm không phân biệt hoa/thường
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_pets_name_lower_trgm
  ON pets USING gin (lower(name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_name_lower_trgm
  ON products USING gin (lower(name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_brand_lower_trgm
  ON products USING gin (lower(brand) gin_trgm_ops);

-- 2) Top-selling / top-rated: composite (status, sort) để dùng được cả khi status là tham số
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_top_selling
  ON products (status, sold_count DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_top_rated
  ON products (status, avg_rating DESC, total_reviews DESC);

-- 3) Các tổ hợp filter + sort phổ biến, tránh sort sau khi lọc
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_status_created
  ON products (status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_category_status_created
  ON products (category, status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_products_pet_type_status_created
  ON products (pet_type_id, status, created_at DESC);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_pets_status_created
  ON pets (status, created_at DESC);

-- 4) Reservation hết hạn (worker quét định kỳ)
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_reservations_status_expired
  ON reservations (status, expired_at);
```

Ghi chú: `idx_reservations_status_expired` đã có trong migration `010`; kiểm tra `pg_indexes` trước khi tạo lại.

### P0 — order_db

```sql
-- Danh sách đơn của 1 user, sort mới nhất
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_user_created
  ON orders (user_id, created_at DESC);

-- Worker timeout: status + created_at
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_status_created
  ON orders (status, created_at);

-- Thống kê top-selling pets: join + group
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_order_items_type_item_order
  ON order_items (item_type, item_id, order_id)
  INCLUDE (quantity, subtotal_amount);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_status_created_id
  ON orders (status, created_at, id);
```

### P0 — payment_db

```sql
-- Doanh thu theo trạng thái + khoảng ngày, covering cột amount
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_payments_status_created_amount
  ON payments (status, created_at)
  INCLUDE (amount);

-- Phân bố phương thức thanh toán theo ngày
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_payments_method_created
  ON payments (payment_method, created_at);

-- Webhook inbox xử lý theo trạng thái
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_webhook_events_status_received
  ON webhook_events (processing_status, received_at);
```

`idx_payments_status` và `idx_payments_created_at` cũ có thể trở nên dư thừa sau khi có composite. Kiểm tra bằng:

```sql
SELECT indexrelname, idx_scan
FROM pg_stat_user_indexes
WHERE relname = 'payments'
ORDER BY idx_scan;
```

Index có `idx_scan = 0` sau một thời gian quan sát mới cân nhắc drop.

### P1 — user_db

```sql
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Search user không phân biệt hoa/thường
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_users_email_lower_trgm
  ON users USING gin (lower(email) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_users_first_name_lower_trgm
  ON users USING gin (lower(first_name) gin_trgm_ops);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_users_last_name_lower_trgm
  ON users USING gin (lower(last_name) gin_trgm_ops);

-- Favorites sort mới nhất
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_user_favorites_user_created
  ON user_favorites (user_id, created_at DESC);
```

### P1 — order_db / payment_db outbox

Đã có `idx_*_outbox_poller` partial đúng nhu cầu. Chỉ cần kiểm tra `idx_scan` và bloat định kỳ, không thêm.

### P2 — dọn index dư thừa (sau khi đo)

Các index sau có khả năng dư vì đã có unique index tương đương:

- `idx_users_email` (unique constraint `email` đã tạo index riêng)
- `idx_users_keycloak_id` (unique constraint `keycloak_id`)
- `idx_payments_transaction_id` (unique constraint `transaction_id`)

Chỉ drop sau khi xác nhận `idx_scan` thấp và không có query phụ thuộc. Ưu tiên thấp.

### Cách thêm vào Liquibase

Tạo changeset mới, ví dụ `pet-service/src/main/resources/db/changelog/changes/011_add_performance_indexes.sql`:

```sql
--liquibase formatted sql

--changeset petzone:011-perf-indexes runInTransaction:false
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_pets_name_lower_trgm
  ON pets USING gin (lower(name) gin_trgm_ops);
--rollback DROP INDEX CONCURRENTLY IF EXISTS idx_pets_name_lower_trgm;
```

Lưu ý: `CREATE INDEX CONCURRENTLY` **không được** chạy trong transaction; nếu Liquibase báo lỗi, tách mỗi index thành một changeset `runInTransaction:false`.

---

## 5. Sửa query trước khi tối ưu index

Index không cứu được query viết sai. Các điểm cần sửa trong code hiện tại:

### 5.1. Bỏ phân trang trong bộ nhớ do `JOIN FETCH` + `Pageable`

`JpaPetRepository.findByStatusWithImages` và `findByIdWithImagesAndModel` fetch collection (`images`, `model3d`) kèm `Page`. Hibernate sẽ:

- Lấy **toàn bộ** kết quả khớp,
- `DISTINCT` trong bộ nhớ,
- Rồi mới cắt trang.

Cách sửa: **2 bước**.

```java
// Bước 1: chỉ lấy ID theo trang (không fetch collection)
@Query("SELECT p.id FROM PetEntity p WHERE p.status = :status")
Page<UUID> findIdsByStatus(@Param("status") PetStatus status, Pageable pageable);

// Bước 2: fetch đầy đủ theo danh sách ID
@Query("SELECT DISTINCT p FROM PetEntity p " +
       "LEFT JOIN FETCH p.images " +
       "LEFT JOIN FETCH p.model3d " +
       "WHERE p.id IN :ids")
List<PetEntity> findAllWithImagesByIdIn(@Param("ids") Collection<UUID> ids);
```

Service ghép lại thành `Page<Pet>` theo đúng thứ tự ID. Cách này giữ được phân trang ở DB và tránh kéo cả bảng.

### 5.2. Loại bỏ predicate `(:param IS NULL OR ...)` trong query thống kê

Các query trong `*StatisticsRepositoryImpl` dùng:

```sql
WHERE (CAST(:startDate AS DATE) IS NULL OR created_at >= CAST(:startDate AS DATE))
```

Với prepared statement, PostgreSQL thường chọn generic plan và **không dùng index trên `created_at`**. Sửa bằng cách build SQL động trong Java: chỉ thêm điều kiện ngày khi tham số khác null.

```java
StringBuilder sql = new StringBuilder("... WHERE 1=1");
if (startDate != null) sql.append(" AND created_at >= :startDate");
if (endDate != null)   sql.append(" AND created_at <= :endDate");
```

Áp dụng cho `OrderStatisticsRepositoryImpl`, `PaymentStatisticsRepositoryImpl`, `UserStatisticsRepositoryImpl`.

### 5.3. N+1 HTTP ở statistics-service

`StatisticsServiceImpl.getTopSellingPets` gọi `petClient.getPetStatistics(1)` **bên trong vòng lặp** từng pet. Sửa:

- Thêm endpoint batch `POST /private/pets/batch` nhận danh sách ID, hoặc
- Gọi một lần lấy map `petId → {imageUrl, price}` rồi tra cứu.

### 5.4. Pagination bằng `COUNT(*)`

`Page<T>` của Spring luôn chạy thêm `COUNT(*)`. Với bảng lớn (`orders`, `payments`, `pets`) có thể dùng:

- Keyset/cursor pagination cho danh sách “xem thêm”.
- Hoặc ước lượng count (`EXPLAIN` / `pg_class.reltuples`) cho dashboard, không cần chính xác tuyệt đối.

### 5.5. Đảm bảo thống kê được cập nhật

Sau khi thêm index hoặc thay đổi dữ liệu lớn:

```sql
ANALYZE pets;
ANALYZE products;
ANALYZE orders;
ANALYZE payments;
ANALYZE users;
```

Có thể bật autovacuum (mặc định đã bật) và theo dõi bloat.

---

## 6. Kế hoạch Redis cache

### 6.1. Nguyên tắc

- **Chỉ cache dữ liệu đọc nhiều, ghi ít.** Không cache tồn kho, trạng thái đơn, kết quả thanh toán.
- **TTL ngắn cho dữ liệu biến động**, dài cho dữ liệu gần như tĩnh.
- **Evict sau khi commit**, không evict trước/sau trong cùng transaction.
- **Key có version + tham số chuẩn hoá** (tránh nổ key).
- **Chống stampede**: `@Cacheable(sync = true)` cho key nóng + TTL jitter.
- **Không cache null** (`disableCachingNullValues` đã bật) để tránh cache penetration nhầm; với dữ liệu “không tồn tại” phổ biến, cache một sentinel ngắn hạn.

### 6.2. pet-service (đã có `spring-boot-starter-data-redis` + `RedisConfig`)

Hiện tại `RedisConfig` đã khai báo cache `breeds` (24h) nhưng **chưa có `@Cacheable` nào dùng tới**. Bổ sung:

| Cache name | Key | TTL | Evict khi |
|---|---|---|---|
| `pet:detail` | `#petId` | 15 phút | update pet, đổi status, xoá |
| `pet:list` | hash của `(minPrice,maxPrice,status,keyword,page,size,sortBy,sortDir)` | 60–120 giây | tạo/sửa/xoá pet |
| `product:detail` | `#productId` | 15 phút | update product, đổi status |
| `product:top-selling` | `#limit` | 10 phút | đơn hoàn tất / cập nhật `sold_count` |
| `product:top-rated` | `#limit` | 15 phút | có review mới / cập nhật rating |
| `pet-types:all` | `'all'` | 24 giờ | admin sửa pet type |
| `breeds:all` / `breeds:by-type` | `#typeId` | 24 giờ | admin sửa breed |

Ví dụ:

```java
@Cacheable(value = "pet:detail", key = "#petId", sync = true)
public Pet getById(UUID petId) { ... }

@CacheEvict(value = {"pet:detail", "pet:list"}, allEntries = true)
public Pet updatePet(Pet pet) { ... }
```

`pet:list` có cardinality cao (nhiều tổ hợp filter). Nếu lưu lượng lớn, ưu tiên cache `pet:detail` + `product:top-*` trước; chỉ cache list khi đo thấy lặp key.

**Lưu ý `incrementViewCount`:** đây là write liên tục. Không nên evict `pet:detail` mỗi lần xem. Tách `viewCount` khỏi cache detail, hoặc cache detail TTL ngắn và chấp nhận số view trễ.

Cấu hình TTL trong `RedisConfig`:

```java
RedisCacheConfiguration petDetail = config.entryTtl(Duration.ofMinutes(15));
RedisCacheConfiguration petList   = config.entryTtl(Duration.ofMinutes(2));
return RedisCacheManager.builder(connectionFactory)
    .cacheDefaults(config) // 1 giờ
    .withCacheConfiguration("pet:detail", petDetail)
    .withCacheConfiguration("pet:list", petList)
    .withCacheConfiguration("product:top-selling", config.entryTtl(Duration.ofMinutes(10)))
    .build();
```

### 6.3. user-service

Hiện `docker-compose.yml` có `REDIS_HOST` cho user-service nhưng **pom.xml chưa có dependency Redis và chưa có `RedisConfig`**. Nếu muốn cache:

1. Thêm `spring-boot-starter-data-redis`.
2. Tạo `RedisConfig` tương tự pet-service (nhớ `JavaTimeModule` nếu cache object có `LocalDateTime`).
3. Cache:
   - `user:profile:{userId}` TTL 10–15 phút, evict khi update profile/avatar.
   - `user:search:{keyword}:{page}:{size}` TTL 60 giây (hoặc bỏ, vì search ít lặp).
   - `user:favorites:{userId}` TTL 5 phút, evict khi thêm/xoá favorite.

Nếu chưa muốn thêm hạ tầng, có thể bỏ `REDIS_HOST` khỏi user-service để tránh cấu hình thừa.

### 6.4. order-service / payment-service

Hai service này dùng Redis cho Redisson lock/delay queue, **không nên cache trạng thái giao dịch**. Chỉ cân nhắc:

- Cache read-only ngắn hạn cho `GET /private/orders/{id}` nếu bị gọi lặp nhiều (TTL 30–60 giây, evict khi đổi status).
- Tuyệt đối không cache kết quả check stock/trạng thái thanh toán.

### 6.5. statistics-service

Đã có `@Cacheable` cho dashboard/revenue/order/top/sales/payment. Việc cần làm:

- Sửa N+1 HTTP ở mục 5.3.
- Thêm TTL riêng cho `top:products` (hiện dùng default 10 phút; đặt 15 phút như `top:pets`).
- Cân nhắc **cache warming** sau khi service khởi động hoặc theo cron 5 phút, tránh request đầu tiên bị chậm.

### 6.6. Đồng bộ cache (quan trọng)

Dùng `@TransactionalEventListener(phase = AFTER_COMMIT)` hoặc gọi evict sau khi transaction commit:

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void onPetUpdated(PetUpdatedEvent event) {
    cacheManager.getCache("pet:detail").evict(event.petId());
}
```

Tránh `@CacheEvict` trực tiếp trong method `@Transactional` vì có thể evict trước khi commit, dẫn tới cache lại dữ liệu cũ.

### 6.7. Serialization

`GenericJackson2JsonRedisSerializer` cần:

- `JavaTimeModule` cho `LocalDateTime`/`Instant`.
- `activateDefaultTyping(...)` nếu cache interface/abstract (statistics-service đang dùng).
- Tránh cache `Page<T>` trực tiếp nếu `PageImpl` không có default constructor — cache `List` + metadata, hoặc cấu hình module cho `PageImpl`.

---

## 7. Đo lường & nghiệm thu

### 7.1. Bảng before/after (điền khi làm)

Kết quả đo thật được lưu tại [`docs/BENCHMARK_RESULTS.md`](./BENCHMARK_RESULTS.md).
Quy trình chạy k6 + Prometheus nằm trong
[`docs/OBSERVABILITY_AND_LOAD_TEST.md`](./OBSERVABILITY_AND_LOAD_TEST.md).

| API | Trước (p95) | Sau index | Sau cache | Query plan thay đổi |
|---|---|---|---|---|
| `GET /public/pets/{id}` | | | | (cache, không đổi plan) |
| `GET /public/pets/filter` | | | | Seq Scan → Bitmap Index Scan |
| `GET /public/products/top-selling` | | | | Sort → Index Scan |
| `GET /public/order/user` | | | | Sort → Index Scan |
| `GET /private/orders/statistics` | | | | Seq Scan → Index Only Scan |
| `GET /private/payments/statistics` | | | | Seq Scan → Index Only Scan |
| `GET /statistics/dashboard` | | | | N+1 HTTP → 1 call |

### 7.2. Kiểm tra index có được dùng không

```sql
SELECT
  schemaname, relname, indexrelname, idx_scan, idx_tup_read, idx_tup_fetch
FROM pg_stat_user_indexes
ORDER BY idx_scan ASC;
```

Index mới phải có `idx_scan > 0` sau khi chạy tải. Nếu bằng 0:

- Query chưa đúng dạng index hỗ trợ (hàm, kiểu, collation).
- Hoặc planner thấy seq scan rẻ hơn (bảng nhỏ) — chấp nhận được.
- Kiểm tra bằng `EXPLAIN` với `enable_seqscan = off` để xác nhận index có thể dùng.

### 7.3. Kiểm tra cache

```bash
redis-cli INFO stats | grep keyspace
redis-cli --scan --pattern 'pet:*' | head
redis-cli TTL 'pet:detail:<uuid>'
```

Theo dõi `keyspace_hits / (keyspace_hits + keyspace_misses)` > 70% với các cache đọc nhiều.

### 7.4. Rollout đề xuất

1. **Tuần 1**: bật `pg_stat_statements` + log slow query; lập baseline cho 8 endpoint chính.
2. **Tuần 2**: sửa query (mục 5), thêm index P0 trên staging, đo lại bằng EXPLAIN.
3. **Tuần 3**: deploy index P0 lên production bằng `CONCURRENTLY` ngoài giờ cao điểm; theo dõi bloat/CPU.
4. **Tuần 4**: bật cache pet/product detail + top-selling/rated; theo dõi hit ratio và độ trễ.
5. **Sau đó**: index P1, dọn index dư, tối ưu statistics-service và keyset pagination.

---

## 8. Checklist nhanh

- [ ] Bật `pg_stat_statements`, `log_min_duration_statement`.
- [ ] Lấy SQL thật của 8 API chính (pet filter, pet detail, product filter/search/top, order list/stats, payment stats, user search).
- [ ] Chạy `EXPLAIN (ANALYZE, BUFFERS)` trước khi sửa, lưu lại plan.
- [ ] Sửa `LOWER(name) LIKE` bằng expression trigram index.
- [ ] Sửa `JOIN FETCH` + `Pageable` ở pet-service.
- [ ] Bỏ `(:param IS NULL OR ...)` trong statistics repositories.
- [ ] Thêm index P0 (pet_db, order_db, payment_db).
- [ ] Thêm index P1 (user_db).
- [ ] Bật cache `pet:detail`, `product:detail`, `product:top-selling`, `product:top-rated`, `pet-types`.
- [ ] Evict cache sau commit.
- [ ] Sửa N+1 HTTP ở statistics-service.
- [ ] Đo lại p95/p99, hit ratio, `idx_scan`; ghi before/after.
