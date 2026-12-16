# Evidence record: the stopped enriched full-corpus run, 2026-12-16

**2026-12-16 11:40 AZT (clock read 11:39:38) — Bob, mode 3 (Scope), read-only.** Written for [PHASE2_CONCLUDING_PLAN_20261216.md](PHASE2_CONCLUDING_PLAN_20261216.md) section 4. It records what the run was and what it left on disk, so the run can count as evidence after its data is removed. Mechanism-free. Every statement is `observed` (a path or command is given) unless marked `inferred`. Nothing was run, deleted or moved to produce it.

## 1. Identity

| Item | Value | Where |
|---|---|---|
| Run root | `~/workspace/va_fresh_root/enriched_full_20261216_r2` | directory |
| Commit | `35a30064fd350d93924b82786bf15b79ba5005af`, 0 dirty files | `launch_receipt.txt` |
| Profile | `enriched-full-virginia-03-16`, sha256 `a8e76d02…3895b03` | `launch_receipt.txt` |
| Shape | years 03–16, 8 ranges, 4 lanes, `viewPartialKeys=1000000`, heap 2048 MiB | `launch_receipt.txt` |
| Start gate | `minStartGiB=400`, free at launch 413 GiB, `minFreeGiB=50` | `launch_receipt.txt` |
| Host | `Kips-MBP` | `launch_receipt.txt` |
| Stopped | 2026-12-16 10:10:39 AZT, on the owner's request, SIGTERM; JVMs had been paused with SIGSTOP since about 09:20 | `RUN_STOPPED` |
| Stage at stop | `post` | `RUN_STOPPED` |
| First attempt | `enriched_full_20261216`, failed in prep on a back-dated PO row | `SESSION_HANDOFF.md` 2026-12-16 02:35 |

`RUN_STATUS` (`post running`) and `post/monthly/STATUS` (`posting`) are stale: the driver was killed before it could write a failure. `RUN_STOPPED` is authoritative. Its text names `tracks/E-scope/DAY_ONE_DAY_TWO.md`. That work is now in this directory, as [DAY_ONE_DAY_TWO.md](DAY_ONE_DAY_TWO.md).

## 2. What was on disk at the stop

Measured with `du` on 2026-12-16 between 11:36 and 11:39 AZT. Free internal space was 61.2 GiB at the stop and about 59 GiB at 11:28.

| Area | Size | State |
|---|---:|---|
| `post/` | 242 GiB | ranges 0–3 committed; 4–7 uncommitted |
| `prep/` | 136 GiB | complete for FY2003–FY2016 |
| `enriched/` | 32 GiB | complete |

**Posting, by range** (`post/monthly/<range>`):

| Range | Months | Committed | Total | `monthly_close.csv` | merged SJE (hard links) | `LDGR` |
|---|---:|---|---:|---:|---:|---:|
| 0 | 168 | yes | 40 GiB | 27.8 GiB | 11.1 GiB | 1.2 GiB |
| 1 | 168 | yes | 43 GiB | 25.4 GiB | 15.9 GiB | 1.2 GiB |
| 2 | 168 | yes | 55 GiB | 41.0 GiB | 12.5 GiB | 1.5 GiB |
| 3 | 168 | yes | 46 GiB | 34.8 GiB | 10.0 GiB | 1.3 GiB |
| 4 | 115 of 171 | no (`.attempt`) | 19 GiB | not measured | not measured | not measured |
| 5 | 110 of 171 | no | 18 GiB | not measured | not measured | not measured |
| 6 | 98 of 171 | no | 15 GiB | not measured | not measured | not measured |
| 7 | 63 of 171 | no | 6.1 GiB | not measured | not measured | not measured |

- For the four committed ranges, `monthly_close.csv` is 129.0 of 184 GiB (70%). The `LDGR` files are 5.2 GiB (3%). `inferred` from the table: the balance state the IL exists to hold was a small part of what posting wrote, and the persisted monthly closes were the large part.
- Merged SJE files in posted months are hard links to the prep files (`links=2`, same inode), so `du` counts them in both places and removing one copy frees nothing (`DAY_ONE_DAY_TWO.md` §2).
- The SJE copy to `/Volumes/LedgerRun/sje_copy_20261216/` finished its copy at 11:16:14 AZT (`copy_exit=0`, 2,702 files, 114.75 GB). At 11:39 AZT the checksum verify was still running: `verify.log` held only `verify_start`, `DONE` was absent, and `verify_diff.txt` and `verify_err.txt` were both empty so far. It is not good until `verify_exit=0` and `differing_entries=0`.
- Other leftovers: `admission/admission_*.fail` files (4), `slot_*` directories (4), `logs/paused_posting_pids.txt`, `logs/stop_snapshot_20261216.txt`, and one log per stage.

## 3. What the flow did that the plan did not need

- Extract reads both SJE and `LDGR` files from every posted month and requires both (`ReportingPass.scala` lines 119–121). Views A–G are computed from the SJE rows it reads (`PartitionViews.scala` header). Nothing in extract reads `monthly_close.csv`.
- Posting wrote one close per month, and each month's posting read the prior close (`MonthlySegmentPosting.scala:78`, per `DAY_ONE_DAY_TWO.md` §2).
- **Pass plan, as far as I read it.** `docs/UNATTENDED_FULL_RUN_PLAN_20261215.md` §6b and `docs/UNATTENDED_RUN_STAGE_CONTRACT_20261215.md` state that views are computed during extract's existing read and that no pass is added. The contract calls that "a design claim backed by the fact that `PartitionViews` has no reader of its own", and says reads below the engine and sort-run counts are not instrumented. I did not find a pass-plan entry that counts the SJE read in posting and the SJE read in extract as two reads of the same detail, or that names the persisted monthly closes. `inferred`: the launch gate in AGENTS.md was applied to the views, not to the whole flow. This was a search of two documents, so "not found" is not "absent".

## 4. What the run shows, and what it does not

- `observed`: with this flow, on this machine (932 GiB internal, 413 GiB free at launch), posting alone wrote 242 GiB and the run stopped before ranges 4–7 committed. Free space was 59–61 GiB when it stopped.
- `inferred`: a flow that persists monthly closes and re-reads SJEs in extract does not fit here, and cannot be iterated. The same measurements say the IL balance files themselves are small, so the failure is of the flow's shape.
- Not shown: any time for extract from the IL, or any cost of a redesigned flow. That is the positive half, and it does not exist yet.

## 5. Before anything is removed

- Wait for the SJE copy verify (`DONE`, `verify_exit=0`, `differing_entries=0`), or decide that the `prep/` SJEs are not needed (they can be regenerated from the enrichment and prep stages, which cost hours).
- Keep this record, `launch_receipt.txt`, `script_sha256.txt`, `RUN_STOPPED`, `logs/stop_snapshot_20261216.txt` and the stage logs. They are small. The owner's decision is that the 242 GiB in `post/` is not kept.
- Nothing was removed or moved when this was written.

## 6. Removal, 2026-12-16 11:51 AZT (owner's instruction)

- **Removed:** `post/monthly` and `post/` in this run root (7,408 files). No run process was alive. The posted-month SJE files had a link count of 2, so the `prep/` copies are intact.
- **Space:** internal free went from 59 GiB to 221 GiB (+162 GiB, not 242, because the SJE hard links stay in `prep/`).
- **Kept in `evidence_kept/`:** `post/monthly/STATUS`, `window.csv`, the eight range logs (`0.log` to `7.log`) and `posted_months.csv` for ranges 0 to 3. Also kept: `launch_receipt.txt`, `script_sha256.txt`, `RUN_STOPPED`, `logs/`, `stages/`, `admission/` and `fail/`.
- **Still on disk:** `prep/` and `enriched/` (FY2003–FY2016). `du` now reports `prep/` at 215 GiB. The stop snapshot said 136 GiB. I haven't reconciled the difference. `inferred`: the hard-linked SJE files are now counted only under `prep/`, and `du` earlier counted them once under `post/`.
- **Not removed:** the SJE copy on `/Volumes/LedgerRun`, whose verify was still running at 11:39 AZT.
- The run cannot be inspected at the file level any more. This record and `evidence_kept/` are what remain.
