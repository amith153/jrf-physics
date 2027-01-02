# Runs in the emulator: first start with no internet, notes, questions, back button, then a restart online.
P=io.github.amith153.jrfphysics; mkdir -p out; BAD=0
say(){ echo "$1" | tee -a out/result.txt; }
front(){ adb shell dumpsys activity activities | grep -E 'ResumedActivity' | grep -q $P; }
open(){ adb shell am start -W -n $P/.MainActivity >/dev/null; }
dump(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml out/$1.xml >/dev/null 2>&1; }
# waits up to a minute for a text to be on screen; the page's text appears only after the first reading
want(){ for i in $(seq 1 15); do dump $1; if grep -qF "$2" out/$1.xml; then adb exec-out screencap -p > out/$1.png; say "PASS $1: $2"; return; fi; front || open; sleep 3; done; adb exec-out screencap -p > out/$1.png; say "FAIL $1: $2"; BAD=1; }
tap(){ B=$(grep -oP "text=\"$2\"[^>]*?bounds=\"\K[^\"]+" out/$1.xml | tail -1); if [ -z "$B" ]; then say "FAIL $1: no button $2"; BAD=1; return; fi; set -- $(echo "$B" | tr '][,' '   '); adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 2; }
adb wait-for-device; adb install jrf-physics.apk; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell settings put global hide_error_dialogs 1
adb shell cmd connectivity airplane-mode enable; sleep 8
adb shell ping -c1 -W2 8.8.8.8 >/dev/null 2>&1 && { say "FAIL still online"; BAD=1; }
count(){ grep -oP "app with \K[\d,]+(?= past questions)" | head -1; }   # the number of questions a page announces
HERE=$(count < index.html); LIVE=$(curl -sL https://amith153.github.io/jrf-physics/ | count); say "here $HERE, live ${LIVE:-unknown}"
open; want 1-offline-first-start "${HERE:-no number} questions"
tap 1-offline-first-start Notes; want 2-offline-notes "Quantum Mechanics"
tap 2-offline-notes Practice; want 3-offline-practice "Check answer"
adb shell input keyevent KEYCODE_BACK; sleep 2; want 4-back "Get your study plan"
front && say "PASS back button stays in the app"
adb logcat -d > out/all1.log
adb shell cmd connectivity airplane-mode disable; sleep 20
adb shell am force-stop $P; sleep 2; open; want 5-online "${LIVE:-no number} questions"   # the live site is still the version before this one
# alerts: opened as a tapped notification opens them, switched on, a real notification and a scheduled check
# (packed: the live site may still be the version before this one)
adb shell pm clear $P; adb shell pm grant $P android.permission.POST_NOTIFICATIONS; sleep 2
adb shell am start -W -n $P/.MainActivity --es page alerts --ez packed true >/dev/null; want 6-alerts "BARC"
tap 6-alerts "Turn on"; want 7-alerts-on "Notifications are on"; sleep 4
if adb shell dumpsys notification --noredact | grep -q "Exam alerts are on"; then say "PASS notification shown"; else say "FAIL no notification"; BAD=1; fi
if adb shell dumpsys jobscheduler | grep -q "$P/.AlertJob"; then say "PASS background check scheduled"; else say "FAIL no background check"; BAD=1; fi
adb shell cmd statusbar expand-notifications; sleep 3; adb exec-out screencap -p > out/8-notification.png; adb shell cmd statusbar collapse
# an old version: told about the new one, then updates itself with one tap, from the live site
BUILD=$(curl -sL https://amith153.github.io/jrf-physics/app.json | grep -oP '"build":\K\d+')
adb uninstall $P; adb install old.apk; adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb shell appops set $P REQUEST_INSTALL_PACKAGES allow
adb shell am start -W -n $P/.MainActivity --ez packed true >/dev/null; want 9-new-version "Update now"
if [ "$(curl -sL -o /dev/null -w '%{http_code}' https://amith153.github.io/jrf-physics/news.json)" = 200 ]; then
  adb shell cmd jobscheduler run -f $P 3; sleep 8
  if adb shell dumpsys notification --noredact | grep -q "New version of JRF Physics"; then say "PASS notification about the new version"; else say "FAIL no notification about the new version"; BAD=1; fi
  adb shell cmd statusbar expand-notifications; sleep 3; adb exec-out screencap -p > out/10-version-note.png; adb shell cmd statusbar collapse; sleep 2
else say "SKIP notification about the new version: news.json is not online yet"; fi
dump 9-new-version; tap 9-new-version "Update now"; sleep 3; adb exec-out screencap -p > out/11-downloading.png
for i in $(seq 1 30); do V=$(adb shell dumpsys package $P | grep -oP 'versionCode=\K\d+' | head -1); [ "$V" = "$BUILD" ] && break; dump 12-confirm; if grep -qE 'text="(Update|UPDATE)"' out/12-confirm.xml; then adb exec-out screencap -p > out/12-confirm.png; tap 12-confirm "(?i:update)"; fi; sleep 3; done
if [ -n "$BUILD" ] && [ "$V" = "$BUILD" ]; then say "PASS updated itself to build $V"; else say "FAIL still build $V, wanted $BUILD"; BAD=1; fi
open; want 13-after-update "questions"
adb logcat -d > out/all2.log
# only our own app counts: the tool that reads the screen sometimes crashes by itself (thread UiAutomation)
grep -hA3 "FATAL EXCEPTION" out/all1.log out/all2.log > out/all-crashes.txt
if grep -hE "AndroidRuntime: Process: $P|ANR in $P|>>> $P" out/all1.log out/all2.log > out/crash.txt; then say "FAIL crash or freeze"; BAD=1; else say "PASS no crash"; fi
rm -f out/all1.log out/all2.log; echo ------; cat out/result.txt; exit $BAD
