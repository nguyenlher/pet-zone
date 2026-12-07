# Observability & Load Testing (Pet Zone)

Mục tiêu: biến CV từ "liệt kê công nghệ" thành "có số liệu đo được". Tài liệu này
mô tả cách đo `GET /public/pets/{id}` và `POST /public/order/create`, cách lấy
p50/p95/p99, và cách chứng minh correlation id xuyên service.

## 1. Đã thêm gì trong code

| Thành phần | Vị trí |
|---|---|
| Actuator + Prometheus registry | `pet-service/pom.xml`, `order-service/pom.xml`, `api-gateway/pom.xml` |
| Expose `/actuator/prometheus` | `application.yml` của 3 service |
| Correlation id (servlet) | `*/infra/config/observability/CorrelationIdFilter.java` |
| Correlation id (gateway) | `api-gateway/.../filter/CorrelationIdGlobalFilter.java` |
| Forward correlation id khi gọi service khác | `order-service/.../config/RestClientConfig.java` |
| Prometheus scrape config | `monitoring/prometheus/prometheus.yml` |
| Grafana datasource + dashboard | `monitoring/grafana/**` |
| k6 scripts | `scripts/k6/*.js` |
| Seed data + index SQL | `scripts/sql/*.sql` |

Luồng correlation id:

```text
client
  │  X-Correlation-Id (optional)
  ▼
api-gateway  ── sinh nếu thiếu ──►  pet-service / order-service
                                      │
                                      └─ order-service → pet-service / user-service / payment-service
                                         (RestClient interceptor forward header)
```

Mọi log line có dạng:

```text
2026-12-07T10:00:00.000+07:00  INFO [cid:4f3c...] 123 --- [pet-service] ...
```

## 2. Chạy stack

```bash
# Chỉ các service cần cho benchmark (pet + order + hạ tầng)
docker compose up -d postgres redis kafka zookeeper pet-service order-service

# Nếu muốn xem dashboard
docker compose up -d prometheus grafana
```

Lần đầu sẽ build image, có thể mất vài phút. Kiểm tra:

```bash
curl -s localhost:8082/actuator/health | jq
curl -s localhost:8084/actuator/health | jq
curl -s localhost:8082/actuator/prometheus | head
```

Mở:

- Prometheus: <http://localhost:9090> → Status → Targets (3 target phải `UP`)
- Grafana: <http://localhost:3001> (`admin` / `admin`) → dashboard **Pet Zone - Service Observability**

## 3. Kiểm tra correlation id

```bash
# Gọi trực tiếp pet-service với id tự đặt
curl -i -H 'X-Correlation-Id: demo-123' \
  "http://localhost:8082/public/pets/$(curl -s 'localhost:8082/public/pets?size=1' | jq -r '.content[0].id')"

# Log phải chứa cùng id
docker compose logs pet-service | grep demo-123

# Gọi qua gateway: gateway tự sinh id nếu client không gửi
curl -i "http://localhost:8090/api/public/pets?size=1"
```

Để thấy id xuyên service, tạo một đơn qua gateway với id cố định rồi grep cả
order-service và pet-service:

```bash
curl -s -X POST http://localhost:8090/api/public/order/create \
  -H 'Content-Type: application/json' \
  -H 'X-Correlation-Id: trace-order-001' \
  -d '{"items":[{"itemType":"PRODUCT","itemId":"<PRODUCT_ID>","quantity":1}],
       "shipping":{"name":"Trace Demo","phone":"0900000000","address":"1 Demo",
                   "city":"HCM","paymentMethod":"COD"}}'

docker compose logs order-service pet-service | grep trace-order-001
```

## 4. Benchmark `GET /public/pets/{id}` (cache)

### 4.1 Baseline — tắt cache

```bash
SPRING_CACHE_TYPE=none docker compose up -d --no-deps --force-recreate pet-service
# đợi health UP
mkdir -p scripts/k6/results
docker run --rm -i --network pet-zone_super-petmark-3d-network \
  -e BASE_URL=http://pet-service:8082 \
  grafana/k6 run - < scripts/k6/pet-detail.js \
  | tee scripts/k6/results/pet-detail-baseline.txt
```

> Nếu tên network khác, lấy bằng `docker network ls | grep super-petmark`.
> Hoặc cài k6 trên host rồi chạy trực tiếp:
> `BASE_URL=http://localhost:8082 k6 run scripts/k6/pet-detail.js`.

Ghi lại 3 dòng `http_req_duration`:
`p(50)`, `p(95)`, `p(99)`.

### 4.2 After — bật Redis cache

```bash
SPRING_CACHE_TYPE=redis docker compose up -d --no-deps --force-recreate pet-service
# đợi health UP

# warm cache cho pet nóng (script dùng cùng pet đầu tiên)
PET_ID=$(curl -s 'localhost:8082/public/pets?size=1' | jq -r '.content[0].id')
for i in $(seq 1 5); do curl -s -o /dev/null "localhost:8082/public/pets/$PET_ID"; done

docker run --rm -i --network pet-zone_super-petmark-3d-network \
  -e BASE_URL=http://pet-service:8082 -e PET_ID=$PET_ID \
  grafana/k6 run - < scripts/k6/pet-detail.js \
  | tee scripts/k6/results/pet-detail-cache.txt
```

Kỳ vọng: request sau khi warm không còn đi vào PostgreSQL. Mức giảm phụ thuộc
vào chi phí query và độ trễ DB: nếu DB chạy local và query theo primary key rất
nhanh, p95 có thể chỉ giảm vài phần trăm (đúng như kết quả trong
`docs/BENCHMARK_RESULTS.md`). Đó vẫn là số liệu hợp lệ — điều quan trọng là
giải thích được vì sao. Nếu không thấy cache hit, kiểm tra:

- `docker compose logs pet-service | grep -i cache`
- `curl -s localhost:8082/actuator/metrics/cache.gets | jq`
- Redis: `docker compose exec redis redis-cli --scan --pattern 'pet:*' | head`

## 5. Benchmark `GET /public/pets/filter` (trigram index)

Phần này mới chứng minh được index. Chạy trước khi apply index:

```bash
# 1. Seed 50k pets có tên chứa "LoadTest"
docker compose exec -T postgres psql -U postgres -d pet_db < scripts/sql/seed_pets_bulk.sql

# 2. Baseline (index gin(name) hiện tại không dùng được cho lower(name) LIKE)
docker run --rm -i --network pet-zone_super-petmark-3d-network \
  -e BASE_URL=http://pet-service:8082 \
  grafana/k6 run - < scripts/k6/pet-search.js \
  | tee scripts/k6/results/pet-search-baseline.txt

# 3. Apply trigram + composite indexes
docker compose exec -T postgres psql -U postgres -d pet_db < scripts/sql/pet_indexes.sql

# 4. Đo lại
docker run --rm -i --network pet-zone_super-petmark-3d-network \
  -e BASE_URL=http://pet-service:8082 \
  grafana/k6 run - < scripts/k6/pet-search.js \
  | tee scripts/k6/results/pet-search-index.txt
```

Kiểm tra index có được dùng:

```bash
docker compose exec -T postgres psql -U postgres -d pet_db -c "
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM pets
WHERE lower(name) LIKE '%loadtest%'
ORDER BY created_at DESC
LIMIT 20;"
```

Plan phải chuyển từ `Seq Scan` sang `Bitmap Index Scan` trên
`idx_pets_name_lower_trgm`.

**Bẫy generic plan:** JPQL hiện tại có dạng `(:param IS NULL OR ...)`. Với
server-side prepared statement, PostgreSQL có thể chọn generic plan và bỏ qua
index, khiến đo qua app vẫn chậm dù `EXPLAIN` trực tiếp đã dùng index. Khi đo,
có thể thêm `prepareThreshold=0` vào JDBC URL cho **cả baseline và after** để
loại nhiễu; còn fix bền vững là dựng query động, bỏ `:param IS NULL OR ...`.
Chi tiết kết quả ở `docs/BENCHMARK_RESULTS.md`.

## 6. Benchmark `POST /public/order/create`

Endpoint này không có cache; số liệu dùng để chứng minh throughput của luồng
đặt hàng (validate → reserve stock → ghi order + outbox). Chạy với tải nhỏ vì
mỗi request tạo một đơn thật:

```bash
docker run --rm -i --network pet-zone_super-petmark-3d-network \
  -e BASE_URL=http://order-service:8084 -e VUS=5 -e DURATION=15s \
  grafana/k6 run - < scripts/k6/order-create.js \
  | tee scripts/k6/results/order-create.txt
```

Ghi lại `http_reqs` (tổng request), `http_reqs/s`, p95, p99 và `http_req_failed`.

Dọn dữ liệu test trên `order_db`:

```bash
docker compose exec -T postgres psql -U postgres -d order_db -c "
DELETE FROM orders
WHERE id IN (SELECT order_id FROM order_shipping_details WHERE name = 'k6 load test');"
```

## 7. Điền số vào CV

Sau khi có kết quả, điền vào `docs/BENCHMARK_RESULTS.md` và dùng đúng 3 bullet:

```text
- Tối ưu endpoint đọc pet bằng Redis cache: giảm p95 từ 4.26ms xuống 3.93ms
  và tăng throughput từ 8,539 lên 8,993 req/s (k6, 20 VUs/20s, 100k bản ghi;
  số liệu đo bằng Micrometer + Prometheus).
- Thêm trigram index cho tìm kiếm không phân biệt hoa/thường: giảm p95 của
  /public/pets/filter từ 29.37ms xuống 3.09ms (~9.5x) trên 50k bản ghi;
  EXPLAIN ANALYZE xác nhận Seq Scan → Bitmap Index Scan.
- Thiết lập observability cho 3 service: Actuator + Micrometer + Prometheus +
  Grafana; correlation id xuyên gateway → order → pet qua header
  X-Correlation-Id; đo luồng đặt hàng đạt 299.64 req/s, p95 25.12ms, 0% lỗi
  (k6, 5 VUs/15s).
```

Chỉ ghi con số mày tự đo được. Interviewer có thể hỏi lại cách đo, số VUs,
thời gian chạy, dữ liệu bao nhiêu bản ghi — phải trả lời được.

## 8. PromQL hữu ích

```promql
# p95 theo endpoint
histogram_quantile(0.95,
  sum by (le, application, uri) (
    rate(http_server_requests_seconds_bucket[5m])
  )
)

# request rate
sum by (application) (rate(http_server_requests_seconds_count[1m]))

# tỉ lệ 5xx
sum by (application) (rate(http_server_requests_seconds_count{status=~"5.."}[1m]))
/
clamp_min(sum by (application) (rate(http_server_requests_seconds_count[1m])), 1e-9)

# cache hit ratio của pet detail
sum(rate(cache_gets_total{cache="pet:detail:v1",result="hit"}[5m]))
/
clamp_min(sum(rate(cache_gets_total{cache="pet:detail:v1"}[5m])), 1e-9)
```

## 9. Lưu ý production

- Không expose `/actuator/**` ra internet. Tách management port
  (`management.server.port`) hoặc chỉ cho Prometheus scrape qua private network.
- `percentiles-histogram.http.server.requests=true` làm tăng số bucket; chỉ bật
  cho endpoint quan trọng nếu cardinality quá cao.
- Correlation id hiện chỉ gắn với request HTTP. Với Kafka consumer, cần thêm
  header vào message và set MDC trong listener nếu muốn trace cả async flow.
- Grafana/Prometheus trong repo là cấu hình dev. Production nên dùng managed
  Prometheus/Grafana hoặc thêm retention, auth, alerting.
