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

## 3. Phased Execution & Per-Step Verification Plan

Every phase MUST complete its implementation, run all listed verification checks against the live backend (`http://localhost:8080`) and frontend (`npm run build`), verify `git status` / `git diff --cached --name-only`, and create its own commit before moving to the next phase.

### Phase 1 (Mục 4.1 — Date Filter, Category Filter & Pickup Flow)
- **Files to modify:**
  - `lenshub-rental/backend/src/main/java/com/lenshub/service/RentalService.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/controller/RentalController.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/exception/GlobalExceptionHandler.java`
  - `lenshub-rental/frontend/src/api/rentalsApi.js`
  - `lenshub-rental/frontend/src/App.jsx`
- **Verification commands:**
  - Inclusive date filter (`2026-12-22` includes rentals ending `2026-12-22`): `curl -s "http://localhost:8080/api/rentals?date=2026-12-22"` -> `200` containing rentals #3 and #6.
  - Invalid date (`2026-13-01` and `2026-02-29`): `curl -i -s "http://localhost:8080/api/rentals?date=2026-13-01"` -> `400` `{ "error": "..." }`.
  - Category + combined filter: `curl -s "http://localhost:8080/api/rentals?category=LENS&status=PICKED_UP&date=2026-12-22"` -> `200` (only matching LENS rentals); `category=DRONE` -> `400`.
  - Pickup flow: `POST /api/rentals/{activeReservedId}/pickup` -> `200` (`status = PICKED_UP`); `POST /api/rentals/{futureReservedId}/pickup` -> `409`; repeat pickup on `PICKED_UP` -> `409`; `POST /api/rentals/9999/pickup` -> `404`; `POST /api/rentals/abc/pickup` -> `400`.
  - Frontend build: `cd lenshub-rental/frontend && npm run build` -> `0` errors.
- **Commit:** `git commit -m "feat(4.1): fix date filter, add device type filter and pickup flow"`

### Phase 2 (Mục 4.2 — Tiered Rental Extension & MySQL History)
- **Files to create/modify:**
  - `lenshub-rental/backend/src/main/java/com/lenshub/model/RentalExtension.java` *(new)*
  - `lenshub-rental/backend/src/main/java/com/lenshub/repository/RentalExtensionRepository.java` *(new)*
  - `lenshub-rental/backend/src/main/java/com/lenshub/dto/ExtendRentalRequest.java` *(new)*
  - `lenshub-rental/backend/src/main/java/com/lenshub/dto/ExtendRentalResponse.java` *(new)*
  - `lenshub-rental/backend/src/main/java/com/lenshub/service/RentalService.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/controller/RentalController.java`
  - `lenshub-rental/frontend/src/api/rentalsApi.js`, `App.jsx`, `styles.css`
- **Verification commands:**
  - Auto-DDL check on clean DB: reset DB with `init.sql`, restart backend, verify `SHOW TABLES LIKE 'rental_extensions'` returns `rental_extensions`.
  - 1–3 day extension (100% rate) & 4–7 day extension (3×100% + rest×80%, integer VND): `POST /api/rentals/{id}/extend` -> `200` with `{ rental, fee, history }`, verify MySQL `rental_extensions` row persisted.
  - Overlap check (touching `newEndDate` of another active rental on same device) -> `409`.
  - Overdue rental (`endDate < TODAY`) -> `409`; 3rd extension (`extensionCount >= 2`) -> `409`.
  - Invalid `newEndDate` (`<= endDate`, `> 7` days, `2026-13-01`) -> `400`; unknown rental -> `404`.
  - History persistence: `GET /api/rentals/{id}/extensions` -> `200` `{ "history": [...] }` (survives page reload / F5).
  - Frontend build: `cd lenshub-rental/frontend && npm run build` -> `0` errors.
- **Commit:** `git commit -m "feat(4.2): implement rental extension with tiered fee and MySQL history"`

### Phase 3 (Mục 4.3 — Rental Return Settlement & Return Report)
- **Files to create/modify:**
  - `lenshub-rental/backend/src/main/java/com/lenshub/dto/ReturnRentalRequest.java` *(new)*
  - `lenshub-rental/backend/src/main/java/com/lenshub/dto/ReturnReportResponse.java` *(new)*
  - `lenshub-rental/backend/src/main/java/com/lenshub/controller/ReportController.java` *(new)*
  - `lenshub-rental/backend/src/main/java/com/lenshub/repository/RentalRepository.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/service/RentalService.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/controller/RentalController.java`
  - `lenshub-rental/frontend/src/api/rentalsApi.js`, `App.jsx`, `styles.css`
- **Verification commands:**
  - Return cases (`POST /api/rentals/{id}/return`):
    - Early return (`TODAY < endDate`) -> `200`, `lateFee = 0`, `rentalFee` unchanged, deposit settled vs `damageFee`.
    - On-time return (`TODAY == endDate`) -> `200`, `lateFee = 0`.
    - 1–2 days late (50%/day) & >= 3 days late (50% days 1–2 + 100% day 3+, hitting deposit cap) + with `damageFee > 0` yielding `extraCharge` -> `200` with exact VND fields.
    - Invalid `damageFee` (`-1`, `100.5`, `"abc"`) -> `400`; non-`PICKED_UP` -> `409`; missing ID -> `404`.
    - Post-return guard: `POST /api/rentals/{id}/pickup` and `/extend` on `RETURNED` rental -> `409`.
  - Report cases (`GET /api/reports/returns`):
    - Valid `[from, to]` & single-day `from == to` & empty range -> `200` with exact `returnedCount`, `lateCount`, `lateRate`, `revenue`.
    - Missing param, invalid date, or `from > to` -> `400`.
  - Frontend build: `cd lenshub-rental/frontend && npm run build` -> `0` errors.
- **Commit:** `git commit -m "feat(4.3): implement rental return settlement and return report"`

### Phase 4 (Final Regression Audit & Git Hygiene)
- **Verification commands:**
  - Baseline non-regression: `GET /api/devices`, `GET /api/rentals?status=RESERVED`, `POST /api/rentals` (valid -> `201`, overlapping -> `409`).
  - Frontend build: `cd lenshub-rental/frontend && npm run build` -> `0` errors.
  - Git & protected-file audit:
    - `git status` (clean working tree; no `.env`, `build/`, `.gradle/`, `node_modules/`).
    - `git log --oneline` (baseline `starter-kit` commit + Spec-Kit doc commit + 3 phase commits).
    - `git diff --stat <first-commit>..HEAD` and `git diff <first-commit>..HEAD -- sample-agent.diff lenshub-rental/database/init.sql` (must be empty).
