# Nibble cat, detailed pixel engine. 96x72 grid. Parts are drawn as shaded layers, each with its own outline.
from PIL import Image
import math,os,sys
W,H=128,72
OX=16
RAMP={ # light, base, shade, deep
 'f':[(255,214,150),(249,176,96),(226,140,66),(190,104,50)],
 'c':[(255,252,242),(252,236,212),(232,206,170),(206,172,132)],
 'p':[(255,190,200),(246,150,166),(222,112,136),(190,86,110)],   # pillow pink
 'q':[(170,214,226),(124,184,206),(92,150,180),(70,120,152)],     # bowl blue
 'y':[(255,150,150),(232,96,108),(196,66,86),(160,48,70)],        # yarn red
 'g':[(170,214,120),(124,184,86),(90,150,66),(64,116,50)],        # plant
 'm':[(214,170,120),(186,134,88),(156,106,66),(124,82,50)],       # pot / wood
 'w':[(255,255,255),(255,255,255),(236,236,240),(220,220,228)],
}
FLAT={'o':(76,42,32),'k':(34,26,26),'e':(108,170,92),'E':(70,126,70),'h':(255,255,255),'n':(236,112,132),'b':(246,150,160),
      's':(204,110,52),'t':(232,100,120),'z':(110,126,200),'r':(232,90,122),'R':(255,176,196),'fi':(255,226,150),'bf':(252,236,140),'bw':(255,255,255),
      'wall':(250,236,214),'wall2':(244,226,200),'floor':(226,190,150),'floor2':(210,172,132),'sky':(170,214,240),'sky2':(120,180,230),'win':(255,255,255),'sun':(255,214,110),
      'ng':(40,46,90),'ng2':(60,70,120),'moon':(250,240,190),'st':(255,250,220),'lb':(255,214,140),'bfw':(244,160,200),'bfw2':(160,120,220)}
def blank(): return [[None]*W for _ in range(H)]
class G:
    def __init__(s): s.px=blank()
    def layer(s,fn,shade=True,ol='o'):
        q=blank();fn(q)
        o=[r[:] for r in q]
        if shade:
            for y in range(H):
                for x in range(W):
                    c=q[y][x]
                    if c in RAMP:
                        up=y-1<0 or q[y-1][x] is None; lf=x-1<0 or q[y][x-1] is None
                        dn=y+1>=H or q[y+1][x] is None; dn2=y+2>=H or q[y+2][x] is None; rt=x+1>=W or q[y][x+1] is None
                        t=1
                        if up or (lf and not dn): t=0
                        if dn2 or rt: t=2
                        if dn: t=3
                        o[y][x]=(c,t)
        if ol:
            for y in range(H):
                for x in range(W):
                    if q[y][x] is None and any(0<=y+dy<H and 0<=x+dx<W and q[y+dy][x+dx] is not None for dx,dy in((1,0),(-1,0),(0,1),(0,-1))): o[y][x]=ol
        for y in range(H):
            for x in range(W):
                if o[y][x] is not None: s.px[y][x]=o[y][x]
    def put(s,pts,c):
        for x,y in pts:
            x,y=int(round(x)),int(round(y))
            if 0<=x<W and 0<=y<H: s.px[y][x]=c
    def img(s,scale=1):
        im=Image.new('RGBA',(W,H),(0,0,0,0));p=im.load()
        for y in range(H):
            for x in range(W):
                c=s.px[y][x]
                if c is None: continue
                col=RAMP[c[0]][c[1]] if isinstance(c,tuple) else (RAMP[c][1] if c in RAMP else FLAT[c])
                p[x,y]=col+(255,)
        return im.resize((W*scale,H*scale),Image.NEAREST) if scale>1 else im
def ell(q,cx,cy,rx,ry,c,rot=0):
    ca,sa=math.cos(rot),math.sin(rot)
    for y in range(max(0,int(cy-rx-ry-2)),min(H,int(cy+rx+ry+2))):
        for x in range(max(0,int(cx-rx-ry-2)),min(W,int(cx+rx+ry+2))):
            dx,dy=x+.5-cx,y+.5-cy;u=dx*ca+dy*sa;v=-dx*sa+dy*ca
            if (u/rx)**2+(v/ry)**2<=1: q[y][x]=c
def poly(q,pts,c):
    n=len(pts);ys=[p[1] for p in pts]
    for y in range(max(0,int(min(ys))-1),min(H,int(max(ys))+2)):
        py=y+.5;xs=[]
        for i in range(n):
            (x1,y1),(x2,y2)=pts[i],pts[(i+1)%n]
            if (y1>py)!=(y2>py): xs.append(x1+(py-y1)*(x2-x1)/(y2-y1))
        xs.sort()
        for a,b in zip(xs[::2],xs[1::2]):
            for x in range(max(0,int(math.ceil(a-.5))),min(W,int(math.floor(b-.5))+1)): q[y][x]=c
def bez(P,u):
    if len(P)==3: return ((1-u)**2*P[0][0]+2*u*(1-u)*P[1][0]+u*u*P[2][0],(1-u)**2*P[0][1]+2*u*(1-u)*P[1][1]+u*u*P[2][1])
    a,b,c,d=P;m=1-u
    return (m**3*a[0]+3*m*m*u*b[0]+3*m*u*u*c[0]+u**3*d[0],m**3*a[1]+3*m*m*u*b[1]+3*m*u*u*c[1]+u**3*d[1])
def tube(q,P,r0,r1,c,stripes=None,tip=None,N=30):
    for i in range(N+1):
        u=i/N;x,y=bez(P,u);r=r0+(r1-r0)*u
        col=c
        if tip and u>tip: col='c'
        ell(q,x,y,r,r,col)
    if stripes:
        for u in stripes:
            x,y=bez(P,u);r=r0+(r1-r0)*u
            for k in range(-int(r),int(r)+1): q[int(y+k*.3)][int(x+k*0)]  # placeholder no-op
# ---------- the cat ----------
def ears(q,cx,cy,mode,tw=0):
    # mode: up, flat (sad), back (sleep), perk
    d={'up':0,'perk':-1,'flat':3,'back':2}[mode]
    L=[(cx-11,cy-3),(cx-10+d*1.6,cy-14+d+tw),(cx-3,cy-9)]
    R=[(cx+11,cy-3),(cx+10-d*1.6,cy-14+d),(cx+3,cy-9)]
    poly(q,L,'f');poly(q,R,'f')
def ear_inner(g,cx,cy,mode,tw=0):
    d={'up':0,'perk':-1,'flat':3,'back':2}[mode]
    g.put([(cx-9+d*1.4,cy-11+d+tw),(cx-9+d*1.4,cy-10+d),(cx-8+d*1.4,cy-10+d),(cx-8+d,cy-9+d),(cx-7+d,cy-9+d)],'b')
    g.put([(cx+9-d*1.4,cy-11+d),(cx+9-d*1.4,cy-10+d),(cx+8-d*1.4,cy-10+d),(cx+8-d,cy-9+d),(cx+7-d,cy-9+d)],'b')
def head(g,cx,cy,eyes='open',mouth='smile',ear='up',look=(0,0),blush=1,tw=0,tilt=0):
    def shape(q):
        ears(q,cx,cy,ear,tw)
        ell(q,cx,cy,13,10.5,'f',tilt)
        # cheek fluff
        poly(q,[(cx-13,cy+1),(cx-15,cy+4),(cx-12,cy+4),(cx-13,cy+6),(cx-9,cy+7)],'f')
        poly(q,[(cx+13,cy+1),(cx+15,cy+4),(cx+12,cy+4),(cx+13,cy+6),(cx+9,cy+7)],'f')
        ell(q,cx,cy+4.5,7,4.5,'c')
        ell(q,cx-3.5,cy+3,4,3,'c');ell(q,cx+3.5,cy+3,4,3,'c')
    g.layer(shape)
    ear_inner(g,cx,cy,ear,tw)
    # forehead stripes
    g.put([(cx,cy-9),(cx,cy-8),(cx,cy-7),(cx-3,cy-9),(cx-3,cy-8),(cx+3,cy-9),(cx+3,cy-8),(cx-6,cy-7),(cx+6,cy-7)],'s')
    g.put([(cx-12,cy-1),(cx-11,cy-1),(cx+11,cy-1),(cx+12,cy-1),(cx-12,cy+1),(cx+12,cy+1)],'s')
    lx,ly=look
    for sx in(-1,1):
        ex=cx+sx*5.5+lx;ey=cy+1+ly
        if eyes in('open','wide','sad','up'):
            hgt=4 if eyes!='wide' else 5
            pts=[(int(ex)+dx,int(ey)+dy) for dy in range(-hgt+1,3) for dx in range(-2,2) if not((dx in(-2,1)) and dy in(-hgt+1,2))]
            g.put(pts,'k')
            g.put([(int(ex)+dx,int(ey)+dy) for dx in range(-2,2) for dy in(1,2) if not(dx in(-2,1) and dy==2)],'E')
            g.put([(int(ex)-1,int(ey)+1),(int(ex),int(ey)+1)],'e')
            g.put([(int(ex)-1,int(ey)-hgt+2),(int(ex)-1,int(ey)-hgt+3),(int(ex),int(ey)-hgt+2)],'h');g.put([(int(ex)+1,int(ey)+1)],'h')
            if eyes=='sad': g.put([(int(ex)-2,int(ey)-hgt-1),(int(ex)-1,int(ey)-hgt-1),(int(ex)+sx,int(ey)-hgt-2)] if sx<0 else [(int(ex)+1,int(ey)-hgt-1),(int(ex),int(ey)-hgt-1),(int(ex)-1,int(ey)-hgt-2)],'o')
        elif eyes=='half':
            g.put([(int(ex)+dx,int(ey)+dy) for dx in range(-2,2) for dy in(0,1)],'k');g.put([(int(ex)+dx,int(ey)-1) for dx in range(-2,2)],'o')
        elif eyes=='happy':
            g.put([(int(ex)-2,int(ey)+1),(int(ex)-1,int(ey)),(int(ex),int(ey)),(int(ex)+1,int(ey)+1)],'k')
        elif eyes=='closed':
            g.put([(int(ex)-2,int(ey)),(int(ex)-1,int(ey)+1),(int(ex),int(ey)+1),(int(ex)+1,int(ey))],'k')
    if blush: g.put([(cx-10,cy+4),(cx-9,cy+4),(cx-8,cy+4),(cx+8,cy+4),(cx+9,cy+4),(cx+10,cy+4)] + ([(cx-9,cy+5),(cx+9,cy+5)] if blush>1 else []),'b')
    nx,ny=cx,cy+3
    g.put([(nx-1,ny),(nx,ny),(nx+1,ny),(nx,ny+1)],'n')
    my=ny+2
    if mouth=='smile': g.put([(nx-2,my),(nx-1,my+1),(nx,my),(nx+1,my+1),(nx+2,my)],'o')
    elif mouth=='open': g.put([(nx-1,my),(nx,my),(nx+1,my),(nx-1,my+1),(nx,my+1),(nx+1,my+1)],'k');g.put([(nx,my+1)],'t')
    elif mouth=='chew': g.put([(nx-1,my),(nx,my+1),(nx+1,my)],'o')
    elif mouth=='sad': g.put([(nx-2,my+1),(nx-1,my),(nx,my),(nx+1,my),(nx+2,my+1)],'o')
    elif mouth=='tongue': g.put([(nx-2,my),(nx-1,my+1),(nx,my),(nx+1,my+1),(nx+2,my)],'o');g.put([(nx,my+1),(nx,my+2),(nx-1,my+2)],'t')
    elif mouth=='o': g.put([(nx,my),(nx,my+1)],'k')
    elif mouth=='yawn': g.put([(nx+dx,my+dy) for dx in(-2,-1,0,1,2) for dy in(0,1,2,3) if not(abs(dx)==2 and dy in(0,3))],'k');g.put([(nx-1,my+3),(nx,my+3),(nx+1,my+3),(nx,my+2)],'t')
    # whiskers
    g.put([(cx-15,cy+3),(cx-16,cy+3),(cx-17,cy+2),(cx-15,cy+5),(cx-16,cy+6),(cx+15,cy+3),(cx+16,cy+3),(cx+17,cy+2),(cx+15,cy+5),(cx+16,cy+6)],'o')
def back_stripes(g,pts):
    g.put(pts,'s')
def tail(g,P,tipc=True,r0=3.2,r1=1.8):
    def sh(q):
        N=36
        for i in range(N+1):
            u=i/N;x,y=bez(P,u);r=r0+(r1-r0)*u
            ell(q,x,y,r,r,'c' if (tipc and u>.86) else 'f')
    g.layer(sh)
    for u in(.3,.5,.7):
        x,y=bez(P,u);x2,y2=bez(P,u+.02);r=r0+(r1-r0)*u
        nx,ny=-(y2-y),(x2-x);L=math.hypot(nx,ny) or 1;nx,ny=nx/L,ny/L
        g.put([(x+nx*k,y+ny*k) for k in [i*.5 for i in range(-int(r*2)+1,int(r*2))]],'s')
def paw(q,x,y,rx=3.2,ry=2.4): ell(q,x,y,rx,ry,'c')
def toes(g,x,y): g.put([(x-1,y+1),(x+1,y+1)],(('c',3)))
# ---------- the room ----------
def room(g,night=0,props=('pillow','bowl','yarn','plant','window'),bowl_full=True,yarn_at=(78,58)):
    # wall and floor
    for y in range(H):
        for x in range(W):
            g.px[y][x]=('wall' if (x//8+y//8)%2==0 else 'wall2') if y<52 else ('floor' if (x+y//3)%12<10 else 'floor2')
    g.put([(x,52) for x in range(W)],'floor2')
    if night:
        for y in range(52):
            for x in range(W):
                if g.px[y][x] in('wall','wall2'): g.px[y][x]='wall2'
    if 'window' in props:
        x0,y0,x1,y1=8+OX,8,34+OX,32
        for y in range(y0,y1):
            for x in range(x0,x1):
                g.px[y][x]=('ng' if y<20 else 'ng2') if night else ('sky' if y>16 else 'sky2')
        if night:
            g.put([(x+OX,y) for x,y in [(28,12),(29,12),(28,13),(27,13),(28,14),(29,14),(30,13),(30,12)]],'moon');g.put([(x+OX,y) for x,y in [(12,11),(19,15),(14,22),(24,19),(31,25)]],'st')
        else:
            g.put([(x+OX,y) for x in range(26,31) for y in range(11,16) if (x-28)**2+(y-13)**2<=5],'sun')
            g.put([(x+OX,y) for x in range(11,20) for y in range(22,25) if not(y==22 and x in(11,19))],'win')
        for x in range(x0-1,x1+1): g.put([(x,y0-1),(x,y1),(x,(y0+y1)//2)],'m')
        for y in range(y0-1,y1+1): g.put([(x0-1,y),(x1,y),((x0+x1)//2,y)],'m')
        g.put([(x,y1+1) for x in range(x0-3,x1+3)],'m');g.put([(x,y1+2) for x in range(x0-3,x1+3)],'o')
    if 'plant' in props:
        g.layer(lambda q:(poly(q,[(114,52),(122,52),(121,61),(115,61)],'m')))
        g.layer(lambda q:(ell(q,116,44,3,7,'g',-.4),ell(q,120,43,3,7,'g',.4),ell(q,118,40,2.6,8,'g'),ell(q,113,48,2.6,5,'g',-1.0),ell(q,123,47,2.6,5,'g',1.0)))
def pillow(g,cx=62,cy=58,rx=27,ry=7):
    g.layer(lambda q:(ell(q,cx,cy+3,rx,ry,'p'),ell(q,cx,cy,rx-1,ry-1,'p')))
    g.put([(cx-rx+1,cy+5),(cx-rx,cy+6),(cx+rx-1,cy+5),(cx+rx,cy+6)],'o')
    g.put([(x,cy+3) for x in range(cx-rx+5,cx+rx-4,3)],('p',2))
def bowl(g,cx=74,cy=60,full=True,level=1.0):
    def b(q): poly(q,[(cx-8,cy-3),(cx+8,cy-3),(cx+6,cy+3),(cx-6,cy+3)],'q')
    g.layer(b)
    g.put([(x,cy-3) for x in range(cx-7,cx+8)],('q',0))
    if full and level>0:
        n=max(1,int(level*5))
        g.put([(cx-6+i*3,cy-4-(i%2)) for i in range(n)],'fi');g.put([(cx-5+i*3,cy-4) for i in range(n)],'fi')
        g.put([(cx-6+i*3,cy-5) for i in range(max(0,n-2))],'bf')
    g.put([(cx-2,cy),(cx-1,cy),(cx,cy),(cx+1,cy+1),(cx-1,cy+1)],('q',3))
def milk(g,cx=74,cy=60,level=1.0):
    g.layer(lambda q:poly(q,[(cx-8,cy-3),(cx+8,cy-3),(cx+6,cy+3),(cx-6,cy+3)],'q'))
    if level>0: g.put([(x,cy-3) for x in range(cx-7,cx+8)],'bw');g.put([(x,cy-2) for x in range(cx-6,cx+7) if level>.4],'bw')
def yarn(g,cx,cy,rot=0,r=4.5):
    g.layer(lambda q:ell(q,cx,cy,r,r,'y'))
    for k in range(3):
        a=rot+k*1.05
        g.put([(cx+math.cos(a)*i*.9-math.sin(a)*(k-1)*1.6,cy+math.sin(a)*i*.9+math.cos(a)*(k-1)*1.6) for i in range(-3,4)],('y',3))
def heart(g,x,y):
    g.put([(x,y),(x+2,y),(x-1,y+1),(x,y+1),(x+1,y+1),(x+2,y+1),(x+3,y+1),(x,y+2),(x+1,y+2),(x+2,y+2),(x+1,y+3)],'r');g.put([(x,y+1)],'R')
def zz(g,x,y,s=1):
    if s==1: g.put([(x+i,y) for i in range(4)]+[(x+2,y+1),(x+1,y+2)]+[(x+i,y+3) for i in range(4)],'z')
    else: g.put([(x+i,y) for i in range(3)]+[(x+1,y+1)]+[(x+i,y+2) for i in range(3)],'z')
def butterfly(g,x,y,f):
    w=[2,1,0,1][f%4]
    g.put([(x,y),(x,y+1),(x,y+2)],'o')
    g.put([(x-1-i,y-(w>0)+j) for i in range(w+1) for j in range(2)]+[(x+1+i,y-(w>0)+j) for i in range(w+1) for j in range(2)],'bfw')
    g.put([(x-1,y+2),(x+1,y+2)],'bfw2')
