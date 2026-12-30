mkdir -p shots; rm -f shots/*; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell service call alarm 3 s16 Asia/Riyadh
timeout 15 adb emu geo fix 46.59 24.65; timeout 15 adb emu sensor set acceleration 0:0:9.81
timeout 15 adb emu sensor status > shots/sensors.txt
timeout 40 adb shell am start -n com.zakkerni.app/.MainActivity --es go qibla; sleep 14; timeout 15 adb emu geo fix 46.59 24.65; sleep 6
q(){ for k in 1 2 3; do timeout 15 adb emu sensor set magnetic-field $2; timeout 15 adb emu sensor set acceleration $3; sleep 1; done; sleep 3; timeout 30 adb exec-out screencap -p > shots/q$1.png; }
q 1_flat_heading100 -32.60:-5.75:-28.37 0:0:9.81
q 2_flat_to_qibla 28.84:-16.25:-28.37 0:0:9.81
q 3_magnet 63.84:-1.25:1.63 0:0:9.81
q 4_raised45_qibla 28.84:-31.55:-8.57 0:6.93:6.93
timeout 20 adb logcat -d | grep -E "AndroidRuntime|FATAL|CONSOLE" | tail -40 > shots/log1.txt
# full-pages
alive(){ adb devices | grep -q "emulator.*device$"; }
for p in tools calendar mosques weather azkar home; do alive || break; timeout 20 adb shell am start -n com.zakkerni.app/.MainActivity --es go $p; sleep 7; timeout 30 adb exec-out screencap -p > shots/p_$p.png; done
alive || exit 0
timeout 20 adb shell wm size 1960x1960; timeout 20 adb shell wm density 320; sleep 3
A=com.zakkerni.app/.ShotActivity
i=0; for x in "" "--ez ago true"; do i=$((i+1)); timeout 20 adb shell am force-stop com.zakkerni.app; timeout 40 adb shell am start -n $A $x; sleep 6; timeout 30 adb exec-out screencap -p > shots/s$i.png; done
timeout 20 adb logcat -d | grep -E "SHOT|AndroidRuntime|FATAL|chromium.*CONSOLE" | tail -60 > shots/log.txt; ls -la shots
