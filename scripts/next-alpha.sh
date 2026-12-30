#!/usr/bin/env bash
# Prints the tag of the next alpha of a version, such as v0.1.0-alpha.2 after v0.1.0-alpha.1.
# Usage: git tag | scripts/next-alpha.sh <version>
set -euo pipefail

version=${1#v}
if ! [[ $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Not a version like 1.2.3: '$version'" >&2
  exit 1
fi

last=0
while read -r tag; do
  if [[ $tag == "v$version" ]]; then
    echo "$version is already released" >&2
    exit 1
  fi
  number=${tag#"v$version-alpha."}
  if [[ $number != "$tag" && $number =~ ^[0-9]+$ ]] && ((10#$number > last)); then
    last=$((10#$number))
  fi
done
echo "v$version-alpha.$((last + 1))"
