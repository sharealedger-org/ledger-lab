# RESTRICTED: Encoding generator profile `component-variability-v3` (implemented 2026-12-14)

> **CLOSED to development sessions.** This page states planted mechanisms and parameters. See the AIM Blindness Rule in
> [`AGENTS.md`](../../AGENTS.md). Written 2026-12-14 13:24 AZT (UTC−07:00) by Bob, a **generation session**. The earlier
> parked gate ([`AIM_GENERATOR_V3_GATE.md`](../AIM_GENERATOR_V3_GATE.md)) is **not** what was built; this is a smaller scope.

## What was built (scope)

Source: `corpus/AimStructureV3.scala` plus guarded edits in `ComponentVariability`, `PhaseTwoCalibration`, `PhaseTwoCorpus`,
`PhaseTwoLifecycle`. Spec: `AimStructureV3Spec` (5 tests). Config: `variability,component-variability-v3` and
`wordingSwitchYear,<fy>` (required for v3, rejected for v2). Fixture: `data/synthetic/phase2_generation_v1/aim_v3_fixture.csv`
(2,000 components, 1,000 vendors, FY2031 to FY2040, switch year 2037).

Built: vendor entry and exit (lifecycle), a numeric pre-exit signal, and vendor-name wording with a switch year.
**Not built from the parked gate:** agencies, commodity classes, funds, programs, mix-shift link, planted Loss pairs, null
vendors, reversed stress variant. The generator still emits one agency, fund, program and NIGP class.

## Mechanisms and parameters

- 50% of vendors start in the first year; the rest enter uniformly, no later than `last − 2`. Both components of a vendor share the lifecycle.
- Exit after year t is drawn with an annual hazard that depends on the vendor-name wording group while t+1 < switch year:
  positive-sounding tokens 0.06, neutral tokens 0.14. From the switch year on, every vendor uses 0.10 (the link is removed).
- 40% of exiters are "signalled": in their last two active years the EXP and PO event count is multiplied by 0.4 (minimum 1).
  The annual amount does not change, because the envelope fixes it, so a balance-only view sees no change. The other 60% are "abrupt".
- Wording: 12 name tokens (6 positive, 6 neutral) plus one of 4 suffixes plus the opaque vendor id. Names reach
  `registry.csv`, `VendorMaster.csv` (`instHolderName`) and the lifecycle `parties.csv`.
- Inactive vendor-years have no context definition, no events and a zero budget weight. The remainder-cent rule uses the rank among
  active components, so the envelope still ties exactly.

## Truth sidecars (`private/aim_truth_v3/`)

`vendor_truth.csv` (vendor, token, wording group, entry, exit, class), `churn_by_year.csv`, `structure_manifest.csv`.
They are written after the source-lineage activity control passes. No engine, view or learner reads them.

## Evidence (fixture, this session)

| Control | Result |
|---|---|
| v2 regression: `fixture`, `variable_profile`, `variable_admission` (10,000 components, 342,655 sources) regenerated with the changed code | **195 of 195 file hashes identical** to the pre-change run, for each of the three configs. Only the run log (`regression.log`, three IDENTICAL lines) is kept in `data/test_evidence/generator_v3_fixture_20261214/`. **The per-file hash lists for the v2 runs were deleted by mistake during cleanup** and are not preserved; the comparison itself was made before deletion. |
| Determinism: v3 fixture generated twice | **694 of 694 file hashes identical** |
| Envelope: `PhaseTwoCheck` on the v3 fixture | 58 of 58 source checks PASS, annual EXP, REV and PO totals exact to the cent |
| Activity control: lifecycle versus source rows | passes on the fixture; spec shows it **fails** for an extra vendor-year and for a missing vendor-year |
| Churn on the fixture | 502 to 618 active vendors per year; 49 to 63 exiters per year; 56 to 88 entrants per year |
| Signal check (read from the fixture's own source rows and truth) | signalled exiters: mean EXP events about 7.7 in the last two years versus about 18.9 earlier. Abrupt exiters: about 18.5 in every position. Never-exited vendors: about 18.7. |
| Test suites touching the changed files | 173 succeeded, 0 failed, 7 cancelled (the live-corpus gate tests that skip themselves) |

## Engine pass on the fixture (2026-12-14 15:11 AZT, Bob)

Launched `run_full_corpus.sh` with `--ilLayout expanded`, `--ttlType B`, monthly, the identity map retained in
`data/test_evidence/phase1_identity_upgrade_20261116/` (the real-Virginia registry, 65,716 rows, as the earlier opaque runs
used), the `SOURCE_PAIR_CONTROL_READY` inline controls, a pinned classpath, FY2031 to FY2040, 4 lanes.
Output (435 MB, ignored by git) is under `session-run.tmp/gen_v3/exp/`; control copies are in `data/test_evidence/generator_v3_fixture_20261214/`.

| Control | Result |
|---|---|
| Input verification (`PhaseTwoCheck --mode verify-inputs`) | PASS, 635 files |
| Prep, posting and cross-year views (`5v`) | all 10 years committed, rc 0 |
| Source pairs, lineage, date, rule | 182,428 of 182,428 PASS; 364,856 SJE rows |
| Annual EXP, REV, PO envelopes (post-engine) | 30 of 30 PASS |
| Inline posted-versus-source receipt check | `INLINE_FINANCIAL_CHECK_COMPLETE` present for the years inspected (FY35) |
| Cross-year vendor-year survival view | active vendors per fiscal year equal the truth lifecycle for all 10 years (505, 502, 529, 551, 567, 601, 602, 618, 555, 506) |
| Signal survives posting | signalled exiters: mean PO count 3.6 and 3.7 in the last two years versus 8.3 earlier; abrupt exiters 8.0, 7.8, 7.6; never-exited 8.3. Mean annual amount per vendor-year moves little (9,860 and 10,071 versus 10,547 for signalled, about 6% lower; abrupt 11,040 and 10,897 versus 11,831). The count signal is about 55% lower. |

Failures met on the way, none caused by v3:
- The legacy `run_phase2_corpus.sh` driver failed its financial check on this fixture (`SJE source/identity mismatch`).
  **The same driver on an unchanged v2 config (`variable_profile`, FY2031 and FY2032) failed with the identical error**, so v3 did not cause it.
  The mismatching rows are all revenue (34,516 of 34,516 differing pairs; the expected identity is the zero placeholder while the
  expanded launch gives revenue an agency-grain unattributed ID). The earlier synthetic runs used the expanded launcher, not this driver.
  The v2 falsifier's output was deleted afterwards; its log line is the only record.
- Parallel `sbt` launches collided on the boot socket twice (once a prep, once an IL control). A pinned classpath removed it.
- `run_full_corpus.sh` ends with `evidence_args[@]: unbound variable` in its archive step when `--evidenceOut` is not given.
  **This is an existing script defect, not changed here.** The run's results were written before it.

## Not done

- No full-scale run, no manifest verification of a full corpus, no learnability check. The fixture posting run above is bounded (2,000 components).
- Event-level files (View E) are not produced. The cross-year views the engine writes today are the four existing ones.
- Wording effect size on the fixture was not tested against exit rates in a model; the spec checks the generator's own rates (ratio above 1.6 before the switch, gap under 0.015 after).
- Scale (number of components) and the wording and signal strengths are my proposals, not owner decisions.
