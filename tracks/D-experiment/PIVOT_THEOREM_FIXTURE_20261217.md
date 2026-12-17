# Pivot-theorem fixture test (claim 2) — result

**2026-12-17 05:15 AZT — Bob, mode 1 (Build).** No generator, enrichment source, truth sidecar or restricted file was opened. No MILM. Code: [`PivotTheoremFixture.scala`](../../02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/PivotTheoremFixture.scala); spec: `PivotTheoremFixtureSpec.scala` (4 tests pass). Raw result: [`evidence/pivot_theorem_fixture_20261217.csv`](evidence/pivot_theorem_fixture_20261217.csv).

Run: `Test/runMain ...PivotTheoremFixture <dir> 400 200000 20261217` (400 vendors, 200,000 balanced SJE pairs, seed 20261217). Uncommitted tree at run time. The extract run's jar was unchanged (sha256 checked before and after; sbt wrote to `/tmp`).

## What was built

- **Provenance.** Transactions are synthetic and seeded. IPIDs and CAR values are the first 400 expense instruments of `data/VendorMaster.csv` with all four rounds populated. Nothing here is a finding about real vendors, agencies or institutions.
- **One SJE read, three arms** (via `post.Observer`, the same mechanism as `FusedPosting`):
  - **IL:** the expanded instrument ledger (`LDGR`), CAR joined by IPID at query time.
  - **GL:** `GLPost` key (agency, fund, object, nominal, period, D/O).
  - **SUB:** vendor-keyed subledger (IPID, period, D/O). This is my construct, so see caveat 3.
- **Rounds** add CAR attributes in the order of `DATA_ENHANCEMENT_PLAN` §2.1: 1 (geo region, NIGP class), 2 (size tier), 3 (contract type, payment channel), 4 (counterparty sector, exposure type, maturity proxy, risk-weight proxy).
- **Two questions per round.** Qa is direct spend by the new attributes. Qb is direct spend by agency and the new attributes.
- **An arm that cannot answer from its key** gets the conventional remedy, a rebuild from the SJEs with the attributes embedded in a wider GL key. Rows, bytes and seconds are recorded.

## Controls (all `observed`)

| Control | Result | Failing counterpart |
|---|---|---|
| SJE-to-IL tie in posting | PASS: 200,000 direct and 200,000 offset rows; ±999,948,094.41 | `PostingTieSpec` (existing) |
| One journal open | 1 | spec asserts `journalOpens == 1` |
| GL and observer conservation, GL and SUB net to zero | PASS | `require`s in `run` |
| **Key refinement:** every GL cell (key, D/O) equals the sum of the IL cells projecting onto it, and the cell sets are equal | PASS | spec: wrong amount and missing cell both rejected |
| Every answer and every rebuild equals an oracle computed from the raw SJE rows, to the cent | PASS for all 28 answers and rebuilds | spec: 1-cent and 1-cell differences rejected |

## Result (`observed`, one fixture)

| | GL | SUB (vendor-keyed) | IL |
|---|---|---|---|
| Build: rows / bytes | 10,416 / 0.36 MB | 4,800 / 0.15 MB | 235,783 / 48.4 MB |
| Qa (attribute only), any round | cannot answer | answers, 0.007–0.015 s | answers, 0.9–1.2 s |
| Qb (agency × attribute), any round | cannot answer | **cannot answer** | answers, 0.9–1.1 s |
| Extra SJE reads per question | 1 (rebuild) | 1 (rebuild) | 0 |

Embedded-key GL rebuild, for the question the plain GL cannot answer (rows / MB / s): round 1: 142,851 / 5.8 / 1.8–2.1; round 2: 173,657 / 8.1 / 1.8–2.0; round 3: 173,657 / 11.2 / 1.7–2.2; round 4: 173,657 / 18.1 / 1.9–2.4. The IL row count and bytes did not change across rounds; the CAR attributes it joined cost 2.8 KB (round 1), 2.4 KB, 7.1 KB and 15.8 KB.

## What this supports and what it does not

**Supported on this fixture.**
1. The IL answers every CAR-pivot question, with or without a chartfield cut, with **no rebuild and no extra SJE read**. The GL cannot answer any of them from its key.
2. Adding attributes adds only CAR columns to the IL, with no new SJE read. Every embedded-key GL rebuild is a new SJE read and a new store. These are counts of reads, not a cost measurement.
3. The IL key refines the GL key on this data (cells and totals agree to the cent). This is the premise `MILM_STRUCTURAL_LOSS_DESIGN.md` §2 marks unverified. A passing fixture is a check, not a proof of the key relation.

**Not claimed.**
1. **Cost.** This fixture is not a cost measurement. Cost is answered by the CCP cost-curve runs (owner, 2026-12-17). The byte and second columns above are recorded as run, from one laptop run with JVM warm-up, and must not be quoted as cost evidence.
2. **The result is structural.** A key without an attribute cannot answer a question on it, and a key carrying IPID can join the CAR. The fixture confirms the code does this and that the answers tie to the oracle. It could not have come out differently, so it is a check of the implementation, not new evidence.
3. **SUB is my construct** and not a declared conventional baseline.
4. CAR attributes were joined from a static VendorMaster, with no effective-dating or attribute change over time. Transactions are random, so the row counts say nothing about Virginia-like repetition.

**Status (owner, 2026-12-17):** the experiment is complete as it stands. No second size, no SUB-arm redesign and no CCP-fixture rerun.
