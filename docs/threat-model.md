# Threat model

First version: 24 December 2026, phase 0. Almost nothing is built yet, so this is mostly a list of what each phase must deliver. Review it at the end of every phase, and whenever an entry point is added.

## What we protect

| Asset | Why it matters |
| --- | --- |
| Original photos and seals | They decide whether a person pays |
| Separation between tenants | One client must never see another's data |
| Claim decisions | A wrong or faked approval charges someone |
| Personal data: plates, faces, names, signatures, places | Privacy law, and harm to people |
| Signing keys, tokens and webhook secrets | They let someone act as us or as a client |
| Models and training photos | Poisoned data or a swapped model changes findings |

## Who might attack

- **A renter** who wants to hide damage, or open someone else's inspection
- **Client staff** who want to invent or enlarge a charge, or skip the review
- **Another tenant** who is curious or a competitor
- **An outsider** on the internet, with no account
- **A supplier** whose package, image or build tool has been taken over
- **Us**: a mistake or a misused administrator login

## Trust boundaries

```mermaid
flowchart LR
  subgraph Untrusted
    P[Renter's phone]
    B[Staff browser]
    C[Client systems]
    V[Anyone checking a report]
  end
  subgraph Ours
    API[API]
    KC[Keycloak]
    S3[(Storage)]
    DB[(Database)]
    MQ[Queue]
    W[AI worker]
  end
  P -- link token --> API
  P -- signed URL --> S3
  B -- login --> KC
  B -- token --> API
  C -- token --> API
  V -- code --> API
  API --> DB
  API <--> MQ
  API --> S3
  MQ <--> W
  W <--> S3
  API -- webhook --> C
```

## Entry points

"Done" means that it is built and tested. Everything else names the phase that must build it.

### 1. Capture and claim links

| Threat | Answer | Phase |
| --- | --- | --- |
| A link is guessed or forged | Signed token, rate limit | 2 |
| A link is forwarded or found later | One inspection, 30 minutes, can be revoked; token after `#`, so not in logs | 2 |
| A renter opens another inspection | The API compares the token with every object it touches | 2 |
| A claim link reaches the wrong person | Limited actions, expiry at the deadline, each opening is recorded | 3 |

### 2. Photo upload

| Threat | Answer | Phase |
| --- | --- | --- |
| A photo is replaced after upload | Storage refuses to overwrite; checksum and size are signed | Done in the local stack |
| Old photos, or photos of another car | Camera only, plate check, server time | 2 |
| A file attacks the image decoder | Type and size check, decoding in a sandbox without network, 20 MB limit | 2 |
| Location leaks through photo metadata | Metadata is removed from every shared copy | 2 |
| Storage is filled on purpose | Limits per inspection and per tenant | 2 |

### 3. Staff login and console

| Threat | Answer | Phase |
| --- | --- | --- |
| A stolen password | Second factor, lockout after failed logins | 1, lockout done in the development realm |
| Staff move themselves to another tenant | Only an administrator can set the tenant | Done in the development realm |
| A client's administrator moves a user into another tenant | Clients never get Keycloak administrator rights; they manage staff through our API, which fixes the tenant | 1 |
| A script injected into the page | Content security policy, no unsafe HTML | Policy done, 1 |
| A token stolen from the browser | 5-minute tokens, refresh tokens work once | Done in the development realm |

### 4. API

| Threat | Answer | Phase |
| --- | --- | --- |
| Tenant A reads or changes tenant B's data | Row-level security, tenant from the token only, isolation test on every endpoint | 1, all but the endpoint tests done |
| A forged token, or one made for another service | Check signature, issuer, audience and expiry | Done |
| An error message reveals SQL, settings or personal data | One error format without details; the log leaves out messages too | Done |
| A repeated request creates two claims | Idempotency key | 1 |
| A machine or script approves a charge | No machine scope exists; a named human approval is checked again at settlement | 3 |
| One person approves everything unseen | Disputes go to another reviewer; approval speed is tracked | 3 |
| Too many requests | Rate limits per tenant and per address | 1 |
| Settings or memory leak through management pages | Only the health check is reachable | Done |

### 5. Public report check

| Threat | Answer | Phase |
| --- | --- | --- |
| Codes are tried one after another | Long random codes, rate limit | 3 |
| The page reveals personal data | It returns only genuine or not, type, version and date, through its own database role | 3 |
| Someone builds a fake check page | The report names our address; we cannot fully prevent this | 3 |

### 6. Webhooks

| Threat | Answer | Phase |
| --- | --- | --- |
| A client's address points into our own network | Block private addresses after the name is resolved, and on every redirect | 3 |
| A faked or repeated message to a client | HMAC signature with a timestamp | 3 |

### 7. AI worker and queue

| Threat | Answer | Phase |
| --- | --- | --- |
| A swapped or booby-trapped model file | ONNX only, SHA-256 checked before loading | Done |
| A photo made to fool the model | Uncertain goes to a person; a person approves every charge | 3 to 5 |
| A broken-in worker reaches other data | No database access; storage access limited to the job's photos | Database part done, 3 |
| Forged results on the queue | Own login for the worker, messages checked against the schema | 3 |
| Poisoned training photos | Known sources only, versioned data, locked test set | 4 |

### 8. Build and delivery

| Threat | Answer | Phase |
| --- | --- | --- |
| A taken-over package or build action | Exact versions, actions and images pinned by hash, npm install scripts blocked | Done |
| A bad new version is adopted too early | 7-day wait before updates | Configured, starts when Renovate is installed |
| A pull request from a stranger runs code in our CI | Read-only token, no secrets in CI, no `pull_request_target` | Done |
| A known hole in a package or image | Scans on every pull request and every Monday | Done |
| A secret in Git | Secret scan over the whole history, GitHub push protection | Done |
| Unreviewed code reaches `main` | Pull request and green checks required, no bypass | Done, but see below |
| A swapped image in production | Signed images; the server must check the signature | Signing done, 6 |

### 9. Operators

| Threat | Answer | Phase |
| --- | --- | --- |
| An administrator changes evidence | Signed seals, hash-chained audit log, copies kept apart | 2, 6 |
| Data is lost | Backups with a tested restore | 3 |
| A lost laptop | Encrypted disk; no real customer data in development | Rule from now on |

## Risks we accept for now

- **One developer.** GitHub cannot require a second reviewer. Automated checks and a review at the end of each phase reduce this, but do not replace a second person.
- **Honest photos cannot be proven.** We can prove that a photo did not change, not that the scene was real.
- **The local stack is not hardened.** It uses plain HTTP, one database superuser, and storage ports without a login inside its own network. It must never hold real data.
- **The repository is public,** so an attacker can read this page. It lists no weakness in a running system, and must stay that way.
