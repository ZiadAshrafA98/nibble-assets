import numpy as np, math
import build as B
B.W,B.H=320,180
from build import C, rgba, O, WOOD, WOODD, FLOOR, FLOOR2, WALL, WALL2, flip
W,H=320,180
def ell(cx,cy,rx,ry): return B.ell(cx,cy,rx,ry)
def poly(p): return B.poly(p)
def room(c,night):
    for y in range(124):
        for x in range(W):
            stripe=(x//12)%4==0
            c.a[y,x]=rgba(WALL2 if stripe else WALL) if not night else rgba((226,212,196) if stripe else (232,220,204))
    c.rect(0,120,W,128,WOOD);c.rect(0,119,W,120,O);c.rect(0,128,W,129,WOODD);c.rect(0,121,W,122,(206,152,104))
    for y in range(129,H):
        for x in range(W):
            seam=(y-129)%10==9 or (x+((y-129)//10)*37)%70==0
            c.a[y,x]=rgba(FLOOR2 if seam else FLOOR)
    x0,y0,x1,y1=28,14,96,76
    c.rect(x0-5,y0-5,x1+5,y1+5,O);c.rect(x0-4,y0-4,x1+4,y1+4,WOOD);c.rect(x0-4,y0-4,x1+4,y0-2,(206,152,104))
    for y in range(y0,y1):
        for x in range(x0,x1):
            if night: c.a[y,x]=rgba((44,52,98) if y<44 else (60,70,122))
            else: c.a[y,x]=rgba((150,200,236) if y<44 else (178,218,242))
    c.rect(x0-1,y0-1,x1+1,y0,O);c.rect(x0-1,y1,x1+1,y1+1,O);c.rect(x0-1,y0,x0,y1,O);c.rect(x1,y0,x1+1,y1,O)
    mx,my=(x0+x1)//2,(y0+y1)//2
    c.rect(x0,my-2,x1,my+2,WOOD);c.rect(mx-2,y0,mx+2,y1,WOOD)
    c.rect(x0,my-3,x1,my-2,O);c.rect(x0,my+2,x1,my+3,O);c.rect(mx-3,y0,mx-2,y1,O);c.rect(mx+2,y0,mx+3,y1,O)
    if night:
        c.shape(ell(80,27,7,7),(250,240,190));c.shape(ell(84,24,6,6),(44,52,98)) 
        for (x,y) in [(36,22),(54,34),(42,60),(72,66),(88,54),(60,20),(40,40),(86,40)]: c.px(x,y,(255,250,220));c.px(x+1,y,(255,250,220))
    else:
        c.shape(ell(80,27,7,7),(255,214,110),(240,180,70),(255,236,160))
        c.shape(ell(46,60,8,4),(255,255,255),(226,236,246));c.shape(ell(53,58,6,5),(255,255,255),(226,236,246))
    c.rect(x0-10,y1+5,x1+10,y1+11,WOOD);c.rect(x0-10,y1+11,x1+10,y1+12,O);c.rect(x0-11,y1+4,x1+11,y1+5,O)
    c.rect(x0-11,y1+5,x0-10,y1+12,O);c.rect(x1+10,y1+5,x1+11,y1+12,O);c.rect(x0-10,y1+5,x1+10,y1+6,(206,152,104))
    # plant
    c.shape(poly([(278,98),(306,98),(302,126),(282,126)]),(196,110,74),(160,84,56),(220,140,96))
    c.rect(276,96,308,101,(206,120,82));c.rect(275,95,309,96,O);c.rect(275,101,309,102,O);c.rect(275,96,276,101,O);c.rect(308,96,309,101,O)
    for (x,y,rx,ry) in [(284,80,5,13),(300,78,5,13),(292,70,5,17),(276,90,7,5),(308,90,7,5)]:
        c.shape(ell(x,y,rx,ry),(124,184,86),(90,150,66),(170,214,120))
    for (x,y) in [(292,60),(292,64),(292,68),(292,72),(292,76),(284,74),(284,78),(300,72),(300,76)]: c.px(x,y,(90,150,66))
def pillow(c,cx=160,cy=158):
    c.shape(ell(cx,cy,66,14),(246,150,166),(222,112,136),(255,190,200))
    c.shape(ell(cx,cy-2,56,9),(250,166,180))
    for x in range(cx-58,cx+60,7): c.px(x,cy+6,(222,112,136))
BOWL_X,YARN_X,MILK_X=58,232,276
FLOORY=170
def bowl(c,cx,fill,y=FLOORY,n=7,lv=3):
    c.shape(poly([(cx-19,y-14),(cx+19,y-14),(cx+15,y),(cx-15,y)]),(116,162,200),(70,110,160),(150,192,222))
    c.rect(cx-18,y-14,cx+19,y-12,(170,206,230))
    c.rect(cx-6,y-7,cx+7,y-6,(70,110,160))
    if fill=='fish':
        for i,x in enumerate(list(range(cx-14,cx+15,5))[:n]): c.shape(ell(x,y-15-(i%2)*2,3,2.4),(240,150,80),(206,112,56),(255,190,120))
    elif fill=='milk':
        c.rect(cx-16,y-16+(3-lv),cx+17,y-13,(255,255,255));c.rect(cx-16,y-17,cx+17,y-16,O);c.rect(cx-17,y-16,cx-16,y-13,O);c.rect(cx+17,y-16,cx+18,y-13,O)
def yarn(c,cx,y=FLOORY,rot=0):
    c.shape(ell(cx,y-9,9,9),(214,64,74),(170,40,56),(240,120,120))
    for k in range(4):
        a=rot+k*.8
        for i in range(-7,8):
            x=cx+math.cos(a)*i-math.sin(a)*(k-1.5)*3.4;yy=y-9+math.sin(a)*i+math.cos(a)*(k-1.5)*3.4
            if (x-cx)**2+(yy-y+9)**2<64: c.px(x,yy,(170,40,56))
    for i in range(10): c.px(cx-10-i,y-1+(i//4),(170,40,56))
def heart(c,x,y):
    pts=[(1,0),(2,0),(4,0),(5,0),(0,1),(1,1),(2,1),(3,1),(4,1),(5,1),(6,1),(0,2),(1,2),(2,2),(3,2),(4,2),(5,2),(6,2),(1,3),(2,3),(3,3),(4,3),(5,3),(2,4),(3,4),(4,4),(3,5)]
    from scipy import ndimage
    m=np.zeros((H,W),bool)
    for dx,dy in pts:
        if 0<=y+dy<H and 0<=x+dx<W: m[y+dy,x+dx]=True
    ol=ndimage.binary_dilation(m)&~m;c.a[ol]=rgba(O);c.a[m]=rgba((240,96,120));c.px(x+1,y+1,(255,190,200));c.px(x+2,y+1,(255,190,200))
def sparkle(c,x,y):
    for d in range(-4,5): c.px(x+d,y,(255,214,110));c.px(x,y+d,(255,214,110))
    for d in(-1,0,1):
        for e in(-1,0,1): c.px(x+d,y+e,(255,236,160))
    c.px(x,y,(255,255,255))
def hand(c,cx,cy):
    c.shape(ell(cx,cy,17,8),(252,226,196),(232,196,160),(255,240,220))
    for i in range(4): c.shape(ell(cx-10+i*6.5,cy+7,3,4),(252,226,196),(232,196,160))
    c.shape(ell(cx-20,cy-6,10,7),(252,226,196),(232,196,160))
def butterfly(c,x,y,f):
    w=[4,2,0,2][f%4]
    for d in(-1,1):
        for i in range(1,w+3):
            for j in range(4): c.px(x+d*i,y-2+j,(244,160,200))
        c.px(x+d*2,y+2,(160,120,220));c.px(x+d*2,y+3,(160,120,220))
    for j in range(5): c.px(x,y-2+j,O)
