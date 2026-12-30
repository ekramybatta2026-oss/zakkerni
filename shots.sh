mkdir -p shots; adb install -r android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put global time_12_24 12; adb shell service call alarm 3 s16 Asia/Riyadh
adb shell wm size 2200x1700; adb shell wm density 320; adb shell settings put system user_rotation 0; sleep 3
A=com.zakkerni.app/.ShotActivity
adb logcat -c
i=0; for x in "" "--ez ago true" "--ez eng true" "--ez ar true"; do i=$((i+1)); adb shell am force-stop com.zakkerni.app; adb shell am start -W -n $A $x; sleep 6; adb exec-out screencap -p > shots/s$i.png; done
adb logcat -d | grep -E "SHOT|AndroidRuntime|FATAL|Font" | tail -60 > shots/log.txt; ls -la shots
