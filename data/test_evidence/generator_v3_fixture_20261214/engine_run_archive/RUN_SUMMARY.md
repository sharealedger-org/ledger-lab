# Full Corpus Run Summary: gen_v3_fixture_check

- **Run Tag / Timestamp**: `gen_v3_fixture_check`
- **Source Root**: `/Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/gen_v3/exp/output`
- **Logs Root**: `/Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/gen_v3/exp/logs`
- **Archived Date**: 2026-12-14 15:26:26

## Reconciliation Controls Summary

```csv
run_id,check_id,scope,partition_id,expected_value,actual_value,delta,rows_checked,status,failure_reason
"run_20261214_150550_9891","sje_balance","fixture","SortedJEFY31merged","0","0.00","0.00","33448","PASS",""
"run_20261214_150725_22880","sje_balance","fixture","SortedJEFY31merged","0","0.00","0.00","33448","PASS",""
"run_20261214_150725_22880","ledger_balance","fixture","ledger_fy2031","0","0.00","0.00","32418","PASS",""
"run_20261214_150550_9899","sje_balance","fixture","SortedJEFY32merged","0","0.00","0.00","31644","PASS",""
"run_20261214_150813_30535","sje_balance","fixture","SortedJEFY32merged","0","0.00","0.00","31644","PASS",""
"run_20261214_150813_30535","ledger_balance","fixture","ledger_fy2032","0","0.00","0.00","30674","PASS",""
"run_20261214_150550_9905","sje_balance","fixture","SortedJEFY33merged","0","-0.00","0.00","34618","PASS",""
"run_20261214_150814_30608","sje_balance","fixture","SortedJEFY33merged","0","-0.00","0.00","34618","PASS",""
"run_20261214_150814_30608","ledger_balance","fixture","ledger_fy2033","0","0.00","0.00","33598","PASS",""
"run_20261214_150636_15224","sje_balance","fixture","SortedJEFY34merged","0","-0.00","0.00","36208","PASS",""
"run_20261214_150901_36821","sje_balance","fixture","SortedJEFY34merged","0","-0.00","0.00","36208","PASS",""
"run_20261214_150901_36821","ledger_balance","fixture","ledger_fy2034","0","0.00","0.00","35166","PASS",""
"run_20261214_150635_15021","sje_balance","fixture","SortedJEFY35merged","0","-0.00","0.00","36972","PASS",""
"run_20261214_150838_34509","sje_balance","fixture","SortedJEFY35merged","0","-0.00","0.00","36972","PASS",""
"run_20261214_150838_34509","ledger_balance","fixture","ledger_fy2035","0","0.00","0.00","35838","PASS",""
"run_20261214_150635_15039","sje_balance","fixture","SortedJEFY36merged","0","0.00","0.00","39112","PASS",""
"run_20261214_150836_34265","sje_balance","fixture","SortedJEFY36merged","0","0.00","0.00","39112","PASS",""
"run_20261214_150836_34265","ledger_balance","fixture","ledger_fy2036","0","0.00","0.00","37958","PASS",""
"run_20261214_150724_22582","sje_balance","fixture","SortedJEFY37merged","0","0.00","0.00","39688","PASS",""
"run_20261214_150858_36540","sje_balance","fixture","SortedJEFY37merged","0","0.00","0.00","39688","PASS",""
"run_20261214_150858_36540","ledger_balance","fixture","ledger_fy2037","0","0.00","0.00","38598","PASS",""
"run_20261214_150749_25888","sje_balance","fixture","SortedJEFY38merged","0","-0.00","0.00","40792","PASS",""
"run_20261214_150916_39333","sje_balance","fixture","SortedJEFY38merged","0","-0.00","0.00","40792","PASS",""
"run_20261214_150916_39333","ledger_balance","fixture","ledger_fy2038","0","0.00","0.00","39608","PASS",""
"run_20261214_150725_22698","sje_balance","fixture","SortedJEFY39merged","0","-0.00","0.00","37430","PASS",""
"run_20261214_150923_40066","sje_balance","fixture","SortedJEFY39merged","0","-0.00","0.00","37430","PASS",""
"run_20261214_150923_40066","ledger_balance","fixture","ledger_fy2039","0","0.00","0.00","36410","PASS",""
"run_20261214_150835_34150","sje_balance","fixture","SortedJEFY40merged","0","0.00","0.00","34944","PASS",""
"run_20261214_150936_41469","sje_balance","fixture","SortedJEFY40merged","0","0.00","0.00","34944","PASS",""
"run_20261214_150936_41469","ledger_balance","fixture","ledger_fy2040","0","0.00","0.00","33866","PASS",""
```

## Cost Surface Summary

```csv
"run_id","run_timestamp","curve","config_description","years","steps",total_compute_s,total_storage_bytes,master_file_count,total_cost_proxy,"capability_layer","period_granularity","materialization_scope",ledger_row_count,ldgr_file_bytes,view_file_bytes,permutation_rows,permutation_capacity
"run_20261214_150550_9891","2026-12-14 15:05:50","CCP2","fullcorpus-prep-B-fy31","31","ttl,2p,2m",37,30620273,0,67.62,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261214_150725_22880","2026-12-14 15:07:26","CCP1","fullcorpus-run2-chain-fy31","31","3",16,40243492,0,56.24,"CCP1","monthly","unspecified",32418,9599688,0,0,0
"run_20261214_150550_9899","2026-12-14 15:05:50","CCP2","fullcorpus-prep-B-fy32","32","ttl,2p,2m",38,28956163,0,66.96,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261214_150813_30535","2026-12-14 15:08:14","CCP1","fullcorpus-run2-chain-fy32","32","3",14,38071985,0,52.07,"CCP1","monthly","unspecified",30674,9092298,0,0,0
"run_20261214_150550_9905","2026-12-14 15:05:50","CCP2","fullcorpus-prep-B-fy33","33","ttl,2p,2m",39,31691613,0,70.69,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261214_150814_30608","2026-12-14 15:08:14","CCP1","fullcorpus-run2-chain-fy33","33","3",14,41656605,0,55.66,"CCP1","monthly","unspecified",33598,9941447,0,0,0
"run_20261214_150636_15224","2026-12-14 15:06:36","CCP2","fullcorpus-prep-B-fy34","34","ttl,2p,2m",40,33144957,0,73.14,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261214_150901_36821","2026-12-14 15:09:02","CCP1","fullcorpus-run2-chain-fy34","34","3",13,43570474,0,56.57,"CCP1","monthly","unspecified",35166,10401892,0,0,0
"run_20261214_150635_15021","2026-12-14 15:06:35","CCP2","fullcorpus-prep-B-fy35","35","ttl,2p,2m",42,33831123,0,75.83,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261214_150838_34509","2026-12-14 15:08:39","CCP1","fullcorpus-run2-chain-fy35","35","3",14,44448887,0,58.45,"CCP1","monthly","unspecified",35838,10594134,0,0,0
"run_20261214_150635_15039","2026-12-14 15:06:35","CCP2","fullcorpus-prep-B-fy36","36","ttl,2p,2m",42,35792044,0,77.79,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261214_150836_34265","2026-12-14 15:08:37","CCP1","fullcorpus-run2-chain-fy36","36","3",14,47046473,0,61.05,"CCP1","monthly","unspecified",37958,11230798,0,0,0
"run_20261214_150724_22582","2026-12-14 15:07:24","CCP2","fullcorpus-prep-B-fy37","37","ttl,2p,2m",40,36346493,0,76.35,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261214_150858_36540","2026-12-14 15:08:59","CCP1","fullcorpus-run2-chain-fy37","37","3",14,47763895,0,61.76,"CCP1","monthly","unspecified",38598,11393770,0,0,0
"run_20261214_150749_25888","2026-12-14 15:07:49","CCP2","fullcorpus-prep-B-fy38","38","ttl,2p,2m",37,37334695,0,74.33,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261214_150916_39333","2026-12-14 15:09:16","CCP1","fullcorpus-run2-chain-fy38","38","3",12,49052616,0,61.05,"CCP1","monthly","unspecified",39608,11694031,0,0,0
"run_20261214_150725_22698","2026-12-14 15:07:25","CCP2","fullcorpus-prep-B-fy39","39","ttl,2p,2m",40,34279497,0,74.28,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261214_150923_40066","2026-12-14 15:09:24","CCP1","fullcorpus-run2-chain-fy39","39","3",12,45078963,0,57.08,"CCP1","monthly","unspecified",36410,10775836,0,0,0
"run_20261214_150835_34150","2026-12-14 15:08:35","CCP2","fullcorpus-prep-B-fy40","40","ttl,2p,2m",30,31982660,0,61.98,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261214_150936_41469","2026-12-14 15:09:36","CCP1","fullcorpus-run2-chain-fy40","40","3",9,42020651,0,51.02,"CCP1","monthly","unspecified",33866,10014381,0,0,0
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
```

## Wallclock Execution Timeline

```csv
No wallclock record found.
```
