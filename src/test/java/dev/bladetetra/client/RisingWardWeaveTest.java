package dev.bladetetra.client;

import org.junit.jupiter.api.Test;
import static dev.bladetetra.client.RisingWardWeave.*;
import static dev.bladetetra.combat.RisingWardGeometry.*;
import static org.junit.jupiter.api.Assertions.*;

class RisingWardWeaveTest {
    @Test void fourVisualEdgesLieExactlyOnTheAuthoritativeInterior() {
        assertEquals(4,WALLS.length);
        for(Wall f:WALLS) {
            double mid=f.length()*.5;
            assertSame(f,nearest(f.x(mid,0),f.z(mid,0)));
            for(int j=0;j<=8;j++) {
                double u=f.length()*j/8d,x=f.x(u,0),z=f.z(u,0);
                assertTrue(x>=-HALF_WIDTH-1e-9 && x<=HALF_WIDTH+1e-9);
                assertTrue(z>=REAR-1e-9 && z<=FRONT+1e-9);
                assertTrue(Math.abs(Math.abs(x)-HALF_WIDTH)<1e-9 || Math.abs(z-FRONT)<1e-9 || Math.abs(z-REAR)<1e-9);
                assertEquals(u,f.u(x,z),1e-9);
            }
            assertEquals(0,f.u(f.x(-2,0),f.z(-2,0)),1e-9);
            assertEquals(f.length(),f.u(f.x(12,0),f.z(12,0)),1e-9);
        }
    }
    @Test void nativeCutAdvancesFromCasterButDistantBlockingEdgeIsNeverInvisibleAtStart() {
        assertTrue(reveal(0,FRONT)>0);
        assertTrue(reveal(3,0)>reveal(3,FRONT));
        for(Wall wall:WALLS)assertEquals(1,reveal(8,wall.z(wall.length(),0)),1e-9);
        assertEquals(1,exit(52,60),1e-9);assertEquals(0,exit(60,60),1e-9);
        assertTrue(exit(58,60)>0&&exit(58,60)<1);
    }
    @Test void aPushTravelsAcrossTheFilmButABreachSplitsAlongItsOwnAxis() {
        assertTrue(press(0,0)>press(.85,0));
        assertTrue(press(.8,5)>press(.8,0));
        assertTrue(tear(.46*.55,.89*.55,1)>tear(.89*.55,-.46*.55,1)*5);
        for(double age:new double[]{-1,CONTACT_TICKS,CONTACT_TICKS+1}) {
            assertEquals(0,press(0,age));assertEquals(0,tear(0,0,age));
        }
    }
}
