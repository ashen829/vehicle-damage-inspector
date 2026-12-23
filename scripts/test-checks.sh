#!/usr/bin/env bash
# Plants bad files, commits and a fake secret in throwaway repositories and
# proves that each check rejects them. CI sets REQUIRE_GITLEAKS=1.
set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
failures=0
count=0

new_repo() {
  count=$((count + 1))
  cd "$work"
  git init -q -b main "repo$count"
  cd "repo$count"
  git config user.name test
  git config user.email test@example.invalid
  git config commit.gpgsign false
  git config core.hooksPath /dev/null
  echo ok >README.md
  commit 'docs: start'
}

commit() {
  git add -Af
  git commit -q --allow-empty -m "$1"
}

# expect pass|fail NAME TEXT COMMAND... : TEXT must appear in a failure's
# output, so a check that merely crashes does not count as a rejection.
expect() {
  local want=$1 name=$2 text=$3 got=pass output
  shift 3
  output=$("$@" 2>&1) || got=fail
  if [[ "$got" == "$want" && "$output" == *"$text"* ]]; then
    echo "ok    $name"
  else
    echo "WRONG $name: wanted $want, got $got"
    echo "$output"
    failures=$((failures + 1))
  fi
}

new_repo
expect pass 'clean repository' '' "$here/check-files.sh"
echo 'KEY=' >.env.example
commit 'docs: add example'
expect pass 'example environment file' '' "$here/check-files.sh"

for file in car.jpg 'my CAR.JPG' model.onnx server.pem .env .env.local; do
  new_repo
  echo x >"$file"
  commit 'feat: add file'
  expect fail "blocked: $file" 'Blocked' "$here/check-files.sh"
done

new_repo
echo x >car.jpg
commit 'feat: add photo'
git rm -q car.jpg
commit 'fix: remove photo'
expect fail 'photo deleted later' 'car.jpg' "$here/check-files.sh"

new_repo
echo x >notes.txt
commit 'feat: add notes'
git mv notes.txt car.jpg
commit 'feat: rename'
expect fail 'photo renamed from text' 'car.jpg' "$here/check-files.sh"

new_repo
head -c 1048577 /dev/zero >big.bin
commit 'feat: add big file'
expect fail 'file over 1 MiB' 'over 1 MiB' "$here/check-files.sh"

new_repo
commit 'feat(claim)!: add dispute flow'
expect pass 'good commits and title' '' "$here/check-commits.sh" HEAD~1..HEAD 'ci: add checks'
expect fail 'bad title' 'Not a Conv' "$here/check-commits.sh" HEAD~1..HEAD 'Add checks'
commit 'added some stuff'
expect fail 'bad commit' 'Not a Conv' "$here/check-commits.sh" HEAD~1..HEAD
expect fail 'unknown range' 'unknown revision' "$here/check-commits.sh" nowhere..HEAD

if command -v gitleaks >/dev/null; then
  new_repo
  expect pass 'no secrets' '' gitleaks git --redact --no-banner .
  # Fake token, split so that this script does not trip the scan itself.
  printf 'planted %s%s\n' 'ghp_' 'k3Vq9ZtR7mXw2LpB8sNc''Y5dHf1GjT4aUe6Qo' >notes.txt
  commit 'docs: add notes'
  expect fail 'planted secret' 'leaks found' gitleaks git --redact --no-banner .
elif [[ "${REQUIRE_GITLEAKS:-0}" == 1 ]]; then
  echo 'WRONG gitleaks is required but not installed'
  failures=$((failures + 1))
else
  echo 'SKIP  secret scan: gitleaks is not installed (CI always runs it)'
fi

((failures == 0)) || { echo "$failures failed"; exit 1; }
echo 'All checks behave as expected'
