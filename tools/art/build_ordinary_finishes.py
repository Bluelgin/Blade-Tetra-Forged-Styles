"""Build the small, indexed material study used only by ordinary Tetra modular swords.

Each 128x32 row describes a surface in LENGTH/CROSS-SECTION space. Eight non-emissive
pigment steps and the deepest shadow are deliberately visible at Minecraft scale.
No weapon shape, UV layout, lighting, per-material colour, or game screenshot is baked here.
"""
from math import cos, exp, hypot, pi, sin
from pathlib import Path
from PIL import Image

W, H = 128, 32
ROWS = ("brushed", "laminated", "faceted", "wood", "hyphae", "stone", "bone", "guard", "weave")
OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/blade_tetra/textures/material/ordinary_finish_index.png"

def smooth(x):
    return max(0.0, min(1.0, x))

def step(lo, hi, x):
    return smooth((x-lo)/(hi-lo))

def band(x, lo, hi, soft=.035):
    return step(lo-soft, lo, x) * (1-step(hi, hi+soft, x))

def glint(x, centre, width):
    return exp(-((x-centre)/width)**2)

def tone(row, t, u):
    if row == "brushed":
        ridge = .32+.095*sin(2.8*t+.29)-.085*t
        plane = .12+.12*step(0,.29,u)+.36*step(ridge-.025,ridge+.018,u)
        face = .43+.90*t-.38*step(.66,1,t)
        plane += .19*band(u,face-.15,face+.11,.10)*(.7+.3*band(t,.15,.60,.10))
        plane += .22*glint(u,ridge+.040,.042)*(1-.82*band(t,.47,.62,.055))
        hamon = .80+.043*sin(8*t+.4)+.033*sin(15*t+1.1)
        return plane+.12*step(hamon-.025,hamon+.025,u)+.17*step(.93,.98,u)
    if row == "laminated":
        ridge = .44+.095*sin(4.8*t+.24)
        blade = .06+.12*u+.23*step(ridge-.018,ridge+.024,u)
        seam = .38+.18*(t-.35)-.054*sin(7*t)
        blade += .47*band(t,.13,.35,.09)*band(u,seam-.17,seam+.06,.045)
        seam = .69-.23*(t-.65)+.05*sin(5*t+.3)
        blade += .40*band(t,.60,.81,.10)*band(u,seam-.09,seam+.13,.05)
        return blade-.19*glint(u,ridge+.025,.040)+.23*step(.88,.98,u)+.11*step(.97,1,u)*band(t,.51,.92,.09)
    if row == "faceted":
        return (.18+.16*u + .33*step(.64-.71*t-.012,.64-.71*t+.012,u)
                -.24*step(.20+.87*t-.012,.20+.87*t+.012,u)
                +.38*step(1.15-.90*t-.013,1.15-.90*t+.013,u)
                +.18*glint(u,.68-.71*t,.075)*glint(t,.36,.15))
    if row == "wood":
        crown = sin(pi*u)
        k = hypot((t-.41)/.18,(u-.63)/.17)
        grain = .238+.12*sin(5*t+.52)+.19*glint(t,.41,.18)
        return (.25+.42*crown + .12*band(u,.32+.13*t-.10*sin(5.5*t),.79,.06)
                -.28*glint(k,0,.52)-.16*glint(k,.93,.19)-.11*glint(k,1.44,.13)
                -.19*glint(u,grain,.039)*(.35+.64*band(t,.13,.82,.12))
                +.18*glint(u,.32+.11*t-.03*sin(6*t),.065)*(.2+.7*band(t,.52,.78,.08))
                -.11*step(.89,1,u))
    if row == "hyphae":
        vein = .46+.15*sin(5*t-.4)+.03*sin(10*t)
        ink = .10+.33*sin(pi*u)+.11*band(u,.27,.74,.12)
        ink += -.33*glint(u,vein,.052)+.19*glint(u,vein+.067,.049)
        for start,end,offset in ((.13,.36,.31),(.5,.72,-.24),(.74,.89,.19)):
            p = smooth((t-start)/(end-start))
            ink += (.33-.13*p)*glint(u,vein+offset*p**.75,.040)*band(t,start,end,.016)
        return ink+.34*glint(u,.28+.085*t,.043)*(band(t,.16,.38,.06)+.5*band(t,.71,.83,.035))
    if row == "stone":
        split = .36+.11*sin(4*t+.4)+.04*sin(15*t)
        return .19+.34*step(split-.026,split+.026,u)+.17*u-.15*band(u,.72-.20*t,.78-.18*t,.04)*band(t,.14,.82,.09)+.21*step(.90,.97,u)
    if row == "bone":
        return .28+.43*sin(pi*u)-.13*glint(u,.62+.08*sin(6*t),.052)*band(t,.21,.84,.09)+.14*glint(u,.35+.06*t,.10)
    if row == "guard":
        # Off-centre lip: retain flat space for the profile's native engraving and holes.
        x,y = (t-.5)*2,(u-.5)*2
        return .38+.17*max(0,-x-y)-.14*max(0,x+.6*y)+.24*glint(hypot(x,y),.73,.09)*max(0,-.34*x-.85*y)
    # A woven pair with alternating leading edges (not random confetti). Read on wrap only.
    k=(t+u*.28)%1; upper=.23+.15*u; lower=.68-.13*u
    return .46+.25*glint(k,upper,.125)-.23*glint(k,upper+.16,.057)+.19*glint(k,lower,.11)-.14*glint(k,lower+.15,.062)

def main():
    img = Image.new("L", (W,H*len(ROWS)))
    img.putdata([round(255*round(8*smooth(tone(row,(x+.5)/W,(y+.5)/H)))/8)
                 for row in ROWS for y in range(H) for x in range(W)])
    OUT.parent.mkdir(parents=True, exist_ok=True)
    img.save(OUT, optimize=True)

if __name__ == "__main__":
    main()
