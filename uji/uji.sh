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
python3 - <<'PY'
from PIL import Image,ImageDraw
Image.new('RGB',(2000,3000),(120,120,120)).save('abu.jpg',quality=95)
q=Image.new('RGB',(2000,3000));d=ImageDraw.Draw(q)
for x,y,c in[(0,0,(200,40,40)),(1000,0,(40,160,60)),(0,1500,(40,70,190)),(1000,1500,(210,190,50))]: d.rectangle([x,y,x+999,y+1499],fill=c)
q.save('quad.jpg',quality=95)
for n,c in[('c1',(200,40,40)),('c2',(40,160,60)),('c3',(40,70,190)),('c4',(210,190,50))]: Image.new('RGB',(1600,1200),c).save(n+'.jpg',quality=95)
PY
cat > cek.py <<'PY'
import sys
from PIL import Image
W={'merah':(200,40,40),'hijau':(40,160,60),'biru':(40,70,190),'kuning':(210,190,50),'putih':(255,255,255),'abu':(120,120,120)}
try: im=Image.open('hasil.jpg').convert('RGB')
except Exception as e: print('SALAH',sys.argv[1],'tidak ada hasil');sys.exit()
w,h=im.size;s=im.resize((200,round(200*h/w)),Image.BOX)
def nama(p): return next((n for n,c in W.items() if all(abs(a-b)<30 for a,b in zip(p,c))),str(p))
def luas(f):
    P=[(x/s.width,y/s.height) for y in range(s.height) for x in range(s.width) if f(s.getpixel((x,y)))]
    if not P: return None
    X=[p[0] for p in P];Y=[p[1] for p in P];return tuple(round(v,2) for v in(min(X),min(Y),max(X),max(Y),len(P)/s.width/s.height))
beda=lambda p:max(p)-min(p)>40
for t in sys.argv[2:]:
    k,v=t.split('=',1)
    if k=='ukuran': g=f'{w}x{h}'
    elif k=='rasio': g=f'{w/h:.3f}'
    elif k=='kecil': g=str(1000<w<1990)
    elif k=='warna': g=luas(beda)
    elif k=='putih': g=luas(lambda p:min(p)>235)
    else: a,b=map(float,k.split(','));g=nama(im.getpixel((min(int(w*a),w-1),min(int(h*b),h-1))))
    if v.startswith('~'):
        e=list(map(float,v[1:].split(',')));ok=g is not None and all(abs(x-y)<0.05 for x,y in zip(g,e))
    else: ok=(g is not None) if v=='?' else str(g)==v
    print('LULUS' if ok else 'SALAH',sys.argv[1],k,g,'' if ok else 'harusnya '+v)
PY
adb install -r app/build/outputs/apk/release/app-release.apk; adb root; sleep 4; adb wait-for-device; P0=/sdcard/Pictures; adb shell mkdir -p $P0/Galeri
for f in abu quad c4 c3 c2 c1; do adb push $f.jpg $P0/$f.jpg; done; n=1; for f in c4 c3 c2 c1; do adb shell touch -d "2026-12-20T09:3$n:00" $P0/$f.jpg; n=$((n+1)); done; scan
for x in READ_MEDIA_IMAGES READ_MEDIA_VIDEO READ_MEDIA_VISUAL_USER_SELECTED READ_EXTERNAL_STORAGE ACCESS_MEDIA_LOCATION; do adb shell pm grant $P android.permission.$x 2>/dev/null; done; sleep 3; adb logcat -c
buka(){ adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 4; [ -n "$1" ] && { tap $1 2; tap Edit 3; }; }
simpan(){ tap Simpan; [ "$1" = foto ] && { tap "Salinan baru" 0; shift; }; F=""; for t in $(seq 1 60); do F=$(adb shell ls $P0/Galeri | grep "^Galeri_" | head -1 | tr -d '\r'); [ -n "$F" ] && break; sleep 1; done; sleep 1; rm -f hasil.jpg; adb pull "$P0/Galeri/$F" hasil.jpg >/dev/null 2>&1; python3 cek.py "$@"; cp hasil.jpg "hasil/h-${1// /-}.jpg"; adb shell content delete --uri content://media/external/images/media --where "\"_display_name='$F'\""; adb shell rm -f "$P0/Galeri/$F"; }
pilih(){ buka; lama $1; shift; for f in "$@"; do tap $f; done; tap Kolase 3; }
buka quad.jpg; tap Putar; cari "Luruskan*"; Y=${XY#* }; adb shell input swipe 660 $Y 860 $Y 600; sleep 1; shot 01-lurus; simpan foto luruskan rasio=0.667 kecil=True 0.01,0.01=merah 0.99,0.01=hijau 0.01,0.99=biru 0.99,0.99=kuning
buka quad.jpg; tap Potong; tap 1:1; tap Terapkan 2; simpan foto "potong 1:1" ukuran=2000x2000
buka quad.jpg; tap Putar; tap "Putar kanan" 2; simpan foto "putar kanan" ukuran=3000x2000 0.01,0.01=biru 0.99,0.01=merah
buka abu.jpg; tap Bentuk; tap Kotak; shot 02-bentuk; adb shell input swipe 300 500 800 1000 700; sleep 2; shot 03-kotak; simpan foto "bentuk kotak" ukuran=2000x3000 "warna=?" 0.5,0.4=abu
buka abu.jpg; tap Bentuk; adb shell input swipe 300 500 800 1000 700; sleep 2; tap Lingkaran; adb shell input swipe 300 500 800 1000 700; sleep 2; shot 04-panah; tap Urungkan 2; tap Ulangi 2; simpan foto "panah dan lingkaran" "warna=?"
buka abu.jpg; tap Stiker; tap "😂"; sleep 1; shot 05-stiker; cari "Hapus stiker"; read CX CY < <(python3 - <<'PY'
from PIL import Image
i=Image.open('hasil/05-stiker.png').convert('RGB');P=[(x,y) for y in range(300,1500,4) for x in range(100,980,4) if max(i.getpixel((x,y)))-min(i.getpixel((x,y)))>120]
print(sum(p[0] for p in P)//max(1,len(P)),sum(p[1] for p in P)//max(1,len(P)))
PY
); echo "LOG stiker $CX $CY"; adb shell input swipe $CX $CY $((CX+200)) $((CY+300)) 700; sleep 1; shot 06-geser; tap Selesai 2; simpan foto "stiker digeser" "warna=?" 0.5,0.4=abu 0.5,0.5=abu
buka abu.jpg; tap Teks; adb shell input tap 540 700; sleep 2; adb shell input text Halo; sleep 1; tap OK 2; tap Latar; tap Ramping; shot 07-teks; tap Selesai 2; simpan foto "teks berlatar" "putih=?" "warna=?"
pilih c1.jpg c2.jpg c3.jpg c4.jpg; shot 08-kolase; simpan "kolase 4 foto" ukuran=2160x2700 0.25,0.25=merah 0.75,0.25=hijau 0.25,0.75=biru 0.75,0.75=kuning 0.002,0.5=putih 0.5,0.5=putih
pilih c1.jpg c2.jpg c3.jpg; tap "Besar di atas"; tap 1:1; adb shell input tap 540 500; sleep 1; shot 09-tukar; adb shell input tap 300 1150; sleep 1; shot 10-tukar; simpan "kolase 3, ditukar" ukuran=2160x2160 0.5,0.3=hijau 0.25,0.8=merah 0.75,0.8=biru
pilih c1.jpg quad.jpg; tap "Atas bawah"; shot 11-geser; adb shell input swipe 540 450 540 1400 700; sleep 1; adb shell input swipe 540 450 540 1400 700; sleep 1; shot 12-geser; simpan "geser isi kolase" 0.25,0.05=merah 0.25,0.45=merah 0.75,0.45=hijau 0.5,0.8=merah
buka; lama c1.jpg; tak Kolase "satu foto"; for f in c2 c3 c4 quad; do tap $f.jpg; done; tak Kolase "lima foto"
sudo apt-get install -yq ffmpeg >/dev/null 2>&1; ffmpeg -loglevel error -y -f lavfi -i "color=c=green:s=720x1280:d=2:r=30" -c:v libx264 -pix_fmt yuv420p v.mp4; adb push v.mp4 /sdcard/Movies/v.mp4; scan; sleep 2
pilih v.mp4 c1.jpg; ada "Kolase video" "video dan foto tetap ke kolase video"; tap Teks; tap "Tambah teks"; sleep 1; adb shell input text Halo; sleep 1; tap OK; tap Latar; shot 13-video; tap Simpan 0; for t in $(seq 1 60); do F=$(adb shell ls $P0/Galeri | grep "^Kolase_.*mp4" | head -1 | tr -d '\r'); [ -n "$F" ] && break; sleep 1; done; sleep 1; adb pull "$P0/Galeri/$F" k.mp4; ffmpeg -loglevel error -y -ss 1 -i k.mp4 -frames:v 1 -q:v 2 hasil.jpg; python3 cek.py "kolase video, teks berlatar" ukuran=1080x1920 "0.5,0.5=?" 0.1,0.2=? ; cp hasil.jpg hasil/h-video.jpg
adb logcat -d | grep -E "FATAL|E AndroidRuntime|OutOfMemory|W Galeri" | head -20
