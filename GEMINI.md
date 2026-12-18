# GEMINI.md — Workspace Instructions

Follow all project conventions, protected-file guardrails, domain rules, and verification commands defined in [AGENTS.md](./AGENTS.md).

## Quick Reference
- **Specification & Decisions:** `.specify/specs/001-lenshub-part-a/spec.md` (includes the **Early Return Policy** decision in **Section 4.2**).
- **Technical Plan:** `.specify/specs/001-lenshub-part-a/plan.md`
- **Task Tracker:** `.specify/specs/001-lenshub-part-a/tasks.md`
- **Project Constitution:** `.specify/memory/constitution.md`

## Non-Negotiables
- Do NOT edit `sample-agent.diff`, `lenshub-rental/database/init.sql`, or `LENSHUB_TODAY=2026-12-21` in `lenshub-rental/.env`.
- Do NOT hardcode IDs, dates, or money amounts.
- Do NOT stage/commit `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, or `frontend/dist/`.
- Verify each phase with real `curl` requests (happy path + `400`/`404`/`409`) and `npm run build` in `lenshub-rental/frontend/` before creating that phase's commit.
