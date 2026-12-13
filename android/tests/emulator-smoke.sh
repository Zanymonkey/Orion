#!/usr/bin/env bash
set -euo pipefail
# Standard public GitHub Linux runner only; no external service or secret.
test -c /dev/kvm
if [[ ! -r /dev/kvm || ! -w /dev/kvm ]]; then
    sudo chown "$(id -u):$(id -g)" /dev/kvm
fi
emulator="$ANDROID_HOME/emulator/emulator"
serial=emulator-5554
log=/tmp/orion-emulator.log
"$emulator" -version
"$emulator" -accel-check
adb start-server
"$emulator" -avd orion-ci -port 5554 -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader -accel on > "$log" 2>&1 &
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
timeout 30 adb -s "$serial" shell wm dismiss-keyguard
timeout 90 adb -s "$serial" install android/app/build/outputs/apk/debug/app-debug.apk
timeout 90 adb -s "$serial" install android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
timeout 120 adb -s "$serial" shell am instrument -w -r org.orion.radar.test/org.orion.radar.RuntimeSmoke | tr -d '\r' | tee /tmp/orion-runtime.txt
grep -Fx 'INSTRUMENTATION_RESULT: ORION_RUNTIME_OK=1' /tmp/orion-runtime.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' /tmp/orion-runtime.txt
