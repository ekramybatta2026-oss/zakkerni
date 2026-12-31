SDK="${ANDROID_HOME:-/usr/local/lib/android/sdk}"; BT=$SDK/build-tools/36.0.0; J=$SDK/platforms/android-36/android.jar; cd fake
mkdir -p c; javac -source 8 -target 8 -cp $J -d c R.java; $BT/d8 --lib $J --min-api 26 --output . c/fake/R.class
keytool -genkeypair -keystore k.jks -storepass 123456 -keypass 123456 -alias a -dname CN=x -keyalg RSA -validity 999
for P in "org.telegram.messenger FakeTG" "com.fake.chat FakeWA"; do set -- $P
cat > AndroidManifest.xml <<M
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$1"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="33"/><application android:label="$2"><activity android:name="fake.R" android:exported="true"><intent-filter><action android:name="android.intent.action.SEND_MULTIPLE"/><category android:name="android.intent.category.DEFAULT"/><data android:mimeType="*/*"/></intent-filter></activity></application></manifest>
M
$BT/aapt2 link -I $J --manifest AndroidManifest.xml -o $2.u.apk; zip -qj $2.u.apk classes.dex; $BT/zipalign -f 4 $2.u.apk $2.apk; $BT/apksigner sign --ks k.jks --ks-pass pass:123456 $2.apk; done; ls
