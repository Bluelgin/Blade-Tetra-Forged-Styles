import importlib.util
from pathlib import Path
import json
import subprocess
import tempfile
import unittest
from unittest.mock import patch

PATH = Path(__file__).resolve().parents[1] / "context-audit" / "experiment.py"
SPEC = importlib.util.spec_from_file_location("context_experiment", PATH)
experiment = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(experiment)


class ContextExperimentTest(unittest.TestCase):
    def plan(self):
        return {"trials": experiment.schedule(),
                "text": {a: [{"path": "domain.md"}] for a in experiment.ARMS}}

    def rows(self, plan, points):
        rows = []
        for i, trial in enumerate(plan["trials"]):
            total = points[trial["arm"]]
            bits = [j < total for j in range(10)]
            rows.append(dict(trial, audit="pass", valid=True, worker_model="worker",
                             judge_model="judge", worker_session=f"w{i}", judge_session=f"j{i}",
                             transcript_sha256=f"{i:064x}",
                             diff_sha256="a"*64, automated_sha256="c"*64,
                             worker_config_sha256="d"*64, judge_config_sha256="e"*64,
                             artifact_sha256="b"*64 if bits[6] else None, probes=bits[:5],
                             regression=bits[5], build=bits[6], judge=bits[7:],
                             opened=[], injected=["domain.md"]))
        return rows

    def test_prepare_actual_single_commit_repositories(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            repo, settings, output = root / "source", root / "settings", root / "output"
            repo.mkdir()
            settings.mkdir()
            def git(*args):
                return subprocess.check_output(["git", "-C", str(repo), *args]).decode().strip()
            git("init", "--initial-branch=main")
            git("config", "user.name", "test")
            git("config", "user.email", "test@example.invalid")
            (repo / "docs").mkdir()
            (repo / "docs/spec.md").write_text("original text")
            (repo / "code.java").write_text("original code")
            (repo / "binary.dat").write_bytes(b"\x00\xff")
            git("add", ".")
            git("commit", "-m", "baseline")
            baseline = git("rev-parse", "HEAD")
            (repo / "code.java").write_text("common enforced code")
            git("add", ".")
            git("commit", "-m", "enforce")
            code_commit = git("rev-parse", "HEAD")
            (settings / "preregistration.json").write_text(json.dumps(
                {"baseline": baseline, "scope": ["docs/spec.md"]}))
            (settings / "domain-candidate.txt").write_text("domain text")
            with patch.object(experiment, "HERE", settings), patch.object(experiment, "CODE_COMMIT", code_commit), patch.object(experiment, "COMMON_CODE", ("code.java",)):
                result = experiment.prepare(repo, output)
            self.assertEqual(18, len(result["trials"]))
            for arm in experiment.ARMS:
                checkout = output / "private-templates" / arm
                self.assertEqual(b"\x00\xff", (checkout / "binary.dat").read_bytes())
                self.assertEqual("common enforced code", (checkout / "code.java").read_text())
                self.assertEqual(b"1", experiment.git(checkout, "rev-list", "--count", "HEAD").strip())
                self.assertEqual(b"", experiment.git(checkout, "remote").strip())
                self.assertEqual(arm == "A", (checkout / "docs/spec.md").exists())
                self.assertEqual(arm == "B", (checkout / experiment.DOMAIN).exists())
                self.assertEqual(arm != "A", (checkout / "AGENTS.md").exists())

    def test_claim_units_preserve_source_lines(self):
        lines = ["# Scope", "", "- first", "  continuation", "- second", "", "| a | b |", "| c | d |",
                 "", "```java", "if (x) {", "}", "```"]
        units = list(experiment.claim_units(lines))
        self.assertEqual([1, 3, 5, 7, 8, 10], [u[1] for u in units])
        for _, start, end, content in units:
            self.assertEqual("\n".join(lines[start-1:end]), content)

    def test_schedule_reproducible_and_complete(self):
        self.assertEqual(experiment.schedule(), experiment.schedule())
        self.assertEqual(18, len({r["id"] for r in experiment.schedule()}))

    def test_only_text_can_differ(self):
        trees = {"A": {"a.java": "x", "doc.md": "y"},
                 "B": {"a.java": "x", "doc.md": "z"}, "C": {"a.java": "x"}}
        experiment.verify_text_only(trees, {"doc.md"})
        trees["C"]["a.java"] = "changed"
        with self.assertRaises(ValueError):
            experiment.verify_text_only(trees, {"doc.md"})

    def test_no_decision_on_missing_or_invalid_trial(self):
        plan = self.plan()
        rows = self.rows(plan, {"A": 10, "B": 8, "C": 6})
        self.assertIsNone(experiment.score(rows[:-1], plan)["decision"])
        rows[0]["audit"] = "fail"
        self.assertIsNone(experiment.score(rows, plan)["decision"])

    def test_preregistered_threshold_and_tie(self):
        plan = self.plan()
        for points, winner in [({"A": 8, "B": 7, "C": 7}, "C"),
                               ({"A": 9, "B": 8, "C": 6}, "B"),
                               ({"A": 10, "B": 8, "C": 6}, "A")]:
            result = experiment.score(self.rows(plan, points), plan)
            self.assertEqual(winner, result["decision"])
            self.assertEqual(["domain.md"], result["injected_only"]["A"])

    def test_no_imputation_for_failed_build_and_cross_arm_leaks(self):
        plan = self.plan()
        plan["text"]["A"].append({"path": "full-only.md"})
        rows = self.rows(plan, {"A": 8, "B": 5, "C": 5})
        self.assertEqual("A", experiment.score(rows, plan)["decision"])
        row = next(r for r in rows if r["arm"] == "C")
        row["opened"] = ["full-only.md"]
        with self.assertRaises(ValueError):
            experiment.score(rows, plan)

    def test_per_task_regression_cannot_be_hidden_by_average(self):
        plan = self.plan()
        rows = self.rows(plan, {"A": 10, "B": 8, "C": 6})
        for row in rows:
            if row["arm"] == "B" and row["task"] == experiment.TASKS[0]:
                row["probes"] = [False] * 5
        # A is much better overall; B cannot win with a task regression.
        self.assertEqual("A", experiment.score(rows, plan)["decision"])

    def test_reject_configuration_drift(self):
        plan = self.plan()
        rows = self.rows(plan, {"A": 8, "B": 8, "C": 8})
        rows[0]["worker_config_sha256"] = "f"*64
        with self.assertRaises(ValueError):
            experiment.score(rows, plan)

    def test_reject_duplicate_or_nonblind_identity(self):
        plan = self.plan()
        rows = self.rows(plan, {"A": 8, "B": 8, "C": 8})
        with self.assertRaises(ValueError):
            experiment.score(rows + rows[:1], plan)
        rows[0]["judge_model"] = "worker"
        with self.assertRaises(ValueError):
            experiment.score(rows, plan)


if __name__ == "__main__":
    unittest.main()
