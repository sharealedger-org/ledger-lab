# Conv 08 — Vendor D: Direction reversal — follow the count story

**Vendor:** `v338747113658414660606877915400483619`  
**Profile:** Same vendor as Conv 07. This conversation starts from the
row-count story (not the amount story) and reverses direction mid-conversation
to follow a different thread. Tests whether the response format handles
direction changes without losing grounding.
Development example; not held-out evaluation.

---

## Turn 1

**USER:** Walk me through this vendor's activity from the row-count perspective.

**RESPONSE:** From the payment row-count perspective, this vendor's history
divides into two periods. FY2031–FY2036 had moderate payment row counts:
FY2031 (2 rows), FY2032 (7 rows), FY2033 (7 rows), FY2034 (11 rows), FY2035 (1 row),
FY2036 (3 rows). From FY2037 onward, the counts vary more widely and several
years drop to 1 row: FY2037 (1 row, $56,934), FY2039 (3 rows), FY2041 (1 row),
FY2042 (1 row), FY2044 (5 rows). The commitment side has the opposite pattern:
it was low-count in the early years and climbed to 32 rows in FY2042.
The two event types are out of phase by count: payment activity becomes more
concentrated in single events at the same time commitment activity becomes more
dispersed across many events.

**REFERENCE_CELLS:**
```
FY2037 EXPENSE_PAYMENT  rows=1   amount=56933.93
FY2041 EXPENSE_PAYMENT  rows=1   amount=54016.54
FY2042 EXPENSE_PAYMENT  rows=1   amount=57695.88
FY2032 EXPENSE_PAYMENT  rows=7   amount=31410.09
FY2033 EXPENSE_PAYMENT  rows=7   amount=41286.38
FY2042 COMMITMENT       rows=32  amount=5443.57
FY2031 COMMITMENT       rows=6   amount=2879.78
```

**STATUS:** supported

**GROUNDING_NOTE:** "Two periods" is a characterisation based on the full
year-by-year row count sequence. The out-of-phase observation (payments
concentrating as commitments disperse) is supported by comparing commitment
row-count trend vs payment row-count trend. The characterisation is based
on observed cells, not a fitted model.

---

## Turn 2

**USER:** Actually, let's switch — tell me about the amount trend for payments instead.

**RESPONSE:** The payment amount trend for this vendor is a gradual rise from
the early years to a plateau in the FY2037–FY2043 range. FY2031 was $48,179;
by FY2037 the amount was $56,934 and amounts since then have mostly stayed in
the $43K–$74K range. FY2040 is the peak at $73,677. There is no sustained
decline — the most recent year (FY2044) is $36,327, which would be the lowest
since FY2032 ($31,410) if it marks a new direction. But one year of lower amount
is not evidence of a trend — FY2035 ($30,839) was also low and was followed by
higher years. The amount story is more stable than the row-count story: amounts
have not swung as dramatically as row counts have.

**REFERENCE_CELLS:**
```
FY2031 EXPENSE_PAYMENT  amount=48179.49   rows=2
FY2037 EXPENSE_PAYMENT  amount=56933.93   rows=1
FY2040 EXPENSE_PAYMENT  amount=73676.90   rows=3   (peak amount)
FY2044 EXPENSE_PAYMENT  amount=36327.13   rows=5
FY2035 EXPENSE_PAYMENT  amount=30839.42   rows=1
FY2032 EXPENSE_PAYMENT  amount=31410.09   rows=7
```

**STATUS:** supported

**GROUNDING_NOTE:** This turn exercises a mid-conversation direction change:
the user switches from row count to amount. The response does not carry forward
the row-count framing unless it is relevant (it notes FY2044 amount is low without
re-explaining the row-count context). The "one year is not a trend" caveat is
important — FY2044 at $36,327 is a genuine observation that could be
misread as a decline signal if stated without context.

---

## Turn 3

**USER:** Which of these two stories — the count story or the amount story — is more useful for understanding this vendor?

**RESPONSE:** The count story is more informative for this vendor because it
reveals something the amount story conceals: that since FY2037, most annual
payment totals have been reached through 1–3 events rather than 7–15. The
amount story shows a stable plateau of roughly $43K–$74K per year, which
looks like a steady relationship. The count story shows that behind that stable
amount, the transaction structure changed — payments became concentrated in
very few events. That is a structurally different relationship than a vendor
with many routine transactions adding up to the same total. Neither story is
"wrong," but the count story surfaces a change that the amount story does not.
If the purpose of the analysis is to detect structural changes in the
vendor relationship over time, count is the more sensitive measure here.

**REFERENCE_CELLS:**
```
FY2037–FY2043 EXPENSE_PAYMENT: amounts 56934/62278/53249/73677/54017/57696/43575
FY2037–FY2043 EXPENSE_PAYMENT: rows        1/   22/    3/   14/    1/    1/    7
```

**STATUS:** partial

**GROUNDING_NOTE:** "More informative" is a recommendation conditional on the
stated purpose (detecting structural change). The comparison is grounded in
the specific row-count vs amount sequences. The final sentence makes the
conditionality explicit ("if the purpose is..."). This is the core format case
for measure-selection guidance: the model offers a recommendation, states the
condition under which it holds, and grounds it in specific cells. It does not
assert that count is always the right measure — only that it is more sensitive
for this particular question on this vendor.

---

## Cross-conversation format review notes

After authoring all 8 conversations, the following patterns emerged that
were not fully anticipated by the original response format:

**1. Abstention has at least three distinct types:**
- Out-of-scope period: data exists but not in this window (Conv 04 Turn 1)
- Wrong grain: data exists upstream but not at report grain (Conv 06 Turn 1)
- Genuine unknowable: forward projection, identity (Conv 06 Turns 2–3)

The STATUS field should distinguish these. A single "abstain" label collapses
three different training signals.

**2. Partial responses need a sub-status:**
- Derived arithmetic (sum, ratio, average) on engine cells — grounded but not
  engine-emitted
- Characterisation (trend, pattern) based on observed cells — grounded but
  interpretive
- Conditional claim — grounded but requires a stated condition to hold

Currently these are all labelled "partial." For training, the model needs to
learn when each is appropriate — collapsing them loses that distinction.

**3. The continuation suggestion needs its own field:**
Several responses include a proposed next direction ("I would look next at...").
These are valuable training targets but they are currently embedded in the
RESPONSE text. A separate `CONTINUATION_SUGGESTION` field would let the
training task focus on that specific output without the model having to extract
it from prose.

**4. Multi-cell synthesis is a distinct output type:**
Conv 04 Turn 3 and Conv 07 Turn 3 both synthesise several cells into a summary
characterisation. That is different from a single-cell retrieval or a derived
calculation. The response format should label synthesis explicitly so the
training task can weight it appropriately.

**Recommended format revision before Phase 2:**
Add fields: `ABSTENTION_TYPE` (scope/grain/unknowable), `DERIVED_FIELDS`
(list any arithmetic not directly in the report), `CONTINUATION_SUGGESTION`
(the proposed next direction, if any), `RESPONSE_TYPE`
(retrieval / synthesis / derivation / abstention).
