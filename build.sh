#!/bin/sh
# Construit Googlemapfinder.apk (Debian/Ubuntu : aapt zipalign apksigner dalvik-exchange android-sdk-platform-23)
set -eu
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/classes
javac -nowarn --release 8 -encoding UTF-8 -cp "$JAR" -d build/classes src/com/marceau/mapfinder/*.java
dalvik-exchange --dex --output=build/classes.dex build/classes
aapt package -f -M AndroidManifest.xml -S res -I "$JAR" --min-sdk-version 24 --target-sdk-version 34 \
    --version-code 4 --version-name 1.3 -F build/unsigned.apk
(cd build && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
    -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Googlemapfinder
apksigner sign --ks debug.keystore --ks-pass pass:android --out Googlemapfinder.apk build/aligned.apk
apksigner verify Googlemapfinder.apk
