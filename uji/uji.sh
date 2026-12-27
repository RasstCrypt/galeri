#!/bin/bash
# Uji pemutar video di emulator (hanya dipakai di branch uji)
set -x
P=com.galeri.app; mkdir -p hasil
tap(){ # ketuk elemen menurut content-desc atau teks
  for i in 1 2 3 4 5 6; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1
    XY=$(python3 - "$1" <<'PY'
import re,sys
s=open('u.xml',encoding='utf8').read()
for n in re.findall(r'<node [^>]*>',s):
    if f'content-desc="{sys.argv[1]}"' in n or f'text="{sys.argv[1]}"' in n:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n)[1])));print((a[0]+a[2])//2,(a[1]+a[3])//2);break
PY
)
    [ -n "$XY" ] && { adb shell input tap $XY; echo "OK $1 $XY"; return 0; }; sleep 1
  done; echo "GAGAL $1"; return 1; }
shot(){ adb exec-out screencap -p > hasil/$1.png; }
adb install -r app/build/outputs/apk/release/app-release.apk
adb push uji/tes.mp4 /sdcard/Movies/tes.mp4
adb shell content call --method scan_volume --uri content://media --arg external_primary
for x in READ_MEDIA_IMAGES READ_MEDIA_VIDEO READ_MEDIA_VISUAL_USER_SELECTED READ_EXTERNAL_STORAGE; do adb shell pm grant $P android.permission.$x; done
sleep 3; adb logcat -c; adb shell am start -W -n $P/.MainActivity; sleep 6; shot 1-grid
tap Video; sleep 3; shot 2-viewer
S=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); W=${S%x*}; H=${S#*x}
tap Putar; sleep 1; adb shell input tap $((W/2)) $((H/2)); sleep 1; shot 3-jeda
adb shell input tap 849 2131; sleep 1; shot 4-bisu
adb shell input tap 640 2131; sleep 2; shot 5-geser-durasi; adb shell "input tap 860 500 & sleep 0.12; input tap 860 500; wait"; sleep 2; shot 5b-ketuk-dua-kali
adb shell input tap 981 2131; sleep 4; shot 6-landscape
tap Lanjutkan; sleep 5; shot 7-main-landscape
adb shell input keyevent HOME; sleep 2; adb shell am start -n $P/.MainActivity; sleep 3; shot 8-kembali
adb shell input keyevent BACK; sleep 3; shot 9-setelah-back
adb logcat -d | grep -E "AndroidRuntime|FATAL|com.galeri" | tail -40 > hasil/log.txt; adb shell pidof $P >> hasil/log.txt
cat hasil/log.txt
