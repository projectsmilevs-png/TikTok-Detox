#!/system/bin/sh
MODDIR=${0%/*}
. "$MODDIR/common.sh"
[ -d "$STATE" ] || exit 0
touch "$STATE/stop"
cleanup_detox() {
  sleep 2
  count=0
  until unlock_owned; do
    count=$((count + 1))
    [ "$count" -lt 60 ] || return 1
    sleep 5
  done
  rm -f "$STATE/budget" "$STATE/budget.new" "$STATE/budget.bak" "$STATE/lock" "$STATE/last.log" "$STATE/stop"
  rmdir "$STATE" 2>/dev/null || :
}
if [ "$(getprop sys.boot_completed)" = 1 ]; then
  cleanup_detox
else
  cleanup_detox </dev/null >/dev/null 2>&1 &
fi
