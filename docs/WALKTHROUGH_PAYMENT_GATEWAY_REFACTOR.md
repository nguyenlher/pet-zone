# 📘 Walkthrough Kỹ Thuật: Tái Cấu Trúc Payment-Service Theo Mô Hình Command/Context Pattern & Gateway Capabilities (v2.1)

> **Dành cho:** Nguyen & Backend Engineering Team  
> **Dự án:** PetZone Microservices (`payment-service`, `order-service`)  
> **Phiên bản kiến trúc:** 2.1 (Production Grade)  
> **Phạm vi triển khai:** Triển khai hoàn chỉnh 3 phương thức thanh toán: **COD**, **VNPay**, và **SePay**  
> **Tài liệu tham chiếu:** [refactor-command-gateway-plan.md](file:///home/nguyen/.gemini/antigravity/brain/953e5ae4-34e7-4520-bcc9-6dbfc87ed92d/refactor-command-gateway-plan.md)

---

## 1. Bức Tranh Tổng Thể & Lý Do Tái Cấu Trúc

### 1.1 Những "Vết Gãy" Kiến Trúc Cũ Cần Xóa Bỏ
Trước đợt tái cấu trúc, mã nguồn thanh toán gặp 6 vấn đề lớn ảnh hưởng trực tiếp đến an toàn tài chính và khả năng mở rộng:

1. **Sai số kiểu dữ liệu tiền tệ (`double amount`)**:
   - Khai báo `double amount` trong Entity và DTO gây sai số dấu phẩy động nhị phân (vd: `0.1 + 0.2 = 0.30000000000000004`).
   - Cột DB `DECIMAL(10,2)` chỉ lưu tối đa ~100 triệu VND, không đủ cho các giao dịch thú cưng cao cấp hoặc hóa đơn lớn.
2. **Kênh Client Browser đơn phương chốt `SUCCESS`**:
   - Controller cũ đổi trạng thái sang `SUCCESS` ngay trong Return URL redirect của trình duyệt người dùng. Trình duyệt là môi trường không tin cậy (*untrusted client channel*), người dùng có thể giả mạo hoặc mạng lag làm mất dữ liệu.
3. **Mất hỗ trợ HTTP GET cho VNPay IPN**:
   - VNPay gọi IPN Server-to-Server bằng phương thức HTTP `GET` kèm Query Parameters, trong khi các cổng mới (SePay, MoMo, Stripe) gọi Webhook qua HTTP `POST` JSON body.
4. **Lỗ hổng mất thanh toán ở Inbox Pattern (Lost Payment Bug)**:
   - Nếu ghi bản ghi Inbox độc lập ngoài transaction nghiệp vụ, khi có lỗi hệ thống tạm thời mà bản ghi Inbox đã lưu, gateway retry lại sẽ bị Unique Constraint chặn đứng và bỏ qua, dẫn đến khách đã bị trừ tiền nhưng đơn không bao giờ được duyệt.
5. **Vi phạm Liskov Substitution Principle (LSP) với COD**:
   - Ép `COD` (thanh toán nội bộ hoãn lại) phải implement `PaymentStrategy` cùng các hàm xử lý URL, webhook, chữ ký của cổng thanh toán trực tuyến.
6. **Vi phạm Open/Closed Principle (Enum cứng)**:
   - Gộp chung `PaymentMethod` (phương thức) với nhà cung cấp (gateway), muốn thêm cổng mới (như SePay, MoMo) bắt buộc phải sửa Enum lõi và recompile service.

---

### 1.2 Kiến Trúc Mục Tiêu (Target Architecture v2.1)

Hệ thống được tái cấu trúc theo mô hình **Command/Context Pattern + Gateway Capabilities**:

```
┌────────────────────────────────────────────────────────────────────────┐
│                        API & Ingress Layer                             │
│  - PaymentPrivateApi: Nhận lệnh tạo đơn / hoàn tiền nội bộ             │
│  - UnifiedPaymentWebhookPublicApi: Nhận Webhook/IPN (POST & GET)       │
│  - PaymentReturnCallbackPublicApi: Nhận redirect trình duyệt (GET)     │
└───────────────────────────────────┬────────────────────────────────────┘
                                    │ Commands (Context DTO)
                                    ▼
┌────────────────────────────────────────────────────────────────────────┐
│             Payment Orchestration & Execution Service                  │
│  - PaymentRoutingService: Điều phối COD nội bộ vs Cổng trực tuyến      │
│  - PaymentExecutionService: Quản lý Transaction DB, State Machine      │
│  - PaymentInboxService: Ghi nhận webhook_events cùng Transaction       │
│  - PaymentOutboxService: Ghi outbox_events cùng Transaction (At-Least) │
└───────────────┬────────────────────────────────────────┬───────────────┘
                │ (COD)                                  │ (Online Gateways)
                ▼                                        ▼
┌───────────────────────────────┐     ┌──────────────────────────────────┐
│   Internal Payment Engine     │     │      PaymentGatewayRegistry      │
│  - CodPaymentProcessor        │     │  (Dynamic Map<String, Gateway>)  │
└───────────────────────────────┘     └──────────────────┬───────────────┘
                                                         │
               ┌─────────────────────────────────────────┼────────────────────────────────────────┐
               ▼                                         ▼                                        ▼
    ┌─────────────────────┐                   ┌─────────────────────┐                  ┌─────────────────────┐
    │    VNPayGateway     │                   │    SePayGateway     │                  │   Future Gateways   │
    │  (QueryableGateway, │                   │  (QueryableGateway) │                  │  (MoMo, Stripe...)  │
    │   RefundableGateway)│                   │                     │                  │                     │
    └─────────────────────┘                   └─────────────────────┘                  └─────────────────────┘
```

---

## 2. Chi Tiết Triển Khai Từng Thành Phần (Deep-Dive)

---

### 🔹 Thành Phần 1: Chuẩn Hóa Tiền Tệ & Database Schemas

#### 1. Nguyên Tắc Tiền Tệ:
- Sử dụng `BigDecimal` cho toàn bộ Entity, Command, DTO và Service.
- Cấu hình Scale chuẩn hóa:
  - **VND**: `scale = 0`, `RoundingMode.HALF_UP`.
  - **USD**: `scale = 2`, `RoundingMode.HALF_UP`.
- Quy tắc chuyển đổi theo cổng:
  - **VNPay**: Nhân 100 (`amount.longValue() * 100L`).
  - **SePay (VietQR)**: Số tiền nguyên dương chuẩn VND.

#### 2. Cập Nhật Entity:
- [`PaymentEntity.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/infra/entity/PaymentEntity.java):
  ```java
  @Column(name = "amount", nullable = false)
  BigDecimal amount;

  @Column(name = "currency", length = 10, nullable = false)
  String currency = "VND";

  @Column(name = "total_refunded_amount", nullable = false)
  BigDecimal totalRefundedAmount = BigDecimal.ZERO;

  @Column(name = "accumulated_paid_amount", nullable = false)
  BigDecimal accumulatedPaidAmount = BigDecimal.ZERO;

  @Column(name = "overpaid_amount", nullable = false)
  BigDecimal overpaidAmount = BigDecimal.ZERO;

  @Column(name = "payment_type", length = 30)
  String paymentType;

  @Version
  @Column(name = "version")
  Integer version; // Optimistic Locking chống race condition
  ```
- Đồng bộ mô hình Domain: [`Payment.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/Payment.java).

#### 3. Liquibase Changesets Mới:
- [`004_payment_currency_numeric.sql`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/resources/db/changelog/changes/004_payment_currency_numeric.sql):
  - Kích hoạt extension `pgcrypto`.
  - Nâng cấp cột `amount` sang `NUMERIC(15, 2)`.
  - Thêm các cột theo dõi đối soát và backfill dữ liệu cũ:
    ```sql
    UPDATE payments SET payment_type = 'COD' WHERE payment_method = 'COD';
    UPDATE payments SET payment_type = 'EWALLET' WHERE payment_method = 'VNPAY';
    UPDATE payments SET payment_type = 'BANK_TRANSFER' WHERE payment_method IN ('BANK_TRANSFER', 'SEPAY');
    ```
- [`005_state_machine_and_attempts.sql`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/resources/db/changelog/changes/005_state_machine_and_attempts.sql):
  - Tạo bảng `payment_attempts` quản lý lịch sử các lần thử thanh toán.
  - Ràng buộc: `CONSTRAINT fk_attempts_payment FOREIGN KEY (...) REFERENCES payments(id) ON DELETE RESTRICT`.
  - Backfill dữ liệu `payment_attempts` từ các giao dịch cũ trong `payments`.
- [`006_webhook_inbox_and_refunds.sql`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/resources/db/changelog/changes/006_webhook_inbox_and_refunds.sql):
  - Tạo bảng `webhook_events` (Inbox Pattern) với `CONSTRAINT uq_gateway_event UNIQUE (gateway_code, gateway_event_id)` và cột `payment_id` nullable.
  - Tạo bảng `refunds` với khóa `idempotency_key` duy nhất và kiểm tra `refund_amount > 0`.
- Master changelog: [`db.changelog-master.yaml`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/resources/db/changelog/db.changelog-master.yaml).

---

### 🔹 Thành Phần 2: Core Commands & Gateway Capabilities

#### 1. Nhóm Command & Result DTOs (Gói `domain.model.command`):
- [`PaymentInitCommand.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/PaymentInitCommand.java): Đóng gói ngữ cảnh tạo phiên thanh toán (`orderId`, `userId`, `gatewayCode`, `amount: BigDecimal`, `currency`, `clientIp`, `returnUrl`).
- [`PaymentInitResult.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/PaymentInitResult.java): Trả về kết quả khởi tạo (`transactionId`, `paymentUrl`, `displayType`: `REDIRECT_URL` / `EMBEDDED_QR` / `NONE`).
- [`PaymentWebhookCommand.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/PaymentWebhookCommand.java): Nhận dữ liệu webhook thô gồm `httpMethod` (GET/POST), `rawPayload` (chuỗi byte/JSON gốc), `queryParams` và `headers`.
- [`NormalizedPaymentEvent.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/NormalizedPaymentEvent.java): Sự kiện chuẩn hóa sau khi Gateway parse và verify chữ ký thành công.
- [`WebhookAck.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/WebhookAck.java): Phản hồi kỹ thuật gửi ngược lại cho Gateway (`httpStatus`, `responseBody`, `contentType`).
- [`PaymentReturnCommand.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/PaymentReturnCommand.java) & [`PaymentReturnResult.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/PaymentReturnResult.java): Xử lý hiển thị kết quả cho trình duyệt.
- [`PaymentQueryCommand.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/PaymentQueryCommand.java) & [`PaymentQueryResult.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/PaymentQueryResult.java): Dùng cho đối soát chủ động.
- [`PaymentRefundCommand.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/PaymentRefundCommand.java) & [`PaymentRefundResult.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/model/command/PaymentRefundResult.java): Xử lý hoàn tiền.

#### 2. Phân Tách Capability Interfaces (Gói `domain.gateway`):
- [`PaymentGateway.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/gateway/PaymentGateway.java): Interface cốt lõi bắt buộc cho mọi cổng trực tuyến:
  - `String getGatewayCode()`
  - `PaymentInitResult initPayment(PaymentInitCommand command)`
  - `NormalizedPaymentEvent parseAndVerifyWebhook(PaymentWebhookCommand command)`
  - `WebhookAck buildWebhookAck(NormalizedPaymentEvent event)`
  - `PaymentReturnResult handleReturn(PaymentReturnCommand command)`
- [`QueryableGateway.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/gateway/QueryableGateway.java): Mở rộng năng lực `queryTransaction(...)`.
- [`RefundableGateway.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/gateway/RefundableGateway.java): Mở rộng năng lực `refund(...)`.
- [`PaymentGatewayRegistry.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/gateway/PaymentGatewayRegistry.java):
  - Tự động nạp danh sách `List<PaymentGateway>` qua Spring Constructor Injection.
  - **Fail-fast**: Ném `IllegalStateException` lúc khởi động nếu phát hiện 2 gateway cùng mã `gatewayCode`.
  - Cung cấp phương thức `findCapability(code, CapabilityClass.class)`.

---

### 🔹 Thành Phần 3: Hiện Thực 3 Loại Thanh Toán (COD, VNPay, SePay)

#### 1. COD (Thanh Toán Khi Nhận Hàng - Internal Deferred Payment):
- [`CodPaymentProcessor.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/service/internal/CodPaymentProcessor.java):
  - Tách biệt hoàn toàn khỏi Online Gateway pipeline.
  - Khi tạo đơn: Tạo bản ghi `Payment` với `status = PENDING`, `paymentType = "COD"`, `displayType = "NONE"`. Không sinh `payment_url`.
  - Khi giao hàng thành công: `order-service` gọi API nội bộ `POST /private/payments/orders/{orderId}/confirm-cod`. Hệ thống chuyển `payment.status` sang `SUCCESS` và bắn outbox event `payment.succeeded`.

#### 2. VNPay (Redirect Gateway):
- [`VNPayGateway.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/infra/gateway/vnpay/VNPayGateway.java):
  - Implements: `PaymentGateway`, `QueryableGateway`, `RefundableGateway`.
  - `initPayment`: Tạo chuỗi tham số sắp xếp theo bảng chữ cái (TreeMap), nhân số tiền với 100, băm HMAC SHA512 bằng secret key và trả về redirect URL.
  - `parseAndVerifyWebhook`:
    - Hỗ trợ cả **HTTP GET** (kênh IPN thực tế của VNPay) và POST.
    - So sánh chữ ký an toàn bằng `MessageDigest.isEqual(...)` để triệt tiêu lỗ hổng Timing Attack.
    - Định nghĩa `eventId = vnp_TransactionNo + "_" + vnp_TxnRef`.
    - Trả về `WebhookAck`: `{"RspCode": "00", "Message": "Confirm Success"}` hoặc `RspCode: 97` khi sai chữ ký.

#### 3. SePay (In-App Dynamic VietQR):
- [`SePayGateway.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/infra/gateway/sepay/SePayGateway.java):
  - Implements: `PaymentGateway`, `QueryableGateway`.
  - Cấu hình: [`SePayProperties.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/utils/properties/SePayProperties.java) nạp từ `application.yml` (`sepay.account-number`, `bank-code`, `api-key`, `content-prefix: PZ`).
  - `initPayment`:
    - Sinh mã chuyển khoản chuẩn: `PZ` + 8 ký tự đầu không gạch ngang của `orderId` (ví dụ `PZ12345678`).
    - Tạo URL ảnh VietQR: `https://qr.sepay.vn/img?acc=...&bank=...&amount=...&des=PZ12345678&template=compact2`.
    - Trả về `displayType = "EMBEDDED_QR"`.
  - `parseAndVerifyWebhook`:
    - Xác thực bảo mật qua Header `Authorization: Apikey <SEPAY_API_KEY>`.
    - Lọc bỏ giao dịch tiền ra (`transferType != "in"`).
    - Trích xuất mã giao dịch bằng Regex `(?i)PZ([A-Z0-9]{8})`.
    - Định nghĩa `eventId = String.valueOf(request.getId())`.
    - Trả về `WebhookAck`: `{"success": true, "message": "SePay webhook processed"}`.

---

### 🔹 Thành Phần 4: State Machine & Orchestration Service

#### 1. Ma Trận Chuyển Trạng Thái:
- [`PaymentStateMachine.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/service/statemachine/PaymentStateMachine.java):
  - `PENDING` ➔ `SUCCESS | FAILED | EXPIRED | CANCELLED`
  - `SUCCESS` ➔ `REFUND_PENDING`
  - `REFUND_PENDING` ➔ `PARTIALLY_REFUNDED | REFUNDED | SUCCESS` (khi gateway từ chối)
  - `PARTIALLY_REFUNDED` ➔ `REFUND_PENDING` (cho phép hoàn tiền nhiều lần)
  - Chặn đứng các chuyển đổi bất hợp lệ (ví dụ: `EXPIRED` ➔ `SUCCESS`, `SUCCESS` ➔ `FAILED`).

#### 2. Xử Lý Webhook Cùng Transaction (Khắc Phục Lỗi Mất Giao Dịch):
- [`PaymentExecutionService.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/service/PaymentExecutionService.java):
  - Phương thức `processWebhookEvent` được bọc trong **`@Transactional` duy nhất**:
    1. Kiểm tra Inbox: `webhookEventRepository.findByGatewayCodeAndGatewayEventId(...)`. Nếu đã `PROCESSED`, trả về `true` ngay lập tức (Idempotent).
    2. Ghi bản ghi vào `webhook_events`.
    3. Tra cứu `Payment` bằng `transactionId`. Nếu không tìm thấy, đánh dấu `MANUAL_RECONCILIATION_REQUIRED` và commit an toàn để gateway không retry vô ích.
    4. Kiểm tra số tiền:
       - Nếu chuyển thiếu: Ghi nhận `accumulated_paid_amount`, đánh dấu `INSUFFICIENT_AMOUNT`, giữ trạng thái `PENDING`.
       - Nếu chuyển thừa: Ghi nhận `overpaid_amount`, chuyển trạng thái `SUCCESS` và ghi log cảnh báo hoàn tiền thừa.
    5. Cập nhật `payment.status = SUCCESS` qua State Machine.
    6. Ghi bản ghi vào `outbox_events` (topic `payment.succeeded`).
  - **Lợi ích**: Nếu xảy ra lỗi DB hoặc timeout, toàn bộ transaction (kể cả bản ghi Inbox) bị rollback. Khi gateway retry, hệ thống sẽ tiếp nhận và xử lý lại bình thường, loại bỏ nguy cơ mất giao dịch.

#### 3. Luồng Hoàn Tiền Phi Phong Bế DB (Non-blocking DB Transaction):
- `executeRefund(PaymentRefundCommand)`:
  - **Transaction 1**: Kiểm tra hạn mức (`totalRefunded + refundAmount <= payment.amount`), tạo bản ghi `refunds` trạng thái `PENDING`, chuyển payment sang `REFUND_PENDING`, rồi COMMIT ngay.
  - **Gọi Gateway API**: Gọi `gateway.refund(...)` **ngoài transaction DB**, tránh giữ kết nối connection pool nếu gateway phản hồi chậm.
  - **Transaction 2**: Nhận kết quả từ gateway, mở transaction mới cập nhật `refunds(COMPLETED/FAILED)`, cập nhật trạng thái `payment(REFUNDED/PARTIALLY_REFUNDED)`, và ghi outbox `payment.refunded`.
  - **Manual Refund (Hoàn tiền thủ công cho SePay/VietQR)**: Khi truyền `refundChannel = "MANUAL"`, kế toán chuyển khoản tay và ghi nhận mã tham chiếu `bankReferenceNo`, hệ thống chốt hoàn tiền ngay trong DB mà không cần gọi API cổng.

#### 4. Điều Phối Khởi Tạo:
- [`PaymentRoutingService.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/domain/service/PaymentRoutingService.java):
  - Kiểm tra nếu `COD` thì gọi `CodPaymentProcessor`.
  - Nếu là cổng trực tuyến, gọi `PaymentGatewayRegistry`, khởi tạo phiên và lưu vết bản ghi `payment_attempts`.

---

### 🔹 Thành Phần 5: API Ingress Controllers

- [`UnifiedPaymentWebhookPublicApi.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/api/rest/publ/UnifiedPaymentWebhookPublicApi.java):
  - Mapped: `@RequestMapping(value = "/public/payments/webhook/{gateway}", method = {RequestMethod.POST, RequestMethod.GET})`.
  - Hỗ trợ cả Webhook POST (SePay) và IPN GET (VNPay).
  - Tự động gom headers, query params và raw payload để chuyển vào `PaymentWebhookCommand`.
- [`PaymentReturnCallbackPublicApi.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/api/rest/publ/PaymentReturnCallbackPublicApi.java):
  - Mapped: `GET /public/payments/callback/{gateway}`.
  - Nhận redirect trình duyệt. Tuyệt đối không tự ý cập nhật DB sang `SUCCESS`. Chỉ tra cứu trạng thái hoặc gọi `queryTransaction` đối soát trước khi trả về kết quả hiển thị cho khách hàng.
- [`PaymentPrivateApi.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/api/rest/priv/PaymentPrivateApi.java):
  - Bổ sung API nội bộ cho `order-service`:
    - `POST /private/payments`: Tạo phiên thanh toán.
    - `POST /private/payments/orders/{orderId}/confirm-cod`: Xác nhận thanh toán tiền mặt COD khi giao hàng thành công.
    - `POST /private/payments/{id}/refund`: Kích hoạt hoàn tiền.
- [`PaymentPublicApi.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/main/java/com/petstore/paymentservice/api/rest/publ/PaymentPublicApi.java):
  - Duy trì backward-compatibility cho các endpoint cũ (`/public/payments/callback/{method}` và `/public/payments/ipn/{method}`).

---

## 3. Chiến Lược Kiểm Thử & Kết Quả Xác Minh (Verification)

### 3.1 Ma Trận Unit Tests (`PaymentGatewaysTest.java`)
Được triển khai tại [`PaymentGatewaysTest.java`](file:///home/nguyen/Documents/Code/pet-zone/payment-service/src/test/java/com/petstore/paymentservice/unit/PaymentGatewaysTest.java):

| STT | Tên Test Case | Mục đích kiểm thử | Kết quả |
| :---: | :--- | :--- | :---: |
| 1 | `codPaymentProcessor_CreatesPendingPayment` | Kiểm tra COD tạo bản ghi PENDING không có URL thanh toán | **PASSED** |
| 2 | `vnPayGateway_InitPayment_GeneratesSignedUrl` | Kiểm tra VNPay tạo URL thanh toán kèm chữ ký HMAC và amount x 100 | **PASSED** |
| 3 | `vnPayGateway_ParseAndVerifyWebhook_ValidSignature` | Kiểm tra giải mã VNPay IPN GET với chữ ký hợp lệ và trả về RspCode 00 | **PASSED** |
| 4 | `vnPayGateway_ParseAndVerifyWebhook_TamperedSignature_ThrowsSecurityException` | Kiểm tra từ chối và ném `SecurityException` khi chữ ký VNPay bị sửa đổi | **PASSED** |
| 5 | `sePayGateway_InitPayment_GeneratesVietQrUrl` | Kiểm tra SePay tạo URL ảnh VietQR kèm tiền tố `PZ` và cú pháp chuẩn | **PASSED** |
| 6 | `sePayGateway_ParseAndVerifyWebhook_ValidPayloadAndAuth` | Kiểm tra tiếp nhận Webhook POST SePay với Header `Authorization: Apikey` | **PASSED** |
| 7 | `sePayGateway_ParseAndVerifyWebhook_InvalidApiKey_ThrowsSecurityException` | Kiểm tra từ chối Webhook SePay khi sai API Key | **PASSED** |
| 8 | `paymentStateMachine_ValidAndInvalidTransitions` | Kiểm tra ma trận State Machine (chấp nhận hợp lệ, ném lỗi khi chuyển sai thứ tự) | **PASSED** |

### 3.2 Kết Quả Chạy Toàn Bộ Test Suite:
```
[INFO] Running com.petstore.paymentservice.unit.PaymentOutboxServiceImplTest
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.petstore.paymentservice.unit.PaymentGatewaysTest
[INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.petstore.paymentservice.unit.PaymentPublisherImplTest
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.petstore.paymentservice.unit.PaymentOutboxPollerTest
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0
[INFO] 
[INFO] Results:
[INFO] Tests run: 16, Failures: 0, Errors: 0, Skipped: 0
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
```

---

## 4. Hướng Dẫn Vận Hành & Khuyến Nghị Go-Live

1. **Cấu Hình Môi Trường**:
   Bổ sung các biến môi trường sau vào file `.env` hoặc hệ thống triển khai:
   ```env
   # VNPay Configuration
   VNPAY_TMN_CODE=LPY4D96Y
   VNPAY_HASH_SECRET=YOUR_VNPAY_HASH_SECRET
   VNPAY_PAY_URL=https://sandbox.vnpayment.vn/paymentv2/vpcpay.html
   VNPAY_RETURN_URL=http://localhost:3000/payment/callback
   VNPAY_IPN_URL=https://your-domain.com/api/public/payments/webhook/vnpay

   # SePay Configuration
   SEPAY_ACCOUNT_NUMBER=0333898867
   SEPAY_BANK_CODE=MBBank
   SEPAY_ACCOUNT_NAME=NGUYEN VAN A
   SEPAY_API_KEY=YOUR_SEPAY_API_KEY
   SEPAY_CONTENT_PREFIX=PZ
   ```

2. **Cấu Hình Trên Cổng Thanh Toán**:
   - **VNPay Portal**: Cài đặt IPN URL trỏ về:  
     `https://<DOMAIN>/api/public/payments/webhook/vnpay` (Kênh GET Server-to-Server).
   - **SePay Dashboard**: Cài đặt Webhook URL trỏ về:  
     `https://<DOMAIN>/api/public/payments/webhook/sepay` (Kênh POST Server-to-Server kèm Authorization Apikey).
   - **Môi trường Dev Local**: Sử dụng `ngrok` expose port 8090 của API Gateway:  
     `ngrok http 8090` -> Lấy URL ngrok cấu hình vào Webhook của SePay.

