adb install -g android/app/build/outputs/apk/full/debug/app-full-debug.apk
adb install android/app/build/outputs/apk/androidTest/full/debug/app-full-debug-androidTest.apk
adb shell appops set com.zakkerni.app SYSTEM_ALERT_WINDOW allow
mkdir -p shots
adb shell am instrument -w com.zakkerni.app.test/androidx.test.runner.AndroidJUnitRunner | tee shots/log.txt
adb pull /sdcard/Android/data/com.zakkerni.app/files/. shots/
ls shots
