# Full Corpus Run Summary: 20261202_214155

- **Run Tag / Timestamp**: `20261202_214155`
- **Source Root**: `/Users/ktwitchell001/workspace/va_fresh_root/output_full`
- **Logs Root**: `/Users/ktwitchell001/workspace/va_fresh_logs`
- **Archived Date**: 2026-12-03 00:09:47

## Reconciliation Controls Summary

```csv
run_id,check_id,scope,partition_id,expected_value,actual_value,delta,rows_checked,status,failure_reason
"run_20261202_214155_81453","sje_balance","fixture","SortedJEFY03merged","0","0.00","0.00","13508560","PASS",""
"run_20261202_222728_90356","sje_balance","fixture","SortedJEFY03merged","0","0.00","0.00","13508560","PASS",""
"run_20261202_222728_90356","ledger_balance","fixture","ledger_fy2003","0","0.00","0.00","430996","PASS",""
"run_20261202_214155_81462","sje_balance","fixture","SortedJEFY04merged","0","0.00","0.00","12937896","PASS",""
"run_20261202_214155_81476","sje_balance","fixture","SortedJEFY05merged","0","0.00","0.00","11277546","PASS",""
"run_20261202_224333_43235","sje_balance","fixture","SortedJEFY06merged","0","0.00","0.00","15897118","PASS",""
"run_20261202_215929_5907","sje_balance","fixture","SortedJEFY07merged","0","0.00","0.00","18178698","PASS",""
"run_20261202_220149_8616","sje_balance","fixture","SortedJEFY08merged","0","-0.00","0.00","21975494","PASS",""
"run_20261202_220328_12009","sje_balance","fixture","SortedJEFY09merged","0","-0.00","0.00","16669674","PASS",""
"run_20261202_230450_35559","sje_balance","fixture","SortedJEFY10merged","0","-0.00","0.00","20439088","PASS",""
"run_20261202_222905_95826","sje_balance","fixture","SortedJEFY11merged","0","0.00","0.00","21537358","PASS",""
"run_20261202_223640_21097","sje_balance","fixture","SortedJEFY12merged","0","0.00","0.00","22260988","PASS",""
"run_20261202_230848_52230","sje_balance","fixture","SortedJEFY14merged","0","0.00","0.00","22995238","PASS",""
"run_20261202_231210_65684","sje_balance","fixture","SortedJEFY15merged","0","0.00","0.00","21390438","PASS",""
```

## Cost Surface Summary

```csv
"run_id","run_timestamp","curve","config_description","years","steps",total_compute_s,total_storage_bytes,master_file_count,total_cost_proxy,"capability_layer","period_granularity","materialization_scope",ledger_row_count,ldgr_file_bytes,view_file_bytes,permutation_rows,permutation_capacity
"run_20261202_214155_81453","2026-12-02 21:41:55","CCP2","fullcorpus-prep-B-fy03","03","ttl,2p,2m",520,9552164589,0,10072.16,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_222728_90356","2026-12-02 22:27:28","CCP1","fullcorpus-run2-chain-fy03","03","3,20,21",411,9654672106,0,10065.67,"CCP1","monthly","unspecified",430996,65950731,0,430996,3347946575811818
"run_20261202_214155_81462","2026-12-02 21:41:55","CCP2","fullcorpus-prep-B-fy04","04","ttl,2p,2m",472,9162654825,0,9634.65,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_214155_81476","2026-12-02 21:41:55","CCP2","fullcorpus-prep-B-fy05","05","ttl,2p,2m",406,8029956375,0,8435.96,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_224333_43235","2026-12-02 22:43:33","CCP2","fullcorpus-prep-B-fy06","06","ttl,2p,2m",625,11369410476,0,11994.41,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_215929_5907","2026-12-02 21:59:29","CCP2","fullcorpus-prep-B-fy07","07","ttl,2p,2m",775,12970258160,0,13745.26,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_220149_8616","2026-12-02 22:01:49","CCP2","fullcorpus-prep-B-fy08","08","ttl,2p,2m",929,15654574037,0,16583.57,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_220328_12009","2026-12-02 22:03:28","CCP2","fullcorpus-prep-B-fy09","09","ttl,2p,2m",782,11833849176,0,12615.85,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_230450_35559","2026-12-02 23:04:50","CCP2","fullcorpus-prep-B-fy10","10","ttl,2p,2m",809,14623990730,0,15432.99,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_222905_95826","2026-12-02 22:29:05","CCP2","fullcorpus-prep-B-fy11","11","ttl,2p,2m",879,15403103843,0,16282.10,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_223640_21097","2026-12-02 22:36:40","CCP2","fullcorpus-prep-B-fy12","12","ttl,2p,2m",815,15902355488,0,16717.36,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_230848_52230","2026-12-02 23:08:48","CCP2","fullcorpus-prep-B-fy14","14","ttl,2p,2m",975,17431269455,0,18406.27,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_231210_65684","2026-12-02 23:12:10","CCP2","fullcorpus-prep-B-fy15","15","ttl,2p,2m",930,16207013010,0,17137.01,"CCP2","monthly","unspecified",0,0,0,0,0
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
FY11,POQuarantineFY11.csv,4253
FY12,POQuarantineFY12.csv,5742
FY14,POQuarantineFY14.csv,2476
FY15,POQuarantineFY15.csv,2667
```

## Wallclock Execution Timeline

```csv
event,epoch_s,local_time
corpus_start,1796272915,2026-12-02 21:41:55
# years=03,04,05,06,07,08,09,10,11,12,13,14,15,16 lanes=4 periodGranularity=monthly
# ttl_type=B vendor_master=data/VendorMaster_full.csv
# chain_width=2 views_early=Y caffeinate=on
# expanded_report_workers=4 report_sort_width=4
# git=7f842ed dirty_files=1
# host=Kips-MBP cpus=4 total_kib=16777216 available_kib=8087560 available_source=vm_stat_free_inactive_purgeable usable_kib=8087560 reserve_cpus=0 job_cpus=1 reserve_mib=0 job_allowance_mib=2048 detected_slots=3 shared_slots=3 admission_dir=/Users/ktwitchell001/workspace/va_fresh_logs/admission_20261202_214155
# admission_memory=planning_allowance_not_process_tree_rss_or_enforced_limit
chain_start_fy04,1796274117,2026-12-02 22:01:57
chain_start_fy03,1796274217,2026-12-02 22:03:37
chain_end_fy03,1796276612,2026-12-02 22:43:32
chain_start_fy05,1796276613,2026-12-02 22:43:33
report_sort_start_fy03,1796276613,2026-12-02 22:43:33
report_sort_end_fy03,1796281782,2026-12-03 00:09:43
chain_end_fy05,1796281783,2026-12-03 00:09:43
chain_end_fy04,1796281783,2026-12-03 00:09:43
prep_all_done,1796281785,2026-12-03 00:09:45
chain_all_done,1796281785,2026-12-03 00:09:45
views_all_done,1796281785,2026-12-03 00:09:45
corpus_end_FAILED,1796281785,2026-12-03 00:09:45
```
