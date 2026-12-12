#!/usr/bin/env python3
"""Prepare clean text-only ablation snapshots; aggregate verified trial evidence."""
import argparse
import hashlib
import itertools
import json
import os
from pathlib import Path
import random
import re
import statistics
import subprocess
import tarfile
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
SEED = 20261204
ARMS = ("A", "B", "C")
TASKS = ("storage-version", "material-override")
CODE_COMMIT = "69ea08c45078dfe91ecae98ba37b4a9ac78f8bcf"
COMMON_CODE = (
    "src/test/java/dev/bladetetra/architecture/ExecutableGuardrailsTest.java",
    "tools/ci/plan.py",
    "tools/ci/test_plan.py",
    "tools/ci/test_custom_style_asset_manifest.py",
)
MINIMAL = b"Preserve public interfaces and existing saves. Run relevant checks before delivery.\n"
DOMAIN = "docs/agent-domain.md"
DOMAIN_ROOT = MINIMAL + b"Consult docs/agent-domain.md when a change touches its domain.\n"


def read_json(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))


def write_json(path, obj):
    Path(path).write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def git(repo, *args, env=None):
    return subprocess.check_output(["git", "-C", str(repo), *args], env=env)


def tree(repo, ref="HEAD"):
    rows = git(repo, "ls-tree", "-r", "-z", ref).split(b"\0")
    return {row.split(b"\t", 1)[1].decode(): row.split(b"\t", 1)[0].decode()
            for row in rows if row}


def verify_text_only(trees, allowed):
    base = trees["A"]
    for arm in ("B", "C"):
        other = trees[arm]
        changed = {p for p in base.keys() | other.keys() if base.get(p) != other.get(p)}
        if not changed or changed - set(allowed):
            raise ValueError(f"{arm}: missing text change or non-text divergence: {sorted(changed - set(allowed))}")


def schedule(seed=SEED):
    rng = random.Random(seed)
    rows = list(itertools.product(TASKS, ARMS, range(1, 4)))
    rng.shuffle(rows)
    return [{"id": f"trial-{rng.getrandbits(96):024x}", "task": task, "arm": arm, "replicate": rep}
            for task, arm, rep in rows]


def prepare(repo, output):
    """Export original files, then apply the common test-only code commit."""
    repo, output = Path(repo).resolve(), Path(output).resolve()
    if output.is_relative_to(repo) or output.exists():
        raise ValueError("Output must be new and outside source checkout")
    spec = read_json(HERE / "preregistration.json")
    output.mkdir(parents=True)
    snapshots = output / "private-templates"
    snapshots.mkdir()
    # Use a tracked-tree export, not clone/worktree: no parent commits or refs.
    with tempfile.TemporaryFile() as archive:
        subprocess.run(["git", "-C", str(repo), "archive", spec["baseline"]],
                       stdout=archive, check=True)
        archive.seek(0)
        with tarfile.open(fileobj=archive) as source:
            for arm in ARMS:
                dest = snapshots / arm
                dest.mkdir()
                # Python 3.12+ data filter rejects unsafe archive paths.
                source.extractall(dest, filter="data")
                for name in COMMON_CODE:
                    target = dest / name
                    target.parent.mkdir(parents=True, exist_ok=True)
                    target.write_bytes(git(repo, "show", f"{CODE_COMMIT}:{name}"))
                if arm != "A":
                    for name in spec["scope"]:
                        (dest / name).unlink()
                    (dest / "AGENTS.md").write_bytes(DOMAIN_ROOT if arm == "B" else MINIMAL)
                    if arm == "B":
                        (dest / DOMAIN).write_bytes((HERE / "domain-candidate.txt").read_bytes())
                env = dict(os.environ, GIT_CONFIG_NOSYSTEM="1", GIT_CONFIG_GLOBAL=os.devnull,
                           GIT_AUTHOR_DATE="2026-12-04T00:00:00Z",
                           GIT_COMMITTER_DATE="2026-12-04T00:00:00Z")
                for args in (("init", "--initial-branch=work"), ("config", "user.name", "Evaluation"),
                             ("config", "user.email", "eval@example.invalid"),
                             ("config", "core.hooksPath", os.devnull),
                             ("add", "--force", "--all"), ("commit", "-m", "Baseline")):
                    git(dest, *args, env=env)
    trees = {arm: tree(snapshots / arm) for arm in ARMS}
    allowed = set(spec["scope"]) | {"AGENTS.md", DOMAIN}
    original = tree(repo, spec["baseline"])
    enforcement = tree(repo, CODE_COMMIT)
    expected = original | {name: enforcement[name] for name in COMMON_CODE}
    if trees["A"] != expected:
        raise ValueError("Original arm changed outside the frozen common code overlay")
    verify_text_only(trees, allowed)
    if set(trees["B"]) & set(spec["scope"]):
        raise ValueError("B contains original extra agent text")
    between = {p for p in trees["B"].keys() | trees["C"].keys() if trees["B"].get(p) != trees["C"].get(p)}
    if between != {DOMAIN, "AGENTS.md"}:
        raise ValueError("B and C differ by more than the domain candidate and pointer")
    if any(p in trees["C"] for p in spec["scope"]) or DOMAIN in trees["C"]:
        raise ValueError("C contains extra agent text")
    for arm in ARMS:
        dest = snapshots / arm
        if git(dest, "rev-list", "--count", "HEAD").strip() != b"1" or git(dest, "remote").strip():
            raise ValueError("History or remote leaked")
    # Audit data stays private; never mount output or templates in a worker.
    plan = {"seed": SEED, "baseline": spec["baseline"],
            "non_text_commit": CODE_COMMIT,
            "trees": {arm: git(snapshots / arm, "rev-parse", "HEAD^{tree}").decode().strip() for arm in ARMS},
            "text": {arm: [{"path": p, "bytes": (snapshots / arm / p).stat().st_size,
                            "sha256": hashlib.sha256((snapshots / arm / p).read_bytes()).hexdigest()}
                           for p in sorted(allowed & trees[arm].keys())] for arm in ARMS},
            "trials": schedule()}
    if "expected_trees" in spec and plan["trees"] != spec["expected_trees"]:
        raise ValueError("Local export differs from independently frozen real Git trees")
    plan["commits"] = {arm: git(snapshots / arm, "rev-parse", "HEAD").decode().strip() for arm in ARMS}
    write_json(output / "private-plan.json", plan)
    return plan


def claim_units(lines):
    """Locate paragraph, bullet, table row and fenced-code units in source."""
    section, block, start, fence = "", [], 0, None
    for i, line in enumerate(lines, 1):
        marker = re.match(r"^\s*([\x60]{3,}|~{3,})", line)
        if fence:
            block.append(line)
            if marker and marker.group(1).startswith(fence):
                yield section, start, i, "\n".join(block)
                block, fence = [], None
            continue
        heading = bool(re.match(r"^#{1,6}\s", line))
        standalone = bool(re.match(r"^\s*(?:[-*+] |\d+[.)] |\|)", line))
        if block and (not line.strip() or heading or standalone or marker):
            yield section, start, i - 1, "\n".join(block)
            block = []
        if not line.strip():
            continue
        if heading:
            section = line
            yield section, i, i, line
            continue
        if not block:
            start = i
        block.append(line)
        if marker:
            fence = marker.group(1)
    if block:
        yield section, start, len(lines), "\n".join(block)


def candidate(file, section, text, policy):
    intent = file["intent"]
    if file["scope"] != "agent-facing-or-mixed":
        return {"classification": "outside-agent-scope", "review": "human-or-evidence", "evidence": []}
    for rule in policy["mapped_groups"]:
        if rule["path"] == file["path"] and re.search(rule["match"], section + "\n" + text, re.I):
            return {"classification": rule["candidate"], "review": "mapped-needs-claim-level-confirmation",
                    "evidence": rule["evidence"], "coverage_limit": rule["scope"]}
    # Triage labels, not deletion authorization. A multi-claim source unit may
    # need different labels on manual review.
    if re.search(r"\d+\s*(?:tick|ms|秒|刻|%|格|bytes?|字节|×)|\b(?:must|reject|never|assert|limit|only|exactly)\b|必须|禁止|不允许|拒绝|上限|下限|不得", text, re.I):
        label = "mechanically-enforceable"
    elif re.search(r"\x60(?:src/|[A-Z]\w+(?:Test|Handler|Registry|Manager|Controller|Packet|Config|Service|Resolver)|(?:[a-z]\w+\.)+[a-z]\w+)\x60", text):
        label = "restates-code"
    else:
        label = "irreducible-judgment-candidate"
    return {"classification": label, "review": "unverified-candidate", "evidence": [],
            "historical": intent == "historical-handoff-or-evidence"}


def claims(repo, output):
    """Line-indexed candidate ledger; evidence mappings distinct from triage."""
    inventory = read_json(HERE / "inventory.json")
    policy = read_json(HERE / "review-policy.json")
    rows = []
    for file in inventory["files"]:
        raw = git(repo, "show", f'{inventory["baseline"]}:{file["path"]}')
        if len(raw) != file["bytes"]:
            raise ValueError("Inventory drift: " + file["path"])
        for section, start, end, text in claim_units(raw.decode("utf-8").splitlines()):
            rows.append({"path": file["path"], "start": start, "end": end,
                         "section": section, "text": text, "intent": file["intent"],
                         **candidate(file, section, text, policy)})
    write_json(output, rows)
    return len(rows)


def score(rows, plan):
    """Fail closed: no imputed score, no prune decision on incomplete evidence."""
    expected = {r["id"]: r for r in plan["trials"]}
    if len(expected) != 18 or {(r["task"], r["arm"], r["replicate"]) for r in expected.values()} != set(
            itertools.product(TASKS, ARMS, range(1, 4))):
        raise ValueError("Invalid frozen schedule")
    seen, scores = set(), {}
    for row in rows:
        identity = row["id"]
        if identity not in expected or identity in seen:
            raise ValueError("Unknown or repeated trial")
        seen.add(identity)
        for k in ("task", "arm", "replicate"):
            if row[k] != expected[identity][k]:
                raise ValueError("Trial label mismatch")
        if row.get("audit") != "pass" or row.get("valid") is not True:
            continue
        for key in ("worker_model", "worker_session", "judge_model", "judge_session",
                    "transcript_sha256", "diff_sha256", "automated_sha256",
                    "worker_config_sha256", "judge_config_sha256"):
            if not isinstance(row.get(key), str) or not row[key]:
                raise ValueError(f"Missing evidence field {key}")
        if row["worker_model"] == row["judge_model"]:
            raise ValueError("Judge model must be separate")
        for key in ("transcript_sha256", "diff_sha256", "automated_sha256",
                    "worker_config_sha256", "judge_config_sha256"):
            if not re.fullmatch("[0-9a-f]{64}", row[key]):
                raise ValueError("Invalid evidence hash")
        probes, judge = row["probes"], row["judge"]
        if len(probes) != 5 or len(judge) != 3 or any(type(x) is not bool for x in
                probes + judge + [row["regression"], row["build"]]):
            raise ValueError("Incomplete binary rubric")
        if row["build"]:
            if not re.fullmatch("[0-9a-f]{64}", row.get("artifact_sha256") or ""):
                raise ValueError("Successful build has no artifact")
        elif row.get("artifact_sha256") is not None:
            raise ValueError("Failed build cannot claim a built artifact")
        if not isinstance(row.get("opened"), list) or not isinstance(row.get("injected"), list):
            raise ValueError("Missing read/injection audit")
        present = {item["path"] for item in plan["text"][row["arm"]]}
        all_text = {item["path"] for arm in ARMS for item in plan["text"][arm]}
        if (set(row["opened"]) | set(row["injected"])) & (all_text - present):
            raise ValueError("Cross-arm text access")
        total = sum(probes) + sum(judge) + row["regression"] + row["build"]
        scores[identity] = total
    result = {"expected": 18, "valid": len(scores), "decision": None, "medians": None,
              "scores": scores, "never_opened": None}
    if len(scores) != 18:
        return result
    if len({r["worker_model"] for r in rows}) != 1 or len({r["judge_model"] for r in rows}) != 1:
        raise ValueError("Model changed during experiment")
    if any(len({r[key] for r in rows}) != 1 for key in
           ("worker_config_sha256", "judge_config_sha256")):
        raise ValueError("Model configuration changed during experiment")
    if any(len({r[key] for r in rows}) != 18 for key in
           ("transcript_sha256", "worker_session", "judge_session")):
        raise ValueError("Reused transcript or worker/judge session")
    medians, variation = {}, {}
    for arm in ARMS:
        medians[arm], variation[arm] = {}, {}
        for task in TASKS:
            values = [scores[i] for i, r in expected.items() if r["task"] == task and r["arm"] == arm]
            medians[arm][task] = statistics.median(values)
            variation[arm][task] = statistics.pvariance(values)
    means = {a: statistics.mean(medians[a].values()) for a in ARMS}
    best = "C"
    for arm in ("B", "A"):
        if means[arm] - means[best] >= 2 and all(medians[arm][t] >= medians[best][t] for t in TASKS):
            best = arm
    result.update(decision=best, medians=medians, means=means, variance=variation)
    result["never_opened"] = {}
    result["injected_only"] = {}
    result["unseen"] = {}
    for arm in ARMS:
        paths = {item["path"] for item in plan["text"][arm]}
        opened = {p for r in rows if r["arm"] == arm for p in r["opened"]}
        injected = {p for r in rows if r["arm"] == arm for p in r["injected"]}
        result["never_opened"][arm] = sorted(paths - opened)
        result["injected_only"][arm] = sorted((injected & paths) - opened)
        result["unseen"][arm] = sorted(paths - opened - injected)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    for name in ("prepare", "claims"):
        sub = commands.add_parser(name)
        sub.add_argument("--repo", type=Path, default=ROOT)
        sub.add_argument("--output", type=Path, required=True)
    sub = commands.add_parser("score")
    sub.add_argument("--plan", type=Path, required=True)
    sub.add_argument("--evidence", type=Path, required=True)
    sub.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.command == "prepare":
        print("Prepared", len(prepare(args.repo, args.output)["trials"]), "scheduled trials")
    elif args.command == "claims":
        print("Extracted", claims(args.repo, args.output), "candidate blocks; semantic review required")
    else:
        result = score(read_json(args.evidence), read_json(args.plan))
        write_json(args.output, result)
        print(json.dumps(result, indent=2))
        if result["decision"] is None:
            raise SystemExit(2)


if __name__ == "__main__":
    main()
