# Full Corpus Run Summary: 20261128_195259

- **Run Tag / Timestamp**: `20261128_195259`
- **Source Root**: `G:/ledger-lab-runtime-data/phase2-windows-synthetic-20261128-restart/output`
- **Logs Root**: `G:/ledger-lab-runtime-data/phase2-windows-synthetic-20261128-restart/financial-logs`
- **Archived Date**: 2026-11-28 19:59:11

## Reconciliation Controls Summary

```csv
run_id,check_id,scope,partition_id,expected_value,actual_value,delta,rows_checked,status,failure_reason
"run_20261128_195620_10811","sje_balance","fixture","SortedJEFY34merged","0","-0.00","-0.00","342672","PASS",""
"run_20261128_195640_11923","sje_balance","fixture","SortedJEFY35merged","0","-0.00","-0.00","341462","PASS",""
"run_20261128_195300_2142","sje_balance","fixture","SortedJEFY36merged","0","0.00","0.00","342950","PASS",""
"run_20261128_195340_3130","sje_balance","fixture","SortedJEFY38merged","0","0.00","0.00","340228","PASS",""
"run_20261128_195420_4959","sje_balance","fixture","SortedJEFY40merged","0","-0.00","-0.00","343140","PASS",""
"run_20261128_195441_5816","sje_balance","fixture","SortedJEFY41merged","0","0.00","0.00","342556","PASS",""
```

## Cost Surface Summary

```csv
"run_id","run_timestamp","curve","config_description","years","steps",total_compute_s,total_storage_bytes,master_file_count,total_cost_proxy,"capability_layer","period_granularity","materialization_scope",ledger_row_count,ldgr_file_bytes,view_file_bytes,permutation_rows,permutation_capacity
"run_20261128_195620_10811","2026-11-28 19:56:20","CCP2","fullcorpus-prep-B-fy34","34","ttl,2p,2m",123,278072817,0,401.07,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261128_195640_11923","2026-11-28 19:56:40","CCP2","fullcorpus-prep-B-fy35","35","ttl,2p,2m",101,277131671,0,378.13,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261128_195300_2142","2026-11-28 19:53:00","CCP2","fullcorpus-prep-B-fy36","36","ttl,2p,2m",34,278447701,0,312.45,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261128_195340_3130","2026-11-28 19:53:40","CCP2","fullcorpus-prep-B-fy38","38","ttl,2p,2m",91,276167520,0,367.17,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261128_195420_4959","2026-11-28 19:54:20","CCP2","fullcorpus-prep-B-fy40","40","ttl,2p,2m",64,278682459,0,342.68,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261128_195441_5816","2026-11-28 19:54:41","CCP2","fullcorpus-prep-B-fy41","41","ttl,2p,2m",186,278096735,0,464.10,"CCP2","monthly","unspecified",0,0,0,0,0
```

## Quarantine File Row Counts

```csv
fiscal_year,quarantine_file,rows
FY34,POQuarantineFY34.csv,0
FY35,POQuarantineFY35.csv,0
FY36,POQuarantineFY36.csv,0
FY38,POQuarantineFY38.csv,0
FY40,POQuarantineFY40.csv,0
FY41,POQuarantineFY41.csv,0
```

## Wallclock Execution Timeline

```csv
event,epoch_s,local_time
corpus_start,1795920779,2026-11-28 19:52:59
# years=31,32,33,34,35,36,37,38,39,40,41,42,43,44 lanes=12 periodGranularity=monthly
# ttl_type=B vendor_master=G:/ledger-lab-runtime-data/phase2-windows-synthetic-20261128-restart/inputs/VendorMaster.csv
# chain_width=1 views_early=Y caffeinate=off
# git=509d89b dirty_files=3
# host=Quinn-Windows-PC cpus=12
prep_all_done,1795921148,2026-11-28 19:59:08
chain_all_done,1795921148,2026-11-28 19:59:08
views_all_done,1795921148,2026-11-28 19:59:08
corpus_end_FAILED,1795921148,2026-11-28 19:59:08
```
