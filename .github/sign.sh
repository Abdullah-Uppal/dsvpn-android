#!/usr/bin/env bash
# Usage: sign.sh <unsigned.apk> <signed.apk>
# Needs ANDROID_HOME, KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_PASSWORD and CERT_SHA256.
set -euo pipefail

for name in KEYSTORE_BASE64 KEYSTORE_PASSWORD KEY_PASSWORD; do
    if [ -z "${!name:-}" ]; then
        echo "::error::The $name secret is missing. See Releasing in README.md."
        exit 1
    fi
done

tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 | sort -V | tail -1)
keystore=$(mktemp)
trap 'rm -f "$keystore"' EXIT
base64 --decode <<< "$KEYSTORE_BASE64" > "$keystore"

"$tools/apksigner" sign --ks "$keystore" --ks-pass env:KEYSTORE_PASSWORD \
    --key-pass env:KEY_PASSWORD --out "$2" "$1"
"$tools/zipalign" -c -P 16 4 "$2"

certificate=$("$tools/apksigner" verify --print-certs "$2")
if [[ "$certificate" != *"SHA-256 digest: $CERT_SHA256"* ]]; then
    echo "::error::Signed with the wrong key. Check the KEYSTORE_BASE64 secret."
    rm -f "$2"
    exit 1
fi
