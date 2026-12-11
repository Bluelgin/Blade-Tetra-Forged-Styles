import json
import math
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / "src/main/resources/assets/blade_tetra/material_art_v2"
COVERAGE = json.loads(Path(__file__).with_name("material_art_v2_coverage.json").read_text())

def load_no_duplicates(path):
    def object_from_pairs(pairs):
        result = dict(pairs)
        if len(result) != len(pairs):
            raise ValueError(f"duplicate material art key in {path}")
        return result
    return json.loads(path.read_text(), object_pairs_hook=object_from_pairs)

class FullMaterialArtTest(unittest.TestCase):
    def test_no_stock_material_is_missing_or_accidentally_replaces_a_special_case(self):
        core = load_no_duplicates(ART / "core.json")
        compat = load_no_duplicates(ART / "compat.json")
        self.assertEqual(set(COVERAGE["core"]), core.keys())
        self.assertEqual(set(COVERAGE["compat"]), compat.keys())
        self.assertEqual((len(core), len(compat)), (29, 35))
        self.assertFalse(core.keys() & compat.keys())
        self.assertFalse((core.keys() | compat.keys()) & set(COVERAGE["special"]))
        source = (ROOT / "src/main/java/dev/bladetetra/client/OrdinarySurfaceArtV2.java").read_text()
        motifs = set(re.findall(r"\b[A-Z][A-Z_]+\b", source.partition("enum Motif {")[2].split("}", 1)[0]))
        self.assertGreaterEqual(len(motifs), 18)
        for key, recipe in (core | compat).items():
            with self.subTest(key=key):
                self.assertIn(recipe.get("motif"), motifs)
                self.assertFalse(set(recipe) - {"motif", "scale", "relief", "bias", "dark", "mid", "light", "accent"})
                for field, low, high in (("scale", .5, 2.5), ("relief", .05, .55), ("bias", -.15, .15)):
                    self.assertTrue(math.isfinite(recipe[field]))
                    self.assertTrue(low <= recipe[field] <= high)
                for field in ("dark", "mid", "light", "accent"):
                    if field in recipe:
                        self.assertRegex(recipe[field], "^#[0-9a-fA-F]{6}$")

    def test_confusable_materials_have_different_surface_designs(self):
        data = load_no_duplicates(ART / "core.json") | load_no_duplicates(ART / "compat.json")
        for a, b in (("stone", "andesite"), ("diamond", "emerald"), ("silver", "tin"),
                     ("oak", "spruce"), ("dragonsteel_fire", "dragonsteel_ice"),
                     ("dragonsteel_fire", "dragonsteel_lightning")):
            with self.subTest(a=a, b=b):
                self.assertNotEqual(data[a]["motif"], data[b]["motif"])

    def test_runtime_art_package_is_shared_and_small(self):
        files = list(ART.glob("*"))
        self.assertLessEqual(sum(p.stat().st_size for p in files if p.is_file()), 65536)
        self.assertFalse(list(ART.glob("*.obj")))

if __name__ == "__main__":
    unittest.main()
