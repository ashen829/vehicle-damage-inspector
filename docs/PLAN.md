# Vehicle Damage Inspector: build plan

Dec 23, 2026 · @ROFI

Reasons and details behind these choices are in the [decision records](adr/README.md).

## Product and key decisions

A multi-tenant service that photographs a vehicle at pickup and return, finds scratches and dents, shows what is new, and produces a signed report. Rental, leasing and insurance companies use it through a web app or an API.

The repository is `github.com/ashen829/vehicle-damage-inspector`. The name is a working title.

| Decision | Choice | Why |
| --- | --- | --- |
| Automatic settlement | The system closes “no new damage” cases by itself. A person approves every charge. | Hertz was criticised for [billing without human review](https://www.thestar.com.my/tech/tech-news/2025/07/18/ai-is-making-sure-you-pay-for-that-ding-on-your-rental-car). |
| Comparison method | For each damage found at return, look again at the same spot in the pickup photo | At Sixt, a scanner [missed old damage at pickup, then flagged it at return](https://thepointsguy.com/travel/rental-car-ai-scanner-mistake). Comparing two lists of detections repeats that error. |
| Capture | Guided photos from 8 positions, then close-ups of any damage | Scratches are small. Still photos are sharper than video frames. Free video walk-around comes in release 2. |
| Capture client | Web app opened from a link or QR code | Renters install nothing, and other companies can use it on day one. |
| Backend shape | One modular Spring Boot application plus one Python AI worker | One developer can run it. Module boundaries allow a later split. |
| AI hosting | Models run on our own hardware, with no outside AI service | Keeps customer photos private and the cost per inspection predictable. |
| Model licences | Only licences that allow closed commercial use | The product will be sold. |

## Scope

Release 1 serves car rental end to end. Leasing and insurance reuse the same core and follow in release 2.

| Area | Release 1: rental | Release 2: leasing and insurance |
| --- | --- | --- |
| Capture | 8 guided positions, close-ups, blur and light checks, retry on weak signal | Video walk-around, interior, wheels, underbody |
| Vehicle identity | Plate typed or scanned, checked against the photos | VIN scan and vehicle data lookup |
| Extra readings | Odometer and fuel level, typed with a photo | Read automatically |
| Damage types | Scratch, dent, crack, broken glass, broken lamp, missing part | Paint chip, corrosion, flat tyre, wheel damage |
| Comparison | Pickup against return | Lease start against lease end, policy start against claim |
| Review | Reviewer queue, side-by-side view, edit or reject a finding | Second reviewer, sampling checks |
| Claim | Review, notify, accept or dispute, settle | Fair-wear rules, assessor assignment |
| Cost | Client’s own price list by part, type and size | Repair-estimate system integration |
| Report | PDF and JSON, public verification page | Client templates, more languages |
| Integration | REST API, webhooks, API keys | Embeddable capture component, single sign-on |

The product does not:

- **Take payments.** It sends an approved result, and the client’s own system charges.
- **Judge structural safety.** It covers visible exterior damage only, and every report says so.
- **Give exact measurements.** Size is a share of the panel plus a small, medium or large band, [defined here](data/labelling-guide.md#size-bands). One phone photo has no reliable scale.

## Inspection flow

```mermaid
flowchart TD
  P[Pickup photos, 8 positions] --> D1[AI marks damage] --> S[Both sides sign] --> B[Baseline locked]
  R[Return photos, same positions] --> D2[AI marks damage] --> C[Compare, re-check pickup photo]
  B --> C --> Q{New damage?}
  Q -- no --> X[Close, no charge, automatic]
  Q -- yes or unsure --> V[Reviewer decides] --> N[Renter responds]
  N -- dispute --> V
  N --> Z[Settled, result sent to client]
```

The inspection and the claim are separate state machines. Any other transition is rejected and logged.

- **Inspection:** `CREATED → CAPTURING → PROCESSING → AWAITING_CONFIRMATION → SEALED`. Side exits are `RECAPTURE_REQUIRED`, `FAILED` and `CANCELLED`.
- **Comparison:** `PENDING → PROCESSING → NO_NEW_DAMAGE | REVIEW_REQUIRED | INCONCLUSIVE`. `INCONCLUSIVE` always goes to a reviewer.
- **Claim:** `OPEN → UNDER_REVIEW → NOTIFIED → ACCEPTED → SETTLED`. A reviewer can move `UNDER_REVIEW` to `DISMISSED`. `DISPUTED` returns to `UNDER_REVIEW` with a different reviewer. If the renter never replies, `NOTIFIED` moves to `SETTLED` at the deadline. The [full table](adr/0010-claim-rules.md) decides.

A sealed inspection never changes. A correction creates a new version that links to the old one.

## Architecture

```mermaid
flowchart TD
  CAP[Capture web app] --> API
  CON[Operations console] --> API
  CLI[Client systems] <--> API
  CAP -- signed upload --> S3
  API[Platform API, Spring Boot: tenancy, inspection, comparison, claim, evidence, report, integration, audit]
  API --> PG[(PostgreSQL)]
  API <--> MQ[RabbitMQ]
  API --> S3[(Object storage)]
  MQ <--> AI[AI worker, Python]
  AI <--> S3
```

- **Module rule:** modules talk through public interfaces or domain events, never through each other’s tables. A Spring Modulith test fails the build on a violation.
- **Reliable messages:** each job or webhook is written to an outbox table in the same transaction as the data change, then published.
- **Repeat-safe jobs:** the worker may receive a job twice. The key `inspection_id + photo set hash + model_version` makes the second run harmless.
- **Uploads skip the API:** the phone sends photos to storage with short-lived signed URLs. The API then checks size, type and hash before accepting them, and storage [refuses overwrites](adr/0008-photo-uploads.md).
- **Loose AI contract:** worker messages follow a versioned JSON Schema in `contracts/`, so a model can change without touching the platform.

## Tech stack

Spring Boot and Angular carry the product because you already know them well. Pin exact versions in phase 0 and let Renovate propose updates.

| Layer | Choice | Note |
| --- | --- | --- |
| Backend | Java 25, Spring Boot 4.2, Spring Modulith 2.2, Gradle | [Version choices](adr/0002-platform-versions.md) |
| Database | PostgreSQL 18, Flyway | Row-level security for tenants. Not 19 until Keycloak and Flyway support it |
| Queue | RabbitMQ, quorum queues | Enough for this load, simpler than Kafka |
| Web | [Angular 22](https://endoflife.date/angular), TypeScript 6.0, one workspace, two apps | Security support until June 2028 |
| Capture app | Angular PWA using the browser camera and IndexedDB | Unsent photos survive a page reload |
| AI worker | Python 3.14, PyTorch for training, ONNX Runtime for serving, `uv` | Runs on CPU, NVIDIA or Apple hardware |
| Login | Keycloak, OpenID Connect | Single sign-on for big clients later |
| Object storage | Any S3-compatible service; SeaweedFS for local work | Avoid MinIO: its community repository was [archived in April 2026](https://itsfoss.com/news/minio-moves-away-from-open-source/) |
| PDF | Gotenberg, HTML to PDF | One template for screen and print |
| Monitoring | OpenTelemetry, Prometheus, Grafana, Loki, Tempo | One trace from upload to report |
| Deployment | Docker images, Compose for local work | [Production hosting is open](adr/0003-infrastructure.md). Kubernetes only when a client needs it |
| CI | GitHub Actions, Trivy, CodeQL, Syft, Cosign | Scan, list components, sign images |

## AI pipeline

Training data decides whether this product works, more than code does. On the main public benchmark, the best model in the [CarDD paper](https://arxiv.org/pdf/2211.00945) scored 34.3 mask AP on scratches and 40.5 on dents, out of 100. Design for mistakes from the start.

### Stages

1. **Quality gate, on the phone.** Reject blurred, dark or badly framed photos while the user is still beside the car.
2. **Vehicle check.** Confirm one main vehicle, the expected side, and a plate that matches the booking.
3. **Privacy copy.** Blur faces and other plates in a second copy. Screens and reports use the copy; the original stays locked.
4. **Panels.** Segment doors, bumpers, bonnet, wings, glass and lamps.
5. **Damage.** Segment damage on the full photo and on overlapping crops, so small scratches are not lost when the image is resized.
6. **Merge.** Combine sightings of one damage across photos into one finding, placed by its position on the panel.
7. **Compare.** Re-run the pickup photos with the return’s model version, and store the result [with the comparison](adr/0009-sealed-data.md). Align each panel, then check the same spot in the pickup photo.
8. **Label.** Mark each finding `NEW`, `PRE_EXISTING`, `WORSENED` or `UNCERTAIN`, with a calibrated confidence. A spot that is hidden, reflective or blurred at pickup is always `UNCERTAIN`.

Alignment is hard on shiny, plain panels because there is little texture to match. When too few points match, fall back to position within the panel outline and lower the confidence.

### Models and licences

| Job | Use | Licence | Avoid |
| --- | --- | --- | --- |
| Panels and damage | RF-DETR-Seg, fine-tuned | [Apache 2.0, all segmentation sizes](https://roboflow.com/model-licenses/rf-detr) | Ultralytics YOLO without a paid licence: [AGPL-3.0](https://roboflow.com/blog/apache-2-rf-detr-vs-agpl) |
| Photo alignment | LightGlue with ALIKED | [Apache 2.0 and BSD-3-Clause](https://github.com/cvg/LightGlue) | Original SuperPoint weights: restrictive licence |
| Same-spot check | Small two-image classifier, trained on our pairs | Our own | A general chat model as the judge |

Some RF-DETR detection sizes use a different licence. Install `rfdetr`, never `rfdetr[plus]`.

### Training data

- **CarDD is off limits for the product.** Commercial use, including testing a commercial system, [needs the owner’s authorisation](https://cardd-ustc.github.io/docs/CarDD_license.pdf). Ask for it, but do not plan on it.
- **Open sets help only at the start.** Some on Roboflow Universe are [marked CC BY 4.0](https://universe.roboflow.com/car-segmentation-iq9jj/car-damage-haa6l). Check where the images came from, because an uploader may not own them.
- **Our own pairs matter most.** Collect pickup and return photos of the same cars, with written permission. Include rain, dirt, night, reflections and dark paint.
- **First target:** 3,000 labelled photos and 300 pickup-return pairs. This is a planning estimate; let the learning curve set the next target.
- **Labelling:** use CVAT with a written guide. Two people label every test photo, and a third settles differences.
- **Splits:** divide by vehicle, never by photo, or the test score will be falsely high. Keep the test set locked.
- **Traceability:** version data with DVC and runs with MLflow. Each model has a card listing data, licence, scores and known weaknesses.

### Release gate for a model

A new model first runs in shadow mode beside the live one. It goes live only if it meets the quality targets below and is no worse in any light, colour or panel group. Every finding stores its model version, and rollback is a configuration change.

## Claim decision rules

The AI reports findings. A versioned rules engine decides what happens next, so every outcome can be explained and replayed. When several rows match, the [rule order](adr/0010-claim-rules.md) decides.

| Situation | Action | Person needed |
| --- | --- | --- |
| All 8 positions usable at both ends, no new or uncertain finding | Close with no charge, send report | No |
| Any `NEW` or `WORSENED` finding | Open claim, send to review queue | Yes |
| Any `UNCERTAIN` finding or unusable position | Send to review queue | Yes |
| No sealed pickup inspection | Inspect only, never claim new damage | Yes |
| All new findings within the client’s wear allowance | Record them, no charge | No |
| Renter disputes | Different reviewer decides, with a written reason | Yes |

Rules that no client setting can turn off:

- A charge always has a named human approver.
- The renter sees the same photos, markings and price lines as the reviewer.
- The renter can dispute, and the reviewer must record a reason.
- The system never tells a reviewer that a finding is certain. It shows confidence and both photos.
- Cost comes from the client’s price list, never from the AI.

Track how often reviewers overturn the AI. Very fast approvals with almost no changes suggest that people are clicking through.

## Data model

The core uses neutral words (inspection, baseline, subject), so rental, leasing and insurance share one model.

| Table | Holds |
| --- | --- |
| `tenant`, `site`, `app_user`, `api_client` | Companies, branches, staff, machine access |
| `vehicle` | Plate, VIN, make, model, colour, body type |
| `engagement` | A rental, lease or policy, with the client’s own reference |
| `inspection` | Purpose, state, vehicle, odometer, fuel, version, sealed time |
| `media_asset` | Position, storage key, SHA-256, capture time, quality scores |
| `finding` | Panel, type, size band, confidence, status, model version |
| `finding_view` | Outline of a finding in one photo |
| `comparison`, `comparison_item` | Baseline, subject, and the label for each finding |
| `claim`, `claim_line`, `claim_event` | State, price lines, full history |
| `rate_card`, `policy_version` | Prices and decision rules, dated and never edited |
| `signature` | Who confirmed, when, how, and the hash they confirmed |
| `report` | Version, file hash, public verification code |
| `outbox_event`, `webhook_delivery`, `audit_event` | Messages, delivery attempts, audit log |

- **Tenant isolation:** every tenant table has `tenant_id` and a PostgreSQL row-security policy with `FORCE ROW LEVEL SECURITY`. The application’s database role cannot bypass it. The tenant is set per transaction from the access or link token, never from the request body. [Background jobs and `/verify`](adr/0006-tenant-isolation.md) use their own limited roles.
- **Identifiers:** UUIDv7. Public links use separate random codes.
- **Money:** `BigDecimal` in Java, `numeric(19,4)` plus an ISO currency code in the database.
- **Time:** UTC in storage. Phone time is recorded but not trusted; server time decides.

## API and integration

The OpenAPI file is written first, and server stubs and the Angular client are generated from it.

| Call | Purpose |
| --- | --- |
| `POST /v1/engagements` | Register a rental, lease or policy |
| `POST /v1/inspections` | Start an inspection |
| `POST /v1/inspections/{id}/capture-links` | Create a short-lived link or QR code for the phone |
| `POST /v1/inspections/{id}/media` | Get signed upload URLs |
| `POST /v1/inspections/{id}/submit` | Finish capture and start the AI |
| `GET /v1/inspections/{id}` | State and findings |
| `POST /v1/inspections/{id}/seal` | Lock after confirmation |
| `POST /v1/comparisons` | Compare a baseline with a subject |
| `POST /v1/claims/{id}/decisions` | Reviewer approves, edits or rejects |
| `POST /v1/claims/{id}/disputes` | Renter disputes |
| `GET /v1/reports/{id}` | PDF or JSON |
| `GET /verify/{code}` | Public check that a report is genuine |

- **Errors:** RFC 9457 problem format with stable error codes.
- **Safe retries:** every `POST` accepts an `Idempotency-Key`, kept for 24 hours.
- **Lists:** cursor paging, 100 items at most.
- **Machine access:** OAuth client credentials, with scopes such as `inspection:write`. Claim decisions need a signed-in person, so no machine scope exists for them.
- **Webhooks:** `inspection.completed`, `inspection.sealed`, `comparison.completed`, `claim.updated`, `report.ready`. Each is signed with HMAC-SHA256 and a timestamp, and retried with increasing delays for 24 hours. Clients can replay them from the console.
- **Webhook safety:** block private and internal addresses, so a client’s URL cannot reach our own network.
- **Change policy:** only additions within `v1`. A removal gets a new version and at least 6 months’ notice.

## Reports

There are two reports. The condition report covers one inspection. The comparison report covers pickup against return.

The comparison report contains, in this order:

1. Result in one line, for example “1 new damage, 3 already present”
2. Vehicle, booking reference, place, times, odometer and fuel
3. Car outline with numbered marks
4. One block per finding: pickup photo, return photo, panel, type, size band, confidence and label
5. Positions that could not be checked, and why
6. Reviewer’s name, decision and reason, then price lines
7. Signatures, how to dispute, and the deadline
8. Model version, rules version, limits of the inspection, verification QR code

The condition report uses the same layout with one set of photos and no price lines.

Evidence must stand up when someone challenges it:

- The server hashes each original photo with SHA-256 on arrival and never overwrites it.
- Sealing creates a manifest of all hashes, findings and signatures, then signs it with a key held in a key store.
- The QR code opens a page that confirms the report is unchanged. It shows no personal data.
- Location and phone data are stored only if the client turns them on and the user is told.
- Photos picked from the gallery are refused by default. If a client allows them, the report labels them.

This proves that a file has not changed since upload. It cannot prove that the scene was honest. Ask a lawyer how courts in each target country treat it.

## Security and privacy

The core duties in Sri Lanka’s data protection law start on [1 January 2027](https://www.ft.lk/front-page/Data-protection-compliance-regime-takes-effect-on-1-Jan-2027/44-795776), so privacy work belongs in release 1. Have a lawyer confirm the points below.

| Topic | Position | What we build |
| --- | --- | --- |
| Processing duties | [In force from 1 January 2027](https://www.themorning.lk/articles/PhpuUcbXhyWGjLWrhoGD) | Record of processing, privacy notice, contract terms with each client |
| Personal rights and penalties | No start date as of 16 November 2026 | Export, correction and deletion tools anyway |
| Automated decisions | The [2025 amendment](https://dpa.gov.lk/acts/22-2025_E_251104_201549.pdf) covers appeals when a review of a solely automated decision is refused | Human approval of charges, dispute flow |
| Data breach | Must be reported to the Authority; details left to rules | Incident runbook and contact list |
| Storage abroad | Allowed with safeguards or a listed exception | Region chosen per client |
| Risk assessment | Required before some high-risk processing | Written assessment before the first pilot |

The client company is normally the controller, and we are the processor. Using client photos to train our models is a separate purpose. It needs its own contract clause and is off by default.

**Security baseline: OWASP ASVS 5.0, level 2**

- **Access:** roles for tenant admin, inspector, reviewer, auditor and API client. Check object ownership on every request. Staff logins need a second factor.
- **Capture links:** single inspection, 30-minute life, revocable. Renters answer claims through [similar links](adr/0007-login-and-links.md).
- **Uploads:** check real file type, 20 MB limit, decode and re-encode in a sandbox, strip metadata from shared copies.
- **Encryption:** TLS 1.3 in transit, encrypted disks and buckets, secrets in a vault and never in Git.
- **Retention:** default 12 months for closed cases, set per client, with legal hold. A job deletes and logs.
- **Audit log:** append-only and hash-chained. It covers views of originals as well as changes.
- **Supply chain:** pinned dependencies, scanned and signed images, model files loaded only in ONNX or safetensors format and checked by hash.
- **Before the first paying client:** outside penetration test, with no open high-severity finding.

## Quality targets and testing

These are proposed starting targets. Confirm them after the first real measurements.

| Measure | Target for release 1 |
| --- | --- |
| Wrong “new damage” flags before review | At most 5% of undamaged returns |
| Wrong charges after review | At most 0.1% of inspections |
| New damage missed, medium and large | At most 5% |
| New damage missed, small | Measured and published to clients, no promise |
| Capture time | 3 minutes or less for a first-time user |
| Capture finished without help | At least 90% of sessions |
| AI result for 8 photos | 95% within 2 minutes on one GPU |
| API response, excluding uploads | 95% within 300 ms |
| Availability | 99.5% a month |
| Data loss and recovery after failure | At most 15 minutes lost, back within 4 hours |

| Test type | Tool | Must cover |
| --- | --- | --- |
| Unit | JUnit, Vitest, pytest | Rules, state machines, price maths |
| Integration | Testcontainers | Real PostgreSQL, RabbitMQ and storage |
| Tenant isolation | Automated suite over every endpoint | Tenant A can never read or change tenant B’s data |
| Contract | OpenAPI and JSON Schema checks | API, webhooks, AI messages |
| End to end | Playwright with recorded photos | Pickup to settled claim, and a dispute |
| AI regression | Locked test set, run before each model release | Scores by type, size, light, colour and panel |
| Load | k6 | 50 inspections submitted at once, none lost |
| Failure | Kill the worker, queue or storage during a job | Job resumes, no duplicate findings |
| Accessibility | axe and a manual check | WCAG 2.2 AA |
| Real phones | Low-cost Android and iPhone | Sunlight, night, weak signal |

## Repository and standards

One repository keeps the API contract, backend, web apps and AI worker in step.

```text
vehicle-damage-inspector/
  CLAUDE.md
  README.md
  contracts/            OpenAPI, webhook and AI message schemas
  backend/              Spring Boot, one package per module
  web/
    apps/capture/       phone PWA
    apps/console/       operations console
    libs/               generated API client, shared UI
  ai/
    worker/             serving code
    training/           training and evaluation
    model-cards/
  infra/                Compose files, dashboards, alerts
  docs/
    PLAN.md             this plan
    adr/                one page per architecture decision
    threat-model.md
    runbooks/
  .github/workflows/
```

- **Branches:** short-lived, merged to a protected `main` by pull request with green checks.
- **Commits:** Conventional Commits, semantic versions, generated changelog.
- **Pull requests:** one concern, about 400 changed lines at most, tests included.
- **Database changes:** Flyway only, never edit an applied migration. Add first, remove in a later release.
- **Style:** Spotless, ESLint with Prettier, Ruff and mypy, all enforced in CI.
- **Never commit:** photos of real vehicles, datasets, model weights, secrets.
- **Done means:** tests pass, contract updated, logs and metrics added, tenant test added, docs updated, and it works on a real phone if the change is visible.

## Build phases

Each phase ends with something that runs. Start the next one only when the exit test passes. Data collection begins in phase 0 because it takes the longest.

### Phase 0: Foundation

- [x] Repository, CI, code style, protected `main`
- [x] Compose stack with PostgreSQL, RabbitMQ, SeaweedFS, Keycloak and monitoring
- [x] Decision records for the choices in this plan
- [x] [Threat model](threat-model.md) and [first privacy assessment](privacy-assessment.md)
- [x] Photo permission form, capture guide and labelling guide ([drafts](data/README.md), forms await legal approval)

**Exit test:** a new machine runs the full stack with one command, and CI is green.

### Phase 1: Tenants and access

- [ ] Tenants, sites, users, roles, API clients, second factor for staff
- [ ] Row-level security and the tenant isolation test suite
- [ ] Audit log, error format, idempotency, outbox

**Exit test:** the isolation suite passes on every endpoint, and a deliberately broken policy makes it fail.

### Phase 2: Capture

- [ ] Vehicles, engagements, inspections and the state machine
- [ ] Capture link, 8-position guide, quality checks, retrying uploads
- [ ] Hashing, sealing and signatures, with the sealing key in a key store
- [ ] Staff mark damage by hand

**Exit test:** a first-time user completes an inspection on a low-cost Android phone with a network drop in the middle.

### Phase 3: Reports and manual comparison

- [ ] Side-by-side comparison screen and reviewer queue
- [ ] Claim flow, disputes, price list and rules engine
- [ ] Minimal AI worker and message contract, blurring faces and other plates with a ready-made model
- [ ] PDF, JSON and verification page, using the blurred copies
- [ ] Webhooks and renter notifications (choose the channel first)
- [ ] Retention, legal hold, export and deletion
- [ ] Backups with a tested restore, basic alerts, incident runbook

**Exit test:** pickup to settled claim works with no damage AI. This version can be piloted once the [pilot gate](adr/0012-pilot-gate.md) is met, and it collects training pairs.

### Phase 4: Damage detection

- [ ] Model registry, and damage jobs in the AI worker
- [ ] Panel and damage models, tiled inference, merging across photos
- [ ] Findings shown as suggestions that staff correct
- [ ] Evaluation report by type, size, light, colour and panel

**Exit test:** the locked test set has been scored, and at least 200 real inspections have run in shadow mode.

### Phase 5: Automatic comparison

- [ ] Panel alignment and the same-spot check
- [ ] Confidence calibration and the four labels
- [ ] Automatic closing of clean returns, off by default per client

**Exit test:** quality targets are met on pairs from vehicles never used in training.

### Phase 6: Production readiness

- [ ] Production hosting, load and failure tests, full recovery drill
- [ ] Full alerts and runbooks, status page
- [ ] Penetration test and fixes
- [ ] Client onboarding guide and API docs

**Exit test:** one pilot company runs for 30 days within the availability and wrong-charge targets.

### Phase 7: Leasing and insurance

- [ ] Fair-wear rules, lease-end flow, policy-start and claim flows
- [ ] Video walk-around, embeddable capture, single sign-on

**Exit test:** one leasing or insurance company completes a pilot.

## Starting in Claude Code

Work one task at a time and review each pull request yourself. That review is what separates this from a vibe-coded project.

1. Create an empty repository named `vehicle-damage-inspector` under `ashen829` and clone it.
2. Save this plan in it as `docs/PLAN.md`.
3. Save the block below as `CLAUDE.md` in the root.
4. Open Claude Code in the folder, switch to plan mode and send prompt 1.

```text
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
Fill in during phase 0: start stack, run all checks, run one test.

## Git
- Branch per task, Conventional Commits, pull request to main.
- Keep each pull request to one concern.
```

**Prompt 1: foundation**

```text
Read CLAUDE.md and docs/PLAN.md in full. Do not write code yet.
1. List anything contradictory, missing or risky in the plan.
2. Check the latest stable version of each tool in the tech stack and that they work together.
3. Break phase 0 into pull requests of about 400 lines or less, each with its exit check.
Wait for my approval before starting the first one.
```

**Prompt 2: each task**

```text
Take the next unchecked task in the current phase of docs/PLAN.md.
Show me the design, the files, the tests and what could go wrong.
After I approve, write the tests, then the code, then run all checks.
Open a pull request that explains what changed and how to try it.
```

**Prompt 3: end of each phase, in a new session**

```text
Review the current phase as a strict outside reviewer who did not write this code.
Run the exit test in docs/PLAN.md yourself and show the output.
Look for tenant leaks, missing tests, broken module boundaries, licence problems and unsafe defaults.
List findings by severity with file and line. Do not fix anything yet.
```

## Risks and open questions

| Risk | Effect | Response |
| --- | --- | --- |
| Too little paired data | Comparison stays weak | Phase 3 works without damage AI and collects pairs |
| Dirt, rain or reflections look like damage | False claims | Ask for a retake, label `UNCERTAIN`, test these cases separately |
| Pickup photos are poor | Old damage looks new | Ask for retakes before sealing; any position still unusable can never support a new-damage claim |
| Someone cheats with old photos or another car | False evidence | In-app camera only, plate check, server time |
| Browser camera is weak on some phones | Failed captures | Test real phones in phase 2; build a native app if completion stays under 90% |
| Reviewers approve without looking | The human check becomes a formality | Track speed and overturn rate, sample cases again |
| One developer | Slow delivery, single point of failure | Strict phases, runbooks, low upkeep as a factor in the hosting choice |

Questions for you, in order of urgency:

- [ ] Can you get written permission to use ROFI rental photos, and who would own a model trained on them?
- [ ] Does your current or past employment contract limit building a product for rental companies?
- [ ] What GPU will run production? The Mac mini can handle development, but it is not a production server.
- [ ] Which company will be the pilot client?
- [x] Should the repository stay private? No, it is [public](adr/0005-public-repository.md) since 23 December 2026.
- [ ] Which report languages are needed first? This plan assumes English.

## Sources

Sources are linked beside each claim. These four decide the most, so re-check them before release:

- [CarDD dataset licence](https://cardd-ustc.github.io/docs/CarDD_license.pdf)
- [RF-DETR model licences](https://roboflow.com/model-licenses/rf-detr)
- [LightGlue licence notes](https://github.com/cvg/LightGlue)
- [Personal Data Protection (Amendment) Act, No. 22 of 2025](https://dpa.gov.lk/acts/22-2025_E_251104_201549.pdf)

Quality targets, dataset sizes, time limits and retention periods without a link are proposals made for this plan.
