adb shell settings put global hide_error_dialogs 1; adb shell settings put global heads_up_notifications_enabled 0
gradle connectedDebugAndroidTest --console=plain > t.log 2>&1 || true
if [ "$1" = neu ]; then
adb uninstall io.github.mr3sepz.gesundheit; adb install -r app/build/outputs/apk/release/app-release.apk; python3 pruefung/ui.py || true
fi
