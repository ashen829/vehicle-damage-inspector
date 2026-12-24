#!/usr/bin/env bash
# Pushes, signs and verifies images in CI. Usage: IDENTITY=... sign.sh IMAGE...
# Needs cosign, a registry at localhost:5000 and component lists in sbom/.
set -euo pipefail

issuer=https://token.actions.githubusercontent.com
verify=(--certificate-identity "$IDENTITY" --certificate-oidc-issuer "$issuer")

digest_of() {
  docker push --quiet "localhost:5000/$1" >/dev/null
  docker image inspect "localhost:5000/$1" --format '{{index .RepoDigests 0}}'
}

for name in "$@"; do
  # Always by digest: a tag could point to another image by the time it is signed.
  image=$(digest_of "$name")
  cosign sign --yes "$image"
  cosign attest --yes --type spdxjson --predicate "sbom/$name.spdx.json" "$image"
  cosign verify "${verify[@]}" "$image" >/dev/null
  cosign verify-attestation "${verify[@]}" --type spdxjson "$image" >/dev/null
  echo "ok    $name is signed, with its component list"
done

if cosign verify --certificate-identity https://example.invalid/other \
  --certificate-oidc-issuer "$issuer" "$image" >/dev/null 2>&1; then
  echo 'WRONG a signature from someone else was accepted'
  exit 1
fi
echo 'ok    a signature from someone else is refused'

printf 'FROM %s\nLABEL changed=yes\n' "$image" | docker build --quiet --tag localhost:5000/changed - >/dev/null
if cosign verify "${verify[@]}" "$(digest_of changed)" >/dev/null 2>&1; then
  echo 'WRONG a changed image was accepted'
  exit 1
fi
echo 'ok    a changed image is refused'
