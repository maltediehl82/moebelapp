#!/usr/bin/env bash
# Installiert App und Test auf dem laufenden Emulator und holt danach die Bildschirmfotos ab.
set -u
./gradlew -Pemulator assembleDebug assembleDebugAndroidTest || exit 1
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
adb shell am instrument -w app.moebelapp.test.test/androidx.test.runner.AndroidJUnitRunner | tee ergebnis.txt
mkdir -p bilder
adb pull /sdcard/Android/data/app.moebelapp.test/files/bilder/. bilder/
adb logcat -d -b main,system,crash > bilder/protokoll.txt
grep -E "Rundgang|Raumansicht|CONSOLE|chromium|cr_|WebView|lowmemorykiller|DEBUG  |F libc|sandboxed|AndroidRuntime: (FATAL|\s+at|Caused)" bilder/protokoll.txt | tail -90 | cut -c1-330
grep -q "^OK (" ergebnis.txt
