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
lebar(){ dump; python3 - "$1" <<'PY'
import re,sys
s=open('u.xml',encoding='utf8').read()
for n in re.findall(r'<node [^>]*>',s):
    if f'content-desc="{sys.argv[1]}"' in n:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n)[1])));print(a[2]-a[0]);break
PY
}
sama(){ [ "$1" = "$2" ] && echo "LULUS $3 ($1)" || echo "SALAH $3: $1, harusnya $2"; }
adb install -r app/build/outputs/apk/release/app-release.apk; adb root; sleep 4; adb wait-for-device
adb shell mkdir -p /sdcard/Pictures/Screenshots
for f in kucing pantai gunung rapat; do adb push uji/$f.jpg /sdcard/Pictures/$f.jpg; done >/dev/null
adb push uji/kucing.jpg /sdcard/Pictures/Screenshots/Screenshot_1.jpg >/dev/null; adb push uji/liburan.mp4 /sdcard/Movies/liburan.mp4 >/dev/null
adb shell content call --method scan_volume --uri content://media --arg external_primary >/dev/null
for x in READ_MEDIA_IMAGES READ_MEDIA_VIDEO READ_MEDIA_VISUAL_USER_SELECTED READ_EXTERNAL_STORAGE; do adb shell pm grant $P android.permission.$x 2>/dev/null; done
sleep 3; adb logcat -c; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 6; shot 01-grid
adb logcat -d -s Galeri:* | head -8 | sed "s/^/LOG /"; adb shell content query --uri content://media/external/file --projection _display_name:orientation:duration:width:relative_path 2>&1 | head -4 | sed "s/^/LOG /"; ada "Hari ini" tanggal; ada "Kemarin" tanggal; ada "Oktober 2026" tanggal
sama "$(lebar kucing.jpg)" 356 "lebar sel 3 kolom"
tap gunung.jpg 2; cari "Info"; adb shell input tap $XY; sleep 1; ada "Info foto" info; ada "gunung.jpg" "foto yang dibuka benar"; ada "600 × 900*" "resolusi, sudah diputar"; ada "Pictures/" lokasi; ada "*Oktober 2026, *" x >/dev/null; shot 02-info
grep -o 'text="[^"]*"' u.xml | sort -u; echo "--"; tap Tutup; adb shell input keyevent BACK; sleep 1
tap Cari 2; shot 03-cari; adb shell input text pan; sleep 2; ada pantai.jpg "cari nama"; tak kucing.jpg "cari nama"; ada "1 ditemukan" jumlah; shot 04-hasil
tap "Hapus tulisan"; tap Video 2; ada liburan.mp4 "filter video"; tak pantai.jpg "filter video"
tap Screenshot 2; ada Screenshot_1.jpg "filter screenshot"; tak rapat.jpg "filter screenshot"; shot 05-filter
tap Foto 1; tab Foto 1; tak Screenshot_1.jpg x >/dev/null
tap "Tutup pencarian" 2; ada "Galeri" "pencarian ditutup"; ada kucing.jpg "semua kembali"
adb shell getevent -pl > ev.txt 2>&1
python3 - <<'PY'
import re
t=open('ev.txt').read(); dev=None
for b in re.split(r'(?=add device)',t):
    if 'ABS_MT_POSITION_X' in b and ('multi_touch_1"' in b or dev is None):
        dev=re.search(r'(/dev/input/\S+)',b)[1]; mx=int(re.search(r'ABS_MT_POSITION_X.*?max (\d+)',b)[1]); my=int(re.search(r'ABS_MT_POSITION_Y.*?max (\d+)',b)[1])
        if 'multi_touch_1"' in b: break
print('layar',dev,mx,my)
def g(name,a,b):
    o=[]; e=lambda *x:o.append('sendevent %s %d %d %d'%(dev,*x))
    X=lambda v:int(v*mx/1080); Y=lambda v:int(v*my/2340)
    for s,sg in((0,-1),(1,1)):
        e(3,47,s);e(3,57,s+10);e(3,53,X(540));e(3,54,Y(1200+sg*a));e(3,58,50)
    e(1,330,1);e(0,0,0)
    for i in range(1,21):
        d=a+(b-a)*i/20
        for s,sg in((0,-1),(1,1)): e(3,47,s);e(3,54,Y(1200+sg*d))
        e(0,0,0)
    for s in(0,1): e(3,47,s);e(3,57,-1)
    e(1,330,0);e(0,0,0); open(name,'w').write('\n'.join(o))
g('besar.sh',300,430);g('kecil.sh',430,320)
PY
adb push besar.sh /data/local/tmp/ >/dev/null; adb push kecil.sh /data/local/tmp/ >/dev/null
adb shell sh /data/local/tmp/besar.sh; sleep 2; sama "$(lebar kucing.jpg)" 535 "cubit renggang: 2 kolom"; shot 06-dua
adb shell sh /data/local/tmp/kecil.sh; sleep 2; adb shell sh /data/local/tmp/kecil.sh; sleep 2; W4=$(lebar kucing.jpg); echo "lebar 4 kolom: $W4"; [ "${W4:-999}" -lt 275 ] && echo "LULUS cubit rapat: 4 kolom" || echo "SALAH cubit rapat"; shot 07-empat
tak "* dipilih" "cubit tidak memilih foto"; ada Galeri "cubit tidak membuka foto"
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 5; sama "$(lebar kucing.jpg)" "$W4" "ukuran grid diingat"
lama kucing.jpg; tap rapat.jpg; ada "2 dipilih" "pilih banyak masih jalan"; adb shell input keyevent BACK
sleep 1; adb push uji/pantai.jpg /sdcard/Pictures/baru.jpg >/dev/null; adb shell content call --method scan_volume --uri content://media --arg external_primary >/dev/null; sleep 4; ada baru.jpg "foto baru muncul sendiri"
adb logcat -d | grep -E "FATAL|E AndroidRuntime" | head -20
