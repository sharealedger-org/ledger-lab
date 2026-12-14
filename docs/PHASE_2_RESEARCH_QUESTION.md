# What Phase 2 can teach us about AI and management judgment

**14 December 2026 · Codex second opinion for Bob and the owner · Proposed interpretation for discussion**

## The question that emerged from the work

**Does the architecture of financial information affect the quality of thinking AI can bring to a management decision?**

The owner is considering whether arriving at this question may itself be an important result of Phase 2. It grew out of trying to decide what would count as a discovery. The research has reached a point where the investigator is being asked to supply the missing business knowledge that would make a ranking meaningful. Correcting a deck can fix an accounting label. It cannot tell the investigator which distinctions matter to a Virginia official facing a particular choice.

There is a second difficulty even an expert reader would face. If a balance conceals a consequential development, it may look perfectly ordinary. Asking someone to recognize its importance from a summary can screen out precisely the places where retaining detail would help. Conversely, an unfamiliar identifier can attract attention for reasons that disappear once its accounting meaning is understood.

The original Google and Yahoo analogy matters here. We care about the question that nobody thought to put in the directory. A known outcome gives us a fair way to score an answer. It also narrows our field of view to an answer we already knew to ask for. Vendor survival is convenient because later records can settle a carefully defined outcome. The owner has no particular interest in vendor survival as a management objective. Letting that available label define financial intelligence would confuse the scope of the measurement with the scope of the inquiry.

## What would count as a contribution before anyone makes a decision?

Imagine a finance director considering an across-the-board reduction in spending. Two units report the same expenditure and the same unspent balance. The director assumes they have equal room to absorb a reduction. What could change the discussion?

* One system can confirm the equality of the posted amounts. That is useful and correct.
* Another can show that the underlying activity is distributed quite differently. This challenges the assumption that the units operate alike. It still says little about how much either can save.
* Suppose the records also allow commitments, amendments, releases and payments to be linked reliably as of the decision date. A system might then establish that much of one balance is associated with outstanding commitments. The director now has a reason to ask which commitments can be cancelled, at what cost, before treating the balances as equally available.

This hypothetical example makes **the change in the deliberation** concrete. A previously implicit assumption becomes visible and testable. An explanation acquires support. A relevant uncertainty becomes specific enough to direct to the right official. The system may responsibly decline to estimate achievable savings. No Virginia finding or commitment-linkage capability is asserted here.

An equally valuable finding could run the other way. Apparent evidence of supplier dependence might evaporate when a grouping identifier is understood. Ruling out a poorly supported inference can improve the discussion even when no new forecast follows. The FY2011 card review illustrates the hazard. A human reviewer found it by checking the reference and code. MILM gets no credit for that discovery.

## What might improve, and what evidence would persuade us?

| Contribution | Evidence to look for | Limit on the claim |
|---|---|---|
| Accuracy | A claim reconciles to independently checked records at the right date and grain. | A correct total may support several explanations. |
| Prediction | The same outcome on unseen cases shows a gain over a comparable baseline, with its uncertainty. | The gain belongs to that outcome, population and horizon. |
| Discovery | A run surfaced a relationship before being told to look for it, and independent evidence substantiates it. | Reproducing a supplied example establishes a different capability. |
| Discernment | Cases that look alike in one representation can be correctly distinguished in another. | Merely displaying more fields establishes availability. |
| Weight of evidence | The analysis supplies a check that supports one explanation or weakens a rival, including contrary observations. | Repeating the same underlying record in several views adds no independent support. |
| Creativity | A plausible, previously unconsidered explanation leads to a discriminating check. | Novel wording or a longer list of guesses earns no credit by itself. |
| Judgment under uncertainty | The analysis identifies which fact is missing and limits the conclusion accordingly. | A generic disclaimer or a refusal on every case tells us little. |

These are possible dimensions of contribution. None becomes a scored endpoint through inclusion here. We have no general measure of creativity or executive judgment. Where we lack evidence, say so.

## Bob's objection about measurable gain

Bob is right that replacing a measured difference with an appealing story would weaken the study. The proposal keeps the numbers and separates four claims that require different evidence.

1. **Information survives.** Can two histories produce identical inputs at one level and different inputs at another? A counterexample can establish a specific ambiguity. The existence of extra information alone implies no predictive gain.
2. **The method uses it.** Did the scorer or learner actually distinguish the cases, find the relationship or resist misleading wording under matched conditions? Identify the producing component. A distinction a human sees after inspecting the records cannot be attributed to AI.
3. **It helps on a defined task.** How much better or worse did it perform, on which population, against what alternative, and with what uncertainty? Report frozen comparisons including small, negative and inconclusive effects. A rank difference measures a changed ordering. A held-out gain measures performance on the specified outcome.
4. **It improves a decision.** Would the new evidence change a responsible person's assessment, action or outcome? Explain a plausible application and its assumptions. Establishing actual improvement requires decision context, expertise and separate evidence.

The trade-off is real. A narrow endpoint permits a precise comparison but may miss useful contributions. A broader interpretation can explain why a distinction matters but leaves its practical value unmeasured. Keep the strength of each conclusion proportional to its evidence. If a frozen test fails, report the failure. A sound discussion of management relevance cannot turn it into a pass.

## What the work already lets us say

The [constructed example in §3.2](MILM_STRUCTURAL_LOSS_DESIGN.md) is a useful miniature. C, B and F all post 10,000. B spreads offsetting activity across 40 instruments. C has one event. F has 100 offsetting events on one instrument. Instrument balances distinguish B from C. C and F still look alike until event detail exposes the offsets. A reviewer relying on a modest net as evidence of little activity now has a specific reason to examine gross flows and reversals. The fixture demonstrates a distinction by construction. It supplies no estimate of its prevalence, cause or value to Virginia.

The exploratory results in §8.8.1 add a different kind of evidence. Event-level cancelled activity appeared in roughly one in five payment cells and in none of the PO cells examined. This limits where that particular measure might help. Across six comparisons the rank correlation of instrument structure with size was **0.0017 to 0.0044 below the shuffled mean** and outside the shuffled range in each case. The frozen distinctness rule was met. The predicted gap of at least 0.01 was missed. A reader need not decide whether 0.002 matters by intuition.

The December 9 survival comparison reported concordance of 0.806 for balance features and 0.819 with event sequence added (§8, item 3 of the design record). The observed difference of 0.013 concerns ordering on one outcome. It does not establish that Resolution locates that gain, that the GL comparison is complete, or that encoding helped. Those are separate propositions.

## Why the two experiments belong together

The **Substrate test** asks what distinctions survive posting and whether a method can exploit them. The **Encoding test** asks whether a learner can still recognize the economic relationship when the same evidence is expressed in different ways. Information can survive in storage and still be difficult for a learner to use. Conversely a richer encoding cannot recover a particular history uniquely from a balance shared by several histories. These are different explanations for a disappointing result. They suggest different design decisions about what to retain and how to present it.

For example, a model might perform equally well on two forms until labels cease to be informative. A controlled loss of performance then could expose reliance on wording. If the learner also changes, attribute the difference to the combined configuration. If prose performs just as well, report that too. The architecture argument must allow either result.

## A bounded finish and a possible conclusion

Use the [existing two-test plan](MILM_STRUCTURAL_LOSS_DESIGN.md#phase-2-finish). Draw illustrations from work already in scope. Where the record permits, distinguish what a system **found unaided**, what it **could verify once prompted**, and what its inputs **could never uniquely establish**. Where the record does not permit that distinction, leave it open. This preserves the idea behind the proposed cross-check without adding another round of experiments.

For each important difference, write a short account of the assumption at issue, the observation and its measured size, the strongest competing explanation, and the question a decision-maker could now pursue. Include a case where richer information added little. Keep expertise and unobserved consequences explicit. No new executive assignments, scoring rubric or third study are needed for this synthesis.

**Possible concluding argument, contingent on the results.** Phase 2 began by asking how much predictive performance financial aggregation costs. The work led us to ask which distinctions survive, which ones AI can use, and which could materially change the evidence available for a decision. The two experiments bound parts of that question. The broader proposition about management judgment remains a research question. Formulating it, explaining why we reached it and showing exactly where our evidence runs out would be a substantive outcome even if measured gains prove small.
