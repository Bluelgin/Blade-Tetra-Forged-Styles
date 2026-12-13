package dev.bladetetra.combat;

import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlashBladeDependencyRangeTest {
    @Test
    void acceptsPreviousLineAndExplicitlyValidatedBackport() throws Exception {
        var config = Files.readString(Path.of("src/main/resources/META-INF/mods.toml"));
        var matcher = Pattern.compile("modId=\"slashblade\"\\s+mandatory=true\\s+versionRange=\"([^\"]+)\"")
                .matcher(config);
        assertTrue(matcher.find(), "SlashBlade must be a hard dependency");
        var range = VersionRange.createFromVersionSpec(matcher.group(1));
        for (var supported : List.of("1.9.63", "1.9.64", "1.9.65", "1.9.67")) {
            assertTrue(range.containsVersion(new DefaultArtifactVersion(supported)), supported);
        }
        for (var unsupported : List.of("1.9.62", "1.9.66", "1.9.68", "2.2.2")) {
            assertFalse(range.containsVersion(new DefaultArtifactVersion(unsupported)), unsupported);
        }
    }
}
