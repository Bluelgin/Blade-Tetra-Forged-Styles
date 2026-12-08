import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest


CI = Path(__file__).resolve().parent

FAKE_GRADLE = r'''#!/usr/bin/env python3
from pathlib import Path
import json
import os
import sys

root = Path.cwd()
flags = set(sys.argv[1:])
assert '--no-daemon' in flags, flags
suites = json.loads((root / 'tools/ci/suites.json').read_text())['suites']
for key, suite in suites.items():
    expected = {'-P' + flag for flag in [suite['property'], *suite['flags']]}
    actual = {flag for flag in flags if flag.startswith('-P')} - {'-PlegacyWorldMigrationReopen'}
    if expected == actual:
        break
else:
    sys.exit('unknown fixture')
out = root / 'build' / suite['directory']
assert out.is_dir(), out
assert ('runClient' if suite['kind'] == 'client' else 'runServer') in flags, flags
if '-PlegacyWorldMigrationReopen' in flags:
    assert (out / 'saved-world').read_text() == 'first launch'
    print('LEGACY_WORLD_MIGRATION_REOPEN_PASS')
    sys.exit()
if key == 'legacy_world_migration':
    (out / 'saved-world').write_text('first launch')
with (root / 'executed.txt').open('a') as executed:
    executed.write(key + '\n')
for relative in ('logs/latest.log', 'evidence/details.txt', 'crash-reports/crash.txt',
                 'sample.png', 'blade-exports/fixture.jar'):
    file = out / relative
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(key)
if os.environ.get('DROP_MARKERS') != key:
    print(*suite['markers'], sep='\n')
sys.exit(7 if os.environ.get('BAD_EXIT') == key else 0)
'''


class RunShardTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.ci = self.root / 'tools/ci'
        self.ci.mkdir(parents=True)
        for name in ('plan.py', 'run_suite.py', 'run_shard.py', 'suites.json'):
            shutil.copyfile(CI / name, self.ci / name)
        manifest_path = self.ci / 'suites.json'
        self.manifest = json.loads(manifest_path.read_text())
        # Keep the actual suite CLI, paths, proofs and runner, but disable network input.
        for suite in self.manifest['suites'].values():
            if 'yakumoTest' in suite['flags']:
                suite['flags'].remove('yakumoTest')
        manifest_path.write_text(json.dumps(self.manifest))
        gradle = self.root / 'gradlew'
        gradle.write_text(FAKE_GRADLE)
        gradle.chmod(0o755)
        xvfb = self.root / 'xvfb-run'
        xvfb.write_text('#!/bin/sh\n[ "$1" = -a ] || exit 2\nshift\nexec "$@"\n')
        xvfb.chmod(0o755)
        env = dict(os.environ, PATH=str(self.root) + os.pathsep + os.environ['PATH'])
        self.env = env
        for command in (['git', 'init', '-q'], ['git', '-c', 'user.name=Test',
                       '-c', 'user.email=test@example.com', 'commit', '--allow-empty', '-qm', 'fixture']):
            subprocess.run(command, cwd=self.root, env=self.env, check=True, capture_output=True)

    def run_shard(self, *names, **extra_env):
        return subprocess.run([sys.executable, str(self.ci / 'run_shard.py'), *names],
                              cwd=self.root, env=dict(self.env, **extra_env), capture_output=True,
                              text=True, timeout=15)

    def result(self, suite):
        return json.loads((self.archive(suite) / 'result.json').read_text())

    def archive(self, suite):
        return self.root / 'build/ci-evidence' / suite

    def test_shared_client_directory_does_not_overwrite_any_evidence(self):
        process = self.run_shard('manual', 'addon_art')
        self.assertEqual(process.returncode, 0, process.stderr + process.stdout)
        for suite in ('manual', 'addon_art'):
            target = self.archive(suite)
            profile = self.manifest['suites'][suite]['directory']
            self.assertEqual(profile, 'named-ingot-art-review')
            result = self.result(suite)
            self.assertEqual((result['suite'], result['status'], result['exit_code']),
                             (suite, 'passed', 0))
            self.assertRegex(result['git_sha'], r'^[0-9a-f]{40}$')
            self.assertGreaterEqual(result['duration_seconds'], 0)
            self.assertIn('SUITE_PASS: ' + suite, (target / 'runner.log').read_text())
            self.assertIn('PATCHOULI_MANUAL_PASS', (target / (profile + '.log')).read_text())
            for path in ('logs/latest.log', 'evidence/details.txt', 'crash-reports/crash.txt',
                         'sample.png', 'blade-exports/fixture.jar'):
                self.assertEqual((target / profile / path).read_text(), suite)

    def test_shared_export_directory_preserves_each_fixture(self):
        suites = ('export_client', 'export_client_addons')
        process = self.run_shard(*suites)
        self.assertEqual(process.returncode, 0, process.stderr + process.stdout)
        for suite in suites:
            profile = self.manifest['suites'][suite]['directory']
            fixture = self.archive(suite) / profile / 'blade-exports/fixture.jar'
            self.assertEqual(fixture.read_text(), suite)
            self.assertEqual(self.result(suite)['status'], 'passed')

    def test_missing_native_proof_fails_and_later_suite_still_runs(self):
        # Ensure yesterday's proof cannot certify a fresh run.
        old_log = self.root / 'build/blade-storage-smoke.log'
        old_log.parent.mkdir()
        old_log.write_text('BLADE_STORAGE_SMOKE_PASS\nBLADE_STARTER_SMOKE_PASS\n')
        process = self.run_shard('storage', 'forging', DROP_MARKERS='storage')
        self.assertEqual(process.returncode, 1, process.stderr + process.stdout)
        self.assertEqual(self.result('storage')['status'], 'failed')
        self.assertEqual(self.result('forging')['status'], 'passed')
        self.assertEqual((self.root / 'executed.txt').read_text().splitlines(), ['storage', 'forging'])
        self.assertIn('missing markers=', (self.archive('storage') / 'runner.log').read_text())

    def test_nonzero_native_status_fails_even_when_marker_present(self):
        process = self.run_shard('storage', BAD_EXIT='storage')
        self.assertEqual(process.returncode, 1, process.stderr + process.stdout)
        self.assertEqual(self.result('storage')['status'], 'failed')
        self.assertIn('process=7', (self.archive('storage') / 'runner.log').read_text())

    def test_legacy_migration_reopens_same_world_and_keeps_second_log(self):
        process = self.run_shard('legacy_world_migration')
        self.assertEqual(process.returncode, 0, process.stderr + process.stdout)
        reopen = self.archive('legacy_world_migration') / 'legacy-world-migration-smoke-reopen.log'
        self.assertIn('LEGACY_WORLD_MIGRATION_REOPEN_PASS', reopen.read_text())
        self.assertEqual(self.result('legacy_world_migration')['status'], 'passed')

    def test_duplicate_suites_are_rejected_before_launch(self):
        process = self.run_shard('storage', 'storage')
        self.assertEqual(process.returncode, 2)
        self.assertIn('only once', process.stderr)
        self.assertFalse((self.root / 'executed.txt').exists())


if __name__ == '__main__':
    unittest.main()
