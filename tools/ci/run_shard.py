#!/usr/bin/env python3
"""Run independent Forge suites on one runner and preserve each suite's evidence."""

import argparse
import json
import shutil
import subprocess
import sys
import time
from pathlib import Path

from plan import ROOT, load_config


def archive_evidence(build: Path, directory: Path, target: Path) -> None:
    for suffix in ('.log', '-reopen.log'):
        log = build / (directory.name + suffix)
        if log.is_file() and not log.is_symlink():
            shutil.copy2(log, target)
    if directory.is_symlink():
        return
    evidence = target / directory.name
    for pattern in ('logs/**/*', 'evidence/**/*', 'crash-reports/**/*', '*.png', 'blade-exports/*.jar'):
        for file in directory.glob(pattern):
            relative = file.relative_to(directory)
            if not file.is_file() or any(part.is_symlink() for part in (file, *file.parents)
                                         if part == directory or part.is_relative_to(directory)):
                continue
            destination = evidence / relative
            destination.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(file, destination)


def execute_suite(name: str, suite: dict, git_sha: str) -> bool:
    build = ROOT / 'build'
    directory = build / suite['directory']
    if directory.parent != build or directory.resolve().parent != build.resolve():
        raise ValueError(f'Invalid suite directory: {suite["directory"]}')
    target = build / 'ci-evidence' / name
    if target.exists():
        shutil.rmtree(target)
    target.mkdir(parents=True)

    started = time.monotonic()
    exit_code = None
    error = None
    with (target / 'runner.log').open('w', encoding='utf-8') as log:
        try:
            # The next suite can reuse this same Gradle run directory and log basename.
            for suffix in ('.log', '-reopen.log'):
                (build / (directory.name + suffix)).unlink(missing_ok=True)
            # Do not archive old files if the child fails before its own directory reset.
            if directory.exists():
                shutil.rmtree(directory)
            with subprocess.Popen([sys.executable, '-u', str(ROOT / 'tools/ci/run_suite.py'), name],
                                  cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                  encoding='utf-8', errors='replace') as process:
                for line in process.stdout:
                    print(line, end='', flush=True)
                    log.write(line)
                exit_code = process.wait()
        except OSError as failure:
            error = f'Running suite: {failure}'
    duration = round(time.monotonic() - started, 3)
    try:
        archive_evidence(build, directory, target)
    except OSError as failure:
        error = '; '.join(filter(None, (error, f'Archiving evidence: {failure}')))
    passed = exit_code == 0 and error is None
    result = {
        'suite': name,
        'git_sha': git_sha,
        'status': 'passed' if passed else 'failed',
        'exit_code': exit_code,
        'duration_seconds': duration,
    }
    if error:
        result['error'] = error
    pending = target / 'result.json.tmp'
    pending.write_text(json.dumps(result, indent=2) + '\n', encoding='utf-8')
    pending.replace(target / 'result.json')
    print(f'{name}: {result["status"]} (exit={exit_code}, {duration:.3f}s)'
          + (f'; {error}' if error else ''), flush=True)
    return passed


def main() -> int:
    suites = load_config()['suites']
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('suites', nargs='+', choices=sorted(suites))
    args = parser.parse_args()
    if len(set(args.suites)) != len(args.suites):
        parser.error('A suite may appear only once in one shard')
    git_sha = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()

    failed = []
    for name in args.suites:
        print(f'::group::Native / {name}', flush=True)
        try:
            if not execute_suite(name, suites[name], git_sha):
                failed.append(name)
        except (OSError, ValueError) as failure:
            print(f'{name}: infrastructure error: {failure}', file=sys.stderr, flush=True)
            failed.append(name)
        finally:
            print('::endgroup::', flush=True)
    print(f'Shard completed {len(args.suites)} suites; failed: {", ".join(failed) or "none"}', flush=True)
    return int(bool(failed))


if __name__ == '__main__':
    sys.exit(main())
