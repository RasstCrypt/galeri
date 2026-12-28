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
PY
adb install -r app/build/outputs/apk/release/app-release.apk; adb root; sleep 4; adb wait-for-device
scan(){ for q in 1 2 3 4 5; do adb shell content call --method scan_volume --uri content://media --arg external_primary 2>&1 | grep -q "Result" && break; echo "LOG scan ulang"; sleep 5; done; }
cek(){ if adb shell "$2" >/dev/null 2>&1; then echo "LULUS $1"; else echo "SALAH $1"; fi; }
md(){ adb shell md5sum "'$1'" 2>/dev/null | cut -d' ' -f1; }
id(){ adb shell content query --uri content://media/external/images/media --projection _id:relative_path:_display_name | tr -d '\r' | grep "relative_path=$1, _display_name=$2" | sed 's/.*_id=\([0-9]*\).*/\1/'; }
isi(){ sleep 1; adb shell input text "$2"; sleep 1; }
P0=/sdcard/Pictures; V=/data/data/$P/files/brankas; adb shell mkdir -p $P0/Liburan /sdcard/Download /sdcard/Movies
python3 -c "
b=bytearray(open('uji/kucing.jpg','rb').read()); b[-20]^=1; open('beda.jpg','wb').write(b)"
adb push uji/kucing.jpg $P0/kucing.jpg; adb push uji/kucing.jpg /sdcard/Download/kucing2.jpg; adb push uji/kucing.jpg $P0/Liburan/k3.jpg; adb push beda.jpg $P0/beda.jpg; adb push gps.jpg $P0/gps.jpg; adb push uji/liburan.mp4 /sdcard/Movies/liburan.mp4
adb shell touch -d "2026-12-01T09:30:00" $P0/Liburan/k3.jpg; scan
for x in READ_MEDIA_IMAGES READ_MEDIA_VIDEO READ_MEDIA_VISUAL_USER_SELECTED READ_EXTERNAL_STORAGE; do adb shell pm grant $P android.permission.$x 2>/dev/null; done
sleep 3; adb logcat -c; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 5
GM=$(md $P0/gps.jpg); VM=$(md /sdcard/Movies/liburan.mp4)
tab Album 2; tap Bersihkan 1; cari "Allow*" && adb shell input tap $XY; sleep 3; shot 01-duplikat; ada "1 grup*" "duplikat ditemukan"; ada "3 file sama*" "jumlah benar, file beda isi tidak ikut"; tap "Pilih salinannya"; ada "2 dipilih" "satu disisakan"; shot 02-pilih; tap Hapus 2; izin; sleep 2; ada "Tidak ada duplikat" "sesudah dihapus"
cek "yang paling lama disisakan" "ls $P0/Liburan/k3.jpg"; cek "salinan 1 dihapus" "test ! -e $P0/kucing.jpg"; cek "salinan 2 dihapus" "test ! -e /sdcard/Download/kucing2.jpg"; cek "file mirip aman" "ls $P0/beda.jpg"
tap "File terbesar" 2; shot 03-besar; adb shell input keyevent BACK; sleep 1; ada "Album baru" "kembali ke album"
tab Foto 1; tap gps.jpg 2; tap Bagikan 3; shot 04-gps; ada "Ada data lokasi" "GPS terdeteksi"; tap "Hapus lokasi, bagikan" 4; shot 05-kirim; adb pull /data/data/$P/cache/bagikan/0/gps.jpg bersih.jpg >/dev/null 2>&1
python3 - <<'PY'
from PIL import Image,ImageChops
try:
    a=Image.open('gps.jpg');b=Image.open('bersih.jpg');g=lambda i:dict(i.getexif().get_ifd(0x8825))
    print('LULUS' if g(a) and not g(b) else 'SALAH','GPS dihapus',g(b)); print('LULUS' if b.getexif().get_ifd(0x8769).get(36867) else 'SALAH','tanggal tetap ada')
    print('LULUS' if not ImageChops.difference(a.convert('RGB'),b.convert('RGB')).getbbox() else 'SALAH','gambar tidak berubah')
except Exception as e: print('SALAH bagikan',e)
PY
adb shell input keyevent BACK; sleep 1; cari Lainnya || adb shell input keyevent BACK; sleep 1
sama "$(md $P0/gps.jpg)" "$GM" "file asli tidak disentuh"
tap Lainnya; tap "Pindahkan ke Brankas"; shot 06-brankas; tap Pindahkan 4; shot 07-hapusasli
if cari "Deny" || cari "Don*t allow"; then adb shell input tap $XY; echo "OK tolak"; fi; sleep 2; cek "batal: asli tetap" "ls $P0/gps.jpg"; sama "$(adb shell ls $V | wc -l | tr -d ' ')" 0 "batal: Brankas kosong"
tap Lainnya; tap "Pindahkan ke Brankas"; tap Pindahkan 4; izin; sleep 1; cek "asli hilang dari HP" "test ! -e $P0/gps.jpg"; adb shell ls -l $V | sed 's/^/LOG /'; F=$(adb shell ls $V | grep jpg | tr -d '\r'); sama "$(md $V/$F)" "$GM" "isi di Brankas sama"
adb shell input keyevent BACK; sleep 1; cari Galeri || adb shell am start -n $P/.MainActivity; tap liburan.mp4 2; tap Lainnya; tap "Pindahkan ke Brankas"; tap Pindahkan 4; izin; adb shell input keyevent BACK; sleep 1
tab Pribadi 2; tap "Brankas (2)" 2; shot 08-isi; tap liburan.mp4 2; tap Putar 14; shot 09-video; ada "Putar ulang" "video Brankas diputar sampai habis"; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
tap gps.jpg 2; tak Edit "Brankas"; ada Info "Brankas"; shot 10-buka; tap Keluarkan 4; sama "$(md $P0/gps.jpg)" "$GM" "keluar dari Brankas, isi sama"; adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 4
tab Pribadi 2; ada "Brankas (1)" "tersimpan setelah app ditutup"; tap "Brankas (1)"; tap liburan.mp4 2; tap Hapus; ada "Hapus dari Brankas?" konfirmasi; tap "Hapus permanen" 2; ada "Brankas (0)" "hapus dari Brankas"; sama "$(adb shell ls $V | wc -l | tr -d ' ')" 0 "tidak ada sisa file"
adb logcat -d | grep -E "FATAL|E AndroidRuntime|OutOfMemory|W Galeri" | head -20
