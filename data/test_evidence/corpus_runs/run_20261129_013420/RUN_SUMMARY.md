# Full Corpus Run Summary: 20261129_013420

- **Run Tag / Timestamp**: `20261129_013420`
- **Source Root**: `/g/ledger-lab-runtime-data/phase2-windows-synthetic-20261128-restart/monthly-measured-1/output`
- **Logs Root**: `/g/ledger-lab-runtime-data/phase2-windows-synthetic-20261128-restart/monthly-measured-1/financial-logs`
- **Archived Date**: 2026-11-29 01:39:55

## Reconciliation Controls Summary

```csv
run_id,check_id,scope,partition_id,expected_value,actual_value,delta,rows_checked,status,failure_reason
"run_20261129_013422_733","sje_balance","fixture","SortedJEFY31merged","0","0.00","0.00","342242","PASS",""
"run_20261129_013650_18576","sje_balance","fixture","SortedJEFY31merged","0","0.00","0.00","342242","PASS",""
"run_20261129_013650_18576","ledger_balance","fixture","ledger_fy2031","0","0.00","0.00","141996","PASS",""
"run_20261129_013422_742","sje_balance","fixture","SortedJEFY32merged","0","-0.00","-0.00","343068","PASS",""
"run_20261129_013732_22567","sje_balance","fixture","SortedJEFY32merged","0","-0.00","-0.00","343068","PASS",""
"run_20261129_013732_22567","ledger_balance","fixture","ledger_fy2032","0","-0.00","-0.00","143020","PASS",""
"run_20261129_013422_748","sje_balance","fixture","SortedJEFY33merged","0","0.00","0.00","341784","PASS",""
"run_20261129_013805_25255","sje_balance","fixture","SortedJEFY33merged","0","0.00","0.00","341784","PASS",""
"run_20261129_013805_25255","ledger_balance","fixture","ledger_fy2033","0","0.00","0.00","141470","PASS",""
"run_20261129_013422_753","sje_balance","fixture","SortedJEFY34merged","0","-0.00","-0.00","342672","PASS",""
"run_20261129_013836_26800","sje_balance","fixture","SortedJEFY34merged","0","-0.00","-0.00","342672","PASS",""
"run_20261129_013836_26800","ledger_balance","fixture","ledger_fy2034","0","0.00","0.00","142180","PASS",""
"run_20261129_013422_764","sje_balance","fixture","SortedJEFY35merged","0","-0.00","-0.00","341462","PASS",""
"run_20261129_013913_28454","sje_balance","fixture","SortedJEFY35merged","0","-0.00","-0.00","341462","PASS",""
"run_20261129_013913_28454","ledger_balance","fixture","ledger_fy2035","0","0.00","0.00","141602","PASS",""
"run_20261129_013422_768","sje_balance","fixture","SortedJEFY36merged","0","0.00","0.00","342950","PASS",""
"run_20261129_013422_780","sje_balance","fixture","SortedJEFY37merged","0","0.00","0.00","342394","PASS",""
"run_20261129_013422_804","sje_balance","fixture","SortedJEFY38merged","0","0.00","0.00","340228","PASS",""
"run_20261129_013422_805","sje_balance","fixture","SortedJEFY39merged","0","0.00","0.00","342324","PASS",""
"run_20261129_013422_814","sje_balance","fixture","SortedJEFY40merged","0","-0.00","-0.00","343140","PASS",""
"run_20261129_013422_829","sje_balance","fixture","SortedJEFY41merged","0","0.00","0.00","342556","PASS",""
"run_20261129_013422_850","sje_balance","fixture","SortedJEFY42merged","0","-0.00","-0.00","341664","PASS",""
"run_20261129_013648_18129","sje_balance","fixture","SortedJEFY43merged","0","0.00","0.00","342380","PASS",""
"run_20261129_013648_18168","sje_balance","fixture","SortedJEFY44merged","0","-0.00","-0.00","341008","PASS",""
```

## Cost Surface Summary

```csv
"run_id","run_timestamp","curve","config_description","years","steps",total_compute_s,total_storage_bytes,master_file_count,total_cost_proxy,"capability_layer","period_granularity","materialization_scope",ledger_row_count,ldgr_file_bytes,view_file_bytes,permutation_rows,permutation_capacity
"run_20261129_013422_733","2026-11-29 01:34:22","CCP2","fullcorpus-prep-B-fy31","31","ttl,2p,2m",44,277675051,0,321.68,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013650_18576","2026-11-29 01:36:56","CCP1","fullcorpus-run2-chain-fy31","31","3,20,21",11,304268346,0,315.27,"CCP1","monthly","unspecified",141996,26569351,0,141996,477727819449498733
"run_20261129_013422_742","2026-11-29 01:34:22","CCP2","fullcorpus-prep-B-fy32","32","ttl,2p,2m",42,278432505,0,320.43,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013732_22567","2026-11-29 01:37:35","CCP1","fullcorpus-run2-chain-fy32","32","3,20,21",9,305239249,0,314.24,"CCP1","monthly","unspecified",143020,26782805,0,143020,485319117400221947
"run_20261129_013422_748","2026-11-29 01:34:22","CCP2","fullcorpus-prep-B-fy33","33","ttl,2p,2m",60,277319720,0,337.32,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013805_25255","2026-11-29 01:38:07","CCP1","fullcorpus-run2-chain-fy33","33","3,20,21",8,303792429,0,311.79,"CCP1","monthly","unspecified",141470,26448766,0,141470,474904408717956418
"run_20261129_013422_753","2026-11-29 01:34:22","CCP2","fullcorpus-prep-B-fy34","34","ttl,2p,2m",59,278072679,0,337.07,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013836_26800","2026-11-29 01:38:38","CCP1","fullcorpus-run2-chain-fy34","34","3,20,21",10,304690403,0,314.69,"CCP1","monthly","unspecified",142180,26593781,0,142180,477087426773578844
"run_20261129_013422_764","2026-11-29 01:34:22","CCP2","fullcorpus-prep-B-fy35","35","ttl,2p,2m",59,277131757,0,336.13,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013913_28454","2026-11-29 01:39:16","CCP1","fullcorpus-run2-chain-fy35","35","3,20,21",8,303647544,0,311.65,"CCP1","monthly","unspecified",141602,26491850,0,141602,472757802604716748
"run_20261129_013422_768","2026-11-29 01:34:22","CCP2","fullcorpus-prep-B-fy36","36","ttl,2p,2m",56,278448130,0,334.45,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013422_780","2026-11-29 01:34:22","CCP2","fullcorpus-prep-B-fy37","37","ttl,2p,2m",59,277876162,0,336.88,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013422_804","2026-11-29 01:34:22","CCP2","fullcorpus-prep-B-fy38","38","ttl,2p,2m",59,276167616,0,335.17,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013422_805","2026-11-29 01:34:22","CCP2","fullcorpus-prep-B-fy39","39","ttl,2p,2m",51,277919315,0,328.92,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013422_814","2026-11-29 01:34:22","CCP2","fullcorpus-prep-B-fy40","40","ttl,2p,2m",55,278682778,0,333.68,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013422_829","2026-11-29 01:34:23","CCP2","fullcorpus-prep-B-fy41","41","ttl,2p,2m",43,278096273,0,321.10,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013422_850","2026-11-29 01:34:23","CCP2","fullcorpus-prep-B-fy42","42","ttl,2p,2m",51,277358416,0,328.36,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013648_18129","2026-11-29 01:36:48","CCP2","fullcorpus-prep-B-fy43","43","ttl,2p,2m",18,277870423,0,295.87,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_013648_18168","2026-11-29 01:36:48","CCP2","fullcorpus-prep-B-fy44","44","ttl,2p,2m",16,276702702,0,292.70,"CCP2","monthly","unspecified",0,0,0,0,0
```

## Quarantine File Row Counts

```csv
fiscal_year,quarantine_file,rows
FY31,POQuarantineFY31.csv,0
FY32,POQuarantineFY32.csv,0
FY33,POQuarantineFY33.csv,0
FY34,POQuarantineFY34.csv,0
FY35,POQuarantineFY35.csv,0
FY36,POQuarantineFY36.csv,0
FY37,POQuarantineFY37.csv,0
FY38,POQuarantineFY38.csv,0
FY39,POQuarantineFY39.csv,0
FY40,POQuarantineFY40.csv,0
FY41,POQuarantineFY41.csv,0
FY42,POQuarantineFY42.csv,0
FY43,POQuarantineFY43.csv,0
FY44,POQuarantineFY44.csv,0
```

## Wallclock Execution Timeline

```csv
event,epoch_s,local_time
corpus_start,1795941261,2026-11-29 01:34:21
# years=31,32,33,34,35,36,37,38,39,40,41,42,43,44 lanes=12 periodGranularity=monthly
# ttl_type=B vendor_master=/g/ledger-lab-runtime-data/phase2-windows-synthetic-20261128-restart/inputs/VendorMaster.csv
# chain_width=1 views_early=Y caffeinate=off
# git=509d89b dirty_files=20
# host=Quinn-Windows-PC cpus=12
chain_start_fy31,1795941410,2026-11-29 01:36:50
chain_end_fy31,1795941451,2026-11-29 01:37:31
chain_start_fy32,1795941452,2026-11-29 01:37:32
prep_all_done,1795941461,2026-11-29 01:37:41
views_start,1795941463,2026-11-29 01:37:43
views_end,1795941476,2026-11-29 01:37:56
chain_end_fy32,1795941484,2026-11-29 01:38:04
chain_start_fy33,1795941484,2026-11-29 01:38:04
chain_end_fy33,1795941515,2026-11-29 01:38:35
chain_start_fy34,1795941515,2026-11-29 01:38:35
chain_end_fy34,1795941552,2026-11-29 01:39:12
chain_start_fy35,1795941553,2026-11-29 01:39:13
chain_end_fy35,1795941584,2026-11-29 01:39:44
chain_start_fy36,1795941584,2026-11-29 01:39:44
chain_end_fy36,1795941589,2026-11-29 01:39:49
chain_all_done,1795941589,2026-11-29 01:39:49
views_all_done,1795941589,2026-11-29 01:39:49
corpus_end_FAILED,1795941590,2026-11-29 01:39:50
```
