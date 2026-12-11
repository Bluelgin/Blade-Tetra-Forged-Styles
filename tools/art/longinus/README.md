# Longinus visual stage
Longinus is the first refinement of the same fictional katana. It shares the sweep, grip and lacquer family of Aeglos, with two blade sections joined by one subdued inset in place of the three floating fragments, a non-floating guard, and simpler sheath hardware. No forging requirements or combat behavior change.

From the repository root, generate it with NumPy and Pillow:
```sh
p=src/main/resources/assets/blade_tetra/model/revelation
python3 tools/art/longinus/build_longinus.py --reference "$p/aeglos" --out "$p/longinus"
```

The client chooses the stage model only when the corresponding original Revelation improvement is active. Its material template and texture cache are separate from Aeglos's. Fallback without the provider is the normal modular look. To record both stages through the real client renderer, use `./gradlew -PaeglosArtReview -PlonginusCompare -PrevelationTest runClient`.
