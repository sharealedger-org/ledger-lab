# Research Orientation — Read This Before STATUS.md

**2026-12-14 — Read [What Phase 2 can teach us about AI and management judgment](docs/PHASE_2_RESEARCH_QUESTION.md) alongside this original thesis.** The owner asked what discovery would validate the premise if the researcher lacks Virginia expertise and has no particular interest in predicting vendor behavior. The working proposal keeps the original performance question open and asks what else the evidence can support. The current Substrate and Encoding comparisons are separate experiments. The historical three-model table below does not specify their arms.

**Purpose:** Every new session starts by reading STATUS.md and diving into
implementation work. This causes a recurring problem: the session optimizes
the wrong thing. Read this first.

---

## What This Project Is Not

This is **not** a project to build a financial chatbot that answers predefined
questions. It is not a classification system. It is not a question-answering
system with a fixed set of supported queries. It is not Yahoo Finance.

---

## What This Project Is

This project is building the empirical proof that **a financial system built
on pre-posting business events is a fundamentally better substrate for AI
than one built on posted balances** — and measuring how much better, and why.

The analogy is Google vs. Yahoo:

- **Yahoo** (1990s) built a manually curated directory. Every answer was
  pre-categorized by human editors. Fast to query. Cannot answer the question
  nobody thought to ask. The index is the product.

- **Google** indexed the raw documents. Slower to build. Answers the eleventh
  question, the one nobody anticipated, because the raw content is preserved.
  The index is derived from the source, not a substitute for it.

The same transition happened — or needs to happen — in enterprise finance:

- **Balance-first systems** (the 1960s architecture still dominant today)
  post business events into GL balances. The event detail — vendor, order date,
  commitment sequence, PO number, amendment history — is **destroyed by posting**.
  You can answer the questions the architects anticipated. You cannot reconstruct
  what was discarded.

- **Business event repositories** retain the pre-posting events. The instrument
  ledger (CKB architecture, GenevaERS) keeps every event keyed by instrument
  (vendor). Net Income is still answerable — it comes from the posting layer.
  But so is "which vendors committed in Q1 and paid in Q4" and "which vendors
  had rising amendment rates before they stopped trading" — questions the GL
  cannot answer because posting destroyed the sequence.

**The central claim of this research:** A model trained on the pre-posting
event stream will demonstrably outperform a model trained on posted balances
on tasks that require understanding the causal sequence of business events.
This is provable from information theory (posting is lossy compression; the
mutual information destroyed cannot be reconstructed). Whether the gap is
large enough to be competitively decisive is what the experiment measures.

---

## The Experiment

Three models. Same tasks. Same Virginia procurement data.

| Model | Training substrate | What it can see |
|---|---|---|
| **Model 1** (Balance-derived) | Posted GL — agency, fund, object, period totals | Aggregated totals. No vendor. No sequence. No order date. |
| **Model 2** (IL-FineTune) | Instrument Ledger — vendor-keyed, pre-aggregation | Vendor identity, amounts, periods. Event sequence preserved. |
| **Model 3** (Pre-hierarchy native) | Raw SJE event stream — pre-posting | Full commitment sequence, PO numbers, order dates, amendment history, the gap between committed and realised activity. |

The gap between Model 1 and Model 3 on the same prediction task is the
empirical claim. If confirmed: institutions that preserved raw events hold a
training corpus whose informational content cannot be reconstructed by
institutions that posted to balances. That gap is permanent and grows with time.

**This experiment has not been run yet.** 224 million SJEs, 14 years of real
Virginia procurement data, verified and Gold-archived. No model has been trained.

---

## The Virginia Corpus Is the Foundation

- **14 years** of real Virginia procurement data (FY2003–FY2016)
- **224 million SJE rows** — balanced, verified, three full corpus runs
- **98,865 real vendors** — with names, agency relationships, commodity codes,
  fiscal year activity, order dates, amendment histories
- **Phase 2 fictional corpus** (FY2031–FY2044) — synthetic extension of the
  same population, used for Phase 2 experiments and AI training augmentation

The synthetic work (Phase 2 corpus, AIM fixtures, QILM probes) is an
**enhancement on top of the Virginia foundation**. It is not a replacement.
When in doubt: use the real data.

---

## What "Yahoo vs Google" Means for the AI Work

The continuation conversations, QILM probes, and aggregate evidence graphs are
not the experiment — they are **methods for surfacing and measuring signal** that
the pre-posting layer preserves and the GL cannot recover.

A continuation conversation asks: given this vendor's 14-year commitment and
payment history (from the instrument ledger), what does the next useful
financial observation look like? The response is grounded in specific event
cells, labelled by what is retrieved vs. derived vs. abstained. The model
learns to navigate financial data the way an analyst does — following the
story where it leads, switching between amount and row-count lenses, flagging
what it cannot claim.

This is the Google index applied to financial data: the AI reasons from the
preserved raw events, not from pre-aggregated balances.

---

## Open Gaps That Affect Every AI Task (as of 2026-12-01)

**Read `docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md` for detail.**

> **2026-12-10: AIM1–5 closed and the corpus rescoped to Virginia supplemented by synthetic data. Items 2 and 3 below are stale** (the eVA crosswalk and the three-model experiment are no longer the plan). Kept as a record.
1. **Reference tables empty.** Fund, Object, Program, Source dimension tables
   have 0 rows. Every corpus run has numeric codes where names should be.
   Real tables are in Zenodo record 24709912 (uploading). Populate `data/`
   once published, then rerun reporting on the full corpus.

2. **eVA→VA vendor ID crosswalk missing.** The eVA behavioral profiles
   (26,838 vendors with real Q1/amendment/lag profiles) use eVA entity codes.
   The Virginia corpus uses 9-digit Virginia vendor numbers. No join exists.
   They cannot enrich the 100M-record corpus until this crosswalk
   is built.

3. **The three-model experiment has not been run.** This is the core Paper 2
   empirical claim. Start here before building more synthetic fixtures.

---

## Reading Order for a New Session

1. **This file** (`RESEARCH_ORIENTATION.md`) — understand the goal
2. `docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md` — know what is broken
3. `STATUS.md` — current checkpoint
4. `SESSION_HANDOFF.md` (top entry only) — last session's open items
5. `TODO.md` — open actions
6. Relevant track status (`tracks/D-experiment/STATUS.md`, etc.)

Do not dive into implementation before steps 1–3. The gaps in step 2 affect
whether the work you are about to do will connect to the actual experiment.

---

## The Monograph

The full research argument is in:
`/Users/ktwitchell001/Library/CloudStorage/OneDrive-Personal/Documents/Monograph/Architecture-of-Economic-State-Monograph-Full-2026-11-29.md`

The most relevant sections for AI work:
- §5.6 "Native AI for Financial Exploration and the Formal Answer Contract"
- §6 "AI as the Forcing Function"
- §7 "The Net Income Test: What AI Can and Cannot Answer"

The Net Income test is important: a model trained on the raw event stream
**cannot** answer "what is Net Income" — because Net Income is not a fact
about the world, it is a fact about how the posting rules classify events.
AI completes accounting; it does not replace it. Both layers are needed.
