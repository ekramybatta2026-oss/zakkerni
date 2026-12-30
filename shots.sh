V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending; sleep 15; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
A=com.zakkerni.app/.ShotActivity
adb shell wm size 640x1280; adb shell wm density 250; adb shell appops set com.zakkerni.app SYSTEM_ALERT_WINDOW allow; sleep 4
for m in yes no; do adb shell cmd uimode night $m; sleep 3; adb shell am force-stop com.zakkerni.app; adb shell am start -n $A --es ban 1; sleep 4; for k in 1 2 3; do cap ban_${m}_$k; done; done
adb shell am force-stop com.zakkerni.app; adb shell am start -n $A --es ban 1 --es eng 1; sleep 4; cap ban_en
adb shell input tap 320 155; sleep 1; cap ban_stopped
adb shell wm density 360; sleep 3; adb shell am force-stop com.zakkerni.app; adb shell am start -n $A --es ban 1; sleep 4; cap ban_narrow
grep -E "AndroidRuntime|FATAL|app died|SHOT|Zakkironi|RemoteViews" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
