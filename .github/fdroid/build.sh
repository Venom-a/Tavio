#!/usr/bin/env bash
# Builds Tavio's F-Droid repository: a website with the newest APKs and a signed list of them.
# Run it in the main folder of the project: .github/fdroid/build.sh <new folder> <folder with APKs>
#
# Needs fdroidserver, the Android SDK, and the signing key in TAVIO_KEYSTORE and
# TAVIO_KEYSTORE_PASSWORD. If the new folder already has the repository as it was published before,
# that one is updated.
set -euo pipefail

SITE=$(realpath -m "$1")
APKS=$(realpath "$2")
PROJECT=$PWD
APP=io.github.venom_a.tavio

mkdir -p "$SITE/fdroid/repo"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

cp -r "$PROJECT/.github/fdroid/config.yml" "$PROJECT/.github/fdroid/metadata" "$WORK/"
cp -r "$SITE/fdroid/repo" "$WORK/repo"
rm -f "$WORK"/repo/*.apk
# Leaves out the test builds from before version 1.1.0, which had another key
KEY=$(sed -n 's/^AllowedAPKSigningKeys: //p' "$PROJECT/.github/fdroid/metadata/$APP.yml")
APKSIGNER=$(ls "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
for APK in "$APKS"/*.apk; do
  if "$APKSIGNER" verify --print-certs "$APK" | grep -q "SHA-256 digest: $KEY"; then
    cp "$APK" "$WORK/repo/"
  else
    echo "Left out: $(basename "$APK")"
  fi
done
cp "$TAVIO_KEYSTORE" "$WORK/keystore.jks"
chmod 600 "$WORK/keystore.jks" "$WORK/config.yml"

# The same texts as in other stores. The screenshots there are still those of Twire.
mkdir -p "$WORK/metadata/$APP"
cp -r "$PROJECT/fastlane/metadata/android/en-US" "$WORK/metadata/$APP/"
rm -rf "$WORK/metadata/$APP/en-US/images/phoneScreenshots"
cp "$PROJECT/fastlane/metadata/android/en-US/images/icon.png" "$WORK/icon.png"

# Shows the text in changelogs/<versionCode>.txt as what's new
VERSION=$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' "$PROJECT/app/build.gradle.kts")
VERSION_CODE=$(sed -n 's/^ *versionCode = \([0-9]*\)$/\1/p' "$PROJECT/app/build.gradle.kts")
cat >> "$WORK/metadata/$APP.yml" <<END

Builds:
  - versionName: $VERSION
    versionCode: $VERSION_CODE
    commit: v$VERSION

CurrentVersion: $VERSION
CurrentVersionCode: $VERSION_CODE
END

(cd "$WORK" && fdroid update --pretty)

rm -rf "$SITE/fdroid"
mkdir -p "$SITE/fdroid"
cp -r "$WORK/repo" "$SITE/fdroid/repo"
rm -f "$SITE"/fdroid/repo/index*.unsigned
touch "$SITE/.nojekyll"
echo '<!DOCTYPE html><meta charset="utf-8"><title>Tavio</title><meta http-equiv="refresh" content="0; url=fdroid/repo/">' > "$SITE/index.html"
