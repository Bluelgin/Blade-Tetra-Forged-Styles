"""The clue overview stays public; the details and relic guide do not."""
import json
from pathlib import Path
import unittest

ROOT = (Path(__file__).resolve().parents[2]
        / "src/main/resources/assets/blade_tetra/patchouli_books/blade_guide")


class ManualSpoilerContractTest(unittest.TestCase):
    def entry(self, locale, name):
        return json.loads((ROOT / locale / "entries/souls" / (name + ".json")).read_text(encoding="utf-8"))

    def test_both_locales_use_the_same_clue_page_locks(self):
        for locale in ("en_us", "zh_cn"):
            for clue, detail in (("akatsuki", "akatsuki"), ("kyouka", "manual/kyouka")):
                with self.subTest(locale=locale, clue=clue):
                    text = self.entry(locale, "clue_" + clue)
                    self.assertFalse(text.get("advancement"))
                    named = [p for p in text["pages"] if p.get("anchor") in {"overview", "discovery", "details"}]
                    self.assertEqual(3, len(named))
                    self.assertEqual({
                        "overview": None,
                        "discovery": "blade_tetra:manual/" + clue,
                        "details": "blade_tetra:" + detail,
                    }, {p["anchor"]: p.get("advancement") for p in named})
            self.assertEqual("blade_tetra:manual/guide/akatsuki",
                             self.entry(locale, "soul_akatsuki")["advancement"])


if __name__ == "__main__":
    unittest.main()
