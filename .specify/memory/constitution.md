# LensHub Rental Constitution

## Core Principles

### I. Data Independence (NON-NEGOTIABLE)
Application logic MUST never hardcode device IDs, rental IDs, sample dates, or hardcoded monetary amounts. All date-sensitive rules MUST read the system date from `RentalService.getToday()` (`LENSHUB_TODAY` / `lenshub.today`), and all calculations MUST derive rates and deposits dynamically from the persisted `Device` and `Rental` records so the codebase passes evaluation on any dataset.

### II. Integer VND Precision
All monetary values (`rentalFee`, `extensionFee`, `lateFee`, `damageFee`, `refundAmount`, `extraCharge`, `revenue`) MUST be computed and persisted as integer VND (rounded `HALF_UP` to the nearest đồng). Percentage-based fees (80% extension tier, 50% late-fee tier, rounded integer `lateRate` %) MUST use exact decimal arithmetic (`BigDecimal` with `RoundingMode.HALF_UP`) rather than lossy floating-point or truncated integer division.

### III. Strict HTTP Error Contract
Every API error MUST return JSON `{ "error": "..." }` with exact semantic HTTP status codes:
- `400 Bad Request` for malformed payloads, invalid/nonexistent `YYYY-MM-DD` dates, invalid enum/filter values, non-integer or negative numeric inputs, and invalid date intervals.
- `404 Not Found` when a target resource (`Device`, `Rental`) does not exist.
- `409 Conflict` when a request violates state transitions, pickup windows, extension limits, overdue constraints, or schedule overlap rules.
Unhandled exceptions MUST NOT leak `500` responses for client input errors.

### IV. Auto-DDL Compatibility on Fresh `init.sql`
Grading resets the MySQL schema by running `lenshub-rental/database/init.sql`. Any newly introduced database tables or columns MUST be automatically created on backend startup via JPA Entity definitions (`spring.jpa.hibernate.ddl-auto=update`) without requiring manual DDL execution.

### V. Non-Regression of Baseline Features
Existing starter-kit capabilities—`GET /api/health`, `GET /api/devices`, `GET /api/rentals`, `POST /api/rentals`, active-status conflict checking, and status filtering—MUST remain intact and backward-compatible across all phases.

### VI. Spec-First & Phased Git Traceability
All implementation MUST follow `.specify/specs/001-lenshub-part-a/` (`spec.md` → `plan.md` → `tasks.md`). Work is executed in sequential phases (4.1, 4.2, 4.3, Final Audit), each verified via real `curl` scenarios and `npm run build` before creating a dedicated Conventional Commit. Protected files (`sample-agent.diff`, `lenshub-rental/database/init.sql`, `LENSHUB_TODAY` in `.env`) and build/dependency artifacts MUST remain untouched and untracked.

## Technical Stack & Constraints
- **Backend:** Java 17, Spring Boot 3.3.5, Spring Data JPA, MySQL 8 (`lenshub-rental/backend/`).
- **Frontend:** React 18, Vite 5 (`lenshub-rental/frontend/`).
- **Language:** All new files, classes, methods, variables, endpoints, tables, and columns MUST use meaningful English identifiers; UI labels remain consistent with the Vietnamese LensHub interface.

## Governance
This constitution supersedes ad-hoc implementation choices. Any design decision not explicitly fixed by the prompt (such as early return handling in Mục 4.3) MUST be explicitly documented in `spec.md` before implementation and referenced in `submission.md`.

**Version**: 1.0.0 | **Ratified**: 2026-12-18 | **Last Amended**: 2026-12-18
