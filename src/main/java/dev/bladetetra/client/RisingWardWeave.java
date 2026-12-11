package dev.bladetetra.client;

import static dev.bladetetra.combat.RisingWardGeometry.*;

/** The moving blade and its wake share the server's clock and *local* cross-sections. */
final class RisingWardWeave {
    enum Wall {
        LEFT(true,-1), RIGHT(true,1), BACK(false,-1), END(false,1);
        final boolean side;
        final int sign;
        Wall(boolean side,int sign) {this.side=side;this.sign=sign;}
    }

    static double bound(double v,double low,double high){return Math.max(low,Math.min(high,v));}
    static double sat(double v){return bound(v,0,1);}
    static double smooth(double v){v=sat(v);return v*v*(3-2*v);}

    // World time makes high latency catch up. 'remaining' also works for a newly tracked viewer
    // whose local world's clock has not yet synced; don't replay the upswing halfway through.
    static int initialAge(long worldTime,long start,int remaining) {
        int elapsed=(int)bound((double)worldTime-start,0,TOTAL_TICKS);
        return Math.max(elapsed,TOTAL_TICKS-(int)bound(remaining,0,TOTAL_TICKS));
    }

    static Wall nearest(double x,double z,double age) {
        double back=openedRear(age),front=bladeFront(age);
        double side=Math.abs(Math.abs(x)-widthAt(bound(z,back,front),age));
        double fromBack=Math.abs(z-back),fromFront=Math.abs(z-front);
        if(side<=Math.min(fromBack,fromFront))return x<0?Wall.LEFT:Wall.RIGHT;
        return fromBack<fromFront?Wall.BACK:Wall.END;
    }

    static boolean reached(double z,double t){return t>=0&&z>=openedRear(t)&&z<=bladeFront(t);}
    static double split(double z,double t){return reached(z,t)?widthAt(z,t)/HALF_WIDTH:0;}

    /** Hairline left by the passing tip. It gives way to the two edges, not a third permanent line. */
    static double scar(double z,double t) {
        return reached(z,t)?1-smooth(split(z,t)/.88):0;
    }

    /** A damp glint is strongest mid-split, where the two banks of the cut are still peeling apart. */
    static double fresh(double f){return Math.sin(Math.PI*sat(f));}
    static double edgeAlpha(double f){return smooth(f/.36);}
    static double driveAlpha(double t){
        if(t<0||t>=TRAVEL_TICKS+2)return 0;
        return (.35+.65*smooth(t/1.25))*(1-smooth((t-TRAVEL_TICKS+.45)/2.45));
    }
    static double exit(double age,double end){return 1-smooth((age-end+4)/4);}

    static final int CONTACT_TICKS=10;
    /** A disturbance travels away from the real contact, not along a permanently rendered wall. */
    static double press(double distance,double age) {
        if(age<0||age>=CONTACT_TICKS)return 0;
        double front=.125*age,delta=distance-front;
        return (1-smooth(age/CONTACT_TICKS))*(.14*Math.exp(-distance*distance*9)+.24*Math.exp(-delta*delta*64));
    }

    static double tear(double du,double dv,double age) {
        if(age<0||age>=CONTACT_TICKS)return 0;
        double along=.48*du+.88*dv,cross=.88*du-.48*dv;
        return (1-smooth(age/CONTACT_TICKS))*Math.exp(-cross*cross*65)*(1-smooth((Math.abs(along)-.18)/.58));
    }

    private RisingWardWeave(){}
}
