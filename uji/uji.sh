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
tap(){ if cari "$1"; then adb shell input tap $XY; echo "OK tap $1"; else case "$1" in "Pindahkan ke album") C="321 2113";; Terapkan) C="889 2132";; Selesai) C="904 2132";; "Balik mendatar") C="340 2132";; "Balik tegak") C="769 2132";; *) C="";; esac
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
pip install -q pillow numpy --break-system-packages 2>/dev/null || pip install -q pillow numpy
python3 - <<'PY'
import os
from PIL import Image,ImageDraw
from PIL.TiffImagePlugin import IFDRational as R
im=Image.new('RGB',(900,1200),(60,120,90)); e=Image.Exif(); e.get_ifd(0x8769)[36867]='2026:10:05 09:30:00'
g=e.get_ifd(0x8825); g[1]='S'; g[2]=(R(6),R(10),R(30)); g[3]='E'; g[4]=(R(106),R(49),R(40))
im.save('gps.jpg',exif=e); Image.new('RGB',(900,700),(150,60,140)).save('unduh.jpg')
os.makedirs('banyak',exist_ok=True)
import colorsys
for i in range(40):
    im=Image.new('RGB',(4000,3000),tuple(int(255*c) for c in colorsys.hsv_to_rgb(i/40,.6,.8))); d=ImageDraw.Draw(im)
    for k in range(60): d.ellipse([k*60,(k*37*i)%2600,k*60+300,(k*37*i)%2600+300],outline=(255,255,255),width=9)
    im.save(f'banyak/b{i}.jpg',quality=60)
PY
adb install -r app/build/outputs/apk/release/app-release.apk; adb root; sleep 4; adb wait-for-device
scan(){ for q in 1 2 3 4 5; do adb shell content call --method scan_volume --uri content://media --arg external_primary 2>&1 | grep -q "Result" && break; echo "LOG scan ulang"; sleep 5; done; }
cek(){ if adb shell "$2" >/dev/null 2>&1; then echo "LULUS $1"; else echo "SALAH $1"; fi; }
md(){ adb shell md5sum "'$1'" 2>/dev/null | cut -d' ' -f1; }
id(){ adb shell content query --uri content://media/external/images/media --projection _id:relative_path:_display_name | tr -d '\r' | grep "relative_path=$1, _display_name=$2" | sed 's/.*_id=\([0-9]*\).*/\1/'; }
isi(){ sleep 1; adb shell input text "$2"; sleep 1; }
P0=/sdcard/Pictures; adb shell mkdir -p $P0/Liburan /sdcard/Download
adb push uji/kucing.jpg $P0/kucing.jpg; adb push uji/pantai.jpg $P0/Liburan/kucing.jpg; adb push gps.jpg $P0/gps.jpg; adb push unduh.jpg /sdcard/Download/unduh.jpg; adb shell touch -d "2026-10-05T09:30:00" $P0/gps.jpg; adb shell touch -d "2026-12-20T09:30:00" $P0/Liburan/kucing.jpg; scan
for x in READ_MEDIA_IMAGES READ_MEDIA_VIDEO READ_MEDIA_VISUAL_USER_SELECTED READ_EXTERNAL_STORAGE; do adb shell pm grant $P android.permission.$x 2>/dev/null; done
sleep 3; adb logcat -c; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 4; shot 00-mulai; if cari "Allow*"; then echo "LOG dialog lokasi muncul"; adb shell input tap $XY; sleep 2; fi
KM=$(md $P0/kucing.jpg); LM=$(md $P0/Liburan/kucing.jpg); GM=$(md $P0/gps.jpg); KID=$(id Pictures/ kucing.jpg)
tap gps.jpg 2; tap Lainnya; shot 01-menu; tap "Ganti nama"; isi gps baru; shot 02-nama; tap Simpan 2; izin; cek "ganti nama" "ls $P0/gpsbaru.jpg"; sama "$(md $P0/gpsbaru.jpg)" "$GM" "isi tetap setelah ganti nama"; ada gpsbaru.jpg "nama baru di layar"
W1=$(adb shell dumpsys wallpaper | grep -m1 -oE "mWallpaperId=[0-9]+|id=[0-9]+"); tap Lainnya; tap "Jadikan wallpaper"; shot 03-wallpaper; tap "Layar utama" 6; W2=$(adb shell dumpsys wallpaper | grep -m1 -oE "mWallpaperId=[0-9]+|id=[0-9]+"); [ "$W1" != "$W2" ] && echo "LULUS wallpaper $W1 > $W2" || echo "SALAH wallpaper $W1 $W2"
adb shell input keyevent BACK; sleep 1
lama kucing.jpg; shot 04-pilih; tap Album 2; shot 05-album; tap Liburan 1; shot 05b-liburan; sleep 1; izin; sleep 2
cek "pindah: sumber hilang" "test ! -e $P0/kucing.jpg"; adb shell ls $P0/Liburan | sed 's/^/LOG /'
sama "$(md $P0/Liburan/kucing.jpg)" "$LM" "file lama tidak tertimpa"; sama "$(md "$P0/Liburan/kucing (1).jpg")" "$KM" "isi file pindahan"; sama "$(id Pictures/Liburan/ 'kucing (1).jpg')" "$KID" "id tetap (favorit aman)"
lama gpsbaru.jpg; tap Album 2; tap Salin; tap "+ Album baru"; adb shell input text Bali; sleep 1; shot 06-baru; tap Salin 3; cari "Allow*" && adb shell input tap $XY; sleep 5; shot 07-salin
sama "$(md $P0/Bali/gpsbaru.jpg)" "$GM" "salinan persis sama, GPS utuh"; cek "salin: asli tetap" "ls $P0/gpsbaru.jpg"; adb shell stat -c %y $P0/Bali/gpsbaru.jpg | grep -q 2026-10-05 && echo 'LULUS tanggal salinan sama' || echo 'SALAH tanggal salinan'; ada 'Oktober 2026' tanggal
tab Album 2; shot 08-daftar; ada Bali "album baru muncul"; tap "Album baru"; adb shell input text Solo; sleep 1; tap "Pilih foto" 2; ada "Pilih foto untuk Solo" "mode isi album"; tap unduh.jpg; shot 09-isi; tap "Pindahkan ke album" 2; izin; sleep 2; cek "album kosong terisi" "ls $P0/Solo/unduh.jpg"; cek "unduhan pindah" "test ! -e /sdcard/Download/unduh.jpg"
adb shell cmd package query-activities --brief -a android.intent.action.VIEW -c android.intent.category.DEFAULT -t image/jpeg -d content://x/1 | grep -q com.galeri.app && echo "LULUS terdaftar pembuka foto" || echo "SALAH terdaftar pembuka foto"
I=$(id Pictures/Solo/ unduh.jpg); adb shell am force-stop $P; adb shell am start -W -a android.intent.action.VIEW -d content://media/external/images/media/$I -t image/jpeg --grant-read-uri-permission -n $P/.OpenActivity >/dev/null; sleep 4; shot 10-luar; ada unduh.jpg "buka dari aplikasi lain"; ada Edit "edit dari luar"; tak Suka "luar"; tak Hapus "luar"; tap Edit 4; tap Putar; tap "Putar kanan" 2; tap Simpan; tak "Timpa asli" "luar"; tap "Salinan baru" 5; cek "simpan dari luar" "ls $P0/Galeri/ | grep Galeri_"
adb shell input keyevent HOME
adb push banyak /sdcard/Pictures/ >/dev/null; adb shell 'cd /sdcard/Pictures/banyak; for k in $(seq 1 75); do for i in $(seq 0 39); do cp b$i.jpg f_${k}_$i.jpg; done; done; ls | wc -l' | sed 's/^/LOG jumlah /'; scan; sleep 20
for r in 1 2; do adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity | grep -E "TotalTime" | sed "s/^/LOG $r /"; sleep 1; shot 11-buka1d-$r; sleep 3; shot 12-buka4d-$r
adb shell dumpsys gfxinfo $P reset >/dev/null; for i in 1 2 3 4 5 6; do adb shell input swipe 540 1800 540 500 120; sleep 0.4; done; shot 13-gulir-$r; sleep 1; shot 14-gulir1d-$r
adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky frames:|50th|90th|99th" | sed "s/^/LOG $r /"; adb shell dumpsys meminfo $P | grep -E "TOTAL PSS|TOTAL:" | sed "s/^/LOG $r /"; done
lama f_*; tap "Pilih semua" 2; shot 15-semua; ada "3047 dipilih" "pilih semua ribuan"; tab Album 1
adb logcat -d | grep -E "FATAL|E AndroidRuntime|OutOfMemory|W Galeri" | head -20
