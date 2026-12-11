# Ordinary Blade Tetra model authoring

Only the 108 ordinary alpha9 modular models are produced here. This tool does not touch salt-fish, Aeglos, named or other models.

From the repository root, using Python 3 and NumPy:

    python tools/art/ordinary_v1/rebuild.py --out src/main/resources/assets/blade_tetra/model/modular/alpha9

Use --only katana_basic_simple_wrapped to regenerate one of the 108 IDs. Use --out /tmp/ordinary-verify and compare checksums if reviewing changes. No live checkout of an older branch, network, Blender or SciPy is needed for this build. The module is for authoring only and is not packaged in the game JAR.

## Inputs

* parts_kernel.py and make_parts.py are the authored four blade and three grip families. The original mating envelopes are in profiles/shape-envelopes-v1.json.gz. Blades have their own silhouettes and planar transitions; the envelope only keeps their changes compatible with the original sockets.
* tsuba/ contains three independently authored guard meshes; saya/ contains one genuinely fitted scabbard for each of four blade lengths and three scabbard types. Replace a single master, never patch all of its permutations by hand. The CLI also accepts --tsubas and --sayas pointing to the corresponding authored master directories.
* profiles/registration-v1.json.gz contains the native, separately composed inventory poses and damage split positions, calibrated from pre-overhaul commit 650b9df. The only immutable legacy drawing surfaces stored are the common collar and non-weapon transparent icon carrier. It contains no old blade, guard, grip or scabbard display group. The calibration fixture can be rebuilt from the original release with the optional migration scripts; it is not needed for a normal art edit.
* slice a blade once in its own space. Its two capped pieces drive the broken weapon and fragment. The broken inventory icon uses seven separately placed slices, not a flat picture of a broken blade. The no-scabbard inventory state contains the exact intact sword and no scabbard parts.
* The eight renderable OBJ groups plus empty `bt_ordinary_assembly_v1` and `bt_ordinary_polish_v2` markers are a public runtime contract. Neither marker has faces; both must remain when the official model tooling is used. Face winding encodes flat normals; v/vt is intentional. The five-decimal UV grid is independent of the .001 position grid.

## Baseline verification

The first ordinary-v1 matrix was regenerated from these profiles and from the pre-upgrade assets independently: all 108 resulting OBJ files were byte-identical. A separate quantized readback confirmed no degenerate triangles, congruent world break caps, seven disconnected blade pieces per damaged inventory icon, and native no-sheath and sheath-only passes in all 108. Runtime/screenshot verification is a separate step.

## Saya cords

`python3 tools/art/ordinary_v1/build_saya_cords.py --check --check-native` reproduces
12 separate shared cord overlays and checks them against the world sheath groups of
all 108 ordinary Alpha9 models. It does not change their original OBJ geometry.
The base, quickdraw and spirit variants respectively use a short, tight and long
knot; only the loose loop and ends carry motion weights. The band, knot and
crossed cord at the tip have zero motion weight.

In game the overlay draws in the ordinary world sheath pass, including the
ordinary sheath preview. The normal flat inventory icon is unchanged. Local
held sheaths respond to view yaw; other players and static displays keep the
authored pose. Slot changes and discontinuous views reset motion. Cloth tint
uses the sheath material's color, with a darker thread on pale surfaces.
Named, awakened, fish, legacy and Aeglos assemblies keep their own renderers.
