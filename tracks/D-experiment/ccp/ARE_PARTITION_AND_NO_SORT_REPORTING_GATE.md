# Architecture Gate Declaration: ARE Partition and No-Sort Reporting

**Declared:** 2026-12-04
**Author:** Bob (agent session)
**Gate required by:** `docs/AGENTIC_ARCHITECTURE_GATES.md` §1
**Status:** declared, **pending owner review; no code may rely on it yet** (plan step S0b)
**Plan:** `docs/implementation_plans/CORPUS_IDENTITY_AND_PARTITION_PLAN_2026-12-04.md` §3.3, §3.4, §6
**Gap register:** GERS-005 "Revision 2026-12-04" in `docs/GENEVAERS_CAPABILITY_GAP_REGISTER.md`
**Depends on:** `TYPED_INSTRUMENT_SCHEMA_GATE.md` Amendment 1 (opaque IDs) — the partition function is valid only after it.

---

## 1. Research question and capability

Can posting and reporting both run per partition, with the partition set once by the ARE and never recomputed, so that
elapsed time is bounded by the largest partition and reporting needs no sort of posted files and no cut-point
barrier? The capability measured is partitioned ARE posting plus per-partition extract with reduce as the sort exit.

## 2. Logical owner and process topology

| Item | Declaration |
|---|---|
| Logical owner | 01 TTL (writes partitions), 03 posting, 05 reporting extract/reduce |
| Partition identity | domain first, then equal-width ranges over the 36-digit opaque ID inside each domain |
| Domains now | **payment, PO (commitment), revenue**, plus **payroll** once the payroll TTL exists. Payment/PO/revenue/payroll each have their own TTL output, source value, nominal accounts and posting. No file is reused from the old merged path. |
| Range boundaries and N | declared once in ARE configuration; measured in S5 before fixing; payroll may need no key partitioning (unmeasured) |
| Posting | worker *k* posts partition *k* |
| Extract | worker *k* reads partition *k* of every year, sequentially, in full; it summarizes while reading |
| Sort | only the extracted summary records are sorted, together across partitions |
| Reduce | the sort exit; the only reshuffle, for aggregates that span partitions |
| Physical pass boundaries | TTL sort (existing), extract-record sort (new, bounded by summaries), none for posted files |

## 3. Why no reporting sort of posted files (evidence and limits)

`reportingKey` (vendor + columns 9–22) equals the posting key `SortedJE.sortspec` and `post.scala jrnlKey`. The full FY05
SJE file (11,277,546 rows, run `20261204_072521`, `--ttlType B`) passes `sort -s -c` on it, rc=0. **Limits:** one year;
LDGR order was checked on a 500,000-row sample only; an extract run on posting output without the sort has **not** been
done. This gate requires that run (§6, check 4) before the old path is deleted.

## 4. Record contracts

- **SJE in/out:** the existing 39-field SJE/Universal Journal contract. No new fields.
- **Ledger:** carries no source field. `transSourceSystemID` is not in the 15-field posting key or `ldgrKey`
  (`post.scala` lines 38, 55). This is safe only because no ledger partition mixes sources; the partition split above
  makes that true by construction, and §6 check 2 tests it.
- **Offsets:** each partition carries its own `0000` offset lines; partitions are posted separately, so offsets from
  different sources cannot meet on one ledger key. Earlier overlap check: 354 PO keys, 4,085 payment keys, 0 overlap.
- **LDGR:** an ordered concatenation of partitions. Valid because equal-width ranges over uniformly distributed opaque
  IDs keep key order across partition boundaries.

## 5. Materialization profiles

| Profile | Behavior |
|---|---|
| `derive-report` | per-partition extract, sort of extracts, reduce; posted partitions are not rewritten |
| `persist-sjes` | as above plus retained SJE partitions; the difference is bytes written and retained |

Both must show different row/byte counts or they are invalid evidence (`AGENTIC_ARCHITECTURE_GATES.md` §2.8).

## 6. Controls and acceptance

1. Per-partition control totals sum to the unpartitioned run (amounts, row counts, debit = credit per jrnlID).
2. For each ledger partition, one source value only; the per-partition ledger totals tie to the old combined ledger
   (**unmeasured**; this is the S7 control). Whether the 2,064 FY05 PO rows reached the old ledger is **not established**.
3. LDGR concatenation is globally ordered on `ldgrKey` for a full year, not a sample.
4. FY05 reporting outputs from the new path equal the single-pass serial `5v`/`5r` output on the same input, with no
   `ranges` events. (Changed 2026-12-04: the old `ranges` path is gone, so it can no longer be the comparison.)
5. **Done 2026-12-04 by owner instruction ("delete the ranges path immediately; we are starting fresh"), before
   checks 1–4, overriding this gate's earlier "only after" rule.** Removed: `ReportingRanges`, `RangedInput`,
   `ReportingRowIndex` (`.rowindex`), `ReportingOrigins` (`.origin`), `ReportingParentManifest`,
   `ReportingPartitionCombine`, the `ReportingSort` worker mode, the `--workers`/`--preparedSortPaths` branch of
   `run_reporting.sh`, the `report-sort` worker and `--reportWorkers/--reportSortWidth` of `run_full_corpus.sh`, and
   the ranges/sort cells of both dashboards. Consequence: until S7/S8 land, the corpus reporting path is serial. Where
   `.origin` gave provenance, use the input file's own physical row number.
6. Balance measured, not assumed: volume per opaque ID, largest group share, spread over N (S5). Per-agency
   unattributed IDs are the likeliest hot keys.

## 7. Elapsed-time review (AGENTS.md)

- **Critical path:** TTL per partition → posting per partition → extract per partition → extract sort → reduce.
- **What starts early:** after S7, each year's extract starts when that year's partition commits. The only global
  barrier is the cross-year, cross-vendor reduce, which needs the whole sorted extract set.
- **Serialization justified by:** annual-granularity ledger carry-forward (opening balance) forces year order only
  for annual IL; monthly IL posts years independently.
- **Resources:** worker count against shared CPU, memory and spill under job admission; shared storage checked for skew
  before N is chosen. Speedups are hypotheses until measured on comparable wall-clock.

## 8. Metrics

Per partition: rows, bytes, posting wall/CPU/RSS, extract wall/CPU/RSS, spill chunks, partial rows. Record stage
overlap and process boundaries in the run manifest; keep orchestration, compute, sort, storage and reconciliation
separately identifiable.

## 9. What this does NOT do

Changes no amount, account, rule or period. Does not move financial logic into Bash (Bash dispatches compiled Scala
workers and checks exit codes). Does not decide row-level routing; routing is by file, row routing is later. Does not
claim a speedup, and does not close GERS-005 until checks 1–6 pass.

### Choosing the lead entity and CKB break (owner principle, 2026-12-05)

Choose the lead entity and execution break from both the relationship grain
and the measured workload. An IPID-led layout works when each contract has
one owning IPID and the resulting groups fit the execution budget. A
contract break within that order bounds per-contract state. Independent
contract work can also relieve IPID skew if the reducer combines the
contract summaries by IPID under the applicable reconciliation contract.

When a contract has multiple participating instruments, consider a
contract-led layout. Keep one contract record and a dated participation
relation keyed by contract and participant IPID, with roles and effective
dates. The contract can then serve as the common break for all its
participants. Keep participant-level amounts at their declared grain.
Contract totals and participant projections need explicit attribution or
allocation rules so a join does not multiply amounts. Resolve party
attributes at extract through a bounded reference lookup or an ordered join.

This is a principle for evaluating future layouts. The next corpus
retains its current IPID-led, single-owner synthetic contract scope.
Measure group size and skew at both IPID and contract grain before changing
the execution boundary.

For an IPID-led join, stream the contract reference in IPID and contract
order and build the contract lookup for the active IPID only. See the
[break-scoped reference join](../../../docs/CKB_LAYER_EXECUTION_MODEL.md#pattern-3--sorted-merge-with-a-lookup-scoped-to-the-ckb-break).

## 10. Implementation order

S5 measure one year → S7 `--partitions N` and per-partition posting → S8 per-partition extract, sort of extracts, reduce
→ delete the `ranges` path → S9 one-year chain, then 14 years.
