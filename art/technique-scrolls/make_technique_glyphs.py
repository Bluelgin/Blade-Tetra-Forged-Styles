"""Hand-plotted 16x16 workbench glyphs. Run with an output directory (Pillow required)."""

from PIL import Image, ImageDraw
from pathlib import Path
import sys
O=Path(sys.argv[1] if len(sys.argv)>1 else Path(__file__).parent)
O.mkdir(parents=True,exist_ok=True)
def col(c): return tuple(bytes.fromhex(c))+(255,)
def canvas(n): return Image.new('RGBA',(n,n))
def pts(*vals):return list(zip(vals[::2],vals[1::2]))
class Art:
 def __init__(self,n): self.im=canvas(n);self.d=ImageDraw.Draw(self.im)
 def p(self,c,*v): self.d.polygon(pts(*v),fill=col(c))
 def l(self,c,*v,w=1): self.d.line(pts(*v),fill=col(c),width=w)
 def s(self,c,*v): self.d.point(pts(*v),fill=col(c))
 def r(self,c,x0,y0,x1,y1): self.d.rectangle((x0,y0,x1,y1),fill=col(c))
def outline(im,c):
 # Four-connected boundary, not a fuzzy/glowing border. Preserve diagonal notches.
 a=im.getchannel('A');ex=Image.new('L',im.size)
 for dx,dy in [(0,1),(0,-1),(1,0),(-1,0)]:
  shifted=Image.new('L',im.size);shifted.paste(a,(dx,dy))
  from PIL import ImageChops
  ex=ImageChops.lighter(ex,shifted)
 out=Image.new('RGBA',im.size,col(c));out.putalpha(ex);out.alpha_composite(im);return out
def swallow():
 a=Art(16)
 # Leading wing: bent elbow, three trailing feather steps. Body climbs east/up; forked tail below it.
 a.p('436D84',1,1,5,2,8,5,10,7,9,10,7,10,4,8,2,7,6,7,3,5,1,4,5,5,3,3)
 a.p('819FAB',1,1,5,2,8,5,9,7,7,6,4,3)
 a.l('D5EBDB',1,1,3,1,6,3);a.s('BDD8D4',7,4,8,5)
 # Far wing swept down rather than a second identical V.
 a.p('38566F',9,8,11,8,13,10,14,14,12,12,11,12,11,11,9,10)
 a.l('8AABB7',10,8,12,10,13,12)
 # Streamlined chest, head, beak and split swallow tail.
 a.p('3D6579',3,13,4,11,7,9,8,7,10,6,11,4,13,4,13,5,14,5,14,6,12,6,11,8,9,9,8,11,6,12,5,14,5,11)
 a.p('A9CDC8',8,9,9,7,11,6,12,5,13,5,13,6,11,7,10,9,8,10)
 a.s('F4D289',14,5);a.s('1C3949',12,4);a.s('DDEADD',11,6)
 a.l('6FA7A8',3,13,6,10);a.l('88B1AF',5,14,6,12)
 return outline(a.im,'1C343F')
def ward():
 a=Art(16)
 # Two backs of water lift OUTWARD; navy troughs are cut away around a clear central lane.
 def half(mir):
  s=lambda *v:tuple(q if i%2 else (15-q if mir else q) for i,q in enumerate(v))
  def p(c,*v):a.p(c,*s(*v))
  def l(c,*v):a.l(c,*s(*v))
  # Foamy crest rolls away from the walkable lane. The overhang has empty water under its lip.
  p('417C88',1,5,1,4,2,3,3,2,4,3,4,4,5,6,5,10,4,11,5,13,5,14,1,14,1,12,2,11,3,9,3,7,2,6,2,5)
  p('61ADAB',1,5,2,3,3,2,4,3,4,5,5,7,5,9,4,10,3,8,3,6,2,5)
  p('2C556C',1,13,2,11,3,10,4,11,5,14,1,14)
  l('B7ECE0',1,5,1,4,3,2,4,3)
  l('90CFC5',4,5,4,6,5,8)
  l('659FA9',1,13,2,12,3,11)
 half(False);half(True)
 # Absolute negative space persists to the edge; do not close the gap into a circular crest.
 return outline(a.im,'223A4F')
def torch():
 a=Art(16)
 # A crooked burning torch LASHED to a little sliver of steel, not a straight wand.
 a.p('AECCCE',3,14,1,14,8,6,8,9,6,11,5,12)
 a.l('6B8998',2,14,7,8)
 # Brown handle and cord wrap stagger by one pixel from the blade axis.
 a.p('80543B',4,13,3,13,4,11,8,7,10,8,9,9,6,13,5,14)
 a.l('C99258',4,12,7,9);a.l('473C41',5,13,8,10)
 a.p('BF5A38',8,7,7,6,7,4,9,5,9,3,10,3,11,1,11,4,13,3,14,2,13,5,14,5,13,7,12,8,10,9)
 a.p('EF883E',8,6,9,6,10,4,11,2,11,5,13,4,12,6,13,6,11,8,9,8)
 a.p('FFCC65',9,6,10,4,10,6,12,5,11,7,10,8,9,7)
 a.s('FFF0A1',10,7,10,6)
 a.p('E5B76C',6,8,7,7,10,9,9,10)
 a.l('F4D392',6,8,8,9);a.s('8B5F46',9,10)
 return outline(a.im,'362E36')
def quiet():
 a=Art(16)
 # A single pressure trace, with an audible, long transient and narrowing amplitude. It ends at
 # the open rim; the body beyond the rim widens into a sheath, not the tip of a speaking horn.
 a.l('586C87',1,5,3,5,4,6,6,6,7,7,9,7,10,8)
 a.l('82A9B2',2,2,2,7);a.l('D0E2DD',2,3,2,5)
 a.l('91B9BC',4,3,4,8);a.l('D5E8D8',4,4,4,6)
 a.l('8EA9B7',6,4,6,8);a.l('AAD4CC',8,6,8,8)
 # Mouth at (9.5,8). Bronze lip to stop the silver waveform. Saya slopes southeast.
 a.p('34545A',9,9,10,7,12,8,13,10,14,13,14,14,12,14,10,12)
 a.p('56877D',10,9,11,8,12,9,13,12,14,13,13,13)
 a.l('223E50',10,10,12,13,13,14)
 a.l('BFA876',9,9,9,8,10,7,11,7);a.s('E7DCAC',10,7)
 a.s('273A49',10,8);a.l('91B3A3',12,13,14,12)
 return outline(a.im,'273446')
GL={'flying_swallow':swallow(),'rising_ward':ward(),'torch_cast':torch(),'quiet_draw':quiet()}
# Parchments share a warm edge/key and the same paper plane. No texture/noise filter.
if __name__ == '__main__':
    atlas = Image.new('RGBA', (256, 256))
    for i, k in enumerate(('flying_swallow', 'rising_ward', 'torch_cast', 'quiet_draw')):
        atlas.paste(GL[k], (2 + 20 * i, 2))
    atlas.save(O / 'technique_glyphs.png')
