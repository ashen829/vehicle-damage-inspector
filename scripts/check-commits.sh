#!/usr/bin/env bash
# Checks commit subjects in a Git range, and an optional pull request title,
# against Conventional Commits. Usage: check-commits.sh RANGE [TITLE]
set -euo pipefail

range=${1:?usage: check-commits.sh RANGE [TITLE]}
pattern='^(feat|fix|docs|test|refactor|perf|build|ci|chore|style|revert)(\([a-z0-9-]+\))?!?: [^ ].*$'
failed=0

check() {
  if [[ ! "$1" =~ $pattern ]]; then
    printf 'Not a Conventional Commit: %s\n' "$1"
    failed=1
  fi
}

subjects=$(git log --no-merges --format=%s "$range")
while IFS= read -r subject; do
  [[ -z "$subject" ]] || check "$subject"
done <<<"$subjects"
if (($# > 1)); then check "$2"; fi
exit "$failed"
