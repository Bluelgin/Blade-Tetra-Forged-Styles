# Technique scroll artwork

The four inventory icons use Tetra's existing rolled parchment textures (including its blue and dark variants) and its existing tintable binding. A transparent 16×16 decal supplies the only new art on each inventory scroll. No Tetra texture has been copied into this project.

The matching 16×16 Tetra workbench symbols sit at pixel (2, 2), (22, 2), (42, 2), and (62, 2) of `textures/gui/technique_glyphs.png`, in flying swallow, rising ward, torch cast, and quiet draw order. Retain the surrounding transparent pixels.

The item model selects the cover from the saved Tetra scroll data; it does not alter the item, the schematic it unlocks, or the placed scroll block.

To reproduce the art with Pillow, run `python art/technique-scrolls/make_technique_glyphs.py /tmp/technique-art` and `python art/technique-scrolls/make_technique_overlays.py --output /tmp/technique-art`.

Salty Fish Ichimonji uses the same native rolled-scroll model with a silver fish charm. The renderer matches its existing five-part forging unlock; the four technique glyphs and the fish parts' existing workbench glyphs are unchanged.
