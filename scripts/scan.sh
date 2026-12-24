#!/usr/bin/env bash
# Security scans. Needs trivy.
#   scripts/scan.sh dependencies DIR...   known holes in lockfiles
#   scripts/scan.sh licences DIR...       AGPL, non-commercial and similar licences
#   scripts/scan.sh images IMAGE...       known holes in container images
#   scripts/scan.sh self-test             prove that the scans catch planted problems
# Only high and critical holes that already have a fix fail the build.
set -euo pipefail

scan() { trivy "$1" --quiet --exit-code 1 --ignorefile .trivyignore.yaml "${@:2}"; }

dependencies() {
  local dir
  for dir in "$@"; do
    scan fs --scanners vuln --severity HIGH,CRITICAL --ignore-unfixed --include-dev-deps "$dir"
  done
}

# Trivy rates the licences we forbid as critical. Packages must be installed first.
licences() {
  local dir
  for dir in "$@"; do scan fs --scanners license --severity CRITICAL "$dir"; done
}

images() {
  local image
  for image in "$@"; do
    scan image --scanners vuln --severity HIGH,CRITICAL --ignore-unfixed "$image"
  done
}

# Writes an npm project with one package: NAME VERSION LICENCE
plant() {
  local dir
  dir=$(mktemp -d "$work/XXXXXX")
  mkdir -p "$dir/node_modules/$1"
  echo "{\"name\":\"$1\",\"version\":\"$2\",\"license\":\"$3\"}" >"$dir/node_modules/$1/package.json"
  echo "{\"name\":\"planted\",\"version\":\"1.0.0\",\"dependencies\":{\"$1\":\"$2\"}}" >"$dir/package.json"
  echo "{\"name\":\"planted\",\"version\":\"1.0.0\",\"lockfileVersion\":3,\"packages\":{
    \"\":{\"name\":\"planted\",\"version\":\"1.0.0\",\"dependencies\":{\"$1\":\"$2\"}},
    \"node_modules/$1\":{\"version\":\"$2\",\"license\":\"$3\"}}}" >"$dir/package-lock.json"
  echo "$dir"
}

# expect pass|fail NAME TEXT COMMAND... : a failure must mention TEXT.
expect() {
  local got=pass output
  output=$("${@:4}" 2>&1) || got=fail
  if [[ "$got" == "$1" && "$output" == *"$3"* ]]; then
    echo "ok    $2"
  else
    printf 'WRONG %s: wanted %s, got %s\n%s\n' "$2" "$1" "$got" "$output"
    exit 1
  fi
}

self_test() {
  work=$(mktemp -d)
  trap 'rm -rf "$work"' EXIT
  expect pass 'harmless package' '' dependencies "$(plant is-number 7.0.0 MIT)"
  expect fail 'package with a known hole' 'CVE-' dependencies "$(plant lodash 4.17.15 MIT)"
  expect pass 'permissive licence' '' licences "$(plant planted-mit 1.0.0 MIT)"
  expect fail 'AGPL licence' 'AGPL-3.0' licences "$(plant planted-agpl 1.0.0 AGPL-3.0-only)"
  expect fail 'non-commercial licence' 'CC-BY-NC' licences "$(plant planted-nc 1.0.0 CC-BY-NC-4.0)"
}

command=${1:?usage: scan.sh dependencies|licences|images|self-test}
shift
case "$command" in
  dependencies | licences | images) "$command" "$@" ;;
  self-test) self_test ;;
  *) echo "Unknown command: $command" >&2 && exit 2 ;;
esac
