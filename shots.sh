V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending; sleep 15; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
A=com.zakkerni.app/.ShotActivity
adb shell wm size 640x1280; adb shell wm density 250; sleep 5
adb shell am start -n com.zakkerni.app/.MainActivity; sleep 28; cap home
adb shell settings put global window_animation_scale 1; adb shell settings put global transition_animation_scale 1; adb shell settings put global animator_duration_scale 5
rec(){ adb shell screenrecord --time-limit $2 --bit-rate 12000000 /sdcard/$1.mp4 & sleep 2; }
rec slow 24; adb shell input tap 320 1060; sleep 9; cap in; adb shell input keyevent 4; sleep 9; cap out; wait; adb pull /sdcard/slow.mp4 $O/slow.mp4
adb shell settings put global animator_duration_scale 1
rec fast 14; adb shell input tap 320 1060; sleep 5; adb shell input keyevent 4; sleep 5; wait; adb pull /sdcard/fast.mp4 $O/fast.mp4
adb shell input tap 320 1060; sleep 0.45; adb shell input keyevent 4; sleep 4; cap quick
grep -E "AndroidRuntime|FATAL|app died|SHOT|Zakkironi|RemoteViews" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
