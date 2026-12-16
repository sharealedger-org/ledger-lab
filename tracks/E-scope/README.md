# Track E: Scope (mode 3)

**Mode 3 is work above build (mode 1) and learn (mode 2).** It decides what Phase 2 is for and how the project is
scoped, from the architecture and the evidence. It does not build corpora, engines, views, labels, cases, scorers or
learners, and it does not make new MILM tests. It may change the scope of the whole project. Its output is a written
position, which then goes to mode 1 and mode 2 as a specification or a frozen protocol.

## Rules for a mode 3 session

- **Record the mode** in the handoff entry as `mode 3 (Scope)`.
- **Mechanism-free.** Work from the architecture documents, the committed outputs and the declared contracts. Do not
  open generator or enrichment source and configuration, truth sidecars, or the documents the AIM Blindness Rule lists
  as closed to mode 2. The questions here do not need them. A session that finds it needs one stops and asks the
  owner, and records why.
- **No building.** Mode 3 does not start runs, edit engine code, or write labels, cases, scorers or learners. It may edit
  documents in this track and the pointers to them.
- **Findings cross the modes.** A mode 3 finding is written without mechanism detail so that a mode 1 and a mode 2 session
  can both read it. Each of those sessions decides what, if anything, it changes. The owner approves any change to
  AGENTS.md. Until then the AIM Blindness Rule applies as written. This track does not amend it.
- **Label every statement**: `observed` (seen in a file or run, with the path), `owner` (the owner's stated position)
  or `inferred` (a conclusion not yet checked).

## Open questions

| # | Question | Entry point |
|---|---|---|
| 1 | Is the full-corpus run a day-one workload built in day-two shape? What should a day-one run produce, and what is the instrument ledger (IL) for? | [Day one and day two](DAY_ONE_DAY_TWO.md) |

## Entries

- 2026-12-16 10:06 AZT: track opened by Bob, from an owner discussion during a mode 1 session. See [Day one and day two](DAY_ONE_DAY_TWO.md).
