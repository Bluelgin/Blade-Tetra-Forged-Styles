package dev.bladetetra.client;

import static dev.bladetetra.combat.RisingWardGeometry.*;

/** Parametrisation of the four upright faces. The gameplay volume owns the dimensions. */
final class RisingWardWeave {
    enum Wall {
        LEFT(true,-1), RIGHT(true,1), BACK(false,-1), END(false,1);
        final boolean side;
        final int sign;
        Wall(boolean side,int sign) { this.side=side; this.sign=sign; }
        double length() { return side ? FRONT-REAR : 2*HALF_WIDTH; }
        double x(double u,double outward) { return side ? sign*(HALF_WIDTH+outward) : u-HALF_WIDTH; }
        double z(double u,double outward) { return side ? REAR+u : (sign<0 ? REAR : FRONT)+sign*outward; }
        double u(double x,double z) { return bound(side ? z-REAR : x+HALF_WIDTH,0,length()); }
    }
    static final Wall[] WALLS=Wall.values();

    static Wall nearest(double x,double z) {
        double side=Math.abs(Math.abs(x)-HALF_WIDTH);
        double rear=Math.abs(z-REAR), front=Math.abs(z-FRONT);
        if (side<=Math.min(rear,front)) return x<0?Wall.LEFT:Wall.RIGHT;
        return rear<front?Wall.BACK:Wall.END;
    }
    static double bound(double v,double low,double high) { return Math.max(low,Math.min(high,v)); }
    static double sat(double v) { return bound(v,0,1); }
    static double smooth(double v) { v=sat(v); return v*v*(3-2*v); }
    /** The outline is real from tick zero. A second, visible stroke writes up the entire perimeter. */
    static double reveal(double age,double z) {
        return .18+.82*smooth((age-Math.abs(z)*.68)/3.5);
    }
    static double exit(double age,double end) { return 1-smooth((age-end+5)/5); }
    static final int CONTACT_TICKS=13;
    /** Local displacement of the ink film only: the luminous foot rail never leaves the collision edge. */
    static double press(double distance,double age) {
        if(age<0||age>=CONTACT_TICKS)return 0;
        double swell=(1-Math.pow(sat(age/CONTACT_TICKS),.72));
        double front=age*.16, delta=distance-front;
        return swell*(.22*Math.exp(-distance*distance*5.6)+.1*Math.exp(-delta*delta*34));
    }
    static double tear(double du,double dv,double age) {
        if(age<0||age>=CONTACT_TICKS)return 0;
        // Distance/length in the cut's own slanted coordinates.
        double along=.46*du+.89*dv, cross=.89*du-.46*dv;
        return (1-smooth(age/CONTACT_TICKS))*Math.exp(-cross*cross*52)
                * (1-smooth((Math.abs(along)-.38)/.53));
    }
    private RisingWardWeave() {}
}
