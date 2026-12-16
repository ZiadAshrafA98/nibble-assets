import sys;sys.path.insert(0,'.')
import build as B
from build import *
cat_play,yarn_l=split_red(SP['play'])
B.YARN=Image.fromarray(yarn_l).crop(Image.fromarray(yarn_l).getbbox());B.YARN=np.array(B.YARN)
SIT=80;CX=80
def base(night=0,bowl_f='fish',milk_f='milk',show_bowl=True,show_milk=True,show_yarn=True,yarn_dx=0):
    c=C();room(c,night);pillow(c)
    if show_bowl: bowl(c,BOWL_X,bowl_f)
    if show_milk: bowl(c,MILK_X,milk_f)
    if show_yarn: yarn(c,YARN_X,84,yarn_dx)
    return c
def seq(sp,pattern):
    """n normal, d head dip, b blink, B blink + dip."""
    return [{'n':sp,'d':head_dip(sp),'b':blink(sp),'B':head_dip(blink(sp))}[k] for k in pattern]
def S_idle():
    fr=seq(SP['front'],'nnddnnbn')+seq(SP['sit_tq'],'nnddnbnn')
    out=[]
    for s in fr: c=base();c.put(s,CX,SIT);out.append(c)
    return out
def S_happy():
    out=[]
    for f,h in enumerate([0,-2,-4,-5,-4,-2,0,0]):
        c=base();c.put(SP['happy'],CX,SIT+h)
        if f in(2,3,4): sparkle(c,CX-26,26);sparkle(c,CX+27,22)
        out.append(c)
    return out
def S_sad(kind):
    sp=SP['loaf'] if kind=='bored' else SP['sad']
    if kind=='thirsty': sp=flip(sp)
    out=[]
    for f,k in enumerate(seq(sp,'nnddnnbn')):
        c=base(bowl_f='' if kind=='hungry' else 'fish',milk_f='' if kind=='thirsty' else 'milk');c.put(k,CX,SIT)
        if kind!='bored' and f%4<2: c.px(CX+20,SIT-sp.shape[0]-2,(120,180,230));c.px(CX+20,SIT-sp.shape[0]-1,(120,180,230))
        if kind=='bored':
            for i in range(f//2 % 4): c.px(CX+24+i*3,SIT-42,O)
        out.append(c)
    return out
def S_eat(mirror=False):
    sp=SP['eat'];h,w=sp.shape[:2]
    out=[]
    for f in range(8):
        s=shift(sp,0,0,int(w*.45),h-9,1) if f%2 else sp
        if mirror: s=flip(s)
        c=base(show_bowl=mirror,show_milk=not mirror,show_yarn=not mirror)
        # line the sprite's own bowl up with the scene bowl
        if not mirror: c.paste(s,BOWL_X-10,84-h+1)
        else: c.paste(s,MILK_X+10-w,84-h+1)
        if f%2: c.px((BOWL_X if not mirror else MILK_X)-12,71,(255,255,255) if mirror else (240,150,80))
        out.append(c)
    return out
def S_love():
    out=[]
    for f in range(8):
        s=SP['content'] if f%4<2 else head_dip(SP['content'])
        c=base();c.put(s,CX,SIT)
        hand(c,CX-2+[0,3,6,3,0,3,6,3][f],SIT-52)
        for i in range(3):
            y=26-((f*3+i*7)%20);x=CX+22+i*5
            if y>6: heart(c,x,y)
        out.append(c)
    return out
def S_play():
    cp,yl=flip(cat_play),flip(yarn_l)
    ys,xs=np.where(yl[...,3]>0);x0=YARN_X-(xs.min()+xs.max())//2
    top=84-cp.shape[0]+1
    out=[]
    for f in range(8):
        dx=[0,1,2,1,0,-1,-2,-1][f];bob=[0,0,-1,-1,0,0,-1,-1][f]
        c=base(show_yarn=False)
        c.paste(cp,x0,top+bob);c.paste(yl,x0+dx,top)
        out.append(c)
    return out
def S_groom():
    out=[]
    for s in seq(SP['groom'],'ndndnbnd'): c=base();c.put(s,CX,SIT);out.append(c)
    return out
def S_curious():
    out=[]
    for f,s in enumerate(seq(SP['surprised'],'nnnnndnn')):
        c=base();c.put(s,CX,SIT);butterfly(c,int(20+f*4),int(16+math.sin(f*1.3)*4),f);out.append(c)
    return out
def S_yawn():
    out=[]
    for k in ['content','content','yawn','yawn','yawn','content','content','content']:
        c=base(night=1);c.put(SP[k],CX,SIT);out.append(c)
    return out
def S_sleep(night=1):
    out=[]
    for f in range(8):
        sp=SP['sleep'];s=shift(sp,0,0,sp.shape[1],sp.shape[0]//2,1) if f in(2,3,4,5) else sp
        c=base(night=night);c.put(s,CX,SIT+1)
        k=f//2;zz(c,CX+12+k*3,SIT-36-k*5,k%2==0)
        if k>1: zz(c,CX+8+k,SIT-30-k*2,False)
        out.append(c)
    return out
def S_stretch():
    out=[]
    for k in ['stretch']*5+['front','front','front']:
        c=base();c.put(SP[k],CX,SIT);out.append(c)
    return out
def S_walk():
    cyc=[SP['walk1'],SP['walk2'],SP['walk3'],SP['walk4']]
    out=[]
    for f in range(16):
        if f<8: x=CX+16-f*4;s=cyc[f%4]
        else: x=CX-16+(f-8)*4;s=flip(cyc[f%4])
        c=base();c.put(s,x,88);out.append(c)
    return out
STATES={'idle':S_idle,'happy':S_happy,'hungry':lambda:S_sad('hungry'),'thirsty':lambda:S_sad('thirsty'),'lonely':lambda:S_sad('lonely'),
 'bored':lambda:S_sad('bored'),'eat':S_eat,'drink':lambda:S_eat(True),'love':S_love,'play':S_play,'groom':S_groom,'curious':S_curious,
 'yawn':S_yawn,'sleep':S_sleep,'nap':lambda:S_sleep(0),'stretch':S_stretch,'walk':S_walk}
if __name__=='__main__':
    out=sys.argv[1];k=int(sys.argv[2]);os.makedirs(out,exist_ok=True)
    names=list(STATES);sheet=Image.new('RGBA',(W*k*4,H*k*5),(255,255,255,255))
    for i,n in enumerate(names):
        fr=[c.img(k) for c in STATES[n]()]
        fr[0].save(f'{out}/{n}.gif',save_all=True,append_images=fr[1:],duration=190,loop=0)
        for j,im in enumerate(fr): im.save(f'{out}/nib_{n}_{j}.png',optimize=True)
        sheet.paste(fr[min(2,len(fr)-1)],((i%4)*W*k,(i//4)*H*k))
    sheet.save(f'{out}/sheet.png')
