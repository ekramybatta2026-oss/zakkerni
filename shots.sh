V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending; sleep 15; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
A=com.zakkerni.app/.ShotActivity
bash fake/mk.sh > $O/mk.txt 2>&1; adb install fake/FakeTG.apk; adb install fake/FakeWA.apk
tap(){ adb shell uiautomator dump /sdcard/u.xml; adb shell cat /sdcard/u.xml > $O/$1.xml; python3 - $1 $O/$1.xml <<'P' > /tmp/xy
import re,sys
m=re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%sys.argv[1],open(sys.argv[2]).read())
print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2-20) if m else print('')
P
adb shell input tap $(cat /tmp/xy); }
for n in FakeWA FakeTG; do adb shell am start -S -n $A --es shr 1; sleep 7; adb shell input swipe 300 1500 300 300 200; sleep 2; cap ch_$n; tap $n; sleep 4; done
grep -E "AndroidRuntime|FATAL|app died|SHOT|Zakkironi|RemoteViews" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
