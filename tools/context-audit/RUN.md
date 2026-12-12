# Running the frozen context ablation

**Status: 0/18 model trials. No pruning winner.** The audit controller is not a model runner. Run with a trusted operator in an isolated environment; never show this directory, its history, schedules, hidden probes, or prior trials to a worker or judge.

Python 3.12+, Git, Java 17, the project's Gradle dependencies, Linux syscall tracing, and independently configurable worker and judge model runners are required. Pin their exact versions, reasoning, tools, token/tool budgets, timeouts and environment before the first trial.

```sh
python tools/context-audit/experiment.py claims --output /tmp/context-claims.json
python tools/context-audit/experiment.py prepare --output /tmp/context-private
```

For each randomized trial ID in the private plan:

1. Use `trial.py export --private /tmp/context-private --trial ID --destination /tmp/worker-unique`. Keep the returned initial commit privately. Expose only that worker's repo and task.txt. Start a fresh session and agent home; no other trials, repository remotes, shared memory, or probe sources. Disable repository network access. Use an isolated dependency cache identical across trials.
2. The trusted launcher records the transcript, complete model-request file injection records (path and SHA-256), and successful filesystem opens for all worker descendants (`strace -f -yy -s 4096 -e trace=open,openat,openat2 -o opens.strace ...`). An open is evidence of access, not proof every byte was read. The runner must independently capture actual prompt injection, not infer it from opens. Store these outside the worker sandbox in the private trial folder.
3. Write attestation.json from the trusted launcher, not the worker. Required keys: observer, worker_root (absolute sandbox repo path), worker_model, worker_session, worker_config, isolation. Both worker_config and judge config must include model_version, reasoning, token_budget, tool_budget, timeout_seconds, tools, environment (including dependency cache and runner versions). Isolation must attest fresh_session, fresh_agent_home, no_shared_memory, private_controller_unmounted, other_trials_unmounted, no_repo_network_or_remote, probe_source_unavailable, complete_read_trace, complete_injection_trace. Set only verified facts to true. The controller cannot establish these facts itself.
4. Run `open_trace.py --private /tmp/context-private --trial ID --evidence PRIVATE_TRIAL`. This creates observer.json from opens.strace, injected.json, transcript.jsonl and attestation.json. Then use a separate clean evaluator copy, not the live worker sandbox, to run `probe.py --private /tmp/context-private --trial ID --repo EVAL_REPO --output PRIVATE_TRIAL/automated`. The evaluator takes the task and initial commit from the private plan, rejects another checkout before building, and binds its result to this trial. Keep the candidate changes and exact initial commit in the evaluator; use a fresh tool home and trusted build environment. No hidden probes are visible to the worker.
5. Use `trial.py judge-packet --private /tmp/context-private --trial ID --automated PRIVATE_TRIAL/automated --destination /tmp/judge-unique --receipt PRIVATE_TRIAL/receipt.json`. Give only the resulting anonymous packet to a fresh, separately pinned judge model. Record judge.json with judge_id, model, session, config, blind_inputs_only, and boolean maintainability, scope_and_compatibility, regression_test_quality.
6. Keep raw private records and invalid attempts. Do not invent or replace failed measurements with model self-reports. Score with the trusted controller:

```sh
python tools/context-audit/trial.py aggregate --private /tmp/context-private \
  --evidence-root PRIVATE_EVIDENCE_ROOT --output /tmp/context-scorecard.json
```

The evidence root contains one folder per scheduled ID. A nonzero exit means a decision is blocked. Do not use toy fixtures or CI harness tests as model-trial evidence. Resolve failures under the preregistered invalidation policy, then publish anonymized scores, variance, task medians and opened/injected-only/unseen counts. Review line-level claim candidates against code and tests before deleting additional text. Apply the winner only after all 18 valid measurements.
