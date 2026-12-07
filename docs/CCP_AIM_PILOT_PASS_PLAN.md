# CCP and AIM pilot pass plan

The first-run candidate uses the 2,000-component FY2036–FY2037 profile.
The 10,000-component profile remains a separate scale point. The trial
compares source replay, monthly IL, annual IL and a broad right-wall build
at matched accounting cutoffs. Workload generation is outside the measured
paths. The source generation and assignment receipts travel with every
measured launch.

Use the [first-round cutoffs](../data/synthetic/phase2_generation_v1/ccp_aim_first_round_cutoffs.csv)
at months 6, 12 and 24. The broader candidate schedule retains months
3 and 18 for follow-up measurements. Three replicates are the planning
basis for the storage estimate.

| Producer | Consumer | Order and boundary |
|---|---|---|
| TTL and ARE | Existing final SJE merge | Canonical 39-field SJE, expanded key led by opaque IPID. At the existing merge exit, write each IPID and month segment in input order. No routing scan or sort. |
| Committed SJE segment | Posting lane | Select newly released segments and prior state for the same IPID range. Emit expanded balances and checksums during posting. Annual aggregation keeps its annual accounting keys. |
| Committed journal and balance segments | Expanded report lane | Select the union of segments needed by the requested outputs. Preserve event identity and all existing output families. Additional detail views share the existing extract read. |
| Report lanes | Cross-range reduce | Existing compact partial contracts and committed extract receipts. |
| Retained right-wall products | Request replay where needed | Record the selected products and fallback work for each request. |

The posting lanes can start on their own committed inputs. The current
fixture coordinator waits for the selected year's preparation jobs before
starting a posting batch. Measure and remove avoidable waits across years
before using elapsed time as a final CCP point. The report reduce waits for
its requested range partials. Whole-prefix left-wall replay begins
at source for each cutoff. The first round prices annual and right-wall
prefix rebuilds at the sampled cutoffs and records request delivery apart
from build cost. A future incremental refresh measurement will require
its own pass plan. Timing, read and write bytes,
checksums, balance controls, exact output comparisons, and stage overlap
belong in the launch and completion receipts. Measure matched repetitions
and keep request probes held back until the environment is frozen.

## Review and launch status

The pilot coordinator consumes an already generated snapshot, its identity
receipt, and its committed range-local reference plan. It records shared
preparation separately, posts new monthly windows, replays from source,
builds annual balances through a bounded ordered merge, and produces the
broad right-wall report build. GL and permutation outputs observe the
right-wall posting stream. The Phase 2 PO source is bundled by fiscal year;
replay reads that source bundle once per eligible year and filters inside
the existing reader, preserving original source ordinals. APA opens only
eligible monthly source files.

The new movement-source view is an opt-in, range-local detail view with
event, period, source system, lineage, accounting dimensions, signed
amount and rule version reference. It shares the existing reporting read
and leaves the existing report inventory in place.

The current implementation admits payroll and tax events through the
ordinary adapters and verifies each balanced SJE against its prepared
source assignment and versioned rule. The incremental close shares the
posting exit and consumes one prior close per active range/month. The
coordinator verifies the close checksums against a full replay. The
period-movement report basis remains available alongside closing state.
Treat carried balances as cumulative posted state. Fiscal closing entries
remain governed by the declared workload.

The expanded recipe partitions the declared nominal source budgets between
accruals or assessments and payments or settlements for selected participants.
It preserves the nominal generation envelope and identifies distinct
expense, payable, receivable, revenue and cash accounts. These are
fictional allocations rather than separate historical payroll or tax
controls. Payroll links a posting IPID to its employee role. Tax remitters
preserve their source classes and the declared counterparties with supplier
roles. Pilot procurement contracts link an instrument's payments and PO
commitments within the fiscal year. Multiple commitment IDs may share that
contract. This deliberately leaves allocation of a payment to an individual
commitment open for later evidence.

The request runner accepts declarative exact filters and additive measures.
A retained-product receipt records the detail rows actually read. When
required fields are absent, the right wall prepares a fresh source prefix
and scans the selected replay journal segments. The request scans are
separate measured deliveries, while batch reporting still produces the
broad report set in one extract. Cross-range request reduction consumes
only the small per-range receipts and rejects mixed units. The independent
held-back set can be supplied separately. The default launch selects
concrete held-back operands from the frozen snapshot using a recorded
post-freeze seed. This exercises independent operand selection within
declared request templates. An external examiner can supply other filters
within the current request grammar.

The previous 40,000-component, 14-year report occupied 77 GiB. A simple
component-year extrapolation puts one full pilot report around 2.75 GiB
before payroll, tax and the additional detail view. Four builds at months
6, 12 and 24 across three repeats imply about 58 GiB of report payload if
all are kept. That is already close to the current 59 GiB usable above the
40 GiB reserve, before source, posting and temporary output. Measure the
first pilot cutoff and use its observed expansion to admit the next.
Retain full report pairs through parity and AIM use. Archive or retire
expired pairs between iterations after publishing their measurement and
control receipts.

### Monthly carry-forward contract

Within each IPID range, persist a checksummed close snapshot per committed
month. Its key is the full expanded ledger key without accounting period.
The next close consumes the prior snapshot and the ordered new journal.
Opening plus signed movement equals closing for each key. Publish the
new close during the posting pass and preserve a row for prior keys with
no new movements. Period movement files remain available for the existing
report basis. A prior state read is a declared incremental posting input;
it requires no replay of earlier journals and no sort of the prior close.

### Month-end comparison

The owner authorized a month-end run at the same snapshot, eight IPID
ranges, three lanes and three replicates at months 6, 12 and 24. Keep the
existing broad report and request workload. Add a required package of every
month's opening, movement and closing files by IPID and expanded account
key. Retain inactive accounts from prior closes.

Monthly IL publishes its retained close files. Left wall publishes closes
from the source replay already charged at each cutoff. Annual IL
reconstructs requested monthly closes from the ordered journals. Right wall
prebuilds and retains those products. Price each reconstruction separately.
It opens each selected journal once and merges the ordered prior close,
without sorting or producing a second period-movement ledger. Publish the
package through hard links and compare checksums across all four
configurations. Reuse committed shared preparation from the first run.
