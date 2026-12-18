#!/system/bin/sh
[ "$(getprop ro.build.version.sdk)" = 36 ] || abort "Requires Android 16 (API 36)"
[ -s "$MODPATH/detox.jar" ] || abort "Missing detox.jar"
set_perm_recursive "$MODPATH" 0 0 0755 0644
for script in "$MODPATH"/*.sh; do set_perm "$script" 0 0 0755; done
set_perm "$MODPATH/detox.jar" 0 0 0444
ui_print "TikTok Detox v3.0 | com.zhiliaoapp.musically | user 0"
