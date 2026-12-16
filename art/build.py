import numpy as np, math, os, sys
from PIL import Image
from scipy import ndimage
W,H=160,90
O=(100,46,34)
def rgba(c,a=255): return np.array(list(c)+[a],np.uint8)
SP={n[:-4]:np.array(Image.open('sprites/'+n).convert('RGBA')) for n in os.listdir('sprites')}
EYE={(160,206,112),(84,150,72),(38,30,30),(255,255,250)}
RED={(206,52,62),(150,36,48)}
def mask_of(s,cols): return np.array([[s[y,x,3]>0 and tuple(s[y,x,:3]) in cols for x in range(s.shape[1])] for y in range(s.shape[0])])
def flip(s): return s[:,::-1].copy()
def shift(s,x0,y0,x1,y1,dy):
    """Move the pixels in a box down by dy (a head dip)."""
    t=s.copy();h,w=s.shape[:2];x1=min(x1,w);y1=min(y1,h)
    blk=s[y0:y1,x0:x1].copy()
    if dy>0:
        t[y0:y0+dy,x0:x1]=0
        t[y0+dy:y1,x0:x1]=np.where(blk[:y1-y0-dy,:,3:]>0,blk[:y1-y0-dy],t[y0+dy:y1,x0:x1]) if False else blk[:y1-y0-dy]
    return t
def head_dip(s,frac=.55,dy=1,x0=0,x1=None):
    h,w=s.shape[:2];return shift(s,x0,0,x1 or w,int(h*frac),dy)
def blink(s):
    t=s.copy();m=mask_of(s,EYE);lab,n=ndimage.label(m)
    for i in range(1,n+1):
        ys,xs=np.where(lab==i)
        if len(ys)<4: continue
        t[ys,xs,:3]=(248,174,92)
        yb=ys.max()-1
        for x in range(xs.min(),xs.max()+1): t[yb,x]=rgba(O)
        t[yb-1,xs.min()]=rgba(O);t[yb-1,xs.max()]=rgba(O)
    return t
def split_red(s):
    """Yarn layer (red pixels and the outline around them) and the cat without it."""
    m=mask_of(s,RED);lab,n=ndimage.label(ndimage.binary_dilation(m))
    big=np.argmax(np.bincount(lab.ravel())[1:])+1;m=m&(lab==big)
    ys,xs=np.where(m);x0,x1,y0,y1=max(0,xs.min()-1),xs.max()+2,max(0,ys.min()-1),ys.max()+2
    # yarn ball sits low-left: take the box, cut where it meets the paw
    y=s.copy();c=s.copy();y[:]=0
    region=np.zeros(m.shape,bool);region[y0:y1,x0:x1]=True
    keep=region&( m | (ndimage.binary_dilation(m)&mask_of(s,{O})) )
    y[keep]=s[keep];c[keep]=0
    return c,y
# ---------- canvas ----------
class C:
    def __init__(s): s.a=np.zeros((H,W,4),np.uint8)
    def px(s,x,y,c):
        x,y=int(x),int(y)
        if 0<=x<W and 0<=y<H: s.a[y,x]=rgba(c)
    def rect(s,x0,y0,x1,y1,c): s.a[max(0,y0):y1,max(0,x0):x1]=rgba(c)
    def paste(s,sp,x,y):
        x,y=int(x),int(y);h,w=sp.shape[:2]
        for yy in range(h):
            for xx in range(w):
                if sp[yy,xx,3] and 0<=x+xx<W and 0<=y+yy<H: s.a[y+yy,x+xx]=sp[yy,xx]
    def put(s,sp,cx,bottom): s.paste(sp,cx-sp.shape[1]//2,bottom-sp.shape[0])
    def shape(s,fn,fill,shade=None,light=None):
        """Fill a shape with an outline, a shaded bottom and a light top edge."""
        m=np.zeros((H,W),bool);fn(m)
        ol=ndimage.binary_dilation(m)&~m
        s.a[ol]=rgba(O);s.a[m]=rgba(fill)
        if shade:
            low=m&~np.roll(m,-2,0);s.a[low]=rgba(shade)
        if light:
            top=m&~np.roll(m,1,0);s.a[top]=rgba(light)
    def img(s,k): return Image.fromarray(s.a).resize((W*k,H*k),Image.NEAREST)
def ell(cx,cy,rx,ry):
    def f(m):
        yy,xx=np.mgrid[0:H,0:W];m|=((xx+.5-cx)/rx)**2+((yy+.5-cy)/ry)**2<=1
    return f
def poly(pts):
    from PIL import ImageDraw
    def f(m):
        im=Image.new('1',(W,H));ImageDraw.Draw(im).polygon(pts,fill=1);m|=np.array(im)
    return f
WALL=(250,236,214);WALL2=(245,228,204);FLOOR=(228,192,150);FLOOR2=(214,174,132);WOOD=(186,134,88);WOODD=(150,104,66)
def room(c,night):
    for y in range(62):
        for x in range(W): c.a[y,x]=rgba(WALL2 if (x//6)%4==0 else WALL) if not night else rgba((226,212,196) if (x//6)%4==0 else (232,220,204))
    c.rect(0,60,W,64,WOOD);c.rect(0,59,W,60,O);c.rect(0,64,W,65,WOODD)
    for y in range(65,H):
        for x in range(W): c.a[y,x]=rgba(FLOOR2 if (x+ (y//6)*17)%40==0 or y%6==0 else FLOOR)
    # window
    x0,y0,x1,y1=14,7,48,38
    c.rect(x0-3,y0-3,x1+3,y1+3,O);c.rect(x0-2,y0-2,x1+2,y1+2,WOOD)
    for y in range(y0,y1):
        for x in range(x0,x1):
            if night: c.a[y,x]=rgba((44,52,98) if y<22 else (60,70,122))
            else: c.a[y,x]=rgba((150,200,236) if y<22 else (178,218,242))
    c.rect(x0,(y0+y1)//2-1,x1,(y0+y1)//2+1,WOOD);c.rect((x0+x1)//2-1,y0,(x0+x1)//2+1,y1,WOOD)
    if night:
        c.shape(ell(41,14,3.5,3.5),(250,240,190));c.shape(ell(55,17,3.4,3.4),(44,52,98)) if False else None
        for (x,y) in [(18,11),(27,17),(21,30),(36,33),(44,27),(30,10)]: c.px(x,y,(255,250,220))
    else:
        c.shape(ell(41,14,3.5,3.5),(255,214,110))
        c.shape(ell(23,30,4,2.2),(255,255,255));c.shape(ell(27,29,3.4,2.6),(255,255,255))
    c.rect(x0-5,y1+3,x1+5,y1+6,WOOD);c.rect(x0-5,y1+6,x1+5,y1+7,O);c.rect(x0-6,y1+2,x1+6,y1+3,O)
    # plant
    c.shape(poly([(140,50),(153,50),(151,63),(142,63)]),(196,110,74),(160,84,56),(220,140,96))
    for (x,y,rx,ry) in [(143,43,3,6),(150,42,3,6),(146,38,3,8),(139,47,3.4,2.6),(154,47,3.4,2.6)]:
        c.shape(ell(x,y,rx,ry),(124,184,86),(90,150,66),(170,214,120))
def pillow(c): c.shape(ell(80,78,32,7),(246,150,166),(222,112,136),(255,190,200)); [c.px(x,79,(222,112,136)) for x in range(54,108,4)]
BOWL_X,MILK_X,YARN_X=30,131,110
def bowl(c,cx,fill):
    c.shape(poly([(cx-10,77),(cx+10,77),(cx+8,84),(cx-8,84)]),(116,162,200),(70,110,160),(150,192,222))
    if fill=='fish':
        for i,x in enumerate(range(cx-7,cx+8,3)): c.shape(ell(x,76-(i%2),1.6,1.4),(240,150,80))
    elif fill=='milk': c.rect(cx-8,76,cx+9,78,(255,255,255))
YARN=None
def yarn(c,cx,bottom,dx=0):
    c.put(YARN,cx+dx,bottom)
def heart(c,x,y):
    pts=[(1,0),(3,0),(0,1),(1,1),(2,1),(3,1),(4,1),(1,2),(2,2),(3,2),(2,3)]
    m=np.zeros((H,W),bool)
    for dx,dy in pts:
        if 0<=y+dy<H and 0<=x+dx<W: m[y+dy,x+dx]=True
    ol=ndimage.binary_dilation(m)&~m;c.a[ol]=rgba(O);c.a[m]=rgba((240,96,120));c.px(x+1,y+1,(255,190,200))
def zz(c,x,y,big=True):
    pts=[(i,0) for i in range(5)]+[(3,1),(2,2),(1,3)]+[(i,4) for i in range(5)] if big else [(i,0) for i in range(3)]+[(1,1)]+[(i,2) for i in range(3)]
    for dx,dy in pts: c.px(x+dx,y+dy,(110,126,200))
def sparkle(c,x,y):
    for dx,dy in [(0,-2),(0,-1),(0,0),(0,1),(0,2),(-2,0),(-1,0),(1,0),(2,0)]: c.px(x+dx,y+dy,(255,214,110))
    c.px(x,y,(255,255,255))
def hand(c,cx,cy):
    c.shape(ell(cx,cy,9,4.5),(252,226,196),(232,196,160),(255,240,220))
    for i in range(4): c.shape(ell(cx-5+i*3.3,cy+4,1.6,2),(252,226,196))
    c.shape(ell(cx-10,cy-3,5,4),(252,226,196))
def butterfly(c,x,y,f):
    w=[2,1,0,1][f%4]
    for d in(-1,1):
        for i in range(1,w+2):
            for j in range(2): c.px(x+d*i,y-1+j,(244,160,200))
        c.px(x+d,y+1,(160,120,220))
    for j in range(3): c.px(x,y-1+j,O)
