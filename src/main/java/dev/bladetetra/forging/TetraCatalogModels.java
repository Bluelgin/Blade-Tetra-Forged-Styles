package dev.bladetetra.forging;

import se.mickelus.tetra.module.data.VariantData;

import java.lang.reflect.Field;

/** Copy Tetra's public array without linking to its pre-6.17 or 6.17+ component type. */
final class TetraCatalogModels {
    private static final Field MODELS = findField();

    private TetraCatalogModels() {}

    static void copy(VariantData target, VariantData source) {
        try {
            MODELS.set(target, MODELS.get(source));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot copy Tetra catalog model metadata", e);
        }
    }

    private static Field findField() {
        try {
            return VariantData.class.getField("models");
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("Tetra catalog model metadata is unavailable", e);
        }
    }
}
