#!/usr/bin/env bash
# This driver clears the application only on the disposable CI emulator.
set -euo pipefail
adb="${ANDROID_HOME:?}/platform-tools/adb"
apk_package=com.aistudio.flipyear.xkqmvz.deco
test_package="$apk_package.test"
report_dir=emulator-ci/footprint-flow
test "${GITHUB_ACTIONS:-false}" = true
test "${ANDROID_SERIAL:-}" = emulator-5554
test "$("$adb" shell getprop ro.build.version.sdk | tr -d '\r')" = 34
test "$("$adb" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ||
  test "$("$adb" shell getprop ro.boot.qemu | tr -d '\r')" = 1
mkdir -p "$report_dir"
anim_before="$("$adb" shell settings get global animator_duration_scale | tr -d '\r')"
cleanup() {
  "$adb" shell settings put system font_scale 1.0
  "$adb" shell cmd uimode night no
  if [ "$anim_before" = null ]; then
    "$adb" shell settings delete global animator_duration_scale
  else
    "$adb" shell settings put global animator_duration_scale "$anim_before"
  fi
}
trap cleanup EXIT
"$adb" shell wm size 1080x2340
"$adb" shell wm density 420
printf 'result,profile,case\n' > "$report_dir/results.csv"
failed=0
run_case() {
  local profile="$1" method="$2" font="$3" night="$4" animations="$5"
  local report="$report_dir/$profile/$method" shot
  mkdir -p "$report"
  "$adb" shell settings put system font_scale "$font"
  "$adb" shell cmd uimode night "$night"
  "$adb" shell settings put global animator_duration_scale "$animations"
  "$adb" shell pm clear --user 0 "$apk_package" | grep -Fx Success
  if timeout 170 "$adb" shell am instrument -w -r       -e class "com.example.MapMetadataRemediationDeviceTest#$method"       -e expectedFontScale "$font" -e expectedNight "$night"       "$test_package/androidx.test.runner.AndroidJUnitRunner" | tee "$report/instrumentation.txt" &&
      grep -Eq 'OK \(1 test\)' "$report/instrumentation.txt" &&
      ! grep -Eq 'INSTRUMENTATION_STATUS_CODE: -[34]' "$report/instrumentation.txt"; then
    printf 'PASS,%s,%s\n' "$profile" "$method" >> "$report_dir/results.csv"
  else
    printf 'FAIL,%s,%s\n' "$profile" "$method" >> "$report_dir/results.csv"
    failed=1
  fi
  while IFS= read -r shot; do
    [[ "$shot" =~ ^[a-z0-9-]+\.png$ ]] || continue
    "$adb" exec-out run-as "$apk_package" cat "files/vault-review-validation/$shot" > "$report/$shot"
  done < <("$adb" shell run-as "$apk_package" ls files/vault-review-validation 2>/dev/null | tr -d '\r' || true)
}
path=stackedPhotoPinsOpenAllMembersAndReturnToTheSameMap
run_case light-standard "$path" 1.0 no 1
run_case light-large "$path" 1.5 no 1
run_case dark-large "$path" 1.5 yes 1
run_case light-no-animation "$path" 1.0 no 0
run_case dark-large fitAllKeepsCompletePinCardsInsideVectorMap 1.5 yes 1
cat "$report_dir/results.csv"
test "$failed" = 0
test "$(grep -c '^PASS,' "$report_dir/results.csv")" -eq 5
test "$(find "$report_dir" -name '*.png' | wc -l)" -eq 21
