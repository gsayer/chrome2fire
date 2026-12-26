#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
adb="$HOME/Library/Android/sdk/platform-tools/adb"
address=${FIRE_TV_ADDRESS:-$(node -p 'process.loadEnvFile(); process.env.FIRE_TV_ADDRESS')}
release=$(gh release view --repo gsayer/chrome2fire --json tagName --jq .tagName)
[[ "$release" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || exit 1
archive="Chrome2Fire-${release#v}.zip"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
gh release download "$release" --repo gsayer/chrome2fire --pattern "$archive" --dir "$tmp"
digest=$(gh release view "$release" --repo gsayer/chrome2fire --json assets \
    --jq ".assets[] | select(.name == \"$archive\") | .digest")
actual=$(shasum -a 256 "$tmp/$archive" | cut -d ' ' -f 1)
[[ "$digest" == "sha256:$actual" ]] || { echo "Archive non vérifiée."; exit 1; }
bash android/build.sh "$tmp/$archive"
"$adb" connect "$address"
"$adb" -s "$address" install -r android/build/Chrome2Fire.apk
"$adb" -s "$address" shell am start -W -n local.chrome2fire/.Receiver
