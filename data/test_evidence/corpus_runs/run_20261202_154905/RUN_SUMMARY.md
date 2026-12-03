# Full Corpus Run Summary: 20261202_154905

- **Run Tag / Timestamp**: `20261202_154905`
- **Source Root**: `/Users/ktwitchell001/workspace/va_fresh_root/output_full`
- **Logs Root**: `/Users/ktwitchell001/workspace/va_fresh_logs`
- **Archived Date**: 2026-12-02 17:59:17

## Reconciliation Controls Summary

```csv
run_id,check_id,scope,partition_id,expected_value,actual_value,delta,rows_checked,status,failure_reason
"run_20261202_154905_86652","sje_balance","fixture","SortedJEFY03merged","0","0.00","0.00","13508560","PASS",""
"run_20261202_164912_62779","sje_balance","fixture","SortedJEFY03merged","0","0.00","0.00","13508560","PASS",""
"run_20261202_164912_62779","ledger_balance","fixture","ledger_fy2003","0","0.00","0.00","430996","PASS",""
"run_20261202_154905_86661","sje_balance","fixture","SortedJEFY04merged","0","0.00","0.00","12937896","PASS",""
"run_20261202_171123_66757","sje_balance","fixture","SortedJEFY04merged","0","0.00","0.00","12937896","PASS",""
"run_20261202_171123_66757","ledger_balance","fixture","ledger_fy2004","0","-0.00","0.00","412695","PASS",""
"run_20261202_154905_86681","sje_balance","fixture","SortedJEFY05merged","0","0.00","0.00","11277546","PASS",""
"run_20261202_154905_86694","sje_balance","fixture","SortedJEFY06merged","0","0.00","0.00","15897118","PASS",""
"run_20261202_161651_24993","sje_balance","fixture","SortedJEFY07merged","0","0.00","0.00","18178698","PASS",""
"run_20261202_161952_29143","sje_balance","fixture","SortedJEFY08merged","0","-0.00","0.00","21975494","PASS",""
"run_20261202_162039_31140","sje_balance","fixture","SortedJEFY09merged","0","-0.00","0.00","16669674","PASS",""
"run_20261202_162546_52702","sje_balance","fixture","SortedJEFY10merged","0","-0.00","0.00","20439088","PASS",""
"run_20261202_165930_13198","sje_balance","fixture","SortedJEFY11merged","0","0.00","0.00","21537358","PASS",""
"run_20261202_165031_69157","sje_balance","fixture","SortedJEFY12merged","0","0.00","0.00","22260988","PASS",""
"run_20261202_170325_29869","sje_balance","fixture","SortedJEFY14merged","0","0.00","0.00","22995238","PASS",""
"run_20261202_173454_27913","sje_balance","fixture","SortedJEFY15merged","0","0.00","0.00","21390438","PASS",""
"run_20261202_174102_76579","sje_balance","fixture","SortedJEFY16merged","0","0.00","0.00","20512394","PASS",""
```

## Cost Surface Summary

```csv
"run_id","run_timestamp","curve","config_description","years","steps",total_compute_s,total_storage_bytes,master_file_count,total_cost_proxy,"capability_layer","period_granularity","materialization_scope",ledger_row_count,ldgr_file_bytes,view_file_bytes,permutation_rows,permutation_capacity
"run_20261202_154905_86652","2026-12-02 15:49:05","CCP2","fullcorpus-prep-B-fy03","03","ttl,2p,2m",835,9552164590,0,10387.16,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_164912_62779","2026-12-02 16:49:13","CCP1","fullcorpus-run2-chain-fy03","03","3,20,21",384,9654672109,0,10038.67,"CCP1","monthly","unspecified",430996,65950731,0,430996,3347946575811818
"run_20261202_154905_86661","2026-12-02 15:49:05","CCP2","fullcorpus-prep-B-fy04","04","ttl,2p,2m",833,9162654826,0,9995.65,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_171123_66757","2026-12-02 17:11:24","CCP1","fullcorpus-run2-chain-fy04","04","3,20,21",426,9259573330,0,9685.57,"CCP1","monthly","unspecified",412695,62690153,0,412695,2632104518141013
"run_20261202_154905_86681","2026-12-02 15:49:05","CCP2","fullcorpus-prep-B-fy05","05","ttl,2p,2m",746,8029956377,0,8775.96,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_154905_86694","2026-12-02 15:49:05","CCP2","fullcorpus-prep-B-fy06","06","ttl,2p,2m",1013,11369410477,0,12382.41,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_161651_24993","2026-12-02 16:16:51","CCP2","fullcorpus-prep-B-fy07","07","ttl,2p,2m",855,12970258162,0,13825.26,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_161952_29143","2026-12-02 16:19:52","CCP2","fullcorpus-prep-B-fy08","08","ttl,2p,2m",1026,15654574041,0,16680.57,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_162039_31140","2026-12-02 16:20:39","CCP2","fullcorpus-prep-B-fy09","09","ttl,2p,2m",834,11833849176,0,12667.85,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_162546_52702","2026-12-02 16:25:46","CCP2","fullcorpus-prep-B-fy10","10","ttl,2p,2m",921,14623990730,0,15544.99,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_165930_13198","2026-12-02 16:59:30","CCP2","fullcorpus-prep-B-fy11","11","ttl,2p,2m",1239,15403103846,0,16642.10,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_165031_69157","2026-12-02 16:50:31","CCP2","fullcorpus-prep-B-fy12","12","ttl,2p,2m",1194,15902355489,0,17096.36,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_170325_29869","2026-12-02 17:03:25","CCP2","fullcorpus-prep-B-fy14","14","ttl,2p,2m",1267,17431269455,0,18698.27,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_173454_27913","2026-12-02 17:34:54","CCP2","fullcorpus-prep-B-fy15","15","ttl,2p,2m",668,16207013008,0,16875.01,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261202_174102_76579","2026-12-02 17:41:02","CCP2","fullcorpus-prep-B-fy16","16","ttl,2p,2m",518,15534663343,0,16052.66,"CCP2","monthly","unspecified",0,0,0,0,0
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
FY16,POQuarantineFY16.csv,2803
```

## Wallclock Execution Timeline

```csv
event,epoch_s,local_time
corpus_start,1796251745,2026-12-02 15:49:05
# years=03,04,05,06,07,08,09,10,11,12,13,14,15,16 lanes=4 periodGranularity=monthly
# ttl_type=B vendor_master=data/VendorMaster_full.csv
# chain_width=2 views_early=Y caffeinate=on
# expanded_report_workers=4 report_sort_width=4
# git=cc366af dirty_files=0
# host=Kips-MBP cpus=4 total_kib=16777216 available_kib=9638768 available_source=vm_stat_free_inactive_purgeable usable_kib=9638768 reserve_cpus=0 job_cpus=1 reserve_mib=0 job_allowance_mib=2048 detected_slots=4 shared_slots=4 admission_dir=/Users/ktwitchell001/workspace/va_fresh_logs/admission_20261202_154905
# admission_memory=planning_allowance_not_process_tree_rss_or_enforced_limit
chain_start_fy04,1796253597,2026-12-02 16:19:57
chain_start_fy03,1796253647,2026-12-02 16:20:47
chain_end_fy03,1796256683,2026-12-02 17:11:23
report_sort_start_fy03,1796256683,2026-12-02 17:11:23
chain_start_fy05,1796256683,2026-12-02 17:11:23
chain_end_fy04,1796257781,2026-12-02 17:29:41
report_sort_start_fy04,1796257781,2026-12-02 17:29:41
chain_start_fy06,1796257781,2026-12-02 17:29:41
report_sort_end_fy03,1796258534,2026-12-02 17:42:14
chain_end_fy05,1796258534,2026-12-02 17:42:14
chain_end_fy06,1796258534,2026-12-02 17:42:14
report_sort_end_fy04,1796258534,2026-12-02 17:42:14
prep_all_done,1796259556,2026-12-02 17:59:16
chain_all_done,1796259556,2026-12-02 17:59:16
views_all_done,1796259556,2026-12-02 17:59:16
corpus_end_FAILED,1796259556,2026-12-02 17:59:16
```
