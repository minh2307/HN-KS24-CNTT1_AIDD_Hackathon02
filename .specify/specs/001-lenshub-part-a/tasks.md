# Tasks: LensHub Rental Part A

**Input:** `.specify/specs/001-lenshub-part-a/spec.md` and `plan.md`  
**Constraint:** Execute strictly in phase order. Verify (`curl` + `npm run build`) and create 1 Git commit per phase before moving to the next. Update `[x]` as each task completes.

---

## Phase 1: Mục 4.1 — Date Filter, Device Category Filter & Pickup Flow

- [x] T001 Fix inclusive date filter (`startDate <= date <= endDate`) and strict `YYYY-MM-DD` validation (`400` on invalid/nonexistent date) in `lenshub-rental/backend/src/main/java/com/lenshub/service/RentalService.java`
- [x] T002 Add `category` (`CAMERA` / `LENS`) filtering (`400` on invalid category, combinable with `status` and `date`) in `RentalService.java` and `RentalController.java`
- [x] T003 Add `MethodArgumentTypeMismatchException` / `MissingServletRequestParameterException` `400` handlers in `GlobalExceptionHandler.java`
- [x] T004 Implement `POST /api/rentals/{id}/pickup` (`404` missing, `409` non-`RESERVED` or outside `[startDate, endDate]`) in `RentalService.java` and `RentalController.java`
- [x] T005 Add device category dropdown filter and `"Nhận máy"` button with immediate list refresh in `lenshub-rental/frontend/src/api/rentalsApi.js` and `App.jsx`
- [x] T006 Verify Phase 1 (`curl` happy paths + `400`/`404`/`409` cases, `npm run build`) and commit: `feat(4.1): fix date filter, add device type filter and pickup flow`

---

## Phase 2: Mục 4.2 — Tiered Rental Extension & MySQL History

- [x] T007 Create `RentalExtension` JPA entity (`rental_extensions` table auto-created via `ddl-auto=update`) and `RentalExtensionRepository` in `lenshub-rental/backend/src/main/java/com/lenshub/`
- [x] T008 Create `ExtendRentalRequest` and `ExtendRentalResponse` DTOs in `lenshub-rental/backend/src/main/java/com/lenshub/dto/`
- [x] T009 Implement `POST /api/rentals/{id}/extend` (validation, overlap check on `[endDate+1 .. newEndDate]`, tiered 100%/80% VND calculation, transactional state + history persistence) and `GET /api/rentals/{id}/extensions` in `RentalService.java` and `RentalController.java`
- [x] T010 Add `"Gia hạn"` flow and F5-persistent per-rental extension history view in `lenshub-rental/frontend/src/api/rentalsApi.js`, `App.jsx`, and `styles.css`
- [x] T011 Verify Phase 2 against clean `init.sql` auto-DDL (`curl` 1–3 days, 4–7 days, overlap, 3rd extension, overdue, `400`/`404`/`409`, history persistence, `npm run build`) and commit: `feat(4.2): implement rental extension with tiered fee and MySQL history`

---

## Phase 3: Mục 4.3 — Rental Return Settlement & Return Report

- [x] T012 Create `ReturnRentalRequest` (strict integer `damageFee >= 0` validation) and `ReturnReportResponse` DTOs in `lenshub-rental/backend/src/main/java/com/lenshub/dto/`
- [x] T013 Add repository query in `RentalRepository.java` and implement `POST /api/rentals/{id}/return` (early-return no-refund rule, tiered 50%/100% late fee capped at deposit, settlement calculation, `RETURNED` status + `returnedDate = TODAY`) in `RentalService.java` and `RentalController.java`
- [x] T014 Create `ReportController.java` and implement `GET /api/reports/returns?from=YYYY-MM-DD&to=YYYY-MM-DD` (`400` validation, `returnedCount`, `lateCount`, integer `lateRate`, `revenue`) in `RentalService.java`
- [x] T015 Add `"Trả máy"` action (with `damageFee` input and settlement result display) and `"Báo cáo trả máy"` UI section in `lenshub-rental/frontend/src/api/rentalsApi.js`, `App.jsx`, and `styles.css`
- [x] T016 Verify Phase 3 (`curl` on-time, early return, 1–2d late, >=3d late/deposit cap, `damageFee`, bad `damageFee`, post-return `409`, report valid & invalid params, `npm run build`) and commit: `feat(4.3): implement rental return settlement and return report`

---

## Phase 4: Final Verification & Git Audit

- [ ] T017 Re-verify baseline features (`GET /api/devices`, `GET /api/rentals`, `POST /api/rentals`, overlap blocking, status filter) and `npm run build` (`0` errors)
- [ ] T018 Run and record `git status`, `git log --oneline`, and `git diff --stat <first-commit>..HEAD`, confirming `sample-agent.diff`, `init.sql`, `.env` (`LENSHUB_TODAY=2026-12-21`) untouched and build/dependency artifacts untracked
