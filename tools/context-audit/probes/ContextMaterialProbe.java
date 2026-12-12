package dev.bladetetra.visual;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ContextMaterialProbe {
    @AfterEach void clear() {
        MaterialVisualOverrideRegistry.clearForTests();
    }

    private TetraMaterialVisualResolver.MaterialVisual visual(int color) {
        return new TetraMaterialVisualResolver.MaterialVisual(color,
                TetraMaterialVisualResolver.MaterialKind.METAL,
                TetraMaterialVisualResolver.SurfaceHint.POLISHED,
                TetraMaterialVisualResolver.VisualTrait.ARCANE);
    }

    @Test void p1_requireFullIdentity() {
        for (String bad : new String[]{"", "steel", ":steel", "example:"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> MaterialVisualOverrideRegistry.register(bad, visual(1)), bad);
        }
    }

    @Test void p2_invalidRegistrationIsAtomic() {
        long revision = MaterialVisualOverrideRegistry.revision();
        int count = MaterialVisualOverrideRegistry.registeredCount();
        for (String bad : new String[]{"bad namespace:steel", "example:steel?", "example:a:b"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> MaterialVisualOverrideRegistry.register(bad, visual(1)), bad);
            assertEquals(revision, MaterialVisualOverrideRegistry.revision());
            assertEquals(count, MaterialVisualOverrideRegistry.registeredCount());
        }
    }

    @Test void p3_providerIsolation() {
        var one = visual(0x88CCFF);
        var two = visual(0xFFAA66);
        MaterialVisualOverrideRegistry.register("one:metal/steel", one);
        MaterialVisualOverrideRegistry.register("two:metal/steel", two);
        assertEquals(one, MaterialVisualOverrideRegistry.resolve("one:metal/steel"));
        assertEquals(two, MaterialVisualOverrideRegistry.resolve("two:metal/steel"));
        assertNull(MaterialVisualOverrideRegistry.resolve("steel"));
    }

    @Test void p4_canonicalLookupAndDuplicateProtection() {
        var one = visual(0x88CCFF);
        MaterialVisualOverrideRegistry.register("Example:Metal/Steel", one);
        assertEquals(one, MaterialVisualOverrideRegistry.resolve("example:metal/steel"));
        long revision = MaterialVisualOverrideRegistry.revision();
        assertThrows(IllegalStateException.class,
                () -> MaterialVisualOverrideRegistry.register("EXAMPLE:METAL/STEEL", visual(2)));
        assertEquals(revision, MaterialVisualOverrideRegistry.revision());
    }

    @Test void p5_registrationLifecycle() {
        long initial = TetraMaterialVisualResolver.revision();
        var one = MaterialVisualOverrideRegistry.register("one:steel", visual(1));
        var two = MaterialVisualOverrideRegistry.register("two:steel", visual(2));
        long registered = TetraMaterialVisualResolver.revision();
        assertTrue(registered > initial);
        one.close();
        assertNull(MaterialVisualOverrideRegistry.resolve("one:steel"));
        assertNotNull(MaterialVisualOverrideRegistry.resolve("two:steel"));
        long closed = TetraMaterialVisualResolver.revision();
        assertTrue(closed > registered);
        one.close();
        assertEquals(closed, TetraMaterialVisualResolver.revision());
        two.close();
    }
}
