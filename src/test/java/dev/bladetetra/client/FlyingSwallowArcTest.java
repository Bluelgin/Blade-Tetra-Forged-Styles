package dev.bladetetra.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FlyingSwallowArcTest {
    @Test void nativeUvSectionsStayOrderedAndBounded() {
        int last=0;
        for(int u=-10;u<=110;u++) {
            int index=FlyingSwallowArc.section(u*.01F);
            assertTrue(index>=last && index<FlyingSwallowArc.SECTIONS);
            last=index;
        }
        assertEquals(FlyingSwallowArc.SECTIONS-1,last);
    }

    @Test void fullRankKeepsEverySectionIntactAndLowRankLosesTheTailFirst() {
        for(int i=0;i<FlyingSwallowArc.SECTIONS;i++) {
            var p=FlyingSwallowArc.piece(i,1,false,false,0);
            assertEquals(1F,p.alpha());
            assertEquals(0F,Math.abs(p.dx())+Math.abs(p.dy())+Math.abs(p.dz()));
        }
        var head=FlyingSwallowArc.piece(0,.08F,false,false,0);
        var tail=FlyingSwallowArc.piece(5,.08F,false,false,0);
        assertEquals(1F,head.alpha());
        assertEquals(0F,tail.alpha());
    }

    @Test void aCutSplitsAcrossTheSlashWhileAnEmptyCrestFallsAndNeitherLingers() {
        var cut=FlyingSwallowArc.piece(0,.7F,true,false,4);
        var empty=FlyingSwallowArc.piece(0,.7F,false,true,4);
        assertTrue(Math.abs(cut.dx())>Math.abs(empty.dx()));
        for(int i=0;i<FlyingSwallowArc.SECTIONS;i++) {
            assertEquals(0F,FlyingSwallowArc.piece(i,.7F,true,false,10).alpha());
            assertEquals(0F,FlyingSwallowArc.piece(i,.06F,false,true,10).alpha());
        }
    }
}
