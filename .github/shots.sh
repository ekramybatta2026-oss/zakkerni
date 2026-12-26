adb install -g android/app/build/outputs/apk/full/debug/app-full-debug.apk
adb install android/app/build/outputs/apk/androidTest/full/debug/app-full-debug-androidTest.apk
mkdir -p shots
adb shell settings put secure location_mode 3
(for i in $(seq 1 200); do adb emu geo fix 46.5570 24.6330 >/dev/null; sleep 1; done) &
adb shell am instrument -w com.zakkerni.app.test/androidx.test.runner.AndroidJUnitRunner | tee shots/log.txt
adb pull /sdcard/Android/data/com.zakkerni.app/files/. shots/
