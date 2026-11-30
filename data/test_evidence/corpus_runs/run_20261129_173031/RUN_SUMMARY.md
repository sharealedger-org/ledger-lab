# Full Corpus Run Summary: 20261129_173031

**Recovered 5v output:** The separately timed 4 GiB pass verified coverage of
all 14 committed merged journals (226,029,838 rows, 0 short rows) and wrote
7,282,516 rows across the four legacy views. Engine time was 1,007 seconds.
See G:/ledger-lab-runtime-data/windows-full-corpus-c0d884c-views-4g/logs/launcher.log.
The financial wall time was 52m17s. The archive's optional corpus_totals.csv
was unavailable after the Python launcher failed.

**View coverage correction:** The original Windows 5v invocation returned exit 0 after reading only FY2003 (11,738,914 rows). Its timing and views_cost_surface.csv represent that partial view pass. The financial stages completed for all 14 fiscal years. A separate 5v recovery uses all 14 committed journal directories at G:/ledger-lab-runtime-data/windows-full-corpus-c0d884c-views-retry.

- **Run Tag / Timestamp**: `20261129_173031`
- **Source Root**: `/g/ledger-lab-runtime-data/windows-full-corpus-c0d884c-run1-retry/output`
- **Logs Root**: `/g/ledger-lab-runtime-data/windows-full-corpus-c0d884c-run1-retry/logs`
- **Archived Date**: 2026-11-29 18:22:55

## Reconciliation Controls Summary

```csv
run_id,check_id,scope,partition_id,expected_value,actual_value,delta,rows_checked,status,failure_reason
"run_20261129_173032_1871","sje_balance","fixture","SortedJEFY03merged","0","-0.00","-0.00","11738914","PASS",""
"run_20261129_173756_7667","sje_balance","fixture","SortedJEFY03merged","0","-0.00","-0.00","11738914","PASS",""
"run_20261129_173756_7667","ledger_balance","fixture","ledger_fy2003","0","0.00","0.00","449579","PASS",""
"run_20261129_173032_1877","sje_balance","fixture","SortedJEFY04merged","0","-0.00","-0.00","11204772","PASS",""
"run_20261129_173735_7313","sje_balance","fixture","SortedJEFY04merged","0","-0.00","-0.00","11204772","PASS",""
"run_20261129_173735_7313","ledger_balance","fixture","ledger_fy2004","0","-0.00","-0.00","425375","PASS",""
"run_20261129_173032_1884","sje_balance","fixture","SortedJEFY05merged","0","0.00","0.00","9425114","PASS",""
"run_20261129_174247_9727","sje_balance","fixture","SortedJEFY05merged","0","0.00","0.00","9425114","PASS",""
"run_20261129_174247_9727","ledger_balance","fixture","ledger_fy2005","0","0.00","0.00","417785","PASS",""
"run_20261129_173032_1891","sje_balance","fixture","SortedJEFY06merged","0","-0.00","-0.00","14020472","PASS",""
"run_20261129_174328_10106","sje_balance","fixture","SortedJEFY06merged","0","-0.00","-0.00","14020472","PASS",""
"run_20261129_174328_10106","ledger_balance","fixture","ledger_fy2006","0","-0.00","-0.00","875599","PASS",""
"run_20261129_173643_6245","sje_balance","fixture","SortedJEFY07merged","0","0.00","0.00","15647304","PASS",""
"run_20261129_174818_14844","sje_balance","fixture","SortedJEFY07merged","0","0.00","0.00","15647304","PASS",""
"run_20261129_174818_14844","ledger_balance","fixture","ledger_fy2007","0","0.00","0.00","895083","PASS",""
"run_20261129_173731_7206","sje_balance","fixture","SortedJEFY08merged","0","0.00","0.00","19132792","PASS",""
"run_20261129_175127_17393","sje_balance","fixture","SortedJEFY08merged","0","0.00","0.00","19132792","PASS",""
"run_20261129_175127_17393","ledger_balance","fixture","ledger_fy2008","0","0.00","0.00","924416","PASS",""
"run_20261129_173752_7608","sje_balance","fixture","SortedJEFY09merged","0","-0.00","-0.00","13820546","PASS",""
"run_20261129_175514_18792","sje_balance","fixture","SortedJEFY09merged","0","-0.00","-0.00","13820546","PASS",""
"run_20261129_175514_18792","ledger_balance","fixture","ledger_fy2009","0","-0.00","-0.00","394234","PASS",""
"run_20261129_173913_8092","sje_balance","fixture","SortedJEFY10merged","0","-0.00","-0.00","17493102","PASS",""
"run_20261129_180010_22331","sje_balance","fixture","SortedJEFY10merged","0","-0.00","-0.00","17493102","PASS",""
"run_20261129_180010_22331","ledger_balance","fixture","ledger_fy2010","0","0.00","0.00","931413","PASS",""
"run_20261129_174813_14598","sje_balance","fixture","SortedJEFY11merged","0","0.00","0.00","18708900","PASS",""
"run_20261129_180213_24076","sje_balance","fixture","SortedJEFY11merged","0","0.00","0.00","18708900","PASS",""
"run_20261129_180213_24076","ledger_balance","fixture","ledger_fy2011","0","-0.00","-0.00","984718","PASS",""
"run_20261129_174837_15599","sje_balance","fixture","SortedJEFY12merged","0","0.00","0.00","19515332","PASS",""
"run_20261129_180702_26981","sje_balance","fixture","SortedJEFY12merged","0","0.00","0.00","19515332","PASS",""
"run_20261129_180702_26981","ledger_balance","fixture","ledger_fy2012","0","0.00","0.00","994219","PASS",""
"run_20261129_175119_17334","sje_balance","fixture","SortedJEFY13merged","0","0.00","0.00","19355808","PASS",""
"run_20261129_180914_28541","sje_balance","fixture","SortedJEFY13merged","0","0.00","0.00","19355808","PASS",""
"run_20261129_180914_28541","ledger_balance","fixture","ledger_fy2013","0","0.00","0.00","1016627","PASS",""
"run_20261129_175152_17578","sje_balance","fixture","SortedJEFY14merged","0","0.00","0.00","19608900","PASS",""
"run_20261129_181304_31533","sje_balance","fixture","SortedJEFY14merged","0","0.00","0.00","19608900","PASS",""
"run_20261129_181304_31533","ledger_balance","fixture","ledger_fy2014","0","-0.00","-0.00","1025691","PASS",""
"run_20261129_180205_23940","sje_balance","fixture","SortedJEFY15merged","0","-0.00","-0.00","18641976","PASS",""
"run_20261129_181454_32894","sje_balance","fixture","SortedJEFY15merged","0","-0.00","-0.00","18641976","PASS",""
"run_20261129_181454_32894","ledger_balance","fixture","ledger_fy2015","0","0.00","0.00","1011171","PASS",""
"run_20261129_180257_24905","sje_balance","fixture","SortedJEFY16merged","0","0.00","0.00","17715906","PASS",""
"run_20261129_181811_34102","sje_balance","fixture","SortedJEFY16merged","0","0.00","0.00","17715906","PASS",""
"run_20261129_181811_34102","ledger_balance","fixture","ledger_fy2016","0","0.00","0.00","1012085","PASS",""
```

## Cost Surface Summary

```csv
"run_id","run_timestamp","curve","config_description","years","steps",total_compute_s,total_storage_bytes,master_file_count,total_cost_proxy,"capability_layer","period_granularity","materialization_scope",ledger_row_count,ldgr_file_bytes,view_file_bytes,permutation_rows,permutation_capacity
"run_20261129_173032_1871","2026-11-29 17:30:32","CCP2","fullcorpus-prep-E-fy03","03","ttl,2p,2m",298,8170624036,0,8468.62,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_173756_7667","2026-11-29 17:38:00","CCP1","fullcorpus-run2-chain-fy03","03","3,20,21",224,8265984655,0,8489.98,"CCP1","monthly","unspecified",449579,65359226,0,449579,2333089916562318
"run_20261129_173032_1877","2026-11-29 17:30:32","CCP2","fullcorpus-prep-E-fy04","04","ttl,2p,2m",291,7801717805,0,8092.72,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_173735_7313","2026-11-29 17:37:38","CCP1","fullcorpus-run2-chain-fy04","04","3,20,21",212,7890522825,0,8102.52,"CCP1","monthly","unspecified",425375,61096974,0,425375,1730288079137257
"run_20261129_173032_1884","2026-11-29 17:30:32","CCP2","fullcorpus-prep-E-fy05","05","ttl,2p,2m",253,6579987393,0,6832.99,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_174247_9727","2026-11-29 17:42:52","CCP1","fullcorpus-run2-chain-fy05","05","3,20,21",177,6667812104,0,6844.81,"CCP1","monthly","unspecified",417785,60046295,0,417785,1152680276668059
"run_20261129_173032_1891","2026-11-29 17:30:32","CCP2","fullcorpus-prep-E-fy06","06","ttl,2p,2m",349,9899718475,0,10248.72,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_174328_10106","2026-11-29 17:43:33","CCP1","fullcorpus-run2-chain-fy06","06","3,20,21",246,10098862379,0,10344.86,"CCP1","monthly","unspecified",875599,140725638,0,875599,62296780076623165637
"run_20261129_173643_6245","2026-11-29 17:36:43","CCP2","fullcorpus-prep-E-fy07","07","ttl,2p,2m",457,11021048853,0,11478.05,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_174818_14844","2026-11-29 17:48:21","CCP1","fullcorpus-run2-chain-fy07","07","3,20,21",281,11225019741,0,11506.02,"CCP1","monthly","unspecified",895083,144167232,0,895083,97450221089145728227
"run_20261129_173731_7206","2026-11-29 17:37:31","CCP2","fullcorpus-prep-E-fy08","08","ttl,2p,2m",575,13471520016,0,14046.52,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_175127_17393","2026-11-29 17:51:31","CCP1","fullcorpus-run2-chain-fy08","08","3,20,21",382,13681561908,0,14063.56,"CCP1","monthly","unspecified",924416,149862170,0,924416,4495189899073427759879
"run_20261129_173752_7608","2026-11-29 17:37:52","CCP2","fullcorpus-prep-E-fy09","09","ttl,2p,2m",441,9646545068,0,10087.55,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_175514_18792","2026-11-29 17:55:18","CCP1","fullcorpus-run2-chain-fy09","09","3,20,21",253,9729847053,0,9982.85,"CCP1","monthly","unspecified",394234,56690921,0,394234,1869704117755213
"run_20261129_173913_8092","2026-11-29 17:39:13","CCP2","fullcorpus-prep-E-fy10","10","ttl,2p,2m",523,12353607834,0,12876.61,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_180010_22331","2026-11-29 18:00:14","CCP1","fullcorpus-run2-chain-fy10","10","3,20,21",293,12563364088,0,12856.36,"CCP1","monthly","unspecified",931413,150855381,0,931413,1856833854983594273474
"run_20261129_174813_14598","2026-11-29 17:48:13","CCP2","fullcorpus-prep-E-fy11","11","ttl,2p,2m",563,13204977371,0,13767.98,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_180213_24076","2026-11-29 18:02:17","CCP1","fullcorpus-run2-chain-fy11","11","3,20,21",298,13429043608,0,13727.04,"CCP1","monthly","unspecified",984718,159751592,0,984718,1203968231674068876661
"run_20261129_174837_15599","2026-11-29 17:48:37","CCP2","fullcorpus-prep-E-fy12","12","ttl,2p,2m",583,13771849997,0,14354.85,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_180702_26981","2026-11-29 18:07:05","CCP1","fullcorpus-run2-chain-fy12","12","3,20,21",252,14000367557,0,14252.37,"CCP1","monthly","unspecified",994219,162120259,0,994219,926610519415282351447
"run_20261129_175119_17334","2026-11-29 17:51:20","CCP2","fullcorpus-prep-E-fy13","13","ttl,2p,2m",585,13669530971,0,14254.53,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_180914_28541","2026-11-29 18:09:17","CCP1","fullcorpus-run2-chain-fy13","13","3,20,21",229,13903253275,0,14132.25,"CCP1","monthly","unspecified",1016627,166220099,0,1016627,939727918842783274292
"run_20261129_175152_17578","2026-11-29 17:51:52","CCP2","fullcorpus-prep-E-fy14","14","ttl,2p,2m",594,14667872860,0,15261.87,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_181304_31533","2026-11-29 18:13:06","CCP1","fullcorpus-run2-chain-fy14","14","3,20,21",215,14904303822,0,15119.30,"CCP1","monthly","unspecified",1025691,168011004,0,1025691,792998906396010778883
"run_20261129_180205_23940","2026-11-29 18:02:05","CCP2","fullcorpus-prep-E-fy15","15","ttl,2p,2m",445,13957741204,0,14402.74,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_181454_32894","2026-11-29 18:14:56","CCP1","fullcorpus-run2-chain-fy15","15","3,20,21",210,14189985253,0,14399.99,"CCP1","monthly","unspecified",1011171,165399950,0,1011171,783427733815456324414
"run_20261129_180257_24905","2026-11-29 18:02:57","CCP2","fullcorpus-prep-E-fy16","16","ttl,2p,2m",422,13266970461,0,13688.97,"CCP2","monthly","unspecified",0,0,0,0,0
"run_20261129_181811_34102","2026-11-29 18:18:13","CCP1","fullcorpus-run2-chain-fy16","16","3,20,21",195,13500441928,0,13695.44,"CCP1","monthly","unspecified",1012085,166318614,0,1012085,831582839532882687977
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
FY13,POQuarantineFY13.csv,3762
FY14,POQuarantineFY14.csv,2476
FY15,POQuarantineFY15.csv,2667
FY16,POQuarantineFY16.csv,2803
```

## Wallclock Execution Timeline

```csv
event,epoch_s,local_time
corpus_start,1795995031,2026-11-29 17:30:31
# years=03,04,05,06,07,08,09,10,11,12,13,14,15,16 lanes=4 periodGranularity=monthly
# ttl_type=E vendor_master=/g/ledger-lab/data/VendorMaster.csv
# chain_width=2 views_early=Y caffeinate=off
# git=c0d884c dirty_files=0
# host=Quinn-Windows-PC cpus=12 total_kib=33476452 available_kib=18908844 available_source=proc_free usable_kib=18908844 reserve_cpus=1 job_cpus=1 reserve_mib=4096 job_allowance_mib=2048 detected_slots=7 shared_slots=7 admission_dir=/g/ledger-lab-runtime-data/windows-full-corpus-c0d884c-run1-retry/logs/admission_20261129_173031
# admission_memory=planning_allowance_not_process_tree_rss_or_enforced_limit
chain_start_fy04,1795995454,2026-11-29 17:37:34
chain_start_fy03,1795995474,2026-11-29 17:37:54
chain_end_fy04,1795995766,2026-11-29 17:42:46
chain_start_fy05,1795995766,2026-11-29 17:42:46
chain_end_fy03,1795995807,2026-11-29 17:43:27
chain_start_fy06,1795995807,2026-11-29 17:43:27
chain_end_fy05,1795996036,2026-11-29 17:47:16
chain_start_fy07,1795996097,2026-11-29 17:48:17
chain_end_fy06,1795996175,2026-11-29 17:49:35
chain_start_fy08,1795996286,2026-11-29 17:51:26
chain_end_fy07,1795996513,2026-11-29 17:55:13
chain_start_fy09,1795996513,2026-11-29 17:55:13
chain_end_fy08,1795996809,2026-11-29 18:00:09
chain_start_fy10,1795996810,2026-11-29 18:00:10
chain_end_fy09,1795996881,2026-11-29 18:01:21
chain_start_fy11,1795996932,2026-11-29 18:02:12
chain_end_fy10,1795997221,2026-11-29 18:07:01
chain_start_fy12,1795997221,2026-11-29 18:07:02
chain_end_fy11,1795997353,2026-11-29 18:09:13
chain_start_fy13,1795997353,2026-11-29 18:09:13
chain_end_fy12,1795997583,2026-11-29 18:13:03
chain_start_fy14,1795997583,2026-11-29 18:13:03
prep_all_done,1795997589,2026-11-29 18:13:09
views_start,1795997590,2026-11-29 18:13:10
views_end,1795997653,2026-11-29 18:14:13
chain_end_fy13,1795997693,2026-11-29 18:14:53
chain_start_fy15,1795997693,2026-11-29 18:14:53
chain_end_fy14,1795997890,2026-11-29 18:18:10
chain_start_fy16,1795997890,2026-11-29 18:18:10
chain_end_fy15,1795997995,2026-11-29 18:19:55
chain_end_fy16,1795998168,2026-11-29 18:22:48
chain_all_done,1795998168,2026-11-29 18:22:48
views_all_done,1795998168,2026-11-29 18:22:48
corpus_end,1795998168,2026-11-29 18:22:49
```
