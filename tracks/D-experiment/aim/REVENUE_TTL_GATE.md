# Architecture Gate Declaration: Revenue TTL Workload

**Declared:** 2026-12-01
**Author:** Bob (agent session)
**Gate required by:** `docs/AGENTIC_ARCHITECTURE_GATES.md` §1
**Owner decision recorded:** 2026-12-01 — approved revenue TTL before vendor work.

---

## 1. Research Question

17.75M APA revenue rows exist in the corpus and have never been run through the Scala
TTL engine. Every prior run is expenditure-only. Without revenue, the corpus has no
`REV*` nominal accounts, net income (D9) must be defined as "net expenditure only",
and the QILM/three-model experiment cannot see the revenue side of the state's finances.

---

## 2. Workload Identity

| Field | Value |
|---|---|
| Step | `ttl` with `--type R` (or `--type B` for both) |
| Input files | `VARawFiles/FY {year} Revenue/*.csv` (12 months per year, 14 years = 168 files) |
| Reference table | `aRefSourceCSV.txt` (2,258 rows — populated as of 2026-12-01) |
| Output | `SortedJEFY{yr}rev.csv` — same 39-field SJE format as expenditure |
| Nominal account | `REV{SOURCE_KEY}` on debit, `0000` on offset |
| instID | `StablePartyIdentity.opaque("revenue-source", agency + "|" + sourceType + "|" + source)` |
| Fiscal years | FY2003–FY2016 (14 years) |
| Total source rows | 17,750,109 accepted rows |

---

## 3. What Already Exists

The TTL step (`standardizeAndSort.applyTTL`) already has the revenue path:
- `buildRevenuePairs` already handles `RA` and `RC` formats (line 916 of `standardizeAndSort.scala`)
- Revenue is currently wired to look up `AGENCY_NAME` in the VendorMaster (gets `UNKNOWN_INST`)
- `--type R` and `--type B` flags already exist in the TTL dispatcher

The only change needed is:
1. Apply the typed instrument schema (companion gate) so revenue rows get real instIDs
2. Run the revenue files through `applyTTL` for all 14 years

---

## 4. D9 Impact

With `REV*` accounts in the corpus:
- Net income per agency per year = `sum(EXP* debits) - sum(REV* credits)` — a real P&L
- The three-model experiment D9 ground truth becomes computable from the corpus directly
- QILM can observe both sides: a vendor that also appears as a revenue source
  (e.g. a utility that both sells to the state AND pays fees) has a cross-instrument signal

---

## 5. Controls

1. `sum(revenue SJE debit amounts per year)` = `sum(real revenue AMOUNT per year)`
   from `CORPUS_FINDINGS.md` control total (`536,125,577,596.72` signed sum across all years)
2. All revenue SJE groups balance (debit = credit per jrnlID)
3. Revenue SJE row count = 2 × accepted revenue rows (one debit + one credit pair each)
4. `REV*` accounts appear in GL output after posting step

---

## 6. What This Does NOT Change

- Does not modify existing expenditure or PO pipeline
- Does not change sort key or posting step
- Does not establish a new CCP cost point (revenue has no cost distinction from expenditure
  in the existing measurement model — same TTL + ARE + CKB path)

---

## 7. Implementation Order

1. Typed instrument schema change (companion gate) — revenue instID assignment
2. Revenue TTL run configuration in `run_full_corpus.sh` (add `--type B` or separate revenue lane)
3. Post + GL step processes `SortedJEFY{yr}rev.csv` alongside expenditure files (already in the
   one-read rule: step 3 reads all `SortedJE*.csv` files in the output directory)
4. Verify `REV*` accounts appear in `GL{year}.csv` and `LDGR{year}.csv`

No new Scala required unless the typed instrument schema is not yet implemented.
