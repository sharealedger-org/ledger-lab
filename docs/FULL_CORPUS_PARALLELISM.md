# Full corpus parallelism for the monthly Windows engineering run

The workload pairs historical FY2003–FY2016 backing activity with the wholly
generated FY2031–FY2044 sources. It produces 14 monthly financial partitions.
Keep verified prepared inputs immutable and give every attempt a fresh output
root. The launch receipt identifies the generation and assignment manifests,
prepared inputs, engine, sort specification, and executed launcher. See the
[full corpus checklist](FULL_CORPUS_RUN_CHECKLIST.md).

## Dependencies and commit points

| Work | Earliest start | Required handoff |
| --- | --- | --- |
| SJE producers for a fiscal year | The producer's prepared inputs and reference files are verified and resources are available | Balanced SJE pairs with source lineage, rule identity, and effective dates |
| Financial sort | SJE pairs begin arriving | Bounded spill production can overlap source generation. The final ordered journal requires all lanes for that year |
| Financial posting and controls | The ordered journal is available under the established posting contract | The year publishes `FINANCIAL_YEAR_COMPLETE` after posting and controls |
| Yearly reporting sort | That year's financial commit marker exists | `SORT_COMPLETE` for that reporting partition |
| Cross-year vendor range selection and expanded reporting | The required reporting partitions have all committed | Global reporting controls use the complete selected population |

The source lanes are historical APA expense, historical APA revenue,
historical PO, generated APA expense, generated APA revenue, and generated
PO. APA expense and revenue are separate work candidates because the adapter
supports `E` and `R` modes. Verify that each mode preserves the corresponding
outputs and lineage produced by `B` mode before relying on that split.

The existing `FusedSourcePrepare` loops over historical and generated inputs,
calling APA in `B` mode and then PO for each. The callbacks update the native
GL observers, historical normalization and lineage writers, and
`SharedJournalSort`. These are mutable and currently have a single owner.
The final merge has a genuine dependency on all lanes. The serial adapter
loop is a property of this implementation. See
[FusedSourcePrepare](../02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/FusedSourcePrepare.scala)
and [SharedJournalSort](../02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/SharedJournalSort.scala).

The bounded financial candidate schedules expense, revenue and PO adapters
against one fixed worker pool per fiscal year. Adapter-local parsing and
pair construction can overlap. A single critical section owns native
GL, historical normalization and the shared sorter, with synchronous
pair delivery and no unbounded queue or new journal pass. Verify ordered
journal keys, SJE content and downstream equivalence against the unchanged
serial path before relying on this candidate. Record lane start and end
times to check whether the shared consumer limits actual overlap.

## Admission on Windows

- Track ready work across years and stages under one CPU, memory and spill
  budget. A blocked consumer should occupy no worker slot. Give committed
  downstream work a chance to start while source producers for other years
  still run. Check partition skew and shared-drive throughput as the mix changes.
- Count CPU allowances, active JVMs and JVM runtime threads separately. The
  12-logical-CPU Windows host targeted 11 shared one-CPU slots with one CPU
  reserved. A slot is a scheduling allowance. Record the configured CPU budget
  and actual CPU use separately.
- The four-slot attempt used a 4 GiB per-job allowance. The replacement used
  1.5 GiB based on earlier completed-job peaks of 0.63–0.94 GiB for posting
  and about 0.61 GiB for reporting sorts. These samples inform the initial
  budget. Validate it under load using peak working sets, available memory
  and spill demand. Record the memory probe and JVM heap caps separately.
- The Mac v2 driver schedules one financial year at a time and defaults to
  two overlapping yearly reporting sorts. Its four-worker setting is for
  joint validation. Its macOS memory-probe change does not determine the
  Windows worker count. See [Mac v2 driver](../scripts/run_phase2_measured_v2.sh).
- A prior Windows run logged Git Bash fork failures with per-year sort
  waiters. The subsequent dispatcher checked ready commit markers centrally.
  Keep idle waiting outside worker processes.

## Verification before relaunch

The falsifiable claim is that independent source lanes overlap under the
host budget, a yearly sort starts after its own posting commit while work
on later years continues, and all financial outputs and controls agree
with the serial fixture.

1. Document each producer's input and output, CKB placement, sort order,
   commit marker and resource ceiling. Identify the actual dependency or
   resource limit for each material serial stage.
2. Test bounded Scala handoffs. Candidate designs include bounded producer
   streams into a single-owner sort and control consumer, or lane-local
   spills feeding the existing ordered merge. Establish stable ordering and
   deterministic lineage and controls. Measure any additional materialization
   and check whether one blocked lane stalls otherwise ready producers.
3. Run the existing serial fixture and a bounded overlapping workload.
   Compare journal keys, row and byte conservation, paired balances,
   lineage, GL, ledger, permutation outputs, and reporting reconciliation.
   Check that a failed producer cannot publish a successful year and that a
   retry uses a clean attempt. The [fused fixture](../02-foundation/va_pipeline/src/test/scala/org/universalledger/foundation/va/corpus/FusedSourcePrepareSpec.scala)
   exercises the ordered journal through posting and reporting.
4. Verify the observed schedule from lane and admission events. Record
   queued reasons, per-lane start and finish, year commits, peak working
   sets, CPU, spill bytes, shared disk activity and end-to-end wall time.
   The dashboard should show source lane, fiscal period, completed rows,
   last progress update, and the dependency behind each waiting stage.
5. Launch the full corpus after the bounded evidence supports the claim.
   Compare wall time and controls with the same corpus and declared physical
   pass profile. Treat elapsed-time improvements as hypotheses until measured.

## Windows attempts on 2026-11-30

The first attempt started four fiscal years. The second admitted 11 fiscal
years concurrently, FY2031–FY2041. Both were stopped at the owner's direction.
The second ended before a financial year committed, so it verified initial
admission across years only. Within-year source overlap and reporting overlap
remain open. The launcher receipts and partials are retained in
`E:/ledger-lab-assigned-monthly-parallelism-3fcdfe5-r3` and
`E:/ledger-lab-assigned-monthly-near12-3fcdfe5`.

## Synthetic generation dependency check

Historical reference preparation can start alongside fictional
`PhaseTwoCorpus` generation. The wholly generated subset consumes the
committed generation directory and its verified assignment manifest.

Within the generator, the registry, event-ID, and instruction sorts can
start once their source files and optional reassignment appends close. The
three sorts have distinct scratch paths and use the existing bounded
external sort. Identity resolution needs the sorted registry and
instructions. Publication also requires the event-ID uniqueness and count
checks. This is source preparation before the Canonical Journal and CKB
boundaries. The proposed parallel path preserves the source, assignment,
lineage and cardinality contracts and records sort metrics and stage overlap.
