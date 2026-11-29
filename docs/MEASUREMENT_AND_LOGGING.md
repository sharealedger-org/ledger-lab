# Measurement and Logging Contract

This document defines the canonical evidence produced by every Ledger Lab experiment run.

The purpose is to measure the physical execution cost of the Scala engine topology while keeping logical engine work, orchestration, sorting, storage, and reconciliation separately identifiable.

## Measurement Principles

- Code-generation speed is not an engine metric.
- The measured financial path remains Scala.
- Bash records orchestration and operating-system process metrics.
- Scala records financial row counts, control totals, SJE lineage, and partition semantics.
- Python may inspect, transform, or summarize logs after a run, but does not produce mainline financial results.
- A logical layer is not a physical pass. Sort and required materialization boundaries must be recorded explicitly.
- Every record is associated with one immutable `run_id`.
- Report-time derivation and persisted generated events are separate cost categories.
- A perspective or adjustment may be recomputed from retained facts; it is not automatically a canonical ledger row.

## Canonical Metrics Root

Runtime metrics belong under the external runtime data root:

```text
$UL_DATA_ROOT/metrics/
```

The existing `cost_surface.csv`, `pipeline_log.csv`, and `pivot_results.csv` files remain compatibility outputs during migration. They should eventually be derived from the detailed ledgers below rather than serving as the only evidence.

The cost surface should keep these components separately identifiable:

```text
source/posting compute
report-time derivation compute
retained canonical and side-input storage
generated/materialized row volume
sort, spill, and join cost
reconciliation and approval obligations
latency for updates and reports
```

## Run Manifest

`run_manifest.csv` contains one row per execution:

```text
run_id,experiment_id,experiment_version,point_id,curve,configuration_hash,
rules_hash,viewspec_hash,input_snapshot_id,git_revision,engine_version,
host_id,os_version,java_version,scala_version,start_time,end_time,
wall_seconds,status,replicate_number
```

The manifest makes every result reproducible. Configuration files, rules, ViewSpec, and input snapshots must be copied or content-addressed by the recorded hashes.

`run_id` identifies one whole CKB process attempt. A full-process retry receives a new `run_id` and
references the same immutable input snapshot and input partition IDs; it does not resume an earlier
attempt's intermediate state. Keep failed-attempt status and resource/log evidence, but do not expose
its partial ledger or perspective outputs as valid partitions or next-run inputs. Record the
relationship between retry attempts in run-level metadata so retry cost and cleanup are measurable.

## Process Metrics

`process_metrics.csv` contains one row per compiled Scala process or orchestration process:

```text
run_id,process_id,parent_process_id,layer,process_name,engine_name,
input_partition_ids,output_partition_ids,ckb_process_id,pass_id,
start_time,end_time,wall_seconds,cpu_user_seconds,cpu_system_seconds,
cpu_total_seconds,peak_rss_bytes,peak_jvm_heap_bytes,pageins,
context_switches,input_rows,input_bytes,output_rows,output_bytes,
spill_bytes,status,peak_memory_footprint_bytes
```

CPU, RSS, page, and context-switch values are process-level operating-system metrics. Financial row and byte counts are emitted by the Scala process.

### Memory measures

Three different memory measures are recorded and are never substituted for one another. An empty field
means "not measured".

| Column | Meaning | Source |
|---|---|---|
| `peak_rss_bytes` | OS maximum resident set size reported by `/usr/bin/time -l` (macOS) or `-v` (Linux); for opt-in Windows direct launches, the JVM's peak working set. These are not automatically equivalent across platforms. For sbt launches the timed process includes sbt start-up. | `run_pipeline.sh` |
| `peak_memory_footprint_bytes` | macOS "peak memory footprint" from `time -l`. Empty on Linux and Windows. | `run_pipeline.sh` |
| `peak_jvm_heap_bytes` | JVM committed heap (`Runtime.getRuntime.totalMemory()`) at the end of the step. **Not a peak and not RSS.** The column name is kept for compatibility; the Scala RESOURCE field is `jvm_heap_bytes`. | Scala `RESOURCE` line |

The orchestrator log line is
`RESOURCE step=… year=… peak_rss_bytes=… peak_memory_footprint_bytes=… jvm_heap_bytes=…`.
`peak_rss_bytes=` stays first with its OS meaning. There is no fallback: on a platform where `time` gives no
figure `peak_rss_bytes` stays empty unless Windows measurement is explicitly enabled.

`run_pipeline.sh` normally launches each step with sbt. For parallel execution,
`VA_PIPELINE_CLASSPATH` may contain the classpath exported by
`sbt -batch 'export Runtime / fullClasspath'` in `02-foundation/va_pipeline`;
the runner then invokes the compiled `LedgerApp` directly with a 256 MiB initial
and 1 GiB maximum heap. The launch mode is logged. Freeze and retain the compiled
classpath and inputs for a run; direct-JVM timings exclude sbt startup and are
not directly comparable with sbt-launched timings.

On Windows, `VA_WINDOWS_RESOURCE_METRICS=1` additionally requires direct
launch and a classpath containing the compiled `WindowsMeasuredProcess` and
JNA. The wrapper invokes the target in the same JVM and samples Windows
`GetProcessTimes` and `K32GetProcessMemoryInfo` after the target returns.
It records that JVM's user and kernel CPU and peak working set, including JVM
startup and instrumentation, but not child processes, final shutdown, or Bash
orchestration. A successful measured step must produce exactly one valid
receipt; `System.exit` or unavailable counters therefore fail the measured
run rather than producing empty metrics. Step `21s` is a separate process row.
The wrapper has not established end-to-end coverage: reporting, checks, and
orchestration require their own measured boundaries and overhead evidence.
Do not treat these opt-in financial rows alone as a complete cost point.

`peak_memory_footprint_bytes` is appended after `status`, so earlier positional reads are unchanged.

Runs made before 2026-11-10 (this change) carry `peak_rss_bytes=1073741824` on platforms where the `time`
parse was empty, and the older Scala RESOURCE field was also named `peak_rss_bytes`. In those runs the
value is JVM heap, not RSS. The Run 2 archive (`run_20261110_123303`) predates this change; its
`peak_rss_bytes` values come from `/usr/bin/time -l` and are OS RSS, and its `peak_jvm_heap_bytes` column is empty.

Do not put 26-column and 27-column `process_metrics.csv` files in one combined file. A run made after this
change writes 27 columns. `--seedFromCommitted` copies the earlier generation's `metrics/` folder, so a
chain step seeded from a generation made before this change would append 27-column rows to a 26-column file.
Make the prep and chain steps of one run with the same version of the scripts.

## Sort Events

`sort_events.csv` contains one row per actual external sort:

```text
run_id,sort_id,process_id,pass_id,input_partition_id,output_partition_id,
sort_spec_id,sort_spec_hash,sort_key,input_rows,output_rows,input_bytes,
output_bytes,chunk_size,spill_file_count,spill_bytes,peak_memory_bytes,
elapsed_seconds,status,sort_reason,input_scope
```

This is the authoritative record of physical pass boundaries. `sort_reason` distinguishes at least
`are_to_ckb`, `extract_overflow_reduce`, and `next_pass_order`; `input_scope` records whether the
sort covered today's source output, reduced partial aggregates, or another declared partition.

## Partition Catalog

`partition_catalog.csv` contains one row for every significant file or stream artifact:

```text
run_id,partition_id,partition_type,logical_layer,producer_process_id,
parent_partition_ids,path,row_count,byte_count,checksum,sorted,sort_spec_id,
first_key,last_key,min_period,max_period,created_at
```

Partition types include:

```text
raw_source
sje
car
ledger_master
generated_sje
intercompany_candidate
elimination_candidate
replacement_master
perspective_extract
pivot
allocation_divisor
allocation_driver
reconciliation
```

## SJE Engine Metrics

`sje_engine_metrics.csv` contains one row per engine invocation:

```text
run_id,engine_id,engine_version,process_id,input_partition_id,
output_partition_id,engine_class,requires_history,source_sje_rows,
generated_sje_rows,generated_journal_groups,balanced_groups,
unbalanced_groups,amount_delta,lineage_coverage,rule_set_id,rule_version,
elapsed_seconds,status
```

Initial engine classes include:

```text
ARE
RECLASS
CURRENCY_CONVERSION
REVALUATION
FTP
RESERVE
ALLOCATION_DIVISOR
ALLOCATION
CONSOLIDATION
ELIMINATION
```

## Perspective Metrics

`perspective_metrics.csv` contains one row per aggregation output:

```text
run_id,perspective_id,view_id,view_spec_version,process_id,
input_partition_id,output_partition_id,filter_definition,
step_up_definition,grouping_definition,input_rows,output_rows,
step_up_hits,step_up_misses,aggregation_state_peak,spill_bytes,
output_bytes,reconciliation_obligation,capability_id,elapsed_seconds,status,
aggregation_buffer_peak_bytes,aggregation_buffer_peak_keys,buffer_overflow,
partial_aggregate_rows,final_reduce_rows,final_reduce_seconds,reduction_ratio
```

Perspectives aggregate only. These metrics describe output capability and aggregation cost; they do not describe generated accounting events.

Extract-time summarization must distinguish successful in-memory completion from overflow
completion. `partial_aggregate_rows` counts reduced rows written during buffer flushes,
`final_reduce_rows` counts rows entering the conditional final sort/sum, and `reduction_ratio`
compares those rows with the original input. A low final-reduce volume is part of the measured CKB
advantage and must not be hidden inside a generic elapsed-time number.

## Reconciliation Results

`reconciliation_results.csv` contains one row per control:

```text
run_id,check_id,scope,partition_id,expected_value,actual_value,
delta,rows_checked,status,failure_reason
```

Required controls include:

- SJE journal-group balance.
- Debit/credit total.
- Ledger reconstruction from supporting SJEs.
- Replacement master versus prior master plus delta.
- Generated-event lineage coverage.
- Shared-core equality across consuming perspectives.
- Perspective totals versus ledger totals.
- Allocation rounding residual.
- Currency conversion and revaluation residual.
- Consolidation and elimination residual.

## Derived Cost Surface

`cost_surface.csv` is a run-level derived summary:

```text
run_id,experiment_id,point_id,curve,materialization_profile,
total_wall_seconds,total_engine_cpu_seconds,total_sort_seconds,
total_perspective_seconds,total_storage_bytes,total_spill_bytes,
source_sje_rows,generated_sje_rows,ledger_rows,pivot_rows,
perspective_rows,physical_pass_count,sort_count,master_file_count,
reconciliation_obligation_count,perspectives_enabled,capabilities_enabled,
total_cost_proxy
```

The raw dimensions remain available. A cost proxy must record its weights and must not be treated as intrinsic economic cost.

## Run Tracking

A planned experiment point and an executed attempt are different records:

```text
planned point -> point_id -> replicate -> one or more whole-process run_id attempts
```

Replicates are required to distinguish architecture cost from JVM warmup, filesystem cache, laptop load, and memory pressure. Full-process retries are not replicates: record their elapsed time, cleanup volume, and resource usage separately so the cost of recomputation is visible.

## Migration From Existing Logs

Current compatibility files:

- `pipeline_log.csv`: compatibility view of `process_metrics.csv`.
- `pivot_results.csv`: compatibility view of `perspective_metrics.csv` for SAL experiments.
- `cost_surface.csv`: compatibility view of the derived run summary.
- `pipeline_results.log`: human-readable console output only, not canonical evidence.

No experiment result is complete unless it has a run manifest, process metrics, partition catalog, and reconciliation results.
