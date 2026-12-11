package dev.bladetetra.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import mods.flammpfeil.slashblade.client.renderer.model.BladeModelManager;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.util.BladeRenderState;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import static dev.bladetetra.client.RisingWardVfx.*;
import static dev.bladetetra.client.RisingWardWeave.*;
import static dev.bladetetra.combat.RisingWardGeometry.HEIGHT;

/** The uppercut is the original Resharped crescent; its two brush trails become pressure membranes. */
final class RisingWardArt {
    private static final ResourceLocation SLASH=new ResourceLocation("slashblade","model/util/slash.obj");
    private static final ResourceLocation BRUSH=new ResourceLocation("slashblade","model/util/slash.png");
    private static final class Layers extends RenderType {
        static final RenderType INK=pane("rising_ward_ink",false), LIGHT=pane("rising_ward_light",true);
        static RenderType pane(String name,boolean glow) {
            return create(name,DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,8192,false,!glow,
                    CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setCullState(NO_CULL)
                            .setTransparencyState(glow?LIGHTNING_TRANSPARENCY:TRANSLUCENT_TRANSPARENCY)
                            .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        }
        private Layers() {super("ward",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});}
    }
    static RenderType layer(int pass) {
        return switch(pass) {
            case 0->Layers.INK;
            case 1->Layers.LIGHT;
            case 2->BladeRenderState.getSlashBladeBlendColorWrite(BRUSH);
            default->BladeRenderState.getSlashBladeBlendLuminous(BRUSH);
        };
    }
    static void draw(int pass,PoseStack pose,VertexConsumer out,Ward w,double time,double strength,int quality,boolean high) {
        // Keep dark blades dark in the underpainting, but give even black ink a readable rim.
        int hue=w.rgb, ink=mix(0x0b1326,hue,.29), light=mix(hue,0xc6ddff,.25), hot=mix(light,0xfff7e4,high?.78:.48);
        if(pass>=2) { nativeInk(pass,pose,out,w,time,strength,light,hot); return; }
        var mesh=new Surface(out,pose.last().pose(),w,time,strength,ink,light,hot);
        for(Wall wall:WALLS) {
            int n=(wall.side?12:5)+(wall.side?4:2)*quality;
            if(pass==0)mesh.veil(wall,n);
            mesh.track(wall,n,pass==1);
            if(pass==1) {
                mesh.brush(wall,n,false);
                if(wall.side && quality>0)mesh.brush(wall,n,true);
                for(Impact hit:w.hits) if(hit.face()==wall)mesh.contact(hit,quality);
            }
        }
    }
    /** All vertices in this helper are local to the server's exact yaw-aligned corridor. */
    private static final class Surface {
        final VertexConsumer out; final Matrix4f matrix; final Ward ward;
        final double time,fade; final int ink,light,hot;
        Surface(VertexConsumer out,Matrix4f matrix,Ward w,double t,double fade,int ink,int light,int hot) {
            this.out=out;this.matrix=matrix;ward=w;time=t;this.fade=fade;this.ink=ink;this.light=light;this.hot=hot;
        }
        void p(Wall face,double u,double y,double outward,int color,double alpha) {
            out.vertex(matrix,(float)face.x(u,outward),(float)y,(float)face.z(u,outward))
                    .color(color>>16&255,color>>8&255,color&255,(int)Math.round(255*sat(fade*alpha))).endVertex();
        }
        void veil(Wall f,int n) {
            // Wide translucent ink near the cut, clear above, no opaque box between the viewer and the mob.
            for(int i=0;i<n;i++) for(int row=0;row<4;row++) {
                double a=f.length()*i/n,b=f.length()*(i+1)/n, low=row*.25,high=(row+1)*.25;
                film(f,a,low);film(f,b,low);film(f,b,high);film(f,a,high);
            }
        }
        void film(Wall f,double u,double v) {
            double z=f.z(u,0), raise=reveal(time,z), base=ward.foot(f,u);
            double y=base+(HEIGHT-base)*v, pinch=0, gap=0;
            for(Impact hit:ward.hits) if(hit.face()==f) {
                double age=time-hit.tick(),du=u-hit.u(),dv=y-hit.v();
                if(hit.blocked())pinch+=press(Math.sqrt(du*du+dv*dv),age);
                else gap=Math.max(gap,tear(du,dv,age));
            }
            double dye=.46+.45*Math.sin(u*1.7-time*.10+v*5.4+f.ordinal()), side=f.side?1:.78;
            double wet=.065+.27*(1-v)*(1-v)+.075*dye*Math.sin(v*Math.PI);
            double displaced=-Math.min(.24,pinch)*Math.sin(v*Math.PI);
            p(f,u,y,displaced,mix(ink,light,.12+.29*v+.18*dye),raise*side*wet*(1-.85*gap));
        }
        void track(Wall f,int n,boolean glow) {
            for(int i=0;i<n;i++) {
                double a=f.length()*i/n,b=f.length()*(i+1)/n;
                if(!glow) {footBand(f,a,b,-.15,.11,ink,.32,.24);continue;}
                // Feather both sides of the foot cut, without displacing its exact collision seam.
                footBand(f,a,b,-.18,-.02,light,0,.44);
                footBand(f,a,b,-.024,.024,hot,.91,.91);
                footBand(f,a,b,.024,.105,light,.46,0);
                double za=f.z(a,0),zb=f.z(b,0);
                // A thin, broken crest marks the true height from every direction, including the endcaps.
                double ma=crest(a,f),mb=crest(b,f);
                p(f,a,HEIGHT-.055,0,light,ma*.12*reveal(time,za));
                p(f,b,HEIGHT-.055,0,light,mb*.12*reveal(time,zb));
                p(f,b,HEIGHT,0,hot,mb*.64*reveal(time,zb));
                p(f,a,HEIGHT,0,hot,ma*.64*reveal(time,za));
            }
        }
        double crest(double u,Wall f) {
            double t=u/f.length(),corner=Math.pow(Math.abs(2*t-1),5);
            return .19+.63*corner+.17*(.5+.5*Math.sin(u*4.8+time*.12+f.ordinal()));
        }
        void footBand(Wall f,double a,double b,double n0,double n1,int c,double a0,double a1) {
            double ya=ward.foot(f,a)+.009,yb=ward.foot(f,b)+.009,ra=reveal(time,f.z(a,0)),rb=reveal(time,f.z(b,0));
            p(f,a,ya,n0,c,ra*a0);p(f,b,yb,n0,c,rb*a0);p(f,b,yb,n1,c,rb*a1);p(f,a,ya,n1,c,ra*a1);
        }
        void brush(Wall f,int n,boolean echo) {
            // The two wakes lean with the same cut, not evenly spaced lines or fence posts.
            for(int i=0;i<n;i++) {
                double a=(double)i/n,b=(double)(i+1)/n;
                brushTip(f,a,false,echo);brushTip(f,b,false,echo);brushTip(f,b,true,echo);brushTip(f,a,true,echo);
            }
        }
        void brushTip(Wall f,double t,boolean upper,boolean echo) {
            double u=t*f.length(), base=ward.foot(f,u), rev=reveal(time,f.z(u,0));
            double lobe=Math.pow(Math.max(0,Math.sin(Math.PI*t)),.88);
            double drift=.055*Math.sin(time*.14+t*5+f.ordinal())*lobe;
            double h=echo?.16+.26*t*t+.07*Math.sin(7*t):.13+.62*t*t+.04*Math.sin(5*t);
            if(!f.side)h=.20+.29*t+.10*Math.sin(3.5*t+f.sign);
            double y=base+(HEIGHT-base)*(h+drift)*(.3+.7*rev),width=(echo?.06:.13)*lobe;
            p(f,u,y+(upper?1:-1)*width,.006,upper?hot:light,lobe*(echo?.28:.5)*(upper?.98:.05)*rev);
        }
        void contact(Impact hit,int quality) {
            double age=time-hit.tick();
            if(age<0||age>=CONTACT_TICKS)return;
            double life=1-age/CONTACT_TICKS;
            if(hit.blocked()) {
                ring(hit,age,life,quality,false);
                if(quality>0&&age>2.4)ring(hit,age-2.4,life*.59,quality,true);
            } else {
                // The two tapered lips visibly open and recoil along a diagonal rather than making another ring.
                int count=14;
                for(int side:new int[]{-1,1}) for(int i=0;i<count;i++) {
                    double a=-1+2d*i/count,b=-1+2d*(i+1)/count;
                    lip(hit,a,side,false,age,life);lip(hit,b,side,false,age,life);
                    lip(hit,b,side,true,age,life);lip(hit,a,side,true,age,life);
                }
            }
        }
        void ring(Impact hit,double age,double life,int q,boolean echo) {
            double r=.16+age*.123; int n=q>0?32:20;
            for(int i=0;i<n;i++) {
                double a=2*Math.PI*i/n,b=2*Math.PI*(i+1)/n;
                ringPoint(hit,a,r,life,false,echo);ringPoint(hit,b,r,life,false,echo);
                ringPoint(hit,b,r,life,true,echo);ringPoint(hit,a,r,life,true,echo);
            }
        }
        void ringPoint(Impact hit,double a,double r,double life,boolean outer,boolean echo) {
            Wall f=hit.face();
            double asymmetric=.48+.52*Math.abs(Math.sin(a*.5+.62));
            double rad=r+(outer?1:-1)*(.025+.045*life)*asymmetric;
            double raw=hit.u()+Math.cos(a)*rad*1.09,u=bound(raw,0,f.length());
            double rawY=hit.v()+Math.sin(a)*rad*.82,y=bound(rawY,ward.foot(f,u)+.035,HEIGHT-.025);
            double clip=sat(1-8*(Math.abs(raw-u)+Math.abs(rawY-y)));
            p(f,u,y,.013-.115*life*Math.sin((y/HEIGHT)*Math.PI),outer?light:hot,
                    life*asymmetric*clip*(outer?.22:.96)*(echo?.65:1));
        }
        void lip(Impact hit,double t,int sign,boolean outer,double age,double life) {
            Wall f=hit.face(); double shape=Math.max(0,1-t*t);
            double widen=.024+Math.sin((1-life)*Math.PI)*.25;
            double along=t*(.65+.49*smooth(age/3.1)),cross=sign*(widen+ (outer?.105:0))*shape;
            double raw=hit.u()+.46*along+.89*cross,u=bound(raw,0,f.length());
            double y=bound(hit.v()+.89*along-.46*cross,ward.foot(f,u)+.025,HEIGHT-.025);
            p(f,u,y,.03+shape*life*(outer?.055:.13),outer?light:hot,shape*life*(outer?.22:1));
        }
    }
    private static int mix(int a,int b,double t) {
        return (int)(((a>>16)&255)*(1-t)+((b>>16)&255)*t)<<16 |
                (int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t)<<8 | (int)((a&255)*(1-t)+(b&255)*t);
    }

    private static void nativeInk(int pass,PoseStack p,VertexConsumer out,Ward w,double age,double fade,int light,int hot) {
        var mesh=BladeModelManager.getInstance().getModel(SLASH);
        if(mesh==null)return;
        var previousAlpha=Face.alphaOverride; var previousUv=Face.uvOperator;
        try {
            Face.setAlphaOverride(Face.alphaOverrideYZZ);
            float travel=(float)(age<7?age/7:.62+.18*Math.sin(age*.14));
            Face.setUvOperator(1,1,0,-.35F-.15F*travel);
            int color=pass==2?mix(w.rgb,0x16142e,.22):light;
            // One native upswing in the caster's near field. It hands off to the long side strokes.
            if(age<8) {
                double t=smooth(age/6.4);
                p.pushPose();
                try {
                    p.translate(.41-.39*t,.32+.91*t,.32+.72*t);
                    p.mulPose(Axis.YP.rotationDegrees(-65));
                    p.mulPose(Axis.ZP.rotationDegrees((float)(-48+113*t)));
                    stroke(p,out,mesh,color,fade*(1-smooth((age-3)/5)),.011+.009*t,.016);
                } finally {p.popPose();}
            }
            for(Wall f:WALLS) if(f.side) {
                double t=smooth((age-.6)/6), u=f.length()*(.30+.23*t), y=.47+1.15*t;
                p.pushPose();
                try {
                    p.translate(f.x(u,.018),y,f.z(u,.018));
                    p.mulPose(Axis.YP.rotationDegrees(-90));
                    p.mulPose(Axis.ZP.rotationDegrees((float)(13+2.4*Math.sin(age*.11+f.sign))));
                    // Elongate the authentic crescent across the *face*, not across the travel lane.
                    stroke(p,out,mesh,color,fade*(.13+.78*t),.008+.021*t,.006+.003*t);
                } finally {p.popPose();}
            }
            // A strong entrant carries a brief second brush cut through the wall, inward toward the lane.
            for(Impact hit:w.hits) if(!hit.blocked()) {
                double t=age-hit.tick(),life=1-t/9;
                if(life<=0||t<0)continue;
                Wall f=hit.face(); double depth=-.04-.68*smooth(t/7);
                p.pushPose();
                try {
                    p.translate(f.x(hit.u(),depth),hit.v(),f.z(hit.u(),depth));
                    if(f.side)p.mulPose(Axis.YP.rotationDegrees(-90));
                    p.mulPose(Axis.ZP.rotationDegrees(61));p.mulPose(Axis.YP.rotationDegrees(24*f.sign));
                    stroke(p,out,mesh,pass==2?color:hot,fade*life,.009,.004);
                } finally {p.popPose();}
            }
        } finally {Face.setAlphaOverride(previousAlpha);Face.uvOperator=previousUv;}
    }
    private static void stroke(PoseStack pose,VertexConsumer out,
            mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject mesh,
            int color,double alpha,double length,double curvature) {
        if(alpha<.012)return;
        pose.mulPose(Axis.XP.rotationDegrees(-90)); pose.scale((float)length,.005F,(float)curvature);
        pose.translate(0,0,65);
        mesh.tessellatePart(out,pose,LightTexture.FULL_BRIGHT,color&0xffffff|(int)Math.round(255*sat(alpha))<<24,"base");
    }
    private RisingWardArt() {}
}
