import sys,subprocess
from PIL import Image
Image.MAX_IMAGE_PIXELS=None
W={'merah':(200,40,40),'hijau':(40,160,60),'biru':(40,70,190),'kuning':(210,190,50)}
im=Image.open('hasil.jpg');ex=im.getexif();rgb=im.convert('RGB');w,h=im.size
def near(a,b,t=30): return all(abs(x-y)<t for x,y in zip(a,b))
def nama(p): return next((n for n,c in W.items() if near(p,c)),str(p))
c=[nama(rgb.getpixel(p)) for p in((60,60),(w-60,60),(60,h-60),(w-60,h-60))]
def garis():
    r=[rgb.getpixel((x,400)) for x in range(300,320)]; g=[sum(p) for p in r]; return max(g)-min(g)
def putih():
    s=rgb.resize((w//8,h//8),Image.BOX);P=[(x,y) for y in range(s.height) for x in range(s.width) if min(s.getpixel((x,y)))>240 and not(y<90 and x<90)]
    if not P: return None
    xs=[p[0] for p in P];ys=[p[1] for p in P]; return round((min(xs)+max(xs))/2/s.width,2),round((min(ys)+max(ys))/2/s.height,2),round((max(xs)-min(xs))/s.width,2)
def abu(): return all(max(p)-min(p)<8 for p in rgb.resize((40,60)).getdata())
def tajam():
    r=[sum(rgb.getpixel((x,int(h*.66)))) for x in range(int(w*.37),int(w*.63))]; return max(abs(a-b) for a,b in zip(r,r[6:]))
ket=sys.argv[1]
for t in sys.argv[2:]:
    k,v=t.split('=',1)
    g={'ukuran':lambda:f'{w}x{h}','sudut':lambda:','.join(c),'garis':lambda:'ada' if garis()>150 else f'hilang {garis()}','abu':lambda:str(abu()),
       'kamera':lambda:str(ex.get(271))+' '+str(ex.get_ifd(0x8769).get(36867)),'orientasi':lambda:str(ex.get(274,1) or 1),'putih':lambda:str(putih()),'blur':lambda:'ya' if tajam()<60 else f'tidak {tajam()}',
       'terang':lambda:str(sum(rgb.getpixel((60,60)))>330)}[k]()
    if v=='?': print('LULUS' if g!='None' else 'SALAH',ket,k,g)
    else: print('LULUS' if g==v else 'SALAH',ket,k,g,'' if g==v else 'harusnya '+v)
