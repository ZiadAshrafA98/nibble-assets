import numpy as np, pickle
from scipy import ndimage
frames=pickle.load(open('vid/frames.pkl','rb'))
def key(a): return (a[...,0].astype(np.int32)<<16)|(a[...,1].astype(np.int32)<<8)|a[...,2]|(a[...,3]>0)*(1<<24)
def stabilize(fr):
    """Per pixel majority over three frames, so quantize flicker settles."""
    out=[]
    for t in range(len(fr)):
        a,b,c=fr[t-1],fr[t],fr[(t+1)%len(fr)]
        ka,kb,kc=key(a),key(b),key(c)
        o=b.copy();m=(ka==kc)&(kb!=ka);o[m]=a[m];out.append(o)
    return out
def diff(a,b): return (key(a)!=key(b)).sum()
def best_loop(fr,lo=12,hi=40):
    best=None
    for L in range(lo,hi+1):
        for t0 in range(0,len(fr)-L):
            d=diff(fr[t0],fr[t0+L])+0.5*diff(fr[t0+1],fr[(t0+L+1)%len(fr)])
            score=d-L*3
            if best is None or score<best[0]: best=(score,t0,L,d)
    return best
loops={}
for n,fr in frames.items():
    _,t0,L,d=best_loop(fr)
    seg=fr[t0:t0+L]
    seg=stabilize(seg)
    loops[n]=(seg,L)
    print(n,t0,L,d)
pickle.dump(loops,open('vid/loops.pkl','wb'))
