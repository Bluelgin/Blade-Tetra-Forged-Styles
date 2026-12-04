"""The original art handoff manifest is the single size/path reference."""
import json
from pathlib import Path
import struct
import unittest

ROOT = Path(__file__).resolve().parents[2]
MANIFEST = ROOT / "docs/custom-style-art/export/asset-manifest.json"


def checked_path(root, value):
    path = (root / value).resolve()
    if not path.is_relative_to(root.resolve()):
        raise ValueError("Asset escaped repository")
    return path


def png_size(path):
    with path.open("rb") as f:
        header = f.read(24)
    if len(header) != 24 or header[:8] != b"\x89PNG\r\n\x1a\n" or header[8:16] != b"\x00\x00\x00\rIHDR":
        raise ValueError("Invalid PNG header: " + str(path))
    return struct.unpack(">II", header[16:24])


class CustomStyleAssetManifestTest(unittest.TestCase):
    def test_manifest_names_sources_and_runtime_png_sizes(self):
        data = json.loads(MANIFEST.read_text(encoding="utf-8"))
        self.assertEqual(1, data["version"])
        self.assertEqual("blade_tetra", data["namespace"])
        assets = data["assets"]
        self.assertTrue(assets)
        by_name = {a["name"]: a for a in assets}
        self.assertEqual(len(assets), len(by_name), "Duplicate asset name")
        self.assertEqual(len(assets), len({a["texture"] for a in assets}), "Duplicate texture path")
        for asset in assets:
            with self.subTest(asset=asset["name"]):
                self.assertTrue(asset["source"].startswith("docs/custom-style-art/sources/"))
                self.assertTrue(checked_path(ROOT, asset["source"]).is_file())
                self.assertTrue(asset["texture"].startswith("src/main/resources/assets/blade_tetra/textures/"))
                self.assertEqual(tuple(asset["size"]), png_size(checked_path(ROOT, asset["texture"])))
        for name, sheet in data["event_sheets"].items():
            with self.subTest(sheet=name):
                width, height = sheet["frame_size"]
                self.assertGreater(sheet["frames"], 0)
                self.assertGreater(sheet["frame_ticks"], 0)
                self.assertIs(sheet["loop"], False, "Event-driven sheets must not auto-loop")
                self.assertEqual([width, height * sheet["frames"]], by_name[name]["size"])


if __name__ == "__main__":
    unittest.main()
