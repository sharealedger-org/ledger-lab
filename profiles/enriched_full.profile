# Full-corpus profile for scripts/run_unattended.sh. key=value only; no logic.
# Values chosen by Bob on 2026-12-15 under the owner's delegation, then adjusted by the owner's direction the same day
# (lanes 4, memory not limited, disk reserve about 50 GiB). Launch still needs the owner's approval (work item F).
# Nothing here is a measured full-corpus result.
#
# Host (this machine): Intel i7-5557U, 2 cores / 4 logical CPUs, 16 GiB RAM, 931 GiB disk (421 GiB free on 2026-12-15).
name=enriched-full-virginia-03-16
years=03,04,05,06,07,08,09,10,11,12,13,14,15,16
ttlType=B

# ranges=8, lanes=4. Owner: "lanes should be 4; use the full machine." Checked against 12-06: the recovered monthly
# run used eight partitions and four lanes (audit register, 2026-12-06 section), and the 12-15 bounded fixture also ran
# 8 ranges on 4 lanes. 4 lanes = the 4 logical CPUs the admission budget uses (one CPU per job). 8 ranges = two waves of 4.
# 12-06 recorded seven partitions at 1.72 to 1.79 GiB and one at 2.11 GiB (about 18% over the mean), so one range runs
# in a second wave and is the straggler; that is a known property of equal-width ranges, not a defect.
ranges=8
lanes=4

# heapMiB=2048 and viewPartialKeys=1000000. Owner direction 2026-12-15: "CKB does not use much; failure is not a problem,
# rerun for the speed we gain from living on the edge." heapMiB sets -Xmx for the prep, posting and extract JVMs
# (VA_JAVA_XMX_MIB; scripts default to 1024 when it is unset). 2048 equals the admission allowance the 12-15 run already
# used per job (job_allowance_mib=2048, 4 slots, 8 GiB of about 9.6 GiB usable) and the -Xmx2048m of the fused baseline
# scripts. 4 JVMs x 2 GiB fits the 16 GiB host with room for page cache. A higher value would exceed the admission
# allowance, so the driver would have to admit fewer jobs; raise it only with a matching VA_ADMISSION_JOB_MIB.
# viewPartialKeys is the number of keys a view's partial map holds before it writes a sorted run. Per-key cost at Virginia
# scale is NOT measured; if an extract hits OutOfMemory the stage fails loudly, lower this value and rerun. The other
# failure is 5w refusing more than 512 runs per view (mergeFanIn), so too low a value also fails loudly.
heapMiB=2048
viewPartialKeys=1000000

# Disk. Owner direction 2026-12-15: reserve about 50 GiB. 12-06 used a 40 GiB floor (run_ccp_pilot.sh) and the 12-15
# session used 50 GiB; a 300 GiB start gate was used in November. minFreeGiB is the floor checked after prep and after
# posting so a run stops before the disk fills. minStartGiB is the preflight gate and equals the owner's 400 GB budget.
# The retained 12-15 Virginia output was about 198 GB apparent; the enriched corpus may be up to about 30% larger, plus
# the raw copy and report spill.
minStartGiB=400
minFreeGiB=50

# Enrichment (owner decision 2026-12-15, item D). Added 2026-12-15 23:47 AZT by Bob after the audit found the profile had no enrich=true:
# without it the driver takes the non-enrich branch and needs --receipt, --rangeRefs and a VendorMaster.csv under dataRoot.
# dataRoot must be the ORIGINAL Virginia root (VARawFiles, VAPOData, aRef*.txt, VAAccountingRules.csv); its 385 source files match
# data/corpus_profile/source_catalog.csv on SHA-256 (docs/AUDIT_COMMITS_20261202_20261206_20261215.md section 3c).
# vendorMaster is the 77,153-row master (7.8 MB, under the loader's 16 MiB bound). With the 12-16 registry-key fix, padded master
# ids resolve to the phase 1 registry ids. enrichSeed is the driver's default, written out so the receipt records it.
enrich=true
enrichSeed=enrich-virginia-v1
vendorMaster=/Users/ktwitchell001/workspace/sharealedger/ledger-lab/data/VendorMaster_full.csv
