"""Small pixel-art studies: two hand-authored compositions for the wide mounted ordinary scabbard.
Source artwork dimensions 128x32; masters are authored in the *projected blade* aspect, not as posters.
Pillow only. Exports originals; no other game's image is sampled.
"""
from pathlib import Path
import math as m
from PIL import Image,ImageDraw
import argparse
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--out', required=True, type=Path, help='Directory for the two motif PNGs')
OUT = parser.parse_args().out
OUT.mkdir(parents=True, exist_ok=True)
S=6;W,H=128,32
def lines(d,pts,col,w=1):
    d.line([(round(x*S),round(y*S)) for x,y in pts],fill=col,width=max(1,round(w*S)),joint='curve')
def area(d,pts,col):d.polygon([(round(x*S),round(y*S)) for x,y in pts],fill=col)
def lerp(a,b,t):return tuple(round(x+(y-x)*t) for x,y in zip(a,b))
def softbg(a,b):
    im=Image.new('RGB',(W*S,H*S));d=ImageDraw.Draw(im)
    for y in range(H*S):
        k=(y+.5)/(H*S);d.line((0,y,W*S,y),fill=lerp(a,b,.26+.74*m.sin(m.pi*k)))
    return im,d
def export(im,name):im.resize((W,H),Image.Resampling.LANCZOS).save(OUT/(name+'.png'),optimize=True)
# Nested wave crests, with two staggered arrangements. Slate-lacquer remains visible behind the
# line work. Source UVs will stretch horizontally, so the hand-set crests are tall in this file.
im,d=softbg((9,19,36),(25,49,70))
for j,(off,baseline,radx,rady) in enumerate(((.8,23.5,7.2,13.7),(7.2,34,7.2,13.8))):
    for i in range(-1,11):
        cx=off+i*14.3
        amp=1+.13*m.sin(i*1.29+j*.9)
        yy=baseline+1.95*m.sin(i*.75-j)
        def arc(sx,sy,t0=0,t1=m.pi):
            return [(cx+sx*m.cos(t0+(t1-t0)*k/38),yy-sy*m.sin(t0+(t1-t0)*k/38)) for k in range(39)]
        rim=arc(radx,amp*rady)
        area(d,[(cx+radx,41)]+rim+[(cx-radx,41)],(19,39,59) if j else (25,47,67))
        # Consistent three concentric lines with one selective light segment, not random noise.
        bold=(94,142,157) if (i+2*j)%4!=1 else (143,177,178)
        lines(d,rim,bold,1.05)
        lines(d,arc(radx*.69,amp*rady*.69),(77,115,137),.88)
        lines(d,arc(radx*.38,amp*rady*.38),(54,86,111),.8)
        if (i+2*j)%4 in (0,2):lines(d,arc(radx,amp*rady,1.65,2.38),(166,197,195),1.0)
export(im,'seigaiha')
# Lacquer art: a distinct cherry stump, several blossoms with restrained cinnabar hearts,
# falling petals and broad quiet ivory between clusters. No tiny full-width wallpaper.
im,d=softbg((228,204,185),(246,227,210))
def Q(a,b,c,N=35):
 return [((1-t)**2*a[0]+2*(1-t)*t*b[0]+t*t*c[0],(1-t)**2*a[1]+2*(1-t)*t*b[1]+t*t*c[1]) for t in (i/N for i in range(N+1))]
for a,b,c,w in [((-6,27),(12,28),(28,13),1.25),((9,26),(15,17),(18,6),.7),((18,22),(29,23),(35,16),.7),((26,15),(31,11),(34,6),.6),((133,30),(107,29),(92,9),1.1),((111,25),(105,17),(107,8),.72),((97,14),(88,13),(85,4),.63),((119,28),(113,31),(108,31),.68)]:
    lines(d,Q(a,b,c),(124,76,75),w)
    if w>.9:lines(d,[(x,y+.8) for x,y in Q(a,b,c)[4:-3]],(177,122,101),.55)
def bloom(cx,cy,rx,ry,phase):
    def ring(kx,ky,phase):
        q=[]
        for j in range(181):
            a=m.tau*j/180; k=.62+.38*(1+m.cos(5*(a-phase)))*.5
            # slight split in each petal, more like a blossom than a five point star
            k-=.085*max(0,m.cos(5*(a-phase)))**19
            q.append((cx+kx*k*m.cos(a),cy+ky*k*m.sin(a)))
        return q
    area(d,ring(rx,ry,phase),(167,82,92))
    area(d,ring(rx*.82,ry*.81,phase),(218,143,142))
    for j in (0,1,4):
        a=phase+j*m.tau/5
        lines(d,[(cx+.29*rx*m.cos(a),cy+.29*ry*m.sin(a)),(cx+.78*rx*m.cos(a),cy+.78*ry*m.sin(a))],(249,204,186),.72)
    area(d,[(cx,cy-1.6),(cx+.75,cy),(cx,cy+1.5),(cx-.7,cy)],(111,57,66))
for args in [(18,7,2.05,5.1,-.9),(27.4,13.2,3.9,8.5,-.72),(36,17,2.45,5.1,-1.05),(96,12,3.5,8.8,-.8),(105.8,7.4,2.48,6.1,-1.45),(112,24,2.0,5.9,-.97)]:
    bloom(*args)
for x,y,s in [(48,8,1),(54,20,.9),(66,13,1.15),(78,22,.9),(87,5,.7),(8,11,.75)]:
    area(d,[(x-1.2*s,y-.3),(x+.5*s,y-2.5*s),(x+1.1*s,y-1.8*s),(x+.4*s,y+1.9*s),(x-.8*s,y+2.4*s)],(194,111,122))
export(im,'sakura')
