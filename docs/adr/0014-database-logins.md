# 14. Database logins

Date: 2026-12-24

## Context
[Record 6](0006-tenant-isolation.md) says that migrations use their own role. Spring Boot normally runs migrations when the API starts, so the API would hold a password that can switch off row security.

## Decision
- `inspector_migrator` owns the tables. `inspector_app` is the API's login and gets only the rights each table needs.
- A separate `migrate` container updates the tables and stops. The API starts only if that worked, and never receives the migration password.
- Every key, unique rule and link between tables includes `tenant_id`, because PostgreSQL [does not apply row security](https://www.postgresql.org/docs/current/ddl-rowsecurity.html) when it checks them.
- `TableRulesTests` enforces this for every table. An exception must be added there and explained in a new record.

## Consequences
- Row security limits the migration login too. A migration that changes existing rows must set each tenant in turn and check how many rows it changed, or it silently changes nothing.
- The policy trusts the API to set the right tenant. Setting it only from the verified token is a separate protection.
- Running the backend from its source does update the tables itself, for convenience on a developer's machine.
