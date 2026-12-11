# Guided Discovery in MILM

Run from a checkout with Java, sbt, and the standard shell tools used to verify
the [CCP fixture](../../data/test_evidence/ccp_20261206/README.md).

```bash
bash scripts/start_milm.sh
```

Open [MILM on localhost](http://127.0.0.1:8765/). Pass a port as the first
argument to change it. Stop the launcher with Ctrl+C. The launcher verifies
the Git archive and extracts it to a temporary directory. The local Scala
server reads the published files. No corpus run or OneDrive sync is needed.

Type an event, fiscal year, agency, party ID, or recorded NIGP code. A phrase
such as “show me payroll in 2036” searches for its label terms and presents
choices for confirmation. Choose a label to bind it and see the residual-failure-ranked
completions in the remaining dimensions. Remove a choice or use Undo to return
to a broader context. Use **Copy context** to save the confirmed labels in the page address and
copy the link. Open it in a new tab or refresh to restore those labels.
This version uses one value per dimension. The main box checks for local
label matches first. If the input needs interpretation, it asks the model
after a pause. Enter or Go skips the wait.

To send a question to an OpenAI model, supply `OPENAI_API_KEY` in the
launcher's environment and restart the server. The key stays on the server. The request sends the
unresolved text, available dimension descriptions, and confirmed selections.
The confirmed context plus your new question are sent on each submission.
**Ask MILM about this suggestion** also sends the verified score inputs for
that suggestion so the model can explain the relationship and propose a
next evidence check.
The model proposes labels and explains scope. Use **Apply context** for a
single interpretation or select a labeled option when the question admits
several interpretations. The local Scala service supplies amounts, ranks
and evidence. This creates a separate API interaction from the chat that
helped build the prototype. Set `MILM_OPENAI_MODEL` to choose a supported
model available to your API project.

The amounts are published debit-side tuple amounts in USD. When the annual breakdown is no longer open, the strongest available
narrowing suggestion appears beside the selected total. Its residual-failure score
shows the driving tuple and comparison median, plus a residual or rarity
multiplier where applicable. The suggestion updates the same session
context when selected. Residual-failure scoring ranks each
candidate by its highest tuple score within that dimension. The baseline is
the bounded fixture itself. A score is an exploration signal. Inspecting the
supporting rows compares the sum of the matching retained relationships against
the current tuple total, displays up to 40 rows, and preserves their partition
and CSV record number. The interface keeps event totals separate in the preview.

This is a read-only interpretation tool. It loads the tuple, residual, and
relationship files once at startup across the retained partitions, with a
32 MiB input limit. All scoring uses the existing Scala MILM index and residual
join. It publishes no accounting outputs and adds no pass to the measured
financial flow.

Guided Discovery offers questions based on supported operations in the current
scope. It can trace supporting relationships, compare another value of one
dimension, change the reference group for an unusual tuple, or break the
total down by a dimension that still varies. Questions show why the evidence
supports them and put unexplored paths ahead of explored ones. Comparisons
and breakdowns display their results in place. Trace opens the largest
contributing relationship rows with their record references.

**Drilldown** displays the current scoped total and its supporting rows.
Following a guided question enters **Discovery**. The active answer appears
on the left, remaining questions on the right, and previous steps above in
the Discovery trail. Expand a prior step to review its labels, results and
any supporting relationships already opened. Inside the expanded step,
**Copy context** copies the label link for that step separately from the
current selection. Return to drilldown to inspect
the current scope without discarding the trail. The trail is local to the
current page session.

MILM keeps active labels separate from Discovery history. A new question can
replace or clear active labels while leaving the trail intact. The model
receives a bounded set of prior step references. Scala checks their scopes
against the retained fixture before supplying the findings. When the model
uses a step, the response links back to it. The same links continue to work
after applying a new context within the page session.
