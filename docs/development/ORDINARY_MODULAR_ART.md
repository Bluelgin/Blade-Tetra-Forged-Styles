# Ordinary modular blade art

This is the visual assembly for ordinary Tetra SlashBlade modules. It does not change slot IDs, recipe costs, combat or stored stack data. Provider-specific Aeglos assets keep their own path, and named donor parts retain their own model and atlas. Awakened guard profiles and the salty-fish assembly keep their existing replacements.

## Model and atlas contract

- The 108 ordinary resource IDs are the Cartesian product of four blade forms, three sheath forms, three guard forms and three handles. Source parts are assembled offline rather than constructing geometry for each player or creating a material-specific OBJ. Do not put one UV layout or coordinate system into a different display state unchanged.
- The original world groups are `blade`, `blade_damaged`, `blade_fragment`, `sheath` and `effect`. Inventory uses `item_blade`, `item_damaged` and the separate sheathless `item_bladens` group.
- For an ordinary replacement whose guard is already authored, append `g bt_ordinary_assembly_v1` with **no faces**. The renderer checks the native group before remapping inventory UV. Unmarked resource pack overrides, a missing/removed guard and special appearances still use their existing guard path. The empty group never contributes a triangle to a sealed model.
- Keep the authored guard and its UV entirely within the guard island. The stock atlas splits work between the blade face, saya, handle, guard and fittings; sharpening, fuller, wrap dye, banner, preset artwork and other finishes remain separate inputs. A low-resolution atlas can carry large material cues without one full texture per palette.
- `python3 tools/ci/test_modular_visual_resources.py` checks every resource ID, group, texture index, material ownership of the guard and compressed asset budgets.

## Regenerate the 108 resources

Use Python 3 with NumPy. The original poses and assembly anchors have been calibrated into the versioned profiles; generating the assets does not require an older checkout, an online service or Blender.

```sh
models=src/main/resources/assets/blade_tetra/model/modular/alpha9
stage=$(mktemp -d)
python3 tools/art/ordinary_v1/rebuild.py --out "$stage/alpha9"
diff -qr "$stage/alpha9" "$models"
```

Editable parts, profiles and assembly sources live under `tools/art/ordinary_v1`, outside the runtime JAR. Edit one master rather than its completed permutations. See the [authoring notes](../../tools/art/ordinary_v1/README.md) for the component layout. The separate `tools/art/build_ordinary_finishes.py` produces the small, reusable ordinary finish atlas.

## Review order

1. Compare a single unchanged material on the old and new blades, then compare several materials on a fixed model.
2. Compare each guard straight-on and at inventory scale; its recognition must not rely on hue. Check an explicitly removed guard separately.
3. Test static blade/sheath clearance for all twelve pairs, then first/third person and withdrawal/return in Forge. Static clearance alone is not a guarantee for animated frames.
4. Exercise broken blades and fragments, item/no-sheath paths, custom sheath art and dyes, and a named/legacy donor. Reopen a world and reload the resource pack. Compare old and new compressed JAR size and profile if using high-poly authored pieces.
