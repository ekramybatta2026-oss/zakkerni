V=$1; mkdir -p shots/$V; O=shots/$V; adb install -r -g android/app/build/outputs/apk/full/debug/*.apk
adb shell settings put secure immersive_mode_confirmations confirmed; timeout 20 adb shell service call alarm 3 s16 Asia/Riyadh
timeout 20 adb shell pm disable-user --user 0 com.android.vending; sleep 15; (adb logcat -v time > $O/live.txt 2>&1 &)
cap(){ adb devices | grep -q "emulator.*device$" || { echo "$1 emulator gone" >> $O/top.txt; return; }; timeout 30 adb exec-out screencap -p > $O/$1.png; }
A=com.zakkerni.app/.ShotActivity
adb push tone.mp3 /sdcard/Music/tone.mp3; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/tone.mp3; adb shell content call --uri content://media --method scan_volume --arg external_primary; sleep 5
adb shell pm grant com.zakkerni.app android.permission.READ_EXTERNAL_STORAGE
adb shell am start -n $A --es call 1; sleep 8; adb shell log -t SHOT STEP home; adb shell input keyevent 3; sleep 4
adb shell log -t SHOT STEP ring; adb emu gsm call 5551234; sleep 7; adb shell log -t SHOT STEP answer; adb emu gsm accept 5551234; sleep 12; adb shell log -t SHOT STEP hangup; adb emu gsm cancel 5551234; sleep 8
adb shell log -t SHOT STEP missed-call; adb emu gsm call 5551234; sleep 6; adb emu gsm cancel 5551234; sleep 7
adb shell log -t SHOT STEP user-pause; adb shell cmd media_session dispatch pause; sleep 3; adb shell log -t SHOT STEP call-while-paused; adb emu gsm call 5551234; sleep 5; adb emu gsm cancel 5551234; sleep 7
grep -E "AndroidRuntime|FATAL|app died|SHOT|RemoteViews" $O/live.txt | tail -200 > $O/log.txt; rm $O/live.txt
