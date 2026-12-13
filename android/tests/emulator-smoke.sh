#!/usr/bin/env bash
set -euo pipefail
# Standard public GitHub Linux runner only; no external service or secret.
test -c /dev/kvm
if [[ ! -r /dev/kvm || ! -w /dev/kvm ]]; then
    sudo chown "$(id -u):$(id -g)" /dev/kvm
fi
"$ANDROID_HOME/emulator/emulator" -avd orion-ci -no-window -no-audio -no-snapshot -gpu swiftshader_indirect -accel on > /tmp/orion-emulator.log 2>&1 &
emulator_pid=$!
cleanup() {
    adb emu kill >/dev/null 2>&1 || true
    kill "$emulator_pid" 2>/dev/null || true
}
trap cleanup EXIT
timeout 240 adb wait-for-device
booted=false
for attempt in $(seq 1 90); do
    if [[ "$(timeout 10 adb shell getprop sys.boot_completed | tr -d '\r' || true)" == 1 ]]; then
        booted=true
        break
    fi
    sleep 3
done
if [[ "$booted" != true ]]; then
    tail -n 100 /tmp/orion-emulator.log
    exit 1
fi
adb shell wm dismiss-keyguard
adb install android/app/build/outputs/apk/debug/app-debug.apk
adb install android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# The success marker is mandatory: am instrument may exit 0 even on test failure.
timeout 120 adb shell am instrument -w -r org.orion.radar.test/org.orion.radar.RuntimeSmoke | tee /tmp/orion-runtime.txt
grep -Fx 'INSTRUMENTATION_RESULT: ORION_RUNTIME_OK=1' /tmp/orion-runtime.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' /tmp/orion-runtime.txt
