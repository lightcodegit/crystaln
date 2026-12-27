#!/usr/bin/env bash
# Downloads the official sing-box binaries into:
#   - app/src/main/jniLibs/<abi>/libsingbox.so (Android, executable .so pattern)
#   - desktop bin dir is populated at runtime by Binaries (not here).
# sing-box powers TUIC / AnyTLS / Hysteria v1 (and could replace hysteria).
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="${1:-1.14.4}"
BASE="https://github.com/SagerNet/sing-box/releases/download/v${VERSION}"

# SHA-256 pins for the default release archives.
expected_sha256() { # $1 = sing-box arch name
  case "$1" in
    arm64) echo "fb3a6c5197f4044f82c8fd75e01ce14c28b9bcabdd4c3df84bb987d41a962a320f" ;;
    arm) echo "a89f48c4f2691bf37476308212175ba7b7315db5ca03c0bf9b20d15f26bc70e9" ;;
    amd64) echo "e72a8eead1ace9ce84a4ed07dfbf364e87562b736463fc00967b845cf9b3b8ac" ;;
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

fetch_android() { # $1 = sing-box arch name, $2 = abi dir
  local arch="$1" abi="$2"
  local dir="app/src/main/jniLibs/${abi}"
  local dest="${dir}/libsingbox.so"
  mkdir -p "$dir"
  local tmp
  tmp="$(mktemp -d)"
  echo "Fetching sing-box v${VERSION} (${arch})..."
  curl -fL --retry 3 -o "${tmp}/sb.tar.gz" "${BASE}/sing-box-${VERSION}-android-${arch}.tar.gz"
  if [ "$VERSION" = "1.14.4" ]; then
    verify_sha256 "${tmp}/sb.tar.gz" "$(expected_sha256 "$arch")" "sing-box-android-${arch}"
  fi
  # Zip-slip guard: reject absolute paths and .. components before extracting.
  local entry
  while IFS= read -r entry; do
    case "$entry" in
      /*|../*|*/../*|..)
        echo "Unsafe path in sing-box archive: $entry" >&2
        exit 1
        ;;
    esac
  done < <(tar -tzf "${tmp}/sb.tar.gz")
  tar -xzf "${tmp}/sb.tar.gz" -C "${tmp}"
  local bin
  bin="$(find "$tmp" -name 'sing-box' -type f 2>/dev/null | head -n1)"
  if [[ -z "$bin" ]]; then echo "sing-box binary not found in archive"; exit 1; fi
  cp "$bin" "$dest"
  chmod +x "$dest"
  rm -rf "$tmp"
  echo "Done: $dest"
}

fetch_android arm64 arm64-v8a
fetch_android arm armeabi-v7a
fetch_android amd64 x86_64
echo "All sing-box cores fetched."
