package dev.bladetetra.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bladetetra.BladeTetra;
import dev.bladetetra.config.ClientVisualConfig;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import mods.flammpfeil.slashblade.event.client.RenderOverrideEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Short, depth-tested phonograms, not a silence aura. Cosmetic: never alters game events, light or audio. */
@Mod.EventBusSubscriber(modid=BladeTetra.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class QuietDrawVfx {
    private QuietDrawVfx() {}
    private static final int OPEN=0, LAND=1, CHEST=2, END=3;
    private static final int[] LENGTH={30,12,17};
    private static final int[] HUES={0xbdecdf,0x99c5dd,0xc4c5e0,0xb3dfe8,0xe6c897,0x92c4c2};
    // Positions of separate source echoes in caster space. They are fixed at emission, not camera billboards.
    private static final double[][] SOURCES={
            {-3.4,.18,1.45}, {-2.25,1.00,-1.2}, {-.91,1.94,2.54},
            {2.22,1.62,2.04}, {3.38,.31,.18}, {.58,.16,-2.35}};
    private static final double[] DLY={.72,0,1.14,.42,.88,1.40};
    private static final Map<WavefrontObject,Vector3f> MOUTHS=new WeakHashMap<>();
    private static final Map<Integer,Capture> ANCHORS=new HashMap<>();
    private static final Map<Integer,Long> HELD=new HashMap<>();
    private static final ArrayList<Pulse> PULSES=new ArrayList<>();
    private static final Matrix4f VIEW=new Matrix4f(),PROJECTION=new Matrix4f();
    private static WeakReference<ClientLevel> world=new WeakReference<>(null);
    private static Vec3 frameEye=Vec3.ZERO;
    private static boolean frameReady;
    private static final MultiBufferSource.BufferSource BUFFER=MultiBufferSource.immediate(new BufferBuilder(98304));
    private static final Vec3 UP=new Vec3(0,1,0);
    private record Capture(Vec3 offset,long tick,boolean first) {}
    private static final class Pulse {
        final int phase,actor;
        final Vec3 at;
        final double cos,sin,seed;
        int age;
        Pulse(int p,int id,Vec3 origin,float yaw,long tick) {
            phase=p;actor=id;at=origin;cos=Math.cos(Math.toRadians(yaw));sin=Math.sin(Math.toRadians(yaw));
            seed=.009*(Math.floorMod(id*31L+tick*7L,601));
        }
        Vec3 station(double x,double y,double z) { return at.add(x*cos-z*sin,y,x*sin+z*cos); }
    }
    private static final class Layers extends RenderType {
        static final RenderType TAPE=create("blade_tetra_quiet_draw_waveform",DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,65536,false,false,CompositeState.builder().setShaderState(POSITION_COLOR_SHADER)
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL)
                .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        private Layers(){super("sound",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});}
    }
    private static void sync(ClientLevel level){
        if(world.get()!=level || level==null&&(!PULSES.isEmpty()||!HELD.isEmpty())){
            PULSES.clear(); ANCHORS.clear(); HELD.clear();world=new WeakReference<>(level);frameReady=false;
        }
    }

    /** Called by the packet on the client main thread. Origins are feet for movement, block center/top for chests. */
    public static void show(int phase,int entityId,Vec3 origin,float yaw){
        Minecraft mc=Minecraft.getInstance();sync(mc.level);
        if(phase==END){HELD.remove(entityId);PULSES.removeIf(p->p.actor==entityId&&p.phase!=CHEST);ANCHORS.remove(entityId);return;}
        if(phase<0||phase>=LENGTH.length||mc.level==null||mc.getCameraEntity()==null||origin==null||
                !Double.isFinite(origin.x)||!Double.isFinite(origin.y)||!Double.isFinite(origin.z)||!Float.isFinite(yaw)||
                !ClientVisualConfig.ENABLE_BLADE_COMBAT_VFX.get())return;
        double range=Math.min(64,ClientVisualConfig.BLADE_COMBAT_VFX_DISTANCE.get())+4.;
        if(mc.getCameraEntity().distanceToSqr(origin)>range*range)return;
        if(phase!=OPEN && PULSES.stream().anyMatch(p->p.phase==phase&&p.actor==entityId&&p.age<=2&&p.at.distanceToSqr(origin)<.09))return;
        if(phase==OPEN){
            PULSES.removeIf(p->p.phase==OPEN&&p.actor==entityId);
            if(HELD.size()>=32&&!HELD.containsKey(entityId))HELD.remove(HELD.keySet().iterator().next());
            HELD.put(entityId,mc.level.getGameTime()+dev.bladetetra.combat.QuietDraw.DURATION);
        }
        int cap=Math.max(1,Math.min(14,ClientVisualConfig.BLADE_COMBAT_VFX_MAX_EFFECTS.get()));
        while(PULSES.size()>=cap)PULSES.remove(0);
        PULSES.add(new Pulse(phase,entityId,origin,yaw,mc.level.getGameTime()));
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();sync(mc.level);if(mc.level==null||mc.isPaused())return;
        PULSES.removeIf(p->++p.age>=LENGTH[p.phase]);long tick=mc.level.getGameTime();
        HELD.entrySet().removeIf(entry->entry.getValue()<=tick||mc.level.getEntity(entry.getKey())==null);
        ANCHORS.values().removeIf(c->tick-c.tick()>3);
    }
    static double localOpeningAge(Minecraft mc, float partial) {
        if (mc.level == null || mc.level != world.get() || mc.player == null) return -1;
        for (Pulse pulse : PULSES) {
            if (pulse.phase == OPEN && pulse.actor == mc.player.getId()) return pulse.age + partial;
        }
        return -1;
    }

    /** Local X points out of an ordinary modular sheath. Average only vertices on the terminal lip. */
    private static Vector3f mouth(WavefrontObject model){
        float hi=-Float.MAX_VALUE,lo=Float.MAX_VALUE,y0=Float.MAX_VALUE,y1=-Float.MAX_VALUE,z0=Float.MAX_VALUE,z1=-Float.MAX_VALUE;
        for(var g:model.groupObjects) if("sheath".equals(g.name)) for(var f:g.faces) for(var v:f.vertices){
            hi=Math.max(hi,v.x);lo=Math.min(lo,v.x);}
        if(!(hi>lo+.01f))return new Vector3f(Float.NaN);
        float near=hi-(hi-lo)*.018f;
        for(var g:model.groupObjects)if("sheath".equals(g.name))for(var f:g.faces)for(var v:f.vertices)if(v.x>=near){
            y0=Math.min(y0,v.y);y1=Math.max(y1,v.y);z0=Math.min(z0,v.z);z1=Math.max(z1,v.z);}
        return new Vector3f(hi,(y0+y1)*.5f,(z0+z1)*.5f);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST,receiveCanceled=true)
    public static void sheath(RenderOverrideEvent e){
        if(!frameReady||(PULSES.isEmpty()&&HELD.isEmpty())||!"sheath".equals(e.getOriginalTarget()))return;
        Player owner=SenbonzakuraDispersedRender.owner(e.getStack());
        if(owner==null||owner.level()!=world.get()||(!HELD.containsKey(owner.getId())&&PULSES.stream().noneMatch(p->p.actor==owner.getId()&&p.phase!=CHEST)))return;
        var local=MOUTHS.computeIfAbsent(e.getOriginalModel(),QuietDrawVfx::mouth);if(!local.isFinite())return;
        boolean first=SenbonzakuraDispersedRender.firstPersonPass();
        Matrix4f m=new Matrix4f(VIEW).invert();
        if(first)m.mul(new Matrix4f(PROJECTION).invert().mul(RenderSystem.getProjectionMatrix()));
        Vector4f p=m.mul(e.getPoseStack().last().pose()).transform(new Vector4f(local,1));
        if(!p.isFinite()||Math.abs(p.w)<.00001f)return;
        Vec3 point=new Vec3(p.x/p.w,p.y/p.w,p.z/p.w).add(frameEye);
        Vec3 entityAt=owner.getPosition(Minecraft.getInstance().getPartialTick());
        if(point.distanceToSqr(entityAt)<5.76)ANCHORS.put(owner.getId(),new Capture(point.subtract(entityAt),owner.level().getGameTime(),first));
    }
    private static Vec3 socket(Pulse p,Entity entity,float partial){
        if(entity==null)return p.station(.28,1.03,.12);
        var mc=Minecraft.getInstance();boolean first=entity==mc.getCameraEntity()&&mc.options.getCameraType().isFirstPerson();
        Vec3 now=entity.getPosition(partial);Capture cap=ANCHORS.get(p.actor);
        if(cap!=null&&cap.first==first&&entity.level().getGameTime()-cap.tick<=2)return now.add(cap.offset);
        if(first){
            // Vanilla may omit the sheath from the hand pass. Let the strokes exit the lower edge
            // on the offhand side; never place a fake scabbard in front of the crosshair.
            var cam=mc.gameRenderer.getMainCamera();var fw=new Vec3(cam.getLookVector());var left=new Vec3(cam.getLeftVector());
            var up=new Vec3(cam.getUpVector());return cam.getPosition().add(fw.scale(.60)).add(left.scale(.35)).add(up.scale(-.35));
        }
        float y=entity instanceof Player pl?Mth.rotLerp(partial,pl.yBodyRotO,pl.yBodyRot):entity.getYRot();
        double a=Math.toRadians(y);return now.add(.29*Math.cos(a)-.12*Math.sin(a),entity.isCrouching()?.88:1.02,.29*Math.sin(a)+.12*Math.cos(a));
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()==RenderLevelStageEvent.Stage.AFTER_SKY){
            sync(Minecraft.getInstance().level);
            VIEW.set(e.getPoseStack().last().pose());PROJECTION.set(RenderSystem.getProjectionMatrix());
            frameEye=e.getCamera().getPosition();frameReady=true;return;}
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES||(PULSES.isEmpty()&&HELD.isEmpty())||
                !ClientVisualConfig.ENABLE_BLADE_COMBAT_VFX.get())return;
        var mc=Minecraft.getInstance();if(mc.level==null||mc.level!=world.get())return;
        Vec3 eye=e.getCamera().getPosition();PoseStack poses=e.getPoseStack();float part=e.getPartialTick();
        double str=ClientVisualConfig.BLADE_COMBAT_VFX_INTENSITY.get(),range=Math.min(64,ClientVisualConfig.BLADE_COMBAT_VFX_DISTANCE.get())+4.;
        if(str<.002)return;
        var type=Layers.TAPE;var out=BUFFER.getBuffer(type);
        for(Pulse p:PULSES){
            if(eye.distanceToSqr(p.at)>range*range)continue;
            Vec3 dest=p.phase==CHEST?p.at:socket(p,mc.level.getEntity(p.actor),part);
            // Keep all submitted vertices small even near the world border.
            poses.pushPose();
            try{
                poses.translate(p.at.x-eye.x,p.at.y-eye.y,p.at.z-eye.z);
                var pen=new Pen(out,poses.last().pose(),eye.subtract(p.at),Math.min(1.45,str));
                double age=p.age+part;
                if(p.phase==OPEN)opener(pen,p,dest.subtract(p.at),age,ClientVisualConfig.BLADE_COMBAT_VFX_QUALITY.get());
                else ripple(pen,p,dest.subtract(p.at),age);
            }finally{poses.popPose();}
        }
        // The active mark belongs to the REAL lip, not to a floating player-centred status field.
        // Render a tiny steady crescent, held at full length until the last ten seconds.
        for(var status:HELD.entrySet()){
            int id=status.getKey(); Entity actor=mc.level.getEntity(id); Capture cap=ANCHORS.get(id);
            if(actor==null||cap==null||mc.level.getGameTime()-cap.tick>2||actor.distanceToSqr(eye)>Math.min(24*24,range*range))continue;
            boolean first=actor==mc.getCameraEntity()&&mc.options.getCameraType().isFirstPerson();
            if(cap.first!=first)continue;
            Vec3 lip=actor.getPosition(part).add(cap.offset);
            double remaining=status.getValue()-mc.level.getGameTime()-part;
            double amount=unit(remaining/200.0);if(amount<=.001)continue;
            Vec3 f=eye.subtract(lip).normalize(),u=f.cross(UP).normalize(),v=f.cross(u);
            poses.pushPose();
            try{
                poses.translate(lip.x-eye.x,lip.y-eye.y,lip.z-eye.z);
                var pen=new Pen(out,poses.last().pose(),eye.subtract(lip),Math.min(1.15,str));Vec3 prev=null;
                for(int k=0;k<=8;k++){double angle=.40+2.75*amount*k/8.;
                    Vec3 next=u.scale(.034*Math.cos(angle)).add(v.scale(.018*Math.sin(angle))).add(f.scale(.008));
                    if(prev!=null)pen.line(prev,next,.004,0x99cbbe,.63);prev=next;}
            }finally{poses.popPose();}
        }
        BUFFER.endBatch(type);
    }
    private static final class Pen {
        final VertexConsumer out;final Matrix4f matrix;final Vec3 eye;final double strength;
        Pen(VertexConsumer o,Matrix4f m,Vec3 e,double s){out=o;matrix=m;eye=e;strength=s;}
        void point(Vec3 p,int c,int a){out.vertex(matrix,(float)p.x,(float)p.y,(float)p.z).color(c>>16&255,c>>8&255,c&255,a).endVertex();}
        void line(Vec3 a,Vec3 b,double w,int c,double opacity){
            if(opacity<.008)return;
            Vec3 dir=b.subtract(a),side=dir.cross(eye.subtract(a));double ls=side.lengthSqr();
            if(ls<1.e-12)return;side=side.scale(w/Math.sqrt(ls));
            int al=(int)(255*unit(opacity*strength));point(a.subtract(side),c,al);point(a.add(side),c,al);
            point(b.add(side),c,al);point(b.subtract(side),c,al);
        }
    }
    static double unit(double x){return Math.max(0,Math.min(1,x));}
    static double ramp(double a,double b,double x){double s=unit((x-a)/(b-a));return s*s*(3-2*s);}
    private static Vec3 bez(Vec3 a,Vec3 b,Vec3 c,Vec3 d,double u){double r=1-u;
        return a.scale(r*r*r).add(b.scale(3*r*r*u)).add(c.scale(3*r*u*u)).add(d.scale(u*u*u));}
    private static void opener(Pen pen,Pulse p,Vec3 dest,double age,int quality){
        int channels=quality<=0?3:quality==1?5:6;
        for(int j=0;j<channels;j++){
            var s=SOURCES[j];double delay=DLY[j];
            Vec3 from=p.station(s[0],s[1],s[2]).subtract(p.at);
            Vec3 lateral=new Vec3(-from.z,0,from.x).normalize();
            double sign=(j%2==0?1:-1);
            Vec3 near=from.scale(.68).add(lateral.scale(.42*sign)).add(0,.10+.05*j,0);
            Vec3 c2=dest.add(from.subtract(dest).scale(.19)).add(lateral.scale(-.33*sign)).add(0,.16+.045*j,0);
            // The leading edge travels in to the mouth first. The trailing packet subsequently
            // chases it; shortening each ray from both ends instead would just scale a magic circle.
            double head=.12+.88*ramp(4.2+delay,13.6+delay,age);
            double tail=.955*ramp(9.3+delay*.6,19.2+.24*delay,age)+.045*ramp(17.4,19.6,age);
            double alpha=ramp(.1+delay,4.0+delay,age)*(1-ramp(17.8,20.,age));
            if(head<=tail+.004||alpha<.009)continue;
            // Before reversal the silhouettes drift out from each little sound source.
            double outgoing=1-ramp(3.8,7.1,age);from=from.add(lateral.scale(sign*.18*outgoing*ramp(0,4.,age)));
            int cells=quality<=0?36:62;
            Vec3 last=null,upper=null;
            for(int k=0;k<=cells;k++){
                double u=tail+(head-tail)*(double)k/cells;
                Vec3 v=bez(from,near,c2,dest,u),next=bez(from,near,c2,dest,Math.min(1,u+.002));
                if(next.distanceToSqr(v)<1e-12)next=v.add(dest.subtract(c2).scale(.002));
                // Each tick is normal to the path in the viewing plane so the wavetrain is never
                // edge-on. The carrier's curve and endpoints stay in world space in every view.
                Vec3 axis=next.subtract(v).cross(pen.eye.subtract(v)).normalize();
                double lobe=.22+Math.exp(-Math.pow((u-(.21+.05*Math.sin(j*2.1)))/.075,2))+
                        .82*Math.exp(-Math.pow((u-.51)/.085,2))+.53*Math.exp(-Math.pow((u-.74)/.055,2));
                double env=(.12+.023*(j%3))*Math.pow(Math.max(0,1-u),.58)*lobe;
                double osc=.27+.73*Math.pow(Math.abs(Math.sin(64*u-age*.28+j*1.2+p.seed)),.72);
                Vec3 crest=v.add(axis.scale(env*osc));
                if(last!=null){pen.line(last,v,.016,0x10282e,alpha*.42);
                    pen.line(last,v,.0068,HUES[j],alpha*(j==4?.91:.96));
                    if(lobe>.78 && u<.96)pen.line(upper,crest,.004,HUES[j],alpha*.61);}
                if(k>0&&k<cells&&(head-tail>.11||k%3==0))
                    pen.line(v.subtract(axis.scale(env*osc*.72)),crest,.0046,HUES[j],alpha*(.5+.42*osc));
                last=v;upper=crest;
            }
        }
        // A few stepped reading ripples, then the mouth drops fully dark; no person-sized flash.
        if(age>11.6&&age<24.5){
            double a=ramp(11.6,16.7,age)*(1-ramp(19,24.5,age));Vec3 f=pen.eye.subtract(dest).normalize();
            Vec3 r=f.cross(UP).normalize(),v=f.cross(r);
            double radius=.026+.050*(1-ramp(13,19.4,age));Vec3 prior=null;
            for(int i=0;i<=15;i++){double rad=.15+4.3*i/15.;Vec3 x=dest.add(r.scale(radius*Math.cos(rad))).add(v.scale(.77*radius*Math.sin(rad)));
                if(prior!=null)pen.line(prior,x,.0068,0xb7f0dc,a*.9);prior=x;}
        }
    }
    private static void ripple(Pen pen,Pulse p,Vec3 dest,double age){
        boolean land=p.phase==LAND;
        double a=ramp(0,.8,age)*(1-ramp(land?7:6.2,land?11.1:16.6,age));
        if(a<.01)return;
        double fold=land?ramp(2.7,10.8,age):0;
        double radius=land?.10+.87*ramp(0,3.5,age):.13+.081*age;
        int color=land?0xa4d6d4:0xe8bc81;
        for(int j=0;j<3;j++){Vec3 prev=null;
            for(int k=0;k<=23;k++){double u=k/23.,b=.2+j*2.02+1.65*u+p.seed*.2;
                double r=radius*(1+.025*Math.sin(21*u+.4*age)),h=land?.047+.023*Math.sin(27*u)*Math.sin(Math.PI*u):
                        .12+.27*Math.sin(b)*radius;
                Vec3 pt=new Vec3(Math.cos(b)*r,h,Math.sin(b)*r);
                if(land)pt=pt.lerp(dest,fold).add(0,.11*Math.sin(fold*Math.PI)*Math.sin(u*Math.PI),0);
                if(prev!=null)pen.line(prev,pt,land?.011:.008,color,a*(.55+.34*Math.sin(Math.PI*u)));prev=pt;
            }
        }
    }
}
