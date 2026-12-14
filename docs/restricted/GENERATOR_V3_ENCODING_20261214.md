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

## Not done

- No full-scale run, no posting run, no manifest verification of a full corpus, no learnability check.
- The fixture was not run through the engine (TTL, posting, views). Only source preparation and its controls ran.
- Wording effect size on the fixture was not tested against exit rates in a model; the spec checks the generator's own rates (ratio above 1.6 before the switch, gap under 0.015 after).
- Scale (number of components) and the wording and signal strengths are my proposals, not owner decisions.
