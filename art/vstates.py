import sys,pickle,json;sys.path.insert(0,'.')
import build as B
from build import *
LOOPS=pickle.load(open('../vid/loops.pkl','rb'))
N=20
def take(n,count=N):
    seg,L=LOOPS[n];fr=[seg[int(t*L/count)] for t in range(count)]
    al=np.zeros(fr[0].shape[:2],bool)
    for f in fr: al|=f[...,3]>0
    ys,xs=np.where(al);fr=[f[ys.min():ys.max()+1,xs.min():xs.max()+1] for f in fr]
    return fr, int(L/12*1000/count)
def split_yarn(f):
    try: return split_red(f)
    except Exception: return f,np.zeros_like(f)
SIT=80;CX=80
def base(night=0,bowl_f='fish',milk_f='milk',show_bowl=True,show_milk=True,show_yarn=True):
    c=C();room(c,night);pillow(c)
    if show_bowl: bowl(c,BOWL_X,bowl_f)
    if show_milk: bowl(c,MILK_X,milk_f)
    if show_yarn: c.put(B.YARN,YARN_X,84)
    return c
_cp,_yl=split_red(SP['play']);B.YARN=np.array(Image.fromarray(_yl).crop(Image.fromarray(_yl).getbbox()))
def sit(n,**kw):
    fr,ms=take(n);out=[]
    for f in fr: c=base(**kw);c.put(f,CX,SIT);out.append(c)
    return out,ms,fr
def S_idle(): return sit('front')[:2]
def S_groom(): return sit('groom')[:2]
def S_curious():
    out,ms,_=sit('surprised')
    for i,c in enumerate(out): butterfly(c,int(20+i*2),int(16+math.sin(i*.6)*4),i//2)
    return out,ms
def S_happy():
    out,ms,_=sit('happy')
    for i,c in enumerate(out):
        if (i//3)%2==0: sparkle(c,CX-26,26);sparkle(c,CX+27,22)
    return out,ms
def S_sad(kind):
    fr,ms=take('loaf' if kind=='bored' else 'sad');out=[]
    if kind=='bored':
        for f in fr:
            m=mask_of(f,{(116,162,200),(70,110,160)});f[m]=0
    for i,f in enumerate(fr):
        if kind=='thirsty': f=flip(f)
        c=base(bowl_f='' if kind=='hungry' else 'fish',milk_f='' if kind=='thirsty' else 'milk');c.put(f,CX,SIT)
        if kind=='bored':
            for j in range((i//4)%4): c.px(CX+24+j*3,SIT-42,O)
        out.append(c)
    return out,ms
def S_eat(mirror=False):
    fr,ms=take('eat');out=[]
    m=mask_of(fr[0],{(116,162,200),(70,110,160)});ys,xs=np.where(m);bx=(xs.min()+xs.max())//2;by=ys.max()
    for f in fr:
        h,w=f.shape[:2]
        c=base(show_bowl=mirror,show_milk=not mirror,show_yarn=not mirror)
        if not mirror: c.paste(f,BOWL_X-bx,84-by)
        else: c.paste(flip(f),MILK_X-(w-1-bx),84-by)
        out.append(c)
    return out,ms
def S_love():
    out,ms,_=sit('content')
    for i,c in enumerate(out):
        hand(c,CX-2+int(3*math.sin(i/len(out)*4*math.pi))+3,SIT-52)
        for j in range(3):
            y=26-((i*2+j*7)%20);x=CX+22+j*5
            if y>6: heart(c,x,y)
    return out,ms
def S_play():
    fr,ms=take('play');out=[]
    parts=[split_yarn(flip(f)) for f in fr]
    ys,xs=np.where(parts[0][1][...,3]>0)
    x0=YARN_X-(xs.min()+xs.max())//2;top=84-ys.max()
    for cp,yl in parts:
        c=base(show_yarn=False);c.paste(cp,x0,top);c.paste(yl,x0,top);out.append(c)
    return out,ms
def S_yawn():
    fr,ms=take('yawn');out=[]
    for f in fr: c=base(night=1);c.put(f,CX,SIT);out.append(c)
    return out,ms
def S_sleep(night=1):
    fr,ms=take('sleep');out=[]
    for i,f in enumerate(fr):
        c=base(night=night);c.put(f,CX,SIT+1)
        k=(i//3)%4;zz(c,CX+12+k*3,SIT-36-k*5,k%2==0)
        if k>1: zz(c,CX+8+k,SIT-30-k*2,False)
        out.append(c)
    return out,ms
def S_stretch(): return sit('stretch')[:2]
def S_walk():
    fr,ms=take('walk1',10);out=[]
    for i in range(20):
        f=fr[i%10]
        if i<10: x=CX+15-i*3;s=f
        else: x=CX-15+(i-10)*3;s=flip(f)
        c=base();c.put(s,x,88);out.append(c)
    return out,ms
STATES={'idle':S_idle,'happy':S_happy,'hungry':lambda:S_sad('hungry'),'thirsty':lambda:S_sad('thirsty'),'lonely':lambda:S_sad('lonely'),
 'bored':lambda:S_sad('bored'),'eat':S_eat,'drink':lambda:S_eat(True),'love':S_love,'play':S_play,'groom':S_groom,'curious':S_curious,
 'yawn':S_yawn,'sleep':S_sleep,'nap':lambda:S_sleep(0),'stretch':S_stretch,'walk':S_walk}
if __name__=='__main__':
    out=sys.argv[1];k=int(sys.argv[2]);os.makedirs(out,exist_ok=True);timing={}
    sheet=Image.new('RGBA',(W*k*4,H*k*5),(255,255,255,255))
    for i,n in enumerate(STATES):
        cs,ms=STATES[n]();fr=[c.img(k) for c in cs];timing[n]=ms
        fr[0].save(f'{out}/{n}.gif',save_all=True,append_images=fr[1:],duration=ms,loop=0)
        for j,im in enumerate(fr): im.convert('RGB').save(f'{out}/nib_{n}_{j}.png',optimize=True)
        sheet.paste(fr[3],((i%4)*W*k,(i//4)*H*k))
    sheet.save(f'{out}/sheet.png');json.dump(timing,open(f'{out}/timing.json','w'));print(timing)
