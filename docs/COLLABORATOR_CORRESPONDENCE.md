# Collaborator Correspondence

**Purpose:** Running record of substantive external exchanges about this research.
Separate from `SESSION_HANDOFF.md` (operational agent log) and `tracks/*/STATUS.md`
(implementation evidence). This file is the place to read if you want to understand
the intellectual conversation around the work — questions asked, positions staked,
open threads.

**Participants so far:**
- **Kip Twitchell** (owner) — `kip.twitchell@us.ibm.com`
- **Rick Roth** (collaborator) — `roth.rick@gmail.com`
- **Grok** (Rick's AI reasoning partner, XAI) — contributes via Rick's emails

**How to read:** Entries are newest-first within each thread. Cross-references to
repo files are linked where the claim is grounded in code or data.

---

## Thread: Independent workflow implementation exercise

### 2026-12-06 — Draft to an independent collaborator and their coding agent

Please check out Ledger Lab at commit
`9dfa58c3090e386d5b3231efd6b6f7ec440c4aa7` and create a clean branch.
Use the same declared synthetic sources and a bounded fixture. The task is
to deliver a reproducible posting-to-reporting workflow that preserves
financial meaning while carrying IPID-partitioned outputs to reporting.

- Publish exact lineage and committed file identities for prepared journals,
  posted ledgers, reference slices and any prior state consumed.
- Preserve source-to-SJE pairing and annual reconciliation, stored-byte
  verification, ledger and GL balances, permutation statistics, and detailed
  and aggregated reporting outputs.
- Run IPID partition extracts through a configurable shared lane budget.
  Retain detailed outputs as a partition set. Produce cross-partition
  totals by sorting bounded partials and streaming the result into reduce.
- Supply a clean-checkout fixture command, an implementation commit, and
  a short pass plan with producers, consumers, files, sort keys, barriers
  and expected worker overlap. Request owner approval for every new physical
  pass and any collapse of available parallelism.

An independent evaluator will freeze your submission before supplying a
held-out fixture and lane setting. The evaluator will trace actual reads,
file writes, spills, process starts and commit times, and compare the
outputs and failure behavior with an independently checked baseline.
They will report how many full detail passes and sort passes occurred,
bytes moved by each, and available versus observed concurrency at each
stage. The fixture values, fault locations and expected trace remain with
the evaluator until the submission is frozen. Performance claims will use
the observed trace and output checks. Please submit your branch and
reproduction command before requesting the held-out inputs.

## Thread: MILM mechanism, Kepler Scoring, RKR branch

### 2026-12-03 — Kip → Rick and Grok *(DRAFT — awaiting corpus run `20261203_035700`)*

> **Status:** Draft. The `[[ ]]` placeholders in the RKR branch section fill in once
> the run completes (~2h 30m from launch at 03:57 AZT). Everything else is final.
> Move the `*(DRAFT)*` marker and remove this note when sent.

---

Rick and Grok —

Thank you both. The responses are precise and push on the right things. Let me
answer each directly, then share where things stand this morning.

---

**To Grok's three points**

*On k=1 being non-sacred:* Agreed entirely. `effectiveScore = |delta| + |residual|`
is a first-order mechanism check, not a calibrated formula. The raw committed and
posted amounts are both preserved separately in `aim_residuals.csv` (columns:
`vendor_id, fiscal_year, committed_amount, posted_amount, residual`), so a sensitivity
test over `k` can be run post-corpus without touching the engine. That was deliberate
— fix the schema once, tune the coefficient in analysis. A residual-first sort with a
delta floor is also a reasonable alternative worth testing against the same held-out
data.

*On "Kepler Scoring" vs. "residual-augmented rank":* The analogy is precise rather
than decorative — Kepler refused to dismiss the 8 arc-minute Mars residual, and the
design asks the same thing of a posting gap: treat it as evidence of an incomplete
model, not noise to discard before reporting. That said, Grok is right that the name
will raise eyebrows in a formal paper without the backstory. The design doc already
marks it as a working term. Plan: use "residual-augmented rank" in the experimental
write-up; keep "Kepler Scoring" as the internal name that reminds us why the gap
matters.

*On second-dimension choice:* The session layer already handles this dynamically.
`MilmSession.renderNarrative()` tests all open dimensions and returns the one with
the highest anomaly-signal completion — it suggested commodity for Lane Construction
because that's where the signal was concentrated. For a different vendor or a different
data domain it would suggest whichever dimension had the most informative split. The
architecture is not locked to commodity.

---

**To Rick's two questions**

*"What counts as success — a relationship that predicts, or one that's intelligible
first?"*

Predicts first. The experiment has pre-locked thresholds (AIM3: C-statistic > 0.65,
permutation p < 0.05) set before any model was run. The primary falsifier is the
three-model gap: IL-Native (no language prior) versus IL-FineTune (language prior
survives fine-tuning) on the same Instrument Ledger data. That's the "See Spot Run"
check you named — a relationship only counts as found if it survives removing the
prior. Intelligibility matters for the analyst study design (open work item 6 in
MILM_DESIGN.md) but it's downstream of the measurement result.

The Kaveh Ofogh result is currently a flag, not a prediction. The ranker surfaced it
without being told what to look for. What comes next is verifying whether the posting
record for those 9 FY2014 POs matches the commitment total — if there's a live gap,
that becomes the first real Kepler Scoring case on actual data.

*"Which of Table 1's five research questions does MILM map to?"*

The design document has an AIM0–AIM5 table (six tests) rather than a five-question
Table 1 — if you're working from the monograph's Table 1 I'd want to match the row
numbers directly. From the repo's TEST_DESIGN.md, MILM maps most tightly to:

- **AIM3** (vendor survival) — the ranker is the discovery layer that surfaces which
  vendor×year steps are worth labeling before training a survival model. Kaveh Ofogh's
  spike-and-return trajectory (near-zero → $341M → near-zero) is exactly the pattern
  AIM3 would want as a positive example.
- **Three-model experiment Gap 2→3** — MILM's typed-value-only native scorer is the
  operational definition of IL-Native (Model 3): no pretrained LLM, no language prior,
  structured measures directly from the Instrument Ledger.
- **AIM4** (ordering seasonality) — to a lesser degree; MILM's consecutive-year
  ranking captures temporal structure that the posted layer can't reconstruct.

MILM is not a standalone research question in the AIM table — it's the interaction and
scoring layer that makes the instrument ledger queryable in a way the GL substrate
physically cannot support. The primary evidence question remains: does IL-Native beat
Posted-FineTune on the same downstream task?

---

**On the RKR branch**

The practical first step is for the full corpus run currently in progress to complete.
This run is the first one that will produce the five pre-aggregated MILM view files:

```
aim_summary.csv      — corpus-wide vendor count, spend, top commodity
aim_by_agency.csv    — per-agency totals
aim_by_vendor.csv    — per-vendor totals
aim_tuples.csv       — 32,004 (nigpClass × event × agencyName) cell statistics
aim_residuals.csv    — per-row anomaly scores relative to cell median
```

Once those exist, `MilmSession.loadFromReport(reportPath)` opens in milliseconds
instead of streaming 3.87M rows. That's the entry point for the RKR branch.

Run stamp: `20261203_035700`
Status: [[ elapsed and state from dashboard once complete ]]
MILM outputs present: [[ yes/no — check REPORT/ for the five aim_*.csv files ]]

The TEST_DESIGN.md §5a is the right starting document for the three-model training
code once the corpus outputs exist. The Python model training work requires explicit
owner approval before writing — that's the next decision gate on this end.

---

**Rick's actuarial parallel — the open question**

The constructed Virginia case establishes the mechanism. The question still stands:
what is the smallest constructed insurance example that would make a Kepler-scored
drill-down route worth following, and what would a standard loss triangle or variance
report miss?

The Virginia analog is NIGP 91327 appearing from nowhere — a category with zero prior
observations suddenly accounting for 87% of the FY2014 spike. The insurance equivalent
might be a coverage line, development year, or claimant segment where:
(a) the model's expectation and actual development are furthest apart, AND
(b) the segment had little or no prior credibility (few observations — rarity penalty).

That's the cross-hierarchy analog: not just "this moved a lot" but "this moved a lot
in a cell where we have almost no prior data." The rarity penalty in the tuple index
(`rarityPenalty = max(0, 5 − cellObservationCount)`) is the first-order version of
that. What threshold makes it actionable in your domain is the empirical question.

— Kip

---

### 2026-12-03 — Rick → Kip (via Grok second opinion)

*Source: email from roth.rick@gmail.com, 2026-12-03 01:40 AM*

Grok reviewed SESSION_HANDOFF.md (the Dec 2 MILM results entry) and offered three
substantive points:

**1. Mechanism is sound.**
> "The constructed pair test is clean and correctly isolates the quantity signal from
> labels… the ranker correctly identifies the larger contributor using typed BigDecimal
> values and the detail slices tie back exactly."

**2. k=1 weighting is not sacred.**
> "Whether equal weighting is optimal is an empirical question; a simple
> `|delta| + k*|residual|` (or a residual-first sort with a delta floor) would be an
> easy sensitivity test."

**3. "Kepler Scoring" slightly overclaims.**
> "Something more prosaic ('residual-augmented rank' or 'gap-prioritized delta') would
> be clearer and less likely to confuse people. The idea itself is fine."

**4. Second-dimension choice will vary.**
> "Year → commodity worked well for this particular spike because the movement was
> concentrated in one NIGP class. For other vendors (or for insurance) the most
> informative second dimension will vary."

Rick also asked two direct questions back at Kip:

> "What counts as success for you — a relationship that predicts, or one that's
> intelligible first?"

> "Which of Table 1's five research questions does the MILM test map to?"

And stated his intent:

> "I'm game to try it on the RKR branch — first step as I read it is cloning
> ledger-lab and running the three-model pipeline on the VA corpus per TEST_DESIGN.md."

---

### 2026-12-02 — Rick → Kip (first substantive response, re: Paper 2)

*Source: email from roth.rick@gmail.com, 2026-12-01 (approximate)*

Rick read Paper 2 and engaged on the depth argument and the language-prior question.

**Key positions Rick staked:**

- Bought the depth argument from §1.2 of the monograph ("aggregated balances are the
  flat painting… the live production landscape is where you can walk in and find
  things").
- Located the correct falsifier: "a relationship in financial data only counts as
  'found' if it survives removing the prior — your Gap 2→3." Named it correctly
  without being told: IL-FineTune vs IL-Native on the same Instrument Ledger.
- Cited the actual numbers: commitment model C=0.7527, posted-LDGR model C=0.7683,
  combined C=0.7761 (+0.0078, provisional, one split). "The check is doing real work —
  the answer isn't assumed, which is the point of running it."

**Grok's earlier framing (via Rick, Dec 1):**

Grok drew the core distinction clearly — internet-scale models excel at fuzzy pattern
matching over noisy text; financial ledger work requires exact, auditable,
deterministic results at full resolution. Key points:

- CKB co-locates related records so you can compare commitment and posted layers
  without sampling or aggregation. Dumping the same data into an LLM forces you to
  aggregate first — you've already lost the ability to discover conditional
  interactions that only appear at full resolution.
- A trained gradient-boosting model produces a reusable scoring function optimized
  over the full joint distribution. An LLM is strong at hypothesis generation and
  explaining results, but doesn't itself optimize over the entire joint distribution
  in a calibrated, deployable way.
- The practical distinction: the trained model gives you a scoring function built on
  the full history. Querying an LLM gives you exploration on the portions of data
  you can fit into the analysis at any one time.

---

## Open threads

| Thread | Last moved | Status | Next step |
|---|---|---|---|
| Kepler Scoring weighting (`k`) | 2026-12-03 | Open — Grok flagged | Sensitivity test post-corpus run |
| Table 1 mapping | 2026-12-03 | Answered by Kip | Rick to confirm matches monograph rows |
| Rick's "intelligible first?" question | 2026-12-03 | Answered by Kip (predicts first) | Rick to respond |
| RKR branch setup | 2026-12-03 | Waiting on corpus run `20261203_035700` | Update draft once run completes |
| Insurance Kepler analog | 2026-12-03 | Question posed to Rick | Rick to provide smallest constructed example |
| Three-model Python training | Open | Owner approval required (AGENTS.md) | Decision gate |

---

## Ground rules for this file

- **Newest entries at top within each thread.**
- **Quote sparingly** — capture the position, not the full text. Full emails are in
  Kip's mail client.
- **Distinguish AI-generated positions from human positions.** Grok's points above are
  labeled as such. When Rick writes something himself vs. relays Grok, note it.
- **Link claims to code.** If a position is grounded in a specific test, file, or
  corpus result, link it.
- **Don't promote correspondence claims to audit evidence.** This file is intellectual
  history, not the VERIFICATION_AUDIT_REGISTER.
