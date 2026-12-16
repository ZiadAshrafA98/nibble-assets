from PIL import Image
import numpy as np
PAL={'bg':(255,255,255),'O':(100,46,34),'F':(248,174,92),'D':(220,128,62),'L':(252,198,128),'C':(252,238,214),'S':(226,192,162),
 'P':(246,152,139),'G':(160,206,112),'g':(84,150,72),'K':(38,30,30),'W':(255,255,250),'B':(116,162,200),'b':(70,110,160),'R':(206,52,62),'r':(150,36,48),'T':(236,110,120)}
keys=list(PAL);arr=np.array([PAL[k] for k in keys],float)
def quant(img):
    a=np.array(img.convert('RGB')).astype(float)
    d=((a[:,:,None,:]-arr[None,None])**2).sum(-1)
    idx=d.argmin(-1)
    out=np.zeros(a.shape[:2]+(4,),np.uint8)
    for i,k in enumerate(keys):
        m=idx==i
        if k in('bg',): continue
        out[m,:3]=PAL[k];out[m,3]=255
    # background pixels that are whitish -> transparent; but keep W only if enclosed: treat W as bg if near white region edge
    return out,idx,keys
