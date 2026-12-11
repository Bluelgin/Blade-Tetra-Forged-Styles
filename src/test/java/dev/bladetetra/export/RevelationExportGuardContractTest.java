package dev.bladetetra.export;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RevelationExportGuardContractTest {
    private static final Path EXPORT = Path.of("src/main/java/dev/bladetetra/export");

    @Test
    void rejectRecordedImprovementsBeforeFlatteningCombatOrBakingArtwork() throws IOException {
        String guard = source("BladeExportSourceGuard");
        assertTrue(guard.contains("RevelationBladeState.hasRecordedImprovement(blade)"));
        assertTrue(guard.contains("blade_tetra.export.revelation_improvement_blocked"));
        ordered(source("BladeExportSnapshot"), "static BladeExportSnapshot captureOwnedStack(",
                "BladeExportSourceGuard.requirePortable(stack)", "modular.getAttributeModifiers(");
        ordered(source("BladeExportArt"), "static void check(",
                "BladeExportSourceGuard.requirePortable(stack)", "snapshot.model()");
    }

    @Test
    void savedChangesCannotReachServerApprovalAndThePlayerGetsTheSpecificReason() throws IOException {
        String session = source("BladeSealSessions");
        ordered(session, "static boolean open(", "begin(player, menu)",
                "catch (BladeExportSourceGuard.RevelationImprovementBlocked",
                "player.sendSystemMessage(BladeExportSourceGuard.revelationBlockedMessage())");
        ordered(session, "static BladeSealPackets.Preview begin(",
                "BladeExportSnapshot.captureOwnedStack(blade.copy())", "DRAFTS.put(player");
        ordered(session, "static void confirm(", "authorize(player, token, acknowledgeAwakeningLoss)",
                "player.sendSystemMessage(decision.hint())");
        ordered(session, "private static Decision authorize(", "DRAFTS.remove(player)",
                "BladeExportSourceGuard.hasRevelationImprovement(draft.blade())",
                "new Decision(null, Rejection.DATA, BladeExportSourceGuard.revelationBlockedMessage())",
                "BladeExportSnapshot.captureOwnedStack(draft.blade().copy())", "new Approved(");
    }

    private static String source(String name) throws IOException {
        return Files.readString(EXPORT.resolve(name + ".java"));
    }

    private static void ordered(String text, String... markers) {
        int after = 0;
        for (String marker : markers) {
            int at = text.indexOf(marker, after);
            assertTrue(at >= 0, () -> "Missing or out-of-order: " + marker);
            after = at + marker.length();
        }
    }
}
