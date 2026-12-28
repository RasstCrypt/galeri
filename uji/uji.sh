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
tap(){ if cari "$1"; then adb shell input tap $XY; echo "OK tap $1"; else case "$1" in "Tanpa suara") C="194 2124";; "Ambil frame jadi foto") C="817 2124";; "Tampil utuh") C="468 2124";; "Pindahkan ke album") C="321 2113";; Terapkan) C="889 2132";; Selesai) C="904 2132";; "Balik mendatar") C="340 2132";; "Balik tegak") C="769 2132";; *) C="";; esac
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
scan(){ for q in 1 2 3 4 5; do adb shell content call --method scan_volume --uri content://media --arg external_primary 2>&1 | grep -q "Result" && break; echo "LOG scan ulang"; sleep 5; done; }
cek(){ if adb shell "$2" >/dev/null 2>&1; then echo "LULUS $1"; else echo "SALAH $1"; fi; }
md(){ adb shell md5sum "'$1'" 2>/dev/null | cut -d' ' -f1; }
sudo apt-get install -yq ffmpeg >/dev/null 2>&1; pip install -q pillow --break-system-packages 2>/dev/null || pip install -q pillow; ffmpeg -version | head -1
E="-c:v libx264 -pix_fmt yuv420p -g 30 -r 30 -loglevel error -y"
# A: 6 detik mendatar, merah lalu (detik 3) kuning, ada suara. B: 2,5 detik tegak, hijau lalu (detik 1) biru, tanpa suara
ffmpeg -f lavfi -i "color=c=red:s=1280x720:d=3" -f lavfi -i "color=c=yellow:s=1280x720:d=3" -f lavfi -i "sine=440:d=6" -filter_complex "[0][1]concat=n=2:v=1[v]" -map "[v]" -map 2 -c:a aac $E a.mp4
ffmpeg -f lavfi -i "color=c=green:s=720x1280:d=1" -f lavfi -i "color=c=blue:s=720x1280:d=1.5" -filter_complex "[0][1]concat=n=2:v=1[v]" -map "[v]" $E b.mp4
cat > cekv.py <<'PY'
import sys,subprocess,json
from PIL import Image
W={'merah':(254,0,0),'kuning':(254,254,0),'hijau':(0,128,0),'biru':(0,0,254),'hitam':(0,0,0),'putih':(255,255,255)}
f,ket=sys.argv[1:3]; j=json.loads(subprocess.run(['ffprobe','-v','error','-show_streams','-show_format','-of','json',f],capture_output=True,text=True).stdout or '{}')
S=j.get('streams',[]);v=next((s for s in S if s['codec_type']=='video'),None)
if not v: print('SALAH',ket,'tidak ada video');sys.exit()
rot=abs(int(float(next((d.get('rotation',0) for d in v.get('side_data_list',[]) if 'rotation' in d),0))));w,h=v['width'],v['height']
if rot%180: w,h=h,w
def warna(t,x,y):
    subprocess.run(['ffmpeg','-y','-loglevel','error','-ss',str(t),'-i',f,'-frames:v','1','fr.png']);im=Image.open('fr.png').convert('RGB');p=im.getpixel((int(im.width*x),int(im.height*y)))
    return min(W,key=lambda n:sum(abs(a-b) for a,b in zip(W[n],p)))
for t in sys.argv[3:]:
    k,x=t.split('=',1)
    try:
        if k=='ukuran': g=f'{w}x{h}';ok=g==x
        elif k=='durasi': g=float(j['format']['duration']);ok=abs(g-float(x))<0.25
        elif k=='suara': g='ada' if any(s['codec_type']=='audio' for s in S) else 'tidak';ok=g==x
        else: a,b,c=map(float,k.split(','));g=warna(a,b,c);ok=g==x
    except Exception as e: g=str(e)[:80];ok=False
    print('LULUS' if ok else 'SALAH',ket,k,g,'' if ok else 'harusnya '+x)
PY
adb install -r app/build/outputs/apk/release/app-release.apk; adb root; sleep 4; adb wait-for-device
P0=/sdcard/Pictures; adb shell mkdir -p $P0/Galeri /sdcard/Movies; adb push a.mp4 /sdcard/Movies/a.mp4; adb push b.mp4 /sdcard/Movies/b.mp4; adb push uji/kucing.jpg $P0/kucing.jpg; scan
for x in READ_MEDIA_IMAGES READ_MEDIA_VIDEO READ_MEDIA_VISUAL_USER_SELECTED READ_EXTERNAL_STORAGE ACCESS_MEDIA_LOCATION; do adb shell pm grant $P android.permission.$x 2>/dev/null; done
sleep 3; adb logcat -c
buka(){ adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 4; }
hasil(){ # nama-lokal; tunggu file baru lalu tarik dan hapus
  F=""; for t in $(seq 1 90); do F=$(adb shell ls $P0/Galeri 2>/dev/null | grep -E "\.(mp4|jpg)" | head -1 | tr -d '\r'); [ -n "$F" ] && break; sleep 1; done; echo "simpan $1 $t detik"; [ -z "$F" ] && shot gagal-$1; sleep 1; rm -f $1; adb pull "$P0/Galeri/$F" $1 >/dev/null 2>&1; adb shell content delete --uri content://media/external/file --where "\"_display_name='$F'\"" >/dev/null 2>&1; adb shell rm -f "$P0/Galeri/$F"; }
isi(){ sleep 1; adb shell input text "$1"; sleep 1; }
buka; tap a.mp4 2; tap Edit 3; shot 01-edit; cari "Potongan"; echo "LOG Potongan $XY"; Y=${XY#* }
adb shell input swipe 60 $Y 300 $Y 600; sleep 1; shot 02-potong; cari "*hasil*" ; grep -oE 'text="[0-9:,]+ sampai[^"]*"' u.xml | sed 's/^/LOG /'
D=$(grep -oE 'hasil [0-9:,]+' u.xml | sed 's/hasil 0://;s/,/./'); tap Simpan 0; sleep 1; shot 03-ekspor; hasil t1.mp4; python3 cekv.py t1.mp4 potong ukuran=1280x720 durasi=$D suara=ada 0.1,0.5,0.5=merah 4,0.5,0.5=kuning
buka; tap a.mp4 2; tap Edit 3; tap "2×"; tap Simpan 0; hasil t2.mp4; python3 cekv.py t2.mp4 "cepat 2x" durasi=3 suara=ada 1,0.5,0.5=merah 2,0.5,0.5=kuning
buka; tap b.mp4 2; tap Edit 3; tap "0,5×"; tap Simpan 0; hasil t3.mp4; python3 cekv.py t3.mp4 "lambat tanpa audio" durasi=5 suara=tidak ukuran=720x1280 1,0.5,0.5=hijau 4,0.5,0.5=biru
buka; tap a.mp4 2; tap Edit 3; tap "Tanpa suara"; tap Simpan 0; hasil t4.mp4; python3 cekv.py t4.mp4 bisu durasi=6 suara=tidak
buka; tap a.mp4 2; tap Edit 3; adb shell input tap 540 900; sleep 1; tap "Ambil frame jadi foto" 0; hasil f.jpg; python3 -c "
from PIL import Image
i=Image.open('f.jpg');p=i.convert('RGB').getpixel((600,300));print('LULUS' if i.size==(1280,720) and p[0]>200 else 'SALAH','ambil frame',i.size,p)"
kolase(){ buka; lama $1; tap $2; tap Kolase 4; }
kolase a.mp4 b.mp4; shot 04-kolase; tap Teks; tap "Tambah teks"; isi Halo; tap OK 1; shot 05-teks; cari Teks; adb shell input swipe 540 967 540 560 700; sleep 1; shot 06-geser; tap Simpan 1; shot 07-ekspor; hasil k1.mp4
python3 cekv.py k1.mp4 "kolase atas bawah" ukuran=1080x1920 durasi=6; for t in 0.5 2.7 3.5 5.5; do ffmpeg -y -loglevel error -ss $t -i k1.mp4 -frames:v 1 hasil/k1-$t.png; done
A=$(python3 -c "
from PIL import Image
p=Image.open('hasil/k1-0.5.png').convert('RGB').getpixel((540,1700));print('b' if p[1]>90 and p[0]<60 else 'a')"); echo "LOG kotak bawah=$A"
if [ $A = b ]; then T=0.05; B=0.9; else T=0.9; B=0.05; fi
python3 cekv.py k1.mp4 "kolase isi, diulang" 0.5,0.5,$T=merah 5,0.5,$T=kuning 0.5,0.5,$B=hijau 2,0.5,$B=biru 3,0.5,$B=hijau 4.5,0.5,$B=biru
kolase a.mp4 b.mp4; tap Simpan 0; hasil k4.mp4; for t in 0.5 3; do ffmpeg -y -loglevel error -ss $t -i k4.mp4 -frames:v 1 hasil/k4-$t.png; done; python3 cekv.py k4.mp4 "kolase tanpa teks, diulang" 0.5,0.5,$T=merah 5,0.5,$T=kuning 3,0.5,$B=hijau
kolase a.mp4 b.mp4; tap Suara; tap "Tahan gambar terakhir"; tap Teks; tap "Tambah teks"; isi Beku; tap OK 1; tap Simpan 0; hasil k5.mp4; python3 cekv.py k5.mp4 "kolase teks, ditahan" 0.5,0.5,$T=merah 5,0.5,$T=kuning 0.5,0.5,$B=hijau 5,0.5,$B=biru; ffmpeg -y -loglevel error -ss 0.5 -i k5.mp4 -frames:v 1 hasil/k5.png
kolase a.mp4 b.mp4; tap 16:9; tap "Kiri kanan"; tap Tukar; shot 08-lebar; tap Suara; shot 09-suara; tap "Tahan gambar terakhir"; tap "Tanpa suara"; tap Simpan 0; hasil k2.mp4; for t in 0.5 3; do ffmpeg -y -loglevel error -ss $t -i k2.mp4 -frames:v 1 hasil/k2-$t.png; done
if [ $A = b ]; then L=0.95; R=0.05; else L=0.05; R=0.95; fi
python3 cekv.py k2.mp4 "kolase kiri kanan, ditahan" ukuran=1920x1080 durasi=6 suara=tidak 0.5,$L,0.5=merah 5,$L,0.5=kuning 0.5,$R,0.5=hijau 3,$R,0.5=biru 5,$R,0.5=biru
kolase b.mp4 kucing.jpg; tap 1:1; tap "Tampil utuh"; shot 10-foto; tap Simpan 0; hasil k3.mp4; python3 cekv.py k3.mp4 "kolase video dan foto" ukuran=1080x1080 durasi=2.5 suara=tidak; ffmpeg -y -loglevel error -ss 1.5 -i k3.mp4 -frames:v 1 hasil/k3.png
kolase a.mp4 b.mp4; tap Simpan 1; tap Hentikan 2; ada "Kolase video" "batal kembali ke editor"; sleep 3; adb shell ls $P0/Galeri | wc -l | sed 's/^/LOG sisa file /'
adb shell dumpsys package $P | grep -E "INTERNET|NETWORK" | sed 's/^/SALAH izin jaringan /'
adb logcat -d | grep -E "FATAL|E AndroidRuntime|OutOfMemory|W Galeri" | head -40; ls -l app/build/outputs/apk/release/*.apk | sed 's/^/LOG /'
