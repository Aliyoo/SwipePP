#!/usr/bin/env bash
# Dedicated CI emulator only. Uses the bundled demo archive; never touches a user's library.
set -uo pipefail
adb="${ANDROID_HOME:?}/platform-tools/adb"
app=com.aistudio.flipyear.xkqmvz.deco
runner="$app.test/androidx.test.runner.AndroidJUnitRunner"
out=emulator-ci/editorial
mkdir -p "$out"
test "${GITHUB_ACTIONS:-false}" = true || exit 1
test "${ANDROID_SERIAL:-}" = emulator-5554 || exit 1
app_apk=$(find app/build/outputs/apk/debug -maxdepth 1 -name app-x86_64-debug.apk -print -quit)
test_apk=$(find app/build/outputs/apk/androidTest/debug -maxdepth 1 -name '*.apk' -print -quit)
test -s "$app_apk" && test -s "$test_apk" || exit 1
"$adb" install -t -r "$app_apk"
"$adb" install -t -r "$test_apk"
"$adb" shell wm size 1080x2340
"$adb" shell wm density 420
printf 'result,profile,case\n' > "$out/results.csv"

instrument() { # profile class#method font night
  local profile="$1" ref="$2" font="$3" night="$4" log
  log="$out/$profile/${ref//[#.]/_}.txt"
  mkdir -p "$out/$profile"
  "$adb" shell settings put system font_scale "$font" </dev/null
  "$adb" shell cmd uimode night "$night" </dev/null
  "$adb" shell input keyevent KEYCODE_WAKEUP </dev/null
  "$adb" shell wm dismiss-keyguard >/dev/null 2>&1 </dev/null || true
  "$adb" shell pm clear --user 0 "$app" </dev/null >/dev/null
  if timeout 240 "$adb" shell am instrument -w -r -e class "com.example.$ref" \
      -e expectedFontScale "$font" -e expectedNight "$night" -e disposableAuditEmulator true \
      "$runner" < /dev/null > "$log" 2>&1 &&
     grep -Eq 'OK \(1 test\)' "$log" && ! grep -Eq 'INSTRUMENTATION_STATUS_CODE: -[34]' "$log"; then
    printf 'PASS,%s,%s\n' "$profile" "$ref" >> "$out/results.csv"
  else
    printf 'FAIL,%s,%s\n' "$profile" "$ref" >> "$out/results.csv"
    grep -m3 -E 'Exception|Error|expected' "$log" | sed 's/^/    /' >> "$out/failures.txt" || true
    grep -m4 -E 'at com\.example\.' "$log" | sed 's/^/      /' >> "$out/failures.txt" || true
    printf '  ^ %s %s\n' "$profile" "$ref" >> "$out/failures.txt"
  fi
}

pull_tour() { # profile
  local profile="$1" f
  mkdir -p "$out/$profile/tour"
  while IFS= read -r f; do
    [[ "$f" =~ ^[a-z0-9-]+\.(png|txt)$ ]] || continue
    "$adb" exec-out run-as "$app" cat "files/editorial-tour/$f" > "$out/$profile/tour/$f"
  done < <("$adb" shell run-as "$app" ls files/editorial-tour 2>/dev/null | tr -d '\r' || true)
}

# 1) The walkthrough, light and dark.
for profile in light dark; do
  night=no; [ "$profile" = dark ] && night=yes
  instrument "$profile" EditorialTourDeviceTest#walkThroughTheEditorialRedesign 1.0 "$night"
  pull_tour "$profile"
done

# 2) Existing device tests for screens the redesign touched, one method per fresh app.
for cls in CleanerActionRemediationDeviceTest IssueMonthCleanupDeviceTest DesignRemediationDeviceTest \
           VaultReviewRemediationDeviceTest VideoLightboxDeviceTest MapMetadataRemediationDeviceTest; do
  file="app/src/androidTest/java/com/example/$cls.kt"
  [ -f "$file" ] || continue
  # Method names that follow @Test; skip the two that need a permission revoke between processes.
  while IFS= read -r method; do
    case "$method" in gallerySeedBeforePermissionRevoke|galleryShowsNoAccessAfterRealPermissionRevoke) continue ;; esac
    instrument light "$cls#$method" 1.0 no
  done < <(python3 - "$file" <<'PY'
import re, sys
src = open(sys.argv[1], encoding="utf-8").read()
for m in re.finditer(r'@Test(?:\([^)]*\))?\s+(?:@\w+(?:\([^)]*\))?\s+)*fun\s+`?([A-Za-z0-9_]+)`?\s*\(', src):
    print(m.group(1))
PY
)
done

"$adb" shell settings put system font_scale 1.0
"$adb" shell cmd uimode night no
echo "==== editorial emulator results ===="
cat "$out/results.csv"
[ -f "$out/failures.txt" ] && { echo "==== failure excerpts ===="; cat "$out/failures.txt"; }
for p in light dark; do
  [ -f "$out/$p/tour/results.txt" ] && { echo "==== tour steps ($p) ===="; cat "$out/$p/tour/results.txt"; }
done

# Small JPEG copies in the log, so the run can be read without downloading the artifact.
python3 -m pip install --quiet pillow >/dev/null 2>&1 || true
python3 - "$out" <<'PY'
import base64, io, sys
from pathlib import Path
try:
    from PIL import Image
except Exception:
    sys.exit(0)
root = Path(sys.argv[1])
for png in sorted(root.glob("*/tour/*.png")):
    img = Image.open(png).convert("RGB")
    img.thumbnail((432, 936))
    buf = io.BytesIO(); img.save(buf, "JPEG", quality=72, optimize=True)
    data = base64.b64encode(buf.getvalue()).decode()
    name = f"{png.parent.parent.name}-{png.stem}"
    chunks = [data[i:i + 6000] for i in range(0, len(data), 6000)]
    for i, c in enumerate(chunks):
        print(f"@@SHOT {name} {i} {len(chunks)} {c}")
PY
! grep -q '^FAIL' "$out/results.csv"
