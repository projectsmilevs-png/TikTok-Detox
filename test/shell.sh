#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
for script in module/*.sh; do bash -n "$script"; done
echo "PASS shell syntax"
root=$(mktemp -d ../work/shell.XXXXXX)
MODDIR="$root/module"
mkdir "$MODDIR"
cp module/*.sh "$MODDIR/"
sed -i "s|^STATE=.*|STATE=$root/state|" "$MODDIR/common.sh"
. "$MODDIR/common.sh"
mkdir "$STATE"
getprop() { echo 1; }
sleep() { :; }
cmd() {
  echo "$*" >> "$root/commands"
  [ "$*" = "package unsuspend --user 0 com.zhiliaoapp.musically" ] || return 2
  [ "$mode" = ok ] || return 1
  echo "Package com.zhiliaoapp.musically new suspended state: false"
}
mode=ok
unlock_owned
[ ! -f "$root/commands" ]
echo "PASS no marker, no command"
touch "$STATE/owned"
mode=fail
if unlock_owned; then exit 1; fi
[ -f "$STATE/owned" ]
echo "PASS failed PM preserves marker"
mode=ok
export root mode
export -f cmd getprop sleep
bash "$MODDIR/emergency.sh"
[ -f "$MODDIR/disable" ] && [ ! -f "$STATE/owned" ] || exit 1
echo "PASS emergency"
touch "$STATE/owned" "$STATE/budget"
bash "$MODDIR/uninstall.sh"
[ ! -d "$STATE" ]
[ "$(wc -l < "$root/commands")" = 3 ]
echo "PASS uninstall"
