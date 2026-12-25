#!/usr/bin/env bash
# Installiert App und Test auf dem laufenden Emulator und holt danach die Bildschirmfotos ab.
set -u
./gradlew assembleDebug assembleDebugAndroidTest || exit 1
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
adb shell am instrument -w app.moebelapp.test.test/androidx.test.runner.AndroidJUnitRunner | tee ergebnis.txt
mkdir -p bilder
adb pull /sdcard/Android/data/app.moebelapp.test/files/bilder/. bilder/
adb logcat -d | grep -E "chromium|AndroidRuntime|moebelapp" | tail -200 | tee bilder/protokoll.txt | grep -E "CONSOLE|AndroidRuntime|ERROR|GL" | tail -60 | cut -c1-400
grep -q "^OK (" ergebnis.txt
