# Feature Specification: LensHub Rental Part A (Mục 4.1, 4.2, 4.3)

**Feature ID:** `001-lenshub-part-a`  
**Created:** 2026-12-18  
**Status:** Ready for Plan & Implementation  

---

## Section 1: Overview & Existing Behavior to Preserve

LensHub (`lenshub-rental`) is a camera/lens rental management system using Java 17 / Spring Boot 3 / MySQL 8 and React / Vite.

Existing baseline behavior that MUST remain fully functional:
- `GET /api/health` returns `{ "ok": true, "today": "<LENSHUB_TODAY>" }`.
- `GET /api/devices` returns `{ "devices": [...] }` ordered by `id` ascending.
- `GET /api/rentals` returns `{ "rentals": [...] }` ordered by `id` ascending, supporting optional `status` filter (`RESERVED`, `PICKED_UP`, `RETURNED`, `CANCELLED`).
- `POST /api/rentals` creates a `RESERVED` rental after validating `customerName`, `deviceId`, strict `startDate`/`endDate` (`startDate >= TODAY`, `endDate >= startDate`, max 14 days), and blocking schedule overlaps with any existing `RESERVED` or `PICKED_UP` rental on the same device.
- Unified error format: `{ "error": "<message>" }`.

---

## Section 2: Mục 4.1 — Date Filter Fix, Device Type Filter & Pickup Flow

### 2.1 Fix Date Filter on `GET /api/rentals`
- **Current defect:** `RentalService.listRentals` uses `r.getEndDate().isAfter(targetDate)` (excluding `endDate == date`) and calls `LocalDate.parse(dateFilter)` directly (throwing unhandled `DateTimeParseException` -> HTTP 500 on invalid dates).
- **Required behavior:**
  - When `date` query parameter is provided (non-empty), parse it strictly as `YYYY-MM-DD` via `parseStrictDate`. Invalid format or nonexistent calendar date (e.g., `2026-13-01`, `2026-02-29`) MUST return **HTTP `400`** with `{ "error": "..." }`.
  - Include every rental where `startDate <= date <= endDate` (inclusive of both `startDate` and `endDate`).

### 2.2 Add Device Type Filter on `GET /api/rentals`
- Add optional `category` query parameter accepting `CAMERA` or `LENS` (`DeviceCategory`).
- Invalid category values (when non-empty) MUST return **HTTP `400`** with `{ "error": "..." }`.
- Must combine simultaneously (`AND` semantics) with `status` and `date` filters.
- **Frontend (React):** Add a dropdown filter (`Tất cả loại`, `Máy ảnh (CAMERA)`, `Ống kính (LENS)`) in the filter bar alongside status and date filters, passing `category` to `GET /api/rentals`.

### 2.3 Device Pickup Flow (`RESERVED` -> `PICKED_UP`)
- **Endpoint:** `POST /api/rentals/{id}/pickup` (no request body required).
- **Rules:**
  - Rental `id` does not exist -> **HTTP `404`**.
  - Rental status is not `RESERVED` -> **HTTP `409`**.
  - System date `TODAY` is outside the rental window (`TODAY < startDate` or `TODAY > endDate`) -> **HTTP `409`**.
  - Otherwise (`status == RESERVED` and `startDate <= TODAY <= endDate`), update `status = PICKED_UP` and persist.
- **Response:** `200 OK` with `{ "rental": <updatedRental> }`.
- **Frontend (React):** Show a `"Nhận máy"` action button on `RESERVED` rows (or handle errors clearly via banner if clicked outside window) and refresh the rentals list immediately after pickup.

---

## Section 3: Mục 4.2 — Rental Extension with Tiered Fee & MySQL History

### 3.1 MySQL Persistence for Extension History
- Create JPA `@Entity` mapped to table `rental_extensions` so Hibernate (`ddl-auto: update`) auto-creates it against a clean `init.sql` database.
- Columns:
  - `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
  - `rental_id` (`BIGINT NOT NULL`, FK to `rentals.id`)
  - `previous_end_date` (`DATE NOT NULL`)
  - `new_end_date` (`DATE NOT NULL`)
  - `added_days` (`INT NOT NULL`)
  - `fee` (`INT NOT NULL`)
  - `extended_date` (`DATE NOT NULL` — value of `TODAY` when extension occurred)

### 3.2 Extend Rental API
- **Endpoint:** `POST /api/rentals/{id}/extend` with JSON body `{ "newEndDate": "YYYY-MM-DD" }`.
- **Validation & Business Rules:**
  - Rental `id` does not exist -> **HTTP `404`**.
  - `newEndDate` missing, invalid `YYYY-MM-DD` format, nonexistent calendar date, `newEndDate <= current endDate`, or `addedDays > 7` -> **HTTP `400`**.
  - Rental status is not `RESERVED` or `PICKED_UP` -> **HTTP `409`**.
  - Rental is already overdue (`current endDate < TODAY`) -> **HTTP `409`**.
  - Rental already extended 2 times (`extensionCount >= 2`) -> **HTTP `409`**.
  - Added period `[current endDate + 1 .. newEndDate]` overlaps any *other* `RESERVED` or `PICKED_UP` rental (`other.id != rental.id`) of the same `device_id` (inclusive of both ends, including hitting `newEndDate`; `CANCELLED` and `RETURNED` rentals are ignored) -> **HTTP `409`**.
- **Tiered Fee Calculation (per extension independently, integer VND):**
  - Let `addedDays = ChronoUnit.DAYS.between(previousEndDate, newEndDate)` (`1 <= addedDays <= 7`).
  - Days 1–3 of this extension (`tier1Days = min(addedDays, 3)`): `100%` of `device.dailyRate` per day.
  - Days 4–7 of this extension (`tier2Days = max(0, addedDays - 3)`): `80%` of `device.dailyRate` per day.
  - Total extension fee for this call: `roundHalfUp(tier1Days * dailyRate + tier2Days * dailyRate * 0.8)`.
- **State Mutation (Transactional):**
  - Update `rental.endDate = newEndDate`.
  - Increment `rental.extensionCount = rental.extensionCount + 1`.
  - Accumulate `rental.extensionFee = rental.extensionFee + fee`.
  - Insert a new `RentalExtension` record (`previousEndDate`, `newEndDate`, `addedDays`, `fee`, `extendedDate = TODAY`).
- **Response (`200 OK`):**
  ```json
  {
    "rental": { ... },
    "fee": 123456,
    "history": [ ... ]
  }
  ```

### 3.3 Read Extension History API
- **Endpoint:** `GET /api/rentals/{id}/extensions`
- **Rules:**
  - Rental `id` does not exist -> **HTTP `404`**.
  - Returns `200 OK` with `{ "history": [ ... ] }` ordered chronologically (`id` ascending) so history persists across full page reloads (F5).

### 3.4 Frontend (React)
- Add `"Gia hạn"` action button on eligible rentals (`RESERVED`/`PICKED_UP`), prompting/accepting `newEndDate` and displaying the returned fee and updated total.
- Add an inline/expandable `"Lịch sử gia hạn"` view per rental (and/or reload-safe display fetching `GET /api/rentals/{id}/extensions`) so refreshing the page (F5) still shows persisted MySQL extension records.

---

## Section 4: Mục 4.3 — Rental Return Settlement & Return Report

### 4.1 Return Endpoint & Input Validation
- **Endpoint:** `POST /api/rentals/{id}/return`
- **Request Body:** Optional JSON `{ "damageFee": 0 }` (if body is omitted or `damageFee` is null/omitted, default `damageFee = 0`).
- **Validation Rules:**
  - Rental `id` does not exist -> **HTTP `404`**.
  - `damageFee`, when present, MUST be a non-negative integer (`>= 0`). Negative numbers, floating-point numbers (e.g., `100.5`), strings, booleans, or objects MUST return **HTTP `400`**.
  - Rental status is not `PICKED_UP` -> **HTTP `409`**.

### 4.2 Early Return Policy Decision (Quyết định xử lý trả máy sớm — Mục 4.3)
> **Designated Policy Reference for `submission.md` (Mục 4.5 & 4.3):**
- **Case:** `TODAY < rental.endDate` while `rental.status == PICKED_UP`.
- **Decision (No Unused-Day Rental Refund):**
  1. **Do NOT refund** unused rental days (`rentalFee` and `extensionFee` remain unchanged).
  2. Set `lateDays = 0` and `lateFee = 0`.
  3. Settle the security deposit normally against `damageFee`:
     - `totalDue = damageFee`
     - `refundAmount = max(0, deposit - totalDue)`
     - `extraCharge = max(0, totalDue - deposit)`
  4. Transition `status` to `RETURNED` and record `returned_date = TODAY`.
- **Rationale:**
  1. The device was reserved and held off the market for the full booked window, so committed rental/extension fees remain earned.
  2. Avoids ambiguous pro-rata adjustments when extensions with tiered 80% pricing are involved.
  3. Keeps return revenue accounting deterministic (`rentalFee + extensionFee + lateFee + damageFee`) while immediately freeing the equipment for subsequent rentals and returning the customer's deposit minus any `damageFee`.

### 4.3 Late Fee, Deposit Cap & Settlement Rules
- Let `TODAY = RentalService.getToday()`.
- **Late days:** `lateDays = max(0, ChronoUnit.DAYS.between(endDate, TODAY))`.
- **Late fee (integer VND, `HALF_UP`):**
  - If `lateDays == 0`: `rawLateFee = 0`.
  - If `lateDays > 0`:
    - Days 1–2 (`tier1Late = min(lateDays, 2)`): `50%` of `device.dailyRate` per day.
    - Day 3+ (`tier2Late = max(0, lateDays - 2)`): `100%` of `device.dailyRate` per day.
    - `rawLateFee = roundHalfUp(tier1Late * dailyRate * 0.5 + tier2Late * dailyRate)`.
  - **Deposit cap:** `lateFee = min(rawLateFee, rental.deposit)`.
- **Settlement:**
  - `totalDue = lateFee + damageFee`
  - `refundAmount = max(0, rental.deposit - totalDue)`
  - `extraCharge = max(0, totalDue - rental.deposit)`
- **Persistence & Post-Return Guards:**
  - Persist `lateFee`, `damageFee`, `refundAmount`, `extraCharge`, `status = RETURNED`, and `returnedDate = TODAY`.
  - Response (`200 OK`): `{ "rental": <updatedRental> }`.
  - Subsequent `POST /api/rentals/{id}/pickup` or `POST /api/rentals/{id}/extend` on a `RETURNED` rental MUST return **HTTP `409`**.

### 4.4 Return Report Endpoint
- **Endpoint:** `GET /api/reports/returns?from=YYYY-MM-DD&to=YYYY-MM-DD`
- **Validation:**
  - Missing `from` or `to`, malformed/nonexistent calendar date, or `from > to` -> **HTTP `400`**.
- **Aggregation:**
  - Query/filter all rentals where `status == RETURNED`, `returnedDate != null`, and `from <= returnedDate <= to` (inclusive of both bounds).
  - `returnedCount`: total count of matching `RETURNED` rentals.
  - `lateCount`: count of matching rentals where `returnedDate.isAfter(endDate)`.
  - `lateRate`: integer percentage `roundHalfUp(lateCount * 100 / returnedCount)`, or `0` when `returnedCount == 0`.
  - `revenue`: sum of `(rentalFee + extensionFee + lateFee + damageFee)` across matching rentals (use `long` internally if needed, matching integer VND).
- **Response (`200 OK`):**
  ```json
  {
    "from": "2026-12-01",
    "to": "2026-12-31",
    "returnedCount": 5,
    "lateCount": 3,
    "lateRate": 60,
    "revenue": 4200000
  }
  ```

### 4.5 Frontend (React)
- Add `"Trả máy"` action for `PICKED_UP` rentals with `damageFee` input (default `0`), displaying settled `lateFee`, `damageFee`, `refundAmount`, and `extraCharge` upon completion.
- Add a `"Báo cáo trả máy"` card with `from` and `to` date inputs and a `"Xem báo cáo"` button displaying `returnedCount`, `lateCount`, `lateRate` (%), and `revenue` (VND), plus error banner feedback on invalid inputs.

---

## Section 5: Acceptance Criteria, Edge Cases & Verification Matrix

### 5.1 Explicit Edge Cases Checklist (Các trường hợp biên)

#### Mục 4.1 — Date Filter, Device Type Filter & Pickup Flow
- **Date filter boundaries:**
  - `date == startDate` and `date == endDate` MUST both be included (`startDate <= date <= endDate`).
  - Malformed or nonexistent calendar dates (`2026-13-01`, `2026-02-29` in non-leap year 2026, `2026-12-1`, `"abc"`) MUST return `400` `{ "error": "..." }` and never `500`.
- **Category filter & combinations:**
  - `status`, `date`, and `category` MUST work independently and simultaneously (`AND` semantics).
  - Non-empty values outside `CAMERA` / `LENS` (including lowercase `camera` or unknown `DRONE`) MUST return `400`.
- **Pickup boundaries:**
  - `TODAY == startDate` and `TODAY == endDate` are valid pickup dates (`200`, `status -> PICKED_UP`).
  - `TODAY < startDate` (not yet started) or `TODAY > endDate` (expired/overdue) MUST return `409`.
  - Pickup on `PICKED_UP`, `RETURNED`, or `CANCELLED` rentals MUST return `409`.
  - Non-existent rental ID -> `404`; non-numeric rental ID (e.g., `/api/rentals/abc/pickup`) -> `400`.

#### Mục 4.2 — Tiered Rental Extension & MySQL History
- **`addedDays` boundaries:**
  - `newEndDate <= current endDate` (`addedDays <= 0`) -> `400`.
  - `addedDays = 1` or `3`: 100% of `dailyRate` per day (`200`).
  - `addedDays = 4` or `7`: days 1–3 at 100% + days 4–7 at 80% (`200`).
  - `addedDays >= 8` -> `400`.
  - Each extension resets tiered counting independently (e.g., a 2nd extension of 2 days is charged at 100% per day, not 80%).
- **State, overdue & limit boundaries:**
  - `endDate == TODAY` (last day of rental, not overdue) is allowed (`200` if no other block); `endDate < TODAY` is overdue (`409`).
  - `extensionCount == 1` is allowed (increments to `2`); `extensionCount >= 2` -> `409`.
  - Extensions on `RETURNED` or `CANCELLED` rentals -> `409`.
- **Overlap & rounding boundaries:**
  - Overlapping another `RESERVED` or `PICKED_UP` rental on the same device even on a single boundary day (`newEndDate == other.startDate`) -> `409`.
  - Overlapping `CANCELLED` or `RETURNED` rentals on the same device MUST be ignored (allowed).
  - Self-overlap MUST be excluded (`other.id != rental.id`).
  - Non-divisible `dailyRate` (e.g., `123456 * 0.8 = 98764.8`) MUST round `HALF_UP` to integer VND (`98765`).
- **Persistence & history boundaries:**
  - On a fresh database initialized from `init.sql`, backend startup auto-creates `rental_extensions` via JPA `ddl-auto: update`.
  - `GET /api/rentals/{id}/extensions`: unknown ID -> `404`; existing rental with 0 extensions -> `200` `{ "history": [] }`.

#### Mục 4.3 — Return Settlement & Return Report
- **Early & on-time boundaries:**
  - Early return (`TODAY < endDate`): NO rental fee refund, `lateDays = 0`, `lateFee = 0`, deposit settled against `damageFee`, `returnedDate = TODAY`.
  - On-time return (`TODAY == endDate`): `lateDays = 0`, `lateFee = 0`.
- **Late fee & deposit cap boundaries:**
  - `lateDays = 1` -> `roundHalfUp(dailyRate * 0.5)`; `lateDays = 2` -> `roundHalfUp(2 * dailyRate * 0.5)`; `lateDays = 3` -> `roundHalfUp(2 * dailyRate * 0.5 + dailyRate)`.
  - When `rawLateFee > deposit`, `lateFee` MUST be capped at `deposit`.
- **`damageFee` input boundaries:**
  - Omitted request body, omitted `damageFee`, or `damageFee: null` -> defaults to `0`.
  - `damageFee = 0` -> valid (`200`).
  - Negative (`-1`), decimal (`100.5`), string (`"100"`), or boolean (`true`) -> `400`.
- **Settlement boundaries:**
  - `totalDue < deposit` -> `refundAmount = deposit - totalDue`, `extraCharge = 0`.
  - `totalDue == deposit` -> `refundAmount = 0`, `extraCharge = 0`.
  - `totalDue > deposit` (e.g., `lateFee == deposit` and `damageFee > 0`) -> `refundAmount = 0`, `extraCharge = totalDue - deposit`.
- **Post-return immutability:**
  - Calling `pickup`, `extend`, or `return` again on a `RETURNED` rental MUST return `409`.
- **Return report boundaries:**
  - `from == to` (single-day range, inclusive) -> `200`.
  - `from > to`, missing `from`/`to`, or invalid calendar date -> `400`.
  - Empty range (`returnedCount = 0`) -> `lateCount = 0`, `lateRate = 0`, `revenue = 0`.
  - `returnedDate` matching exact `from` or `to` boundary MUST be included; non-`RETURNED` rentals MUST be excluded.
  - `lateRate` rounds `HALF_UP` to integer percent (e.g., `1/3 -> 33`, `2/3 -> 67`).

### 5.2 Verification Matrix

| Area | Scenario | Expected Result |
| --- | --- | --- |
| 4.1 Date Filter | `GET /api/rentals?date=2026-12-22` | Includes rentals with `endDate == 2026-12-22` (e.g., #3, #6) |
| 4.1 Date Filter | `GET /api/rentals?date=2026-13-01` | `400` `{ "error": "..." }` |
| 4.1 Category Filter | `GET /api/rentals?category=LENS&status=PICKED_UP&date=2026-12-22` | Only `LENS` + `PICKED_UP` active on `2026-12-22` |
| 4.1 Category Filter | `GET /api/rentals?category=DRONE` | `400` `{ "error": "..." }` |
| 4.1 Pickup | `POST /api/rentals/1/pickup` (active `RESERVED`) | `200`, `status = PICKED_UP` |
| 4.1 Pickup | `POST /api/rentals/2/pickup` (`startDate > TODAY`) | `409` `{ "error": "..." }` |
| 4.1 Pickup | `POST /api/rentals/999/pickup` | `404` `{ "error": "..." }` |
| 4.2 Extend | 1–3 added days, no overlap | `200`, `100% * dailyRate * days`, `extensionCount + 1`, history persisted |
| 4.2 Extend | 4–7 added days, no overlap | `200`, `3*100% + (days-3)*80%`, `extensionCount + 1`, history persisted |
| 4.2 Extend | Overlap on `newEndDate` with `RESERVED`/`PICKED_UP` | `409` |
| 4.2 Extend | `extensionCount >= 2` or `endDate < TODAY` | `409` |
| 4.2 Extend | `newEndDate <= endDate` or `addedDays > 7` or bad date | `400` |
| 4.2 History | `GET /api/rentals/{id}/extensions` after reload | `200` with persisted MySQL history rows |
| 4.3 Return | Early return (`TODAY < endDate`) | `200`, `lateFee = 0`, no rentalFee refund, deposit settled vs `damageFee` |
| 4.3 Return | On-time return (`TODAY == endDate`) | `200`, `lateFee = 0`, deposit settled vs `damageFee` |
| 4.3 Return | 1–2 days late | `200`, `50% * dailyRate * lateDays` capped at `deposit` |
| 4.3 Return | >= 3 days late hitting deposit cap | `200`, `lateFee == deposit`, `extraCharge = damageFee` (or excess) |
| 4.3 Return | Negative/decimal `damageFee` | `400` |
| 4.3 Return | Non-`PICKED_UP` rental, or post-return pickup/extend | `409` |
| 4.3 Report | `GET /api/reports/returns?from=...&to=...` | `200`, exact `returnedCount`, `lateCount`, `lateRate`, `revenue` |
| 4.3 Report | Missing date, invalid date, or `from > to` | `400` |

---

## Section 6: Out of Scope / Non-Goals (Phạm vi không làm)

The following items are explicitly **out of scope** for Part A and MUST NOT be implemented:
1. **Authentication & Authorization:** No login, JWT/session auth, user accounts, or role-based access control.
2. **External Payments & Notifications:** No online payment gateway integration, PDF invoice/receipt generation, or email/SMS alerts.
3. **Extra Device / Rental CRUD:** No `POST`/`PUT`/`DELETE /api/devices`, and no rental editing or cancellation endpoints beyond existing starter-kit + Mục 4.1–4.3.
4. **Pro-rata Early Return Refunds:** Early returns (`TODAY < endDate`) do NOT calculate or issue partial refunds for unused rental days (see decision in Section 4.2).
5. **Backfilling Seed Extension Rows:** No synthetic/retroactive rows inserted into `rental_extensions` for pre-seeded rentals in `init.sql` (e.g., rentals #9 and #15 already seeded with `extension_count > 0`).
6. **Protected Files & Config Changes:** No modifications to `sample-agent.diff`, `lenshub-rental/database/init.sql`, or `LENSHUB_TODAY=2026-12-21` in `lenshub-rental/.env`.
7. **Frontend Library Additions / Redesign:** No external UI frameworks, routing libraries, or visual redesign beyond minimal React 18 + Vite 5 + `styles.css` additions required for Mục 4.1–4.3.
