# Full Corpus Run Summary: 20261215_032134

- **Run Tag / Timestamp**: `20261215_032134`
- **Source Root**: `/Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/viewE_synth40k_out`
- **Logs Root**: `/Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/viewE_synth40k_logs`
- **Archived Date**: 2026-12-15 03:41:17

## Reconciliation Controls Summary

```csv
run_id,check_id,scope,partition_id,expected_value,actual_value,delta,rows_checked,status,failure_reason
"run_20261215_032150_54488","sje_balance","fixture","SortedJEFY31merged","0","0.00","0.00","669088","PASS",""
"run_20261215_032606_67041","sje_balance","fixture","SortedJEFY31merged","0","0.00","0.00","669088","PASS",""
"run_20261215_032606_67041","ledger_balance","fixture","ledger_fy2031","0","0.00","0.00","649044","PASS",""
"run_20261215_032150_54492","sje_balance","fixture","SortedJEFY32merged","0","0.00","0.00","690490","PASS",""
"run_20261215_033000_2834","sje_balance","fixture","SortedJEFY32merged","0","0.00","0.00","690490","PASS",""
"run_20261215_033000_2834","ledger_balance","fixture","ledger_fy2032","0","0.00","0.00","669628","PASS",""
"run_20261215_032150_54502","sje_balance","fixture","SortedJEFY33merged","0","-0.00","0.00","718656","PASS",""
"run_20261215_033015_5588","sje_balance","fixture","SortedJEFY33merged","0","-0.00","0.00","718656","PASS",""
"run_20261215_033015_5588","ledger_balance","fixture","ledger_fy2033","0","0.00","0.00","696476","PASS",""
"run_20261215_032150_54522","sje_balance","fixture","SortedJEFY34merged","0","0.00","0.00","742608","PASS",""
"run_20261215_033356_34704","sje_balance","fixture","SortedJEFY34merged","0","0.00","0.00","742608","PASS",""
"run_20261215_033356_34704","ledger_balance","fixture","ledger_fy2034","0","0.00","0.00","719736","PASS",""
"run_20261215_032554_66320","sje_balance","fixture","SortedJEFY35merged","0","0.00","0.00","765852","PASS",""
"run_20261215_033335_32226","sje_balance","fixture","SortedJEFY35merged","0","0.00","0.00","765852","PASS",""
"run_20261215_033335_32226","ledger_balance","fixture","ledger_fy2035","0","0.00","0.00","742170","PASS",""
"run_20261215_032554_66393","sje_balance","fixture","SortedJEFY36merged","0","-0.00","0.00","792220","PASS",""
"run_20261215_033408_36429","sje_balance","fixture","SortedJEFY36merged","0","-0.00","0.00","792220","PASS",""
"run_20261215_033408_36429","ledger_balance","fixture","ledger_fy2036","0","0.00","0.00","767544","PASS",""
"run_20261215_032600_66551","sje_balance","fixture","SortedJEFY37merged","0","0.00","0.00","795258","PASS",""
"run_20261215_033704_53465","sje_balance","fixture","SortedJEFY37merged","0","0.00","0.00","795258","PASS",""
"run_20261215_033704_53465","ledger_balance","fixture","ledger_fy2037","0","0.00","0.00","771358","PASS",""
"run_20261215_033343_34302","sje_balance","fixture","SortedJEFY38merged","0","0.00","0.00","806548","PASS",""
"run_20261215_033728_56126","sje_balance","fixture","SortedJEFY38merged","0","0.00","0.00","806548","PASS",""
"run_20261215_033728_56126","ledger_balance","fixture","ledger_fy2038","0","0.00","0.00","781972","PASS",""
"run_20261215_032958_2518","sje_balance","fixture","SortedJEFY39merged","0","0.00","0.00","737940","PASS",""
"run_20261215_033723_55816","sje_balance","fixture","SortedJEFY39merged","0","0.00","0.00","737940","PASS",""
"run_20261215_033723_55816","ledger_balance","fixture","ledger_fy2039","0","0.00","0.00","715444","PASS",""
"run_20261215_033015_5698","sje_balance","fixture","SortedJEFY40merged","0","0.00","0.00","674152","PASS",""
"run_20261215_033949_70061","sje_balance","fixture","SortedJEFY40merged","0","0.00","0.00","674152","PASS",""
"run_20261215_033949_70061","ledger_balance","fixture","ledger_fy2040","0","0.00","0.00","654342","PASS",""
```

## Cost Surface Summary

```csv
"run_id","run_timestamp","curve","config_description","years","steps",total_compute_s,total_storage_bytes,master_file_count,total_cost_proxy,"capability_layer","period_granularity","materialization_scope",ledger_row_count,ldgr_file_bytes,view_file_bytes,permutation_rows,permutation_capacity
"run_20261215_032150_54488","2026-12-15 03:21:50","CCP2","fullcorpus-prep-B-fy31","31","ttl,2p,2m",197,615602470,0,812.60,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261215_032606_67041","2026-12-15 03:26:07","CCP1","fullcorpus-run2-chain-fy31","31","3",141,807773524,0,948.77,"CCP1","monthly","unspecified",649044,192145969,0,0,0
"run_20261215_032150_54492","2026-12-15 03:21:50","CCP2","fullcorpus-prep-B-fy32","32","ttl,2p,2m",197,635190612,0,832.19,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261215_033000_2834","2026-12-15 03:30:01","CCP1","fullcorpus-run2-chain-fy32","32","3",131,833373684,0,964.37,"CCP1","monthly","unspecified",669628,198157988,0,0,0
"run_20261215_032150_54502","2026-12-15 03:21:50","CCP2","fullcorpus-prep-B-fy33","33","ttl,2p,2m",200,661169283,0,861.17,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261215_033015_5588","2026-12-15 03:30:16","CCP1","fullcorpus-run2-chain-fy33","33","3",124,867172656,0,991.17,"CCP1","monthly","unspecified",696476,205978284,0,0,0
"run_20261215_032150_54522","2026-12-15 03:21:50","CCP2","fullcorpus-prep-B-fy34","34","ttl,2p,2m",204,683154335,0,887.15,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261215_033356_34704","2026-12-15 03:33:57","CCP1","fullcorpus-run2-chain-fy34","34","3",109,896039442,0,1005.04,"CCP1","monthly","unspecified",719736,212860005,0,0,0
"run_20261215_032554_66320","2026-12-15 03:25:54","CCP2","fullcorpus-prep-B-fy35","35","ttl,2p,2m",180,704624624,0,884.62,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261215_033335_32226","2026-12-15 03:33:36","CCP1","fullcorpus-run2-chain-fy35","35","3",122,924047036,0,1046.05,"CCP1","monthly","unspecified",742170,219397309,0,0,0
"run_20261215_032554_66393","2026-12-15 03:25:54","CCP2","fullcorpus-prep-B-fy36","36","ttl,2p,2m",180,728760736,0,908.76,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261215_033408_36429","2026-12-15 03:34:09","CCP1","fullcorpus-run2-chain-fy36","36","3",114,955602046,0,1069.60,"CCP1","monthly","unspecified",767544,226816197,0,0,0
"run_20261215_032600_66551","2026-12-15 03:26:00","CCP2","fullcorpus-prep-B-fy37","37","ttl,2p,2m",184,731927588,0,915.93,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261215_033704_53465","2026-12-15 03:37:05","CCP1","fullcorpus-run2-chain-fy37","37","3",102,959857278,0,1061.86,"CCP1","monthly","unspecified",771358,227904574,0,0,0
"run_20261215_033343_34302","2026-12-15 03:33:43","CCP2","fullcorpus-prep-B-fy38","38","ttl,2p,2m",143,742024218,0,885.02,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261215_033728_56126","2026-12-15 03:37:29","CCP1","fullcorpus-run2-chain-fy38","38","3",104,973112861,0,1077.11,"CCP1","monthly","unspecified",781972,231063527,0,0,0
"run_20261215_032958_2518","2026-12-15 03:29:58","CCP2","fullcorpus-prep-B-fy39","39","ttl,2p,2m",167,678845413,0,845.85,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261215_033723_55816","2026-12-15 03:37:24","CCP1","fullcorpus-run2-chain-fy39","39","3",97,890424546,0,987.42,"CCP1","monthly","unspecified",715444,211554097,0,0,0
"run_20261215_033015_5698","2026-12-15 03:30:15","CCP2","fullcorpus-prep-B-fy40","40","ttl,2p,2m",150,620354724,0,770.35,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261215_033949_70061","2026-12-15 03:39:49","CCP1","fullcorpus-run2-chain-fy40","40","3",48,814109395,0,862.11,"CCP1","monthly","unspecified",654342,193729647,0,0,0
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
event,epoch_s,local_time
# generation_retention=deferred_until_after_aim
corpus_start,1797330110,2026-12-15 03:21:50
# years=31,32,33,34,35,36,37,38,39,40 lanes=4 periodGranularity=monthly il_layout=expanded
# ttl_type=B vendor_master=/Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/encoding_v3_40000_20261215/inputs/VendorMaster.csv vendor_master_rows=n/a
# chain_width=4 views_early=Y caffeinate=on
# git= dirty_files=0
# host=Kips-MBP cpus=4 total_kib=16777216 available_kib=10131344 available_source=vm_stat_free_inactive_purgeable usable_kib=10131344 reserve_cpus=0 job_cpus=1 reserve_mib=0 job_allowance_mib=2048 detected_slots=4 shared_slots=4 admission_dir=/Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/viewE_synth40k_logs/admission_20261215_032134
# admission_memory=planning_allowance_not_process_tree_rss_or_enforced_limit
chain_start_fy32,1797330360,2026-12-15 03:26:00
chain_start_fy31,1797330360,2026-12-15 03:26:00
chain_start_fy33,1797330360,2026-12-15 03:26:00
chain_start_fy34,1797330370,2026-12-15 03:26:10
chain_end_fy31,1797330595,2026-12-15 03:29:55
il_controls_start_fy31,1797330595,2026-12-15 03:29:55
il_controls_end_fy31,1797330615,2026-12-15 03:30:15
chain_start_fy35,1797330615,2026-12-15 03:30:15
chain_end_fy32,1797330815,2026-12-15 03:33:35
il_controls_start_fy32,1797330815,2026-12-15 03:33:35
chain_end_fy33,1797330827,2026-12-15 03:33:47
il_controls_start_fy33,1797330827,2026-12-15 03:33:47
il_controls_end_fy32,1797330836,2026-12-15 03:33:56
chain_start_fy36,1797330836,2026-12-15 03:33:56
il_controls_end_fy33,1797330847,2026-12-15 03:34:07
chain_start_fy37,1797330848,2026-12-15 03:34:08
chain_end_fy35,1797331020,2026-12-15 03:37:00
il_controls_start_fy35,1797331020,2026-12-15 03:37:00
prep_all_done,1797331024,2026-12-15 03:37:04
chain_end_fy34,1797331025,2026-12-15 03:37:05
il_controls_start_fy34,1797331025,2026-12-15 03:37:05
views_start,1797331031,2026-12-15 03:37:11
il_controls_end_fy35,1797331036,2026-12-15 03:37:16
chain_start_fy38,1797331036,2026-12-15 03:37:16
il_controls_end_fy34,1797331043,2026-12-15 03:37:23
chain_start_fy39,1797331043,2026-12-15 03:37:23
chain_end_fy36,1797331048,2026-12-15 03:37:28
il_controls_start_fy36,1797331048,2026-12-15 03:37:28
views_end,1797331177,2026-12-15 03:39:37
il_controls_end_fy36,1797331189,2026-12-15 03:39:49
chain_start_fy40,1797331189,2026-12-15 03:39:49
chain_end_fy37,1797331208,2026-12-15 03:40:08
il_controls_start_fy37,1797331208,2026-12-15 03:40:08
chain_end_fy39,1797331215,2026-12-15 03:40:15
il_controls_start_fy39,1797331215,2026-12-15 03:40:15
il_controls_end_fy37,1797331221,2026-12-15 03:40:21
il_controls_end_fy39,1797331225,2026-12-15 03:40:25
chain_end_fy38,1797331228,2026-12-15 03:40:28
il_controls_start_fy38,1797331228,2026-12-15 03:40:28
il_controls_end_fy38,1797331234,2026-12-15 03:40:34
chain_end_fy40,1797331270,2026-12-15 03:41:10
il_controls_start_fy40,1797331270,2026-12-15 03:41:10
il_controls_end_fy40,1797331275,2026-12-15 03:41:15
chain_all_done,1797331275,2026-12-15 03:41:15
views_all_done,1797331275,2026-12-15 03:41:15
synthetic_financial_checks_start,1797331275,2026-12-15 03:41:15
synthetic_financial_checks_end,1797331276,2026-12-15 03:41:16
corpus_end,1797331276,2026-12-15 03:41:16
```
