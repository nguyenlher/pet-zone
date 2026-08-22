# Runbook Vận Hành Transactional Outbox & Idempotent Consumer

> **Dành cho:** SRE, DevOps, và Backend Engineers phụ trách hệ thống `pet-3d-store`.  
> **Phiên bản kiến trúc:** Transactional Outbox Pattern v2.0 (PostgreSQL `SKIP LOCKED` + Synchronous Kafka Producer + Idempotent Consumer).

---

## 1. Tổng Quan Kiến Trúc (Architecture Overview)

```
[Service DB Transaction]
    │
    ├── 1. Ghi nghiệp vụ (Order/Payment Entity)
    └── 2. Ghi Outbox Event (status = 'PENDING')
    │
[Commit DB Transaction]
    │
    ▼
[Outbox Poller (~1s)]
    │
    ├── SELECT ... FOR UPDATE SKIP LOCKED (batch 25-50)
    │   (Bỏ qua event nếu còn event cũ hơn cùng aggregate_id đang PENDING/RETRYING)
    │
    ├── kafkaTemplate.send().get(3, SECONDS) ──► [Kafka Cluster]
    │   ├── Thành công ──► UPDATE status = 'PUBLISHED', sent_at = NOW()
    │   └── Thất bại    ──► Exponential Backoff (max 5 lần) ──► FAILED
    │
    ▼
[Kafka Consumer (order-service / pet-service)]
    │
    ├── INSERT INTO processed_events (event_id, consumer_name)
    │   ├── Trùng lặp (Duplicate) ──► Bỏ qua (No-op Idempotency)
    │   └── Mới ──► Thực thi nghiệp vụ + Cập nhật State Machine an toàn
```

---

## 2. Bảng Trạng Thái Outbox (State Machine)

| Trạng thái (`status`) | Ý nghĩa | Hành động của Poller |
| :--- | :--- | :--- |
| `PENDING` | Mới tạo trong cùng transaction nghiệp vụ | Poller quét và gửi Kafka |
| `RETRYING` | Đã gửi thất bại, đang chờ đến `next_retry_at` (Backoff 2s, 4s, 8s, 16s, 32s...) | Poller quét khi `now >= next_retry_at` |
| `PUBLISHED` | Đã gửi Kafka thành công (Broker đã `ACK`) | Giữ lại tối đa 7 ngày, sau đó job tự động purge |
| `FAILED` | Đã thử lại quá `max_retries` (mặc định 5 lần) | Poller **bỏ qua**, yêu cầu can thiệp manual qua Admin Replay API |

---

## 3. Quy Trình Xử Lý Sự Cố (Incident Troubleshooting)

### Tình huống 1: Event chuyển sang trạng thái `FAILED`

#### Triệu chứng:
- Log có thông báo: `[ERROR] ... Outbox event reached MAX_RETRIES. Marked as FAILED: id=..., aggregateId=..., topic=...`
- Số lượng bản ghi `status = 'FAILED'` trong bảng `outbox_events` tăng lên.

#### Nguyên nhân phổ biến:
1. Broker Kafka bị timeout hoặc network partition kéo dài quá 5 chu kỳ retry.
2. Serialization error do payload chứa ký tự lạ hoặc format không khớp schema.
3. Topic bị cấu hình sai ACL, không tồn tại hoặc broker đầy disk (`UnderReplicatedPartitions`).

#### Quy trình xử lý:

**Bước 1: Tra cứu thông tin lỗi từ Database**
```sql
-- Kiểm tra các event bị FAILED trong order-service
SELECT id, aggregate_id, event_type, topic, retry_count, last_error, created_at, updated_at
FROM outbox_events
WHERE status = 'FAILED'
ORDER BY updated_at DESC
LIMIT 20;

-- Kiểm tra trong payment-service
SELECT id, aggregate_id, event_type, topic, retry_count, last_error, created_at, updated_at
FROM outbox_events
WHERE status = 'FAILED'
ORDER BY updated_at DESC
LIMIT 20;
```

**Bước 2: Phân tích `last_error` và khắc phục hạ tầng**
- Nếu lỗi là `TimeoutException`: Kiểm tra network kết nối từ container tới Kafka broker (`kafka:9092`).
- Nếu broker đã phục hồi bình thường, tiến hành Replay Event.

**Bước 3: Thực hiện Replay qua Admin API (Có Audit Log)**
> **Lưu ý:** Bắt buộc sử dụng Bearer Token của tài khoản có quyền `ROLE_ADMIN` trên Keycloak.

*Replay đơn hàng (order-service, port 8082):*
```bash
curl -X POST "http://localhost:8082/api/admin/outbox/events/<EVENT_UUID>/replay" \
  -H "Authorization: Bearer <ADMIN_JWT_TOKEN>" \
  -H "Content-Type: application/json"
```

*Replay thanh toán (payment-service, port 8083):*
```bash
curl -X POST "http://localhost:8083/api/admin/outbox/events/<EVENT_UUID>/replay" \
  -H "Authorization: Bearer <ADMIN_JWT_TOKEN>" \
  -H "Content-Type: application/json"
```

*Phản hồi mẫu thành công:*
```json
{
  "status": "SUCCESS",
  "message": "Outbox event queued for replay",
  "eventId": "912ae0d4-8111-4e5a-9639-c8fb5555aad0",
  "newStatus": "PENDING",
  "replayedAt": "2026-11-02T00:30:00Z"
}
```

*Audit Log tự động sinh ra:*
```
WARN [order-service] [AUDIT] Admin user: admin_sys replayed order outbox event 912ae0d4-... at 2026-11-02T00:30:00Z
```

---

### Tình huống 2: Đơn hàng rơi vào trạng thái `MANUAL_REFUND_NEEDED`

#### Bối cảnh:
Khách hàng quét mã VNPay/Sepay vào phút thứ 14:59. Tại thời điểm phút 15:00, worker timeout của `order-service` kiểm tra thấy chưa có thanh toán -> chuyển đơn sang `CANCELLED`. Sau đó, cổng thanh toán gửi webhook báo tiền đã trừ thành công.

Để đảm bảo tính nhất quán và bảo vệ quyền lợi người mua, hệ thống **không khôi phục đơn hàng** mà tự động chuyển sang `OrderStatus.MANUAL_REFUND_NEEDED` và bắn log cảnh báo mức cao nhất.

#### Triệu chứng log:
```
[CRITICAL ALERT] Payment SUCCEEDED received for ALREADY CANCELLED order: 4e9d7249-...
Order status updated to MANUAL_REFUND_NEEDED. Immediate manual refund/review required!
```

#### Quy trình xử lý:
1. **Tìm thông tin giao dịch:**
   ```sql
   SELECT id, user_id, order_status, total_amount, created_at, updated_at
   FROM orders
   WHERE order_status = 'MANUAL_REFUND_NEEDED';
   ```
2. **Đối soát giao dịch trên cổng thanh toán:**
   - Đăng nhập Dashboard VNPay Merchant hoặc Sepay Sandbox/Production.
   - Tìm kiếm giao dịch theo `orderId` hoặc mã giao dịch ngân hàng.
   - Xác nhận tiền đã thực nhận vào tài khoản công ty.
3. **Thực hiện hoàn tiền (Refund):**
   - Thực hiện lệnh hoàn trả trên cổng thanh toán (nếu hỗ trợ Refund API) hoặc chuyển khoản thủ công cho khách theo thông tin tài khoản mua hàng.
   - Ghi chú mã tham chiếu hoàn tiền vào hệ thống CRM/CSKH.
4. **Cập nhật trạng thái đơn sau khi đã hoàn tiền:**
   Cập nhật trạng thái đơn hàng sang `REFUNDED` (hoặc ghi chú log kiểm toán).

---

### Tình huống 3: Orphaned Reservation (Tồn kho bị khóa mồ côi)

#### Bối cảnh:
Khi khách tạo đơn nhưng mạng đứt giữa chừng trước khi `order-service` commit đơn hàng, lượng tồn kho (`reservations`) ở `pet-service` có thể bị chiếm giữ ở trạng thái `RESERVED`.

#### Cơ chế tự động:
- `OrphanedReservationReconciliationJob` chạy mỗi **10 phút** (`reconciliation-delay: 600000ms`).
- Quét các reservation có `status = 'RESERVED'` và `expired_at < NOW()`.
- Gọi sang `order-service` qua `/private/orders/{id}/status`:
  - Nếu `order-service` trả về `NOT_FOUND` hoặc `CANCELLED`: Tự động phục hồi tồn kho/trạng thái pet và cập nhật reservation thành `RELEASED`.
  - Nếu `order-service` trả về `CONFIRM`: Đồng bộ cập nhật reservation thành `CONFIRMED`.

#### Kiểm tra thủ công:
```sql
-- Kiểm tra danh sách reservation đang bị hết hạn nhưng chưa được giải phóng
SELECT id, order_id, item_type, item_id, quantity, status, expired_at
FROM reservations
WHERE status = 'RESERVED' AND expired_at < NOW();
```
Nếu reconciliation job gặp lỗi kết nối tới `order-service`, nó sẽ ghi warning log và tự động thử lại ở chu kỳ tiếp theo mà không gây gián đoạn hệ thống.

---

## 4. Cấu Hình Retention & Cleanup Jobs

Các bảng `outbox_events` và `processed_events` được duy trì kích thước tối ưu nhờ các Scheduled Cleanup Jobs tự động chạy vào ban đêm:

| Job | Lịch chạy (Cron) | Điều kiện xóa | Batch Size | Mục đích |
| :--- | :--- | :--- | :--- | :--- |
| **Outbox Published Purge** | `0 0 2 * * ?` (02:00 AM) | `status = 'PUBLISHED'` VÀ `sent_at < NOW() - 7 days` | 1,000 | Tránh phình to dung lượng ổ cứng cho bảng outbox |
| **Consumer Idempotency Purge** | `0 30 2 * * ?` (02:30 AM) | `processed_at < NOW() - 30 days` | 1,000 | Dọn dẹp bản ghi deduplication cũ quá hạn |

Các job đều được viết dưới dạng vòng lặp batch (`LIMIT 1000`) để không tạo lock bảng lớn và không làm treo kết nối DB trong giờ thấp điểm.

---

## 5. Danh Mục Giám Sát & Cảnh Báo (Monitoring & Alerting)

### Metrics Prometheus & Micrometer cần theo dõi:

1. **Outbox Pending Lag:**
   - Query: `sum(outbox_events_count{status="PENDING"})`
   - Cảnh báo: `> 500` trong 3 phút liên tục -> Poller có thể bị treo hoặc broker Kafka phản hồi quá chậm.

2. **Outbox Failed Count:**
   - Query: `sum(outbox_events_count{status="FAILED"})`
   - Cảnh báo: `> 0` -> Kích hoạt PagerDuty / Telegram Alert ngay lập tức.

3. **Kafka Producer Latency:**
   - Query: `kafka_producer_request_latency_avg`
   - Cảnh báo: `> 2.5s` (sát ngưỡng timeout 3.0s của Outbox Poller).

### Log Patterns cần thiết lập Alert Rule trên Graylog / ELK / Loki:

| Keyword Log Pattern | Mức độ | Hành động |
| :--- | :--- | :--- |
| `[CRITICAL ALERT]` | **P1 (Critical)** | Nhận tiền cho đơn đã hủy (`MANUAL_REFUND_NEEDED`). Báo đội CSKH/Kế toán đối soát và hoàn tiền. |
| `Outbox event reached MAX_RETRIES` | **P2 (High)** | Event outbox bị FAILED. Kiểm tra broker và tiến hành replay. |
| `Aborting remaining ... batch due to broker publish failure` | **P2 (High)** | Poller gặp lỗi broker và ngắt batch khẩn cấp. Kiểm tra tình trạng Kafka broker. |
| `[AUDIT]` | **Info/Audit** | Log lưu vết thao tác Admin can thiệp replay event. Lưu trữ tối thiểu 1 năm phục vụ thanh tra an ninh. |
