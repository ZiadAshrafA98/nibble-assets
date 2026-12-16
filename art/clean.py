from PIL import Image
import numpy as np,glob
O=(100,46,34)
LIGHT={(252,238,214),(226,192,162),(252,198,128),(255,255,250),(246,152,139),(236,110,120)}
FUR={(248,174,92),(220,128,62)}
RED={(206,52,62),(150,36,48)}
def nb(s,y,x,d=4):
    H,W=s.shape[:2]
    L=[(0,1),(1,0),(0,-1),(-1,0)] if d==4 else [(a,b) for a in(-1,0,1) for b in(-1,0,1) if a or b]
    for dy,dx in L:
        yy,xx=y+dy,x+dx
        yield (s[yy,xx] if 0<=yy<H and 0<=xx<W else np.zeros(4,np.uint8))
def clean(s,keep_red=False):
    s=np.pad(s,((1,1),(1,1),(0,0)))
    H,W=s.shape[:2]
    for _ in range(2):
        t=s.copy()
        for y in range(H):
            for x in range(W):
                if not s[y,x,3]: continue
                c=tuple(s[y,x,:3])
                if c in LIGHT and any(n[3]==0 for n in nb(s,y,x)): t[y,x,3]=0
        s=t
    t=s.copy()
    for y in range(H):
        for x in range(W):
            if not s[y,x,3]: continue
            c=tuple(s[y,x,:3])
            if c in FUR and any(n[3]==0 for n in nb(s,y,x)): t[y,x,:3]=O
            if c in RED:
                k=sum(1 for n in nb(s,y,x,8) if n[3] and tuple(n[:3]) in RED)
                if k<3 and not keep_red: t[y,x,:3]=O
    return t
for f in glob.glob('sp/*.png'):
    s=np.array(Image.open(f).convert('RGBA'))
    im=Image.fromarray(clean(s));im.crop(im.getbbox()).save(f)
