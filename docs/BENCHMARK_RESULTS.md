# Benchmark Results — Pet Zone

Điền số **tự đo** sau khi chạy `docs/OBSERVABILITY_AND_LOAD_TEST.md`.
Không commit số ước lượng hoặc số lấy từ máy khác mà không ghi rõ môi trường.

## Môi trường đo

| Thông số | Giá trị |
|---|---|
| Máy | Linux, JDK 21, PostgreSQL/Redis chạy local qua Docker |
| Java | 21 |
| Số bản ghi `pets` | 100,019 (pet_db hiện có) |
| Thời gian chạy mỗi test | 20s |
| Số VUs | 20 (pet detail) / 10 (search) / 5 (order) |
| Ngày đo | 2026-12-07 |

## 1. `GET /public/pets/{id}` — Redis cache

Đo trên `pet_db` hiện có, pet-service chạy local ở port 8083, k6 trong Docker
(`--network host`), 20 VUs trong 20 giây.

| Trạng thái | p50 | p95 | p99 | RPS | Ghi chú |
|---|---:|---:|---:|---:|---|
| Baseline (`SPRING_CACHE_TYPE=none`) | 1.90ms | 4.26ms | 6.33ms | 8,539 | 171,652 request; mỗi request vào PostgreSQL |
| Có cache (`pet:detail:v1`) | 1.87ms | 3.93ms | 5.64ms | 8,993 | 179,877 request; warm cache trước khi đo |
| Cải thiện | ~1.6% | ~7.7% | ~10.9% | ~5.3% | |

**Nhận xét thật:** mức giảm nhỏ vì PostgreSQL chạy local và `GET by PK` vốn đã
rất nhanh; bottleneck ở mức tải này là HTTP/loopback chứ không phải DB. Đây là
kết quả trung thực — không nên viết "giảm 5 lần" nếu chưa có môi trường DB chậm
hoặc tải cao hơn. Muốn thấy cache rõ hơn: tăng VUs, thêm độ trễ mạng giữa
service và DB, hoặc cache một query join nặng (pet detail có images + 3D model).

## 2. `GET /public/pets/filter?keyword=49999` — trigram index

Đo trên database sạch `pet_bench` (schema từ Liquibase + 50,000 pets seed),
10 VUs trong 20 giây. JDBC dùng `prepareThreshold=0` cho **cả hai** lần đo để
loại nhiễu generic plan của PostgreSQL; đây là chi tiết quan trọng, xem nhận xét
bên dưới.

| Trạng thái | p50 | p95 | p99 | RPS | Plan |
|---|---:|---:|---:|---:|---|
| Trước index (`gin(name)`) | 22.90ms | 29.37ms | 34.37ms | 432 | Seq Scan |
| Sau `idx_pets_name_lower_trgm` | 2.21ms | 3.09ms | 3.83ms | 4,097 | Bitmap Index Scan |
| Cải thiện | ~90% | ~89.5% | ~88.9% | ~9.5x | |

**Nhận xét thật:** `EXPLAIN (ANALYZE, BUFFERS)` trực tiếp cho query này chạy
~0.57ms và dùng `Bitmap Index Scan`. Khi để `prepareThreshold` mặc định (5),
PostgreSQL có thể chọn **generic plan** cho JPQL có các predicate
`(:param IS NULL OR ...)`, khiến index không được dùng và p95 quay lại ~50ms.
Vì vậy tối ưu bền vững là bỏ các predicate `:param IS NULL OR ...` và dựng query
động (như mục 5.2 trong `PERFORMANCE_PLAN_EXPLAIN_INDEX_REDIS.md`), hoặc kiểm
tra lại `prepareThreshold` trước khi kết luận index có tác dụng.

## 3. `POST /public/order/create` — luồng đặt hàng

Đo với order-service chạy local (port 8091), pet-service ở container (8082),
5 VUs trong 15 giây, guest checkout + COD (không gọi payment service). Product
được set stock 10,000 trước khi đo và reset về 100 sau khi dọn dữ liệu.

| Thông số | Giá trị |
|---|---:|
| Tổng request | 4,498 |
| RPS | 299.64 |
| p50 | 15.19ms |
| p95 | 25.12ms |
| p99 | 30.51ms |
| Tỉ lệ lỗi | 0.00% |

**Bug phát hiện trong lúc benchmark:** lần chạy đầu tiên fail 100% vì
`order-service` deserialize `StockReservationResponse` với field `success`,
trong khi `pet-service` trả `status=RESERVED`. Đã sửa DTO để chấp nhận cả hai
(`isSuccess()` suy ra từ `success` hoặc `status`), sau đó luồng đặt hàng chạy
0% lỗi. Đây là ví dụ thật cho việc load test không chỉ đo latency mà còn phát
hiện lỗi contract giữa service.

Sau khi đo, đã xoá 4,499 đơn test khỏi `order_db` và reset stock. Nếu chạy lại,
nhớ dọn dữ liệu như hướng dẫn trong `docs/OBSERVABILITY_AND_LOAD_TEST.md`.

## 4. Correlation id

| Kiểm tra | Kết quả |
|---|---|
| `X-Correlation-Id` do client gửi được giữ nguyên | Pass — gửi `gw-demo-2`, response trả đúng `X-Correlation-Id: gw-demo-2` |
| Gateway sinh id khi client không gửi | Pass — response có `X-Correlation-Id: 1adb3d32-...` |
| Response chỉ có một header (không bị nhân đôi) | Pass — `grep -ci 'x-correlation-id'` = 1 |
| Log gateway, order-service, pet-service cùng id | Pass — gửi `trace-order-42` qua gateway, log cả 3 service đều có id này (gateway 2 dòng, order-service 5 dòng, pet-service 21 dòng) |
| Prometheus scrape đủ 3 service | Pass — `up{job=~"api-gateway|order-service|pet-service"}` đều bằng 1 |
| Grafana load dashboard + datasource | Pass — dashboard `Pet Zone - Service Observability` xuất hiện, datasource Prometheus `http://prometheus:9090` |

**Lỗi nhỏ đã sửa:** ban đầu gateway set header trước khi downstream trả về, nên
response bị **2 dòng `X-Correlation-Id`** (gateway + pet-service). Đã chuyển sang
`response.beforeCommit(...)` với `headers.set(...)` để chỉ còn một giá trị.

## 5. Nhận xét để kể trong phỏng vấn

- **Vì sao cache chỉ giảm p95 ~8%:** vì `GET pet by id` trên PostgreSQL local đã
  nhanh (~2ms) và phần lớn thời gian nằm ở HTTP/loopback + serialize JSON. Cache
  chỉ đáng kể khi query đắt (join nhiều bảng, DB ở xa) hoặc tải cao. Số đo này
  trung thực hơn một con số "giảm 5 lần" không có môi trường tương ứng.
- **Vì sao trigram index giúp `LOWER(name) LIKE '%...%'`:** B-tree không dùng
  được wildcard ở đầu; GIN + `pg_trgm` chia chuỗi thành trigram và tra theo tập
  trigram, nên vẫn dùng index cho `LIKE '%keyword%'`. Index phải khớp biểu thức
  `lower(name)` thì planner mới chọn.
- **Vì sao order-create p95 cao hơn pet-detail:** một request order phải gọi
  đồng bộ sang pet-service để reserve stock, ghi order + order_items, rồi publish
  event; pet-detail chỉ đọc một bản ghi (hoặc Redis). p95 ~25ms phản ánh đúng
  chuỗi I/O đó.
- **Bottleneck tiếp theo nếu tăng tải:** connection pool DB, round-trip
  order-service → pet-service, và write amplification khi publish Kafka. Hướng
  tiếp theo: dynamic query để tránh generic plan, connection pool tuning, và
  tách read/write hoặc dùng outbox cho event.
