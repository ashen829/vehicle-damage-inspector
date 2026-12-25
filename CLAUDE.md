# CLAUDE.md

Vehicle Damage Inspector: multi-tenant vehicle inspection service.
The full plan is docs/PLAN.md. Read the sections your task touches first.

## How to work
- Do one task from the current phase at a time. Do not start later phases.
- Plan first. List files, tests and risks, then wait for approval.
- Write the failing test before the code for rules, state machines and money.
- Run the full check before saying a task is done. Show the real output.
- If the plan is wrong or unclear, stop and ask. Record the answer in docs/adr.
- Never weaken, skip or delete a test to make a build pass.
- Check current library docs before using an API you are unsure of.

## Rules that must never break
- Every tenant table has tenant_id and forced row-level security.
- The tenant comes from the token, never from the request.
- A charge needs a named human approver. No setting may bypass this.
- Sealed inspections and original photos never change. Only the retention job deletes them.
- Modules do not read each other's tables.
- The AI worker has no database access.
- Money is BigDecimal plus currency. Time is UTC.
- No non-commercial or AGPL models, weights or datasets, and no AGPL libraries in our code.
- No real photos, weights or secrets in Git. No personal data in logs.

## Commands
- Repository checks: `scripts/test-checks.sh` and `scripts/check-files.sh`
- Backend, all checks, needs Docker running: `cd backend && ./gradlew build`
- Backend, fix style: `./gradlew spotlessApply`
- Backend, one test: `./gradlew test --tests '*ModuleBoundaryTests'`
- Backend, run: `scripts/dev.sh services`, then `./gradlew bootRun` and open http://127.0.0.1:8180/actuator/health
- Web, first time: `cd web && nvm install && npm ci`
- Web, all checks: `npm run check`
- Web, fix style: `npm run format`
- Web, one test: `npx ng test console --watch=false` (or `capture`, `ui`)
- Web, run: `npm run start:capture` on port 4310, `npm run start:console` on port 4320
- Worker, all checks: `ai/worker/check.sh`
- Worker, fix style: `cd ai/worker && uv run ruff format . && uv run ruff check --fix .`
- Worker, one test: `uv run pytest -k hash`
- Full stack: `scripts/dev.sh up`, check it with `scripts/dev.sh test`, stop with `scripts/dev.sh down`
- Only the services, to run apps from the source: `scripts/dev.sh services`
- Security scans, needs trivy: `scripts/scan.sh dependencies web ai/worker`. CI also scans images and licences.

## Git
- Branch per task, Conventional Commits, pull request to main.
- Keep each pull request to one concern.
