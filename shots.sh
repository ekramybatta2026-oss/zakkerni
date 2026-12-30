V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending; sleep 15; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
timeout 40 adb shell am start -n com.zakkerni.app/.MainActivity --es go tasbih; sleep 14; cap tasbih
A=com.zakkerni.app/.ShotActivity
timeout 20 adb shell am force-stop com.zakkerni.app; timeout 40 adb shell am start -n $A; sleep 8; adb pull /sdcard/Android/data/com.zakkerni.app/files/w1.png $O/w1.png
timeout 20 adb shell am force-stop com.zakkerni.app; timeout 40 adb shell am start -n $A --es p2 1; sleep 8; adb pull /sdcard/Android/data/com.zakkerni.app/files/w2.png $O/w2.png
grep -E "AndroidRuntime|FATAL|app died|SHOT|RemoteViews" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
