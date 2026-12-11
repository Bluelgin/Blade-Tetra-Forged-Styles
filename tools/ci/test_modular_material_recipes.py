"""The forged beam is a rod-path resource, not a new material family or a lighter fuller recipe."""
import hashlib
import json
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2] / "src/main/resources/data/tetra"
BEAM = "tetra:rod/forged_beam"
SLOT = "slashblade/fuller"


def resource(folder, name):
    return json.loads((ROOT / folder / "slashblade" / (name + ".json")).read_text(encoding="utf-8"))


class FullerRouteTest(unittest.TestCase):
    def test_fix_is_one_material_not_the_rod_family(self):
        for name in ("reinforced_fuller", "lightweight_fuller"):
            with self.subTest(name=name):
                schematic = resource("schematics", name)
                module = resource("modules", name)
                self.assertEqual([SLOT], schematic["slots"])
                self.assertEqual([SLOT], module["slots"])
                outcome, = schematic["outcomes"]
                variant, = module["variants"]
                self.assertEqual("slashblade/" + name, outcome["moduleKey"])
                self.assertEqual(name + "/", outcome["moduleVariant"])
                self.assertEqual(name + "/", variant["key"])
                # Native saved oak/bone module variants remain readable; neither was a workbench route.
                self.assertCountEqual(["tetra:metal/", "tetra:wood/", "tetra:bone/", BEAM],
                                      variant["materials"])
                recipe_selectors = ["tetra:metal/"]
                if name == "reinforced_fuller":
                    recipe_selectors.append(BEAM)
                self.assertCountEqual(recipe_selectors, outcome["materials"])

    @unittest.skipUnless(os.environ.get("BLADE_TETRA_PINNED_TETRA_JAR"),
                         "set BLADE_TETRA_PINNED_TETRA_JAR for offline verification of the actual 6.3.0 archive")
    def test_pinned_provider_material_refers_to_a_real_beam_not_a_misc_selector(self):
        jar = Path(os.environ["BLADE_TETRA_PINNED_TETRA_JAR"])
        self.assertEqual("a7a6b5b7063b4a099bbeb12f3f1c4ac08168e891ae2611b67955a15c35104ed0",
                         hashlib.sha256(jar.read_bytes()).hexdigest(), "supply the pinned original, not a remapped jar")
        with ZipFile(jar) as provider:
            correct = "data/tetra/materials/" + BEAM.split(":", 1)[1] + ".json"
            self.assertNotIn("data/tetra/materials/misc/forged_beam.json", provider.namelist())
            declaration = json.loads(provider.read(correct))
        self.assertEqual("misc", declaration["category"])  # Category does not name the resource folder.
        self.assertEqual("forged_beam", declaration["key"])
        self.assertEqual({"items": ["tetra:forged_beam"]}, declaration["material"])
        self.assertEqual("minecraft:netherite", declaration["requiredTools"]["hammer_dig"])


if __name__ == "__main__":
    unittest.main()
