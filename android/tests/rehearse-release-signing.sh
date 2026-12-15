#!/usr/bin/env bash
# CI-only disposable rehearsal. No secrets from the repository and no uploaded files.
set -euo pipefail
umask 077
sdk="$1"
unsigned="$2"
work="$(mktemp -d "${RUNNER_TEMP:?Use an isolated CI runner}/orion-signing.XXXXXXXX")"
trap 'rm -f -- "$work/fixture.p12" "$work/signed.apk" "$work/signed.apk.idsig"; rmdir -- "$work"' EXIT
ORION_FIXTURE_PASSWORD="$(python3 -c 'import secrets; print(secrets.token_hex(24))')"
export ORION_FIXTURE_PASSWORD
keytool -genkeypair -noprompt -storetype PKCS12 -keystore "$work/fixture.p12" \
    -storepass:env ORION_FIXTURE_PASSWORD -alias orion-fixture -keyalg RSA -keysize 2048 \
    -validity 2 -dname 'CN=ORION Disposable CI Fixture'
# Obtain the trust anchor from the temporary key store, not from the candidate APK.
expected="$(keytool -exportcert -storetype PKCS12 -keystore "$work/fixture.p12" \
    -storepass:env ORION_FIXTURE_PASSWORD -alias orion-fixture | sha256sum | cut -d ' ' -f1)"
"$sdk/apksigner" sign --ks "$work/fixture.p12" --ks-key-alias orion-fixture \
    --ks-pass env:ORION_FIXTURE_PASSWORD --out "$work/signed.apk" "$unsigned"
unset ORION_FIXTURE_PASSWORD
"$sdk/zipalign" -c -P 16 4 "$work/signed.apk"
payload="$(python3 -B android/verify-release-payload.py "$unsigned" "$work/signed.apk")"
verified="$(python3 -B android/tests/verify-apk-update.py --build-tools "$sdk" \
    --trusted-cert "$expected" --expected-version 3 "$work/signed.apk")"
printf '%s\n%s\n' "$payload" "$verified"
python3 - "$payload" "$verified" <<'PY'
import json
import sys
payload, receipt = map(json.loads, sys.argv[1:])
assert payload["signed_sha256"] == receipt["candidate"]["apk_sha256"]
assert payload["unsigned_sha256"] != payload["signed_sha256"]
assert receipt["candidate"]["version_code"] == 3
PY
wrong="$(printf '%064d' 0)"
if rejected="$(python3 -B android/tests/verify-apk-update.py --build-tools "$sdk" \
    --trusted-cert "$wrong" "$work/signed.apk" 2>&1)"; then
    echo "Rehearsal unexpectedly accepted an untrusted certificate" >&2
    exit 1
fi
[[ "$rejected" == "APK verification refused: Candidate certificate is not the trusted certificate" ]]
echo 'Disposable release signing rehearsal passed; do not distribute'
