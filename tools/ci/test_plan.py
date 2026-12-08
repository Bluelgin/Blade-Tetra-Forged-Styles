import copy
import unittest
from plan import PROBE_ROOT, ROOT, load_config, select, validate_config


class TestSelection(unittest.TestCase):
    def setUp(self):
        self.config = load_config()

    def chosen(self, *paths):
        return set(select(self.config, paths)['suites'])

    def test_docs_are_cheap_but_runtime_books_are_not_docs(self):
        self.assertFalse(select(self.config, ['docs/guides/PATCHOULI_MANUAL.md'])['quick'])
        self.assertFalse(self.chosen('README.md'))
        self.assertEqual({'manual', 'tooltip'}, self.chosen('src/main/resources/assets/blade_tetra/lang/zh_cn.json'))
        self.assertEqual({'manual'}, self.chosen('src/main/resources/assets/blade_tetra/patchouli_books/blade_guide/zh_cn/entries/basics/first_blade.json'))

    def test_single_soul_and_shared_soul_dependencies(self):
        self.assertEqual({'raikiri'}, self.chosen('src/main/java/dev/bladetetra/easteregg/RaikiriCharge.java'))
        self.assertTrue({'raikiri', 'sakura', 'kyouka'} <= self.chosen('src/main/java/dev/bladetetra/easteregg/SoulLegacyState.java'))

    def test_shared_damage_and_storage_expand_coverage(self):
        self.assertTrue({'forging', 'raikiri', 'sakura', 'kyouka'} <= self.chosen('src/main/java/dev/bladetetra/combat/InheritedCombatDamage.java'))
        self.assertEqual(set(self.config['suites']), self.chosen('src/main/java/dev/bladetetra/storage/BladeStackStorage.java'))

    def test_paths_union_and_unknown_deleted_paths_fail_safe(self):
        self.assertTrue({'raikiri', 'custom_style'} <= self.chosen(
            'src/main/java/dev/bladetetra/easteregg/RaikiriCharge.java',
            'src/main/java/dev/bladetetra/customstyle/CustomStyleSpec.java'))
        self.assertEqual(set(self.config['suites']), self.chosen('future/removed-file.java'))

    def test_tests_follow_package_and_migration_has_targeted_paths(self):
        self.assertEqual({'raikiri'}, self.chosen('src/test/java/dev/bladetetra/easteregg/RaikiriChargeTest.java'))
        self.assertEqual({'raikiri'}, self.chosen('src/integrationTest/java/dev/bladetetra/easteregg/RaikiriCombatSmokeTest.java'))
        self.assertEqual({'tooltip'}, self.chosen('src/integrationTest/java/dev/bladetetra/client/SoulGuideReviewClient.java'))
        self.assertNotIn('legacy_world_migration', self.chosen('src/main/resources/assets/blade_tetra/lang/en_us.json'))
        self.assertIn('legacy_world_migration', self.chosen('src/main/java/dev/bladetetra/compat/LegacyMikageCompatibility.java'))

    def test_dependency_changes_and_manual_compat_include_addons(self):
        self.assertIn('addon_ingots', self.chosen('build.gradle'))
        self.assertIn('addon_art', select(self.config, [], mode='compat')['suites'])

    def test_detection_failure_and_empty_diff_never_skip_native(self):
        for plan in [select(self.config, []), select(self.config, ['README.md'], fallback='diff unavailable')]:
            self.assertEqual(set(self.config['suites']), set(plan['suites']))

    def test_native_probe_uses_real_owner_not_similar_production_package(self):
        cases = {
            'compat/LegacyWorldMigrationSmoke.java': {'legacy_world_migration', 'legacy_world_migration_client'},
            'compat/LegacyWorldMigrationClientSmoke.java': {'legacy_world_migration', 'legacy_world_migration_client'},
            'client/SaltyFishReview.java': {'salty_fish'},
            'client/StarterBladeReview.java': {'starter'},
            'item/StarterBladeSmoke.java': {'starter', 'storage'},
            'kyouka/CustomSoulSmoke.java': {'sakura'},  # called by AwakenedIntegrationSmoke
            'export/BladeSealClientSmoke.java': {'export_client', 'export_client_addons'},
            'export/SealedFusionExportSmoke.java': {'export_client', 'export_client_addons'},
            'export/BladeExportPackageSmoke.java': {'export_package', 'export_package_1965'},
        }
        for name, expected in cases.items():
            with self.subTest(name=name):
                self.assertEqual(expected, self.chosen(PROBE_ROOT + name))
        self.assertEqual(set(self.config['suites']), self.chosen(PROBE_ROOT + 'export/NewCheck.java'))

    def test_native_proof_sources_are_owned_and_single_file_edits_select_their_suites(self):
        # A passing-marker producer must not silently be routed by package guesses.
        sources = {p.relative_to(ROOT / PROBE_ROOT).as_posix(): p.read_text(encoding='utf-8')
                   for p in (ROOT / PROBE_ROOT).rglob('*.java')}
        self.assertTrue(self.config['probe_owners'].keys() <= sources.keys())
        for suite, spec in self.config['suites'].items():
            markers = [m for m in spec['markers'] if m.endswith('_PASS')]
            producers = [p for p, text in sources.items() if any(m in text for m in markers)]
            self.assertTrue(producers, suite)
            for path in producers:
                with self.subTest(suite=suite, path=path):
                    self.assertIn(path, self.config['probe_owners'])
                    self.assertIn(suite, self.chosen(PROBE_ROOT + path))

    def test_real_art_manifest_and_packaged_notices_are_not_documentation(self):
        for path in ['docs/awakened-rework/assets.json',
                     'docs/custom-style-art/check_integration.py',
                     'docs/custom-style-art/export/asset-manifest.json',
                     'docs/verify_custom_style_input_review.py', 'LICENSE', 'THIRD_PARTY_NOTICES.md']:
            with self.subTest(path=path):
                self.assertTrue(select(self.config, [path])['quick'])
        self.assertIn('export_client', self.chosen('LICENSE'))
        self.assertFalse(select(self.config, ['docs/releases/RELEASE_NOTES-1.7.0.md'])['quick'])
        self.assertFalse(select(self.config, ['art-previews/example.png'])['quick'])

    def test_wildcard_never_hides_source_or_disguised_docs(self):
        self.config['docs'] = ['*']
        for path in ['src/main/java/README.md', 'docs/tools/new.py',
                     'art-previews/gen.cjs', 'README-build.py', 'LICENSE']:
            self.assertTrue(select(self.config, [path])['quick'], path)

    def test_crosscutting_consumers_add_to_primary_routes(self):
        p = 'src/main/java/dev/bladetetra/client/NamedBladeExportAssembler.java'
        self.assertTrue({'manual', 'tooltip', 'motion', 'export_client', 'export_client_addons'} <= self.chosen(p))
        p = 'src/main/resources/data/blade_tetra/recipes/salty_fish_scroll.json'
        self.assertTrue({'forging', 'salty_fish', 'export_client'} <= self.chosen(p))
        self.assertEqual(set(self.config['suites']), self.chosen('tools/ci/run_suite.py'))

    def test_manual_full_stays_base_but_planner_failure_includes_compat(self):
        self.assertEqual(set(self.config['groups']['full']), set(select(self.config, [], mode='full')['suites']))
        self.assertEqual(set(self.config['suites']), set(select(self.config, [], mode='full', fallback='planner failed')['suites']))

    def test_invalid_unused_routes_or_missing_probe_owner_never_pass_validation(self):
        for mutate in [lambda c: c['rules'].append({'paths': ['future/*'], 'suites': ['unknown'], 'reason': 'test'}),
                       lambda c: c['impacts'][0].update(suites=['@bad']),
                       lambda c: c['probe_owners'].pop('client/StarterBladeReview.java') or None]:
            cfg = copy.deepcopy(self.config)
            mutate(cfg)
            # The shared item helper still covers starter; remove that owner too.
            if 'client/StarterBladeReview.java' not in cfg['probe_owners']:
                cfg['probe_owners']['item/StarterBladeSmoke.java'] = ['storage']
            with self.assertRaises(ValueError):
                validate_config(cfg)


if __name__ == '__main__':
    unittest.main()
