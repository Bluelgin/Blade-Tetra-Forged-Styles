package dev.bladetetra.client;

import dev.bladetetra.visual.MaterialAppearance.TsubaProfile;
import mods.flammpfeil.slashblade.client.renderer.model.obj.Face;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;
import static org.junit.jupiter.api.Assertions.*;

class FishCordNativeCoverageTest {
    @Test void v2StockRopesKeepEveryTriangleAndSampleTheOriginalColourInLiveAndSealedFishAssemblies() throws Exception {
        for (String handle:new String[]{"wrapped","swift","stable"}) {
            String asset="/assets/blade_tetra/model/modular/alpha9/katana_basic_simple_"+handle+".obj";
            try (var in=Objects.requireNonNull(getClass().getResourceAsStream(asset))) {
                var raw=new WavefrontObject(asset,in);
                assertTrue(RaisedCordAtlas.supportsModel(raw));
                var view=OrdinaryBladeModelView.forAssembly(raw,"blade",TsubaProfile.MARU,AwakenedWeaponArt.Theme.NONE,false);
                assertTrue(OrdinaryBladeModelView.usesCordLayout(view));
                for (String group:new String[]{"blade","blade_damaged"}) {
                    List<Face> before=LegacyModelPartRenderer.faces(view,group);
                    long ropes=before.stream().filter(InventoryGuardGeometry::isCord).count();
                    assertEquals(handle.equals("stable"),ropes==0);
                    for (boolean cut:new boolean[]{false,true}) {
                        var prior=cut ? before.stream().filter(f->!InventoryGuardGeometry.isGuard(f)&&!DispersedBladeGeometry.steel(f)).toList() : before;
                        var after=LegacyModelPartRenderer.stockFishFaces(view,group,cut,cut,null);
                        assertEquals(prior.size(),after.size());
                        for (int i=0;i<prior.size();i++) {
                            Face a=prior.get(i),b=after.get(i);
                            float dv=InventoryGuardGeometry.isCord(a) ? 28/128F : 0;
                            assertFalse(InventoryGuardGeometry.isCord(b));
                            for(int j=0;j<a.vertices.length;j++) {
                                assertEquals(a.textureCoordinates[j].u,b.textureCoordinates[j].u,1.e-5F);
                                assertEquals(a.textureCoordinates[j].v-dv,b.textureCoordinates[j].v,1.e-5F);
                                assertEquals(a.vertices[j].x,b.vertices[j].x,1.e-4F);
                                assertEquals(a.vertices[j].y,b.vertices[j].y,1.e-4F);
                                assertEquals(a.vertices[j].z,b.vertices[j].z,1.e-4F);
                            }
                        }
                    }
                }
            }
        }
    }
}
