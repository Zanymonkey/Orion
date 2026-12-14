#!/usr/bin/env bash
set -euo pipefail
# Standard public GitHub Linux runner only; no external service or secret.
test -c /dev/kvm
if [[ ! -r /dev/kvm || ! -w /dev/kvm ]]; then
    sudo chown "$(id -u):$(id -g)" /dev/kvm
fi
emulator="$ANDROID_HOME/emulator/emulator"
serial=emulator-5554
avd="${ORION_AVD:-orion-ci}"
expected_sdk="${ORION_EXPECTED_SDK:-35}"
log="/tmp/orion-emulator-$expected_sdk.log"
"$emulator" -version
"$emulator" -accel-check
adb start-server
"$emulator" -avd "$avd" -port 5554 -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader -accel on > "$log" 2>&1 &
emulator_pid=$!
cleanup() {
    status=$?
    trap - EXIT
    if [[ "$status" != 0 ]]; then
        echo "Emulator smoke failed (exit $status)"
        adb devices -l || true
        tail -n 120 "$log" || true
    fi
    timeout 15 adb -s "$serial" emu kill >/dev/null 2>&1 || true
    kill "$emulator_pid" 2>/dev/null || true
    exit "$status"
}
trap cleanup EXIT
booted=false
deadline=$((SECONDS + 600))
while (( SECONDS < deadline )); do
    if ! kill -0 "$emulator_pid" 2>/dev/null; then
        echo 'Emulator exited before Android boot completed' >&2
        exit 1
    fi
    if [[ "$(timeout 10 adb -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == 1 ]] &&
       timeout 10 adb -s "$serial" shell pm path android >/dev/null 2>&1; then
        booted=true
        break
    fi
    sleep 5
done
if [[ "$booted" != true ]]; then
    echo 'Android boot timed out' >&2
    exit 1
fi
runtime_sdk="$(timeout 10 adb -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')"
echo "Android SDK in emulator: $runtime_sdk (expected $expected_sdk)"
[[ "$runtime_sdk" == "$expected_sdk" ]]
if [[ "$expected_sdk" == 26 ]]; then
    timeout 30 adb -s "$serial" shell input keyevent 82
else
    timeout 30 adb -s "$serial" shell wm dismiss-keyguard
fi
timeout 90 adb -s "$serial" install android/app/build/outputs/apk/debug/app-debug.apk
timeout 90 adb -s "$serial" install android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
timeout 120 adb -s "$serial" shell am instrument -w -r org.orion.radar.test/org.orion.radar.RuntimeSmoke | tr -d '\r' | tee /tmp/orion-runtime.txt
grep -Fx 'INSTRUMENTATION_RESULT: ORION_RUNTIME_OK=1' /tmp/orion-runtime.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' /tmp/orion-runtime.txt

# A second compile in the same disposable runner reuses the runner's debug key.
# Verify the downloaded artifact is the baseline; never upload the update fixture.
if [[ $# == 1 ]]; then
    baseline=android/app/build/outputs/apk/debug/app-debug.apk
    update="$1"
    aapt="$ANDROID_HOME/build-tools/35.0.0/aapt"
    apksigner="$ANDROID_HOME/build-tools/35.0.0/apksigner"
    cert() {
        "$apksigner" verify --print-certs "$1" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p'
    }
    version() {
        "$aapt" dump badging "$1" | sed -n "s/^package:.*versionCode='\([0-9][0-9]*\)'.*/\1/p"
    }
    first_cert="$(cert "$baseline")"
    second_cert="$(cert "$update")"
    first_version="$(version "$baseline")"
    second_version="$(version "$update")"
    [[ "$first_cert" =~ ^[0-9a-f]{64}$ && "$first_cert" == "$second_cert" ]]
    [[ "$first_version" =~ ^[0-9]+$ && "$second_version" =~ ^[0-9]+$ ]]
    (( second_version > first_version ))
    printf 'Test signing certificate SHA-256: %s\n' "$first_cert"
    sha256sum "$baseline" "$update"
    upgrade_phase() {
        local phase="$1" code="$2" log="/tmp/orion-upgrade-$1.log"
        timeout 120 adb -s "$serial" shell am instrument -w -r -e orionUpgrade "$phase" -e orionVersion "$code" \
            org.orion.radar.test/org.orion.radar.RuntimeSmoke | tr -d '\r' | tee "$log"
        grep -Fx "INSTRUMENTATION_RESULT: ORION_UPGRADE_OK=$phase" "$log"
        grep -Fx 'INSTRUMENTATION_CODE: -1' "$log"
    }
    upgrade_phase seed "$first_version"
    timeout 90 adb -s "$serial" install -r "$update"
    upgrade_phase verify "$second_version"
fi
