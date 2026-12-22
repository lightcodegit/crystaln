#!/usr/bin/env bash
# Downloads the Xray core Android bindings (libv2ray.aar) into app/libs/.
# WireGuard comes from Maven Central and needs no manual download.
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="${1:-v26.11.9}"
DEST="app/libs/libv2ray.aar"
mkdir -p app/libs
echo "Fetching AndroidLibXrayLite ${VERSION}..."
curl -fL --retry 3 -o "$DEST" \
  "https://github.com/2dust/AndroidLibXrayLite/releases/download/${VERSION}/libv2ray.aar"
# Integrity pin for the default version (other versions are caller-chosen).
if [ "$VERSION" = "v26.11.9" ]; then
  EXPECTED="cdfef146218233a31a8b52c8b1016557730d3b63fc121d4c84cacea50e669155"
  ACTUAL=$(sha256sum "$DEST" 2>/dev/null | cut -d' ' -f1 || shasum -a 256 "$DEST" | cut -d' ' -f1)
  if [ "$ACTUAL" != "$EXPECTED" ]; then
    echo "SHA-256 mismatch for libv2ray.aar $VERSION: got $ACTUAL" >&2
    exit 1
  fi
fi
echo "Done: $DEST ($(du -h "$DEST" | cut -f1))"
