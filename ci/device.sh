#!/usr/bin/env bash
set -euo pipefail
pkg=io.github.navy2016.yisi
mkdir -p checks
adb install -r YiSi-Go.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell am instrument -w "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee checks/test.txt
adb logcat -d -s YiSi AndroidRuntime > checks/device.txt
adb shell run-as "$pkg" cat cache/engine.log > checks/engine.txt || true
if ! grep -q '^OK (' checks/test.txt; then
  for name in trial-01 trial-04 branch-guide-9 branch-guide-13 branch-guide-19; do
    if adb shell run-as "$pkg" test -f "files/$name-failure.png"; then
      adb exec-out run-as "$pkg" cat "files/$name-failure.png" > "checks/$name-failure.png"
    fi
  done
  tail -24 checks/test.txt | sed 's/^/::error::/'
  tail -8 checks/engine.txt | sed 's/^/::error::/'
  exit 1
fi
for name in portrait landscape trial-01 trial-04 branch-guide-9 branch-guide-13 branch-guide-19; do
  adb exec-out run-as "$pkg" cat "files/$name.png" > "checks/$name.png"
  file "checks/$name.png" | grep 'PNG image data'
done
grep 'visits .* ms' checks/device.txt | head -15 >> "$GITHUB_STEP_SUMMARY"
