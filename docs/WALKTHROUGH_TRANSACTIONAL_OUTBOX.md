# 📘 Walkthrough Kỹ Thuật: Triển Khai Transactional Outbox Pattern & Idempotent Consumer

> **Dành cho:** Nguyen (Backend Developer)  
> **Dự án:** Pet 3D Store Microservices (`order-service`, `payment-service`, `pet-service`)  
> **Tác giả:** Senior Backend Engineer (Antigravity Mentor)  
> **Mục tiêu tài liệu:** Giải thích chi tiết bản chất kỹ thuật, kiến trúc, mã nguồn, lý do ra quyết định (Design Decisions) và các đánh đổi (Trade-offs) của toàn bộ 5 Phase đã triển khai.

---

## 1. Bức Tranh Tổng Thể (The Big Picture)

### 1.1 Vấn đề "Dual-Write" trong Microservices
Trước khi triển khai Outbox Pattern, hệ thống của chúng ta gặp bài toán kinh điển của hệ phân tán: **Dual-Write Problem**.

```
[Service Logic: Tạo Đơn hoặc Xác Nhận Thanh Toán]
      │
      ├── 1. Ghi Database (PostgreSQL)  ────► [COMMIT: OK]
      │
      └── 2. Gửi Message (Kafka)        ────► [Network Lag / Broker Timeout / Container Crash]
                                                   │
                                                   ▼
                                        EVENT BỊ THẤT THOÁT VĨNH VIỄN!
```

- **Hậu quả thực tế:**
  1. Khách hàng đã bị trừ tiền trên VNPay/Sepay, `payment-service` cập nhật `PaymentStatus = COMPLETED`, nhưng gửi message `payment.succeeded` sang Kafka thất bại.
  2. `order-service` không bao giờ nhận được tin nhắn thanh toán thành công.
  3. Sau 15 phút, worker kiểm tra timeout của `order-service` kích hoạt, tự động hủy đơn hàng và hoàn trả hàng cho người khác mua.
  4. **Khách hàng mất tiền nhưng không nhận được hàng** — Đây là lỗi nghiêm trọng nhất trong hệ thống E-Commerce!

### 1.2 Tại sao Transactional Outbox Pattern là "Tiêu Chuẩn Vàng"?
Thay vì gọi Kafka trực tiếp, ta đưa thao tác phát sinh sự kiện vào **cùng một Database Transaction (ACID)** với thao tác ghi dữ liệu nghiệp vụ:

```
[DATABASE ACID TRANSACTION]
    ├── Ghi Entity nghiệp vụ (Order / Payment)
    └── Ghi Event vào bảng `outbox_events` (status = 'PENDING')
[COMMIT TRANSACTION]
```
Nếu DB ghi thành công, chắc chắn Outbox Event được lưu. Nếu DB rollback, Outbox Event cũng bị hủy theo.  
Sau đó, một tiến trình nền (**Poller Worker**) quét bảng Outbox và chịu trách nhiệm gửi lên Kafka với cam kết **At-least-once Delivery**.

---

## 2. Chi Tiết Triển Khai Từng Phase (Deep-dive)

---

### 🔹 Phase 1: Message Contract & Idempotent Consumer

> *"Trong hệ phân tán, nhà sản xuất (Producer) cam kết At-least-once nghĩa là người tiêu thụ (Consumer) BẮT BUỘC phải Idempotent (chống trùng lặp)."*

#### 1. Bài toán:
Khi Outbox Poller gửi lại message (do network timeout tạm thời nhưng Broker thực tế đã nhận), Consumer sẽ nhận cùng một message 2 hoặc nhiều lần. Nếu không xử lý idempotency:
- Tồn kho bị hoàn 2 lần (ví dụ: hủy 1 đơn mua 2 sản phẩm nhưng kho lại cộng thêm 4 sản phẩm).
- Một đơn hàng bị xác nhận hoặc hủy nhiều lần.

#### 2. Giải pháp kỹ thuật:
1. **Chuẩn hóa Message Envelope Contract**:
   Mọi message Kafka đều phải có định danh duy nhất (`eventId`), vết truy vết (`traceId`), và thời gian (`timestamp`).
   - [`PaymentSucceededMessage.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/api/consumer/message/PaymentSucceededMessage.java)
   - [`OrderCancelledMessage.java`](file:///home/nguyen/Documents/pet-3d-store/pet-service/src/main/java/com/petstore/petservice/api/consumer/message/OrderCancelledMessage.java)
   - Thêm `@JsonIgnoreProperties(ignoreUnknown = true)` để đảm bảo tính tương thích xuôi/ngược (Backward/Forward Compatibility).

2. **Bảng Lưu Vết `processed_events`**:
   - Liquibase: [`004_create_processed_events.sql`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/resources/db/changelog/changes/004_create_processed_events.sql) (order-service) và [`009_create_processed_events.sql`](file:///home/nguyen/Documents/pet-3d-store/pet-service/src/main/resources/db/changelog/changes/009_create_processed_events.sql) (pet-service).
   - Ràng buộc quan trọng: `UNIQUE (event_id, consumer_name)`. Cho phép nhiều consumer khác nhau cùng consume 1 event_id, nhưng mỗi consumer chỉ xử lý 1 lần duy nhất.

3. **Thực thi Idempotency trong cùng Transaction nghiệp vụ**:
   - Trong [`OrderEventProcessingServiceImpl.java`](file:///home/nguyen/Documents/pet-3d-store/pet-service/src/main/java/com/petstore/petservice/domain/service/impl/OrderEventProcessingServiceImpl.java):
     ```java
     // 1. Kiểm tra đã xử lý chưa
     if (processedEventRepository.existsByEventIdAndConsumerName(eventId, CONSUMER_GROUP)) {
         log.warn("Event {} already processed, skipping duplicate...", eventId);
         return; // No-op
     }
     // 2. Thực hiện nghiệp vụ hoàn kho
     stockReservationService.restoreStock(productId, quantity);
     // 3. Ghi vết xử lý vào processed_events trong cùng transaction
     processedEventRepository.save(new ProcessedEventEntity(eventId, CONSUMER_GROUP, ...));
     ```

#### 3. Trade-offs:
- **Ưu điểm**: Triệt tiêu hoàn toàn rủi ro cộng/trừ sai kho và sai lệch trạng thái đơn hàng khi Kafka retry.
- **Nhược điểm**: Mỗi event tiêu tốn thêm 1 câu `SELECT` và 1 câu `INSERT` vào PostgreSQL. Tuy nhiên, index trên `(event_id, consumer_name)` giúp chi phí này chỉ tốn `< 1ms`.

---

### 🔹 Phase 2: Transactional Outbox cho `payment-service`

> *"Dòng tiền là mạch máu của hệ thống. Bất kỳ lỗi mất event nào liên quan đến thanh toán đều gây tổn thất tài chính trực tiếp."*

#### 1. Bài toán:
Khi nhận callback từ VNPay hoặc Sepay, `payment-service` cập nhật trạng thái giao dịch trong DB. Nếu gửi event `payment.succeeded` bị fail, tiền đã trừ nhưng đơn hàng không được xác nhận.

#### 2. Giải pháp kỹ thuật:
1. **Bảng `outbox_events` với Index chuyên biệt**:
   - Migration: [`003_create_outbox_events.sql`](file:///home/nguyen/Documents/pet-3d-store/payment-service/src/main/resources/db/changelog/changes/003_create_outbox_events.sql).
   - Partial Index: `CREATE INDEX idx_payment_outbox_poller ON outbox_events (next_retry_at, created_at) WHERE status IN ('PENDING', 'RETRYING');`
   - *Tại sao dùng Partial Index?* Vì 99.9% bản ghi theo thời gian sẽ ở trạng thái `PUBLISHED`. Partial Index chỉ đánh chỉ mục trên các bản ghi cần xử lý, giúp kích thước index cực nhỏ và truy vấn siêu nhanh.

2. **Poller Worker sử dụng PostgreSQL `SKIP LOCKED`**:
   - File: [`PaymentOutboxPoller.java`](file:///home/nguyen/Documents/pet-3d-store/payment-service/src/main/java/com/petstore/paymentservice/infra/publisher/PaymentOutboxPoller.java).
   - **Cơ chế scale đa instance**: Khi bạn chạy 2 hoặc 5 container `payment-service`, không cần đến Redis Lock. PostgreSQL engine với mệnh đề `FOR UPDATE SKIP LOCKED` sẽ tự động cấp phát các hàng (rows) chưa bị khóa cho từng instance. Instance A lấy rows 1-25, Instance B lấy rows 26-50 mà không hề bị xung đột hay chờ nhau.
   - **Gửi đồng bộ (Synchronous Kafka Send)**:
     ```java
     kafkaTemplate.send(topic, aggregateId, payload).get(3, TimeUnit.SECONDS);
     ```
     Đảm bảo Broker đã ghi message thành công xuống đĩa (`acks=all`) trước khi đánh dấu `PUBLISHED`.
   - **Fail-fast ngắt batch**: Nếu Broker gặp sự cố mạng, poller lập tức `break` vòng lặp để nhả row lock của DB ngay, không tiếp tục giữ lock gây nghẽn kết nối DB.

3. **Exponential Backoff & Admin Replay API**:
   - Khi gửi lỗi, `retry_count` tăng dần và thời gian chờ tăng theo hàm mũ: $\min(2^{\text{retry}} \times 2s, 300s)$.
   - Sau 5 lần thất bại, event chuyển sang `FAILED`.
   - Cung cấp API quản trị [`AdminPaymentOutboxController.java`](file:///home/nguyen/Documents/pet-3d-store/payment-service/src/main/java/com/petstore/paymentservice/api/controller/priv/AdminPaymentOutboxController.java): `POST /api/admin/outbox/events/{id}/replay` yêu cầu quyền `ROLE_ADMIN` và tự động ghi `[AUDIT]` log.

#### 3. Trade-offs:
- **Ưu điểm**: Loại bỏ hoàn toàn sự phụ thuộc vào Redis Lock (không sợ mất lock khi Redis failover hay GC pause). Độ trễ ~1 giây hoàn toàn đáp ứng tốt luồng thanh toán.
- **Nhược điểm**: So với cơ chế CDC (Debezium/Kafka Connect), cơ chế Polling tạo ra một số lượng nhỏ câu query định kỳ vào DB (mỗi giây 1 lần). Tuy nhiên, nhờ Partial Index và điều kiện index quét trên memory, tải CPU của DB gần như bằng 0.

---

### 🔹 Phase 3: Transactional Outbox cho `order-service`

#### 1. Bài toán:
Luồng tạo đơn hàng và các bước chuyển trạng thái Saga (`ORDER_CREATED`, `ORDER_CONFIRMED`, `ORDER_CANCELLED`) cần bảo đảm thứ tự và độ tin cậy tuyệt đối.

#### 2. Giải pháp kỹ thuật:
1. **Lưu Đơn Hàng & Outbox trong cùng Transaction**:
   - Triển khai trong [`OrderPersistenceService.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/domain/service/OrderPersistenceService.java):
     ```java
     @Transactional
     public Order saveOrderAndRecordOutbox(Order order) {
         Order savedOrder = orderRepository.save(order);
         orderOutboxService.recordEvent(
             "ORDER",
             savedOrder.getId().toString(),
             "order.created",
             "order-events",
             orderCreatedMessage
         );
         return savedOrder;
     }
     ```
   - Tất cả các điểm phát event khác (`ORDER_CONFIRMED`, `ORDER_CANCELLED`) trong [`OrderPublisherImpl.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/infra/publisher/impl/OrderPublisherImpl.java) đều định tuyến vào `orderOutboxService.recordEvent`.

2. **Bảo toàn thứ tự theo đơn hàng (Per-Aggregate Ordering)**:
   - Trong SQL của [`JpaOutboxEventRepository.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/infra/repository/jpa/JpaOutboxEventRepository.java):
     ```sql
     SELECT * FROM outbox_events e
     WHERE e.status IN ('PENDING', 'RETRYING')
       AND e.next_retry_at <= :now
       AND NOT EXISTS (
           SELECT 1 FROM outbox_events e2
           WHERE e2.aggregate_id = e.aggregate_id
             AND e2.created_at < e.created_at
             AND e2.status IN ('PENDING', 'RETRYING')
       )
     ORDER BY e.created_at ASC
     LIMIT :batchSize
     FOR UPDATE SKIP LOCKED
     ```
   - **Giải thích cơ chế cốt lõi**: Nếu đơn hàng `order-123` có 2 event: `order.created` (đang bị lỗi mạng chờ retry) và `order.cancelled`. Poller sẽ **bỏ qua** `order.cancelled`, không bao giờ gửi `cancelled` trước `created`!
   - Đồng thời, Kafka message key luôn là `orderId`, đảm bảo toàn bộ event của 1 đơn hàng rơi vào cùng 1 partition của Kafka, bảo toàn thứ tự từ Broker tới Consumer.

3. **Cấu hình Kafka Producer chuẩn công nghiệp**:
   - Cập nhật [`kafka-config.yml`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/resources/kafka-config.yml):
     - `acks: all`: Đảm bảo toàn bộ replicas trong in-sync replica set (ISR) ghi nhận message.
     - `retries: 2147483647` (`Integer.MAX_VALUE`): Không bỏ cuộc ở tầng client library.
     - `enable.idempotence: true`: Tránh duplicate message tại broker khi producer retry.

---

### 🔹 Phase 4: Xử Lý Race Conditions & Orphaned REST Reservations

> *"Đây là phase thể hiện đẳng cấp thiết kế hệ thống thực chiến: xử lý các xung đột thời gian (race conditions) và sự cố mạng giữa các service."*

#### Bài toán 1: Race Condition giữa Timeout Hủy Đơn (15 phút) vs Khách Thanh Toán Thành Công
- **Kịch bản**: Khách quét mã thanh toán lúc 14 phút 59 giây. Tại giây thứ 15:00, worker timeout của `order-service` chạy. Vài giây sau, webhook của VNPay mới báo thanh toán thành công về `payment-service`.
- **Giải pháp 3 lớp bảo vệ**:
  1. **Lớp 1 - Kiểm tra chéo (Cross-check) trước khi hủy**:
     Trong [`OrderPaymentTimeoutWorker.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/infra/worker/OrderPaymentTimeoutWorker.java), worker gọi sang `payment-service` qua [`PaymentClient.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/infra/client/PaymentClient.java):
     - Nếu thanh toán đã `SUCCESS`: Bỏ qua lệnh hủy, giữ đơn hàng!
     - Nếu `payment-service` đang lỗi mạng hoặc timeout: **Tuyệt đối không hủy bừa bãi!** Lùi lại và hoãn (postpone) retry sau 2 phút (`scheduleRetry(orderId, 2)`). *Nguyên tắc vàng: Thà chờ thêm vài phút còn hơn hủy nhầm đơn khách đã trả tiền*.
  2. **Lớp 2 - State Machine Protection**:
     Nếu nhận `payment.succeeded` cho đơn đã lỡ bị `CANCELLED`:
     - **Không được phép tự ý phục hồi đơn sang `CONFIRM`** (vì hàng có thể đã hoàn kho và bị người khác mua mất).
     - Thay vào đó, chuyển đơn sang trạng thái đặc biệt: **`OrderStatus.MANUAL_REFUND_NEEDED`**.
     - Bắn log `[CRITICAL ALERT]` để đội ngũ CSKH/Kế toán đối soát và hoàn tiền cho khách.

#### Bài toán 2: Hàng Tồn Kho Bị Khóa Mồ Côi (Orphaned REST Reservation)
- **Kịch bản**: `order-service` gọi REST sang `pet-service` để giữ chỗ (`reserveStock`/`reservePet`) thành công. Nhưng ngay sau đó, `order-service` bị sập nguồn hoặc lỗi kết nối DB trước khi kịp lưu Order vào DB. Vì chưa có DB transaction nên Outbox không có record để bắn `order.cancelled`. Hàng/pet bị treo ở trạng thái `RESERVED` vĩnh viễn.
- **Giải pháp Idempotency Key & Reconciliation Worker**:
  1. **Sinh trước `orderId` làm Idempotency Key**:
     `order-service` sinh `orderId = UUID.randomUUID()` ngay từ đầu và truyền sang `pet-service` qua REST call.
  2. **Bảng `reservations` tại `pet-service`**:
     Migration [`010_create_reservations.sql`](file:///home/nguyen/Documents/pet-3d-store/pet-service/src/main/resources/db/changelog/changes/010_create_reservations.sql) với ràng buộc `UNIQUE (order_id, item_type, item_id)` và thời hạn hết hạn (`expired_at = NOW() + 20 minutes`).
  3. **Bộ đối soát tự động [`OrphanedReservationReconciliationJob.java`](file:///home/nguyen/Documents/pet-3d-store/pet-service/src/main/java/com/petstore/petservice/infra/worker/OrphanedReservationReconciliationJob.java)**:
     - Chạy định kỳ mỗi 10 phút.
     - Tìm các reservation ở trạng thái `RESERVED` đã quá hạn 20 phút.
     - Gọi sang `order-service` qua `/private/orders/{id}/status`:
       - Nếu `order-service` phản hồi `NOT_FOUND` (đơn chưa từng được lưu vào DB) hoặc `CANCELLED`: Tự động hoàn lại số lượng tồn kho (`restoreStock`) hoặc trả pet về `AVAILABLE` (`restorePet`), sau đó chuyển trạng thái reservation sang `RELEASED`.
       - Nếu `order-service` phản hồi `CONFIRM`: Đồng bộ cập nhật reservation sang `CONFIRMED`.

---

### 🔹 Phase 5: Retention Cleanup & Sổ Tay Vận Hành (Runbook)

#### 1. Dọn Dẹp Dữ Liệu Định Kỳ (Data Retention Purge)
- Bảng `outbox_events` và `processed_events` nếu không dọn dẹp sẽ tăng trưởng vô hạn, làm chậm các câu lệnh `VACUUM` và phình to dung lượng ổ cứng.
- Triển khai [`ProcessedEventsCleanupJob.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/infra/worker/ProcessedEventsCleanupJob.java) và [`OrderOutboxPoller.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/infra/publisher/OrderOutboxPoller.java):
  - **Outbox Published Purge**: Chạy lúc `02:00 AM`, xóa các bản ghi `PUBLISHED` cũ hơn **7 ngày**. Giữ nguyên các bản ghi `FAILED` để điều tra.
  - **Processed Events Purge**: Chạy lúc `02:30 AM`, xóa các bản ghi deduplication cũ hơn **30 ngày**.
  - **Xóa theo vòng lặp batch (`LIMIT 1000`)**: Thay vì xóa 1 triệu dòng trong 1 câu lệnh gây lock bảng và nghẽn rollback segment, ta xóa từng đợt 1000 dòng cho đến khi hết.

#### 2. Sổ Tay Vận Hành Chuẩn SRE/DevOps
- Đã tạo tài liệu chi tiết: [`RUNBOOK_TRANSACTIONAL_OUTBOX.md`](file:///home/nguyen/Documents/pet-3d-store/docs/RUNBOOK_TRANSACTIONAL_OUTBOX.md).
- Cung cấp sẵn các câu lệnh SQL truy vấn sự cố, cURL gọi Admin Replay API với Keycloak token, quy trình xử lý đơn `MANUAL_REFUND_NEEDED`, và danh mục cảnh báo log alerts (`[CRITICAL ALERT]`, `[AUDIT]`).

---

## 3. Bản Đồ Mã Nguồn (Code Map)

Dưới đây là danh mục toàn bộ các file cốt lõi đã được xây dựng và kết nối trong dự án:

| Service | Thành Phần | File Đường Dẫn | Chức Năng Chính |
| :--- | :--- | :--- | :--- |
| **payment-service** | Liquibase | [`003_create_outbox_events.sql`](file:///home/nguyen/Documents/pet-3d-store/payment-service/src/main/resources/db/changelog/changes/003_create_outbox_events.sql) | Tạo bảng `outbox_events` & partial index |
| | Entity & Repo | [`OutboxEventEntity.java`](file:///home/nguyen/Documents/pet-3d-store/payment-service/src/main/java/com/petstore/paymentservice/infra/entity/OutboxEventEntity.java), [`JpaOutboxEventRepository.java`](file:///home/nguyen/Documents/pet-3d-store/payment-service/src/main/java/com/petstore/paymentservice/infra/repository/jpa/JpaOutboxEventRepository.java) | Query `SKIP LOCKED` và batch purge |
| | Poller Worker | [`PaymentOutboxPoller.java`](file:///home/nguyen/Documents/pet-3d-store/payment-service/src/main/java/com/petstore/paymentservice/infra/publisher/PaymentOutboxPoller.java) | Polling 1s, đồng bộ Kafka, fail-fast |
| | Admin API | [`AdminPaymentOutboxController.java`](file:///home/nguyen/Documents/pet-3d-store/payment-service/src/main/java/com/petstore/paymentservice/api/controller/priv/AdminPaymentOutboxController.java) | Replay event `FAILED` có audit log |
| | Status API | [`PrivatePaymentController.java`](file:///home/nguyen/Documents/pet-3d-store/payment-service/src/main/java/com/petstore/paymentservice/api/controller/priv/PrivatePaymentController.java) | Cho `order-service` kiểm tra chéo trạng thái |
| **order-service** | Liquibase | [`004_create_processed_events.sql`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/resources/db/changelog/changes/004_create_processed_events.sql), [`005_create_outbox_events.sql`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/resources/db/changelog/changes/005_create_outbox_events.sql) | Bảng chống trùng và bảng outbox |
| | Persistence | [`OrderPersistenceService.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/domain/service/OrderPersistenceService.java) | Lưu đơn + ghi Outbox trong cùng transaction |
| | Poller Worker | [`OrderOutboxPoller.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/infra/publisher/OrderOutboxPoller.java) | Polling bảo toàn thứ tự per-aggregate |
| | Timeout Worker | [`OrderPaymentTimeoutWorker.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/infra/worker/OrderPaymentTimeoutWorker.java) | Kiểm tra chéo payment trước khi hủy đơn |
| | Cleanup Worker | [`ProcessedEventsCleanupJob.java`](file:///home/nguyen/Documents/pet-3d-store/order-service/src/main/java/com/petstore/orderservice/infra/worker/ProcessedEventsCleanupJob.java) | Dọn dẹp `processed_events` cũ (>30 ngày) |
| **pet-service** | Liquibase | [`009_create_processed_events.sql`](file:///home/nguyen/Documents/pet-3d-store/pet-service/src/main/resources/db/changelog/changes/009_create_processed_events.sql), [`010_create_reservations.sql`](file:///home/nguyen/Documents/pet-3d-store/pet-service/src/main/resources/db/changelog/changes/010_create_reservations.sql) | Bảng chống trùng & quản lý reservation |
| | Consumer Logic | [`OrderEventProcessingServiceImpl.java`](file:///home/nguyen/Documents/pet-3d-store/pet-service/src/main/java/com/petstore/petservice/domain/service/impl/OrderEventProcessingServiceImpl.java) | Idempotent event processing |
| | Reconciliation | [`OrphanedReservationReconciliationJob.java`](file:///home/nguyen/Documents/pet-3d-store/pet-service/src/main/java/com/petstore/petservice/infra/worker/OrphanedReservationReconciliationJob.java) | Tự động giải phóng tồn kho mồ côi |
| | Cleanup Worker | [`ProcessedEventsCleanupJob.java`](file:///home/nguyen/Documents/pet-3d-store/pet-service/src/main/java/com/petstore/petservice/infra/worker/ProcessedEventsCleanupJob.java) | Dọn dẹp `processed_events` cũ (>30 ngày) |

---

## 4. Góc Ôn Luyện Kiến Thức Thực Chiến (Interview & Knowledge Check)

Dành cho bạn khi đi phỏng vấn vị trí Backend Developer về đề tài Microservices & Transactional Outbox:

1. **Câu hỏi:** *Tại sao lại dùng `SELECT ... FOR UPDATE SKIP LOCKED` thay vì Distributed Lock bằng Redis (Redisson)?*
   - **Trả lời:** Redis Lock phụ thuộc vào network call ngoài DB, có rủi ro mất lock khi Redis failover, GC pause kéo dài làm hết lease time, hoặc node worker bị chết đột ngột giữ lock. Ngược lại, `SKIP LOCKED` là tính năng native của PostgreSQL, row lock được gắn chặt vào vòng đời của chính Database Connection/Transaction. Khi worker chết, DB tự động rollback và nhả lock ngay lập tức mà không cần chờ timeout.

2. **Câu hỏi:** *Hệ thống phân tán có đảm bảo được Message Ordering tuyệt đối không? Giải quyết bằng cách nào?*
   - **Trả lời:** Không có ordering tuyệt đối 100% trong toàn hệ thống khi có retry và network failures. Ta giải quyết bằng 3 lớp phòng vệ: (1) Poller chặn không gửi event mới nếu event cũ hơn của cùng một aggregate còn đang lỗi/chờ retry; (2) Kafka Partition Key đặt bằng `orderId` để bảo toàn thứ tự ghi trên partition; (3) Tầng Consumer thiết kế theo State Machine (ví dụ: không bao giờ cập nhật lùi từ `CONFIRM` về `PENDING`).

3. **Câu hỏi:** *Nếu người dùng thanh toán thành công sau khi đơn hàng đã bị worker timeout hủy thì xử lý thế nào?*
   - **Trả lời:** Tuyệt đối không tự ý phục hồi đơn sang `CONFIRM` vì sản phẩm có thể đã được hoàn về kho và bán cho khách khác. Ta chuyển trạng thái đơn hàng sang `MANUAL_REFUND_NEEDED`, bắn log cảnh báo mức cao nhất `[CRITICAL ALERT]` và thông báo cho người dùng biết tiền sẽ được hoàn trả thủ công.
