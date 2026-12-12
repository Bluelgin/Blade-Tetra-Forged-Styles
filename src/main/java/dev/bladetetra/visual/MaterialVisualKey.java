package dev.bladetetra.visual;

import java.util.Locale;
import java.util.regex.Pattern;

/** Shared normalization for material-visual lookup keys. */
final class MaterialVisualKey {
    private static final Pattern INVALID_ID = Pattern.compile("[^a-z0-9_./:-]");
    private static final Pattern INVALID_LEAF = Pattern.compile("[^a-z0-9_.-]");

    /** Provider-aware identity for explicit overrides. */
    static String canonical(String value) {
        if (value == null) {
            return "";
        }
        return sanitize(value.trim().toLowerCase(Locale.ROOT).replace('\\', '/'), true);
    }

    /** Legacy leaf lookup retained for the generic Tetra material index. */
    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String normalized = value.toLowerCase(Locale.ROOT);
        int namespace = normalized.lastIndexOf(':');
        if (namespace >= 0) {
            normalized = normalized.substring(namespace + 1);
        }
        int path = normalized.lastIndexOf('/');
        if (path >= 0) {
            normalized = normalized.substring(path + 1);
        }
        return sanitize(normalized, false);
    }

    private static String sanitize(String value, boolean fullId) {
        // Valid module keys need no regex matcher. Keep replacement semantics for
        // malformed addon keys, including supplementary Unicode characters.
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.'
                    || fullId && (c == '/' || c == ':')) continue;
            return (fullId ? INVALID_ID : INVALID_LEAF).matcher(value).replaceAll("_");
        }
        return value;
    }

    private MaterialVisualKey() {
    }
}
