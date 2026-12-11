"""Authoring recipe for the fictional Blade Tetra Longinus appearance.
Uses selected lacquer and cloth islands already owned by this repo. All blade facets,
fracture, hard-mounted guard, ferrules, butt cap and saya-maker mark are native model art.
Usage: python3 build_longinus.py --reference PATH/TO/src/main/resources/assets/blade_tetra/model/revelation/aeglos --out PATH/TO/package/longinus
"""
import argparse,sys,json,hashlib
from pathlib import Path
from collections import defaultdict,Counter
import numpy as np
from PIL import Image
from inspect_mesh import read,comps
EXPECTED='bbeac08a108a278cbcf31f34b1796afe833994e8100813106c2086f0b8f934b9'
SHA='650b9df1fb9cef7b3d955e8966fa14c259c758ae'
P=lambda x:np.asarray(x,float)
def norm(a):
 l=np.linalg.norm(a,axis=-1,keepdims=True);return a/np.where(l>1e-12,l,1)
def rgbtex(x,y):return (x/256,1-y/256)
def make(xyz,uv,expected=None):
 xyz=P(xyz);uv=P(uv);n=np.cross(xyz[1]-xyz[0],xyz[2]-xyz[0])
 if np.linalg.norm(n)<1e-8:return []
 if expected is not None and np.dot(n,expected)<0:xyz=xyz[[0,2,1]];uv=uv[[0,2,1]];n=-n
 return [(xyz,uv,np.tile(norm(n),(3,1)))]
def quad(xyz,uv,w):
 return make([xyz[i] for i in (0,1,2)],[uv[i] for i in (0,1,2)],w)+make([xyz[i] for i in (2,3,0)],[uv[i] for i in (2,3,0)],w)
def fuv(px,py=120):return [rgbtex(px,py)]*4
def compfaces(v,u,n,fs):return [(v[f[:,0]].copy(),u[f[:,1]].copy(),n[f[:,2]].copy())for f in fs]
def squeeze(x):
 # no change at the hand or the native sheath mouth. Shorten the last part of the sweep only.
 x=np.asarray(x);return x+0.095*np.maximum(0,-x-113)
def deform(fs):
 out=[]
 for v,u,n in fs:
  z=v.copy(); z[:,0]=squeeze(z[:,0]);nn=n.copy(); nn[:,0]/=np.where(v[:,0]<-113,.905,1)
  out.append((z,u,norm(nn)))
 return out
# Centerlines measured directly in the Aeglos reference, including its humped heel and curved point.
# x, native spine/back, native silver cutting edge, half thickness of the original. Higher tier
# has a wider field; Longinus uses the same curve but pulls its cheeks in, not uniform rescaling.
table=P([(-289.74,-22.07,-22.06,.03),(-282,-21.37,-18.54,.53),(-272,-19.97,-14.95,.85),(-262,-18.09,-11.96,1.05),(-249,-15.49,-8.47,1.25),(-235,-12.66,-5.20,1.40),(-219,-9.50,-1.90,1.42),(-204,-6.84,1.12,1.34),(-187,-4.31,3.73,1.38),(-171,-2.54,5.82,1.50),(-152,-.78,7.90,1.66),(-133,.22,9.23,1.71),(-114,.66,10.14,1.60),(-103,.74,10.23,1.61),(-89,.64,10.28,1.47),(-74,.03,10.38,1.88),(-59,-.75,10.23,1.92),(-49,-1.02,9.67,1.60),(-44,.78,7.14,1.04),(-39.4,1.64,5.88,.8),(-35,1.60,5.85,.8)])
def spine(x):return np.interp(x,table[:,0],table[:,1])
def edge(x):return np.interp(x,table[:,0],table[:,2])
def thick(x):return np.interp(x,table[:,0],table[:,3])
def lower(x):
 s,e=spine(x),edge(x);return s+(e-s)*.07
def upper(x):
 s,e=spine(x),edge(x);return e-(e-s)*.065
def point(x,a,zt):
 bot=lower(x);top=upper(x);return P((x,bot+(top-bot)*a,thick(x)*.92*zt))
# Clockwise around circumference: flat back, broad central facets, fine fixed silver edge.
profile=[(0,.13),(.115,.80),(.275,1),(.715,.67),(1,0),(.715,-.67),(.275,-1),(.115,-.80),(0,-.13)]
def slant(a):return 7.15*(a-.5)+.70*(1-abs(2*a-1))
def bladelength(x):return 5+246*(abs(x+35)/254.74)
def buildsection(xs,seams,capkind):
 fs=[];rings=[]
 for i,x in enumerate(xs):
  rings.append([point(x+(slant(t) if i in seams else 0),t,zz) for t,zz in profile])
 for i in range(len(xs)-1):
  for j in range(len(profile)):
   k=(j+1)%len(profile);a,b=profile[j][0],profile[k][0]
   q=[rings[i][j],rings[i+1][j],rings[i+1][k],rings[i][k]]
   def uv(pt,t):
    if j in (1,2,5,6):
     return rgbtex(7+34*(t-.115)/.60,bladelength(pt[0]))
    # fixed fine frost-silver cutting bevel; longitudinal variation from the fixed silver swatch.
    if j in (3,4):return rgbtex(177+16*t,12+26*np.clip((-pt[0]-35)/254,0,1))
    return rgbtex(204+4*t,12+26*np.clip((-pt[0]-35)/254,0,1))
   uvv=[uv(p,t) for p,t in zip(q,[a,a,b,b])]
   y=(lower(q[0][0])+upper(q[0][0]))/2
   w=P((0,np.mean(q,axis=0)[1]-y,np.mean(q,axis=0)[2]*2.8))
   fs+=quad(q,uvv,w)
 for i,sign in ((0,-1),(-1,1)):
  # End faces are visible in native fragment/damaged passes. Use oxide here, not a glowing wall.
  ring=rings[i];c=np.mean(ring,axis=0)
  for j,a in enumerate(ring):
   b=ring[(j+1)%len(ring)]
   swatch=(212,68) if (i==0 and capkind=='heel' or i==-1 and capkind=='tip') else (205,121)
   fs+=make([c,a,b],[rgbtex(*swatch)]*3,(sign,0,0))
 return fs
def station(x,cy,ry,rz,a):
 # An asymmetric twelve-sided iron oval; gold-free, plain, mechanical fittings.
 ca,sa=np.cos(a),np.sin(a);return P((x,cy+ry*ca,rz*sa))
def fitting(stations,N,rolefront=None):
 fs=[];A=[[station(x,cy,ry,rz,2*np.pi*(j+.5)/N) for j in range(N)] for x,cy,ry,rz,p in stations]
 for k,(a,b) in enumerate(zip(A[:-1],A[1:])):
  for j in range(N):
   ix=(j+1)%N;q=[a[j],b[j],b[ix],a[ix]]
   uv=fuv(*stations[k][4]);c=np.mean(q,axis=0);h=(stations[k][1]+stations[k+1][1])/2
   fs+=quad(q,uv,(0,c[1]-h,c[2]))
 for k,d in ((0,-1),(-1,1)):
  for j in range(N):
   a=A[k][j];b=A[k][(j+1)%N];cc=P((stations[k][0],stations[k][1],0))
   # Only head plate inner face is recolorable; perimeter fixed and slender.
   sw=rolefront if rolefront else stations[k][4]
   def uv(p):return rgbtex(sw[0]+(p[1]-cc[1])*.58,sw[1]+p[2]*4)
   fs+=make([cc,a,b],list(map(uv,[cc,a,b])),(d,0,0))
 return fs
def leaf(q,uvs):
 q=P(q);return make(q[:3],uvs[:3],(0,0,1))+make(q[[2,3,0]],[uvs[i] for i in (2,3,0)],(0,0,1))
def crystal():
 # A single *physical* smoky-violet wafer in the otherwise empty fracture. No luminous render group.
 c=-103.; a=.47;ly=lower(c)+(upper(c)-lower(c))*a
 mid=P((c,ly,0));top=mid+P((0,0,.78));bot=mid-P((0,0,.78))
 ring=[mid+v for v in [P((-3.45,-.34,0)),P((-.46,-.72,0)),P((3.80,.47,0)),P((.32,.92,0))]]
 fs=[]
 for j in range(4):
  p,q=ring[j],ring[(j+1)%4];uv0=rgbtex(*[(242,68),(228,73),(184,69),(226,73)][j])
  fs+=make([top,p,q],[uv0]*3,(0,0,1));fs+=make([bot,p,q],[uv0]*3,(0,0,-1))
 return fs
def side_marks():
 # Small pressed pewter asymmetric V at saya throat; intentionally no lengthwise filigree.
 # The source lacquer at x=-53 is ~3.8 deep; sit just above both actual side panels.
 xy=P([[-52.5,4.35],[-62.5,8.15],[-61.0,6.22],[-54.0,3.36]])
 trace=P([[-52.5,4.35],[-54.0,3.36],[-61.3,1.44],[-57.9,3.25]])
 fs=[]
 for sig in (1,-1):
  for ps,sw in [(xy,(206,23)),(trace,(225,27))]:
   q=np.c_[ps,np.repeat(3.93*sig,4)]; fs+=quad(q,fuv(*sw),(0,0,sig))
 return fs
def readtrans(v,groups,orig,item):
 # Matched unique old UV triangles determine the exact original world->inventory transform.
 mapping=defaultdict(list)
 for t in groups[orig]:mapping[tuple(t[:,1])].append(t)
 V=[];W=[]
 for t in groups[item]:
  f=mapping.get(tuple(t[:,1]),[])
  if len(f)==1:V+=list(v[f[0][:,0]]);W+=list(v[t[:,0]])
 A=np.c_[V,np.ones(len(V))];M=np.linalg.lstsq(A,np.asarray(W),rcond=None)[0]
 assert np.max(np.abs(A@M-W))<.000025
 return M
def xform(fs,M):
 return [(v@M[:3]+M[3],u,norm(n@np.linalg.inv(M[:3].T))) for v,u,n in fs]
def export(out,gs):
 # Shared indexed pools keep the native SlashBlade OBJ reader under its practical limits.
 V={};U={};N={};faces={}
 def num(pool,vec):
  vals=tuple(0 if abs(float(i))<.5e-6 else round(float(i),6) for i in vec)
  if vals not in pool:pool[vals]=len(pool)+1
  return pool[vals]
 for g,L in gs.items():
  face=[]
  for vv,uv,n in L:
   ids=[(num(V,p),num(U,t),num(N,k)) for p,t,k in zip(vv,uv,n)]
   face.append('f '+' '.join('%d/%d/%d'%a for a in ids))
  faces[g]=face
 def fm(v):
  s=('%.6f'%v).rstrip('0').rstrip('.');return '0' if s in ('','-0') else s
 with open(out/'longinus.obj','w') as f:
  f.write('# Longinus / Blade Tetra. Fictional native seven-pass mesh. One fixed atlas.\n')
  for pre,ss in [('v',V),('vt',U),('vn',N)]:
   for pt in ss:f.write(pre+' '+' '.join(map(fm,pt))+'\n')
  for g,fi in faces.items():f.write('g '+g+'\n'+'\n'.join(fi)+'\n')
def textures(src,out):
 base=np.array(Image.open(src/'aeglos.png').convert('RGBA'));mask=np.array(Image.open(src/'aeglos_mask.png').convert('RGBA'))
 # Low-sheen steel and a cooled, dusk-purple fracture. Preserve alpha, precision of the role IDs,
 # and lacquer/finish contrast needed by the parent mod's live material compositor.
 yy,xx=np.indices(base.shape[:2]);rgb=base[:,:,:3].astype(float)
 lum=rgb@np.array([.29,.57,.14]);fixed=xx>=176; purple=fixed&(yy>=55)&(yy<102)
 treatment=lum[:,:,None]*np.array([.90,.94,.97])+np.array([5,5,6])
 rgb[fixed]=.32*rgb[fixed]+.68*treatment[fixed]
 rgb[purple]=(.37*lum[purple,None]+49)*np.array([.91,.84,1.20])
 steel=(xx>=2)&(xx<=45);rgb[steel]=rgb[steel]*.89+np.array([6,6,8])
 saya=(xx>=50)&(xx<=99);rgb[saya]=rgb[saya]*np.array([.90,.98,.99])+np.array([4,5,5])
 base[:,:,:3]=np.clip(np.rint(rgb),0,255).astype('uint8')
 # Different template & mask for this stage, preserving the shared pixel convention/ranges, but
 # less glossy lacquer/hardware; no full-surface emission. Keep dynamic material dominance.
 mask[(mask[:,:,0]==255)&(mask[:,:,1]==255)&(mask[:,:,2]==0),3]=180
 Image.fromarray(base).save(out/'longinus.png',optimize=True);Image.fromarray(mask).save(out/'longinus_mask.png',optimize=True)
def main():
 ap=argparse.ArgumentParser();ap.add_argument('--reference',type=Path,required=True);ap.add_argument('--out',type=Path,required=True);ap.add_argument('--report',type=Path);args=ap.parse_args();src=args.reference;out=args.out;out.mkdir(parents=True,exist_ok=True)
 assert hashlib.sha256((src/'aeglos.obj').read_bytes()).hexdigest()==EXPECTED,'pass the unmodified 650b9df1 Aeglos geometries'
 v,u,n,g=read(src/'aeglos.obj');bc=comps(v,g['blade']);sc=comps(v,g['sheath'])
 def B(i):return compfaces(v,u,n,g['blade'][bc[i]])
 def S(i):return compfaces(v,u,n,g['sheath'][sc[i]])
 # One closed-in angled joint instead of three independent floating blade segments.
 tippart=buildsection([-289.74,-282,-272,-262,-249,-235,-219,-204,-187,-171,-152,-133,-114,-104.07],{13},'tip')
 heel=buildsection([-101.92,-89,-74,-59,-49,-44,-39.4,-35],{0},'heel')
 joint=crystal()
 # Original Tetra dyable braid on one diagonal only. Remove bright filigree, guard orbit,
 # rim wings, nails and tail jewelry; compact cap sits behind the original grip.
 grip=B(22)+B(24)
 dark=(204,126);iron=(206,21);pewter=(224,115);light=(184,29);deep=(223,151)
 guard=fitting([(-39.5,3.18,6.2,4.4,pewter),(-38.6,3.18,9.2,6.4,iron),(-37.8,3.18,9.65,6.8,light),(-36.6,3.18,9.65,6.8,iron),(-35.7,3.18,8.25,5.95,pewter),(-35.35,3.18,6.4,4.6,dark)],12,(155,110))
 ferrule=fitting([(-43.3,3.45,4.75,2.60,pewter),(-42.1,3.45,5.50,3.00,iron),(-38.7,3.45,5.60,3.35,pewter)],8)
 grip_front=fitting([(-35.8,3.14,5.49,3.86,pewter),(-34.5,3.14,5.74,4.02,dark),(-32.3,3.14,5.60,3.89,pewter)],12)
 cap=fitting([(44.4,3.10,5.13,3.85,pewter),(45.3,3.10,5.37,4.06,iron),(46.2,3.05,5.37,4.06,dark),(50.4,2.96,4.77,3.67,pewter),(52.0,2.90,3.70,2.97,deep)],12)
 handle=ferrule+guard+grip_front+grip+cap
 # Keep the correctly hollow native lacquer section along its original centerline. Reuse only
 # mouth/end collars, not the original 52-component silver filigree system.
 sheath=S(1)+S(0)+S(2)+S(4)+S(53)+side_marks()
 b=deform(heel+tippart+joint+handle);s=deform(sheath);dam=deform(heel+handle);frag=deform(tippart+joint);h=deform(handle)
 mats={k:readtrans(v,g,o,k)for k,o in [('item_blade','sheath'),('item_bladens','blade'),('item_damaged','blade_damaged')]}
 gs={'blade':b,'sheath':s,'blade_damaged':dam,'blade_fragment':frag,'item_blade':xform(h+s,mats['item_blade']),'item_bladens':xform(b,mats['item_bladens']),'item_damaged':xform(dam,mats['item_damaged'])}
 export(out,gs);textures(src,out)
 report={'base':SHA,'source_obj_sha256':EXPECTED,'groups':{k:len(a) for k,a in gs.items()},'projections':{k:m.tolist() for k,m in mats.items()},'source_extent':{'aeglos_world_blade':346.0,'longinus_world_blade':float(max(np.max(t[0][:,0])for t in b)-min(np.min(t[0][:,0])for t in b))},'materials':{'red':'blade','green':'saya','blue':'wrap','yellow':'guard','black':'fixed'},'files':{f.name:hashlib.sha256(f.read_bytes()).hexdigest()for f in sorted(out.glob('longinus.*'))}}
 if args.report:args.report.write_text(json.dumps(report,indent=2)+'\n')
 print(json.dumps(report['groups']))
if __name__=='__main__':main()
