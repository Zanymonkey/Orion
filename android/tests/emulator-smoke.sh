#!/usr/bin/env bash
set -euo pipefail
# Standard public GitHub Linux runner only; no external service or secret.
test -c /dev/kvm
if [[ ! -r /dev/kvm || ! -w /dev/kvm ]]; then
    sudo chown "$(id -u):$(id -g)" /dev/kvm
fi
emulator="$ANDROID_HOME/emulator/emulator"
# Distinct console/ADB port pairs prevent a stale API 35 transport from
# being mistaken for the API 26 emulator (run 49588240333).
port="${ORION_EMULATOR_PORT:-5554}"
case "$port" in
    5554|5556) ;;
    *) echo "Unsupported CI emulator port: $port" >&2; exit 2 ;;
esac
serial="emulator-$port"
avd="${ORION_AVD:-orion-ci}"
expected_sdk="${ORION_EXPECTED_SDK:-35}"
log="/tmp/orion-emulator-$expected_sdk.log"
"$emulator" -version
"$emulator" -accel-check
adb start-server
# Refuse an existing transport, including an offline one. Never install on it.
devices="$(timeout 10 adb devices)"
if awk -v target="$serial" '$1 == target { found=1 } END { exit !found }' <<< "$devices"; then
    echo "CI emulator transport already exists: $serial" >&2
    exit 1
fi
"$emulator" -avd "$avd" -port "$port" -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader -accel on > "$log" 2>&1 &
emulator_pid=$!
verified_device=false
cleanup() {
    status=$?
    trap - EXIT
    if [[ "$status" != 0 ]]; then
        echo "Emulator smoke failed (exit $status)"
        adb devices -l || true
        # Run only on the fresh, SDK-verified CI emulator, before killing it.
        # Bounded crash/process diagnostics, not a full device log or bugreport.
        if [[ "$verified_device" == true ]]; then
            echo "Android crash buffer ($serial, API $expected_sdk):"
            timeout 10 adb -s "$serial" logcat -b crash -d -t 80 -s AndroidRuntime:E libc:F DEBUG:F \
                || echo 'Android crash buffer unavailable'
            echo "Android process events ($serial, API $expected_sdk):"
            timeout 10 adb -s "$serial" logcat -b events -d -t 100 -s am_crash:I am_kill:I am_proc_died:I \
                || echo 'Android process events unavailable'
        fi
        tail -n 120 "$log" || true
    fi
    timeout 15 adb -s "$serial" emu kill >/dev/null 2>&1 || true
    kill "$emulator_pid" 2>/dev/null || true
    # Reap our launcher without waiting indefinitely for shutdown.
    for _ in {1..10}; do
        kill -0 "$emulator_pid" 2>/dev/null || break
        sleep 1
    done
    if kill -0 "$emulator_pid" 2>/dev/null; then
        kill -KILL "$emulator_pid" 2>/dev/null || true
    fi
    wait "$emulator_pid" 2>/dev/null || true
    exit "$status"
}
trap cleanup EXIT
probe_boot() {
    boot_stage=boot-property
    if ! boot_value="$(timeout 10 adb -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"; then
        boot_stage=boot-property-command-failed
        return 1
    fi
    case "$boot_value" in
        1) ;;
        '') boot_stage=boot-property-empty; return 1 ;;
        0) boot_stage=boot-property-pending; return 1 ;;
        *) boot_stage=boot-property-unexpected; return 1 ;;
    esac
    boot_stage=package-manager
    if ! framework_path="$(timeout 10 adb -s "$serial" shell pm path android 2>/dev/null | tr -d '\r')" || [[ ! "$framework_path" =~ ^package:/[^[:space:]]+$ ]]; then
        return 1
    fi
    boot_stage=sdk-property
    if ! runtime_sdk="$(timeout 10 adb -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')" || [[ -z "$runtime_sdk" ]]; then
        return 1
    fi
    return 0
}
booted=false
last_boot_stage=none
deadline=$((SECONDS + 600))
while (( SECONDS < deadline )); do
    if ! kill -0 "$emulator_pid" 2>/dev/null; then
        echo 'Emulator exited before Android boot completed' >&2
        exit 1
    fi
    if probe_boot; then
        echo "Android SDK in emulator: $runtime_sdk (expected $expected_sdk)"
        [[ "$runtime_sdk" == "$expected_sdk" ]] || exit 1
        booted=true
        break
    fi
    if [[ "$boot_stage" != "$last_boot_stage" ]]; then
        echo "Android boot waiting: $boot_stage" >&2
        if [[ "$boot_stage" == sdk-property ]]; then
            echo 'SDK verification not ready; retrying within boot deadline' >&2
        fi
        last_boot_stage="$boot_stage"
    fi
    sleep 5
done
if [[ "$booted" != true ]]; then
    echo "Android boot/SDK verification timed out (last stage: $last_boot_stage)" >&2
    exit 1
fi
verified_device=true
if [[ "$expected_sdk" == 26 ]]; then
    timeout 30 adb -s "$serial" shell input keyevent 82
else
    timeout 30 adb -s "$serial" shell wm dismiss-keyguard
fi
# Only in the fresh CI emulator, before installing either debug fixture.
# Never try to replace an installed package with a differently signed APK.
if [[ -n "${ORION_CI_RELEASE_FIXTURE:-}" ]]; then
    package=org.orion.radar
    [[ "$ORION_CI_RELEASE_FIXTURE" == "${RUNNER_TEMP:?}/orion-release-install/signed.apk" ]]
    test -s "$ORION_CI_RELEASE_FIXTURE"
    installed="$(timeout 10 adb -s "$serial" shell pm list packages "$package" | tr -d '\r')"
    [[ -z "$installed" ]]
    timeout 90 adb -s "$serial" install "$ORION_CI_RELEASE_FIXTURE" | tr -d '\r' | grep -Fx Success
    launch="$(timeout 30 adb -s "$serial" shell am start -W -a android.intent.action.MAIN \
        -c android.intent.category.LAUNCHER -n "$package/.MainActivity" | tr -d '\r')"
    printf '%s\n' "$launch"
    grep -Fx 'Status: ok' <<< "$launch"
    sleep 1
    # Keep the original one-second liveness requirement. Preserve the ADB exit
    # status separately from the PID format check so API 26 failures are diagnosable.
    if pid_result="$(timeout 10 adb -s "$serial" shell pidof "$package" 2>&1)"; then
        pid_rc=0
    else
        pid_rc=$?
    fi
    pid_result="$(tr -d '\r' <<< "$pid_result")"
    if [[ "$pid_rc" != 0 ]] || [[ ! "$pid_result" =~ ^[0-9]+(\ [0-9]+)*$ ]]; then
        printf 'Release process probe failed: api=%s adb_exit=%s output=%q\n' \
            "$expected_sdk" "$pid_rc" "$pid_result" >&2
        echo 'Release package process snapshot:' >&2
        timeout 10 adb -s "$serial" shell ps -A | tr -d '\r' | \
            awk -v package="$package" '$NF == package || index($NF, package ":") == 1' \
            || echo 'Process snapshot unavailable' >&2
        echo 'Release package activity snapshot:' >&2
        timeout 10 adb -s "$serial" shell dumpsys activity activities | tr -d '\r' | \
            awk -v package="$package" 'index($0, package "/") > 0' | tail -n 20 \
            || echo 'Activity snapshot unavailable' >&2
        echo 'Release package process starts:' >&2
        timeout 10 adb -s "$serial" logcat -b events -d -t 100 -s am_proc_start:I | \
            awk -v package="$package" 'index($0, "," package ",") > 0' \
            || echo 'Process start events unavailable' >&2
        exit 1
    fi
    printf '%s\n' "$pid_result"
    # Remove the disposable release before existing debug/instrumentation checks.
    timeout 30 adb -s "$serial" uninstall "$package" | tr -d '\r' | grep -Fx Success
    installed="$(timeout 10 adb -s "$serial" shell pm list packages "$package" | tr -d '\r')"
    [[ -z "$installed" ]]
    echo "ORION_RELEASE_CLEAN_START_OK api=$expected_sdk"
fi

timeout 90 adb -s "$serial" install android/app/build/outputs/apk/debug/app-debug.apk
timeout 90 adb -s "$serial" install android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# One source compatibility check on the existing integration branch only.
# Download through the documented OpenAPI (dataset 18419); do not embed, log,
# upload, or keep the response. No network request by the production app.
if [[ "$expected_sdk" == 35 && "${GITHUB_EVENT_NAME:-}" == push && "${GITHUB_REPOSITORY:-}" == Zanymonkey/Orion && "${GITHUB_REF:-}" == refs/heads/orion/private-twse-company-classification ]]; then
    (
        scratch="$(mktemp -d)"
        trap 'rm -rf -- "$scratch"; timeout 10 adb -s "$serial" shell run-as org.orion.radar rm -f cache/orion-live-company.json >/dev/null 2>&1 || true' EXIT
        curl --fail --silent --show-error --proto '=https' --connect-timeout 10 --max-time 25 --max-filesize 5000000 \
            'https://openapi.twse.com.tw/v1/opendata/t187ap03_L' -o "$scratch/registry.json"
        test -s "$scratch/registry.json"
        test "$(wc -c < "$scratch/registry.json")" -le 5000000
        timeout 30 adb -s "$serial" shell -T 'run-as org.orion.radar sh -c "mkdir -p cache && cat > cache/orion-live-company.json"' < "$scratch/registry.json"
        timeout 120 adb -s "$serial" shell am instrument -w -r -e orionRuntimePhase company-live \
            org.orion.radar.test/org.orion.radar.RuntimeSmoke | tr -d '\r' | tee "$scratch/result.txt"
        grep -Fx 'INSTRUMENTATION_RESULT: ORION_COMPANY_LIVE_OK=1' "$scratch/result.txt"
        grep -Fx 'INSTRUMENTATION_CODE: -1' "$scratch/result.txt"
        timeout 10 adb -s "$serial" shell run-as org.orion.radar test ! -e cache/orion-live-company.json
    )
fi
# Keep the existing 120s per invocation and every assertion. Isolate the growing
# runtime suite from the system picker/analysis path, on the same installed APK
# and without clearing persistent state. Each phase must independently succeed.
timeout 120 adb -s "$serial" shell am instrument -w -r -e orionRuntimePhase core \
    org.orion.radar.test/org.orion.radar.RuntimeSmoke | tr -d '\r' | tee /tmp/orion-runtime-core.txt
grep -Fx 'INSTRUMENTATION_RESULT: ORION_RUNTIME_CORE_OK=1' /tmp/orion-runtime-core.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' /tmp/orion-runtime-core.txt
timeout 120 adb -s "$serial" shell am instrument -w -r -e orionRuntimePhase research \
    org.orion.radar.test/org.orion.radar.RuntimeSmoke | tr -d '\r' | tee /tmp/orion-runtime.txt
grep -Fx 'INSTRUMENTATION_RESULT: ORION_RUNTIME_OK=1' /tmp/orion-runtime.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' /tmp/orion-runtime.txt

# A second compile in the same disposable runner reuses the runner's debug key.
# Verify the downloaded artifact is the baseline; never upload the update fixture.
if [[ $# == 1 ]]; then
    baseline=android/app/build/outputs/apk/debug/app-debug.apk
    update="$1"
    aapt="$ANDROID_HOME/build-tools/35.0.0/aapt"
    python3 -B android/tests/apk-update-check.py
    python3 -B android/tests/verify-apk-update.py --build-tools "$ANDROID_HOME/build-tools/35.0.0" \
        --debug-fixture --previous "$baseline" "$update"
    version() {
        "$aapt" dump badging "$1" | sed -n "s/^package:.*versionCode='\([0-9][0-9]*\)'.*/\1/p"
    }
    first_version="$(version "$baseline")"
    second_version="$(version "$update")"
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

# A separate instrumentation invocation isolates stock launcher/UiAutomation
# from the runtime and upgrade checks, without weakening any required proof.
timeout 120 adb -s "$serial" shell am instrument -w -r -e orionLauncher 1 \
    org.orion.radar.test/org.orion.radar.RuntimeSmoke | tr -d '\r' | tee /tmp/orion-launcher-"$expected_sdk".txt
grep -Fx 'INSTRUMENTATION_RESULT: ORION_LAUNCHER_WIDGET_OK=1' /tmp/orion-launcher-"$expected_sdk".txt
grep -Fx 'INSTRUMENTATION_CODE: -1' /tmp/orion-launcher-"$expected_sdk".txt
