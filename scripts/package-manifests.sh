#!/usr/bin/env bash
# Writes the Homebrew cask and the Scoop manifest for a release.
# Usage: scripts/package-manifests.sh <tag> <checksums.txt> <output directory>
set -euo pipefail

tag=$1 checksums=$2 out=$3
version=${tag#v}
homepage="https://github.com/brbrown25/aaf-viewer"
base="$homepage/releases/download/$tag"
description="See what is inside an AAF file"

file() { echo "aaf-viewer-$tag-$1"; }
sha() {
  local sum
  sum=$(awk -v f="$(file "$1")" '$2 == f { print $1 }' "$checksums")
  [[ "$sum" =~ ^[0-9a-f]{64}$ ]] || { echo "No checksum for $(file "$1")" >&2; exit 1; }
  echo "$sum"
}
# Assigned first, because a failure inside a here-document would not stop the script.
mac_arm=$(sha macos-arm64.dmg)
mac_intel=$(sha macos-x64.dmg)
windows=$(sha windows-x64.zip)

mkdir -p "$out"
cat > "$out/aaf-viewer.rb" <<RUBY
cask "aaf-viewer" do
  arch arm: "arm64", intel: "x64"

  version "$version"
  sha256 arm:   "$mac_arm",
         intel: "$mac_intel"

  url "$homepage/releases/download/v#{version}/aaf-viewer-v#{version}-macos-#{arch}.dmg"
  name "AAF Viewer"
  desc "$description"
  homepage "$homepage"

  app "AAF Viewer.app"
end
RUBY

jq -n --arg version "$version" --arg description "$description" --arg homepage "$homepage" \
  --arg url "$base/$(file windows-x64.zip)" --arg hash "$windows" '{
    version: $version,
    description: $description,
    homepage: $homepage,
    license: "Apache-2.0",
    architecture: { "64bit": { url: $url, hash: $hash } },
    extract_dir: "AAF Viewer",
    shortcuts: [["AAF Viewer.exe", "AAF Viewer"]]
  }' > "$out/aaf-viewer.json"
