#!/usr/bin/env bash
# Refs #20: run the hideContentOnFocusLoss Maestro flows in .maestro and collect logs.
#   scripts/run-focus-loss-maestro.sh android <apk>
#     <apk> is the example app debug APK (cd example-app && bunx cap sync android && cd android && ./gradlew assembleDebug).
#   scripts/run-focus-loss-maestro.sh ios
#     Needs the example app installed on the booted iOS simulator.
#   Set MAESTRO_DEVICE to a simulator UDID or adb serial when more than one device is connected.
#
# FLAG_SECURE blanks screenshots, so the Android checks read the app view hierarchy and window focus from
# `dumpsys activity top` while the popup holds focus: the overlay is a trailing android.view.View child of
# android:id/content that exists only while the option is on.
set -uo pipefail

platform="${1:?usage: run-focus-loss-maestro.sh android <apk> | ios}"
root="$(cd "$(dirname "$0")/.." && pwd)"
out="${MAESTRO_OUT:-$root/maestro-artifacts/focus-loss-$platform}"
mkdir -p "$out"
out="$(cd "$out" && pwd)"
status=0
app_id="app.capgo.privacyscreen.example"

adb_() { adb ${MAESTRO_DEVICE:+-s "$MAESTRO_DEVICE"} "$@"; }

# Keeps what is needed to explain a failure: a Maestro "Unknown error" says nothing about its cause.
collect_failure() {
  local label="$1"
  [ "$platform" = android ] || return 0
  adb_ logcat -d -b main,system,crash >"$out/$label-logcat.txt" 2>&1 || true
  adb_ shell dumpsys activity activities >"$out/$label-activities.txt" 2>&1 || true
}

# --flatten-debug-output writes maestro.log directly in <name>-debug. The default is a hidden .maestro directory,
# which actions/upload-artifact skips.
run_flow() {
  local name="$1"
  if (cd "$out" && maestro ${MAESTRO_DEVICE:+--device "$MAESTRO_DEVICE"} test "$root/.maestro/$name.yaml" --format junit --output "$out/$name.xml" --debug-output "$out/$name-debug" --flatten-debug-output >"$out/$name.log" 2>&1); then
    echo "PASS flow $name"
  else
    echo "FAIL flow $name (see $out/$name.log)"
    collect_failure "$name"
    status=1
  fi
}

# Prints "overlay=<yes|no> focus=<true|false>" for the example app window.
window_state() {
  adb_ shell dumpsys activity top | python3 -c '
import re, sys
lines = sys.stdin.read().splitlines()
focus = None
focus_by_line = {}
for i, line in enumerate(lines):
    m = re.search(r"mHasWindowFocus=(true|false)", line)
    if m:
        focus = m.group(1)
    focus_by_line[i] = focus
overlay = "no"
state_focus = "unknown"
for i, line in enumerate(lines):
    if "android:id/content}" not in line:
        continue
    indent = len(line) - len(line.lstrip())
    block = []
    j = i + 1
    while j < len(lines) and len(lines[j]) - len(lines[j].lstrip()) > indent:
        block.append(lines[j])
        j += 1
    if not any("CapacitorWebView" in b for b in block):
        continue
    state_focus = focus_by_line[i] or "unknown"
    bounds = re.search(r" (\d+,\d+-\d+,\d+)[ }]", line).group(1)
    for b in block:
        if len(b) - len(b.lstrip()) == indent + 2 and b.strip().startswith("android.view.View{") and (" " + bounds) in b:
            overlay = "yes"
print("overlay=%s focus=%s" % (overlay, state_focus))
'
}

expect_state() {
  local label="$1" want="$2" got
  sleep 2
  got="$(window_state)"
  echo "$got" >"$out/state-$label.txt"
  if [ "$got" = "$want" ]; then
    echo "PASS state $label: $got"
  else
    echo "FAIL state $label: got '$got', want '$want'"
    collect_failure "state-$label"
    status=1
  fi
}

case "$platform" in
  android)
    apk="${2:?apk required}"
    echo "Android emulator API level: $(adb_ shell getprop ro.build.version.sdk | tr -d '\r')"
    adb_ uninstall "$app_id" >/dev/null 2>&1 || true
    adb_ install "$apk" >"$out/install.log" 2>&1 || { echo "FAIL install $apk"; exit 1; }
    # Option on: popup holds focus, overlay attached. Focus returns, overlay stays attached (hidden by alpha).
    run_flow android-focus-loss-option-on-popup
    expect_state option-on-popup "overlay=yes focus=false"
    run_flow android-focus-loss-option-on-return
    expect_state option-on-return "overlay=yes focus=true"
    # Option off (default): no overlay even while the popup holds focus.
    run_flow android-focus-loss-option-off-popup
    expect_state option-off-popup "overlay=no focus=false"
    # Runtime toggle while enabled: on attaches the overlay, off removes it, on again attaches it, and Disable
    # removes it.
    run_flow android-focus-loss-toggle-live
    expect_state toggle-on-live "overlay=yes focus=true"
    run_flow android-focus-loss-toggle-off-live
    expect_state toggle-off-live "overlay=no focus=true"
    run_flow android-focus-loss-toggle-on-again
    expect_state toggle-on-again "overlay=yes focus=true"
    run_flow android-focus-loss-disable
    expect_state after-disable "overlay=no focus=true"
    ;;
  ios)
    xcrun simctl terminate "${MAESTRO_DEVICE:-booted}" "$app_id" >/dev/null 2>&1 || true
    run_flow ios-hide-content-option-ignored
    ;;
  *)
    echo "unknown platform: $platform"
    exit 2
    ;;
esac

exit "$status"
