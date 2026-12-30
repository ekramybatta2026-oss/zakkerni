V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending; sleep 15; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
timeout 40 adb shell am start -n com.zakkerni.app/.MainActivity --es go tasbih; sleep 14; cap tasbih
timeout 20 adb shell wm size 2360x2460; timeout 20 adb shell wm density 320; sleep 3
A=com.zakkerni.app/.ShotActivity
timeout 20 adb shell am force-stop com.zakkerni.app; timeout 40 adb shell am start -n $A; sleep 8; cap w1
timeout 20 adb shell am force-stop com.zakkerni.app; timeout 40 adb shell am start -n $A --ez ago true; sleep 8; cap w2
grep -E "AndroidRuntime|FATAL|app died|SHOT|RemoteViews" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
