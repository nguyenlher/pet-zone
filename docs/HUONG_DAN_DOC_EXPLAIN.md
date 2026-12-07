# Hướng dẫn đọc & hiểu kết quả EXPLAIN (PostgreSQL)

Tài liệu này giải thích cách đọc `EXPLAIN` / `EXPLAIN ANALYZE` từ con số 0, kèm ví dụ thật lấy từ query `pets` của PetZone.

---

## 1. EXPLAIN trả về cái gì?

Một plan là **cây các node**. Mỗi node là một bước thực thi:

```text
Limit
 └─ Unique
     └─ Incremental Sort
         └─ Nested Loop Left Join
             ├─ Index Scan on pets
             └─ Index Only Scan on pet_product_images
```

Cây được in **thụt lề**: node con nằm dưới node cha. Node **sâu nhất thực thi trước**, kết quả truyền lên cha.

Có 2 chế độ:

| Lệnh | Có chạy query? | Có `actual`? | Dùng khi nào |
|---|---|---|---|
| `EXPLAIN query` | Không | Không | Ước lượng nhanh, query ghi |
| `EXPLAIN ANALYZE query` | Có | Có | Đo thật trên dev/staging |
| `EXPLAIN (ANALYZE, BUFFERS) query` | Có | Có + I/O | Khuyến nghị |
| `EXPLAIN (ANALYZE, BUFFERS, VERBOSE, SETTINGS)` | Có | Đầy đủ nhất | Khi cần soi kỹ |

> `EXPLAIN ANALYZE` **thực sự chạy query**. Với `UPDATE/DELETE/INSERT`, hãy bọc transaction và rollback:
> ```sql
> BEGIN;
> EXPLAIN (ANALYZE, BUFFERS) UPDATE ...;
> ROLLBACK;
> ```

---

## 2. Giải mã một dòng plan

Ví dụ:

```text
Index Scan using idx_pets_created_at on pets p
  (cost=0.29..6358.96 rows=4001 width=176)
  (actual time=42.703..42.704 rows=0 loops=1)
  Filter: ((price >= '1000000') AND (status = 'AVAILABLE')
           AND (lower(name) ~~ '%cho%'::text))
  Rows Removed by Filter: 100019
  Buffers: shared hit=2503 read=275
```

| Thành phần | Ý nghĩa |
|---|---|
| `Index Scan using ...` | Cách truy cập dữ liệu |
| `cost=0.29..6358.96` | Chi phí **ước lượng**: `startup..total`. Đây **không phải ms**, chỉ là đơn vị tương đối |
| `rows=4001` | Số dòng **ước lượng** node trả ra (mỗi lần lặp) |
| `width=176` | Ước lượng trung bình 1 dòng rộng bao nhiêu byte |
| `actual time=42.703..42.704` | Thời gian **thật** (ms): `startup..total`, trung bình mỗi lần lặp |
| `rows=0` | Số dòng **thật** trả ra (mỗi lần lặp) |
| `loops=1` | Node được thực thi bao nhiêu lần |
| `Filter:` | Điều kiện lọc **sau khi** đã đọc dòng |
| `Rows Removed by Filter:` | Số dòng bị loại bởi `Filter` |
| `Buffers: shared hit=... read=...` | Số block 8KB đọc từ cache / từ disk |

### Quy tắc vàng về `loops`

```text
Tổng thời gian node ≈ actual time (total) × loops
```

Ví dụ:

```text
actual time=0.002..0.002 rows=0 loops=33
```

Không phải 0.002 ms, mà khoảng `0.002 × 33 = 0.066 ms` cho toàn bộ 33 lần.

### `cost` không phải mili-giây

`cost` được tính từ các hằng số như:

```text
seq_page_cost = 1.0
random_page_cost = 4.0
cpu_tuple_cost = 0.01
```

Vì vậy `cost=6358` không có nghĩa là 6358 ms. Chỉ dùng `cost` để **so sánh các plan với nhau**, còn đo thật phải xem `actual time`.

### `rows` ước lượng vs thật

Đây là chỗ hay bị lừa nhất:

```text
rows=4001   ← planner nghĩ sẽ có 4001 dòng
rows=0      ← thực tế không có dòng nào
```

Nếu lệch trên **10 lần**, planner rất dễ chọn sai chiến lược. Nguyên nhân thường gặp:

- Thống kê cũ → chạy `ANALYZE ten_bang;`
- Dữ liệu phân bố lệch → tăng `ALTER TABLE ... ALTER COLUMN ... SET STATISTICS 500;`
- Điều kiện phức tạp (`OR`, `LIKE '%...%'`, hàm) → planner khó ước lượng.

---

## 3. Đọc cây theo thứ tự nào?

### Khi tìm node chậm

1. Nhìn tất cả node có `actual time`.
2. Tính `actual total × loops` cho từng node.
3. Node nào tốn nhiều ms nhất → đó là node cần sửa.
4. Node **sâu nhất** thường là nơi đọc dữ liệu (scan), nên bắt đầu từ đó.

### Khi tìm nguyên nhân

Đi từ **trong ra ngoài**:

```text
Index Scan on pets          ← đọc dữ liệu
  ↑
Nested Loop Left Join       ← join
  ↑
Incremental Sort            ← sort
  ↑
Unique                      ← DISTINCT
  ↑
Limit                       ← cắt 8 dòng
```

Node cha không tự làm chậm. Nó chậm vì node con trả về quá nhiều dòng hoặc phải chờ I/O.

---

## 4. Từ điển các node thường gặp

### Scan (đọc dữ liệu)

| Node | Cách hoạt động | Khi nào tốt | Khi nào xấu |
|---|---|---|---|
| `Seq Scan` | Đọc tuần tự toàn bảng | Bảng nhỏ, cần phần lớn dữ liệu | Bảng lớn + filter chọn lọc ít dòng |
| `Index Scan` | Duyệt index → lấy từng dòng trong heap | Điều kiện chọn lọc cao | Trả về nhiều dòng → random I/O nhiều |
| `Index Only Scan` | Chỉ đọc index, không đọc heap | Query chỉ cần cột trong index | `Heap Fetches` cao (bảng chưa vacuum) |
| `Bitmap Index Scan` | Duyệt index tạo bitmap vị trí dòng | Chọn lọc trung bình, nhiều index kết hợp | Bitmap quá lớn → `Recheck Cond` nhiều |
| `Bitmap Heap Scan` | Đọc heap theo bitmap, thứ tự vật lý | Giảm random I/O so với Index Scan | Vẫn phải đọc nhiều block |
| `Tid Scan` | Đọc theo vị trí vật lý cụ thể | Query theo `ctid` | Hiếm dùng |

### Join

| Node | Cách hoạt động | Khi nào tốt |
|---|---|---|
| `Nested Loop` | Với mỗi dòng ngoài, quét bảng trong | Bảng ngoài nhỏ + bảng trong có index |
| `Hash Join` | Build hash từ bảng nhỏ, probe bảng lớn | Join bảng lớn không sort, đủ `work_mem` |
| `Merge Join` | Sort 2 bên rồi merge | Hai bên đã sort sẵn hoặc có index sort |

### Sort / Group / Unique

| Node | Ý nghĩa | Lưu ý |
|---|---|---|
| `Sort` | Sắp xếp | `Sort Method: external merge Disk` = tràn disk |
| `Incremental Sort` | Tận dụng dữ liệu đã sort một phần | `Presorted Key` cho biết đã sort theo cột nào |
| `Unique` | Loại trùng (thường do `DISTINCT`) | Có thể phải sort toàn bộ |
| `HashAggregate` | `GROUP BY` bằng hash | Cần `work_mem` |
| `GroupAggregate` | `GROUP BY` trên dữ liệu đã sort | Tốt khi đã có index sort |

### Khác

| Node | Ý nghĩa |
|---|---|
| `Limit` | Dừng sớm sau N dòng |
| `Gather` / `Gather Merge` | Gom kết quả từ parallel workers |
| `Materialize` | Cache kết quả node con cho nested loop |
| `Memoize` | Cache kết quả theo key (PG 14+) |
| `CTE Scan` | Đọc kết quả CTE |

---

## 5. Các "cờ đỏ" cần nhìn ngay

| Dấu hiệu | Nghĩa | Hành động |
|---|---|---|
| `Seq Scan` trên bảng lớn + `Rows Removed by Filter` lớn | Quét cả bảng rồi lọc | Thêm index đúng cột/ biểu thức |
| `rows` ước lượng lệch `rows` thật > 10× | Thống kê tệ | `ANALYZE`, tăng statistics |
| `Sort Method: external merge Disk` | Sort tràn disk | Tăng `work_mem` hoặc thêm index sort |
| `Heap Fetches` cao ở `Index Only Scan` | Visibility map kém | `VACUUM (ANALYZE)` bảng |
| `Nested Loop` với `loops` rất lớn | Lặp quá nhiều | Index bảng trong hoặc đổi join |
| `Rows Removed by Join Filter` lớn | Join lọc quá nhiều | Kiểm tra điều kiện/join order |
| `Buffers: shared read` cao, `hit` thấp | Đọc disk nhiều | Index, cache, giảm rows |
| Điều kiện nằm ở `Filter` thay vì `Index Cond` | Index không dùng cho điều kiện đó | Tạo index phù hợp (hàm, kiểu) |
| `never executed` | Node không chạy (nhánh rỗng) | Thường không phải lỗi |

### `Index Cond` vs `Filter`

```text
Index Cond: (lower(name) ~~ '%perf%')
Filter: (status = 'AVAILABLE')
```

- `Index Cond`: điều kiện được index xử lý → **tốt**.
- `Filter`: đọc dòng rồi mới lọc → **tốn I/O**.

Nếu điều kiện quan trọng nằm ở `Filter`, index chưa hỗ trợ nó.

### `Rows Removed by Filter`

```text
Rows Removed by Filter: 100019
```

Nghĩa là đã đọc 100.019 dòng rồi loại hết. Nếu con số này xấp xỉ số dòng bảng → gần như chắc chắn thiếu index.

### `Buffers`

Mỗi block = 8KB.

```text
shared hit=2531 read=275
```

Tổng `(2531 + 275) × 8KB ≈ 22.4 MB`.

- `hit`: tìm thấy trong `shared_buffers` (RAM).
- `read`: phải đọc từ OS/disk.
- `dirtied`: block bị sửa.
- `written`: block bị ghi ra.
- `temp read/written`: đọc/ghi file tạm (sort/hash tràn disk).

---

## 6. Ví dụ thật: plan `pets` của bạn

### Plan ban đầu

```text
Limit  (cost=2.21..16.99 rows=8) (actual time=42.855..42.856 rows=0 loops=1)
  Buffers: shared hit=2531 read=275
  ->  Unique  (cost=2.21..7395.22 rows=4001) (actual time=42.854..42.855 rows=0 loops=1)
        ->  Incremental Sort  (cost=2.21..7235.18 rows=4001)
              Sort Key: p.created_at DESC, p.id, ...
              Presorted Key: p.created_at
              ->  Nested Loop Left Join  (actual time=42.704..42.705 rows=0 loops=1)
                    ->  Index Scan using idx_pets_created_at on pets p
                          (actual time=42.703..42.704 rows=0 loops=1)
                          Filter: (price >= 1000000 AND price <= 30000000
                                   AND status = 'AVAILABLE'
                                   AND lower(name) ~~ '%cho%')
                          Rows Removed by Filter: 100019
                          Buffers: shared hit=2503 read=275
                    ->  Index Only Scan using idx_pet_product_images_display_order
                          (never executed)
```

### Đọc từng bước

1. **`Limit`** mong 8 dòng, thực tế 0 dòng. Thời gian 42.8ms.
2. **`Unique`** do `DISTINCT`. Planner ước 4001 dòng, thực tế 0.
3. **`Incremental Sort`** tận dụng `idx_pets_created_at` (đã sort theo `created_at`), rồi sort thêm các cột còn lại để loại trùng.
4. **`Nested Loop Left Join`** thực tế 0 dòng → join với ảnh **không chạy** (`never executed`).
5. **`Index Scan using idx_pets_created_at`** là node chậm:
   - Nó quét theo `created_at` để thoả `ORDER BY`.
   - `Filter` loại bỏ **100.019 dòng**.
   - Vì `%cho%` khớp 0 dòng, nó phải quét **toàn bộ bảng**.
6. **`Buffers`** ~22.4 MB đọc.
7. **`Execution Time: 42.999 ms`** gần như toàn bộ nằm ở bước 5.

### Kết luận

- Không phải `idx_pets_created_at` yếu; nó chỉ giúp `ORDER BY`.
- Thiếu index cho `lower(name)` (`idx_pets_name_trgm` hiện có là trên `name`, không dùng được cho `lower(name)`).
- Keyword `%cho%` khớp 0 dòng nên đây là trường hợp xấu nhất.
- `DISTINCT` + join ảnh tạo thêm `Unique` + `Incremental Sort`, nhưng không phải nguyên nhân chính.

### Sau khi thêm index

```text
Limit
 └─ Unique
     └─ Sort
         └─ Hash Left Join
             ├─ Bitmap Heap Scan on pets
             │    Recheck Cond: lower(name) ~~ '%perf pet 12345%'
             │    -> Bitmap Index Scan on idx_pets_name_lower_trgm
             └─ Hash (pet_product_images)
```

Đọc:

- `Bitmap Index Scan` + `Index Cond` → index trigram đang được dùng để lọc `lower(name)`.
- `Bitmap Heap Scan` + `Recheck Cond` → đọc các dòng khớp từ heap.
- `Sort` + `Unique` vẫn còn do `DISTINCT`, nhưng chỉ trên vài dòng nên rất nhẹ.
- `Execution Time` giảm từ **43 ms** xuống **~7 ms** (keyword chọn lọc) hoặc **0.37 ms** (không khớp dòng nào).

---

## 7. Cách so sánh 2 plan cho đúng

1. **Cùng dữ liệu**, cùng tham số, cùng index.
2. Chạy `EXPLAIN (ANALYZE, BUFFERS)` **2 lần**:
   - Lần 1: còn đọc disk.
   - Lần 2: dữ liệu đã nằm trong `shared_buffers`.
3. So sánh:
   - `Execution Time`
   - `Rows Removed by Filter`
   - `Buffers: shared read` (càng thấp càng tốt)
   - Node scan: `Seq Scan` → `Index/Bitmap Scan`
   - `Sort Method`
4. Đừng so `cost` giữa 2 lần chạy; `cost` chỉ phụ thuộc thống kê và cấu hình.

---

## 8. Checklist đọc plan trong 60 giây

1. Node nào có `actual time (total) × loops` lớn nhất?
2. Node đó là `Seq Scan` hay `Index Scan`?
3. Có `Rows Removed by Filter` lớn không?
4. `rows` ước lượng có lệch `rows` thật > 10× không?
5. Điều kiện chính nằm ở `Index Cond` hay `Filter`?
6. `Sort Method` có phải `external merge Disk` không?
7. `Buffers: shared read` có cao bất thường không?
8. Có `Heap Fetches` cao ở `Index Only Scan` không?
9. Có `Nested Loop` với `loops` lớn không?
10. Chạy `ANALYZE` rồi EXPLAIN lại trước khi kết luận.

---

## 9. Mẫu lệnh nên dùng

```sql
-- Đầy đủ, khuyến nghị
EXPLAIN (ANALYZE, BUFFERS)
SELECT ...;

-- Kèm thông tin cấu hình ảnh hưởng plan
EXPLAIN (ANALYZE, BUFFERS, VERBOSE, SETTINGS)
SELECT ...;

-- Dạng JSON (DBeaver hoặc tool khác dễ parse)
EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON)
SELECT ...;

-- Query ghi: chạy rồi rollback
BEGIN;
EXPLAIN (ANALYZE, BUFFERS)
UPDATE ...;
ROLLBACK;

-- Cập nhật thống kê sau khi thay đổi dữ liệu/index
ANALYZE pets;

-- Xem thống kê index
SELECT relname, indexrelname, idx_scan, idx_tup_read
FROM pg_stat_user_indexes
ORDER BY idx_scan ASC;
```

---

## 10. Những hiểu lầm thường gặp

| Hiểu lầm | Thực tế |
|---|---|
| `cost` là mili-giây | Không. Cost là đơn vị tương đối |
| `Seq Scan` luôn xấu | Không. Bảng nhỏ hoặc cần nhiều dòng thì Seq Scan tốt |
| `Index Scan` luôn nhanh | Không. Trả về nhiều dòng → random I/O rất tốn |
| Cứ thêm index là xong | Index chỉ dùng khi điều kiện/kiểu dữ liệu khớp |
| `EXPLAIN` đã cho thời gian thật | Không. Phải `EXPLAIN ANALYZE` |
| Chạy 1 lần là đủ | Nên chạy 2 lần để loại yếu tố cache |
| `never executed` là lỗi | Không. Node không cần chạy vì nhánh rỗng |
| `rows` ước lượng đúng là đủ | Còn phải xem `actual rows` và `loops` |
