package dev.bladetetra.client;

import org.junit.jupiter.api.Test;
import static dev.bladetetra.client.RisingWardWeave.*;
import static dev.bladetetra.combat.RisingWardGeometry.*;
import static org.junit.jupiter.api.Assertions.*;

class RisingWardWeaveTest {
    @Test void noPaintAtTheFarEndBeforeTheSwordReachesIt(){
        assertFalse(reached(FRONT,0));
        for(int q=0;q<TRAVEL_TICKS*8;q++){
            double t=q/8d;
            assertFalse(reached(bladeFront(t)+.002,t));
            assertEquals(0,scar(FRONT,t));assertEquals(0,edgeAlpha(split(FRONT,t)));
            assertEquals(0,driveAlpha(-1));
        }
        assertEquals(1,scar(FRONT,TRAVEL_TICKS),1e-9);
        assertEquals(0,split(FRONT,TRAVEL_TICKS),1e-9);
        assertTrue(driveAlpha(3)>.85);assertEquals(0,driveAlpha(OPEN_TICKS));
    }
    @Test void centreTracePartsLocallyBehindTheBladeAndThenDisappears(){
        for(double z:new double[]{REAR,-.5,0,1.5,4,FRONT}){
            double arrived=z<0?2*z/REAR:TRAVEL_TICKS*z/FRONT;
            assertEquals(1,scar(z,arrived+1e-8),1e-8);
            double w=split(z,arrived+2.5);
            assertEquals(widthAt(z,arrived+2.5),w*HALF_WIDTH,1e-8);
            assertTrue(w>0 && w<1 && scar(z,arrived+2.5)>0 && edgeAlpha(w)>0);
            assertEquals(0,scar(z,arrived+5));
            assertEquals(1,edgeAlpha(split(z,arrived+5)));
            assertEquals(1,fresh(w),1e-8);
        }
        assertTrue(split(0,4)>split(2,4));assertEquals(0,split(5,4));
    }
    @Test void contactIsLocalToTheMovingEdgeNotTheFutureRectangle(){
        double t=4,z=1.5,w=widthAt(z,t);
        assertTrue(w>0&&w<HALF_WIDTH);
        assertSame(Wall.LEFT,nearest(-w,z,t));assertSame(Wall.RIGHT,nearest(w,z,t));
        assertSame(Wall.END,nearest(.05,bladeFront(t),t));assertSame(Wall.BACK,nearest(0,REAR,OPEN_TICKS));
        assertTrue(press(0,0)>press(.7,0));assertTrue(press(.625,5)>press(.625,0));
        assertTrue(tear(.48*.45,.88*.45,1)>5*tear(.88*.45,-.48*.45,1));
        assertEquals(0,press(0,CONTACT_TICKS));assertEquals(0,tear(0,0,CONTACT_TICKS));
    }
    @Test void lateOpenNeverReplaysTheSwordAndEarlyCloseFades(){
        assertEquals(0,initialAge(10,10,TOTAL_TICKS));
        assertEquals(37,initialAge(1040,1003,TOTAL_TICKS));
        assertEquals(64,initialAge(5,94,TOTAL_TICKS-64));
        assertEquals(TOTAL_TICKS,initialAge(1200,1000,10));
        assertEquals(1,exit(40,TOTAL_TICKS));assertTrue(exit(TOTAL_TICKS-1,TOTAL_TICKS)>0);
        assertEquals(0,exit(TOTAL_TICKS,TOTAL_TICKS));
    }
}
