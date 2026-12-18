#!/system/bin/sh
STATE=/data/adb/tiktok_detox_state
PKG=com.zhiliaoapp.musically
umask 077
unlock_owned() {
  [ -f "$STATE/owned" ] || return 0
  result=$(cmd package unsuspend --user 0 "$PKG" 2>&1) || return 1
  case "$result" in
    *"Package $PKG new suspended state: false"*) rm -f "$STATE/owned" ;;
    *) return 1 ;;
  esac
}
stopped() {
  [ -f "$MODDIR/disable" ] || [ -f "$MODDIR/remove" ] ||
    [ -f "$STATE/stop" ] || [ ! -f "$MODDIR/module.prop" ]
}
