# Substrate exploration: what it showed and what it did not

**2026-12-14 10:45:37 AZT (clock read) · Bob (agent session), written from existing records · Exploration, not evidence · No run, code change or new pass**

Phase 2 stays open for Encoding. This page closes only the Substrate exploration on Virginia data. Frozen sections of the [design record](MILM_STRUCTURAL_LOSS_DESIGN.md) are unchanged.

## The idea

Posting is like saving a photo as a JPEG. It groups events by the GL key and keeps the total. We wrote the rule, so we know what it throws away. We did not have to detect the loss. We wanted a way to measure how much each cell lost, so that a person or an AI could be pointed to places worth a closer look, without anyone having to ask a question first.

## What we can say

**1. Posting loses information, and we can show how.** Different histories can produce the same posted balance.
- Three constructed cells all post 10,000: one event (C), 200 offsetting events across 40 instruments (B), and 100 offsetting events on one instrument (F). The GL cannot tell them apart. Instrument balances separate B from C but not F from C. Only the event sequence separates all three (§3.2). The author built this case, so it shows the mechanism and says nothing about how common it is.
- On real data every cell we scored ties to the GL and to the permutation table, about 1.7 million cells across FY2010 to FY2012. The GL and instrument ledger also agreed to the cent in earlier checks. This supports the levels being nested. It does not prove that every instrument cell rolls up to exactly one GL cell, which §2 still marks as not verified.

**2. The loss is common in the Virginia data (FY2010 to FY2012).**
- Money is split across more than one instrument in about a third of payment cells and a quarter of PO cells.
- Looking at individual events, offsetting activity appears in about one payment cell in five and in none of the 700,000 PO cells. At the instrument level it is almost never visible (zero in 97% of cells). That is the JPEG point in the data: the finer level shows what the coarser one hides.

**3. The Resolution score is not a copy of cell size.** It agrees with size only moderately (about 0.40 for payments, 0.34 for PO), and its top 100 cells share 0 to 2 cells with the largest-cell list.

**4. Different kinds of score catch different cases.** One vendor (`809173805`, FY2014) has a single $341 million PO line. The GL ranks that cell 4th of 276,640 by amount. A trajectory scorer ranked it 10th. A Resolution score gives it zero, because one event was collapsed into nothing. That supports having several score classes. It is one case.

**5. A change in a total can be traced to a category.** At VDOT, Lane Construction commitments rose $159.8 million from FY2013 to FY2014. $139.6 million of that, about 87%, sits in highway construction, and both levels reconcile (Dec 2 drill-down, `MILM_DESIGN.md`). It shows where the change occurred. It does not say why, or what management should do.

## What the results do not show

| Question | What we have | Verdict |
|---|---|---|
| Is the Resolution score distinct from size? | Real score is outside the shuffled range in all six year and group sets, but only **0.0017 to 0.0044 below** the shuffled mean. The predicted gap of at least 0.01 was missed. | Met on the frozen rule. A weak result. |
| Do event-sequence features help predict vendor survival? | Concordance rose from 0.8057 to 0.8188 (+0.0131, 95% interval +0.0114 to +0.0149, paired bootstrap, 200 resamples, clustered by vendor; train FY2010–13, test 52,448 observations in FY2014–15). The added features are timing and size features (commitment count, active months, first and last month, largest commitment, Q4 share) computed from instrument-ledger rows, plus four survival-view features. They were **not** computed from the merged SJE. | Small, clearly above zero. Historical and exploratory. The GL cannot attempt this task (no vendor identity), so it does not complete a three-way comparison. It does not show that Resolution found the gain, and it cannot separate the event-sequence features from the view features. |
| Does a finer substrate help forecast agency spending? | Error scores of 0.230 (GL), 0.232 (same features from the instrument ledger) and 0.238 (with vendor features). Last year's value did best at 0.182. The difference to the GL has an interval that crosses zero (−0.002 to +0.018). | No gap detected. This is the one task all three could attempt. |
| Do the flagged cells matter to management? | Nothing. | Open. |

**FY2011 ranking read (§8.9): unscored and inconclusive.** The deck was built and never marked. Its agency names were wrong, because the lister joined the reference table on the code column instead of the key column (see the [card review](VERIFICATION_AUDIT_REGISTER.md#fy2011-card-review)). The large cells led by `IT` ids probably show grouped transfers and not single payees, which was not verified. The two lists could also be told apart by amount, so the blinding was weak. No marks were given and none are imputed. The original deck, rule and predictions are preserved as written.

## Why we are stopping here

- **The Virginia data cannot settle the open questions.** The one outcome we have, vendor survival, is per vendor per year while Resolution is per cell, and it is not what the owner cares about. Peer scoring needs fields the ledger does not carry. Revenue cells hold one instrument each, so every revenue score is zero. FY05 to FY09 are not on disk.
- **We cannot tell the cause of the null.** Thin outcomes, a weak score, or both would look the same. The honest label is **inconclusive for want of data**, not "does not work".
- **The planted-case route was declined** as too complex to explain. It stays named as the only route to a decisive result.
- **Step 7 and the Peer baseline stay unrun.** The held-out FY2013 to FY2016 window and the frozen thresholds (§8.5 version 1 and §8.5.1) are untouched.

## Substrate choice for Encoding

**Input chosen by the owner (2026-12-14, in session): instrument ledger plus event sequence, as the richest available input by information content.** This is a choice by construction, not a measured winner, and no experimental freeze has been completed. The owner accepted "richest" as the wording and said a measured win is not needed before Encoding. Encoding's result applies to that input only. It must not be used to reselect the substrate. **What "event sequence" means as a concrete dataset is not yet decided:** the December 9 features came from instrument-ledger rows and a view, not from the merged SJE (see the [Encoding plan](MILM_ENCODING_PLAN.md)). The Encoding arms carry forward as prose, labelled tuples with numbers as text, and native typed quantities, on matched evidence. Any change of learner must be recorded alongside the encoding.

## The question this work leaves

What can an AI discover, substantiate or rule out that could change the questions management asks? We now have a measured way to say which distinctions survive posting, and a framework of score classes (prediction-failure, Resolution, Peer, Trajectory) for finding places to look. We have not shown that the flagged places matter, or that anyone decides better with them. That is where our evidence runs out, and the next step depends on someone with Virginia expertise.
