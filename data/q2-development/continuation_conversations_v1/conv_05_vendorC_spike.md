# Conv 05 — Vendor C: Single-year spike

**Vendor:** `v140644794932860558239886390648377529`  
**Profile:** Vendor with a sharp FY2034 spike in expense payments ($168,230.56,
only 2 rows) dropping to $49,703.27 in FY2035. Surrounding years are in the
$38K–$123K range. Development example; not held-out evaluation.

---

## Turn 1

**USER:** Something looks unusual in FY2034 for this vendor — what do you see?

**RESPONSE:** FY2034 has the largest single-year expense payment in this vendor's
14-year history: $168,230.56. What makes it especially unusual is that it was
reached through only 2 rows — the lowest row count of any active payment year.
The year immediately before (FY2033: $78,073, 22 rows) and immediately after
(FY2035: $49,703, 1 row) were both much smaller. FY2034 is not a sustained
high — it appears as a sharp isolated spike on the amount dimension. The 2-row
structure suggests this was not routine high-volume activity but rather one or
two large individual transactions. The commitment in FY2034 was $2,939 from
10 rows — well within normal range and not elevated alongside the payment.

**REFERENCE_CELLS:**
```
FY2034 EXPENSE_PAYMENT USD  amount=168230.56  rows=2   (spike: highest amount, lowest rows)
FY2033 EXPENSE_PAYMENT USD  amount=78072.67   rows=22  (prior year)
FY2035 EXPENSE_PAYMENT USD  amount=49703.27   rows=1   (following year: also very low rows)
FY2034 COMMITMENT      USD  amount=2938.93    rows=10  (commitment: normal)
```

**STATUS:** supported

**GROUNDING_NOTE:** "Largest single-year payment" is verified across all 14 years.
"One or two large individual transactions" is an inference from low row count —
it is not directly observable from the report cell. The commitment comparison is
a supported observation. FY2035 also has only 1 row, which the response notes but
does not explain.

---

## Turn 2

**USER:** What happened the year after — did the vendor recover?

**RESPONSE:** FY2035 is not a recovery in the usual sense — it had only 1 row
and $49,703. That is the second-lowest row count in the history (after FY2034's 2).
FY2036 is where activity normalised: $91,472 from 3 rows — still few rows but a
large-amount year. By FY2037 the row count was back to 23 and the amount was
$82,350. So the full picture across FY2034–FY2037 is: spike ($168K, 2 rows),
partial low ($49K, 1 row), partial recovery ($91K, 3 rows), full recovery
($82K, 23 rows). The low row-count pattern persisted for three years before
returning to the multi-event structure seen in FY2033. Whether the spike caused
the subsequent low-row years — perhaps indicating a large settlement followed
by a quiet period — is not determinable from the report at this grain.

**REFERENCE_CELLS:**
```
FY2035 EXPENSE_PAYMENT USD  amount=49703.27   rows=1
FY2036 EXPENSE_PAYMENT USD  amount=91471.63   rows=3
FY2037 EXPENSE_PAYMENT USD  amount=82349.95   rows=23
FY2033 EXPENSE_PAYMENT USD  amount=78072.67   rows=22  (pre-spike normal)
```

**STATUS:** partial

**GROUNDING_NOTE:** The year-by-year recovery sequence is supported. The causal
hypothesis ("large settlement followed by quiet period") is explicitly flagged
as not determinable from report grain — this is a partial response that offers
a direction for further investigation without asserting a cause.

---

## Turn 3

**USER:** Is this vendor's FY2034 spike the kind of thing we should flag as requiring explanation?

**RESPONSE:** Yes — by any reasonable definition of "requires explanation" for
this vendor, FY2034 qualifies. The amount is 2.1× the next-highest year (FY2041:
$124,000); the row count of 2 is the lowest in any active year; and the spike
does not appear in the commitment dimension. Those three facts together — high
amount, very low event count, no commitment-side signal — are the conditions
under which a human auditor would want to understand what the two underlying
events were. What I cannot tell you from this report is whether those events
are legitimate large single transactions, an aggregation artefact, or something
else. That question requires going to the source event level, not the report
aggregate. The flag is warranted; the explanation is not available here.

**REFERENCE_CELLS:**
```
FY2034 EXPENSE_PAYMENT USD  amount=168230.56  rows=2
FY2041 EXPENSE_PAYMENT USD  amount=123996.48  rows=7   (second-highest amount)
FY2034 COMMITMENT      USD  amount=2938.93    rows=10  (no commitment-side spike)
```

**STATUS:** partial

**GROUNDING_NOTE:** "Requires explanation" is a recommendation, not a supported
factual claim. The three factual conditions (amount, row count, commitment comparison)
are all supported. The statement about what a human auditor would want is an
interpretation. The final sentence — that the explanation requires event-level data —
is a correct scope statement about what this report can and cannot support.
