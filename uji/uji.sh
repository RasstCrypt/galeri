#!/bin/bash
P=com.galeri.app; mkdir -p hasil
dump(){ rm -f u.xml; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml u.xml >/dev/null 2>&1; }
pos(){ python3 - "$1" <<'PY'
import re,sys,html
try: s=html.unescape(open('u.xml',encoding='utf8').read())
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
tap(){ if cari "$1"; then adb shell input tap $XY; echo "OK tap $1"; else case "$1" in Terapkan) C="889 2132";; Selesai) C="904 2132";; "Balik mendatar") C="340 2132";; "Balik tegak") C="769 2132";; *) C="";; esac
  if [ -n "$C" ]; then adb shell input tap $C; echo "OK tap $1 (koordinat)"; else echo "GAGAL tap $1"; fi; fi; sleep ${2:-1}; }
lama(){ if cari "$1"; then adb shell input swipe $XY $XY 900; echo "OK tahan $1"; else echo "GAGAL tahan $1"; fi; sleep 1; }
ada(){ if cari "$1"; then echo "LULUS ada: $1 ($2)"; else echo "SALAH tidak ada: $1 ($2)"; fi; }
tak(){ dump; if [ -z "$(pos "$1")" ]; then echo "LULUS tidak ada: $1 ($2)"; else echo "SALAH masih ada: $1 ($2)"; fi; }
tab(){ case $1 in Foto) x=125;; Album) x=398;; Favorit) x=676;; Pribadi) x=950;; esac; adb shell input tap $x 2091; echo "OK tab $1"; sleep ${2:-1}; }
shot(){ adb exec-out screencap -p > hasil/$1.png; }
izin(){ if cari "Allow"; then adb shell input tap $XY; echo "OK dialog sistem"; else echo "GAGAL dialog sistem"; shot gagal-izin; fi; sleep 3; }
pin(){ sleep 2; adb shell input text 1234; sleep 1; adb shell input keyevent 66; sleep 2; }
lebar(){ dump; python3 - "$1" <<'PY'
import re,sys
s=open('u.xml',encoding='utf8').read()
for n in re.findall(r'<node [^>]*>',s):
    if f'content-desc="{sys.argv[1]}"' in n:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n)[1])));print(a[2]-a[0]);break
PY
}
sama(){ [ "$1" = "$2" ] && echo "LULUS $3 ($1)" || echo "SALAH $3: $1, harusnya $2"; }
pip install -q pillow --break-system-packages 2>/dev/null || pip install -q pillow
scan(){ for q in 1 2 3 4 5; do adb shell content call --method scan_volume --uri content://media --arg external_primary 2>&1 | grep -q "Result" && break; echo "LOG scan ulang"; sleep 5; done; }
python3 -c "
from PIL import Image
Image.new('RGB',(900,1200),(60,120,90)).save('a.jpg')"
adb install -r lama.apk; adb root; sleep 4; adb wait-for-device; adb push a.jpg /sdcard/Pictures/a.jpg; scan
for x in READ_MEDIA_IMAGES READ_MEDIA_VIDEO READ_MEDIA_VISUAL_USER_SELECTED READ_EXTERNAL_STORAGE ACCESS_MEDIA_LOCATION; do adb shell pm grant $P android.permission.$x 2>/dev/null; done; sleep 3; adb logcat -c
S=/data/data/$P/shared_prefs/pembaruan.xml
buka(){ adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep ${1:-6}; }
ubah(){ adb shell am force-stop $P; sleep 1; adb shell "sed -i '$1' $S"; }
buka 8; V=$(curl -sI https://github.com/RasstCrypt/galeri/releases/latest | grep -i ^location | grep -oE 'v[0-9]+\.[0-9]+' | tr -d v); echo "LOG rilis terbaru $V"
ada "Galeri $V sudah ada" "ditawarkan sendiri"; shot 01-tawaran; tap Nanti; tak "Galeri $V sudah ada" "ditutup"; shot 02-tanda; adb shell cat $S | sed 's/^/LOG /'
buka; tak "Galeri $V sudah ada" "tidak mengganggu lagi"; T1=$(adb shell grep terakhir $S)
tap Tentang; shot 03-tentang; ada "Galeri 1.0" "versi sekarang"; ada "Versi $V sudah ada." "tetap ada di Tentang"; tap Unduh 3; adb logcat -d | grep -E "START.*releases/latest/download/galeri.apk" | head -1 | cut -c1-200 | grep -q galeri.apk && echo "LULUS tombol unduh membuka browser" || echo "SALAH tombol unduh"; shot 04-unduh
buka; sama "$(adb shell grep terakhir $S)" "$T1" "tidak mengecek dua kali sehari"
ubah '/dilewati/d;s/name="terakhir" value="[0-9]*"/name="terakhir" value="1000"/'; buka; ada "Galeri $V sudah ada" "dicek lagi setelah lewat sehari"; tap Nanti
tap Tentang; tap "Cek otomatis sekali sehari"; shot 05-mati; tap Tutup
ubah '/dilewati/d;/tersedia/d;s/name="terakhir" value="[0-9]*"/name="terakhir" value="1000"/'; buka; tak "Galeri $V sudah ada" "otomatis dimatikan"; sama "$(adb shell grep -c 'value=.1000.' $S | tr -d '\r')" 1 "tidak ada pengecekan saat dimatikan"
tap Tentang; tap "Cek sekarang" 5; ada "Versi $V sudah ada." "cek manual tetap bisa"
adb install -r baru.apk; buka; tak "Galeri $V sudah ada" "sesudah diperbarui"; tap Tentang; ada "Galeri 1.9" "versi baru"; tap "Cek sekarang" 5; ada "Kamu sudah memakai versi terbaru." "sudah terbaru"; shot 06-terbaru
adb shell svc wifi disable; adb shell svc data disable; sleep 4; buka 4; ada a.jpg "tetap jalan tanpa internet"; tap Tentang; tap "Cek sekarang" 13; ada "Tidak bisa mengecek. Periksa koneksi internet." "tanpa internet"; shot 07-luring
adb shell dumpsys package $P | grep -oE "android.permission.(INTERNET|ACCESS_NETWORK_STATE)" | sort -u | tr '\n' ' ' | sed 's/^/LOG izin /'; echo
adb logcat -d | grep -E "FATAL|E AndroidRuntime|Galeri *:" | head -20; ls -l baru.apk | sed 's/^/LOG /'
