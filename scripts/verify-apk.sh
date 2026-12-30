#!/usr/bin/env bash
set -euo pipefail
tools="$ANDROID_HOME/build-tools/35.0.0"
cert=$("$tools/apksigner" verify --print-certs "$1")
grep -Fx 'Signer #1 certificate SHA-256 digest: 83562e7e720e50822af9bd26c2b330d41d872a3d34cc822a6a4e0c47e8454244' <<< "$cert"
info=$("$tools/aapt" dump badging "$1")
grep -F "package: name='dev.frostkeys.ime' " <<< "$info" | grep -F "versionName='${2#v}'"
