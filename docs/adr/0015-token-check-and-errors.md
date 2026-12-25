# 15. Token check and errors

Date: 2026-12-25

## Context
[Record 6](0006-tenant-isolation.md) sets the tenant per transaction from a verified token, and [record 13](0013-tenant-in-keycloak.md) says what Keycloak puts in it. This record says how the API checks the token, passes the tenant to the database, and reports errors.

## Decision
- The API checks signature, issuer, expiry, audience `inspector-api`, and that `tenant_id` is one complete UUID. A token that fails any of these gets 401. Only the health check works without a token.
- Spring's CSRF protection stays on. It never refuses a request that carries a login token, because another website cannot send one. Any other request that could change data is refused. It remembers nothing, so the API needs no sessions or cookies.
- One transaction manager sets the tenant as each transaction starts. No module sets it itself. If it cannot be set, the transaction does not start.
- The issuer and the address of the keys are separate settings, because browsers reach Keycloak at another address than the API does.
- The API fetches the keys when the first token arrives. It starts without Keycloak, and answers 503 while it cannot read them.
- Every error is an RFC 9457 problem with a `code` that never changes its meaning, and an `instance` that is a random number for that one error. Clients must use `code`, not the text.
- For an unexpected error the log holds that number, the type of error and the line in our code. It leaves out the message and the stack trace, because they can hold SQL or personal data.

## Consequences
- A query outside a transaction sees no rows. So does background work, until it gets its own role as in record 6.
- Code that opens transactions in another way, such as JPA, must set the tenant too.
- A stolen or withdrawn token works until it expires: 5 minutes, plus 1 minute for clocks that differ.
- Leaving out messages makes faults harder to trace. The trace in Grafana helps to fill the gap.
