# Implementation Plan: LensHub Rental Part A

**Spec Reference:** `.specify/specs/001-lenshub-part-a/spec.md`  
**Target Directory:** `lenshub-rental/`  

---

## 1. Architecture & File Map

### Backend (`lenshub-rental/backend/src/main/java/com/lenshub/`)
- **Models (`model/`):**
  - `RentalExtension.java` *(new)* — JPA entity mapped to `rental_extensions` (`id`, `rental` via `@ManyToOne` + `rental_id` FK, `previousEndDate`, `newEndDate`, `addedDays`, `fee`, `extendedDate`). Use `@JsonIgnore` on the `rental` association so serializing `RentalExtension` exposes clean history fields without recursion.
- **Repositories (`repository/`):**
  - `RentalExtensionRepository.java` *(new)* — `List<RentalExtension> findByRentalIdOrderByIdAsc(Long rentalId)`.
  - `RentalRepository.java` *(update)* — add `List<Rental> findByStatusAndReturnedDateBetweenOrderByIdAsc(RentalStatus status, LocalDate from, LocalDate to)` (or equivalent query method).
- **DTOs (`dto/`):**
  - `ExtendRentalRequest.java` *(new)* — `{ String newEndDate }`.
  - `ExtendRentalResponse.java` *(new)* — `{ Rental rental, int fee, List<RentalExtension> history }`.
  - `ReturnRentalRequest.java` *(new)* — `{ JsonNode damageFee }` (using Jackson `JsonNode` so non-integer JSON inputs like `10.5`, `"abc"`, `true`, or `{}` are explicitly rejected with `400` instead of silently truncated to `int`).
  - `ReturnReportResponse.java` *(new)* — `{ String from, String to, int returnedCount, int lateCount, int lateRate, long revenue }`.
- **Exception Handling (`exception/`):**
  - `GlobalExceptionHandler.java` *(update)* — also handle `MethodArgumentTypeMismatchException` and `MissingServletRequestParameterException` to return `400` `{ "error": "..." }` consistently.
- **Services (`service/`):**
  - `RentalService.java` *(update)*:
    - `listRentals(String statusFilter, String dateFilter, String categoryFilter)`:
      - Validate `statusFilter` -> `400` on invalid enum.
      - Validate `categoryFilter` (`DeviceCategory`) -> `400` on invalid enum.
      - Validate `dateFilter` via `parseStrictDate` -> `400` on invalid/nonexistent date.
      - Fix inclusive date check: `!r.getStartDate().isAfter(targetDate) && !r.getEndDate().isBefore(targetDate)`.
    - `pickupRental(Long rentalId)`:
      - `404` if not found.
      - `409` if `status != RESERVED` or `today.isBefore(startDate)` or `today.isAfter(endDate)`.
      - Set `PICKED_UP`, save, return.
    - `extendRental(Long rentalId, ExtendRentalRequest request)` (`@Transactional`):
      - `404` if not found.
      - Validate `newEndDate` strictly (`400` if null/invalid/nonexistent).
      - Validate rental state (`409` if `status` not in `[RESERVED, PICKED_UP]`, `endDate.isBefore(today)`, or `extensionCount >= 2`).
      - Validate `addedDays = ChronoUnit.DAYS.between(endDate, newEndDate)` (`400` if `addedDays <= 0` or `addedDays > 7`).
      - Check conflict across `RESERVED`/`PICKED_UP` rentals on same device where `other.getId() != rental.getId()` using `periodsOverlap(endDate.plusDays(1), newEndDate, other.getStartDate(), other.getEndDate())` -> `409`.
      - Compute tiered fee via `BigDecimal` (`HALF_UP`), update `rental` (`endDate`, `extensionCount`, `extensionFee`), insert `RentalExtension`, return `ExtendRentalResponse`.
    - `getRentalExtensions(Long rentalId)`:
      - `404` if rental does not exist, else return `rentalExtensionRepository.findByRentalIdOrderByIdAsc(rentalId)`.
    - `returnRental(Long rentalId, ReturnRentalRequest request)`:
      - `404` if rental not found.
      - Parse `damageFee` strictly (`0` if request or node is null/JSON null; `400` if not an exact integral number or `< 0`).
      - `409` if `status != PICKED_UP`.
      - Compute `lateDays = max(0, ChronoUnit.DAYS.between(endDate, today))` (so early returns naturally get `lateDays = 0`, `lateFee = 0`, preserving `rentalFee` and `extensionFee`).
      - Compute `rawLateFee` via `BigDecimal` (`HALF_UP`), cap `lateFee = Math.min(rawLateFee, rental.getDeposit())`.
      - Compute `totalDue = (long) lateFee + damageFee`, `refundAmount = (int) Math.max(0L, rental.getDeposit() - totalDue)`, `extraCharge = (int) Math.max(0L, totalDue - rental.getDeposit())`.
      - Update `lateFee`, `damageFee`, `refundAmount`, `extraCharge`, `status = RETURNED`, `returnedDate = today`, save & return.
    - `getReturnReport(String fromRaw, String toRaw)`:
      - Validate `fromRaw` and `toRaw` via `parseStrictDate` -> `400`.
      - Validate `!from.isAfter(to)` -> `400`.
      - Fetch `RETURNED` rentals with `returnedDate` in `[from, to]`, compute `returnedCount`, `lateCount` (`returnedDate.isAfter(endDate)`), `lateRate` (`BigDecimal` `HALF_UP` integer %, `0` if empty), and `revenue`.
- **Controllers (`controller/`):**
  - `RentalController.java` *(update)*:
    - `GET /api/rentals` adds `@RequestParam(required = false) String category`.
    - `POST /api/rentals/{id}/pickup` -> `{ "rental": ... }`.
    - `POST /api/rentals/{id}/extend` -> `ExtendRentalResponse` (`{ rental, fee, history }`).
    - `GET /api/rentals/{id}/extensions` -> `{ "history": [...] }`.
    - `POST /api/rentals/{id}/return` -> `{ "rental": ... }` (with `@RequestBody(required = false)`).
  - `ReportController.java` *(new)*:
    - `GET /api/reports/returns?from=...&to=...` -> `ReturnReportResponse`.

### Frontend (`lenshub-rental/frontend/src/`)
- `api/rentalsApi.js`:
  - Update `fetchRentals({ status, date, category })` to pass `category`.
  - Add `pickupRental(id)`, `extendRental(id, newEndDate)`, `fetchRentalExtensions(id)`, `returnRental(id, damageFee)`, `fetchReturnReport(from, to)`.
- `App.jsx` & `styles.css`:
  - Phase 1: Add category filter dropdown (`CAMERA`/`LENS`) and `"Nhận máy"` button for `RESERVED` rentals.
  - Phase 2: Add `"Gia hạn"` UI flow + per-rental `"Lịch sử gia hạn"` panel loading from MySQL (`GET /api/rentals/{id}/extensions`) so F5 retains history.
  - Phase 3: Add `"Trả máy"` UI flow with `damageFee` input & settlement summary (`Tiền phạt trễ`, `Hư hỏng`, `Hoàn cọc`, `Thu thêm`) + `"Báo cáo trả máy"` section (`from`, `to`, `returnedCount`, `lateCount`, `lateRate`, `revenue`).

---

## 2. Key Technical Decisions

1. **Integer VND Rounding Helper:** Centralize `roundVnd(BigDecimal value)` using `value.setScale(0, RoundingMode.HALF_UP).intValueExact()` (or `long` for report `revenue`).
2. **Strict `damageFee` Deserialization:** Accepting `JsonNode` in `ReturnRentalRequest` avoids Jackson silently coercing `12.9` -> `12` or `"50000"` -> `50000` (check `node.isIntegralNumber()` and within `0..Integer.MAX_VALUE`).
3. **Validation Ordering:**
   - Resource lookup (`404`) precedes state (`409`) or date-content checks on that resource, EXCEPT malformed path variable (`MethodArgumentTypeMismatchException` -> `400`) or malformed JSON (`HttpMessageNotReadableException` -> `400`).
   - On `extend`: check `404` -> check `newEndDate` format `400` -> check `RESERVED`/`PICKED_UP`, not overdue, `extensionCount < 2` (`409`) -> check `newEndDate > endDate` and `<= 7` days (`400`) -> check overlap (`409`).
   - On `return`: check `404` -> check `damageFee` format/range (`400`) -> check `PICKED_UP` (`409`).
4. **Java 17 Toolchain Execution:** Since the host uses JDK 21 while `build.gradle` sets Java 17 toolchain, run Gradle/bootRun via Docker `gradle:8.10.2-jdk17-alpine` with `--network host` (pointing to local MySQL on `127.0.0.1:3306`) or local JDK 17 if installed.

---

## 3. Phased Execution & Commit Plan

1. **Phase 1 (Mục 4.1):** Date filter fix, device category filter, pickup endpoint + UI -> verify with `curl` + `npm run build` -> commit `feat(4.1): fix date filter, add device type filter and pickup flow`.
2. **Phase 2 (Mục 4.2):** `RentalExtension` entity + MySQL auto-DDL, tiered extend & history endpoints + UI -> verify with `curl` (after fresh `init.sql` startup) + `npm run build` -> commit `feat(4.2): implement rental extension with tiered fee and MySQL history`.
3. **Phase 3 (Mục 4.3):** Return settlement endpoint + return report endpoint + UI -> verify with `curl` + `npm run build` -> commit `feat(4.3): implement rental return settlement and return report`.
4. **Phase 4 (Final Audit):** Full regression verification (`POST /api/rentals`, overlap blocking, status filter, `npm run build`), `git status`, `git log --oneline`, `git diff --stat`.
