#!/usr/bin/env bash
# Downloads the official Hysteria2 Android client binaries into
# app/src/main/jniLibs/<abi>/libhysteria.so (executable .so pattern, like the
# OpenVPN core). Sources: HyNetworks/hysteria release assets (app/<version>).
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="${1:-app/v2.14.0}"
BASE="https://github.com/HyNetworks/hysteria/releases/download/${VERSION}"

# SHA-256 pins for the default release assets.
expected_sha256() { # $1 = go arch
  case "$1" in
    arm64) echo "7d3c67ed4e2e537d72006b06d17019db5ee0edbda566141b14cf575eeeecd9eb" ;;
    armv7) echo "610e9730285621837c3cbd3486f40cd51a3b53cd06c46ca948db8a5dfe4bdddf" ;;
    amd64) echo "714497a2668b8552344de49ae489e345a82447b4708e7fde277c9fc0be33039c" ;;
    *) echo "" ;;
  esac
}

verify_sha256() { # $1 = file, $2 = expected, $3 = label
  local actual
  actual=$(sha256sum "$1" 2>/dev/null | cut -d' ' -f1 || shasum -a 256 "$1" | cut -d' ' -f1)
  if [ "$actual" != "$2" ]; then
    echo "SHA-256 mismatch for $3: got $actual" >&2
    exit 1
  fi
}

# Go arch → Android ABI directory.
fetch() { # $1 = go arch name, $2 = abi dir
  local arch="$1" abi="$2"
  local dir="app/src/main/jniLibs/${abi}"
  local dest="${dir}/libhysteria.so"
  mkdir -p "$dir"
  echo "Fetching hysteria ${VERSION} (${arch})..."
  curl -fL --retry 3 -o "$dest" "${BASE}/hysteria-android-${arch}"
  if [ "$VERSION" = "app/v2.14.0" ]; then
    verify_sha256 "$dest" "$(expected_sha256 "$arch")" "hysteria-android-${arch}"
  fi
  chmod +x "$dest"
  echo "Done: $dest ($(du -h "$dest" | cut -f1))"
}

fetch arm64 arm64-v8a
fetch armv7 armeabi-v7a
fetch amd64 x86_64
echo "All hysteria cores fetched."
