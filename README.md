# Vehicle Damage Inspector

Multi-tenant service that photographs a vehicle at pickup and return, finds
scratches and dents, shows what is new, and produces a signed report.

Status: phase 0, foundation. Nothing runs yet.

- [Build plan](docs/PLAN.md)
- [Working rules](CLAUDE.md)
- [Decision records](docs/adr/README.md)
- [Data collection](docs/data/README.md)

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
