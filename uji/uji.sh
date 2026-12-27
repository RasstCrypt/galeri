#!/bin/bash
P=com.galeri.app; mkdir -p hasil
dump(){ rm -f u.xml; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1; }
pos(){ python3 - "$1" <<'PY'
import re,sys
try: s=open('u.xml',encoding='utf8').read()
except Exception: sys.exit()
w=sys.argv[1].lower()
for n in re.findall(r'<node [^>]*>',s):
    t=[x.lower() for x in re.findall(r'(?:content-desc|text)="([^"]*)"',n)]
    if any(x==w or (w.endswith('*') and x.startswith(w[:-1])) for x in t):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n)[1])))
        if a[2]>a[0]: print((a[0]+a[2])//2,(a[1]+a[3])//2);break
PY
}
cari(){ for i in 1 2 3 4 5; do dump; XY=$(pos "$1"); [ -n "$XY" ] && return 0; sleep 1; done; return 1; }
tap(){ if cari "$1"; then adb shell input tap $XY; echo "OK tap $1"; else echo "GAGAL tap $1"; fi; sleep ${2:-1}; }
lama(){ if cari "$1"; then adb shell input swipe $XY $XY 900; echo "OK tahan $1"; else echo "GAGAL tahan $1"; fi; sleep 1; }
ada(){ if cari "$1"; then echo "LULUS ada: $1 ($2)"; else echo "SALAH tidak ada: $1 ($2)"; fi; }
tak(){ dump; if [ -z "$(pos "$1")" ]; then echo "LULUS tidak ada: $1 ($2)"; else echo "SALAH masih ada: $1 ($2)"; fi; }
tab(){ case $1 in Foto) x=125;; Album) x=398;; Favorit) x=676;; Pribadi) x=950;; esac; adb shell input tap $x 2091; echo "OK tab $1"; sleep ${2:-1}; }
shot(){ adb exec-out screencap -p > hasil/$1.png; }
izin(){ if cari "Allow"; then adb shell input tap $XY; echo "OK dialog sistem"; else echo "GAGAL dialog sistem"; shot gagal-izin; fi; sleep 3; }
pin(){ sleep 2; adb shell input text 1234; sleep 1; adb shell input keyevent 66; sleep 2; }
adb install -r app/build/outputs/apk/release/app-release.apk
for i in 1 2 3 4 5 6; do adb push uji/f$i.jpg /sdcard/Pictures/f$i.jpg; done >/dev/null
adb shell content call --method scan_volume --uri content://media --arg external_primary
for x in READ_MEDIA_IMAGES READ_MEDIA_VIDEO READ_MEDIA_VISUAL_USER_SELECTED READ_EXTERNAL_STORAGE; do adb shell pm grant $P android.permission.$x 2>/dev/null; done
sleep 3; adb logcat -c; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 6; shot 01-grid
lama f1.jpg; tap f2.jpg; ada "2 dipilih" "pilih banyak"; shot 02-pilih
tap Hapus 2; shot 03-dialog; izin; tak f1.jpg "sudah di sampah"; ada f3.jpg "tidak ikut terhapus"
tab Album 2; ada "Sampah (2)" "jumlah sampah"; tap "Sampah (2)" 2; ada f1.jpg "isi sampah"; ada "30 hari lagi" "sisa hari"; shot 04-sampah
tap f1.jpg; ada "1 dipilih" "pilih di sampah"; tap Pulihkan 2; izin; tak f1.jpg "keluar dari sampah"
tap f2.jpg; tap "Hapus permanen" 2; shot 05-permanen; izin; ada "Sampah kosong" "hapus permanen"
adb shell ls /sdcard/Pictures
tab Foto 2; ada f1.jpg "dipulihkan"; tak f2.jpg "terhapus permanen"
lama f3.jpg; tap f4.jpg; tap Suka 1; tab Favorit 2; ada f3.jpg "favorit massal"; ada f4.jpg "favorit massal"
tab Foto; lama f5.jpg; tap f6.jpg; shot 06-pilih2; tap Bagikan 3; shot 07-bagikan; adb shell input keyevent BACK; sleep 2
cari "2 dipilih" || { lama f5.jpg; tap f6.jpg; }; tap Sembunyikan 2; tak f5.jpg "disembunyikan"
tab Pribadi 2; ada "HP ini belum*" "tanpa kunci layar"; ada f5.jpg "isi Pribadi"
adb shell locksettings set-pin 1234; tab Foto; tab Pribadi 2; dump; grep -o 'text="[^"]*"' u.xml | sort -u | head -12; echo "-- prompt di atas"
[ -z "$(pos f5.jpg)" ] && echo "LULUS terkunci" || echo "SALAH tidak terkunci"
adb shell input keyevent BACK; sleep 1; cari "Buka kunci" || adb shell input keyevent BACK; sleep 2; ada "Buka kunci" "layar terkunci"; tak f5.jpg "tetap terkunci saat batal"
tap "Buka kunci" 1; pin; ada f5.jpg "terbuka dengan PIN"
lama f5.jpg; tap Hapus 2; izin; ada "Sampah (1)" "sampah pribadi"
tab Album 2; ada "Sampah (0)" "sampah pribadi tidak bocor"; shot 08-album
tab Pribadi 1; pin; ada f6.jpg "terbuka lagi"; adb shell input keyevent HOME; sleep 2; adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; tak f6.jpg "terkunci setelah pindah app"
adb shell screencap -p /sdcard/s.png; adb exec-out screencap -p > hasil/09-secure.png
adb logcat -d | grep -E "FATAL|E AndroidRuntime" | head -20
adb shell locksettings clear --old 1234
