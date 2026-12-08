#!/usr/bin/env python3
"""Conservative, explainable native-test selection. No third-party dependencies."""
import argparse
import fnmatch
import json
from pathlib import Path, PurePosixPath
import subprocess

ROOT = Path(__file__).resolve().parents[2]
PROBE_ROOT = "src/integrationTest/java/dev/bladetetra/"


def expand(config, names):
    result = set()
    for name in names:
        if name.startswith("@") and name[1:] in config["groups"]:
            result.update(config["groups"][name[1:]])
        elif name in config["suites"]:
            result.add(name)
        else:
            raise ValueError(f"Unknown suite or group: {name}")
    return result


def validate_config(data):
    if data["version"] != 1:
        raise ValueError("Unsupported suite manifest version")
    for group in data["groups"].values():
        if not group or not set(group) <= data["suites"].keys():
            raise ValueError("Empty group or unknown suite in group")
    for name, suite in data["suites"].items():
        if suite["kind"] not in {"client", "server"} or not suite["markers"]:
            raise ValueError(f"Invalid runner/proof markers: {name}")
    if set(data["groups"]["full"]) | set(data["groups"]["compat"]) != set(data["suites"]):
        raise ValueError("Every suite must belong to full or compat validation")

    # Validate even rules that this particular diff will never visit.
    for rule in [*data["rules"], *data["impacts"]]:
        if not rule["paths"] or not rule["suites"] or not rule["reason"].strip():
            raise ValueError("A path rule requires paths, suites, and a reason")
        expand(data, rule["suites"])
    covered = set()
    for source, owners in data["probe_owners"].items():
        path = PurePosixPath(source)
        if path.is_absolute() or ".." in path.parts or path.suffix != ".java" or not owners:
            raise ValueError(f"Invalid native probe ownership: {source}")
        covered.update(expand(data, owners))
    if covered != set(data["suites"]):
        raise ValueError("Every native suite must declare at least one owning probe")


def load_config():
    data = json.loads((ROOT / "tools/ci/suites.json").read_text())
    validate_config(data)
    return data


def matches(path, patterns):
    return any(fnmatch.fnmatchcase(path, pattern) for pattern in patterns)


def presentation_only(path, patterns):
    # A broad/mistyped glob must not exempt executable scripts, test manifests,
    # packaged notices, or runtime files. Only human-readable/display roots qualify.
    suffix = PurePosixPath(path).suffix.lower()
    eligible = (
        path in {"README.md", "CHANGELOG.md", "CONFIGURATION.md"}
        or (path.startswith(("docs/", ".github/ISSUE_TEMPLATE/")) and suffix == ".md")
        or (path.startswith("art-previews/") and suffix in {".md", ".png", ".jpg", ".jpeg", ".webp"})
        or (path.startswith("docs/awakened-rework/previews/") and suffix == ".mp4")
    )
    return eligible and matches(path, patterns)


def classify(config, path):
    """Raw integration probes have owners, not a fictitious production filename."""
    all_suites = set(config["suites"])
    if path.startswith(PROBE_ROOT):
        owners = config["probe_owners"].get(path[len(PROBE_ROOT):])
        if owners:
            return expand(config, owners), "Native probe and its consuming suites"
        return all_suites, "Unowned integration source: all base and compatibility suites"

    # JUnit runs in quick; use its production class only to choose extra native checks.
    classified = path
    if path.startswith("src/test/java/"):
        classified = "src/main/java/" + path.removeprefix("src/test/java/")
        if classified.endswith("Test.java"):
            classified = classified[:-len("Test.java")] + ".java"

    # Ordinary primary routes are narrow/ordered. Independent shared consumers
    # (e.g. a client render source also baked into sealed exports) accumulate.
    primary = next((r for r in config["rules"] if matches(classified, r["paths"])), None)
    impacts = [r for r in config["impacts"] if matches(classified, r["paths"])]
    routes = ([primary] if primary else []) + impacts
    if routes:
        return set().union(*(expand(config, r["suites"]) for r in routes)), "; ".join(
            r["reason"] for r in routes)
    if presentation_only(path, config["docs"]):
        return set(), "Human documentation or display preview only"
    return all_suites, "Unclassified change: all base and compatibility suites"


def select(config, paths, mode="auto", fallback=None):
    chosen, reasons = set(), []
    if fallback or (mode == "auto" and not paths):
        # We don't know WHAT changed, so optional providers/exporters are not safe to skip.
        quick = True
        chosen.update(config["suites"])
        reasons.append({"path": "*", "reason": fallback or "Empty diff: all base and compatibility suites"})
    elif mode in {"full", "compat"}:
        quick = True
        chosen.update(config["groups"]["full"])
        if mode == "compat":
            chosen.update(config["groups"]["compat"])
        reasons.append({"path": "*", "reason": f"Requested {mode} validation"})
    elif mode == "auto":
        quick = False
        for path in sorted(set(paths)):
            selected, reason = classify(config, path)
            quick |= bool(selected)
            chosen.update(selected)
            reasons.append({"path": path, "reason": reason, "suites": sorted(selected)})
    else:
        raise ValueError(f"Unknown mode: {mode}")
    return {"version": 1, "mode": mode, "quick": quick,
            "suites": [name for name in config["suites"] if name in chosen], "reasons": reasons}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base")
    parser.add_argument("--head", default="HEAD")
    parser.add_argument("--mode", choices=["auto", "full", "compat"], default="auto")
    parser.add_argument("--reason")
    parser.add_argument("--output", default="build/ci-plan.json")
    parser.add_argument("--github-output")
    parser.add_argument("--summary")
    args = parser.parse_args()
    paths, fallback = [], args.reason
    if args.mode == "auto" and not fallback:
        try:
            if not args.base or set(args.base) == {"0"}:
                raise ValueError("Missing diff base")
            raw = subprocess.check_output(["git", "diff", "--name-only", "--no-renames", "-z",
                                           args.base, args.head, "--"], cwd=ROOT)
            paths = [p.decode("utf-8") for p in raw.split(b"\0") if p]
        except (subprocess.CalledProcessError, ValueError, UnicodeError) as error:
            fallback = f"Cannot determine changed paths: {type(error).__name__}"
    plan = select(load_config(), paths, args.mode, fallback)
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(plan, indent=2) + "\n")
    if args.github_output:
        matrix = {"include": [{"suite": s} for s in plan["suites"]] or [{"suite": "none"}]}
        with open(args.github_output, "a") as target:
            target.write(f"quick={str(plan['quick']).lower()}\nnative={str(bool(plan['suites'])).lower()}\n")
            target.write("matrix=" + json.dumps(matrix, separators=(",", ":")) + "\n")
    if args.summary:
        with open(args.summary, "a") as target:
            target.write("### Validation plan\n\nSelected native suites: " +
                         (", ".join(plan["suites"]) or "none (documentation only)") + "\n\n")
            for item in plan["reasons"]:
                target.write(f"- `{item['path']}`: {item['reason']}\n")
    print(f"Validation plan: quick={plan['quick']}; {len(plan['reasons'])} path/reason entries; suites={','.join(plan['suites']) or 'none'}")


if __name__ == "__main__":
    main()
