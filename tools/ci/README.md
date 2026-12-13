# Validation ownership and extension points

The production mod lives in `src/main`. JUnit tests live in `src/test`. Real Forge
smoke tests, screenshot tools, sample builders and benchmarks live in
`src/integrationTest`; they retain their Java packages for package-private access.
`NativeFusionPresentationAudit` is production animation data, not a test helper.

## Running checks

The suite runner targets Linux CI (Xvfb and POSIX process groups). Existing direct
Gradle development launches remain available on their supported local platforms.

- `python3 tools/ci/check_resources.py`: parse all runtime JSON/animation metadata.
- `./gradlew build integrationTestClasses verifyProductionJar`: production build,
  all JUnit tests, development-tool compilation and actual JAR isolation check.
- Existing launches such as `./gradlew runServer -PnamedIngotSmoke` still work.
  A known development profile automatically includes the extra source set. Normal
  `runClient`, `runServer`, data generation and release JARs do not include it.
- `python3 tools/ci/run_suite.py forging`: run a single named suite, require a
  successful process and every expected proof marker. Specify
  `--slashblade 1.9.67` (or `1.9.63`/`1.9.65`) to pin the exact CurseForge build.
  Versioned runs save under `build/<suite-directory>-<version>/`; the game must
  report the Forge-loaded version before the runner accepts suite markers.
  Client suites use Xvfb.
  Server suites use a seeded flat plains world, keeping rain/sky assertions independent
  of random terrain or snowy biomes. These commands erase only their isolated directory below `build/`. A ten-minute
  process watchdog ends stalled games before the job timeout so logs can upload.
- Actions manual **Validation** input: `auto`, `full` (base suites), or `compat`
  (base plus optional provider profiles on all three versions). The selective
  modes also test 1.9.67 for selected release-critical suites.
- Actions **Standalone Blade Receiver** preserves 1.9.65→1.9.63,
  1.9.63→1.9.65 and 1.9.63→1.9.67; it also tests 1.9.67→1.9.67.
  For that new pair, the full exporter creates custom-combo and other sealed
  swords before a separate client/server checks them without Blade Tetra or Tetra.

## Planning rules

`tools/ci/suites.json` owns suite launch arguments, proof markers, dependency
families and ordered path rules. First matching rule wins for each changed file;
multiple files union their requirements. Put narrow rules before broad rules.
Suite-definition order prioritizes early matrix jobs; client/input boundary checks
and weather-sensitive fixtures run early so isolation failures are found before long compatibility validation.
JUnit and integration Java changes follow their production package; fixtures and unknown paths fall
back to the full base set. Git diff disables rename detection so removed and added
paths are both considered. Missing/unreadable diff bases also run the full base
set. If the planner itself cannot run, CI attempts full planning, then fails the
required gate if that is impossible; it must never produce a false green skip.

README/developer docs and source artwork have a small explicit cheap allowlist.
Game translations, Patchouli pages, models and recipes are runtime resources.
Shared damage, storage, registration, networking and core Mixins expand coverage.
Legacy world migration is selected for changes to compatibility code or dimensions and for complete validation.
Build and dependency changes include the configured third-party profiles.

To add a feature: add/reuse a suite, add narrow path rules AND its shared
upstream dependencies, and add a boundary case to `test_plan.py`. Include native
suites in `groups.full` when they belong to the base release contract. Optional
providers belong to `groups.compat`. Keep dependency families small; do not add a
new framework or a new native launch for every class. Never classify unknown
production paths as documentation.

## CI results

The plan artifact and Actions summary explain selected suites. JUnit remains
whole because its cost is small. Native suites are isolated matrix jobs, capped
at four concurrent game processes. A failed selected suite fails **Validation
gate**, even if another suite passes. Failure logs and screenshots are retained.
New PR commits cancel outdated runs. Required branch protection should target the
stable **Validation gate** name (changing repository protection is an owner task).

The initial infrastructure change runs the full base and configured addon suites
because it changes the launch machinery itself. Future resource or feature-only
PRs use their narrower plan. Full validation still does not demonstrate remote
multiplayer, AE2 compatibility or every provider unless explicitly exercised.

## Release boundary

Tooltip review input is a development-only client Mixin in its own reserved package, plus reflection in the
review tool. Production tooltip code reads actual Shift input and scroll events;
it has no reference to a review class. `verifyProductionJar` checks concrete helper
class names (including inner classes) and the development Mixin config in the JAR,
rather than banning words such as `Audit` that may name production behavior.

Existing behavior tests are retained. Source-string/line-budget assertions can be
reviewed separately; this change does not remove regression coverage to obtain a
faster pipeline. Tests sharing a world must not be combined until their cleanup
and event-listener isolation have been demonstrated.
