# Bài làm CinemaBox – Database + Backend

Họ tên: (điền họ tên của bạn)
Mã sinh viên: (điền mã sinh viên của bạn)
Lớp: (điền lớp của bạn)

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [ ] Endpoint GET /api/rooms/{id}
- [x] F1  - [x] F2  - [x] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có): Ở Pha 1 đã làm các câu SQL (I1–I3, F1–F3) và viết dở phần Customer. Sang Pha 2 đã sửa các lỗi SQL, hoàn thiện `GET /api/rooms/{id}`, API khách hàng và toàn bộ Mục 4.3 (kể cả phần nâng cao 4.3.4a–d).

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

- **Cách chọn:** Sử dụng khóa bi quan ở mức dòng dữ liệu (**Pessimistic Write Lock** – `@Lock(LockModeType.PESSIMISTIC_WRITE)` tương ứng `SELECT ... FOR UPDATE` trong `ShowtimeRepository.findByIdForUpdate`) kết hợp với ràng buộc mức cơ sở dữ liệu `CHECK (available_seats >= 0)` trong `schema.sql`.
- **Vì sao:** Khóa bi quan trên từng bản ghi `showtimes` đảm bảo tại một thời điểm chỉ có một giao dịch đọc và trừ `available_seats` của cùng một suất chiếu, nhờ đó không bao giờ bán vượt ghế và không từ chối nhầm khi có giao dịch khác bị lỗi thanh toán phải rollback. Vì là khóa theo hàng (row-level lock), các request đặt vào hai suất chiếu khác nhau vẫn chạy song song bình thường. Ràng buộc `CHECK (available_seats >= 0)` là lớp bảo vệ cuối cùng ngay tại cơ sở dữ liệu.
- **Cách kiểm chứng:** Chạy kiểm thử đa luồng `datVeDongThoi_khongBanVuotGhe_vaKhongTuChoiNham` và `datVeDongThoiLanThanhToanLoi_duLieuVaMaTraVeVanDung` trong `BookingConcurrencyTest` bằng `./gradlew.bat test` (10 luồng đặt cùng suất 8 ghế → đúng 4 thành công, 6 trả `409 NOT_ENOUGH_SEATS`, còn 0 ghế; và 6 luồng lẫn request vượt hạn mức thanh toán → dữ liệu ghế và tổng vé `CONFIRMED` khớp tuyệt đối).

### Cách bạn hoàn tác khi thanh toán lỗi

- Phương thức `BookingService.create` được đánh dấu `@Transactional`. Sau khi khóa suất chiếu và kiểm tra đủ ghế, hệ thống trừ `available_seats` rồi gọi `paymentGateway.charge(customerId, totalAmount)`.
- Khi cổng thanh toán từ chối (tổng tiền > 1.000.000đ) và ném `PaymentFailedException` (kế thừa `RuntimeException`), Spring tự động **rollback** toàn bộ transaction: số ghế `available_seats` của suất chiếu được khôi phục nguyên trạng và không có bản ghi `bookings` nào được lưu.
- `GlobalExceptionHandler` bắt `PaymentFailedException` và trả về HTTP `402` với mã lỗi `PAYMENT_FAILED` đúng định dạng `ApiError`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

1. **`Phase1SqlAndApiTest`** (`src/test/java/vn/rikkei/cinemabox/Phase1SqlAndApiTest.java`):
   - `sqlI1_I2_I3_chayDungTrenDuLieuMau`: Kiểm tra kết quả, tên cột và thứ tự sắp xếp của 3 tệp SQL `i1`, `i2`, `i3` trên H2 chế độ MySQL.
   - `sqlF1_employees_taoBangVaChanDuLieuSai`: Kiểm tra `f1_employees.sql` tạo bảng đúng (tự tăng `id`, `hired_at` mặc định, `room_id` nhận NULL, `salary = 4000000` hợp lệ) và DB tự chặn trùng email, `room_id` không tồn tại, `role` sai, `salary < 4000000`, và `NULL` ở cột bắt buộc.
   - `sqlF2_F3_thongKeDung`: Kiểm tra `f2` (đủ 5 thể loại, đếm phim không trùng, chỉ vé `CONFIRMED`) và `f3` (khách có tổng vé `CONFIRMED >= 6`).
   - `roomApi_coSuatChieu_khongCoSuatChieu_va404`: Kiểm tra `GET /api/rooms/{id}` với phòng có suất chiếu, phòng 0 suất chiếu và id không tồn tại (`404 NOT_FOUND`).
   - `customerApi_taoXemPhanTrangValidationVaLoi`: Kiểm tra `POST /api/customers` (201, mặc định `STANDARD`, trim `fullName`), trùng email (`409 CONFLICT`), dữ liệu sai (`400 VALIDATION_FAILED` có `details`), JSON hỏng / `page`/`size` sai (`400 BAD_REQUEST`), phân trang mặc định & vượt trang, và `GET /api/customers/{id}` (`404`).

2. **`BookingConcurrencyTest`** (`src/test/java/vn/rikkei/cinemabox/BookingConcurrencyTest.java`):
   - `datVeThanhCong_giamGiaGold_vaHuyVeTraLaiGhe`: Kiểm tra đặt vé thành công (201), giảm giá 20% cho khách `GOLD`, huỷ vé `POST /api/bookings/{id}/cancel` (200, trả lại ghế, đổi `CANCELLED`), huỷ lại lần 2 (`409 INVALID_STATE`), huỷ vé không tồn tại (`404 NOT_FOUND`).
   - `thanhToanBiTuChoi_tra402VaHoanTacDuLieu`: Chứng minh khi thanh toán > 1.000.000đ bị từ chối, API trả `402 PAYMENT_FAILED`, `available_seats` giữ nguyên và không phát sinh booking mới.
   - `rangBuocDbChanAvailableSeatsAm`: Chứng minh ràng buộc `CHECK (available_seats >= 0)` trong DB tự chặn câu lệnh `UPDATE` đưa số ghế về âm.
   - `datVeDongThoi_khongBanVuotGhe_vaKhongTuChoiNham`: 10 luồng đồng thời đặt 2 vé trên suất còn 8 ghế; xác minh đúng 4 thành công (201), 6 bị `409`, còn 0 ghế, tổng vé `CONFIRMED` = 8.
   - `datVeDongThoiLanThanhToanLoi_duLieuVaMaTraVeVanDung`: Chạy đồng thời các request hợp lệ lẫn request thanh toán bị từ chối (402); xác minh cả 3 request hợp lệ đều thành công, mã HTTP hợp lệ, mọi vé `CONFIRMED` đều có `payment_ref` và `ghế ban đầu = ghế còn lại + vé CONFIRMED mới`.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Nhờ AI chấm thử bài Pha 1 theo bộ tiêu chí đề bài và chỉ ra các lỗi trong SQL và Java | AI chỉ ra lỗi `ORDER BY DESC` ở I1, sai tên cột `r.room_name` / lọc cứng ngày / thiếu `available_seats >= 1` ở I2, sai `b.booking_id` và `GROUP BY` ở I3, sai dấu biên `>` ở F1 và F3, thiếu `LEFT JOIN` và `DISTINCT` ở F2, và lỗi cú pháp không build được ở `CustomerService`/`CustomerController`. | **Giữ** toàn bộ phân tích lỗi và sửa từng file SQL; bổ sung test `Phase1SqlAndApiTest` chạy trực tiếp trên H2 để kiểm chứng toàn bộ 6 tệp SQL đều chạy đúng. |
| 2 | Nhờ AI gợi ý thiết kế `CreateCustomerRequest`, `RoomController` và xử lý lỗi tập trung trong `GlobalExceptionHandler` | AI gợi ý dùng Java `record` kèm Bean Validation, trim `fullName` trong compact constructor để kiểm tra đúng độ dài 2–80 ký tự sau khi bỏ khoảng trắng đầu cuối, và ánh xạ các exception Spring sang `ApiError`. | **Giữ** cấu trúc DTO/Service/Controller giống gói `movie` mẫu; **sửa** không tự động chuyển `phone = ""` thành `null` để chuỗi rỗng vẫn bị `@Pattern` chặn đúng yêu cầu. Kiểm chứng bằng `customerApi_taoXemPhanTrangValidationVaLoi`. |
| 3 | Nhờ AI thiết kế API đặt vé an toàn đồng thời (`POST /api/bookings`), huỷ vé (`POST /api/bookings/{id}/cancel`) và ràng buộc DB | AI gợi ý dùng `@Lock(LockModeType.PESSIMISTIC_WRITE)` trên `ShowtimeRepository` và `BookingRepository`, tính giảm giá 20% khách GOLD bằng phép chia nguyên `(rawAmount * 80) / 100` để làm tròn xuống tới đồng, dùng `@Transactional` để tự động rollback khi `PaymentFailedException` xảy ra, và thêm `CHECK (available_seats >= 0)` trong `schema.sql`. | **Giữ** giải pháp `PESSIMISTIC_WRITE` + `CHECK (available_seats >= 0)` vì phù hợp với `LOCK_TIMEOUT=10000` của H2 và đảm bảo không từ chối nhầm khi có request lỗi thanh toán. Đã kiểm chứng thực tế bằng 5 test trong `BookingConcurrencyTest` và chạy xanh toàn bộ bằng `./gradlew.bat test`. |
