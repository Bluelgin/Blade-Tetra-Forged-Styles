# Blade Tetra workbench glyphs

The editable pixel-art source is `src/main/resources/assets/blade_tetra/textures/gui/workbench_parts.png`.
This 256×256 RGBA sheet belongs only to Blade Tetra; it does not override Tetra's
shared sprites. Each occupied cell has at least one transparent pixel of padding.
Use nearest-neighbor for pixel editing or previews.

- A minor schematic or installed minor module samples **8×8** source pixels;
  major modules, major schematics and improvement schematics sample **16×16**.
  Do not point an 8×8 crop at a 16×16 icon expecting the UI to scale it down.
- Read/edit the glyph's `textureX` and `textureY` in the schematic and the
  matching module's `variants[].glyph` or `variants[].extract.glyph`.
  Share the artwork between both contexts when the footprints match.
- The workbench list multiplies the sprite by schematic rarity color. The
  installed module can also have a material or variant tint. Keep a recognizable
  silhouette without hue, and use more than one luminance for ridges and faces.
- Fish and custom-style entries retain their own sheets. Native repair, removal,
  wrap, socket and third-party aliases still use the provider's artwork.
  Installed improvement pips are Tetra's GUI chrome rather than schematic glyphs.

Run `./gradlew test --tests '*WorkbenchGlyphResourcesTest'` to check crop visibility,
padding, reference coverage and silhouette uniqueness across ordinary part families.
