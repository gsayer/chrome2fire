#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
version=$(node -p 'require("./extension/manifest.json").version')
mkdir -p dist
archive="dist/Chrome2Fire-$version.zip"
git archive --format=zip -o "$archive" HEAD extension
unzip -tq "$archive"
echo "$archive"
