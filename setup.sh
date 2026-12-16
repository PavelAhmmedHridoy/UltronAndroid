#!/bin/bash
set -e
pkg install -y aapt aapt2 apksigner dx zip
mkdir -p "$HOME/android-sdk"
if [ ! -f "$HOME/android-sdk/android.jar" ]; then
    curl -L -o "$HOME/platform-33.zip" "https://dl.google.com/android/repository/platform-33_r02.zip"
    unzip -j "$HOME/platform-33.zip" "android-13/android.jar" -d "$HOME/android-sdk/"
    rm -f "$HOME/platform-33.zip"
fi
echo "Setup complete. Now run: bash build.sh"
