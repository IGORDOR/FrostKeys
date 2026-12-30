#!/usr/bin/env bash
set -euo pipefail
umask 077
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
: "${FROSTKEYS_SIGNING:?Missing signing secret}"
FROSTKEYS_SIGNING=$(printf "%s" "$FROSTKEYS_SIGNING" | tr -d "[:space:]")
printf '%s' "${FROSTKEYS_SIGNING#*:}" | base64 -d > "$dir/key.p12"
printf '%s\n' "${FROSTKEYS_SIGNING%%:*}" > "$dir/pass"
unset FROSTKEYS_SIGNING
"$ANDROID_HOME/build-tools/35.0.0/apksigner" sign --ks "$dir/key.p12" --ks-pass "file:$dir/pass" --ks-key-alias frostkeys --out "$1" app/build/outputs/apk/release/app-release-unsigned.apk
