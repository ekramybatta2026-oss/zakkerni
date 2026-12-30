V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending; sleep 15; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
A=com.zakkerni.app/.ShotActivity
adb push tone.mp3 /sdcard/Music/tone.mp3; adb shell content call --uri content://media --method scan_volume --arg external_primary; sleep 4; adb shell pm grant com.zakkerni.app android.permission.READ_EXTERNAL_STORAGE
adb shell mkdir -p /sdcard/Android/data/com.zakkerni.app/files; adb push cov.jpg /sdcard/Android/data/com.zakkerni.app/files/cov.jpg; adb push tone.mp3 /sdcard/Android/data/com.zakkerni.app/files/tone.mp3
adb shell am start -n $A --es call 1; sleep 16; adb shell am force-stop com.zakkerni.app
M=com.zakkerni.app/.MainActivity; adb shell cmd uimode night no; adb shell am start -n $M; sleep 26; cap t1
adb shell log -t SHOT STEP night-on; adb shell cmd uimode night yes; sleep 5; cap t2
adb shell log -t SHOT STEP background-night-off; adb shell input keyevent 3; sleep 2; adb shell cmd uimode night no; sleep 2; adb shell am start -n $M; sleep 5; cap t3
adb shell log -t SHOT STEP background-toggle-twice; adb shell input keyevent 3; sleep 1; adb shell cmd uimode night yes; sleep 1; adb shell cmd uimode night no; sleep 1; adb shell am start -n $M; sleep 4; cap t4
adb shell log -t SHOT STEP flicker; adb shell cmd uimode night yes; adb shell cmd uimode night no; sleep 4; cap t5
adb shell am start -n $M --es go player; sleep 5; cap t6
grep -E "AndroidRuntime|FATAL|app died|SHOT|RemoteViews" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
