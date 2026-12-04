# Full Corpus Run Summary: 20261204_072521

- **Run Tag / Timestamp**: `20261204_072521`
- **Source Root**: `/Users/ktwitchell001/workspace/va_fresh_root/output_full`
- **Logs Root**: `/Users/ktwitchell001/workspace/va_fresh_logs`
- **Archived Date**: 2026-12-04 09:02:33

## Reconciliation Controls Summary

```csv
run_id,check_id,scope,partition_id,expected_value,actual_value,delta,rows_checked,status,failure_reason
"run_20261204_072521_857","sje_balance","fixture","SortedJEFY03merged","0","0.00","0.00","13508560","PASS",""
"run_20261204_082918_6381","sje_balance","fixture","SortedJEFY03merged","0","0.00","0.00","13508560","PASS",""
"run_20261204_082918_6381","ledger_balance","fixture","ledger_fy2003","0","0.00","0.00","430996","PASS",""
"run_20261204_072521_869","sje_balance","fixture","SortedJEFY04merged","0","0.00","0.00","12937896","PASS",""
"run_20261204_072521_883","sje_balance","fixture","SortedJEFY05merged","0","0.00","0.00","11277546","PASS",""
"run_20261204_081753_5558","sje_balance","fixture","SortedJEFY05merged","0","0.00","0.00","11277546","PASS",""
"run_20261204_081753_5558","ledger_balance","fixture","ledger_fy2005","0","0.00","0.00","415607","PASS",""
"run_20261204_072521_896","sje_balance","fixture","SortedJEFY06merged","0","0.00","0.00","15897118","PASS",""
"run_20261204_074618_58711","sje_balance","fixture","SortedJEFY07merged","0","0.00","0.00","18178698","PASS",""
"run_20261204_082954_11365","sje_balance","fixture","SortedJEFY07merged","0","0.00","0.00","18178698","PASS",""
"run_20261204_082954_11365","ledger_balance","fixture","ledger_fy2007","0","-0.00","0.00","908361","PASS",""
"run_20261204_074857_68802","sje_balance","fixture","SortedJEFY08merged","0","-0.00","0.00","21975494","PASS",""
"run_20261204_075024_77215","sje_balance","fixture","SortedJEFY09merged","0","-0.00","0.00","16669674","PASS",""
"run_20261204_075446_7039","sje_balance","fixture","SortedJEFY10merged","0","-0.00","0.00","20439088","PASS",""
"run_20261204_081855_13995","sje_balance","fixture","SortedJEFY12merged","0","0.00","0.00","22260988","PASS",""
```

## Cost Surface Summary

```csv
"run_id","run_timestamp","curve","config_description","years","steps",total_compute_s,total_storage_bytes,master_file_count,total_cost_proxy,"capability_layer","period_granularity","materialization_scope",ledger_row_count,ldgr_file_bytes,view_file_bytes,permutation_rows,permutation_capacity
"run_20261204_072521_857","2026-12-04 07:25:21","CCP2","fullcorpus-prep-B-fy03","03","ttl,2p,2m",744,9552164584,0,10296.16,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261204_082918_6381","2026-12-04 08:29:18","CCP1","fullcorpus-run2-chain-fy03","03","3,20,21",362,9654671976,0,10016.67,"CCP1","monthly","unspecified",430996,65950731,0,430996,3347946575811818
"run_20261204_072521_869","2026-12-04 07:25:21","CCP2","fullcorpus-prep-B-fy04","04","ttl,2p,2m",694,9162654820,0,9856.65,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261204_072521_883","2026-12-04 07:25:21","CCP2","fullcorpus-prep-B-fy05","05","ttl,2p,2m",627,8029956371,0,8656.96,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261204_081753_5558","2026-12-04 08:17:53","CCP1","fullcorpus-run2-chain-fy05","05","3,20,21",238,8127527005,0,8365.53,"CCP1","monthly","unspecified",415607,63219225,0,415607,1858125911663261
"run_20261204_072521_896","2026-12-04 07:25:21","CCP2","fullcorpus-prep-B-fy06","06","ttl,2p,2m",850,11369410471,0,12219.41,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261204_085405_73900","2026-12-04 08:54:06","CCP1","fullcorpus-run2-chain-fy06","06","3,20,21",413,11580961761,0,11993.96,"CCP1","monthly","unspecified",875973,144349303,0,875973,62297069634979622730
"run_20261204_074618_58711","2026-12-04 07:46:18","CCP2","fullcorpus-prep-B-fy07","07","ttl,2p,2m",876,12970258164,0,13846.26,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261204_082954_11365","2026-12-04 08:29:55","CCP1","fullcorpus-run2-chain-fy07","07","3,20,21",477,13188706383,0,13665.71,"CCP1","monthly","unspecified",908361,149724637,0,908361,97450035090912508446
"run_20261204_074857_68802","2026-12-04 07:48:57","CCP2","fullcorpus-prep-B-fy08","08","ttl,2p,2m",1089,15654574044,0,16743.57,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261204_075024_77215","2026-12-04 07:50:24","CCP2","fullcorpus-prep-B-fy09","09","ttl,2p,2m",793,11833849177,0,12626.85,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261204_075446_7039","2026-12-04 07:54:46","CCP2","fullcorpus-prep-B-fy10","10","ttl,2p,2m",1004,14623990729,0,15627.99,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261204_081855_13995","2026-12-04 08:18:55","CCP2","fullcorpus-prep-B-fy12","12","ttl,2p,2m",1061,15902355493,0,16963.36,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261204_082634_82014","2026-12-04 08:26:34","CCP2","fullcorpus-prep-B-fy13","13","ttl,2p,2m",1057,15683026473,0,16740.03,"CCP2","monthly","unspecified",0,0,0,0,0
```

## Quarantine File Row Counts

```csv
fiscal_year,quarantine_file,rows
FY03,POQuarantineFY03.csv,20
FY04,POQuarantineFY04.csv,1
FY05,POQuarantineFY05.csv,3
FY06,POQuarantineFY06.csv,1987
FY07,POQuarantineFY07.csv,1675
FY08,POQuarantineFY08.csv,3042
FY09,POQuarantineFY09.csv,0
FY10,POQuarantineFY10.csv,3847
FY12,POQuarantineFY12.csv,5742
FY13,POQuarantineFY13.csv,3762
```

## Wallclock Execution Timeline

```csv
event,epoch_s,local_time
corpus_start,1796394321,2026-12-04 07:25:21
# years=03,04,05,06,07,08,09,10,11,12,13,14,15,16 lanes=4 periodGranularity=monthly
# ttl_type=B vendor_master=data/VendorMaster_full.csv
# chain_width=4 views_early=Y caffeinate=on
# expanded_report_workers=4 report_sort_width=4
# git=345cae8 dirty_files=1
# host=Kips-MBP cpus=4 total_kib=16777216 available_kib=9599344 available_source=vm_stat_free_inactive_purgeable usable_kib=9599344 reserve_cpus=0 job_cpus=1 reserve_mib=0 job_allowance_mib=2048 detected_slots=4 shared_slots=4 admission_dir=/Users/ktwitchell001/workspace/va_fresh_logs/admission_20261204_072521
# admission_memory=planning_allowance_not_process_tree_rss_or_enforced_limit
chain_start_fy05,1796395583,2026-12-04 07:46:23
chain_start_fy04,1796395743,2026-12-04 07:49:03
chain_start_fy03,1796395833,2026-12-04 07:50:33
chain_start_fy06,1796396093,2026-12-04 07:54:53
chain_end_fy05,1796398194,2026-12-04 08:29:54
chain_start_fy07,1796398194,2026-12-04 08:29:54
report_sort_start_fy05,1796398194,2026-12-04 08:29:54
chain_end_fy03,1796399155,2026-12-04 08:45:55
chain_start_fy08,1796399155,2026-12-04 08:45:56
report_sort_start_fy03,1796399156,2026-12-04 08:45:56
chain_end_fy07,1796399645,2026-12-04 08:54:05
chain_start_fy09,1796399645,2026-12-04 08:54:05
report_sort_start_fy07,1796399645,2026-12-04 08:54:05
prep_all_done,1796400152,2026-12-04 09:02:32
chain_all_done,1796400152,2026-12-04 09:02:33
views_all_done,1796400153,2026-12-04 09:02:33
corpus_end_FAILED,1796400153,2026-12-04 09:02:33
```
