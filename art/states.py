import sys,math
sys.path.insert(0,'.')
from eng import *
CX=62
BX,MX,YX=30,104,88
def body_sit(g,cx,by,breathe=0,lean=0):
    # body: pear shape sitting on the pillow, chest fluff
    def sh(q):
        ell(q,cx+lean*.5,by,12,10+breathe*.4,'f')
        ell(q,cx-8+lean*.3,by+5,6.5,5,'f');ell(q,cx+8+lean*.3,by+5,6.5,5,'f')  # haunches
    g.layer(sh)
    def chest(q): ell(q,cx+lean,by-1,6,8+breathe*.4,'c')
    g.layer(chest,ol=None)
    g.put([(cx+lean-2,by-6),(cx+lean,by-5),(cx+lean+2,by-6),(cx+lean-1,by-3),(cx+lean+1,by-3)],('c',0))
    g.put([(cx-11,by-2),(cx-11,by-1),(cx-12,by+1),(cx+11,by-2),(cx+11,by-1),(cx+12,by+1)],'s')
def front_paws(g,cx,by,lift=0,lift2=0,lean=0):
    def sh(q):
        poly(q,[(cx-6+lean,by),(cx-2+lean,by),(cx-2+lean,by+8-lift),(cx-6+lean,by+8-lift)],'c');paw(q,cx-4+lean,by+8-lift)
        poly(q,[(cx+2+lean,by),(cx+6+lean,by),(cx+6+lean,by+8-lift2),(cx+2+lean,by+8-lift2)],'c');paw(q,cx+4+lean,by+8-lift2)
    g.layer(sh)
    g.put([(cx-4+lean,by+9-lift),(cx-5+lean,by+9-lift),(cx+4+lean,by+9-lift2),(cx+3+lean,by+9-lift2)],('c',3))
def scene(f,night=0,bowl_lv=1.0,milk_lv=1.0,yarn_pos=None,yarn_rot=0,show_yarn=True):
    g=G();room(g,night)
    pillow(g)
    bowl(g,BX,62,level=bowl_lv)
    milk(g,MX,62,level=milk_lv)
    if show_yarn: yarn(g,*(yarn_pos or (YX,62)),rot=yarn_rot)
    return g
def S_idle(f,N=8):
    g=scene(f)
    br=math.sin(f/N*2*math.pi)
    sw=math.sin(f/N*2*math.pi)
    tail(g,[(CX+10,58),(CX+22,58),(CX+25,48+sw*2),(CX+21+sw*3,38+sw*1)])
    body_sit(g,CX,47,br)
    front_paws(g,CX,49)
    blink=f==5
    head(g,CX,29+(1 if br<-.5 else 0),eyes='closed' if blink else 'open',ear='up',tw=(-1 if f==2 else 0))
    return g
def S_happy(f,N=8):
    g=scene(f)
    hop=[0,-2,-4,-5,-4,-2,0,0][f]
    sw=math.sin(f/N*4*math.pi)
    tail(g,[(CX+10,58),(CX+20,56),(CX+24+sw*3,42),(CX+18+sw*5,31)])
    body_sit(g,CX,47+hop*.5)
    front_paws(g,CX,49+hop*.5,lift=(6 if f in(2,3,4) else 0))
    head(g,CX,29+hop,eyes='happy',mouth='open',ear='perk',blush=2)
    if f in(2,3,4): g.put([(CX-22,22),(CX-21,21),(CX-20,22),(CX+21,20),(CX+22,19),(CX+23,20)],'sun')
    return g
def S_sad(f,kind):
    g=scene(f,bowl_lv=0 if kind=='hungry' else 1,milk_lv=0 if kind=='thirsty' else 1)
    sw=math.sin(f/8*2*math.pi)
    tail(g,[(CX+10,60),(CX+20,62),(CX+26,62),(CX+30+sw,61)])
    body_sit(g,CX,49)
    front_paws(g,CX,51)
    look={'hungry':(-2,1),'thirsty':(2,1),'lonely':(0,1)}[kind]
    head(g,CX,32,eyes='sad',mouth='sad',ear='flat',look=look,blush=0)
    if kind=='lonely' and f in(2,3,4,5): g.put([(CX-5,36+f-2),(CX-5,37+f-2)],'sky2')
    if f%4<2: g.put([(CX+12,22),(CX+12,23),(CX+11,24),(CX+12,24)],'sky2')
    return g
def S_hungry(f,N=8): return S_sad(f,'hungry')
def S_thirsty(f,N=8): return S_sad(f,'thirsty')
def S_lonely(f,N=8): return S_sad(f,'lonely')
def S_bored(f,N=8):
    g=scene(f)
    flick=[0,0,0,2,4,2,0,0][f]
    tail(g,[(CX+12,58),(CX+22,60),(CX+28,58-flick),(CX+32,54-flick*2)])
    def sh(q): ell(q,CX+2,53,15,7,'f')
    g.layer(sh)
    g.put([(CX+2,47),(CX+5,47),(CX+8,48)],'s')
    def pw(q): paw(q,CX-6,60,3.6,2.4);paw(q,CX+2,60,3.6,2.4)
    g.layer(pw)
    head(g,CX-4,46,eyes='half',mouth='sad' if f<4 else 'smile',ear='flat',blush=0,look=(1,0))
    return g
def crouch(g,C,f,mouth,dip=0):
    sw=math.sin(f/8*2*math.pi)
    tail(g,[(C+6,56),(C+16,54),(C+22,46+sw*2),(C+18+sw*2,40)])
    def sh(q): ell(q,C-2,52,14,8,'f');ell(q,C+8,55,7,5,'f')
    g.layer(sh)
    g.put([(C-1,46),(C+2,46),(C+5,47)],'s')
    def pw(q): paw(q,C-14,61,3.6,2.4);paw(q,C-6,62,3.6,2.4)
    g.layer(pw)
    head(g,C-20,48+dip,eyes='closed',mouth=mouth,ear='up',blush=2)
def mirror_onto(g,c):
    for y in range(H):
        for x in range(W):
            v=c.px[y][W-1-x]
            if v is not None: g.px[y][x]=v
def S_eat(f,N=8):
    g=scene(f,bowl_lv=1-f/N*.8)
    dip=[0,1,2,1,0,1,2,1][f]
    crouch(g,BX+20,f,'chew' if f%2 else 'open',dip)
    if f%2: g.put([(BX-2,38),(BX-1,37),(BX-3,36)],'fi')
    return g
def S_drink(f,N=8):
    g=scene(f,milk_lv=1-f/16,show_yarn=False)
    c=G();crouch(c,W-1-MX+20,f,'tongue' if f%2 else 'smile')
    mirror_onto(g,c)
    if f%2: g.put([(MX-3,53),(MX+2,52)],'bw')
    return g
def S_sleep(f,N=8,night=1):
    g=scene(f,night=night)
    br=math.sin(f/N*2*math.pi)
    # curled donut on the pillow
    def sh(q): ell(q,CX+2,51-br*.5,17,8+br*.5,'f')
    g.layer(sh)
    g.put([(CX-2,45),(CX+3,44),(CX+8,45),(CX+12,47)],'s');g.put([(CX-1,46),(CX+4,45),(CX+9,46)],'s')
    tail(g,[(CX+18,54),(CX+16,60),(CX+2,61),(CX-10,58)],r0=3,r1=2)
    head(g,CX-9,50,eyes='closed',mouth='smile',ear='back',blush=1)
    def pw(q): paw(q,CX-3,57,4,2.4)
    g.layer(pw)
    k=f//2
    zz(g,CX-2+k*2,36-k*3,1 if k%2==0 else 2)
    if k>1: zz(g,CX-6+k,40-k*2,2)
    return g
def S_play(f,N=8):
    ang=f/N*2*math.pi
    yx=YX-12+math.sin(ang)*4;yy=58+abs(math.cos(ang))*-3
    g=scene(f,yarn_pos=(yx,yy),yarn_rot=ang*2)
    # yarn thread
    g.put([(yx-3-i,yy+3+i*.2) for i in range(12)],('y',2))
    sw=math.sin(ang*2)
    tail(g,[(CX-6,56),(CX-16,54),(CX-20,46+sw*3),(CX-16+sw*3,38)])
    def sh(q): ell(q,CX+2,51,13,9,'f');ell(q,CX-6,55,7,5,'f')
    g.layer(sh)
    g.put([(CX-2,44),(CX+1,43),(CX+4,44)],'s')
    reach=[0,3,6,4,1,3,6,3][f]
    def pw(q):
        poly(q,[(CX+8,50),(CX+11,48),(CX+14+reach,52-reach*.6),(CX+11+reach,55-reach*.3)],'c');paw(q,CX+14+reach,53-reach*.5,3,2.4)
        paw(q,CX+6,60,3.4,2.2)
    g.layer(pw)
    head(g,CX+6,38,eyes='wide',mouth='o' if reach>3 else 'smile',ear='perk',look=(2,1),blush=1)
    return g
def S_groom(f,N=8):
    g=scene(f)
    sw=math.sin(f/N*2*math.pi)
    tail(g,[(CX+10,58),(CX+22,58),(CX+24,50),(CX+20+sw*2,42)])
    body_sit(g,CX,47)
    front_paws(g,CX,49,lift2=0)
    lick=[0,1,2,1,0,1,2,1][f]
    head(g,CX-1,29+lick*.5,eyes='closed',mouth='tongue' if lick else 'smile',ear='up',tilt=-.12)
    def pw(q):
        poly(q,[(CX+2,44),(CX+6,44),(CX+4,38-lick),(CX,38-lick)],'c');paw(q,CX+2,36-lick,3.2,2.6)
    g.layer(pw)
    g.put([(CX+1,35-lick),(CX+3,35-lick)],('c',3))
    return g
def S_love(f,N=8):
    g=scene(f)
    sw=math.sin(f/N*2*math.pi)
    tail(g,[(CX+10,58),(CX+20,56),(CX+26,44),(CX+22+sw*2,32)])
    body_sit(g,CX,47,sw)
    front_paws(g,CX,49)
    tilt=[0,.08,.14,.08,0,-.04,0,0][f]
    head(g,CX+int(tilt*10),29,eyes='happy',mouth='smile',ear='back',blush=2,tilt=tilt)
    # petting hand
    hx=CX-4+[0,4,8,4,0,4,8,4][f];hy=14
    def hand(q):
        ell(q,hx,hy,8,4.2,'c');ell(q,hx-8,hy-2,6,3.6,'c')
        for i in range(4): ell(q,hx-4+i*3.2,hy+4,1.6,2.2,'c')
    g.layer(hand)
    for i in range(3):
        y=(24-((f*2+i*5)%16));x=CX+18+i*4-(f%2)
        if y>4: heart(g,x,y)
    return g
def S_yawn(f,N=8):
    g=scene(f,night=1)
    tail(g,[(CX+10,58),(CX+22,58),(CX+24,52),(CX+28,50)])
    body_sit(g,CX,48)
    front_paws(g,CX,50)
    st=[0,1,2,3,3,2,1,0][f]
    head(g,CX,30+st*.4,eyes='closed' if st>1 else 'half',mouth='yawn' if st>1 else ('o' if st else 'smile'),ear='back' if st>1 else 'up',blush=1)
    return g
def S_curious(f,N=8):
    g=scene(f)
    bx=36+[0,4,8,12,16,20,24,28][f]*.5;by=16+math.sin(f)*3
    sw=math.sin(f/N*2*math.pi)
    tail(g,[(CX+10,58),(CX+22,58),(CX+25,48),(CX+23+sw*2,40)])
    body_sit(g,CX,47)
    front_paws(g,CX,49)
    lx=max(-2,min(2,(bx-CX)/6))
    head(g,CX,29,eyes='wide',mouth='o',ear='perk',look=(lx,-1),tilt=-.1 if lx<0 else .1)
    butterfly(g,int(bx),int(by),f)
    return g
def S_nap(f,N=8): return S_sleep(f,N,0)
STATES=[('thirsty',S_thirsty),('lonely',S_lonely),('bored',S_bored),('nap',S_nap),('idle',S_idle),('happy',S_happy),('hungry',S_hungry),('eat',S_eat),('drink',S_drink),('love',S_love),('play',S_play),('groom',S_groom),('curious',S_curious),('yawn',S_yawn),('sleep',S_sleep)]
if __name__=='__main__':
    out=sys.argv[1];sc=int(sys.argv[2]);os.makedirs(out,exist_ok=True)
    from PIL import Image
    sheet=Image.new('RGBA',(W*sc*4,H*sc*4),(255,255,255,255))
    for i,(n,fn) in enumerate(STATES):
        fr=[fn(f).img(sc) for f in range(8)]
        fr[0].save(f'{out}/{n}.gif',save_all=True,append_images=fr[1:],duration=160,loop=0,disposal=2)
        for k,im in enumerate(fr): im.save(f'{out}/{n}_{k}.png')
        sheet.paste(fr[1],((i%4)*W*sc,(i//4)*H*sc))
    sheet.save(f'{out}/sheet.png')
