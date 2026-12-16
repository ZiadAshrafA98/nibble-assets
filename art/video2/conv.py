from PIL import Image
import numpy as np
from scipy import ndimage
PAL={'bg':(255,255,255),'O':(96,50,32),'F':(241,162,81),'D':(216,124,53),'E':(190,100,42),'L':(250,188,112),'C':(249,232,204),'S':(228,186,150),
 'P':(236,156,134),'N':(226,128,128),'G':(124,192,84),'g':(62,128,58),'K':(30,26,18),'W':(255,255,248),'Z':(60,60,70),'O2':(142,71,36),'O3':(140,99,75),'O4':(166,131,107),'O5':(118,72,48)}
keys=list(PAL);arr=np.array([PAL[k] for k in keys],float)
BASE=['bg','O','O2','O3','O4','F','D','E','L','C','S','P','N']
bidx_arr=np.array([PAL[k] for k in BASE],float)
OX,OY=map(int,open('/tmp/claude-0/s/882522346034/scratchpad/vid2/phase.txt').read().split())
def grid(i):
    a=np.array(Image.open(f'/tmp/claude-0/s/882522346034/scratchpad/vid2/fr/{i:03d}.png').convert('RGB')).astype(float)
    b=a[OY:OY+176*4,OX:OX+316*4].reshape(176,4,316,4,3)
    g=np.median(b[:,1:3,:,1:3].transpose(0,2,1,3,4).reshape(176,316,4,3),axis=2)
    idx=((g[:,:,None]-arr[None,None])**2).sum(-1).argmin(-1)
    bi=((g[:,:,None]-bidx_arr[None,None])**2).sum(-1).argmin(-1)
    k=np.array(keys)[idx].astype(object)
    k[np.isin(k,['O2','O3','O4','O5','Z'])]='O'
    eye=np.isin(k,['G','g','K','W'])
    lab,n=ndimage.label(eye,structure=np.ones((3,3)))
    kc=np.bincount(lab.ravel(),weights=(k=='K').ravel().astype(float),minlength=n+1)
    gc=np.bincount(lab.ravel(),weights=np.isin(k,['G','g']).ravel().astype(float),minlength=n+1)
    good=(kc>=2)&(gc>=3);good[0]=False
    # dark K outside eyes is outline or Z letters
    bad=eye&~good[lab]
    k[bad]=np.array(BASE)[bi[bad]]
    k[np.isin(k,['O2','O3','O4'])]='O'
    k[(k=='K')&~good[lab]]='O'
    out=np.zeros((176,316,4),np.uint8)
    for key in keys:
        if key=='bg': continue
        m=k==key;out[m,:3]=PAL[key];out[m,3]=255
    bgm=(k=='bg')|(k=='W')
    lab2,_=ndimage.label(bgm)
    edge=set(np.unique(np.concatenate([lab2[0],lab2[-1],lab2[:,0],lab2[:,-1]])))-{0}
    out[np.isin(lab2,list(edge))]=0
    # light specks touching the outside become clear, lone pixels removed
    m=out[...,3]>0
    lab3,n3=ndimage.label(m);sz=np.bincount(lab3.ravel());out[(sz[lab3]<6)&m]=0
    return out
