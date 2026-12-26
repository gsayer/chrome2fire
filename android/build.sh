#!/bin/bash
set -eu
cd "$(dirname "$0")"
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
sdk="$HOME/Library/Android/sdk"
tools="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-28/android.jar"
rm -rf build/classes
mkdir -p build/classes build/assets/extension
if [[ $# -eq 0 ]]; then
    bash ../scripts/package-extension.sh
    archive="../dist/Chrome2Fire-$(node -p 'require("../extension/manifest.json").version').zip"
else
    archive="$1"
fi
unzip -tq "$archive"
rm -f build/assets/extension/Chrome2Fire-*.zip
cp "$archive" build/assets/extension/
cp ../extension/icons/lips-128.png build/assets/lips.png
cp install.html build/assets/
if [[ ! -s build/rtc.aar ]]; then
    curl -fsSL https://repo.maven.apache.org/maven2/io/github/webrtc-sdk/android/150.7871.10/android-150.7871.10.aar -o build/rtc.aar
fi
unzip -oq build/rtc.aar classes.jar 'jni/armeabi-v7a/*' -d build
mkdir -p build/lib
cp -R build/jni/armeabi-v7a build/lib/
for artifact in org/nanohttpd/nanohttpd/2.3.1/nanohttpd-2.3.1.jar \
    org/java-websocket/Java-WebSocket/1.6.0/Java-WebSocket-1.6.0.jar \
    org/slf4j/slf4j-api/2.0.13/slf4j-api-2.0.13.jar org/slf4j/slf4j-nop/2.0.13/slf4j-nop-2.0.13.jar; do
    jar="build/${artifact##*/}"
    if [[ ! -s "$jar" ]]; then
        curl -fsSL "https://repo.maven.apache.org/maven2/$artifact" -o "$jar"
    fi
done
javac --release 8 -cp "$platform:build/*" -d build/classes Receiver.java LocalServer.java WakeService.java ExtensionDownload.java ReleaseAsset.java AppUpdater.java PairingView.java
"$tools/d8" --min-api 28 --lib "$platform" --output build build/*.jar build/classes/local/chrome2fire/*.class
version="${CHROME2FIRE_VERSION:-$(node -p 'require("../extension/manifest.json").version')}"
[[ "$version" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] || exit 1
major=${BASH_REMATCH[1]}
minor=${BASH_REMATCH[2]}
patch=${BASH_REMATCH[3]}
[[ "$major" -le 2099 && "$minor" -le 999 && "$patch" -le 999 ]] || exit 1
version_code=$((10#$major * 1000000 + 10#$minor * 1000 + 10#$patch))
"$tools/aapt" package -f --version-code "$version_code" --version-name "$version" -A build/assets -M AndroidManifest.xml -I "$platform" -F build/unsigned.apk
(cd build && zip -q unsigned.apk classes.dex lib/armeabi-v7a/*.so)
"$tools/zipalign" -f 4 build/unsigned.apk build/aligned.apk
"$tools/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out build/Chrome2Fire.apk build/aligned.apk
