# Runs in the emulator: first start with no internet, notes, questions, back button, then a restart online.
P=io.github.amith153.jrfphysics; mkdir -p out; BAD=0
say(){ echo "$1" | tee -a out/result.txt; }
front(){ adb shell dumpsys activity activities | grep -E 'ResumedActivity' | grep -q $P; }
open(){ adb shell am start -W -n $P/.MainActivity >/dev/null; }
dump(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml out/$1.xml >/dev/null 2>&1; }
# waits up to a minute for a text to be on screen; the page's text appears only after the first reading
want(){ for i in $(seq 1 15); do dump $1; if grep -qF "$2" out/$1.xml; then adb exec-out screencap -p > out/$1.png; say "PASS $1: $2"; return; fi; front || open; sleep 3; done; adb exec-out screencap -p > out/$1.png; say "FAIL $1: $2"; BAD=1; }
tap(){ B=$(grep -oP "text=\"$2\"[^>]*?bounds=\"\K[^\"]+" out/$1.xml | tail -1); if [ -z "$B" ]; then say "FAIL $1: no button $2"; BAD=1; return; fi; set -- $(echo "$B" | tr '][,' '   '); adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 2; }
adb wait-for-device; adb install jrf-physics.apk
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
adb logcat -d > out/all2.log
if grep -hE "FATAL EXCEPTION|ANR in $P" out/all1.log out/all2.log > out/crash.txt; then say "FAIL crash or freeze"; BAD=1; else say "PASS no crash"; fi
rm -f out/all1.log out/all2.log; echo ------; cat out/result.txt; exit $BAD
