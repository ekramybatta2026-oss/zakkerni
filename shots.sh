V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending; sleep 15; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
A=com.zakkerni.app/.ShotActivity
for x in 1 2; do adb shell am force-stop com.zakkerni.app; if [ $x = 2 ]; then E="--es p2 1"; else E=""; fi; adb shell am start -n $A $E; sleep 9; adb pull /sdcard/Android/data/com.zakkerni.app/files/w$x.png $O/w$x.png; done
adb shell appops set com.zakkerni.app SYSTEM_ALERT_WINDOW allow; adb shell wm size 640x1024; adb shell wm density 128; sleep 4; adb shell am force-stop com.zakkerni.app; adb shell am start -n $A --es ban 1; sleep 4; cap ban_tab
adb shell wm size 640x1280; adb shell wm density 320; sleep 4; adb shell am force-stop com.zakkerni.app; adb shell am start -n $A --es ban 1; sleep 4; cap ban_small
grep -E "AndroidRuntime|FATAL|app died|SHOT|Zakkironi|RemoteViews" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
