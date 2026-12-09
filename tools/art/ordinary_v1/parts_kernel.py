"""Authoring kernels for ordinary model-space silhouette families. No runtime file IO."""
import math as M, numpy as np
from meshio_game import Mesh
def section(mesh,x):
 p=mesh.p;q=np.roll(p,-1,axis=1);den=q[:,:,0]-p[:,:,0];a=np.minimum(p[:,:,0],q[:,:,0]);b=np.maximum(p[:,:,0],q[:,:,0])
 m=(x>=a-1e-7)&(x<=b+1e-7)&(abs(den)>1e-9)
 if not m.any():return np.empty((0,3))
 p=p[m];q=q[m];return p+(q-p)*((x-p[:,0])/(q[:,0]-p[:,0]))[:,None]
def norm(v):
 v=np.array(v,float);return v/max(1e-12,np.linalg.norm(v))
def mix(a,b,t):return a*(1-t)+b*t
def step(t):return t*t*(3-2*t)
def L(x,a,b):return max(0.,min(1.,(x-a)/(b-a)))
def P(x,y,z):return np.array([x,y,z])
def fac(mesh,part,pp,uv,ref=None):
 p=np.array(pp,float);u=np.array(uv,float)
 if ref is not None and np.dot(np.cross(p[1]-p[0],p[2]-p[0]),ref)<0:p=p[::-1];u=u[::-1]
 for j in range(1,len(p)-1):
  vv=p[[0,j,j+1]]
  if np.linalg.norm(np.cross(vv[1]-vv[0],vv[2]-vv[0]))<1e-7:continue
  mesh.append((part,vv,u[[0,j,j+1]]))
def blade_mesh(form,lo,hi,source):
 # Each blade has its own authored width, curve and tip rhythm, not a scaled common mesh.
 profiles={
 'katana':([.00,.12,.30,.52,.72,.82,.90,.96,.986,1],[1,.99,.98,.94,.89,.86,.77,.50,.18,0],[0,-.2,-.75,-.8,0,.7,.75,.2,.1,0],.43,.88),
 'orthodox':([0,.10,.26,.45,.63,.79,.88,.94,.98,1],[1,1.04,1.09,1.1,1.07,1.00,.90,.71,.36,0],[0,-.05,-.25,-.55,-.75,-.65,-.35,0,0,0],.54,1.07),
 'wakizashi':([0,.13,.29,.47,.65,.78,.88,.94,.98,1],[1,1.10,1.15,1.13,1.05,.92,.71,.47,.21,0],[0,.15,.50,.60,.65,.45,.24,.1,0,0],.51,.94),
 'nodachi':([0,.12,.29,.46,.61,.76,.84,.92,.975,1],[1,1.09,1.16,1.16,1.12,1.05,.97,.77,.38,0],[0,-.05,-.28,-.68,-.62,-.20,.1,.25,.15,0],.4,1.21)}
 tx,wk,off,ridge,depth=profiles[form];ls=hi[0]-lo[0];x0=hi[0];ybase=3.45
 src={'katana':9.1,'orthodox':10.0,'wakizashi':8.25,'nodachi':11.0}[form];tipY=float(lo[1])
 breaks=dict(katana=.82,orthodox=.88,wakizashi=.78,nodachi=.84);tipstart=breaks[form]
 mesh=[];rings=[];uvs=[];centers=[]
 def uv(x,y,z):return (1.5+61*(x-lo[0])/ls,1.5+29*L(y,lo[1],hi[1]))
 for i,t in enumerate(tx[:-1]):
  x=x0-ls*t
  # Back ridge follows the old form envelope; the upward edge closes against this back at the point.
  back=(ybase-src/2)+(tipY-(ybase-src/2))*(t**1.78)+off[i]
  w=src*wk[i]
  # Use the native cross section as an envelope, not a new arbitrary curve through the saya.
  # The first tilted root ring extends into the existing collar; sample the complete ring just behind it.
  xx=min(x,hi[0]-.36) if i==0 else x
  vs=section(source,xx)
  if len(vs):
   by0=float(vs[:,1].min());by1=float(vs[:,1].max());clear=min(.18,(by1-by0)*.04)
   low=max(back,by0+clear);high=min(back+w,by1-clear)
   if high-low < .50*(by1-by0):low=by0+clear;high=by1-clear
   back=low;w=high-low

  # The broad polished facet tightens at a deliberately modeled long point, making a true face break.
  rr=ridge + .26*L(t,tipstart,1)
  z=depth*(1-.40*t)*max(.30,1-.66*L(t,tipstart,1))
  # Spine (0), soft back bevel, straight ridge, broad cutting plane and its narrow final turn.
  def side(sign):
   return [P(x,back,sign*z*.25),P(x,back+w*.075,sign*z*.64),P(x,back+w*(rr-.11),sign*z*.70),P(x,back+w*rr,sign*z),P(x,back+w*.84,sign*z*.44)]
  ring=side(1)+[P(x,back+w,0)]+side(-1)[::-1]
  rings.append(ring);uvs.append([uv(*p) for p in ring]);centers.append(P(x,back+w*.49,0))
 for i in range(len(rings)-1):
  for j,p in enumerate(rings[i]):
   k=(j+1)%len(rings[i]);pp=[p,rings[i][k],rings[i+1][k],rings[i+1][j]]
   ref=np.mean(pp,0)-(centers[i]+centers[i+1])*.5;ref[0]=0;fac(mesh,'blade',pp,[uv(*q) for q in pp],ref)
 for j,p in enumerate(rings[0]):
  k=(j+1)%len(rings[0]);pp=[centers[0],p,rings[0][k]];fac(mesh,'blade',pp,[uv(*q) for q in pp],(1,0,0))
 tip=P(lo[0],tipY,0)
 for j,p in enumerate(rings[-1]):
  k=(j+1)%len(rings[-1]);pp=[p,rings[-1][k],tip];ref=np.mean(pp,0)-(2*centers[-1]+tip)/3;ref[0]=0;fac(mesh,'blade',pp,[uv(*q) for q in pp],ref)
 return mesh
def handle_mesh(kind,lo,hi):
 m=[];a,b=lo[0],hi[0];cy0=3.06;cy1=3.61;midZ=(lo[2]+hi[2])/2;R=(hi[1]-lo[1])*.5;Z=(hi[2]-lo[2])*.5
 sig={'wrapped':[.82,.95,1,.84,.90,1,.88], 'swift':[.85,1,.93,.74,.71,.84,.70],'stable':[.88,.96,1,.85,.89,1,.93]}[kind]
 xt=np.array([0,.045,.14,.47,.69,.92,1.]);sign=lambda i:1 if i>=0 else -1
 def point(t,th,extra=0):
  t=float(t);strength=np.interp(t,xt,sig);co,si=M.cos(th),M.sin(th)
  return P(mix(a,b,t),mix(cy0,cy1,t)+(R*strength+extra)*sign(co)*abs(co)**.82,midZ+(Z*strength+extra)*sign(si)*abs(si)**.82)
 def uv(q):return (1.5+45*L(q[0],a,b),59.5+21*L(q[1],lo[1],hi[1]))
 def sleeve(stations,extras):
  n=8;rr=[[point(t,2*M.pi*i/n,ex) for i in range(n)] for t,ex in zip(stations,extras)]
  for i in range(len(rr)-1):
   for j in range(n):
    k=(j+1)%n;pp=[rr[i][j],rr[i][k],rr[i+1][k],rr[i+1][j]]
    t=(stations[i]+stations[i+1])*.5;ref=np.mean(pp,0)-P(mix(a,b,t),mix(cy0,cy1,t),midZ);ref[0]=0
    fac(m,'grip',pp,[uv(v) for v in pp],ref)
  for i,d in [(0,-1),(-1,1)]:
   center=np.mean(rr[i],0)
   for j in range(n):
    pp=[rr[i][j],rr[i][(j+1)%n],center];fac(m,'grip',pp,[uv(v) for v in pp],(d,0,0))
 # A single continuous low poly body; seating/ferrules are not overlapping duplicate cylinders.
 body=[(0,.12),(.022,.24),(.060,-.22),(.14,-.25),(.47,-.25),(.69,-.25),(.91,-.25),(.945,.21),(.98,.20),(1,-.10)]
 if kind=='stable':
  for t in [.26,.56,.78]:body.extend([(t-.036,-.22),(t-.020,.36),(t+.020,.36),(t+.040,-.22)])
 body.sort();sleeve([x for x,y in body],[y for x,y in body])
 if kind in ('wrapped','swift'):
  # The relief braid keeps the same orientation as the grip but gets its own finish.
  # Full sleeve, end fittings and stable's moulded rings stay in the original grip island.
  def braid_uv(q):
   u,v=uv(q);return (u,v+28.0)
  coils=3.20 if kind=='wrapped' else 2.20;ht=.0205 if kind=='wrapped' else .022
  N=int(coils*9.5);sigs=(1,-1) if kind=='wrapped' else (1,)
  for sgn in sigs:
   line=[]
   for i in range(N+1):
    t=mix(.07,.905,i/N);ang=.5+sgn*coils*2*M.pi*(i/N)
    under=.13*M.cos(2*ang+sgn*M.pi/2) if kind=='wrapped' else 0
    strip=[point(t-ht,ang,.01+under),point(t,ang,.56+under),point(t+ht,ang,.02+under)]
    line.append(strip)
   for i in range(N):
    for j in (0,1):
     pp=[line[i][j],line[i][j+1],line[i+1][j+1],line[i+1][j]];ref=np.mean(pp,0)-P(np.mean(pp,0)[0],3.4,midZ);ref[0]=0;fac(m,'grip',pp,[braid_uv(v) for v in pp],ref)

 return m
