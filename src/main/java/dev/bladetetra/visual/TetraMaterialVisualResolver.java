package dev.bladetetra.visual;

import net.minecraft.resources.ResourceLocation;
import se.mickelus.tetra.data.DataManager;
import se.mickelus.tetra.data.MaterialStore;
import se.mickelus.tetra.effect.ItemEffect;
import se.mickelus.tetra.module.data.MaterialData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Resolves visual hints from Tetra's active material registry.
 *
 * <p>This deliberately depends only on Tetra's public material data. Addons
 * such as More Material Tetra therefore work without becoming hard runtime
 * dependencies and without copying their stats, effects, or assets.</p>
 *
 * <p>Provider-specific exceptions belong in
 * {@link MaterialVisualOverrideRegistry}. Keeping those overrides outside the
 * texture compositor prevents addon support from growing another hard-coded
 * branch inside the rendering hot path.</p>
 */
public final class TetraMaterialVisualResolver {
    private static volatile MaterialIndex cache;
    private static volatile long revision = 1L;

    // The visual API may be loaded before the Tetra store. Subscribe when it actually exists.
    private static MaterialStore observedStore;

    public static MaterialVisual resolve(String materialKey) {
        MaterialVisual override = MaterialVisualOverrideRegistry.resolve(materialKey);
        if (override != null) {
            return override;
        }

        MaterialIndex current = cache;
        if (current == null) {
            synchronized (TetraMaterialVisualResolver.class) {
                current = cache;
                if (current == null) {
                    current = buildIndex();
                    cache = current;
                }
            }
        }
        return current != null ? current.resolve(materialKey) : null;
    }

    /**
     * Revision used by generated-texture cache signatures. Explicit addon
     * overrides participate so registering or removing one cannot leave a stale
     * generated atlas in memory.
     */
    public static long revision() {
        return revision * 31L + MaterialVisualOverrideRegistry.revision();
    }

    public static synchronized void invalidate() {
        cache = null;
        revision++;
    }

    private static MaterialIndex buildIndex() {
        MaterialStore store = DataManager.instance == null ? null : DataManager.instance.materialData;
        if (store == null) return null;
        if (observedStore != store) {
            store.onReload(TetraMaterialVisualResolver::invalidate);
            observedStore = store;
        }
        var active = store.getData();
        return active == null ? null : MaterialIndex.from(active);
    }

    private record Definition(String id, String declaredKey, MaterialVisual visual) {}

    /**
     * Tetra's JSON resource ID and its declared variant key are not necessarily the same.
     * Index both, but never guess which provider a bare, ambiguous leaf referred to.
     * Exact resource IDs always win over an alias in another pack.
     */
    static final class MaterialIndex {
        private final Map<String, Definition> materials;
        private final Map<String, String> aliases;

        private MaterialIndex(Map<String, Definition> materials, Map<String, String> aliases) {
            this.materials = Map.copyOf(materials);
            this.aliases = Map.copyOf(aliases);
        }

        static MaterialIndex from(Map<ResourceLocation, MaterialData> store) {
            Map<String, Definition> materials = new HashMap<>();
            Map<String, String> aliases = new HashMap<>();
            Set<String> ambiguous = new HashSet<>();
            store.forEach((location, data) -> {
                if (location == null || data == null) return;
                String id = location.toString();
                String key = MaterialVisualKey.canonical(data.key);
                materials.put(id, new Definition(id, key, visual(data)));
                addAlias(aliases, ambiguous, key, id);
                addAlias(aliases, ambiguous, MaterialVisualKey.normalize(key), id);
            });
            return new MaterialIndex(materials, aliases);
        }

        private static void addAlias(Map<String, String> aliases, Set<String> ambiguous, String key, String id) {
            if (key.isEmpty() || ambiguous.contains(key)) return;
            String previous = aliases.putIfAbsent(key, id);
            if (previous != null && !previous.equals(id)) {
                aliases.remove(key);
                ambiguous.add(key);
            }
        }

        private Definition find(String key) {
            Definition exact = materials.get(key);
            if (exact != null) return exact;
            String physicalId = aliases.get(key);
            return physicalId == null ? null : materials.get(physicalId);
        }

        MaterialVisual resolve(String materialKey) {
            String key = MaterialVisualKey.canonical(materialKey);
            Definition found = find(key);
            if (found == null) return null;
            // The public resolver already checked an exact override for the requested ID.
            if (!found.id().equals(key)) {
                MaterialVisual byId = MaterialVisualOverrideRegistry.resolve(found.id());
                if (byId != null) return byId;
            }
            if (!found.declaredKey().equals(key) && found.declaredKey().contains(":")
                    && found.equals(find(found.declaredKey()))) {
                MaterialVisual byDeclaredKey = MaterialVisualOverrideRegistry.resolve(found.declaredKey());
                if (byDeclaredKey != null) return byDeclaredKey;
            }
            return found.visual();
        }
    }

    private static MaterialVisual visual(MaterialData data) {
        MaterialKind kind = MaterialKind.from(data.category);
        if (kind == null || data.tints == null || data.tints.texture < 0) return null;
        return new MaterialVisual(data.tints.texture & 0xFFFFFF, kind, surface(data.textures), visualTrait(data));
    }

    private static VisualTrait visualTrait(MaterialData data) {
        StringBuilder hints = new StringBuilder(MaterialVisualKey.normalize(data.key));
        if (data.effects != null) {
            for (ItemEffect effect : data.effects.getValues()) {
                if (effect != null && effect.getKey() != null) {
                    hints.append(' ')
                            .append(effect.getKey().toLowerCase(Locale.ROOT));
                }
            }
        }
        return VisualTrait.from(hints.toString());
    }

    private static SurfaceHint surface(String[] textures) {
        if (textures == null) {
            return SurfaceHint.DEFAULT;
        }
        for (String texture : textures) {
            String normalized = texture == null
                    ? ""
                    : texture.toLowerCase(Locale.ROOT);
            if (normalized.contains("polished")
                    || normalized.contains("shiny")) {
                return SurfaceHint.POLISHED;
            }
            if (normalized.contains("crude")
                    || normalized.contains("rough")) {
                return SurfaceHint.CRUDE;
            }
            if (normalized.contains("heavy")) {
                return SurfaceHint.HEAVY;
            }
        }
        return SurfaceHint.DEFAULT;
    }

    public record MaterialVisual(
            int color,
            MaterialKind kind,
            SurfaceHint surface,
            VisualTrait trait) {
    }

    public enum MaterialKind {
        METAL,
        GEM,
        BONE,
        WOOD,
        STONE,
        CLOTH,
        LEATHER;

        private static MaterialKind from(String category) {
            if (category == null) {
                return null;
            }
            return switch (category.toLowerCase(Locale.ROOT)) {
                case "metal" -> METAL;
                case "gem", "socket" -> GEM;
                case "bone" -> BONE;
                case "wood" -> WOOD;
                case "stone" -> STONE;
                case "fibre", "fabric" -> CLOTH;
                case "skin" -> LEATHER;
                default -> null;
            };
        }
    }

    public enum SurfaceHint {
        DEFAULT,
        POLISHED,
        CRUDE,
        HEAVY
    }

    /**
     * Broad visual families inferred from public material keys and effects.
     *
     * <p>The matching intentionally uses common words instead of addon ids so
     * future material packs receive a useful appearance without becoming hard
     * dependencies. Only one restrained primary trait is selected.</p>
     */
    public enum VisualTrait {
        NONE,
        FIRE,
        ICE,
        LIGHTNING,
        SOUL,
        SHADOW,
        CURSED,
        COSMIC,
        ARCANE,
        TOXIC;

        private static VisualTrait from(String hints) {
            String normalized = " "
                    + hints.toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9]+", " ")
                    .trim()
                    + " ";
            if (containsAny(
                    normalized,
                    "infinity", "cosmic", "stellar", "astral",
                    "galaxy", "space", "celestial", "star_power")) {
                return COSMIC;
            }
            if (containsAny(
                    normalized,
                    "lightning", "thunder", "electric", "electricity",
                    "electro", "shock", "storm", "voltage", "charged")) {
                return LIGHTNING;
            }
            if (containsAny(
                    normalized,
                    "fire", "flame", "blaze", "burn", "burning",
                    "heat", "lava", "magma", "infernal", "phoenix",
                    "fiery")) {
                return FIRE;
            }
            if (containsAny(
                    normalized,
                    "ice", "frost", "frozen", "glacial", "snow",
                    "winter", "cold")) {
                return ICE;
            }
            if (containsAny(
                    normalized,
                    "soul", "spirit", "ghost", "spectral",
                    "phantasm", "phantasmal", "necrotic", "necromancy",
                    "undead")) {
                return SOUL;
            }
            if (containsAny(
                    normalized,
                    "curse", "cursed", "dread", "corruption",
                    "corrupted", "demonic", "blood_magic", "blood_power")) {
                return CURSED;
            }
            if (containsAny(
                    normalized,
                    "shadow", "darkness", "night_power", "void",
                    "eclipse")) {
                return SHADOW;
            }
            if (containsAny(
                    normalized,
                    "toxic", "poison", "venom", "radiation",
                    "radioactive", "uranium", "plague", "acid")) {
                return TOXIC;
            }
            if (containsAny(
                    normalized,
                    "mana", "magic", "spell", "arcane", "rune",
                    "enchant", "enchanted", "enchantment", "occult",
                    "aether", "ender", "enderium")) {
                return ARCANE;
            }
            return NONE;
        }

        private static boolean containsAny(
                String value,
                String... needles) {
            for (String needle : needles) {
                String normalizedNeedle = needle.replace('_', ' ');
                if (value.contains(" " + normalizedNeedle + " ")) {
                    return true;
                }
            }
            return false;
        }
    }

    private TetraMaterialVisualResolver() {
    }
}
