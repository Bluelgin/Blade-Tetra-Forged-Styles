"""Regression checks for cross-trial reuse of evaluator artifacts."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "context-audit"))
from probe import candidate_identity
from trial import judge_packet, probe_identity, verify_probe_identity


class ContextProvenanceTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.private = self.root / "private"
        self.private.mkdir()
        self.repo = self.root / "evaluator"
        self.repo.mkdir()
        self.git("init", "-q")
        self.git("-c", "user.name=Probe", "-c", "user.email=probe@example.invalid",
                 "commit", "-q", "--allow-empty", "-m", "baseline")
        initial, tree = self.git("rev-parse", "HEAD"), self.git("rev-parse", "HEAD^{tree}")
        self.trial = {"id": "trial-1", "task": "storage-version", "arm": "C"}
        self.other = {"id": "trial-2", "task": "storage-version", "arm": "C"}
        self.plan = {"baseline": "synthetic-baseline", "non_text_commit": "synthetic-common",
                     "commits": {"C": initial}, "trees": {"C": tree},
                     "trials": [self.trial, self.other]}
        self.write_plan()

    def git(self, *args):
        return subprocess.check_output(["git", "-C", str(self.repo), *args], text=True).strip()

    def write_plan(self):
        (self.private / "private-plan.json").write_text(json.dumps(self.plan))

    def test_real_baseline_resolves_and_wrong_initial_tree_fails(self):
        actual = candidate_identity(self.repo, self.private, self.trial["id"])
        self.assertEqual(probe_identity(self.plan, self.trial), actual)
        self.plan["trees"]["C"] = "0" * 40
        self.write_plan()
        with self.assertRaisesRegex(ValueError, "baseline tree"):
            candidate_identity(self.repo, self.private, self.trial["id"])

    def test_same_task_and_arm_do_not_permit_artifact_reuse(self):
        data = {"identity": probe_identity(self.plan, self.trial)}
        verify_probe_identity(self.plan, self.trial, data)
        with self.assertRaisesRegex(ValueError, "another trial"):
            verify_probe_identity(self.plan, self.other, data)

    def test_verified_identity_never_leaves_private_evidence(self):
        folder = self.root / "automated"
        folder.mkdir()
        diff = b""
        (folder / "candidate.diff").write_bytes(diff)
        data = {"identity": probe_identity(self.plan, self.trial), "probes": [True] * 5,
                "regression": True, "build": False, "diff_sha256": hashlib.sha256(diff).hexdigest(),
                "artifact_sha256": None}
        (folder / "automated.json").write_text(json.dumps(data))
        with self.assertRaisesRegex(ValueError, "another trial"):
            judge_packet(self.private, self.other["id"], folder, self.root / "wrong-judge")
        target = self.root / "judge"
        judge_packet(self.private, self.trial["id"], folder, target)
        checks = json.loads((target / "checks.json").read_text())
        self.assertEqual({"probes", "regression", "build"}, set(checks))
        for file in target.iterdir():
            self.assertNotIn(self.trial["id"].encode(), file.read_bytes())
            self.assertNotIn(self.plan["commits"]["C"].encode(), file.read_bytes())


if __name__ == "__main__":
    unittest.main()
