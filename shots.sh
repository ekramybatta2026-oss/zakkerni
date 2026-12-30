V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending; sleep 15; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
A=com.zakkerni.app/.ShotActivity
timeout 20 adb shell am force-stop com.zakkerni.app; timeout 40 adb shell am start -n $A; sleep 8; adb pull /sdcard/Android/data/com.zakkerni.app/files/w1.png $O/w1.png
timeout 20 adb shell am force-stop com.zakkerni.app; timeout 40 adb shell am start -n $A --es p2 1; sleep 8; adb pull /sdcard/Android/data/com.zakkerni.app/files/w2.png $O/w2.png
M=com.zakkerni.app/.MainActivity
for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k 4; done; adb shell settings put system accelerometer_rotation 0
timeout 20 adb shell am force-stop com.zakkerni.app; timeout 40 adb shell am start -n $M; sleep 30
(adb shell screenrecord --time-limit 30 --bit-rate 6000000 /sdcard/m.mp4 &) ; sleep 3; adb shell am start -n $M --es go kahf; sleep 10; adb shell am start -n $M --es go player; sleep 18; adb pull /sdcard/m.mp4 $O/m.mp4; cap after
for i in 1 2 3; do timeout 20 adb shell am broadcast -n com.zakkerni.app/.SmartTasbih -a com.zakkerni.app.TASBIH --es do tap; sleep 1; done; sleep 2
adb shell am start -n $M --es go tasbih; sleep 5; cap tasbih
grep -E "AndroidRuntime|FATAL|app died|SHOT|RemoteViews" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
