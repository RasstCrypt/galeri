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
adb install -r app/build/outputs/apk/release/app-release.apk; adb root; sleep 4; adb wait-for-device
scan(){ adb shell content call --method scan_volume --uri content://media --arg external_primary >/dev/null; }
adb push uji/besar.jpg /sdcard/Pictures/besar.jpg >/dev/null; adb push uji/kucing.jpg /sdcard/Pictures/kucing.jpg >/dev/null; scan
for x in READ_MEDIA_IMAGES READ_MEDIA_VIDEO READ_MEDIA_VISUAL_USER_SELECTED READ_EXTERNAL_STORAGE; do adb shell pm grant $P android.permission.$x 2>/dev/null; done
sleep 3; adb logcat -c
buka(){ adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 4; tap ${1:-besar.jpg} 2; tap Edit 4; }
simpan(){ # nama hasil lalu pemeriksaan
  adb shell rm -rf /sdcard/Pictures/Galeri; tap Simpan; tap "Salinan baru" 0
  for t in $(seq 1 60); do F=$(adb shell ls /sdcard/Pictures/Galeri 2>/dev/null | grep "^Galeri_" | head -1 | tr -d '\r'); [ -n "$F" ] && break; sleep 1; done; echo "simpan $t detik"; sleep 1; [ -z "$F" ] && shot gagal-$1 && adb logcat -d -s Galeri:* AndroidRuntime:E | tail -15
  rm -f hasil.jpg; adb pull "/sdcard/Pictures/Galeri/$F" hasil.jpg >/dev/null 2>&1; python3 uji/cek.py "$@" || echo "SALAH $1: tidak ada hasil"; }
buka; shot 01-editor; grep -oE '(text|content-desc)="[^"]+"|bounds="[^"]*"' u.xml | paste -sd' ' > hasil/u-awal.txt
tap Putar; shot 02-putar; tap "Putar kanan" 2; simpan putar-kanan ukuran=6000x4000 sudut=biru,merah,kuning,hijau orientasi=1
buka; tap Putar; tap "Balik mendatar" 2; tap "Balik tegak" 2; tap Urungkan 2; tap Urungkan 2; tap Ulangi 2; shot 03-balik; simpan balik+urungkan+ulangi ukuran=4000x6000 sudut=hijau,merah,kuning,biru
n=4; for R in 1:1/4000x4000 4:5/4000x5000 9:16/3375x6000 16:9/4000x2250; do buka; tap ${R%/*}; shot 0$n-potong; tap Terapkan 2; simpan "potong ${R%/*}" ukuran=${R#*/}; n=$((n+1)); done
buka; simpan "tanpa ubah" ukuran=4000x6000 garis=ada sudut=merah,hijau,biru,kuning
buka; tap Teks; adb shell input tap 540 700; sleep 2; adb shell input text Halo; sleep 1; tap OK 2; cari "Hapus teks"; adb shell input tap 141 1896; sleep 1; shot 08-teks; adb shell input swipe 540 700 700 1300 800; sleep 1; shot 09-geser; tap Selesai 2; simpan "teks digeser" ukuran=4000x6000 "putih=?"
buka; tap Warna; shot 10-warna; tap "Hitam putih" 2; shot 11-hp; simpan "hitam putih" abu=True garis=ada
buka; tap Warna; cari Kecerahan; read X Y <<<"$XY"; cari "Kecerahan"; adb shell input swipe 620 $Y 850 $Y 500; sleep 1; shot 12-cerah; simpan kecerahan terang=True
buka; tap Blur; adb shell input swipe 330 950 760 1500 800; sleep 1; shot 13-blur; tap Terapkan 2; tap Pena; adb shell input swipe 300 500 800 600 500; sleep 1; adb shell input swipe 300 600 800 700 500; sleep 2; shot 14-pena; tap Urungkan 2; shot 15-urung; simpan "blur dan pena" blur=ya garis=ada
buka; tap Putar; tap "Putar kiri" 2; adb shell input keyevent BACK; sleep 1; ada "Buang hasil edit?" "konfirmasi keluar"; tap "Lanjut edit"; tap Simpan; tap "Timpa asli" 6; izin; sleep 6; adb pull /sdcard/Pictures/besar.jpg hasil.jpg >/dev/null; python3 uji/cek.py timpa ukuran=6000x4000 orientasi=1 sudut=hijau,kuning,merah,biru "kamera=UjiKamera 2026:10:05 09:30:00"; shot 16-timpa
layar(){ python3 - "$@" <<'PY'
import sys
from PIL import Image
W={'merah':(200,40,40),'hijau':(40,160,60),'biru':(40,70,190),'kuning':(210,190,50)}
im=Image.open('hasil/'+sys.argv[1]+'.png').convert('RGB')
g=','.join(next((n for n,c in W.items() if all(abs(a-b)<30 for a,b in zip(c,im.getpixel(p)))),'?') for p in((60,950),(1020,950),(60,1400),(1020,1400)))
print('LULUS' if g=='hijau,kuning,merah,biru' else 'SALAH','layar sesudah timpa',g)
PY
}
layar 16-timpa; adb shell input keyevent BACK; sleep 2; shot 17-grid
adb logcat -d | grep -E "FATAL|E AndroidRuntime|OutOfMemory" | head -20
