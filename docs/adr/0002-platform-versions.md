# 2. Platform versions

Date: 2026-12-23

## Context
The plan named Spring Boot 4.1.3 and Python 3.13. Both have been overtaken. Some newest releases do not work together yet.

## Decision
| Tool | Version | Reason |
| --- | --- | --- |
| Java | 25 | Long-term support |
| Spring Boot, Modulith | 4.2.1, 2.2.0 | Modulith 2.2.0 is built against Boot 4.2.0 |
| PostgreSQL | 18, not 19 | [Keycloak](https://www.keycloak.org/server/db) and [Flyway](https://documentation.red-gate.com/fd/postgresql-database-277579325.html) list support only up to 18 |
| Flyway | 12.11.0, not 13 | The version Spring Boot 4.2.1 manages |
| Angular, TypeScript | 22, 6.0 | Angular 22 requires TypeScript below 6.1 |
| Node | 26 | Long-term support until April 2029 |
| Python | 3.14 | 3.13 now receives security fixes only |

Exact patch versions live in build files, and Renovate proposes updates. Use the versions Spring Boot manages unless a record says otherwise.

## Consequences
These came from published metadata. By 24 December 2026 all of them had run together in CI except Flyway, which arrives with the first tables in phase 1. Move to PostgreSQL 19 only when Keycloak and Flyway both list it.
