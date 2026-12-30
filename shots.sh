mkdir -p shots; rm -f shots/*; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell service call alarm 3 s16 Asia/Riyadh
timeout 15 adb emu geo fix 46.59 24.65; timeout 15 adb emu sensor set acceleration 0:0:9.81
pkill -f nothing; (adb logcat -v time > shots/live.txt 2>&1 &) 
cap(){ adb devices | grep -q "emulator.*device$" || return; timeout 30 adb exec-out screencap -p > shots/$1.png; timeout 10 adb shell dumpsys activity activities | grep -m1 topResumed >> shots/top.txt; }
timeout 40 adb shell am start -n com.zakkerni.app/.MainActivity --es go qibla; sleep 15; cap p1_qibla
for p in tools azkar tools adhan; do timeout 20 adb shell am start -n com.zakkerni.app/.MainActivity --es go $p; for k in 1 2 3; do sleep 3; cap p2_${p}_$k; done; done
timeout 20 adb shell am force-stop com.zakkerni.app; free -m > shots/mem.txt
timeout 40 adb shell am start -n com.zakkerni.app/.MainActivity --es go home; for k in 1 2 3 4 5; do sleep 3; cap p3_home_$k; done
A=com.zakkerni.app/.ShotActivity
timeout 20 adb shell wm size 1960x1960; timeout 20 adb shell wm density 320; sleep 3
timeout 20 adb shell am force-stop com.zakkerni.app; timeout 40 adb shell am start -n $A; sleep 8; cap s1
free -m >> shots/mem.txt; dmesg 2>/dev/null | tail -5 >> shots/mem.txt; grep -vE "GnssLoc|FontLog" shots/live.txt | grep -E " [EF]/|AndroidRuntime|ActivityTaskManager|ActivityManager|zakkerni|chromium|lowmem|SHOT" | tail -400 > shots/log.txt; rm shots/live.txt
