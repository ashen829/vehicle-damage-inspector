# 6. Tenant isolation

Date: 2026-12-23

## Context
Every tenant table forces row-level security, and the tenant comes from the token. Three jobs do not fit: the outbox publisher serves all tenants, retention covers all tenants, and `/verify/{code}` has no login.

## Decision
- The tenant is set per transaction from a verified token. With no tenant set, queries return no rows.
- No runtime role has `BYPASSRLS` or owns tables. Migrations use a separate role.
- **Outbox publisher:** its own role, with a policy on `outbox_event` and `webhook_delivery` only.
- **Retention job:** its own role. It lists tenants, then works through them one at a time with the tenant set.
- **Verification:** its own role, limited to one lookup by code. It returns only whether the report is genuine, its type, version and issue date.

## Consequences
The isolation suite tests all four roles, not only the application's. A new cross-tenant need requires a new record.
