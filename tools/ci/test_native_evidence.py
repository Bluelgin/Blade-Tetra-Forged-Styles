import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from native_evidence import matrix, selected, verify, verify_artifacts


class NativeEvidenceTest(unittest.TestCase):
    def setUp(self):
        self.temp = TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)

    def record(self, suite, shard='shard_a', **fields):
        path = self.root / shard / suite / 'result.json'
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(dict(
            {'suite': suite, 'git_sha': 'abc', 'status': 'passed', 'exit_code': 0, 'duration_seconds': 12.5},
            **fields,
        )))

    def test_layouts_have_identical_suite_ids(self):
        suites = ['manual', 'addon_art', 'export_client', 'export_client_addons', 'unknown']
        for layout in ('isolated', 'sharded'):
            bins = matrix(suites, layout)['include']
            self.assertCountEqual(suites, [s for shard in bins for s in shard['suites']])
        self.assertEqual(matrix(suites, 'sharded'), matrix(list(reversed(suites)), 'sharded'))
        self.assertEqual(4, len(matrix(suites, 'sharded')['include']))

    def test_empty_plan_requires_no_evidence(self):
        self.assertEqual([], matrix([], 'sharded')['include'][0]['suites'])
        self.assertEqual({}, verify([], self.root.rglob('result.json'), 'abc'))
        self.record('manual')
        with self.assertRaisesRegex(ValueError, 'Unexpected'):
            verify([], self.root.rglob('result.json'), 'abc')

    def test_selected_rejects_alias_and_duplicates(self):
        plan = self.root / 'plan.json'
        for suites in (['manual', 'manual'], ['../manual'], {'manual': 1}):
            with self.subTest(suites=suites):
                plan.write_text(json.dumps({'suites': suites}))
                with self.assertRaises(ValueError):
                    selected(plan)
        plan.write_text(json.dumps({'suites': ['manual']}))
        self.assertEqual(['manual'], selected(plan))

    def test_exact_terminal_proof_for_tested_commit(self):
        self.record('manual')
        self.record('addon_art')
        self.assertEqual({'manual', 'addon_art'}, verify(['manual', 'addon_art'], self.root.rglob('result.json'), 'abc').keys())
        for sha in ('def', ''):
            with self.assertRaisesRegex(ValueError, 'Rejected'):
                verify(['manual', 'addon_art'], self.root.rglob('result.json'), sha)
        with self.assertRaisesRegex(ValueError, 'Missing'):
            verify(['manual', 'addon_art', 'tooltip'], self.root.rglob('result.json'), 'abc')
        self.record('addon_art', shard='shard_b')
        with self.assertRaisesRegex(ValueError, 'Duplicate'):
            verify(['manual', 'addon_art'], self.root.rglob('result.json'), 'abc')

    def test_compare_requires_exact_sets_in_both_layouts(self):
        suites = ['manual', 'addon_art']
        for shard in matrix(suites, 'compare')['include']:
            artifact = f"native-proof-{shard['layout']}-{shard['id']}"
            for suite in shard['suites']:
                self.record(suite, shard=artifact)
        self.assertEqual(dict(isolated=25.0, sharded=25.0),
                         verify_artifacts(suites, self.root, 'abc', 'compare'))
        (self.root / 'native-proof-isolated-manual' / 'manual' / 'result.json').unlink()
        with self.assertRaisesRegex(ValueError, 'Missing'):
            verify_artifacts(suites, self.root, 'abc', 'compare')

    def test_rejects_failed_and_malformed_result(self):
        for fields in [{'status': 'failed', 'exit_code': 1}, {'exit_code': False},
                       {'duration_seconds': -1}, {'duration_seconds': float('nan')}]:
            with self.subTest(fields=fields):
                self.record('manual', **fields)
                with self.assertRaisesRegex(ValueError, 'Rejected'):
                    verify(['manual'], self.root.rglob('result.json'), 'abc')


if __name__ == '__main__':
    unittest.main()
