#!/usr/bin/env bash
# Builds the installers and the portable archive for the system this runs on.
# Usage: scripts/package.sh <tag> <platform> <output directory>
#   for example: scripts/package.sh v0.1.0 macos-arm64 dist
set -euo pipefail

tag=$1 platform=$2 out=$3
name="aaf-viewer-$tag-$platform"
packages=app/build/package
mkdir -p "$out"
out=$(cd "$out" && pwd)

build() { ./gradlew -q ":app:packageApp" "-Pversion=${tag#v}" "-PpackageType=$1"; }
installer() {
  build "$1"
  local made=("$packages/$1"/*."$1")
  [[ ${#made[@]} == 1 && -f "${made[0]}" ]] || { echo "Expected one .$1 file" >&2; exit 1; }
  mv "${made[0]}" "$out/$name.$1"
}

build app-image
case $platform in
  macos-*)
    # ditto keeps the signature intact, which zip does not.
    ditto -c -k --keepParent "$packages/app-image/AAF Viewer.app" "$out/$name.zip"
    # Not jpackage's own disk image: it scripts the Finder, which needs someone to allow it.
    contents=$(mktemp -d)
    trap 'rm -rf "$contents"' EXIT
    ditto "$packages/app-image/AAF Viewer.app" "$contents/AAF Viewer.app"
    ln -s /Applications "$contents/Applications"
    hdiutil create -quiet -volname "AAF Viewer" -srcfolder "$contents" -format UDZO -ov "$out/$name.dmg"
    ;;
  windows-*)
    (cd "$packages/app-image" && 7z a -bso0 "$(cygpath -w "$out/$name.zip")" "AAF Viewer")
    installer msi
    ;;
  linux-*)
    tar czf "$out/$name.tar.gz" -C "$packages/app-image" aaf-viewer
    installer deb
    installer rpm
    ;;
  *)
    echo "Unknown platform: $platform" >&2
    exit 1
    ;;
esac
