# Architecture Gate Declaration: IL Reconciliation Produced by Posting

**Declared:** 2026-12-03 07:33:55 AZT (UTC−07:00)
**Author:** Bob (agent session), from owner direction in the same session
**Gate required by:** `docs/AGENTIC_ARCHITECTURE_GATES.md` §1
**Status:** DECLARATION + PLAN (§10). No Scala or script has been changed. Implementation waits
for run `20261203_035700` to finish (its jobs use the compiled jar and re-read `scripts/`).
**Owner decisions 2026-12-03:** (a) posting writes failing-key files only, never a full key file;
(b) reporting may produce a full key file when a report needs it; (c) all other points in this
document agreed. Reporting without SJEs (§7.3) is still open and is discussed separately.

---

## 1. Research Question and Owner Rule

Elapsed-time review of run `20261203_035700` found that 55% of prep/chain slot time
(360 of 651 slot-minutes) is a Bash/awk evidence tail that re-scans the whole
`SortedJEFY<yy>merged.csv` to compute one floating-point `sje_balance`. See
`SESSION_HANDOFF.md` entry 2026-12-03 07:22:41 AZT.

Owner rules recorded this session:

1. The Instrument Ledger (IL) is the duplicate file. Reconciliation is therefore owned by the
   process that **produces** the IL, and it is a by-product of that process's existing ordered
   read, not a further pass.
2. The posted IL is piped back into CKB as an input alongside the SJEs, so a reconciliation
   view sees both and proves they agree.
3. Reporting uses the **same** reconciliation code when, and only when, it reads the SJEs.
   Where reporting does not read the SJEs there is nothing to reconcile and no check runs there.

## 2. Workload Declaration

| Field | Value |
|---|---|
| Logical owner | 03 instrument ledger (producer). 02 foundation holds the shared class. |
| Physical CKB process | `post.apply` match-merge loop, `02-foundation/.../ledger/post.scala` lines 271–330 (journal stream A, prior-LDGR stream B, new-LDGR output) |
| Input partitions | A = `SortedJEFY<yy>merged.csv`; B = existing `LDGR20<yy>.csv` if present (annual IL opening), else empty (monthly IL) |
| Sort order | Existing 15-field common key (IPID + 14 dimensions); identical to `ReportingSupport.reportingKey`. No new sort. |
| Pass boundary | None added. Accumulation happens inside the existing loop. |
| Reconciliation grain | One reconciliation per posting key per year: `movement` (sum of matched SJE amounts), `opening` (prior LDGR amount, 0 if none), `balance` (amount written), `delta = balance − opening − movement` |

## 3. Shared Class

One Scala class in `ledger` package, e.g. `KeyReconciliation`, holding the `Bucket` arithmetic
now inlined in `ReportingPass.closeVendor()` (lines 206–213) and its status rule
(`delta == 0 && balances > 0 && (movements > 0 || openings > 0)`). Posting and reporting both
call it. Output columns keep the existing `reconciliation.csv` names:
`basis, movement, opening, balance, delta, status, movement_rows, balance_rows`.

`BigDecimal` throughout. No floating point.

## 4. Outputs

| Output | Content | Consumer |
|---|---|---|
| `metrics/reconciliation_results.csv` rows `sje_balance` and `ledger_balance` | Exact `BigDecimal` file-wide totals taken from the same accumulators (sum of all SJE amounts; sum of all LDGR amounts written). Existing schema, existing check IDs. | `write_canonical_evidence.sh` (ingest, no awk), `validate_corpus_run.sh` line 29 (requires both IDs) |
| New check `il_key_reconciliation` | keys checked, keys failed, sum of absolute deltas, movement rows, ledger rows, SHA-256 of the LDGR file | same |
| `metrics/il_reconciliation_failures.csv` | **Failing keys only**, same columns as `reconciliation.csv`. Header-only when there are no failures. Always written, so absence means the check did not run. | operator / 99 report |

**Decided (owner):** posting never writes a full per-key file. Zero failures plus a keys-checked
count proves the same thing at no storage cost (reporting's `reconciliation.csv` is 2.36 GB for
the corpus; the LDGR alone is 114 MB for FY03). Reporting produces the full per-key file only
when a report needs it, through the existing `reconciliation.csv` path.

## 5. Behaviour on Failure

Any key with non-zero delta makes `post` exit non-zero. `run_pipeline.sh` commits an attempt
only on rc 0 (`commit_attempt` trap, lines 945), so a failed reconciliation never publishes an
IL. No silent downgrade to a warning.

## 6. What Changes and What Does Not

Changes:
- `post.scala`: separate movement accumulator beside `ldgrAmtAccum` (which starts from the
  opening amount), emitted through the existing `post.Observer`/control path.
- `write_canonical_evidence.sh` lines 456–476: replace the two `awk` sums with ingest of the
  rows posting emitted. Remove the prep-run duplicate (same hard-linked file).
- `ReportingPass.closeVendor()`: call the shared class; behaviour and output unchanged.

Does not change: any amount, account, period, instrument ID, sort contract, LDGR schema or
row count, SJE content, GL/permutation steps, or the unchanged-baseline fixture's controls.

## 7. Limits Stated Up Front

1. **A check made inside posting is a self-check.** It proves the match-merge arithmetic
   (including the `swapBal` / `saveBalAmtAccum` journal-only-key path, the likeliest place for a
   bug). It does not prove independence from the posting loop. The independent proof is the
   read-back of the finished LDGR with the SJEs that reporting does today. That read-back is
   retained in reporting whenever reporting reads SJEs.
2. **Amount parsing:** `post.safeBD` coerces an unparseable amount to 0 on the SJE side. Both
   the movement accumulator and the posted balance see the same 0, so the reconciliation
   passes. Count of coerced rows should be emitted as its own control.
3. **Reporting without SJEs** is a separate gate. `ReportingPass.scala:88` currently requires
   SJEs. Event and contract are not in the LDGR key, so features that need them still need a
   posted event-level sidecar (option A) or a changed LDGR grain (option B). Not decided here.
   This declaration holds under either outcome.
   **Update 2026-12-03 08:42 AZT:** superseded in direction by [PHASE2_PLAN.md](PHASE2_PLAN.md).
   The owner chose to change the IL model (anchor tuple, wider measure set) before measuring new
   cost curves, so steps 3–4 below must be built against the new record, not the single amount.
   Steps 1–2 (shared class, reporting calls it) do not depend on the schema and stand. Sidecar
   option A is no longer favoured; the IL itself carries the measures.

## 8. Validation Sequence (AGENTIC_ARCHITECTURE_GATES.md §4)

1. Compile the touched project (separate build tree; not while the live run uses the jar).
2. Run the unchanged baseline fixture; its controls must be unchanged.
3. **Falsifier, cheapest first:** a focused test that corrupts one LDGR amount, and one that
   drops one SJE, must each produce a FAIL and a non-zero exit. A test with a journal-only key
   that is flushed through `swapBal` must PASS. Include annual (opening present) and monthly
   (no opening) cases.
4. Equivalence: new `sje_balance` / `ledger_balance` agree with the old awk values to the
   cent on the fixture and on one retained full year (awk values carry `-0.00` float noise;
   compare after rounding).
5. Run the named workload through `run_full_corpus.sh`; confirm `reconciliation_results.csv`
   carries the new rows and `validate_corpus_run.sh` passes.
6. Compare slot-minutes per job and corpus wall clock against run `20261203_035700` on the
   same configuration. Until measured, the saving is a hypothesis (estimate: removal of the
   ~55% tail, not verified).
7. Independent architecture review before calling the slice complete.

## 9. Scope Boundaries

Scala for the accumulation and shared class. Bash only ingests Scala-emitted rows and
passes them through. No Python. No financial arithmetic remains in `write_canonical_evidence.sh`
for this control.

## 10. Implementation Plan

Written 2026-12-03 07:37:27 AZT. Order is by dependency. Steps 1–4 are Scala and tests and can be
developed in a **separate build tree** (not `02-foundation/va_pipeline/target`, which the live
run's jobs execute from). Steps 5–7 touch `scripts/` and wait for the live run to finish.

**Critical path / elapsed-time review (AGENTS.md):** the target is the ~360 slot-minutes of awk
tail in prep+chain. Nothing in this plan adds a pass; the accumulators ride the existing posting
loop. Steps 1–3 are serial (same file). Steps 5 and 6 are independent of each other once step 4
passes and can be done together. Step 7 (the measured run) is the only one that needs the full
machine.

| # | Step | Files | Done when |
|---|---|---|---|
| 0 | **Wait.** Do not edit `scripts/` or rebuild `target/` until `corpus_end_ok` is in `corpus_wallclock_20261203_035700.csv`. Work in a copy/worktree for steps 1–4. | n/a | run finished |
| 1 | **Shared class `KeyReconciliation`** (Scala, `ledger` package). Holds movement/opening/balance as `BigDecimal`, `delta`, the status rule lifted unchanged from `ReportingPass.scala` lines 206–213, and a writer for the failing-key schema. | new `.../ledger/KeyReconciliation.scala` | compiles; unit test reproduces the existing rule table (pass / fail / no-balance / opening-only) |
| 2 | **Reporting calls the class.** `ReportingPass.closeVendor()` uses it. Output bytes of `reconciliation.csv` and the `failed` count must be identical to before. | `ReportingPass.scala` | existing `ReportingPassSpec` passes; `reconciliation.csv` hash identical on fixture before/after |
| 3 | **Posting accumulates.** In `post.scala`, add a movement accumulator beside `ldgrAmtAccum`, with its own opening capture, so the `swapBal`/`saveBalAmtAccum` journal-only-key path (lines 294–302, 363–368) cannot corrupt it. At each `writeBal()` hand one key to `KeyReconciliation`. Track file-wide SJE and LDGR totals and a count of `safeBD` coerced rows. At end: write `il_reconciliation_failures.csv`, emit a `RESULT step=3 ... il_keys_checked= il_keys_failed= sje_total= ldgr_total= coerced_amounts=` line, `require(failed==0)`. Posting never writes a full key file. | `post.scala` (+ extend `post.Observer` only if needed) | falsifier tests below pass; baseline fixture controls unchanged |
| 4 | **Falsifier tests** (write before step 3's final form, run cheapest first). Corrupt one LDGR amount, expect FAIL and non-zero exit. Drop one SJE, expect FAIL. Journal-only key that flushes through `swapBal`, expect PASS. Monthly (no opening) and annual (opening present). One row with an unparseable amount, expect `coerced_amounts=1` and still a deliberate, documented outcome. | new `PostReconciliationSpec.scala` | all pass; each corruption case demonstrably fails |
| 5 | **Evidence ingest (Bash, pass-through only).** Replace the two `awk` sums at `write_canonical_evidence.sh` lines 456–476 with values parsed from the step-3 `RESULT` line, using the existing `result_value` helper. Keep check IDs `sje_balance` and `ledger_balance`. Add `il_key_reconciliation`. Prep today also runs the awk (it fires whenever the merged SJE file exists; both run IDs appear in `reconciliation_results.csv`). After this change prep runs no posting, so it emits no `sje_balance`/`ledger_balance` rows and pays no tail; the chain run emits both rows itself from its posting step, which is what `validate_corpus_run.sh` requires. Missing RESULT field means the check row is **absent** (and `validate_corpus_run.sh` fails), never defaulted to PASS. | `write_canonical_evidence.sh` | on a fixture run, `reconciliation_results.csv` has the three rows; removing the RESULT line makes `validate_corpus_run.sh` fail |
| 6 | **Validator.** Require `il_key_reconciliation` and that `il_reconciliation_failures.csv` exists and is header-only. | `validate_corpus_run.sh` | passes on good fixture, fails on a seeded failure |
| 7 | **Equivalence + measured run.** (a) New `sje_balance`/`ledger_balance` equal the old awk values to the cent on the fixture and on one retained full year (compare rounded; awk shows `-0.00` float noise). (b) Run `run_full_corpus.sh` with the same config as `20261203_035700` (`--ttlType B --lanes 4 --reportWorkers 4`). Record per-job slot-minutes from `admission_*/events`, corpus wall clock, and unchanged GL/permutation/ledger controls. Labelled as a measured comparison only if config, input snapshot and git state match; otherwise a hypothesis check. | no code | slot-min per chain/prep job compared; saving reported as measured, with the tail that remains stated |
| 8 | **Records.** Update `VERIFICATION_AUDIT_REGISTER.md` (status stays `partially_verified` until step 7), track `STATUS.md`, `SESSION_HANDOFF.md`, `GENEVAERS_CAPABILITY_GAP_REGISTER.md` only if a target-runtime gap appears (none identified). | docs | each links to evidence paths |

**Risks to watch**
- The movement accumulator must be reset and captured independently of `ldgrAmtAccum`, which
  starts from the opening amount. A shared variable is the most likely defect.
- Step 5 must fail closed. A defaulted PASS would recreate the weakness being removed.
- Step 2 must not change reporting output. If the hash differs, stop before step 3.
- Posting totals run in `BigDecimal`; do not format through `Double`.

**Not in this plan:** reporting without SJEs (§7.3), pass fusion of steps 3/20/21, the
host memory-pressure question, and any change to LDGR grain. Each needs its own gate.
