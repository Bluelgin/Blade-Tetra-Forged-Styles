# Ordinary modular blade art

This is the visual assembly for ordinary Tetra SlashBlade modules. It does not change slot IDs, recipe costs, combat or stored stack data. Provider-specific Aeglos assets keep their own path, and named donor parts retain their own model and atlas. Awakened guard profiles and the salty-fish assembly keep their existing replacements.

## Model and atlas contract

- The 108 ordinary resource IDs are the Cartesian product of four blade forms, three sheath forms, three guard forms and three handles. Source parts are assembled offline rather than constructing geometry for each player or creating a material-specific OBJ. Do not put one UV layout or coordinate system into a different display state unchanged.
- The original world groups are `blade`, `blade_damaged`, `blade_fragment`, `sheath` and `effect`. Inventory uses `item_blade`, `item_damaged` and the separate sheathless `item_bladens` group.
- For an ordinary replacement whose guard is already authored, append `g bt_ordinary_assembly_v1` with **no faces**. The renderer checks the native group before remapping inventory UV. Unmarked resource pack overrides, a missing/removed guard and special appearances still use their existing guard path. The empty group never contributes a triangle to a sealed model.
- V2 adds a second empty marker, `g bt_ordinary_polish_v2`, after the V1 marker. Only V2 can opt into the new guard presentation and independently colored raised cord. A V1 resource pack may still benefit from the per-icon cache without adopting the new art direction.
- Keep the authored guard and its UV entirely within the guard island. The stock atlas splits work between the blade face, saya, handle, guard and fittings; sharpening, fuller, wrap dye, banner, preset artwork and other finishes remain separate inputs. A low-resolution atlas can carry large material cues without one full texture per palette.
- Raised wrap geometry on the two corded grips uses a separate logical UV island, `u=[1,47)`, `v=[87,109)` (the original grip coordinates with `v+28`). The stable grip's metal bands are not cord. Default cord finish contrasts with its handle's value without swapping hue; explicit dye controls the physical cord without tinting the underlying handle finish. Legacy packs with an incomplete weave tile retain the old painted wrap. Copy the compatible source finish into the new island for legacy/awakened paths. This is not an input to Aeglos.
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

For the stock family of saya, `python3 tools/art/ordinary_v1/rechart_saya.py --out "$stage/saya"` generates an alternate UV-only set of those masters. It retains the existing longitudinal U layout and the metal bands, opens the collapsed back/lining coordinates, and keeps the lacquer art in the original saya material island. Hand-authored scabbards do not run through this step at render time. The V2 stock seigaiha and sakura artwork can be regenerated with `python3 tools/art/ordinary_v1/build_saya_motifs.py --out "$stage/ordinary_v2"` (Pillow). When a resource pack replaces either path, the higher-priority artwork wins. The other five presets and banner paint use their existing paths.

## Review order

1. Compare a single unchanged material on the old and new blades, then compare several materials on a fixed model.
2. Compare each guard straight-on and at inventory scale; its recognition must not rely on hue. Check an explicitly removed guard separately.
3. Test static blade/sheath clearance for all twelve pairs, then first/third person and withdrawal/return in Forge. Static clearance alone is not a guarantee for animated frames.
4. Exercise broken blades and fragments, item/no-sheath paths, custom sheath art and dyes, and a named/legacy donor. Reopen a world and reload the resource pack. Compare old and new compressed JAR size and profile if using high-poly authored pieces.
5. When measuring inventory performance, open a second pass over the same 27 and 54 distinct assemblies. Measure the cache for the actual item target, not a simulated full-model cache, and do not confuse a cache hit with a game frame-rate result. Verify that the export path still includes all geometry groups and that the exported blade can be loaded with only the receiving mods.

## Shared material surfaces

The polished ordinary model uses `assets/blade_tetra/material_art_v2/{core,compat}.json` for daylight material art. There are 29 base material entries and 35 conditional compatibility entries. Conditional entries do not register or unlock an ingredient. The potato set and named ingot/donor art retain their original presentation; the seven scoped parts resolve their own material independently. Native wrapping and inset gemstones keep their original Tetra improvements and dye inputs.

Each recipe stores a broad surface motif, scale, relief, value bias and optional RGB accents. The catalog compiles small CPU-side maps once per resource setup, then applies them during the existing WORLD/ITEM atlas bakes. It adds no model permutations, render pass or extra GPU texture. The old `ordinary_finish_index.png` layout is unchanged; missing/invalid recipes fall back per material. Only the supported polished atlas uses this layer. The visual override/cache can retain material IDs that the item encodes explicitly. When old data only has an ambiguous short name, the renderer does not guess a provider.

Old FOX/soul themes, named donor and Salty Fish paths do not opt in. Aeglos still exits through its own renderer. Ground metal, wood, stone or gem highlights are daylight art, not extra emissions; native source emissions remain separate. A painted scabbard uses its lacquer/illustration path and the new surface does not repaint the artwork. The combined export still bakes the same world and inventory surfaces into the independent receiving atlas.

Run `python3 tools/ci/test_full_material_art.py` to check coverage, schema, confusable pair motifs and resource budget; compare both world and inventory layouts at the same resolution when tuning. Check iron versus netherite, silver versus tin, stone versus andesite, diamond versus emerald, and oak versus spruce under the same light with the unmodified geometry. Check explicit dyed cord, all dyed wool colors, cropped ornaments, and resource-manager reloads separately from brightness comparisons.
