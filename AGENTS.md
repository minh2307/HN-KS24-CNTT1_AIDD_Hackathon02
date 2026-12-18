# AGENTS.md — Project Conventions for `lenshub-rental`

## 1. Repository & Stack Overview
- **Application root:** `lenshub-rental/`
- **Backend:** Java 17, Spring Boot 3.3.5, Spring Data JPA, Gradle (`lenshub-rental/backend/`)
- **Database:** MySQL 8 (`lenshub-rental/database/init.sql`)
- **Frontend:** React 18, Vite 5 (`lenshub-rental/frontend/`)
- **Specification & Planning:** `.specify/memory/constitution.md` and `.specify/specs/001-lenshub-part-a/` (`spec.md`, `plan.md`, `tasks.md`)

---

## 2. Protected Files & Forbidden Actions
1. **NEVER modify:**
   - `sample-agent.diff`
   - `lenshub-rental/database/init.sql`
   - `LENSHUB_TODAY=2026-12-21` inside `lenshub-rental/.env`
2. **NEVER stage or commit:**
   - `lenshub-rental/.env`
   - `lenshub-rental/backend/build/`
   - `lenshub-rental/backend/.gradle/`
   - `lenshub-rental/frontend/node_modules/`
   - `lenshub-rental/frontend/dist/`
3. **One focused commit per phase:** Do not bundle unrelated changes across phases. Keep `git diff` minimal and scoped to the current phase.

---

## 3. Domain & Engineering Rules
1. **Data Independence:** Never hardcode device/rental IDs, dates, or money amounts in application logic. All evaluation is re-run against arbitrary datasets. Always derive `TODAY` from `RentalService.getToday()` (`lenshub.today` / `LENSHUB_TODAY`).
2. **Integer VND Precision:** All monetary amounts (`rentalFee`, `extensionFee`, `lateFee`, `damageFee`, `refundAmount`, `extraCharge`, `revenue`) are integer VND rounded with `RoundingMode.HALF_UP` to the nearest đồng. Use `BigDecimal` for percentage calculations before converting to `int`.
3. **English Naming:** All new files, Java classes, DTOs, fields, methods, React functions/components, MySQL tables, and columns must use clear, meaningful English names.
4. **Unified API Error Contract:** Every error response returns JSON `{ "error": "..." }` via `ApiException` / `GlobalExceptionHandler` with exact HTTP status codes:
   - `400 Bad Request`: invalid payload, invalid/nonexistent `YYYY-MM-DD` date, invalid enum/query param, non-integer/negative numeric input, or invalid date range (`from > to`, `newEndDate <= endDate`, `addedDays > 7`).
   - `404 Not Found`: referenced rental or device ID does not exist.
   - `409 Conflict`: business state or scheduling rule violation (invalid status transition, pickup outside rental window, overdue extension, max extensions reached, overlap with active rental).
5. **Auto-DDL on Fresh Database:** Because grading resets the database using `lenshub-rental/database/init.sql`, any new table (such as `rental_extensions`) must be automatically created on backend startup via JPA Entity mapping (`spring.jpa.hibernate.ddl-auto=update`). Do not rely on manual SQL table creation.
6. **Non-Regression Baseline:** Preserve all existing starter-kit functionality (`GET /api/health`, `GET /api/devices`, `GET /api/rentals`, `POST /api/rentals`, schedule overlap blocking, status filtering).

---

## 4. Verification Harness
Every phase must be verified with concrete commands before committing:
1. **Protected Files & Git Safety Check:**
   ```bash
   git status
   git ls-files lenshub-rental/.env lenshub-rental/backend/build lenshub-rental/backend/.gradle lenshub-rental/frontend/node_modules
   git diff --name-only <first-commit>..HEAD -- sample-agent.diff lenshub-rental/database/init.sql
   ```
   All three checks after `git status` MUST output empty results.
2. **Backend (Java 17) Startup & Health Check:**
   - Run with JDK 17 (host JDK 17 `./gradlew bootRun` or Docker `gradle:8.10.2-jdk17-alpine` with `--network host` against MySQL on `127.0.0.1:3306`).
   - Verify server readiness and system date:
     ```bash
     curl -s http://localhost:8080/api/health
     # Expected: {"ok":true,"today":"2026-12-21"}
     ```
3. **Fresh DB Auto-DDL Check (Phase 2+):**
   ```bash
   mysql -u "$DB_USERNAME" -p"$DB_PASSWORD" < lenshub-rental/database/init.sql
   # Restart backend, then confirm auto-created table exists:
   mysql -u "$DB_USERNAME" -p"$DB_PASSWORD" -D lenshub_db -e "SHOW TABLES LIKE 'rental_extensions';"
   ```
4. **Real `curl` API & Frontend Build Checks:**
   - Execute `curl` requests covering every happy path and `400`/`404`/`409` edge case defined in `.specify/specs/001-lenshub-part-a/plan.md`.
   - Build frontend and confirm zero errors:
     ```bash
     cd lenshub-rental/frontend && npm run build
     ```
5. **Final Git Audit:**
   ```bash
   git status && git log --oneline && git diff --stat <first-commit>..HEAD
   ```
