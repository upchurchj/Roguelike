#!/bin/sh
set -e

printf "Enter keystore password: "
stty -echo
read KEYSTORE_PASSWORD
stty echo
echo

printf "Enter key password: "
stty -echo
read KEY_PASSWORD
stty echo
echo

./gradlew assembleRelease \
  -PKEYSTORE_PASSWORD="$KEYSTORE_PASSWORD" \
  -PKEY_PASSWORD="$KEY_PASSWORD"

echo
echo "✓ Build complete. APK: build/outputs/apk/release/roguelike-game-release.apk"
