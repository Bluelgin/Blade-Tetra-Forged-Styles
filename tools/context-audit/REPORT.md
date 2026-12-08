# Agent-context audit — phase 1 (incomplete)

Baseline: `a4fde87431f707e4a542dbad0cdbd3e1f215fc88` (recursive tree complete, 2532 entries). The machine-readable inventory records each discovered Markdown/rule/skill candidate's exact Git blob byte size and SHA. No AGENTS.md, Cursor rule or agent skill was found in the tree. Human-facing guides, licenses, art source documentation, release notes and historical records are not automatically disposable: some contain mixed developer claims and still need a claim-level review.

## Scope and status

- human-facing-or-historical: 87 files, 339910 bytes
- navigation-or-review: 1 files, 2959 bytes
- agent-facing-or-mixed: 54 files, 420151 bytes

The architecture guardrails are reviewed at section/claim-group granularity below. The remaining files have **not** received a claim-by-claim review. No claim that the remaining text earns context is made. The existing validation workflow runs JUnit on code changes. The added guard is narrower than a Java AST/behavior proof for direct calls and provider names; the exact integer wire mapping uses reflection, not text matching.

| Claim group | Class | Evidence / treatment |
|---|---|---|
| Existing VFX integer IDs stay stable; new families use resource IDs | Enforceable + code restatement | Existing ArchitectureDebtGuardTest count / TechniqueVfxRegistryTest; ExecutableGuardrailsTest freezes name/value pairs. |
| Feature-specific renderer owns lifecycle; low-level helpers may be shared | Judgment + partly enforceable | VfxFoundationGuardTest covers shared primitive boundaries, not all future feature ownership. Keep pending eval. |
| Atlas manager stays provider-agnostic; use complete provider-aware keys | Enforceable + code restatement | Existing ArchitectureDebtGuardTest, MaterialVisualOverrideRegistryTest; added known provider-name guard. Generic future provider IDs and explicit data sourcing still need review. |
| Attachment composition and native data ownership | Code restatement + partly enforceable | SwordAttachmentArchitectureTest covers compositor, native stats and hit dispatch. Retain uncovered compatibility caveats. |
| Named catalog/adapter discovery order, malformed optional data, logging | Judgment + partly enforceable | NamedLegacyCatalog, LegacyModelAdapter; do not claim complete negative-path coverage. |
| Hotspot line ceilings | Enforceable | ArchitectureDebtGuardTest. Prefer extracting focused collaborator over raising budget (judgment). |
| Incremental Mikage extraction vs unrelated compatibility changes | Judgment | PR scoping and author approval cannot be inferred from source. |
| Style facade/Iaido ownership | Enforceable + code restatement | ArchitectureDebtGuardTest style isolation; new style design remains judgment. |
| Material style catalog vs pixel engine | Enforceable + code restatement | ArchitectureDebtGuardTest materialStyleResolutionStaysOutsidePixelEngine. Catalog fallback order is behavior. |
| Mikage extracted controllers and state ownership | Code restatement + judgment | Existing collaborator classes and ArchitectureDebtGuardTest. Parallel state and all lifecycle behavior are not fully proven. |
| Damage filter must call vanilla, not owner.hurt | Enforceable | Existing super::hurt assertion + new direct owner.hurt call guard. Indirect recursion is not proven. |
| Reactive encounter boundaries, story/reward lifecycle, authored skill approval | Code restatement + judgment | Existing reactive runtime tests; do not remove unresolved behavior requirements or author approval. |
| Neutral server config, translated defaults, inherited damage | Enforceable + code restatement | CombatBalanceArchitectureTest, CombatBalanceRulesTest, CombatBalanceSmokeTest. Retain uncovered delayed provenance and mutual exclusion until coverage reviewed. |

## Experiment evidence

See preregistration.json. No isolated worker or separate judge is available in this chat environment; local GitHub checkout/build is also unavailable. **0/18 valid runs.** A/B/C score, actual file-open counts, causal benefit/harm and prune-rule decision are unavailable. Do not use this audit as empirical evidence. Do not delete judgment-call text on the basis of this draft. Remaining claim audit, final text variants, hidden probes, runner and independent judge are required before evaluation. Actual build results must come from CI; this PR was not locally compiled.

The two tasks are concrete proposed maintenance changes grounded in existing storage and override code, not claimed to be filed issues. Their solutions are intentionally not part of this PR.

## Phase 1 mechanical prune

The architecture file was reduced by removing duplicated implementation and test descriptions while retaining unresolved constraints and judgment. The preceding commit adds executable checks before this change. This is a mechanical prune, not a blinded retention result. UTF-8 byte lengths: 10077 → 7686. Source guard coverage is deliberately limited; further prose removals require the remaining audit and evaluation.

## Phase 2: scope correction and executable candidate review

Before any trial, mixed guides and archived developer handoffs were added to the text-under-test allowlist after heading/intro review. The inventory also includes tracked .txt evidence, notices and the dependency manifest without treating them as instructions. Revised counts: human-facing-or-historical: 68 files / 218024 bytes; agent-facing-or-mixed: 81 files / 577547 bytes. Earlier numbers above describe the first inventory, not this revision.

review-policy.json records file intent and specific source/test-backed claim groups. The claim extractor produces individually located candidate units for all inventoried text. Automatic candidate labels are not proof that every claim was semantically reviewed. A historical or public-facing record is not automatically disposable, and unverified candidates remain protected from pruning. The expanded A/B/C scope is pre-run only; the tasks, 18 trials, rubric, and prune threshold are unchanged.

## Phase 2: verified redundant art table and CI invariants

All 32 Markdown asset rows matched the machine manifest name/path/size exactly. GitHub blob reads of all 32 runtime PNG headers independently matched their recorded dimensions; source and texture paths existed in the baseline tree. The preceding enforcement commit adds CI validation of manifest uniqueness, source files, PNG headers/dimensions and event-sheet geometry. Removing the duplicate table reduces the Markdown from 3520 to 1237 bytes while preserving original/license and handoff notes.

The same enforcement commit prevents broad documentation globs from skipping source/test/resource validation and validates all manifest rule references eagerly. The subsequent ablation templates overlay these code changes identically on A/B/C. These are deterministic checks/changes, not agent trial results; native/Java/Python CI still needs a completed run.

## Verified candidate trees and local tooling tests

The actual repository tree objects for A/B/C were created through GitHub's Git data API and recursively compared by path, mode and blob SHA. All 2,160 blobs outside the text-under-test allowlist are identical; A contains 81 text files / 577,547 bytes, B contains 2 / 1,521 bytes, C contains 1 / 84 bytes. B/C differ only by AGENTS.md and docs/agent-domain.md. See frozen-trees.json. Local single-commit exports must reproduce these tree hashes exactly; the remote tree objects are not worker branches and expose no branch name to a worker.

The exact Git blobs of experiment.py (1c4fb52e8befd304267dfcf3bcbd701ac7753087) and test_context_experiment.py (7267599bdad048cbce571804a67a16c3c4bc37aa) were independently reconstructed in the chat's Python 3.13.5 environment and matched via git hash-object. All nine unit tests passed, including actual single-commit toy repositories, source-line extraction, threshold/tie handling and missing/leak rejection. This validates the tooling version at those blobs, not the model trials or the complete Minecraft build. Later changes are checked separately.

## Resuming the frozen experiment

- Re-exported the three frozen trees and all 18 planned slots from a clean
  checkout and independently reran the controller tests. None of these are
  model trials. The model score is still **0/18** and no arm has won.
- The evaluator now derives the task, baseline commit and tree from the private
  plan, before building. Automated results carry a private trial identity
  checked again when packaging and scoring; two repeats of the same task and
  arm cannot accidentally share one result. The judge still receives only
  anonymous files and probe outcomes. The rubric, arm contents, and threshold
  are unchanged.
- Review of named-model assembly confirmed that geometry tests did not go
  through resource loading. A focused JUnit test exercises actual resource
  pack priority, named-variant overlay, preservation of unspecified base
  fields, explicit empty groups, and fallback for malformed or oversized
  variants. It passed with mapped Minecraft/Forge and JUnit. This additional
  test is on the review branch, **not in the frozen worker trees**; no model
  assembly prose was pruned on its basis.
- The available cloud sandbox blocks syscall tracing of its own subprocesses.
  No trusted full file-injection trace or authenticated fresh worker-and-judge
  runner was verified. A clean Gradle cache could not download the wrapper
  in that environment. Use a separate instrumented Linux runner with a
  prepared dependency cache; normal chat sessions do not satisfy the evidence
  requirements.
- Current main has diverged from this baseline. Some mechanical rules about
  retired Mikage code and old VFX IDs no longer describe main. Keep the
  historical experiment frozen; port surviving contracts separately and
  revalidate them against main before integrating. The PR's previous Validation
  built and ran unit tests, but its native manual and tooltip checks did not
  pass; do not conflate that workflow with the green controller workflow.
