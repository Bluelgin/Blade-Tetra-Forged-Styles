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
  successful process and every expected proof marker. Client suites use Xvfb.
  Server suites use a seeded flat plains world, keeping rain/sky assertions independent
  of random terrain or snowy biomes. These commands erase only their isolated directory below `build/`. A ten-minute
  process watchdog ends stalled games before the job timeout so logs can upload.
- Actions manual **Validation** input: `auto`, `full` (base suites), or `compat`
  (full base plus the pinned-version SJAP/Yakumo profiles).

## Planning rules

`tools/ci/suites.json` declares each suite's launch arguments, proof markers,
dependency groups, and source owners. Changes to a registered native probe run
its owning suites. Other code uses an ordered primary route plus all matching
cross-cutting consumers. Unknown paths or unavailable diffs run base and
compatibility validation. Manual `full` runs the base suites; `compat` adds
all configured addon and export profiles.

Only human documentation and display previews may skip the build and native
jobs. Runtime assets, test manifests, executable tooling and packaged notices
do not count as documentation. Git diff disables rename detection so removed
and added paths are planned independently.

When adding a suite, declare its probe ownership, shared dependencies,
and a case in `test_plan.py`. Use `groups.full` for the base release contract
and `groups.compat` for optional-provider profiles. A dedicated Forge launch
is not required for every Java class.

## CI results

PR and merge-queue jobs validate the candidate merge snapshot. Main pushes
have independent runs, so a later push cannot cancel an unverified earlier
diff. Only superseded runs of the same PR are cancelled.

The plan artifact lists the required suites. The stable **Validation gate**
checks the candidate SHA and the exact set of per-suite results, rejecting
missing, duplicate, unexpected and failed results. **Standalone receiver gate**
covers the separate clean-receiver workflow. The owner can require both on
`main` once the workflows have a green baseline; workflow files do not change
repository protection settings.

Native validation defaults to the isolated layout. Dispatch Validation with
`scope: compat` and `native_layout: compare` to exercise the same suites against
the same checkout in both layouts. For independent elapsed-time measurements,
dispatch the isolated and sharded layouts separately at the same branch SHA;
compare job execution seconds and the elapsed native phase, not just queued time.
The comparison layout shares the four-job cap, so it is not a wall-time A/B
benchmark. Use the same runner image and repeat before switching the default.
No layout changes coverage, Gradle launch flags, marker rules or test JVMs.

In a shard, each suite archives its evidence before another can reuse the
underlying run directory. Game state and results must never be shared across
suites. Release JAR smoke and real receiving clients check separate guarantees
and must not be replaced by userdev proofs.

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
