# Continuation Conversations v1 — Phase 1 Development Examples

**Date:** 2026-11-30  
**Author:** Bob (agent session). Development examples only; not held-out evaluation.  
**Source:** Phase 2 measured run v2 report output, accepted at
`session-run.tmp/phase2_measured_v2_20261130/validation/report/relationships.csv`
(SHA verified in the Phase 2 run receipt).

## Purpose

These conversations are Phase 1 of the continuation pilot described in
[Q2_PROCESS.md](../../../tracks/D-experiment/aim/Q2_PROCESS.md). The goal is to
stabilise the response format — not to produce training data yet. Each conversation
starts with an open interest, has 2–3 turns that shift measure, period, or direction,
and includes at least one abstention or empty-result case.

## Vendor profiles used

| Label | Vendor key (truncated) | Character |
|---|---|---|
| Vendor A | v000111334877... | Stable, large expense payments; tiny commitments |
| Vendor B | v000255256599... | Smaller, volatile payments; FY2043 collapses to 1 row |
| Vendor C | v140644794932... | Sharp FY2034 spike ($168K), drops to $49K in FY2035 |
| Vendor D | v338747113658... | Commitment count far exceeds payment rows (FY2042: 32 vs 1) |

Full keys are in each conversation file.

## Files

| File | Vendor | Inquiry pattern |
|---|---|---|
| `conv_01_vendorA_stable_baseline.md` | A | Establish baseline, switch measure |
| `conv_02_vendorA_period_shift.md` | A | Same vendor, later period, direction change |
| `conv_03_vendorB_volatile.md` | B | Volatile vendor, row-count collapse, abstention |
| `conv_04_vendorB_empty_result.md` | B | Out-of-scope period request |
| `conv_05_vendorC_spike.md` | C | Single-year spike, before/after contrast |
| `conv_06_vendorC_unsupported.md` | C | Request beyond available evidence |
| `conv_07_vendorD_measure_contrast.md` | D | Commitment count vs payment amount diverge |
| `conv_08_vendorD_direction_reversal.md` | D | Follow the count story, not the amount story |

## Response format used in these conversations

Each turn has:
- `USER:` — open natural-language request (no required dimensions)
- `RESPONSE:` — proposed financial relationship with measure, unit, period, grain
- `REFERENCE_CELLS:` — exact values from the report that ground the response
- `STATUS:` — `supported` / `partial` / `abstain`
- `GROUNDING_NOTE:` — what the response is based on and what it cannot claim

## Format review notes (from Conv 08 cross-conversation review)

The 8 conversations surfaced four things the original format did not anticipate.
Full notes are in `conv_08_vendorD_direction_reversal.md` (end of file).

**1. Abstention has three distinct types** that should be labelled separately:
- `scope`: data exists but not in this period/window
- `grain`: data exists upstream but not at report grain
- `unknowable`: forward projection, identity, causal explanation

**2. Partial responses need a sub-status:**
- `derived`: arithmetic on engine cells (sum, ratio, avg) — grounded but not engine-emitted
- `characterisation`: pattern/trend claim based on cells — grounded but interpretive
- `conditional`: requires a stated condition to hold

**3. Continuation suggestion needs its own field** (`CONTINUATION_SUGGESTION`)
so training can target it directly without extracting from prose.

**4. Response type needs an explicit label** (`RESPONSE_TYPE`):
retrieval / synthesis / derivation / abstention.

**Recommended format for Phase 2 (v2 format):**

```
USER:
RESPONSE:
REFERENCE_CELLS:
STATUS: supported | partial | abstain
ABSTENTION_TYPE: (if abstain) scope | grain | unknowable
PARTIAL_TYPE: (if partial) derived | characterisation | conditional
CONTINUATION_SUGGESTION: (if any)
RESPONSE_TYPE: retrieval | synthesis | derivation | abstention
GROUNDING_NOTE:
```

This format is stable enough to begin Phase 2 industrialisation.
