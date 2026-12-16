import sys;sys.path.insert(0,'/tmp/claude-0/s/882522346034/scratchpad/ref')
from PIL import Image
import numpy as np
from quant import PAL
from clean import clean
from scipy import ndimage
keys=list(PAL);arr=np.array([PAL[k] for k in keys],float)
BASE=['bg','O','F','D','L','C','S','P']
barr=np.array([PAL[k] for k in BASE],float)
FAM={'G':'eye','g':'eye','K':'eye','W':'eye','R':'red','r':'red','B':'blue','b':'blue'}
def grid(path,box=None):
    im=Image.open(path).convert('RGB').resize((512,288),Image.BOX)
    a=np.array(im).astype(float)
    if box: x0,y0,x1,y1=box;a=a[y0:y1,x0:x1]
    idx=((a[:,:,None]-arr[None,None])**2).sum(-1).argmin(-1)
    bidx=((a[:,:,None]-barr[None,None])**2).sum(-1).argmin(-1)
    lab_k=np.array(keys)[idx]
    fam=np.vectorize(lambda k:FAM.get(k,''))(lab_k)
    out=np.array(lab_k,dtype=object)
    for f in ('eye','red','blue'):
        m=fam==f
        lab,n=ndimage.label(m,structure=np.ones((3,3)))
        sizes=np.bincount(lab.ravel())
        if f=='eye':
            kc=np.bincount(lab.ravel(),weights=(lab_k=='K').ravel().astype(float),minlength=n+1)
            gc=np.bincount(lab.ravel(),weights=np.isin(lab_k,['G','g']).ravel().astype(float),minlength=n+1)
            good=(kc>=2)&(gc>=2)&(sizes<=40);good[0]=False
            small=m&~good[lab]
        else:
            small=m&(sizes[lab]<(15 if f=='red' else 8))
        out[small]=np.array(BASE)[bidx[small]]
    rgba=np.zeros(a.shape[:2]+(4,),np.uint8)
    for k in keys:
        if k=='bg': continue
        m=out==k;rgba[m,:3]=PAL[k];rgba[m,3]=255
    bgm=(out=='bg')|(out=='W')
    lab,_=ndimage.label(bgm)
    edge=set(np.unique(np.concatenate([lab[0],lab[-1],lab[:,0],lab[:,-1]])))-{0}
    rgba[np.isin(lab,list(edge))]=0
    return clean(rgba)
