import pycolmap as p,numpy as np,cv2,json,time
t0=time.time();r=p.Reconstruction('sp/1')
ims=sorted([i for i in r.images.values() if i.has_pose],key=lambda i:i.name);K=list(r.cameras.values())[0].params
Rcw=[i.cam_from_world().rotation.matrix() for i in ims];C=np.array([i.projection_center() for i in ims])
P=[];V=[]
for q in r.points3D.values():
    if q.error<2 and q.track.length()>=3:P.append(q.xyz);V.append(sorted({e.image_id for e in q.track.elements}))
P=np.array(P);print(len(P),'Punkte')
# 1) Lotrechte: Linien in den Bildern, deren Fluchtpunkt unten/oben liegt
up=-np.mean([R[1] for R in Rcw],0);up/=np.linalg.norm(up)
N=[];L=[]
for im,R in zip(ims,Rcw):
    g=cv2.imread('im/'+im.name,0);l=cv2.createLineSegmentDetector().detect(cv2.resize(g,(960,540)))[0]
    if l is None:continue
    l=l.reshape(-1,4)*2;ln=np.hypot(l[:,0]-l[:,2],l[:,1]-l[:,3]);l=l[ln>110];ln=ln[ln>110]
    a=np.c_[(l[:,0]-K[1])/K[0],(l[:,1]-K[2])/K[0],np.ones(len(l))];b=np.c_[(l[:,2]-K[1])/K[0],(l[:,3]-K[2])/K[0],np.ones(len(l))]
    n=np.cross(a,b)@R;n/=np.linalg.norm(n,axis=1)[:,None];N.append(n);L.append(ln)
N=np.vstack(N);L=np.hstack(L)   # Ebenennormalen der Linien in Weltkoordinaten; Richtung d erfüllt n·d=0
def richtung(d,tol,it=12):
    for _ in range(it):
        m=np.abs(N@d)<tol;w=L[m];d2=np.linalg.eigh((N[m]*w[:,None]).T@N[m])[1][:,0];d=d2*np.sign(d2@d)
    return d,m
up,m=richtung(up,.06);up,m=richtung(up,.025);print('Lot aus',m.sum(),'Linien')
# 2) Hauptrichtungen der Wände
e=np.cross(up,[1,0,0]);e/=np.linalg.norm(e);f=np.cross(up,e);W=np.arange(0,90,.25);S=[]
R_=~m
for w in W:
    a=np.cos(np.radians(w))*e+np.sin(np.radians(w))*f;b=np.cross(up,a)
    S.append(sum((L[R_]*np.exp(-(np.abs(N[R_]@x)/.012)**2)).sum() for x in(a,b)))
w=np.radians(W[int(np.argmax(S))]);ax=np.cos(w)*e+np.sin(w)*f;az=np.cross(ax,up);M=np.stack([ax,up,az]);print('Hauptrichtung klar?',round(max(S)/np.median(S),2))
X=P@M.T;Cx=C@M.T
# 3) Maßstab vorläufig: Kamerahöhe über Boden = 1,5 m
yb=np.percentile(X[:,1],1.);h=np.median(Cx[:,1])-yb;s=1.5/h;X=(X-[0,yb,0])*s;Cx=(Cx-[0,yb,0])*s
print('Höhen',np.percentile(X[:,1],[0.5,2,50,95,99]).round(2),'Weg',(Cx.max(0)-Cx.min(0)).round(2))
np.savez('welt.npz',X=X,C=Cx,M=M,s=s,yb=yb)
lo=np.percentile(X,0.5,0)-.6;hi=np.percentile(X,99.5,0)+.6;Z=.04;nx,nz=int((hi[0]-lo[0])/Z),int((hi[2]-lo[2])/Z)
H=np.zeros((nz,nx),'f4');hoch=np.zeros((nz,nx),'f4');F=np.zeros((nz,nx),'f4');ix=lambda q:(int((q[0]-lo[0])/Z),int((q[2]-lo[2])/Z))
idx={im.image_id:c for im,c in zip(ims,Cx)}
for q,v in zip(X,V):
    a,b=ix(q)
    if 0<=a<nx and 0<=b<nz:
        H[b,a]+=1
        if q[1]>1.2:hoch[b,a]+=1
    for i in v[::3]:cv2.line(tmp:=np.zeros((nz,nx),'u1'),ix(idx[i]),ix(idx[i]+(q-idx[i])*.96),1,1);F+=tmp
bild=np.full((nz,nx,3),255,'u1');bild[F>2]=(235,245,225)
for q in X:
    a,b=ix(q)
    if 0<=a<nx and 0<=b<nz:bild[b,a]=(40,40,200) if q[1]>1.2 else (200,150,60)
bild=cv2.resize(bild,None,fx=4,fy=4,interpolation=0)
for a,b in zip(Cx[:-1],Cx[1:]):cv2.line(bild,tuple(4*v for v in ix(a)),tuple(4*v for v in ix(b)),(0,140,0),3)
cv2.imwrite('grund.png',bild);print('Rechenzeit',round(time.time()-t0,1),bild.shape,'Raster',lo.round(2),hi.round(2))
# 4) Grundriss: Wandlinien aus Häufungen, Zellen zwischen den Linien per Schnittminimierung innen/außen
from scipy.signal import find_peaks
from scipy.ndimage import gaussian_filter1d
import networkx as nx_
def linien(k):
    a=X[:,k];g=np.arange(lo[k],hi[k],.02);w=np.where((X[:,1]>1.2)&(X[:,1]<2.6),1.,.25)
    h=gaussian_filter1d(np.histogram(a,np.r_[g,g[-1]+.02],weights=w)[0],2.);p_,_=find_peaks(h,height=np.median(h)+.05*h.std(),distance=14);return [lo[k]]+[g[i]+.01 for i in p_]+[hi[k]]
LX,LZ=linien(0),linien(2);frei=np.cumsum(np.cumsum(np.pad((F>2).astype(float),((1,0),(1,0))),0),1)
def anteil(x0,x1,z0,z1):
    a,b,c,d=[int(np.clip(round(v),0,m)) for v,m in(((x0-lo[0])/Z,nx),((x1-lo[0])/Z,nx),((z0-lo[2])/Z,nz),((z1-lo[2])/Z,nz))]
    return (frei[d,b]-frei[c,b]-frei[d,a]+frei[c,a])/max(1,(b-a)*(d-c))
def beleg(k,wert,u0,u1):
    """Anteil einer Wandstrecke, der durch Punkte auf der Wandebene gestützt ist (10-cm-Stücke, mit Nachbarn)."""
    o=2-k;m=(np.abs(X[:,k]-wert)<.13)&(X[:,1]>.9)&(X[:,1]<2.6);n=max(1,int(round((u1-u0)/.1)));h=np.histogram(X[m,o],n,(u0,u1))[0]>0
    h=np.convolve(h,np.ones(5),'same')>0;return h
G_=nx_.DiGraph();A=len(LX)-1;B=len(LZ)-1;U=np.zeros((B,A))
for b in range(B):
    for a in range(A):
        fl=(LX[a+1]-LX[a])*(LZ[b+1]-LZ[b]);U[b,a]=anteil(LX[a],LX[a+1],LZ[b],LZ[b+1]);u=(U[b,a]-.4)*fl*4
        if a in(0,A-1) or b in(0,B-1):u=-50
        G_.add_edge('s',(b,a),capacity=max(u,0)) if u>0 else G_.add_edge((b,a),'t',capacity=-u)
def kante(p_,q,c):G_.add_edge(p_,q,capacity=c);G_.add_edge(q,p_,capacity=c)
for b in range(B):
    for a in range(A):
        if a+1<A:l=LZ[b+1]-LZ[b];kante((b,a),(b,a+1),l*(1.15-beleg(0,LX[a+1],LZ[b],LZ[b+1]).mean())*.9)
        if b+1<B:l=LX[a+1]-LX[a];kante((b,a),(b+1,a),l*(1.15-beleg(2,LZ[b+1],LX[a],LX[a+1]).mean())*.9)
_,(innen,_)=nx_.minimum_cut(G_,'s','t');I=np.zeros((B,A),bool)
for q in innen:
    if q!='s':I[q]=1
mk=np.zeros((nz,nx),'u1')
for b in range(B):
    for a in range(A):
        if I[b,a]:cv2.rectangle(mk,ix((LX[a],0,LZ[b])),ix((LX[a+1],0,LZ[b+1])),1,-1)
co=max(cv2.findContours(mk,cv2.RETR_EXTERNAL,cv2.CHAIN_APPROX_SIMPLE)[0],key=cv2.contourArea);poly=cv2.approxPolyDP(co,1.5,True)[:,0]*Z+[lo[0],lo[2]]
# auf die Wandlinien einrasten
poly=np.array([[min(LX,key=lambda v:abs(v-q[0])),min(LZ,key=lambda v:abs(v-q[1]))] for q in poly]);
print('Ecken',len(poly));fertig=cv2.imread('grund.png');fehlt=0;ges=0
for a,b in zip(poly,np.roll(poly,-1,0)):
    k=0 if abs(a[0]-b[0])<abs(a[1]-b[1]) else 2;o=1 if k==0 else 0;w=a[0] if k==0 else a[1];u0,u1=sorted((a[o],b[o]));l=u1-u0
    if l<.05:continue
    h=beleg(k,w,u0,u1);ges+=l;fehlt+=l*(1-h.mean());print(f'Wand {"x" if k==0 else "z"}={w:.2f} Länge {l:.2f} m Beleg {h.mean():.0%}')
    for i,j in enumerate(h):
        q0,q1=u0+l*i/len(h),u0+l*(i+1)/len(h);s0,s1=((w,0,q0),(w,0,q1)) if k==0 else((q0,0,w),(q1,0,w));cv2.line(fertig,tuple(4*v+2 for v in ix(s0)),tuple(4*v+2 for v in ix(s1)),(30,30,30) if j else (0,140,255),7)
print(f'Ohne Beleg: {fehlt:.1f} von {ges:.1f} m');cv2.imwrite('grund2.png',fertig)
