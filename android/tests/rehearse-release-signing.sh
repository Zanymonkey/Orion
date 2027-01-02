#!/usr/bin/env bash
# CI-only disposable rehearsal. No secrets from the repository and no uploaded files.
set -euo pipefail
umask 077
sdk="$1"
unsigned="$2"
work="$(mktemp -d "${RUNNER_TEMP:?Use an isolated CI runner}/orion-signing.XXXXXXXX")"
trap 'rm -f -- "$work/fixture.p12" "$work/signed.apk" "$work/signed.apk.idsig"; rmdir -- "$work"' EXIT
python3 -B android/tests/release-payload-check.py
python3 -B android/tests/verify-distribution-check.py
prepared="$(sha256sum "$unsigned" | cut -d ' ' -f1)"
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
if [[ -n "${ORION_CODE:-}" ]]; then
    python3 -I -B android/tests/phone-update-check.py "$sdk" "$unsigned" "$work/fixture.p12" "$expected" "$ORION_CODE"
fi
unset ORION_FIXTURE_PASSWORD
python3 -B android/verify-distribution.py --build-tools "$sdk" \
    --prepared-sha256 "$prepared" --trusted-cert "$expected" --expected-version "${ORION_CODE:-7}" \
    "$unsigned" "$work/signed.apk"
wrong="$(printf '%064d' 0)"
if rejected="$(python3 -B android/tests/verify-apk-update.py --build-tools "$sdk" \
    --trusted-cert "$wrong" "$work/signed.apk" 2>&1)"; then
    echo "Rehearsal unexpectedly accepted an untrusted certificate" >&2
    exit 1
fi
[[ "$rejected" == "APK verification refused: Candidate certificate is not the trusted certificate" ]]
# Keep only the signed APK fixture for the existing emulator steps, never its key.
if [[ $# == 3 ]]; then
    [[ "$3" == "$RUNNER_TEMP/orion-release-install/signed.apk" && ! -e "$3" && ! -L "$3" ]]
    install -m 600 "$work/signed.apk" "$3"
fi
echo 'Disposable release signing rehearsal passed; do not distribute'
