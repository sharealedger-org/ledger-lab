# Three-Model Experiment: Working Plan

> **Renamed 2026-12-10 (owner): Loss is now PostLoss and Prior is now SpotTest.** Both are kept; PostLoss goes first. See [`MILM_STRUCTURAL_LOSS_DESIGN.md`](MILM_STRUCTURAL_LOSS_DESIGN.md).

**Superseded as a design, 2026-12-10 (owner decision).** The three-model table mixed two questions. The continuing focus is

- **Loss:** posting is lossy. It varies the **substrate** (posted balances versus preserved events) and holds model class,
  task, rows and split fixed. A structured learner is enough; no language model is needed.
- **Prior:** a pretrained language model follows wording rather than economics. It varies the **learner and encoding**
  (prose, labeled tuples, native typed quantities) and holds the evidence fixed.

The corpus is Virginia supplemented by synthetic data (see AGENTS.md). The monograph's Gap 1→2 is the Loss test and its Gap 2→3 is
the Prior test; neither is restated as a three-model comparison. The Posted-FineTune versus IL-FineTune comparison is no longer
a model test. Decisions D1–D9 below are retained as history and apply to the Prior test only where the
[run plan](AIM_RUN_PLAN.md) restates them. AIM2 and the forecasting task are registered once. Read
[AIM two tests and CCP separation](AIM_TWO_TESTS_AND_CCP_SEPARATION.md) first; the [view contract](AIM_VIEW_CONTRACT.md) names
the learner-facing views. The [generator gate](AIM_GENERATOR_V3_GATE.md) is closed to AIM development sessions.

**December 7 review.** Retain the November decisions. Use the live plan to freeze revised Q2 before the matched evaluation.

**Protocol with dated preparation status:** The former `aim-three-model` branch was merged into `main`; planning, preparation and Gold checks have progressed beyond the opening status below. No trained three-model comparison exists. Use [AIM status](../tracks/D-experiment/aim/STATUS.md) and the [validity assessment](../tracks/D-experiment/PAPER2_ASSESSMENT_2026-11-12.md) before interpreting model gaps. This record preserves decisions and approval scope; it does not expand authorization or establish a language-prior effect.

Status: **plan with decisions recorded, 2026-11-11, branch `aim-three-model`.** Nothing here has been run. The experiment definition is in [TEST_DESIGN.md](TEST_DESIGN.md) §2 and §5a and [RESEARCH_OBJECTIVES.md](RESEARCH_OBJECTIVES.md) (Part 2). This file does not change that definition; it turns it into ordered work and records the decisions the design leaves open. The owner delegated D1-D7 to the agent on 2026-11-11 ("I have no opinions... your guidance will be accepted on all the points"), so they are the agent's judgment calls, written down with reasons so a human reviewer can challenge them. They are fixed before any real-data run; a change after that is logged as a deviation, with the reason.

## 1. Approvals and boundaries

- **Python is approved by the owner for this experiment (2026-11-11 session): model training and evaluation, post-engine, not timed.** Per AGENTS.md the scope is restated here and again at the top of each script before it is written.
- **Scope of the approval as understood:** verbalization of GL/LDGR records, label and split construction from the committed outputs, fine-tuning and evaluation of Posted-FineTune and IL-FineTune, building and evaluating IL-Native, and writing `data/test_evidence/three_model_experiment_results.csv`.
- **Not in scope:** any posting, CKB, step-up or aggregation that feeds the models. If a model input needs aggregation over the corpus, it is asked "could Scala/`5v` do this?" first and, if yes, goes through the Scala path (AGENTS.md GenevaERS simulation rule). Python reads the committed output files only.
- **Measurement:** not timed. The experiment is outside the measured financial path and contributes nothing to any cost curve. Run time, machine and library versions are recorded only so the run can be repeated.

## 2. Inputs (from the run archive; all from the same corpus run)

| Model | Reads | Known columns (source) |
|---|---|---|
| Posted-FineTune | `GL<yyyy>.csv` (step 20) | `agency, nominal_account_id, fund, object_id, fiscal_year, dir_flag, total_amount` (`GLPost.scala` line 151). No vendor, no instrument id. |
| IL-FineTune | `LDGR<yyyy>.csv` (step 3) | 30 named columns (the header line ends in a trailing comma), starting `ldgrIPID, ldgrContractID, ldgrCommitmentID, ldgrLdgrlID, ldgrSourceSystemID, ldgrLedgerID, ldgrJrnlType, ldgrBookCodeID, ldgrLegalEntityID, ldgrCenterID, ldgrProjectID, ldgrProductID, ldgrNominalAccountID, ..., ldgrLedgerPeriod, ldgrTransAmount, ..., ldgrDirVsOffsetFlg` (`post.scala` `ldgrHeader`). |
| IL-Native | `LDGR<yyyy>.csv` and the four `view_*.csv` files (step `5v`) | as above, plus the view keys in TEST_DESIGN.md. |

- The standard reference copy is the OneDrive gold set (`LedgerLabOutputs-Gold`; 104 files, 2.5 GB), listed with SHA-256 in `data/test_evidence/corpus_runs/run_20261111_014229/gold/MANIFEST.csv`. **Not yet on this machine** (the upload on the other machine had not completed).
- Run 3 and the baseline are byte-identical on `LDGR*`, `PERM_SUMMARY*` and the views, so either serves. `GL*` and `PERM_TBL*` were not compared between them; the gold copy is run 3's.
- Row counts to check on load: ledger 10,651,908 rows in total; GL keys 6,433,714 in total (`corpus_totals.csv`).

## 3. Controls before any model sees data

1. Every input file's SHA-256 equals its `MANIFEST.csv` entry. Stop on any difference.
2. Per-year row counts equal the run's `cost_surface` and `process_metrics` figures.
3. No bare-year or short-form fiscal periods and no row with the wrong field count (the old PO reader defect; the fixed reader gave none in run 3).
4. The same train/test split, label rule and censoring rule are applied to all three models and written to the results file.

## 4. Decisions (delegated by the owner; agent's judgment, 2026-11-11)

| # | Decision | Why it matters | Decision |
|---|---|---|---|
| D1 | Which pretrained LLM, and which fine-tuning method, for models 1 and 2. | The design names none. Both must use the same base model and settings, or the 1→2 gap measures the setup. The 16 GB M1 here limits this to small models and parameter-efficient methods; the other machine is smaller. | One small open-weight base model under **Apache 2.0** (the project's licence; Sharealedger uses Apache 2.0), the same LoRA adapter fine-tune for both models, same hyperparameters, fixed seeds. Candidate families: IBM Granite small models, or Qwen2.5 sizes that are Apache 2.0 (not every Qwen2.5 size is). Training stack: Hugging Face `transformers` + `peft` in a virtual environment with a lock file, run on this M1 only (not timed). **Not yet verified, and verified when the model is chosen at step 6, not before:** the exact model identifier and release, that its licence is Apache 2.0 on the model card, that it is maintained (release within about 6 months), and the latest stable library versions with no open high-severity advisories (security.md). No model or library has been downloaded or installed. |
| D2 | Verbalization schema (structured record to text). | TEST_DESIGN.md §5a defers it to "when scripts are written". It decides what each fine-tuned model can see. | One template per substrate listing only that substrate's columns, in fixed order; no derived fields. Written and fixture-tested before any training. |
| D3 | Task definitions and labels. | "Same tasks" needs identical targets. | Vendor survival: the AIM3 label and censoring rule from `fit_vendor_survival_windows.py`. Forecasting: next fiscal year amount per agency, from the same split. **Changed 2026-11-11 after the first real-file check (deviation, agent's judgment): the amount is the sum of expenditure debit lines (dir flag `D` on a nominal account starting `EXP`) per numeric agency code.** The first wording, "all debit lines", added commitments (`COMMIT`, agency names) to expenditures (`EXP`, agency codes), two key spaces with no common value. Net Income: the logical derivation, scored pass/fail per model; definition proposed in D9. |
| D4 | Train/test split. | Prevents leakage; the locked 7 windows is not available on PO-derived tests. | Reuse the hold-out already used for AIM3: train FY2010-FY2013, test FY2014-FY2015 (4 walk-forward windows as a stability check). Same split for all three models. |
| D5 | Metrics. | The gap columns need one metric per task. | Survival: C-statistic and the AIM3 permutation test. Forecasting: sMAPE and RMSE, with a naive last-year baseline. Net Income: correct or not. |
| D6 | Form of IL-Native. | "Structured model, no pretrained LLM" can be many things. | A plain structured model on IL-derived features (the AIM3 features are the starting point), so the 2→3 gap isolates the language prior and not a bigger model. |
| D7 | How "cannot answer" is scored. | Posted-FineTune has no vendor field, so survival is not answerable from its substrate. | Report `not_answerable` as a result, not as a score of zero. |
| D8 | Training sample for models 1 and 2 (added 2026-11-11, step 3). | An LDGR text is about 700 characters; the corpus has 10.65M LDGR rows and 6.43M GL keys, so no model is fine-tuned on every record. | **Entity hash sample, fixed seed 42, one fraction for all training years (FY2010-FY2013), target about 20,000 records per substrate** (`sample_fraction`). An entity is the GL key without period and flag (`agency\|nominal_account_id\|fund\|object_id`) or, for LDGR, `ldgrIPID` (the vendor / instrument id, `CKBViews.scala` col 0). An entity is kept in every year or in none, and both lines of an LDGR event stay together. Same rule, seed and years for both substrates; GL rows carry no instrument id, so the substrates cannot share source events. The achieved record count is written to the results file. The sample applies to fine-tuning data only; the test set is not sampled. Equal record count means unequal token count (LDGR text is longer); token counts are reported. |
| D9 | Net Income ground truth (**PROPOSED 2026-11-11, awaiting the owner**). | The task is the experiment's closing argument (TEST_DESIGN.md §2: Net Income is a chart-of-accounts classification, not a fact in the events). The Gold GL and LDGR have no revenue accounts: in all 14 years the nominal accounts are `EXP*` (payment source), `COMMIT` (PO source, FY2009 has none) and the `0000` offset. A revenue-minus-expense net income cannot be derived from them. | **Net expenditure for agency a in fiscal year t = the sum of `D`-line amounts on `EXP*` accounts**, with `COMMIT` debits excluded as encumbrances (not expense) and the `0000` offset excluded. IL-Native computes it by the posting rule (the chart of accounts); ground truth is the same sum, which is already shown to equal the `GL` total and the `LDGR` total exactly (audit register, 2026-11-11, EXP basis). Scored pass/fail with `score_net_income` (tolerance 0.01). Questions are asked for agency-years in the test years FY2014-FY2015. A model that sums every `D` line gets the answer wrong whenever the agency also has `COMMIT` lines. **Limit to state in the results:** a posted GL row carries its `nominal_account_id`, so Posted-FineTune and IL-FineTune can see the `EXP`/`COMMIT` label in their input. The "cannot answer from events alone" claim therefore holds for raw events, not for posted rows, and only the verbalized input of each model (not the file) decides whether the label is visible. The owner should decide whether the label stays in the verbalized text. |

## 5. Work in order

Steps 1-3 need no corpus data and can run on this machine now (fixtures only):

1. D1-D7 are decided in section 4 (done 2026-11-11). **Resolved 2026-11-11 (step 4):** on the real files "all debit lines" was not a coherent target (see D3); on the expenditure basis `GL` and `LDGR` agree exactly in 14 of 14 years (awk) and in FY2003, FY2010 and FY2016 (Python, maximum difference 0.00). Open check carried into step 3 (original text): the forecasting target is computed from `GL` (for model 1) and from `LDGR` (models 2 and 3); the two must agree on a common basis (for example debit lines only), or the difference is reported. If they cannot be reconciled, the target is redefined on the common basis and logged as a deviation.
2. **Done 2026-11-11:** verbalizer `scripts/three_model_verbalize.py` with 12 unit tests (`python3 -m unittest scripts/test_three_model_verbalize.py`, all pass), using fixture rows in `data/three_model_fixture/` (`GL2003_sample.csv`, 27 rows; `LDGR2003_sample.csv`, 8 rows; from the fixture pipeline, steps 2,3,20,21). It refuses a file whose header differs from the expected one, so the headers in the real gold files are checked at load. They are taken from the Scala sources and match the fixture output, but have not been compared with the real corpus files, which are not on this machine yet. **Open item for step 3, new:** an LDGR record is about 700 characters of text and the corpus has 10.65M LDGR rows and 6.43M GL keys, so no model can be fine-tuned on every record. Step 3 must define the training sample (size, fixed-seed selection, same rule for both substrates and the same source events where possible) before any real-data run, and record it as decision D8.
3. **Done 2026-11-11:** `scripts/three_model_core.py` (fiscal year, AIM3 label and censoring, D4 split and walk-forward windows, D8 sample, forecast target and the GL-vs-LDGR agreement check, C-statistic, permutation p, sMAPE, RMSE, net income scoring), `scripts/three_model_results.py` (one row per model, task and metric, then gap rows for 1→2, 2→3, 1→3; `not_answerable` rows carry no value and their gaps are `not_answerable`), tests in `scripts/test_three_model_core.py` (25 tests; `python3 -m unittest scripts/test_three_model_core.py`). Standard library only. **Forecasting target:** the sum of debit lines (dir flag `D`) per agency and fiscal year, from `GL` (`agency`, `fiscal_year`, `dir_flag`, `total_amount`) and from `LDGR` (`ldgrLegalEntityID`, `ldgrLedgerPeriod`, `ldgrDirVsOffsetFlg`, `ldgrTransAmount`); `compare_totals` reports agreement to the cent, proven only on constructed fixtures. **Open, needs the real files (step 4):** (a) the real GL `fiscal_year` and LDGR `ldgrLedgerPeriod` format is assumed to be `YYYY/MM` (as the AIM3 reader assumes); the code rejects anything else, and the fixtures use a two-digit period; (b) the agreement check on real data; (c) the net income ground truth (a chart-of-accounts classification) is not defined yet, so only the scoring function exists; (d) the survival label comes from the vendor-year presence set (the `5v` view, as AIM3); a control that LDGR `ldgrIPID` presence by fiscal year matches the view is needed before IL-FineTune is scored on it.
4. **Partly done 2026-11-11:** the gold copy is on the M1 and all 104 files match `MANIFEST.csv`. Real-file results (audit register, "Gold set checks for the three-model experiment"): periods are `YYYY/MM` for PO rows and `00YY/MM` for payment rows, not `YYYY/MM` throughout, so `fiscal_year_of` was fixed (the old code returned year 3 for `0003/05` without raising); GL and LDGR debit totals agree per agency and fiscal year (use `tolerance=Decimal("0.005")`); LDGR vendor-year presence equals the `5v` view exactly (199,727 pairs). **Open, owner decision:** "debit lines per agency" adds commitments (agency names) to expenditures (agency codes), two disjoint key spaces; proposed target is expenditure (`EXP`) debits per agency code. Control 2 (row counts against `cost_surface`) and control 3 on the other families are not repeated.
5. Build IL-Native and score it (cheapest real run, no LLM).
6. Fine-tune and score Posted-FineTune and IL-FineTune.
7. Write `data/test_evidence/three_model_experiment_results.csv`, then the audit register entry and handoff. Each claim carries a status; "implemented" is not claimed without the output and its check.

## 6. Gate declaration (AGENTIC_ARCHITECTURE_GATES.md §1, adapted: this is not an engine)

- **Research question:** how much do substrate (posted vs instrument ledger) and a surviving language prior each cost, on the same downstream tasks?
- **Layer:** post-engine analysis outside `01-` to `05-`; it consumes committed outputs and writes evidence only.
- **CKB placement / pass boundary:** none; it never re-reads source transactions.
- **Schemas:** inputs as in section 2; output `three_model_experiment_results.csv` (columns fixed by step 3).
- **Controls:** section 3.
- **Evidence:** audit register entry per step; seeds, base-model identifier and library versions recorded in the results file.

## 7. Other items that also wait for the data

AIM1, AIM3 and AIM4 re-runs on the new corpus (the AIM1, AIM3 and AIM4 results to date are provisional; see SESSION_HANDOFF.md), and the AIM4 STL and AIM5 reconciliation work. They are not part of this plan.

## 8. Later paper candidate: statement tie-out (owner direction, 2026-11-12; not decided, not run)

**Problem.** The audited financial statements are the gold standard. A user who queries the subledger by PO or vendor wants the result to tie to a number in those statements. Adjustments that carry no vendor (aggregates, allocations, currency effects) always exist. Fragmented ledger systems can only show vendor detail and a statement total as separate figures; any difference is computed, not explained.

**Pass condition.** For a statement figure S (for example total expenditure for a fund and fiscal year): `S = Σ vendor/PO lines + Σ named adjustment lines`. The "other" part must be built from adjustment records that carry rule identity, source and effective date. It must not be `S − Σ vendor lines`. A result that needs a computed plug fails.

**Why it fits this repo.** The register already requires manual adjustments to be "instrument-anchored or explicitly suspense-anchored", and specifies a residual-reporting view that does not plug (`VERIFICATION_AUDIT_REGISTER.md`, top table). GL and LDGR `EXP` totals already agree in 14 of 14 years (internal tie-out). Non-vendor content exists in the corpus: `Payroll` and aggregate labels, `UNMATCHED_<hex8>` vendors, agency key `"0"`, negative reversals.

**What is missing before it can be run.**
1. No audited statements are in the repo. The likely source is the Virginia Comptroller's Annual Comprehensive Financial Report (ACFR). **Owner:** supply the document and choose the first anchor figure.
2. A written mapping from the statement line to fund, agency and object. The APA files are a transaction extract and will not equal the statement exactly. The documented difference, itemised to named lines, is the experiment.
3. Revenue is not in Gold (the TTL revenue path exists but has no real-corpus run). Needed only if the anchor is net or reserves-based. An expenditure-only anchor can go first.
4. Allocation and currency adjustments have no real-corpus run (allocation is `partially_verified` on a smoke profile only). They are the intended long-term content of the "other" part and belong to a later test.

**Relation to D9.** D9 (net income) stays open. Reserves (revenue minus expenditure, cash or encumbrance basis, per fund) is one candidate target; this tie-out is another. Choose after the anchor figure is known.

**Update, same day: the anchor exists and the corpus has a budget stage.** Source details, figures and status per source are in [`VA_AUDITED_AND_PUBLIC_DATA_SURVEY_2026-11-12.md`](VA_AUDITED_AND_PUBLIC_DATA_SURVEY_2026-11-12.md).
- The Department of Accounts publishes the ACFR for FY2002 to FY2025. The FY2012 statements (by fund) and the budget-versus-actual schedule (original budget, final budget, actual; named reconciling steps) were read.
- The corpus covers budget (`apa_budget`), commitment (eVA PO files), payment (`apa_expenditure`) and revenue (`apa_revenue`). Only commitment and payment are in Gold. The audited anchor can be tied at each stage.
- **Basis must be named.** The ACFR budget schedule is principally cash basis; the GAAP statements are modified accrual. General Fund balance is 1,683,412 on one and 512,359 on the other ($ thousands, FY2012), reconciled by named lines. D9 and any reserves target must state the basis.
- Corpus FY2012 expenditure and revenue sums are about $12B above the ACFR governmental-funds totals; the reason is not established. Raw budget rows were not available on the M1 Mac.
