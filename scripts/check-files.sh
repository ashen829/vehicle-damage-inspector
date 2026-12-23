#!/usr/bin/env bash
# Fails if any commit reachable from HEAD holds a photo, model weight, dataset,
# key file or oversized file. Checks history because deleted files stay in Git.
set -euo pipefail

max_bytes=1048576
blocked='\.(jpe?g|heic|heif|webp|tiff?|dng|cr2|nef|arw|mp4|mov|pt|pth|ckpt|onnx|safetensors|h5|tflite|pkl|npy|npz|parquet|zip|tar|t?gz|7z|pem|key|p12|pfx|jks|keystore)$'
env_file='(^|/)\.env(\.[^/]*)?$'

# History lists each distinct content once, so a renamed file could hide behind
# its first name. The current tree is therefore checked as well.
list_files() {
  git rev-list --objects HEAD |
    git cat-file --batch-check='%(objecttype) %(objectsize) %(rest)' |
    sed -n 's/^blob //p'
  git -c core.quotePath=false ls-tree -r --format='%(objectsize) %(path)' HEAD
}

files=$(list_files | sort -u)
failed=0
shopt -s nocasematch
while read -r size path; do
  [[ -n "$path" ]] || continue
  if [[ "$path" =~ $blocked ]]; then
    echo "Blocked file type: $path"
    failed=1
  elif [[ "$path" =~ $env_file && "$path" != *.env.example ]]; then
    echo "Blocked environment file: $path"
    failed=1
  elif ((size > max_bytes)); then
    echo "File over 1 MiB: $path ($size bytes)"
    failed=1
  fi
done <<<"$files"
exit "$failed"
