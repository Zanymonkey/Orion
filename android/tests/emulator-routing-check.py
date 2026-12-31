#!/usr/bin/env python3
"""Exercise the CI shell script with fake ADB/emulator, never a real device."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

SCRIPT = Path(__file__).with_name("emulator-smoke.sh").resolve()
ADB = r'''#!/usr/bin/env bash
set -eu
printf '%s\n' "$*" >> "$ADB_TRACE"
case "$1" in
    start-server) exit 0 ;;
    devices) printf 'List of devices attached\n%s\n' "$MOCK_DEVICES"; exit 0 ;;
esac
[[ "$1" == -s && "$2" == "$MOCK_SERIAL" ]] || exit 99
shift 2
case "$*" in
    'shell getprop sys.boot_completed')
        if [[ "$(grep -Fc 'shell getprop sys.boot_completed' "$ADB_TRACE")" == 1 ]]; then
            case "$MOCK_BOOT_START" in
                fail) echo 1; exit 255 ;;
                empty) exit 0 ;;
                pending) echo 0; exit 0 ;;
                unexpected) echo 'Synthetic unexpected value'; exit 0 ;;
            esac
        fi
        echo 1 ;;
    'shell getprop ro.build.version.sdk')
        if [[ "$(grep -Fc 'shell getprop ro.build.version.sdk' "$ADB_TRACE")" == 1 ]]; then
            case "$MOCK_SDK_START" in
                fail) echo "$MOCK_SDK"; exit 255 ;;
                empty) exit 0 ;;
            esac
        fi
        echo "$MOCK_SDK" ;;
    'shell pm path android')
        if [[ "$(grep -Fc 'shell pm path android' "$ADB_TRACE")" == 1 ]]; then
            case "$MOCK_PM_START" in
                empty) exit 0 ;;
                error) echo 'Error: service unavailable'; exit 0 ;;
            esac
        fi
        echo 'package:/system/framework/framework-res.apk' ;;
    'shell input keyevent 82'|'shell wm dismiss-keyguard') ;;
    'shell pm list packages org.orion.radar') ;;
    install*|uninstall*) echo Success ;;
    'shell am start -W '*) echo 'Status: ok' ;;
    'shell pidof org.orion.radar') echo 12345 ;;
    'shell am instrument -w -r -e orionLauncher 1 '*)
        case "$MOCK_INSTRUMENTATION" in
            launcher_crash) printf 'INSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0\n' ;;
            missing_launcher) printf 'INSTRUMENTATION_RESULT: ORION_RUNTIME_OK=1\nINSTRUMENTATION_CODE: -1\n' ;;
            *) printf 'INSTRUMENTATION_RESULT: ORION_LAUNCHER_WIDGET_OK=1\nINSTRUMENTATION_CODE: -1\n' ;;
        esac ;;
    'shell am instrument -w -r -e orionRuntimePhase core '*)
        case "$MOCK_INSTRUMENTATION" in
            crash|crash_no_logs) printf 'INSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0\n' ;;
            missing_core) printf 'INSTRUMENTATION_RESULT: ORION_RUNTIME_OK=1\nINSTRUMENTATION_CODE: -1\n' ;;
            *) printf 'INSTRUMENTATION_RESULT: ORION_RUNTIME_CORE_OK=1\nINSTRUMENTATION_CODE: -1\n' ;;
        esac ;;
    'shell am instrument -w -r -e orionRuntimePhase research '*)
        case "$MOCK_INSTRUMENTATION" in
            missing_research) printf 'INSTRUMENTATION_RESULT: ORION_RUNTIME_CORE_OK=1\nINSTRUMENTATION_CODE: -1\n' ;;
            research_crash) printf 'INSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0\n' ;;
            *) printf 'INSTRUMENTATION_RESULT: ORION_RUNTIME_OK=1\nINSTRUMENTATION_CODE: -1\n' ;;
        esac ;;
    'logcat -b crash -d -t 80 -s AndroidRuntime:E libc:F DEBUG:F'|'logcat -b events -d -t 100 -s am_crash:I am_kill:I am_proc_died:I')
        [[ "$MOCK_INSTRUMENTATION" != crash_no_logs ]] || exit 1
        echo 'Synthetic Android diagnostic' ;;
    'emu kill') ;;
    *) exit 98 ;;
esac
'''
EMULATOR = r'''#!/usr/bin/env bash
set -eu
printf '%s\n' "$*" >> "$EMU_TRACE"
if [[ "$1" == -avd ]]; then
    exec sleep 60
fi
'''
# The production KVM check is unchanged. Stub only this filesystem test in
# a subprocess with an entirely fake SDK/ADB/sudo for the routing simulation.
LAUNCH = r'''test() {
    if [[ "$*" == "-c /dev/kvm" ]]; then return 0; fi
    builtin test "$@"
}
export -f test
exec bash "$1"
'''


class RoutingCheck(unittest.TestCase):
    def run_case(self, port, expected, sdk, devices, success, launched, instrumentation="ok", sdk_start="normal", boot_start="normal", pm_start="normal"):
        with tempfile.TemporaryDirectory(prefix="orion-emulator-routing-") as temp:
            root = Path(temp)
            bin_dir = root / "bin"
            bin_dir.mkdir()
            emulator = root / "sdk" / "emulator" / "emulator"
            emulator.parent.mkdir(parents=True)
            fixture = root / "orion-release-install" / "signed.apk"
            fixture.parent.mkdir()
            fixture.write_bytes(b"not an APK; simulated routing only")
            for path, content in ((bin_dir / "adb", ADB), (emulator, EMULATOR),
                                  (bin_dir / "sudo", "#!/usr/bin/env bash\nexit 0\n")):
                path.write_text(content, encoding="utf-8")
                path.chmod(0o700)
            adb_trace, emu_trace = root / "adb.trace", root / "emu.trace"
            adb_trace.touch()
            emu_trace.touch()
            env = dict(os.environ)
            for key in ("ORION_EMULATOR_PORT", "ORION_EXPECTED_SDK", "ORION_AVD", "BASH_ENV", "ENV"):
                env.pop(key, None)
            serial = "emulator-" + (port or "5554")
            env.update(PATH=str(bin_dir) + os.pathsep + os.environ["PATH"],
                       ANDROID_HOME=str(root / "sdk"), RUNNER_TEMP=str(root),
                       ORION_CI_RELEASE_FIXTURE=str(fixture), ORION_EXPECTED_SDK=expected,
                       MOCK_SDK=sdk, MOCK_DEVICES=devices, MOCK_SERIAL=serial,
                       MOCK_INSTRUMENTATION=instrumentation, MOCK_SDK_START=sdk_start,
                       MOCK_BOOT_START=boot_start, MOCK_PM_START=pm_start,
                       ADB_TRACE=str(adb_trace), EMU_TRACE=str(emu_trace))
            if port:
                env["ORION_EMULATOR_PORT"] = port
            result = subprocess.run(["bash", "-c", LAUNCH, "orion-routing-check", str(SCRIPT)],
                                    cwd=root, env=env, capture_output=True, text=True, timeout=30)
            calls = adb_trace.read_text().splitlines()
            emulator_calls = emu_trace.read_text().splitlines()
            self.assertEqual(result.returncode == 0, success, result.stdout + result.stderr)
            self.assertEqual(any(line.startswith("-avd ") for line in emulator_calls), launched)
            if launched:
                self.assertTrue(any(f"-port {port or '5554'} " in line for line in emulator_calls))
            self.assertTrue(all(line.split()[1] == serial for line in calls if line.startswith("-s ")))
            if sdk_start != "normal":
                reads = [line for line in calls if "getprop ro.build.version.sdk" in line]
                self.assertEqual(len(reads), 2)
                self.assertIn("SDK verification not ready", result.stderr)
                if success:
                    second = [i for i, line in enumerate(calls) if "getprop ro.build.version.sdk" in line][1]
                    self.assertTrue(all(i > second for i, line in enumerate(calls)
                                        if " install " in line or " uninstall " in line))
            if boot_start != "normal" or pm_start != "normal":
                stages = {"fail": "boot-property-command-failed", "empty": "boot-property-empty",
                          "pending": "boot-property-pending", "unexpected": "boot-property-unexpected"}
                stage = stages[boot_start] if boot_start != "normal" else "package-manager"
                self.assertIn(f"Android boot waiting: {stage}\n", result.stderr)
                self.assertNotIn("Synthetic unexpected value", result.stdout + result.stderr)
                probe = "getprop sys.boot_completed" if boot_start != "normal" else "pm path android"
                reads = [i for i, line in enumerate(calls) if probe in line]
                self.assertEqual(len(reads), 2)
                self.assertTrue(all(i > reads[1] for i, line in enumerate(calls)
                                    if "getprop ro.build.version.sdk" in line or " install " in line))
            diagnostics = [line for line in calls if " logcat " in line]
            if instrumentation != "ok":
                self.assertEqual(result.returncode, 1, result.stdout + result.stderr)
                self.assertEqual(len(diagnostics), 2)
                self.assertTrue(all(calls.index(line) < calls.index(f"-s {serial} emu kill")
                                    for line in diagnostics))
                if instrumentation == "crash_no_logs":
                    self.assertIn("Android crash buffer unavailable", result.stdout)
                    self.assertIn("Android process events unavailable", result.stdout)
                else:
                    self.assertIn("Synthetic Android diagnostic", result.stdout)
            else:
                self.assertEqual(diagnostics, [])
            phases = [line for line in calls if "shell am instrument" in line]
            if success or instrumentation in ("missing_launcher", "launcher_crash"):
                self.assertEqual(len(phases), 3)
                self.assertIn("-e orionRuntimePhase core", phases[0])
                self.assertIn("-e orionRuntimePhase research", phases[1])
                self.assertIn("-e orionLauncher 1", phases[2])
                self.assertIn("INSTRUMENTATION_RESULT: ORION_RUNTIME_CORE_OK=1", result.stdout)
                self.assertIn("INSTRUMENTATION_RESULT: ORION_RUNTIME_OK=1", result.stdout)
            elif instrumentation in ("missing_research", "research_crash"):
                self.assertEqual(len(phases), 2)
                self.assertIn("-e orionRuntimePhase core", phases[0])
                self.assertIn("-e orionRuntimePhase research", phases[1])
                self.assertNotIn("orionLauncher", "\n".join(phases))
            elif instrumentation in ("crash", "crash_no_logs", "missing_core"):
                self.assertEqual(len(phases), 1)
                self.assertIn("-e orionRuntimePhase core", phases[0])
            if success:
                self.assertIn(f"ORION_RELEASE_CLEAN_START_OK api={expected}", result.stdout)
                self.assertTrue(any("shell am instrument" in line for line in calls))
            elif instrumentation == "ok":
                self.assertFalse(any(" install " in line or " uninstall " in line for line in calls))
            if not launched:
                self.assertFalse(any(line.startswith("-s ") for line in calls))

    def test_api26_ignores_stale_api35_transport(self):
        self.run_case("5556", "26", "26", "emulator-5554\tdevice", True, True)

    def test_api26_sdk_read_transient_failure(self):
        self.run_case("5556", "26", "26", "", True, True, sdk_start="fail")

    def test_api26_sdk_read_empty(self):
        self.run_case("5556", "26", "26", "", True, True, sdk_start="empty")

    def test_api26_wrong_sdk_after_transient_failure(self):
        self.run_case("5556", "26", "35", "", False, True, sdk_start="fail")

    def test_api26_boot_read_failure_with_plausible_output(self):
        self.run_case("5556", "26", "26", "", True, True, boot_start="fail")

    def test_api26_boot_property_empty(self):
        self.run_case("5556", "26", "26", "", True, True, boot_start="empty")

    def test_api26_boot_property_pending(self):
        self.run_case("5556", "26", "26", "", True, True, boot_start="pending")

    def test_api26_boot_property_unexpected(self):
        self.run_case("5556", "26", "26", "", True, True, boot_start="unexpected")

    def test_api26_empty_package_manager_response(self):
        self.run_case("5556", "26", "26", "", True, True, pm_start="empty")

    def test_api26_package_manager_error_with_zero_exit(self):
        self.run_case("5556", "26", "26", "", True, True, pm_start="error")

    def test_api35_default(self):
        self.run_case(None, "35", "35", "", True, True)

    def test_refuse_occupied_target_even_offline(self):
        self.run_case("5556", "26", "26", "emulator-5556\toffline", False, False)

    def test_refuse_wrong_sdk_before_install(self):
        self.run_case("5556", "26", "35", "", False, True)

    def test_instrumentation_crash_reports_verified_device_before_shutdown(self):
        self.run_case("5556", "26", "26", "emulator-5554\tdevice", False, True, "crash")

    def test_missing_core_result_still_fails(self):
        self.run_case(None, "35", "35", "", False, True, "missing_core")

    def test_missing_research_result_still_fails(self):
        self.run_case(None, "35", "35", "", False, True, "missing_research")

    def test_research_crash_does_not_skip_to_launcher(self):
        self.run_case("5556", "26", "26", "", False, True, "research_crash")

    def test_missing_launcher_result_still_fails(self):
        self.run_case(None, "35", "35", "", False, True, "missing_launcher")

    def test_launcher_crash_does_not_erase_runtime_proof(self):
        self.run_case("5556", "26", "26", "", False, True, "launcher_crash")

    def test_unavailable_diagnostics_do_not_mask_crash(self):
        self.run_case("5556", "26", "26", "", False, True, "crash_no_logs")

    def test_refuse_invalid_port(self):
        self.run_case("5555", "26", "26", "", False, False)


if __name__ == "__main__":
    unittest.main(verbosity=2)
