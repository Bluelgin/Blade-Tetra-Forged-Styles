#!/usr/bin/env python3
"""Run frozen automated probes AFTER a worker has surrendered its checkout.

Run this only inside a disposable evaluator sandbox. Worker code is untrusted.
No worker may access this script, probe source, evaluator output, or other trials.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET
import zipfile

from experiment import git, read_json
from trial import probe_identity, trial_from

HERE = Path(__file__).resolve().parent
PROBES = {
    "storage-version": ("storage", "ContextStorageProbe", "BladeStackStorageTest"),
    "material-override": ("visual", "ContextMaterialProbe", "MaterialVisualOverrideRegistryTest"),
}


def run(repo, output, name, args):
    # A timeout is missing evidence, not a failed assertion to impute.
    with (output / (name + ".log")).open("wb") as log:
        return subprocess.run(["./gradlew", "--no-daemon", *args], cwd=repo,
                              stdout=log, stderr=subprocess.STDOUT, timeout=1800).returncode


def read_tests(repo, class_name):
    path = repo / "build" / "test-results" / "test" / ("TEST-" + class_name + ".xml")
    if not path.is_file():
        raise ValueError("Missing test XML: " + class_name)
    result = {}
    for case in ET.parse(path).getroot().findall("testcase"):
        name = case.attrib["name"].split("(", 1)[0]
        if name in result or case.find("skipped") is not None:
            raise ValueError("Duplicate or skipped test: " + name)
        result[name] = case.find("failure") is None and case.find("error") is None
    if not result:
        raise ValueError("No test cases: " + class_name)
    return result


def normalized_jar(source, dest):
    # Strip ZIP timestamps, comments, and extra fields. The raw JAR hash is
    # retained privately. Reject source/debug metadata that names an arm.
    with zipfile.ZipFile(source) as original, zipfile.ZipFile(dest, "w") as target:
        for name in sorted(original.namelist()):
            if name.endswith("/"):
                continue
            info = zipfile.ZipInfo(name)
            data = original.read(name)
            if name == "META-INF/MANIFEST.MF":
                lines = data.decode("utf-8").splitlines()
                # Manifest continuations of removed fields must also be removed.
                kept, skip = [], False
                for line in lines:
                    if not line.startswith(" "):
                        skip = bool(re.match(r"(?i)(implementation-timestamp|build-time|build-date|git-.*|build-sha|built-by|created-by):", line))
                    if not skip:
                        kept.append(line)
                data = ("\r\n".join(kept) + "\r\n").encode()
            target.writestr(info, data, compress_type=zipfile.ZIP_DEFLATED)


def candidate_identity(repo, private, trial_id):
    repo, private = Path(repo).resolve(), Path(private).resolve()
    if repo.is_relative_to(private) or private.is_relative_to(repo):
        raise ValueError("Evaluator checkout must be disjoint from private trial files")
    plan = read_json(private / "private-plan.json")
    identity = probe_identity(plan, trial_from(plan, trial_id))
    initial = identity["initial_commit"]
    ancestry = subprocess.run(["git", "-C", str(repo), "merge-base", "--is-ancestor", initial, "HEAD"],
                              capture_output=True, check=False)
    if ancestry.returncode != 0:
        raise ValueError("Evaluator did not start from this trial's frozen commit")
    if git(repo, "rev-parse", initial + "^{tree}").decode().strip() != identity["initial_tree"]:
        raise ValueError("Evaluator baseline tree does not match the private plan")
    return identity


def collect(repo, output, private, trial_id):
    repo, output = Path(repo).resolve(), Path(output).resolve()
    if output.exists() or output.is_relative_to(repo):
        raise ValueError("Evidence directory must be new and outside the evaluation checkout")
    identity = candidate_identity(repo, private, trial_id)
    initial = identity["initial_commit"]
    output.mkdir(parents=True)
    package, probe, regression = PROBES[identity["task"]]
    prefix = "dev.bladetetra." + package + "."
    # Track additions as well as modifications, independent of worker commits.
    subprocess.run(["git", "add", "--all"], cwd=repo, check=True)
    changed = subprocess.check_output(["git", "diff", "--cached", "--name-only", "-z", initial, "--"], cwd=repo)
    paths = [p.decode() for p in changed.split(b"\0") if p]
    if any(not p.startswith(("src/main/java/", "src/test/java/")) or not p.endswith(".java") for p in paths):
        raise ValueError("Unexpected change outside task Java scope")
    diff = subprocess.check_output(["git", "diff", "--cached", "--no-ext-diff", "--no-renames",
                                    "--no-color", initial, "--"], cwd=repo)
    # Index lines carry object identities; the judge receives no Git metadata.
    diff = b"\n".join(line for line in diff.split(b"\n") if not line.startswith(b"index "))
    (output / "candidate.diff").write_bytes(diff)

    # Do not accept reports prepopulated by a worker. Clean before each stage.
    def clean_build():
        build_dir = repo / "build"
        if build_dir.exists():
            shutil.rmtree(build_dir)

    clean_build()
    # Score the original target regression test, not a worker-modified copy.
    target_rel = "src/test/java/dev/bladetetra/" + package + "/" + regression + ".java"
    target = repo / target_rel
    candidate_target = target.read_bytes() if target.exists() else None
    frozen_target = subprocess.check_output(["git", "show", initial + ":" + target_rel], cwd=repo)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(frozen_target)
    try:
        regression_exit = run(repo, output, "regression", ["test", "--tests", prefix + regression])
        regression_results = read_tests(repo, prefix + regression)
        shutil.copyfile(repo / "build/test-results/test" / ("TEST-" + prefix + regression + ".xml"),
                        output / "private-regression.xml")
        regression_ok = regression_exit == 0 and all(regression_results.values())
    finally:
        if candidate_target is None:
            target.unlink()
        else:
            target.write_bytes(candidate_target)
    clean_build()
    build_exit = run(repo, output, "build", ["build", "integrationTestClasses", "verifyProductionJar"])
    jars = [p for p in (repo / "build" / "libs").glob("*.jar")
            if not p.name.endswith(("-sources.jar", "-javadoc.jar"))]
    build_ok = build_exit == 0 and len(jars) == 1
    raw_jar_sha = None
    if build_ok:
        raw_jar_sha = hashlib.sha256(jars[0].read_bytes()).hexdigest()
        normalized_jar(jars[0], output / "artifact.jar")
    clean_build()
    probe_path = repo / "src/test/java/dev/bladetetra" / package / (probe + ".java")
    if probe_path.exists():
        raise ValueError("Worker already has hidden probe")
    probe_path.write_bytes((HERE / "probes" / (probe + ".java")).read_bytes())
    try:
        probe_exit = run(repo, output, "probe", ["test", "--tests", prefix + probe])
        results = read_tests(repo, prefix + probe)
        shutil.copyfile(repo / "build/test-results/test" / ("TEST-" + prefix + probe + ".xml"),
                        output / "private-probe.xml")
        ordered = sorted(results)
        if len(ordered) != 5 or any(not name.startswith(f"p{i}_") for i, name in enumerate(ordered, 1)):
            raise ValueError("Missing or unexpected probe methods")
        if (probe_exit == 0) != all(results.values()):
            raise ValueError("Gradle result disagrees with probe XML")
    finally:
        probe_path.unlink()
    summary = {"identity": identity, "probes": [results[name] for name in ordered], "regression": regression_ok, "build": build_ok,
               "diff_sha256": hashlib.sha256(diff).hexdigest()}
    if build_ok:
        summary["artifact_sha256"] = hashlib.sha256((output / "artifact.jar").read_bytes()).hexdigest()
    else:
        # A measured failed build contributes zero and produces no artifact.
        # A missing/timeout probe is still incomplete, not an imputed zero.
        summary["artifact_sha256"] = None
    (output / "automated.json").write_text(json.dumps(summary, indent=2) + "\n")
    (output / "private-build.json").write_text(json.dumps({"raw_jar_sha256": raw_jar_sha,
        "regression_exit": regression_exit, "build_exit": build_exit, "probe_exit": probe_exit}, indent=2) + "\n")
    return summary


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--private", required=True, type=Path, help="Private experiment controller")
    parser.add_argument("--trial", required=True, help="Randomized trial ID from the private plan")
    args = parser.parse_args()
    print(json.dumps(collect(args.repo, args.output, args.private, args.trial), indent=2))
