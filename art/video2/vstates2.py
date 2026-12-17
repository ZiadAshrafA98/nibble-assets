import sys,pickle,json,os,math;sys.path.insert(0,'.')
import numpy as np
from PIL import Image
from scene2 import *
from build import mask_of
FR=pickle.load(open('../vid2/all.pkl','rb'))
def key(a): return (a[...,0].astype(np.int32)<<16)|(a[...,1].astype(np.int32)<<8)|a[...,2]|(a[...,3]>0)*(1<<24)
def stable(i):
    a,b,c=FR[max(1,i-1)],FR[i],FR[min(240,i+1)]
    ka,kb,kc=key(a),key(b),key(c);o=b.copy();m=(ka==kc)&(kb!=ka);o[m]=a[m];return o
def pick(a,b,n=11): return [stable(int(round(a+(b-a)*t/(n-1)))) for t in range(n)]
def pp(n): return list(range(n))+list(range(n-2,0,-1))
DX,DY=10,19
def cat(c,f,dx=DX,dy=DY,mirror=False):
    if mirror: f=f[:,::-1]
    c.paste(f,dx,dy)
def base(night=0,bowl_f='fish',milk_f='milk',show_bowl=True,show_milk=True,show_yarn=True):
    c=C();room(c,night);pillow(c)
    if show_bowl: bowl(c,BOWL_X,bowl_f)
    if show_milk: bowl(c,MILK_X,milk_f)
    if show_yarn: yarn(c,YARN_X)
    return c
def simple(a,b,ms,n=11,over=None,**kw):
    fs=pick(a,b,n);out=[]
    for i,f in enumerate(fs):
        c=base(**kw);cat(c,f)
        if over: over(c,i)
        out.append(c)
    return out,pp(n),ms
def S_idle(): return simple(1,26,105)
def S_groom(): return simple(61,80,105)
def S_happy(): return simple(85,99,95,over=lambda c,i:(sparkle(c,110,40),sparkle(c,232,52)) if i%4<2 else None)
def S_curious(): return simple(1,20,110,over=lambda c,i:butterfly(c,120+i*6,30+int(6*math.sin(i)),i))
def S_yawn(): return simple(87,97,130,night=1)
def S_love():
    def ov(c,i):
        hand(c,180+[0,2,4,6,8,10,12,14,16,18,20][i]//2,44)
        for j in range(3):
            y=60-((i*4+j*14)%40)
            if y>8: heart(c,236+j*10,y)
    return simple(77,84,140,over=ov)
def S_stretch(): return simple(103,125,100)
def S_sad(kind):
    fs=pick(193,204);out=[]
    mirror=kind in('hungry','bored')
    for i,f in enumerate(fs):
        c=base(bowl_f='' if kind=='hungry' else 'fish',milk_f='' if kind=='thirsty' else 'milk')
        cat(c,f,dx=(DX+4 if not mirror else 320-316-DX-4+10),mirror=mirror)
        if kind=='bored':
            for j in range((i//3)%4): c.rect(190+j*6,80,192+j*6,82,O)
        elif i%6<3: c.rect(212 if not mirror else 104,70,214 if not mirror else 106,74,(120,180,230))
        out.append(c)
    return out,pp(11),150
def head_x(f):
    ys,xs=np.where(f[...,3]>0);return xs.max()
def S_eat(drink=False):
    fs=pick(113,125);low=max(range(len(fs)),key=lambda i:np.where(fs[i][...,3]>0)[0].max())
    f=fs[low];hx=head_x(f);out=[]
    # eating: chewing nods, crumbs fly, the fish pile shrinks. drinking: steady laps, milk drops, the level falls.
    nod=[0,2,3,1,0,2,3,1,0,2,3] if not drink else [0,1,0,1,0,1,0,1,0,1,0]
    for i in range(11):
        c=base(show_bowl=drink,show_milk=not drink,show_yarn=not drink)
        if drink: cat(c,f,dx=MILK_X+4-hx,dy=DY+8+nod[i])
        else: cat(c,f,dx=BOWL_X-4-(315-hx),dy=DY+8+nod[i],mirror=True)
        if drink:
            bowl(c,MILK_X,'milk',lv=3-i//4)
            if i%2: c.rect(MILK_X-12,FLOORY-22,MILK_X-10,FLOORY-20,(255,255,255));c.rect(MILK_X+8,FLOORY-24,MILK_X+10,FLOORY-22,(255,255,255))
        else:
            bowl(c,BOWL_X,'fish',n=7-i//2)
            if nod[i]==3:
                for (x,y) in [(BOWL_X+22,FLOORY-26),(BOWL_X+28,FLOORY-20),(BOWL_X-20,FLOORY-24)]: c.rect(x,y,x+2,y+2,(240,150,80))
        out.append(c)
    return out,list(range(11)),150
def S_play():
    fs=pick(155,187);out=[]
    for i,f in enumerate(fs):
        c=base(show_yarn=False)
        yarn(c,YARN_X+[0,0,0,0,0,6,10,12,12,10,6][i],rot=i*.5)
        cat(c,f,dx=-28)
        out.append(c)
    return out,list(range(11)),150
def S_sleep(night=1):
    fs=pick(207,240);out=[]
    for f in fs: c=base(night=night);cat(c,f);out.append(c)
    return out,list(range(11)),200
STATES={'idle':S_idle,'happy':S_happy,'hungry':lambda:S_sad('hungry'),'thirsty':lambda:S_sad('thirsty'),'lonely':lambda:S_sad('lonely'),
 'bored':lambda:S_sad('bored'),'eat':S_eat,'drink':lambda:S_eat(True),'love':S_love,'play':S_play,'groom':S_groom,'curious':S_curious,
 'yawn':S_yawn,'sleep':S_sleep,'nap':lambda:S_sleep(0),'stretch':S_stretch}
if __name__=='__main__':
    out=sys.argv[1];k=int(sys.argv[2]);os.makedirs(out,exist_ok=True);meta={}
    sheet=Image.new('RGB',(320*4,180*4))
    only=sys.argv[3:] or list(STATES)
    for i,n in enumerate(only):
        cs,seq,ms=STATES[n]();ims=[c.img(k).convert('RGB') for c in cs];meta[n]={'seq':seq,'ms':ms}
        for j,im in enumerate(ims): im.save(f'{out}/nib_{n}_{j}.png',optimize=True)
        g=[ims[s] for s in seq];g[0].save(f'{out}/{n}.gif',save_all=True,append_images=g[1:],duration=ms,loop=0)
        sheet.paste(cs[4].img(1).convert('RGB'),((i%4)*320,(i//4)*180))
    sheet.save(f'{out}/sheet.png');json.dump(meta,open(f'{out}/meta.json','w'))
