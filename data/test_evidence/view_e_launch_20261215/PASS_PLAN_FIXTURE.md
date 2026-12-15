# Bounded fixture re-run of views_pass (pre-run record)

Written 2026-12-15 00:52:42 AZT, before the run. Session type: INVESTIGATION (launch). Author: Bob.

Authorization: owner, 2026-12-15 00:39 AZT (docs/VIEW_E_LAUNCH_PLAN.md section 6): bounded fixture rerun is the one added physical pass, covered by the full-pass authorization.

| Field | Entry |
|---|---|
| Branch | run_pipeline.sh --steps 5v --viewInPaths <10 FY dirs> -> LedgerApp 5v (legacy-profile CKBViews.apply). Same flags as run_full_corpus.sh views_pass. |
| Build | frozen git archive fc2eb3b, builds/fc2eb3b/classpath.txt, jar sha256 4bce5cce...ab0 |
| Producer | committed v3 fixture output, session-run.tmp/gen_v3/exp/output/FY31..FY40 (posting committed 2026-12-14) |
| Consumer | CKBViews, one JVM |
| Input, key order | each FY SortedJE*merged.csv, SortedJE.sortspec order (vendor first) |
| Expected full reads | one per merged file (10 files, 329,912+ lines). No sort, no spill, no second read. |
| Output | new directory only; the 2026-12-14 output is not touched |
| Barrier | none new |
| Expected cost | one read of 10 files, about 150 MB total |
| Checks | (1) five view files; (2) view_events == distinct (vendor,FY) pairs from view_vendor_year_survival.csv; (3) A-D byte-identical to engine_products.sha256; (4) records_read == sum of merged-file data rows; no spill files; (5) events_excluded_unknown_fy and events_month_fallback reported; (6) must-fail: out-of-order merged file through the same branch must stop on the order guard. |
