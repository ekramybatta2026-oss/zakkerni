V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending; sleep 15; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
A=com.zakkerni.app/.ShotActivity
n=0; for a in purple,en night,ar orange,en green,en custom,en purple,en,x; do n=$((n+1)); adb shell am start -S -n $A --es abg $a; sleep 6; cap ad_$n; done
adb shell wm size 720x1280; adb shell wm density 320; sleep 4; adb shell am start -S -n $A --es abg purple,ar; sleep 7; cap ad_7
grep -E "AndroidRuntime|FATAL|app died|SHOT|Zakkironi|RemoteViews" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
