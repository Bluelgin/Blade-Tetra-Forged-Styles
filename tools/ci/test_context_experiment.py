import importlib.util
from pathlib import Path
import unittest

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
                             judge_model="judge", transcript_sha256=f"{i:064x}",
                             diff_sha256="a"*64, automated_sha256="c"*64,
                             artifact_sha256="b"*64 if bits[6] else None, probes=bits[:5],
                             regression=bits[5], build=bits[6], judge=bits[7:],
                             opened=[], injected=["domain.md"]))
        return rows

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
