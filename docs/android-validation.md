# Android validation

13 December 2026: [build 4](https://github.com/Zanymonkey/Orion/actions/runs/49039123248) succeeded for commit `5d3b4b83f1c50d1ca29f7973c59bb9cd7cc6f063`. APK signature v2 verified, min SDK 26, target SDK 35. Artifact `orion-android-debug` available until 19 December 2026. Unit-test task reported NO-SOURCE; no device installation or widget runtime test was performed. Debug prototype, not a V1 delivery.

## Native public feed integration
The app and two widget pages read existing public ORION JSON over HTTPS, using fixed endpoints, no redirects, bounded response, timeouts, Android JobScheduler, and private cache. Only source-health counts and ORION alert titles are displayed; no new provider data is republished. No portfolio, credentials or trading. Feed timestamp and failed fetches are visible; radar older than 3h and alert publication older than 48h are labelled stale (not a claim that no alerts occurred). Android widget requests hourly refresh; actual scheduling may be delayed by Android. Refresh on app open or button, without overlapping scheduled jobs. No push yet. Three other pages explicitly remain unimplemented.

The pure Java check runs in CI before lint and APK compilation. Native JSON parsing, Android lifecycle, launcher behaviour, offline recovery and physical device testing still require verification. No added runtime or test libraries. Existing source licensing review remains outstanding, especially SEC and commercial feeds; do not extend redistribution before review.

## Installation and next steps
Android: open a successful Actions build, download the debug artifact ZIP, extract app-debug.apk, and install with Android's normal trusted-source prompts. Debug signature is for testing only; successive CI builds may have different signing keys and cannot update each other. Do not uninstall if local data would be lost without backup. Long-term distribution requires a stable securely held signing key. Add the ORION widget from the launcher's widget picker. No physical installation verified.

iPhone: PWA via Safari Add to Home Screen; no native iOS widget yet. Mac: browser or installable PWA where supported. Windows: browser or installable PWA where supported. PWA URL: https://zanymonkey.github.io/Orion/ (deployment and installation not verified here). Neither PWA nor browser shortcut is a native system widget.

Next: verify build and pure Java checks, add emulator installation/widget tests, connect approved market prices and reproducible analysis, position tracking, customization and notifications. Review source terms and schedule reliability. No paid runners or services added.
