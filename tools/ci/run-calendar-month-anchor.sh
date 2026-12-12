#!/usr/bin/env bash
# Dedicated CI emulator only. This never reads or changes a user's library.
set -euo pipefail
adb="${ANDROID_HOME:?}/platform-tools/adb"
app=com.aistudio.flipyear.xkqmvz.deco
runner="$app.test/androidx.test.runner.AndroidJUnitRunner"
report_dir=emulator-ci/calendar-month
test "${GITHUB_ACTIONS:-false}" = true
test "${ANDROID_SERIAL:-}" = emulator-5554
test "$("$adb" shell getprop ro.build.version.sdk | tr -d '\r')" = 34
test "$("$adb" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ||
  test "$("$adb" shell getprop ro.boot.qemu | tr -d '\r')" = 1
app_apk=$(find app/build/outputs/apk/debug -maxdepth 1 -name app-x86_64-debug.apk -print -quit)
test_apk=$(find app/build/outputs/apk/androidTest/debug -maxdepth 1 -name '*.apk' -print -quit)
test -s "$app_apk" && test -s "$test_apk"
"$adb" install -t "$app_apk"
"$adb" install -t "$test_apk"
"$adb" shell wm size 1080x2340
"$adb" shell wm density 420
mkdir -p "$report_dir"
anim_before="$("$adb" shell settings get global animator_duration_scale | tr -d '\r')"
cleanup() {
  "$adb" shell settings put system font_scale 1.0
  "$adb" shell cmd uimode night no
  if [ "$anim_before" = null ]; then "$adb" shell settings delete global animator_duration_scale
  else "$adb" shell settings put global animator_duration_scale "$anim_before"; fi
  "$adb" uninstall "$app.test" || true
  "$adb" uninstall "$app" || true
}
trap cleanup EXIT
printf 'result,profile,case\n' > "$report_dir/results.csv"
failed=0
run_case() {
  local profile="$1" method="$2" font="$3" night="$4" animations="$5" shot
  local report="$report_dir/$profile/$method"
  mkdir -p "$report"
  "$adb" shell settings put system font_scale "$font"
  "$adb" shell cmd uimode night "$night"
  "$adb" shell settings put global animator_duration_scale "$animations"
  "$adb" shell pm clear --user 0 "$app" | grep -Fx Success
  if timeout 155 "$adb" shell am instrument -w -r -e class "com.example.CalendarMonthCleanupDeviceTest#$method"     -e expectedFontScale "$font" -e expectedNight "$night" "$runner" | tee "$report/instrumentation.txt" &&
    grep -Eq 'OK \(1 test\)' "$report/instrumentation.txt" &&
    ! grep -Eq 'INSTRUMENTATION_STATUS_CODE: -[34]' "$report/instrumentation.txt"; then
    printf 'PASS,%s,%s\n' "$profile" "$method" >> "$report_dir/results.csv"
  else
    printf 'FAIL,%s,%s\n' "$profile" "$method" >> "$report_dir/results.csv"
    failed=1
  fi
  while IFS= read -r shot; do
    [[ "$shot" =~ ^[a-z0-9-]+\.png$ ]] || continue
    "$adb" exec-out run-as "$app" cat "files/calendar-month-validation/$shot" > "$report/$shot"
  done < <("$adb" shell run-as "$app" ls files/calendar-month-validation 2>/dev/null | tr -d '\r' || true)
}
method=tappingADatePositionsAnUnfilteredMonthAndNoScopeDrawer
run_case light-standard "$method" 1.0 no 1
run_case light-large "$method" 1.5 no 1
run_case dark-large "$method" 1.5 yes 1
run_case light-no-animation "$method" 1.0 no 0
run_case dark-large reviewedMonthDayShowsInlineNoticeWithoutRestarting 1.5 yes 1
cases=5
shots=9
if [ "${GITHUB_HEAD_REF:-}" = review/editorial-caption-loop-20261212 ]; then
  method=captionReviewReturnsToTheLastPhotoAndRestoresUndoAcrossVisits
  run_case light-standard "$method" 1.0 no 1
  run_case light-large "$method" 1.5 no 1
  run_case dark-large "$method" 1.5 yes 1
  run_case light-no-animation "$method" 1.0 no 0
  cases=9
  # Four reader profiles each capture the additional settled actions drawer.
  shots=25
fi
cat "$report_dir/results.csv"
test "$failed" = 0
test "$(grep -c '^PASS,' "$report_dir/results.csv")" -eq "$cases"
test "$(find "$report_dir" -name '*.png' | wc -l)" -eq "$shots"
