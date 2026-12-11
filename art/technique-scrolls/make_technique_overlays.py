"""Original 16x16 *transparent* accessory layers for Tetra's native scroll model.
No Tetra image is copied to the distributable assets. To render an optional PRIVATE
comparison (not an asset), pass --reference /path/to/tetra.jar.
"""
from PIL import Image, ImageDraw, ImageFont
import argparse, zipfile
from pathlib import Path
from io import BytesIO

ART = {
    # An enamel swallow pinned by its breast to the upper-left edge of the native sash.
    # One shallow, long wing and a smaller swept wing distinguish the forked tail.
    "flying_swallow": (
        (2,1),{"w":"AAC6BF","l":"86A9AA","m":"5E8295","d":"344F66","p":"DDB671","s":"486977"},
        ("wl......",
         ".mlw..m.",
         "..dmllwp",
         "...dmlm.",
         "..smd.l.",
         ".s.d..md",
         "...s...d")),
    # Engraved split tide: the foil on the exposed lower paper never bridges the 2px clear lane.
    "rising_ward": (
        (1,8),{"w":"BAD4BB","c":"7DAAA2","j":"54888B","b":"3E666D","d":"325153"},
        ("..c..c..",
         ".wc..cw.",
         "c.j..j.c",
         "..j..j..",
         ".bj..jb.",
         ".d....d.")),
    # The little torch tilts out from the lower band; the cool iron sliver and ochre
    # lashing are physically on the handle. Flame is a single tongue with side lick.
    "torch_cast": (
        (8,5),{"f":"C26B3B","e":"EEA655","h":"FFDB7A","b":"6B4D3A","w":"A2764B","s":"7E9292","p":"DBC08C","d":"4B4240"},
        (".....f..",
         "....fe.f",
         "....ehf.",
         "....fhf.",
         "....bf..",
         "...swb..",
         "..pwp...",
         ".swd....",
         ".db.....")),
    # Two/three successively quieter strokes -> narrow brass mouth -> jade saya.
    # This is a small native ribbon charm, not a replacement paper illustration.
    "quiet_draw": (
        (8,8),{"w":"B9D1C9","c":"90ACAE","m":"62818A","p":"C7AB75","b":"345758","j":"628C80","d":"314C50","s":"93AC90"},
        ("w.......",
         "wc......",
         "mwc.m...",
         "c.cmp...",
         "m...djb.",
         ".....bjb",
         "......ds")),
    # A dried silver fish tied under the existing sash. Brassy eye and rigid forked tail.
    "salty_fish": (
        (4,5),{"k":"315460","s":"527781","m":"789C9E","l":"A7C5BE","h":"D6DCCC","e":"E6C581","b":"997D50","r":"D4AE73"},
        (".....r......",
         ".....b......",
         ".....r....k.",
         "..kllmb..ks.",
         ".khelmmksm..",
         "khsllmsskk..",
         "..smsskk.ks.",
         "...skk.....k")),
}
TITLES=("飞燕","断潮","投灯","敛声","咸鱼")
RIBBONS=("496C8E","447D77","AD6729","38706D","487B82")

def hx(s):
    return tuple(bytes.fromhex(s))
def overlay(k):
    (left,top),pal,shape=ART[k]
    out=Image.new("RGBA",(16,16))
    for y,row in enumerate(shape,top):
        for x,c in enumerate(row,left):
            if c!=".": out.putpixel((x,y), (*hx(pal[c]),255))
    return out
def parse():
    p=argparse.ArgumentParser()
    p.add_argument("--output",type=Path,default=Path(__file__).resolve().parent)
    p.add_argument("--reference",type=Path)
    return p.parse_args()
def reference(o,png,jar):
    with zipfile.ZipFile(jar) as z:
        def load(n):
            return Image.open(BytesIO(z.read("assets/tetra/textures/item/"+n+".png"))).convert("RGBA")
        material=[load(n) for n in ("scroll","scroll_blue","scroll_dark")]
        binding=load("scroll_binding")
    def tex(m,k):
        b=binding.copy(); t=hx(RIBBONS[k])
        for x in range(16):
            for y in range(16):
                r,g,b0,a=b.getpixel((x,y))
                b.putpixel((x,y),(r*t[0]//255,g*t[1]//255,b0*t[2]//255,a))
        im=material[m].copy();im.alpha_composite(b);return im
    fnt="/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
    font=lambda n:ImageFont.truetype(fnt,n,index=2)
    proof=Image.new("RGB",(1186,642),"#192124")
    draw=ImageDraw.Draw(proof)
    def label(x,y,s,size,color,anchor="lm"):
        draw.text((x,y),s,anchor=anchor,font=font(size),fill=color)
    def icon(x,y,mul,im):
        im=im.resize((16*mul,16*mul),Image.Resampling.NEAREST)
        proof.paste(im,(x,y),im)
    label(32,40,"把饰件系回 Tetra 的卷轴",35,"#E7E5D8")
    label(33,84,"真纹理离线合成   /   相同纸色、相同绑带，左为原卷，右为加上小饰件。",16,"#ADBABB")
    draw.line((32,107,1154,107),fill="#425058")
    for i,(k,im) in enumerate(png.items()):
        x=32+i*230
        label(x+101,142,TITLES[i],28,"#E2D2A5","mm")
        draw.rounded_rectangle((x,173,x+210,337),radius=12,fill="#283236")
        orig=tex(2,i); styled=orig.copy();styled.alpha_composite(im)
        icon(x+6,192,6,orig);icon(x+110,192,6,styled)
        label(x+53,315,"原卷",13,"#A5B4B6","mm");label(x+160,315,"新外观",13,"#DDD7B9","mm")
        # Same layer must cover both built-in paper types as well, without redrawing either.
        for m in (0,1):
            cx=x+(m*89)+22
            ii=tex(m,i);ii.alpha_composite(im)
            draw.rounded_rectangle((cx,381,cx+74,455),radius=7,fill="#303A3C")
            icon(cx+5,386,4,ii)
        for j,matte in enumerate(("#151A1C","#AAA99E")):
            cx=x+26+j*84
            draw.rectangle((cx,506,cx+72,551),fill=matte)
            icon(cx+8,521,1,orig);icon(cx+44,521,1,styled)
    label(32,363,"以原黄纸、蓝纸再验一次",14,"#A4B6B2")
    label(32,485,"原生 16 px　 /　深、浅物品格",14,"#A4B6B2")
    draw.line((32,576,1154,576),fill="#425058")
    label(32,608,"发布的材质只含原创饰件。纸卷和绑带由游戏加载 Tetra / 当前资源包提供的原图。",15,"#BAC5BC")
    proof.save(o/"technique-native-overlays-proof.png")
    base=material[2]
    for k,im in png.items():
        pix=[(x,y) for y in range(16) for x in range(16) if im.getpixel((x,y))[3]]
        ins=sum(bool(base.getpixel(p)[3]) for p in pix);bd=sum(bool(binding.getpixel(p)[3]) for p in pix)
        print(k,len(pix),"covered native",ins,"of 102; covered binding",bd,"of 23; outside",len(pix)-ins)
if __name__=="__main__":
    a=parse();a.output.mkdir(parents=True,exist_ok=True)
    png={k:overlay(k) for k in ART}
    for k,img in png.items():img.save(a.output/(k+"_overlay.png"),optimize=True)
    if a.reference:reference(a.output,png,a.reference)
