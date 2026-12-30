V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending
sleep 25; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
timeout 40 adb shell am start -n com.zakkerni.app/.MainActivity; sleep 14; cap home1; sleep 5; cap home2
for p in adhan player weather home azkar; do timeout 20 adb shell am start -n com.zakkerni.app/.MainActivity --es go $p; sleep 6; cap $p; done
timeout 20 adb shell wm size 1960x1960; timeout 20 adb shell wm density 320; sleep 3
timeout 20 adb shell am force-stop com.zakkerni.app; timeout 40 adb shell am start -n com.zakkerni.app/.ShotActivity; sleep 8; cap widgets
grep -E "AndroidRuntime|FATAL|app died|has died|zakkerni|chromium" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
