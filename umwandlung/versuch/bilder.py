import cv2,os
c=cv2.VideoCapture('video.mp4');n=int(c.get(7));W=n/110;best=(-1,None,0);cur=0;i=0
def fl():
    if best[1] is not None:cv2.imwrite(f'im/{best[2]:05d}.jpg',best[1],[1,94])
while True:
    ok,f=c.read()
    if not ok:break
    if int(i/W)!=cur:fl();best=(-1,None,0);cur=int(i/W)
    s=cv2.Laplacian(cv2.resize(cv2.cvtColor(f,6),(960,540)),cv2.CV_64F).var()
    if s>best[0]:best=(s,f,i)
    i+=1
fl();print(i,len(os.listdir('im')))
import glob,numpy as np
F=sorted(glob.glob('im/*.jpg'))[::7][:16];R=[cv2.resize(cv2.imread(x),(480,270)) for x in F];cv2.imwrite('bogen.jpg',np.vstack([np.hstack(R[k:k+4]) for k in range(0,16,4)]))
