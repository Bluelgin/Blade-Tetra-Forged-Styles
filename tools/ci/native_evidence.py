#!/usr/bin/env python3
"""Partition selected suites and check that every suite produced a terminal proof."""
import argparse
import json
import math
import re
from pathlib import Path

# Initial weights (seconds) from Validation 48073211114 on 3d235c3.
# They are only scheduling hints; unknown suites use the median.
SECONDS = dict(zip(
    'forging storage starter motion kyouka legacy_world_migration raikiri custom_style salty_fish '
    'sakura aura manual legacy_world_migration_client lifeng export_package_1965 addon_ingots '
    'export_client addon_art export_package export_client_addons tooltip'.split(),
    (126, 131, 144, 92, 137, 200, 131, 131, 139, 141, 123, 206, 138, 143,
     139, 142, 128, 229, 124, 170, 129),
    strict=True,
))
SAFE_NAME = re.compile(r'[a-z][a-z0-9_]*')


def selected(plan_path):
    suites = json.loads(plan_path.read_text())['suites']
    if (not isinstance(suites, list)
            or not all(isinstance(s, str) and SAFE_NAME.fullmatch(s) for s in suites)
            or len(suites) != len(set(suites))):
        raise ValueError('Expected a unique list of valid suite names')
    return suites


def layouts(layout):
    if layout == 'compare':
        return ('isolated', 'sharded')
    if layout not in {'isolated', 'sharded'}:
        raise ValueError('Unknown layout')
    return (layout,)


def matrix(suites, layout, workers=4):
    modes = layouts(layout)
    if workers < 1:
        raise ValueError('Invalid worker count')
    if len(modes) > 1 and suites:
        return {'include': [row for mode in modes for row in matrix(suites, mode, workers)['include']]}
    if not suites:
        return {'include': [{'id': 'none', 'layout': 'isolated', 'suites': []}]}
    if layout == 'isolated':
        return {'include': [{'id': s, 'layout': layout, 'suites': [s]} for s in suites]}
    bins = [{'id': f'shard_{i + 1}', 'layout': layout, 'suites': []} for i in range(min(workers, len(suites)))]
    loads = [0] * len(bins)
    for suite in sorted(suites, key=lambda s: (-SECONDS.get(s, 138), s)):
        i = min(range(len(bins)), key=lambda i: (loads[i], i))
        bins[i]['suites'].append(suite)
        loads[i] += SECONDS.get(suite, 138)
    return {'include': bins}


def verify(suites, paths, sha):
    received = {}
    for path in sorted(paths):
        proof = json.loads(path.read_text())
        suite = proof.get('suite')
        if not isinstance(suite, str) or suite not in suites:
            raise ValueError(f'Unexpected evidence: {path}')
        if path.parent.name != suite or suite in received:
            raise ValueError(f'Duplicate or misplaced evidence: {path}')
        received[suite] = proof
    missing = set(suites) - received.keys()
    if missing:
        raise ValueError(f'Missing native proof: {", ".join(sorted(missing))}')
    for suite, proof in received.items():
        elapsed = proof.get('duration_seconds')
        if (proof.get('git_sha') != sha or proof.get('status') != 'passed'
                or type(proof.get('exit_code')) is not int or proof['exit_code'] != 0
                or type(elapsed) not in {float, int} or not math.isfinite(elapsed) or elapsed < 0):
            raise ValueError(f'Rejected native proof: {suite}: {proof}')
    return received


def verify_artifacts(suites, evidence_dir, sha, layout):
    expected = {f"native-proof-{row['layout']}-{row['id']}": row
                for row in matrix(suites, layout)['include'] if row['suites']}
    folders = {p.name for p in evidence_dir.iterdir()} if evidence_dir.exists() else set()
    if folders != expected.keys():
        raise ValueError(f'Artifact mismatch: missing={sorted(expected.keys() - folders)}, '
                         f'unexpected={sorted(folders - expected.keys())}')
    totals = {mode: 0.0 for mode in layouts(layout)}
    for name, row in expected.items():
        ran = verify(row['suites'], (evidence_dir / name).rglob('result.json'), sha)
        totals[row['layout']] += sum(r['duration_seconds'] for r in ran.values())
    return totals


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest='command', required=True)
    schedule = commands.add_parser('matrix')
    schedule.add_argument('plan', type=Path)
    schedule.add_argument('--layout', choices=['isolated', 'sharded', 'compare'], required=True)
    schedule.add_argument('--github-output', type=Path, required=True)
    gate = commands.add_parser('verify')
    gate.add_argument('plan', type=Path)
    gate.add_argument('evidence', type=Path)
    gate.add_argument('--sha', required=True)
    gate.add_argument('--layout', choices=['isolated', 'sharded', 'compare'], required=True)
    args = parser.parse_args()
    try:
        suites = selected(args.plan)
        if args.command == 'matrix':
            with args.github_output.open('a') as out:
                print('shards=' + json.dumps(matrix(suites, args.layout), separators=(',', ':')), file=out)
        else:
            for mode, seconds in verify_artifacts(suites, args.evidence, args.sha, args.layout).items():
                print(f'{mode}: verified {len(suites)} / {len(suites)} suite proofs ({seconds:.1f}s total suite duration)')
    except (ValueError, TypeError, OSError, KeyError, AttributeError) as error:
        parser.exit(1, f'Native evidence: {error}\n')


if __name__ == '__main__':
    main()
