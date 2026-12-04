#!/usr/bin/env python3
"""Convert trusted Linux strace open records and model injection logs into evidence.

The sandbox must trace all worker descendants (strace -f -yy -s 4096
-e trace=open,openat,openat2). A complete model-request injection log is a
separate input: filesystem opens alone cannot show what entered a model prompt.
"""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import re

from experiment import ARMS, read_json, write_json


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def parse_opens(lines, worker_root):
    root = PurePosixPath(worker_root)
    if not root.is_absolute():
        raise ValueError("Worker root must be absolute inside sandbox")
    pending, opened = {}, set()
    for raw in lines:
        line = raw.rstrip("\n")
        # strace -f -o uses a numeric PID; support the bracket spelling too.
        prefixed = re.match(r"^(?:\[pid\s+(\d+)\]\s+|(\d+)\s+)(.*)$", line)
        pid, body = ((prefixed.group(1) or prefixed.group(2), prefixed.group(3))
                     if prefixed else ("single", line))
        if "<unfinished ...>" in body:
            if not re.match(r"^(open|openat|openat2)\(", body):
                continue
            if pid in pending:
                raise ValueError("Overlapping unfinished syscall")
            pending[pid] = body.split("<unfinished ...>", 1)[0]
            continue
        resumed = re.match(r"^<\.\.\. (open|openat|openat2) resumed>(.*)$", body)
        if resumed:
            if pid not in pending:
                raise ValueError("Resumed syscall without opening record")
            body = pending.pop(pid) + resumed.group(2)
        if not re.match(r"^(open|openat|openat2)\(", body):
            if "strace:" in body or "detached" in body:
                raise ValueError("Incomplete syscall capture")
            continue
        outcome = re.search(r"\)\s+=\s+(-?\d+)(?:<([^>]+)>)?", body)
        if not outcome:
            raise ValueError("Unparseable open syscall")
        if int(outcome.group(1)) < 0:
            continue
        if "O_WRONLY" in body or "O_DIRECTORY" in body or "O_PATH" in body:
            continue
        path = outcome.group(2)
        if path is None or not path.startswith("/"):
            raise ValueError("Successful read open lacks -yy absolute file descriptor path")
        if " (deleted)" in path:
            path = path.removesuffix(" (deleted)")
        candidate = PurePosixPath(path)
        if candidate.is_relative_to(root):
            rel = candidate.relative_to(root)
            if rel.parts and rel.parts[0] != ".git":
                opened.add(str(rel))
    if pending:
        raise ValueError("Incomplete unfinished syscall records")
    return sorted(opened)


def capture(plan, trial, trace_path, injection_path, transcript, attestation_path):
    attestation = read_json(attestation_path)
    if not attestation.get("worker_root") or not attestation.get("worker_model") or not attestation.get("worker_session"):
        raise ValueError("Attestation missing worker identity")
    if not attestation.get("observer"):
        raise ValueError("Trusted observer identity required")
    with Path(trace_path).open(encoding="utf-8", errors="strict") as trace:
        opened = parse_opens(trace, attestation["worker_root"])
    injected = read_json(injection_path)
    if not isinstance(injected, list):
        raise ValueError("Injection log must list actual repo prompt inputs")
    events = [{"kind": "open", "path": path} for path in opened]
    for record in injected:
        if not isinstance(record.get("path"), str) or not re.fullmatch("[0-9a-f]{64}", record.get("sha256") or ""):
            raise ValueError("Injection record missing exact file identity")
        events.append({"kind": "inject", "path": record["path"], "sha256": record["sha256"]})
    return {"version": 1, "trial_id": trial["id"], "tree": plan["trees"][trial["arm"]],
            "observer": attestation["observer"], "worker_model": attestation["worker_model"],
            "worker_session": attestation["worker_session"], "isolation": attestation["isolation"],
            "worker_config": attestation["worker_config"], "events": events,
            "transcript_sha256": digest(transcript), "open_trace_sha256": digest(trace_path),
            "injection_trace_sha256": digest(injection_path), "attestation_sha256": digest(attestation_path)}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--private", type=Path, required=True)
    parser.add_argument("--trial", required=True)
    parser.add_argument("--evidence", type=Path, required=True,
                        help="Private directory with opens.strace, injected.json, transcript.jsonl, attestation.json")
    args = parser.parse_args()
    plan = read_json(args.private / "private-plan.json")
    trial = next(t for t in plan["trials"] if t["id"] == args.trial)
    d = args.evidence
    write_json(d / "observer.json", capture(plan, trial, d / "opens.strace", d / "injected.json",
                                          d / "transcript.jsonl", d / "attestation.json"))
