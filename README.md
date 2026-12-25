# Vehicle Damage Inspector

Multi-tenant service that photographs a vehicle at pickup and return, finds
scratches and dents, shows what is new, and produces a signed report.

Status: phase 1, tenants and access. The backend checks logins and keeps tenants
apart, but it and both web apps have no features yet. The AI worker can only load a model file.

- [Build plan](docs/PLAN.md)
- [Working rules](CLAUDE.md)
- [Decision records](docs/adr/README.md)
- [Data collection](docs/data/README.md)
- [Threat model](docs/threat-model.md)
- [Privacy assessment](docs/privacy-assessment.md), draft

## Run everything

Needs Docker with about 6 GB of memory, and Python 3.11 or newer for the checks. The
first start downloads about 2 GB and creates random passwords in `infra/.env`, which Git
ignores.

```bash
scripts/dev.sh up         # build and start everything
scripts/dev.sh test       # check that it behaves as the product needs
scripts/dev.sh services   # everything except our own apps, to run those from the source
scripts/dev.sh down       # stop, keep the data
scripts/dev.sh reset      # stop and delete the data
```

| Service | Address | Change it in `infra/.env` |
| --- | --- | --- |
| Capture app | http://127.0.0.1:4310 | `CAPTURE_PORT` |
| Console | http://127.0.0.1:4320 | `CONSOLE_PORT` |
| API | http://127.0.0.1:8180/actuator/health | `API_PORT` |
| PostgreSQL | 127.0.0.1:5440 | `POSTGRES_PORT` |
| RabbitMQ | 127.0.0.1:5682 | `RABBITMQ_PORT` |
| RabbitMQ page | http://127.0.0.1:15682 | `RABBITMQ_UI_PORT` |
| Storage (S3) | http://127.0.0.1:8343 | `STORAGE_PORT` |
| Keycloak | http://127.0.0.1:8190 | `KEYCLOAK_PORT` |
| Grafana | http://127.0.0.1:3010 | `GRAFANA_PORT` |
| Telemetry (OTLP) | http://127.0.0.1:4328 | `OTLP_PORT` |

A stack from before 24 December 2026 lacks the two database logins. Add them once, without
losing data, then run `up` again:

```bash
scripts/dev.sh exec postgres sh /docker-entrypoint-initdb.d/20-inspector.sh
```

Grafana's login is `admin` with `GRAFANA_PASSWORD` from `infra/.env`. Logs, metrics and
traces are kept for about 7 days.

Example logins are `admin-a` and `reviewer-a` for one tenant, and `reviewer-b` for
another. They share the password `DEV_USER_PASSWORD` in `infra/.env`. The realm file is
read only when Keycloak's database is new, so run `reset` after changing it.

## Backend

Needs Java 25 installed. Gradle finds it even if your default Java is older. The tests
start their own PostgreSQL, so Docker must be running.

```bash
cd backend
./gradlew build     # style, compile, test and package
./gradlew bootRun   # http://127.0.0.1:8180/actuator/health
```

`bootRun` needs `scripts/dev.sh services` first. It updates the local tables, and uses
`API_PORT` from `infra/.env` or `SERVER_PORT` for its port.

Every address except the health check needs a login token. [Decision record
15](docs/adr/0015-token-check-and-errors.md) explains the check and the error format.

Tables change only through new files in `src/main/resources/db/migration`. Never edit one
that was merged. See [decision record 14](docs/adr/0014-database-logins.md).

## Web

Needs Node 26, for example through `nvm`, and Chrome for the browser tests.

```bash
cd web
nvm install             # reads .nvmrc
npm ci
npm run check           # format, lint, test, build and browser tests
npm run start:capture   # http://127.0.0.1:4310
npm run start:console   # http://127.0.0.1:4320
```

Capture works offline only in a production build. The apps may import shared code
from `libs/` through `@vehicle-inspector/ui`, but never from each other.

## AI worker

Needs [uv](https://docs.astral.sh/uv/) 0.14, which installs Python 3.14 itself.

```bash
ai/worker/check.sh   # format, lint, types and tests
```

Models load only from `.onnx` files whose SHA-256 matches the approved one.

## Checks

CI runs these on every pull request. They need only Bash and Git, except the
secret scan, which needs [gitleaks](https://github.com/gitleaks/gitleaks).

```bash
scripts/test-checks.sh                       # test the checks themselves
scripts/check-files.sh                       # photos, weights, key files, large files
scripts/check-commits.sh origin/main..HEAD   # Conventional Commits
gitleaks git --redact .                      # secrets
```

The `Security` workflow scans packages, images, licences and code on every pull request
and every Monday. A high or critical hole fails the build if a fix exists. If a finding
cannot be fixed yet, accept it in `.trivyignore.yaml` with a reason and an end date.

The file check reads the whole history, so deleting a blocked file in a later
commit is not enough. Remove it from the branch history before pushing.
