#!/system/bin/sh
MODDIR=${0%/*}
. "$MODDIR/common.sh"
touch "$MODDIR/disable" || exit 1
sleep 2
unlock_owned || { echo "Check PM state and retry after boot"; exit 1; }
echo "Detox disabled"
