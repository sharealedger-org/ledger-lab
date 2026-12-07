# Expanded reporting pass — design and fixture contract

**December 7 review.** Retain for the November expanded profile and fixture contract. The opaque-IPID topology and reporting lane gate govern the newer path.

2026-11-13. Owner authorized design, construction and fixture testing. Exploratory reporting, outside the three Phase 1-comparable corpus measurements. Existing `5v` remains the legacy profile; `5v --reportProfile expanded` selects this reporting topology, followed by `5r` spill reduction. No accounting entries are generated or applied.

## Falsifiable claim and execution contract

**Revised 2026-11-14 after corpus falsification.** See
[identity recovery v1](IDENTITY_RECOVERY_V1_DESIGN.md). Reporting prepares a
bounded byte-range index of each immutable input, then reads its blocks in literal
Instrument-ID order. This explicitly adds a preparation scan; financial files and
posting order stay unchanged. Original byte hashes and physical record ordinals
are retained. Arbitrary literal order and vendor re-entry are supported within
`maxIndexedBlocks` (100,000 blocks per file by default). A record has a 1 MiB
byte limit by default. Input files use the canonical single-physical-line record
contract; malformed records and input mutation fail publication. Inputs are pinned
to physical generations. Preparation time, block counts and index bytes are measured.

Ownership: 05 perspectives over committed 02/03 outputs. Current-vendor posting
buckets, relationships and cross-cut contributions use `aggregateKeys` bounded
partial buffers and `mergeFanIn` bounded external merges, released at each vendor
break. Raw vendor rows are only a metric: the old `maxVendorRows` option is rejected.
Feature distinct sets, year/event maps and dimension versions have the explicit
`maxFeatureKeys` allowance (250,000 by default); exceeding it fails publication.
This supports large row groups without claiming unlimited feature cardinality.
References have an enforced aggregate byte allowance. No completed-vendor
population set or complete financial history is retained in memory.

Vendor/IP dimensions use `instID`, optional `instHolderName`, `instEffectDate`,
`instEffectEndDate`; contract dimensions explicitly use `vendor_id,contract_id`,
optional `effective_from,effective_to`. Dimensions use the same literal-ID index.
No identifier padding/stripping or inferred PO/payment bridge is added. Missing,
overlapping and undated matches remain explicit. Zero IDs, `UNMATCHED_` IDs and
known PO placeholder `999999999999` are unattributed. Source currency is dimension
index 9 (SJE field 18 / ledger field 14), rather than currency type at index 10;
regression tests now enforce this and reject mixed source currencies.

## Optional reporting workers

`scripts/run_reporting.sh` remains serial unless `--workers N` is supplied.
Worker mode requires a compiled `VA_PIPELINE_CLASSPATH` and a positive JVM-sized
integer `N`. It externally sorts the committed SJE, ledger, opening and selected
dimension files by complete literal vendor key, then prepares contiguous byte
ranges; repeated cuts produce valid empty workers. All records of a key go to
one worker. The existing single-physical-line, LF-terminated input contract
applies; physical records exceeding `maxRecordBytes` (1 MiB by default, counted
in UTF-8 bytes including a CR but excluding LF) or byte/row conservation failures stop
the attempt. Sort chunks are at most 100,000 rows, with fan-in capped at 16;
report reduction and combination use the configured bounded `mergeFanIn`.
Generated worker-view rows have a separate byte allowance derived from the
input bound and declared shared-input sizes, since quoting and enrichment can
make an output row larger than its source record.
Cuts are sampled from the largest nonempty selected input; hot keys cannot be
split, so partitions need not be balanced. Expanded reporting reads no implicit
vendor, contract, reference, synthetic-history, assignment or opening files:
these inputs are selected only by their explicit options.

The sort writes an eight-byte original-record ordinal per sorted row and a
source path/hash receipt. Range preparation hashes each data and ordinal
partition; workers consume and verify both. Packet and dimension provenance
uses the original path and ordinal, not the physical sorted path. Combination
validates worker identity, bounds, range and shared-input receipts, rereads
original inputs for identity verification, and consumes every worker's `5r`
outputs. Only then are intermediate sorted files and worker outputs removed.
The published report includes the original input manifest, range and sort
receipts, stage logs and process metrics. A failed attempt remains unpublished.

Each sort, manifest, range, extract, reduce and combine JVM acquires the
inherited `with_job_slot.sh` lease independently; the reporting orchestrator
must not itself hold a lease. Per-stage wall seconds include any admission wait.
With `VA_WINDOWS_RESOURCE_METRICS=1`, each direct JVM emits its own OS peak
working set and CPU receipt. Worker mode adds explicit materialization and
verification passes; its timings are not directly interchangeable with the
serial indexed path. These fixture checks do not establish production scale,
target-engine CKB placement, or cost-curve acceptance.
