#!/usr/bin/env python3
"""Trusted controller for external, isolated model workers and blinded judges.

This does not launch a model. The caller supplies a fresh sandbox/worker adapter
and an independent judge. Never mount the private controller data into either.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import secrets
import shutil
import subprocess
import zipfile

from experiment import ARMS, HERE, git, read_json, write_json, score
from open_trace import capture


def sha(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def config_hash(config):
    required = ("model_version", "reasoning", "token_budget", "tool_budget",
                "timeout_seconds", "tools", "environment")
    if not isinstance(config, dict) or any(k not in config or config[k] is None for k in required):
        raise ValueError("Missing pinned model configuration")
    return hashlib.sha256(json.dumps(config, sort_keys=True, separators=(",", ":"),
                                     allow_nan=False).encode()).hexdigest()


def trial_from(plan, trial_id):
    matches = [t for t in plan["trials"] if t["id"] == trial_id]
    if len(matches) != 1:
        raise ValueError("Unknown or ambiguous trial")
    return matches[0]


def probe_identity(plan, trial):
    """Private provenance, never included in the blind judge packet."""
    arm = trial["arm"]
    return {"trial_id": trial["id"], "task": trial["task"],
            "initial_commit": plan["commits"][arm], "initial_tree": plan["trees"][arm]}


def verify_probe_identity(plan, trial, data):
    if data.get("identity") != probe_identity(plan, trial):
        raise ValueError("Automated evidence belongs to another trial or frozen checkout")


def external_dir(path, private):
    path, private = Path(path).resolve(), Path(private).resolve()
    if path.exists() or path.is_relative_to(private) or private.is_relative_to(path):
        raise ValueError("Destination must be new and disjoint from the private controller")
    return path


def export_trial(private, trial_id, destination):
    private = Path(private).resolve()
    plan = read_json(private / "private-plan.json")
    trial = trial_from(plan, trial_id)
    dest = external_dir(destination, private)
    template = private / "private-templates" / trial["arm"]
    dest.mkdir(parents=True)
    shutil.copytree(template, dest / "repo")
    copied = dest / "repo"
    if git(copied, "remote").strip() or git(copied, "rev-list", "--count", "HEAD").strip() != b"1":
        raise ValueError("Unexpected worker history/remote")
    if git(copied, "rev-parse", "HEAD^{tree}").decode().strip() != plan["trees"][trial["arm"]]:
        raise ValueError("Worker tree mismatch")
    task = next(t for t in read_json(HERE / "preregistration.json")["tasks"] if t["id"] == trial["task"])
    # Neither arm, internal task key, hidden probe descriptions, nor scoring
    # data goes into the prompt.
    (dest / "task.txt").write_text(task["prompt"] + "\n", encoding="utf-8")
    return {"initial": git(copied, "rev-parse", "HEAD").decode().strip()}


def audit_observer(plan, trial, observer, transcript):
    """Validate the trusted external observer's evidence, not model self-report."""
    if observer.get("version") != 1 or observer.get("trial_id") != trial["id"]:
        raise ValueError("Observer identity/version mismatch")
    if observer.get("tree") != plan["trees"][trial["arm"]]:
        raise ValueError("Observer tree mismatch")
    if observer.get("transcript_sha256") != sha(transcript):
        raise ValueError("Transcript changed after observation")
    if Path(transcript).stat().st_size == 0:
        raise ValueError("Empty transcript")
    required = ("fresh_session", "fresh_agent_home", "no_shared_memory",
                "private_controller_unmounted", "other_trials_unmounted",
                "no_repo_network_or_remote", "probe_source_unavailable",
                "complete_read_trace", "complete_injection_trace")
    if any(observer.get("isolation", {}).get(key) is not True for key in required):
        raise ValueError("Missing isolation/trace assurance")
    if not observer.get("observer") or not observer.get("worker_model") or not observer.get("worker_session"):
        raise ValueError("Missing observer/model/session identity")
    allowed = {item["path"]: item["sha256"] for item in plan["text"][trial["arm"]]}
    universe = {item["path"] for a in ARMS for item in plan["text"][a]}
    opened, injected = set(), set()
    for event in observer.get("events", []):
        path = event["path"]
        if not isinstance(path, str) or path.startswith("/") or ".." in Path(path).parts or "\\" in path:
            raise ValueError("Read paths must be normalized repository-relative paths")
        if path.startswith("tools/context-audit/") or path in universe - allowed.keys():
            raise ValueError("Leak: " + path)
        kind = event["kind"]
        if kind == "open":
            # A trusted observer should emit successful opens, not just commands
            # that mention a pathname.
            opened.add(path)
        elif kind == "inject":
            if path not in allowed or event.get("sha256") != allowed[path]:
                raise ValueError("Unapproved or modified prompt injection")
            injected.add(path)
        else:
            raise ValueError("Unknown trace event")
    if "events" not in observer or not isinstance(observer["events"], list):
        raise ValueError("No access event log")
    return {"opened": sorted(opened), "injected": sorted(injected)}


def forbid_metadata(path, tokens):
    path = Path(path)
    patterns = [t.encode() for t in tokens if t]
    if path.suffix == ".jar":
        with zipfile.ZipFile(path) as archive:
            for name in archive.namelist():
                payload = archive.read(name)
                if any(t in name.encode() or t in payload for t in patterns):
                    raise ValueError("Condition metadata in build artifact")
    elif any(t in path.read_bytes() for t in patterns):
        raise ValueError("Condition metadata in judge input")


def judge_packet(private, trial_id, automated, destination):
    private, automated = Path(private).resolve(), Path(automated).resolve()
    plan = read_json(private / "private-plan.json")
    trial = trial_from(plan, trial_id)
    dest = external_dir(destination, private)
    data = read_json(automated / "automated.json")
    verify_probe_identity(plan, trial, data)
    diff = automated / "candidate.diff"
    if sha(diff) != data["diff_sha256"]:
        raise ValueError("Candidate diff hash mismatch")
    tokens = [trial_id, "audit/agent-context-ablation", "private-templates",
              "domain-candidate", "tools/context-audit", plan["baseline"],
              plan["non_text_commit"], *plan["trees"].values(), *plan.get("commits", {}).values()]
    forbid_metadata(diff, tokens)
    artifact = automated / "artifact.jar"
    if data["build"]:
        if sha(artifact) != data["artifact_sha256"]:
            raise ValueError("Artifact hash mismatch")
        forbid_metadata(artifact, tokens)
    elif artifact.exists() or data.get("artifact_sha256") is not None:
        raise ValueError("Failed build claimed artifact")
    dest.mkdir(parents=True)
    shutil.copyfile(diff, dest / "candidate.diff")
    if data["build"]:
        shutil.copyfile(artifact, dest / "artifact.jar")
    # Only normalized probe outcomes, not logs, notes, hashes or environment.
    write_json(dest / "checks.json", {k: data[k] for k in ("probes", "regression", "build")})
    judge_id = "blind-" + secrets.token_hex(16)
    task = next(t for t in read_json(HERE / "preregistration.json")["tasks"] if t["id"] == trial["task"])
    (dest / "judge-id.txt").write_text(judge_id + "\n")
    (dest / "rubric.txt").write_text(
        task["prompt"] + "\n\n"
        "Evaluate the anonymized Java diff and normalized built/probe artifacts only.\n"
        "Return three booleans: maintainability, scope_and_compatibility, regression_test_quality.\n"
        "Maintainability: localized, idiomatic code without gratuitous duplication or fragile workaround.\n"
        "Scope and compatibility: addresses the requested behavior without unrelated or incompatible changes.\n"
        "Regression-test quality: new tests target the defect and protect a meaningful boundary.\n"
        "Do not guess or investigate the condition, author, branch, commit, transcript or other runs.\n"
        "For each category award one point only if the visible evidence meets it. No partial points.\n",
        encoding="utf-8")
    return {"judge_id": judge_id, "trial_id": trial_id,
            "diff_sha256": sha(dest / "candidate.diff"),
            "automated_sha256": sha(automated / "automated.json"),
            "artifact_sha256": data["artifact_sha256"]}


def assemble(private, trial_id, observer_path, transcript, automated, receipt_path, judge_path):
    private, automated = Path(private).resolve(), Path(automated).resolve()
    plan = read_json(private / "private-plan.json")
    trial = trial_from(plan, trial_id)
    observer = read_json(observer_path)
    folder = Path(observer_path).parent
    rebuilt = capture(plan, trial, folder / "opens.strace", folder / "injected.json",
                      transcript, folder / "attestation.json")
    if rebuilt != observer:
        raise ValueError("Observer does not match original trace and injection evidence")
    access = audit_observer(plan, trial, observer, transcript)
    receipt, judge = read_json(receipt_path), read_json(judge_path)
    data = read_json(automated / "automated.json")
    verify_probe_identity(plan, trial, data)
    if receipt["trial_id"] != trial_id or receipt["judge_id"] != judge["judge_id"]:
        raise ValueError("Blind receipt mismatch")
    if judge.get("model") == observer["worker_model"] or not judge.get("model"):
        raise ValueError("Judge must use a separate pinned model")
    if not judge.get("session") or judge["session"] == observer["worker_session"]:
        raise ValueError("Judge session is not independent")
    if not judge.get("blind_inputs_only") is True:
        raise ValueError("Judge isolation not attested")
    if receipt["automated_sha256"] != sha(automated / "automated.json"):
        raise ValueError("Automated evidence changed after packaging")
    if receipt["diff_sha256"] != sha(automated / "candidate.diff"):
        raise ValueError("Candidate changed after packaging")
    if receipt["artifact_sha256"] != data["artifact_sha256"]:
        raise ValueError("Artifact identity changed")
    if data["build"] and sha(automated / "artifact.jar") != data["artifact_sha256"]:
        raise ValueError("Artifact changed after packaging")
    return dict(trial, valid=True, audit="pass", worker_model=observer["worker_model"],
                worker_session=observer["worker_session"], judge_model=judge["model"], judge_session=judge["session"],
                worker_config_sha256=config_hash(observer["worker_config"]),
                judge_config_sha256=config_hash(judge["config"]),
                transcript_sha256=sha(transcript), diff_sha256=receipt["diff_sha256"],
                automated_sha256=receipt["automated_sha256"], artifact_sha256=receipt["artifact_sha256"],
                probes=data["probes"], regression=data["regression"], build=data["build"],
                judge=[judge[k] for k in ("maintainability", "scope_and_compatibility", "regression_test_quality")],
                **access)


def aggregate(private, evidence_root):
    """Reassemble all scored rows from original evidence, not an editable score sheet."""
    private, evidence_root = Path(private).resolve(), Path(evidence_root).resolve()
    plan = read_json(private / "private-plan.json")
    rows, invalid = [], []
    for t in plan["trials"]:
        folder = evidence_root / t["id"]
        try:
            rows.append(assemble(private, t["id"], folder / "observer.json",
                folder / "transcript.jsonl", folder / "automated",
                folder / "receipt.json", folder / "judge.json"))
        except (OSError, ValueError, KeyError, TypeError) as exc:
            invalid.append({"id": t["id"], "reason": str(exc)})
    result = score(rows, plan)
    result["invalid_or_missing"] = invalid
    return {"rows": rows, "scorecard": result}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    subs = parser.add_subparsers(dest="action", required=True)
    for action in ("export", "judge-packet", "assemble"):
        sub = subs.add_parser(action)
        sub.add_argument("--private", required=True, type=Path)
        sub.add_argument("--trial", required=True)
        if action != "assemble":
            sub.add_argument("--destination", required=True, type=Path)
        if action != "export":
            sub.add_argument("--automated", required=True, type=Path)
        if action == "judge-packet":
            sub.add_argument("--receipt", required=True, type=Path)
        if action == "assemble":
            for name in ("observer", "transcript", "receipt", "judge", "output"):
                sub.add_argument("--" + name, required=True, type=Path)
    sub = subs.add_parser("aggregate")
    sub.add_argument("--private", required=True, type=Path)
    sub.add_argument("--evidence-root", required=True, type=Path)
    sub.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    if args.action == "aggregate":
        result = aggregate(args.private, args.evidence_root)
        write_json(args.output, result)
        print(json.dumps(result["scorecard"], indent=2))
        if result["scorecard"]["decision"] is None:
            raise SystemExit(2)
    elif args.action == "export":
        print(json.dumps(export_trial(args.private, args.trial, args.destination)))
    elif args.action == "judge-packet":
        write_json(args.receipt, judge_packet(args.private, args.trial, args.automated, args.destination))
    else:
        write_json(args.output, assemble(args.private, args.trial, args.observer, args.transcript,
                                         args.automated, args.receipt, args.judge))


if __name__ == "__main__":
    main()
