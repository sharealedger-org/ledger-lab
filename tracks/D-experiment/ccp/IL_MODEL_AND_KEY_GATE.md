# Architecture Gate Declaration: IL Model, Key Comparison Rule, Hash on Write

**Declared:** 2026-12-03 09:38 AZT (UTC−07:00) (clock read 09:37:51 AZT during writing)
**Author:** Bob (agent session), from owner direction in the same session
**Gate required by:** `docs/AGENTIC_ARCHITECTURE_GATES.md` §1
**Status:** DECLARATION + PLAN. **No Scala, script or data file has been changed.** Implementation
waits for run `20261203_035700` to finish (`views_start` 08:40:43; no `corpus_end` yet at 09:37).
Companion documents: [PHASE2_PLAN.md](PHASE2_PLAN.md) (principles and order) and
[IL_RECONCILIATION_GATE.md](IL_RECONCILIATION_GATE.md) (reconciliation, which this gate supersedes in
direction for §7.3 and rebuilds against the new record).

Items are tagged **[owner]** (decided by the owner), **[measured]** (read from retained data, with limits)
or **[proposed]** (agent proposal, not yet accepted).

This gate declares three linked changes because they touch the same record and the same sort:
(A) the key comparison rule, (B) the IL model (key, measures, anchor, dated references),
(C) hash on write and reporting reading posting output.

---

## A. Key Comparison Rule

### A.1 Finding **[measured]**

The posting key is built by concatenating fields with no separator, in two places:

- the sort: `SortEngine.extractKey` appends the selected columns with no separator
  (`SortEngine.scala:137-148`), driven by `SortedJE.sortspec` (15 fields);
- the match-merge: `post.scala:140-155` (`testLdgrFullKey`) and `post.scala:221-236`
  (`testJrnlFullKey`) concatenate the same 15 fields and compare the strings.

**The sort comparator disagrees with tuple order.** In the retained FY09 merged SJE file
(`SortedJEFY09merged.csv`, run `20261203_062605_25899`) the first 1,000,000 rows are in order under the
glued key. Under a tuple comparison with a separator the order breaks at row 46,092, where a row with
nominal account `EXP304` precedes one with `EXP3` and identical earlier fields.

**The posted ledgers are not in tuple order either.** Checked over the 15-field key of the posted
`LDGR20<yy>.csv` of each year, with a byte-wise comparison under `LC_ALL=C`, rows 1 to n in file order:

| Year | LDGR keys | Adjacent pairs out of tuple order | Out of glued order | Adjacent glued collisions | Duplicate tuples |
|---|---|---|---|---|---|
| FY03 | 769,968 | 1,666 | 0 | 0 | 0 |
| FY04 | 751,427 | 1,887 | 0 | 0 | 0 |
| FY05 | 714,225 | 1,739 | 0 | 0 | 0 |
| FY06 | 1,201,394 | 1,651 | 0 | 0 | 0 |
| FY07 | 1,210,097 | 1,445 | 0 | 0 | 0 |
| FY08 | 1,248,806 | 1,148 | 0 | 0 | 0 |
| FY09 | 706,372 | 1,189 | 0 | 0 | 0 |
| FY10 | 1,259,919 | 1,426 | 0 | 0 | 0 |
| FY11 | 1,316,895 | 1,257 | 0 | 0 | 0 |
| FY12 | 1,328,259 | 1,049 | 0 | 0 | 0 |
| FY13 | 1,349,533 | 958 | 0 | 0 | 0 |
| FY14 | 1,360,879 | 1,143 | 0 | 0 | 0 |
| FY15 | 1,347,592 | 1,091 | 0 | 0 | 0 |
| FY16 | 1,366,146 | 1,159 | 0 | 0 | 0 |
| **All 14 years** | 15,931,512 | **18,808 (0.12% of keys)** | 0 | 0 | 0 |

Limits: the comparison is a bytewise comparison of the joined fields using an `awk` string compare, which
is a diagnostic, not the engine. "Adjacent glued collisions" only detects collisions between neighbouring
keys. No separator-free collision (two distinct tuples with one concatenation) was found in
those years, so that failure remains a risk on other data, not a finding.

**Consequence.** Every consumer that sorts or merges on the glued key is internally consistent, so
control totals do not change today. They are wrong only against a tuple order, which the reporting
sort uses (`ReportingSupport.reportingKey`, NUL separator). The reporting sort therefore rewrites every
movement and ledger file (`report_sort`, 16,485 slot-seconds, about 275 minutes, about 93 GB in run
`20261203_035700`).

### A.2 A second defect in the same engine **[measured from source, not run]**

`SortEngine.SortField` carries `typeCode` ("CH" or "NU") and `order` ("A" or "D"), and `loadSpec`
validates both. The comparison functions `extractKey`, `sortChunk` and the merge cursor read neither:
they compare the concatenated `keyStr` ascending always. A sortspec declaring a numeric field or a
descending field would be accepted and silently ignored. The code comment at `SortEngine.scala:34`
describes numeric comparison. All current sortspecs use `CH` and `A`, so no current output is wrong,
but the contract is not honoured. The new comparison rule fixes both defects together.

### A.3 Decided rule **[owner]**

> Keys are compared field by field in declared tuple order. A field comparison uses the declared type
> and order. A row's key is never a concatenated string.

The owner describes the no-separator construction as an uninformed coding choice carried over from the
original Universal Ledger, so the rule is to do the correct thing and not to preserve the glued order.

### A.4 Users of the glued key (inventory) **[measured from source]**

| User | File and line | Role |
|---|---|---|
| `SortEngine.extractKey`, `sortChunk`, `MergeCursor` | `SortEngine.scala:137-182` | Defines the glued comparison |
| `SortedJE.sortspec` (15 fields), `POSortedJE.sortspec` (3 fields: IPID, period, trans date), `LDGR.sortspec` (2 fields: IPID, period), `VendorMaster`, `VendorUpdate` | `02-foundation/sort_specs/` | Declare the field lists |
| `standardizeAndSort` step 2 | `standardizeAndSort.scala:237-606` | Sorts SJEs |
| `LedgerApp.runMerge` (step 2m) | `LedgerApp.scala:314-384` | Merges payment and PO files into `SortedJEFY<yy>merged.csv` |
| `post.apply` match-merge | `post.scala:140,221,274-310` | Compares journal key against prior ledger key |
| `CKBViews` | `CKBViews.scala:291-296` | Requires input sorted by `SortedJE.sortspec` |
| `arrangementReclass` | `arrangementReclass.scala:445-449` | Sorts reclass SJEs |
| `PhaseTwoBaselineNormalize`, `PhaseOneIdentityUpgrade` | `corpus/` | Build a hex key from `extractKey` |
| `ReportingSupport.reportingKey` | `ReportingSupport.scala:44-49` | The one tuple key, NUL separated |
| `ReportingSort` | `corpus/ReportingSort.scala` | Re-sorts by the tuple key |
| `run_phase2_derived_baseline.sh`, `run_phase2_fused_*.sh` | `scripts/` | Pass the sortspec path |

The `LDGR.sortspec` lists only IPID and period, while the posted ledger is ordered by the 15-field key
(post writes in the journal key order). Which consumers rely on that sortspec was not traced.

### A.5 Falsifiers (cheapest first, before any edit)

1. On one retained year, sort the merged SJE file with a tuple comparator (separator or field-wise).
   Run the posting match-merge on it with a tuple key. Expect **identical control totals** (SJE sum,
   ledger sum, key count, row count) and ledger rows equal as a set to the current ledger.
2. The order difference must be confined to prefix cases (the `EXP304` against `EXP3` case). Count them
   and list the distinct field positions involved.
3. Confirm no consumer of `LDGR` or `SortedJE` output relies on the glued order other than
   `post.scala`, `CKBViews` and `LedgerApp.runMerge` (the inventory above).
4. Annual IL: the prior-year ledger is read as stream B, so the same key rule must be used when it is
   written and when it is read. Test one two-year chain.

### A.6 What the table does and does not show

The check completed for all 14 years (the script wrote `/tmp/keycheck.sh` and `/tmp/keycheck.out`;
FY03 to FY05 were produced by the same awk in an earlier call that timed out after those three years).
The posted ledgers are in glued order in every year, as they should be, since the glued key is what
posting sorts and merges by. About 0.12% of adjacent keys are out of tuple order. **Classified for FY09
only (1,189 inversions), with a forced string comparison:** all 1,189 are prefix cases at the first
differing field, where one value is a prefix of the other (for example `304` before `3`, `400` before
`40`, `270` before `27`). By position in the 15-field tuple (1 IPID, 2 ledger, 3 journal type, 4 book,
5 legal entity, 6 center, 7 project): position 5 has 545, position 6 has 2 and position 7 has 642. The
classification was not run for the other 13 years. A first attempt at this classification reported two
non-prefix cases; that was an awk defect (`split()` returns numeric-looking strings that compare as
numbers, so `0000` equalled `0`) and is superseded by the figures above. This is the amount the
reporting sort has to repair on the ledger side. It says nothing yet about the SJE side, where the
volume is about 24 times larger; only FY09's first 1,000,000 rows were examined there.

---

## B. IL Model

### B.1 Anchor and key **[owner]**

The owner confirmed that contract belongs in the key, below the assigned
opaque IPID and above commitment. The expanded tuple has 18 fields in this
order:

`IPID, Contract, Commitment, Event Type, Ledger, Journal Type, Book, Legal Entity, Center, Project, Product, Nominal Account, Alternate Account, Source Currency, Source Currency Type, Target Currency, Target Currency Type, Posting Period`.

Compare fields in tuple order. The lead IPID is the assigned party ID.
The model supports several commitments under a contract. Legacy VA rows
have a zero contract where no contract was supplied. The current synthetic
source profile supplies declared contract IDs. A contract-led, multiparty
layout is an option for a future workload under the partition gate.

### B.2 Placement rule **[owner]**

Every dimension is exactly one of: **key**, **determined by the key** (dated reference joined at read
time), or **absent**. Nothing is copied from a representative row. The existing `ldgrContractID` and
`ldgrCommitmentID` columns, copied from the first journal row of each key (`post.scala:376-378`), are
removed or replaced by key members. **[measured]** The commitment copy was wrong for 26% of keys
in a 400,000-row sample of the FY06 PO file (21,795 of 82,465 keys held more than one commitment); nothing reads it.

### B.3 Embedded IL measures **[accepted, decision D3]**

Per IL key, bucketed by direction (D/O) and sign. All exact (`BigDecimal`, integer counts) and mergeable.
Owner confirmed 2026-12-05 that the new IL embeds these measures before the
next full run. The bounded replay must verify group membership, exact
statistics, and opening versus movement separation.

| Group | Measures |
|---|---|
| Counts | `n`, `n_pos`, `n_neg`, `n_zero` |
| Sums | `sum`, `sum_pos`, `sum_neg` (absolute amount is `sum_pos − sum_neg`) |
| Extremes | `min`, `max` |
| Spread | `sum_sq` |
| Timing | `first_date`, `last_date` (source field to be named) |
| Balance | opening + movement, kept separate from movement so the annual opening never enters the measures |

Excluded: distinct counts (not mergeable), percentiles (need a sketch; separate decision).
Keep the zero count separate. The existing nonnegative reporting count is
`n_pos + n_zero`.

### B.4 Size effect **[measured on samples; full year unmeasured]**

Commitment in the key about doubled the key count in the 400,000-row FY06 PO sample (82,465 keys to
166,155). Event type added no keys in any sample. Today's FY09 ratio is 16,669,674 SJE rows to 706,372
ledger rows (about 23.6 to 1); with commitment keyed the ratio falls, by an amount only a full-year count
can give. The cost curves report the IL row and byte growth as the price of the key.

### B.5 Dated reference records **[proposed, decision D5]**

Vendor carries `instEffectDate`/`instEffectEndDate`; the contract dimension carries
`effective_from`/`effective_to`. Commitment and Event Type would each need dated records for class
and attributes. This gate names them; building them is Phase 3 together with the reclass views.
Reclass (reversal and repost of balances) is Phase 3 and is not designed here.

### B.6 Report-view declaration **[proposed, decision D4]**

For each CCP report, one of Recast (today's attributes over all history), Switch (history under the old
attribute, new rows under the new) or Reclass. Default for all Phase 2 reports: **Recast or Switch,
never Reclass**, so no IL rewrite is needed.

### B.7 Report set the key must serve **[proposed]**

Monthly reporting reads the IL and the dated references only, with **no SJE read**. Annual reporting
keeps reading SJEs. Views that need SJEs (vendor selection, `analysis_packets`, a reconciliation view)
live in the posting pass. This list is taken from `ReportingPass.scala:376-417`; `SyntheticReporting`
and the AIM views were not traced.

### B.8 Synthetic contracts **[owner suggestion, decision S1]**

Consider generating contracts, since every PO must have a contract. If each PO belongs to one contract,
contract is determined by commitment and adds no IL rows once commitment is keyed. This is a synthetic
generator change and needs its own gate (step 7 in the plan).

### B.9 Falsifiers

1. Full-year key-count tool (Scala, read-only, architecture gate declared first): per candidate key,
   distinct event types, commitments and contracts, and IL rows and bytes against today's LDGR.
2. Monthly reporting from the IL and dated references must be **byte-identical** to the current
   SJE-based reporting output on one retained year. Any difference means the key or measures are
   insufficient.
3. The unchanged-baseline fixture and the named new workload both pass the gates in
   `AGENTIC_ARCHITECTURE_GATES.md` §4.

---

## C. Hash on Write; Reporting Reads Posting Output

### C.1 Principle **[owner]**

The process that writes a file computes its content hash on the write path. A consumer confirms by
hashing what it reads, on its read path. Neither is a separate pass. The hash cost is reported under
reconciliation. If the GenevaERS write stage cannot produce a hash, record a gap in
`docs/GENEVAERS_CAPABILITY_GAP_REGISTER.md` and do not substitute a helper in a comparable cost curve.

### C.2 Current hash inventory **[measured from source]**

| Stage | Hash | Extra read? |
|---|---|---|
| `report_sort` | `source_sha256` on input read, `sorted_sha256` on output write | No (on the read and write paths) |
| `ranges` (`ReportingRanges`) | per-worker slice hashes and a full-file hash of the **sorted** file | **Yes: 97.1 GB, single-threaded, 1,090 s in run `20261202_082648`** |
| extract workers | slice hash checked as read (`RangedInput.hash`) | No |
| `combine` (`ReportingPartitionCombine.scala:62-70`) | re-reads the original source and re-hashes it | **Yes** |
| `write_canonical_evidence.sh` | `shasum -a 256` per output | **Yes**, serial Bash |

### C.3 Reporting reads the posting output **[owner]**

With A.3 in place, posting writes in the key order reporting needs, so the reporting sort is not
needed. The reporting sort rewrites 14 years of data: source and sorted hashes differ for every
`sort_manifest.csv` row examined (FY03, FY09, FY16), so this is a contract change and not a rename.
Retained: reporting-time key-range index (C.5).

### C.4 Lineage is not a reporting input **[owner]**

Tracing back to originating records is done by repeat scans, which are cheap and adequate for audit.
The `.origin` sidecar and the `require(origin.nonEmpty, ...)` check in `ReportingRanges` are not
needed on the reporting path.

### C.5 Key-range index is an output **[owner]**

A key range to byte offset (RBA) index is written by the process that writes the file in key order, as
an output, not as an input another process waits for. It is the start of a simple database access layer
for AIM, to find where source rows live. The existing `.rowindex` (`ReportingRowIndex`) samples one
vendor and offset every 1,000 rows, enough for vendor-range cuts, too coarse for one IL key.

### C.6 Elapsed-time review (AGENTS.md)

**Critical path today:** posting commit, then `report_sort` (serial per year, up to about 1,200 s for
one movement file), then a barrier on all years, then `manifest`, then `ranges` (single thread, 97.1 GB),
then extract workers. **What can start earlier:** with posting output in reporting order, a year's
reporting inputs are committed when its posting commits. Only the cross-year vendor range selection
needs all years, and only needs a sampled key index. The two serial stages that no longer sit on the path
are `report_sort` and the hash read in `ranges`. **These are hypotheses until a same-configuration run
measures them.** Shared resource to check first: disk read rate, observed about 100 MB/s during `ranges`.

---

## D. Work Plan (this gate)

| # | Step | Depends on | Done when |
|---|---|---|---|
| D1 | Run falsifiers A.5 in a separate build tree on one retained year | none | control totals unchanged; order differences confined to prefix cases |
| D2 | Replace the comparison rule in `SortEngine` (field by field, honouring type and order) and in `post.scala`, with a shared key comparator | D1 | unit tests for prefix cases and for numeric and descending fields |
| D3 | Full-year key-count tool | corpus run finished | IL rows and bytes per key choice, for one retained year |
| D4 | Posting writes the new record (key with contract, commitment and event type, measures) and its hash | D2, D3 | posting output parses by the existing consumers or a declared adapter |
| D5 | Rebuild the reconciliation gate steps 3 and 4 against the new record | D4 | corrupt-amount, dropped-SJE and journal-only-key tests pass |
| D6 | Reporting reads posting output; drop `report_sort`, the origin requirement and the `ranges` read; start extract per year | D2, D4 | monthly output byte-identical to current output |
| D7 | Synthetic regeneration (and contracts, if S1 accepted) | D4 | generation and assignment manifests verified and recorded in the launch receipt |
| D8 | New cost curves | D4 to D7 and AIM iteration | measured on the new baseline, not compared with earlier curves |

## E. Limits Stated Up Front

1. The order check in A.1 uses `awk` string comparison on a joined key. It is a diagnostic, not a run of
   the engine, and it was run over the posted ledgers, not over the SJE files (only FY09's first
   1,000,000 SJE rows and a 100,000-row prefix were examined).
2. No full-year IL key-count exists yet. All size statements in B.4 come from file-head samples.
3. The reporting path's reliance on `.rowindex` and `.origin` was read from source, not exercised
   against a changed input.
4. Not designed here: reclass views (Phase 3), triggers and backdating, the dashboard fix for the
   `ranges` cell, and the AIM key-range access layer.
