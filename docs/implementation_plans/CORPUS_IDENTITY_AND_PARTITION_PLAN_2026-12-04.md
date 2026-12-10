# Corpus identity, contracts, partition and no-sort reporting — plan

> **CLOSED to AIM development sessions (2026-12-10).** This document states generator design, planted mechanisms or truth-sidecar detail. See the AIM Blindness Rule in AGENTS.md. AIM1–5 are closed; read only if you are in a generation or investigation session.

**December 7 review.** Retain the staged design and decisions. S3 and later run evidence in the AIM and CCP status pages govern implementation claims.

**2026-12-04 10:50 AZT (UTC−07:00).** Author: Bob (agent), recording owner decisions of this session.
Status: **plan only. No code changed. Nothing in this file is implemented.** Each step needs its
`AGENTIC_ARCHITECTURE_GATES.md` entry before code. Companion records: GERS-005 "Revision 2026-12-04"
in `docs/GENEVAERS_CAPABILITY_GAP_REGISTER.md`; `TODO.md` top item; `SESSION_HANDOFF.md` top entry.

## 1. Decisions already made by the owner (this session)

1. **ARE partition is permanent.** Posting worker *k* and extract worker *k* read partition *k*. No cuts, no
   `ranges`, no byte-slice reads. Only the reduce step for aggregates spanning partitions reshuffles.
2. **No reporting sort of posted files.** Extract summarizes while reading; only extracted records are
   sorted; reduce is the sort exit. (Evidence: `reportingKey` equals the posting key; full FY05 SJE file
   passes `sort -s -c`. See gap register.)
3. **Balanced files wanted; the partition function itself is not important.** Zero-vendor skew is fixed at the
   source by reworking the synthetics.
4. **`spp` (synthetic payroll employees) is wanted for data diversity**, and connections to the real data are
   kept where they exist so AIM can use them later.
5. **Agency-level unattributed activity exists in the data and must be reflected in the corpus.**
6. **Contracts are built now, in the same pass as vendor identity.** Vouchers sit under vendors; a contract is
   keyed `vendor × voucher`.
7. **Individuals' names may be hashed into vendor IDs.**
8. **Opaque IDs as early as possible** (in TTL), **with a retained crosswalk** from the opaque ID back to the
   original data. **The originating ID or marker (for example `PR`) is carried as a field on the vendor
   record**, and the same holds for contracts. An engine can use these fields only if told what they mean.

## 2. Findings that drive the plan (measured; limits stated)

| # | Finding | Evidence | Limit |
|---|---|---|---|
| F1 | The stopped run never loaded the VendorMaster (relative path, 0 entries). | 11 `run2_prep_fy*.log` of `20261204_072521`, plus 14 logs in `prev_run2_before_20261203_035700`; reproduced on Apr 2005 with jar `345cae8` (0 vs 77,153 entries). | Earlier runs not checked. |
| F2 | With the master loaded, 66% of Apr 2005 expenditure events are still zero-ID (258,525 of 391,904; 47,961 distinct names; top 10 names = 41.7%, top 1000 = 64.5%). | Same-month TTL run, type E. | One month, expenditures only. Category split below uses my own keyword rules. |
| F3 | `typedFallbackInstId` classifies on `take(2)` of the surrogate `OBJ_OBJECT_KEY`, not the true 2-digit class. Only 8 of 470 keys have first-2 digits equal to the class. Keys 247 and 253 are class 11; keys 110–112 are class 14. | `data/aRefObjectCSV.txt`; `standardizeAndSort.scala:218–229, 1181`. | The PB/IT/CA/IS IDs sit on the wrong rows. |
| F4 | `typedFallbackInstId` and `typedFallbackRevInstId` use prefixes `PB IT CA IS RS` that encode type in the ID. `StablePartyIdentity.opaque` with a constant prefix is the declared contract. | `docs/PHASE_ONE_IDENTITY_UPGRADE_CONTRACT.md` ("neither component/year nor origin/label fields"). | Other prefixes (`e r b p`) exist in `PhaseTwoCorpus`/`TreasurySourceCase`; whether approved was not checked. |
| F5 | TTL emits literal master IDs, zero-padded to 10 digits (`loadVendorMaster`). 30% of master IDs start with `0`, 28% with `D`, 18% with `1`. `observedVendor` is used only in corpus-package preparers. | `standardizeAndSort.scala:877`; master first-digit counts. | Counts are vendors, not volume. |
| F6 | `spp`/`srp` are registered in `LedgerApp` but no script calls them, and `SyntheticPayrollPrep.isPayrollRow` matches only names that start with `PAYROLL`/`PAY ROLL`. | `grep` of `scripts/`; `SyntheticPayrollPrep.scala:80–85`. | Whether `spp` replaces or adds to the real payroll rows is **not established**. |
| F7 | `transContractID` (SJE col 1) is `"0"` everywhere and is not in the 15-field sort key. Reporting already reads `contract_id`. | `SortedJE.sortspec`; `ReportingPass.scala:91, 288`. | — |
| F8 | In Apr 2005, 211,161 vouchers cover 391,904 events; 3,783 vouchers span more than one vendor. | `Expenditures Apr 2005.csv`, sampled parse. | One month; parse by regex. |
| F9 | eVA procurement has a `Contract Number` column (90.2% populated in a 200,000-row 2018 sample), but eVA covers 2016–2027, the VA corpus FY2003–FY2016, and the crosswalk matches 1.1% of vendors (1,462 of 128,170). | `eva_procurement_2018.csv`; `data/eva_crosswalk_v1/eva_crosswalk.csv`. | Real eVA contracts cannot be attached to real VA payments. |

## 3. Design

### 3.1 Identity (applies to vendors, employees, payers, unattributed groups and contracts)

- **One ID shape:** `StablePartyIdentity.opaque(namespace, privateKey)` with the constant vendor prefix and
  36 decimal digits. No kind, year or origin inside the ID. This replaces the `PB/IT/CA/IS/RS` prefixes.
- **When:** assigned in TTL, as early as possible. Real vendors: master `instID` → `observedVendor`.
- **Crosswalk (retained):** per run, a sorted file `identity_crosswalk` with at least
  `opaque_id, origin_id, origin_kind, origin_source, namespace, identity_contract, rule`. Retained with the
  run evidence. It is the way back to the original data. It is **not** read by the engine.
- **Vendor record fields (visible to the engine only when its meaning is declared):** `origin_id` (original
  master ID, or the source marker such as `PR`), `origin_kind` (`master_vendor`, `payroll_batch`,
  `internal_transfer`, `agency_unattributed`, `synthetic_employee`, `name_derived`, …), and the effective
  dates. The vendor dimension (`instID,instHolderName,…`) gains these columns. A meaning declaration for each
  field is part of the gate; without it the engine treats the columns as opaque.
- **Contract record:** `vendor_id, contract_id (opaque), origin_marker (voucher/PO/batch reference),
  origin_kind, effective_from, effective_to`. Same crosswalk and declaration rules.
- **Unattributed:** one opaque ID per agency (key: `agency-unattributed|<agency>`), recorded with
  `origin_kind=agency_unattributed`. Per the corpus reporting principle 1 (`docs/VA_DATA_MODEL_CONTRACT.md`),
  reports show this as an explicit `unattributed`/`other` category so totals tie to the VA data.
  **Still to do:** `ReportingSupport.attributed` rejects only zero, `UNMATCHED_` and `999999999999`, so these IDs
  would count as vendors unless reporting reads `origin_kind` (declared meaning). That change needs its gate entry.
- **Name-derived vendors** (names missing from the master, including individuals): key =
  normalized name; ID stable across years. The name goes in the crosswalk and in `instHolderName` only if the
  owner confirms; the owner approved hashing names into IDs, not publishing them.

### 3.2 Source classification (what gets which identity)

Order of resolution in TTL, first match wins; every rule is recorded in the crosswalk `rule` column:
1. VendorMaster hit → real vendor (opaque of master ID).
2. Payroll-class rows → synthetic employees from `spp` (needs the widened payroll detection).
3. Internal/transfer/allocation descriptions → per-function, per-agency internal party (opaque of
   `function|agency`), using the **true** 2-digit object class (F3).
4. Name present and not in the master → name-derived vendor.
5. No identity (`Data Not Available`, bare dates, `Budget Transaction`) → agency unattributed.

Rough shares in Apr 2005 zero events (keyword rules, not validated): payroll-like 27.2%, internal-like 21.2%,
business-name-like 13.2%, other 38.3%. The "other" bucket was sampled by eye only: it is mostly individuals' names
and trade names with a small unattributed remainder. **Not sized.**

### 3.3 Partition

- **Function:** equal-width ranges over the opaque 36-digit ID. Because the IDs are uniformly distributed, ranges
  balance by vendor count, keep LDGR as an ordered concatenation of partitions, and need no hash step. This
  works only after the identity change; before it, literal IDs and mixed prefixes would cluster.
- **Declared once** in the ARE configuration (boundaries and N). Never recomputed per run.
- **Residual skew:** a single large ID lands in one partition. Volume per opaque ID is **not measured**; step S4
  measures it before N is fixed. Per-agency unattributed IDs are the likeliest hot keys.

### 3.4 Reporting

- Extract worker *k* reads partition *k* of every year's posting output, in full and sequentially.
- Extracts from all partitions are sorted together; reduce runs as the sort exit (cross-vendor reports).
- Removed 2026-12-04 (owner instruction, before equivalence checks): `ReportingRanges`, `vendor_ranges.csv`, `RangedInput`, the `.rowindex`
  and `.origin` sidecars, the per-year `report-sort` step, the global `ranges` barrier.
- Provenance: use the input file's own physical row number where `.origin` was used.

### 3.5 Contracts

- Key: `vendor × voucher` (expenditures), `vendor × batch` (payroll via `spp`), `vendor × source-period`
  (revenue). Opaque, deterministic, stable across years.
- Fills `transContractID` (SJE col 1). Not in the sort key, so no change to order or partition.
- Emits the `vendor_id,contract_id` dimension with effective dates and the origin marker.
- eVA is used only for the shape (lines per contract, type mix, amendment rate), not for IDs (F9).

## 4. Steps

| Step | Work | Language | Depends on | Acceptance check |
|---|---|---|---|---|
| S0 | **DRAFTED 2026-12-04 12:44 AZT; owner review pending (gates are not accepted until reviewed).** Gate entries: (a) `tracks/D-experiment/aim/TYPED_INSTRUMENT_SCHEMA_GATE.md` Amendment 1 (opaque IDs, crosswalk, record fields, meaning declarations); (b) `tracks/D-experiment/ccp/ARE_PARTITION_AND_NO_SORT_REPORTING_GATE.md`; (c) `tracks/D-experiment/aim/CONTRACT_DIMENSION_GATE.md`. The plan's reference to `docs/AGENTIC_ARCHITECTURE_GATES.md` is the rule; the gate entries live in the track gate files, as earlier gates do | docs | none | review gate |
| S1 | **DONE 2026-12-04 12:42 AZT (uncommitted).** Launch safety: absolute master path; fail the run if an explicit master is missing or has 0 entries; record entry count in the launch receipt | Bash orchestration plus one Scala check | none | a bad path stops the run (verified: missing file, header-only file, 0-entry master all stop; real master loads 77,153) |
| S2 | Fix the class bug: classify by true 2-digit class from the reference table | Scala | S0a | tests; amounts and row counts unchanged |
| S3 | Opaque IDs in TTL plus crosswalk output; vendor record fields | Scala | S0a, S2 | 1:1 and no collisions; GL byte-equal after inverse mapping on a bounded case (as in Phase 1) |
| S4a | Common aggregated-offset function (principle 2): one Scala function, marked offsets (generator, version, rule, offset aggregate) | Scala | S0, S3 | detail rows plus offsets reproduce the aggregate exactly; offsets trace through the crosswalk |
| S4 | Identity rules (§3.2): name-derived vendors, agency unattributed; use S4a for any detail added under an existing aggregate | Scala | S3, S4a | journals balance; totals tie to VA data with the `unattributed`/`other` category |
| S4p | **Payroll TTL (§6b):** a payroll-specific TTL reads the payments file and writes the payroll partition directly: employee lines plus the aggregated offset per batch, with the payroll source value. Replaces the separate `spp` generate-then-TTL path | Scala (new TTL step) plus one Bash call | S3, S4a | per batch: employee lines sum to the real batch amount; offset = −sum; payroll partition nets to zero; real GL batch row unchanged |
| S5 | Measure one year: volume per opaque ID, largest group share, spread over N | inspection | S1–S4 | selects N and boundaries |
| S6 | Contracts (§3.5) | Scala | S3, S0c | totals unchanged; contract dimension joins; sort order unchanged |
| S7 | ARE partitioning: `--partitions N`; per-partition posting | Scala plus Bash dispatch | S5, S0b | per-partition control totals equal unpartitioned run |
| S8 | Reporting: per-partition extract on posting output; cross-vendor sort of extracts; reduce as exit. (The `ranges` path was already deleted 2026-12-04, owner instruction; reporting is serial until this lands) | Scala plus Bash | S7 | FY05 outputs equal the serial single-pass output; no `ranges` events |
| S9 | One-year full chain, then all 14 years. Test streaming posting-to-reporting checksums on the next full corpus run | orchestration and Scala reconciliation | S1–S8; checksum producer and consumer wired before the test run | financial controls unchanged; all consumed posting partitions match their writer digests; reconciliation timing and stage overlap recorded |

The monthly `--ilLayout expanded` launcher profile runs a checksum-aware
IL control view once each yearly posting generation commits. Both stages
use shared job admission. This control needs only its own year. The four
cross-year SJE views still wait for all prep commits and use the expanded
journal comparator. Per-year control files and timings are archived
separately. This is the checksum handoff for the yearly posting layout.
S7/S8 still need production range scheduling and report extraction.
| S10 | Post-AIM evidence and cleanup | Bash post-processing | Full corpus and AIM complete on the same run | Retain AIM and corpus receipts. Archive evidence for superseded generations before removing them. Keep published generations and the two newest runs. |

**Next full-corpus test (owner direction, 2026-12-05).** Include the streaming
checksum check from [IL model and key gate §C](../../tracks/D-experiment/ccp/IL_MODEL_AND_KEY_GATE.md#c-hash-on-write-reporting-reads-posting-output).
Posting publishes a digest with each committed ledger partition. Reporting
hashes that partition during its normal read and records expected value,
observed value and status in reconciliation. Exercise a same-length changed
record in the bounded chain first and require a mismatch before report
publication. In the full run, every consumed ledger partition must have a
passing comparison. Record checksum time under reconciliation and avoid a
separate file scan. Synthetic source generation can commit before this
implementation and test. This check belongs to the corpus run.

**Retention through AIM (owner direction, 2026-12-05).** Full corpus
pipeline commits retain their completed generations through AIM. Scratch
and failed-attempt cleanup still belongs to the process that owns it.
After AIM has produced its completion receipt for this corpus and all its
consumers have stopped, use `scripts/cleanup_corpus_generations.sh` to list
eligible superseded yearly and views generations. The explicit `--apply`
path archives those generations' evidence in the selected evidence
directory before removing them. The post-process runs outside corpus and
AIM measurements.

### Pre-launch scope review (2026-12-05)

Scope for the next 14-year synthetic run. The owner confirmed the
source-environment work, including synthetic contracts independent of
reporting or AIM, and approved embedding the expanded measures in the IL
before the new run. Streaming checksums and removal of the old reporting
ranges path remain part of the run.

| Work | Recommended timing | Acceptance evidence |
|---|---|---|
| Synthetic parties, roles, and offsets (S3/S4/S4a/S4p) | Before source freeze | One assigned ID across deliberately shared corporate/vendor roles. Verified employee and remitter details, marked adjustments, exact parent tie-outs and visible unattributed residuals. |
| Synthetic contracts (S6) | Before source freeze | Prepare dated contract assignments independently of AIM. Every synthetic PO has a contract, voucher contracts use vendor × voucher, and published assignments retain the originating reference. Verify complete lineage and unchanged GL after TTL consumes them. |
| Parent-balance controls | Before the bounded corpus run | Keep the annual nominal envelope. Add controls where generation introduces detail below a parent, at its actual grain, such as agency × fund × revenue source × month. |
| Permanent range routing (S5/S7) | Before the full run | Profile one representative year from frozen inputs. Choose boundaries with per-domain row, byte and hot-ID evidence. Compare partitioned and unpartitioned posting on identical inputs. |
| Direct reporting and streaming checksums (S8 and IL gate §C) | Before the full run | Prove writer/reader digest comparison, reject a corrupted partition, tie reporting to the serial reference, and exercise the AIM input handoff. |
| Expanded ledger key and measures (IL gate D3–D5) | Implement before the full run | Post by the agreed commitment and event-type key with ID leading. Verify exact direction/sign measures embedded in the IL, ledger consumers and reporting on the bounded run. Declare contract dependence and exact comparator field positions before freezing the layout. Record row and byte effects on the full run. |
| Reproducible launch and evidence | Before the full run | Pin the build, source and assignment hashes, profiles, stage receipts, and retained AIM inputs. Eliminate stale flags from the selected launch path. Check CPU, memory and spill capacity on the bounded run. |

The corpus wrapper starts its four SJE views after prepared journals commit
and can run them alongside posting. The expanded layout adds a separate
checksum-aware control view after each yearly posting commit. General
reporting consumed the expanded ledger and verified the writer digests on
the two-year fixture. The generated contract dimension now arrives in IPID
and contract ID order and joins the reporting merge directly. The bounded
replay passed the cap that refused the earlier delivery. AIM model testing
is deferred until after this corpus run.

After source-shape decisions, generation can run independently of checksum
and reporting implementation. In the measured chain, posting starts when
its own partition's inputs commit and its extract can start when posting
commits. Cross-year reduce waits for the required summary streams. Admission
covers producer, posting, reporting, and spill together. Record elapsed time,
overlap and reconciliation cost. Qualify the first full run on the changed
configuration as a new baseline candidate.

Keep model training, eVA linkage, new AIM models and wider financial engines
off the launch critical path unless the selected AIM tasks require their
inputs. Exercise an AIM handoff using the bounded corpus and retain the
event, ledger and GL evidence needed for matched comparisons.

**Critical path:** S0 → S2 → S3 → S4 → S4p → S5 → S7 → S8 → S9, each needing the one before. S1 can run at once. S6
starts after S3 and runs beside S5/S7/S8. After S7, extract for each year can start when that year's partition
commits; the only global barrier is the cross-year cross-vendor reduce.

## 5. Constraints (AGENTS.md)

- All financial and identity logic stays in Scala. Bash only calls compiled Scala processes and checks exit
  codes. Python is not used; if analysis of the crosswalk needs it, owner approval is required first.
- One-year runs use the declared synthetic corpus manifests; record identities in the launch receipt.
- A new engine or perspective needs its gate declaration before implementation.

## 6. Decisions and open questions

**Decided 2026-12-04 (owner, after the plan was first written):**

- **Principle 1 (tie to VA data, explicit `unattributed`/`other`)** and **principle 2 (one common
  aggregated-offset function, offsets marked with how they were generated)** are recorded in
  `docs/VA_DATA_MODEL_CONTRACT.md` ("Corpus reporting principles"), because that file already holds the
  data-model invariants such as "unmatched payments remain explicit and traceable".
- **Prefixes (owner delegated; Bob decided):** every kind stays. The kinds `PB`, `IT`, `CA`, `IS`, `RS` (typed
  fallback), employee, payer, funding instrument and funding counterparty remain as `origin_kind` /
  origin-marker values on the vendor record and the crosswalk. In the new TTL output the ID itself uses the one
  constant prefix, because the Phase 1 contract rules out type or origin inside the ID and the owner's reason was
  to keep meaning out of the key. Already generated Phase 2 artifacts that use `e`, `r`, `b`, `p` are not changed
  here; whether this plan's runs consume them was not checked, and regeneration under the constant prefix is a
  separate decision.
- **Phase 3:** the origin-marker fields become the source, process and bookcode fields tied to allocations and
  step-ups. Captured in `docs/SYNTHETIC_CONNECTED_PROCESS_STRATEGY.md` ("Phase 3 needs identified while
  reworking Phase 2 identity").

**Raised 2026-12-04 11:16 AZT (owner), not yet decided:** make ID prefixes "more intelligent"; whether `spp`
runs "beside or with" the real payroll rows is "perhaps asking the question of mixing domains in our
partitions"; subject partitions by domain (payroll, vendor, payer) for parallelism and to avoid reading
unneeded files; the key ID changes by domain (vendor, customer, employee, inventory/SKU) while the SJE stays the
common transaction form (principles 3 and 4 in `docs/VA_DATA_MODEL_CONTRACT.md`). Questions D1–D6 below.

- **D1/D2 — CLOSED 2026-12-04 11:32 AZT by the owner's partitioning answer.** The domain is carried by the
  partition (file or directory), not by the ID, because SJEs are partitioned by source and domain. The ID keeps
  the single constant prefix of the Phase 1 contract; domain, kind and origin live in the record fields and the
  crosswalk. "More intelligent prefixes" is therefore met by the origin fields (principle 7), not by the ID text.
  This is my reading of the owner's answers; the owner has not said "the ID prefix stays constant" in those words.
- **D1. Prefix meaning versus the Phase 1 contract (superseded by the line above).** `docs/PHASE_ONE_IDENTITY_UPGRADE_CONTRACT.md` says the
  public ID has a constant prefix and "neither component/year nor origin/label fields". A domain prefix on the
  ID is a label. Does "more intelligent" mean a prefix that names only the **domain** (coarse, stable, declared),
  with kind and origin still in the record fields? Or something else?
- **D2. Domain as an ID component versus a partition attribute.** If the domain is in the ID, the partition
  function can route on it with no lookup. If it is only a field, the ARE needs the field at routing time. Which?
- **D3. Partition shape.** Domain first, then equal-width key ranges inside each domain (domain × range)? Domains
  differ greatly in volume, so ranges per domain need their own N.
- **D4. Cross-domain reports.** Reports spanning domains (a person who is employee and vendor; totals by agency)
  read several domain partitions and sort their extracts together, as already designed for cross-partition
  aggregates. Is a person who appears in two domains one ID or two? Not decided.
- **D5. `spp` beside or with.** Under domain partitions, synthetic employees belong to a payroll domain while the
  real payroll batch rows sit in the vendor domain under the same posted aggregate. Principle 2's offset would
  then cross a domain boundary. Does the offset live in the payroll domain (so the vendor-domain row stays
  untouched) or in the vendor domain?
- **D6. Inventory/SKU.** Do we reserve the domain list now (payroll, vendor, payer, customer, inventory), or
  only the three present in the corpus?

**Owner answers, 2026-12-04 11:26 AZT:**

- **Domains now:** only the three that exist in the corpus (payroll, vendor, payer). No reserved list for the
  others, since there is no data for them. (D6 closed.)
- **Offsets:** retained in the detailed partitions, i.e. the payroll domain holds the offset for `spp`
  employees and the vendor-domain batch row stays untouched. (D5 closed; principle 2 applies per domain.)
- **Partition shape:** domain first, then key ranges inside each domain. Payroll may be small enough that
  it needs no employee partitioning. (D3 closed; payroll N is **unmeasured**, to be sized in S5.)
- **TTL routing (revised 11:32 AZT):** there are no row-routing examples today. TTL becomes unique per source over
  time, and one TTL can write several files, for ARE processing in different domains. Routing is by file; row
  routing is a later capability. Today's TTL values of `transSourceSystemID` (column 6): `Payment Sys`
  (expenditure rows), `Revenue Sys`, `PO Sys`; the engines write `ALLOC`, `CONTRA`, `ELIM`, `RECLASS`. There is
  no payroll value yet: payroll rows carry `Payment Sys` until `spp` and the widened detection exist.
- **Source field on the ledger: not needed (owner, 11:32 AZT).** `transSourceSystemID` is not in the 15-field
  posting key or in `ldgrKey` (`post.scala` lines 38 and 55), and `formatBalwTran` copies it from the first journal
  row of each key group. If SJEs are partitioned by source, no key group mixes sources, so the ledger does not
  need the field and nothing is lost. **Checks made:** the first 2,000,000 rows of the stopped run's FY05 file are
  all `Payment Sys`, with 0 key groups holding more than one source. **Correction (12:08 AZT):** I wrote earlier that
  FY05 has no PO rows. That was wrong: the first two million rows only show the front of a file sorted with the
  zero-ID rows first. FY05 has a PO file, `SortedJEFY05q1PO.csv`, with 2,064 rows (1,032 `COMMIT` debits and 1,032
  `0000` offsets, 259 distinct vendors, 1,041 distinct 15-field keys), plus `POQuarantineFY05.csv`. In `LDGR2005.csv`
  (the ledger the stopped run produced), the sources by nominal-account class are `Payment Sys` / `EXP`,
  `Payment Sys` / `0000`, `Revenue Sys` / `0000` and `REV*`; I saw no `PO Sys` row in the ledger counts I
  produced (the counts show only the top eight groups, so absence is not proven). The ledger was checked for
  `0000` rows with the same vendor, entity, center and project from `PO Sys` and `Payment Sys`: 354 PO keys,
  4,085 payment keys, 0 overlap. Whether the 2,064 PO rows reached the ledger at all is **not established**; I did
  not find the PO file's step in the stopped run's marker files. Revenue rows are in the same ledger as payments.
  **Decision (owner, 12:08 AZT, "while we are in here"):** payment and PO SJEs go to separate partitions, because
  that is where they belong (a commitment is a different business process from a payment). Under that, no ledger
  partition mixes sources, and the earlier condition holds by construction. This removes the step-2m merge from
  posting: the payment, PO and revenue partitions are posted separately. Revenue is the third source already
  mixed into the same ledger and needs the same split.
  **Design (owner 12:13 AZT: "just create new rev and PO partitions"; details by Bob):**
  - **Three new partitions: payment, PO (commitment), revenue**, each its own domain/source, each with its own TTL
    output and its own posting. Payroll (S4p) is a fourth. The merge step 2m is not carried forward. No old file is
    reused.
  - **PO TTL** reads the PO file and writes the PO partition; **revenue TTL** reads the revenue files and writes the
    revenue partition; the payment TTL keeps only payments. Each writes its own source value (`PO Sys`,
    `Revenue Sys`, `Payment Sys`) and its own nominal accounts (`COMMIT`, `REV*`, `EXP*`); none shares a ledger
    partition. The ledger therefore carries no source field.
  - **`0000` offsets:** each partition carries its own `0000` offset lines. Because partitions are posted separately,
    offsets from different sources can no longer land on the same ledger key. The earlier overlap check found 0
    shared keys, so nothing is lost today. Unmeasured: the ledger totals per partition against the old combined
    ledger; that is the S7 control.
  - **IDs:** every ID in the new partitions comes from the one opaque scheme (plan §3.1). The partition does not
    appear in the ID.
- **Wall between CCP and AIM: deferred (owner, 11:32 AZT).** No sensitive data in this experiment today. Do not
  design it now; make the origin fields easy to understand (principle 7) and revisit if a need appears.
- **Two or one for common persons, IP subtype per role:** open; see D4/D7.

**D7 answer (owner, 11:37 AZT): add an IP subtype per role if and when it is needed.** No subtype list is
built now. The text below is the earlier statement of the question.

**D7. IP subtype per role.** A person can be an employee, a vendor and a taxpayer. Options: one party ID with
roles as attributes on the IP record, or one ID per role linked through the crosswalk. The data model contract
names only "Involved Party" with no subtype list (`docs/VA_DATA_MODEL_CONTRACT.md`, lines 114, 129, 203, 241), so
it gives no field suggestion for roles. Not decided.

**Still open:**

1. **`spp` and the real payroll rows (question restated 11:37 AZT).** The `spp` employee ID is an opaque ID
   (`StablePartyIdentity.opaque("synthetic-employee", population|agency|class|year|month|slot, "PE")`) tied to a
   payroll batch (agency × object class × year × month) whose total it splits exactly across N employees.
   **Model (owner, 11:45 AZT): the payroll system and the general ledger are separate, as in a historical ledger
   system.** The payroll payment is made in the general ledger: the real batch row stays in the vendor/GL
   partition, untouched. The employee records belong to the payroll system, which is the `spp` output. The
   payroll system carries one aggregated offset per batch (principle 2) that ties to the general ledger payment
   and keeps the balance aligned. Consequences I draw from this (my reading, to be confirmed):
   - The payroll partition is self-balancing: employee lines plus one marked offset per batch equal zero. Adding
     it to the GL total changes nothing, so detail-level reporting does not duplicate values.
   - Tie-out control: for each batch, the offset equals minus the sum of its employee lines and equals the real
     GL batch amount in the vendor partition. The offset's `origin_id` is the real batch's ID.
   - **Accounts decided (owner agreed, 11:58 AZT; option A):** employee lines use a distinct payroll account
     outside the `EXP*` class; the aggregated offset uses the existing `0000` offset account. This leaves the
     `EXP*` and `COMMIT` classes untouched, so the three-model net-expenditure ground truth (the sum of `D` lines on
     `EXP*`, `THREE_MODEL_EXPERIMENT_PLAN.md` D3/D9) does not count payroll twice. The payroll account's exact name is
     set in the gate (S0); `PAYROLL` is the working name. Other consumers that sum `D` lines or read nominal accounts
     are **not yet checked**; the owner deferred them.
   **Problem with today's `spp` output under this model (read, not run):** `writeSources` emits APA
   expenditure-format rows, and TTL turns every expenditure row into a pair of lines, an expense debit and a
   `CASH_CLEARING` credit (`buildExpensePairs`, `standardizeAndSort.scala` lines 956–963). Each employee row would
   therefore post as a second GL payment of the same salary, doubling the batch in the GL. `spp` needs its own
   payroll-source TTL that writes employee lines plus the aggregated offset, with its own source value, in its own
   partition, instead of going through the expenditure path.
   **Findings from reading `SyntheticPayrollPrep.scala` (not run):**
   - **No link back to the batch in the sidecar.** `employee_truth.csv` has agency, object class, program and
     amount but no year, month or batch reference. The link lives only in the `VOUCHER_NUMBER` column
     (`batchRef` + slot). The crosswalk needs `origin_id` = batch key.
   - **Employees are written to every year.** `writeSources` loops `for (emp <- employees; yr <- years)`, so each
     employee is written once into each requested year file with the year rewritten. With the default years 2003–2016
     that would put every batch's employees into all 14 years. The control check in `prepare` runs on the original
     dates, so it would not catch this. If that is read correctly, per-year payroll totals would not equal the
     real totals. I have not run it.
   - **TTL discards the employee ID.** Line 942 of `standardizeAndSort.scala` looks the vendor name up only in the
     vendor master; I found no pass-through for an already-opaque ID. The employee ID would fall to the typed
     fallback, so the diversity `spp` creates would be lost. TTL needs a pass-through, with the crosswalk entry.
   - **Prefix `PE` and the detector.** The ID uses prefix `PE`, which conflicts with the constant-prefix rule
     (plan §3.1). `isPayrollRow` matches only names that start with `PAYROLL`/`PAY ROLL`, as already noted.
2. **Earlier results keyed on literal IDs: translate (owner, 12:08 AZT), "if we have the keys. Keeps the link to the
   VA data."** The Phase 1 registry exists: `session-run.tmp/phase1_identity_upgrade_v1/identity_map.csv`
   (65,716 mapped rows plus the unresolved ones; columns `original_id, artificial_id, status, identity_contract`;
   marker `IDENTITY_MAP_COMPLETE`, 2026-11-16). **Cautions:** `session-run.tmp` is git-ignored, so the map is not in
   the repository and exists only in this working tree. The map covers the old canonical vendor coverage. The new
   name-derived, unattributed and payroll IDs have no old key and need no translation. The Phase 1 contract keeps
   zero-padding variants distinct and PO source `VENDORID` literal, so a literal match is the rule for the old
   keys. **Gap check (12:13 AZT), PO files of the stopped run:** 10 years have a PO file (FY03–FY10, FY12, FY13; FY09
   has none, as before; FY15 had not reached PO output). Across them there are 39,265 distinct PO vendor IDs, and
   **all 39,265 are in the identity map**; none is missing. Many are not in the VendorMaster (for example FY03: 1,292
   in the map, 281 in the master), so the map covers more than the master does. Not checked: FY14 and FY16 PO files,
   revenue IDs, and payment IDs outside the master. (My first draft of this paragraph said only FY05 was available;
   that was wrong, the other years were on disk.)
   **Owner decision (12:13 AZT): create IDs for anything missing**, since the synthetics are being redone. Rule:
   a source ID with no map entry gets `opaque(namespace, original source ID)` in a new namespace for its source
   (PO, revenue, payments), is added to the crosswalk with `origin_kind` naming how it was created, and keeps the
   original in `origin_id`. Historical AIM split
   membership must be translated and not re-shuffled (README of the Phase 1 evidence). The translation step and
   its control (every old ID has one new ID; the retained crosswalk is the inverse) go in S3.
3. **Names: keep them (owner, 12:08 AZT), "to make the outputs real. These are very old files by now."** The vendor
   name goes in `instHolderName` as the master already carries it, and in the crosswalk. This applies to
   source names such as the VendorMaster vendor names and the payments file's vendor names; the name-derived
   vendors (individuals) get their name from the source. The ID itself still carries no name. Not checked:
   whether anything that reaches AIM exposes names (the owner deferred the AIM wall).
4. Reporting reading `origin_kind` so unattributed groups are shown as the `unattributed`/`other` category and
   excluded from vendor features: confirm this is the intended reading of principle 1.

## 6b. Payroll TTL (owner decision 2026-12-04 11:51 AZT; design choices by Bob)

**Owner decision:** payroll gets its own TTL. The payments file is the only payroll data available, so this TTL
reads it and **is** the synthetic generation; there is no separate synthetic step followed by a TTL. TTL may be
a very custom process. The owner leaves the remaining design questions to Bob, so what follows is my decision, to
be corrected if wrong.

**Input and detection (measured on Apr 2005 expenditures, first 400,000 rows, regex parse, one month):**

| Vendor name says payroll | Object looks like personnel | Rows | Amount |
|---|---|---|---|
| no | no | 77.0% | 74.8% |
| no | yes | 6.7% | 6.2% |
| yes | no | 7.1% | 1.5% |
| yes | yes | 9.2% | 17.5% |

- The `isPayrollRow` rule (vendor name starts with `PAYROLL`/`PAY ROLL`) catches 16.3% of rows and 19.0% of the
  amount. **Payroll rows are not limited to salary:** the vendor-name `PAYROLL` rows carry object names such as
  Social Security and Medicare, retiree medical credit, employer health insurance, retirement contributions,
  deferred compensation match, and salaries, classified. The `spp` salary-band assumption (a $4,000–$5,000 monthly
  salary per employee) fits salaries but not employer contributions.
- Another 6.7% of rows (6.2% of amount) have a personnel-looking object but another vendor name. Their top names are
  `AGENCY TRANSACTION VOUCHER`, `Straight Time`, a university name, `Burden Transaction`, `INTERAGENCY TRANSACTIONS`,
  `DEPOSIT CERTIFICATE` and `Journal Entry`. They are not obviously employee payroll; `Straight Time` and `Burden
  Transaction` look payroll-related. Not classified.
- The keyword rules are mine, one month, no validation. The detection rule needs a reviewed list before it is used.

**Design choices (Bob):**
1. **Detection rule:** vendor name payroll prefix **and** an object that is personnel-related, from a list kept in
   a reference file, not in code. Vendor-name-payroll rows whose object is not personnel stay in the vendor/GL
   partition untouched (7.1% of rows, 1.5% of amount in this month). Other names (`Straight Time`,
   `Burden Transaction`) are added to the list only after review.
2. **Batch:** agency × object × year × month, as `spp` does, so employee detail ties to the real GL rows.
3. **Employees:** the count is derived from the batch total. The monthly salary band applies only to salary
   objects; benefit objects (Social Security, health, retirement) are split over the same employees as that
   agency's salary batch for the month, so one employee carries salary and benefits together. When the agency has no
   salary batch in that month, the batch is a single unattributed payroll line for the agency (principle 1).
   **This is a rough rule and unvalidated.**
4. **Years:** each employee line goes only into its own batch's year. The `spp` loop over every requested year is
   not carried forward.
5. **Employee ID:** the constant-prefix opaque ID; `origin_kind=synthetic_employee`, `origin_id` = the batch key
   and slot, in the crosswalk. No `PE` prefix.
6. **Lines:** employee line on the payroll account (working name `PAYROLL`, outside `EXP*`) and one aggregated offset
   per batch on `0000`, marked by the common offset function (S4a) with function, version, rule and the real batch it
   offsets. The source value for these rows is `Payroll Sys`. The offset account is the one every other offset line
   already uses; the payroll account's final name is set in the gate.
7. **Truth:** the sidecar keeps archetypes and the batch reference, outside engine-scanned directories, and adds year
   and month, which today's `employee_truth.csv` lacks.
8. **Partition:** the payroll partition is its own domain. Size is **unmeasured**; the owner expects it to be small
   enough that no key partitioning is needed. Measure in S5.

**What this removes:** the doubling problem (employee rows no longer pass through the expenditure TTL), the
every-year problem, the missing batch reference and the discarded employee ID.

**What it does not settle:** whether employee-level reports are worth the extra rows, how other consumers that read
nominal accounts treat the new payroll account (deferred by the owner), and the payroll volume per month, which is
not yet measured. The real payroll rows stay posted to the GL as one batch, as the owner's model says.

## 7. Not done / not claimed

- No code, script or output was changed. No new run was started.
- Volume per opaque ID, the unattributed share per agency and the partition balance are unmeasured.
- Categories in §3.2 are a rough keyword split of one month; they are not validated.
- Whether `spp` was ever run at full scale was not checked.
