# Vehicle Damage Inspector

Multi-tenant service that photographs a vehicle at pickup and return, finds
scratches and dents, shows what is new, and produces a signed report.

Status: phase 0, foundation. The backend starts but has no features yet.

- [Build plan](docs/PLAN.md)
- [Working rules](CLAUDE.md)
- [Decision records](docs/adr/README.md)
- [Data collection](docs/data/README.md)

## Backend

Needs Java 25 installed. Gradle finds it even if your default Java is older.

```bash
cd backend
./gradlew build     # style, compile, test and package
./gradlew bootRun   # http://127.0.0.1:8180/actuator/health
```

Set `SERVER_PORT` to use another port.

## Checks

CI runs these on every pull request. They need only Bash and Git, except the
secret scan, which needs [gitleaks](https://github.com/gitleaks/gitleaks).

```bash
scripts/test-checks.sh                       # test the checks themselves
scripts/check-files.sh                       # photos, weights, key files, large files
scripts/check-commits.sh origin/main..HEAD   # Conventional Commits
gitleaks git --redact .                      # secrets
```

The file check reads the whole history, so deleting a blocked file in a later
commit is not enough. Remove it from the branch history before pushing.
