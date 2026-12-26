# Runs in the emulator: first start with no internet, back button, restart, then online.
set -x
P=io.github.amith153.jrfphysics; mkdir -p out
shot(){ adb exec-out screencap -p > out/$1.png; adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb pull /sdcard/u.xml out/$1.xml >/dev/null; }
has(){ grep -q "$2" out/$1.xml && echo "PASS $1: $2" | tee -a out/result.txt || { echo "FAIL $1: $2" | tee -a out/result.txt; BAD=1; }; }
tap(){ B=$(grep -oP "text=\"$2\"[^>]*?bounds=\"\K[^\"]+" out/$1.xml | tail -1); [ -n "$B" ] || { echo "FAIL $1: no button $2" | tee -a out/result.txt; BAD=1; return; }; set -- $(echo "$B" | tr '][,' '   '); adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); }
# the emulator's own launcher often freezes; its pop-up would cover the app
adb shell settings put global hide_error_dialogs 1; sleep 20; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
adb install jrf-physics.apk
adb shell cmd connectivity airplane-mode enable; sleep 6
adb shell am start -W -n $P/.MainActivity; sleep 15; shot 1-offline-first-start; has 1-offline-first-start "3,279 questions"
tap 1-offline-first-start Notes; sleep 6; shot 2-offline-notes; has 2-offline-notes "Quantum Mechanics"
tap 2-offline-notes Practice; sleep 7; shot 3-offline-practice; has 3-offline-practice "Check answer"
adb shell input keyevent BACK; sleep 3; shot 4-back; has 4-back "Get your study plan"
adb shell cmd connectivity airplane-mode disable; sleep 20
adb logcat -d | grep -E "FATAL EXCEPTION|ANR in $P" && BAD=1; adb logcat -c; adb shell am force-stop $P; sleep 3; adb shell am start -W -n $P/.MainActivity; sleep 25; shot 5-online; has 5-online "Today"
adb logcat -d | grep -E "FATAL EXCEPTION|ANR in $P|Process $P .*has died" > out/crash.txt && BAD=1
adb logcat -d | grep -iE 'chromium|ActivityTaskManager.*jrf' | tail -60 > out/log.txt
cat out/result.txt; exit ${BAD:-0}
