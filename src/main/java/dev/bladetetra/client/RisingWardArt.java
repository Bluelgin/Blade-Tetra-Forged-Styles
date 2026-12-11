package dev.bladetetra.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import mods.flammpfeil.slashblade.client.renderer.model.BladeModelManager;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import mods.flammpfeil.slashblade.client.renderer.util.BladeRenderState;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.function.BiFunction;

import static dev.bladetetra.client.RisingWardVfx.*;
import static dev.bladetetra.client.RisingWardWeave.*;
import static dev.bladetetra.combat.RisingWardGeometry.*;

/** One Resharped Drive writes a cut into the ground. Nothing draws the height of the volume. */
final class RisingWardArt {
    static final int PASSES=5;
    // The actual 1.20.1 DriveRenderer uses this base group + luminous texture. Never spawn EntityDrive:
    // duplicating its attack would give the inscription a second projectile hit.
    private static final ResourceLocation DRIVE=new ResourceLocation("slashblade","model/util/drive.obj");
    private static final ResourceLocation DRIVE_TEXTURE=new ResourceLocation("slashblade","model/util/ss.png");
    private static final ResourceLocation BRUSH=new ResourceLocation("slashblade","model/util/slash.png");

    private static final class Layers extends RenderType {
        static final RenderType INK=plain("rising_ward_cut",false), LIGHT=plain("rising_ward_glints",true);
        static final RenderType WAKE=create("rising_ward_brush",DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS,8192,false,false,CompositeState.builder()
                        .setShaderState(POSITION_COLOR_TEX_SHADER).setCullState(NO_CULL)
                        .setTextureState(new TextureStateShard(BRUSH,false,false))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY).setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
        static RenderType plain(String n,boolean glow) {
            return create(n,DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,8192,false,false,
                    CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setCullState(NO_CULL)
                            .setTransparencyState(glow?LIGHTNING_TRANSPARENCY:TRANSLUCENT_TRANSPARENCY)
                            .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        }
        private Layers(){super("ward",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});}
    }
    static RenderType layer(int pass) {
        return switch(pass){
            case 0->Layers.INK;
            case 1->Layers.WAKE;
            case 2->Layers.LIGHT;
            case 3->BladeRenderState.getSlashBladeBlendColorWrite(DRIVE_TEXTURE);
            default->BladeRenderState.getSlashBladeBlendLuminous(DRIVE_TEXTURE);
        };
    }

    static void draw(int pass,PoseStack pose,VertexConsumer out,Ward w,double t,double opacity,int quality,boolean high) {
        int ink=mix(0x0b1321,w.rgb,.32), light=mix(w.rgb,0xcadfff,.25);
        int hot=mix(light,0xfff4de,high?.72:.45);
        if(pass>=3){drive(pass,pose,out,w,t,opacity,ink,light,hot,quality,high);return;}
        new Cut(out,pose.last().pose(),w,t,opacity,ink,light,hot).draw(pass,quality);
    }

    private static final class Cut {
        final VertexConsumer out;final Matrix4f matrix;final Ward ward;final double t,opacity;
        final int ink,light,hot;
        Cut(VertexConsumer out,Matrix4f matrix,Ward ward,double t,double opacity,int ink,int light,int hot){
            this.out=out;this.matrix=matrix;this.ward=ward;this.t=t;this.opacity=opacity;
            this.ink=ink;this.light=light;this.hot=hot;
        }
        void point(double x,double y,double z,int c,double a) {
            out.vertex(matrix,(float)x,(float)y,(float)z).color(c>>16&255,c>>8&255,c&255,alpha(a)).endVertex();
        }
        int alpha(double a){return (int)Math.round(255*sat(opacity*a));}
        void ground(double x,double z,int c,double a){
            point(x,ward.floor(x,z),z,c,a);
        }
        void paint(double x,double z,int c,double a,double u,double v){
            out.vertex(matrix,(float)x,(float)ward.floor(x,z)+.003f,(float)z)
                    .color(c>>16&255,c>>8&255,c&255,alpha(a)).uv((float)u,(float)v).endVertex();
        }
        void draw(int pass,int quality) {
            double back=openedRear(t),front=bladeFront(t);
            if(front>back){
                // Clip the last segment at the actual tip even at low quality: no glowing empty space ahead.
                int slices=Math.max(2,(int)Math.ceil((front-back)*(quality>0?3.8:2.3)));
                for(int k=0;k<slices;k++){
                    double a=back+(front-back)*k/slices,b=back+(front-back)*(k+1)/slices;
                    if(pass!=1 && t<OPEN_TICKS)centre(pass,a,b);
                    for(int sign=-1;sign<=1;sign+=2) {
                        bank(pass,a,b,sign);
                    }
                }
                if(pass==2){endMark(REAR);endMark(FRONT);}
            }
            if(pass==2) for(Impact h:ward.hits) {
                double age=t-h.tick();if(age>=0&&age<CONTACT_TICKS)contact(h,age,quality);
            }
        }
        void centre(int pass,double a,double b) {
            if(scar(a,t)+scar(b,t)<.006)return;
            double wa=.016+.038*scar(a,t),wb=.016+.038*scar(b,t);
            double aa=scar(a,t),ab=scar(b,t);
            if(pass==0){wa*=1.85;wb*=1.85;}
            int c=pass==0?ink:hot;double alpha=pass==0?.73:.93;
            ground(-wa,a,c,alpha*aa);ground(-wb,b,c,alpha*ab);
            ground(wb,b,c,alpha*ab);ground(wa,a,c,alpha*aa);
        }
        void bank(int pass,double a,double b,int sign) {
            double fa=split(a,t),fb=split(b,t);
            if(fa+fb<.004)return;
            bankPoint(pass,a,sign,fa,false);bankPoint(pass,b,sign,fb,false);
            bankPoint(pass,b,sign,fb,true);bankPoint(pass,a,sign,fa,true);
        }
        void bankPoint(int pass,double z,int side,double f,boolean outer) {
            double u=sat((z-REAR)/(FRONT-REAR)), x=side*f*HALF_WIDTH;
            double wet=fresh(f), visible=edgeAlpha(f);
            double taper=.32+.68*Math.sin(Math.PI*u);
            // An uneven brush on either bank, not two identical neon rails.
            double grain=.56+.27*Math.sin(3.21*z+side*1.7)+.17*Math.sin(7.1*z-side*2.4);
            double breath=.92+.08*Math.sin(t*.106-z*1.27+side*.7);
            double press=0,breach=0;
            for(Impact hit:ward.hits) if(hit.face().side && hit.face().sign==side) {
                double dt=t-hit.tick();
                if(hit.blocked())press=Math.max(press,RisingWardWeave.press(Math.abs(z-hit.z()),dt));
                else breach=Math.max(breach,tear(z-hit.z(),0,dt));
            }
            if(pass==0){
                double spread=(.07+.07*grain+.13*wet)*taper;
                ground(x+side*(outer?spread*.54:-spread),z,ink,visible*(outer?.29:.64));return;
            }
            if(pass==1){
                double spread=(.21+.16*grain+.53*wet)*taper;
                // Native slash.png supplies the actual ink fibres. During the split they trail INWARD.
                double dx=outer?(.055+.12*wet)*taper:-spread;
                double texU=side<0?.04+.93*u:.965-.91*u;
                paint(x+side*(dx-press*.16),z,light,visible*breath*(.85+.45*wet)*(1-breach*.69),
                        texU,outer?.16:.89);return;
            }
            double glint=.42+.38*grain+.36*wet+press;
            // Thin core stays at the live boundary; contact can briefly pinch or tear its outward fringe.
            double dx=(outer?1:-1)*(.014+.018*grain+.027*wet)*taper;
            ground(x+side*dx,z,outer?light:hot,
                    visible*glint*breath*(outer?.22:.82)*(1-.82*breach));
        }
        void endMark(double z) {
            double f=split(z,t);if(f<=.12)return;
            double w=f*HALF_WIDTH, drift=(z==FRONT?-1:1)*.16;
            // Open calligraphic corners, not a closed rectangular magic circle.
            for(int sign=-1;sign<=1;sign+=2){
                ground(sign*w,z+drift,light,.10*f);ground(sign*(w-.018*f),z,hot,.57*f);
                ground(sign*w*.51,z,light,0);ground(sign*(w-.043*f),z+.031*Math.signum(drift),light,.24*f);
            }
        }
        void contact(Impact h,double age,int quality) {
            double life=1-smooth(age/CONTACT_TICKS);
            if(h.blocked()){
                brokenRing(h,age,life,quality);
                if(quality>0&&age>2.3)brokenRing(h,age-2.3,.42*life,quality);
            } else {
                for(int side=-1;side<=1;side+=2) for(int j=0;j<10;j++){
                    double a=-1+2*j/10d,b=-1+2*(j+1)/10d;
                    lip(h,a,side,false,age,life);lip(h,b,side,false,age,life);
                    lip(h,b,side,true,age,life);lip(h,a,side,true,age,life);
                }
            }
        }
        void local(Impact h,double du,double dy,double n,int c,double a){
            Wall wall=h.face();
            double x=h.x()+(wall.side?n*wall.sign:du),z=h.z()+(wall.side?du:n*wall.sign);
            double y=h.y()+dy,base=ward.floor(x,z)+.014;
            point(x,Math.max(base,y),z,c,a*sat(1-6*Math.max(0,base-y)));
        }
        void brokenRing(Impact h,double age,double life,int q){
            // Two imperfect arcs bow INTO the contact like a brief pressure print. No hit: no vertical geometry.
            int count=q>0?14:9;
            for(int lobe=0;lobe<2;lobe++) for(int j=0;j<count;j++){
                double a=j/(double)count,b=(j+1)/(double)count;
                ring(h,lobe,a,false,age,life);ring(h,lobe,b,false,age,life);
                ring(h,lobe,b,true,age,life);ring(h,lobe,a,true,age,life);
            }
        }
        void ring(Impact h,int lobe,double u,boolean out,double age,double life) {
            double a=(lobe==0?-.62:2.66)+u*(lobe==0?2.98:2.52);
            double weight=Math.sin(Math.PI*u), radius=.115+.77*(1-Math.exp(-age*.22));
            double r=radius+(out?1:-1)*(.018+.037*life)*weight;
            local(h,Math.cos(a)*r,Math.sin(a)*r*.71,-.115*life*weight+(out?.03:0),
                    out?light:hot,life*weight*(out?.19:.98));
        }
        void lip(Impact h,double u,int side,boolean outer,double age,double life){
            double tip=Math.max(0,1-u*u), along=u*(.31+.47*smooth(age/2.7));
            double cross=side*(.019+.16*Math.sin(Math.PI*sat(age/CONTACT_TICKS))+(outer?.09:0))*tip;
            local(h,.48*along+.88*cross,.88*along-.48*cross,-.10*life-.07*tip,
                    outer?light:hot,life*tip*(outer?.15:1));
        }
    }

    // Fade the two tips and let the native crest carry the most light. The stock drive.obj's positive
    // local Z is its leading edge; neither the yaw convention nor the native mesh is mirrored.
    private static final BiFunction<Vector4f,Integer,Integer> RIDGE=(pos,a)->
            (int)Math.round(a*(.21+.79*smooth((pos.z()-28)/89)));
    private static void drive(int pass,PoseStack p,VertexConsumer out,Ward w,double t,double opacity,
                              int ink,int light,int hot,int quality,boolean high){
        double visible=driveAlpha(t)*opacity;if(visible<.008)return;
        WavefrontObject mesh=BladeModelManager.getInstance().getModel(DRIVE);
        if(mesh==null)return;
        var previousAlpha=Face.alphaOverride;var previousUv=Face.uvOperator;
        try{
            Face.resetAlphaOverride();Face.setUvOperator(1,1,0,0);
            int body=pass==3?mix(ink,w.rgb,.54):light;
            if(pass==4&&quality>0&&t>1.15&&t<TRAVEL_TICKS+1){
                // A single short, low-energy exposure follows it; never summon another damaging entity.
                drivePose(p,out,mesh,w,t-.62,body,visible*.15,.88);
            }
            if(pass==4)Face.setAlphaOverride(RIDGE);
            drivePose(p,out,mesh,w,t,body,visible*(pass==3?.66:.94),1);
            if(pass==4&&high&&quality>0)
                drivePose(p,out,mesh,w,t,hot,visible*.68,.86);
        }finally{Face.setAlphaOverride(previousAlpha);Face.uvOperator=previousUv;}
    }
    private static void drivePose(PoseStack p,VertexConsumer out,WavefrontObject mesh,Ward w,
                                  double t,int c,double a,double inner){
        double birth=smooth(t/2.25),z=bladeFront(t),rise=sat(t/TRAVEL_TICKS);
        double sx=(.0053+.0058*birth)*inner,sz=(.0064+.0042*birth)*inner;
        double roll=-35-36*birth-8*rise; // the cut stands up as it leaves the native upper slash
        double x=.29*(1-birth),base=w.floor(0,z);
        // The lowest crescent horn skims the ground while its point lays the centre cut.
        double y=base+.045+Math.abs(97*sx*Math.sin(Math.toRadians(roll)));
        p.pushPose();
        try{
            p.translate(x,y,z);
            // Cant the plane slightly toward the caster's viewpoint: edge-on a vertical Drive
            // otherwise collapses to a stick in first person. Pivot at the same leading tip.
            p.mulPose(Axis.YP.rotationDegrees((float)(-25+7*birth)));
            p.mulPose(Axis.ZP.rotationDegrees((float)roll));
            p.scale((float)sx,(float)(.012*inner),(float)sz);
            p.translate(0,0,-130);
            mesh.tessellatePart(out,p,LightTexture.FULL_BRIGHT,c&0xffffff|(int)Math.round(255*sat(a))<<24,"base");
        }finally{p.popPose();}
    }
    private static int mix(int a,int b,double t) {
        return (int)(((a>>16)&255)*(1-t)+((b>>16)&255)*t)<<16 |
                (int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t)<<8 | (int)((a&255)*(1-t)+(b&255)*t);
    }
    private RisingWardArt(){}
}
