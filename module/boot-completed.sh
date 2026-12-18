#!/system/bin/sh
MODDIR=${0%/*}
. "$MODDIR/common.sh"
mkdir -p "$STATE" || exit 1
chmod 0700 "$STATE" || exit 1
rm -f "$STATE/stop"
supervise() {
  delay=5
  while ! stopped; do
    start=$(date +%s)
    CLASSPATH="$MODDIR/detox.jar" /system/bin/app_process /system/bin --nice-name=tiktok_detox detox.Main >"$STATE/last.log" 2>&1
    stopped && break
    if [ $(( $(date +%s) - start )) -gt 180 ]; then delay=5; fi
    if [ "$delay" -ge 20 ]; then unlock_owned; fi
    sleep "$delay"
    [ "$delay" -ge 160 ] || delay=$((delay * 2))
  done
  unlock_owned
}
supervise </dev/null >/dev/null 2>&1 &
