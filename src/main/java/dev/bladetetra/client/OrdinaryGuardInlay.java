package dev.bladetetra.client;

import dev.bladetetra.visual.MaterialAppearance.TsubaProfile;
import static dev.bladetetra.client.MaterialTextureStyleEngine.Palette;

/** Two opposed curling feather cuts or four stepped corner stamps. The mesh, not the pigment, cuts holes. */
final class OrdinaryGuardInlay {
    private OrdinaryGuardInlay() {}
    // Normalized authored face UV, best read on the 43-pixel diameter of a 256px atlas.
    private static final double[] WING={.31,-.73, .12,-.79, -.12,-.79, -.37,-.69, -.54,-.53, -.64,-.31, -.65,-.12};
    private static final double[] BARB={-.05,-.62, -.22,-.58, -.38,-.46, -.47,-.30};
    private static final double[] STEP={.36,.80, .54,.80, .68,.66, .68,.56, .80,.44, .80,.32};

    static int color(int metal, Palette p, float x,float y,TsubaProfile profile) {
        double scale=profile==TsubaProfile.KAKU ? 9.55:10.4;
        double u=(x-64)/scale, v=(y-70)/scale;
        // The ground is a broad reflection shared across the face, with no inherited circular track.
        float plane=(float)Math.max(0,Math.min(1,.50-.28*u-.19*v));
        int base=Palette.lerp(metal,p.shadow(),.18F);
        base=Palette.lerp(base,p.highlight(),plane*.13F);
        double cut=distance(profile,u,v), lip=distance(profile,u+.020,v+.050);
        if(cut<.044) return Palette.lerp(base,p.shadow(),.72F);
        if(lip<.049) return Palette.lerp(base,p.highlight(),.54F);
        return base;
    }

    private static double distance(TsubaProfile kind,double u,double v) {
        if(kind==TsubaProfile.KAKU) return path(Math.abs(u),Math.abs(v),STEP);
        return Math.min(Math.min(path(u,v,WING),path(-u,-v,WING)),
                Math.min(path(u,v,BARB),path(-u,-v,BARB))+.012);
    }

    private static double path(double u,double v,double[] path) {
        double best=Double.MAX_VALUE;
        for(int i=2;i<path.length;i+=2) {
            double ax=path[i-2], ay=path[i-1],dx=path[i]-ax,dy=path[i+1]-ay;
            double t=Math.max(0,Math.min(1,((u-ax)*dx+(v-ay)*dy)/(dx*dx+dy*dy)));
            double qx=u-(ax+t*dx),qy=v-(ay+t*dy);
            best=Math.min(best,qx*qx+qy*qy);
        }
        return Math.sqrt(best);
    }
}
