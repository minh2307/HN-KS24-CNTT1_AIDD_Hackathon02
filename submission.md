# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 02
- **Họ và tên:Nguyễn Sơn Minh**
- **Lớp:CNTT1**
- **Link repository GitHub: [github.com/minh2307/HN-KS24-CNTT1_AIDD_Hackathon02](https://github.com/minh2307/HN-KS24-CNTT1_AIDD_Hackathon02)**
- **Hệ điều hành:** Linux
- **Phiên bản Java, Node.js:** Java 17 (JDK 17 qua `gradle:8.10.2-jdk17-alpine`; host OpenJDK 21.0.12), Node.js v24.22.2 (npm 11.19.1)

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp trả máy sớm (mục 4.3):

```text
1. Các tệp quy ước dự án, đặc tả và kế hoạch trong repository:
- AGENTS.md (quy ước dự án, tệp bảo vệ, quy tắc miền nghiệp vụ & verification harness)
- GEMINI.md (ngữ cảnh dự án cho agent)
- .specify/memory/constitution.md (nguyên tắc kỹ thuật cốt lõi)
- .specify/specs/001-lenshub-part-a/spec.md (đặc tả chi tiết mục 4.1, 4.2, 4.3, các trường hợp biên & phạm vi không làm)
- .specify/specs/001-lenshub-part-a/plan.md (kiến trúc, hợp đồng API, trình tự kiểm tra & kế hoạch chia phase)
- .specify/specs/001-lenshub-part-a/tasks.md (danh sách task triển khai theo từng phase)

2. Tệp và mục chứa quyết định xử lý trả máy sớm (mục 4.3):
- Tệp: .specify/specs/001-lenshub-part-a/spec.md
- Mục: "4.2 Early Return Policy Decision (Quyết định xử lý trả máy sớm — Mục 4.3)"
- Nội dung quyết định: Khi TODAY < rental.endDate (trả máy sớm), hệ thống KHÔNG hoàn tiền thuê/tiền gia hạn các ngày chưa sử dụng (giữ nguyên rentalFee và extensionFee), đặt lateDays = 0 và lateFee = 0, quyết toán tiền cọc theo damageFee (refundAmount = max(0, deposit - damageFee), extraCharge = max(0, damageFee - deposit)), chuyển status = RETURNED và ghi nhận returned_date = TODAY.
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Lọc theo ngày, theo loại, nhận máy)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: lọc ngày `2026-12-22`, ngày sai, loại sai, nhận máy chưa tới ngày, nhận máy đơn không tồn tại).

```shell
# Kiểm tra health & ngày hệ thống
curl -s http://localhost:8080/api/health

# 1. Lọc ngày 2026-12-22 (bao gồm đơn #3, #6 kết thúc đúng ngày 2026-12-22)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" "http://localhost:8080/api/rentals?date=2026-12-22"

# 2a. Lọc kết hợp type=LENS + status=PICKED_UP + date=2026-12-22
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" "http://localhost:8080/api/rentals?type=LENS&status=PICKED_UP&date=2026-12-22"

# 2b. Lọc kết hợp category=CAMERA + status=PICKED_UP + date=2026-12-22
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" "http://localhost:8080/api/rentals?category=CAMERA&status=PICKED_UP&date=2026-12-22"

# 3a. Lỗi 400 — Lọc ngày sai (2026-13-01)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" "http://localhost:8080/api/rentals?date=2026-13-01"

# 3b. Lỗi 400 — Lọc loại sai (type=DRONE)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" "http://localhost:8080/api/rentals?type=DRONE"

# 4. Thành công — Nhận máy đơn #1 (RESERVED, kỳ 2026-12-21..2026-12-23) -> PICKED_UP
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST "http://localhost:8080/api/rentals/1/pickup"

# 5a. Lỗi 409 — Nhận máy đơn #2 ngoài kỳ thuê (startDate=2026-12-24 > TODAY)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST "http://localhost:8080/api/rentals/2/pickup"

# 5b. Lỗi 409 — Nhận máy đơn #3 đang PICKED_UP
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST "http://localhost:8080/api/rentals/3/pickup"

# 5c. Lỗi 409 — Nhận máy đơn #12 đã CANCELLED
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST "http://localhost:8080/api/rentals/12/pickup"

# 6. Lỗi 404 — Nhận máy đơn #9999 không tồn tại
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST "http://localhost:8080/api/rentals/9999/pickup"
```

```text
>>> Health check
{"today":"2026-12-21","ok":true}

>>> 1.1 Lọc ngày 2026-12-22
{"rentals":[{"id":1,"device":{"id":1,"name":"Canon EOS R6","category":"CAMERA","dailyRate":300000,"deposit":1000000},"customerName":"Nguyen Minh Anh","startDate":"2026-12-21","endDate":"2026-12-23","rentalFee":900000,"deposit":1000000,"status":"RESERVED","extensionCount":0,"extensionFee":0,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null},{"id":3,"device":{"id":3,"name":"Fujifilm X-T5","category":"CAMERA","dailyRate":250000,"deposit":800000},"customerName":"Le Thu Ha","startDate":"2026-12-19","endDate":"2026-12-22","rentalFee":1000000,"deposit":800000,"status":"PICKED_UP","extensionCount":0,"extensionFee":0,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null},{"id":6,"device":{"id":5,"name":"Sony FE 85mm","category":"LENS","dailyRate":120000,"deposit":500000},"customerName":"Vo Lan Chi","startDate":"2026-12-20","endDate":"2026-12-22","rentalFee":360000,"deposit":500000,"status":"PICKED_UP","extensionCount":0,"extensionFee":0,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null},{"id":7,"device":{"id":6,"name":"Sigma 35mm Art","category":"LENS","dailyRate":100000,"deposit":400000},"customerName":"Hoang Duc Anh","startDate":"2026-12-18","endDate":"2026-12-23","rentalFee":600000,"deposit":400000,"status":"PICKED_UP","extensionCount":0,"extensionFee":0,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null}]}
HTTP_STATUS:200

>>> 1.2a Lọc kết hợp type=LENS&status=PICKED_UP&date=2026-12-22
{"rentals":[{"id":6,"device":{"id":5,"name":"Sony FE 85mm","category":"LENS","dailyRate":120000,"deposit":500000},"customerName":"Vo Lan Chi","startDate":"2026-12-20","endDate":"2026-12-22","rentalFee":360000,"deposit":500000,"status":"PICKED_UP","extensionCount":0,"extensionFee":0,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null},{"id":7,"device":{"id":6,"name":"Sigma 35mm Art","category":"LENS","dailyRate":100000,"deposit":400000},"customerName":"Hoang Duc Anh","startDate":"2026-12-18","endDate":"2026-12-23","rentalFee":600000,"deposit":400000,"status":"PICKED_UP","extensionCount":0,"extensionFee":0,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null}]}
HTTP_STATUS:200

>>> 1.2b Lọc kết hợp category=CAMERA&status=PICKED_UP&date=2026-12-22
{"rentals":[{"id":3,"device":{"id":3,"name":"Fujifilm X-T5","category":"CAMERA","dailyRate":250000,"deposit":800000},"customerName":"Le Thu Ha","startDate":"2026-12-19","endDate":"2026-12-22","rentalFee":1000000,"deposit":800000,"status":"PICKED_UP","extensionCount":0,"extensionFee":0,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null}]}
HTTP_STATUS:200

>>> 1.3a Lỗi 400 ngày sai 2026-13-01
{"error":"date is not a valid calendar date"}
HTTP_STATUS:400

>>> 1.3b Lỗi 400 loại sai type=DRONE
{"error":"Invalid device category filter"}
HTTP_STATUS:400

>>> 1.4 Nhận máy thành công đơn #1
{"rental":{"id":1,"device":{"id":1,"name":"Canon EOS R6","category":"CAMERA","dailyRate":300000,"deposit":1000000},"customerName":"Nguyen Minh Anh","startDate":"2026-12-21","endDate":"2026-12-23","rentalFee":900000,"deposit":1000000,"status":"PICKED_UP","extensionCount":0,"extensionFee":0,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null}}
HTTP_STATUS:200

>>> 1.5a Lỗi 409 nhận máy đơn #2 ngoài kỳ thuê
{"error":"Pickup is only allowed within the rental period"}
HTTP_STATUS:409

>>> 1.5b Lỗi 409 nhận máy đơn #3 đang PICKED_UP
{"error":"Only RESERVED rentals can be picked up"}
HTTP_STATUS:409

>>> 1.5c Lỗi 409 nhận máy đơn #12 đã CANCELLED
{"error":"Only RESERVED rentals can be picked up"}
HTTP_STATUS:409

>>> 1.6 Lỗi 404 nhận máy đơn #9999 không tồn tại
{"error":"Rental not found"}
HTTP_STATUS:404
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Ghi các ca: thêm 1–3 ngày, thêm từ 4 ngày, trùng đơn khác của cùng thiết bị, gia hạn lần 3, ngày mới sai, đơn quá hạn, xem lịch sử.

```shell
# Kiểm tra bảng rental_extensions tự động tạo sau khi nạp lại database/init.sql và khởi động backend
mysql -u root -p -D lenshub_db -e "SHOW TABLES LIKE 'rental_extensions';"

# 1a. Gia hạn +2 ngày đơn #4 (2026-12-25 -> 2026-12-27, dailyRate=150000 -> fee=300000)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-27"}' "http://localhost:8080/api/rentals/4/extend"

# 1b. Xem lịch sử gia hạn đơn #4 (lưu trong MySQL)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" "http://localhost:8080/api/rentals/4/extensions"

# 2. Gia hạn +5 ngày đơn #1 (2026-12-23 -> 2026-12-28, dailyRate=300000 -> 3*300000 + 2*300000*0.8 = 1380000)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-28"}' "http://localhost:8080/api/rentals/1/extend"

# 3. Lỗi 409 — Trùng lịch ngày biên với đơn RESERVED #8 (2026-12-24..2026-12-25) trên thiết bị 6
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-24"}' "http://localhost:8080/api/rentals/7/extend"

# 4. Thành công — Xác nhận đơn CANCELLED #12 (2026-12-23..2026-12-24, device 5) KHÔNG chặn gia hạn đơn #6
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-23"}' "http://localhost:8080/api/rentals/6/extend"

# 5. Lỗi 409 — Gia hạn lần 3 trên đơn #9 (đã extensionCount=2)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-30"}' "http://localhost:8080/api/rentals/9/extend"

# 6a. Lỗi 409 — Gia hạn đơn quá hạn #10 (endDate=2026-12-19 < 2026-12-21)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-22"}' "http://localhost:8080/api/rentals/10/extend"

# 6b. Lỗi 409 — Gia hạn đơn RETURNED #13
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-12"}' "http://localhost:8080/api/rentals/13/extend"

# 6c. Lỗi 409 — Gia hạn đơn CANCELLED #12
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-25"}' "http://localhost:8080/api/rentals/12/extend"

# 7a. Lỗi 400 — newEndDate sai định dạng (2026-13-01)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-13-01"}' "http://localhost:8080/api/rentals/4/extend"

# 7b. Lỗi 400 — newEndDate <= endDate hiện tại (2026-12-27)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-27"}' "http://localhost:8080/api/rentals/4/extend"

# 7c. Lỗi 400 — Thêm > 7 ngày (2027-01-05)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2027-01-05"}' "http://localhost:8080/api/rentals/4/extend"

# 8. Lỗi 404 — Gia hạn đơn #9999 không tồn tại
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-25"}' "http://localhost:8080/api/rentals/9999/extend"
```

```text
>>> Auto-DDL table check
Tables_in_lenshub_db (rental_extensions)
rental_extensions

>>> 2.1a Gia hạn +2 ngày đơn #4 (2026-12-25 -> 2026-12-27)
{"rental":{"id":4,"device":{"id":4,"name":"Canon RF 24-70mm","category":"LENS","dailyRate":150000,"deposit":600000},"customerName":"Pham Gia Huy","startDate":"2026-12-23","endDate":"2026-12-27","rentalFee":450000,"deposit":600000,"status":"RESERVED","extensionCount":1,"extensionFee":300000,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null},"fee":300000,"history":[{"id":1,"rentalId":4,"previousEndDate":"2026-12-25","newEndDate":"2026-12-27","addedDays":2,"fee":300000,"extendedDate":"2026-12-21"}]}
HTTP_STATUS:200

>>> 2.1b Xem lịch sử gia hạn đơn #4
{"history":[{"id":1,"rentalId":4,"previousEndDate":"2026-12-25","newEndDate":"2026-12-27","addedDays":2,"fee":300000,"extendedDate":"2026-12-21"}]}
HTTP_STATUS:200

>>> 2.2 Gia hạn +5 ngày đơn #1 (2026-12-23 -> 2026-12-28)
{"rental":{"id":1,"device":{"id":1,"name":"Canon EOS R6","category":"CAMERA","dailyRate":300000,"deposit":1000000},"customerName":"Nguyen Minh Anh","startDate":"2026-12-21","endDate":"2026-12-28","rentalFee":900000,"deposit":1000000,"status":"PICKED_UP","extensionCount":1,"extensionFee":1380000,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null},"fee":1380000,"history":[{"id":2,"rentalId":1,"previousEndDate":"2026-12-23","newEndDate":"2026-12-28","addedDays":5,"fee":1380000,"extendedDate":"2026-12-21"}]}
HTTP_STATUS:200

>>> 2.3 Lỗi 409 gia hạn đơn #7 lên 2026-12-24 trùng ngày biên đơn #8
{"error":"Device is already rented in the requested extension period"}
HTTP_STATUS:409

>>> 2.4 Gia hạn đơn #6 lên 2026-12-23 không bị đơn #12 CANCELLED chặn
{"rental":{"id":6,"device":{"id":5,"name":"Sony FE 85mm","category":"LENS","dailyRate":120000,"deposit":500000},"customerName":"Vo Lan Chi","startDate":"2026-12-20","endDate":"2026-12-23","rentalFee":360000,"deposit":500000,"status":"PICKED_UP","extensionCount":1,"extensionFee":120000,"lateFee":0,"damageFee":0,"refundAmount":0,"extraCharge":0,"returnedDate":null},"fee":120000,"history":[{"id":3,"rentalId":6,"previousEndDate":"2026-12-22","newEndDate":"2026-12-23","addedDays":1,"fee":120000,"extendedDate":"2026-12-21"}]}
HTTP_STATUS:200

>>> 2.5 Lỗi 409 gia hạn lần 3 đơn #9 (extensionCount=2)
{"error":"Maximum extension limit (2) reached"}
HTTP_STATUS:409

>>> 2.6a Lỗi 409 gia hạn đơn #10 quá hạn
{"error":"Cannot extend an overdue rental"}
HTTP_STATUS:409

>>> 2.6b Lỗi 409 gia hạn đơn #13 RETURNED
{"error":"Only RESERVED or PICKED_UP rentals can be extended"}
HTTP_STATUS:409

>>> 2.6c Lỗi 409 gia hạn đơn #12 CANCELLED
{"error":"Only RESERVED or PICKED_UP rentals can be extended"}
HTTP_STATUS:409

>>> 2.7a Lỗi 400 newEndDate sai định dạng 2026-13-01
{"error":"newEndDate is not a valid calendar date"}
HTTP_STATUS:400

>>> 2.7b Lỗi 400 newEndDate <= endDate (2026-12-27)
{"error":"newEndDate must be after current endDate"}
HTTP_STATUS:400

>>> 2.7c Lỗi 400 thêm > 7 ngày (2027-01-05)
{"error":"Each extension can add at most 7 days"}
HTTP_STATUS:400

>>> 2.8 Lỗi 404 gia hạn đơn #9999 không tồn tại
{"error":"Rental not found"}
HTTP_STATUS:404
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả máy và báo cáo)

Ghi các ca: trả trễ 1–2 ngày, trả trễ từ 3 ngày, phí trễ chạm trần cọc, có phí hư hỏng, phí hư hỏng sai, trả đơn chưa nhận máy, trả sớm (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
# 1. Trả sớm đơn #3 (endDate=2026-12-22 > TODAY=2026-12-21, damageFee=0 -> không hoàn rentalFee, lateFee=0, hoàn đủ cọc 800000)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"damageFee":0}' "http://localhost:8080/api/rentals/3/return"

# 2. Trả trễ 2 ngày đơn #10 (endDate=2026-12-19, dailyRate=300000 -> lateFee=2*50%*300000=300000, refund=700000)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"damageFee":0}' "http://localhost:8080/api/rentals/10/return"

# 3. Trả trễ 5 ngày chạm trần cọc + damageFee=200000 đơn #11 (rawLateFee=1400000 > deposit=1200000 -> lateFee=1200000, extraCharge=200000)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"damageFee":200000}' "http://localhost:8080/api/rentals/11/return"

# 4a. Lỗi 409 — Gọi lại pickup trên đơn #3 đã RETURNED
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST "http://localhost:8080/api/rentals/3/pickup"

# 4b. Lỗi 409 — Gọi lại extend trên đơn #3 đã RETURNED
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"newEndDate":"2026-12-25"}' "http://localhost:8080/api/rentals/3/extend"

# 5a. Lỗi 400 — damageFee âm (-50000)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"damageFee":-50000}' "http://localhost:8080/api/rentals/6/return"

# 5b. Lỗi 400 — damageFee số thực (100.5)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"damageFee":100.5}' "http://localhost:8080/api/rentals/6/return"

# 5c. Lỗi 400 — damageFee chuỗi ("abc")
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"damageFee":"abc"}' "http://localhost:8080/api/rentals/6/return"

# 6a. Lỗi 409 — Trả đơn #2 chưa PICKED_UP (RESERVED)
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"damageFee":0}' "http://localhost:8080/api/rentals/2/return"

# 6b. Lỗi 404 — Trả đơn #9999 không tồn tại
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" -X POST -H "Content-Type: application/json" -d '{"damageFee":0}' "http://localhost:8080/api/rentals/9999/return"

# 7. Thành công — Báo cáo trả máy khoảng 2026-12-01..2026-12-31
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" "http://localhost:8080/api/reports/returns?from=2026-12-01&to=2026-12-31"

# 8a. Lỗi 400 — Báo cáo thiếu tham số to
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" "http://localhost:8080/api/reports/returns?from=2026-12-01"

# 8b. Lỗi 400 — Báo cáo ngày sai định dạng 2026-13-01
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" "http://localhost:8080/api/reports/returns?from=2026-13-01&to=2026-12-31"

# 8c. Lỗi 400 — Báo cáo from > to
curl -sS -w "\nHTTP_STATUS:%{http_code}\n" "http://localhost:8080/api/reports/returns?from=2026-12-31&to=2026-12-01"
```

```text
>>> 3.1 Trả sớm đơn #3 (endDate=2026-12-22, damageFee=0)
{"rental":{"id":3,"device":{"id":3,"name":"Fujifilm X-T5","category":"CAMERA","dailyRate":250000,"deposit":800000},"customerName":"Le Thu Ha","startDate":"2026-12-19","endDate":"2026-12-22","rentalFee":1000000,"deposit":800000,"status":"RETURNED","extensionCount":0,"extensionFee":0,"lateFee":0,"damageFee":0,"refundAmount":800000,"extraCharge":0,"returnedDate":"2026-12-21"}}
HTTP_STATUS:200

>>> 3.2 Trả trễ 2 ngày đơn #10 (endDate=2026-12-19, damageFee=0)
{"rental":{"id":10,"device":{"id":1,"name":"Canon EOS R6","category":"CAMERA","dailyRate":300000,"deposit":1000000},"customerName":"Ngo Bao Chau","startDate":"2026-12-16","endDate":"2026-12-19","rentalFee":1200000,"deposit":1000000,"status":"RETURNED","extensionCount":0,"extensionFee":0,"lateFee":300000,"damageFee":0,"refundAmount":700000,"extraCharge":0,"returnedDate":"2026-12-21"}}
HTTP_STATUS:200

>>> 3.3 Trả trễ 5 ngày chạm trần cọc + damageFee=200000 đơn #11
{"rental":{"id":11,"device":{"id":2,"name":"Sony A7 IV","category":"CAMERA","dailyRate":350000,"deposit":1200000},"customerName":"Ly Hoang Yen","startDate":"2026-12-12","endDate":"2026-12-16","rentalFee":1750000,"deposit":1200000,"status":"RETURNED","extensionCount":0,"extensionFee":0,"lateFee":1200000,"damageFee":200000,"refundAmount":0,"extraCharge":200000,"returnedDate":"2026-12-21"}}
HTTP_STATUS:200

>>> 3.4a Lỗi 409 nhận máy lại đơn #3 đã RETURNED
{"error":"Only RESERVED rentals can be picked up"}
HTTP_STATUS:409

>>> 3.4b Lỗi 409 gia hạn lại đơn #3 đã RETURNED
{"error":"Only RESERVED or PICKED_UP rentals can be extended"}
HTTP_STATUS:409

>>> 3.5a Lỗi 400 damageFee âm (-50000) trên đơn #6
{"error":"damageFee must be a non-negative integer"}
HTTP_STATUS:400

>>> 3.5b Lỗi 400 damageFee số thực (100.5) trên đơn #6
{"error":"damageFee must be a non-negative integer"}
HTTP_STATUS:400

>>> 3.5c Lỗi 400 damageFee chuỗi ("abc") trên đơn #6
{"error":"damageFee must be a non-negative integer"}
HTTP_STATUS:400

>>> 3.6a Lỗi 409 trả đơn #2 chưa nhận máy (RESERVED)
{"error":"Only PICKED_UP rentals can be returned"}
HTTP_STATUS:409

>>> 3.6b Lỗi 404 trả đơn #9999 không tồn tại
{"error":"Rental not found"}
HTTP_STATUS:404

>>> 3.7 Báo cáo trả máy from=2026-12-01&to=2026-12-31
{"from":"2026-12-01","to":"2026-12-31","returnedCount":8,"lateCount":5,"lateRate":63,"revenue":9930000}
HTTP_STATUS:200

>>> 3.8a Lỗi 400 báo cáo thiếu tham số to
{"error":"to must be a valid YYYY-MM-DD date"}
HTTP_STATUS:400

>>> 3.8b Lỗi 400 báo cáo ngày sai định dạng 2026-13-01
{"error":"from is not a valid calendar date"}
HTTP_STATUS:400

>>> 3.8c Lỗi 400 báo cáo from > to
{"error":"from must not be after to"}
HTTP_STATUS:400
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi                                                                                                                                                                                                                                                                                                                                                                                                                                     | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      | Cách sửa đúng                                                                                                                                                                                                                                                                                                                                                                   |
| --- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | `backend/src/main/java/com/lenshub/service/RentalService.java` (trong `sample-agent.diff` dòng 294–296, hàm `extendRental`):`if (rental.getExtensionCount() > MAX_EXTENSION_COUNT) {`&nbsp;&nbsp;`throw new ApiException(HttpStatus.CONFLICT, "Maximum extension limit (2) reached");}`                                                                                                                                                         | **Cho phép gia hạn lần thứ 3** do dùng `>` thay vì `>=` (với `MAX_EXTENSION_COUNT = 2`, khi `extensionCount == 2` thì `2 > 2` là `false`).**Ví dụ dữ liệu mẫu (`init.sql`):** Đơn **ID = 9** (`Dang Quang Vinh`, thiết bị `3` – `Fujifilm X-T5`, giá `250.000` VND/ngày, kỳ thuê `2026-12-26` → `2026-12-29`, trạng thái `RESERVED`, `extension_count = 2`, `extension_fee = 500.000`). Khi gọi `POST /api/rentals/9/extend` với `newEndDate = "2026-12-30"`:• **Kết quả đúng:** Trả về `409 Conflict` vì đã gia hạn đủ 2 lần.• **Kết quả sai:** Hệ thống cho gia hạn thành công (`200 OK`), cập nhật `end_date = 2026-12-30`, `extension_count = 3`, `extension_fee = 750.000` VND.                                                                                                                                | Đổi điều kiện so sánh từ `>` sang `>=`:`if (rental.getExtensionCount() >= MAX_EXTENSION_COUNT) {`&nbsp;&nbsp;`throw new ApiException(HttpStatus.CONFLICT, "Maximum extension limit (2) reached");}`                                                                                                                                                                             |
| 2   | `backend/src/main/java/com/lenshub/service/RentalService.java` (trong `sample-agent.diff` dòng 297–300, hàm `extendRental`):`boolean deviceTaken = rentalRepository.findByDeviceIdAndStatusIn(rental.getDevice().getId(), ACTIVE_STATUSES).stream()`&nbsp;&nbsp;`.filter(other -> !other.getId().equals(rental.getId()))`&nbsp;&nbsp;`.anyMatch(other -> other.getStartDate().isBefore(newEndDate) && other.getEndDate().isAfter(oldEndDate));` | **Bỏ sót trùng lịch ở ngày biên** (`newEndDate == other.startDate`) do dùng `isBefore` (`<`) thay vì kiểm tra giao nhau tính cả 2 đầu (`<=`), dù quy tắc quy định kỳ thuê tính cả ngày bắt đầu lẫn kết thúc.**Ví dụ dữ liệu mẫu (`init.sql`):** Thiết bị `6` (`Sigma 35mm Art`, `100.000` VND/ngày) có đơn **ID = 7** (`Hoang Duc Anh`, `2026-12-18` → `2026-12-23`, `PICKED_UP`) và đơn **ID = 8** (`Bui Thanh Mai`, `2026-12-24` → `2026-12-25`, `RESERVED`). Khi gia hạn đơn **ID = 7** với `newEndDate = "2026-12-24"`:• **Kết quả đúng:** Trả về `409 Conflict` vì cả 2 đơn cùng chiếm ngày `2026-12-24`.• **Kết quả sai:** `2026-12-24.isBefore(2026-12-24)` là `false` → `deviceTaken = false` → hệ thống cho gia hạn thành công (`200 OK`), gây trùng lịch 2 đơn cùng giữ 1 ống kính vào ngày `2026-12-24`. | Tái sử dụng hàm `hasConflict` (đã có `periodsOverlap` tính đủ 2 đầu và loại trừ chính đơn hiện tại) cho khoảng ngày thêm `[oldEndDate + 1, newEndDate]`:`if (hasConflict(rental.getDevice().getId(), rental.getId(), oldEndDate.plusDays(1), newEndDate)) {`&nbsp;&nbsp;`throw new ApiException(HttpStatus.CONFLICT, "Device is booked by another rental in the extra days");}` |
| 3   | `backend/src/main/java/com/lenshub/service/RentalService.java` (trong `sample-agent.diff` dòng 304–307, hàm `extendRental`):`int dailyRate = rental.getDevice().getDailyRate();int fee = addedDays <= FULL_PRICE_ADDED_DAYS`&nbsp;&nbsp;`? dailyRate * addedDays`&nbsp;&nbsp;`: (int) Math.round(dailyRate * 0.8 * addedDays);`                                                                                                                 | **Tính sai phí gia hạn khi thêm từ 4 ngày trở lên:** mã áp dụng giảm 80% cho **toàn bộ** `addedDays` thay vì tính lũy tiến (ngày thêm 1–3 tính 100% giá ngày, chỉ từ ngày thêm thứ 4 trở đi mới tính 80%).**Ví dụ dữ liệu mẫu (`init.sql`):** Đơn **ID = 1** (`Nguyen Minh Anh`, thiết bị `1` – `Canon EOS R6`, giá `300.000` VND/ngày, kỳ thuê `2026-12-21` → `2026-12-23`, `RESERVED`, `extension_count = 0`). Khi gia hạn thêm **5 ngày** tới `newEndDate = "2026-12-28"`:• **Kết quả đúng:** 3 ngày đầu `3 × 300.000 = 900.000` VND + 2 ngày sau `2 × (300.000 × 80%) = 480.000` VND → tổng **`1.380.000` VND**.• **Kết quả sai:** `5 × 300.000 × 0.8` = **`1.200.000` VND** (tính thiếu `180.000` VND, lưu sai cả `rentals.extension_fee` và `extension_logs.fee`).                                            | Tách riêng số ngày tính 100% và số ngày tính 80%:`int fullDays = Math.min(addedDays, FULL_PRICE_ADDED_DAYS);int discountDays = Math.max(0, addedDays - FULL_PRICE_ADDED_DAYS);``int fee = fullDays * dailyRate + (int) Math.round(discountDays * dailyRate * 0.8);`                                                                                                             |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
=== git log --oneline ===
eacce35 (HEAD -> main) docs(4.5): mark final verification tasks complete
a27d52e feat(4.3): implement rental return settlement and return report
1be380f feat(4.2): implement rental extension with tiered fee and MySQL history
7a5a4c2 feat(4.1): fix date filter, add device type filter and pickup flow
d196244 (origin/main) docs(4.5): add edge cases, out-of-scope, and per-step verification details
0264798 docs(4.5): add project conventions and spec-kit artifacts
f3c0a2f chore: initial starter-kit

=== git diff --stat f3c0a2f..HEAD ===
 .gemini/commands/speckit.analyze.toml              | 271 ++++++
 .gemini/commands/speckit.checklist.toml            | 375 ++++++++
 .gemini/commands/speckit.clarify.toml              | 283 ++++++
 .gemini/commands/speckit.constitution.toml         | 171 ++++
 .gemini/commands/speckit.converge.toml             | 275 ++++++
 .gemini/commands/speckit.implement.toml            | 218 +++++
 .gemini/commands/speckit.plan.toml                 | 158 ++++
 .gemini/commands/speckit.specify.toml              | 337 +++++++
 .gemini/commands/speckit.tasks.toml                | 211 ++++++
 .specify/.gitignore                                |  14 +
 .specify/init-options.json                         |   9 +
 .specify/integration.json                          |  15 +
 .specify/integrations/gemini.manifest.json         |  16 +
 .specify/integrations/speckit.manifest.json        |  20 +
 .specify/memory/.constitution-template.json        |   4 +
 .specify/memory/constitution.md                    |  35 +
 .specify/scripts/bash/check-prerequisites.sh       | 249 ++++++
 .specify/scripts/bash/common.sh                    | 981 +++++++++++++++++++++
 .specify/scripts/bash/create-new-feature.sh        | 510 +++++++++++
 .specify/scripts/bash/markdown_sections.py         | 245 ++++++
 .specify/scripts/bash/resolve-template.sh          |  57 ++
 .specify/scripts/bash/setup-plan.sh                |  96 ++
 .specify/scripts/bash/setup-tasks.sh               |  94 ++
 .specify/specs/001-lenshub-part-a/plan.md          | 155 ++++
 .specify/specs/001-lenshub-part-a/spec.md          | 272 ++++++
 .specify/specs/001-lenshub-part-a/tasks.md         |  42 +
 .specify/templates/checklist-template.md           |  45 +
 .specify/templates/constitution-template.md        |  50 ++
 .specify/templates/plan-template.md                | 113 +++
 .specify/templates/spec-template.md                | 131 +++
 .specify/templates/tasks-template.md               | 252 ++++++
 .specify/workflows/speckit/workflow.yml            |  80 ++
 .specify/workflows/workflow-registry.json          |  13 +
 AGENTS.md                                          |  71 ++
 GEMINI.md                                          |  15 +
 .../com/lenshub/controller/RentalController.java   |  42 +-
 .../com/lenshub/controller/ReportController.java   |  25 +
 .../java/com/lenshub/dto/ExtendRentalRequest.java  |  13 +
 .../java/com/lenshub/dto/ExtendRentalResponse.java |  29 +
 .../java/com/lenshub/dto/ReturnRentalRequest.java  |  15 +
 .../java/com/lenshub/dto/ReturnReportResponse.java |  49 +
 .../lenshub/exception/GlobalExceptionHandler.java  |  14 +
 .../java/com/lenshub/model/RentalExtension.java    |  99 +++
 .../repository/RentalExtensionRepository.java      |   9 +
 .../com/lenshub/repository/RentalRepository.java   |   4 +
 .../java/com/lenshub/service/RentalService.java    | 209 ++++-
 lenshub-rental/frontend/src/App.jsx                | 269 +++++-
 lenshub-rental/frontend/src/api/rentalsApi.js      |  42 +-
 lenshub-rental/frontend/src/styles.css             |  27 +
 49 files changed, 6707 insertions(+), 22 deletions(-)

=== git status ===
On branch main
Your branch is ahead of 'origin/main' by 4 commits.
  (use "git push" to publish your local commits)

Changes not staged for commit:
  (use "git add <file>..." to update what will be committed)
  (use "git restore <file>..." to discard changes in working directory)
	modified:   submission.md

no changes added to commit (use "git add" and/or "git commit -a")

=== npm run build (lenshub-rental/frontend) ===
> lenshub-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
transforming (1) index.html
warn - The `content` option in your Tailwind CSS configuration is missing or empty.
warn - Configure your content sources or your generated CSS will be missing styles.
warn - https://tailwindcss.com/docs/content-configuration
transforming (19) node_modules/scheduler/cjs/scheduler.production.min.js✓ 32 modules transformed.
rendering chunks (1)...computing gzip size (0)...computing gzip size (1)...computing gzip size (2)...computing gzip size (3)...dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-DZ9tlTRM.css    1.58 kB │ gzip:  0.64 kB
dist/assets/index-9Ky6tqlK.js   151.93 kB │ gzip: 48.71 kB
✓ built in 484ms

=== Nhận xét phạm vi sửa ===
Không có tệp nào bị sửa ngoài phạm vi yêu cầu: các tệp bảo vệ (`sample-agent.diff`, `lenshub-rental/database/init.sql`, `lenshub-rental/.env`) giữ nguyên 100%, và các thư mục build/phụ thuộc (`backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`) đều không bị commit vào Git.
```
